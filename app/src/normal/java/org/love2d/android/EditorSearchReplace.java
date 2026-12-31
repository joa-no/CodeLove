// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

/** Literal, non-overlapping bulk replacement within the editor's existing file size limit. */
final class EditorSearchReplace {
    private EditorSearchReplace() {}

    static final class TooLarge extends Exception {}

    static String all(String text, String query, String replacement, long maxBytes)
            throws TooLarge, EditorTextCodec.InvalidEncodingException {
        if (query.isEmpty() || query.equals(replacement)) return text;
        int count = 0;
        for (int pos = 0; (pos = text.indexOf(query, pos)) >= 0; pos += query.length()) count++;
        if (count == 0) return text;
        long length = text.length() + ((long) replacement.length() - query.length()) * count;
        // Check before allocating: even a small replacement can multiply a large match count.
        if (length > maxBytes) throw new TooLarge();
        String result = text.replace(query, replacement);
        if (EditorTextCodec.encode(result).length > maxBytes) throw new TooLarge();
        return result;
    }
}
