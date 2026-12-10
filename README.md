# InsDRV

An Android Instagram media archiver derived from [InstaLoaderApp Plus](https://github.com/ospavel/InstaLoaderAppPlus).

## Planned direction

InsDRV will retain the upstream Android/Instaloader foundation while adding:

- A selectable account watchlist for story collection.
- Periodic, best-effort story checks using Android background scheduling.
- Account/date-based archive folders in Google Drive.
- Duplicate protection using Instagram media identifiers and SHA-256.
- Direct/streamed upload where practical, with temporary local storage only when required.
- Upload verification before temporary data is removed.
- Clear status, retry, and error history.

## Important constraints

- Android scheduled work is not an exact hourly timer; Doze, battery restrictions, force-stop, and network availability can delay work.
- Instagram access uses unofficial interfaces through Instaloader and may be rate-limited or restricted. InsDRV will use conservative retry behavior and will not attempt to bypass access controls.
- Media will only be collected from accounts and content the signed-in user is permitted to access.
- Google OAuth client secrets and access tokens must never be committed to this repository or embedded in the APK.

## Upstream and license

This project is based on InstaLoaderApp Plus by `ospavel`.

The upstream project is licensed under GPL-3.0. InsDRV will preserve the license and upstream attribution. See [LICENSE](LICENSE).

Upstream source: https://github.com/ospavel/InstaLoaderAppPlus
