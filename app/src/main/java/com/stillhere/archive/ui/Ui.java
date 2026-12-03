package com.stillhere.archive.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Ui {
    static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    final Context context;
    final boolean dark;
    final int bg, surface, fill, ink, muted, border, accent, accentInk, tint, chat, track, danger;
    /** A soft amber card and its strong tone, for warnings that need action but aren't errors. */
    final int warnFill, warn;
    final int brand = Color.rgb(10, 87, 74);
    final int mint = Color.rgb(195, 240, 215);
    final int gold = Color.rgb(255, 213, 131);

    Ui(Context context) {
        this.context = context;
        dark = (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
            == Configuration.UI_MODE_NIGHT_YES;
        bg = color(dark ? "#141C18" : "#FFFFFF");
        surface = color(dark ? "#202B24" : "#FFFFFF");
        // Filled surfaces (search field, settings cards) sit on the page without a border.
        fill = color(dark ? "#202B24" : "#F3F6F2");
        ink = color(dark ? "#EDF5EE" : "#14261F");
        muted = color(dark ? "#B2C2B8" : "#4F6359");
        border = color(dark ? "#38483D" : "#DDE7DE");
        accent = color(dark ? "#A6E6CC" : "#0A574A");
        accentInk = color(dark ? "#112C22" : "#FFFFFF");
        tint = color(dark ? "#274438" : "#DFEEE4");
        chat = color(dark ? "#192710" : "#EEF3EC");
        track = color(dark ? "#3D4D43" : "#C9D5CB");
        danger = color(dark ? "#FFB4AD" : "#9C2E30");
        warnFill = color(dark ? "#3A3220" : "#FFF3D9");
        warn = color(dark ? "#FFD583" : "#7A4E00");
    }

    /**
     * The phone's own layout direction. The app runs in English, so its configuration is always left
     * to right. The system configuration still reflects the language the phone is set to.
     */
    static int phoneDirection() {
        return android.content.res.Resources.getSystem().getConfiguration().getLayoutDirection();
    }

    static int color(String hex) { return Color.parseColor(hex); }

    int dp(float value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    LinearLayout row() {
        LinearLayout view = new LinearLayout(context);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setBaselineAligned(false);
        return view;
    }

    TextView text(CharSequence text, float size, int color, boolean strong) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(strong ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        view.setIncludeFontPadding(false);
        return view;
    }

    TextView heading(String text, float size) {
        TextView view = text(text, size, ink, true);
        view.setAccessibilityHeading(true);
        return view;
    }

    void pad(View v, int start, int top, int end, int bottom) {
        v.setPaddingRelative(dp(start), dp(top), dp(end), dp(bottom));
    }

    void space(LinearLayout parent, int height) {
        parent.addView(new View(context), new LinearLayout.LayoutParams(1, dp(height)));
    }

    void gap(LinearLayout parent, int width) {
        parent.addView(new View(context), new LinearLayout.LayoutParams(dp(width), 1));
    }

    GradientDrawable shape(int fill, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(fill);
        background.setCornerRadius(dp(radius));
        return background;
    }

    GradientDrawable outlined(int fill, int radius, int stroke) {
        GradientDrawable background = shape(fill, radius);
        background.setStroke(dp(1), stroke);
        return background;
    }

    void touch(View view, int fill, int radius) {
        int ripple = dark ? 0x32D7F6E5 : 0x24075A4D;
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(ripple),
            shape(fill, radius), shape(Color.WHITE, radius)));
        view.setFocusable(true);
    }

    TextView action(String title, boolean primary, Runnable action) {
        TextView button = new ActionText(context);
        button.setText(title);
        button.setTextSize(15);
        button.setTextColor(primary ? accentInk : accent);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(50));
        pad(button, 18, 11, 18, 11);
        touch(button, primary ? accent : tint, 16);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    View iconButton(String glyph, String label, Runnable action) {
        FrameLayout frame = new FrameLayout(context) {
            @Override public CharSequence getAccessibilityClassName() {
                return android.widget.Button.class.getName();
            }
        };
        frame.setContentDescription(label);
        touch(frame, Color.TRANSPARENT, 24);
        frame.addView(icon(glyph, ink), new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        frame.setOnClickListener(v -> action.run());
        return frame;
    }

    View icon(String name, int color) {
        return new Icon(context, name, color);
    }

    /** Changes the color of an icon made by {@link #icon}. */
    void tint(View icon, int color) {
        if (icon instanceof Icon drawn) drawn.setColor(color);
    }

    TextView avatar(String title, String key) {
        String[] names = title.trim().split("\\s+");
        String initials = letter(names[0]);
        if (names.length > 1) initials += letter(names[names.length - 1]);
        String[] light = {"#DBEEE2", "#F5E7CD", "#E5E7F5", "#E8ECD4", "#F1E2DC"};
        String[] deep = {"#2D493D", "#554223", "#3B3C56", "#414D28", "#513A35"};
        int i = Math.floorMod(key.hashCode(), light.length);
        TextView avatar = text(initials.isEmpty() ? "?" : initials, 17, dark ? ink : accent, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(color(dark ? deep[i] : light[i]), 24));
        avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return avatar;
    }

    /** The avatar for the Shared files conversation, which has no person behind it. */
    View fileAvatar() {
        FrameLayout frame = new FrameLayout(context);
        frame.setBackground(shape(brand, 24));
        frame.addView(icon("file", mint), new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        return frame;
    }

    View dot(int color) {
        View view = new View(context);
        view.setBackground(shape(color, 99));
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    /** Gives each sender in a group chat a steady name color. */
    int senderColor(String sender) {
        String[] light = {"#0A574A", "#8A4B12", "#3D4A9A", "#7A2E6B", "#2B5F8C"};
        String[] deep = {"#A6E6CC", "#F0C58A", "#B9C0F5", "#E8B0DA", "#A8CFEF"};
        return color((dark ? deep : light)[Math.floorMod(sender.hashCode(), light.length)]);
    }

    private String letter(String word) {
        if (word.isEmpty()) return "";
        return word.substring(0, Character.charCount(word.codePointAt(0))).toUpperCase(java.util.Locale.ROOT);
    }

    void divider(LinearLayout parent) {
        View rule = new View(context);
        rule.setBackgroundColor(border);
        parent.addView(rule, new LinearLayout.LayoutParams(MATCH, dp(1)));
    }

    private static final class ActionText extends TextView {
        ActionText(Context context) { super(context); }
        @Override public CharSequence getAccessibilityClassName() {
            return android.widget.Button.class.getName();
        }
    }

    private static final class Icon extends View {
        private final String name;
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Icon(Context context, String name, int color) {
            super(context);
            this.name = name;
            pen.setColor(color);
            pen.setStyle(Paint.Style.STROKE);
            pen.setStrokeWidth(1.7f);
            pen.setStrokeCap(Paint.Cap.ROUND);
            pen.setStrokeJoin(Paint.Join.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setColor(int color) {
            if (pen.getColor() == color) return;
            pen.setColor(color);
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int width = getWidth() - getPaddingLeft() - getPaddingRight();
            int height = getHeight() - getPaddingTop() - getPaddingBottom();
            float scale = Math.min(width, height) / 24f;
            if (scale <= 0) return;
            canvas.save();
            canvas.translate(getPaddingLeft() + (width - 24 * scale) / 2,
                getPaddingTop() + (height - 24 * scale) / 2);
            canvas.scale(scale, scale);
            switch (name) {
                case "archive" -> {
                    canvas.drawRoundRect(3, 4, 21, 9, 1.4f, 1.4f, pen);
                    line(canvas, 5, 9, 5, 20, 19, 20, 19, 9);
                    line(canvas, 10, 13, 14, 13);
                }
                case "settings" -> {
                    line(canvas, 4, 7, 20, 7);
                    line(canvas, 4, 17, 20, 17);
                    dot(canvas, 9, 7, 2.5f);
                    dot(canvas, 15, 17, 2.5f);
                }
                case "search" -> {
                    canvas.drawCircle(10.5f, 10.5f, 5.7f, pen);
                    line(canvas, 15, 15, 20, 20);
                }
                case "back" -> line(canvas, 14, 5, 7, 12, 14, 19);
                case "close" -> {
                    line(canvas, 6, 6, 18, 18);
                    line(canvas, 18, 6, 6, 18);
                }
                case "more" -> {
                    dot(canvas, 12, 5, 1.4f);
                    dot(canvas, 12, 12, 1.4f);
                    dot(canvas, 12, 19, 1.4f);
                }
                case "lock" -> {
                    canvas.drawRoundRect(5, 10, 19, 21, 2, 2, pen);
                    canvas.drawArc(8, 3, 16, 13, 180, 180, false, pen);
                    line(canvas, 8, 8, 8, 10);
                    line(canvas, 16, 8, 16, 10);
                    line(canvas, 12, 14, 12, 17);
                }
                case "clock" -> {
                    canvas.drawCircle(12, 12, 8, pen);
                    line(canvas, 12, 7, 12, 12, 16, 14);
                }
                case "shield" -> {
                    line(canvas, 12, 3, 20, 6, 19, 14, 16, 18, 12, 21, 8, 18, 5, 14, 4, 6, 12, 3);
                    line(canvas, 8.5f, 12f, 11, 14.5f, 15.5f, 10f);
                }
                case "chevron" -> line(canvas, 9, 6, 15, 12, 9, 18);
                case "battery" -> {
                    canvas.drawRoundRect(2.5f, 7, 19, 17, 2, 2, pen);
                    line(canvas, 21.5f, 10.5f, 21.5f, 13.5f);
                    line(canvas, 12, 8.5f, 8.5f, 12.5f, 13, 11.5f, 9.5f, 15.5f);
                }
                case "chat" -> {
                    canvas.drawRoundRect(4, 4, 20, 17, 3, 3, pen);
                    line(canvas, 8, 17, 8, 21, 13, 17);
                    line(canvas, 8, 9, 16, 9);
                    line(canvas, 8, 12, 13, 12);
                }
                case "file" -> {
                    line(canvas, 6, 3, 14, 3, 19, 8, 19, 21, 6, 21, 6, 3);
                    line(canvas, 14, 3, 14, 8, 19, 8);
                    line(canvas, 9, 13, 16, 13);
                    line(canvas, 9, 16, 14, 16);
                }
                case "photo" -> {
                    canvas.drawRoundRect(3, 4, 21, 20, 2, 2, pen);
                    dot(canvas, 15.5f, 8.5f, 1.5f);
                    line(canvas, 3.5f, 16, 9, 10.5f, 15.5f, 17);
                    line(canvas, 13.5f, 15, 17, 12, 20.5f, 15.5f);
                }
                case "audio" -> {
                    line(canvas, 3, 10, 3, 14);
                    line(canvas, 7.5f, 6, 7.5f, 18);
                    line(canvas, 12, 3, 12, 21);
                    line(canvas, 16.5f, 7, 16.5f, 17);
                    line(canvas, 21, 10, 21, 14);
                }
                case "video" -> {
                    canvas.drawRoundRect(3, 5, 21, 19, 2, 2, pen);
                    line(canvas, 10, 9, 15, 12, 10, 15, 10, 9);
                }
                case "play" -> {
                    path.rewind();
                    path.moveTo(8, 5);
                    path.lineTo(19, 12);
                    path.lineTo(8, 19);
                    path.close();
                    pen.setStyle(Paint.Style.FILL);
                    canvas.drawPath(path, pen);
                    pen.setStyle(Paint.Style.STROKE);
                }
                case "pause" -> {
                    pen.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(6.5f, 5, 10, 19, 1, 1, pen);
                    canvas.drawRoundRect(14, 5, 17.5f, 19, 1, 1, pen);
                    pen.setStyle(Paint.Style.STROKE);
                }
                case "trash" -> {
                    line(canvas, 4, 6, 20, 6);
                    line(canvas, 9, 6, 9, 3, 15, 3, 15, 6);
                    line(canvas, 6, 6, 7, 21, 17, 21, 18, 6);
                    line(canvas, 10, 10, 10, 17);
                    line(canvas, 14, 10, 14, 17);
                }
                default -> throw new IllegalArgumentException(name);
            }
            canvas.restore();
        }

        private void dot(Canvas canvas, float x, float y, float radius) {
            pen.setStyle(Paint.Style.FILL);
            canvas.drawCircle(x, y, radius, pen);
            pen.setStyle(Paint.Style.STROKE);
        }

        private void line(Canvas canvas, float... points) {
            path.rewind();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            canvas.drawPath(path, pen);
        }
    }
}
