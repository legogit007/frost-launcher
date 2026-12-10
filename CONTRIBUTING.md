# Contributing to Frost Launcher

Thanks for helping. Bug reports, ideas and pull requests are all welcome.

## Reporting bugs and ideas

Use the [issue templates](https://github.com/legogit007/frost-launcher/issues/new/choose). Please
leave out anything personal: account names, network addresses, serial numbers. Security problems
go through [SECURITY.md](SECURITY.md), never a public issue.

## Pull requests

1. Open an issue first for anything bigger than a small fix, so we can agree on the approach.
2. Keep each pull request to one change, with tests for new behaviour.
3. Before you push, run:

    ```bash
    ./gradlew :app:testDebugUnitTest :app:lintDebug
    ```

    ```bash
    ktlint '**/*.kt' '**/*.kts' '!**/build/**'
    ```

    ```bash
    detekt --input app/src,baselineprofile/src --config config/detekt/detekt.yml --build-upon-default-config
    ```

    ```bash
    npx prettier --check "**/*.{md,json,yml,yaml}"
    ```

    CI runs the same checks, plus a release build and a secret scan.

4. Try the change on a TV or an Android TV emulator with the D-pad only, and say which device and
   Android version in the pull request.

## Code style

- [Android Kotlin style guide](https://developer.android.com/kotlin/style-guide), checked by
  ktlint (`.editorconfig`).
- UI → ViewModel → repository; one `uiState` `StateFlow` per screen; fakes, not mocks, in tests.
- Sizes in design points (`80.pt`) on the 1920×1080 canvas.
- Every screen must work with a remote alone.
- Settings text: categories in Title Case, rows and values in sentence case; a one-sentence
  summary has no full stop.
- Anything that changes what data leaves the device needs a matching update to
  [docs/PRIVACY.md](docs/PRIVACY.md).

## Licence

By contributing, you agree that your contributions are licensed under the
[Apache License 2.0](LICENSE).
