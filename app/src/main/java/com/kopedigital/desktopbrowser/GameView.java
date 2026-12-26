package com.kopedigital.desktopbrowser;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

/** Game offline: roket melompati meteor. Ketuk untuk melompat. */
final class GameView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float height, speed, rock;
    private int score, best;
    private boolean running;
    private long last;

    GameView(Context context) {
        super(context);
        setBackgroundColor(0xFF05081A);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() != MotionEvent.ACTION_DOWN) return true;
        float unit = getHeight() / 100f;
        if (!running) {
            running = true;
            score = 0;
            height = 0;
            speed = 0;
            rock = getWidth();
            last = SystemClock.uptimeMillis();
        } else if (height == 0) speed = 3.2f * unit;
        invalidate();
        return true;
    }

    @Override protected void onDraw(Canvas canvas) {
        float width = getWidth(), unit = getHeight() / 100f, ground = 80 * unit, x = width * 0.15f;
        if (running) {
            long now = SystemClock.uptimeMillis();
            float step = Math.min(3f, (now - last) / 16.6f);
            last = now;
            height += speed * step;
            speed -= 0.25f * unit * step;
            if (height <= 0) { height = 0; speed = 0; }
            rock -= unit * Math.min(2.6f, 1.2f + score * 0.04f) * step;
            if (rock < -6 * unit) {
                rock = width + (float) Math.random() * 40 * unit;
                score++;
                best = Math.max(best, score);
            }
            if (Math.abs(rock - x) < 7 * unit && height < 9 * unit) running = false;
        }
        paint.setColor(0x99FFFFFF);
        for (int i = 1; i < 60; i++)
            canvas.drawCircle((i * 197 % 101) / 101f * width, (i * 89 % 71) / 100f * getHeight(), unit * 0.3f, paint);
        paint.setColor(0xFF2F6FD6);
        canvas.drawRect(0, ground, width, ground + unit, paint);
        float body = ground - 5 * unit - height;
        paint.setColor(0xFFFFA63D);
        canvas.drawCircle(x - 6 * unit, body, 2.5f * unit, paint);
        paint.setColor(0xFFE8F0FF);
        canvas.drawRoundRect(x - 5 * unit, body - 4 * unit, x + 6 * unit, body + 4 * unit, 4 * unit, 4 * unit, paint);
        paint.setColor(0xFF1E90FF);
        canvas.drawCircle(x + 2 * unit, body, 2 * unit, paint);
        paint.setColor(0xFF9A8578);
        if (running || score > 0) canvas.drawCircle(rock, ground - 4.5f * unit, 4.5f * unit, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(7 * unit);
        canvas.drawText(running ? "Skor " + score : "Tidak ada koneksi", width / 2, 18 * unit, paint);
        paint.setTextSize(5 * unit);
        if (!running) canvas.drawText("Ketuk untuk bermain. Skor terbaik " + best, width / 2, 28 * unit, paint);
        if (running && isShown()) postInvalidateOnAnimation();
    }
}
