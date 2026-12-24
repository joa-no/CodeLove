// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * SAF import destination inspection and transitional restoration of old projects.
 * New workspace selections are registered by LocalProjectManager.
 */
final class SafProjectManager {
    private static final String PREFS_NAME = "codelove_saf";
    private static final String KEY_PROJECTS = "projects";

    static final class ProjectSelection {
        final String documentId;
        final String displayName;
        final String error;

        private ProjectSelection(String documentId, String displayName, String error) {
            this.documentId = documentId;
            this.displayName = displayName;
            this.error = error;
        }

        static ProjectSelection valid(String id, String name) {
            return new ProjectSelection(id, name, null);
        }

        static ProjectSelection invalid(String message) {
            return new ProjectSelection(null, null, message);
        }

        boolean isValid() {
            return error == null && documentId != null;
        }
    }

    static final class RegisteredProject {
        final Uri treeUri;
        final String documentId;
        final String displayName;

        RegisteredProject(Uri treeUri, String documentId, String displayName) {
            this.treeUri = treeUri;
            this.documentId = documentId;
            this.displayName = displayName;
        }
    }

    private SafProjectManager() {
    }

    static ProjectSelection inspectProject(Context context, Uri treeUri) {
        if (treeUri == null || !"content".equals(treeUri.getScheme())) {
            return ProjectSelection.invalid(context.getString(R.string.cl_saf_invalid));
        }

        try {
            // A pasta escolhida pelo usuario e sempre a raiz do workspace.
            // Nunca substituimos silenciosamente essa escolha por uma subpasta
            // que contenha main.lua: isso esconderia niveis da arvore SAF.
            String rootId = DocumentsContract.getTreeDocumentId(treeUri);
            if (rootId == null || rootId.isEmpty()) {
                return ProjectSelection.invalid(context.getString(R.string.cl_saf_identify));
            }

            String name = queryDisplayName(context, treeUri, rootId);
            return ProjectSelection.valid(rootId,
                name == null ? context.getString(R.string.cl_fallback_project) : name);
        } catch (SecurityException e) {
            return ProjectSelection.invalid(
                context.getString(R.string.cl_saf_access));
        } catch (Exception e) {
            return ProjectSelection.invalid(
                context.getString(R.string.cl_saf_identify_retry));
        }
    }

    private static String queryDisplayName(Context context, Uri treeUri, String documentId) {
        Cursor cursor = null;
        try {
            Uri documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId);
            cursor = context.getContentResolver().query(documentUri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) {
                    String name = cursor.getString(column);
                    if (name != null && !name.trim().isEmpty()) return name;
                }
            }
        } finally {
            if (cursor != null) cursor.close();
        }
        return null;
    }

    /** Accept a renewed grant only for the already registered legacy tree. */
    static boolean reauthorizeLegacy(Context context, Uri tree, int flags) {
        List<RegisteredProject> old = getRegisteredProjects(context);
        if (tree == null || old.isEmpty() || !old.get(0).treeUri.equals(tree)) return false;
        if (hasPersistedReadWritePermission(context, tree)) return true;
        int required = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        if ((flags & required) != required) return false;
        try {
            context.getContentResolver().takePersistableUriPermission(tree, required);
            return hasPersistedReadWritePermission(context, tree);
        } catch (SecurityException e) {
            return false;
        }
    }

    static void clearRegistration(Context context) {
        List<RegisteredProject> old = getRegisteredProjects(context);
        if (!context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().remove(KEY_PROJECTS).commit()) {
            android.util.Log.w("CodeLove", "Could not remove legacy project registration");
            return;
        }
        int required = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
        for (RegisteredProject project : old) releasePermission(context, project.treeUri, required);
    }

    static List<RegisteredProject> getRegisteredProjects(Context context) {
        ArrayList<RegisteredProject> result = new ArrayList<RegisteredProject>();
        try {
            JSONArray projects = new JSONArray(
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_PROJECTS, "[]"));

            // Existe somente um projeto externo ativo: a selecao mais recente.
            JSONObject item = projects.optJSONObject(projects.length() - 1);
            if (item != null) {
                String uri = item.optString("uri", "");
                String documentId = item.optString("projectDocumentId", "");
                String name = item.optString("name", context.getString(R.string.cl_fallback_project));
                if (!uri.isEmpty() && !documentId.isEmpty()) {
                    Uri treeUri = Uri.parse(uri);
                    // The saved selection and its current access are separate.
                    // The workspace checks the grant and actual directory before restoring.
                    result.add(new RegisteredProject(treeUri, documentId, name));
                }
            }
        } catch (Exception e) {
            android.util.Log.e("CodeLove",
                "Nao foi possivel ler os projetos SAF registrados", e);
        }
        return result;
    }

    private static void releasePermission(Context context, Uri treeUri, int flags) {
        try {
            context.getContentResolver().releasePersistableUriPermission(treeUri, flags);
        } catch (SecurityException ignored) {
        }
    }

    static boolean hasPersistedReadWritePermission(Context context, Uri treeUri) {
        List<android.content.UriPermission> permissions =
            context.getContentResolver().getPersistedUriPermissions();
        for (android.content.UriPermission permission : permissions) {
            if (treeUri.equals(permission.getUri())
                && permission.isReadPermission() && permission.isWritePermission()) {
                return true;
            }
        }
        return false;
    }

}
