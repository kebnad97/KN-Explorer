# Signed release APK (one-time setup)

A signed APK can be updated over the previous install. Keep the keystore file safe: if you lose it you can never update the app again (you would have to uninstall first).

## 1. Create the keystore (Windows cmd, once)
```
keytool -genkeypair -v -keystore kn-explorer.jks -alias knexplorer -keyalg RSA -keysize 2048 -validity 10000
```
`keytool` comes with Java (or Android Studio's `jbr\bin`). Choose a password, answer the questions, and back up `kn-explorer.jks` somewhere safe. Never commit it.

## 2. Turn it into text (PowerShell)
```
[Convert]::ToBase64String([IO.File]::ReadAllBytes("kn-explorer.jks")) | Set-Clipboard
```

## 3. Add 4 secrets on GitHub
Repo → Settings → Secrets and variables → Actions → New repository secret:

| Name | Value |
|---|---|
| `KN_KEYSTORE_BASE64` | the text copied in step 2 |
| `KN_KEYSTORE_PASSWORD` | the keystore password |
| `KN_KEY_ALIAS` | `knexplorer` |
| `KN_KEY_PASSWORD` | the key password (same as the keystore one if you pressed Enter) |

## 4. Build
Actions → "Release APK" → Run workflow. Download **KN-Explorer-release** from the run page.
To also publish a GitHub Release page: `git tag v0.12.0` then `git push origin v0.12.0`.

If the release build fails in R8 (minify), paste me the error. Quick workaround: set `isMinifyEnabled = false` in `app/build.gradle.kts`.
