#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-/opt/android-sdk}
tools=$sdk/build-tools/35.0.0
api=$sdk/platforms/android-35/android.jar
mkdir -p build
work=$(mktemp -d build/run.XXXXXX)
javac --release 11 -encoding UTF-8 -cp "$api" -d "$work" src/*.java test/*.java
java -cp "$work" ru.tantsev.vivobook.Check
"$tools/d8" --lib "$api" --min-api 30 --output "$work" "$work"/ru/tantsev/vivobook/{Main*,Paper,Texture,Grain,BookTile,Mono}.class
"$tools/aapt2" compile --dir res -o "$work/res.zip"
"$tools/aapt2" link -I "$api" --manifest AndroidManifest.xml -o "$work/base.apk" "$work/res.zip"
(cd "$work" && zip -q base.apk classes.dex)
"$tools/zipalign" 4 "$work/base.apk" "$work/aligned.apk"
if [[ ! -f debug.jks ]]; then
  keytool -genkeypair -keystore debug.jks -storepass android -keypass android -alias debug -keyalg RSA -validity 3650 -dname 'CN=Vivo Book Debug'
fi
"$tools/apksigner" sign --ks debug.jks --ks-pass pass:android --out build/VivoBook.apk "$work/aligned.apk"
"$tools/apksigner" verify --verbose build/VivoBook.apk
