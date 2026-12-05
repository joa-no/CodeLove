// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.util.Locale;

/** A per-export, explicit policy; never changes source files. */
final class ExportArtifactPolicy {
    private ExportArtifactPolicy() {}

    /** The root editor metadata folder is not a game asset. */
    static boolean editorMetadata(String name, boolean directory, int depth) {
        return depth == 0 && directory && ".codelove".equals(name);
    }

    static boolean skip(String name, boolean directory, boolean includeAndroidArtifacts) {
        if (directory || includeAndroidArtifacts) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apk") || lower.endsWith(".aab");
    }
}
