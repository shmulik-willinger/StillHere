package com.stillhere.archive.data;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class ArchiveSettings {
    public enum Retention {
        DAY(1, "1 day"), WEEK(7, "7 days"), MONTH(30, "30 days"),
        QUARTER(90, "90 days"), FOREVER(0, "Until I delete them");

        public static final List<Retention> OPTIONS = Collections.unmodifiableList(Arrays.asList(values()));
        public final int days;
        public final String label;

        Retention(int days, String label) {
            this.days = days;
            this.label = label;
        }

        public long cutoff(long now) {
            return days == 0 ? 0 : now - TimeUnit.DAYS.toMillis(days);
        }
    }

    /** Which WhatsApp chats new notifications are saved from. Files shared to StillHere are always kept. */
    public enum Chats {
        ALL("All chats"), DIRECT("1:1 chats only"), GROUPS("Groups only");

        public static final List<Chats> OPTIONS = Collections.unmodifiableList(Arrays.asList(values()));
        public final String label;

        Chats(String label) {
            this.label = label;
        }

        public boolean accepts(boolean group) {
            return this == ALL || (this == GROUPS) == group;
        }
    }

    private final SharedPreferences prefs;

    public ArchiveSettings(Context context) {
        prefs = context.getSharedPreferences("archive_settings", Context.MODE_PRIVATE);
        if (!prefs.contains("capture_since")) resetCaptureStart();
    }

    public Retention retention() {
        return Retention.valueOf(prefs.getString("retention", Retention.MONTH.name()));
    }

    public void setRetention(Retention value) {
        prefs.edit().putString("retention", value.name()).apply();
    }

    long retentionFloor() {
        return prefs.getLong("retention_floor", 0);
    }

    void recordRetentionFloor(long cutoff) {
        if (cutoff > retentionFloor()) prefs.edit().putLong("retention_floor", cutoff).apply();
    }

    public boolean paused() {
        return prefs.getBoolean("paused", false);
    }

    public void setPaused(boolean value) {
        prefs.edit().putBoolean("paused", value)
            .putLong("capture_since", System.currentTimeMillis()).apply();
    }

    public long captureSince() {
        return prefs.getLong("capture_since", 0);
    }

    public void resetCaptureStart() {
        prefs.edit().putLong("capture_since", System.currentTimeMillis()).apply();
    }

    public Chats chats() {
        return Chats.valueOf(prefs.getString("capture_chats", Chats.ALL.name()));
    }

    public void setChats(Chats value) {
        prefs.edit().putString("capture_chats", value.name()).apply();
    }

    public boolean mediaEnabled() {
        return prefs.getBoolean("capture_media", true);
    }

    public void setMediaEnabled(boolean enabled) {
        prefs.edit().putBoolean("capture_media", enabled).apply();
    }

    /** WhatsApp media folders the user granted, as tree URIs, where documents are looked up by name. */
    public java.util.Set<String> mediaFolders() {
        return new java.util.HashSet<>(prefs.getStringSet("media_folders", Collections.emptySet()));
    }

    public void addMediaFolder(String tree) {
        java.util.Set<String> folders = mediaFolders();
        folders.add(tree);
        prefs.edit().putStringSet("media_folders", folders).apply();
    }

    public void clearMediaFolders() {
        prefs.edit().remove("media_folders").apply();
    }

    public boolean lockEnabled() {
        return prefs.getBoolean("lock_enabled", false);
    }

    public void setLockEnabled(boolean value) {
        prefs.edit().putBoolean("lock_enabled", value).apply();
    }

    /** True once the user has accepted this version of the terms of use. */
    public boolean termsAccepted(int version) {
        return prefs.getInt("terms_version", 0) >= version;
    }

    /** When the terms were last accepted, or 0 if they never were. Kept on this phone only. */
    public long termsAcceptedAt() {
        return prefs.getLong("terms_accepted_at", 0);
    }

    public void acceptTerms(int version) {
        prefs.edit().putInt("terms_version", version)
            .putLong("terms_accepted_at", System.currentTimeMillis()).apply();
    }

    public long lastCapture() {
        return prefs.getLong("last_capture", 0);
    }

    void setLastCapture(long value) {
        prefs.edit().putLong("last_capture", value).apply();
    }
}
