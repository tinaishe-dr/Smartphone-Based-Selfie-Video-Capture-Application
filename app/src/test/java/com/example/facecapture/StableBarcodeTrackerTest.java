package com.example.facecapture;

import org.junit.Test;
import static org.junit.Assert.*;

public class StableBarcodeTrackerTest {
    private boolean read(StableBarcodeTracker tracker, String id, long time) {
        return tracker.observe(id, 1, time, .1f, .2f, .9f, .7f);
    }

    @Test public void rejectsSingleWrongFrameThenAcceptsStableCorrectId() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        assertFalse(read(tracker, "57532", 0));
        for (long t = 200; t < 1000; t += 200) assertFalse(read(tracker, "37532", t));
        assertTrue(read(tracker, "37532", 1000));
    }

    @Test public void rejectsAlternatingMisreads() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (int i = 0; i < 30; i++)
            assertFalse(read(tracker, i % 2 == 0 ? "37532" : "57532", i * 100L));
    }

    @Test public void requiresTimeAsWellAsFrameCount() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (int i = 0; i < 20; i++) assertFalse(read(tracker, "37532", i * 10L));
    }

    @Test public void missesErrorsAndAmbiguityResetProgress() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (long t = 0; t <= 600; t += 200) assertFalse(read(tracker, "37532", t));
        tracker.reset();
        assertFalse(read(tracker, "37532", 800));
    }

    @Test public void staleFramesCannotAccumulate() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (long t = 0; t < 5000; t += 600) assertFalse(read(tracker, "37532", t));
        assertFalse(read(tracker, "37532", 4800));
        assertFalse(read(tracker, "37532", 4700));
    }

    @Test public void movementRestartsValidation() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (long t = 0; t <= 600; t += 200) assertFalse(read(tracker, "37532", t));
        assertFalse(tracker.observe("37532", 1, 800, .18f, .2f, .98f, .7f));
        assertFalse(read(tracker, "37532", 1000));
    }

    @Test public void formatSwitchAndInvalidIdRestartValidation() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (long t = 0; t <= 600; t += 200) assertFalse(read(tracker, "37532", t));
        assertFalse(tracker.observe("37532", 2, 800, .1f, .2f, .9f, .7f));
        assertFalse(read(tracker, "3OHF2", 1000));
        assertFalse(read(tracker, "37532", 1200));
    }

    @Test public void enforcesFiveDigitsWithOptionalSingleLetter() {
        assertTrue(StableBarcodeTracker.isValidSubjectId("00123"));
        for (String id : new String[]{"37532A", "37532B", "00123Z", "37532a"})
            assertTrue(StableBarcodeTracker.isValidSubjectId(id));
        for (String id : new String[]{null, "", "1234", "123456", "1234A", "12345AB", "12345A7", "A12345", "12345-", "3OHF2", "12345 ", "１２３４５"})
            assertFalse(StableBarcodeTracker.isValidSubjectId(id));
    }

    @Test public void acceptsStableSessionId() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (long t = 0; t < 800; t += 200) assertFalse(read(tracker, "37532A", t));
        assertTrue(read(tracker, "37532A", 800));
    }

    @Test public void changingSessionLetterRestartsValidation() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (long t = 0; t <= 600; t += 200) assertFalse(read(tracker, "37532A", t));
        for (long t = 800; t < 1600; t += 200) assertFalse(read(tracker, "37532B", t));
        assertTrue(read(tracker, "37532B", 1600));
    }

    @Test public void missingSessionLetterCannotShareReadCount() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        for (int i = 0; i < 20; i++)
            assertFalse(read(tracker, i % 2 == 0 ? "37532" : "37532A", i * 200L));
    }
    @Test public void clippedAndInvalidBoundsAreRejected() {
        StableBarcodeTracker tracker = new StableBarcodeTracker();
        assertFalse(tracker.observe("37532", 1, 0, -.1f, .2f, .9f, .7f));
        assertFalse(tracker.observe("37532", 1, 200, Float.NaN, .2f, .9f, .7f));
    }
}
