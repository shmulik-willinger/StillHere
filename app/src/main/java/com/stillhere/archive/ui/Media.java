package com.stillhere.archive.ui;

import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.media.AudioAttributes;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import com.stillhere.archive.data.Archive;
import com.stillhere.archive.data.ArchivedAttachment;
import com.stillhere.archive.data.AttachmentSource;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Shows saved photos and plays saved audio inside StillHere. Photos are decoded from the encrypted
 * archive into memory only. Audio streams through {@link AttachmentSource}, so a WhatsApp voice note
 * (Ogg Opus) plays even when no installed app accepts that format.
 */
final class Media {
    /** Larger images stay as a file row; decoding them into memory for a chat bubble is not worth it. */
    static final long IMAGE_LIMIT = 40L * 1024 * 1024;

    private final Archive archive;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> images = new LruCache<>(
        (int) Math.min(Integer.MAX_VALUE, Runtime.getRuntime().maxMemory() / 8)) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    private final Map<String, Float> ratios = new HashMap<>();
    private final Map<String, Integer> durations = new HashMap<>();
    private final Set<String> pending = new HashSet<>();
    private final Set<String> failed = new HashSet<>();
    private final Runnable tick = this::tick;
    private Runnable observer;
    private MediaPlayer player;
    private String playing;
    private boolean prepared;
    private boolean released;
    private Runnable onError;

    Media(Archive archive) {
        this.archive = archive;
    }

    /** One screen at a time is told when playback state changes, so it can redraw its audio rows. */
    void observe(Runnable listener) { observer = listener; }

    void onPlaybackError(Runnable listener) { onError = listener; }

    // ---- Photos ----

    /** Photos and videos are shown as a picture in the bubble: the photo itself, or a video's first frame. */
    static boolean inline(ArchivedAttachment file) {
        if (file.bytes() <= 0) return false;
        return file.kind().equals("video") || (file.kind().equals("photo") && file.bytes() <= IMAGE_LIMIT);
    }

    Bitmap cached(ArchivedAttachment file, int maxSide) {
        return images.get(key(file, maxSide));
    }

    boolean failed(ArchivedAttachment file) {
        return failed.contains(file.id());
    }

    /** Width divided by height, once any decode of this photo has read its header; 0 before that. */
    float ratio(ArchivedAttachment file) {
        Float known = ratios.get(file.id());
        return known == null ? 0 : known;
    }

    void load(ArchivedAttachment file, int maxSide, Consumer<Bitmap> ready) {
        String key = key(file, maxSide);
        Bitmap known = images.get(key);
        if (known != null) {
            ready.accept(known);
            return;
        }
        if (failed.contains(file.id()) || !pending.add(key)) return;
        worker.execute(() -> {
            Bitmap bitmap = null;
            float[] ratio = {0};
            try {
                if (file.kind().equals("video")) {
                    bitmap = frame(file, maxSide);
                    if (bitmap != null) ratio[0] = bitmap.getWidth() / (float) Math.max(1, bitmap.getHeight());
                } else {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream((int) file.bytes());
                    archive.writeAttachment(file.id(), bytes);
                    ImageDecoder.Source source = ImageDecoder.createSource(ByteBuffer.wrap(bytes.toByteArray()));
                    bitmap = ImageDecoder.decodeBitmap(source, (decoder, info, unused) -> {
                        Size size = info.getSize();
                        ratio[0] = size.getHeight() == 0 ? 0 : size.getWidth() / (float) size.getHeight();
                        int longest = Math.max(size.getWidth(), size.getHeight());
                        if (longest > maxSide) {
                            float scale = maxSide / (float) longest;
                            decoder.setTargetSize(Math.max(1, Math.round(size.getWidth() * scale)),
                                Math.max(1, Math.round(size.getHeight() * scale)));
                        }
                    });
                }
            } catch (Exception error) {
                // The type only: the message can include a file name.
                android.util.Log.w("StillHere", "Photo preview failed: " + error.getClass().getSimpleName());
            }
            Bitmap result = bitmap;
            main.post(() -> {
                pending.remove(key);
                if (released) return;
                if (result == null) {
                    // The row falls back to the file card so the photo can still be opened or saved.
                    failed.add(file.id());
                    changed();
                    return;
                }
                if (ratio[0] > 0) ratios.put(file.id(), ratio[0]);
                images.put(key, result);
                ready.accept(result);
            });
        });
    }

    /** A video's opening frame, read through the encrypted archive without a decrypted copy. */
    private Bitmap frame(ArchivedAttachment file, int maxSide) throws java.io.IOException {
        try (MediaMetadataRetriever reader = new MediaMetadataRetriever()) {
            reader.setDataSource(new AttachmentSource(archive, file));
            Bitmap full = reader.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (full == null) return null;
            int longest = Math.max(full.getWidth(), full.getHeight());
            if (longest <= maxSide) return full;
            float scale = maxSide / (float) longest;
            Bitmap scaled = Bitmap.createScaledBitmap(full, Math.max(1, Math.round(full.getWidth() * scale)),
                Math.max(1, Math.round(full.getHeight() * scale)), true);
            if (scaled != full) full.recycle();
            return scaled;
        }
    }

    /** A preview of a file still in WhatsApp's folder, for the user to confirm a match. Not cached. */
    void preview(android.content.ContentResolver resolver, android.net.Uri uri, int side, Consumer<Bitmap> ready) {
        worker.execute(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = resolver.loadThumbnail(uri, new Size(side, side), null);
            } catch (Exception thumbnailMissing) {
                try (MediaMetadataRetriever reader = new MediaMetadataRetriever()) {
                    android.content.res.AssetFileDescriptor fd = resolver.openAssetFileDescriptor(uri, "r");
                    if (fd != null) {
                        try (fd) {
                            reader.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
                            bitmap = reader.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                        }
                    }
                } catch (Exception error) {
                    android.util.Log.w("StillHere", "Video preview failed: " + error.getClass().getSimpleName());
                }
            }
            Bitmap result = bitmap;
            main.post(() -> {
                if (!released && result != null) ready.accept(result);
            });
        });
    }

    private static String key(ArchivedAttachment file, int maxSide) {
        return file.id() + ":" + maxSide;
    }

    // ---- Audio ----

    boolean active(ArchivedAttachment file) {
        return file.id().equals(playing);
    }

    boolean isPlaying(ArchivedAttachment file) {
        return active(file) && prepared && player.isPlaying();
    }

    boolean preparing(ArchivedAttachment file) {
        return active(file) && !prepared;
    }

    int position(ArchivedAttachment file) {
        return active(file) && prepared ? player.getCurrentPosition() : 0;
    }

    /** Length in milliseconds, or -1 until it has been read from the file. */
    int duration(ArchivedAttachment file) {
        if (active(file) && prepared && player.getDuration() > 0) return player.getDuration();
        Integer known = durations.get(file.id());
        if (known != null) return known;
        String key = "duration:" + file.id();
        if (pending.add(key)) {
            worker.execute(() -> {
                int length = -1;
                try (MediaMetadataRetriever reader = new MediaMetadataRetriever()) {
                    reader.setDataSource(new AttachmentSource(archive, file));
                    String value = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                    if (value != null) length = Integer.parseInt(value);
                } catch (Exception error) {
                    android.util.Log.w("StillHere", "Audio length unavailable: " + error.getClass().getSimpleName());
                }
                int result = length;
                main.post(() -> {
                    pending.remove(key);
                    if (released) return;
                    durations.put(file.id(), result);
                    changed();
                });
            });
        }
        return -1;
    }

    void toggle(ArchivedAttachment file) {
        if (released) return;
        if (active(file)) {
            if (!prepared) return;
            if (player.isPlaying()) player.pause();
            else player.start();
            changed();
            return;
        }
        stop();
        MediaPlayer next = new MediaPlayer();
        player = next;
        playing = file.id();
        prepared = false;
        try {
            next.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            next.setDataSource(new AttachmentSource(archive, file));
            next.setOnPreparedListener(ready -> {
                if (player != ready) return;
                prepared = true;
                if (ready.getDuration() > 0) durations.put(file.id(), ready.getDuration());
                ready.start();
                changed();
            });
            next.setOnCompletionListener(done -> {
                if (player == done) stop();
            });
            next.setOnErrorListener((failedPlayer, what, extra) -> {
                if (player == failedPlayer) {
                    stop();
                    if (onError != null) onError.run();
                }
                return true;
            });
            next.prepareAsync();
        } catch (Exception error) {
            android.util.Log.w("StillHere", "Audio playback failed: " + error.getClass().getSimpleName());
            stop();
            if (onError != null) onError.run();
            return;
        }
        changed();
    }

    void seek(ArchivedAttachment file, int millis) {
        if (active(file) && prepared) {
            player.seekTo(millis);
            changed();
        }
    }

    void pause() {
        if (player != null && prepared && player.isPlaying()) {
            player.pause();
            changed();
        }
    }

    void stop() {
        main.removeCallbacks(tick);
        MediaPlayer old = player;
        player = null;
        playing = null;
        prepared = false;
        if (old != null) {
            old.release();
            changed();
        }
    }

    /** Drops every decrypted photo and stops playback, for example when the app lock engages. */
    void clear() {
        stop();
        images.evictAll();
        failed.clear();
    }

    void release() {
        released = true;
        clear();
        observer = null;
        onError = null;
        worker.shutdownNow();
    }

    private void tick() {
        changed();
    }

    private void changed() {
        main.removeCallbacks(tick);
        if (player != null && prepared && player.isPlaying()) main.postDelayed(tick, 200);
        if (observer != null) observer.run();
    }
}
