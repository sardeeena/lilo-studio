# Contributing

## Before changing code

- Check existing issues and pull requests to avoid duplicate work.
- Keep changes focused and preserve established app behavior.
- Do not commit signing keys, passwords, local SDK paths, private media, or generated build outputs.

## Android checks

Run the checks relevant to your change:

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

For release-sensitive changes, also run:

```bash
./gradlew lintRelease assembleRelease bundleRelease
```

The GitHub Actions Android CI workflow runs unit/Robolectric tests, lint, and a debug build for pull requests and pushes to `main`.

## Pull requests

- Explain the user-visible behavior and why the change is needed.
- Include tests for new behavior and regression fixes.
- Call out migration, permission, backup, and device-specific implications.
- Do not include release version bumps in feature PRs; prepare a separate release PR after the feature work is merged and verified.
- Do not claim physical-device validation unless the change was actually tested on a device.
