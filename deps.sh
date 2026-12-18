#!/usr/bin/env bash
set -eu
mkdir -p build/deps "$1/lib"
out=$(realpath "$1/lib")
cd build/deps
verify=1
if [[ "${LIKE_PAPER_SKIP_DEPS_VERIFY:-}" == "1" ]]; then verify=0; fi
fetch() {
  if [[ ! -s $1 ]]; then curl -fLsS "$2" -o "$1"; fi
  if [[ $verify == 1 ]]; then
    echo "$3  $1" | sha256sum -c -
  else
    echo "WARNING: checksum skipped for $1 (LIKE_PAPER_SKIP_DEPS_VERIFY=1)"
  fi
}
jit=https://jitpack.io/com/github/MuntashirAkon
central=https://repo.maven.apache.org/maven2/org
fetch adb.aar "$jit/libadb-android/3.1.1/libadb-android-3.1.1.aar" e6fcb495a20a507ca4a125afc9c554e838a84b3a15fbcc29f7deafd0f88bbb58
fetch spake.aar "$jit/spake2-java/spake2-android/2.2.1/spake2-android-2.2.1.aar" 8798fb6c04b5d53a6307ed9481e9afe563227abd4e8b9e917c8514fa850071bb
fetch tls.aar "$central/conscrypt/conscrypt-android/2.6.3/conscrypt-android-2.6.3.aar" dcfbda8f3a5e01e0b06263e1b969dfa7d6dd389c8b54e5c08be11cddf2f43edf
fetch bc.jar "$central/bouncycastle/bcprov-jdk15to18/1.81/bcprov-jdk15to18-1.81.jar" 0ef9c4d9536719aaa1c92a7c694d87981fa9d4d64dd9479cc322a08aebbc651e
for dep in adb spake tls; do unzip -p "$dep.aar" classes.jar > "$dep.jar"; done
for abi in arm64-v8a armeabi-v7a x86 x86_64; do
  mkdir -p "$out/$abi"
  for dep in tls spake; do unzip -joq "$dep.aar" "jni/$abi/*.so" -d "$out/$abi"; done
done
