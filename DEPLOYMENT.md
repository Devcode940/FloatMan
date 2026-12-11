# HangMan Deployment Guide

This guide outlines the prerequisite toolchain installations (Java, Android SDK, Gradle) and the steps required to build, test, and deploy the **HangMan** Android application.

---

## 📋 Prerequisites & Environment Setup

### 1. Install Java Development Kit (JDK)
HangMan requires **JDK 11** or **JDK 17** to compile Kotlin and Jetpack Compose code.
- **Ubuntu / Debian**:
  ```bash
  sudo apt update
  sudo apt install openjdk-17-jdk -y
  ```
- **macOS (via Homebrew)**:
  ```bash
  brew install openjdk@17
  ```
- **Verify Installation**:
  ```bash
  java -version
  ```

### 2. Install Android SDK & Command Line Tools
Ensure you have the Android SDK installed with API level 36 (or compatible SDK tools).
- **Environment Variable**: Set `ANDROID_SDK_ROOT` in your shell profile (`~/.bashrc` or `~/.zshrc`):
  ```bash
  export ANDROID_SDK_ROOT=$HOME/Android/Sdk
  export PATH=$PATH:$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$ANDROID_SDK_ROOT/platform-tools
  ```
- **Accept SDK Licenses**:
  ```bash
  sdkmanager --licenses
  ```

---

## 🏗️ Building and Testing the Application

### 1. Clone or Open Project
Navigate to the project root directory:
```bash
cd /path/to/hangman
```

### 2. Run Unit Tests
Verify app logic and database encryption with Robolectric / JUnit unit tests:
```bash
./gradlew :app:testDebugUnitTest
```

### 3. Build Debug APK
Compile the debug build bundle:
```bash
./gradlew assembleDebug
```
The output APK will be located at:
`app/build/outputs/apk/debug/app-debug.apk`

### 4. Build Release APK / AAB
To build a release bundle signed with your upload keystore:
```bash
export KEYSTORE_PATH="/path/to/my-upload-key.jks"
export STORE_PASSWORD="your_store_password"
export KEY_PASSWORD="your_key_password"
./gradlew bundleRelease
```
The Android App Bundle (.aab) will be located at:
`app/build/outputs/bundle/release/app-release.aab`

---

## 📱 Publishing to Google Play Console
1. Log in to the [Google Play Console](https://play.google.com/console).
2. Create a new app named **HangMan** with package name `com.devcode.hangman`.
3. Complete store listing details, content ratings, and privacy policy.
4. Upload the signed `.aab` file (`app-release.aab`) to the Production or Internal Testing track.
5. Submit for review.
