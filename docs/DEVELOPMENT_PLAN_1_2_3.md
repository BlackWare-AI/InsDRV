# InsDRV development plan — workstreams 1, 2 and 3

This plan translates the requested behavior into three independently testable Android workstreams. It is based on the current InsDRV source tree and the Instaloader 4.15.4 API included by the project.

## 1 — Account manager

### Product goal
Let the user select only the Instagram accounts whose active stories InsDRV should collect. Each account has a stable identity, username, optional profile photo, enabled/disabled state, and last scan result.

### Current implementation
- [x] Add account manually by username.
- [x] Enable/disable an account.
- [x] Remove an account.
- [x] Persist the list locally.
- [x] Load the signed-in user's followees on explicit request (first 300 accounts).
- [x] Fetch and persist profile name, profile-photo URL, and privacy metadata.
- [ ] Render profile photos and privacy labels in the account picker.
- [x] Add search, select-all, and multi-select controls.
- [x] Persist Instagram numeric user ID so each scan does not need to resolve usernames again.
- [x] Persist per-account last scan, last success, last error, and archived story count.

### Implementation sequence
1. Add an account data model with `userId`, `username`, `profilePictureUrl`, `enabled`, and scan metadata.
2. Add a Kotlin/Python bridge method to fetch the signed-in profile's followee list using Instaloader's authenticated `Profile.get_followees()`. (Implemented; user-triggered and capped at 300.)
3. Paginate and expose the list with conservative request behavior; do not fetch all accounts automatically until the user asks.
4. Merge selected accounts into the existing persistent watchlist while preserving manually entered usernames.
5. Add tests for account identity, deduplication, and persistence.

### Acceptance checks
- A selected account remains selected after process death and reboot.
- Two accounts with similar display names remain distinct by numeric user ID.
- Disabled accounts are never passed to the collector.
- A user can still add a username manually if followee discovery is unavailable.

## 2 — Background scheduler

### Product goal
Run a scan about once per hour while the phone is online, recover the schedule after normal device restarts, and provide useful status without claiming an exact timer.

### Current implementation
- [x] Add WorkManager dependency.
- [x] Add unique periodic work with a one-hour target interval.
- [x] Require network connectivity.
- [x] Add an immediate one-time scan action.
- [x] Refresh/cancel periodic work when the watchlist changes and when the app starts.
- [x] Show per-account last scan, archived count, and errors in the watchlist.
- [ ] Show global scan state and next eligible run time.
- [x] Prevent overlapping manual and periodic scans with an in-process worker mutex.
- [x] Persist a concise run history.
- [ ] Add per-account cooldown and retry classification for login, private-account, rate-limit, and network errors.
- [ ] Add boot/process-recovery tests and Android 14+ device validation.

### Implementation sequence
1. Add a single scan coordinator/unique work name shared by manual and periodic triggers.
2. Add worker progress/result storage and a Compose status panel.
3. Classify transient errors vs. login/access errors; use bounded WorkManager backoff.
4. Keep periodic interval configurable only within Android-supported limits; default target remains one hour.
5. Add tests for duplicate scheduling, disabled watchlist, login missing, and retry behavior.

### Acceptance checks
- Repeated taps do not enqueue concurrent scan jobs.
- No scan is scheduled when automation is off or no accounts are enabled.
- A scan does not run without network.
- Delayed work is displayed as delayed, not reported as an exact hourly failure.
- Login/access errors are surfaced and do not enter endless retries.

## 3 — Story Collector

### Product goal
For every enabled account, collect all accessible active story photos and videos, identify each story reliably, and create a durable record that can later drive Google Drive upload.

### Current implementation
- [x] Use the authenticated Instaloader session stored by the existing login feature.
- [x] Resolve selected usernames to Instagram profiles.
- [x] Call Instaloader `get_stories(userids=...)` only for selected IDs.
- [x] Enumerate active StoryItem objects.
- [x] Download photo/video media to a private app cache staging directory.
- [x] Store account ID, username, media ID, publication timestamp, media type, and local path in SQLite.
- [x] Avoid repeat collection using the composite key `owner_id:media_id`.
- [x] Add SHA-256 for every downloaded object and store it in the ledger.
- [ ] Record media URL/metadata needed by the future Drive upload pipeline without logging private URLs.
- [x] Make collection resumable per account; the worker saves each account's ledger result before moving on.
- [ ] Expand integration tests with mocked Instaloader Story/StoryItem objects and multi-account interruptions.
- [x] Add unit tests for account-scoped story identity and chunked SHA-256 helper.
- [ ] Replace local staging with bounded-memory direct-to-Drive streaming in the Drive workstream.
- [ ] Verify all downloads and uploads on a real device with accounts/content the user is authorized to access.

### Implementation sequence
1. Complete identity and metadata records: `owner_id`, `media_id`, publication timestamp, media type, SHA-256.
2. Add deterministic account/date folder naming.
3. Add per-account results and retryable failures.
4. Introduce a media sink abstraction so the current private-cache sink can later be replaced by a Google Drive resumable-upload sink without changing story enumeration.
5. Add mock-based tests for duplicates, photo/video paths, failed media download, no enabled accounts, and account errors.

### Acceptance checks
- An empty or disabled watchlist never falls back to all visible stories.
- The same owner/story pair is recorded once.
- All story photos and videos returned by the API are enumerated.
- A failed media transfer is not marked complete.
- The staging file is not deleted before a future Drive upload is confirmed.
- The implementation does not open the viewer to fabricate views or change view state; it only retrieves media available to the authenticated account.

## Integration order

1. Finish Account Manager (1), because the collector must consume stable selected-account IDs.
2. Finish Scheduler (2), because it is the execution and recovery layer.
3. Harden Story Collector (3), then connect its media sink to Google Drive.
4. Keep automatic collection disabled by default until Drive upload + verification is implemented. At present, media is staged in private app cache and can consume local storage.

## Constraints and non-goals

- Instaloader uses unofficial Instagram interfaces; Instagram can change or restrict these endpoints, and access may be rate-limited. InsDRV will use conservative retries and will not bypass access controls.
- A one-hour WorkManager period is best-effort, not an exact 60-minute alarm.
- The official Instagram API does not provide general access to other users' story archives.
- No OAuth client secret, refresh/access token, session cookie, signing key, or local keystore is committed to the repository.
- The user is responsible for collecting only content they are permitted to access.
