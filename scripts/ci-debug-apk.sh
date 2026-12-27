#!/usr/bin/env bash
set -euo pipefail
umask 077
[[ $GITHUB_REF == refs/heads/main ]] || exit 1
shopt -s nullglob
files=(app/build/outputs/installers/release/GWeather_V*-unsigned.apk)
[[ ${#files[@]} == 1 ]] || { echo "::error::Expected one unsigned release APK"; exit 1; }
apk=${files[0]}
tools="$ANDROID_HOME/build-tools/34.0.0"
store=$(mktemp "$RUNNER_TEMP/ggg-debug.XXXXXXXX")
trap 'rm -f -- "$store"' EXIT
printf '%s' "$GGG_DEBUG_KEYSTORE_BASE64" | tr -d '[:space:]' | base64 --decode > "$store"
unset GGG_DEBUG_KEYSTORE_BASE64
# Only the debug alias uses the standard Android debug password.
name=${apk##*/}
output="$RUNNER_TEMP/${name%-unsigned.apk}.apk"
"$tools/apksigner" sign --ks "$store" --ks-key-alias androiddebugkey \
  --ks-pass pass:android --key-pass pass:android --v4-signing-enabled false --out "$output" "$apk"
certificate=$("$tools/apksigner" verify --print-certs "$output" |
  sed -n 's/^Signer #1 certificate SHA-256 digest: //p')
if [[ ! $certificate =~ ^[a-fA-F0-9]{64}$ || ${certificate,,} != ${GGG_DEBUG_CERT_SHA256,,} ]]; then
  echo "::error::Unexpected GWeather debug signing certificate"
  exit 1
fi
info=$("$tools/aapt" dump badging "$output" | sed -n '1p')
[[ $info == "package: name='com.gggnet.gweather' "* ]] || exit 1
echo "path=$output" >> "$GITHUB_OUTPUT"
printf '### %s (Release, existing upgrade key)\n\n%s\n' "${output##*/}" "$info" >> "$GITHUB_STEP_SUMMARY"
echo "$info"
