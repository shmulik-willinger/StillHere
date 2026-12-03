package com.stillhere.archive.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.KeyguardManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.stillhere.archive.StillHereApp;
import com.stillhere.archive.capture.WhatsAppListener;
import com.stillhere.archive.data.Archive;
import com.stillhere.archive.data.ArchiveSettings;
import com.stillhere.archive.data.ArchivedAttachment;
import com.stillhere.archive.data.Terms;
import com.stillhere.archive.data.WhatsAppFiles;
import java.io.IOException;
import java.io.OutputStream;

public final class MainActivity extends Activity {
    static final String OPEN_SETTINGS = "com.stillhere.archive.OPEN_SETTINGS";
    /** Shown in Settings → About. Tapping the maker's row opens this LinkedIn profile for feedback. */
    static final String MAKER = "Shmulik Willinger";
    static final String LINKEDIN = "https://www.linkedin.com/in/shmulikwillinger";
    private static final int CONFIRM_DEVICE = 29;
    private static final int EXPORT_ATTACHMENT = 30;
    private static final int LINK_FOLDER = 31;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable onArchiveChange = this::changed;
    private final Runnable onSearch = this::refreshArchive;
    private StillHereApp app;
    private Ui ui;
    private LinearLayout root;
    private ArchiveScreen archiveScreen;
    private SettingsScreen settingsScreen;
    private AppBar appBar;
    private Archive.Message conversation;
    private String query = "";
    private boolean showSettings;
    private boolean unlocked;
    private boolean authenticating;
    private boolean visible;
    private int requestNumber;
    private CancellationSignal prompt;
    private String pendingExport;
    /** Bumped when a "Looking…" dialog is cancelled or replaced, so a late result is dropped. */
    private int lookup;
    /** The document message to fetch once the user has linked WhatsApp's folder, or -1. */
    private long pendingDocument = -1;
    private Dialog dialog;
    private Media media;
    private PopupMenu popup;

    /** What survives a rotation or resize. It is kept in memory only, so a restarted process starts locked. */
    private record Retained(boolean unlocked, Archive.Message conversation, String query) {}

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(StillHereApp.english(base));
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        app = (StillHereApp) getApplication();
        ui = new Ui(this);
        media = new Media(app.archive());
        media.onPlaybackError(() -> Toast.makeText(this,
            "This audio can’t be played. You can save a copy instead.", Toast.LENGTH_LONG).show());
        showSettings = state != null ? state.getBoolean("settings")
            : getIntent().getBooleanExtra(OPEN_SETTINGS, false);
        pendingExport = state == null ? null : state.getString("export_id");
        pendingDocument = state == null ? -1 : state.getLong("document_id", -1);
        unlocked = !settings().lockEnabled();
        if (getLastNonConfigurationInstance() instanceof Retained kept) {
            unlocked |= kept.unlocked();
            conversation = kept.conversation();
            query = kept.query();
        }

        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | (ui.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR));
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarContrastEnforced(false);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }

        root = ui.column();
        root.setBackgroundColor(ui.bg);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return WindowInsets.CONSUMED;
            }
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        updateSecureFlag();
        render();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        showSettings = intent.getBooleanExtra(OPEN_SETTINGS, false);
        conversation = null;
        query = "";
        render();
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return new Retained(unlocked, conversation, query);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("settings", showSettings);
        state.putString("export_id", pendingExport);
        state.putLong("document_id", pendingDocument);
        super.onSaveInstanceState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        app.observe(onArchiveChange);
        app.runOnDisk(app.archive()::prune, changed -> {
            if (changed) app.notifyChanged();
        }, this::storageError);
        changed();
    }

    @Override protected void onResume() {
        super.onResume();
        if (appBar != null) appBar.refresh();
        if (settingsScreen != null) settingsScreen.refresh();
        if (archiveScreen != null) archiveScreen.refreshStatus();
    }

    @Override protected void onStop() {
        super.onStop();
        visible = false;
        media.pause();
        app.removeObserver(onArchiveChange);
        handler.removeCallbacks(onSearch);
        // A rotation or resize recreates the activity while the user is still looking at it, so it
        // keeps its place. Leaving the app locks it and closes anything that could still act on the archive.
        if (settings().lockEnabled() && !authenticating && !isChangingConfigurations()) {
            dismissOverlays();
            media.clear();
            unlocked = false;
            query = "";
            conversation = null;
            showSettings = false;
            render();
        }
    }

    @Override protected void onDestroy() {
        dismissOverlays();
        media.release();
        if (prompt != null) prompt.cancel();
        super.onDestroy();
    }

    @SuppressLint("GestureBackNavigation") // Android 13+ uses the dispatcher registered above.
    @Override public void onBackPressed() {
        if (Build.VERSION.SDK_INT < 33) goBack();
        else super.onBackPressed();
    }

    private void goBack() {
        if (unlocked && (conversation != null || showSettings)) {
            backToChats();
        } else if (unlocked && !query.isEmpty()) {
            query = "";
            hideKeyboard();
            render();
        } else finish();
    }

    ArchiveSettings settings() { return app.settings(); }
    Media media() { return media; }
    boolean hasAccess() { return WhatsAppListener.hasAccess(this); }
    boolean paused() { return settings().paused(); }
    boolean connected() { return app.connected(); }
    boolean captureError() { return app.captureError(); }
    String query() { return query; }

    /** One line that says how long saved messages stay, shown under the chat list and in each chat. */
    String retentionNote() {
        ArchiveSettings.Retention retention = settings().retention();
        return retention.days == 0 ? "Messages are kept until you delete them"
            : "Each message is kept " + retention.label + " from its time";
    }

    String captureState() {
        if (!hasAccess()) return "Setup needed";
        if (paused()) return "Capture paused";
        if (!connected()) return "Waiting to connect";
        if (captureError()) return "Capture issue";
        return "Capture active";
    }

    void openSettings() {
        hideKeyboard();
        conversation = null;
        showSettings = true;
        render();
    }

    void backToChats() {
        conversation = null;
        showSettings = false;
        render();
    }

    void openConversation(Archive.Message selected) {
        hideKeyboard();
        conversation = selected;
        render();
    }

    void search(String value) {
        query = value;
        requestNumber++;
        handler.removeCallbacks(onSearch);
        handler.postDelayed(onSearch, 180);
    }

    private void show(AlertDialog.Builder builder) {
        showDialog(builder.create());
    }

    private void showDialog(Dialog shown) {
        // A slow lookup can finish after the user has left this screen; Android crashes the app
        // (BadTokenException) if a dialog is shown on an activity that is gone.
        if (isFinishing() || isDestroyed()) return;
        dismissOverlays();
        shown.setOnDismissListener(closed -> {
            if (dialog == closed) dialog = null;
        });
        dialog = shown;
        shown.show();
    }

    void showMenu(PopupMenu menu) {
        dismissOverlays();
        menu.setOnDismissListener(closed -> {
            if (popup == closed) popup = null;
        });
        popup = menu;
        menu.show();
    }

    private void dismissOverlays() {
        if (dialog != null) dialog.dismiss();
        dialog = null;
        if (popup != null) popup.dismiss();
        popup = null;
    }

    void hideKeyboard() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    private void changed() {
        if (appBar != null) appBar.refresh();
        if (settingsScreen != null) settingsScreen.refresh();
        if (archiveScreen != null) {
            archiveScreen.refreshStatus();
            refreshArchive();
        }
    }

    void refreshArchive() {
        ArchiveScreen screen = archiveScreen;
        if (screen == null || !unlocked) return;
        int request = ++requestNumber;
        String search = query.trim();
        String id = conversation == null ? null : conversation.conversation();
        app.runOnDisk(() -> {
            if (id != null) return app.archive().conversation(id);
            return search.isEmpty() ? app.archive().conversations() : app.archive().search(search);
        }, data -> {
            if (visible && request == requestNumber && screen == archiveScreen) screen.show(data);
        }, () -> {
            if (visible && request == requestNumber && screen == archiveScreen) screen.error();
        });
    }

    String versionName() {
        try {
            String name = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            return name == null ? "" : name;
        } catch (android.content.pm.PackageManager.NameNotFoundException error) {
            return "";
        }
    }

    /**
     * Opens a new email to the feedback address with the app and phone details filled in. Only the
     * version and device details are added. No messages or other archive content are attached.
     */
    /** Opens the maker's LinkedIn profile, in the LinkedIn app when it is installed, else in a browser. */
    void openLinkedIn() {
        Uri profile = Uri.parse(LINKEDIN);
        Intent app = new Intent(Intent.ACTION_VIEW, profile).setPackage("com.linkedin.android");
        try {
            startActivity(app);
            return;
        } catch (ActivityNotFoundException notInstalled) {
            // Fall through to any browser.
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, profile).addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException error) {
            getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("LinkedIn profile", LINKEDIN));
            Toast.makeText(this, "No browser found. The LinkedIn link was copied.", Toast.LENGTH_LONG).show();
        }
    }

    void openNotificationAccess() {
        try {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "Find Notification access in Android Settings.", Toast.LENGTH_LONG).show();
        }
    }

    /** True while background use is restricted for StillHere, which stops capture entirely. */
    boolean backgroundRestricted() {
        ActivityManager activity = getSystemService(ActivityManager.class);
        return activity != null && activity.isBackgroundRestricted();
    }

    /**
     * True when Android may stop StillHere in the background: battery optimization applies to it, or
     * background use is restricted. Messages that arrive while it is stopped are not saved.
     */
    boolean backgroundLimited() {
        PowerManager power = getSystemService(PowerManager.class);
        return backgroundRestricted()
            || (power != null && !power.isIgnoringBatteryOptimizations(getPackageName()));
    }

    /**
     * Asks Android to let StillHere run in the background. Battery optimization can be turned off from
     * a system dialog. A background restriction can only be lifted on the app's own settings page.
     */
    void allowBackground() {
        Uri app = Uri.parse("package:" + getPackageName());
        Intent request = backgroundRestricted()
            ? new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
            : new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app);
        try {
            startActivity(request);
        } catch (ActivityNotFoundException error) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app));
            } catch (ActivityNotFoundException ignored) {
                Toast.makeText(this, "In Android Settings, open Apps › StillHere › Battery and choose Unrestricted.",
                    Toast.LENGTH_LONG).show();
            }
        }
    }

    void setPaused(boolean paused) {
        settings().setPaused(paused);
        changed();
    }

    void chooseChats() {
        String[] choices = ArchiveSettings.Chats.OPTIONS.stream().map(x -> x.label).toArray(String[]::new);
        LinearLayout content = ui.column();
        ui.pad(content, 24, 8, 24, 8);
        content.addView(ui.text("Applies to new notifications. Messages already saved stay until deleted or expired.",
            14, ui.muted, false));
        show(new AlertDialog.Builder(this).setTitle("Save messages from")
            .setSingleChoiceItems(choices, settings().chats().ordinal(), (picker, index) -> {
                settings().setChats(ArchiveSettings.Chats.OPTIONS.get(index));
                picker.dismiss();
                changed();
            }).setView(content).setNegativeButton("Cancel", null));
    }

    void chooseFormats() {
        String[] choices = {"Text only", "All available formats"};
        LinearLayout content = ui.column();
        ui.pad(content, 24, 8, 24, 8);
        content.addView(ui.text("Save photos, audio, videos, and files when Android provides access. "
            + "You can also share files directly to StillHere.", 14, ui.muted, false));
        show(new AlertDialog.Builder(this).setTitle("Save formats")
            .setSingleChoiceItems(choices, settings().mediaEnabled() ? 1 : 0, (picker, index) -> {
                settings().setMediaEnabled(index == 1);
                picker.dismiss();
                changed();
            }).setView(content).setNegativeButton("Cancel", null));
    }

    void chooseRetention() {
        String[] choices = ArchiveSettings.Retention.OPTIONS.stream().map(x -> x.label).toArray(String[]::new);
        show(new AlertDialog.Builder(this).setTitle("Keep messages for")
            .setSingleChoiceItems(choices, settings().retention().ordinal(), (picker, index) -> {
                picker.dismiss();
                ArchiveSettings.Retention value = ArchiveSettings.Retention.OPTIONS.get(index);
                if (value == settings().retention()) return;
                ArchiveSettings.Retention before = settings().retention();
                boolean shorter = value.days > 0 && (before.days == 0 || value.days < before.days);
                if (shorter) {
                    confirm("Keep messages for " + value.label + "?",
                        "Saved messages older than this will be deleted from StillHere.", "Update and delete",
                        () -> applyRetention(value));
                } else applyRetention(value);
            }).setNegativeButton("Cancel", null));
    }

    private void applyRetention(ArchiveSettings.Retention value) {
        runChange(() -> {
            app.archive().prune();
            settings().setRetention(value);
            app.archive().prune();
        }, this::changed);
    }

    void attachmentMenu(Archive.Message message) {
        ArchivedAttachment file = message.attachment();
        if (file == null) return;
        show(new AlertDialog.Builder(this).setTitle(file.name())
            .setItems(new String[]{"Open with another app", "Save a copy…", "Delete saved message"}, (picker, index) -> {
                switch (index) {
                    case 0 -> openAttachment(file);
                    case 1 -> exportAttachment(file);
                    case 2 -> confirmDeleteMessage(message);
                    default -> throw new IllegalArgumentException("Unknown attachment action");
                }
            }).setNegativeButton("Cancel", null));
    }

    /**
     * WhatsApp's notification named a document without including it. Copy it from WhatsApp's own folder,
     * asking the user to link that folder the first time.
     */
    void findDocument(Archive.Message message) {
        if (!mediaOn(() -> findDocument(message))) return;
        int request = looking("Looking for the document in WhatsApp’s files…");
        app.runOnDisk(() -> {
            if (!app.archive().documentsLinked()) return null;
            app.archive().findDocuments(java.util.List.of(message.id()));
            return java.util.Optional.ofNullable(app.archive().message(message.id()));
        }, found -> {
            if (!current(request)) return;
            if (found == null) {
                askToLinkFolder(message);
                return;
            }
            Archive.Message updated = found.orElse(null);
            if (updated != null && updated.attachment() != null) {
                changed();
                attachmentMenu(updated);
                return;
            }
            notOnPhone(message, "document");
        }, () -> {
            if (current(request)) storageError();
        });
    }

    /** Shows a cancellable "Looking…" dialog while WhatsApp's folder is searched, and returns its number. */
    private int looking(String message) {
        int request = ++lookup;
        LinearLayout content = ui.row();
        content.setGravity(Gravity.CENTER_VERTICAL);
        ui.pad(content, 24, 20, 24, 8);
        content.addView(new android.widget.ProgressBar(this), new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
        ui.gap(content, 16);
        content.addView(ui.text(message, 15, ui.ink, false), new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        show(new AlertDialog.Builder(this).setView(content)
            .setNegativeButton("Cancel", (d, w) -> ++lookup)
            .setOnCancelListener(d -> ++lookup));
        return request;
    }

    /** True when the lookup is still wanted: not cancelled, not superseded, and the screen is still here. */
    private boolean current(int request) {
        if (request != lookup || isFinishing() || isDestroyed()) return false;
        dismissOverlays();
        return true;
    }

    /** Saving files needs All available formats; offers to turn it on and then carries on. */
    private boolean mediaOn(Runnable then) {
        if (settings().mediaEnabled()) return true;
        show(new AlertDialog.Builder(this).setTitle("Saving files is off")
            .setMessage("Turn on All available formats to keep copies of documents and videos.")
            .setPositiveButton("Turn on", (d, w) -> {
                settings().setMediaEnabled(true);
                changed();
                then.run();
            }).setNegativeButton("Cancel", null));
        return false;
    }

    private void notOnPhone(Archive.Message message, String kind) {
        String source = message.business() ? "com.whatsapp.w4b" : "com.whatsapp";
        AlertDialog.Builder notFound = new AlertDialog.Builder(this).setTitle("Not on the phone yet")
            .setMessage("WhatsApp hasn’t downloaded this " + kind + ". Open the chat in WhatsApp, tap the " + kind
                + " to download it, then come back and tap it here again.")
            .setNegativeButton("Close", null);
        Intent whatsapp = getPackageManager().getLaunchIntentForPackage(source);
        if (whatsapp != null) notFound.setPositiveButton("Open WhatsApp", (d, w) -> startActivity(whatsapp));
        show(notFound);
    }

    /**
     * WhatsApp's notification said "🎥 Video" without the file. Its video files carry no chat name, so the
     * likely matches are shown one at a time for the user to confirm, newest first.
     */
    void findVideo(Archive.Message message) {
        if (!mediaOn(() -> findVideo(message))) return;
        int request = looking("Looking for the video in WhatsApp’s files…");
        app.runOnDisk(() -> java.util.Optional.ofNullable(app.archive().videoCandidates(message.id())), found -> {
            if (!current(request)) return;
            java.util.List<WhatsAppFiles.Found> candidates = found.orElse(null);
            if (candidates == null) askToLinkFolder(message);
            else if (candidates.isEmpty()) notOnPhone(message, "video");
            else confirmVideo(message, candidates, 0);
        }, () -> {
            if (current(request)) storageError();
        });
    }

    private void confirmVideo(Archive.Message message, java.util.List<WhatsAppFiles.Found> candidates, int index) {
        if (index >= candidates.size()) {
            notOnPhone(message, "video");
            return;
        }
        WhatsAppFiles.Found file = candidates.get(index);
        LinearLayout content = ui.column();
        ui.pad(content, 24, 8, 24, 0);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackground(ui.shape(Color.BLACK, 12));
        frame.setClipToOutline(true);
        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        frame.addView(preview, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        content.addView(frame, new LinearLayout.LayoutParams(Ui.MATCH, ui.dp(200)));
        ui.space(content, 10);
        String when = android.text.format.DateUtils.formatDateTime(this, file.modified(),
            android.text.format.DateUtils.FORMAT_SHOW_TIME | android.text.format.DateUtils.FORMAT_SHOW_DATE
                | android.text.format.DateUtils.FORMAT_ABBREV_MONTH);
        String size = file.size() >= 0 ? " · " + android.text.format.Formatter.formatShortFileSize(this, file.size()) : "";
        content.addView(ui.text("Saved by WhatsApp " + when + size
            + (candidates.size() > 1 ? "\nVideo " + (index + 1) + " of " + candidates.size() : ""), 13, ui.muted, false));
        media.preview(getContentResolver(), file.uri(), ui.dp(320), preview::setImageBitmap);
        AlertDialog.Builder ask = new AlertDialog.Builder(this).setTitle("Is this the video?").setView(content)
            .setPositiveButton("Save video", (d, w) -> saveVideo(message, file))
            .setNegativeButton("Cancel", null);
        ask.setNeutralButton(index + 1 < candidates.size() ? "Not this one" : "None of these",
            (d, w) -> confirmVideo(message, candidates, index + 1));
        show(ask);
    }

    private void saveVideo(Archive.Message message, WhatsAppFiles.Found file) {
        app.runOnDisk(() -> app.archive().attachVideo(message.id(), file)
                ? java.util.Optional.ofNullable(app.archive().message(message.id())) : java.util.Optional.<Archive.Message>empty(),
            saved -> {
                Archive.Message updated = saved.orElse(null);
                if (updated == null || updated.attachment() == null) {
                    Toast.makeText(this, "Couldn’t save this video. Videos over 100 MB can’t be kept.",
                        Toast.LENGTH_LONG).show();
                    return;
                }
                changed();
                playVideo(updated);
            }, this::storageError);
    }

    /** Plays a saved video full screen, streamed from the encrypted archive. */
    void playVideo(Archive.Message message) {
        ArchivedAttachment file = message.attachment();
        if (file == null) return;
        media.stop();
        Dialog viewer = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        if (settings().lockEnabled()) viewer.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        android.view.TextureView screen = new android.view.TextureView(this);
        frame.addView(screen, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH, Gravity.CENTER));

        LinearLayout top = ui.row();
        top.setBackgroundColor(0x66000000);
        ui.pad(top, 6, 10, 6, 6);
        top.addView(viewerButton("close", "Close video", viewer::dismiss), new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(viewerButton("more", "Video options", () -> attachmentMenu(message)),
            new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        frame.addView(top, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP));

        LinearLayout bottom = ui.row();
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setBackgroundColor(0x66000000);
        ui.pad(bottom, 6, 6, 16, 16);
        FrameLayout toggle = new FrameLayout(this);
        ui.touch(toggle, Color.TRANSPARENT, 24);
        bottom.addView(toggle, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        android.widget.SeekBar bar = new android.widget.SeekBar(this);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        bottom.addView(bar, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        TextView clock = ui.text("", 13, Color.WHITE, false);
        bottom.addView(clock);
        frame.addView(bottom, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.BOTTOM));

        android.media.MediaPlayer player = new android.media.MediaPlayer();
        boolean[] ready = {false};
        Runnable[] tick = new Runnable[1];
        Runnable refresh = () -> {
            boolean playing = ready[0] && player.isPlaying();
            toggle.removeAllViews();
            toggle.addView(ui.icon(playing ? "pause" : "play", Color.WHITE),
                new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER));
            toggle.setContentDescription(playing ? "Pause video" : "Play video");
            if (ready[0]) {
                bar.setMax(Math.max(1, player.getDuration()));
                bar.setProgress(player.getCurrentPosition());
                clock.setText(videoClock(player.getCurrentPosition()) + " / " + videoClock(player.getDuration()));
            } else clock.setText("Loading…");
            handler.removeCallbacks(tick[0]);
            if (playing) handler.postDelayed(tick[0], 250);
        };
        tick[0] = refresh;
        Runnable playPause = () -> {
            if (!ready[0]) return;
            if (player.isPlaying()) player.pause();
            else player.start();
            refresh.run();
        };
        toggle.setOnClickListener(v -> playPause.run());
        screen.setOnClickListener(v -> playPause.run());
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seek, int value, boolean fromUser) {
                if (fromUser && ready[0]) player.seekTo(value);
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seek) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seek) { refresh.run(); }
        });
        player.setOnVideoSizeChangedListener((mp, width, height) -> {
            if (width <= 0 || height <= 0) return;
            float scale = Math.min(frame.getWidth() / (float) width, frame.getHeight() / (float) height);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(Math.round(width * scale),
                Math.round(height * scale), Gravity.CENTER);
            screen.setLayoutParams(params);
        });
        player.setOnPreparedListener(mp -> {
            ready[0] = true;
            mp.start();
            refresh.run();
        });
        player.setOnCompletionListener(mp -> refresh.run());
        player.setOnErrorListener((mp, what, extra) -> {
            viewer.dismiss();
            Toast.makeText(this, "This video can’t be played here. Use Open with another app.", Toast.LENGTH_LONG).show();
            return true;
        });
        screen.setSurfaceTextureListener(new android.view.TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(android.graphics.SurfaceTexture texture, int w, int h) {
                try {
                    player.setSurface(new android.view.Surface(texture));
                    player.setDataSource(new com.stillhere.archive.data.AttachmentSource(app.archive(), file));
                    player.prepareAsync();
                } catch (Exception error) {
                    android.util.Log.w("StillHere", "Video playback failed: " + error.getClass().getSimpleName());
                    viewer.dismiss();
                }
            }
            @Override public void onSurfaceTextureSizeChanged(android.graphics.SurfaceTexture texture, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(android.graphics.SurfaceTexture texture) { return true; }
            @Override public void onSurfaceTextureUpdated(android.graphics.SurfaceTexture texture) {}
        });
        viewer.setContentView(frame);
        refresh.run();
        showDialog(viewer);
        // Replaces showDialog's dismiss listener with one that also releases the player.
        viewer.setOnDismissListener(closed -> {
            if (dialog == closed) dialog = null;
            handler.removeCallbacks(tick[0]);
            player.release();
        });
    }

    private static String videoClock(int millis) {
        int seconds = Math.max(0, millis) / 1000;
        return seconds / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", seconds % 60);
    }


    private void askToLinkFolder(Archive.Message message) {
        show(new AlertDialog.Builder(this).setTitle("Link WhatsApp’s files")
            .setMessage("WhatsApp doesn’t include documents or videos in its notifications, but it saves them on "
                + "this phone. Allow StillHere to read WhatsApp’s Media folder once, and it will keep a copy of each "
                + "one that arrives.\n\nOn the next screen, tap “Use this folder”, then “Allow”.")
            .setPositiveButton("Choose folder", (d, w) -> linkMediaFolder(message.business(), message.id()))
            .setNegativeButton("Not now", null));
    }

    /** From Settings: link WhatsApp's folder, or offer to unlink it when one is linked. */
    void chooseMediaFolder() {
        app.runOnDisk(app.archive()::documentsLinked, linked -> {
            if (!linked) {
                linkMediaFolder(false, -1);
                return;
            }
            show(new AlertDialog.Builder(this).setTitle("WhatsApp files")
                .setItems(new String[]{"Link WhatsApp folder", "Link WhatsApp Business folder", "Unlink folders"},
                    (picker, index) -> {
                        if (index == 2) unlinkMediaFolders();
                        else linkMediaFolder(index == 1, -1);
                    }).setNegativeButton("Cancel", null));
        }, this::storageError);
    }

    private void linkMediaFolder(boolean business, long documentId) {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, WhatsAppFiles.suggestedFolder(business))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            pendingDocument = documentId;
            startActivityForResult(pick, LINK_FOLDER);
        } catch (ActivityNotFoundException error) {
            pendingDocument = -1;
            Toast.makeText(this, "No folder picker is available.", Toast.LENGTH_LONG).show();
        }
    }

    private void folderLinked(Uri tree) {
        try {
            getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException error) {
            Toast.makeText(this, "Android didn’t allow access to that folder.", Toast.LENGTH_LONG).show();
            return;
        }
        settings().addMediaFolder(tree.toString());
        long document = pendingDocument;
        pendingDocument = -1;
        app.runOnDisk(() -> {
            int files = app.archive().linkedDocumentCount();
            int attached = files == 0 ? 0 : app.archive().findDocuments(null);
            return new int[]{files, attached};
        }, counts -> {
            changed();
            if (counts[0] == 0) {
                Toast.makeText(this, "No WhatsApp documents in that folder. Choose WhatsApp › Media.",
                    Toast.LENGTH_LONG).show();
                return;
            }
            Toast.makeText(this, counts[1] == 0 ? "WhatsApp folder linked"
                : "WhatsApp folder linked · " + counts[1] + (counts[1] == 1 ? " file" : " files") + " saved",
                Toast.LENGTH_LONG).show();
            if (document >= 0) {
                app.runOnDisk(() -> java.util.Optional.ofNullable(app.archive().message(document)), found -> {
                    Archive.Message msg = found.orElse(null);
                    if (msg != null && msg.attachment() != null && msg.attachment().kind().equals("video")) playVideo(msg);
                    else if (msg != null && msg.attachment() != null) attachmentMenu(msg);
                    else if (msg != null && WhatsAppFiles.isVideoLabel(msg.text())) findVideo(msg);
                    else if (msg != null) findDocument(msg);
                }, this::storageError);
            }
        }, this::storageError);
    }

    private void unlinkMediaFolders() {
        for (String folder : settings().mediaFolders()) {
            try {
                getContentResolver().releasePersistableUriPermission(Uri.parse(folder),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException ignored) {
                // Already released by Android.
            }
        }
        settings().clearMediaFolders();
        changed();
    }

    /** Shows a saved photo full screen inside StillHere. The menu button offers open, save and delete. */
    void viewPhoto(Archive.Message message) {
        ArchivedAttachment file = message.attachment();
        if (file == null) return;
        Dialog viewer = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        if (settings().lockEnabled()) viewer.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription("Photo");
        image.setOnClickListener(v -> viewer.dismiss());
        frame.addView(image, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(0x66000000);
        ui.pad(bar, 6, 10, 6, 6);
        bar.addView(viewerButton("close", "Close photo", viewer::dismiss),
            new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        bar.addView(viewerButton("more", "Photo options", () -> attachmentMenu(message)),
            new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        frame.addView(bar, new FrameLayout.LayoutParams(Ui.MATCH, Ui.WRAP, Gravity.TOP));
        viewer.setContentView(frame);
        var metrics = getResources().getDisplayMetrics();
        media.load(file, Math.max(metrics.widthPixels, metrics.heightPixels), image::setImageBitmap);
        showDialog(viewer);
    }

    private View viewerButton(String glyph, String label, Runnable action) {
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(label);
        ui.touch(button, Color.TRANSPARENT, 24);
        button.addView(ui.icon(glyph, Color.WHITE), new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void openAttachment(ArchivedAttachment file) {
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(file.uri(), file.mime())
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        view.setClipData(ClipData.newRawUri(file.name(), file.uri()));
        try {
            startActivity(view);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(this, "No app can open this file. You can save a copy instead.", Toast.LENGTH_LONG).show();
        }
    }

    private void exportAttachment(ArchivedAttachment file) {
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType(file.mime()).putExtra(Intent.EXTRA_TITLE, file.name())
            .putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        try {
            pendingExport = file.id();
            startActivityForResult(save, EXPORT_ATTACHMENT);
        } catch (ActivityNotFoundException error) {
            pendingExport = null;
            Toast.makeText(this, "No file picker is available.", Toast.LENGTH_LONG).show();
        }
    }

    private void writeCopy(String id, Uri destination) {
        app.runOnDisk(() -> {
            try (OutputStream target = getContentResolver().openOutputStream(destination, "w")) {
                if (target == null) return false;
                app.archive().writeAttachment(id, target);
                return true;
            } catch (IOException | SecurityException error) {
                return false;
            }
        }, saved -> Toast.makeText(this, saved ? "Copy saved" : "Couldn’t save a complete copy.",
            Toast.LENGTH_LONG).show(), this::storageError);
    }

    void confirmDeleteAll() {
        confirm("Delete all saved messages?", "This clears the StillHere archive on this phone.", "Delete all",
            () -> runChange(app.archive()::deleteAll, this::changed));
    }

    void confirmDeleteMessage(Archive.Message message) {
        confirm("Delete this saved message?", "This removes this copy from StillHere.", "Delete",
            () -> runChange(() -> app.archive().deleteMessage(message.id()), this::changed));
    }

    void confirmDeleteConversation(Archive.Message chat) {
        confirm("Delete this saved conversation?", "This removes all saved messages in this chat.", "Delete",
            () -> runChange(() -> app.archive().deleteConversation(chat.conversation()), () -> {
                if (conversation != null && conversation.conversation().equals(chat.conversation())) backToChats();
                changed();
            }));
    }

    private void confirm(String title, String message, String button, Runnable action) {
        show(new AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setNegativeButton("Cancel", null).setPositiveButton(button, (picker, which) -> action.run()));
    }

    private void runChange(Runnable task, Runnable success) {
        app.runOnDisk(() -> { task.run(); return true; }, result -> {
            if (!isDestroyed() && !isFinishing()) success.run();
        }, this::storageError);
    }

    private void storageError() {
        if (visible) Toast.makeText(this, "Couldn’t update the archive. Try again.", Toast.LENGTH_LONG).show();
    }

    void setAppLock(boolean enabled) {
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (enabled && !keyguard.isDeviceSecure()) {
            Toast.makeText(this, "Set a PIN, pattern, or password in Android first.", Toast.LENGTH_LONG).show();
        } else {
            settings().setLockEnabled(enabled);
            updateSecureFlag();
        }
        if (settingsScreen != null) settingsScreen.refresh();
    }

    private void updateSecureFlag() {
        if (settings().lockEnabled()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    private void authenticate() {
        if (authenticating || unlocked) return;
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (!keyguard.isDeviceSecure()) {
            show(new AlertDialog.Builder(this).setTitle("Device screen lock needed")
                .setMessage("Set a PIN, pattern, or password in Android to unlock your archive.")
                .setPositiveButton("Open settings", (picker, button) -> {
                    try {
                        startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));
                    } catch (ActivityNotFoundException error) {
                        Toast.makeText(this, "Open Security in Android Settings.", Toast.LENGTH_LONG).show();
                    }
                }).setNegativeButton("Cancel", null));
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) {
            authenticating = true;
            prompt = new CancellationSignal();
            new BiometricPrompt.Builder(this).setTitle("Unlock StillHere")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build().authenticate(prompt, getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                        authenticating = false;
                        prompt = null;
                        unlock();
                    }
                    @Override public void onAuthenticationError(int code, CharSequence message) {
                        authenticating = false;
                        prompt = null;
                    }
                });
        } else {
            Intent intent = keyguard.createConfirmDeviceCredentialIntent("Unlock StillHere", null);
            if (intent != null) {
                authenticating = true;
                startActivityForResult(intent, CONFIRM_DEVICE);
            }
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == EXPORT_ATTACHMENT) {
            String id = pendingExport;
            pendingExport = null;
            if (id != null && result == RESULT_OK && data != null && data.getData() != null) {
                writeCopy(id, data.getData());
            }
        } else if (request == LINK_FOLDER) {
            if (result == RESULT_OK && data != null && data.getData() != null) folderLinked(data.getData());
            else pendingDocument = -1;
        } else if (request == CONFIRM_DEVICE) {
            authenticating = false;
            if (result == RESULT_OK) unlock();
        }
    }

    private void unlock() {
        if (isDestroyed() || isFinishing()) return;
        unlocked = true;
        render();
    }

    private void render() {
        if (root == null) return;
        handler.removeCallbacks(onSearch);
        requestNumber++;
        root.removeAllViews();
        // Leaving a chat stops its audio, as WhatsApp does.
        media.observe(null);
        media.stop();
        archiveScreen = null;
        settingsScreen = null;
        appBar = null;
        // The terms come before the lock: they hold nothing private, and nothing else opens until they're accepted.
        if (!settings().termsAccepted(Terms.VERSION)) {
            root.addView(TermsView.acceptance(ui, this::acceptTerms, this::finish),
                new LinearLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
            return;
        }
        if (!unlocked) {
            renderLock();
            return;
        }
        // Both tabs share the app bar. An open conversation shows that chat's own header instead.
        if (conversation == null || showSettings) {
            appBar = new AppBar(this, ui, !showSettings);
            root.addView(appBar.view());
        }
        if (showSettings) {
            settingsScreen = new SettingsScreen(this, ui);
            root.addView(settingsScreen.view(), new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
        } else {
            archiveScreen = new ArchiveScreen(this, ui, conversation);
            root.addView(archiveScreen.view(), new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));
            refreshArchive();
        }
        if (conversation == null) renderNavigation();
    }

    private void acceptTerms() {
        settings().acceptTerms(Terms.VERSION);
        render();
    }

    void showTerms() {
        show(new AlertDialog.Builder(this).setTitle("Terms of use")
            .setView(TermsView.reference(ui, settings().termsAcceptedAt()))
            .setPositiveButton("Close", null));
    }

    private void renderLock() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout panel = ui.column();
        panel.setGravity(Gravity.CENTER);
        ui.pad(panel, 26, 26, 26, 26);
        scroll.addView(panel);
        View icon = ui.icon("lock", ui.mint);
        icon.setBackground(ui.shape(ui.brand, 22));
        ui.pad(icon, 16, 16, 16, 16);
        panel.addView(icon, new LinearLayout.LayoutParams(ui.dp(64), ui.dp(64)));
        ui.space(panel, 19);
        panel.addView(ui.heading("StillHere is locked", 26));
        ui.space(panel, 9);
        TextView copy = ui.text("Unlock to view your saved messages.", 15, ui.muted, false);
        copy.setGravity(Gravity.CENTER);
        panel.addView(copy);
        ui.space(panel, 22);
        panel.addView(ui.action("Unlock archive", true, this::authenticate));
        root.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
    }

    private void renderNavigation() {
        ui.divider(root);
        LinearLayout nav = ui.row();
        ui.pad(nav, 20, 5, 20, 5);
        nav.setBackgroundColor(ui.bg);
        nav.addView(tab("archive", "Chats", !showSettings, this::backToChats),
            new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        nav.addView(tab("settings", "Settings", showSettings, this::openSettings),
            new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        root.addView(nav);
    }

    private View tab(String glyph, String title, boolean selected, Runnable action) {
        LinearLayout item = ui.column();
        item.setGravity(Gravity.CENTER);
        ui.pad(item, 0, 4, 0, 3);
        item.setSelected(selected);
        item.setContentDescription(title);
        item.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        ui.touch(item, Color.TRANSPARENT, 18);
        View icon = ui.icon(glyph, selected ? ui.accent : ui.muted);
        if (selected) icon.setBackground(ui.shape(ui.tint, 15));
        ui.pad(icon, 9, 4, 9, 4);
        item.addView(icon, new LinearLayout.LayoutParams(ui.dp(56), ui.dp(30)));
        TextView label = ui.text(title, 12, selected ? ui.accent : ui.muted, selected);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        item.addView(label, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        item.setOnClickListener(v -> { if (!selected) action.run(); });
        return item;
    }
}
