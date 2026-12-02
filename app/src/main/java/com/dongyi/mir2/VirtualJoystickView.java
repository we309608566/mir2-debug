package com.dongyi.mir2;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Invisible Android touch-input surface. It creates no game artwork and maps
 * the finger vector to the original MIR2 eight-direction numbering.
 */
public final class VirtualJoystickView extends View {
    public interface Listener { void onDirectionChanged(int direction); }

    private Listener listener;
    private float originX;
    private float originY;
    private float deadZone;
    private boolean tracking;
    private int direction = -1;

    public VirtualJoystickView(Context context) { super(context); init(); }
    public VirtualJoystickView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        setFocusable(true);
        setContentDescription("透明八方向触摸移动区域");
        setBackgroundColor(0x00000000);
    }

    public void setListener(Listener listener) { this.listener = listener; }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        deadZone = Math.min(w, h) * 0.10f;
    }

    @Override protected void onDraw(android.graphics.Canvas canvas) {
        // Intentionally empty: no custom joystick art is generated or drawn.
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                tracking = true;
                originX = event.getX();
                originY = event.getY();
                updateDirection(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_MOVE:
                if (tracking) updateDirection(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                tracking = false;
                setDirection(-1);
                performClick();
                return true;
            default:
                return tracking;
        }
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
