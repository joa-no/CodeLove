// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

final class RuntimeConfig {
    private RuntimeConfig() {}

    static boolean hasContent(File file) {
        if (!file.isFile()) return false;
        try (InputStream input = new FileInputStream(file)) {
            return hasContent(input);
        } catch (IOException unreadable) {
            return true;
        }
    }

    static boolean hasContent(InputStream input) throws IOException {
        // Bound startup work even for compressed files with long blank prefixes.
        BufferedInputStream reader = new BufferedInputStream(input, 4096);
        int c = reader.read();
        if (c == 0xef) {
            if (reader.read() != 0xbb || reader.read() != 0xbf) return true;
            c = reader.read();
        }
        for (int i = 0; i < 4096 && c != -1; i++) {
            if (c != ' ' && (c < 9 || c > 13)) return true;
            c = reader.read();
        }
        return c != -1;
    }
}
