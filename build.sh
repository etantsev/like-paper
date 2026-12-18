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
if [[ -f keystore.properties ]]; then
  set +x
  # shellcheck disable=SC1091
  source keystore.properties
  out=build/like-paper.apk
  printf '%s\n' "$RELEASE_STORE_PASS" "$RELEASE_KEY_PASS" | \
    "$tools/apksigner" sign --ks "$RELEASE_KEYSTORE" --ks-key-alias "$RELEASE_KEY_ALIAS" \
      --ks-pass stdin --key-pass stdin --out "$out" "$work/aligned.apk"
else
  if [[ ! -f debug.jks ]]; then
    keytool -genkeypair -keystore debug.jks -storepass android -keypass android -alias debug -keyalg RSA -validity 3650 -dname 'CN=like-paper Debug'
  fi
  out=build/like-paper-debug.apk
  "$tools/apksigner" sign --ks debug.jks --ks-pass pass:android --out "$out" "$work/aligned.apk"
fi
"$tools/apksigner" verify --verbose "$out"
sha256sum "$out"
