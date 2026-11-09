package com.example.facecapture;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import androidx.camera.core.CameraEffect;
import androidx.camera.core.UseCaseGroup;
import androidx.camera.effects.OverlayEffect;
import android.os.Looper;
import android.os.CountDownTimer;
import android.os.ParcelFileDescriptor;
import android.os.StatFs;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;

import androidx.camera.view.transform.CoordinateTransform;
import androidx.camera.view.transform.ImageProxyTransformFactory;
import androidx.camera.view.transform.OutputTransform;

import androidx.camera.video.FileDescriptorOutputOptions;
import androidx.camera.video.FileOutputOptions;
import androidx.camera.video.Quality;
import androidx.camera.video.QualitySelector;
import androidx.camera.video.Recorder;
import androidx.camera.video.Recording;
import androidx.camera.video.VideoCapture;
import androidx.camera.video.VideoRecordEvent;
import androidx.camera.video.PendingRecording;

import androidx.core.content.ContextCompat;
import androidx.core.app.ActivityCompat;
import androidx.annotation.NonNull;

import androidx.documentfile.provider.DocumentFile;

import com.google.common.util.concurrent.ListenableFuture;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;

import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class SelfieCaptureActivity extends AppCompatActivity {

    private TextView subjectIdText;
    private PreviewView selfiePreview;
    private FaceDetector faceDetector;
    private TextView statusText;
    private View faceGuide;

    private VideoCapture<Recorder> videoCapture;
    private Recording recording;
    private OverlayEffect sharedCameraEffect;
    private HandlerThread cameraEffectThread;

    private Button startRecordingButton;
    private TextView countdownText;
    private Button backButton;

    // Storage UI
    private TextView storageDirectoryText;
    private TextView storageSpaceText;
    private Button changeStorageButton;

    private CountDownTimer countdownTimer;
    private CountDownTimer recordingCountdownTimer;

    private boolean isCountdownRunning = false;
    private boolean isRecording = false;
    private boolean faceReady = false;
    private boolean faceWasGoodDuringRecording = true;

    private String subjectId;

    private static final int STORAGE_PERMISSION_CODE = 200;

    private static final String PREFS_NAME =
            "storage_preferences";

    private static final String STORAGE_URI_KEY =
            "storage_uri";

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_selfie_capture);

        // Existing UI
        statusText = findViewById(R.id.statusText);
        subjectIdText = findViewById(R.id.subjectIdText);
        selfiePreview = findViewById(R.id.selfiePreview);
        faceGuide = findViewById(R.id.faceGuide);
        startRecordingButton = findViewById(R.id.startRecordingButton);
        countdownText = findViewById(R.id.countdownText);
        backButton = findViewById(R.id.backButton);

        // New storage UI
        storageDirectoryText = findViewById(R.id.storageDirectoryText);

        storageSpaceText = findViewById(R.id.storageSpaceText);

        changeStorageButton = findViewById(R.id.changeStorageButton);


        // Back button
        backButton.setOnClickListener(v -> {

            Intent intent = new Intent(
                    SelfieCaptureActivity.this,
                    MainActivity.class
            );
            
            // Behave like navigator.pushReplacement() / Clear stack above MainActivity
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            
            // Tell MainActivity to reset and start scanning
            intent.putExtra("SCAN_NEXT", true);

            startActivity(intent);

            finish();
        });


        // Change storage directory
        changeStorageButton.setOnClickListener(v -> {

            openStorageDirectoryPicker();

        });


        // Start recording button
        startRecordingButton.setOnClickListener(v -> {

            if (recording == null &&
                    !isCountdownRunning &&
                    !isRecording) {

                if (faceReady) {

                    startCountdown();

                } else {

                    Toast.makeText(
                            this,
                            "Please position your face correctly first",
                            Toast.LENGTH_SHORT
                    ).show();
                }

            } else if (recording != null) {

                stopRecording();
            }

        });


        // Subject ID
        subjectId = getIntent()
                .getStringExtra("SUBJECT_ID");

        if (subjectId == null || subjectId.isEmpty()) {

            subjectId = "UNKNOWN";
        }

        subjectIdText.setText(
                "Subject: " + subjectId
        );


        // Display storage information
        updateStorageInformation();


        // Start camera
        checkAndRequestPermissions();
    }

    private void checkAndRequestPermissions() {
        String[] permissions;
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            permissions = new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_IMAGES
            };
        } else {
            permissions = new String[]{
                    Manifest.permission.CAMERA,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE
            };
        }

        boolean allGranted = true;
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                allGranted = false;
                break;
            }
        }

        if (allGranted) {
            initializeFaceDetectorAndCamera();
        } else {
            androidx.core.app.ActivityCompat.requestPermissions(this, permissions, 301);
        }
    }

    private void initializeFaceDetectorAndCamera() {
        FaceDetectorOptions options =
                new FaceDetectorOptions.Builder()
                        .setPerformanceMode(
                                FaceDetectorOptions.PERFORMANCE_MODE_FAST
                        )
                        .build();

        faceDetector =
                FaceDetection.getClient(options);

        startSelfieCamera();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 301) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (allGranted) {
                initializeFaceDetectorAndCamera();
            } else {
                Toast.makeText(this, "Camera and Storage permissions are required", Toast.LENGTH_LONG).show();
                finish();
            }
        }
    }


    // =========================================================
    // STORAGE DIRECTORY PICKER
    // =========================================================

    private void openStorageDirectoryPicker() {

        Intent intent =
                new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);

        intent.addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION |
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION |
                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        );

        startActivityForResult(
                intent,
                STORAGE_PERMISSION_CODE
        );
    }


    @Override
    protected void onActivityResult(
            int requestCode,
            int resultCode,
            Intent data) {

        super.onActivityResult(
                requestCode,
                resultCode,
                data
        );

        if (requestCode == STORAGE_PERMISSION_CODE &&
                resultCode == RESULT_OK &&
                data != null) {

            Uri treeUri =
                    data.getData();

            if (treeUri != null) {

                try {

                    final int takeFlags =
                            data.getFlags()
                                    &
                                    (Intent.FLAG_GRANT_READ_URI_PERMISSION |
                                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION);

                    getContentResolver()
                            .takePersistableUriPermission(
                                    treeUri,
                                    takeFlags
                            );

                } catch (Exception e) {

                    Log.e(
                            "STORAGE_DEBUG",
                            "Could not persist storage permission",
                            e
                    );
                }


                // Save selected directory
                getSharedPreferences(
                        PREFS_NAME,
                        MODE_PRIVATE
                )
                        .edit()
                        .putString(
                                STORAGE_URI_KEY,
                                treeUri.toString()
                        )
                        .apply();


                updateStorageInformation();


                Toast.makeText(
                        this,
                        "Storage directory changed",
                        Toast.LENGTH_SHORT
                ).show();
            }
        }
    }


    // =========================================================
    // STORAGE INFORMATION
    // =========================================================

    private void updateStorageInformation() {

        // Display directory
        String storageLocation =
                getStorageLocationDescription();

        storageDirectoryText.setText(
                "Location: " + storageLocation
        );


        // Display phone storage
        String storageInfo =
                getPhoneStorageInformation();

        storageSpaceText.setText(
                storageInfo
        );
    }


    private String getStorageLocationDescription() {

        String savedUri =
                getSharedPreferences(
                        PREFS_NAME,
                        MODE_PRIVATE
                )
                        .getString(
                                STORAGE_URI_KEY,
                                null
                        );


        // No custom directory
        if (savedUri == null) {

            File defaultDirectory =
                    new File(
                            getExternalFilesDir(
                                    Environment.DIRECTORY_MOVIES
                            ),
                            "FaceCapture"
                    );

            return defaultDirectory
                    .getAbsolutePath();
        }


        try {

            Uri uri =
                    Uri.parse(savedUri);

            DocumentFile directory =
                    DocumentFile.fromTreeUri(
                            this,
                            uri
                    );

            if (directory != null) {

                String name =
                        directory.getName();

                if (name != null) {

                    return name;
                }
            }

        } catch (Exception e) {

            Log.e(
                    "STORAGE_DEBUG",
                    "Unable to read storage directory",
                    e
            );
        }

        return savedUri;
    }


    // =========================================================
    // PHONE STORAGE
    // =========================================================

    private String getPhoneStorageInformation() {

        try {

            File storage =
                    Environment.getExternalStorageDirectory();

            StatFs statFs =
                    new StatFs(
                            storage.getPath()
                    );

            long blockSize =
                    statFs.getBlockSizeLong();

            long totalBlocks =
                    statFs.getBlockCountLong();

            long availableBlocks =
                    statFs.getAvailableBlocksLong();

            long totalBytes =
                    totalBlocks * blockSize;

            long availableBytes =
                    availableBlocks * blockSize;

            long usedBytes =
                    totalBytes - availableBytes;


            return "Phone storage: "
                    + formatStorageSize(usedBytes)
                    + " Used / "
                    + formatStorageSize(totalBytes)
                    + "\nTotal: "
                    + formatStorageSize(availableBytes)
                    + " Free";

        } catch (Exception e) {

            Log.e(
                    "STORAGE_DEBUG",
                    "Unable to read storage information",
                    e
            );

            return "Storage information unavailable";
        }
    }


    private String formatStorageSize(long bytes) {

        if (bytes <= 0) {
            return "0 B";
        }

        double value = bytes;

        String[] units = {
                "B",
                "KB",
                "MB",
                "GB",
                "TB"
        };

        int unitIndex = 0;

        while (value >= 1024 &&
                unitIndex < units.length - 1) {

            value /= 1024;

            unitIndex++;
        }

        return String.format(
                Locale.US,
                "%.1f %s",
                value,
                units[unitIndex]
        );
    }


    // =========================================================
    // COUNTDOWN
    // =========================================================

    private void startCountdown() {

        if (isCountdownRunning || isRecording) {
            return;
        }

        isCountdownRunning = true;

        countdownText.setVisibility(
                View.VISIBLE
        );

        countdownTimer =
                new CountDownTimer(
                        3000,
                        1000
                ) {

                    @Override
                    public void onTick(
                            long millisUntilFinished) {

                        int seconds =
                                (int) Math.ceil(
                                        millisUntilFinished / 1000.0
                                );

                        countdownText.setText(
                                String.valueOf(seconds)
                        );
                    }


                    @Override
                    public void onFinish() {

                        countdownText.setText(
                                "GO!"
                        );

                        isCountdownRunning = false;

                        startRecording();

                        countdownText.postDelayed(
                                () -> countdownText.setVisibility(
                                        View.GONE
                                ),
                                500
                        );
                    }

                }.start();
    }


    // =========================================================
    // CAMERA
    // =========================================================

    private void releaseSharedCameraEffect() {
        if (sharedCameraEffect != null) {
            sharedCameraEffect.close();
            sharedCameraEffect = null;
        }
        if (cameraEffectThread != null) {
            // close() queues resource cleanup on this thread before it exits.
            cameraEffectThread.quitSafely();
            cameraEffectThread = null;
        }
    }

    private void startSelfieCamera() {

        ListenableFuture<ProcessCameraProvider>
                cameraProviderFuture =
                ProcessCameraProvider.getInstance(
                        this
                );

        cameraProviderFuture.addListener(
                () -> {

                    try {

                        ProcessCameraProvider cameraProvider =
                                cameraProviderFuture.get();


                        Preview preview =
                                new Preview.Builder()
                                        .build();

                        preview.setSurfaceProvider(
                                selfiePreview
                                        .getSurfaceProvider()
                        );


                        QualitySelector qualitySelector =
                                QualitySelector.from(
                                        Quality.HD
                                );

                        Recorder recorder =
                                new Recorder.Builder()
                                        .setQualitySelector(
                                                qualitySelector
                                        )
                                        .build();

                        videoCapture =
                                new VideoCapture.Builder<Recorder>(recorder)
                                        .setMirrorMode(androidx.camera.core.MirrorMode.MIRROR_MODE_ON_FRONT_ONLY)
                                        .build();


                        ImageAnalysis imageAnalysis =
                                new ImageAnalysis.Builder()
                                        .setBackpressureStrategy(
                                                ImageAnalysis
                                                        .STRATEGY_KEEP_ONLY_LATEST
                                        )
                                        .build();


                        imageAnalysis.setAnalyzer(
                                ContextCompat.getMainExecutor(
                                        this
                                ),
                                imageProxy -> {

                                    processFaceImage(
                                            imageProxy
                                    );
                                }
                        );


                        CameraSelector cameraSelector =
                                new CameraSelector.Builder()
                                        .requireLensFacing(
                                                CameraSelector
                                                        .LENS_FACING_FRONT
                                        )
                                        .build();


                        cameraProvider.unbindAll();


                        // A PREVIEW | VIDEO_CAPTURE effect makes CameraX share one
                        // camera stream between both outputs. No overlay or color filter
                        // is drawn; queue depth zero forwards each frame immediately.
                        // This avoids separate camera processing for preview and recording.
                        releaseSharedCameraEffect();
                        cameraEffectThread = new HandlerThread("SharedCameraFrames");
                        cameraEffectThread.start();
                        sharedCameraEffect = new OverlayEffect(
                                CameraEffect.PREVIEW | CameraEffect.VIDEO_CAPTURE,
                                0,
                                new Handler(cameraEffectThread.getLooper()),
                                error -> runOnUiThread(() -> {
                                    Log.e("VIDEO_DEBUG", "Shared camera stream failed", error);
                                    if (recording != null) {
                                        stopRecording();
                                    }
                                    startRecordingButton.setEnabled(false);
                                    Toast.makeText(this,
                                            "Camera processing failed. Please reopen capture.",
                                            Toast.LENGTH_LONG).show();
                                })
                        );
                        UseCaseGroup useCaseGroup = new UseCaseGroup.Builder()
                                .addUseCase(preview)
                                .addUseCase(imageAnalysis)
                                .addUseCase(videoCapture)
                                .addEffect(sharedCameraEffect)
                                .build();
                        cameraProvider.bindToLifecycle(this, cameraSelector, useCaseGroup);
                        Log.i("VIDEO_DEBUG", "Shared preview/recording stream enabled");


                    } catch (Exception e) {

                        Log.e(
                                "FACE_DEBUG",
                                "Camera startup failed",
                                e
                        );

                        releaseSharedCameraEffect();

                        Toast.makeText(
                                this,
                                "Unable to start selfie camera",
                                Toast.LENGTH_SHORT
                        ).show();
                    }

                },
                ContextCompat.getMainExecutor(
                        this
                )
        );
    }


    // =========================================================
    // START RECORDING
    // =========================================================

    private java.util.concurrent.Callable<Boolean> pendingCommit;
    private RecordingCommit.Entry pendingEntry;
    private androidx.appcompat.app.AlertDialog replacementDialog;
    private boolean activityDestroyed;
    private ParcelFileDescriptor videoFileDescriptor;

    private void startRecording() {
        if (isRecording || recording != null || videoCapture == null) return;
        isRecording = true;
        setRecordingControlsEnabled(false);
        String fileName = subjectId + "_" + new SimpleDateFormat("yyyyMMdd", Locale.US)
                .format(new Date()) + ".mp4";
        String savedUri = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .getString(STORAGE_URI_KEY, null);
        try {
            if (savedUri != null) {
                DocumentFile directory = DocumentFile.fromTreeUri(this, Uri.parse(savedUri));
                if (directory == null || !directory.canWrite())
                    throw new java.io.IOException("Selected directory cannot be written to");
                if (directory.findFile(fileName) != null) {
                    confirmReplacement(fileName, () -> prepareSelectedRecording(directory, fileName, true));
                } else {
                    prepareSelectedRecording(directory, fileName, false);
                }
            } else {
                File directory = new File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "FaceCapture");
                if (!directory.isDirectory() && !directory.mkdirs())
                    throw new java.io.IOException("Could not create recording directory");
                File target = new File(directory, fileName);
                if (target.exists()) {
                    confirmReplacement(fileName, () -> prepareDefaultRecording(directory, fileName, true));
                } else {
                    prepareDefaultRecording(directory, fileName, false);
                }
            }
        } catch (Exception e) {
            recordingPreparationFailed(e);
        }
    }

    private void confirmReplacement(String fileName, Runnable replace) {
        countdownText.setVisibility(View.GONE);
        replacementDialog = new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Data already collected")
                .setMessage("Data has already been collected for subject " + subjectId
                        + " in this folder for this date.\n\n" + fileName
                        + "\n\nReplace the existing video with a new recording?")
                .setPositiveButton("Replace video", (dialog, which) -> {
                    replacementDialog = null;
                    if (!activityDestroyed) replace.run();
                })
                .setNegativeButton("Keep existing", (dialog, which) -> {
                    replacementDialog = null;
                    resetRecordingUi();
                    statusText.setText("Existing video kept");
                })
                .setOnCancelListener(dialog -> {
                    replacementDialog = null;
                    resetRecordingUi();
                })
                .create();
        replacementDialog.show();
    }

    private void prepareDefaultRecording(File directory, String fileName, boolean replaceApproved) {
        try {
            File pending = File.createTempFile("pending-", ".mp4", directory);
            pendingEntry = fileEntry(pending);
            final RecordingCommit.Entry staging = pendingEntry;
            pendingCommit = () -> {
                File existing = new File(directory, fileName);
                if (existing.exists() && !replaceApproved)
                    throw new java.io.IOException("Another video now exists with this name. It was not replaced.");
                return RecordingCommit.publish(staging, existing.exists() ? fileEntry(existing) : null,
                        fileName, "backup-" + java.util.UUID.randomUUID() + ".mp4");
            };
            FileOutputOptions options = new FileOutputOptions.Builder(pending).build();
            beginRecording(videoCapture.getOutput().prepareRecording(this, options), fileName);
        } catch (Exception e) {
            recordingPreparationFailed(e);
        }
    }

    private void prepareSelectedRecording(DocumentFile directory, String fileName, boolean replaceApproved) {
        try {
            DocumentFile pending = directory.createFile("video/mp4",
                    "pending-" + java.util.UUID.randomUUID() + ".mp4");
            if (pending == null) throw new java.io.IOException("Could not create a temporary recording");
            pendingEntry = documentEntry(pending);
            final RecordingCommit.Entry staging = pendingEntry;
            pendingCommit = () -> {
                DocumentFile existing = directory.findFile(fileName);
                if (existing != null && !replaceApproved)
                    throw new java.io.IOException("Another video now exists with this name. It was not replaced.");
                return RecordingCommit.publish(staging, existing == null ? null : documentEntry(existing),
                        fileName, "backup-" + java.util.UUID.randomUUID() + ".mp4");
            };
            videoFileDescriptor = getContentResolver().openFileDescriptor(pending.getUri(), "w");
            if (videoFileDescriptor == null) throw new java.io.IOException("Could not open temporary recording");
            FileDescriptorOutputOptions options = new FileDescriptorOutputOptions.Builder(videoFileDescriptor).build();
            beginRecording(videoCapture.getOutput().prepareRecording(this, options), fileName);
        } catch (Exception e) {
            recordingPreparationFailed(e);
        }
    }

    private static RecordingCommit.Entry fileEntry(File file) {
        return new RecordingCommit.Entry() {
            private File current = file;
            public boolean renameTo(String name) {
                File next = new File(current.getParentFile(), name);
                if (!current.renameTo(next)) return false;
                current = next;
                return true;
            }
            public boolean delete() { return current.delete(); }
        };
    }

    private static RecordingCommit.Entry documentEntry(DocumentFile file) {
        return new RecordingCommit.Entry() {
            public boolean renameTo(String name) { return file.renameTo(name); }
            public boolean delete() { return file.delete(); }
        };
    }

    private void setRecordingControlsEnabled(boolean enabled) {
        startRecordingButton.setEnabled(enabled);
        backButton.setEnabled(enabled);
        changeStorageButton.setEnabled(enabled);
    }

    private void resetRecordingUi() {
        isRecording = false;
        if (activityDestroyed) return;
        startRecordingButton.setText("Start Recording");
        countdownText.setVisibility(View.GONE);
        setRecordingControlsEnabled(true);
    }

    private void closeRecordingDescriptor() throws java.io.IOException {
        ParcelFileDescriptor descriptor = videoFileDescriptor;
        videoFileDescriptor = null;
        if (descriptor != null) descriptor.close();
    }

    private void discardPendingRecording() {
        if (pendingEntry != null) {
            try { pendingEntry.delete(); }
            catch (RuntimeException e) { Log.w("VIDEO_DEBUG", "Temporary video cleanup failed", e); }
        }
        pendingEntry = null;
        pendingCommit = null;
    }

    private void recordingPreparationFailed(Exception error) {
        try { closeRecordingDescriptor(); }
        catch (java.io.IOException e) { Log.w("VIDEO_DEBUG", "Descriptor close failed", e); }
        discardPendingRecording();
        resetRecordingUi();
        Log.e("VIDEO_DEBUG", "Unable to prepare recording", error);
        if (!activityDestroyed) Toast.makeText(this, "Unable to record: " + error.getMessage(), Toast.LENGTH_LONG).show();
    }

    private void finishRecording(VideoRecordEvent.Finalize event, String fileName) {
        if (recordingCountdownTimer != null) {
            recordingCountdownTimer.cancel();
            recordingCountdownTimer = null;
        }
        recording = null;
        try {
            // Finalize means the encoder is done. Close the file before publishing or navigating.
            closeRecordingDescriptor();
            if (event.hasError()) {
                discardPendingRecording();
                throw new java.io.IOException("Recording failed (" + event.getError() + "). Existing video kept.");
            }
            if (pendingCommit == null) throw new java.io.IOException("Recording destination is missing");
            boolean backupRemoved = pendingCommit.call();
            pendingEntry = null;
            pendingCommit = null;
            isRecording = false;
            if (!backupRemoved) Log.w("VIDEO_DEBUG", "Video saved; previous backup could not be removed");
            if (!activityDestroyed && !isFinishing()) {
                Toast.makeText(this, "Video saved: " + fileName, Toast.LENGTH_LONG).show();
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                intent.putExtra("SCAN_NEXT", true);
                startActivity(intent);
                finish();
            }
        } catch (Exception error) {
            // Keep a finalized temporary video if publication fails; never discard the backup.
            pendingEntry = null;
            pendingCommit = null;
            resetRecordingUi();
            Log.e("VIDEO_DEBUG", "Video could not be saved", error);
            if (!activityDestroyed) {
                new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Video not saved")
                        .setMessage(error.getMessage() + "\nPlease check the recording folder before retrying.")
                        .setPositiveButton("OK", null).show();
            }
        }
    }

    private void beginRecording(
            PendingRecording pendingRecording,
            String filePath) {


        recording =
                pendingRecording.start(
                        ContextCompat.getMainExecutor(
                                this
                        ),
                        videoRecordEvent -> {


                            if (videoRecordEvent
                                    instanceof VideoRecordEvent.Start) {

                                Log.d(
                                        "VIDEO_DEBUG",
                                        "Recording started"
                                );


                                runOnUiThread(() -> {
                                    startRecordingButton.setText("Stop Recording");
                                    startRecordingButton.setEnabled(true);
                                    backButton.setEnabled(false); // Disable Next Subject during recording
                                    statusText.setText("Recording...");
                                });

                                if (recordingCountdownTimer != null) {
                                    recordingCountdownTimer.cancel();
                                }

                                recordingCountdownTimer = new CountDownTimer(5500, 1000) {
                                    @Override
                                    public void onTick(long millisUntilFinished) {
                                        int seconds = (int) Math.ceil(millisUntilFinished / 1000.0);
                                        // Ensure we don't show more than 5 if there's a small buffer
                                        int displaySeconds = Math.min(5, seconds);
                                        
                                        countdownText.setVisibility(View.VISIBLE);
                                        countdownText.setText("Recording: " + displaySeconds);
                                    }

                                    @Override
                                    public void onFinish() {
                                        countdownText.setVisibility(View.GONE);
                                        if (recording != null) {
                                            Log.d("VIDEO_DEBUG", "Time reached - stopping recording");
                                            stopRecording();
                                        }
                                        recordingCountdownTimer = null;
                                    }
                                }.start();
                            }


                            if (videoRecordEvent instanceof VideoRecordEvent.Finalize) {
                                finishRecording((VideoRecordEvent.Finalize) videoRecordEvent, filePath);
                            }
                        }
                );
    }


    // =========================================================
    // STOP RECORDING
    // =========================================================

    private void stopRecording() {
        if (recordingCountdownTimer != null) {
            recordingCountdownTimer.cancel();
            recordingCountdownTimer = null;
        }

        if (countdownText.getVisibility() == View.VISIBLE) {
            countdownText.setText("Recording stopped");
            countdownText.postDelayed(() -> {
                // Ensure text is still "Recording stopped" before hiding
                // to avoid hiding if a new countdown started (rare)
                if (countdownText.getText().toString().equals("Recording stopped")) {
                    countdownText.setVisibility(View.GONE);
                }
            }, 1000);
        }

        if (recording != null) {
            Log.d("VIDEO_DEBUG", "Stopping recording");
            recording.stop();
            // Button text will be reset in Finalize event
        }
    }


    // =========================================================
    // FACE DETECTION
    // =========================================================

    @androidx.annotation.OptIn(markerClass = androidx.camera.view.TransformExperimental.class)
    private void processFaceImage(
            ImageProxy imageProxy) {

        if (imageProxy.getImage() == null) {

            imageProxy.close();

            return;
        }


        InputImage image =
                InputImage.fromMediaImage(
                        imageProxy.getImage(),
                        imageProxy.getImageInfo()
                                .getRotationDegrees()
                );


        faceDetector.process(image)

                .addOnSuccessListener(faces -> {

                    if (faces.isEmpty()) {

                        runOnUiThread(() ->
                                statusText.setText(
                                        "No face detected"
                                )
                        );

                    } else if (faces.size() > 1) {

                        runOnUiThread(() ->
                                statusText.setText(
                                        "Only one person should be visible"
                                )
                        );

                    } else {

                        Face face =
                                faces.get(0);

                        Rect bounds =
                                face.getBoundingBox();


                        int guideLeft =
                                faceGuide.getLeft();

                        int guideTop =
                                faceGuide.getTop();

                        int guideRight =
                                faceGuide.getRight();

                        int guideBottom =
                                faceGuide.getBottom();


                        ImageProxyTransformFactory factory =
                                new ImageProxyTransformFactory();


                        OutputTransform imageTransform =
                                factory.getOutputTransform(
                                        imageProxy
                                );


                        OutputTransform previewTransform =
                                selfiePreview
                                        .getOutputTransform();

                        if (previewTransform == null) {
                            imageProxy.close();
                            return;
                        }

                        CoordinateTransform
                                coordinateTransform =
                                new CoordinateTransform(
                                        imageTransform,
                                        previewTransform
                                );


                        Matrix matrix =
                                new Matrix();

                        coordinateTransform.transform(
                                matrix
                        );


                        RectF faceRect =
                                new RectF(bounds);

                        matrix.mapRect(
                                faceRect
                        );


                        float transformedCenterX =
                                faceRect.centerX();

                        float transformedCenterY =
                                faceRect.centerY();


                        boolean faceCenterInsideGuide =
                                transformedCenterX >= guideLeft &&
                                        transformedCenterX <= guideRight &&
                                        transformedCenterY >= guideTop &&
                                        transformedCenterY <= guideBottom;


                        int faceWidth =
                                bounds.width();


                        int minFaceWidth = 250;
                        int maxFaceWidth = 600;


                        String distanceMessage;


                        if (faceWidth < minFaceWidth) {

                            distanceMessage =
                                    "Move closer";

                        } else if (faceWidth > maxFaceWidth) {

                            distanceMessage =
                                    "Move farther away";

                        } else {

                            distanceMessage =
                                    "Distance is good";
                        }


                        boolean goodDistance =
                                faceWidth >= minFaceWidth &&
                                        faceWidth <= maxFaceWidth;


                        boolean ready =
                                faceCenterInsideGuide &&
                                        goodDistance;


                        faceReady = ready;


                        if (isRecording) {

                            faceWasGoodDuringRecording =
                                    ready;
                        }


                        runOnUiThread(() -> {

                            if (isRecording) {

                                if (ready) {

                                    statusText.setText(
                                            "Recording - Hold still"
                                    );

                                } else {

                                    statusText.setText(
                                            "Please hold still and stay in the guide"
                                    );
                                }

                            } else if (ready) {

                                statusText.setText(
                                        "Ready - Hold still"
                                );

                            } else if (!faceCenterInsideGuide) {

                                statusText.setText(
                                        "Please center your face"
                                );

                            } else if (!goodDistance) {

                                statusText.setText(
                                        distanceMessage
                                );
                            }
                        });
                    }
                })


                .addOnFailureListener(e -> {

                    Log.e(
                            "FACE_DEBUG",
                            "Face detection failed",
                            e
                    );
                })


                .addOnCompleteListener(task -> {

                    imageProxy.close();

                });
    }


    // =========================================================
    // ACTIVITY CLEANUP
    // =========================================================

    @Override
    protected void onDestroy() {
        activityDestroyed = true;
        if (replacementDialog != null) {
            replacementDialog.dismiss();
            replacementDialog = null;
        }
        if (countdownTimer != null) countdownTimer.cancel();
        if (recordingCountdownTimer != null) recordingCountdownTimer.cancel();
        if (recording != null) {
            // The Finalize callback owns descriptor closure and publication.
            recording.stop();
        } else {
            try { closeRecordingDescriptor(); }
            catch (java.io.IOException e) { Log.w("VIDEO_DEBUG", "Descriptor close failed", e); }
        }
        if (faceDetector != null) faceDetector.close();
        super.onDestroy();
        releaseSharedCameraEffect();
    }
}