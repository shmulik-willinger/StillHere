package com.stillhere.archive.ui;

import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import com.stillhere.archive.R;
import com.stillhere.archive.data.ArchiveSettings;
import java.util.function.Consumer;

final class SettingsScreen {
    private final MainActivity host;
    private final Ui ui;
    private final ScrollView root;
    private final LinearLayout statusSection;
    private final TextView statusTitle;
    private final TextView statusCopy;
    private final TextView statusAction;
    private final LinearLayout backgroundSection;
    private final TextView backgroundCopy;
    private final TextView backgroundAction;
    private final TextView retentionCopy;
    private final TextView chats;
    private final TextView formats;
    private final TextView folders;
    private final TextView lastCapture;
    private final Switch pause;
    private final Switch lock;
    private boolean refreshing;

    SettingsScreen(MainActivity host, Ui ui) {
        this.host = host;
        this.ui = ui;
        root = new ScrollView(host);
        root.setFillViewport(true);
        root.setVerticalScrollBarEnabled(false);
        LinearLayout content = ui.column();
        // The app bar above names the app, and the selected tab names the page, so content starts here.
        ui.pad(content, 20, 4, 20, 24);
        root.addView(content);

        LinearLayout status = ui.column();
        status.setBackground(ui.shape(ui.brand, 22));
        ui.pad(status, 16, 16, 16, 16);
        LinearLayout statusHeader = ui.row();
        View shield = ui.icon("shield", ui.mint);
        shield.setBackground(ui.shape(0x36C3F0D7, 13));
        ui.pad(shield, 9, 9, 9, 9);
        statusHeader.addView(shield, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        ui.gap(statusHeader, 12);
        statusTitle = ui.text("", 19, android.graphics.Color.WHITE, true);
        statusHeader.addView(statusTitle, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        status.addView(statusHeader);
        ui.space(status, 10);
        statusCopy = ui.text("", 14, ui.mint, false);
        statusCopy.setLineSpacing(ui.dp(3), 1);
        status.addView(statusCopy);
        ui.space(status, 12);
        // The last save time and the action share one line at the foot of the card.
        LinearLayout statusFoot = ui.row();
        lastCapture = ui.text("", 12.5f, ui.mint, false);
        statusFoot.addView(lastCapture, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        ui.gap(statusFoot, 10);
        statusAction = ui.action("Open Android settings", false, host::openNotificationAccess);
        statusAction.setTextSize(14);
        statusAction.setTextColor(ui.brand);
        statusAction.setMinHeight(ui.dp(44));
        ui.pad(statusAction, 16, 8, 16, 8);
        ui.touch(statusAction, ui.mint, 14);
        statusFoot.addView(statusAction, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        status.addView(statusFoot);
        // The card and its spacing hide together while capture is working.
        statusSection = ui.column();
        statusSection.addView(status);
        ui.space(statusSection, 22);
        content.addView(statusSection);

        // Shown while Android may stop StillHere in the background, where messages would be missed.
        LinearLayout background = ui.column();
        background.setBackground(ui.shape(ui.warnFill, 22));
        ui.pad(background, 16, 16, 16, 16);
        LinearLayout backgroundHeader = ui.row();
        View battery = ui.icon("battery", ui.warn);
        backgroundHeader.addView(battery, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
        ui.gap(backgroundHeader, 12);
        TextView backgroundTitle = ui.text("Allow background activity", 16, ui.ink, true);
        backgroundTitle.setAccessibilityHeading(true);
        backgroundHeader.addView(backgroundTitle, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        background.addView(backgroundHeader);
        ui.space(background, 8);
        backgroundCopy = ui.text("", 14, ui.ink, false);
        backgroundCopy.setLineSpacing(ui.dp(3), 1);
        background.addView(backgroundCopy);
        ui.space(background, 12);
        backgroundAction = ui.action("", false, host::allowBackground);
        backgroundAction.setTextColor(ui.warnFill);
        ui.touch(backgroundAction, ui.warn, 14);
        backgroundAction.setMinHeight(ui.dp(44));
        ui.pad(backgroundAction, 16, 8, 16, 8);
        LinearLayout backgroundFoot = ui.row();
        backgroundFoot.setGravity(Gravity.END);
        backgroundFoot.addView(backgroundAction, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        background.addView(backgroundFoot);
        backgroundSection = ui.column();
        backgroundSection.addView(background);
        ui.space(backgroundSection, 22);
        content.addView(backgroundSection);

        content.addView(section("Archive"));
        ui.space(content, 8);
        LinearLayout archive = card();
        chats = row(archive, "chat", "Save messages from", "", host::chooseChats, false);
        rule(archive);
        formats = row(archive, "file", "Save formats", "", host::chooseFormats, false);
        rule(archive);
        folders = row(archive, "archive", "WhatsApp files", "", host::chooseMediaFolder, false);
        rule(archive);
        retentionCopy = row(archive, "clock", "Keep messages for", "", host::chooseRetention, false);
        rule(archive);
        pause = toggle(archive, "Pause capture", "Stop saving new notifications.", host::setPaused);
        content.addView(archive);
        ui.space(content, 22);

        content.addView(section("Privacy"));
        ui.space(content, 8);
        LinearLayout privacy = card();
        lock = toggle(privacy, "App lock", "Open the archive with your screen lock.", host::setAppLock);
        rule(privacy);
        row(privacy, "trash", "Delete all saved messages", "Clear the archive from this phone.", host::confirmDeleteAll, true);
        content.addView(privacy);
        ui.space(content, 22);

        content.addView(section("About"));
        ui.space(content, 8);
        LinearLayout about = card();
        about.addView(aboutHeader());
        rule(about);
        row(about, "chat", "Made by " + MainActivity.MAKER, "For feedback, message me on LinkedIn",
            host::openLinkedIn, false);
        rule(about);
        row(about, "file", "Terms of use", "Your responsibilities and the app’s limits", host::showTerms, false);
        content.addView(about);
        ui.space(content, 18);
        TextView note = ui.text("Saved messages and attachments are encrypted on this phone. Hidden previews and messages that don’t produce a notification may be missed. StillHere is not affiliated with WhatsApp or Meta.", 13, ui.muted, false);
        note.setLineSpacing(ui.dp(3), 1);
        content.addView(note);
        refresh();
    }

    View view() { return root; }

    void refresh() {
        boolean access = host.hasAccess();
        // Only show the card when Android access is missing or capture isn't working. Once access
        // is granted and capture runs, there's nothing to act on, and the Pause switch shows a pause.
        boolean needsAttention = !access || !host.connected() || host.captureError();
        statusSection.setVisibility(needsAttention ? View.VISIBLE : View.GONE);
        statusTitle.setText(access ? host.captureState() : "Enable notification access");
        statusCopy.setText(!access
            ? "Android grants access to all notifications. StillHere processes only WhatsApp and WhatsApp Business message notifications."
            : host.captureError() ? "A notification couldn’t be saved. Check that your phone has free space."
            : host.paused() ? "New notifications will be skipped while capture is paused."
            : host.connected() ? "Incoming message previews can be saved while StillHere is in the background."
            : "Android hasn’t connected the listener yet. Check that access is still allowed.");
        long latest = host.settings().lastCapture();
        lastCapture.setText(latest > 0 ? "Last saved " + DateUtils.getRelativeTimeSpanString(latest)
            : "No messages captured yet");
        statusAction.setText(access ? "Manage access" : "Open Android settings");
        // Re-checked on every resume, so the card goes away once the user allows it in Android settings.
        boolean restricted = host.backgroundRestricted();
        backgroundSection.setVisibility(host.backgroundLimited() ? View.VISIBLE : View.GONE);
        backgroundCopy.setText(restricted
            ? "Background use is restricted for StillHere, so new messages aren’t saved. On the next screen, open Battery and choose Unrestricted."
            : "Android may stop StillHere to save battery, and messages that arrive meanwhile won’t be saved.");
        backgroundAction.setText(restricted ? "Open app settings" : "Allow");
        ArchiveSettings.Retention retention = host.settings().retention();
        chats.setText(host.settings().chats().label);
        formats.setText(host.settings().mediaEnabled() ? "All available formats" : "Text only");
        boolean linked = !host.settings().mediaFolders().isEmpty();
        folders.setText(linked ? "Linked · documents and videos are copied from WhatsApp"
            : "Not linked · needed to save documents and videos");
        // Red until linked, so the missing step stands out in the list.
        LinearLayout folderLabels = (LinearLayout) folders.getParent();
        ((TextView) folderLabels.getChildAt(0)).setTextColor(linked ? ui.ink : ui.danger);
        folders.setTextColor(linked ? ui.muted : ui.danger);
        ui.tint(((LinearLayout) folderLabels.getParent()).getChildAt(0), linked ? ui.accent : ui.danger);
        retentionCopy.setText(retention.days == 0 ? retention.label : retention.label + " from the message time");
        refreshing = true;
        pause.setChecked(host.paused());
        lock.setChecked(host.settings().lockEnabled());
        refreshing = false;
    }

    /** The app's mark, name, version and terms. It is information only, so it has no chevron and no tap. */
    private View aboutHeader() {
        LinearLayout row = ui.row();
        ui.pad(row, 16, 12, 16, 12);
        row.setMinimumHeight(ui.dp(68));
        row.setGravity(Gravity.CENTER_VERTICAL);
        View mark = ui.icon("shield", ui.mint);
        mark.setBackground(ui.shape(ui.brand, 12));
        ui.pad(mark, 8, 8, 8, 8);
        row.addView(mark, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        ui.gap(row, 12);
        LinearLayout labels = ui.column();
        labels.addView(ui.text(host.getString(R.string.app_name), 15, ui.ink, true));
        ui.space(labels, 4);
        labels.addView(ui.text("Version " + host.versionName(), 13, ui.muted, false));
        ui.space(labels, 2);
        labels.addView(ui.text("Free to use · No license required", 13, ui.muted, false));
        row.addView(labels, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        row.setFocusable(true);
        return row;
    }

    private LinearLayout card() {
        LinearLayout view = ui.column();
        view.setBackground(ui.shape(ui.fill, 20));
        view.setClipToOutline(true);
        return view;
    }

    private TextView section(String title) {
        TextView label = ui.text(title, 14, ui.muted, true);
        label.setAccessibilityHeading(true);
        ui.pad(label, 4, 0, 4, 0);
        return label;
    }

    /** A divider between rows of a card, inset so it stops short of the card's edges. */
    private void rule(LinearLayout card) {
        View line = new View(host);
        line.setBackgroundColor(ui.border);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(Ui.MATCH, ui.dp(1));
        params.setMarginStart(ui.dp(16));
        params.setMarginEnd(ui.dp(16));
        card.addView(line, params);
    }

    private TextView row(LinearLayout card, String glyph, String title, String detail, Runnable click, boolean destructive) {
        LinearLayout row = ui.row();
        ui.pad(row, 16, 10, 12, 10);
        row.setMinimumHeight(ui.dp(62));
        ui.touch(row, android.graphics.Color.TRANSPARENT, 16);
        View icon = ui.icon(glyph, destructive ? ui.danger : ui.accent);
        row.addView(icon, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
        ui.gap(row, 12);
        LinearLayout labels = ui.column();
        labels.addView(ui.text(title, 15, destructive ? ui.danger : ui.ink, true));
        ui.space(labels, 4);
        TextView footer = ui.text(detail, 13, ui.muted, false);
        labels.addView(footer);
        row.addView(labels, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        ui.gap(row, 8);
        View chevron = ui.icon("chevron", ui.muted);
        if (host.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            chevron.setScaleX(-1f);
        }
        row.addView(chevron, new LinearLayout.LayoutParams(ui.dp(19), ui.dp(19)));
        row.setOnClickListener(v -> click.run());
        card.addView(row);
        return footer;
    }

    /** A rounded shape 28dp tall. A ring in the track's color makes a thumb look inset within the track. */
    private GradientDrawable pill(int fill, int ring, int ringDp, int widthDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setShape(GradientDrawable.RECTANGLE);
        shape.setCornerRadius(ui.dp(14));
        shape.setColor(fill);
        if (ringDp > 0) shape.setStroke(ui.dp(ringDp), ring);
        shape.setSize(ui.dp(widthDp), ui.dp(28));
        return shape;
    }

    private static StateListDrawable states(GradientDrawable checked, GradientDrawable unchecked) {
        StateListDrawable drawable = new StateListDrawable();
        drawable.addState(new int[]{android.R.attr.state_checked}, checked);
        drawable.addState(new int[]{}, unchecked);
        return drawable;
    }

    private Switch toggle(LinearLayout parent, String title, String description, Consumer<Boolean> action) {
        LinearLayout row = ui.row();
        ui.pad(row, 16, 10, 14, 10);
        row.setMinimumHeight(ui.dp(62));
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout copy = ui.column();
        copy.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        copy.addView(ui.text(title, 15, ui.ink, true));
        ui.space(copy, 4);
        copy.addView(ui.text(description, 13, ui.muted, false));
        row.addView(copy, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        ui.gap(row, 7);
        Switch toggle = new Switch(host);
        toggle.setContentDescription(title + ". " + description);
        toggle.setMinHeight(ui.dp(48));
        // Android's own switch draws its off track at low opacity, which reads as blurred. Solid shapes stay crisp.
        toggle.setTrackDrawable(states(pill(ui.accent, 0, 0, 52), pill(ui.track, 0, 0, 52)));
        toggle.setThumbDrawable(states(pill(ui.accentInk, ui.accent, 4, 28), pill(ui.muted, ui.track, 7, 28)));
        toggle.setSwitchMinWidth(ui.dp(52));
        // A change listener also covers dragging the thumb, which is not reported as a click.
        toggle.setOnCheckedChangeListener((view, checked) -> {
            if (!refreshing) action.accept(checked);
        });
        row.addView(toggle);
        row.setOnClickListener(v -> toggle.performClick());
        parent.addView(row);
        return toggle;
    }
}
