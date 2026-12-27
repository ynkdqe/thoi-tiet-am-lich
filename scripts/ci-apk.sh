#!/usr/bin/env bash
set -euo pipefail
umask 077

fail() { echo "::error::$1" >&2; exit 1; }

missing=()
for name in RELEASE_KEYSTORE_BASE64 RELEASE_STORE_PASSWORD RELEASE_KEY_ALIAS RELEASE_KEY_PASSWORD; do
  [[ -n "${!name:-}" ]] || missing+=("$name")
done
case ${#missing[@]} in
  4) mode=unsigned ;;
  0) mode=signed ;;
  *) fail "Incomplete release signing configuration. Missing: ${missing[*]}" ;;
esac

if [[ $mode == signed ]]; then
  store=$(mktemp "$RUNNER_TEMP/ggg.XXXXXXXX")
  trap 'rm -f -- "$store"' EXIT
  printf '%s' "$RELEASE_KEYSTORE_BASE64" | tr -d '[:space:]' | base64 --decode > "$store" ||
    fail "Invalid RELEASE_KEYSTORE_BASE64"
  [[ -s $store ]] || fail "Empty release keystore"
  keytool -list -keystore "$store" -storepass:env RELEASE_STORE_PASSWORD -alias "$RELEASE_KEY_ALIAS" >/dev/null 2>&1 ||
    fail "Check the release keystore, store password and key alias"
fi

case "$1" in
  check)
    echo "mode=$mode" >> "$GITHUB_OUTPUT"
    if [[ $mode == unsigned ]]; then
      echo "::warning::Release signing secrets are absent. The release artifact will be unsigned."
    fi
    ;;
  package)
    [[ $mode == "$2" ]] || fail "Signing configuration changed"
    shopt -s nullglob
    files=(app/build/outputs/installers/release/GWeather_V*-unsigned.apk)
    [[ ${#files[@]} == 1 ]] || fail "Expected one unsigned release APK"
    apk=${files[0]}
    tools="$ANDROID_HOME/build-tools/34.0.0"
    if [[ $mode == signed ]]; then
      signed="${apk%-unsigned.apk}.apk"
      "$tools/apksigner" sign --ks "$store" --ks-key-alias "$RELEASE_KEY_ALIAS" \
        --ks-pass env:RELEASE_STORE_PASSWORD --key-pass env:RELEASE_KEY_PASSWORD \
        --out "$signed" "$apk"
      "$tools/apksigner" verify "$signed"
      apk=$signed
    fi
    info=$("$tools/aapt" dump badging "$apk" | sed -n '1p')
    [[ $info == "package: name='com.gggnet.gweather' "* ]] || fail "Unexpected package"
    echo "path=$apk" >> "$GITHUB_OUTPUT"
    printf '### %s (%s)\n\n%s\n' "${apk##*/}" "$mode" "$info" >> "$GITHUB_STEP_SUMMARY"
    echo "$info"
    ;;
  *) fail "Expected check or package" ;;
esac
