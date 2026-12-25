// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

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

    /** Display path for a validated folder. The picker renders the volume separately. */
    static List<File> breadcrumbs(File volume, File folder) {
        if (!inside(volume, folder)) return Collections.emptyList();
        List<File> parts = new ArrayList<>();
        for (File part = folder; !part.equals(volume); part = part.getParentFile()) {
            parts.add(part);
        }
        Collections.reverse(parts);
        return parts;
    }

    static final class PickerEntry {
        final File file;
        final boolean directory;

        PickerEntry(File file, boolean directory) {
            this.file = file;
            this.directory = directory;
        }
    }

    static List<PickerEntry> pickerEntries(File volume, File folder) throws IOException {
        if (!allowed(volume, folder)) throw new IOException("Folder unavailable");
        File[] children = folder.listFiles();
        if (children == null) throw new IOException("Cannot list folder");
        List<PickerEntry> entries = new ArrayList<>();
        for (File child : children) {
            if (".codelove".equals(child.getName()) || !allowed(volume, child)) continue;
            boolean directory = child.isDirectory();
            if (directory || child.isFile()) entries.add(new PickerEntry(child, directory));
        }
        entries.sort(Comparator.comparing((PickerEntry item) -> !item.directory)
                .thenComparing(item -> item.file.getName(), String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    static boolean selectable(File volume, File folder) throws IOException {
        return !folder.equals(volume) && !folder.equals(new File(volume, "Android")) && allowed(volume, folder);
    }

    /** Physical IDs are valid during a mount, not a permanent folder registration. */
    static boolean canRestoreRegistration(String savedIdentity, String currentIdentity,
            String savedVolume, String currentVolume, int savedBoot, int currentBoot) {
        if (savedVolume != null && !savedVolume.equals(currentVolume)) return false;
        if (savedIdentity.equals(currentIdentity)) return true;
        return savedVolume != null && savedVolume.equals(currentVolume)
                && savedBoot >= 0 && currentBoot > savedBoot;
    }

    static boolean relativeDocumentPath(String path) {
        if (path == null || path.isEmpty() || path.startsWith("/") || path.indexOf('\\') >= 0) return false;
        for (String segment : path.split("/", -1))
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) return false;
        return true;
    }
}
