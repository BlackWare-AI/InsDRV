# InsDRV

Android Instagram media archiver by BlackWare AI, derived from [InstaLoaderApp Plus](https://github.com/ospavel/InstaLoaderAppPlus).

The initial implementation retains the upstream Android application, Jetpack Compose interface, Chaquopy bridge, encrypted Instagram session storage, and Instaloader download engine. The original GPL-3.0 license and upstream attribution are preserved.

## Planned features

- User-selected account watchlist for story collection.
- Best-effort scheduled checks using Android background work.
- Account-name and date-based Google Drive archive structure.
- Duplicate protection using source media identifiers and SHA-256.
- Resumable upload where supported, with verification before temporary local cleanup.
- Retry queue, run history, and clear failure status.

## Constraints

- Android scheduling is best-effort; device idle mode, battery policy, force-stop, and connectivity can delay or stop background work.
- Instagram access is unofficial and may be rate-limited or restricted. The app uses conservative retry behavior and does not bypass access controls.
- The app must only access media the signed-in user is authorized to view.
- Google OAuth secrets, access tokens, signing keys, and local keystore files must never be committed or embedded in the APK.

## Upstream license

Based on InstaLoaderApp Plus by ospavel. Licensed under GPL-3.0; see [LICENSE](LICENSE).
