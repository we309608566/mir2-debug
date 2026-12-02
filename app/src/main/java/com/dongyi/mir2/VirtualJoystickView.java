package com.dongyi.mir2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PointF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Touch joystick: continuous direction input mapped to the original 8-way numbering. */
public final class VirtualJoystickView extends View {
    public interface Listener { void onDirectionChanged(int direction); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PointF knob = new PointF();
    private Listener listener;
    private float centerX;
    private float centerY;
    private float radius;
    private float knobRadius;
    private int direction = -1;

    public VirtualJoystickView(Context context) { super(context); init(); }
    public VirtualJoystickView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        setFocusable(true);
        setContentDescription("八方向虚拟摇杆");
    }

    public void setListener(Listener listener) { this.listener = listener; }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        centerX = w / 2f;
        centerY = h / 2f;
        radius = Math.min(w, h) * 0.42f;
        knobRadius = radius * 0.34f;
        knob.set(centerX, centerY);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x55333333);
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(0xFFB59A69);
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xAA8A7654);
        canvas.drawCircle(knob.x, knob.y, knobRadius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3f);
        paint.setColor(0xFFE5D2A8);
        canvas.drawCircle(knob.x, knob.y, knobRadius, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_MOVE:
                updateDirection(event.getX(), event.getY());
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                direction = -1;
                knob.set(centerX, centerY);
                invalidate();
                if (listener != null) listener.onDirectionChanged(-1);
                performClick();
                return true;
            default:
                return true;
        }
    }

    private void updateDirection(float x, float y) {
        float dx = x - centerX;
        float dy = y - centerY;
        float distance = (float) Math.hypot(dx, dy);
        float max = radius * 0.82f;
        if (distance > max) {
            dx = dx / distance * max;
            dy = dy / distance * max;
            distance = max;
        }
        knob.set(centerX + dx, centerY + dy);
        int next = -1;
        if (distance > radius * 0.18f) {
            double angle = Math.atan2(dx, -dy);
            next = ((int) Math.round(angle / (Math.PI / 4.0)) + 8) % 8;
        }
        if (next != direction) {
            direction = next;
            if (listener != null) listener.onDirectionChanged(direction);
        }
        invalidate();
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }
}
