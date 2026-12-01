package org.love2d.android;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.function.Consumer;

/** Compact palette of accessible, predefined accent colors. */
final class CodeLoveAccentChooser {
    private CodeLoveAccentChooser() {}

    static void show(Activity activity, CodeLoveAccent selected, Consumer<CodeLoveAccent> onSelect) {
        if (activity.isFinishing()) return;
        Dialog dialog = new Dialog(activity);
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(activity, 20), dp(activity, 18), dp(activity, 20), dp(activity, 16));
        panel.setBackground(background(activity, Workspace.COLOR_PANEL, 18, false));

        TextView brand = label(activity, "CODELOVE", 11, Workspace.COLOR_FOLDER);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        panel.addView(brand);
        TextView title = label(activity, activity.getString(R.string.cl_accent), 20, Workspace.COLOR_TEXT);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(0, dp(activity, 8), 0, dp(activity, 6));
        panel.addView(title);
        TextView hint = label(activity, activity.getString(R.string.cl_accent_desc), 13, Workspace.COLOR_MUTED);
        hint.setPadding(0, 0, 0, dp(activity, 12));
        panel.addView(hint);

        CodeLoveAccent[] colors = CodeLoveAccent.values();
        for (int i = 0; i < colors.length; i += 2) {
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(activity, 8);
            panel.addView(row, rowParams);
            for (int column = 0; column < 2 && i + column < colors.length; column++) {
                CodeLoveAccent accent = colors[i + column];
                boolean current = accent == selected;
                LinearLayout option = new LinearLayout(activity);
                option.setGravity(Gravity.CENTER);
                option.setOrientation(LinearLayout.VERTICAL);
                option.setPadding(dp(activity, 6), dp(activity, 10), dp(activity, 6), dp(activity, 10));
                option.setMinimumHeight(dp(activity, 78));
                GradientDrawable optionBackground = background(activity, Workspace.COLOR_FIELD, 12, true);
                if (current) optionBackground.setStroke(dp(activity, 2), Workspace.COLOR_FOLDER);
                option.setBackground(optionBackground);

                LinearLayout dot = new LinearLayout(activity);
                dot.setGravity(Gravity.CENTER);
                GradientDrawable fill = new GradientDrawable();
                fill.setShape(GradientDrawable.OVAL);
                fill.setColor(accent.color(Workspace.isLightTheme()));
                dot.setBackground(fill);
                if (current) {
                    dot.addView(new WorkspaceIconView(activity, WorkspaceIconView.CHECK,
                        Workspace.COLOR_ACCENT_TEXT), new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20)));
                }
                option.addView(dot, new LinearLayout.LayoutParams(dp(activity, 32), dp(activity, 32)));
                String name = activity.getString(accent.label);
                TextView colorName = label(activity, name, 13, Workspace.COLOR_TEXT);
                colorName.setGravity(Gravity.CENTER);
                colorName.setPadding(0, dp(activity, 6), 0, 0);
                option.addView(colorName);
                option.setContentDescription(name + (current ? activity.getString(R.string.cl_selected) : ""));
                option.setClickable(true);
                option.setFocusable(true);
                option.setOnClickListener(v -> {
                    dialog.dismiss();
                    onSelect.accept(accent);
                });
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1f);
                if (column == 1) params.leftMargin = dp(activity, 8);
                row.addView(option, params);
            }
        }
        TextView cancel = label(activity, activity.getString(R.string.cl_cancel), 13, Workspace.COLOR_MUTED);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(activity, 12), dp(activity, 10), dp(activity, 12), dp(activity, 10));
        cancel.setBackground(background(activity, Workspace.COLOR_FIELD, 10, false));
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(-2, -2);
        cancelParams.gravity = Gravity.END;
        panel.addView(cancel, cancelParams);
        cancel.setOnClickListener(v -> dialog.dismiss());

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(panel, new ScrollView.LayoutParams(-1, -2));
        dialog.setContentView(scroll);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
            int width = activity.getResources().getDisplayMetrics().widthPixels - dp(activity, 32);
            int height = activity.getResources().getDisplayMetrics().heightPixels - dp(activity, 32);
            dialog.getWindow().setLayout(Math.min(dp(activity, 360), width),
                Math.min(dp(activity, 420), height));
        }
    }

    private static TextView label(Activity activity, String value, int size, int color) {
        TextView text = new TextView(activity);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        return text;
    }

    private static GradientDrawable background(Activity activity, int color, int radius, boolean border) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(activity, radius));
        if (border) bg.setStroke(Math.max(1, dp(activity, 1)), Workspace.COLOR_BORDER);
        return bg;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
