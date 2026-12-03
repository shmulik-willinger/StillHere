package com.stillhere.archive.data;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import com.stillhere.archive.capture.CaptureBatch;
import java.io.IOException;
import java.io.OutputStream;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;

/** Archive operations run on the serial disk executor. The provider can also read attachments. */
public final class Archive extends SQLiteOpenHelper {
    public static final int SEARCH_LIMIT = 250;
    public static final int ATTACHMENT_CHUNK_BYTES = AttachmentStore.CHUNK_SIZE;
    private static final String SELECT = "SELECT m.id, m.fingerprint, m.conversation, m.event_at, m.payload,"
        + " a.file_id, a.byte_count, a.metadata FROM messages m"
        + " LEFT JOIN attachments a ON a.message_id = m.id";
    private static final int CACHED_ENTRIES = 20_000;
    private final ArchiveSettings settings;
    private final ContentResolver resolver;
    // Every decryption is a round trip to the Android Keystore. Saved entries never change, so the
    // decrypted form is kept in memory and reused by list reloads and by each search keystroke.
    private final Map<String, Payload> payloads = recent(CACHED_ENTRIES);
    private final Map<String, ArchivedAttachment> files = recent(CACHED_ENTRIES);
    private ArchiveCrypto crypto;
    /** Document messages whose file WhatsApp had not saved yet when the notification arrived. */
    private final java.util.Set<Long> waitingDocuments = Collections.synchronizedSet(new java.util.LinkedHashSet<>());

    private record Payload(String title, String sender, String text, boolean group, boolean business,
                           boolean imported) {}

    public record Message(long id, String conversation, long time, String title, String sender, String text,
                          boolean group, boolean business, boolean imported, ArchivedAttachment attachment) {
        public String preview() {
            if (!text.trim().isEmpty()) return text;
            return attachment == null ? "" : attachment.name();
        }
    }

    public Archive(Context context, ArchiveSettings settings) {
        super(context, "archive.db", null, 3);
        resolver = context.getContentResolver();
        this.settings = settings;
        setWriteAheadLoggingEnabled(true);
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
        // SQLite returns a row for this setting, so step the query to apply it.
        try (Cursor setting = db.rawQuery("PRAGMA secure_delete = ON", null)) {
            setting.moveToFirst();
        }
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE messages (id INTEGER PRIMARY KEY, fingerprint TEXT NOT NULL UNIQUE,"
            + " conversation TEXT NOT NULL, event_at INTEGER NOT NULL, payload BLOB NOT NULL)");
        db.execSQL("CREATE INDEX conversation_order ON messages(conversation, event_at, id)");
        db.execSQL("CREATE INDEX message_time ON messages(event_at)");
        db.execSQL("CREATE TABLE removed (fingerprint TEXT PRIMARY KEY NOT NULL, event_at INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX removed_time ON removed(event_at)");
        AttachmentStore.create(db);
        createClaims(db);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if (to != 3) throw new IllegalStateException("Missing archive migration");
        if (from < 2) AttachmentStore.create(db);
        if (from < 3) createClaims(db);
    }

    /** Which WhatsApp video file went to which message, as keyed tokens, so one file is never used twice. */
    private static void createClaims(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE claims (source TEXT PRIMARY KEY NOT NULL, "
            + "message_id INTEGER NOT NULL REFERENCES messages(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX claim_message ON claims(message_id)");
    }

    private static <V> Map<String, V> recent(int limit) {
        return Collections.synchronizedMap(new LinkedHashMap<String, V>(256, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                return size() > limit;
            }
        });
    }

    /** Drops decrypted copies so deleted or expired entries do not stay in memory. */
    private void forget() {
        payloads.clear();
        files.clear();
    }

    private synchronized ArchiveCrypto crypto() {
        if (crypto == null) crypto = new ArchiveCrypto();
        return crypto;
    }

    public boolean capture(CaptureBatch batch) {
        if (settings.paused() || batch.observedAt() < settings.captureSince()) return false;
        long earliest = Math.max(settings.captureSince(),
            Math.max(settings.retentionFloor(), settings.retention().cutoff(batch.observedAt())));
        boolean media = settings.mediaEnabled();
        SQLiteDatabase db = getWritableDatabase();
        boolean saved = false;
        WhatsAppFiles.Index documents = null;
        WhatsAppFiles.Index videos = null;
        db.beginTransactionNonExclusive();
        try {
            ArchiveCrypto keys = crypto();
            String chat = keys.token("chat", batch.source(), batch.profile(), batch.conversationKey());
            boolean business = batch.source().equals("com.whatsapp.w4b");
            for (CaptureBatch.Entry entry : batch.entries()) {
                if (entry.eventTime() < earliest) continue;
                String fingerprint = keys.token("message", chat, entry.senderKey(),
                    Long.toString(entry.identityTime()), entry.text(), Integer.toString(entry.occurrence()));
                if (removed(db, fingerprint)) continue;
                boolean hasText = !entry.text().trim().isEmpty();
                boolean tryAttachment = media && entry.attachment() != null;
                if (!hasText && !tryAttachment) continue;

                long id = findMessage(db, fingerprint);
                boolean inserted = id == -1;
                if (inserted) {
                    JSONArray data = payload(batch.title(), entry.sender(), entry.text(), batch.group(), business, false);
                    id = insert(db, fingerprint, chat, entry.eventTime(), data);
                }

                boolean attached = tryAttachment && AttachmentStore.store(db, resolver, keys, id,
                    entry.attachment(), entry.mediaType());
                String document = media && !tryAttachment ? WhatsAppFiles.documentName(entry.text()) : null;
                if (document != null && !AttachmentStore.hasFile(db, id)) {
                    if (documents == null) documents = documentIndex(true, false);
                    WhatsAppFiles.Found file = documents == null ? null : documents.find(document, entry.eventTime());
                    boolean copied = file != null && AttachmentStore.store(db, resolver, keys, id, file.uri(), file.mime());
                    if (copied) attached = true;
                    else if (documents != null) waitingDocuments.add(id);
                }
                if (media && !tryAttachment && WhatsAppFiles.isVideoLabel(entry.text()) && !AttachmentStore.hasFile(db, id)) {
                    if (videos == null) videos = documentIndex(false, true);
                    boolean copied = videos != null && attachNearbyVideo(db, keys, videos, id, entry.eventTime());
                    if (copied) attached = true;
                    else if (videos != null) waitingDocuments.add(id);
                }
                if (inserted && !hasText && !attached) {
                    db.delete("messages", "id = ?", new String[]{Long.toString(id)});
                }
                saved |= (inserted && hasText) || attached;
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (saved) settings.setLastCapture(batch.observedAt());
        return saved;
    }

    /** The document messages still waiting for their file, cleared as they are handed out. */
    public List<Long> takeWaitingDocuments() {
        synchronized (waitingDocuments) {
            List<Long> ids = new ArrayList<>(waitingDocuments);
            waitingDocuments.clear();
            return ids;
        }
    }

    /** Null when no WhatsApp folder is linked, so callers can tell "not linked" from "not found". */
    private WhatsAppFiles.Index documentIndex(boolean documents, boolean videos) {
        List<Uri> folders = WhatsAppFiles.readable(resolver, settings.mediaFolders());
        if (folders.isEmpty()) return null;
        return WhatsAppFiles.index(resolver, folders, documents, videos);
    }

    public boolean documentsLinked() {
        return !WhatsAppFiles.readable(resolver, settings.mediaFolders()).isEmpty();
    }

    /** How many files the linked folders show, so linking the wrong folder can be pointed out. */
    public int linkedDocumentCount() {
        WhatsAppFiles.Index index = documentIndex(true, true);
        return index == null ? 0 : index.size();
    }

    public Message message(long id) {
        List<Message> found = read(getReadableDatabase().rawQuery(SELECT + " WHERE m.id = ?",
            new String[]{Long.toString(id)}));
        return found.isEmpty() ? null : found.get(0);
    }

    /**
     * Copies WhatsApp's saved file into the archive for each given document message that has none.
     * With no ids, every saved document message without a file is tried. Returns how many were attached.
     */
    public int findDocuments(List<Long> ids) {
        if (!settings.mediaEnabled() || !documentsLinked()) return 0;
        List<Message> candidates = new ArrayList<>();
        if (ids == null) {
            for (Message msg : read(getReadableDatabase().rawQuery(SELECT
                    + " WHERE a.file_id IS NULL AND m.event_at >= ?", new String[]{Long.toString(cutoff())}))) {
                candidates.add(msg);
            }
        } else {
            for (long id : ids) {
                Message msg = message(id);
                if (msg != null) candidates.add(msg);
            }
        }
        boolean needDocuments = false;
        boolean needVideos = false;
        for (Message msg : candidates) {
            if (msg.attachment() != null || msg.imported()) continue;
            if (WhatsAppFiles.isVideoLabel(msg.text())) needVideos = true;
            else if (WhatsAppFiles.documentName(msg.text()) != null) needDocuments = true;
        }
        if (!needDocuments && !needVideos) return 0;
        WhatsAppFiles.Index documents = documentIndex(needDocuments, needVideos);
        if (documents == null) return 0;
        int attached = 0;
        ArchiveCrypto keys = crypto();
        SQLiteDatabase db = getWritableDatabase();
        for (Message msg : candidates) {
            if (msg.attachment() != null || msg.imported()) continue;
            boolean video = WhatsAppFiles.isVideoLabel(msg.text());
            String name = video ? null : WhatsAppFiles.documentName(msg.text());
            if (!video && name == null) continue;
            WhatsAppFiles.Found file = name == null ? null : documents.find(name, msg.time());
            if (!video && file == null) continue;
            db.beginTransactionNonExclusive();
            try {
                boolean copied = video ? attachNearbyVideo(db, keys, documents, msg.id(), msg.time())
                    : !AttachmentStore.hasFile(db, msg.id())
                        && AttachmentStore.store(db, resolver, keys, msg.id(), file.uri(), file.mime());
                if (copied) ++attached;
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }
        return attached;
    }

    /** Takes the first unclaimed video WhatsApp saved within minutes of the message, as auto-download does. */
    private boolean attachNearbyVideo(SQLiteDatabase db, ArchiveCrypto keys, WhatsAppFiles.Index index,
            long id, long time) {
        if (AttachmentStore.hasFile(db, id)) return false;
        for (WhatsAppFiles.Found file : index.videosFor(time, true, name -> claimed(db, keys, name))) {
            if (storeVideo(db, keys, id, file)) return true;
        }
        return false;
    }

    private boolean storeVideo(SQLiteDatabase db, ArchiveCrypto keys, long id, WhatsAppFiles.Found file) {
        if (!AttachmentStore.store(db, resolver, keys, id, file.uri(), file.mime())) return false;
        ContentValues claim = new ContentValues();
        claim.put("source", keys.token("source", file.name()));
        claim.put("message_id", id);
        db.insertWithOnConflict("claims", null, claim, SQLiteDatabase.CONFLICT_REPLACE);
        return true;
    }

    private static boolean claimed(SQLiteDatabase db, ArchiveCrypto keys, String name) {
        try (Cursor rows = db.query("claims", new String[]{"message_id"}, "source = ?",
                new String[]{keys.token("source", name)}, null, null, null, "1")) {
            return rows.moveToFirst();
        }
    }

    /**
     * Videos the user may have downloaded in WhatsApp after this message arrived, newest first, for them
     * to confirm. Null when no WhatsApp folder is linked.
     */
    public List<WhatsAppFiles.Found> videoCandidates(long id) {
        WhatsAppFiles.Index index = documentIndex(false, true);
        if (index == null) return null;
        Message msg = message(id);
        if (msg == null) return new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        ArchiveCrypto keys = crypto();
        List<WhatsAppFiles.Found> found = new ArrayList<>(index.videosFor(msg.time(), false, name -> claimed(db, keys, name)));
        Collections.reverse(found);
        return found.size() > 20 ? new ArrayList<>(found.subList(0, 20)) : found;
    }

    /** Saves the video the user confirmed for a message. */
    public boolean attachVideo(long id, WhatsAppFiles.Found file) {
        if (!settings.mediaEnabled()) return false;
        SQLiteDatabase db = getWritableDatabase();
        ArchiveCrypto keys = crypto();
        db.beginTransactionNonExclusive();
        try {
            boolean saved = !AttachmentStore.hasFile(db, id) && storeVideo(db, keys, id, file);
            db.setTransactionSuccessful();
            return saved;
        } finally {
            db.endTransaction();
        }
    }

    public int saveShared(List<Uri> files, String mime) {
        if (!settings.mediaEnabled()) return 0;
        int saved = 0;
        long now = System.currentTimeMillis();
        ArchiveCrypto keys = crypto();
        String chat = keys.token("shares");
        SQLiteDatabase db = getWritableDatabase();
        for (Uri file : files) {
            if (!settings.mediaEnabled()) break;
            db.beginTransactionNonExclusive();
            try {
                String fingerprint = keys.token("import", UUID.randomUUID().toString());
                long id = insert(db, fingerprint, chat, now, payload("Shared files", "", "", false, false, true));
                if (AttachmentStore.store(db, resolver, keys, id, file, mime)) {
                    db.setTransactionSuccessful();
                    ++saved;
                }
            } finally {
                db.endTransaction();
            }
        }
        return saved;
    }

    private static JSONArray payload(String title, String sender, String body, boolean group,
            boolean business, boolean imported) {
        return new JSONArray().put(title).put(sender).put(body).put(group).put(business).put(imported);
    }

    private long insert(SQLiteDatabase db, String fingerprint, String chat, long time, JSONArray payload) {
        ContentValues values = new ContentValues();
        values.put("fingerprint", fingerprint);
        values.put("conversation", chat);
        values.put("event_at", time);
        values.put("payload", crypto().seal(fingerprint, payload.toString()));
        return db.insertOrThrow("messages", null, values);
    }

    private static boolean removed(SQLiteDatabase db, String fingerprint) {
        try (Cursor rows = db.query("removed", new String[]{"fingerprint"}, "fingerprint = ?",
                new String[]{fingerprint}, null, null, null, "1")) {
            return rows.moveToFirst();
        }
    }

    private static long findMessage(SQLiteDatabase db, String fingerprint) {
        try (Cursor rows = db.query("messages", new String[]{"id"}, "fingerprint = ?",
                new String[]{fingerprint}, null, null, null, "1")) {
            return rows.moveToFirst() ? rows.getLong(0) : -1;
        }
    }

    public List<Message> conversations() {
        return read(getReadableDatabase().rawQuery(SELECT + " WHERE m.event_at >= ?"
            + " AND m.id = (SELECT other.id FROM messages other WHERE other.conversation = m.conversation"
            + " ORDER BY other.event_at DESC, other.id DESC LIMIT 1) ORDER BY m.event_at DESC, m.id DESC",
            new String[]{Long.toString(cutoff())}));
    }

    public List<Message> conversation(String conversation) {
        return read(getReadableDatabase().rawQuery(SELECT + " WHERE m.conversation = ? AND m.event_at >= ?"
            + " ORDER BY m.event_at ASC, m.id ASC", new String[]{conversation, Long.toString(cutoff())}));
    }

    public List<Message> search(String query) {
        String[] terms = normalize(query).trim().split("\\s+");
        List<Message> results = new ArrayList<>();
        try (Cursor rows = getReadableDatabase().rawQuery(SELECT + " WHERE m.event_at >= ?"
                + " ORDER BY m.event_at DESC, m.id DESC", new String[]{Long.toString(cutoff())})) {
            while (results.size() < SEARCH_LIMIT && rows.moveToNext()) {
                Message msg = decode(rows);
                String filename = msg.attachment() == null ? "" : " " + msg.attachment().name();
                String haystack = normalize(msg.title() + " " + msg.sender() + " " + msg.text() + filename);
                boolean match = true;
                for (String term : terms) {
                    if (!haystack.contains(term)) {
                        match = false;
                        break;
                    }
                }
                if (match) results.add(msg);
            }
        }
        return results;
    }

    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    private List<Message> read(Cursor rows) {
        try (rows) {
            List<Message> data = new ArrayList<>();
            while (rows.moveToNext()) data.add(decode(rows));
            return data;
        }
    }

    private Message decode(Cursor row) {
        String fingerprint = row.getString(1);
        Payload data = payloads.get(fingerprint);
        if (data == null) {
            try {
                JSONArray payload = new JSONArray(crypto().open(fingerprint, row.getBlob(4)));
                data = new Payload(payload.getString(0), payload.getString(1), payload.getString(2),
                    payload.getBoolean(3), payload.getBoolean(4), payload.optBoolean(5));
            } catch (JSONException error) {
                throw new IllegalStateException("Could not read archive entry", error);
            }
            payloads.put(fingerprint, data);
        }
        ArchivedAttachment media = row.isNull(5) ? null
            : attachmentInfo(row.getString(5), row.getLong(6), row.getBlob(7));
        return new Message(row.getLong(0), row.getString(2), row.getLong(3), data.title(), data.sender(),
            data.text(), data.group(), data.business(), data.imported(), media);
    }

    private ArchivedAttachment attachmentInfo(String id, long bytes, byte[] metadata) {
        ArchivedAttachment known = files.get(id);
        if (known == null) {
            known = AttachmentStore.info(crypto(), id, bytes, metadata);
            files.put(id, known);
        }
        return known.bytes() == bytes ? known : new ArchivedAttachment(id, known.name(), known.mime(), bytes);
    }

    public ArchivedAttachment attachment(String id) {
        try (Cursor rows = getReadableDatabase().rawQuery("SELECT a.byte_count, a.metadata FROM attachments a"
                + " JOIN messages m ON m.id = a.message_id WHERE a.file_id = ? AND m.event_at >= ?",
                new String[]{id, Long.toString(cutoff())})) {
            if (!rows.moveToFirst()) return null;
            return attachmentInfo(id, rows.getLong(0), rows.getBlob(1));
        }
    }

    public byte[] attachmentChunk(String id, int index) throws IOException {
        return AttachmentStore.readChunk(getReadableDatabase(), crypto(), id, index);
    }

    public void writeAttachment(String id, OutputStream target) throws IOException {
        ArchivedAttachment info = attachment(id);
        if (info == null) throw new IOException("Attachment is unavailable");
        AttachmentStore.writeTo(getReadableDatabase(), crypto(), info, target);
    }

    public void deleteMessage(long id) {
        delete("id = ?", Long.toString(id));
    }

    public void deleteConversation(String conversation) {
        delete("conversation = ?", conversation);
    }

    private void delete(String where, String argument) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransactionNonExclusive();
        try {
            db.execSQL("INSERT OR IGNORE INTO removed SELECT fingerprint, event_at FROM messages WHERE " + where,
                new Object[]{argument});
            db.delete("messages", where, new String[]{argument});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        forget();
    }

    public void deleteAll() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransactionNonExclusive();
        try {
            db.delete("messages", null, null);
            db.delete("removed", null, null);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        forget();
        settings.resetCaptureStart();
        settings.setLastCapture(0);
    }

    public boolean prune() {
        long cutoff = cutoff();
        if (cutoff == 0) return false;
        SQLiteDatabase db = getWritableDatabase();
        String[] bound = {Long.toString(cutoff)};
        db.beginTransactionNonExclusive();
        boolean changed;
        try {
            db.delete("removed", "event_at < ?", bound);
            changed = db.delete("messages", "event_at < ?", bound) > 0;
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (changed) forget();
        settings.recordRetentionFloor(cutoff);
        return changed;
    }

    private long cutoff() {
        return settings.retention().cutoff(System.currentTimeMillis());
    }
}
