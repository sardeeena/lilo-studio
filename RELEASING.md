# Signed Android releases

Lilo Studio releases are built from version tags (for example, `v1.0.0`) and published as a signed APK and Android App Bundle on GitHub Releases.

## One-time signing setup

Create a dedicated upload keystore on a trusted device. Keep the original keystore and passwords in a secure offline backup. **Never commit the keystore or passwords to this repository.** Losing the keystore can prevent updates signed with the same application identity.

The release Gradle configuration expects:
- Keystore file path from `KEYSTORE_PATH`
- Keystore password from `STORE_PASSWORD`
- Key password from `KEY_PASSWORD`
- Key alias: `upload`

Add these repository Actions secrets under **Settings → Secrets and variables → Actions → New repository secret**:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Base64-encoded contents of the `.jks` keystore |
| `RELEASE_STORE_PASSWORD` | Keystore password |
| `RELEASE_KEY_PASSWORD` | Key password |

To base64-encode the keystore in Termux/Linux without line breaks:

```sh
base64 -w 0 ~/lilo-release/lilo-upload.jks
```

Copy the complete output into `RELEASE_KEYSTORE_BASE64`. Do not paste the keystore or passwords into source files, issues, or pull requests.

## Publish

After the three secrets are configured and the release branch is merged, create and push a version tag:

```sh
git tag -a v1.0.0 -m "Lilo Studio 1.0.0"
git push origin v1.0.0
```

The **Android Release** workflow verifies the signature, runs unit tests and release lint, builds `app-release.apk` and `app-release.aab`, and attaches both to the GitHub Release. The workflow intentionally fails early with a clear message if signing secrets are missing.

## Important

- Keep at least two secure backups of the upload keystore and its passwords.
- Never rotate or replace the upload key casually after distributing the app.
- CI debug APKs are signed with a different debug key and cannot be updated in-place with the release APK. Android may require uninstalling the debug build first; uninstalling clears app-private library metadata and settings, but not the original media files.
- This workflow publishes to GitHub Releases. Google Play publication is a separate step and requires Play Console access and store listing/Data safety declarations.
