"""Choose builds by comparing the source versions to the last published commit."""
import os
import re
import subprocess


def git(*args):
    return subprocess.check_output(["git", *args], text=True, encoding="utf-8").strip()


def version(text, legacy=False):
    number = r"(?:0|[1-9][0-9]*)"
    if legacy and text == "1.1":
        text = "1.1.0"
    if not re.fullmatch(rf"{number}\.{number}\.{number}", text):
        raise ValueError(f"Expected MAJOR.MINOR.PATCH, got {text}")
    return tuple(map(int, text.split(".")))


def read_versions(ref):
    apk = git("show", ref + ":app/build.gradle.kts")
    ipa = git("show", ref + ":iosApp/project.yml")
    return {
        "android": (re.search(r'versionName\s*=\s*"([^"]+)"', apk)[1],
                    int(re.search(r'versionCode\s*=\s*(\d+)', apk)[1])),
        "ios": (re.search(r'MARKETING_VERSION:\s*"([^"]+)"', ipa)[1],
                int(re.search(r'CURRENT_PROJECT_VERSION:\s*"(\d+)"', ipa)[1])),
    }


def select(previous, current, requested, message):
    if requested == "auto":
        keys = re.findall(r"\[ci:([^\]]+)\]", message.lower())
        if len(keys) > 1:
            raise ValueError("Use only one [ci:...] key")
        requested = keys[0] if keys else "auto"
    if requested not in ("auto", "android", "ios", "both"):
        raise ValueError("Use android, ios, both or auto")
    builds = set()
    for platform, (name, build) in current.items():
        old_name, old_build = previous[platform]
        if (name, build) == (old_name, old_build):
            continue
        major, minor, patch = version(old_name, legacy=True)
        valid = {(major + 1, 0, 0), (major, minor + 1, 0), (major, minor, patch + 1)}
        if version(name) not in valid or build <= old_build:
            raise ValueError(f"{platform}: bump major, minor or patch and increase the build number")
        builds.add(platform)
    expected = set(current) if requested == "both" else {requested}
    if requested != "auto" and builds != expected:
        raise ValueError(f"Requested {requested}, but versions changed for {sorted(builds)}")
    return builds


def requires_version(path):
    return not path.endswith(".md") and not path.startswith(("iosApp/Tests/", "iosApp/UITests/"))


if __name__ == "__main__":
    tag = os.environ["PREVIOUS"]
    if not re.fullmatch(r"(?:ios-)?v\d+\.\d+(?:\.\d+)?", tag):
        raise ValueError("Unexpected previous release tag")
    ref = "refs/tags/" + tag
    subprocess.run(["git", "merge-base", "--is-ancestor", ref, "HEAD"], check=True)
    builds = select(read_versions(ref), read_versions("HEAD"), os.environ.get("PLATFORM") or "auto",
                    git("log", "-1", "--format=%s"))
    if not builds:
        changed = git("diff", "--no-renames", "--name-only", ref, "HEAD", "--", "app/src", "iosApp", "shared/src")
        if any(requires_version(path) for path in changed.splitlines()):
            raise ValueError("App changes without a version bump")
    print("Build:", sorted(builds))
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        for platform in ("android", "ios"):
            print(f"{platform}={str(platform in builds).lower()}", file=output)
        print(f"previous={tag}", file=output)
