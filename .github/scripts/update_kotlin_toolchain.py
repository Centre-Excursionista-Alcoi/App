"""Bumps Kotlin, Gradle and the Android Gradle plugin together, to versions the compatibility table says work together.

Dependabot can't do this: these versions are tied to each other, so they're ignored in .github/dependabot.yml and
updated here instead. Picks the newest stable Kotlin listed in the table, then the newest stable Gradle and AGP in that
row's ranges (never going below the current versions while those are still in range).

Edits gradle/libs.versions.toml and gradle/wrapper/gradle-wrapper.properties and, when something changed, writes
`branch`, `title` and `body` to $GITHUB_OUTPUT for the workflow to open the PR with. Xcode is only reported.
"""
import json
import os
import re
import sys
import urllib.request

from check_kotlin_compatibility import CATALOG, GUIDE, WRAPPER, contains, parse_version, read_table

STABLE = re.compile(r"^\d+\.\d+\.\d+$")
KOTLIN_METADATA = "https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-gradle-plugin/maven-metadata.xml"
AGP_METADATA = "https://dl.google.com/android/maven2/com/android/tools/build/gradle/maven-metadata.xml"
GRADLE_VERSIONS = "https://services.gradle.org/versions/all"


def fetch(url):
    with urllib.request.urlopen(url, timeout=30) as response:
        return response.read().decode("utf-8")


def maven_versions(url):
    return [v for v in re.findall(r"<version>([^<]+)</version>", fetch(url)) if STABLE.match(v)]


def gradle_versions():
    return [
        v["version"] for v in json.loads(fetch(GRADLE_VERSIONS))
        if STABLE.match(v["version"]) or re.match(r"^\d+\.\d+$", v["version"])
    ]


def newest(versions, supported, current):
    """The newest of [versions] in the [supported] range, or [current] if it is newer or nothing is."""
    candidates = [v for v in versions if contains(supported, v)]
    best = max(candidates, key=parse_version, default=None)
    if best is None:
        return current
    if contains(supported, current) and parse_version(current) >= parse_version(best):
        return current
    return best


def replace(path, pattern, value):
    text = open(path, encoding="utf-8").read()
    updated, count = re.subn(pattern, lambda m: m.group(1) + value + m.group(2), text, count=1, flags=re.M)
    if count != 1:
        raise ValueError(f"{path}: nothing matches {pattern}")
    open(path, "w", encoding="utf-8").write(updated)


def main():
    catalog = open(CATALOG, encoding="utf-8").read()
    kotlin = re.search(r'^kotlin = "(.*)"', catalog, flags=re.M).group(1)
    agp = re.search(r'^agp = "(.*)"', catalog, flags=re.M).group(1)
    gradle = re.search(r"gradle-([\d.]+)-", open(WRAPPER, encoding="utf-8").read()).group(1)
    print(f"Current: Kotlin {kotlin}, AGP {agp}, Gradle {gradle}")

    header, rows = read_table()
    new_kotlin = kotlin
    row = None
    for version in sorted(maven_versions(KOTLIN_METADATA), key=parse_version, reverse=True):
        row = next((r for r in rows if contains(r[0], version)), None)
        if row is not None:
            new_kotlin = version
            break
    if row is None or parse_version(new_kotlin) < parse_version(kotlin):
        new_kotlin = kotlin
        row = next((r for r in rows if contains(r[0], kotlin)), None)
        if row is None:
            print(f"Kotlin {kotlin} isn't in the compatibility table, nothing to do.")
            return 0
    columns = dict(zip(header, row))

    new_gradle = newest(gradle_versions(), columns["Gradle"], gradle)
    new_agp = newest(maven_versions(AGP_METADATA), columns["Android Gradle plugin"], agp)
    print(f"Target: Kotlin {new_kotlin}, AGP {new_agp}, Gradle {new_gradle} (Xcode {columns['Xcode']})")

    changes = [
        (name, old, new) for name, old, new in (("Kotlin", kotlin, new_kotlin), ("Gradle", gradle, new_gradle), ("AGP", agp, new_agp))
        if old != new
    ]
    if not changes:
        print("Up to date.")
        return 0

    replace(CATALOG, r'(^kotlin = ")[^"]*(")', new_kotlin)
    replace(CATALOG, r'(^agp = ")[^"]*(")', new_agp)
    replace(WRAPPER, r"(distributions/gradle-)[\d.]+(-bin\.zip)", new_gradle)

    summary = ", ".join(f"{name} {new}" for name, _, new in changes)
    lines = "\n".join(f"- {name}: `{old}` → `{new}`" for name, old, new in changes)
    body = (
        f"Bumps the Kotlin toolchain together, to versions the "
        f"[compatibility table]({GUIDE}#version-compatibility) lists as working with each other "
        f"(Dependabot ignores these, see `.github/dependabot.yml`).\n\n{lines}\n\n"
        f"Kotlin {new_kotlin} is tested with Xcode {columns['Xcode']}: check the one used by the iOS runner.\n\n"
        "Other versions tied to Kotlin (KSP, Compose compiler plugins...) are still updated by Dependabot: check them "
        "if this fails to build.\n\n"
        "🤖 Opened by the `Update Kotlin toolchain` workflow."
    )
    output = os.environ.get("GITHUB_OUTPUT")
    if output:
        with open(output, "a", encoding="utf-8") as f:
            f.write(f"branch=toolchain/kotlin-{new_kotlin}-gradle-{new_gradle}-agp-{new_agp}\n")
            f.write(f"title=Update {summary}\n")
            f.write(f"body<<EOF\n{body}\nEOF\n")
    return 0


if __name__ == "__main__":
    sys.exit(main())
