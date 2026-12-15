"""Warns when new or modified client code uses a Material 3 / Compose component we have a replacement for.

The app draws its UI through Calf's adaptive components (Material on Android/desktop, native-looking on iOS) and a few
adapters of our own (AGENTS.md, section 7: icons, buttons, dialogs). Writing `Button(...)` or `Icon(...)` still compiles
and looks fine on Android, so nothing else would notice the iOS look being skipped.

Only the lines a change adds are checked (`git diff --unified=0`), so old code never produces noise. It only warns: it
exits 0 unless `--strict` is given. To silence a line that is right as it is (e.g. an `AlertDialog` with a form, or an
`Icon` with a painter), put `ui-check:ignore` in a comment on that line or the one above, or `ui-check:ignore-file`
anywhere in the file.

    python3 .github/scripts/check_ui_components.py                    # lines added since origin/master
    python3 .github/scripts/check_ui_components.py --base <ref>       # ...since another ref (CI: the PR's base)
    python3 .github/scripts/check_ui_components.py --all              # every line of every client file
    python3 .github/scripts/check_ui_components.py File.kt ...        # whole files
"""
import argparse
import os
import re
import subprocess
import sys

SOURCES = re.compile(r"^composeApp/src/(?!.*(?:Test|DeviceTest)/)[A-Za-z0-9]+Main/.*\.kt$")
GENERATED = "/ui/icons/materialsymbols/"

# The adapters are where the components are allowed to be used
ADAPTERS = {
    "composeApp/src/commonMain/kotlin/org/centrexcursionistalcoi/app/ui/reusable/buttons/AppButtons.kt",
    "composeApp/src/commonMain/kotlin/org/centrexcursionistalcoi/app/ui/icons/AppIcon.kt",
    "composeApp/src/commonMain/kotlin/org/centrexcursionistalcoi/app/ui/dialog/MessageDialog.kt",
    "composeApp/src/commonMain/kotlin/org/centrexcursionistalcoi/app/ui/reusable/form/AppSelectionControls.kt",
    "composeApp/src/commonMain/kotlin/org/centrexcursionistalcoi/app/ui/reusable/form/AppTextField.kt",
}

IGNORE = "ui-check:ignore"
IGNORE_FILE = "ui-check:ignore-file"


def call(*names):
    # Not a declaration (`fun Icon(`), nor a qualified name (`IconAction.IconButton(`)
    return re.compile(r"(?<![A-Za-z0-9_.])(?<!fun )(?:" + "|".join(names) + r")\(")


# (pattern, what was found, what to use instead)
RULES = [
    (call("Button", "FilledTonalButton", "ElevatedButton"), "Material Button",
     "AppButton (the action of a screen, form or card), or AppOutlinedButton/AppTextButton by the role of the action"),
    (call("OutlinedButton"), "Material OutlinedButton", "AppOutlinedButton (or AppButton/AppTextButton, by the role of the action)"),
    (call("TextButton"), "Material TextButton", "AppTextButton (dialog buttons, links, list-row actions)"),
    (call("IconButton", "FilledIconButton", "FilledTonalIconButton", "OutlinedIconButton"), "Material IconButton",
     "AdaptiveIconButton (com.mohamedrejeb.calf.ui.button)"),
    (call("Icon"), "Material Icon",
     "AppIcon (ui/icons), so iOS can draw the Cupertino glyph; keep Icon only for a painter, with ui-check:ignore"),
    (call("AlertDialog"), "Material AlertDialog",
     "MessageDialog / JobMessageDialog if it is only a title, a message and one or two buttons (a native alert on iOS); "
     "an AlertDialog with custom content is fine: add ui-check:ignore"),
    (call("ModalBottomSheet"), "Material ModalBottomSheet", "AdaptiveBottomSheet (com.mohamedrejeb.calf.ui.sheet)"),
    (call("Switch"), "Material Switch", "AdaptiveSwitch (com.mohamedrejeb.calf.ui.toggle)"),
    (call("CircularProgressIndicator"), "Material CircularProgressIndicator",
     "AdaptiveCircularProgressIndicator (com.mohamedrejeb.calf.ui.progress)"),
    (call("TimePicker", "rememberTimePickerState"), "Material time picker",
     "AdaptiveTimePicker / rememberAdaptiveTimePickerState (com.mohamedrejeb.calf.ui.timepicker)"),
    (call("DatePicker", "rememberDatePickerState"), "Material date picker",
     "AdaptiveDatePicker / rememberAdaptiveDatePickerState (com.mohamedrejeb.calf.ui.datepicker)"),
    (call("DateRangePicker", "rememberDateRangePickerState"), "Material date range picker",
     "AdaptiveDateRangePicker / rememberAdaptiveDateRangePickerState (com.mohamedrejeb.calf.ui.datepicker)"),
    (call("Checkbox", "TriStateCheckbox"), "Material Checkbox",
     "AppCheckbox (a tick: consent, a choice in a list), or FormSwitchRow if it is a setting that is on or off"),
    (call("RadioButton"), "Material RadioButton", "AppRadioButton"),
    (call("OutlinedTextField", "TextField"), "Material text field",
     "AppTextField (ui/reusable/form), the one place a field's look is decided"),
    (call("OutlinedSecureTextField", "SecureTextField"), "Material secure text field",
     "AppSecureTextField (ui/reusable/form), which also has the show/hide button"),
    (re.compile(r"(?<![A-Za-z0-9_])clickable\s*[({]"), "Modifier.clickable",
     "Modifier.adaptiveClickable (com.mohamedrejeb.calf.ui.gesture); selectable/toggleable keep their semantics"),
]


def code_of(line):
    """The line without comments, or None if it is only a comment."""
    stripped = line.strip()
    if stripped.startswith(("//", "*", "/*")):
        return None
    return re.sub(r"\s//.*$", "", line)


def check_lines(path, lines, ignored_above=False):
    """Yields (line number, message) for each `(number, text)` in [lines] that uses a component we replace."""
    previous = {}
    for number, text in lines:
        previous[number] = text
    for number, text in lines:
        code = code_of(text)
        if code is None or IGNORE in text or IGNORE in previous.get(number - 1, ""):
            continue
        for pattern, found, instead in RULES:
            if pattern.search(code):
                yield number, f"{found}: use {instead}."


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout


def added_lines(base):
    """{path: [(line number, text)]} of the client lines added since [base], committed or not (new files included)."""
    # Against the working tree, so it also works before committing; from where the branch left [base], so that what
    # [base] gained since is not counted as removed
    diff = git("diff", "--unified=0", "--no-color", "--diff-filter=AM", git("merge-base", base, "HEAD").strip(),
               "--", "composeApp/src")
    files, path, number = {}, None, 0
    for line in diff.splitlines():
        if line.startswith("+++ "):
            path = line[6:] if line.startswith("+++ b/") else None
        elif line.startswith("@@"):
            number = int(re.search(r"\+(\d+)", line).group(1))
        elif line.startswith("+") and path:
            files.setdefault(path, []).append((number, line[1:]))
            number += 1
    for path in git("ls-files", "--others", "--exclude-standard", "--", "composeApp/src").split():
        files[path] = whole_file(path)
    return files


def whole_file(path):
    with open(path, encoding="utf-8") as file:
        return [(i, text.rstrip("\n")) for i, text in enumerate(file, 1)]


def eligible(path):
    return path not in ADAPTERS and GENERATED not in path


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("files", nargs="*", help="check these whole files instead of the lines a change adds")
    parser.add_argument("--base", default=os.environ.get("UI_CHECK_BASE", "origin/master"),
                        help="the ref the change is compared with (default: $UI_CHECK_BASE or origin/master)")
    parser.add_argument("--all", action="store_true", help="check every client file in the repository")
    parser.add_argument("--strict", action="store_true", help="exit 1 if there are warnings")
    args = parser.parse_args()

    if args.files:
        files = {path: whole_file(path) for path in args.files}
    elif args.all:
        files = {p: whole_file(p) for p in git("ls-files", "composeApp/src").split() if SOURCES.match(p)}
    else:
        files = {p: lines for p, lines in added_lines(args.base).items() if SOURCES.match(p)}

    github = os.environ.get("GITHUB_ACTIONS") == "true"
    warnings = 0
    for path, lines in sorted(files.items()):
        if not eligible(path) or any(IGNORE_FILE in text for _, text in lines):
            continue
        for number, message in check_lines(path, lines):
            warnings += 1
            if github:
                print(f"::warning file={path},line={number},title=Use our UI components::{message}")
            else:
                print(f"{path}:{number}: {message}")

    if warnings:
        print(f"{warnings} use{'s' if warnings != 1 else ''} of a component with an adaptive replacement "
              f"(see AGENTS.md, section 7). Add `{IGNORE}` to a line that is right as it is.")
    else:
        print("No components with an adaptive replacement found in the checked code.")
    return 1 if warnings and args.strict else 0


if __name__ == "__main__":
    sys.exit(main())
