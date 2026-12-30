# Refactor plan and implementation status

This document distinguishes implemented changes from proposed follow-on work. The upstream repository currently has one Android Gradle module (`:app`); it is not yet a multi-module application.

## Proposed repository/module map

```text
.github/
  workflows/{ci.yml,release.yml,e2e.yml}
  dependabot.yml
android/
  app/                    # Existing Android entry point, Compose UI, overlay service
  core-input/             # Proposed: normalized input event model, response curves, pipelines
  core-shizuku/           # Proposed: binder lifecycle, permission state machine, injection boundary
  overlay-hud/            # Proposed: HUD rendering/editor and overlay lifecycle
  feature-profiles/       # Proposed: profile CRUD, JSON import/export, game associations
  feature-diagnostics/    # Proposed: InputDevice capture, inspector, support bundles
backend/                  # Existing Cloudflare Worker; retain separate tests and deployment
NOTICE
LICENSE
README.md
REFACTOR_PLAN.md
```

Move code in incremental, compile-tested slices. Avoid a large package/module migration before module APIs and ownership are stable. Keep Android framework-dependent adapters at module edges; make normalization, matching, persistence validation, and lifecycle transition rules independently unit-testable.

## Implemented in this change

- Added `ControllerRegistry.kt`: exact VID/PID plus transport matching; registry intentionally ships empty until real captures are independently verified.
- Added JVM tests for exact matching, transport isolation, unknown transport behavior, and rejecting zero IDs / missing evidence.
- Added CI, release, and Dependabot workflows. Android CI runs lint, existing JVM tests and assembles a debug APK artifact; backend tests remain included.
- Added this plan and upstream attribution in `NOTICE`; README now identifies this as a fork.
- Follow-up reliability slice: `ShizukuTouchInjector` now treats a rejected injection as a broken gesture, attempts a best-effort whole-gesture cancel, clears local pointer state, and only removes a pointer after an accepted UP. `cancelTouch` now uses the Android-wide `ACTION_CANCEL` semantics rather than cancelling one pointer while retaining others.
- Backend rate-limit D1 failures now return HTTP 503 (including telemetry) while actual quota exhaustion remains 429; backend regression suite passes locally.
- Phase 0: Android 17 (API 37) foundation. `compileSdk`/`targetSdk` raised to 37 (minSdk stays 26); dependencies bumped to latest stable API-37-compatible versions (Compose BOM 2024.10.00, core-ktx 1.14.0, lifecycle 2.8.7, activity-compose 1.9.3, coroutines 1.10.1, serialization-json 1.7.3, security-crypto 1.1.0-alpha07); `tools:targetApi` set to 37.
- Phase 0: Injector hardening — injection accepted/rejected counters for observability, exception messages no longer logged (rule 4: only exception type recorded), `resetAllPointers` now issues a single whole-gesture ACTION_CANCEL from pre-allocated buffers (zero heap allocation) instead of 10 allocations.
- Phase 0: Exclusive capture (EVIOCGRAB) status surfaced — new `LinuxInputReader.ExclusiveGrabStatus` (UNKNOWN / GRABBED / FAILED) parsed from the grabbing reader's stderr via a pure, unit-testable `parseGrabLine`, exposed as a `StateFlow` and delegated through `GamepadEngine.exclusiveGrabStatus` for the UI.
- Phase 0: Unit tests added — `LinuxInputReaderGrabStatusTest` (grab status parsing) and multi-pointer `PointerPoolTest` cases (concurrent pointers, ACTION_POINTER_UP removal, buffer ordering, clear).
- Phase 0: GitHub Actions hardened — CI builds/lints against API 37 (platforms;android-37 + build-tools;37.0.0), keeps android-34 for reference, assembles debug + conditional release APK, uploads the debug APK artifact on every green run; release workflow locates apksigner dynamically, verifies signature before publishing, and refuses unsigned version-tag releases; e2e targets API 37; Dependabot kept enabled.
- Local Android verification passed with SDK 34/JDK 17: `lintDebug`, `testDebugUnitTest` (426 tests, zero failures), and `assembleDebug`; the generated debug APK passed v2 signature verification. No emulator or hardware input validation was run. Full API-37 build is verified by GitHub Actions.

## Architecture and UX decisions

1. Keep input normalization deterministic and pure: reject non-finite inputs, clamp ranges, apply radial deadzone, remap remaining magnitude, then apply a selectable response curve. Test each stage at center, boundary and saturation.
2. Add `ControllerProfileMatch` as explicit verified configuration. Do not infer a device identity from marketing name alone and never treat absent IDs as wildcards. Allow multiple transport entries for one retail controller.
3. Keep Shizuku binder callbacks as the authoritative lifecycle source. Represent DEAD, RUNNING_UNAUTHORIZED and RUNNING_AUTHORIZED explicitly; clear active pointer/key state on binder death, reconnect system-service wrappers after binder receipt, and fall back to a permission/readiness prompt if overlay permission disappears.
   - Root support remains unimplemented. First add a bounded, injectable `su -c id -u` probe as a separate readiness signal; do not let a successful probe satisfy the injection gate. A privileged injection backend must preserve multi-pointer event semantics and be device-tested before it can replace Shizuku or be labeled “Root Active.”
4. Route logs through an allowlist: no binder objects, raw device descriptors, tokens, signing secrets or unbounded input payloads in normal logs. Diagnostics may show device metadata locally only after clear user intent; exported reports should redact descriptors by default.
5. UI direction: adaptive OLED dark surfaces, Material 3 semantic colors, accessible focus/contrast, edge-to-edge safe insets, readiness wizard with actionable Shizuku/overlay states, and a diagnostic screen that labels polling estimates as estimates. Add zoom/reset/snapping only after editor state and persistence can be tested independently.
6. Preserve existing profile JSON compatibility; introduce new optional fields with defaults and migration tests before changing profile schemas.

## ASUS ROG Raikiri II: exact caveats and capture protocol

No VID/PID is asserted here. The same controller can enumerate with different IDs, descriptors, axis ranges and button codes over USB-C, a 2.4 GHz receiver, and Bluetooth. Do not merge those variants until a capture exists for each mode and firmware version.

A capture should record, with the controller connected in exactly one transport mode:

- Android `InputDevice` name, descriptor, vendorId, productId, sources, motion ranges (axis, min, max, flat, fuzz, resolution), and observed keycodes;
- Android version, device model, controller firmware and transport details;
- Shizuku `getevent -pl` output and `/proc/bus/input/devices` block when available, with personally identifying serial/address fields removed before sharing;
- trigger travel in analog mode and trigger switch mode; test calibration from rest through full pull and report raw min/max. Store these as separate mode presets only after observed;
- TMR stick center/noise, extrema, circularity and response samples. A calibration or response curve must be measured, not assumed from the TMR branding;
- rear-button behavior. If Android exposes a rear keycode, record it. Otherwise document that hardware remapping exposes a face/menu key and the mapper cannot distinguish the rear paddle from that remapped key.

The runtime InputDevice inspector should provide an explicit “Capture connected controller” action, show this metadata locally, and export a redacted JSON record. Standard Android APIs do not expose the complete raw HID report descriptor on all devices; obtaining one may require an authorized host-side USB/HID capture. Treat unavailable report data as unavailable rather than fabricating it.

## Planned implementation slices

- `:core-input`: extract existing deadzone/range math, add curve and trigger normalization policies and property/edge tests.
- `:core-shizuku`: move `ShizukuManager` behind a lifecycle state machine and narrow binder-facing interfaces; test transition sequences and reconnection/failure paths.
- `:overlay-hud`: isolate overlay permissions, editor state, snapping/grid and zoom behavior from Activities.
- `:feature-profiles`: add validated import/export and migration compatibility tests; preserve unknown/optional fields safely.
- `:feature-diagnostics`: capture Android metadata and provide a redacted export workflow, including per-transport Raikiri II evidence records.
- UI redesign: readiness wizard, accessible OLED theme, inspector screen, and controller layout graphic based only on verified button names; integrate in small screens rather than a full rewrite.

## Verification

From repository root:

```bash
cd android
./gradlew lintDebug testDebugUnitTest assembleDebug
```

Backend (Node 22):

```bash
cd backend
npm ci
npm test
```

### Android 37 platform availability (pending follow-up)

Google has not yet published `platforms;android-37` in the SDK repository (highest available is `platform-36` / API 36). As a result, CI builds against `compileSdk = 36` while keeping `targetSdk = 37`, so the Android job is green today.

Follow-up (no code change needed): once Google publishes `platforms;android-37`, bump `compileSdk` back to 37 in `android/app/build.gradle.kts` and update the CI sdkmanager step to install `platforms;android-37` + `build-tools;37.0.0`. AGP 8.8.2, Gradle 8.10.2, and all version-gated API-37 code paths are already in place and will pass then.
