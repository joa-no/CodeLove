// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Dialog-local draft. Channel order is RGBA, while the hexadecimal field uses Android ARGB. */
final class PixelColorControls {
    private static final int[] SHIFTS = {16, 8, 0, 24};
    private final SeekBar[] bars = new SeekBar[4];
    private final TextView[] values = new TextView[4];
    private final GradientDrawable[] tracks = new GradientDrawable[4];
    private final GradientDrawable preview = new GradientDrawable();
    private int draft;

    int color() { return draft; }

    PixelColorControls(PixelEditorActivity host, LinearLayout panel, EditText input, int initial) {
        Bitmap checker = checkerboard(host);
        View sample = sampleView(host, checker, preview, 8);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, host.dp(32));
        space.setMargins(0, host.dp(6), 0, host.dp(10));
        panel.addView(sample, 0, space);

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                int c = Color.argb(bars[3].getProgress(), bars[0].getProgress(),
                        bars[1].getProgress(), bars[2].getProgress());
                input.setText(PixelPalette.format(c));
            }
        };
        for (int i = 0; i < bars.length; i++) {
            LinearLayout row = new LinearLayout(host);
            row.setGravity(Gravity.CENTER_VERTICAL);
            String channel = "RGBA".substring(i, i + 1);
            TextView label = CodeLoveModal.text(host, channel, 14, Workspace.COLOR_TEXT);
            label.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(label, host.dp(22), -2);

            GradientDrawable track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{Color.BLACK, Color.WHITE});
            track.setCornerRadius(host.dp(4));
            LayerDrawable layers = i == 3 ? overChecker(host, checker, track)
                    : new LayerDrawable(new Drawable[]{track});
            for (int j = 0; j < layers.getNumberOfLayers(); j++) {
                layers.setLayerInset(j, host.dp(12), 0, host.dp(12), 0);
                layers.setLayerHeight(j, host.dp(8));
                layers.setLayerGravity(j, Gravity.FILL_HORIZONTAL | Gravity.CENTER_VERTICAL);
            }
            SeekBar bar = new SeekBar(host);
            bars[i] = bar;
            bar.setContentDescription(channel);
            bar.setMax(255);
            // Keep the gradient independent of SeekBar progress tinting and drawable mutation.
            bar.setProgressDrawable(new ColorDrawable(Color.TRANSPARENT));
            bar.setBackground(layers);
            tracks[i] = (GradientDrawable) layers.getDrawable(layers.getNumberOfLayers() - 1);
            bar.setThumbTintList(null);
            bar.setSplitTrack(false);
            GradientDrawable thumb = new GradientDrawable();
            thumb.setShape(GradientDrawable.OVAL);
            thumb.setSize(host.dp(20), host.dp(20));
            thumb.setStroke(host.dp(2), 0xff323642);
            thumb.setColor(Color.WHITE);
            bar.setThumb(thumb);
            bar.setThumbOffset(host.dp(10));
            bar.setPadding(host.dp(12), 0, host.dp(12), 0);
            bar.setOnSeekBarChangeListener(listener);
            row.addView(bar, new LinearLayout.LayoutParams(0, host.dp(48), 1));
            values[i] = CodeLoveModal.text(host, "", 14, Workspace.COLOR_TEXT);
            values[i].setGravity(Gravity.END);
            values[i].setMinEms(3);
            row.addView(values[i], -2, -2);
            panel.addView(row, -1, -2);
        }

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                String code = s.toString();
                if (!code.matches("#?[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) {
                    input.setError(host.getString(R.string.px_hex));
                    return;
                }
                input.setError(null);
                update(Color.parseColor(code.startsWith("#") ? code : "#" + code));
            }
        });
        update(initial);
    }

    private static Bitmap checkerboard(PixelEditorActivity host) {
        int tile = host.dp(5);
        Bitmap checker = Bitmap.createBitmap(tile * 2, tile * 2, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(checker);
        canvas.drawColor(0xffeeeeee);
        Paint ink = new Paint();
        ink.setColor(0xffaaaaaa);
        canvas.drawRect(0, 0, tile, tile, ink);
        canvas.drawRect(tile, tile, tile * 2, tile * 2, ink);
        return checker;
    }

    static View swatch(PixelEditorActivity host, int color) {
        return sampleView(host, checkerboard(host), new ColorDrawable(color), 6);
    }

    private static View sampleView(PixelEditorActivity host, Bitmap checker, Drawable paint, int radius) {
        View sample = new View(host);
        sample.setBackground(overChecker(host, checker, paint));
        sample.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), host.dp(radius));
            }
        });
        sample.setClipToOutline(true);
        return sample;
    }

    private static LayerDrawable overChecker(PixelEditorActivity host, Bitmap checker, Drawable top) {
        BitmapDrawable base = new BitmapDrawable(host.getResources(), checker);
        base.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        return new LayerDrawable(new Drawable[]{base, top});
    }

    private void update(int color) {
        draft = color;
        preview.setColor(color);
        for (int i = 0; i < bars.length; i++) {
            int shift = SHIFTS[i];
            int value = (color >>> shift) & 255;
            bars[i].setProgress(value);
            values[i].setText(String.valueOf(value));
            // Keep RGB visible even at zero opacity. Alpha alone fades over the checkerboard.
            int mask = 255 << shift;
            int start = (color | 0xff000000) & ~mask;
            tracks[i].setColors(new int[]{start, start | mask});
        }
    }
}
