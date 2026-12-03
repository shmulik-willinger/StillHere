package com.stillhere.archive.ui;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.stillhere.archive.data.Terms;

/** The terms of use: a screen to accept before first use, and the same text for Settings → About. */
final class TermsView {
    private TermsView() {}

    /**
     * The first-run screen. The text scrolls while the consent box and buttons stay at the foot,
     * and Accept stays disabled until the box is ticked.
     */
    static View acceptance(Ui ui, Runnable accept, Runnable decline) {
        LinearLayout screen = ui.column();

        ScrollView scroll = new ScrollView(ui.context);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = ui.column();
        ui.pad(content, 24, 28, 24, 20);
        scroll.addView(content);

        View mark = ui.icon("shield", ui.mint);
        mark.setBackground(ui.shape(ui.brand, 18));
        ui.pad(mark, 13, 13, 13, 13);
        content.addView(mark, new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)));
        ui.space(content, 20);
        content.addView(ui.heading("Before you begin", 26));
        ui.space(content, 10);
        TextView intro = ui.text("StillHere saves messages that other people send you. Please review how it works "
            + "and what you agree to before using it.", 15, ui.muted, false);
        intro.setLineSpacing(ui.dp(3), 1);
        content.addView(intro);
        ui.space(content, 24);
        sections(ui, content);
        content.addView(ui.text(versionLine(), 12.5f, ui.muted, false));
        screen.addView(scroll, new LinearLayout.LayoutParams(Ui.MATCH, 0, 1));

        ui.divider(screen);
        LinearLayout foot = ui.column();
        ui.pad(foot, 20, 12, 20, 16);
        foot.setBackgroundColor(ui.bg);
        CheckBox consent = new CheckBox(ui.context);
        consent.setText(Terms.CONSENT);
        consent.setTextSize(14);
        consent.setTextColor(ui.ink);
        consent.setButtonTintList(ColorStateList.valueOf(ui.accent));
        consent.setMinHeight(ui.dp(48));
        consent.setGravity(Gravity.CENTER_VERTICAL);
        consent.setPaddingRelative(ui.dp(8), 0, 0, 0);
        foot.addView(consent, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        ui.space(foot, 12);

        LinearLayout buttons = ui.row();
        TextView no = ui.action("Decline", false, decline);
        TextView yes = ui.action("Accept and continue", true, accept);
        enable(yes, false);
        consent.setOnCheckedChangeListener((box, checked) -> enable(yes, checked));
        buttons.addView(no, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        ui.gap(buttons, 12);
        buttons.addView(yes, new LinearLayout.LayoutParams(0, Ui.WRAP, 2));
        foot.addView(buttons);
        screen.addView(foot);
        return screen;
    }

    /** The full text for reading again from Settings, with the date it was accepted on this phone. */
    static View reference(Ui ui, long acceptedAt) {
        ScrollView scroll = new ScrollView(ui.context);
        LinearLayout content = ui.column();
        ui.pad(content, 24, 12, 24, 8);
        scroll.addView(content);
        sections(ui, content);
        String line = versionLine();
        if (acceptedAt > 0) {
            line += "\nAccepted on " + java.text.DateFormat.getDateInstance(java.text.DateFormat.LONG)
                .format(new java.util.Date(acceptedAt));
        }
        TextView footer = ui.text(line, 12.5f, ui.muted, false);
        footer.setLineSpacing(ui.dp(3), 1);
        content.addView(footer);
        return scroll;
    }

    private static void sections(Ui ui, LinearLayout parent) {
        for (Terms.Section section : Terms.SECTIONS) {
            TextView title = ui.text(section.title(), 15.5f, ui.ink, true);
            title.setAccessibilityHeading(true);
            parent.addView(title);
            ui.space(parent, 6);
            TextView body = ui.text(section.body(), 14, ui.muted, false);
            body.setLineSpacing(ui.dp(3), 1);
            parent.addView(body);
            ui.space(parent, 20);
        }
    }

    private static String versionLine() {
        return "Terms of use · Version " + Terms.VERSION + " · Effective " + Terms.EFFECTIVE;
    }

    private static void enable(TextView button, boolean enabled) {
        button.setEnabled(enabled);
        button.setAlpha(enabled ? 1f : 0.45f);
    }
}
