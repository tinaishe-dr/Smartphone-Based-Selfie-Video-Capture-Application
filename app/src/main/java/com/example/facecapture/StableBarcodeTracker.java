package com.example.facecapture;

/** Requires independent, recent, consistent observations of one stationary barcode. */
final class StableBarcodeTracker {
    private String value;
    private int format;
    private int count;
    private long firstTime;
    private long lastTime;
    private float left, top, right, bottom;

    static boolean isValidSubjectId(String value) {
        return value != null && value.matches("[0-9]{5}[A-Za-z]?");
    }

    void reset() {
        value = null;
        count = 0;
    }

    boolean observe(String candidate, int candidateFormat, long timeMs,
                    float l, float t, float r, float b) {
        if (!isValidSubjectId(candidate) || !(l >= 0 && t >= 0 && r <= 1 && b <= 1
                && r > l && b > t)) {
            reset();
            return false;
        }
        boolean same = candidate.equals(value) && candidateFormat == format;
        if (same && timeMs <= lastTime) {
            reset();
            return false;
        }
        boolean stationary = Math.abs(l - left) <= 0.06f
                && Math.abs(t - top) <= 0.06f
                && Math.abs(r - right) <= 0.06f
                && Math.abs(b - bottom) <= 0.06f;
        if (!same || timeMs - lastTime > 500 || !stationary) {
            value = candidate;
            format = candidateFormat;
            count = 1;
            firstTime = lastTime = timeMs;
            left = l;
            top = t;
            right = r;
            bottom = b;
            return false;
        }
        lastTime = timeMs;
        count++;
        return count >= 5 && timeMs - firstTime >= 800;
    }
}
