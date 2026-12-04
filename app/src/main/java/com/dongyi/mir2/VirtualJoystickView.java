package com.dongyi.mir2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Visible touch joystick for the original MIR2 eight-direction movement.
 * The control is drawn with Android primitives and does not introduce game-art assets.
 */
public final class VirtualJoystickView extends View {
    public interface Listener { void onDirectionChanged(int direction); }

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;
    private float deadZone;
    private float baseRadius;
    private float knobRadius;
    private float activeX;
    private float activeY;
    private boolean tracking;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private int direction = -1;

    public VirtualJoystickView(Context context) { super(context); init(); }
    public VirtualJoystickView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        setFocusable(true);
        setClickable(true);
        setContentDescription("八方向虚拟摇杆，拖动控制角色移动");
        setBackgroundColor(0x00000000);
        fillPaint.setStyle(Paint.Style.FILL);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(getResources().getDisplayMetrics().density * 2f);
    }

    public void setListener(Listener listener) { this.listener = listener; }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        float size = Math.min(w, h);
        baseRadius = size * 0.43f;
        knobRadius = size * 0.17f;
        deadZone = size * 0.10f;
        activeX = w * 0.5f;
        activeY = h * 0.5f;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float centerX = getWidth() * 0.5f;
        float centerY = getHeight() * 0.5f;

        // Subtle dark base and warm stone/bronze outlines remain legible over any map.
        fillPaint.setColor(0x55000000);
        canvas.drawCircle(centerX, centerY, baseRadius, fillPaint);
        strokePaint.setColor(0xD8D7C49B);
        canvas.drawCircle(centerX, centerY, baseRadius, strokePaint);
        strokePaint.setStrokeWidth(getResources().getDisplayMetrics().density);
        strokePaint.setColor(0x77FFFFFF);
        canvas.drawCircle(centerX, centerY, baseRadius * 0.68f, strokePaint);

        float knobX = centerX;
        float knobY = centerY;
        if (tracking) {
            float dx = activeX - centerX;
            float dy = activeY - centerY;
            float distance = (float) Math.hypot(dx, dy);
            float maxTravel = baseRadius - knobRadius;
            if (distance > maxTravel && distance > 0f) {
                float factor = maxTravel / distance;
                dx *= factor;
                dy *= factor;
            }
            knobX += dx;
            knobY += dy;
        }

        fillPaint.setColor(0xD09A7A42);
        canvas.drawCircle(knobX, knobY, knobRadius, fillPaint);
        strokePaint.setStrokeWidth(getResources().getDisplayMetrics().density * 2f);
        strokePaint.setColor(0xFFF0DDB2);
        canvas.drawCircle(knobX, knobY, knobRadius, strokePaint);
        fillPaint.setColor(0x55FFFFFF);
        canvas.drawCircle(knobX - knobRadius * 0.25f,
                knobY - knobRadius * 0.28f, knobRadius * 0.28f, fillPaint);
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
        activeX = event.getX(index);
        activeY = event.getY(index);
        updateDirection(activeX, activeY);
        invalidate();
    }

    private void updateTrackedPointer(MotionEvent event) {
        if (!tracking) return;
        int index = event.findPointerIndex(activePointerId);
        if (index < 0) {
            endTracking();
            return;
        }
        activeX = event.getX(index);
        activeY = event.getY(index);
        updateDirection(activeX, activeY);
        invalidate();
    }

    private void endTracking() {
        tracking = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        setDirection(-1);
        invalidate();
    }

    private void updateDirection(float x, float y) {
        float dx = x - getWidth() * 0.5f;
        float dy = y - getHeight() * 0.5f;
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
