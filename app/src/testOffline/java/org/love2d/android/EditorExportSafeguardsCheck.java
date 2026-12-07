// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

public final class EditorExportSafeguardsCheck {
    public static void main(String[] args) throws Exception {
        String unicode = "Lua: ação, café, 日本語, \uD83D\uDE00\r\n";
        byte[] encoded = EditorTextCodec.encode(unicode);
        if (!unicode.equals(EditorTextCodec.decode(encoded, encoded.length)))
            throw new AssertionError("UTF-8 round trip");
        byte[] invalid = {(byte) 0xC3, (byte) 0x28};
        try {
            EditorTextCodec.decode(invalid, invalid.length);
            throw new AssertionError("Malformed UTF-8 was accepted");
        } catch (EditorTextCodec.InvalidEncodingException expected) {}
        try {
            EditorTextCodec.encode("\uD800");
            throw new AssertionError("Unpaired surrogate was accepted");
        } catch (EditorTextCodec.InvalidEncodingException expected) {}
        if (!ExportArtifactPolicy.skip("game.APK", false, false)
                || !ExportArtifactPolicy.skip("game.aab", false, false)
                || ExportArtifactPolicy.skip("game.apk", false, true)
                || ExportArtifactPolicy.skip("game.apk", true, false)
                || ExportArtifactPolicy.skip("game.apk.txt", false, false)
                || !ExportArtifactPolicy.skip("assets.LoVe", false, false)
                || ExportArtifactPolicy.skip("assets.love", false, true)
                || ExportArtifactPolicy.skip("assets.love", true, false)
                || ExportArtifactPolicy.skip("assets.love.txt", false, false))
            throw new AssertionError("Export artifact policy");
        if (!ExportArtifactPolicy.editorMetadata(".codelove", true, 0)
                || ExportArtifactPolicy.editorMetadata(".codelove", false, 0)
                || ExportArtifactPolicy.editorMetadata(".codelove", true, 1)
                || ExportArtifactPolicy.editorMetadata("assets", true, 0))
            throw new AssertionError("Reserved root metadata policy");
        for (String key : new String[]{"game.P12", "backup.pfx", "key.pkcs12", "game.jks", "game.keystore", "game.bks"}) {
            if (!ExportArtifactPolicy.signingContainer(key, false)
                    || ExportArtifactPolicy.signingContainer(key, true))
                throw new AssertionError("Signing container policy: " + key);
        }
        for (String asset : new String[]{"public.pem", "input.key", "game.p12.txt", "main.lua"}) {
            if (ExportArtifactPolicy.signingContainer(asset, false))
                throw new AssertionError("Unrelated asset blocked: " + asset);
        }
        String[] nonText = {"empty.APK", "game.aab", "packed.love", "image.PNG",
                "sound.ogg", "movie.mp4", "font.otf", "library.so", "code.luac",
                "backup.p12", "key.jks", "archive.tar.gz", "database.sqlite", "doc.pdf"};
        for (String name : nonText) {
            if (!EditorTextCodec.isNonTextFilename(name))
                throw new AssertionError("Non-text format accepted: " + name);
        }
        String[] possibleText = {"main.lua", "shader.glsl", "data.json", "mesh.obj",
                "readme.md", "config", ".gitignore", "file.apk.txt", "custom.asset"};
        for (String name : possibleText) {
            if (EditorTextCodec.isNonTextFilename(name))
                throw new AssertionError("Text candidate rejected: " + name);
        }
        System.out.println("Editor text and export safeguards passed");
    }
}
