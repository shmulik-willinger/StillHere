package com.stillhere.archive.ui;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import com.stillhere.archive.R;
import com.stillhere.archive.data.Archive;
import com.stillhere.archive.data.ArchivedAttachment;
import com.stillhere.archive.data.WhatsAppFiles;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;

final class ArchiveScreen {
    private final MainActivity host;
    private final Ui ui;
    private final Archive.Message conversation;
    private final LinearLayout root;
    private final FrameLayout body;
    private final ListView list;
    private final Rows rows = new Rows();
    private final Media media;
    private TextView retention;
    private View empty;
    private boolean loaded;
    private boolean failed;

    ArchiveScreen(MainActivity host, Ui ui, Archive.Message conversation) {
        this.host = host;
        this.ui = ui;
        this.conversation = conversation;
        media = host.media();
        if (conversation != null) media.observe(this::refreshMedia);
        root = ui.column();
        root.setFocusableInTouchMode(true);
        if (conversation == null) buildInboxHeader();
        else buildConversationHeader();

        body = new FrameLayout(host);
        if (conversation != null) body.setBackgroundColor(ui.chat);
        root.addView(body, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        list = new ListView(host);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setSelector(android.R.color.transparent);
        list.setVerticalScrollBarEnabled(false);
        ui.pad(list, 0, 2, 0, 12);
        if (conversation == null) {
            retention = ui.text("", 12.5f, ui.muted, false);
            retention.setGravity(Gravity.CENTER);
            ui.pad(retention, 20, 12, 20, 8);
            list.addFooterView(retention, null, false);
            list.setFooterDividersEnabled(false);
        }
        body.addView(list, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        if (conversation != null) buildConversationFooter();
        list.setAdapter(rows);
        // The retention line under the chat list is a footer row, so positions past the data are ignored.
        list.setOnItemClickListener((adapter, view, position, id) -> {
            if (position >= rows.getCount()) return;
            Archive.Message selected = rows.getItem(position);
            if (conversation == null) host.openConversation(selected);
            else if (selected.attachment() != null && selected.attachment().kind().equals("video")) host.playVideo(selected);
            else if (selected.attachment() != null && Media.inline(selected.attachment())
                    && !media.failed(selected.attachment())) host.viewPhoto(selected);
            else if (selected.attachment() != null) host.attachmentMenu(selected);
            else if (documentName(selected) != null) host.findDocument(selected);
            else if (videoLabel(selected)) host.findVideo(selected);
        });
        list.setOnItemLongClickListener((adapter, view, position, id) -> {
            if (position >= rows.getCount()) return false;
            Archive.Message message = rows.getItem(position);
            if (conversation != null || !host.query().trim().isEmpty()) host.confirmDeleteMessage(message);
            else host.confirmDeleteConversation(message);
            return true;
        });
        refreshStatus();
        root.requestFocus();
    }

    View view() { return root; }

    /** Playback ticks and finished photo loads redraw only the rows on screen. */
    private void refreshMedia() {
        for (int i = 0; i < list.getChildCount(); ++i) {
            if (list.getChildAt(i) instanceof MessageRow row) row.refreshMedia();
        }
    }

    void refreshStatus() {
        if (retention != null) retention.setText(host.retentionNote());
        if (loaded && rows.data.isEmpty()) showEmpty();
    }

    void show(List<Archive.Message> data) {
        failed = false;
        int first = list.getFirstVisiblePosition();
        View firstRow = list.getChildAt(0);
        int offset = firstRow == null ? 0 : firstRow.getTop();
        boolean atBottom = list.getLastVisiblePosition() >= rows.getCount() - 1;
        boolean scrollToEnd = conversation != null && (!loaded || atBottom);
        loaded = true;
        rows.data = data;
        rows.notifyDataSetChanged();
        if (data.isEmpty()) {
            showEmpty();
        } else {
            clearEmpty();
            if (scrollToEnd) list.setSelection(data.size() - 1);
            else if (first > 0 || offset < 0) list.setSelectionFromTop(Math.min(first, data.size() - 1), offset);
        }
    }

    void error() {
        failed = true;
        loaded = true;
        rows.data = Collections.emptyList();
        rows.notifyDataSetChanged();
        showEmpty();
    }

    /** The app bar above already names the app and shows capture state, so Chats opens on search. */
    private void buildInboxHeader() {
        LinearLayout intro = ui.column();
        ui.pad(intro, 0, 2, 0, 0);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
        searchParams.setMarginStart(ui.dp(20));
        searchParams.setMarginEnd(ui.dp(20));
        intro.addView(searchBar(), searchParams);
        ui.space(intro, 8);
        root.addView(intro);
    }

    private View searchBar() {
        LinearLayout search = ui.row();
        search.setBackground(ui.shape(ui.fill, 24));
        search.setMinimumHeight(ui.dp(48));
        ui.pad(search, 16, 0, 3, 0);
        View searchIcon = ui.icon("search", ui.muted);
        search.addView(searchIcon, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
        ui.gap(search, 8);
        EditText field = new EditText(host);
        field.setSingleLine(true);
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setSaveEnabled(false);
        field.setBackgroundColor(Color.TRANSPARENT);
        ui.pad(field, 0, 8, 0, 8);
        field.setTextSize(15);
        field.setTextColor(ui.ink);
        field.setHintTextColor(ui.muted);
        field.setHint("Search chats and messages");
        field.setText(host.query());
        field.setSelectAllOnFocus(false);
        search.addView(field, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        View clear = ui.iconButton("close", "Clear search", () -> field.setText(""));
        search.addView(clear, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        clear.setVisibility(host.query().isEmpty() ? View.GONE : View.VISIBLE);
        searchIcon.setOnClickListener(v -> {
            field.requestFocus();
            host.getSystemService(android.view.inputmethod.InputMethodManager.class)
                .showSoftInput(field, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                clear.setVisibility(s.length() == 0 ? View.GONE : View.VISIBLE);
                host.search(s.toString());
            }
            @Override public void afterTextChanged(Editable value) {}
        });
        field.setOnEditorActionListener((v, id, event) -> {
            host.hideKeyboard();
            field.clearFocus();
            return true;
        });
        return search;
    }

    private void buildConversationHeader() {
        LinearLayout top = ui.row();
        ui.pad(top, 6, 8, 8, 8);
        View back = ui.iconButton("back", "Back to saved chats", host::backToChats);
        if (host.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL) {
            back.setScaleX(-1f);
        }
        top.addView(back, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        View avatar = conversation.imported() ? ui.fileAvatar()
            : ui.avatar(conversation.title(), conversation.conversation());
        top.addView(avatar, new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        ui.gap(top, 10);
        LinearLayout labels = ui.column();
        TextView title = ui.heading(conversation.title(), 17);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(title);
        ui.space(labels, 3);
        String source = conversation.imported() ? "Shared to StillHere"
            : conversation.business() ? "WhatsApp Business archive" : "WhatsApp archive";
        if (conversation.group()) source += " · Group";
        labels.addView(ui.text(source, 12, ui.muted, false));
        top.addView(labels, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        View[] anchor = new View[1];
        anchor[0] = ui.iconButton("more", "Conversation options", () -> {
            PopupMenu menu = new PopupMenu(host, anchor[0]);
            menu.getMenu().add("Delete saved conversation");
            menu.setOnMenuItemClickListener(item -> {
                host.confirmDeleteConversation(conversation);
                return true;
            });
            host.showMenu(menu);
        });
        top.addView(anchor[0], new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        root.addView(top);
        ui.divider(root);

        LinearLayout strip = ui.row();
        strip.setBackgroundColor(ui.fill);
        ui.pad(strip, 20, 9, 20, 9);
        strip.addView(ui.icon("clock", ui.muted), new LinearLayout.LayoutParams(ui.dp(16), ui.dp(16)));
        ui.gap(strip, 8);
        retention = ui.text("", 12.5f, ui.muted, false);
        strip.addView(retention, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        root.addView(strip);
    }

    private void buildConversationFooter() {
        ui.divider(root);
        LinearLayout foot = ui.row();
        foot.setBackgroundColor(ui.bg);
        ui.pad(foot, 20, 12, 20, 12);
        foot.addView(ui.icon("lock", ui.muted), new LinearLayout.LayoutParams(ui.dp(18), ui.dp(18)));
        ui.gap(foot, 10);
        TextView note = ui.text("Saved copies are encrypted on this phone. Long-press a message to delete its copy.",
            12.5f, ui.muted, false);
        note.setLineSpacing(ui.dp(2), 1f);
        foot.addView(note, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        root.addView(foot);
    }

    private void clearEmpty() {
        if (empty != null) body.removeView(empty);
        empty = null;
        list.setVisibility(View.VISIBLE);
    }

    private void showEmpty() {
        clearEmpty();
        list.setVisibility(View.GONE);
        String heading;
        String description;
        String action = null;
        Runnable click = null;
        if (failed) {
            heading = "Couldn’t open the archive";
            description = "Try loading your saved messages again.";
            action = "Try again";
            click = host::refreshArchive;
        } else if (conversation != null) {
            heading = "No saved messages";
            description = "Messages from this chat will appear here when captured.";
        } else if (!host.query().trim().isEmpty()) {
            heading = "No messages found";
            description = "Try a different name or a few words from the message.";
        } else if (!host.hasAccess()) {
            heading = "Start your archive";
            description = "Allow notification access to save incoming WhatsApp text on this phone.";
            action = "Set up notification access";
            click = host::openSettings;
        } else {
            heading = "Nothing saved yet";
            description = "When a WhatsApp text notification arrives, the saved message will appear here.";
            if (host.paused()) {
                description = "Capture is paused. Resume it in Settings when you’re ready.";
                action = "Open settings";
                click = host::openSettings;
            }
        }
        ScrollView scroller = new ScrollView(host);
        scroller.setFillViewport(true);
        LinearLayout container = ui.column();
        container.setGravity(Gravity.CENTER);
        ui.pad(container, 26, 18, 26, 22);
        scroller.addView(container, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));

        LinearLayout card = ui.column();
        card.setGravity(Gravity.CENTER);
        card.setBackground(ui.shape(ui.fill, 24));
        ui.pad(card, 20, 23, 20, 21);
        int contentWidth = host.getResources().getDisplayMetrics().widthPixels - ui.dp(52);
        container.addView(card, new LinearLayout.LayoutParams(Math.max(1, Math.min(ui.dp(400), contentWidth)), Ui.WRAP));
        View symbol = ui.icon(conversation == null && !host.query().trim().isEmpty() ? "search" : "chat", ui.accent);
        symbol.setBackground(ui.shape(ui.tint, 20));
        ui.pad(symbol, 13, 13, 13, 13);
        card.addView(symbol, new LinearLayout.LayoutParams(ui.dp(58), ui.dp(58)));
        ui.space(card, 16);
        TextView title = ui.heading(heading, 21);
        title.setGravity(Gravity.CENTER);
        card.addView(title);
        ui.space(card, 8);
        TextView copy = ui.text(description, 14, ui.muted, false);
        copy.setGravity(Gravity.CENTER);
        copy.setLineSpacing(ui.dp(3), 1f);
        card.addView(copy);
        if (action != null) {
            ui.space(card, 18);
            card.addView(ui.action(action, true, click));
        }
        empty = scroller;
        body.addView(empty, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
    }

    private final class Rows extends BaseAdapter {
        private List<Archive.Message> data = Collections.emptyList();

        @Override public int getCount() { return data.size(); }
        @Override public Archive.Message getItem(int position) { return data.get(position); }
        @Override public long getItemId(int position) { return getItem(position).id(); }
        @Override public boolean hasStableIds() { return true; }

        @Override public View getView(int position, View recycled, ViewGroup parent) {
            if (conversation == null) {
                ChatRow row = recycled instanceof ChatRow value ? value : new ChatRow();
                row.bind(getItem(position));
                return row;
            }
            MessageRow row = recycled instanceof MessageRow value ? value : new MessageRow();
            Archive.Message msg = getItem(position);
            boolean newDate = position == 0 || !dateAt(msg.time()).equals(dateAt(getItem(position - 1).time()));
            row.bind(msg, newDate);
            return row;
        }

        private java.time.LocalDate dateAt(long timestamp) {
            return Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate();
        }
    }

    private final class ChatRow extends LinearLayout {
        final FrameLayout avatar;
        final TextView title;
        final TextView time;
        final TextView tag;
        final FrameLayout kind;
        final TextView preview;

        ChatRow() {
            super(host);
            // Chats follow the phone's direction, so on a Hebrew phone the avatar sits on the right.
            setLayoutDirection(Ui.phoneDirection());
            setOrientation(HORIZONTAL);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(ui.dp(72));
            ui.pad(this, 20, 8, 20, 8);
            setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(ui.dark ? 0x38A6E6CC : 0x2007594D), null,
                ui.shape(Color.WHITE, 16)));
            avatar = new FrameLayout(host);
            addView(avatar, new LayoutParams(ui.dp(48), ui.dp(48)));
            ui.gap(this, 13);

            LinearLayout content = ui.column();
            LinearLayout line = ui.row();
            title = ui.text("", 16, ui.ink, true);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);
            line.addView(title, new LayoutParams(0, Ui.WRAP, 1));
            ui.gap(line, 8);
            time = ui.text("", 12, ui.muted, false);
            line.addView(time);
            content.addView(line);
            ui.space(content, 4);

            // The second line can lead with a Business tag and an icon for the kind of file saved.
            LinearLayout detail = ui.row();
            tag = ui.text("Business", 11, ui.accent, true);
            tag.setBackground(ui.shape(ui.tint, 6));
            ui.pad(tag, 6, 1, 6, 2);
            LayoutParams tagParams = new LayoutParams(Ui.WRAP, Ui.WRAP);
            tagParams.setMarginEnd(ui.dp(6));
            detail.addView(tag, tagParams);
            kind = new FrameLayout(host);
            LayoutParams kindParams = new LayoutParams(ui.dp(16), ui.dp(16));
            kindParams.setMarginEnd(ui.dp(6));
            detail.addView(kind, kindParams);
            preview = ui.text("", 14, ui.muted, false);
            preview.setMaxLines(1);
            preview.setEllipsize(TextUtils.TruncateAt.END);
            detail.addView(preview, new LayoutParams(0, Ui.WRAP, 1));
            content.addView(detail);
            addView(content, new LayoutParams(0, Ui.WRAP, 1));
        }

        void bind(Archive.Message msg) {
            avatar.removeAllViews();
            avatar.addView(msg.imported() ? ui.fileAvatar() : ui.avatar(msg.title(), msg.conversation()),
                new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            title.setText(msg.title());
            time.setText(DateUtils.formatDateTime(host, msg.time(), DateUtils.isToday(msg.time())
                ? DateUtils.FORMAT_SHOW_TIME : DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_ABBREV_MONTH));
            tag.setVisibility(msg.business() ? View.VISIBLE : View.GONE);
            ArchivedAttachment file = msg.attachment();
            boolean showKind = file != null && !msg.imported();
            kind.removeAllViews();
            kind.setVisibility(showKind ? View.VISIBLE : View.GONE);
            if (showKind) {
                kind.addView(ui.icon(file.kind(), ui.muted),
                    new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            }
            String summary = summary(msg);
            preview.setText(msg.group() && !msg.sender().isEmpty() ? msg.sender() + ": " + summary : summary);
        }

        /** The message text, or a short description of the saved file when there is no text. */
        private String summary(Archive.Message msg) {
            ArchivedAttachment file = msg.attachment();
            if (file == null || !msg.text().trim().isEmpty()) return msg.text();
            if (msg.imported()) {
                return file.name() + " · " + android.text.format.Formatter.formatShortFileSize(host, file.bytes());
            }
            return switch (file.kind()) {
                case "photo" -> "Photo";
                case "audio" -> "Audio";
                case "video" -> "Video";
                default -> file.name();
            };
        }
    }

    private final class MessageRow extends LinearLayout {
        final TextView day;
        final TextView sender;
        final TextView message;
        final TextView time;
        final FrameLayout visual;
        final ImageView photo;
        final View playBadge;
        final LinearLayout attachmentRow;
        final TextView filename;
        final TextView filesize;
        final FrameLayout mediaIcon;
        final LinearLayout audioRow;
        final FrameLayout playButton;
        final SeekBar progress;
        final TextView audioTime;
        final int photoWidth;
        final int photoSide;
        private Archive.Message bound;
        private String playIcon;
        private boolean dragging;

        MessageRow() {
            super(host);
            // Bubbles start on the phone's reading side, like WhatsApp; the time sits at the bubble's end.
            setLayoutDirection(Ui.phoneDirection());
            setOrientation(VERTICAL);
            // The play button and seek bar take touches without taking focus, so tapping the rest of the
            // bubble still reaches the list's item click.
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            ui.pad(this, 16, 4, 16, 3);
            day = ui.text("", 12, ui.ink, true);
            ui.pad(day, 12, 6, 12, 6);
            day.setBackground(ui.shape(ui.tint, 15));
            day.setAccessibilityHeading(true);
            LayoutParams dayParams = new LayoutParams(Ui.WRAP, Ui.WRAP);
            dayParams.gravity = Gravity.CENTER_HORIZONTAL;
            dayParams.topMargin = ui.dp(12);
            dayParams.bottomMargin = ui.dp(9);
            addView(day, dayParams);

            LinearLayout bubble = ui.column();
            bubble.setBackground(ui.outlined(ui.surface, 18, ui.border));
            bubble.setMinimumWidth(ui.dp(65));
            ui.pad(bubble, 13, 10, 13, 8);
            int max = Math.min(ui.dp(548), Math.round(host.getResources().getDisplayMetrics().widthPixels * .83f));
            sender = ui.text("", 13, ui.accent, true);
            sender.setMaxWidth(max - ui.dp(26));
            bubble.addView(sender, new LayoutParams(Ui.WRAP, Ui.WRAP));

            // A saved photo sits in the bubble above its caption, the way WhatsApp shows it.
            photoWidth = Math.min(ui.dp(280), max - ui.dp(26));
            photoSide = photoWidth * 2;
            visual = new FrameLayout(host);
            visual.setBackground(ui.shape(ui.fill, 12));
            visual.setClipToOutline(true);
            photo = new ImageView(host);
            photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            visual.addView(photo, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            // A video shows its first frame with a play button over it.
            FrameLayout badge = new FrameLayout(host);
            badge.setBackground(ui.shape(0x99000000, 28));
            badge.addView(ui.icon("play", Color.WHITE), new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
            playBadge = badge;
            visual.addView(badge, new FrameLayout.LayoutParams(ui.dp(56), ui.dp(56), Gravity.CENTER));
            LayoutParams photoParams = new LayoutParams(photoWidth, photoWidth * 3 / 4);
            photoParams.topMargin = ui.dp(3);
            photoParams.bottomMargin = ui.dp(4);
            bubble.addView(visual, photoParams);

            message = ui.text("", 16, ui.ink, false);
            message.setTextIsSelectable(false);
            message.setMaxWidth(max - ui.dp(26));
            message.setLineSpacing(ui.dp(3), 1f);
            bubble.addView(message, new LayoutParams(Ui.WRAP, Ui.WRAP));

            // Audio plays in place: a play button, a seek bar and the length.
            audioRow = ui.row();
            audioRow.setGravity(Gravity.CENTER_VERTICAL);
            playButton = new FrameLayout(host);
            playButton.setBackground(ui.shape(ui.accent, 20));
            playButton.setOnClickListener(v -> {
                if (bound != null && bound.attachment() != null) media.toggle(bound.attachment());
            });
            audioRow.addView(playButton, new LayoutParams(ui.dp(40), ui.dp(40)));
            ui.gap(audioRow, 4);
            LinearLayout track = ui.column();
            progress = new SeekBar(host);
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.accent));
            progress.setThumbTintList(android.content.res.ColorStateList.valueOf(ui.accent));
            progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar bar, int value, boolean fromUser) {
                    if (fromUser && bound != null && bound.attachment() != null) {
                        audioTime.setText(clock(value) + " / " + clock(bar.getMax()));
                    }
                }
                @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
                @Override public void onStopTrackingTouch(SeekBar bar) {
                    dragging = false;
                    if (bound != null && bound.attachment() != null) media.seek(bound.attachment(), bar.getProgress());
                }
            });
            track.addView(progress, new LayoutParams(Ui.MATCH, Ui.WRAP));
            audioTime = ui.text("", 12, ui.muted, false);
            ui.pad(audioTime, 16, 0, 0, 0);
            track.addView(audioTime, new LayoutParams(Ui.WRAP, Ui.WRAP));
            audioRow.addView(track, new LayoutParams(0, Ui.WRAP, 1));
            LayoutParams audioParams = new LayoutParams(Math.min(ui.dp(260), max - ui.dp(26)), Ui.WRAP);
            audioParams.topMargin = ui.dp(4);
            bubble.addView(audioRow, audioParams);

            attachmentRow = ui.row();
            ui.pad(attachmentRow, 8, 8, 12, 8);
            attachmentRow.setBackground(ui.shape(ui.tint, 12));
            mediaIcon = new FrameLayout(host);
            mediaIcon.setBackground(ui.shape(ui.accent, 18));
            attachmentRow.addView(mediaIcon, new LayoutParams(ui.dp(36), ui.dp(36)));
            ui.gap(attachmentRow, 10);
            LinearLayout attachmentInfo = ui.column();
            filename = ui.text("", 14, ui.ink, true);
            filename.setMaxLines(2);
            filename.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            filename.setMaxWidth(Math.max(ui.dp(86), max - ui.dp(110)));
            attachmentInfo.addView(filename, new LayoutParams(Ui.WRAP, Ui.WRAP));
            ui.space(attachmentInfo, 4);
            filesize = ui.text("", 12, ui.muted, false);
            attachmentInfo.addView(filesize, new LayoutParams(Ui.WRAP, Ui.WRAP));
            attachmentRow.addView(attachmentInfo, new LayoutParams(Ui.WRAP, Ui.WRAP));
            LayoutParams attachmentParams = new LayoutParams(Ui.WRAP, Ui.WRAP);
            attachmentParams.topMargin = ui.dp(5);
            bubble.addView(attachmentRow, attachmentParams);
            time = ui.text("", 11, ui.muted, false);
            time.setGravity(Gravity.END);
            ui.space(bubble, 5);
            LayoutParams timeParams = new LayoutParams(Ui.WRAP, Ui.WRAP);
            timeParams.gravity = Gravity.END;
            bubble.addView(time, timeParams);
            addView(bubble, new LayoutParams(Ui.WRAP, Ui.WRAP));
        }

        void bind(Archive.Message msg, boolean newDate) {
            bound = msg;
            day.setVisibility(newDate ? View.VISIBLE : View.GONE);
            if (newDate) day.setText(DateUtils.isToday(msg.time()) ? "Today"
                : DateUtils.formatDateTime(host, msg.time(), DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_YEAR));
            sender.setVisibility(msg.group() && !msg.sender().isEmpty() ? View.VISIBLE : View.GONE);
            sender.setText(msg.sender());
            sender.setTextColor(ui.senderColor(msg.sender()));
            // A document label ("📄 name.pdf (2 pages)") is shown as the file card below instead, and a video
            // label keeps only its caption.
            String text = videoLabel(msg) ? WhatsAppFiles.videoCaption(msg.text()) : msg.text();
            message.setText(text);
            boolean label = documentName(msg) != null;
            message.setVisibility(text.trim().isEmpty() || label ? View.GONE : View.VISIBLE);
            bindMedia();
            time.setText(DateUtils.formatDateTime(host, msg.time(), DateUtils.FORMAT_SHOW_TIME));
        }

        /** Called on playback ticks and when a photo finishes or fails to load. */
        void refreshMedia() {
            if (bound == null || bound.attachment() == null) return;
            ArchivedAttachment file = bound.attachment();
            if (visual.getVisibility() == View.VISIBLE && media.failed(file)) bindMedia();
            else if (audioRow.getVisibility() == View.VISIBLE) updateAudio(file);
        }

        private void bindMedia() {
            ArchivedAttachment file = bound.attachment();
            boolean showPhoto = file != null && Media.inline(file) && !media.failed(file);
            boolean showAudio = file != null && !showPhoto && file.kind().equals("audio") && file.bytes() > 0;
            visual.setVisibility(showPhoto ? View.VISIBLE : View.GONE);
            boolean video = file != null && file.kind().equals("video");
            playBadge.setVisibility(showPhoto && video ? View.VISIBLE : View.GONE);
            photo.setContentDescription(video ? "Video" : "Photo");
            audioRow.setVisibility(showAudio ? View.VISIBLE : View.GONE);
            String document = file == null ? documentName(bound) : null;
            boolean missingVideo = file == null && videoLabel(bound);
            attachmentRow.setVisibility(document == null && !missingVideo && (file == null || showPhoto || showAudio)
                ? View.GONE : View.VISIBLE);
            if (missingVideo) {
                filename.setText("Video");
                filesize.setText("Tap to get the video from WhatsApp");
                mediaIcon.removeAllViews();
                mediaIcon.addView(ui.icon("video", ui.accentInk),
                    new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER));
            }
            if (document != null) {
                // WhatsApp's notification named the file but didn't include it; a tap fetches it from WhatsApp's folder.
                filename.setText(document);
                filesize.setText("Tap to get the file from WhatsApp");
                mediaIcon.removeAllViews();
                mediaIcon.addView(ui.icon("file", ui.accentInk),
                    new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER));
            }
            if (showPhoto) bindPhoto(file);
            else {
                photo.setTag(null);
                photo.setImageDrawable(null);
            }
            if (showAudio) {
                playIcon = null;
                updateAudio(file);
            }
            if (file != null && !showPhoto && !showAudio) {
                filename.setText(file.name());
                filesize.setText(host.getString(R.string.attachment_open,
                    android.text.format.Formatter.formatShortFileSize(host, file.bytes())));
                mediaIcon.removeAllViews();
                mediaIcon.addView(ui.icon(file.kind(), ui.accentInk),
                    new FrameLayout.LayoutParams(ui.dp(20), ui.dp(20), Gravity.CENTER));
            }
        }

        private void bindPhoto(ArchivedAttachment file) {
            String id = file.id();
            photo.setTag(id);
            sizePhoto(file);
            Bitmap known = media.cached(file, photoSide);
            photo.setImageBitmap(known);
            if (known == null) {
                media.load(file, photoSide, bitmap -> {
                    if (!id.equals(photo.getTag())) return;
                    photo.setImageBitmap(bitmap);
                    sizePhoto(file);
                });
            }
        }

        /** Keeps the photo's shape, within WhatsApp-like limits so tall shots don't fill the screen. */
        private void sizePhoto(ArchivedAttachment file) {
            float ratio = media.ratio(file);
            int height = ratio <= 0 ? photoWidth * 3 / 4
                : Math.max(photoWidth * 9 / 16, Math.min(photoWidth * 4 / 3, Math.round(photoWidth / ratio)));
            ViewGroup.LayoutParams params = visual.getLayoutParams();
            if (params.height != height) {
                params.height = height;
                visual.setLayoutParams(params);
            }
        }

        private void updateAudio(ArchivedAttachment file) {
            boolean active = media.active(file);
            boolean playing = media.isPlaying(file);
            String icon = playing ? "pause" : "play";
            if (!icon.equals(playIcon)) {
                playIcon = icon;
                playButton.removeAllViews();
                playButton.addView(ui.icon(icon, ui.accentInk),
                    new FrameLayout.LayoutParams(ui.dp(18), ui.dp(18), Gravity.CENTER));
                playButton.setContentDescription(playing ? "Pause audio" : "Play audio");
            }
            playButton.setAlpha(media.preparing(file) ? .6f : 1f);
            int length = media.duration(file);
            progress.setEnabled(active && length > 0);
            if (!dragging) {
                progress.setMax(Math.max(1, length));
                progress.setProgress(active ? media.position(file) : 0);
            }
            if (dragging) return;
            if (length <= 0) audioTime.setText(media.preparing(file) ? "Loading…" : "Audio");
            else if (active) audioTime.setText(clock(media.position(file)) + " / " + clock(length));
            else audioTime.setText(clock(length));
        }
    }

    /** The file a WhatsApp "📄 name.pdf" notification refers to, for messages captured from WhatsApp. */
    private static String documentName(Archive.Message msg) {
        return msg.imported() ? null : WhatsAppFiles.documentName(msg.text());
    }

    /** A WhatsApp "🎥 Video" notification, whose file StillHere has to fetch from WhatsApp's folder. */
    private static boolean videoLabel(Archive.Message msg) {
        return !msg.imported() && WhatsAppFiles.isVideoLabel(msg.text());
    }

    private static String clock(int millis) {
        int seconds = Math.max(0, millis) / 1000;
        return seconds / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60);
    }
}
