// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** User-selected text documents only. Never replace a named palette on import. */
final class PixelPaletteTransfer {
    private static final int OPEN = 710, SAVE = 711;
    private final PixelEditorActivity host;
    private String exportText;
    private List<Integer> pending;
    private PixelPalettePanel panel;

    PixelPaletteTransfer(PixelEditorActivity host, Bundle state) {
        this.host = host;
        if (state != null) exportText = state.getString("palette_export");
    }

    void saveState(Bundle state) { state.putString("palette_export", exportText); }

    void attach(PixelPalettePanel panel) {
        this.panel = panel;
        if (pending != null) {
            panel.prompt(null, pending);
            pending = null;
        }
    }

    void open() {
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"), OPEN);
    }

    void save(String name, String text) {
        exportText = text;
        String safe = name.replace('/', '_').replace('\\', '_');
        launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, safe + ".txt"), SAVE);
    }

    private void launch(Intent intent, int request) {
        try {
            host.startActivityForResult(intent.addCategory(Intent.CATEGORY_OPENABLE), request);
        } catch (android.content.ActivityNotFoundException | SecurityException unavailable) {
            exportText = null;
            CodeLoveNotice.error(host, R.string.px_transfer_error);
        }
    }

    void result(int request, int status, Intent data) {
        if (request != OPEN && request != SAVE) return;
        String text = exportText;
        exportText = null;
        if (status != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) {
            CodeLoveNotice.error(host, R.string.px_transfer_error);
            return;
        }
        new Thread(() -> {
            try {
                if (request == SAVE) {
                    if (text == null) throw new IOException("Missing palette");
                    try (OutputStream out = host.getContentResolver().openOutputStream(uri, "wt")) {
                        if (out == null) throw new IOException("Cannot write palette");
                        out.write(text.getBytes(StandardCharsets.UTF_8));
                    }
                    host.runOnUiThread(() -> CodeLoveNotice.success(host, R.string.px_exported));
                } else {
                    List<Integer> colors = read(uri);
                    host.runOnUiThread(() -> {
                        if (host.isFinishing() || host.isDestroyed()) return;
                        if (panel == null) pending = colors;
                        else panel.prompt(null, colors);
                    });
                }
            } catch (IOException | RuntimeException error) {
                host.runOnUiThread(() -> CodeLoveNotice.error(host, request == OPEN
                        ? R.string.px_invalid_palette : R.string.px_transfer_error));
            }
        }, "CodeLove-PaletteTransfer").start();
    }

    private List<Integer> read(Uri uri) throws IOException {
        try (InputStream input = host.getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Cannot read palette");
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int count; (count = input.read(buffer)) != -1;) {
                if (bytes.size() + count > 16384) throw new IOException("Palette too large");
                bytes.write(buffer, 0, count);
            }
            List<Integer> colors = PixelPalette.decode(bytes.toString("UTF-8"));
            if (colors.isEmpty()) throw new IOException("Empty palette");
            return colors;
        }
    }
}
