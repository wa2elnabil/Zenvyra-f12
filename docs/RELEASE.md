# Zenvyra release pipeline

## License

- Source and project license: [Apache License 2.0](../LICENSE)
- Third-party notices: [NOTICE](../NOTICE)
- Bundled font licenses: [FONT_LICENSES/](../FONT_LICENSES/)

## Local release build

```bash
bash scripts/fetch-native-libs.sh
# Optional signing (never commit the keystore):
export ZENVYRA_KEYSTORE_PATH=/path/to/release.jks
export ZENVYRA_KEYSTORE_PASSWORD=...
export ZENVYRA_KEY_ALIAS=...
export ZENVYRA_KEY_PASSWORD=...
./gradlew :app:assembleRelease
bash scripts/checksum-apks.sh app/build/outputs/apk/release
```

Outputs land under `app/build/outputs/apk/release/`:

- `app-arm64-v8a-release.apk` (preferred on modern phones)
- `app-armeabi-v7a-release.apk`
- `app-x86_64-release.apk`
- `app-x86-release.apk`
- `app-universal-release.apk` (when universal split is enabled)
- `SHA256SUMS.txt`

Release builds enable R8 minify and resource shrinking (`app/build.gradle.kts`).

## CI

| Workflow | Trigger | Output |
|----------|---------|--------|
| `.github/workflows/build.yml` | push to `main`, manual | Debug ABI-split APKs + SHA256SUMS |
| `.github/workflows/release.yml` | tag `v*`, manual | Release ABI-split APKs + SHA256SUMS on GitHub Releases |

Release signing secrets (optional):

- `ZENVYRA_KEYSTORE_BASE64` — base64 of the PKCS12/JKS file
- `ZENVYRA_KEYSTORE_PASSWORD`
- `ZENVYRA_KEY_ALIAS`
- `ZENVYRA_KEY_PASSWORD`

Without secrets, CI still produces minified release APKs that are **unsigned**. F-Droid and other rebuilders sign with their own keys.

## F-Droid / Obtainium

- Fastlane metadata: `fastlane/metadata/android/en-US/`
- Mirror texts: `metadata/en-US/`
- Obtainium can track the GitHub repository Releases; verify packages with `SHA256SUMS.txt`.

## Versioning

Bump together in `app/build.gradle.kts`:

- `versionCode` (integer, always increase)
- `versionName` (semver string)

Add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` for store listings.
