#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ $(uname -s) != Darwin ]]; then
    echo 'Cần macOS có Xcode, iOS Simulator và XcodeGen.' >&2
    exit 1
fi
(cd iosApp && xcodegen generate)
device=$(xcrun simctl list devices available -j | python3 -c '
import json,sys
for key,devices in reversed(list(json.load(sys.stdin)["devices"].items())):
    if "iOS" in key:
        for device in devices:
            if device["name"].startswith("iPhone"):
                print(device["udid"])
                sys.exit(0)
sys.exit("Install an iPhone Simulator runtime in Xcode.")')
if [[ $(uname -m) == arm64 ]]; then
    ./gradlew :shared:iosSimulatorArm64Test
else
    ./gradlew :shared:iosX64Test
fi
args=(-project iosApp/iosApp.xcodeproj -scheme WeatherLunar -configuration Debug -derivedDataPath "$PWD/build/ios")
xcodebuild "${args[@]}" -destination "platform=iOS Simulator,id=$device" test
app="$PWD/build/ios/Build/Products/Debug-iphonesimulator/WeatherLunar.app"
test -d "$app/PlugIns/WeatherLunarWidget.appex"
ditto -c -k --keepParent "$app" "$PWD/build/ios/WeatherLunar-simulator.zip"
xcodebuild "${args[@]}" -destination 'generic/platform=iOS' CODE_SIGNING_ALLOWED=NO build
