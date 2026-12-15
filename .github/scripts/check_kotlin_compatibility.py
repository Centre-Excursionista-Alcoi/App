"""Checks the Gradle and Android Gradle plugin versions against the Kotlin Multiplatform compatibility table.

https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html#version-compatibility

Exits 1 (with GitHub error annotations) when the versions in the repository are outside what the table lists for the
Kotlin version. If the page can't be fetched or parsed, only a warning is emitted: that isn't the PR's fault.
Xcode isn't pinned in the repository (iOS is built on a self-hosted runner), so it is only reported.
"""
import html
import re
import sys
import urllib.request

GUIDE = "https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html"
CATALOG = "gradle/libs.versions.toml"
WRAPPER = "gradle/wrapper/gradle-wrapper.properties"


def warn(message):
    print(f"::warning title=Kotlin compatibility::{message}")


def error(message):
    print(f"::error title=Kotlin compatibility::{message}")


def parse_version(text):
    """Numeric part of a version as a tuple, so 2.5.0-Beta1 compares as 2.5.0 and 9.8 as 9.8.0."""
    numbers = tuple(int(n) for n in re.findall(r"\d+", re.match(r"[\d.]+", text.strip()).group(0)))
    return numbers + (0,) * (3 - len(numbers))


def parse_range(text):
    low, _, high = text.partition("–")
    return parse_version(low), parse_version(high or low)


def contains(range_text, version):
    low, high = parse_range(range_text)
    return low <= parse_version(version) <= high


def read_table():
    with urllib.request.urlopen(GUIDE, timeout=30) as response:
        page = response.read().decode("utf-8")
    for table in re.findall(r"<table.*?</table>", page, flags=re.S):
        rows = [
            [html.unescape(re.sub(r"<[^>]+>", "", cell)).strip() for cell in re.findall(r"<t[hd].*?</t[hd]>", row, flags=re.S)]
            for row in re.findall(r"<tr.*?</tr>", table, flags=re.S)
        ]
        if rows and rows[0][:1] == ["Kotlin Multiplatform plugin version"]:
            header, *body = rows
            return header, body
    raise ValueError("compatibility table not found")


def main():
    catalog = open(CATALOG, encoding="utf-8").read()
    kotlin = re.search(r'^kotlin = "(.*)"', catalog, flags=re.M).group(1)
    agp = re.search(r'^agp = "(.*)"', catalog, flags=re.M).group(1)
    gradle = re.search(r"gradle-([\d.]+)-", open(WRAPPER, encoding="utf-8").read()).group(1)
    print(f"Kotlin {kotlin}, AGP {agp}, Gradle {gradle}")

    try:
        header, rows = read_table()
        row = next((r for r in rows if contains(r[0], kotlin)), None)
    except Exception as e:
        warn(f"Couldn't read the compatibility table ({e}), check it by hand: {GUIDE}")
        return 0
    if row is None:
        warn(f"Kotlin {kotlin} isn't in the compatibility table yet: {GUIDE}")
        return 0
    columns = dict(zip(header, row))

    failed = False
    for name, version, column in (("Gradle", gradle, "Gradle"), ("Android Gradle plugin", agp, "Android Gradle plugin")):
        supported = columns[column]
        if contains(supported, version):
            print(f"{name} {version} is supported by Kotlin {kotlin} ({supported})")
        else:
            failed = True
            error(f"{name} {version} isn't supported by Kotlin {kotlin}, which supports {supported}. See {GUIDE}")
    print(f"::notice title=Kotlin compatibility::Kotlin {kotlin} is tested with Xcode {columns['Xcode']}: check the one used by the iOS runner.")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
