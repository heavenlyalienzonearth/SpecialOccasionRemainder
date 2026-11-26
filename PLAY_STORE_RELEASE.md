# Google Play Store Release Guide (Android App Bundle `.aab`)

1. **Update Production API URL**:
   In `android/app/build.gradle.kts`, update the `release` `buildConfigField("String", "BASE_URL", ...)` to your HTTPS Hostinger API domain.

2. **Generate an Upload Keystore** (keep `.jks` out of Git — it is already ignored by `.gitignore`):
   ```bash
   keytool -genkey -v -keystore release-keystore.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
   ```

3. **Configure Signing in `android/app/build.gradle.kts`**:
   Add a `signingConfigs { create("release") { ... } }` block reading credentials from `keystore.properties` or environment variables, and assign `signingConfig = signingConfigs.getByName("release")` inside `buildTypes.release`.
   Note: `isMinifyEnabled = true`, `isShrinkResources = true`, and `proguardFiles(...)` are already enabled in `android/app/build.gradle.kts`.

4. **Build the Signed App Bundle (`.aab`)**:
   Open the `android/` folder in Android Studio or run via Gradle:
   ```bash
   cd android
   ./gradlew bundleRelease
   ```
   The generated bundle will be at:
   `android/app/build/outputs/bundle/release/app-release.aab`

5. **Upload to Google Play Console**:
   Upload `app-release.aab` under **Testing -> Internal testing** or **Production -> Create new release**.
