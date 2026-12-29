package com.kopedigital.desktopbrowser;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** Beranda animasi. Semua koordinat mengikuti gambar asli 1672x941. */
final class HomeSceneView extends View {
    interface Actions { void buka(String url); void suara(); }

    static final float W = 1672, H = 941;
    private static final String[] LINKS = {"https://www.google.com", "https://youtube.com", "https://mail.google.com",
        "https://maps.google.com", "https://play.google.com", "https://drive.google.com", "https://translate.google.com"};
    private static final float[] TILE = {546, 659, 772, 878, 987, 1100, 1215};

    private final Actions actions;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint side = new Paint();
    private final Path eye = new Path(), shape = new Path();
    private final RectF box = new RectF();
    private final Random random = new Random();
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss", Locale.US);
    private final SimpleDateFormat date = new SimpleDateFormat("EEEE, d MMMM yyyy", new Locale("id", "ID"));
    private final List<Bitmap> layers = new ArrayList<>();
    private final List<float[]> moves = new ArrayList<>(); // jenis, x, y, poros x, poros y, amplitudo, laju, fase
    private final float[][] petals = new float[18][4];     // x, y, laju, fase
    private final long start = SystemClock.uptimeMillis();
    private Bitmap base, hair, noHair;
    private float scale = 1, dx, dy, last;
    private long blinkAt = start + 2500;
    private int pressed = -1;

    HomeSceneView(Context context, Actions actions) {
        super(context);
        this.actions = actions;
        base = load("latar.jpg");
        // Opsional: lapisan rambut terpisah (PNG transparan 1672x941).
        hair = load("rambut.png");
        noHair = load("tanpa_rambut.png");
        try (BufferedReader in = new BufferedReader(new InputStreamReader(context.getAssets().open("beranda/lapisan.txt")))) {
            for (String line; (line = in.readLine()) != null; ) {
                String[] p = line.trim().split(" ");
                if (p.length < 9) continue;
                float[] m = new float[8];
                for (int i = 0; i < 8; i++) m[i] = Float.parseFloat(p[i + 1]);
                Bitmap layer = load(p[0]);
                if (layer == null) continue;
                layers.add(layer);
                moves.add(m);
            }
        } catch (Exception ignored) {}
        for (float[] petal : petals) {
            reset(petal);
            petal[1] = 150 + random.nextInt(600);
        }
        float[] points = {407, 348, 412, 343, 421, 343, 427, 347, 425, 354, 418, 357, 410, 354};
        eye.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) eye.lineTo(points[i], points[i + 1]);
        eye.close();
        glow.setShader(new RadialGradient(152, 315, 100, 0xCCFFC46A, 0x00FF9A20, Shader.TileMode.CLAMP));
        glow.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SCREEN));
    }

    private Bitmap load(String name) {
        try (InputStream in = getContext().getAssets().open("beranda/" + name)) {
            return BitmapFactory.decodeStream(in);
        } catch (Exception e) {
            return null;
        }
    }

    private void reset(float[] petal) {
        petal[0] = random.nextInt(700);
        petal[1] = 120 + random.nextInt(80);
        petal[2] = 30 + random.nextInt(45);
        petal[3] = random.nextFloat() * 6.28f;
    }

    @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        scale = Math.min(w / W, h / H);
        dx = (w - W * scale) / 2;
        dy = (h - H * scale) / 2;
        side.setShader(new LinearGradient(0, 0, 0, Math.max(1, h), new int[]{0xFF0B55D0, 0xFF6BBBFF, 0xFF2E6A28}, null, Shader.TileMode.CLAMP));
    }

    @Override protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        float t = (now - start) / 1000f;
        float step = Math.min(0.1f, t - last);
        last = t;
        canvas.drawRect(0, 0, getWidth(), getHeight(), side);
        canvas.save();
        canvas.translate(dx, dy);
        canvas.scale(scale, scale);
        canvas.clipRect(0, 0, W, H);
        paint.setColor(Color.WHITE);
        box.set(0, 0, W, H);
        if (base != null) canvas.drawBitmap(base, null, box, paint);

        // Awan bergeser pelan; daun dan bunga berayun per gerombol.
        for (int i = 0; i < layers.size(); i++) {
            float[] m = moves.get(i);
            Bitmap layer = layers.get(i);
            canvas.save();
            if (m[0] == 1) canvas.translate(m[5] * (float) Math.sin(t * m[6] + m[7]), 0);
            else canvas.rotate(m[5] * (float) (0.7 * Math.sin(t * m[6] + m[7]) + 0.3 * Math.sin(t * m[6] * 2.3 + m[7] * 1.7)), m[3], m[4]);
            box.set(m[1], m[2], m[1] + layer.getWidth(), m[2] + layer.getHeight());
            canvas.drawBitmap(layer, null, box, paint);
            canvas.restore();
        }

        glow.setAlpha((int) (130 + 75 * Math.sin(t * 2.1) + 30 * Math.sin(t * 6.7)));
        canvas.drawCircle(152, 315, 100, glow);

        if (hair != null && noHair != null) {
            box.set(0, 0, W, H);
            canvas.save();
            canvas.clipRect(300, 255, 480, 430);
            canvas.drawBitmap(noHair, null, box, paint);
            canvas.restore();
            canvas.save();
            canvas.rotate((float) (1.1 * Math.sin(t * 1.9) + 0.5 * Math.sin(t * 4.3)), 385, 300);
            canvas.drawBitmap(hair, null, box, paint);
            canvas.restore();
        }

        blink(canvas, now);
        float[][] birds = {{1264, 184, 42}, {1328, 202, 33}, {1398, 206, 28}};
        for (int i = 0; i < birds.length; i++) {
            boolean gliding = (t + i * 1.7f) % 6 > 3.8f;
            bird(canvas, birds[i][0] + 40 * (float) Math.sin(t * 0.23 + i * 2), birds[i][1] + 9 * (float) Math.sin(t * 0.41 + i),
                birds[i][2], gliding ? 0.3f : 0.75f * (float) Math.sin(t * 10 + i * 1.3));
        }

        paint.setColor(0xE6FF93C9);
        for (float[] p : petals) {
            p[1] += p[2] * step;
            p[0] += (10 + 22 * (float) Math.sin(t * 1.3 + p[3])) * step;
            if (p[1] > 780) reset(p);
            canvas.save();
            canvas.rotate((t * 70 + p[3] * 57) % 360, p[0], p[1]);
            box.set(p[0] - 7, p[1] - 4, p[0] + 7, p[1] + 4);
            canvas.drawOval(box, paint);
            canvas.restore();
        }

        Date time = new Date();
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(9, 0, 3, 0xB0001850);
        paint.setFakeBoldText(true);
        paint.setTextSize(60);
        canvas.drawText(clock.format(time), 928, 360, paint);
        paint.setFakeBoldText(false);
        paint.setTextSize(23);
        canvas.drawText(date.format(time), 928, 393, paint);
        paint.clearShadowLayer();

        if (pressed >= 0) {
            paint.setColor(0x55FFFFFF);
            float left = pressed == 7 ? 1222 : pressed == 8 ? 1280 : TILE[pressed];
            if (pressed >= 7) box.set(left, 420, left + 54, 474);
            else box.set(left, 515, left + 90, 614);
            canvas.drawRoundRect(box, 18, 18, paint);
        }
        canvas.restore();
        if (isShown()) postInvalidateDelayed(33);
    }

    // Kelopak mata turun lalu naik tiap 2-5 detik.
    private void blink(Canvas canvas, long now) {
        if (now > blinkAt + 210) blinkAt = now + 2000 + random.nextInt(3000);
        float e = (now - blinkAt) / 210f;
        if (e <= 0 || e >= 1) return;
        float lid = 342 + 14 * (1 - Math.abs(2 * e - 1));
        canvas.save();
        canvas.clipPath(eye);
        paint.setColor(0xFFF6BEBE);
        canvas.drawRect(405, 340, 429, lid, paint);
        canvas.restore();
        float line = Math.min(lid, 351);
        shape.reset();
        shape.moveTo(408, line);
        shape.quadTo(417, line + 3, 427, line - 1);
        paint.setColor(0xFF140A12);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f);
        canvas.drawPath(shape, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    // lift: posisi sayap, positif ke atas dan negatif ke bawah.
    private void bird(Canvas canvas, float x, float y, float size, float lift) {
        wing(canvas, x - size * 0.04f, y, size, lift * 0.8f, 0xFF4A5878);
        paint.setColor(0xFF2B3550);
        shape.reset();
        shape.moveTo(x - size * 0.3f, y);
        shape.lineTo(x - size * 0.68f, y - size * 0.1f);
        shape.lineTo(x - size * 0.62f, y + size * 0.12f);
        shape.close();
        canvas.drawPath(shape, paint);
        paint.setColor(0xFFF4F7FF);
        box.set(x - size * 0.4f, y - size * 0.11f, x + size * 0.34f, y + size * 0.15f);
        canvas.drawOval(box, paint);
        canvas.drawCircle(x + size * 0.34f, y - size * 0.03f, size * 0.11f, paint);
        paint.setColor(0xFFE0A040);
        canvas.drawCircle(x + size * 0.47f, y - size * 0.01f, size * 0.035f, paint);
        wing(canvas, x + size * 0.08f, y, size, lift, 0xFF222C44);
    }

    private void wing(Canvas canvas, float x, float y, float size, float lift, int color) {
        paint.setColor(color);
        shape.reset();
        shape.moveTo(x + size * 0.12f, y);
        shape.quadTo(x, y - size * lift * 0.9f, x - size * 0.42f, y - size * lift);
        shape.quadTo(x - size * 0.22f, y - size * lift * 0.3f, x - size * 0.18f, y + size * 0.04f);
        shape.close();
        canvas.drawPath(shape, paint);
    }

    private int hit(float x, float y) {
        if (y >= 420 && y <= 474) return x >= 1222 && x <= 1276 ? 7 : x >= 1280 && x <= 1332 ? 8 : -1;
        if (y >= 515 && y <= 614) for (int i = 0; i < TILE.length; i++) if (x >= TILE[i] && x <= TILE[i] + 90) return i;
        return -1;
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        int at = hit((event.getX() - dx) / scale, (event.getY() - dy) / scale);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            pressed = at;
            invalidate();
            return at >= 0;
        }
        if (action == MotionEvent.ACTION_UP && at >= 0 && at == pressed) {
            if (at == 7) actions.suara();
            else actions.buka(LINKS[at == 8 ? 0 : at]);
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            pressed = -1;
            invalidate();
        }
        return true;
    }
}
