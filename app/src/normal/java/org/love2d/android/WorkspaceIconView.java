// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

/*
 * CodeLove - workspace vector icons.
 *
 * Baseado no LOVE para Android (licenca zlib). Versao alterada.
 */

package org.love2d.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class WorkspaceIconView extends View {
    static final int FOLDER = 0;
    static final int CHEVRON_RIGHT = 2;
    static final int CHEVRON_DOWN = 3;
    static final int PLAY = 4;
    static final int PAUSE = 5;
    static final int PLUS = 8;
    static final int CONSOLE = 9;
    static final int INFO = 12;
    static final int SAVE = 13;
    static final int CHECK = 14;
    static final int ORIENTATION = 15;
    static final int CLOSE = 16;
    static final int RELOAD = 17;
    static final int SETTINGS = 18;
    static final int PALETTE = 19;
    static final int LANGUAGE = 20;
    static final int ANDROID = 21;
    static final int RENDERER = 22;
    static final int NODE = 23;
    static final int CODE = 24;
    static final int NODE_DELETE = 25;
    static final int NODE_UNLINK = 26;
    static final int UNDO = 27;
    static final int REDO = 28;
    static final int NODE_LINK = 29;
    static final int COPY = 30;
    static final int HOME = 31;
    static final int BACK = 32;
    static final int IMAGE = 33;
    static final int GRID = 34;
    static final int PENCIL = 35;
    static final int ERASER = 36;
    static final int FILL = 37;
    static final int PICK = 38;
    static final int SEARCH = 39;
    static final int CHEVRON_UP = 40;

    static final int S3_BOX = 41, S3_SPHERE = 42, S3_CYLINDER = 43, S3_PLANE = 44;
    static final int S3_SELECT = 45, S3_MOVE = 46, S3_ROTATE = 47, S3_SCALE = 48;
    static final int S3_EXPORT = 49, S3_EYE = 50, S3_EYE_OFF = 51, S3_ORBIT = 52, S3_HAND = 53, S3_PANEL = 54;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    WorkspaceIconView(Context context, int kind, int color) {
        super(context);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(1.8f); // em unidades da grade 24x24
        paint.setColor(color);
        setKind(kind);
    }

    void setAppearanceColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    /** Troca o desenho do icone. */
    void setKind(int kind) {
        path.reset();
        path.setFillType(Path.FillType.WINDING);
        paint.setStyle((kind == PLAY || kind == PAUSE || kind == ANDROID)
            ? Paint.Style.FILL : Paint.Style.STROKE);

        // Desenho em uma grade de 24 x 24.
        switch (kind) {
            case S3_BOX:
                path.moveTo(12,2); path.lineTo(21,7); path.lineTo(21,17); path.lineTo(12,22);
                path.lineTo(3,17); path.lineTo(3,7); path.close();
                path.moveTo(3,7); path.lineTo(12,12); path.lineTo(21,7); path.moveTo(12,12); path.lineTo(12,22);
                break;
            case S3_SPHERE:
                path.addCircle(12,12,9,Path.Direction.CW);
                path.addOval(8,3,16,21,Path.Direction.CW);
                path.moveTo(3,12);path.cubicTo(6,16,18,16,21,12);break;
            case S3_CYLINDER:
                path.addOval(4,3,20,9,Path.Direction.CW);
                path.moveTo(4,6);path.lineTo(4,18);path.cubicTo(4,22,20,22,20,18);path.lineTo(20,6);break;
            case S3_PLANE:
                path.moveTo(12,5);path.lineTo(22,12);path.lineTo(12,19);path.lineTo(2,12);path.close();
                path.moveTo(7,8.5f);path.lineTo(17,15.5f);
                path.moveTo(17,8.5f);path.lineTo(7,15.5f);break;
            case S3_SELECT:
                path.moveTo(5,3);path.lineTo(20,15);path.lineTo(13,16);path.lineTo(10,22);path.close();break;
            case S3_MOVE:
                path.moveTo(12,2);path.lineTo(12,22);path.moveTo(2,12);path.lineTo(22,12);
                path.moveTo(8,6);path.lineTo(12,2);path.lineTo(16,6);
                path.moveTo(8,18);path.lineTo(12,22);path.lineTo(16,18);
                path.moveTo(6,8);path.lineTo(2,12);path.lineTo(6,16);
                path.moveTo(18,8);path.lineTo(22,12);path.lineTo(18,16);break;
            case S3_ROTATE:
                path.arcTo(4,4,20,20,-60,295,false);path.moveTo(12,2);path.lineTo(18,4);path.lineTo(15,10);break;
            case S3_SCALE:
                path.moveTo(5,19);path.lineTo(19,5);path.moveTo(12,5);path.lineTo(19,5);path.lineTo(19,12);
                path.moveTo(5,12);path.lineTo(5,19);path.lineTo(12,19);break;
            case S3_EXPORT:
                path.moveTo(12,16);path.lineTo(12,3);path.moveTo(7,8);path.lineTo(12,3);path.lineTo(17,8);
                path.moveTo(4,12);path.lineTo(4,21);path.lineTo(20,21);path.lineTo(20,12);break;
            case S3_EYE:
            case S3_EYE_OFF:
                path.moveTo(2,12);path.quadTo(12,-1,22,12);path.quadTo(12,25,2,12);path.close();
                path.addCircle(12,12,3,Path.Direction.CW);
                if(kind==S3_EYE_OFF){path.moveTo(4,3);path.lineTo(20,21);}break;
            case S3_ORBIT:
                path.addOval(2,8,22,16,Path.Direction.CW);path.addOval(8,2,16,22,Path.Direction.CW);break;
            case S3_PANEL:
                path.addRoundRect(2,4,22,20,2,2,Path.Direction.CW);
                path.moveTo(15,4);path.lineTo(15,20);break;
            case S3_HAND:
                path.moveTo(5,12);path.lineTo(5,8);path.quadTo(5,5,8,7);path.lineTo(8,12);
                path.lineTo(8,4);path.quadTo(10,2,12,4);path.lineTo(12,11);
                path.lineTo(12,5);path.quadTo(14,3,16,5);path.lineTo(16,12);
                path.lineTo(16,7);path.quadTo(18,5,20,7);path.lineTo(20,15);path.quadTo(19,22,13,22);
                path.quadTo(9,22,5,15);path.close();break;
            case BACK:
                path.moveTo(20, 12);
                path.lineTo(4, 12);
                path.moveTo(11, 5);
                path.lineTo(4, 12);
                path.lineTo(11, 19);
                break;
            case IMAGE:
                path.moveTo(3, 3);
                path.lineTo(21, 3);
                path.lineTo(21, 21);
                path.lineTo(3, 21);
                path.close();
                path.moveTo(3, 17);
                path.lineTo(9, 11);
                path.lineTo(14, 16);
                path.lineTo(18, 12);
                path.lineTo(21, 15);
                path.addCircle(15, 8, 1.5f, Path.Direction.CW);
                break;
            case GRID:
                path.moveTo(3, 3);
                path.lineTo(21, 3);
                path.lineTo(21, 21);
                path.lineTo(3, 21);
                path.close();
                path.moveTo(12, 3);
                path.lineTo(12, 21);
                path.moveTo(3, 12);
                path.lineTo(21, 12);
                break;
            case PENCIL:
                path.moveTo(3, 21);
                path.lineTo(4, 16);
                path.lineTo(17, 3);
                path.lineTo(21, 7);
                path.lineTo(8, 20);
                path.close();
                path.moveTo(14, 6);
                path.lineTo(18, 10);
                break;
            case ERASER:
                path.moveTo(3, 14);
                path.lineTo(14, 3);
                path.lineTo(21, 10);
                path.lineTo(10, 21);
                path.lineTo(9, 21);
                path.close();
                path.moveTo(8, 9);
                path.lineTo(15, 16);
                path.moveTo(10, 21);
                path.lineTo(21, 21);
                break;
            case FILL:
                path.moveTo(2, 12);
                path.lineTo(10, 4);
                path.lineTo(18, 12);
                path.lineTo(10, 20);
                path.close();
                path.moveTo(6, 2);
                path.lineTo(12, 8);
                path.moveTo(3, 12);
                path.lineTo(17, 12);
                path.moveTo(20, 15);
                path.lineTo(18, 19);
                path.lineTo(19, 21);
                path.lineTo(21, 21);
                path.lineTo(22, 19);
                path.close();
                break;
            case PICK:
                path.moveTo(3, 21);
                path.lineTo(4, 16);
                path.lineTo(13, 7);
                path.lineTo(17, 11);
                path.lineTo(8, 20);
                path.close();
                path.moveTo(11, 5);
                path.lineTo(19, 13);
                path.moveTo(14, 7);
                path.lineTo(18, 3);
                path.lineTo(21, 6);
                path.lineTo(17, 10);
                break;
            case HOME:
                path.moveTo(2, 11);
                path.lineTo(12, 2);
                path.lineTo(22, 11);
                path.moveTo(5, 9);
                path.lineTo(5, 21);
                path.lineTo(10, 21);
                path.lineTo(10, 14);
                path.lineTo(14, 14);
                path.lineTo(14, 21);
                path.lineTo(19, 21);
                path.lineTo(19, 9);
                break;
            case UNDO:
                path.moveTo(9f, 4f);
                path.lineTo(3f, 10f);
                path.lineTo(9f, 16f);
                path.moveTo(3f, 10f);
                path.lineTo(14f, 10f);
                path.cubicTo(23f, 10f, 23f, 20f, 15f, 20f);
                break;
            case REDO:
                path.moveTo(15f, 4f);
                path.lineTo(21f, 10f);
                path.lineTo(15f, 16f);
                path.moveTo(21f, 10f);
                path.lineTo(10f, 10f);
                path.cubicTo(1f, 10f, 1f, 20f, 9f, 20f);
                break;
            case NODE_DELETE:
                path.moveTo(4f, 6f);
                path.lineTo(20f, 6f);
                path.moveTo(9f, 6f);
                path.lineTo(9f, 3f);
                path.lineTo(15f, 3f);
                path.lineTo(15f, 6f);
                path.moveTo(6f, 6f);
                path.lineTo(7f, 21f);
                path.lineTo(17f, 21f);
                path.lineTo(18f, 6f);
                path.moveTo(10f, 10f);
                path.lineTo(10f, 17f);
                path.moveTo(14f, 10f);
                path.lineTo(14f, 17f);
                break;
            case NODE_LINK:
                path.moveTo(10f, 15f);
                path.lineTo(7f, 18f);
                path.cubicTo(3f, 22f, -2f, 16f, 2f, 12f);
                path.lineTo(6f, 8f);
                path.cubicTo(8f, 6f, 11f, 6f, 13f, 8f);
                path.moveTo(14f, 9f);
                path.lineTo(17f, 6f);
                path.cubicTo(21f, 2f, 26f, 8f, 22f, 12f);
                path.lineTo(18f, 16f);
                path.cubicTo(16f, 18f, 13f, 18f, 11f, 16f);
                path.moveTo(8f, 16f);
                path.lineTo(16f, 8f);
                break;
            case NODE_UNLINK:
                path.moveTo(9f, 15f);
                path.lineTo(7f, 17f);
                path.cubicTo(3f, 21f, -1f, 15f, 3f, 11f);
                path.lineTo(6f, 8f);
                path.moveTo(15f, 9f);
                path.lineTo(17f, 7f);
                path.cubicTo(21f, 3f, 25f, 9f, 21f, 13f);
                path.lineTo(18f, 16f);
                path.moveTo(5f, 3f);
                path.lineTo(9f, 7f);
                path.moveTo(15f, 17f);
                path.lineTo(19f, 21f);
                break;
            case NODE:
                path.addRoundRect(2f, 3f, 9f, 10f, 1.5f, 1.5f, Path.Direction.CW);
                path.addRoundRect(15f, 14f, 22f, 21f, 1.5f, 1.5f, Path.Direction.CW);
                path.moveTo(9f, 6.5f);
                path.lineTo(17.5f, 6.5f);
                path.quadTo(18.5f, 6.5f, 18.5f, 8f);
                path.lineTo(18.5f, 14f);
                break;
            case CODE:
                path.moveTo(8f, 6f);
                path.lineTo(2f, 12f);
                path.lineTo(8f, 18f);
                path.moveTo(16f, 6f);
                path.lineTo(22f, 12f);
                path.lineTo(16f, 18f);
                path.moveTo(14f, 4f);
                path.lineTo(10f, 20f);
                break;
            case RENDERER:
                path.addRoundRect(3f, 4f, 21f, 17f, 2f, 2f, Path.Direction.CW);
                path.moveTo(12f, 17f);
                path.lineTo(12f, 21f);
                path.moveTo(8f, 21f);
                path.lineTo(16f, 21f);
                path.moveTo(7f, 13f);
                path.lineTo(11f, 8f);
                path.lineTo(14f, 11f);
                path.lineTo(17f, 7f);
                break;
            case FOLDER:
                path.moveTo(3f, 6.5f);
                path.lineTo(9f, 6.5f);
                path.lineTo(11f, 8.5f);
                path.lineTo(21f, 8.5f);
                path.lineTo(21f, 18f);
                path.lineTo(3f, 18f);
                path.close();
                break;
            case SEARCH:
                path.addCircle(10.5f, 10.5f, 6.5f, Path.Direction.CW);
                path.moveTo(15.2f, 15.2f);
                path.lineTo(21f, 21f);
                break;
            case CHEVRON_UP:
                path.moveTo(6f, 15f);
                path.lineTo(12f, 9f);
                path.lineTo(18f, 15f);
                break;
            case CHEVRON_RIGHT:
                path.moveTo(9f, 6f);
                path.lineTo(15f, 12f);
                path.lineTo(9f, 18f);
                break;
            case LANGUAGE:
                path.addCircle(11f, 12f, 9f, Path.Direction.CW);
                path.moveTo(2f, 12f);
                path.lineTo(20f, 12f);
                path.moveTo(11f, 3f);
                path.cubicTo(4f, 9f, 4f, 15f, 11f, 21f);
                path.moveTo(11f, 3f);
                path.cubicTo(18f, 9f, 18f, 15f, 11f, 21f);
                path.moveTo(4f, 8f);
                path.lineTo(18f, 8f);
                path.moveTo(4f, 16f);
                path.lineTo(18f, 16f);
                break;
            case PALETTE:
                path.addOval(3f, 3f, 21f, 21f, Path.Direction.CW);
                path.addCircle(8f, 10f, 1.0f, Path.Direction.CW);
                path.addCircle(12f, 7f, 1.0f, Path.Direction.CW);
                path.addCircle(16f, 10f, 1.0f, Path.Direction.CW);
                path.moveTo(15f, 15f);
                path.cubicTo(18f, 13f, 19f, 19f, 15f, 20f);
                break;
            case ANDROID:
                // Android head silhouette traced from the supplied reference:
                // transparent eyes rather than an outlined full robot.
                path.setFillType(Path.FillType.EVEN_ODD);
                path.moveTo(1.0f, 17.88f);
                path.lineTo(1.0f, 18.2f);
                path.lineTo(22.98f, 18.2f);
                path.lineTo(22.83f, 16.93f);
                path.lineTo(22.51f, 15.72f);
                path.lineTo(22.03f, 14.51f);
                path.lineTo(21.41f, 13.35f);
                path.lineTo(20.51f, 12.1f);
                path.lineTo(19.43f, 10.98f);
                path.lineTo(18.49f, 10.22f);
                path.lineTo(17.39f, 9.53f);
                path.lineTo(19.24f, 6.3f);
                path.lineTo(19.2f, 5.97f);
                path.lineTo(18.96f, 5.8f);
                path.lineTo(18.75f, 5.8f);
                path.lineTo(18.57f, 5.91f);
                path.lineTo(16.68f, 9.19f);
                path.lineTo(15.67f, 8.78f);
                path.lineTo(14.79f, 8.52f);
                path.lineTo(13.85f, 8.32f);
                path.lineTo(12.67f, 8.19f);
                path.lineTo(11.31f, 8.19f);
                path.lineTo(10.11f, 8.32f);
                path.lineTo(8.5f, 8.71f);
                path.lineTo(7.29f, 9.19f);
                path.lineTo(5.47f, 5.99f);
                path.lineTo(5.21f, 5.8f);
                path.lineTo(4.91f, 5.84f);
                path.lineTo(4.76f, 6.02f);
                path.lineTo(4.74f, 6.3f);
                path.lineTo(6.59f, 9.53f);
                path.lineTo(5.51f, 10.2f);
                path.lineTo(4.57f, 10.95f);
                path.lineTo(3.71f, 11.82f);
                path.lineTo(2.96f, 12.77f);
                path.lineTo(2.22f, 13.95f);
                path.lineTo(1.67f, 15.18f);
                path.lineTo(1.26f, 16.47f);
                path.close();
                path.addCircle(6.94f, 14.16f, 0.9f, Path.Direction.CW);
                path.addCircle(17.04f, 14.16f, 0.9f, Path.Direction.CW);
                break;
            case SETTINGS:
                // Engrenagem vetorial, alinhada aos demais icones do CodeLove.
                for (int i = 0; i < 32; i++) {
                    double angle = (Math.PI * 2.0 * i) / 32.0 - Math.PI / 2.0;
                    float radius = (i % 4 == 0 || i % 4 == 3) ? 10f : 7.6f;
                    float x = 12f + radius * (float) Math.cos(angle);
                    float y = 12f + radius * (float) Math.sin(angle);
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                path.addCircle(12f, 12f, 3.2f, Path.Direction.CW);
                break;
            case INFO:
                path.addCircle(12f, 12f, 9f, Path.Direction.CW);
                path.moveTo(12f, 11f);
                path.lineTo(12f, 17f);
                path.moveTo(12f, 7.4f);
                path.lineTo(12f, 7.6f);
                break;
            case SAVE:
                path.moveTo(5f, 3f);
                path.lineTo(17f, 3f);
                path.lineTo(21f, 7f);
                path.lineTo(21f, 21f);
                path.lineTo(3f, 21f);
                path.lineTo(3f, 3f);
                path.close();
                path.moveTo(7f, 3f);
                path.lineTo(7f, 10f);
                path.lineTo(17f, 10f);
                path.lineTo(17f, 3f);
                path.moveTo(7f, 21f);
                path.lineTo(7f, 14f);
                path.lineTo(17f, 14f);
                path.lineTo(17f, 21f);
                break;
            case COPY:
                path.addRoundRect(8f, 8f, 21f, 21f, 2f, 2f, Path.Direction.CW);
                path.moveTo(16f, 5f);
                path.lineTo(16f, 3f);
                path.lineTo(3f, 3f);
                path.lineTo(3f, 16f);
                path.lineTo(5f, 16f);
                break;
            case CLOSE:
                path.moveTo(6f, 6f);
                path.lineTo(18f, 18f);
                path.moveTo(18f, 6f);
                path.lineTo(6f, 18f);
                break;
            case RELOAD:
                path.addArc(4f, 4f, 20f, 20f, 45f, 285f);
                path.moveTo(19f, 5f);
                path.lineTo(19f, 11f);
                path.lineTo(13f, 9f);
                break;
            case CHECK:
                path.moveTo(4f, 12f);
                path.lineTo(9f, 17f);
                path.lineTo(20f, 6f);
                break;
            case ORIENTATION:
                path.addRoundRect(4f, 5f, 20f, 19f, 2f, 2f, Path.Direction.CW);
                path.moveTo(8f, 2.5f);
                path.lineTo(5f, 5.5f);
                path.lineTo(8f, 8.5f);
                path.moveTo(5f, 5.5f);
                path.lineTo(10f, 5.5f);
                path.moveTo(16f, 21.5f);
                path.lineTo(19f, 18.5f);
                path.lineTo(16f, 15.5f);
                path.moveTo(19f, 18.5f);
                path.lineTo(14f, 18.5f);
                break;
            case CONSOLE:
                path.moveTo(5f, 7f);
                path.lineTo(11f, 12f);
                path.lineTo(5f, 17f);
                path.moveTo(13f, 17f);
                path.lineTo(19f, 17f);
                break;
            case PLUS:
                path.moveTo(12f, 5f);
                path.lineTo(12f, 19f);
                path.moveTo(5f, 12f);
                path.lineTo(19f, 12f);
                break;
            case PLAY:
                path.moveTo(8f, 5f);
                path.lineTo(19f, 12f);
                path.lineTo(8f, 19f);
                path.close();
                break;
            case PAUSE:
                path.moveTo(7f, 5f);
                path.lineTo(11f, 5f);
                path.lineTo(11f, 19f);
                path.lineTo(7f, 19f);
                path.close();
                path.moveTo(13f, 5f);
                path.lineTo(17f, 5f);
                path.lineTo(17f, 19f);
                path.lineTo(13f, 19f);
                path.close();
                break;
            default:
                path.moveTo(6f, 9f);
                path.lineTo(12f, 15f);
                path.lineTo(18f, 9f);
                break;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float scale = Math.min(getWidth(), getHeight()) / 24f;
        canvas.save();
        canvas.scale(scale, scale);
        canvas.drawPath(path, paint);
        canvas.restore();
    }
}
