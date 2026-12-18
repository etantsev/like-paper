# like-paper 1.1.1

The APK bundles no external libraries. Shizuku is an optional, separately installed app, not distributed here. The MIT client implements a small subset of the [v13 IPC protocol](https://github.com/thedjchi/Shizuku-API/tree/37ebcd3e45edf1d68975c70dd199350b434161f7). The parcel name `moe.shizuku.api.BinderContainer` is required on the wire. Android SDK and JDK are build tools. Third-party material visible in documentation screenshots is not relicensed.

## Historical notices only — version 1.0.0

The following describes the old APK and build scripts at commit e6c83bb, not the current build. The license texts in `licenses/` are retained for that release.

like-paper bundles the components below. They are downloaded at build time by
`deps.sh` with pinned versions and SHA-256 checksums; full license texts are in
[`licenses/`](licenses/). This file is informational and does not replace the
license texts.

The like-paper application code itself is licensed under MIT (see `LICENSE`);
the bundled components remain under their respective licenses below.

| Component | Version | Upstream | License | Used for |
|---|---|---|---|---|
| libadb-android | 3.1.1 | https://github.com/MuntashirAkon/libadb-android | GPL-3.0-or-later **or** Apache-2.0 (used here under Apache-2.0) | On-device ADB pairing over Wi-Fi for one-time `WRITE_SECURE_SETTINGS` grant |
| spake2-java (`spake2-android`) | 2.2.1 | https://github.com/MuntashirAkon/spake2-java | LGPL-3.0 | SPAKE2 pairing used by libadb |
| Conscrypt (`conscrypt-android`) | 2.6.3 | https://github.com/google/conscrypt | Apache-2.0 | TLS provider for the ADB pairing connection |
| Bouncy Castle (`bcprov-jdk15to18`) | 1.81 | https://github.com/bcgit/bc-java | MIT | Cryptography fallback for pairing |

License texts included:

- `licenses/Apache-2.0.txt` — Apache License 2.0 (libadb-android, Conscrypt)
- `licenses/libadb-android-COPYING.txt` — upstream dual-license notice
- `licenses/spake2-java-LGPL-3.0.txt` — GNU LGPL 3.0 (spake2-java)
- `licenses/GPL-3.0.txt` — GNU GPL 3.0 (referenced by LGPL 3.0)
- `licenses/bouncycastle-MIT.txt` — Bouncy Castle MIT license

Notes for redistribution:

- **libadb-android** is dual-licensed. This project uses the Apache-2.0 option;
  keep the Apache-2.0 text and copyright/attribution notices when distributing.
- **spake2-java** is LGPL-3.0. Distributing an APK that embeds it requires the
  LGPL notice and license text, access to the corresponding source of the
  library, and the ability to replace/relink the library (for example by
  rebuilding from the pinned upstream source together with this project).
  The library is fetched from the pinned upstream version 2.2.1; replace
  `build/deps/spake.aar` with a modified build and rebuild the app with
  `LIKE_PAPER_SKIP_DEPS_VERIFY=1 bash build.sh` to relink. See
  [`AUDIT.md`](AUDIT.md) for the release review note.
- **Conscrypt** is Apache-2.0 and **Bouncy Castle** is MIT; retain their notices.
- No third-party code is redistributed inside the app source tree; all four
  components are fetched from their upstream sources at build time.

License facts were verified on 2026-12-18 from the upstream repositories and
the Maven POM for Conscrypt 2.6.3.
