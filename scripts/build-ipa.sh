#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
[[ $(uname -s) == Darwin ]] || { echo "Cần macOS và Xcode." >&2; exit 1; }
root="$PWD"
mkdir -p build/ipa
work=$(mktemp -d "$root/build/ipa-stage.XXXXXXXX")
spec=$(mktemp "$root/iosApp/sideload.XXXXXXXX")
trap 'rm -rf -- "$work"; rm -f -- "$spec" "$spec.yml"' EXIT

# Generate a separate spec without App Group entitlements for personal signing.
ruby -ryaml -e '
  spec = YAML.load_file("iosApp/project.yml")
  app = spec.fetch("targets").fetch("WeatherLunar")
  widget = spec.fetch("targets").fetch("WeatherLunarWidget")
  app.delete("preBuildScripts")
  spec["settings"]["base"].delete("WEATHER_GROUP")
  [app, widget].each do |target|
    settings = target.fetch("settings").fetch("base")
    settings.delete("CODE_SIGN_ENTITLEMENTS")
    settings["SWIFT_ACTIVE_COMPILATION_CONDITIONS"] = "$(inherited) GGG_SIDELOAD"
    settings["FRAMEWORK_SEARCH_PATHS"] = %q{$(inherited) "$(SRCROOT)/../shared/build/bin/iosArm64/releaseFramework"}
    settings["OTHER_LDFLAGS"] = "$(inherited) -framework Shared"
    props = target.fetch("info").fetch("properties")
    props.delete("WeatherAppGroup")
    props["CFBundleShortVersionString"] = "$(MARKETING_VERSION)"
    props["CFBundleVersion"] = "$(CURRENT_PROJECT_VERSION)"
  end
  widget["settings"]["base"]["SWIFT_ACTIVE_COMPILATION_CONDITIONS"] += " GGG_STANDALONE_WIDGET"
  widget["info"]["properties"]["NSWidgetWantsLocation"] = true
  puts YAML.dump(spec)
' > "$spec.yml"
(cd iosApp && xcodegen generate --spec "$spec.yml")
./gradlew :shared:linkReleaseFrameworkIosArm64 --max-workers=2 -Dorg.gradle.jvmargs="-Xmx4g -Dfile.encoding=UTF-8"
xcodebuild -project iosApp/iosApp.xcodeproj -scheme WeatherLunar -configuration Release \
  -destination 'generic/platform=iOS' -sdk iphoneos -derivedDataPath "$root/build/ios-device" \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" build

mkdir "$work/Payload"
app="$work/Payload/WeatherLunar.app"
ditto "$root/build/ios-device/Build/Products/Release-iphoneos/WeatherLunar.app" "$app"
widget="$app/PlugIns/WeatherLunarWidget.appex"
read_key() { /usr/libexec/PlistBuddy -c "Print :$2" "$1/Info.plist"; }
version=$(read_key "$app" CFBundleShortVersionString)
number=$(read_key "$app" CFBundleVersion)
[[ $version =~ ^[0-9]+(\.[0-9]+)+$ && $number =~ ^[0-9]+$ ]]
for bundle in "$app" "$widget"; do
  [[ $(read_key "$bundle" CFBundleShortVersionString) == "$version" ]]
  [[ $(read_key "$bundle" CFBundleVersion) == "$number" ]]
  [[ $(read_key "$bundle" DTPlatformName) == iphoneos ]]
  [[ ! -e "$bundle/embedded.mobileprovision" ]]
  if read_key "$bundle" WeatherAppGroup >/dev/null 2>&1; then exit 1; fi
  xcrun lipo "$bundle/$(read_key "$bundle" CFBundleExecutable)" -verify_arch arm64
done
[[ $(read_key "$widget" NSWidgetWantsLocation) == true ]]
name="GGG_V$version"
pack() {
  local output="$root/build/ipa/$1.ipa"
  (cd "$work" && /usr/bin/zip -qry "$work/$1.ipa" Payload)
  unzip -tq "$work/$1.ipa"
  mv "$work/$1.ipa" "$output"
  echo "$1.ipa (build $number)"
}
pack "$name"
mv "$app/PlugIns" "$work/PlugIns"
pack "$name-Lite"
if [[ -n ${GITHUB_STEP_SUMMARY:-} ]]; then
  printf 'GGG %s (%s) · iPhone arm64 · Sideloadly\n\n- %s.ipa\n- %s-Lite.ipa\n' "$version" "$number" "$name" "$name" >> "$GITHUB_STEP_SUMMARY"
fi
