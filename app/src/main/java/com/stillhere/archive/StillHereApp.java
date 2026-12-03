package com.stillhere.archive;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import com.stillhere.archive.capture.CaptureBatch;
import com.stillhere.archive.data.Archive;
import com.stillhere.archive.data.ArchiveSettings;
import com.stillhere.archive.data.RetentionJob;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

public final class StillHereApp extends Application {
    private final ExecutorService disk = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Archive archive;
    private ArchiveSettings settings;
    private Runnable observer;
    private boolean connected;
    private boolean captureError;

    /**
     * StillHere's own screens are English only, laid out left to right with English dates and times,
     * even when the phone's language is Hebrew. Chat rows and message bubbles opt back into the phone's
     * direction with Ui.phoneDirection, so the archive reads like WhatsApp does on that phone.
     */
    public static final Locale LOCALE = Locale.US;

    public static Context english(Context base) {
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(LOCALE);
        return base.createConfigurationContext(config);
    }

    @Override protected void attachBaseContext(Context base) {
        Locale.setDefault(LOCALE);
        super.attachBaseContext(english(base));
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        // Android resets the default locale to the phone's language when it changes.
        Locale.setDefault(LOCALE);
    }

    @Override public void onCreate() {
        super.onCreate();
        settings = new ArchiveSettings(this);
        archive = new Archive(this, settings);
        RetentionJob.schedule(this);
    }

    public ArchiveSettings settings() { return settings; }
    public Archive archive() { return archive; }
    public boolean connected() { return connected; }
    public boolean captureError() { return captureError; }

    public void observe(Runnable listener) { observer = listener; }

    public void removeObserver(Runnable listener) {
        if (observer == listener) observer = null;
    }

    public void listenerChanged(boolean value) {
        connected = value;
        notifyChanged();
    }

    public void capture(Supplier<CaptureBatch> parse) {
        runOnDisk(() -> {
            CaptureBatch batch = parse.get();
            boolean saved = batch != null && archive.capture(batch);
            if (batch != null && (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                android.util.Log.i("StillHere", "capture: archive saved=" + saved + " entries=" + batch.entries().size());
            }
            return saved;
        }, saved -> {
            if (saved) {
                captureError = false;
                notifyChanged();
            }
            retryDocuments();
        }, () -> {
            captureError = true;
            notifyChanged();
        });
    }

    /** WhatsApp may still be downloading a document or video when its notification arrives, so look again. */
    private static final long[] DOCUMENT_RETRIES = {15_000, 90_000, 300_000};

    private void retryDocuments() {
        runOnDisk(archive::takeWaitingDocuments, ids -> {
            if (ids.isEmpty()) return;
            scheduleDocumentRetry(new java.util.ArrayList<>(ids), 0);
        }, () -> {});
    }

    private void scheduleDocumentRetry(java.util.List<Long> ids, int attempt) {
        if (attempt >= DOCUMENT_RETRIES.length) return;
        main.postDelayed(() -> runOnDisk(() -> {
            archive.findDocuments(ids);
            java.util.List<Long> left = new java.util.ArrayList<>();
            for (long id : ids) {
                Archive.Message msg = archive.message(id);
                if (msg != null && msg.attachment() == null) left.add(id);
            }
            return left;
        }, left -> {
            if (left.size() < ids.size()) notifyChanged();
            if (!left.isEmpty()) scheduleDocumentRetry(left, attempt + 1);
        }, () -> {}), DOCUMENT_RETRIES[attempt]);
    }

    public <T> void runOnDisk(Supplier<T> task, Consumer<T> success, Runnable failure) {
        disk.execute(() -> {
            try {
                T result = task.get();
                main.post(() -> success.accept(result));
            } catch (RuntimeException error) {
                android.util.Log.w("StillHere", "Archive operation failed: " + error.getClass().getSimpleName());
                main.post(failure);
            }
        });
    }

    public void notifyChanged() {
        if (observer != null) observer.run();
    }
}
