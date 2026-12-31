// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.widget.EditText;

/** Native text input with CodeLove's current accent for its cursor and selection. */
class CodeLoveEditText extends EditText {
    CodeLoveEditText(Context context) {
        super(context);
        applySelectionAppearance(this);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        applySelectionAppearance(this);
    }

    static void applySelectionAppearance(EditText field) {
        field.setHighlightColor(Workspace.accent().selection(Workspace.isLightTheme()));
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            Drawable cursor = field.getTextCursorDrawable();
            if (cursor != null) {
                cursor = cursor.mutate();
                cursor.setTint(Workspace.COLOR_FOLDER);
                field.setTextCursorDrawable(cursor);
            }
            Drawable left = field.getTextSelectHandleLeft();
            if (left != null) {
                left = left.mutate();
                left.setTint(Workspace.COLOR_FOLDER);
                field.setTextSelectHandleLeft(left);
            }
            Drawable right = field.getTextSelectHandleRight();
            if (right != null) {
                right = right.mutate();
                right.setTint(Workspace.COLOR_FOLDER);
                field.setTextSelectHandleRight(right);
            }
            Drawable center = field.getTextSelectHandle();
            if (center != null) {
                center = center.mutate();
                center.setTint(Workspace.COLOR_FOLDER);
                field.setTextSelectHandle(center);
            }
        }
    }
}
