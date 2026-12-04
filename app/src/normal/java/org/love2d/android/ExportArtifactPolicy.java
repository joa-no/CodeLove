package org.love2d.android;

import java.util.Locale;

/** A per-export, explicit policy; never changes source files. */
final class ExportArtifactPolicy {
    private ExportArtifactPolicy() {}

    static boolean skip(String name, boolean directory, boolean includeAndroidArtifacts) {
        if (directory || includeAndroidArtifacts) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".apk") || lower.endsWith(".aab");
    }
}
