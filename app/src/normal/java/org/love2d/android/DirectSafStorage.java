// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Acesso direto a um projeto escolhido pelo SAF.
 *
 * Os File retornados por esta classe sao apenas identificadores estaveis para a
 * interface do CodeLove. Eles NAO representam uma copia do projeto no disco.
 * O conteudo real permanece no DocumentsProvider e e acessado pelo ContentResolver.
 */
final class DirectSafStorage implements CodeEditor.Storage {
    static final class Entry {
        final File file;
        final Uri uri;
        final String documentId;
        final boolean directory;
        final String name;
        final String mimeType;
        long size = -1, modified = -1;

        Entry(File file, Uri uri, String documentId, boolean directory,
              String name, String mimeType) {
            this.file = file;
            this.uri = uri;
            this.documentId = documentId;
            this.directory = directory;
            this.name = name;
            this.mimeType = mimeType;
        }
    }

    private static final int MAX_DEPTH = 32;
    private static final int MAX_ENTRIES = 10000;
    private static final long MAX_EDITOR_TEXT_BYTES = EditorRecoveryStore.MAX_BYTES;

    private final Context context;
    private final EditorRecoveryStore recovery;
    private final ContentResolver resolver;
    private final Uri treeUri;
    private final String rootDocumentId;
    private final String displayName;
    private final File syntheticRoot;
    private final Map<String, String> snapshotVersions = new HashMap<>();
    private final Map<String, Uri> uriByPath = new HashMap<String, Uri>();
    private final Map<String, String> idByPath = new HashMap<String, String>();
    private final Map<String, Boolean> dirByPath = new HashMap<String, Boolean>();

    DirectSafStorage(Context context, Uri treeUri, String rootDocumentId, String displayName) {
        this.context = context.getApplicationContext();
        this.resolver = this.context.getContentResolver();
        this.recovery = new EditorRecoveryStore(new File(this.context.getNoBackupFilesDir(), EditorRecoveryStore.DIRECTORY));
        this.treeUri = treeUri;
        this.rootDocumentId = rootDocumentId;
        this.displayName = displayName == null || displayName.trim().isEmpty()
            ? "Projeto" : displayName.trim();

        String key = sha1(treeUri.toString() + "#" + rootDocumentId);
        String safeName = this.displayName.replaceAll("[\\/:*?\"<>|]", "_");
        if (safeName.isEmpty()) safeName = "Projeto";
        this.syntheticRoot = new File(new File(this.context.getCacheDir(),
            ".codelove-direct"), key + File.separator + safeName);

        Uri rootUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocumentId);
        remember(syntheticRoot, rootUri, rootDocumentId, true);
    }

    File getRoot() {
        return syntheticRoot;
    }

    String getDisplayName() {
        return displayName;
    }

    synchronized boolean contains(File file) {
        if (file == null) return false;
        String root = syntheticRoot.getAbsolutePath();
        String path = file.getAbsolutePath();
        return path.equals(root) || path.startsWith(root + File.separator);
    }

    synchronized boolean isKnown(File file) {
        return file != null && uriByPath.containsKey(file.getAbsolutePath());
    }

    synchronized boolean isDirectory(File file) {
        Boolean value = file == null ? null : dirByPath.get(file.getAbsolutePath());
        return value != null && value;
    }

    // Rescan ancestors so a collapsed folder cannot hide a deletion.
    synchronized File resolveOpenDocument(File file) throws IOException {
        if (!contains(file) || file.equals(syntheticRoot)) return null;
        String previousId = idByPath.get(file.getAbsolutePath());
        File parent = file.getParentFile();
        if (!parent.equals(syntheticRoot)) {
            File resolvedParent = resolveOpenDocument(parent);
            if (resolvedParent == null || !resolvedParent.equals(parent)) return null;
        }
        for (Entry entry : list(parent)) {
            if (entry.file.equals(file)) return entry.file;
        }
        if (previousId != null) {
            for (Map.Entry<String, String> entry : idByPath.entrySet()) {
                if (previousId.equals(entry.getValue())) return new File(entry.getKey());
            }
        }
        return null;
    }

    synchronized boolean isFile(File file) {
        Boolean value = file == null ? null : dirByPath.get(file.getAbsolutePath());
        return value != null && !value;
    }

    String recoveryProject() {
        return treeUri.toString() + "#" + rootDocumentId;
    }

    boolean matchesProject(Uri uri, String documentId) {
        return treeUri.equals(uri) && rootDocumentId.equals(documentId);
    }

    synchronized EditorRecoveryStore.Target recoveryTarget(File file) throws IOException {
        if (!contains(file) || file.equals(syntheticRoot)) throw new IOException("Invalid recovery document");
        return new EditorRecoveryStore.Target(recoveryProject(), requireDocumentId(file),
                file.getAbsolutePath().substring(syntheticRoot.getAbsolutePath().length() + 1));
    }

    /** Compare the confirmed bytes in the same write path that publishes the journal. */
    synchronized boolean writeTextChecked(File file, EditorRecoveryStore.Target expected,
            String current, String replacement) throws IOException {
        if (expected == null || current == null || !file.equals(resolveRecoveryTarget(expected)))
            throw new IOException("SAF document changed before save");
        return writeText(file, replacement, expected, EditorTextCodec.encode(current));
    }

    /** Resolve a recovery record by its recorded path AND SAF document identity. */
    synchronized File resolveRecoveryTarget(EditorRecoveryStore.Target target) throws IOException {
        return resolveTarget(target, false);
    }

    /** Explorer selections retain the identity seen at selection time, including directories. */
    synchronized String explorerDocumentId(File file) throws IOException {
        if (!contains(file)) throw new IOException("Document outside project");
        return requireDocumentId(file);
    }

    synchronized void verifyExplorerDocument(File file, String documentId, boolean directory) throws IOException {
        if (documentId == null || !contains(file)) throw new IOException("Invalid explorer document");
        if (file.equals(syntheticRoot)) {
            if (!directory || !rootDocumentId.equals(documentId))
                throw new IOException("Project identity changed");
            list(syntheticRoot);
            return;
        }
        EditorRecoveryStore.Target target = new EditorRecoveryStore.Target(recoveryProject(), documentId,
                file.getAbsolutePath().substring(syntheticRoot.getAbsolutePath().length() + 1));
        if (!file.equals(resolveTarget(target, directory)))
            throw new IOException("Explorer document changed");
    }

    private File resolveTarget(EditorRecoveryStore.Target target, boolean directory) throws IOException {
        if (!recoveryProject().equals(target.project)) throw new IOException("Recovery project mismatch");
        File folder = syntheticRoot;
        String[] parts = target.path.split("/", -1);
        for (int i = 0; i < parts.length; i++) {
            validateName(parts[i]);
            Entry found = null;
            for (Entry entry : list(folder)) {
                if (!parts[i].equals(entry.name)) continue;
                if (found != null) throw new IOException("Ambiguous recovery document path");
                found = entry;
            }
            boolean last = i == parts.length - 1;
            if (found == null || found.directory != (!last || directory))
                throw new IOException("Recovery document is unavailable");
            if (last) {
                if (!target.document.equals(found.documentId))
                    throw new IOException("Recovery document identity changed");
                return found.file;
            }
            folder = found.file;
        }
        throw new IOException("Invalid recovery path");
    }

    synchronized void inspectInterruptedWrite(File file) throws IOException {
        checkInterruptedSave(file);
    }

    /** Check journals independently of the current SAF directory listing.
     * A removed or renamed Lua may no longer be visited by the copy.
     * This exception is only used by Play/export to display the recorded path.
     */
    synchronized void requireNoPendingNodeSaves() throws IOException {
        for (EditorRecoveryStore.Target target : recovery.pendingNodeTargets(recoveryProject())) {
            EditorRecoveryStore.Record pair = recovery.load(EditorRecoveryStore.NODE_SAVE, target);
            if (pair != null) throw new InterruptedSaveException(pair, null);
        }
    }

    synchronized boolean hasPendingNodeSave(File source) throws IOException {
        return recovery.hasRecord(EditorRecoveryStore.NODE_SAVE, recoveryTarget(source))
                || hasPendingNodeSaveInside(source);
    }

    /** A recorded source or companion path remains protected even if its ID changed. */
    private boolean hasPendingNodeSaveInside(File file) throws IOException {
        if (!contains(file)) return false;
        for (EditorRecoveryStore.Target target : recovery.pendingNodeTargets(recoveryProject())) {
            EditorRecoveryStore.Record pair = recovery.load(EditorRecoveryStore.NODE_SAVE, target);
            if (pair == null) continue;
            if (containsPath(file, new File(syntheticRoot, pair.target.path))
                    || containsPath(file, new File(syntheticRoot, pair.companion.path))) return true;
        }
        return false;
    }

    private static boolean containsPath(File ancestor, File child) {
        return child.equals(ancestor)
                || child.getAbsolutePath().startsWith(ancestor.getAbsolutePath() + File.separator);
    }

    /** Publish both document identities and both versions before either write. */
    synchronized void prepareNodeSave(File source, EditorRecoveryStore.Target target, File sidecar,
            String current, String previousMetadata, String nextSource, String nextMetadata) throws IOException {
        EditorRecoveryStore.Target companion = recoveryTarget(sidecar);
        if (!source.equals(resolveRecoveryTarget(target)) || !sidecar.equals(resolveRecoveryTarget(companion))
                || !current.equals(readText(source, MAX_EDITOR_TEXT_BYTES))
                || !previousMetadata.equals(readText(sidecar, MAX_EDITOR_TEXT_BYTES)))
            throw new IOException("Node save pair changed");
        byte[] before = EditorTextCodec.encode(current), after = EditorTextCodec.encode(nextSource);
        byte[] oldGraph = EditorTextCodec.encode(previousMetadata), newGraph = EditorTextCodec.encode(nextMetadata);
        EditorRecoveryStore.Record pending = recovery.load(EditorRecoveryStore.NODE_SAVE, target);
        if (pending != null) {
            // A retry must complete the same transaction. Never replace its original recovery data.
            if (!companion.sameDocument(pending.companion) || !pending.matchesSavedContents(before)
                    || !pending.matchesCompanionContents(oldGraph) || !Arrays.equals(after, pending.after)
                    || !Arrays.equals(newGraph, pending.companionAfter))
                throw new IOException("Resolve the pending diagram save first");
            return;
        }
        if (hasPendingNodeSaveInside(source) || hasPendingNodeSaveInside(sidecar)
                || NodeGraphStore.obsoleteForSource(previousMetadata, current)
                || NodeGraphStore.obsoleteForSource(nextMetadata, nextSource))
            throw new IOException("Invalid Node save pair");
        recovery.write(EditorRecoveryStore.NODE_SAVE, new EditorRecoveryStore.Record(target, before, after,
                companion, oldGraph, newGraph));
    }

    /** Only remove the pair journal after both actual documents match the chosen state. */
    synchronized void finishNodeSave(EditorRecoveryStore.Target target, boolean intended) throws IOException {
        EditorRecoveryStore.Record pair = recovery.load(EditorRecoveryStore.NODE_SAVE, target);
        if (pair == null) throw new IOException("Missing Node save journal");
        File source = resolveRecoveryTarget(pair.target);
        File sidecar = resolveRecoveryTarget(pair.companion);
        String current = readText(source, MAX_EDITOR_TEXT_BYTES);
        String graph = readText(sidecar, MAX_EDITOR_TEXT_BYTES);
        if (current == null || graph == null
                || !Arrays.equals(EditorTextCodec.encode(current), intended ? pair.after : pair.before)
                || !Arrays.equals(EditorTextCodec.encode(graph), intended ? pair.companionAfter : pair.companionBefore))
            throw new IOException("Node save pair is not fully persisted");
        clearPairDraft(pair.target, pair.before, pair.after);
        clearPairDraft(pair.companion, pair.companionBefore, pair.companionAfter);
        recovery.delete(EditorRecoveryStore.NODE_SAVE, target);
    }

    private void clearPairDraft(EditorRecoveryStore.Target target, byte[] before, byte[] after) throws IOException {
        EditorRecoveryStore.Record draft = recovery.load(EditorRecoveryStore.DRAFT, target);
        if (draft != null && ((Arrays.equals(draft.before, before) && Arrays.equals(draft.after, after))
                || (Arrays.equals(draft.before, after) && Arrays.equals(draft.after, before))))
            recovery.clearDraft(target);
    }

    /** A retry can complete only the exact pair already confirmed by the user. */
    synchronized boolean completePendingNodeSave(EditorRecoveryStore.Target target,
            String source, String metadata) throws IOException {
        EditorRecoveryStore.Record pair = recovery.load(EditorRecoveryStore.NODE_SAVE, target);
        if (pair == null) return false;
        if (!pair.matchesIntendedPair(EditorTextCodec.encode(source), EditorTextCodec.encode(metadata)))
            throw new IOException("Resolve the pending diagram save before changing its contents");
        resolveNodeSave(target, true);
        return true;
    }

    /** Explicit recovery only; refuse any content outside the two recorded versions. */
    synchronized void resolveNodeSave(EditorRecoveryStore.Target target, boolean intended) throws IOException {
        EditorRecoveryStore.Record pair = recovery.load(EditorRecoveryStore.NODE_SAVE, target);
        if (pair == null) throw new IOException("Missing Node save journal");
        File source = resolveRecoveryTarget(pair.target);
        File sidecar = resolveRecoveryTarget(pair.companion);
        if (!sidecar.equals(nodeMetadata(source, false, false)))
            throw new IOException("Diagram path changed");
        String current = readText(source, MAX_EDITOR_TEXT_BYTES);
        String graph = readText(sidecar, MAX_EDITOR_TEXT_BYTES);
        if (current == null || graph == null || !pair.matchesSavedContents(EditorTextCodec.encode(current))
                || !pair.matchesCompanionContents(EditorTextCodec.encode(graph)))
            throw new IOException("Diagram recovery found unrelated contents");
        String desiredSource = EditorTextCodec.decode(intended ? pair.after : pair.before,
                (intended ? pair.after : pair.before).length);
        String desiredGraph = EditorTextCodec.decode(intended ? pair.companionAfter : pair.companionBefore,
                (intended ? pair.companionAfter : pair.companionBefore).length);
        if (!graph.equals(desiredGraph) && !writeTextChecked(sidecar, pair.companion, graph, desiredGraph))
            throw new IOException("Cannot recover diagram");
        if (!source.equals(resolveRecoveryTarget(pair.target))
                || !sidecar.equals(resolveRecoveryTarget(pair.companion))
                || !desiredGraph.equals(readText(sidecar, MAX_EDITOR_TEXT_BYTES))
                || (!current.equals(desiredSource) && !writeTextChecked(source, pair.target, current, desiredSource)))
            throw new IOException("Cannot recover Lua source");
        finishNodeSave(target, intended);
    }

    static final class InterruptedSaveException extends IOException {
        final EditorRecoveryStore.Record record;
        final byte[] observed;
        InterruptedSaveException(EditorRecoveryStore.Record record, byte[] observed) {
            super("Interrupted SAF save requires a recovery decision");
            this.record = record;
            this.observed = observed;
        }
    }

    private void checkInterruptedSave(File file) throws IOException {
        EditorRecoveryStore.Target target = recoveryTarget(file);
        EditorRecoveryStore.Record record = recovery.load(EditorRecoveryStore.SAVE, target);
        if (record == null) return;
        byte[] current = readDocumentBytes(requireUri(file));
        if (record.matchesSavedContents(current)) {
            if (Arrays.equals(current, record.before) && !Arrays.equals(record.before, record.after)
                    && recovery.load(EditorRecoveryStore.DRAFT, target) == null) {
                // A durable save record may be the only surviving edited text.
                recovery.write(EditorRecoveryStore.DRAFT, record);
            }
            recovery.delete(EditorRecoveryStore.SAVE, target);
            return;
        }
        throw new InterruptedSaveException(record, current);
    }

    synchronized void resolveInterruptedSave(File file, InterruptedSaveException expected,
                                            boolean restore) throws IOException {
        EditorRecoveryStore.Target target = recoveryTarget(file);
        EditorRecoveryStore.Record record = recovery.load(EditorRecoveryStore.SAVE, target);
        Uri uri = requireUri(file);
        if (record == null || !target.sameDocument(expected.record.target)
                || !Arrays.equals(record.before, expected.record.before)
                || !Arrays.equals(record.after, expected.record.after)
                || !Arrays.equals(readDocumentBytes(uri), expected.observed))
            throw new IOException("Recovery document changed; reopen before deciding");
        if (restore) {
            writeDocumentBytes(uri, record.before);
            if (!Arrays.equals(record.before, readDocumentBytes(uri)))
                throw new IOException("SAF did not confirm restored contents");
        }
        if (!Arrays.equals(record.before, record.after)
                && recovery.load(EditorRecoveryStore.DRAFT, target) == null) {
            recovery.write(EditorRecoveryStore.DRAFT, record);
        }
        recovery.delete(EditorRecoveryStore.SAVE, target);
        snapshotVersions.clear();
    }

    public synchronized String readText(File file, long maxBytes) throws IOException {
        checkInterruptedSave(file);
        Uri uri = requireUri(file);
        Cursor cursor = resolver.query(uri,
            new String[]{DocumentsContract.Document.COLUMN_SIZE}, null, null, null);
        try {
            if (cursor != null && cursor.moveToFirst()) {
                int sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE);
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) {
                    long size = cursor.getLong(sizeColumn);
                    if (size > maxBytes) throw new IOException("Arquivo grande demais.");
                }
            }
        } finally {
            if (cursor != null) cursor.close();
        }

        InputStream in = resolver.openInputStream(uri);
        if (in == null) throw new IOException("Nao foi possivel abrir o arquivo.");
        try {
            byte[] data = readAll(in, maxBytes);
            for (byte b : data) {
                if (b == 0) return null;
            }
            return EditorTextCodec.decode(data, data.length);
        } finally {
            in.close();
        }
    }

    /**
     * Grava DIRETAMENTE no documento SAF original. Antes de truncar, publica
     * um registro privado com os bytes anteriores e os pretendidos. Se o
     * processo morrer, o proximo acesso compara os bytes e pede uma decisao
     * explicita quando o resultado nao corresponde a nenhum dos dois.
     */
    public synchronized boolean writeText(File file, String text) {
        return writeText(file, text, null, null);
    }

    private boolean writeText(File file, String text, EditorRecoveryStore.Target expected,
                              byte[] confirmed) {
        if (file == null || text == null) return false;
        final byte[] replacement;
        try {
            replacement = EditorTextCodec.encode(text);
        } catch (EditorTextCodec.InvalidEncodingException error) {
            android.util.Log.w("CodeLove", "Invalid UTF-8 text", error);
            return false;
        }
        if (replacement.length > MAX_EDITOR_TEXT_BYTES) {
            android.util.Log.w("CodeLove", "Arquivo editado excede o limite SAF: " + file);
            return false;
        }

        for (java.util.Iterator<String> it = snapshotVersions.keySet().iterator(); it.hasNext();) {
            if (it.next().endsWith("\n" + file.getAbsolutePath())) it.remove();
        }
        final Uri uri;
        final byte[] original;
        final EditorRecoveryStore.Target target;
        try {
            checkInterruptedSave(file);
            uri = requireUri(file);
            target = recoveryTarget(file);
            // Never truncate unless the previous content is durably staged.
            original = readDocumentBytes(uri);
            if (expected != null && (!expected.sameDocument(target) || !Arrays.equals(confirmed, original)))
                throw new IOException("SAF contents changed before journaling");
            recovery.write(EditorRecoveryStore.SAVE,
                    new EditorRecoveryStore.Record(target, original, replacement));
            try {
                if (!file.equals(resolveRecoveryTarget(target))
                        || !Arrays.equals(original, readDocumentBytes(uri)))
                    throw new IOException("SAF contents changed before truncation");
            } catch (IOException | RuntimeException verificationError) {
                // No write was attempted, even if the provider threw instead of
                // returning different bytes. Remove only this unused journal.
                try {
                    recovery.delete(EditorRecoveryStore.SAVE, target);
                } catch (IOException cleanupError) {
                    verificationError.addSuppressed(cleanupError);
                }
                throw verificationError;
            }
        } catch (Exception e) {
            android.util.Log.w("CodeLove", "Falha ao proteger arquivo SAF antes do Save: "
                + file, e);
            return false;
        }

        try {
            writeDocumentBytes(uri, replacement);
            if (!Arrays.equals(replacement, readDocumentBytes(uri))) {
                throw new IOException("O provedor SAF nao confirmou o conteudo salvo.");
            }
            try {
                recovery.delete(EditorRecoveryStore.SAVE, target);
            } catch (IOException cleanupError) {
                // Verified saved bytes take precedence; the next read will reconcile.
                android.util.Log.w("CodeLove", "Could not clear verified save record", cleanupError);
            }
            return true;
        } catch (Exception writeError) {
            android.util.Log.w("CodeLove", "Falha ao salvar arquivo SAF: " + file,
                writeError);
            // A partial write and a concurrent external edit cannot reliably
            // be distinguished through SAF. Never overwrite unknown bytes here.
            // Reuse the normal journal reconciliation for known contents only.
            try {
                if (!file.equals(resolveRecoveryTarget(target)))
                    throw new IOException("SAF document changed after write failure");
                checkInterruptedSave(file);
            } catch (IOException | RuntimeException recoveryError) {
                android.util.Log.w("CodeLove", "Save recovery retained for explicit review", recoveryError);
            }
            // Keep the editor dirty until the user retries a verified save.
            return false;
        }
    }

    private byte[] readDocumentBytes(Uri uri) throws IOException {
        InputStream in = resolver.openInputStream(uri);
        if (in == null) throw new IOException("O provedor SAF nao abriu o documento para leitura.");
        try (InputStream opened = in) {
            return readAll(opened, MAX_EDITOR_TEXT_BYTES);
        }
    }

    private void writeDocumentBytes(Uri uri, byte[] bytes) throws IOException {
        OutputStream out = resolver.openOutputStream(uri, "wt");
        if (out == null) {
            throw new IOException("O provedor SAF nao abriu o documento para escrita.");
        }
        // O fechamento e parte da transacao do provedor; excecoes ao fechar
        // tambem precisam ser tratadas como falha de salvamento.
        try (OutputStream opened = out) {
            opened.write(bytes);
            opened.flush();
        }
    }

    synchronized List<Entry> list(File directory) throws IOException {
        // DocumentsProvider may throw unchecked exceptions when a persisted
        // tree grant still exists but the granted folder was moved or removed.
        // Expose these access failures through the existing checked I/O contract.
        try {
            return listDocuments(directory);
        } catch (IllegalArgumentException | SecurityException | IllegalStateException e) {
            throw new IOException("Cannot access SAF directory", e);
        }
    }

    private List<Entry> listDocuments(File directory) throws IOException {
        requireUri(directory);
        String dirId = requireDocumentId(directory);
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirId);
        Cursor cursor = resolver.query(childrenUri,
            new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            }, null, null, null);
        if (cursor == null) throw new IOException("O Android nao conseguiu listar essa pasta.");

        ArrayList<Entry> result = new ArrayList<Entry>();
        try {
            int idColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int mimeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE);
            if (idColumn < 0 || nameColumn < 0 || mimeColumn < 0) {
                throw new IOException("O provedor nao informou os dados necessarios.");
            }

            while (cursor.moveToNext()) {
                String id = cursor.getString(idColumn);
                String name = cursor.getString(nameColumn);
                String mime = cursor.getString(mimeColumn);
                if (id == null || name == null || name.isEmpty()) continue;

                boolean dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
                File child = new File(directory, name);
                Uri childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id);
                Entry entry = new Entry(child, childUri, id, dir, name, mime);
                int sizeColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE);
                int modifiedColumn = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED);
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) entry.size = cursor.getLong(sizeColumn);
                if (modifiedColumn >= 0 && !cursor.isNull(modifiedColumn)) entry.modified = cursor.getLong(modifiedColumn);
                result.add(entry);
            }
        } finally {
            cursor.close();
        }

        // Reconcilia o cache de identificadores com o estado atual do provider.
        // Novos itens entram; removidos ou substituidos perdem os mapeamentos
        // antigos, inclusive os descendentes de pastas que mudaram de identidade.
        reconcileChildren(directory, result);

        Collections.sort(result, new Comparator<Entry>() {
            @Override public int compare(Entry a, Entry b) {
                if (a.directory != b.directory) return a.directory ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        return result;
    }

    synchronized Entry createFile(File parent, String name) throws IOException {
        validateName(name);
        Uri parentUri = requireUri(parent);
        Uri created = DocumentsContract.createDocument(resolver, parentUri,
            mimeFor(name), name);
        if (created == null) throw new IOException("O provedor recusou a criacao do arquivo.");
        String id = DocumentsContract.getDocumentId(created);
        File file = new File(parent, name);
        remember(file, created, id, false);
        return new Entry(file, created, id, false, name, mimeFor(name));
    }

    /** A new visual Lua starts with a valid empty companion, never an existing source. */
    synchronized Entry createNodeFile(File parent, String name) throws IOException {
        validateName(name);
        File source = new File(parent, name);
        if (!isLua(source)) throw new IOException("Node source must be Lua");
        for (Entry entry : list(parent))
            if (name.equals(entry.name)) throw new IOException("Source already exists");
        if (nodeMetadata(source, false, false) != null)
            throw new IOException("Existing companion at new source path");
        Entry created = createFile(parent, name);
        boolean verified = false;
        for (Entry entry : list(parent))
            if (name.equals(entry.name) && !entry.directory
                    && created.documentId.equals(entry.documentId)) verified = true;
        if (!verified) throw new IOException("Provider changed source name");
        EditorRecoveryStore.Target target = recoveryTarget(source);
        if (!"".equals(readText(source, MAX_EDITOR_TEXT_BYTES)))
            throw new IOException("New Lua is not empty");
        try {
            if (nodeMetadata(source, false, false) != null)
                throw new IOException("Companion appeared during source creation");
            File metadata = nodeMetadata(source, false, true);
            if (metadata == null || !"".equals(readText(metadata, MAX_EDITOR_TEXT_BYTES))
                    || !source.equals(resolveRecoveryTarget(target))
                    || !"".equals(readText(source, MAX_EDITOR_TEXT_BYTES))
                    || !writeText(metadata, NodeGraphStore.encode(new NodeGraph())))
                throw new IOException("Cannot initialize diagram");
            return created;
        } catch (IOException | RuntimeException error) {
            // Leave the actual Lua intact; clear only a verified empty companion.
            // A pending interrupted save stays recoverable by the existing journal.
            try { reconcileNodeMetadata(source, target, readText(source, MAX_EDITOR_TEXT_BYTES)); }
            catch (IOException | RuntimeException cleanup) { error.addSuppressed(cleanup); }
            throw error;
        }
    }

    synchronized Entry createDirectory(File parent, String name) throws IOException {
        validateName(name);
        Uri parentUri = requireUri(parent);
        Uri created = DocumentsContract.createDocument(resolver, parentUri,
            DocumentsContract.Document.MIME_TYPE_DIR, name);
        if (created == null) throw new IOException("O provedor recusou a criacao da pasta.");
        String id = DocumentsContract.getDocumentId(created);
        File file = new File(parent, name);
        remember(file, created, id, true);
        return new Entry(file, created, id, true, name,
            DocumentsContract.Document.MIME_TYPE_DIR);
    }

    /** Resolve a project-relative companion, never an app-private copy of it. */
    synchronized File nodeMetadata(File source, boolean directory, boolean create) throws IOException {
        if (!contains(source) || source.equals(syntheticRoot)) return null;
        String path = source.getAbsolutePath().substring(syntheticRoot.getAbsolutePath().length() + 1);
        String[] parts = path.split("/", -1);
        if (parts.length == 0 || NodeGraphStore.DIRECTORY.equals(parts[0])) return null;
        File folder = nodeChild(syntheticRoot, NodeGraphStore.DIRECTORY, true, create);
        if (folder == null) return null;
        for (int i = 0; i < parts.length; i++) {
            validateName(parts[i]);
            boolean last = i == parts.length - 1;
            String name = last && !directory ? parts[i] + ".node" : parts[i];
            folder = nodeChild(folder, name, !last || directory, create);
            if (folder == null) return null;
        }
        return folder;
    }

    /** Read metadata without creating any project files. */
    synchronized String readNodeMetadata(File source) throws IOException {
        File metadata = nodeMetadata(source, false, false);
        if (metadata == null) return null;
        String raw = readText(metadata, MAX_EDITOR_TEXT_BYTES);
        if (raw == null) throw new IOException("Unreadable diagram");
        return raw.isEmpty() ? null : raw;
    }


    private boolean isLua(File source) {
        return contains(source) && !source.equals(syntheticRoot)
                && source.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".lua");
    }

    private void requireNoPendingRecovery(EditorRecoveryStore.Target target) throws IOException {
        if (target != null && (recovery.hasRecord(EditorRecoveryStore.SAVE, target)
                || recovery.hasRecord(EditorRecoveryStore.DRAFT, target)
                || recovery.hasRecord(EditorRecoveryStore.NODE_SAVE, target)))
            throw new IOException("Pending editor recovery");
    }

    /** Delete the verified companion only; never delete the Lua. */
    private void deleteObsoleteMetadata(File metadata, String expected) throws IOException {
        EditorRecoveryStore.Target target = recoveryTarget(metadata);
        if (hasPendingNodeSaveInside(metadata)) throw new IOException("Pending diagram recovery");
        requireNoPendingRecovery(target);
        if (!metadata.equals(resolveRecoveryTarget(target))
                || !expected.equals(readText(metadata, MAX_EDITOR_TEXT_BYTES)))
            throw new IOException("Diagram changed during reconciliation");
        requireNoPendingRecovery(target);
        if (!deleteDocument(metadata)) throw new IOException("Cannot remove obsolete diagram");
        pruneNodeDirectories(metadata.getParentFile());
    }

    private void pruneNodeDirectories(File folder) throws IOException {
        File metadataRoot = new File(syntheticRoot, NodeGraphStore.DIRECTORY);
        while (folder != null && (folder.equals(metadataRoot)
                || folder.getAbsolutePath().startsWith(metadataRoot.getAbsolutePath() + File.separator))) {
            if (!list(folder).isEmpty()) return;
            if (!deleteDocument(folder)) throw new IOException("Cannot remove empty Node metadata folder");
            if (folder.equals(metadataRoot)) return;
            folder = folder.getParentFile();
        }
    }

    /** Reconcile an unedited Lua/diagram pair using actual SAF documents. */
    synchronized String reconcileNodeMetadata(File source, EditorRecoveryStore.Target target,
            String current) throws IOException {
        if (!isLua(source) || current == null || target == null) return readNodeMetadata(source);
        if (hasPendingNodeSave(source))
            throw new IOException("Pending diagram save recovery");
        File metadata = nodeMetadata(source, false, false);
        if (metadata == null) return null;
        String raw = readText(metadata, MAX_EDITOR_TEXT_BYTES);
        if (raw == null) throw new IOException("Unreadable diagram");
        if (!raw.isEmpty() && !NodeGraphStore.obsoleteForSource(raw, current)) return raw;
        if (!source.equals(resolveRecoveryTarget(target))
                || !current.equals(readText(source, MAX_EDITOR_TEXT_BYTES)))
            throw new IOException("Lua changed during diagram reconciliation");
        requireNoPendingRecovery(target);
        deleteObsoleteMetadata(metadata, raw);
        return null;
    }

    /** A missing path must be confirmed by the provider, not inferred from a read error. */
    synchronized void removeMissingNodeMetadata(File source, EditorRecoveryStore.Target target)
            throws IOException {
        if (!isLua(source)) return;
        File resolved = resolveOpenDocument(source);
        if (resolved != null && isFile(resolved)) return;
        // A missing or renamed ancestor is ambiguous: preserve its companions.
        // The explicit in-app delete path already handles confirmed folder deletion.
        File parent = source.getParentFile();
        if (!parent.equals(syntheticRoot) && !parent.equals(resolveOpenDocument(parent))) return;
        requireNoPendingRecovery(target);
        File metadata = nodeMetadata(source, false, false);
        if (metadata == null) return;
        String raw = readText(metadata, MAX_EDITOR_TEXT_BYTES);
        if (raw == null) throw new IOException("Unreadable diagram");
        deleteObsoleteMetadata(metadata, raw);
    }

    /** Follow renames/moves recognized by the ordinary editor's document identity. */
    synchronized void reconcileMovedNodeMetadata(File oldSource, File source,
            EditorRecoveryStore.Target oldTarget, EditorRecoveryStore.Target target, String current)
            throws IOException {
        if (!isLua(oldSource) || oldSource.equals(source) || oldTarget == null
                || !oldTarget.sameDocument(target) || current == null) return;
        File metadata = nodeMetadata(oldSource, false, false);
        if (metadata == null) return;
        requireNoPendingRecovery(oldTarget);
        requireNoPendingRecovery(recoveryTarget(metadata));
        String raw = readText(metadata, MAX_EDITOR_TEXT_BYTES);
        if (raw == null || !source.equals(resolveRecoveryTarget(target))
                || !current.equals(readText(source, MAX_EDITOR_TEXT_BYTES)))
            throw new IOException("Source or diagram unavailable during rename");
        if (!isLua(source) || raw.isEmpty() || NodeGraphStore.obsoleteForSource(raw, current)) {
            deleteObsoleteMetadata(metadata, raw);
            return;
        }
        // Do not overwrite a separately existing companion at the destination.
        String destination = reconcileNodeMetadata(source, target, current);
        if (destination != null) {
            if (raw.equals(destination)) deleteObsoleteMetadata(metadata, raw);
            else throw new IOException("Different matching diagram already exists at destination");
            return;
        }
        File parent = source.getParentFile().equals(syntheticRoot)
                ? nodeChild(syntheticRoot, NodeGraphStore.DIRECTORY, true, true)
                : nodeMetadata(source.getParentFile(), true, true);
        if (parent == null) throw new IOException("Cannot prepare diagram destination");
        File oldParent = metadata.getParentFile();
        File moved = oldParent.equals(parent) ? metadata : moveDocument(metadata, parent);
        String name = source.getName() + ".node";
        try {
            if (!name.equals(moved.getName())) renameDocument(moved, name);
        } catch (IOException | RuntimeException error) {
            if (!oldParent.equals(parent)) try { moveDocument(moved, oldParent); }
            catch (IOException | RuntimeException rollback) { error.addSuppressed(rollback); }
            throw error;
        }
        if (!oldParent.equals(parent)) pruneNodeDirectories(oldParent);
    }

    /** Read-only, per-directory indicator lookup. Never creates or decodes diagrams. */
    synchronized java.util.Set<String> nodeDiagramNames(File sourceDirectory) {
        java.util.Set<String> names = new java.util.HashSet<>();
        if (!contains(sourceDirectory)) return names;
        try {
            File folder = sourceDirectory.equals(syntheticRoot)
                    ? nodeChild(syntheticRoot, NodeGraphStore.DIRECTORY, true, false)
                    : nodeMetadata(sourceDirectory, true, false);
            if (folder == null) return names;
            for (Entry entry : list(folder)) {
                if (entry.directory || entry.size == 0 || !entry.name.endsWith(".node")) continue;
                String sourceName = entry.name.substring(0, entry.name.length() - ".node".length());
                if (sourceName.toLowerCase(java.util.Locale.ROOT).endsWith(".lua")) names.add(sourceName);
            }
        } catch (IOException | RuntimeException error) {
            android.util.Log.w("CodeLove", "Cannot inspect Node diagram indicators", error);
        }
        return names;
    }

    private File nodeChild(File parent, String name, boolean directory, boolean create) throws IOException {
        Entry found = null;
        for (Entry entry : list(parent)) {
            if (!name.equals(entry.name)) continue;
            if (found != null || entry.directory != directory) throw new IOException("Conflicting Node metadata: " + name);
            found = entry;
        }
        if (found != null) return found.file;
        if (!create) return null;
        Entry made = directory ? createDirectory(parent, name) : createFile(parent, name);
        for (Entry entry : list(parent))
            if (name.equals(entry.name) && entry.directory == directory && made.documentId.equals(entry.documentId))
                return entry.file;
        throw new IOException("Provider changed Node metadata name");
    }

    synchronized boolean delete(File file) {
        return delete(file, null);
    }

    synchronized boolean delete(File file, Runnable onMetadataCleanupFailed) {
        File metadata = null;
        try {
            if (hasPendingNodeSaveInside(file)) throw new IOException("Pending diagram recovery");
            metadata = nodeMetadata(file, isDirectory(file), false);
        } catch (IOException | RuntimeException error) {
            android.util.Log.w("CodeLove", "Cannot inspect Node metadata before delete", error);
            return false;
        }
        if (!deleteDocument(file)) return false;
        if (metadata != null) {
            try {
                if (!deleteDocument(metadata)) throw new IOException("Cannot remove associated diagram");
                pruneNodeDirectories(metadata.getParentFile());
            } catch (IOException | RuntimeException error) {
                android.util.Log.w("CodeLove", "Source deleted; metadata cleanup failed", error);
                if (onMetadataCleanupFailed != null) onMetadataCleanupFailed.run();
            }
        }
        return true;
    }

    private boolean deleteDocument(File file) {
        try {
            Uri uri = requireUri(file);
            boolean ok = DocumentsContract.deleteDocument(resolver, uri);
            if (ok) {
                forgetRecursive(file);
            }
            return ok;
        } catch (Exception e) {
            android.util.Log.w("CodeLove", "Falha ao apagar documento SAF: " + file, e);
            return false;
        }
    }

    synchronized File rename(File target, String newName) throws IOException {
        validateName(newName);
        if (hasPendingNodeSaveInside(target)) throw new IOException("Pending diagram recovery");
        boolean directory = isDirectory(target);
        File metadata = nodeMetadata(target, directory, false);
        if (metadata == null) return renameDocument(target, newName);
        File destination = new File(target.getParentFile(), newName);
        if (nodeMetadata(destination, directory, false) != null)
            throw new IOException("Destination already has Node metadata");
        String oldName = metadata.getName();
        File renamed = renameDocument(metadata, directory ? newName : newName + ".node");
        try {
            return renameDocument(target, newName);
        } catch (IOException | RuntimeException error) {
            try { renameDocument(renamed, oldName); }
            catch (IOException | RuntimeException rollback) {
                error.addSuppressed(rollback);
                android.util.Log.e("CodeLove", "Could not restore renamed Node metadata", rollback);
            }
            throw error;
        }
    }

    private File renameDocument(File target, String newName) throws IOException {
        validateName(newName);
        Uri uri = requireUri(target);
        Uri renamed = DocumentsContract.renameDocument(resolver, uri, newName);
        if (renamed == null) throw new IOException("O provedor recusou a renomeacao.");
        File parent = target.getParentFile();
        File dest = new File(parent, newName);

        String oldPath = target.getAbsolutePath();
        String newPath = dest.getAbsolutePath();
        Boolean targetWasDirectory = dirByPath.get(oldPath);
        ArrayList<String> paths = new ArrayList<String>(uriByPath.keySet());
        for (String path : paths) {
            if (path.equals(oldPath)) {
                uriByPath.remove(path);
                idByPath.remove(path);
                dirByPath.remove(path);
            } else if (path.startsWith(oldPath + File.separator)) {
                // IDs/URIs de filhos podem mudar quando o provedor renomeia uma pasta.
                // Eles serao reconstruidos por list() quando a arvore abrir novamente.
                uriByPath.remove(path);
                idByPath.remove(path);
                dirByPath.remove(path);
            }
        }

        // O documento pode receber uma URI equivalente diferente apos rename.
        uriByPath.put(newPath, renamed);
        idByPath.put(newPath, DocumentsContract.getDocumentId(renamed));
        dirByPath.put(newPath, targetWasDirectory != null && targetWasDirectory);
        return dest;
    }

    synchronized File move(File target, File destination) throws IOException {
        if (hasPendingNodeSaveInside(target)) throw new IOException("Pending diagram recovery");
        boolean directory = isDirectory(target);
        File metadata = nodeMetadata(target, directory, false);
        if (metadata == null) return moveDocument(target, destination);
        File targetAtDestination = new File(destination, target.getName());
        if (nodeMetadata(targetAtDestination, directory, false) != null)
            throw new IOException("Destination already has Node metadata");
        File metadataParent = destination.equals(syntheticRoot)
                ? nodeChild(syntheticRoot, NodeGraphStore.DIRECTORY, true, true)
                : nodeMetadata(destination, true, true);
        if (metadataParent == null) throw new IOException("Cannot prepare diagram destination");
        File oldParent = metadata.getParentFile();
        File moved = moveDocument(metadata, metadataParent);
        try {
            return moveDocument(target, destination);
        } catch (IOException | RuntimeException error) {
            try { moveDocument(moved, oldParent); }
            catch (IOException | RuntimeException rollback) {
                error.addSuppressed(rollback);
                android.util.Log.e("CodeLove", "Could not restore moved Node metadata", rollback);
            }
            throw error;
        }
    }

    private File moveDocument(File target, File destination) throws IOException {
        Uri sourceUri = requireUri(target);
        Uri sourceParentUri = requireUri(target.getParentFile());
        Uri destinationUri = requireUri(destination);

        // O provider precisa oferecer suporte a movimento entre diretorios.
        Uri moved = DocumentsContract.moveDocument(
            resolver, sourceUri, sourceParentUri, destinationUri);
        if (moved == null) {
            throw new IOException("O provedor nao conseguiu mover o item.");
        }

        File dest = new File(destination, target.getName());
        Boolean targetWasDirectory = dirByPath.get(target.getAbsolutePath());
        forgetRecursive(target);
        remember(dest, moved, DocumentsContract.getDocumentId(moved),
            targetWasDirectory != null && targetWasDirectory);
        return dest;
    }

    /**
     * Cria uma copia temporaria SOMENTE para o runtime do LOVE.
     * A copia nao e usada pelo editor nem e fonte de dados do projeto.
     */
    synchronized File createRuntimeSnapshot(File destinationRoot) throws IOException {
        return createRuntimeSnapshot(destinationRoot, null, null, null);
    }

    static final class NodePreviewConflictException extends IOException {
        NodePreviewConflictException() { super("Node preview source or diagram changed"); }
    }

    /** Optional Node preview replaces only the copied root main.lua, never its SAF document. */
    synchronized File createRuntimeSnapshot(File destinationRoot,
            EditorRecoveryStore.Target previewTarget, String previewLua,
            NodeGraph.SourceBinding previewBinding) throws IOException {
        if ((previewTarget == null) != (previewLua == null)
                || (previewTarget == null) != (previewBinding == null)
                || (previewTarget != null && (!recoveryProject().equals(previewTarget.project)
                        || !"main.lua".equals(previewTarget.path)))) {
            throw new IOException("Invalid Node preview target");
        }
        byte[] generated = previewLua == null ? null : EditorTextCodec.encode(previewLua);
        if (!destinationRoot.isDirectory() && !destinationRoot.mkdirs()) {
            throw new IOException("Nao consegui preparar a pasta temporaria de execucao.");
        }
        try {
            requireNoPendingNodeSaves();
            int[] count = new int[]{0};
            copyTree(syntheticRoot, destinationRoot, 0, count, previewTarget, generated, previewBinding);
            requireNoPendingNodeSaves();
            if (!new File(destinationRoot, "main.lua").isFile()) {
                if (previewTarget != null) throw new NodePreviewConflictException();
                throw new IOException("O projeto nao contem main.lua na raiz.");
            }
            return destinationRoot;
        } catch (IOException | IllegalArgumentException | SecurityException | IllegalStateException e) {
            deleteLocal(destinationRoot);
            snapshotVersions.clear();
            if (e instanceof IOException) throw (IOException) e;
            throw new IOException("Cannot access SAF project during runtime preparation", e);
        }
    }

    private void copyTree(File source, File destination, int depth, int[] count,
            EditorRecoveryStore.Target previewTarget, byte[] generated,
            NodeGraph.SourceBinding previewBinding) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("Projeto profundo demais.");
        List<Entry> children = list(source);
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Entry entry : children) {
            if (ExportArtifactPolicy.editorMetadata(entry.name, entry.directory, depth)) continue;
            validateName(entry.name);
            if (!names.add(entry.name)) throw new IOException("Duplicate runtime path");
            if (++count[0] > MAX_ENTRIES) throw new IOException("Projeto grande demais.");
            File out = new File(destination, entry.name);
            boolean previewMain = previewTarget != null && depth == 0 && "main.lua".equals(entry.name);
            if (previewMain && (entry.directory || !previewTarget.document.equals(entry.documentId))) {
                throw new NodePreviewConflictException();
            }
            if (entry.directory) {
                if (out.exists() && !out.isDirectory()) deleteLocal(out);
                if (!out.isDirectory() && !out.mkdirs()) throw new IOException("Nao consegui criar " + out);
                copyTree(entry.file, out, depth + 1, count, previewTarget, generated, previewBinding);
            } else {
                // Check even when the cached runtime copy would otherwise be reused.
                inspectInterruptedWrite(entry.file);
                String key = out.getAbsolutePath() + "\n" + entry.file.getAbsolutePath();
                if (previewMain) {
                    // Recheck actual SAF content after the UI check, before writing generated bytes.
                    if (!previewBinding.matchesSource(readText(entry.file, MAX_EDITOR_TEXT_BYTES))
                            || !previewBinding.matchesMetadata(readNodeMetadata(entry.file)))
                        throw new NodePreviewConflictException();
                    // Deliberately do not cache generated bytes as the original source version.
                    // The next ordinary snapshot must copy main.lua from SAF, even if size/mtime match.
                    snapshotVersions.remove(key);
                    if (out.isDirectory()) deleteLocal(out);
                    try (OutputStream output = new FileOutputStream(out)) {
                        output.write(generated);
                    }
                    continue;
                }
                String version = entry.documentId + ":" + entry.size + ":" + entry.modified;
                // Some providers have coarse modification timestamps. Always read Lua
                // source again, even when an external edit keeps its size and timestamp.
                boolean lua = isLua(entry.file);
                if (!lua && entry.modified > 0 && entry.size >= 0 && out.isFile()
                    && out.length() == entry.size && out.lastModified() > 0
                    && (version + ":" + out.lastModified()).equals(snapshotVersions.get(key))) continue;
                snapshotVersions.remove(key);
                if (out.isDirectory()) deleteLocal(out);
                try (InputStream in = resolver.openInputStream(entry.uri)) {
                    if (in == null) throw new IOException("Nao consegui ler " + entry.name);
                    try (OutputStream outStream = new FileOutputStream(out)) {
                        byte[] buffer = new byte[8192];
                        int n;
                        while ((n = in.read(buffer)) >= 0) {
                            if (n > 0) outStream.write(buffer, 0, n);
                        }
                        outStream.flush();
                    }
                }
                if (!lua && entry.modified > 0 && entry.size >= 0 && out.length() == entry.size
                    && out.lastModified() > 0) {
                    snapshotVersions.put(key, version + ":" + out.lastModified());
                }
            }
        }
        File[] existing = destination.listFiles();
        if (existing == null) throw new IOException("Nao consegui listar copia temporaria.");
        for (File child : existing) if (!names.contains(child.getName())) {
            deleteLocal(child);
            if (child.exists()) throw new IOException("Nao consegui remover copia antiga.");
            for (java.util.Iterator<String> it = snapshotVersions.keySet().iterator(); it.hasNext();) {
                String key = it.next();
                if (key.startsWith(child.getAbsolutePath() + "\n") || key.startsWith(child.getAbsolutePath() + File.separator)) it.remove();
            }
        }
    }

    synchronized void deleteLocalSnapshot(File directory) {
        snapshotVersions.clear();
        deleteLocal(directory);
    }

    synchronized Uri uriForExternalView(File file) throws IOException {
        return requireUri(file);
    }

    synchronized private Uri requireUri(File file) throws IOException {
        if (file == null) throw new IOException("Documento invalido.");
        Uri uri = uriByPath.get(file.getAbsolutePath());
        if (uri == null) throw new IOException("Documento SAF nao esta mais disponivel.");
        return uri;
    }

    synchronized private String requireDocumentId(File file) throws IOException {
        String id = idByPath.get(file.getAbsolutePath());
        if (id == null) throw new IOException("Documento SAF nao esta mais disponivel.");
        return id;
    }

    synchronized private void remember(File file, Uri uri, String id, boolean directory) {
        uriByPath.put(file.getAbsolutePath(), uri);
        idByPath.put(file.getAbsolutePath(), id);
        dirByPath.put(file.getAbsolutePath(), directory);
    }

    synchronized private void reconcileChildren(File directory, List<Entry> current) {
        String parentPath = directory.getAbsolutePath();
        Map<String, Entry> currentByPath = new HashMap<String, Entry>();
        for (Entry entry : current) {
            currentByPath.put(entry.file.getAbsolutePath(), entry);
        }

        ArrayList<String> knownPaths = new ArrayList<String>(uriByPath.keySet());
        for (String path : knownPaths) {
            File known = new File(path);
            if (!parentPath.equals(known.getParent())) continue;

            Entry entry = currentByPath.get(path);
            String previousId = idByPath.get(path);
            Boolean previousDirectory = dirByPath.get(path);
            if (entry == null || !entry.documentId.equals(previousId)
                || previousDirectory == null || previousDirectory != entry.directory) {
                forgetRecursive(known);
            }
        }

        for (Entry entry : current) {
            remember(entry.file, entry.uri, entry.documentId, entry.directory);
        }
    }

    synchronized private void forgetRecursive(File file) {
        String path = file.getAbsolutePath();
        ArrayList<String> paths = new ArrayList<String>(uriByPath.keySet());
        for (String item : paths) {
            if (item.equals(path) || item.startsWith(path + File.separator)) {
                uriByPath.remove(item);
                idByPath.remove(item);
                dirByPath.remove(item);
            }
        }
    }

    private static void validateName(String name) throws IOException {
        if (name == null || name.trim().isEmpty()
            || name.equals(".") || name.equals("..")
            || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0) {
            throw new IOException("Nome invalido.");
        }
    }

    private static String mimeFor(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        // text/plain faz alguns DocumentsProviders acrescentarem .txt ao nome.
        // Lua e texto para o editor, mas usa um MIME proprio para preservar .lua.
        if (lower.endsWith(".lua")) return "application/x-lua";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    private static byte[] readAll(InputStream in, long maxBytes) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int n;
        while ((n = in.read(buffer)) >= 0) {
            if (n == 0) continue;
            total += n;
            if (total > maxBytes) throw new IOException("Arquivo grande demais.");
            out.write(buffer, 0, n);
        }
        return out.toByteArray();
    }

    private static void deleteLocal(File file) {
        if (!file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteLocal(child);
        file.delete();
    }

    private static String sha1(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder out = new StringBuilder();
            for (byte b : digest) out.append(String.format("%02x", b));
            return out.toString();
        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
