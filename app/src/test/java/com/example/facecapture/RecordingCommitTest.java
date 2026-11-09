package com.example.facecapture;

import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;

public class RecordingCommitTest {
    private static class Entry implements RecordingCommit.Entry {
        String name;
        boolean failRename, failDelete, deleted;
        Entry(String name) { this.name = name; }
        public boolean renameTo(String name) {
            if (failRename) return false;
            this.name = name;
            return true;
        }
        public boolean delete() { deleted = !failDelete; return deleted; }
    }
    @Test public void publishesFirstRecording() throws Exception {
        Entry pending = new Entry("pending.mp4");
        assertTrue(RecordingCommit.publish(pending, null, "37532A_20261109.mp4", "backup.mp4"));
        assertEquals("37532A_20261109.mp4", pending.name);
    }
    @Test public void replacesOnlyAfterNewVideoIsPublished() throws Exception {
        Entry pending = new Entry("pending.mp4");
        Entry old = new Entry("final.mp4") {
            @Override public boolean delete() {
                assertEquals("final.mp4", pending.name);
                return super.delete();
            }
        };
        assertTrue(RecordingCommit.publish(pending, old, "final.mp4", "backup.mp4"));
        assertTrue(old.deleted);
    }
    @Test public void failedPublishRestoresOriginal() {
        Entry pending = new Entry("pending.mp4"); pending.failRename = true;
        Entry old = new Entry("final.mp4");
        try { RecordingCommit.publish(pending, old, "final.mp4", "backup.mp4"); fail(); }
        catch (IOException expected) { }
        assertEquals("final.mp4", old.name);
        assertFalse(old.deleted);
    }
    @Test public void unsupportedBackupRenameLeavesOriginalAlone() {
        Entry pending = new Entry("pending.mp4");
        Entry old = new Entry("final.mp4"); old.failRename = true;
        try { RecordingCommit.publish(pending, old, "final.mp4", "backup.mp4"); fail(); }
        catch (IOException expected) { }
        assertEquals("pending.mp4", pending.name);
        assertEquals("final.mp4", old.name);
        assertFalse(old.deleted);
    }
    @Test public void failedBackupCleanupStillLeavesNewVideoSaved() throws Exception {
        Entry pending = new Entry("pending.mp4");
        Entry old = new Entry("final.mp4"); old.failDelete = true;
        assertFalse(RecordingCommit.publish(pending, old, "final.mp4", "backup.mp4"));
        assertEquals("final.mp4", pending.name);
        assertFalse(old.deleted);
    }
    @Test public void failedRollbackReportsBackupLocation() {
        Entry pending = new Entry("pending.mp4"); pending.failRename = true;
        Entry old = new Entry("final.mp4") {
            @Override public boolean renameTo(String name) {
                return name.equals("backup.mp4") && super.renameTo(name);
            }
        };
        try { RecordingCommit.publish(pending, old, "final.mp4", "backup.mp4"); fail(); }
        catch (IOException expected) { assertTrue(expected.getMessage().contains("backup.mp4")); }
        assertEquals("backup.mp4", old.name);
        assertFalse(old.deleted);
    }
}
