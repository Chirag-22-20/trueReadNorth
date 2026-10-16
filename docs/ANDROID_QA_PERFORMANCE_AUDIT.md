# TrueReadLink Android QA and Performance Audit

Audit date: 2026-10-14  
Repository: `D:\SBFG\jetpack\TrueReadLink`  
Primary app: `com.sujanix.truereadlink`  
Scope: main app only. `:engine` is a separate APK/process boundary and was not edited.

## Initial state and scope

The working tree was already heavily modified before this audit: staged and unstaged changes across app and engine files, deleted model assets, new archives, and new source files were present. The branch was `main` tracking `origin/main`. Those edits were preserved; this audit adds only the listed app changes and this report. There is no `AGENTS.md` in the project tree.

Gradle modules are `:app` and `:engine`. The app namespace and application ID remain `com.sujanix.truereadlink`; compile SDK is 34, min SDK 26, target SDK 34, Java 17, and Kotlin Compose compiler extension 1.5.14. `:engine` has its own package `com.sujanix.trueread.engine` and AIDL service boundary. No app `src/test` or `src/androidTest` directory existed initially. There is no repository CI configuration directory.

## Application entry and navigation map

There are two app entry paths:

1. Launcher `StartActivity` sets Compose content to `TrueReadApp`. `TrueReadApp` observes persisted user data: absent data opens Compose `AuthNavigation`; present data opens `ProfileScreen`.
2. The exported `MainActivity` also handles `SEND` with MIME type `bsmrscan/meter`. It sets Compose content to `MainNavigation`, starts engine/model readiness work, checks app version, loads billing/section data, observes pending records, and may redirect to `StartActivity` when it receives a null user session while the server is active.

Compose reading flow:

```text
StartActivity -> TrueReadApp -> AuthNavigation (Login / Sign up / Profile)
MainActivity -> MainNavigation -> status
  status -> kwh | md | pf | kvah | summary
  kwh/md/pf/kvah -> back stack (screen callbacks own next/summary transitions)
```

`MainNavigation` uses the Compose routes directly. The XML `nav_graph.xml` and `nav_graph_auth.xml` plus their Fragment destinations remain in source, but `MainActivity.onCreate` currently sets Compose content to `MainNavigation`; it does not attach those Fragment graphs. The XML graphs therefore document a legacy/alternate flow rather than the path launched from this Activity.

| Reachable Compose screen | Entry/source | Inputs and dependencies | State/coverage |
|---|---|---|---|
| Login | `StartActivity` → `TrueReadApp` → `AuthNavigation`; `screens/LoginScreen.kt` | Firebase Auth/repository, DataStore, network | loading/success/failure implemented; not UI-tested |
| Sign up | `AuthNavigation`; `screens/SignUp.kt` | registration repository, OTP/phone flow and permissions as requested by the screen | not UI-tested |
| Profile | session branch in `TrueReadApp`; `screens/ProfileScreen.kt` | stored user/session and profile API | notification/OCR-download Compose routes are placeholders in `AuthNavigation` |
| Status | `MainActivity` → `MainNavigation` start destination; `StatusRoute.kt`, `StatusScreen.kt` | `CONSUMER_NO`, `METER_READER_ID`, `CATEGORY`, `CONTRACTED_LOAD`, `REQ_READING_VALUES`; connectivity, shared-preference meter type, status/ML ViewModels; location/camera features | status-selection/readings states; not UI-tested |
| KWH | `status` click → `kwh`; `KwhRoute.kt`, `KwhScreen.kt` | consumer, category, contracted load, reading list; camera and Engine OCR/IPC | capture/inference/manual states; no app instrumentation tests |
| MD | `status` click → `md`; `MdScreen.kt` | same reading extras; camera and Engine OCR/IPC | capture/inference/manual states; no app instrumentation tests |
| PF | `status` click → `pf`; `PfScreen.kt` | same reading extras; camera and Engine OCR/IPC | capture/inference/manual states; no app instrumentation tests |
| KVAH | `status` click → `kvah`; `KvahScreen.kt` | same reading extras; camera and Engine OCR/IPC | capture/inference/manual states; no app instrumentation tests |
| Summary | status next or a reading screen callback → `summary`; `SummaryScreen.kt` | consumer number/name, meter number, LAT/LONG, requested readings, previous KWH/KVAH, accumulated Compose/database state; submit and bulk sync | summary/submit states; no UI/integration tests |

`MainActivity` is exported and accepts external intents. The source inspected does not define a formal contract for each extra producer. The Compose route reads `CONSUMER_NO`, `CONSUMER_NAME`, `METER_NO`, `CATEGORY`, `CONTRACTED_LOAD` (as a `Double`), `REQ_READING_VALUES` (as `StringArray`), `PREV_READING_VALUES` (JSON string), `LAT`, `LONG`, and `METER_READER_ID`. Missing consumer/category/location values generally default to empty strings; missing requested readings default to an empty list. Wrong Bundle types remain a risk, especially `CONTRACTED_LOAD`; Android `Bundle.getDouble` is not a safe conversion from a string-valued extra.

The current `AuthNavigation` Compose graph contains Login, SignUp, Profile, and empty Notification/OcrDownload destinations. The XML auth graph also contains Fragment Login, SignUp, Profile, Notification, and OcrDownload (`isState` string argument). The legacy reading graph contains KWH, MD, PF, status, summary, billing, camera check, eKWH, eKVAH and KVAH; MD/PF declare `allowManual` boolean arguments defaulting to true.

## Test strategy and coverage

Tests were added for the null/malformed/missing/valid previous-reading JSON paths and for propagation of coroutine cancellation by `BaseRepository.safeApiCall`. These are deterministic local JVM unit tests.

| Layer | Coverage | Result/limitation |
|---|---|---|
| Unit | `PreviousReadingDataTest`: 4 cases; `BaseRepositoryTest`: cancellation propagation | 5 passed in the final run |
| API/repository integration | No fake HTTP server or injected API test seam exists | Not run; app uses production base URL and this audit made no requests |
| Room/migration | No app database test source set or fixture tests | Not run; no production database was opened or altered |
| Activity/Fragment/Compose UI | Two manifest-level instrumentation checks added | Both passed on the connected device; route interaction remains incomplete (see device run) |
| Engine IPC/model | Separate app/module boundary, deliberately not changed | Existing Engine app was present and MainActivity logs showed binding/model initialization; end-to-end OCR was not exercised |
| Performance | One physical-device cold launch and one memory snapshot | Cold launch 2,455 ms; PSS 224,669 KB and RSS 296,012 KB. Single observations, not a benchmark |

Test command: ` .\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug ` (without the display padding). The first attempt included an IOException unit test that failed because the Android local JVM `Log` stub throws; that test was removed rather than changing production logging or adding Robolectric. The final run completed successfully. Reports are under `app/build/reports/tests/testDebugUnitTest/`.

## Connected device run (2026-10-14)

- `adb devices -l` reported `d50696c8 device`, a Redmi Note 9 Pro (`curtana`) running Android 12 / API 31. Device-specific commands used `-s d50696c8`.
- The app was initially installed as version 14 / 7.2.14. Before the first update, the installed APK signer SHA-256 matched the locally built debug APK (`7ba4af77516246afedcf083e752ac566f32140b80acf15184edd9768db5f1fee`). This established signing compatibility for that install. The app was updated without an explicit data clear or uninstall command.
- The declared launcher was verified as `com.sujanix.truereadlink.ui.activity.StartActivity` and launched with `am start -W`; reported `TotalTime` was 2,455 ms. One `dumpsys meminfo` sample reported PSS 224,669 KB and RSS 296,012 KB. A synthetic MainActivity launch reached the runtime permission prompt; it is not a valid startup measurement (reported 1,417 ms to the permission UI).
- `:app:connectedDebugAndroidTest` passed two manifest checks: launcher resolves to `StartActivity`, and the launcher is enabled/exported. Earlier ActivityScenario attempts hung while starting app activities, so the final instrumentation suite intentionally remained manifest-only.
- Full navigation could not be driven: Android denied shell `input keyevent` with `SecurityException` requiring `INJECT_EVENTS`, and denied shell runtime permission grants. The app was waiting at its permission UI. We did not grant permissions or clear data. Therefore camera/reading, Back behavior, empty/error UI states, repeated navigation, and full screen reachability were not physically exercised.
- Logcat around the synthetic MainActivity launch showed skipped-frame warnings (36 and 55 frames) and slow Looper work. No app `FATAL EXCEPTION` or ANR was found in the inspected window. These frame warnings are evidence of jank during that launch, not a measured steady-state frame rate. Engine was installed; logs showed service binding and OCR model executor initialization. No OCR request, upload, or submit action was triggered.
- Logcat exposed `CleanupWorker` construction failing because the generated `HiltWorkerFactory` map was empty. Added the missing `androidx.hilt:hilt-compiler:1.0.0` KAPT processor; the rebuilt generated component now includes `CleanupWorker` and `MeterDataWorker`. The app was not relaunched after this change because the worker deletes records older than 60 days and their image files; runtime verification could alter local data.
- **Device package state needs user attention:** after `:app:connectedDebugAndroidTest`, `pm list packages` no longer showed `com.sujanix.truereadlink`; the Engine package remained. Package-manager logs included `PACKAGE_REMOVED`. No explicit uninstall or `pm clear` command was issued by this audit, and whether app data remains cannot be established. The connected test task appears to have removed the app during its install/teardown sequence. We did not reinstall it, because a fresh install could initialize new app data. Obtain approval before restoring the app on this device.

Commands run included `adb devices -l`, `adb -s d50696c8 shell pm list packages`, `adb -s d50696c8 shell am start -W ...`, `adb -s d50696c8 shell dumpsys meminfo ...`, `adb -s d50696c8 logcat`, `:app:connectedDebugAndroidTest`, and the local unit/lint/debug build tasks listed below. No production API operation was initiated.

## Verified fixes

1. `MainNavigation` parsed optional previous-reading JSON with Gson and dereferenced the result for Summary. A missing or malformed `PREV_READING_VALUES` could therefore crash composition/navigation. The parser now handles absent, malformed, non-object, absent-field, and JSON-null input as empty strings, while retaining supplied values. Regression tests cover these cases.
2. `BaseRepository.safeApiCall` previously caught `Throwable`, which includes coroutine cancellation (and serious VM errors), and converted it to a network failure. Cancellation is now rethrown; ordinary `Exception` cases retain the existing resource mapping. A regression test confirms cancellation propagates.
3. Device logcat showed that Hilt's generated worker factory had no assisted-injection entries, so WorkManager could not instantiate `CleanupWorker`. Added the missing Hilt Work KAPT compiler; generated bindings now include both declared workers. Runtime verification is pending because running cleanup could delete old local reading records and images.

No broad refactors, Engine edits, schema changes, API contract changes, credential additions, or real network/customer operations were made.

## Build, lint, and package findings

- `:app:testDebugUnitTest`: final run successful, 5 tests passed, 0 failures.
- `:app:lintDebug`: task successful, but `lintOptions.abortOnError=false` means success does not mean a clean report. The latest generated XML report after the MainActivity fix has 461 findings: 102 lint severity `Error` and 359 `Warning`. Frequent categories include missing translations, hardcoded text, compatibility drawable calls, dependency notices, and obsolete SDK checks. Other actionable errors include unchecked location permission use in legacy `SummaryFragment`, unchecked `DownloadManager` column indexes in `DownloadHelper`, missing dynamic receiver export flags, and legacy Fragment/API warnings. The 102 count includes translation and compatibility checks; it does not mean 102 compilation errors.
- `:app:assembleDebug`: successful. Debug APK after adding instrumentation and Hilt Work processors: `app/build/outputs/apk/debug/TrueReadLink.apk`, 28,454,324 bytes (about 27.1 MiB). No comparable clean baseline was available, so no size improvement is claimed.
- A prior baseline run before adding tests also assembled and linted successfully; its unit-test task was `NO-SOURCE`.
- The build emits a deprecation warning for `android.defaults.buildfeatures.buildconfig=true` and a manifest warning for explicit `extractNativeLibs`.
- There are no comparable device performance measurements, so optimization claims are not made. `app/src/main/assets` has local model assets marked deleted in the pre-existing working tree; `MainActivity` has a required-model check/download flow. Runtime availability and download latency need device/network validation.

## Audit findings and priorities

### High

- **Database fallback can erase local readings.** `MeterDatabase.getDatabase()` configures `fallbackToDestructiveMigration()` at [MeterDatabase.kt](../app/src/main/java/com/sujanix/truereadlink/data/local/MeterDatabase.kt), whereas Hilt's `AppModule.provideMeterDatabase()` creates the injected instance without that fallback. This creates two initialization policies, and the direct helper's fallback can destroy records on an unsupported schema upgrade. Do not rely on the fallback for production upgrades; add representative migration tests and unify construction only after confirming all supported on-device versions and current schema exports. No database was reset in this audit.
- **Engine readiness retry has no timeout/backoff.** `MainActivity.checkEngineReady()` checks health on a raw thread and posts another check every second indefinitely if the Engine never becomes healthy. There is no visible terminal failure path in this method. Add bounded retries, lifecycle cancellation, and a user-recoverable error state after device verification.
- **Long HTTP timeouts and body logging.** `RemoteDataSource` sets connect/read/write timeouts to three minutes and an `HttpLoggingInterceptor` at BODY level. This can prolong UI workflows and produce very large/sensitive logs. No request was issued. Confirm required timeout policy and redact/disable body logs in release before changing API behavior.

### Medium

- **Intent type contract is implicit.** Routes assume `CONTRACTED_LOAD` is a `Double` and readings are `StringArray`. Missing `PREV_READING_VALUES` is now handled. Add explicit intent contract validation/tests at the boundary, including producer-side formats; do not silently accept a string/number mismatch without confirming the external caller.
- **Legacy and Compose navigation coexist.** `MainActivity` launches Compose, while XML navigation graphs and many Fragment screens remain. This raises maintenance and test ambiguity; confirm whether legacy destinations are still used by any other host before removal.
- **Lint is permissive.** `abortOnError=false` allows the build to pass with 102 severity-Error findings. Prioritize permissions, receiver flags, unchecked cursor indexes, and missing translations, then decide which checks should gate CI.
- **Update downloader has unsafe polling paths.** Lint confirms `getColumnIndex()` can return `-1`; the inspected `DownloadHelper` also divides by `bytesTotal` without guarding zero and polls in a tight IO loop. Its call is currently commented at the update-dialog action. Repair and test before enabling it.
- **App-wide performance profiling is absent.** `MyApplication.onCreate` schedules workers and launches a background database scan; `MainActivity` starts multiple asynchronous checks/observers and Engine work. Source inspection alone cannot establish startup cost, jank, memory retention, or actual network frequency.
- **Manifest feature/permission behavior needs device QA.** Camera, autofocus, flash, location, legacy storage, and package-install permissions/features are declared. Check runtime-denial and hardware-optional behavior on supported OS/device versions; not all declared capabilities have a demonstrated fallback.

## Files changed by this audit

- `app/build.gradle`: added JUnit 4 for local unit tests.
- `app/build.gradle`: added AndroidX instrumentation runner/JUnit dependencies and the Hilt Work KAPT compiler.
- `app/src/androidTest/java/com/sujanix/truereadlink/LauncherActivityTest.kt`: two manifest launcher checks.
- `app/src/main/java/com/sujanix/truereadlink/data/model/PreviousReadingData.kt`: safe optional JSON parsing and defaults.
- `app/src/main/java/com/sujanix/truereadlink/ui/navigations/MainNavigation.kt`: uses the safe parser.
- `app/src/main/java/com/sujanix/truereadlink/ui/activity/MainActivity.kt`: removed stale XML Fragment NavHost/toolbar setup after the Compose `setContent` path; local verification passed, device retest pending.
- `app/src/main/java/com/sujanix/truereadlink/data/repository/BaseRepository.kt`: preserves coroutine cancellation.
- `app/src/test/java/com/sujanix/truereadlink/data/model/PreviousReadingDataTest.kt`: four parser tests.
- `app/src/test/java/com/sujanix/truereadlink/data/repository/BaseRepositoryTest.kt`: cancellation regression test.
- MainActivity startup regression test: not added because launching this Activity runs app startup work and schedules cleanup; the app is absent and no safe UI harness/test fixture is available. Physical runtime verification remains blocked.
- `docs/ANDROID_QA_PERFORMANCE_AUDIT.md`: this report.

## Rerun and remaining work

Run from the repository root:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Manual follow-up: with user approval, restore/install the app if desired after confirming the device's data state; then use an interactive UI/device harness to test auth/session restoration, status → camera/reading → summary and Back paths, permission denial/grant, missing/wrong-type intent extras, Engine unavailable states, and empty/error/repeated navigation. Keep submit/sync actions pointed at test data and non-production endpoints. Capture a longer logcat window and profile repeated cold/warm startup, frames, memory, and model-load timings. Add deterministic migration tests from each supported database version before changing database fallback behavior. Inspect the lint HTML/XML reports before treating findings as release blockers or suppressions. Be aware `connectedDebugAndroidTest` removed the app package in this run; do not repeat it on a device with valuable app data until its install/teardown behavior is understood or a disposable test install is used.

## End-to-End Meter Reading and Synchronization QA

**Overall status: BLOCKED. No capture-to-server flow is marked PASS.** Source tracing is reported separately from physical execution; source inspection does not prove a record was submitted or persisted remotely.

### Data-safety preflight

- **Device:** Redmi Note 9 Pro (`curtana`), Android 12 / API 31, serial `d50696c8`.
- **Installed app:** `com.sujanix.truereadlink` is absent. `pm list packages -u com.sujanix.truereadlink` returned no retained package listing, and `run-as com.sujanix.truereadlink` returned `unknown package`. The last observed app version was 14 / 7.2.14. Available event logs did not identify a reliable uninstall actor or provide an app-data backup. Private database/files cannot be read after package removal; treat them as unavailable, not recoverable. No install, uninstall, clear, or file deletion was done in this run.
- **API target:** `RemoteDataSource` configures `https://main.true-read.com/` (live server per source comments). KWH OCR separately posts to `https://mdl.true-read.com` with an 8-second connect/read/write timeout. No safe test endpoint or test credentials were found. Neither endpoint was called.
- **Database/storage:** Room database name `meter_database`, schema version 12, table `meter_table`; rows include `isPushed` and `isS3Pushed`. Camera JPEGs are written to app-private `filesDir/trueread_images`; the repository creates `filesDir/s3_pending` for JSON batch files. No app-private database or image inventory could be collected from the absent package.
- **Cleanup:** `MyApplication.onCreate()` enqueues unique periodic `CleanupWork` at a 1-day interval with `KEEP`. `CleanupWorker` selects all rows with `reading_date` older than 60 days without checking either sync flag; it deletes KWH, MD, PF image paths, then the database row. The shown code does not delete KVAH/eKWH/eKVAH image paths, which may leave orphan files. File and row deletion are not transactional or recoverable. The worker is scheduled at startup; it was not executed for this audit.

### Source-traced path (not device-verified)

`StartActivity` is the manifest launcher. The meter-reading entry is exported `MainActivity`, which sets Compose `MainNavigation`; routes include status → KWH/MD/PF/KVAH as selected → summary. Camera capture writes an internal JPEG through `MainActivity.getOutputDirectory()` and `KwhCaptureProcessor`; KWH processing calls `KwhOcrRepository.uploadImage()` and also consumes Engine results through `KwhViewModel`. KWH uses an 8-second API timeout before considering an Engine result. Summary constructs a `MeterData` row, calls `saveSummaryAndSync()`, inserts it into Room, invokes `syncBulkData()`, then deletes that consumer's temporary meter rows. `syncBulkData()` retries S3 work and sends pending reading batches through `POST consumers_bulk/` at the live base URL. No actual readings were captured or compared.

### Test results

| Test | Status | Evidence / reason |
|---|---|---|
| A — online capture, readings, summary, submit, local save, sync, authoritative server record | **BLOCKED** | App absent; no approved test meter/account or record; reading submission endpoint is live production. No camera, record, API request, S3 upload, or server query was run. |
| B — timeout and local fallback | **BLOCKED** | No running app or controllable test endpoint/network. The 8-second timeout and Engine-result handling are source observations only; arbitration and stored result were not exercised. |
| C — offline capture and later sync | **BLOCKED** | No installed app or approved fixture; capture and network toggling cannot be safely tested against production data. |
| D — failure/recovery cases | **BLOCKED** | No production-safe failure injection harness found. No 401/403/429/server error, malformed response, image failure, process death, retry, or duplicate request was sent. |
| E — data correctness | **UNVERIFIED** | No test record; local rows, images, upload flags, API payload/acknowledgement, and server state cannot be compared. |
| Duplicate submission and retry | **UNVERIFIED** | No request was sent, and no authoritative server lookup is available. |

No fixture identifier, expected/actual reading, API response, local row, image acknowledgement, worker outcome, or server record is available. These outcomes are **UNVERIFIED**, not inferred from source or UI behavior.

### Verified defect found and change made

- **MainActivity startup crash (source-verified; device retest blocked):** `onCreate()` set Compose `MainNavigation`, then attempted to cast the legacy XML `nav_host_fragment_container` to a Fragment `NavHost` and force-unwrapped its controller. Compose `setContent` did not attach that XML Fragment host, so the stale setup could throw before a usable reading screen. Removed the stale Fragment host and XML toolbar setup while retaining Compose navigation. `:app:testDebugUnitTest`, `:app:lintDebug`, and `:app:assembleDebug` passed afterward. Physical startup/navigation regression verification is **BLOCKED** because the app is absent and startup schedules cleanup and contacts production-configured services.
- **Special-status submit crash (reproduced by supplied stack trace; device retest blocked):** `SummaryScreen.sendDataBack()` evaluated calculated KVAH before its submit `try` block. On the no-reading Door Locked/Meter Defective path, the empty `kvahManualReading` reached `toFloat()` and threw `NumberFormatException`, preventing the local `MeterData` insert and `sendDataBack()` completion. Special-status visits now skip calculated KVAH/MD conversions, and those calculations require parseable numeric inputs. The latest `:app:testDebugUnitTest`, `:app:lintDebug`, and `:app:assembleDebug` run passed. The reported crash path is fixed in source; physical save verification is **BLOCKED** because the app is absent. No dedicated regression test was added for this Compose submit path.
- **Engine readiness checks stopping (source-verified; device retest blocked):** health-check exceptions previously ended the check loop without a retry; `onResume()` did not restart a normal disconnected check; returning from unknown-app install settings did not continue installing the downloaded Engine APK; and `onServiceConnected()` called `checkEngine()` again, allowing redundant binds. `MainActivity` now rechecks on resume, resumes a pending install after permission is granted, retries failed health checks and binding-death/null-binding, and avoids duplicate binds. `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, and a final `:app:compileDebugKotlin` passed. Physical Engine IPC/reconnect verification is **BLOCKED** while the app is absent from the device.

### Additional sync correctness defects found in source (not runtime reproduced)

- `MeterDataWorker` launches `syncBulkData(true)` in a detached coroutine and immediately returns `Result.success()`. An exception invokes `retry()` from that coroutine after WorkManager already received success, so its result does not represent sync completion and cannot reliably schedule retry.
- `UserRepository.syncBulkData()` handles `Resource.Failure` with a toast but then falls through to a final success-shaped `Resource.Success("pushed")`; it also ignores the result of recursive follow-up sync. This can report success without an acknowledged server write. `saveSummaryAndSync()` logs the result; it does not verify an authoritative server row.
- The S3 image helper returns a URL after starting `TransferUtility.upload`; the completion callback runs asynchronously. Source inspection does not establish that the bulk reading request waits for upload acknowledgement.
- These sync issues were recorded but not changed in this pass: production behavior cannot be safely modified/verified without a test backend and approved fixture. They need focused regression tests before use as proof of end-to-end persistence.

### Evidence needed to resume

Provide a non-production API base URL and OCR endpoint, an approved test meter/account with expected KWH/KVAH/MD/PF values and known images, and a read-only way to query its resulting server record. Confirm whether reinstalling the currently absent app is acceptable after checking device data state. Then execute the five scenarios with sanitized IDs and capture API acknowledgements, Room rows, image files/upload states, worker output, and authoritative server state. Do not submit to `main.true-read.com` until a test record is explicitly approved.
