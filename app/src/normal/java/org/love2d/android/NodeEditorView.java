package org.love2d.android;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.Locale;

/** Experimental visual workspace. This stage never reads or writes project files. */
final class NodeEditorView extends LinearLayout {
    private final Activity activity;
    private final TextView document;
    private final TextView experimental;
    private final TextView hint;
    private final TextView zoomReset;
    private final GridCanvas grid;
    private File file;
    private boolean landscapeAvailable = true;

    NodeEditorView(Activity activity) {
        super(activity);
        this.activity = activity;
        setOrientation(VERTICAL);
        setFocusableInTouchMode(true);

        LinearLayout info = new LinearLayout(activity);
        info.setGravity(Gravity.CENTER_VERTICAL);
        document = new TextView(activity);
        document.setTextSize(13);
        document.setTypeface(Typeface.DEFAULT_BOLD);
        document.setSingleLine(true);
        document.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(document, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        experimental = new TextView(activity);
        experimental.setTextSize(11);
        experimental.setPadding(dp(8), dp(4), dp(8), dp(4));
        info.addView(experimental);
        addView(info, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        grid = new GridCanvas();
        LayoutParams gridParams = new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f);
        gridParams.topMargin = dp(8);
        addView(grid, gridParams);
        hint = new TextView(activity);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(12), dp(8), dp(12), dp(8));
        addView(hint, new LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout toolbar = new LinearLayout(activity);
        toolbar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        zoomReset = new TextView(activity);
        zoomReset.setTextSize(13);
        zoomReset.setGravity(Gravity.CENTER);
        zoomReset.setFocusable(true);
        zoomReset.setOnClickListener(v -> grid.reset());
        toolbar.addView(zoomReset, new LayoutParams(dp(70), dp(44)));
        LayoutParams toolbarParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        toolbarParams.topMargin = dp(8);
        addView(toolbar, toolbarParams);
        applyLanguage();
        applyAppearance();
        updateZoom();
    }

    void setFile(File selected) {
        if (java.util.Objects.equals(file, selected)) return;
        file = selected;
        grid.reset();
        refreshContent();
    }

    void setLandscapeAvailable(boolean available) {
        if (landscapeAvailable == available) return;
        landscapeAvailable = available;
        refreshContent();
    }

    void applyLanguage() {
        experimental.setText(R.string.cl_node_experimental);
        zoomReset.setContentDescription(activity.getString(R.string.cl_node_reset_zoom));
        grid.setContentDescription(activity.getString(R.string.cl_node_canvas));
        refreshContent();
    }

    private void refreshContent() {
        boolean lua = file != null && file.getName().toLowerCase(Locale.ROOT).endsWith(".lua");
        document.setText(lua ? file.getName() : activity.getString(R.string.cl_node_no_file));
        grid.setVisibility(landscapeAvailable && lua ? VISIBLE : GONE);
        hint.setVisibility(landscapeAvailable && lua ? GONE : VISIBLE);
        hint.setText(landscapeAvailable ? R.string.cl_node_choose_lua : R.string.cl_node_landscape_required);
        zoomReset.setEnabled(landscapeAvailable && lua);
        zoomReset.setAlpha(zoomReset.isEnabled() ? 1f : 0.5f);
    }

    void applyAppearance() {
        document.setTextColor(Workspace.COLOR_TEXT);
        experimental.setTextColor(Workspace.COLOR_FOLDER);
        experimental.setBackground(surface(Workspace.COLOR_FIELD, 8));
        hint.setTextColor(Workspace.COLOR_MUTED);
        zoomReset.setTextColor(Workspace.COLOR_TEXT);
        zoomReset.setBackground(surface(Workspace.COLOR_FIELD, 10));
        grid.setBackground(surface(Workspace.COLOR_OUTER, 10));
        grid.setClipToOutline(true);
        grid.invalidate();
    }

    private GradientDrawable surface(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        drawable.setStroke(Math.max(1, dp(1)), Workspace.COLOR_BORDER);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void updateZoom() {
        if (zoomReset != null) zoomReset.setText(Math.round(grid.zoom * 100f) + "%");
    }

    private final class GridCanvas extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final ScaleGestureDetector pinch;
        private float zoom = 1f, offsetX, offsetY;
        private float lastX, lastY;
        private boolean dragging;

        GridCanvas() {
            super(activity);
            pinch = new ScaleGestureDetector(activity, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScale(ScaleGestureDetector detector) {
                    float next = Math.max(0.5f, Math.min(2.5f, zoom * detector.getScaleFactor()));
                    float ratio = next / zoom;
                    float x = detector.getFocusX(), y = detector.getFocusY();
                    offsetX = x - (x - offsetX) * ratio;
                    offsetY = y - (y - offsetY) * ratio;
                    zoom = next;
                    updateZoom();
                    invalidate();
                    return true;
                }
            });
            pinch.setQuickScaleEnabled(false);
            setContentDescription(activity.getString(R.string.cl_node_canvas));
        }

        void reset() {
            zoom = 1f;
            offsetX = offsetY = 0f;
            updateZoom();
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float step = dp(22) * zoom;
            float startX = offsetX % step, startY = offsetY % step;
            if (startX < 0) startX += step;
            if (startY < 0) startY += step;
            paint.setColor(Workspace.COLOR_BORDER);
            paint.setStyle(Paint.Style.FILL);
            float radius = Math.max(1f, dp(1) * 0.8f);
            for (float y = startY; y < getHeight(); y += step)
                for (float x = startX; x < getWidth(); x += step)
                    canvas.drawCircle(x, y, radius, paint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            pinch.onTouchEvent(event);
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging = true;
                    lastX = event.getX();
                    lastY = event.getY();
                    getParent().requestDisallowInterceptTouchEvent(true);
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                case MotionEvent.ACTION_POINTER_UP:
                    dragging = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (event.getPointerCount() == 1 && !pinch.isInProgress()) {
                        float x = event.getX(), y = event.getY();
                        if (dragging) {
                            offsetX += x - lastX;
                            offsetY += y - lastY;
                            invalidate();
                        }
                        lastX = x;
                        lastY = y;
                        dragging = true;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    getParent().requestDisallowInterceptTouchEvent(false);
                    break;
                default:
                    break;
            }
            return true;
        }
    }
}
