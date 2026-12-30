// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;

/** Local project images only. External viewers retain the original read-only grant. */
final class PixelFile {
    private static final int MAX_BYTES = 8 * 1024 * 1024;
    private final LocalProjectFileAccess access;
    private final ProjectStorage.Entry parent;
    private ProjectStorage.Entry target;
    private byte[] baseline;
    final File output;
    final PixelDocument document;
    final boolean copy;

    static boolean supported(String mime) {
        return "image/png".equals(mime) || "image/jpeg".equals(mime) || "image/webp".equals(mime);
    }

    static Intent intent(Context context, ProjectStorage storage, File file, boolean create)
            throws IOException {
        Intent intent = new Intent(context, PixelEditorActivity.class);
        intent.putExtra("root", storage.getRoot().getAbsolutePath());
        intent.putExtra("rootId", storage.rootIdentity());
        intent.putExtra("folderId", storage.explorerDocumentId(file.getParentFile()));
        intent.putExtra("path", file.getAbsolutePath());
        if (!create) intent.putExtra("sourceId", storage.explorerDocumentId(file));
        return intent;
    }

    PixelFile(Context context, Intent intent) throws IOException {
        File root = new File(intent.getStringExtra("root"));
        File file = new File(intent.getStringExtra("path"));
        access = new LocalProjectFileAccess(context, root);
        if (!access.rootEntry().documentId.equals(intent.getStringExtra("rootId")))
            throw new IOException("Project changed");
        parent = access.entry(file.getParentFile());
        if (!parent.directory || !parent.documentId.equals(intent.getStringExtra("folderId")))
            throw new IOException("Destination changed");
        ProjectStorage.validateName(file.getName());
        if (!intent.hasExtra("sourceId")) {
            if (!isPng(file) || access.lookupChild(parent, file.getName()) != null)
                throw new IOException("Invalid new image");
            output = file;
            copy = false;
            document = new PixelDocument(32, 32, new int[32 * 32], false);
            return;
        }
        ProjectStorage.Entry source = access.entry(file);
        if (source.directory || !source.documentId.equals(intent.getStringExtra("sourceId")))
            throw new IOException("Image changed");
        byte[] bytes = read(source);
        Bitmap bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes)),
                (decoder, info, src) -> {
                    if (info.isAnimated() || !supported(info.getMimeType())
                            || !PixelDocument.validSize(info.getSize().getWidth(), info.getSize().getHeight()))
                        throw new IllegalArgumentException("Unsupported sprite");
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    // Preserve straight ARGB, including RGB at low or zero alpha.
                    decoder.setUnpremultipliedRequired(true);
                });
        try {
            int w = bitmap.getWidth(), h = bitmap.getHeight();
            int[] pixels = new int[w * h];
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h);
            document = new PixelDocument(w, h, pixels, true);
        } finally {
            bitmap.recycle();
        }
        // Do not flatten an animated PNG over the original, even on static-only decoders.
        copy = !isPng(file) || !staticPng(bytes);
        if (copy) {
            String stem = file.getName().substring(0, file.getName().lastIndexOf('.'));
            String name = stem + ".png";
            for (int i = 1; access.lookupChild(parent, name) != null; i++) {
                if (i > 1000) throw new IOException("No available PNG name");
                name = stem + "-" + i + ".png";
            }
            output = new File(parent.file, name);
        } else {
            output = file;
            target = source;
            baseline = bytes;
        }
    }

    private static boolean isPng(File file) {
        return file.getName().toLowerCase(Locale.ROOT).endsWith(".png");
    }

    private static boolean staticPng(byte[] data) {
        ByteBuffer bytes = ByteBuffer.wrap(data);
        if (bytes.remaining() < 8 || bytes.getLong() != 0x89504e470d0a1a0aL) return false;
        while (bytes.remaining() >= 12) {
            int length = bytes.getInt(), type = bytes.getInt();
            if (length < 0 || length > bytes.remaining() - 4 || type == 0x6163544c) return false; // acTL
            if (type == 0x49444154) return true; // IDAT
            bytes.position(bytes.position() + length + 4);
        }
        return false;
    }

    private byte[] read(ProjectStorage.Entry entry) throws IOException {
        long size = access.size(entry);
        if (size < 1 || size > MAX_BYTES) throw new IOException("Invalid sprite size");
        byte[] bytes = new byte[(int) size];
        try (InputStream in = access.openRead(entry)) {
            new java.io.DataInputStream(in).readFully(bytes);
            if (in.read() != -1) throw new IOException("Image changed");
        }
        return bytes;
    }

    static final class Changed extends IOException {}

    void save() throws IOException {
        Bitmap image = Bitmap.createBitmap(document.width(), document.height(), Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try {
            // The canvas has its own drawable bitmap. Encode directly from straight ARGB.
            image.setPremultiplied(false);
            image.setPixels(document.pixels(), 0, document.width(), 0, 0,
                    document.width(), document.height());
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, buffer)) throw new IOException("PNG encoding");
        } finally {
            image.recycle();
        }
        byte[] png = buffer.toByteArray();
        ProjectStorage.Entry temp = access.create(parent, ".pixel-" + UUID.randomUUID() + ".tmp",
                "image/png", false);
        boolean moved = false;
        try {
            access.write(temp, png);
            if (!Arrays.equals(png, read(temp))) throw new IOException("Incomplete PNG");
            access.verifyListed(parent);
            if (target != null) {
                if (!Arrays.equals(baseline, read(target))) throw new Changed();
                access.verifyListed(target);
            } else if (access.lookupChild(parent, output.getName()) != null) {
                throw new Changed();
            }
            access.verifyListed(temp);
            if (target == null) Files.move(temp.file.toPath(), output.toPath());
            else Files.move(temp.file.toPath(), output.toPath(), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            moved = true;
            ProjectStorage.Entry saved = access.entry(output);
            if (!Arrays.equals(png, read(saved))) throw new IOException("Image changed after save");
            target = saved;
            baseline = png;
        } finally {
            if (!moved) access.delete(temp);
        }
    }
}
