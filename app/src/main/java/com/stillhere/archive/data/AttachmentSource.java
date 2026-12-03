package com.stillhere.archive.data;

import android.media.MediaDataSource;
import java.io.IOException;

/**
 * Feeds a saved attachment to Android's media player straight from the encrypted archive, one chunk
 * at a time, so a voice note plays inside StillHere without a decrypted copy on disk or another app.
 */
public final class AttachmentSource extends MediaDataSource {
    private final Archive archive;
    private final ArchivedAttachment file;
    private int lastIndex = -1;
    private byte[] lastChunk;

    public AttachmentSource(Archive archive, ArchivedAttachment file) {
        this.archive = archive;
        this.file = file;
    }

    @Override public synchronized int readAt(long position, byte[] buffer, int offset, int size) throws IOException {
        if (position < 0) throw new IOException("Invalid position");
        if (position >= file.bytes()) return -1;
        if (size <= 0) return 0;
        final int chunkSize = Archive.ATTACHMENT_CHUNK_BYTES;
        long end = Math.min(position + size, file.bytes());
        int copied = 0;
        while (position < end) {
            int index = (int) (position / chunkSize);
            int start = (int) (position % chunkSize);
            if (index != lastIndex) {
                lastChunk = archive.attachmentChunk(file.id(), index);
                lastIndex = index;
            }
            int count = (int) Math.min(end - position, lastChunk.length - start);
            if (count <= 0) throw new IOException("Invalid attachment chunk");
            System.arraycopy(lastChunk, start, buffer, offset + copied, count);
            position += count;
            copied += count;
        }
        return copied;
    }

    @Override public long getSize() { return file.bytes(); }

    @Override public synchronized void close() {
        lastChunk = null;
        lastIndex = -1;
    }
}
