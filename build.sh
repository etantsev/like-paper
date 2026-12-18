#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-/opt/android-sdk}
tools=$sdk/build-tools/35.0.0
api=$sdk/platforms/android-35/android.jar
mkdir -p build
work=$(mktemp -d build/run.XXXXXX)
mkdir "$work/app" "$work/tests"
"$tools/aapt2" compile --dir res -o "$work/res.zip"
"$tools/aapt2" link -I "$api" --manifest AndroidManifest.xml --java "$work/gen" -o "$work/base.apk" "$work/res.zip"
mapfile -t sources < <(find src "$work/gen" -name '*.java' | sort)
javac --release 11 -encoding UTF-8 -cp "$api" -d "$work/app" "${sources[@]}"
javac --release 11 -encoding UTF-8 -cp "$work/app:$api" -d "$work/tests" test/*.java
for test in Check FlowTest; do
  java -ea -cp "$work/tests:$work/app:$api" "ru.tantsev.likepaper.$test"
done
mapfile -t classes < <(find "$work/app" -name '*.class' | sort)
"$tools/d8" --lib "$api" --min-api 31 --output "$work" "${classes[@]}"
zip -qj "$work/base.apk" "$work"/classes*.dex LICENSE
"$tools/zipalign" -P 16 4 "$work/base.apk" "$work/aligned.apk"
if [[ ${1:-} == release || ( $# == 0 && -f .sign-release ) ]]; then
  keys="$HOME/.android-signing/etantsev-android"
  out=build/like-paper.apk
  "$tools/apksigner" sign --ks "$keys/etantsev-android.p12" --ks-key-alias etantsev-android \
    --ks-pass "file:$keys/store.pass" --out "$work/signed.apk" "$work/aligned.apk"
  fingerprint=$("$tools/apksigner" verify --print-certs "$work/signed.apk" | awk '/Signer #1 certificate SHA-256 digest:/ {print $NF}')
  [[ $fingerprint == ff29d0b8c6c8a12385b6a9418907d758dc7c1782e77a32de132bfa267e565e35 ]] || exit 1
elif [[ ${1:-debug} == debug ]]; then
  if [[ ! -f debug.jks ]]; then
    keytool -genkeypair -keystore debug.jks -storepass android -keypass android -alias debug -keyalg RSA -validity 3650 -dname 'CN=like-paper Debug'
  fi
  out=build/like-paper-debug.apk
  "$tools/apksigner" sign --ks debug.jks --ks-pass pass:android --out "$work/signed.apk" "$work/aligned.apk"
else
  echo 'Usage: bash build.sh [debug|release]' >&2; exit 2
fi
"$tools/apksigner" verify --verbose "$work/signed.apk"
python3 test/audit_apk.py "$work/signed.apk" "$tools/aapt"
"$tools/apksigner" verify --v4-signature-file "$work/signed.apk.idsig" "$work/signed.apk"
cp "$work/signed.apk.idsig" "$out.idsig"
cp "$work/signed.apk" "$out"
sha256sum "$out"
