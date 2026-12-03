package com.stillhere.archive.data;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.os.ProxyFileDescriptorCallback;
import android.os.storage.StorageManager;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.OsConstants;
import com.stillhere.archive.StillHereApp;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;

/** Opens an individually granted attachment as a seekable, decrypted descriptor. */
public final class AttachmentProvider extends ContentProvider {
    public static final String AUTHORITY = "com.stillhere.archive.attachments";
    private Handler io;

    @Override public boolean onCreate() {
        HandlerThread reads = new HandlerThread("attachment-reader");
        reads.start();
        io = new Handler(reads.getLooper());
        return true;
    }

    @Override public String getType(Uri uri) {
        ArchivedAttachment file = file(uri);
        return file == null ? null : file.mime();
    }

    @Override public Cursor query(Uri uri, String[] projection, String where, String[] args, String order) {
        String[] columns = projection == null
            ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : projection;
        MatrixCursor rows = new MatrixCursor(columns);
        ArchivedAttachment file = file(uri);
        if (file != null) {
            Object[] row = new Object[columns.length];
            for (int i = 0; i < columns.length; ++i) {
                if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) row[i] = file.name();
                else if (OpenableColumns.SIZE.equals(columns[i])) row[i] = file.bytes();
            }
            rows.addRow(row);
        }
        return rows;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("Read-only archive");
        ArchivedAttachment file = file(uri);
        if (file == null) throw new FileNotFoundException("Attachment is unavailable");
        StorageManager storage = getContext().getSystemService(StorageManager.class);
        try {
            return storage.openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY,
                new AttachmentReader(archive(), file), io);
        } catch (IOException error) {
            FileNotFoundException missing = new FileNotFoundException("Could not open attachment");
            missing.initCause(error);
            throw missing;
        }
    }

    private ArchivedAttachment file(Uri uri) {
        List<String> path = uri.getPathSegments();
        return path.size() == 2 && "attachment".equals(path.get(0)) ? archive().attachment(path.get(1)) : null;
    }

    private Archive archive() {
        return ((StillHereApp) getContext().getApplicationContext()).archive();
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }

    private static final class AttachmentReader extends ProxyFileDescriptorCallback {
        private final Archive archive;
        private final ArchivedAttachment file;
        private int lastIndex = -1;
        private byte[] lastChunk;

        AttachmentReader(Archive archive, ArchivedAttachment file) {
            this.archive = archive;
            this.file = file;
        }

        @Override public long onGetSize() { return file.bytes(); }

        @Override public int onRead(long offset, int size, byte[] output) throws ErrnoException {
            final int chunkSize = Archive.ATTACHMENT_CHUNK_BYTES;
            if (offset < 0) throw new ErrnoException("read", OsConstants.EINVAL);
            long end = offset + Math.min((long) size, Math.max(0, file.bytes() - offset));
            int copied = 0;
            try {
                while (offset < end) {
                    int index = (int) (offset / chunkSize);
                    int start = (int) (offset % chunkSize);
                    if (index != lastIndex) {
                        lastChunk = archive.attachmentChunk(file.id(), index);
                        lastIndex = index;
                    }
                    int count = (int) Math.min(end - offset, lastChunk.length - start);
                    if (count <= 0) throw new IOException("Invalid attachment chunk");
                    System.arraycopy(lastChunk, start, output, copied, count);
                    offset += count;
                    copied += count;
                }
                return copied;
            } catch (IOException | RuntimeException error) {
                throw new ErrnoException("read", OsConstants.EIO);
            }
        }

        @Override public void onRelease() { lastChunk = null; }
    }
}
