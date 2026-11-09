# FaceCapture

FaceCapture is an Android app for capturing short selfie videos linked to a subject ID containing five digits and an optional session letter. It supports barcode scanning, manual ID entry, face-position guidance, and local video storage.

**Version:** 1.5

## Features

- Scan subject barcodes or enter an ID such as `37532A` manually.
- Validate repeated barcode reads to reduce misreads during camera movement.
- Reject incomplete barcodes and multiple detected barcodes overlapping the scan guide.
- Position the subject using a live front-camera preview and face guide.
- Save new selfie recordings mirrored horizontally to match the front-camera preview. Text in the recorded image is mirrored too; existing videos are not changed.
- Record an approximately five-second video after a three-second countdown.
- Save MP4 videos with the subject ID and date in the filename.
- Choose a storage folder and view available space.
- Move to the next subject without restarting the app.

IDs such as `37532`, `37532A`, and `37532B` are accepted. The first five characters must be digits; the optional sixth character must be one ASCII letter. Leading zeros and the session letter are preserved in the subject ID and video filename. No session letter is added automatically. Barcode validation compares the complete ID, so reads from sessions A and B cannot be combined.

## Tech Stack

- **Language:** Java
- **Camera:** AndroidX CameraX 1.6.2
- **Detection:** Google ML Kit barcode scanning and face detection
- **Interface:** Android XML layouts and Material Components
- **Build tools:** Android Gradle Plugin 8.13.2 and Gradle 8.13

## Installation

1. Clone this repository or extract the source ZIP.
2. Open the project in Android Studio.
3. Install Android SDK 36 and select JDK 21 as the Gradle JDK.
4. Sync the Gradle project.
5. Connect an Android phone with USB debugging enabled and run the `app` configuration.

To build a debug APK from PowerShell in the project root:

```powershell
.\gradlew.bat :app:assembleDebug
```

The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`. On macOS or Linux, use `./gradlew` instead of `.\gradlew.bat`.

The project declares a minimum of Android 7.0 (API 24), but selected-folder recording currently requires API 26. Use Android 8.0 or later for that workflow pending a compatibility fix. A signed release build is required for production distribution.

## Usage

1. Open the app and grant the requested permissions.
2. Tap **Change Directory** if you want to select a recording folder.
3. Tap **Scan Barcode**, place one complete barcode inside the guide, and hold the phone steady. Alternatively, enter the ID manually (five digits, optionally followed by one letter).
4. Check the displayed ID against the printed label, then tap **Continue to Selfie Capture**.
5. Follow the positioning instructions and tap **Start Recording**.
6. Hold still until recording finishes and the app confirms the video was saved.
7. After a successful save, the capture screen closes and the main screen opens ready to scan the next subject.

Videos use filenames such as `37532A_20261109.mp4`. Without a selected folder, they are saved in the app's external-files Movies directory under `FaceCapture`.

Filenames use `subjectID_yyyyMMdd.mp4` with the phone's local date and no time. If that name already exists in the same selected or default folder, the app displays **Data already collected**, with **Replace video** and **Keep existing** choices. Choosing Keep existing or dismissing the popup leaves the original untouched. Replacement records to a temporary file first; the previous video is backed up during publication and removed only after the new video takes its name. Failed recording or saving does not automatically return to the main screen. Folder providers must support renaming; otherwise the app reports the save failure and retains the files for recovery.

## Testing and Known Limitations

Run the unit tests and Android lint checks:

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

- **Barcode validation:** The scanner regression suite covers numeric IDs, session-letter IDs, invalid formats, and changes between sessions. Acceptance requires at least five matching reads over 800 milliseconds. Real-device testing with the intended labels is still needed; always check the accepted ID against the label.
- **Video color:** The encoder color workaround applies to all devices and was confirmed to remove the tint on the tested Motorola. Other models need verification. It uses a restricted CameraX API, so review and retest it before upgrading CameraX.
- **Existing lint findings:** Five errors remain concerning API-level compatibility, storage permission flags, and experimental image API annotations. The debug APK builds successfully, but lint does not yet pass.
- **Stored recordings:** Copy important videos out of the default app-specific folder before uninstalling. Keep captured videos, signing keys, and local configuration files out of the repository.
