package com.stillhere.archive.data;

import android.net.Uri;
import java.util.Locale;

public record ArchivedAttachment(String id, String name, String mime, long bytes) {
    public Uri uri() {
        return new Uri.Builder().scheme("content").authority(AttachmentProvider.AUTHORITY)
            .appendPath("attachment").appendPath(id).build();
    }

    /**
     * photo, audio, video or file. The type WhatsApp reports wins; the file name decides when the
     * source only called it application/octet-stream, as can happen with .opus voice notes.
     */
    public String kind() {
        if (mime.startsWith("image/")) return "photo";
        if (mime.startsWith("audio/")) return "audio";
        if (mime.startsWith("video/")) return "video";
        String lower = name.toLowerCase(Locale.ROOT);
        int dot = lower.lastIndexOf('.');
        String extension = dot < 0 ? "" : lower.substring(dot + 1);
        return switch (extension) {
            case "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp" -> "photo";
            case "opus", "ogg", "oga", "m4a", "aac", "mp3", "wav", "amr", "flac" -> "audio";
            case "mp4", "3gp", "webm", "mkv", "mov" -> "video";
            default -> "file";
        };
    }
}
