# Engineering Audit Report

**Subject:** Current Android Open Mapper fork
**Basis:** Ten read-only source audits summarized below
**Assessment type:** Static source/configuration/test-definition inspection

> **Verification boundary:** GitHub Actions run [#18](https://github.com/Only7rb-coder/android-open-mapper-raikiri2/actions/runs/52446232465), commit `b521fff256c0a8a046a29ea04c29e209baa4af8b`, passed backend tests (49/49 across 4 files), `npm audit --audit-level=moderate` (zero vulnerabilities), Android JVM unit tests, `assembleDebug`, and Android lint. It uploaded `openmapper-debug-apk-18` (artifact expires 2027-01-12). CI emitted non-blocking cache-restore and Node.js 20 action deprecation warnings. No emulator, physical-device, Shizuku, real-controller, live Cloudflare/D1, or signed-release publication test is claimed. The static audit findings below are based on source/configuration inspection; source paths and fixes were checked against the current working tree.

## Executive summary

The fork has a substantial Android input-mapping implementation, a Cloudflare Worker/D1 community backend, profile persistence and migration logic, custom HUD editing, diagnostics, and a sizeable unit/instrumentation test corpus. The inspected code contains meaningful safeguards: atomic profile writes, input sanitization, bounded request bodies, parameterized SQL, lifecycle-aware reader cleanup, and focused tests. The primary engineering priorities are correctness and trust-boundary issues rather than evidence of broad architectural failure.

The highest-priority confirmed baseline finding was that D1 errors failed open for persistent anti-replay checks and rate limits. Protected writes now reject when anti-replay D1 is missing/unavailable, and rate-limited requests are denied when D1 checks fail; the backend suite passed locally and in CI. Release automation now honors the manual publish input and refuses unsigned tag releases; CI passed with the revised workflow, but no release was published or signed. Actual repository secret configuration, publication history, and signature verification on a produced release remain unverified.

Several medium-severity app correctness issues affect permission handling, injected touch state, input exclusivity, diagnostics, and profile backup/deletion. A separate medium verification gap is that connected Android tests are not part of pull-request CI. The report distinguishes confirmed code behavior from conditional impact, unverified exploitability, hardware limitations, and coverage gaps.

## Architecture overview and component map

The Android app is a single Gradle application module (the inspected `REFACTOR_PLAN.md` explicitly distinguishes that current structure from proposed modules). `MainActivity` launches Compose screens and coordinates app-level state. Home/service controls gate overlay startup on user prerequisites. `OverlayService` owns the foreground overlay lifecycle and connects the authorized Shizuku state to the input engine. The engine combines Linux input readers, controller layout inference, event parsing/normalization, processing (buttons, movement, camera/gyro), and touch injection. The custom `HudEditorOverlayView` is embedded through `AndroidView` in `VisualHudEditorScreen`; profile screens edit and persist JSON-backed profiles through `ProfileRepository` and `ScreenshotManager`.

Input and injection path, at a high level: Android/service lifecycle and Shizuku authorization → `LinuxInputReader` / exclusive reader → binary or `getevent` parsing and layout selection → `GamepadEngine` processors → `ShizukuTouchInjector` and `PointerPool` → target touch injection. Profile persistence is per-profile JSON with Android `AtomicFile` writes. Diagnostics assemble controller, node, axis, and crash information into reports. The backend is a Cloudflare Worker (`backend/src/index.ts`) backed by D1 schema and Android `CommunityApiClient`; routes include profile/community operations, votes, device identity, launch telemetry, and statistics.

### Key entry points and components

| Concern | Principal source locations |
|---|---|
| Android manifest, permissions, launcher/service declarations | `android/app/src/main/AndroidManifest.xml:5-21,48-57,68-89` |
| Activity, app navigation and UI diagnostic state | `android/app/src/main/java/com/kinou/gameassist/MainActivity.kt:112-148,306-317` |
| Home permission and service gates | `android/app/src/main/java/com/kinou/gameassist/ui/screens/HomeScreen.kt:63-84,330-345,421-431` |
| Foreground overlay and Bluetooth callbacks | `android/app/src/main/java/com/kinou/gameassist/service/OverlayService.kt:188-240,266-299,325-329` |
| Shizuku connection/authorization lifecycle | `android/app/src/main/java/com/kinou/gameassist/injector/ShizukuManager.kt:18-56` |
| Engine lifecycle, frame loop and dispatch | `android/app/src/main/java/com/kinou/gameassist/engine/GamepadEngine.kt:507-520,541-547,596-667,669-678` |
| Linux/exclusive input reading and layout heuristics | `android/app/src/main/java/com/kinou/gameassist/engine/LinuxInputReader.kt:462-523,556-659,740-785`; `ExclusiveInputReader.kt:32-40` |
| Parsing and touch injection | `android/app/src/main/java/com/kinou/gameassist/injector/ShizukuTouchInjector.kt:56-104,147-249`; `IInputManagerHelper.kt:83-181`; `PointerPool.kt:18-48,92-140` |
| Profiles and screenshots | `android/app/src/main/java/com/kinou/gameassist/data/repository/ProfileRepository.kt:248-300,334-354`; `ScreenshotManager.kt:16-45` |
| Custom HUD editor and Compose host | `android/app/src/main/java/com/kinou/gameassist/ui/overlay/HudEditorOverlayView.kt:334-369,650-656,830-833,1261-1265`; `VisualHudEditorScreen.kt:98-125` |
| Diagnostics and controller registry | `android/app/src/main/java/com/kinou/gameassist/data/diagnostics/DiagnosticsReport.kt:90-113,148-152`; `DiagnosticsReporter.kt:54-125`; `ControllerRegistry.kt:15-45` |
| Backend routes, middleware and data | `backend/src/index.ts:112-229,325-369,402-522,596-672,831-955,958,1105-1111,1203-1205,1428-1453`; `backend/schema.sql:27-75` |
| Build/release/CI | `android/app/build.gradle.kts:29-95,123-163`; `.github/workflows/ci.yml:51-88`; `.github/workflows/e2e.yml:5-8,34-43`; `.github/workflows/release.yml:6-15,37-86` |

## Findings and severity

Severity labels below preserve the source audits. “Confirmed” means the described behavior is evidenced by inspected source/configuration, not that the impact was reproduced at runtime. Conditional or exploitability caveats are retained.

### High priority

#### HIGH — D1 failure handling was fail-open; current working tree fails closed (backend tests pass)

**Confirmed baseline behavior:** Before the current changes, signature middleware caught D1 anti-replay insertion failures and continued, and standalone/batched rate limiters allowed requests after D1 errors. **Current implementation:** protected POST requests return 503 when replay storage is missing or errors; standalone and batched rate-limit helpers now deny on D1 errors. Route-level regression tests cover missing/throwing replay storage, batched rate-limit failure, and ordinary replay; all 49 backend tests passed locally and in CI (4 files). The isolate-local in-memory layer remains limited to 60-second windows (`backend/src/index.ts:325-369`).

**Impact / caveat:** Before the change, D1 failure could allow captured valid requests to be replayed and quotas bypassed. The current code rejects those paths; real outage behavior and live D1 consistency remain untested.

**Remaining work:** Improve rate-limit outage responses from quota-style 429 (or telemetry's generic throttled response) to an explicit service-unavailable response. Live D1 outages and multi-region behavior have not been tested.

### Medium priority

#### MEDIUM — Release publication condition and signing policy hardened (CI passed; release path untested)

The previous workflow gated publication only on a `v*` ref, ignoring `publish_release`. The current workflow condition allows automatic tag-push publication but requires `inputs.publish_release == true` for manual dispatch; it also requires signing material for version tags, verifies with Android `apksigner`, and labels non-tag artifact-only builds as potentially unsigned. The updated CI passed, but it does not execute release paths. Repository secret availability and publication history remain unknown.

**Remaining work:** Exercise manual false/true and tag-push paths in an isolated workflow validation or protected release dry run before publishing a real tag.

#### MEDIUM — Public unsigned APK release path removed (workflow run pending)

Previously, optional keystore decoding allowed unsigned APK publication. Current workflow requires signing material on version tags and runs `apksigner verify` before the release step. On a non-tag manual artifact-only build, unsigned output remains explicitly labeled and is not published as a GitHub Release. CI passed, but no release workflow run or signing secret configuration has been verified.

**Impact / caveat:** An unsigned APK lacks publisher authenticity and cannot normally update an installation signed by a different key. This is a real workflow/configuration path, but actual secret configuration and published artifacts were not inspected.

**Status:** Implemented in workflow source; successful signed-release behavior remains unverified until a protected release dry run.

#### MEDIUM — Bluetooth disconnect callback now guards optional protected metadata access

Manifest declares `BLUETOOTH_CONNECT` (`AndroidManifest.xml:14`). The service still does not request this optional permission, but the current receiver catches `SecurityException` around `device.bluetoothClass` and falls back to connected-gamepad state (`OverlayService.kt:226-251`). This removes the direct uncaught exception path in source; Android 12+ permission-denial behavior has not been device-tested.

**Impact / caveat:** On denial, gamepad classification can be unavailable and cleanup relies on current connected-gamepad enumeration. No device or denial-path test was run.

**Status:** Defensive catch implemented; runtime permission request is intentionally not introduced because receiver cleanup has a fallback. Add a permission-denial test where Android test infrastructure supports it.

#### MEDIUM — Touch cancellation is gesture-wide but retains other local pointers

`ShizukuTouchInjector.cancelTouch()` removes only the requested pointer from `PointerPool`, then emits `ACTION_CANCEL` with `pointerCount=1` (`ShizukuTouchInjector.kt:147-199`; `PointerPool.kt:92-107`). `ACTION_CANCEL` terminates the gesture rather than releasing only one pointer; other local pointers remain and may later be moved/released as active. Processor-level tests (`AimJoystickTest.kt:179-184`) do not cover injector multi-pointer semantics.

**Impact / caveat:** Target and local pointer states can diverge, risking missing/stuck mapped touches until reset/reconnect. This is source-level behavioral analysis; actual target behavior was not exercised.

**Fix:** Define per-pointer release (`ACTION_POINTER_UP`, remove only that pointer) versus whole-gesture cancel (cancel all active pointers and clear pool); add injector-level multi-pointer tests.

#### MEDIUM — Rejected touch injections are ignored while local state advances

`IInputManagerHelper.injectInputEvent()` returns Boolean and may return false (`IInputManagerHelper.kt:83-135,138-181`). Injector call sites ignore the result across DOWN/MOVE/UP/CANCEL/release/reset paths (`ShizukuTouchInjector.kt:56-104,201-249`) while changing pool state before calls. Helper tests cover true and `RemoteException` false results (`IInputManagerHelperTest.kt:37-57`), but not injector recovery.

**Impact / caveat:** A rejected DOWN can leave local state without a system pointer; a rejected UP can drop local state while the target may still consider a pointer down. Binder rejection and resulting target state were not tested.

**Fix:** Check delivery results at the injector boundary and adopt a consistent recovery/reset policy. Test false results for DOWN and UP with subsequent cleanup.

#### MEDIUM — Exclusive input silently continues after EVIOCGRAB failure

`ExclusiveInputReader.main` catches ioctl/grab failure, logs to stderr, and continues streaming (`ExclusiveInputReader.kt:32-40`). Parent drains/logs stderr but continues the configured exclusive flow without surfacing unavailability (`LinuxInputReader.kt:579-585,646-659`). Tests verify ioctl arguments/fallback shape but not user-visible grab success/failure (`ExclusiveControllerTest.kt:105-121`).

**Impact / caveat:** Where grab is denied/unavailable, the game may still receive physical events despite a profile requesting exclusive input, causing double input or misleading behavior. Availability across Android ROMs was not measured; this is not an access-control vulnerability finding.

**Fix:** Return machine-readable grab status and surface failure or documented fallback. Test failed ioctl/grab and resulting state.

#### MEDIUM — Profile backup rules now include referenced screenshots; restore behavior untested

Baseline backup rules included only profiles. Both current backup configurations include `profiles/` and `screenshots/`; AndroidX rules also declare device transfer. Screenshots are stored under `filesDir/screenshots` (`ScreenshotManager.kt:16-21,40-45`), and profiles retain `customScreenshotPath` (`GameProfile.kt:73-74`). No restore-pairing test has been run.

**Impact / caveat:** The previous rules could restore a profile without its referenced screenshot. Current rules include both paths, but actual backup/restore behavior was not run.

**Status:** Backup inclusion implemented; verify restore behavior on Android backup/transfer infrastructure.

#### MEDIUM — Failed profile-file deletion now preserves live cache state; test passed in CI

The previous `deleteProfile` removed screenshot/cache before checking `File.delete()`. Current code deletes the profile file first and preserves cache/screenshot when removal fails; a forced filesystem-failure regression test has been added (`ProfileRepository.kt:289-304`; `ProfileStorageTest.kt`) and passed in the CI Android JVM test task.

**Impact:** The previous inconsistency is addressed in source. Screenshot cleanup is best-effort after successful profile deletion; orphaned screenshots remain possible if that cleanup fails.

**Status:** Implemented; failure-path test passed in CI.

#### MEDIUM — No verified Raikiri II identity entries are shipped

`ControllerRegistry.verifiedEntries` is intentionally empty; comments require independent captures for USB-C, 2.4 GHz receiver, and Bluetooth (`ControllerRegistry.kt:37-45`). Tests assert empty registry and use a fictitious test-only VID/PID (`ControllerRegistryTest.kt:8-28`).

**Impact / caveat:** Default registry cannot identify a real Raikiri II transport. This is a declared capability gap, not evidence of wrong real-world IDs. No real-device capture exists in cited evidence.

**Fix:** Capture and review transport-specific VID/PID evidence before adding entries; do not guess IDs.

#### MEDIUM — Controller layout heuristics may misroute axes

`LinuxInputReader` primarily uses vendor/name substrings, Bluetooth indication, and ABS-axis presence (`:462-477,500-523`). Its comments note `getevent -p` omits bus/driver and cannot distinguish both PlayStation layouts, assumes `hid-sony >=4.10`, and can misroute DS4 on older kernels (`:491-499`). Tests use synthetic representative fixtures and an explicitly assumed driver layout (`ControllerDetectionTest.kt:33-113`).

**Impact / caveat:** Incorrect inference can misroute right stick/triggers. No physical device/layout validation was performed.

**Fix:** Use reliable kernel metadata when available and/or a user-selectable layout override; add captured fixtures by controller/driver combination.

#### MEDIUM — Android end-to-end tests are not part of pull-request CI

Standard CI runs unit tests, debug assembly, and lint (`.github/workflows/ci.yml:51-67`) but not connected instrumentation. E2E workflow is manual/weekly (`.github/workflows/e2e.yml:5-8,34-43`).

**Impact:** PRs can merge without emulator verification of app flows, input injection, or simulated-game scenarios. This is a verification gap, not a demonstrated application defect.

**Fix:** Add a scoped emulator smoke subset to PR CI; retain broader scheduled/on-demand suite as appropriate.

### Low priority

#### LOW — Diagnostic UI labels event interval as input latency

`MainActivity.recordEventTiming()` measures time between successive input events (`MainActivity.kt:112-125`); `flushUiStates()` averages those intervals and assigns them to `liveLatencyMs` (`:134-148`). `GamepadTestScreen` presents that as latency (`MainActivity.kt:306-317`; `GamepadTestScreen.kt:459-467`). This is cadence/period, not end-to-end input latency.

**Impact:** Users may draw incorrect tuning conclusions. No actual latency benchmark is claimed.

**Fix:** Rename to event interval/period or implement a defined timestamped input-to-observable-response measure; test the distinction.

#### LOW — HUD editor canvas controls lack evident per-control accessibility semantics

`HudEditorOverlayView` draws toolbar controls and handles raw MotionEvent coordinates (`:334-369,650-656,830-833,1261-1265`); it is hosted as one `AndroidView` (`VisualHudEditorScreen.kt:98-125`). No individual accessibility nodes, labels, or actions were evident. E2E tests hit controls by rectangles (`HudEditorE2eTest.kt:97-103,179-215`).

**Impact / caveat:** TalkBack users may not discover/operate editor controls; this is an accessibility limitation, not evidence of general touch failure. Actual TalkBack behavior was not tested.

**Fix:** Expose virtual child nodes or equivalent accessible Compose controls and add semantics tests.

#### LOW — Legacy omitted button roles bypass role inference

`ButtonConfig.role` is non-nullable and defaults to `NORMAL` (`ButtonConfig.kt:61-62`), while `ensureRolesMigrated` infers only when role is null (`ProfileRepository.kt:344-354`). Test confirms older omitted role loads as NORMAL (`ProfileStorageTest.kt:127-139`).

**Impact / caveat:** Legacy/imported recognizable buttons may remain generic if role inference is intended. Otherwise this is dead migration logic/technical debt.

**Fix:** Version migration or inspect raw JSON field presence; preserve explicitly stored NORMAL; test legacy examples.

#### LOW — Diagnostics report does not sanitize every interpolated field

`DiagnosticsReport` sanitizes controller names/raw axis lines but writes node path, layout, and stick range directly (`DiagnosticsReport.kt:90-113,148-152`); connection is also unfiltered (`:96`). Existing newline tests cover name and axis only (`DiagnosticsReportTest.kt:241-256`). Current reporter supplies mostly internal values, and attacker-controlled newline content is not demonstrated.

**Impact / caveat:** If unexpected/device-derived fields contain line breaks, report structure could be forged; exploitability from current inputs is unverified.

**Fix:** Sanitize every interpolated field, particularly node paths; add per-field boundary tests.

#### LOW — Crash log reads and diagnostic report retention are unbounded in shown path

`DiagnosticsReporter.readCrashLines()` reads the whole persisted crash file (`:112-116`); `writeToCache` writes timestamped full reports without pruning (`:119-125`). Practical size/frequency and external cleanup were not established.

**Impact / caveat:** Potential memory/disk growth; practical impact unmeasured.

**Fix:** Bound crash-log bytes/lines and prune old reports; test limits/retention.

#### LOW — Vote parser rejects non-canonical values (regression tests passed)

The previous handler used `parseInt(vote, 10)`, which accepted values such as `"1junk"` and `"1.7"`. Current code accepts only numeric -1/0/1 or exact string `"-1"`, `"0"`, `"1"` (`backend/src/index.ts:958-962`). Route-level tests reject fractional, suffix-polluted, array and object inputs; the updated backend suite passed 49 tests across 4 files.

**Impact:** Malformed inputs are silently accepted as valid votes, weakening contract validation; not evidence of broader exploitability.

**Status:** Strict parsing implemented; backend regression suite passed locally and in CI after the dependency refresh.

#### LOW — Backend dependency audit is gated; Android dependency audit remains open

An initial `npm audit` of the backend lockfile reported 11 advisories (4 moderate, 6 high, 1 critical), including one moderate production dependency (`hono`) and vulnerable Wrangler/Vite tooling. A semver-compatible lockfile refresh upgraded resolved `hono`, `vitest`, and `wrangler` versions; `npm ci` then reported zero vulnerabilities and all 49 backend tests passed. Backend CI now gates on `npm audit --audit-level=moderate`; run #18 passed that check with zero vulnerabilities. Android/Gradle dependencies have not received an equivalent vulnerability audit.

**Remaining work:** Assess Gradle dependencies separately. npm's ordinary `npm audit fix` and `npm update` initially hit an internal Arborist `edgesOut` error; `npm update --package-lock-only --legacy-peer-deps` succeeded, followed by clean install, tests, and zero-vulnerability output.

#### LOW — Timing-sensitive JVM tests use fixed sleeps

`MovementProcessorTest.kt:127-181` uses fixed 50–60 ms sleeps to advance jiggle timing; no controllable clock is used.

**Impact / caveat:** Potential nondeterminism and slower tests under loaded CI; no intermittent failure was verified.

**Fix:** Inject a clock or deterministic time advancement; otherwise use bounded synchronization rather than fixed delays.

#### LOW — Documentation roadmap and metrics have stale entries

- README previously listed “MOBA-Style Controls” as upcoming despite its implementation. README now states it is shipped (`README.md` roadmap section); `TODO.md:16-18`, `ButtonConfig.kt:35`, `GamepadEngine.kt:541-547`, and `AimJoystickTest.kt` provide source evidence.
- TODO marks beta/prerelease opt-in incomplete (`TODO.md:103-106`), while preference, endpoint selection, Home switch, and tests exist (`UpdatePreferences.kt:14-26`; `AppUpdateManager.kt:60-73`; `HomeScreen.kt:573-590`; `AppUpdateManagerTest.kt:52-80`).
- `agent.md:623-635` says 353 automated tests (306 Android, 47 backend). Static declaration count reported by audit is 425 `@Test` annotations under Android JVM tests and 56 test/it declarations in backend test files. These are declarations, not executed/pass counts.
- TODO source-size estimates (`TODO.md:112-119`) are stale versus audited current counts: HUD overlay 1,887 lines, ProfileEditScreen 1,444, ProfileEditorScreen 1,178, HomeScreen 1,027, LinuxInputReader 983; GamepadTestScreen 1,838 versus documented ~1,840.

**Status:** README roadmap/capability claims updated in the current working tree. `TODO.md`, `agent.md` metrics, and some source-size estimates remain stale and should be refreshed; test declaration counts must not be presented as pass counts.

## Cross-cutting input, Shizuku, touch, HUD, profiles, controller, backend and security assessment

**Input pipeline:** Source shows binary 32-/64-bit event handling and ASCII `getevent` fallback; stick normalization clamps to [-1,1] (`BinaryInputParser.kt:57-115,222-240`) with tests (`ControllerDetectionTest.kt:192-198`). Engine uses monotonic nanosecond timing and clamps polling to 30–240 Hz (`GamepadEngine.kt:507-509,519-520`); this does not validate advertised end-to-end latency or physical performance. Engine stop releases readers, gyro, processors, haptics and injected pointers (`:641-667`). Exclusive-grab failure remains a user-visible status gap as described above.

**Shizuku and lifecycle:** Shizuku manager has sticky binder-received, binder-dead, permission-result handling and state logging (`ShizukuManager.kt:18-56`); overlay reconnects injector and reader after authorization (`OverlayService.kt:188-205`; `GamepadEngine.kt:669-678`). Reader lifecycle serializes start/stop/restart, tracks processes/streams, closes resources, and uses generation checks (`LinuxInputReader.kt:573-577,595-603,637-645,740-785`). Actual daemon authorization, binder death/reconnection and OEM/API compatibility were not exercised.

**Touch injection:** Pointer pool bounds IDs and preallocates event buffers (`PointerPool.kt:18-48,103-140`); injector serializes pointer changes/injection, recycles MotionEvents in `finally`, and clamps coordinates (`ShizukuTouchInjector.kt:19,49-53,56-103`). However, the two medium findings (gesture-wide cancel with retained pointers; ignored false injection results) should be addressed together with injector-level failure-path tests. Existing UIAutomation stand-in is not proof that the real Shizuku binder path was exercised (`UiAutomationTouchInjector.kt:11-20`; `E2eRig.kt:28-36`).

**HUD/UI:** Home refreshes overlay permission on resume and gates service startup on authorization, overlay access and profile selection (`HomeScreen.kt:63-84,421-431`). Profile edits persist on slider completion and confirmation (`ProfileEditScreen.kt:76-115,317-327,1375-1414`). Screenshot I/O uses IO dispatch and lifecycle cleanup (`VisualHudEditorScreen.kt:34-80`). Layout, HUD edit, and screen reachability tests are present (`ToolbarLayoutTest.kt:66-175`; `HudEditorE2eTest.kt:179-245`; `HomeScreenScrollTest.kt:59-81`). Accessibility semantics concern remains. Diagnostic latency label is inaccurate as detailed above.

**Profiles and data integrity:** Strengths include explicit serialized keys/defaults and compatibility tests; unknown keys tolerated; AtomicFile writes, flush/sync attempts, failure reporting, and cache update after successful write (`ProfileRepository.kt:25-30,248-274`; `ProfileStorageTest.kt:78-89,127-170`; `ProfileRepositoryTest.kt:336-358`). Validation bounds fields and IDs; imported screenshot paths are restricted to app screenshot storage (`ProfileRepository.kt:59-109,187-203,334-342`; `ScreenshotManager.kt:29-37`) with traversal/path tests. File picker strictly decodes UTF-8 and caps input at 1 MB (`ProfileFileReader.kt:12-39`), with boundary tests. Screenshot backup inclusion and file-first profile deletion are implemented; the forced-delete failure test passed in CI. Legacy role migration semantics remain open.

**Controller support and telemetry:** Default Raikiri II registry is intentionally empty pending real evidence, which avoids guessed IDs. Layout inference remains heuristic and synthetic fixtures do not establish hardware support. Diagnostics distinguish no nodes from unavailable Shizuku inspection and combine Android motion ranges with Linux node axes (`DiagnosticsReporter.kt:54-109`). Report sanitization and resource limits need improvement; no actual report injection or large-log impact was demonstrated.

**Backend API and security:** Positive controls include HMAC over method/path/timestamp/body hash, timestamp/signature checks, timing-safe comparison and a 32 KiB body cap (`backend/src/index.ts:112-183`); secure random token generation/normalization/hash (`device-identity.ts:1-18`); parameter-bound SQL, profile structure/size validation and escaped LIKE wildcards (`index.ts:402-518,520-522,727-764,831-914`); trigger-maintained vote counters and cascade schema (`schema.sql:27-75`). Anti-replay now fails closed on missing/error D1 and rate-limit helpers deny on D1 failures; regression tests passed in CI. The Android `APP_SECRET` remains in `BuildConfig` and used by the client (`build.gradle.kts:29-45,58`; `CommunityApiClient.kt:120-135`), with source explicitly acknowledging extractability and that it is not authentication. Device tokens remain copyable/falsifiable and lack hardware attestation (`backend/src/index.ts:958,1105-1111`). `/api/stats` returns per-device model, OS, country, activity timestamps and a device-hash prefix (`:1203-1205,1428-1453`). Do not treat embedded shared HMAC as authentication; protect sensitive statistics with server-side authorization or reduce/aggregate returned detail. No APK extraction, deployed backend, live D1, or hardware-backed behavior was tested.

## Build, dependency, test and documentation status

GitHub Actions run [#18](https://github.com/Only7rb-coder/android-open-mapper-raikiri2/actions/runs/52446232465) at commit `b521fff256c0a8a046a29ea04c29e209baa4af8b` passed backend tests (49/49 across 4 files), the moderate-level npm audit gate (zero vulnerabilities), Android JVM unit tests, debug APK assembly, and Android lint. It uploaded `openmapper-debug-apk-18`. Local `npm test` also passed 49 tests across 4 files, and `npm ci` reported zero vulnerabilities. The sandbox has no Android SDK, so Android verification came from GitHub-hosted CI. Connected instrumentation remains absent from PR CI. CI annotations included a cache restore warning and Node.js 20 deprecation warnings for actions; neither caused job failure.

The static audit counted 45 Android JVM test classes, 39 instrumentation classes, and 4 backend test files; static declaration totals came from an earlier snapshot and are not pass counts. The current backend result is 49/49 tests locally. Instrumentation uses scripted gamepad and UIAutomation injection harnesses with teardown (`E2eRig.kt:24-45,83-89`), and helper polling uses bounded conditions (`Waiting.kt:5-21`). PR CI omits emulator tests; fixed sleeps remain in a timing-sensitive JVM test.

The refreshed backend dependency lockfile had zero npm-reported vulnerabilities locally and in run #18; backend CI enforces `npm audit --audit-level=moderate`. This is not a Gradle dependency audit. Secret/key presence in the actual GitHub environment, release publication history, deployed D1 schema state, and artifact signing state were not verified.

## Verified strengths

- Main activity is sole launcher and exported; overlay service is non-exported (`AndroidManifest.xml:68-89`). `OverlayService` checks overlay permission before adding windows and stops without it (`OverlayService.kt:266-273`). It declares special-use foreground service configuration and uses typed `startForeground` on Android 14+ (`AndroidManifest.xml:80-89`; `OverlayService.kt:283-299,325-329`). Crash logging is installed in `OpenMapperApp.onCreate` (`OpenMapperApp.kt:11-17`).
- Reader lifecycle cleanup and generation guards prevent stale restart; engine stop releases major subsystems. Gyro accumulation is synchronized, rejects intervals outside 0–200 ms, supports discard on camera pause, and has focused tests (`GyroSource.kt:84-120`; `GyroSourceTest.kt:8-64`).
- Profile serialization and storage have meaningful compatibility, failure, sanitization, and traversal tests. Import byte/UTF-8 constraints are explicit.
- Backend uses cryptographic randomness for tokens, validates and hashes identity, parameterizes SQL, bounds request bodies/profile inputs, and keeps vote aggregate changes transactional via triggers.
- CI permissions are scoped (`ci.yml:20-22`; `release.yml:14-15`); local properties and keystores are excluded from Git (`.gitignore:26-28,50-52`); no tracked keystore/local.properties was found in the audited inventory.
- `REFACTOR_PLAN.md:3,27-32` accurately describes the single-module status and intentional empty verified-controller registry. README now documents unsupported/unverified Raikiri II transports and does not claim measured latency. Delivered cursor/combo/MOBA implementation is supported by source and tests.

## Hardware- and environment-dependent limitations

No physical Android device, emulator, Shizuku daemon, real game, Bluetooth/USB controller, or live Cloudflare/D1 deployment was used in these audits. Consequently, actual EVIOCGRAB availability, controller axis layouts/firmware variants, gyro sensor behavior, latency, hotplug timing, touch acceptance, Android-version foreground-service enforcement, overlay behavior, Bluetooth denial behavior, TalkBack experience, OEM binder compatibility, D1 outage/concurrency behavior, and release secret configuration remain unverified. README no longer makes sub-0.5 ms or zero-allocation/GC performance claims; it explicitly says end-to-end latency and achieved polling rates have not been benchmarked.

## Prioritized implementation order

1. **Improve backend outage semantics:** CI verified missing/error-D1 anti-replay and rate-limit/vote regressions. Improve rate-limit outage responses from quota-style 429/generic telemetry throttle to an explicit 503; add monitoring/alerting and test live D1 outage behavior.
2. **Validate release policy:** Exercise manual dispatch false/true and tag-push paths; confirm a real signed artifact is verified before publication without publishing an unintended public release.
3. **Correct touch-state consistency:** Specify cancel semantics, handle false injection results, define cleanup/recovery, add real injector-boundary tests with rejected DOWN/UP and multi-pointer cases.
4. **Improve Android input-mode signaling:** Communicate EVIOCGRAB status and avoid implying exclusive mode when grab failed; the Bluetooth metadata read is now guarded but still needs denial-path validation.
5. **Complete persistence integrity:** Screenshot backup and file-first deletion are implemented; run their tests and decide/version legacy role migration.
6. **Improve trust boundaries and diagnostics:** Stop treating embedded HMAC as authentication; protect or minimize `/api/stats`; sanitize all diagnostic fields and bound crash-log/report retention.
7. **Improve correctness feedback and accessibility:** Rename the event-period metric (currently displayed as latency); expose HUD canvas controls accessibly; add layout override/captured controller fixtures as evidence becomes available.
8. **Raise verification signal:** Add PR emulator smoke tests; make timing tests deterministic; assess Gradle dependency auditing. Android/backend CI passed run #18, and backend npm audit is gated.
9. **Refresh remaining docs/hardware matrix:** Update stale `agent.md` test counts/source-size figures, distinguish declaration counts from pass counts, and document which controller transports/Android versions have been physically validated. Do not populate controller IDs without captures.

## Agent failures and area coverage

All ten supplied audit areas returned findings/summaries; the supplied aggregate explicitly reports `Failed areas: []`. Therefore **completed areas: 10; failed areas: none**. This is completion of the static audit assignments only, not runtime validation.

## Follow-up implementation update

- `ShizukuTouchInjector` now checks the Boolean result of normal pointer event injection. On rejection/exception it attempts an `ACTION_CANCEL` for the active pointer set and clears local state. A pointer is retained until its UP event is accepted; failed DOWN during a handoff stops the stale UP attempt. `cancelTouch` now emits a gesture-wide cancel containing the active pointer set, matching Android `MotionEvent` semantics. Hardware/Binder behavior and injector-specific end-to-end tests remain unverified.
- Backend rate-limit helpers now distinguish persistent D1 errors from exhausted quotas: D1 outages return HTTP 503, while ordinary limits remain 429. Telemetry no longer responds with a success-shaped throttle result when the rate-limit store is unavailable. `npm ci` reported zero vulnerabilities and backend tests passed 50/50 locally.
- Local Android verification passed with SDK 34/JDK 17: `lintDebug`, `testDebugUnitTest` (426 tests, zero failures), and `assembleDebug`; `apksigner` verified the debug APK with the v2 scheme. The build logged a non-fatal SDK XML version mismatch warning. No emulator or physical device was available, so input, Shizuku, root, and controller behavior remain unverified.
- Root detection and root-based touch injection are still not implemented. The current touch-injection path remains Shizuku-backed; root shell availability alone would not provide the wrapped `IInputManager` binder or prove multi-touch injection readiness. Do not label the app “Root Active” until a real privileged backend and readiness flow exist.
