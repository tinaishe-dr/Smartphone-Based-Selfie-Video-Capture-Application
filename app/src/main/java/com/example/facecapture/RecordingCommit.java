package com.example.facecapture;

import java.io.IOException;

/** Publishes a completed recording, keeping the previous file until publication succeeds. */
final class RecordingCommit {
    interface Entry {
        boolean renameTo(String name);
        boolean delete();
    }

    static boolean publish(Entry pending, Entry existing, String finalName, String backupName)
            throws IOException {
        if (existing != null && !existing.renameTo(backupName)) {
            throw new IOException("Cannot preserve the existing video; it has not been replaced.");
        }
        if (!pending.renameTo(finalName)) {
            if (existing != null && !existing.renameTo(finalName)) {
                throw new IOException("Save failed. The previous video is retained as " + backupName);
            }
            throw new IOException("Could not publish the new video. The previous video is unchanged.");
        }
        // Failure to remove a backup does not invalidate the successfully published video.
        return existing == null || existing.delete();
    }
}
