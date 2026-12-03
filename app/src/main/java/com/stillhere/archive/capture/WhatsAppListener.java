package com.stillhere.archive.capture;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import com.stillhere.archive.StillHereApp;
import com.stillhere.archive.data.Terms;

public final class WhatsAppListener extends NotificationListenerService {
    public static boolean hasAccess(Context context) {
        return context.getSystemService(NotificationManager.class)
            .isNotificationListenerAccessGranted(new ComponentName(context, WhatsAppListener.class));
    }

    @Override public void onListenerConnected() {
        app().listenerChanged(true);
    }

    @Override public void onListenerDisconnected() {
        app().listenerChanged(false);
    }

    @Override public void onDestroy() {
        app().listenerChanged(false);
        super.onDestroy();
    }

    @Override public void onNotificationPosted(StatusBarNotification posted) {
        if (!NotificationParser.accepts(posted)) return;
        StillHereApp app = app();
        // Notification access can be turned on from Android settings without opening StillHere,
        // so nothing is saved until the terms of use have been accepted in the app.
        if (!app.settings().termsAccepted(Terms.VERSION)) {
            NotificationParser.trace(this, "skip terms not accepted");
            return;
        }
        if (!app.connected() || app.settings().paused()) {
            NotificationParser.trace(this, "skip connected=" + app.connected() + " paused=" + app.settings().paused());
            return;
        }
        long observedAt = System.currentTimeMillis();
        app.capture(() -> {
            CaptureBatch batch = NotificationParser.parse(this, posted, observedAt);
            if (batch != null && !app.settings().chats().accepts(batch.group())) {
                NotificationParser.trace(this, "skip by Save messages from=" + app.settings().chats());
                return null;
            }
            return batch;
        });
    }

    private StillHereApp app() {
        return (StillHereApp) getApplication();
    }
}
