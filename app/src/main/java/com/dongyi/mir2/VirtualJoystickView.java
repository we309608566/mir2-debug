package com.dongyi.mir2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * Visible, asset-free virtual joystick. The artwork is drawn with Android
 * primitives; all game-world art continues to come from the official client.
 */
public final class VirtualJoystickView extends View {
    public interface Listener { void onDirectionChanged(int direction); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Listener listener;
    private float centerX;
    private float centerY;
    private float knobX;
    private float knobY;
    private float radius;
    private float deadZone;
    private boolean tracking;
    private int activePointerId = MotionEvent.INVALID_POINTER_ID;
    private int direction = -1;

    public VirtualJoystickView(Context context) { super(context); init(); }
    public VirtualJoystickView(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        setFocusable(true);
        setClickable(true);
        setContentDescription("八方向虚拟摇杆，拖动摇杆控制角色移动，松开停止");
        setBackgroundColor(0x00000000);
    }

    public void setListener(Listener listener) { this.listener = listener; }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        radius = Math.min(w, h) * 0.43f;
        deadZone = radius * 0.22f;
        centerX = w * 0.5f;
        centerY = h * 0.5f;
        knobX = centerX;
        knobY = centerY;
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // Dark translucent stone-like control, drawn procedurally (no added assets).
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x66302A22);
        canvas.drawCircle(centerX, centerY, radius, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, radius * 0.035f));
        paint.setColor(0xB8C5A879);
        canvas.drawCircle(centerX, centerY, radius, paint);
        paint.setStrokeWidth(Math.max(1f, radius * 0.012f));
        paint.setColor(0x668F8066);
        canvas.drawCircle(centerX, centerY, radius * 0.58f, paint);

        // Eight subtle direction marks make the control's response discoverable.
        paint.setStrokeWidth(Math.max(2f, radius * 0.025f));
        paint.setColor(0x997F735E);
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4.0;
            float inner = radius * 0.69f;
            float outer = radius * 0.82f;
            canvas.drawLine(centerX + (float) Math.sin(angle) * inner,
                    centerY - (float) Math.cos(angle) * inner,
                    centerX + (float) Math.sin(angle) * outer,
                    centerY - (float) Math.cos(angle) * outer, paint);
        }

        float knobRadius = radius * 0.34f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xCCB8A47C);
        canvas.drawCircle(knobX, knobY, knobRadius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2f, radius * 0.035f));
        paint.setColor(0xFFE0D0A8);
        canvas.drawCircle(knobX, knobY, knobRadius, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x66776A54);
        canvas.drawCircle(knobX, knobY, knobRadius * 0.55f, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                beginTracking(event, event.getActionIndex());
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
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
        updateTrackedPointerPosition(event.getX(index), event.getY(index));
    }

    private void updateTrackedPointer(MotionEvent event) {
        if (!tracking) return;
        int index = event.findPointerIndex(activePointerId);
        if (index < 0) {
            endTracking();
            return;
        }
        updateTrackedPointerPosition(event.getX(index), event.getY(index));
    }

    private void updateTrackedPointerPosition(float x, float y) {
        float dx = x - centerX;
        float dy = y - centerY;
        float distance = (float) Math.hypot(dx, dy);
        if (distance > radius) {
            float scale = radius / distance;
            dx *= scale;
            dy *= scale;
        }
        knobX = centerX + dx;
        knobY = centerY + dy;
        if (Math.hypot(dx, dy) <= deadZone) {
            setDirection(-1);
        } else {
            // Original MIR2 direction numbering: N, NE, E, SE, S, SW, W, NW.
            double angle = Math.atan2(dx, -dy);
            int next = ((int) Math.round(angle / (Math.PI / 4.0)) + 8) % 8;
            setDirection(next);
        }
        invalidate();
    }

    private void endTracking() {
        tracking = false;
        activePointerId = MotionEvent.INVALID_POINTER_ID;
        knobX = centerX;
        knobY = centerY;
        setDirection(-1);
        invalidate();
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
