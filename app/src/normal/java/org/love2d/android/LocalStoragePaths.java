// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.File;
import java.io.IOException;

/** Pure path rules used by the picker, import mapping and local file access. */
final class LocalStoragePaths {
    private LocalStoragePaths() {}

    static boolean inside(File parent, File file) {
        return parent.equals(file) || file.getPath().startsWith(parent.getPath() + File.separator);
    }

    static boolean canonicalInside(File parent, File file) throws IOException {
        File canonical = file.getCanonicalFile();
        return canonical.equals(file.getAbsoluteFile()) && inside(parent, canonical);
    }

    static boolean allowed(File volume, File file) throws IOException {
        if (!canonicalInside(volume, file)) return false;
        File android = new File(volume, "Android");
        return !inside(new File(android, "data"), file) && !inside(new File(android, "obb"), file);
    }

    static boolean selectable(File volume, File folder) throws IOException {
        return !folder.equals(volume) && !folder.equals(new File(volume, "Android")) && allowed(volume, folder);
    }

    static boolean relativeDocumentPath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.indexOf('\\') >= 0) return false;
        for (String segment : path.split("/", -1))
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) return false;
        return true;
    }
}
