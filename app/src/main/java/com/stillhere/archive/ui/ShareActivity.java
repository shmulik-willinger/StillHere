package com.stillhere.archive.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.stillhere.archive.StillHereApp;
import com.stillhere.archive.data.Terms;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class ShareActivity extends Activity {
    private static final int MAX_FILES = 20;
    private StillHereApp app;
    private Ui ui;
    private LinearLayout panel;
    private boolean importStarted;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(StillHereApp.english(base));
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        app = (StillHereApp) getApplication();
        ui = new Ui(this);
        ScrollView shell = new ScrollView(this);
        shell.setBackgroundColor(ui.bg);
        shell.setFillViewport(true);
        shell.setFitsSystemWindows(true);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            shell.setOnApplyWindowInsetsListener((view, insets) -> {
                var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        panel = ui.column();
        panel.setGravity(Gravity.CENTER);
        ui.pad(panel, 25, 24, 25, 24);
        shell.addView(panel, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
        setContentView(shell);

        if (!app.settings().termsAccepted(Terms.VERSION)) {
            display("Accept the terms first", "Open StillHere and accept the terms of use, then share the files again.",
                "Open StillHere", this::openArchive);
            return;
        }
        importStarted = state != null && state.getBoolean("import_started");
        if (importStarted) {
            display("Check your saved files", "This import was started. Check Shared files in StillHere for the saved copies.",
                "Open StillHere", this::openArchive);
            return;
        }
        List<Uri> files;
        try {
            files = sharedFiles(getIntent());
        } catch (android.os.BadParcelableException error) {
            files = java.util.Collections.emptyList();
        }
        handleFiles(files);
    }

    private void handleFiles(List<Uri> files) {
        if (files.isEmpty()) {
            display("No attachment to save", "Choose a photo, audio recording, video, or file to share.", "Close", this::finish);
        } else if (files.size() > MAX_FILES) {
            display("Too many attachments", "Share up to 20 files at a time.", "Close", this::finish);
        } else if (!app.settings().mediaEnabled()) {
            display("Text only is selected", "Choose All available formats in StillHere settings, then share the files again.",
                "Open StillHere settings", () -> {
                    Intent settings = new Intent(this, MainActivity.class);
                    settings.putExtra(MainActivity.OPEN_SETTINGS, true);
                    settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(settings);
                    finish();
                });
        } else {
            String count = files.size() == 1 ? "1 file" : files.size() + " files";
            display("Save " + count + " to StillHere?", "Your copies will appear under Shared files. Each file can be up to 100 MB.",
                "Save to StillHere", () -> save(files));
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("import_started", importStarted);
        super.onSaveInstanceState(state);
    }

    private void save(List<Uri> files) {
        importStarted = true;
        display("Saving attachments", "Keep StillHere open while it makes a copy.", null, null);
        String mime = getIntent().getType();
        app.runOnDisk(() -> app.archive().saveShared(files, mime), saved -> {
            if (saved > 0) app.notifyChanged();
            if (isDestroyed() || isFinishing()) return;
            String message = saved == 0 ? "No files could be read. Try sharing the original file again."
                : saved == files.size() ? "Find them in Shared files under Chats."
                : (files.size() - saved) + " files could not be read or were too large.";
            String title = saved == 0 ? "Couldn’t save the files"
                : saved == 1 ? "1 file saved" : saved + " files saved";
            display(title, message, saved > 0 ? "Open StillHere" : "Close",
                saved > 0 ? this::openArchive : this::finish);
        }, () -> {
            if (!isDestroyed() && !isFinishing()) {
                display("Couldn’t save the files", "Check the available storage and try again.", "Close", this::finish);
            }
        });
    }

    private void openArchive() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(open);
        finish();
    }

    private void display(String title, String text, String action, Runnable click) {
        panel.removeAllViews();
        View file = ui.icon("file", ui.mint);
        file.setBackground(ui.shape(ui.brand, 21));
        ui.pad(file, 16, 16, 16, 16);
        panel.addView(file, new LinearLayout.LayoutParams(ui.dp(62), ui.dp(62)));
        ui.space(panel, 17);
        TextView heading = ui.heading(title, 24);
        heading.setGravity(Gravity.CENTER);
        panel.addView(heading);
        ui.space(panel, 9);
        TextView detail = ui.text(text, 15, ui.muted, false);
        detail.setGravity(Gravity.CENTER);
        detail.setLineSpacing(ui.dp(3), 1);
        panel.addView(detail);
        if (action != null) {
            ui.space(panel, 20);
            panel.addView(ui.action(action, true, click));
            ui.space(panel, 8);
            panel.addView(ui.action("Back", false, this::finish));
        }
    }

    @SuppressWarnings("deprecation")
    private static List<Uri> sharedFiles(Intent intent) {
        Set<Uri> files = new LinkedHashSet<>();
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Parcelable value = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (value instanceof Uri uri) add(files, uri);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(intent.getAction())) {
            ArrayList<Parcelable> stream = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (stream != null) {
                for (Parcelable value : stream) if (value instanceof Uri uri) add(files, uri);
            }
        } else return new ArrayList<>();
        ClipData clip = intent.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); ++i) {
                Uri uri = clip.getItemAt(i).getUri();
                if (uri != null) add(files, uri);
            }
        }
        return new ArrayList<>(files);
    }

    private static void add(Set<Uri> files, Uri uri) {
        if ("content".equals(uri.getScheme())) files.add(uri);
    }
}
