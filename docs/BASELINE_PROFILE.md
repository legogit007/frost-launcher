# Baseline and Startup Profiles

Frost ships a Baseline Profile for its own code, so a fresh install runs the launcher's startup
and home-screen browsing ahead-of-time compiled instead of partly interpreted. The same run writes
a Startup Profile, which release builds use to put startup classes in the first dex file.

The generated files live in `app/src/release/generated/baselineProfiles/` and are committed.
Release builds never regenerate them (`automaticGenerationDuringBuild = false`), because that
needs a device.

## Regenerating

Do this after larger changes to startup, the home screen or Quick Settings.

1. Connect an Android TV running Android 13 or newer (older ones must be rooted), with Frost
   holding the Home role and some shows in Continue watching.
2. If Frost is already installed and signed with the release key, put `keystore.properties` in
   place and make sure `versionCode` is not lower than the installed one, so the profiling builds
   install over it and keep its data.
3. Run, keeping the APKs installed afterwards (by default the test run uninstalls them, which
   would clear Frost's settings):

    ```bash
    ./gradlew :app:generateBaselineProfile -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
    ```

The generator (`baselineprofile/.../BaselineProfileGenerator.kt`) cold-starts Frost as Home,
waits for the app grid and the Continue watching row, moves around the grid, the dock and the
full-screen Featured row with the D-pad (never Select), and opens Quick Settings.

Quick Settings normally opens on a held Home button, which only the Home button service sees.
The profiling build (`nonMinifiedRelease`) adds `profiling.QuickSettingsToggleReceiver`, guarded
by the `DUMP` permission, so the generator can open it with a broadcast. It is not part of
release builds, and its class is filtered out of the profile.

Macrobenchmark restarts the app with `am force-stop`, and Android then turns off the app's
accessibility service. Check Settings › Accessibility afterwards.

## Measuring startup

```bash
./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=app.frostlauncher.baselineprofile.StartupBenchmark \
    -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true
```

`StartupBenchmark` measures ten cold starts with no ahead-of-time compilation
(`CompilationMode.None`) and ten with the Baseline Profile (`CompilationMode.Partial`).
