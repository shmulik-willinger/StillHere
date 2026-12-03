package com.stillhere.archive.data;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;

final class AttachmentStore {
    static final int CHUNK_SIZE = 128 * 1024;
    static final long SIZE_LIMIT = 100L * 1024 * 1024;

    static void create(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE attachments (file_id TEXT PRIMARY KEY NOT NULL, "
            + "message_id INTEGER NOT NULL UNIQUE REFERENCES messages(id) ON DELETE CASCADE, "
            + "byte_count INTEGER NOT NULL, metadata BLOB NOT NULL)");
        db.execSQL("CREATE TABLE attachment_chunks (file_id TEXT NOT NULL REFERENCES attachments(file_id) "
            + "ON DELETE CASCADE, chunk_no INTEGER NOT NULL, ciphertext BLOB NOT NULL, "
            + "PRIMARY KEY(file_id, chunk_no))");
    }

    static boolean store(SQLiteDatabase db, ContentResolver resolver, ArchiveCrypto crypto,
            long messageId, Uri uri, String suppliedMime) {
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())
                || AttachmentProvider.AUTHORITY.equals(uri.getAuthority())) return false;
        if (hasFile(db, messageId)) return false;
        ArchivedAttachment info = describe(resolver, uri, suppliedMime);
        if (info.bytes() > SIZE_LIMIT) return false;

        String id = info.id();
        try (InputStream source = resolver.openInputStream(uri)) {
            if (source == null) return false;
            byte[] buffer = new byte[CHUNK_SIZE];
            long total = 0;
            int index = 0;
            ContentValues file = new ContentValues();
            file.put("file_id", id);
            file.put("message_id", messageId);
            file.put("byte_count", 0);
            file.put("metadata", crypto.seal(id, new JSONArray().put(info.name()).put(info.mime()).toString()));
            db.insertOrThrow("attachments", null, file);
            while (true) {
                int count = fill(source, buffer);
                if (count == 0) break;
                total += count;
                if (total > SIZE_LIMIT) throw new IOException("Attachment is over size limit");
                ContentValues chunk = new ContentValues();
                chunk.put("file_id", id);
                chunk.put("chunk_no", index);
                chunk.put("ciphertext", crypto.sealBytes(chunkKey(id, index), buffer, count));
                db.insertOrThrow("attachment_chunks", null, chunk);
                ++index;
            }
            ContentValues bytes = new ContentValues();
            bytes.put("byte_count", total);
            db.update("attachments", bytes, "file_id = ?", new String[]{id});
            return true;
        } catch (IOException | SecurityException | IllegalArgumentException error) {
            // Log the failure type only. The message can contain the file name or source URI.
            android.util.Log.w("StillHere", "Attachment copy failed: " + error.getClass().getSimpleName());
            db.delete("attachments", "file_id = ?", new String[]{id});
            return false;
        }
    }

    static ArchivedAttachment info(ArchiveCrypto crypto, String id, long bytes, byte[] metadata) {
        try {
            JSONArray data = new JSONArray(crypto.open(id, metadata));
            return new ArchivedAttachment(id, data.getString(0), data.getString(1), bytes);
        } catch (JSONException error) {
            throw new IllegalStateException("Could not read attachment metadata", error);
        }
    }

    static byte[] readChunk(SQLiteDatabase db, ArchiveCrypto crypto, String id, int index) throws IOException {
        try (Cursor rows = db.query("attachment_chunks", new String[]{"ciphertext"},
                "file_id = ? AND chunk_no = ?", new String[]{id, Integer.toString(index)}, null, null, null)) {
            if (!rows.moveToFirst()) throw new IOException("Attachment is unavailable");
            return crypto.openBytes(chunkKey(id, index), rows.getBlob(0));
        }
    }

    static void writeTo(SQLiteDatabase db, ArchiveCrypto crypto, ArchivedAttachment info, OutputStream target)
            throws IOException {
        int chunks = (int) ((info.bytes() + CHUNK_SIZE - 1) / CHUNK_SIZE);
        for (int i = 0; i < chunks; ++i) target.write(readChunk(db, crypto, info.id(), i));
    }

    static boolean hasFile(SQLiteDatabase db, long messageId) {
        try (Cursor rows = db.query("attachments", new String[]{"file_id"}, "message_id = ?",
                new String[]{Long.toString(messageId)}, null, null, null)) {
            return rows.moveToFirst();
        }
    }

    private static ArchivedAttachment describe(ContentResolver resolver, Uri uri, String suppliedMime) {
        String mime = suppliedMime;
        String name = null;
        long size = -1;
        try {
            String declared = resolver.getType(uri);
            if (usableMime(declared)) mime = declared;
            try (Cursor row = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                    null, null, null)) {
                if (row != null && row.moveToFirst()) {
                    int nameIndex = row.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (nameIndex >= 0) name = row.getString(nameIndex);
                    int sizeIndex = row.getColumnIndex(OpenableColumns.SIZE);
                    if (sizeIndex >= 0 && !row.isNull(sizeIndex)) size = row.getLong(sizeIndex);
                }
            }
        } catch (RuntimeException ignored) {
            // Some providers allow an open with the URI grant without publishing metadata.
        }
        if (!usableMime(mime)) mime = "application/octet-stream";
        mime = mime.toLowerCase(Locale.ROOT);
        if (name == null || name.trim().isEmpty()) {
            String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
            name = extension == null ? "Attachment" : "Attachment." + extension;
        }
        name = name.replace('/', '_').replace('\\', '_').replace('\r', ' ').replace('\n', ' ').trim();
        if (name.length() > 180) name = name.substring(0, 180);
        return new ArchivedAttachment(UUID.randomUUID().toString(), name, mime, size);
    }

    private static boolean usableMime(String mime) {
        return mime != null && mime.matches("[a-zA-Z0-9!#$&^_.+\\-]+/[a-zA-Z0-9!#$&^_.+\\-]+");
    }

    private static int fill(InputStream source, byte[] buffer) throws IOException {
        int total = 0;
        while (total < buffer.length) {
            int count = source.read(buffer, total, buffer.length - total);
            if (count < 0) break;
            if (count == 0) {
                int next = source.read();
                if (next < 0) break;
                buffer[total++] = (byte) next;
            } else total += count;
        }
        return total;
    }

    private static String chunkKey(String id, int index) {
        return id + ":" + index;
    }
}
