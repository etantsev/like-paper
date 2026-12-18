#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-/opt/android-sdk}
tools=$sdk/build-tools/35.0.0
api=$sdk/platforms/android-35/android.jar
mkdir -p build
work=$(mktemp -d build/run.XXXXXX)
bash deps.sh "$work"
"$tools/aapt2" compile --dir res -o "$work/res.zip"
"$tools/aapt2" link -I "$api" --manifest AndroidManifest.xml --java "$work/gen" -o "$work/base.apk" "$work/res.zip"
mapfile -t sources < <(find src test "$work/gen" -name '*.java' | sort)
javac --release 11 -encoding UTF-8 -cp "$api:build/deps/*" -d "$work" "${sources[@]}"
java -cp "$work:$api:build/deps/*" ru.tantsev.likepaper.Check
java -ea -cp "$work:$api:build/deps/*" ru.tantsev.likepaper.FlowTest
mapfile -t classes < <(find "$work/ru/tantsev/likepaper" -name '*.class' | sort)
"$tools/d8" --lib "$api" --min-api 31 --output "$work" "${classes[@]}" build/deps/{adb,bc,spake,tls}.jar
(cd "$work" && zip -q base.apk classes*.dex && zip -0q base.apk lib/*/*.so)
"$tools/zipalign" -P 16 4 "$work/base.apk" "$work/aligned.apk"
if [[ -f keystore.properties ]]; then
  # shellcheck disable=SC1091
  source keystore.properties
  out=build/like-paper.apk
  "$tools/apksigner" sign --ks "$RELEASE_KEYSTORE" --ks-key-alias "$RELEASE_KEY_ALIAS" \
    --ks-pass "pass:$RELEASE_STORE_PASS" --key-pass "pass:$RELEASE_KEY_PASS" \
    --out "$out" "$work/aligned.apk"
else
  if [[ ! -f debug.jks ]]; then
    keytool -genkeypair -keystore debug.jks -storepass android -keypass android -alias debug -keyalg RSA -validity 3650 -dname 'CN=like-paper Debug'
  fi
  out=build/like-paper.apk
  "$tools/apksigner" sign --ks debug.jks --ks-pass pass:android --out "$out" "$work/aligned.apk"
fi
"$tools/apksigner" verify --verbose "$out"
