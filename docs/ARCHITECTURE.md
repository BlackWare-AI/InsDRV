# InsDRV architecture and delivery plan

## Current baseline

InsDRV starts from [InstaLoaderApp Plus](https://github.com/ospavel/InstaLoaderAppPlus), retaining its GPL-3.0 license and attribution. The initial fork keeps Jetpack Compose, Chaquopy, the encrypted Instagram browser-session store, the Instaloader engine, and the existing foreground downloader.

- Application ID: `com.blackware.insdrv`
- Android namespace: `com.alphacorp.instaloader` (retained temporarily to avoid an unnecessary mass package refactor)
- Version: `0.1.0` / versionCode `1`
- Instaloader baseline: `4.15.4`

## Required product behavior

1. User chooses the Instagram accounts to monitor.
2. The app checks those accounts periodically and collects every accessible active story photo/video, without content filtering.
3. Each item is recorded under an account and the story's publication date.
4. Media is sent to the chosen Google Drive root folder, ideally by streaming the media response into a Drive resumable-upload session.
5. A story ID ledger prevents repeat uploads. SHA-256 is calculated as bytes pass through the upload stream and stored as Drive app metadata.
6. Local bytes are removed only after Drive confirms completion and the uploaded object is verified. A failed or uncertain transfer must never trigger cleanup.

Expected Drive layout:

```text
STORY_ARCHIVE/
  username/
    YYYY-MM-DD/
      story_<media-id>.<ext>
```

## Instagram access boundary

The upstream downloader already uses Instaloader and supports story downloads for an authenticated session. Its current implementation writes media to a local file through `loader.context.write_raw`; that hook is the integration point to replace with a bounded-memory Drive streaming writer.

Collection is not the same as opening the Instagram story viewer. InsDRV must not automate fake views, mutate read/view state, or bypass private-account permissions. It can only retrieve stories that the authenticated account is allowed to access. Instagram may change or restrict its unofficial interfaces.

## Background execution

Use AndroidX WorkManager for deferrable periodic scans with network constraints and unique work. A one-hour period is a target, not an exact timer: Android may delay it because of Doze, battery policy, lack of network, force-stop, or system scheduling. Workers must be idempotent and persist progress so interrupted work can safely resume.

## Google Drive

- Use Android Google Identity authorization for the narrow `drive.file` scope.
- Never embed a Web OAuth client secret, refresh token, access token, or signing key in source code or the APK.
- Store tokens using Android Keystore-backed encrypted storage.
- Create/find the archive root, account folders, and date folders using Drive API v3.
- Use resumable upload, source media IDs, SHA-256, and Drive `appProperties` for duplicate protection and integrity checks.
- Retain the original media stream or a recoverable upload state until the server confirms successful upload.

## Milestones

### M0 — Fork baseline
- [x] Import the upstream Android source.
- [x] Preserve GPL-3.0 and upstream attribution.
- [x] Set InsDRV application ID, app label, and version.
- [x] Remove Python bytecode caches and checked-in release metadata.
- [x] Verify a clean debug build and unit tests in CI (run 48627424137).

### M1 — Watchlist and scheduler
- [x] Persistent selected-account list.
- [x] Account enable/disable.
- [x] Unique WorkManager job with one-hour target interval and network constraint.
- [x] Immediate scan action.
- [x] User-triggered followee discovery, profile metadata persistence, per-account scan state, last scan time, and error history.
- [ ] Render profile photos/privacy labels and global next-run status.

### M2 — Story collector
- [x] Enumerate active story items for selected accounts with the authenticated session.
- [x] Record media IDs, owner IDs, timestamps, media type, and private staging path.
- [x] Prevent duplicate collection using owner ID + media ID.
- [x] Calculate and persist SHA-256 for staged media.
- [x] Serialize manual and periodic scans with an in-process mutex.
- [x] Add unit tests for story identity and chunked SHA-256 helper (CI validation pending).
- [x] Add per-account result visibility and account-isolated scan persistence.
- [ ] Add durable per-account throttling and bounded retry classification.

### M3 — Google Drive
- [ ] Obtain/configure the Android OAuth client for this app (package name and signing-certificate SHA-1 must be registered in the user's Google Cloud project).
- [ ] Google authorization flow and encrypted token store.
- [ ] Root/account/date folder resolver.
- [ ] Resumable upload stream with bounded memory.
- [ ] SHA-256 and remote metadata verification.
- [ ] Delete temporary local bytes only after verified upload.

### M4 — Validation
- [ ] Build and unit tests.
- [ ] Test session expiry, network loss, upload interruption, duplicate scans, reboot, and force-stop.
- [ ] Device test on Android 14+ before claiming reliable background operation.

## Security and repository hygiene

Do not commit OAuth secrets, tokens, cookies, personal session files, signing material, generated APKs, local build output, or Python `__pycache__`. Report test results truthfully; a CI build is not a device test.
