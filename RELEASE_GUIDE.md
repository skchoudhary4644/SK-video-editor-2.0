# SK Video Editor Pro — Signed APK & GitHub Releases Guide
**Developer:** SK EDUCATION  
**Package ID:** `com.skvideoeditor.pro`

## 1. Generate a Release Signing Keystore
Run once on your machine (keep the `.jks` file private and never commit it to Git):

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

## 2. Build Debug & Signed Release APKs Locally
```bash
# Debug APK
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Signed Release APK
export KEYSTORE_PATH="$(pwd)/my-upload-key.jks"
export STORE_PASSWORD="YOUR_STORE_PASSWORD"
export KEY_PASSWORD="YOUR_KEY_PASSWORD"
./gradlew :app:assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk
```

## 3. Automated GitHub Actions Build & GitHub Releases
1. Encode your keystore to Base64:
   ```bash
   base64 -w 0 my-upload-key.jks
   ```
2. In your GitHub repository, open **Settings → Secrets and variables → Actions** and add:
   - `RELEASE_KEYSTORE_BASE64`: the Base64 string above
   - `RELEASE_STORE_PASSWORD`: your keystore password
   - `RELEASE_KEY_PASSWORD`: your key password
3. Tag a release to trigger automatic APK building and publishing to **GitHub Releases**:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```
