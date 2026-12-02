package com.dongyi.mir2;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Invisible touch-only input surface. It draws no game artwork and maps
 * one tracked finger to the original MIR2 eight-direction numbering.
 */
public final class VirtualJoystickView extends View {
    public interface Listener { void onDirectionChanged(int direction); }

    private Listener listener;
    private float originX;
    private float originY;
    private float deadZone;
    private boolean tracking;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private int direction = -1;

    public VirtualJoystickView(Context context) { super(context); init(); }
    public VirtualJoystickView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        setFocusable(true);
        setClickable(true);
        setContentDescription("透明八方向触摸移动区域");
        setBackgroundColor(0x00000000);
    }

    public void setListener(Listener listener) { this.listener = listener; }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        deadZone = Math.min(w, h) * 0.10f;
    }

    @Override protected void onDraw(android.graphics.Canvas canvas) {
        // Intentionally empty: the official client assets remain the only game artwork.
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                beginTracking(event, event.getActionIndex());
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
                // Ignore secondary fingers; never let a second touch steal movement direction.
                return tracking;
            case MotionEvent.ACTION_MOVE:
                updateTrackedPointer(event);
                return tracking;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(event.getActionIndex()) == activePointerId) {
                    endTracking();
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                endTracking();
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                performClick();
                return true;
            default:
                return tracking;
        }
    }

    private void beginTracking(MotionEvent event, int index) {
        activePointerId = event.getPointerId(index);
        tracking = true;
        originX = event.getX(index);
        originY = event.getY(index);
        updateDirection(event.getX(index), event.getY(index));
    }

    private void updateTrackedPointer(MotionEvent event) {
        if (!tracking) return;
        int index = event.findPointerIndex(activePointerId);
        if (index < 0) {
            endTracking();
            return;
        }
        updateDirection(event.getX(index), event.getY(index));
    }

    private void endTracking() {
        tracking = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        setDirection(-1);
    }

    private void updateDirection(float x, float y) {
        float dx = x - originX;
        float dy = y - originY;
        if (Math.hypot(dx, dy) <= deadZone) {
            setDirection(-1);
            return;
        }
        // Original MIR2 direction numbering: N, NE, E, SE, S, SW, W, NW.
        double angle = Math.atan2(dx, -dy);
        int next = ((int) Math.round(angle / (Math.PI / 4.0)) + 8) % 8;
        setDirection(next);
    }

    private void setDirection(int next) {
        if (direction == next) return;
        direction = next;
        if (listener != null) listener.onDirectionChanged(direction);
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}
