# Release audit — like-paper 1.1.1

- Version code 12. On Vivo V2515 with Shizuku 13.7.0-thedjchi already authorized, verified revocation and re-grant through the UI, grayscale activation and recovery (mode/enabled: null/0 → 0/1 → null/0). Input dispatcher reported a non-touchable overlay at alpha 0.799805.
- JVM checks cover legacy grain hashes, window opacity compensation and timer calculations. Build checks APK contents; an injected native library in a test copy was rejected.
- Not covered by this device run: first Shizuku authorization/denial, stopped or absent manager, actual reboot, other vendors. Earlier audit records below refer to their respective releases.

## Release audit — like-paper 1.1.0

- Package `ru.tantsev.likepaper`, versionCode 11. No embedded ADB, network permissions, external SDK or native libraries. `LICENSE` is in the APK. Build and JVM checks passed, v3 signing verified.
- Optional Shizuku v13 provider accepts delivery from shell/root only. Only explicit user action requests authorization for a fixed `pm grant` for this app. Success is checked against Android permission state. `WRITE_SECURE_SETTINGS` persists independently of Shizuku.
- Checked the signed APK: MIT text matches `LICENSE`, no native libraries, test classes, `INTERNET`, `ACCESS_NETWORK_STATE` or `QUERY_ALL_PACKAGES`. A clean checkout without signing credentials also builds a separate debug APK. Release passwords are passed on stdin; the local signing configuration is trusted shell code.
- Device checks pending: no Shizuku → release link, installed/stopped → open manager, running → deny/retry/allow, existing grant → no prompt, grayscale on/off after stopping Shizuku, restoration of prior color correction. Also retest per-app profiles and overlay on another device.

---

Historical record below applies only to version 1.0.0 (e6c83bb). Its license texts were in the repository, not inside the APK.

# Release audit — like-paper 1.0.0 (2026-12-18)

## 1. Texture provenance

- `src/Grain.java`, `src/Texture.java` and `src/Profiles.java` are an
  independent, hand-written Java implementation for like-paper. No Vivo
  firmware code, decompiled classes, resources, or binaries are included in
  the repository or the APK. `git ls-files` confirms the source tree contains
  only plain Java, XML resources and build/test scripts.
- The research notes in `README.md` describe the observed behaviour of the
  stock Vivo effect (row-order random luminance and level-based alpha). The
  shipped implementation is not a copy of that code: it uses its own seeded
  lattice/noise generator, bilinear grain sizing (1–5), colour tint, warmth
  and strength blending, and independent profile presets.
- Vivo firmware and decompiled output were used only as read-only reference
  during earlier research; nothing from them is bundled.
- The README wording has been aligned so it does not claim that proprietary
  code is redistributed.

## 2. Permissions and safety

- `SYSTEM_ALERT_WINDOW` — user-granted overlay required for the effect.
- `PACKAGE_USAGE_STATS` — optional, only for per-app automatic profiles.
- `WRITE_SECURE_SETTINGS` — optional, only for automatic grayscale; granted
  via the in-app local ADB pairing flow (libadb-android) or `wifi-setup.sh`.
- `FOREGROUND_SERVICE_SPECIAL_USE`, notifications, boot receiver — overlay
  lifecycle, timer and restore after reboot.
- Network is used only for the local loopback ADB pairing session; the app
  has no analytics, ads or remote telemetry.
- Mono/grayscale state is restored when reading is turned off or the process
  restarts; the settings page warns about emergency-exit recovery.

## 3. Third-party dependencies (SBOM)

| Component | Version | License | Source | SHA-256 of downloaded artifact |
|---|---|---|---|---|
| libadb-android | 3.1.1 | GPL-3.0-or-later or Apache-2.0 (Apache-2.0 selected) | JitPack `com.github.MuntashirAkon/libadb-android` | `e6fcb495a20a507ca4a125afc9c554e838a84b3a15fbcc29f7deafd0f88bbb58` |
| spake2-android | 2.2.1 | LGPL-3.0 | JitPack `com.github.MuntashirAkon/spake2-java` | `8798fb6c04b5d53a6307ed9481e9afe563227abd4e8b9e917c8514fa850071bb` |
| conscrypt-android | 2.6.3 | Apache-2.0 | Maven Central | `dcfbda8f3a5e01e0b06263e1b969dfa7d6dd389c8b54e5c08be11cddf2f43edf` |
| bcprov-jdk15to18 | 1.81 | MIT | Maven Central | `0ef9c4d9536719aaa1c92a7c694d87981fa9d4d64dd9479cc322a08aebbc651e` |

Full texts and attribution are in `licenses/` and `THIRD_PARTY_NOTICES.md`.
License sources checked on 2026-12-18: libadb-android `COPYING` (dual license),
spake2-java `LICENSE` (LGPL-3.0), Conscrypt 2.6.3 Maven POM (Apache-2.0),
Bouncy Castle `LICENSE.md` (MIT).

### Release review note on LGPL-3.0

The project code is MIT-licensed (`LICENSE`). libadb-android is used under
Apache-2.0, but its transitive dependency spake2-java is LGPL-3.0 and is
bundled into the APK (`spake.jar` plus its native libraries for four ABIs).
Before publishing binaries to a wider audience, confirm LGPL-3.0 compliance:
ship the LGPL/GPL texts (done), retain notices (`THIRD_PARTY_NOTICES.md` and
`licenses/`), provide access to the library's corresponding source (pinned
upstream version 2.2.1 at https://github.com/MuntashirAkon/spake2-java), and
make it possible to rebuild/relink the app with a modified library. The
repository is source-based and `deps.sh` uses pinned URLs, so replacing
`build/deps/spake.aar` with a rebuilt AAR and running
`LIKE_PAPER_SKIP_DEPS_VERIFY=1 bash build.sh` is possible. If a distribution channel requires stricter separation, replace the
SPAKE2 pairing path or publish the app source alongside releases.

## 4. Build and artifact checks

- `bash build.sh` runs `Check` (grain generator + profile clamping) and
  `FlowTest` (onboarding transitions), then d8/zipalign/apksigner.
- Output: `build/like-paper.apk` (package `ru.tantsev.likepaper`, versionName
  `1.0.0`, versionCode `10`, minSdk 31, targetSdk 35).
- Signing: local release key `release.jks` + `keystore.properties`, both
  git-ignored; never publish them. The build falls back to `debug.jks` only
  when `keystore.properties` is absent.
- APK verification: `apksigner verify --print-certs` — verified using v3
  scheme, one signer (the local release key).
- On-device check on Vivo X300 (OriginOS 7, Android 15, 1216×2640): APK
  1.0.0 installed, onboarding, overlay over Chrome, scroll pass-through,
  timer, both Quick Settings tiles, profile cycling, light/dark themes and
  EN/RU verified. `docs/preview-*.png` are synthetic previews generated by
  `test/preview.py` from the same grain model; `docs/device-comparison.png`
  is a real device screenshot. Device testing found and fixed a stale
  profile-chip highlight after changing the profile from the Quick Settings
  tile (`src/Main.java`, `shownProfile` in `profilesRow()`/`update()`).

## 5. Open items before public release

1. On-device smoke test on at least one other Android 12–15 device;
   per-app profiles and automatic B&W pairing are not yet tested on device.
2. Ensure the chosen distribution channel satisfies LGPL-3.0 for bundled
   spake2-java (notices, corresponding source access, relinking/rebuild
   instructions), or replace the in-app ADB pairing path.
3. Rotate/keep the release signing key outside the repository and back it up
   securely; it is the update identity for future versions.
