package com.stillhere.archive.ui;

import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.stillhere.archive.R;

/**
 * The bar at the top of every tab: the app's own launcher icon, the StillHere wordmark, and the
 * capture state. It matches the pattern of leading messaging and mail apps: the brand sits in the bar and
 * the selected tab below names the page. A conversation replaces it with that chat's own header.
 */
final class AppBar {
    private final MainActivity host;
    private final Ui ui;
    private final LinearLayout root;
    private final LinearLayout pill;
    private final View dot;
    private final TextView state;
    private final boolean opensSettings;

    /** opensSettings is true on Chats, where tapping the state opens Settings to explain it. */
    AppBar(MainActivity host, Ui ui, boolean opensSettings) {
        this.host = host;
        this.ui = ui;
        this.opensSettings = opensSettings;
        root = ui.row();
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setMinimumHeight(ui.dp(64));
        root.setBackgroundColor(ui.bg);
        ui.pad(root, 20, 8, 16, 8);

        // The launcher icon itself, so the bar and the home screen show the same mark.
        ImageView mark = new ImageView(host);
        mark.setImageDrawable(host.getDrawable(R.mipmap.ic_launcher));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        root.addView(mark, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        ui.gap(root, 10);

        TextView name = ui.text(host.getString(R.string.app_name), 24, ui.accent, true);
        name.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        name.setLetterSpacing(-0.015f);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setAccessibilityHeading(true);
        root.addView(name, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        ui.gap(root, 12);

        pill = ui.row();
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setMinimumHeight(ui.dp(36));
        ui.pad(pill, 12, 0, 13, 0);
        dot = ui.dot(ui.accent);
        pill.addView(dot, new LinearLayout.LayoutParams(ui.dp(8), ui.dp(8)));
        ui.gap(pill, 7);
        state = ui.text("", 13, ui.accent, true);
        state.setMaxLines(1);
        state.setEllipsize(TextUtils.TruncateAt.END);
        state.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        pill.addView(state, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        if (opensSettings) {
            ui.touch(pill, ui.tint, 18);
            pill.setOnClickListener(v -> host.openSettings());
        } else {
            pill.setBackground(ui.shape(ui.tint, 18));
        }
        root.addView(pill, new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP));
        refresh();
    }

    View view() { return root; }

    void refresh() {
        String text = host.captureState();
        int tone = !host.hasAccess() || host.captureError() ? ui.danger
            : host.paused() || !host.connected() ? ui.muted : ui.accent;
        state.setText(text);
        state.setTextColor(tone);
        dot.setBackground(ui.shape(tone, 99));
        pill.setContentDescription(opensSettings ? text + ". Open settings" : text);
    }
}
