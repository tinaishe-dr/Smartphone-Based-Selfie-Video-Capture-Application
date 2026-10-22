# FaceCapture

FaceCapture is a Java Android app for recording short selfie videos linked to a five-digit subject ID. Users can scan a printed barcode or enter the ID manually, position their face in the guide, and save the recording to a selected folder.

Current version: **1.2** (`versionCode` 5).

## Features

- Barcode scanning with Google ML Kit and CameraX.
- Five-digit subject IDs, including leading zeros.
- Repeated-read validation to reduce accidental IDs from camera movement.
- Front-camera preview with face-position and distance guidance.
- Three-second countdown followed by an approximately five-second recording (the recording timer is configured for 5.5 seconds).
- MP4 files named with the subject ID and timestamp, for example `37532_20261022_170643.mp4`.
- Folder selection and storage-space information.
- A **Next Subject** action to return to scanning.

## Requirements

- Android Studio with support for Android Gradle Plugin **8.13.2**.
- **JDK 21**, used for the verified builds. Java source and target compatibility are set to Java 11.
- Android SDK **36** for compilation.
- Gradle **8.13**, supplied through the included wrapper.
- An Android phone with front and rear cameras for end-to-end testing.

The project declares Android 7.0 / API 24 as its minimum version and targets API 36. However, the selected-folder recording path currently uses an API 26 method without an API-level guard; see **Known limitations** before deploying to Android 7 devices.

## Open and build

1. Clone the repository or extract the source ZIP.
2. Open the project folder containing `settings.gradle.kts` in Android Studio.
3. Install Android SDK 36 when prompted and select JDK 21 as the Gradle JDK.
4. Allow Gradle to sync and download dependencies. Android Studio creates the machine-specific `local.properties` file.
5. Connect a phone with USB debugging enabled and run the `app` configuration.

From PowerShell in the project root:

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

On macOS or Linux, use `./gradlew` instead of `.\gradlew.bat` (run `chmod +x gradlew` if needed).

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Debug APKs are for development and testing; production distribution requires a signed release build.

## Capture a video

1. Grant the permissions requested by the app.
2. Optionally choose **Change Directory** to select the recording folder.
3. Tap **Scan Barcode**. Fit one complete barcode inside the guide and hold the phone steady.
4. Check that the accepted ID matches the number printed on the label. Alternatively, enter exactly five digits manually.
5. Tap **Continue to Selfie Capture**.
6. Follow the face-position and distance instructions, then tap **Start Recording**.
7. Remain still through the countdown and recording. Wait for the save confirmation.
8. Tap **Next Subject** for the next capture.

Without a custom folder, recordings are saved under the app's external-files Movies directory in a `FaceCapture` subfolder. Copy recordings you need to retain before uninstalling the app.

## Barcode reliability

Version 1.2 replaces acceptance of the first decoded value with validation across camera frames:

- Only exactly five ASCII digits are accepted; letters and other lengths are rejected.
- At least five matching observations must span at least 800 milliseconds.
- Observations must retain the same barcode format and remain within a small position/size tolerance.
- Gaps over 500 milliseconds, conflicting values, missed reads, and processing failures reset validation.
- The full barcode must fit inside the guide and occupy at least 40% of its width.
- More than one detected barcode overlapping the guide prevents acceptance.
- Coordinate mapping accounts for image rotation.
- Starting a new scan clears the previous ID, and results from older scan sessions are ignored.

These checks reduce transient misreads; they cannot guarantee that a damaged or consistently misdecoded barcode will be read correctly. Verify the displayed ID against the printed label before continuing. If scanning does not complete, improve lighting, avoid glare, and keep neighboring labels outside the guide.

## Video color compatibility

`FaceCaptureApplication` disables CameraX 1.6.2's `MediaCodecDefaultDataSpaceQuirk`, allowing the encoder to use its native SDR color defaults. This removed a green tint in recordings on the tested Motorola edge plus 5G UW (2022).

The setting applies to **all devices**, while other CameraX compatibility quirks remain enabled. Preview and recording also share a camera stream through an `OverlayEffect` that draws no overlay.

This workaround uses a restricted CameraX API. Keep the CameraX modules aligned at **1.6.2** unless the workaround is reviewed and retested. Color accuracy has been confirmed on the reported Motorola, not every Android model; compare preview and saved video when qualifying another device.

## Main source files

- `app/src/main/java/com/example/facecapture/MainActivity.java` — scanning, ID entry, and storage selection.
- `app/src/main/java/com/example/facecapture/StableBarcodeTracker.java` — repeated-read and stability validation.
- `app/src/main/java/com/example/facecapture/SelfieCaptureActivity.java` — face guidance, countdown, recording, and saving.
- `app/src/main/java/com/example/facecapture/FaceCaptureApplication.java` — application-wide camera color configuration.
- `app/src/test/java/com/example/facecapture/StableBarcodeTrackerTest.java` — barcode validation regression tests.
- `app/src/main/res/` — layouts, strings, and launcher artwork.

## Validation and known limitations

For version 1.2, the debug APK built successfully and all nine barcode tracker regression tests passed, along with the existing example unit test. These tests exercise validation logic, not the camera or ML Kit decoder on a physical phone. The barcode changes still require real-device testing with the intended label sheets.

Android lint reports five existing errors involving:

- An API 26 recording call while the declared minimum SDK is 24.
- Storage permission flag validation in the two activities.
- Missing experimental-image API opt-ins in the selfie activity.

These findings do not prevent the debug APK from compiling, but `lintDebug` does not currently pass. Address them before treating the app as release-ready across its declared Android versions.

## Updating GitHub

Commit the source, resources, tests, Gradle build files, and wrapper, including `gradle-wrapper.jar`. Include the new `FaceCaptureApplication.java` and `StableBarcodeTracker.java` files and all launcher foreground images.

Do not commit build outputs, `.gradle/`, `local.properties`, signing keys, or captured subject videos. Source ZIPs supplied with the app exclude generated build files and local IDE settings.
