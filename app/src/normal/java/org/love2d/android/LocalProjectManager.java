// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.io.IOException;

/** Stores exactly one selected local folder and its filesystem identity. */
final class LocalProjectManager {
    private static final String PREFS = "codelove_local_project";

    private LocalProjectManager() {}

    static final class Selection {
        final File folder;
        final String identity;

        Selection(File folder, String identity) {
            this.folder = folder;
            this.identity = identity;
        }
    }

    static Selection saved(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String path = prefs.getString("path", null);
        String identity = prefs.getString("identity", null);
        return path == null || identity == null ? null : new Selection(new File(path), identity);
    }

    static boolean register(Context context, ProjectStorage storage) {
        if (!storage.isLocal()) throw new IllegalArgumentException("Local project required");
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString("path", storage.getRoot().getAbsolutePath())
                .putString("identity", storage.rootIdentity()).commit();
    }

    static ProjectStorage restore(Context context, Selection selection) throws IOException {
        ProjectStorage storage = ProjectStorage.local(context, selection.folder);
        if (!storage.rootIdentity().equals(selection.identity))
            throw new IOException("Saved folder identity changed");
        return storage;
    }
}
