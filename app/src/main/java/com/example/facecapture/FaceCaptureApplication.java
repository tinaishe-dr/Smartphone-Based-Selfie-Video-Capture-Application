package com.example.facecapture;

import android.annotation.SuppressLint;
import android.app.Application;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.camera.camera2.Camera2Config;
import androidx.camera.core.CameraXConfig;
import androidx.camera.core.impl.Quirk;
import androidx.camera.core.impl.QuirkSettings;
import androidx.camera.video.internal.compat.quirk.MediaCodecDefaultDataSpaceQuirk;

import java.util.Collections;

/** Initializes camera compatibility settings before any activity opens a camera. */
public class FaceCaptureApplication extends Application implements CameraXConfig.Provider {
    @NonNull
    @Override
    @SuppressLint("RestrictedApi")
    public CameraXConfig getCameraXConfig() {
        CameraXConfig.Builder config = CameraXConfig.Builder.fromConfig(
                Camera2Config.defaultConfig());

        // Use the encoder's native SDR color defaults on every device.
        // CameraX 1.6.2's forced sRGB/full-range GL encoding caused a green tint
        // on the tested Motorola; disabling it was verified on that phone.
        // Applied globally by product choice; validate other devices separately.
        // Keep all other device quirks enabled. This internal API is pinned to
        // CameraX 1.6.2 and must be revalidated when upgrading the library.
        config.setQuirkSettings(QuirkSettings.withQuirksForceDisabled(
                Collections.<Class<? extends Quirk>>singleton(
                        MediaCodecDefaultDataSpaceQuirk.class)));
        Log.i("VIDEO_DEBUG", "Using native encoder color defaults for "
                + Build.MANUFACTURER + " / " + Build.MODEL);
        return config.build();
    }
}
