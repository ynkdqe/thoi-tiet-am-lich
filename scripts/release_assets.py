"""Validate the three artifacts against the build commit before publication."""
import os
from pathlib import Path
import plistlib
import re
import subprocess
import zipfile


def run(*args):
    return subprocess.check_output(args, text=True, encoding="utf-8").strip()


def require(condition, message):
    if not condition:
        raise ValueError(message)


def check_ipa(path, version, build, lite):
    root = "Payload/WeatherLunar.app/"
    widget = root + "PlugIns/WeatherLunarWidget.appex/"
    with zipfile.ZipFile(path) as archive:
        require(archive.testzip() is None, "Corrupt IPA")
        plugins = [p for p in archive.namelist() if p.startswith(root + "PlugIns/")]
        require(bool(plugins) != lite, "Wrong widget variant")
        for folder in ([root] if lite else [root, widget]):
            info = plistlib.loads(archive.read(folder + "Info.plist"))
            require(info["CFBundleShortVersionString"] == version and info["CFBundleVersion"] == build,
                    "Mismatched iOS version or build")
            expected_id = "com.gggnet.gweather" + (".Widget" if folder == widget else "")
            require(info["CFBundleIdentifier"] == expected_id and info["CFBundleDisplayName"] == "GWeather",
                    "Unexpected GWeather bundle identifier or display name")
            require(info["DTPlatformName"] == "iphoneos", "Simulator IPA")
            require("WeatherAppGroup" not in info, "Unexpected App Group")
            if folder == widget:
                require(info["NSWidgetWantsLocation"] is True, "Missing location permission")
            with archive.open(folder + info["CFBundleExecutable"]) as binary:
                require(binary.read(8) == bytes.fromhex("cffaedfe0c000001"), "Expected arm64 executable")


def prepare(directory, tools, target, mode):
    android = run("git", "show", target + ":app/build.gradle.kts")
    ios = run("git", "show", target + ":iosApp/project.yml")
    version = re.search(r'versionName\s*=\s*"(\d+(?:\.\d+)+)"', android)[1]
    ios_version = re.search(r'MARKETING_VERSION:\s*"(\d+(?:\.\d+)+)"', ios)[1]
    ios_build = re.search(r'CURRENT_PROJECT_VERSION:\s*"(\d+)"', ios)[1]
    apk = directory / "android" / f"GWeather_V{version}.apk"
    ipa = directory / "ios" / f"GWeather_V{ios_version}.ipa"
    lite = ipa.with_name(ipa.stem + "-Lite.ipa")
    for file in (apk, ipa, lite):
        require(file.is_file() and not file.is_symlink(), f"Missing {file.name}")
    require(mode in ("debug", "signed"), "Invalid APK mode")
    signer = tools / ("apksigner.bat" if os.name == "nt" else "apksigner")
    result = run(signer, "verify", "--print-certs", apk)
    if mode == "debug":
        digest = re.search(r"Signer #1 certificate SHA-256 digest: ([a-fA-F0-9]{64})", result)
        require(digest and digest[1].lower() == os.environ["DEBUG_CERT"].lower(),
                "Debug signing certificate changed")
    metadata = run(tools / "aapt", "dump", "badging", apk)
    package = re.match(r"package: name='com\.gggnet\.gweather' versionCode='(\d+)' versionName='([^']+)'", metadata)
    require(package and package[2] == version, "Unexpected Android package or version")
    require("application-label:'GWeather'" in metadata.splitlines(), "Unexpected Android display name")
    require(("application-debuggable" in metadata.splitlines()) == (mode == "debug"), "Wrong APK type")
    for file in (ipa, lite):
        check_ipa(file, ios_version, ios_build, file == lite)

    android_changed = os.environ["ANDROID"] == "true"
    ios_changed = os.environ["IOS"] == "true"
    tag = "v" + version if android_changed else "ios-v" + ios_version
    start = "refs/tags/" + os.environ["PREVIOUS"] + ".."
    android_status = "mới" if android_changed else "giữ nguyên"
    ios_status = "mới" if ios_changed else "giữ nguyên"
    changes = run("git", "log", "--no-merges", "-n", "20", "--format=- %s (%h)", start + target)
    variant = "Debug đã ký, chỉ dùng nội bộ" if mode == "debug" else "Release đã ký"
    notes = f"""## Android {version} (build {package[1]}) · {android_status}

- `{apk.name}` — {variant}. Tải APK để cài trực tiếp.

## iOS {ios_version} (build {ios_build}) · {ios_status}

Dùng Sideloadly để ký và cài một trong hai bản trên iPhone chạy iOS 16 trở lên.

- `{ipa.name}` — Có widget. Cấp quyền vị trí cho GWeather và widget để xem thời tiết và AQI.
- `{lite.name}` — Không có widget. Dùng nếu gặp lỗi ký phần mở rộng.

## Thay đổi gần đây

{changes}
"""
    (directory / "notes.md").write_text(notes, encoding="utf-8")
    return dict(TAG=tag, APK=apk.name, IPA=ipa.name, LITE=lite.name)


if __name__ == "__main__":
    assets = prepare(Path(os.environ["RUNNER_TEMP"]), Path(os.environ["ANDROID_HOME"]) / "build-tools/34.0.0",
                     os.environ["TARGET"], os.environ["MODE"])
    with open(os.environ["GITHUB_ENV"], "a", encoding="utf-8") as env:
        for name, value in assets.items():
            print(f"{name}={value}", file=env)
