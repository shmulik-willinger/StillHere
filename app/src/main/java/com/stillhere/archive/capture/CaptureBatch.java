package com.stillhere.archive.capture;

import android.net.Uri;
import java.util.List;

public record CaptureBatch(String source, String profile, String conversationKey, String title,
                           boolean group, long observedAt, List<Entry> entries) {
    /**
     * eventTime is used for ordering and retention and never lies in the future. identityTime is the
     * timestamp the notification reported, so the same message is recognised each time it is re-posted.
     */
    public record Entry(String sender, String senderKey, String text, long eventTime, long identityTime,
                        int occurrence, Uri attachment, String mediaType) {}
}
