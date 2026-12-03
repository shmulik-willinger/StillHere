package com.stillhere.archive.capture;

import android.app.Notification;
import android.app.Person;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class NotificationParser {
    private static final Set<String> SOURCES = new java.util.HashSet<>(
        java.util.Arrays.asList("com.whatsapp", "com.whatsapp.w4b"));

    static boolean accepts(StatusBarNotification posted) {
        return SOURCES.contains(posted.getPackageName());
    }

    /**
     * Debug builds log why each notification was kept or skipped, so a missing message can be traced.
     * Only structure is logged: flags, counts, kinds of file. Never text, names, keys or URIs.
     */
    static void trace(Context context, String event) {
        if ((context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            android.util.Log.i("StillHere", "capture: " + event);
        }
    }

    private static String mediaKind(String mime) {
        if (mime == null) return "none";
        int slash = mime.indexOf('/');
        return slash > 0 ? mime.substring(0, slash) : "other";
    }

    static CaptureBatch parse(Context context, StatusBarNotification posted, long observedAt) {
        Notification notification = posted.getNotification();
        if ((notification.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT)) != 0) {
            trace(context, "skip summary/ongoing flags=" + notification.flags);
            return null;
        }
        Bundle extras = notification.extras;
        String profile = Integer.toString(posted.getUser().hashCode());
        String shortcut = notification.getShortcutId();
        long postedAt = eventTime(posted.getPostTime(), observedAt, observedAt);
        if (extras.containsKey(Notification.EXTRA_MESSAGES)) {
            Notification.Style style = Notification.Builder.recoverBuilder(context, notification).getStyle();
            if (style instanceof Notification.MessagingStyle messaging) {
                return structured(context, posted.getPackageName(), profile, shortcut, messaging, extras, postedAt, observedAt);
            }
            trace(context, "skip messages without MessagingStyle style="
                + (style == null ? "none" : style.getClass().getSimpleName()));
            return null;
        }
        if (!Notification.CATEGORY_MESSAGE.equals(notification.category)) {
            trace(context, "skip plain category=" + notification.category
                + " hasText=" + (extras.getCharSequence(Notification.EXTRA_TEXT) != null)
                + " hasPicture=" + extras.containsKey(Notification.EXTRA_PICTURE));
            return null;
        }
        String title = value(extras.getCharSequence(Notification.EXTRA_TITLE));
        String text = value(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (text.trim().isEmpty()) text = value(extras.getCharSequence(Notification.EXTRA_TEXT));
        if (title.trim().isEmpty() || text.trim().isEmpty()) {
            trace(context, "skip plain emptyTitle=" + title.trim().isEmpty() + " emptyText=" + text.trim().isEmpty());
            return null;
        }
        trace(context, "plain message");
        String key = conversationKey(shortcut, title, false);
        return new CaptureBatch(posted.getPackageName(), profile, key, title, false, observedAt,
            java.util.Collections.singletonList(new CaptureBatch.Entry(title, title, text, postedAt, postedAt, 0, null, null)));
    }

    private static CaptureBatch structured(Context context, String source, String profile, String shortcut,
            Notification.MessagingStyle style, Bundle extras, long postedAt, long observedAt) {
        boolean group = style.isGroupConversation();
        String title = value(style.getConversationTitle());
        if (title.trim().isEmpty() && !group) {
            for (Notification.MessagingStyle.Message message : style.getMessages()) {
                if (message.getSenderPerson() != null) {
                    title = value(message.getSenderPerson().getName());
                    if (!title.trim().isEmpty()) break;
                }
            }
        }
        if (title.trim().isEmpty()) title = value(extras.getCharSequence(Notification.EXTRA_TITLE));
        if (title.trim().isEmpty() && (shortcut == null || shortcut.trim().isEmpty())) {
            trace(context, "skip structured without title or shortcut");
            return null;
        }
        String key = conversationKey(shortcut, title, group);
        if (title.trim().isEmpty()) title = "Unknown conversation";

        List<CaptureBatch.Entry> entries = new ArrayList<>();
        Map<MessageKey, Integer> occurrences = new HashMap<>();
        for (Notification.MessagingStyle.Message message : style.getMessages()) {
            Person person = message.getSenderPerson();
            String text = value(message.getText());
            Uri attachment = message.getDataUri();
            String mediaType = message.getDataMimeType();
            trace(context, "message fromMe=" + (person == null) + " textChars=" + text.trim().length()
                + " uri=" + (attachment == null ? "none" : attachment.getScheme()) + " media=" + mediaKind(mediaType));
            if (person == null) continue;
            if (text.trim().isEmpty() && (attachment == null || mediaType == null)) continue;
            String sender = value(person.getName());
            String senderKey = person.getKey();
            if (senderKey == null || senderKey.trim().isEmpty()) senderKey = person.getUri();
            if (senderKey == null || senderKey.trim().isEmpty()) senderKey = sender;
            long time = eventTime(message.getTimestamp(), postedAt, observedAt);
            // A timestamp ahead of this phone's clock is still the message's identity. Using the clamped
            // time here would save the message again once the clock catches up and it is re-posted.
            long identity = message.getTimestamp() > 0 ? message.getTimestamp() : time;
            int occurrence = occurrences.merge(new MessageKey(senderKey, text, identity), 1, Integer::sum) - 1;
            entries.add(new CaptureBatch.Entry(sender, senderKey, text, time, identity, occurrence,
                attachment, mediaType));
        }
        trace(context, "structured group=" + group + " messages=" + style.getMessages().size()
            + " kept=" + entries.size());
        return entries.isEmpty() ? null : new CaptureBatch(source, profile, key, title, group, observedAt, entries);
    }

    private static long eventTime(long source, long fallback, long observedAt) {
        return source > 0 && source <= observedAt ? source : fallback;
    }

    private static String conversationKey(String shortcut, String title, boolean group) {
        if (shortcut != null && !shortcut.trim().isEmpty()) return "shortcut:" + shortcut;
        return (group ? "group:" : "direct:") + title.trim();
    }

    private static String value(CharSequence text) {
        return text == null ? "" : text.toString();
    }

    private record MessageKey(String sender, String text, long time) {}
}
