// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.ContentResolver;
import android.net.Uri;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Compare a saved SAF document byte for byte against its source. */
final class ExportDocumentVerification {
    private ExportDocumentVerification() {}

    static void verify(ContentResolver resolver, Uri destination, File original)
            throws IOException {
        try (FileInputStream source = new FileInputStream(original)) {
            verify(resolver, destination, source, new byte[32768], new byte[32768]);
        }
    }

    /** The caller owns the source stream and can reuse both buffers across files. */
    static void verify(ContentResolver resolver, Uri destination, InputStream source,
                       byte[] expected, byte[] actual) throws IOException {
        try (InputStream document = resolver.openInputStream(destination)) {
            if (document == null) throw new IOException("Cannot read saved document");
            DataInputStream checked = new DataInputStream(document);
            int count;
            while ((count = source.read(expected)) != -1) {
                if (count == 0) continue;
                checked.readFully(actual, 0, count);
                for (int i = 0; i < count; i++) {
                    if (expected[i] != actual[i])
                        throw new IOException("Saved document verification failed");
                }
            }
            if (checked.read() != -1)
                throw new IOException("Saved document contains extra bytes");
        }
    }
}
