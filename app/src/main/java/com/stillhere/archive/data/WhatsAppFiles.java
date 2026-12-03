package com.stillhere.archive.data;

import android.content.ContentResolver;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * WhatsApp never puts documents or videos in its notifications; the notification only says
 * "📄 name.pdf (2 pages)" or "🎥 Video". It does save each received file under
 * Android/media/&lt;package&gt;/…/Media, which StillHere can read once the user grants that folder through
 * Android's folder picker. Documents are found there by the name the notification gave. Videos are named
 * VID-date-WAnnnn.mp4 with no link to their chat, so they are matched by when WhatsApp saved them.
 */
public final class WhatsAppFiles {
    private static final String STORAGE = "com.android.externalstorage.documents";
    private static final String DOCUMENT_MARK = "📄"; // 📄
    private static final String VIDEO_MARK = "\uD83C\uDFA5"; // video camera
    /** Folders on the way from Android/media down to WhatsApp's documents and videos. Images and stickers are skipped. */
    private static final Set<String> PATH = new HashSet<>(Arrays.asList("Android", "media", "com.whatsapp",
        "com.whatsapp.w4b", "WhatsApp", "WhatsApp Business", "Media", "Private"));
    /** A file must be at least this new relative to its message, so an older file with the same name is not taken. */
    private static final long CLOCK_SLACK = 10 * 60 * 1000L;
    /** A video saved this close to its notification is taken without asking: WhatsApp's auto-download. */
    private static final long VIDEO_BEFORE = 2 * 60 * 1000L;
    private static final long VIDEO_AFTER = 10 * 60 * 1000L;
    private static final int MAX_DEPTH = 6;

    private WhatsAppFiles() {}

    /** Where the folder picker opens, so the user only has to confirm. */
    public static Uri suggestedFolder(boolean business) {
        String path = business ? "primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media"
            : "primary:Android/media/com.whatsapp/WhatsApp/Media";
        return DocumentsContract.buildDocumentUri(STORAGE, path);
    }

    /** The file name in a WhatsApp document notification, or null when the text is not one. */
    public static String documentName(String text) {
        if (text == null) return null;
        String line = stripMarks(text).trim();
        int newline = line.indexOf('\n');
        if (newline >= 0) line = line.substring(0, newline).trim();
        if (!line.startsWith(DOCUMENT_MARK)) return null;
        line = line.substring(DOCUMENT_MARK.length()).trim();
        // WhatsApp adds the page count in brackets after the name: "report.pdf (3 pages)".
        if (line.endsWith(")")) {
            int open = line.lastIndexOf(" (");
            if (open > 0 && hasExtension(line.substring(0, open).trim())) return line.substring(0, open).trim();
        }
        return hasExtension(line) ? line : null;
    }

    /** True for WhatsApp's video notification: "🎥 Video", or "🎥 " followed by the caption. */
    public static boolean isVideoLabel(String text) {
        return text != null && stripMarks(text).trim().startsWith(VIDEO_MARK);
    }

    /** The caption of a video label, or "" when the label is only WhatsApp's word for "Video". */
    public static String videoCaption(String text) {
        if (!isVideoLabel(text)) return text == null ? "" : text;
        String rest = stripMarks(text).trim().substring(VIDEO_MARK.length()).trim();
        return rest.matches("\\S*") ? "" : rest;
    }

    /**
     * How names are compared. A notification trims and reflows the file name, so "    -3  2017-2018.pdf"
     * on disk shows as "-3 2017-2018.pdf"; Hebrew and Arabic names also gain invisible direction marks.
     */
    static String matchKey(String name) {
        String plain = stripMarks(java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFC));
        return plain.replaceAll("\\s+", " ").trim().toLowerCase(java.util.Locale.ROOT);
    }

    /** Removes invisible text-direction marks that right-to-left text often carries. */
    private static String stripMarks(String text) {
        return text.replaceAll("[\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]", "");
    }

    private static boolean hasExtension(String name) {
        return name.matches("(?s).+\\.[\\p{L}\\p{N}]{1,8}");
    }

    /** Linked folders that Android still lets StillHere read. */
    static List<Uri> readable(ContentResolver resolver, Set<String> linked) {
        Set<String> granted = new HashSet<>();
        for (UriPermission permission : resolver.getPersistedUriPermissions()) {
            if (permission.isReadPermission()) granted.add(permission.getUri().toString());
        }
        List<Uri> folders = new ArrayList<>();
        for (String folder : linked) {
            if (granted.contains(folder)) folders.add(Uri.parse(folder));
        }
        return folders;
    }

    /** Lists the documents in the linked folders once, so several messages can be matched in one pass. */
    /** Only the folders that are asked for are listed: WhatsApp's video folders can hold thousands of files. */
    static Index index(ContentResolver resolver, List<Uri> folders, boolean documents, boolean videos) {
        Index index = new Index(documents, videos);
        for (Uri tree : folders) {
            try {
                // A folder picked further down, such as "WhatsApp Video" itself, sets the kind from its own name.
                String root = DocumentsContract.getTreeDocumentId(tree);
                String leaf = root.substring(Math.max(root.lastIndexOf('/'), root.lastIndexOf(':')) + 1);
                Kind picked = folderKind(leaf, null);
                if (picked == null || index.wants(picked)) walk(resolver, tree, root, 0, picked, index);
            } catch (RuntimeException error) {
                // A folder that was moved or whose grant was revoked is skipped; the type only, no paths.
                android.util.Log.w("StillHere", "WhatsApp folder unreadable: " + error.getClass().getSimpleName());
            }
        }
        return index;
    }

    private static void walk(ContentResolver resolver, Uri tree, String parent, int depth, Kind kind, Index index) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent);
        String[] columns = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE};
        List<String[]> folders = new ArrayList<>();
        try (Cursor rows = resolver.query(children, columns, null, null, null)) {
            if (rows == null) return;
            while (rows.moveToNext()) {
                String id = rows.getString(0);
                String name = rows.getString(1);
                String mime = rows.getString(2);
                if (id == null || name == null) continue;
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    Kind inside = folderKind(name, kind);
                    boolean wanted = inside == null ? followed(name) : index.wants(inside);
                    if (depth < MAX_DEPTH && wanted) folders.add(new String[]{id, name});
                } else {
                    long modified = rows.isNull(3) ? 0 : rows.getLong(3);
                    long size = rows.isNull(4) ? -1 : rows.getLong(4);
                    Found file = new Found(DocumentsContract.buildDocumentUriUsingTree(tree, id), name, mime, modified, size);
                    // Files at the top of an unrecognised picked folder are treated as documents, matched by name.
                    if (kind == Kind.VIDEO && index.videos) index.addVideo(file);
                    else if ((kind == Kind.DOCUMENT || (kind == null && depth == 0)) && index.documents) index.addDocument(file);
                }
            }
        }
        for (String[] folder : folders) {
            walk(resolver, tree, folder[0], depth + 1, folderKind(folder[1], kind), index);
        }
    }

    private enum Kind { DOCUMENT, VIDEO }

    /** "WhatsApp Documents" and "WhatsApp Video" (or the Business names) set the kind; "Private" keeps it. */
    private static Kind folderKind(String name, Kind parent) {
        if (name.startsWith(".") || name.equals("Sent")) return null;
        if (name.endsWith("Documents")) return Kind.DOCUMENT;
        if (name.endsWith(" Video")) return Kind.VIDEO;
        return name.equals("Private") ? parent : null;
    }

    /** Folders between the linked folder and WhatsApp's media folders; "Sent" holds your own files. */
    private static boolean followed(String name) {
        if (name.startsWith(".") || name.equals("Sent")) return false;
        return PATH.contains(name);
    }

    public record Found(Uri uri, String name, String mime, long modified, long size) {}

    static final class Index {
        private final Map<String, List<Found>> byName = new HashMap<>();
        private final List<Found> videoFiles = new ArrayList<>();
        private final boolean documents;
        private final boolean videos;
        private int files;

        private Index(boolean documents, boolean videos) {
            this.documents = documents;
            this.videos = videos;
        }

        private boolean wants(Kind kind) {
            return kind == Kind.DOCUMENT ? documents : videos;
        }

        private void addDocument(Found file) {
            byName.computeIfAbsent(matchKey(file.name()), key -> new ArrayList<>()).add(file);
            ++files;
        }

        private void addVideo(Found file) {
            videoFiles.add(file);
            ++files;
        }

        int size() { return files; }

        /**
         * Videos WhatsApp saved from shortly before the message onwards, oldest first, leaving out files
         * already attached to another message. With {@code nearOnly}, only those saved within minutes of
         * the notification, which is what an automatic download looks like.
         */
        List<Found> videosFor(long messageTime, boolean nearOnly, java.util.function.Predicate<String> claimed) {
            List<Found> result = new ArrayList<>();
            for (Found file : videoFiles) {
                if (claimed.test(file.name())) continue;
                if (file.modified() <= 0 || file.modified() < messageTime - VIDEO_BEFORE) continue;
                if (nearOnly && file.modified() > messageTime + VIDEO_AFTER) continue;
                result.add(file);
            }
            result.sort((a, b) -> Long.compare(a.modified(), b.modified()));
            return result;
        }

        /** The newest file with this exact name saved no earlier than shortly before the message. */
        Found find(String name, long messageTime) {
            List<Found> matches = byName.get(matchKey(name));
            if (matches == null) return null;
            Found best = null;
            for (Found file : matches) {
                if (file.modified() > 0 && file.modified() < messageTime - CLOCK_SLACK) continue;
                if (best == null || file.modified() > best.modified()) best = file;
            }
            return best;
        }
    }
}
