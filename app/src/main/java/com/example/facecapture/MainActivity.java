package com.example.facecapture;

import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Intent;

import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.annotation.NonNull;
import androidx.camera.view.PreviewView;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Camera;

import com.google.mlkit.vision.common.InputImage;

import android.os.Bundle;
import android.os.Environment;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import android.content.SharedPreferences;
import android.net.Uri;
import android.os.StatFs;
import android.provider.DocumentsContract;
import android.content.Intent;
import androidx.documentfile.provider.DocumentFile;

import androidx.appcompat.app.AppCompatActivity;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;

import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import androidx.camera.view.transform.CoordinateTransform;
import androidx.camera.view.transform.ImageProxyTransformFactory;
import androidx.camera.view.transform.OutputTransform;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {
    private EditText subjectIdInput;
    private Button startCaptureButton;
    private Button startScanButton;
    private PreviewView cameraPreview;
    private PreviewView barcodePreview;
    private Button continueButton;
    private View scanLine;
    private View barcodeOverlay;
    private View scannerBox;
    private TextView scanInstruction;
    private FrameLayout barcodeScannerContainer;
    private boolean barcodeScanned = false;
    private boolean scanActive;
    private int scanGeneration;
    private BarcodeScanner barcodeScanner;
    private Preview barcodeCameraPreview;
    private final StableBarcodeTracker stableBarcodeTracker = new StableBarcodeTracker();
    private ImageAnalysis barcodeImageAnalysis;
    private ProcessCameraProvider cameraProvider;
    private TextView storageDirectoryText;
    private TextView storageSpaceText;
    private Button changeStorageButton;


    private static final int DIRECTORY_PICKER_REQUEST = 200;
    private static final String PREFS_NAME = "storage_preferences";
    private static final String STORAGE_URI_KEY = "storage_uri";

    private static final int CAMERA_PERMISSION_CODE = 100;
    private static final int BARCODE_PERMISSION_CODE = 101;
    private static final int STORAGE_PERMISSION_CODE = 102;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        subjectIdInput = findViewById(R.id.subjectIdInput);
        //startCaptureButton = findViewById(R.id.startCaptureButton);
        startScanButton = findViewById(R.id.startScanButton);
        //cameraPreview = findViewById(R.id.cameraPreview);
        barcodePreview = findViewById(R.id.barcodePreview);
        continueButton = findViewById(R.id.continueButton);
        barcodeOverlay = findViewById(R.id.barcodeOverlay);
        scannerBox = findViewById(R.id.scannerBox);
        scanLine = findViewById(R.id.scanLine);
        scanInstruction = findViewById(R.id.scanInstruction);
        barcodeScannerContainer = findViewById(R.id.barcodeScannerContainer);
        //barcodeScannerContainer.setVisibility(View.GONE);
        storageDirectoryText = findViewById(R.id.storageDirectoryText);
        storageSpaceText = findViewById(R.id.storageSpaceText);
        changeStorageButton = findViewById(R.id.changeStorageButton);

        startScanAnimation();

//        startCaptureButton.setOnClickListener(v ->
//        {
//            String subjectId = subjectIdInput.getText().toString().trim();
//
//            if (!StableBarcodeTracker.isValidSubjectId(subjectId)) {
//
//                Toast.makeText(
//                        MainActivity.this,
//                        "Please enter Subject ID",
//                        Toast.LENGTH_SHORT
//                ).show();
//
//                return;
//            }
//            String filename = generateFileName(subjectId);
//
//            Toast.makeText(
//                    MainActivity.this,
//                    "Preparing Capture: " + subjectId + "\nFilename: " + filename,
//                    Toast.LENGTH_SHORT
//            ).show();
//            checkCameraPermission();
//            startCamera();
//        });

        // Change storage directory
        changeStorageButton.setOnClickListener(v -> {

            openStorageDirectoryPicker();

        });
        // Display storage information
        updateStorageInformation();

        // Check for permissions at startup
        checkAllPermissions();

        startScanButton.setOnClickListener(v -> {
            startScanningProcess();
        });

        continueButton.setOnClickListener(v -> {

            String subjectId = subjectIdInput.getText()
                    .toString()
                    .trim();

            if (!StableBarcodeTracker.isValidSubjectId(subjectId)) {

                Toast.makeText(
                        this,
                        "Use 5 digits, optionally followed by one letter (37532A)",
                        Toast.LENGTH_SHORT
                ).show();

                return;
            }

            Intent intent = new Intent(
                    MainActivity.this,
                    SelfieCaptureActivity.class
            );

            intent.putExtra("SUBJECT_ID", subjectId);

            startActivity(intent);
        });

        // Handle initial intent
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra("SCAN_NEXT", false)) {
            intent.removeExtra("SCAN_NEXT");
            // Reset state
            subjectIdInput.setText("");
            barcodeScanned = false;
            
            // Start scanning automatically
            startScanningProcess();
        }
    }

    private void startScanningProcess() {
        subjectIdInput.setText("");
        barcodeScanned = false;

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED) {

            barcodeScannerContainer.setVisibility(View.VISIBLE);

            scanInstruction.setText(
                    "Place barcode inside the box"
            );

            startScanButton.setText("Scanning...");

            startBarcodeScanner();

        } else {

            // Keep scanner UI visible
            barcodeScannerContainer.setVisibility(View.VISIBLE);

            // Tell user why scanning cannot start
            scanInstruction.setText(
                    "Camera permission required"
            );

            startScanButton.setText("Scan Barcode");

            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    BARCODE_PERMISSION_CODE
            );
        }
    }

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
    private void chooseStorageDirectory() {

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
                DIRECTORY_PICKER_REQUEST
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

    private void startScanAnimation() {

        scanLine.post(() -> {
            if (!scanActive) return;

            float distance =
                    scannerBox.getHeight() -
                            scanLine.getHeight();

            scanLine.animate()
                    .translationY(distance)
                    .setDuration(1500)
                    .withEndAction(() -> {

                        scanLine.animate()
                                .translationY(0)
                                .setDuration(1500)
                                .withEndAction(this::startScanAnimation)
                                .start();

                    })
                    .start();
        });
    }

    private void checkAllPermissions() {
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

        if (!allGranted) {
            ActivityCompat.requestPermissions(this, permissions, 300);
        }
    }

    private void checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION_CODE
            );
        }
    }

    private String generateFileName(String subjectId) {
        SimpleDateFormat formatter = new SimpleDateFormat("yyyyMMdd", Locale.getDefault());
        String timestamp = formatter.format(new Date());
        return subjectId + "_" + timestamp + ".mp4";
    }

    private boolean isValidSubjectId(String subjectId) {
        return !subjectId.isEmpty();
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            @NonNull String[] permissions,
            @NonNull int[] grantResults) {

        super.onRequestPermissionsResult(
                requestCode,
                permissions,
                grantResults
        );

        if (requestCode == 300) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (allGranted) {
                Toast.makeText(this, "All permissions granted", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Permissions are required for the app to function properly", Toast.LENGTH_LONG).show();
            }
            return;
        }

        if (requestCode == CAMERA_PERMISSION_CODE) {

            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                startCamera();

            } else {

                Toast.makeText(
                        this,
                        "Camera permission denied",
                        Toast.LENGTH_SHORT
                ).show();
            }
        }

        if (requestCode == BARCODE_PERMISSION_CODE) {

            if (grantResults.length > 0 &&
                    grantResults[0] == PackageManager.PERMISSION_GRANTED) {

                // Permission granted
                barcodeScannerContainer.setVisibility(View.VISIBLE);

                scanInstruction.setText(
                        "Place barcode inside the box"
                );

                startScanButton.setText("Scanning...");

                startBarcodeScanner();

            } else {

                // Permission denied
                barcodeScannerContainer.setVisibility(View.VISIBLE);

                scanInstruction.setText(
                        "Camera permission required"
                );

                startScanButton.setText("Scan Barcode");
            }
        }
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);
        cameraProviderFuture.addListener(() -> {
                    try {
                        ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                        Preview preview = new Preview.Builder().build();
                        preview.setSurfaceProvider(cameraPreview.getSurfaceProvider());
                        CameraSelector cameraSelector = new CameraSelector.Builder().requireLensFacing(CameraSelector.LENS_FACING_FRONT).build();
                        cameraProvider.unbindAll();
                        cameraProvider.bindToLifecycle(
                                this,
                                cameraSelector, preview
                        );
                    } catch (Exception e) {
                        Toast.makeText(this,
                                "Unable to start camera", Toast.LENGTH_SHORT).show();
                    }
                },
                ContextCompat.getMainExecutor(this));
    }

    private void stopBarcodeSession() {
        scanGeneration++;
        scanActive = false;
        stableBarcodeTracker.reset();
        if (barcodeImageAnalysis != null) barcodeImageAnalysis.clearAnalyzer();
        if (cameraProvider != null && barcodeCameraPreview != null && barcodeImageAnalysis != null) {
            cameraProvider.unbind(barcodeCameraPreview, barcodeImageAnalysis);
        }
        scanLine.animate().cancel();
    }

    @Override
    protected void onStop() {
        stopBarcodeSession();
        startScanButton.setEnabled(true);
        startScanButton.setText(barcodeScanned ? "Scan Again" : "Scan Barcode");
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (barcodeScanner != null) barcodeScanner.close();
        super.onDestroy();
    }

    private void startBarcodeScanner() {
        stopBarcodeSession();
        final int generation = scanGeneration;
        scanActive = true;
        barcodeScanned = false;
        subjectIdInput.setText("");
        startScanButton.setEnabled(false);
        scanInstruction.setText("Fit barcode inside the box and hold still");
        if (barcodeScanner == null) {
            barcodeScanner = BarcodeScanning.getClient(new BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build());
        }
        ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            if (!scanActive || generation != scanGeneration || isDestroyed()) return;
            try {
                cameraProvider = future.get();
                Preview preview = new Preview.Builder().build();
                barcodeCameraPreview = preview;
                barcodePreview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);
                preview.setSurfaceProvider(barcodePreview.getSurfaceProvider());
                barcodeImageAnalysis = new ImageAnalysis.Builder()
                        .setResolutionSelector(new androidx.camera.core.resolutionselector.ResolutionSelector.Builder()
                                .setResolutionStrategy(new androidx.camera.core.resolutionselector.ResolutionStrategy(
                                        new android.util.Size(1280, 720),
                                        androidx.camera.core.resolutionselector.ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                                .build())
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                barcodeImageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(this),
                        frame -> processBarcodeImage(frame, generation));
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA,
                        preview, barcodeImageAnalysis);
                startScanAnimation();
            } catch (Exception e) {
                stopBarcodeSession();
                startScanButton.setEnabled(true);
                startScanButton.setText("Scan Barcode");
                scanInstruction.setText("Unable to start scanner. Please try again.");
                Log.e("BARCODE_DEBUG", "Scanner startup failed", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @androidx.annotation.OptIn(markerClass = {
            androidx.camera.view.TransformExperimental.class,
            androidx.camera.core.ExperimentalGetImage.class})
    private void processBarcodeImage(ImageProxy imageProxy, int generation) {
        if (!scanActive || generation != scanGeneration || imageProxy.getImage() == null) {
            imageProxy.close();
            return;
        }
        final long frameTimeMs = imageProxy.getImageInfo().getTimestamp() / 1_000_000L;
        final long submittedAt = android.os.SystemClock.elapsedRealtime();
        InputImage image = InputImage.fromMediaImage(imageProxy.getImage(),
                imageProxy.getImageInfo().getRotationDegrees());
        try {
            barcodeScanner.process(image)
                    .addOnSuccessListener(barcodes -> {
                        if (!scanActive || generation != scanGeneration || barcodeScanned) return;
                        if (android.os.SystemClock.elapsedRealtime() - submittedAt > 500) {
                            rejectBarcodeFrame("Hold still while the camera reads the barcode");
                            return;
                        }
                        OutputTransform previewTransform = barcodePreview.getOutputTransform();
                        if (previewTransform == null || scannerBox.getWidth() == 0) {
                            stableBarcodeTracker.reset();
                            return;
                        }
                        ImageProxyTransformFactory factory = new ImageProxyTransformFactory();
                        // ML Kit returns coordinates in the rotated full-image space.
                        factory.setUsingRotationDegrees(true);
                        factory.setUsingCropRect(false);
                        CoordinateTransform transform = new CoordinateTransform(
                                factory.getOutputTransform(imageProxy), previewTransform);
                        int[] guideLocation = new int[2];
                        int[] previewLocation = new int[2];
                        scannerBox.getLocationInWindow(guideLocation);
                        barcodePreview.getLocationInWindow(previewLocation);
                        RectF guide = new RectF(guideLocation[0] - previewLocation[0],
                                guideLocation[1] - previewLocation[1],
                                guideLocation[0] - previewLocation[0] + scannerBox.getWidth(),
                                guideLocation[1] - previewLocation[1] + scannerBox.getHeight());
                        Barcode candidate = null;
                        RectF candidateRect = null;
                        int overlapping = 0;
                        for (Barcode barcode : barcodes) {
                            Rect bounds = barcode.getBoundingBox();
                            if (bounds == null) continue;
                            RectF rect = new RectF(bounds);
                            transform.mapRect(rect);
                            if (!RectF.intersects(guide, rect)) continue;
                            overlapping++;
                            candidate = barcode;
                            candidateRect = rect;
                        }
                        if (overlapping != 1) {
                            rejectBarcodeFrame(overlapping > 1 ? "Keep only one barcode inside the box"
                                    : "Fit one whole barcode inside the box");
                            return;
                        }
                        if (!guide.contains(candidateRect)) {
                            rejectBarcodeFrame("Fit the whole barcode inside the box");
                            return;
                        }
                        if (candidateRect.width() < guide.width() * .4f) {
                            rejectBarcodeFrame("Move closer, keeping the whole barcode in the box");
                            return;
                        }
                        String value = candidate.getRawValue();
                        if (!StableBarcodeTracker.isValidSubjectId(value)) {
                            rejectBarcodeFrame("Use 5 digits with an optional letter, e.g. 37532A. Hold still and retry.");
                            return;
                        }
                        boolean confirmed = stableBarcodeTracker.observe(value, candidate.getFormat(),
                                frameTimeMs, (candidateRect.left - guide.left) / guide.width(),
                                (candidateRect.top - guide.top) / guide.height(),
                                (candidateRect.right - guide.left) / guide.width(),
                                (candidateRect.bottom - guide.top) / guide.height());
                        if (!confirmed) {
                            scanInstruction.setText("Hold still - checking the subject ID");
                            return;
                        }
                        barcodeScanned = true;
                        subjectIdInput.setText(value);
                        stopBarcodeSession();
                        scanInstruction.setText("Barcode read successfully");
                        startScanButton.setEnabled(true);
                        startScanButton.setText("Scan Again");
                        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                        if (imm != null) imm.hideSoftInputFromWindow(subjectIdInput.getWindowToken(), 0);
                    })
                    .addOnFailureListener(e -> {
                        if (scanActive && generation == scanGeneration)
                            rejectBarcodeFrame("Unable to read barcode. Hold still and retry.");
                    })
                    .addOnCompleteListener(task -> imageProxy.close());
        } catch (RuntimeException e) {
            imageProxy.close();
            if (generation == scanGeneration) stableBarcodeTracker.reset();
            Log.e("BARCODE_DEBUG", "Unable to submit camera frame", e);
        }
    }

    private void rejectBarcodeFrame(String message) {
        stableBarcodeTracker.reset();
        scanInstruction.setText(message);
    }
}
