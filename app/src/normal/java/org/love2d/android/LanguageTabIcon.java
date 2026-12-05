// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.Locale;

/**
 * Pequenos icones desenhados pelo Android para as abas e a arvore de arquivos.
 * Nao depende de fonte externa, rede ou pacote adicional.
 */
final class LanguageTabIcon extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String extension;

    LanguageTabIcon(Context context, String filename) {
        super(context);
        int dot = filename == null ? -1 : filename.lastIndexOf('.');
        extension = dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
        setContentDescription("Tipo de arquivo: " + (extension.isEmpty() ? "generico" : extension));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float scale = Math.min(getWidth(), getHeight()) / 24f;
        float x = (getWidth() - 24f * scale) / 2f;
        float y = (getHeight() - 24f * scale) / 2f;
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(scale, scale);
        switch (extension) {
            case "lua":
                drawLua(canvas);
                break;
            case "py":
            case "pyw":
                drawPython(canvas);
                break;
            case "js":
            case "jsx":
                drawBadge(canvas, 0xFFF4D34E, "JS", 0xFF242424);
                break;
            case "ts":
            case "tsx":
                drawBadge(canvas, 0xFF3178C6, "TS", 0xFFFFFFFF);
                break;
            case "json":
                drawBadge(canvas, 0xFF586B82, "{}", 0xFFFFFFFF);
                break;
            case "java":
                drawBadge(canvas, 0xFFB85B4C, "J", 0xFFFFFFFF);
                break;
            case "html":
            case "htm":
                drawBadge(canvas, 0xFFE06A3C, "<>", 0xFFFFFFFF);
                break;
            case "css":
                drawBadge(canvas, 0xFF357DBB, "#", 0xFFFFFFFF);
                break;
            case "xml":
                drawBadge(canvas, 0xFF8C65BB, "<>", 0xFFFFFFFF);
                break;
            // Media uses distinct pictograms, rather than the generic document.
            case "png":
            case "jpg":
            case "jpeg":
            case "gif":
            case "webp":
            case "bmp":
            case "svg":
            case "ico":
            case "avif":
            case "heic":
            case "heif":
            case "jpe":
            case "tif":
            case "tiff":
            case "dds":
            case "ktx":
            case "ktx2":
            case "pvr":
            case "tga":
            case "psd":
                drawImage(canvas);
                break;
            case "wav":
            case "ogg":
            case "mp3":
            case "flac":
            case "aac":
            case "m4a":
            case "opus":
            case "mid":
            case "midi":
            case "aiff":
            case "aif":
            case "oga":
            case "wma":
                drawAudio(canvas);
                break;
            case "apk":
            case "aab":
            case "apks":
            case "xapk":
                drawAndroid(canvas);
                break;
            case "love":
                drawLovePackage(canvas);
                break;
            case "zip":
            case "rar":
            case "7z":
            case "tar":
            case "gz":
            case "tgz":
            case "bz2":
            case "xz":
            case "zst":
            case "jar":
            case "war":
            case "aar":
                drawArchive(canvas, 0xFFD9B675);
                break;
            case "ttf":
            case "otf":
            case "ttc":
            case "woff":
            case "woff2":
            case "eot":
            case "fnt":
                drawFont(canvas);
                break;
            case "mp4":
            case "m4v":
            case "webm":
            case "ogv":
            case "mov":
            case "avi":
            case "mkv":
            case "3gp":
            case "mpeg":
            case "mpg":
            case "wmv":
                drawVideo(canvas);
                break;
            case "obj":
            case "gltf":
            case "glb":
            case "fbx":
            case "dae":
            case "stl":
            case "ply":
                drawModel(canvas);
                break;
            case "glsl":
            case "vert":
            case "frag":
            case "shader":
            case "vs":
            case "fs":
                drawShader(canvas);
                break;
            case "ini":
            case "cfg":
            case "conf":
            case "toml":
            case "yaml":
            case "yml":
            case "properties":
                drawSettings(canvas);
                break;
            case "tmx":
            case "world":
                drawMap(canvas);
                break;
            case "p12":
            case "pfx":
            case "jks":
            case "keystore":
            case "bks":
            case "pkcs12":
                drawKey(canvas);
                break;
            case "so":
            case "dll":
            case "exe":
            case "dylib":
            case "o":
            case "a":
            case "class":
            case "dex":
            case "luac":
            case "wasm":
            case "bin":
            case "elf":
            case "lib":
                drawBinary(canvas);
                break;
            case "sqlite":
            case "sqlite3":
            case "db":
                drawDatabase(canvas);
                break;
            case "csv":
            case "tsv":
                drawTable(canvas);
                break;
            case "sh":
            case "bash":
            case "bat":
            case "cmd":
            case "ps1":
                drawTerminal(canvas);
                break;
            case "pdf":
                drawDocument(canvas, 0xFFDC7777);
                break;
            case "doc":
            case "docx":
            case "odt":
                drawDocument(canvas, 0xFF72A5D9);
                break;
            case "xls":
            case "xlsx":
            case "ods":
                drawTable(canvas);
                break;
            case "ppt":
            case "pptx":
            case "odp":
                drawDocument(canvas, 0xFFD99B70);
                break;
            case "md":
            case "markdown":
                drawBadge(canvas, 0xFF6A7586, "M", 0xFFFFFFFF);
                break;
            case "txt":
                drawDocument(canvas, 0xFF9CA8BD);
                break;
            default:
                drawDocument(canvas, 0xFF8B95AA);
                break;
        }
        canvas.restore();
    }

    private void circle(Canvas c, int color, float x, float y, float radius) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawCircle(x, y, radius, paint);
    }

    private void drawLua(Canvas c) {
        // Lua: disco azul e esfera orbital.
        circle(c, 0xFF3152B5, 10.3f, 13.8f, 8.4f);
        circle(c, 0xFF151822, 14.3f, 9.6f, 3.0f);
        circle(c, 0xFF6B86DC, 18.6f, 4.8f, 2.8f);
    }

    private void drawPython(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF3674A5);
        c.drawRoundRect(new RectF(3, 3.5f, 16.5f, 13.6f), 3.2f, 3.2f, paint);
        paint.setColor(0xFFF3CE49);
        c.drawRoundRect(new RectF(7.5f, 10.4f, 21, 20.5f), 3.2f, 3.2f, paint);
        circle(c, 0xFFFFFFFF, 8.4f, 6.6f, 1.05f);
        circle(c, 0xFF344D68, 15.6f, 17.3f, 1.05f);
    }

    private void drawBadge(Canvas c, int background, String text, int foreground) {
        paint.setColor(background);
        paint.setStyle(Paint.Style.FILL);
        c.drawRoundRect(new RectF(1.5f, 1.5f, 22.5f, 22.5f), 4.2f, 4.2f, paint);
        paint.setColor(foreground);
        paint.setTypeface(android.graphics.Typeface.create(
            android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD));
        paint.setTextSize(text.length() > 1 ? 11f : 15f);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText(text, 12f, 16.3f, paint);
    }

    /** Image frame with sun and hills; distinguishable at 18dp. */
    private void drawImage(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(0xFF61A9D6);
        c.drawRoundRect(new RectF(2f, 4f, 22f, 20f), 3f, 3f, paint);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF82C2E8);
        c.drawCircle(16.5f, 9f, 1.8f, paint);

        Path hills = new Path();
        hills.moveTo(4.2f, 17.8f);
        hills.lineTo(10f, 11.4f);
        hills.lineTo(13.3f, 14.5f);
        hills.lineTo(15.3f, 12.9f);
        hills.lineTo(19.8f, 17.8f);
        hills.close();
        paint.setColor(0xFF61A9D6);
        c.drawPath(hills, paint);
    }

    /** Two joined musical notes for audio and music files. */
    private void drawAudio(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF59BDA8);
        c.drawOval(new RectF(3.5f, 15.8f, 10.2f, 20.5f), paint);
        c.drawOval(new RectF(12.7f, 12.7f, 19.4f, 17.4f), paint);

        Path notes = new Path();
        notes.moveTo(8.1f, 17.7f);
        notes.lineTo(8.1f, 5.6f);
        notes.lineTo(18.1f, 3.6f);
        notes.lineTo(18.1f, 14.7f);
        notes.lineTo(16.1f, 14.7f);
        notes.lineTo(16.1f, 7.6f);
        notes.lineTo(10.1f, 8.8f);
        notes.lineTo(10.1f, 17.7f);
        notes.close();
        c.drawPath(notes, paint);
    }

    /** Consistent 24-unit pictograms, shared by the file tree and editor tabs. */
    private void stroke(int color) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    private void drawAndroid(Canvas c) {
        stroke(0xFF77C593);
        c.drawRoundRect(new RectF(5, 2, 19, 22), 3, 3, paint);
        circle(c, 0xFF77C593, 12, 17.5f, 1.1f);
    }

    private void drawLovePackage(Canvas c) {
        stroke(0xFF8999E5);
        Path parcel = new Path();
        parcel.moveTo(12, 2); parcel.lineTo(21, 7); parcel.lineTo(21, 17);
        parcel.lineTo(12, 22); parcel.lineTo(3, 17); parcel.lineTo(3, 7); parcel.close();
        parcel.moveTo(3, 7); parcel.lineTo(12, 12); parcel.lineTo(21, 7);
        parcel.moveTo(12, 12); parcel.lineTo(12, 22);
        // Packing seam follows the top face, distinguishing it from a model.
        parcel.moveTo(7.5f, 4.5f); parcel.lineTo(16.5f, 9.5f);
        c.drawPath(parcel, paint);
    }

    private void drawFont(Canvas c) {
        stroke(0xFFB69ADE);
        c.drawLine(4, 4, 20, 4, paint);
        c.drawLine(4, 4, 4, 7, paint);
        c.drawLine(20, 4, 20, 7, paint);
        c.drawLine(12, 4, 12, 20, paint);
        c.drawLine(8, 20, 16, 20, paint);
    }

    private void drawBinary(Canvas c) {
        stroke(0xFF8E9EB4);
        // Two rows of 0/1 digits, drawn as paths at the same icon scale.
        c.drawRoundRect(new RectF(4, 3, 10, 10), 1.8f, 1.8f, paint);
        c.drawRoundRect(new RectF(14, 14, 20, 21), 1.8f, 1.8f, paint);
        Path ones = new Path();
        ones.moveTo(14.5f, 5); ones.lineTo(17, 3); ones.lineTo(17, 10);
        ones.moveTo(14.5f, 10); ones.lineTo(19.5f, 10);
        ones.moveTo(4.5f, 16); ones.lineTo(7, 14); ones.lineTo(7, 21);
        ones.moveTo(4.5f, 21); ones.lineTo(9.5f, 21);
        c.drawPath(ones, paint);
    }

    private void drawArchive(Canvas c, int color) {
        stroke(color);
        c.drawRoundRect(new RectF(4, 2, 20, 22), 2.5f, 2.5f, paint);
        for (int y = 4; y <= 14; y += 2) {
            float x = y % 4 == 0 ? 10 : 12;
            c.drawLine(x, y, x + 2, y, paint);
        }
        c.drawRoundRect(new RectF(10, 16, 14, 19), 1, 1, paint);
    }

    private void drawVideo(Canvas c) {
        stroke(0xFFDD879B);
        c.drawRoundRect(new RectF(2, 4, 22, 20), 2.5f, 2.5f, paint);
        c.drawLine(6, 4, 6, 20, paint);
        c.drawLine(18, 4, 18, 20, paint);
        for (int y = 9; y < 20; y += 6) {
            c.drawLine(2, y, 6, y, paint);
            c.drawLine(18, y, 22, y, paint);
        }
        Path play = new Path();
        play.moveTo(10, 9); play.lineTo(15, 12); play.lineTo(10, 15); play.close();
        paint.setStyle(Paint.Style.FILL);
        c.drawPath(play, paint);
    }

    private void drawModel(Canvas c) {
        stroke(0xFF69B8C4);
        Path cube = new Path();
        cube.moveTo(12, 2); cube.lineTo(22, 7.5f); cube.lineTo(22, 17);
        cube.lineTo(12, 22); cube.lineTo(2, 17); cube.lineTo(2, 7.5f); cube.close();
        cube.moveTo(2, 7.5f); cube.lineTo(12, 13); cube.lineTo(22, 7.5f);
        cube.moveTo(12, 13); cube.lineTo(12, 22);
        c.drawPath(cube, paint);
    }

    private void drawShader(Canvas c) {
        stroke(0xFFA78BFA);
        Path spark = new Path();
        spark.moveTo(11, 2); spark.lineTo(13.5f, 9); spark.lineTo(21, 12);
        spark.lineTo(13.5f, 14.5f); spark.lineTo(11, 22);
        spark.lineTo(8, 14.5f); spark.lineTo(1, 12); spark.lineTo(8, 9); spark.close();
        c.drawPath(spark, paint);
        c.drawLine(19, 2, 19, 7, paint);
        c.drawLine(16.5f, 4.5f, 21.5f, 4.5f, paint);
    }

    private void drawSettings(Canvas c) {
        stroke(0xFFA8B5C9);
        float[] knobs = {15, 8, 14};
        for (int i = 0; i < knobs.length; i++) {
            float y = 5 + i * 7;
            float x = knobs[i];
            c.drawLine(3, y, x - 2.4f, y, paint);
            c.drawLine(x + 2.4f, y, 21, y, paint);
            c.drawLine(x, y - 2.4f, x, y + 2.4f, paint);
        }
    }

    private void drawMap(Canvas c) {
        stroke(0xFF8DBA80);
        Path map = new Path();
        map.moveTo(2, 5); map.lineTo(8.5f, 2); map.lineTo(15.5f, 5);
        map.lineTo(22, 2); map.lineTo(22, 19); map.lineTo(15.5f, 22);
        map.lineTo(8.5f, 19); map.lineTo(2, 22); map.close();
        map.moveTo(8.5f, 2); map.lineTo(8.5f, 19);
        map.moveTo(15.5f, 5); map.lineTo(15.5f, 22);
        c.drawPath(map, paint);
    }

    private void drawKey(Canvas c) {
        stroke(0xFFDFBA64);
        c.drawCircle(7, 8, 4.5f, paint);
        c.drawLine(10.3f, 11.3f, 20.5f, 21.5f, paint);
        c.drawLine(16, 17, 19, 14, paint);
        c.drawLine(19, 20, 22, 17, paint);
    }

    private void drawDatabase(Canvas c) {
        stroke(0xFF6CA7D1);
        c.drawOval(new RectF(3, 2, 21, 8), paint);
        c.drawLine(3, 5, 3, 19, paint);
        c.drawLine(21, 5, 21, 19, paint);
        for (int y = 9; y <= 16; y += 7)
            c.drawArc(new RectF(3, y, 21, y + 6), 0, 180, false, paint);
    }

    private void drawTable(Canvas c) {
        stroke(0xFF79C5A2);
        c.drawRoundRect(new RectF(2, 3, 22, 21), 2, 2, paint);
        c.drawLine(2, 9, 22, 9, paint);
        c.drawLine(2, 15, 22, 15, paint);
        c.drawLine(9, 3, 9, 21, paint);
        c.drawLine(15, 3, 15, 21, paint);
    }

    private void drawTerminal(Canvas c) {
        stroke(0xFF80BC83);
        c.drawRoundRect(new RectF(2, 4, 22, 20), 2.5f, 2.5f, paint);
        Path prompt = new Path();
        prompt.moveTo(6, 8); prompt.lineTo(10, 12); prompt.lineTo(6, 16);
        c.drawPath(prompt, paint);
        c.drawLine(13, 16, 18, 16, paint);
    }

    private void drawDocument(Canvas c, int color) {
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.8f);
        c.drawRoundRect(new RectF(4, 2, 20, 22), 2f, 2f, paint);
        c.drawLine(8, 9, 16, 9, paint);
        c.drawLine(8, 13, 16, 13, paint);
        c.drawLine(8, 17, 14, 17, paint);
        paint.setStyle(Paint.Style.FILL);
    }
}
