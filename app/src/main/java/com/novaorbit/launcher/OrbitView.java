package com.novaorbit.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.*;
import android.hardware.*;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.view.*;
import java.util.*;

public class OrbitView extends View implements SensorEventListener {
    List<MainActivity.App> apps = new ArrayList<>();
    int style, clock, wall, speed = 1;
    String weather = "";
    private final MainActivity main;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<RectF> boxes = new ArrayList<>();
    private final List<MainActivity.App> hits = new ArrayList<>();
    private final float dp;
    private final GestureDetector gestures;
    private final SensorManager sensors;
    private double angle, push;
    private float tiltX, tiltY;
    private long last, statsAt;
    private String stats = "";

    OrbitView(MainActivity m) {
        super(m);
        main = m;
        dp = getResources().getDisplayMetrics().density;
        sensors = (SensorManager) m.getSystemService(Context.SENSOR_SERVICE);
        p.setTextAlign(Paint.Align.CENTER);
        gestures = new GestureDetector(m, new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) { push = 0; return true; }
            public boolean onSingleTapUp(MotionEvent e) {
                MainActivity.App a = at(e.getX(), e.getY());
                if (a != null) main.open(a);
                else if (e.getY() > getHeight() - 100 * dp) {
                    if (e.getX() > getWidth() - 80 * dp) main.settings(); else main.drawer();
                } else if (e.getY() < 130 * dp) main.city();
                return true;
            }
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                angle -= dx / (getWidth() * 0.38);
                return true;
            }
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (vy < -1000 && Math.abs(vy) > Math.abs(vx)) main.drawer();
                else push = vx / (getWidth() * 0.38);
                return true;
            }
            public void onLongPress(MotionEvent e) {
                MainActivity.App a = at(e.getX(), e.getY());
                if (a != null) main.appMenu(a); else main.settings();
            }
        });
    }

    int accent() {
        return wall == 1 ? 0xFFFF2BD6 : wall == 2 ? 0xFF39FF14 : 0xFF00E5FF;
    }

    private int fade(int alpha) {
        return (accent() & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    protected void onWindowVisibilityChanged(int v) {
        super.onWindowVisibilityChanged(v);
        if (sensors == null) return;
        sensors.unregisterListener(this);
        Sensor s = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (v == VISIBLE && s != null)
            sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_UI);
    }

    public void onSensorChanged(SensorEvent e) {
        tiltX += (e.values[0] - tiltX) * 0.1f;
        tiltY += (e.values[1] - tiltY) * 0.1f;
    }

    public void onAccuracyChanged(Sensor s, int a) {}

    private MainActivity.App at(float x, float y) {
        for (int i = boxes.size() - 1; i >= 0; i--)
            if (boxes.get(i).contains(x, y)) return hits.get(i);
        return null;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        return gestures.onTouchEvent(e);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h / 2;
        long now = SystemClock.uptimeMillis();
        double dt = Math.min(now - last, 50) / 1000.0;
        last = now;
        angle += ((speed == 0 ? 0 : speed == 1 ? 0.12 : 0.35) + push) * dt;
        push *= Math.pow(0.1, dt);

        background(c, w, h, now);
        hud(c, cx, cy, w, now);

        float rx = w * 0.38f;
        float ry = style == 1 ? rx : style == 2 ? rx * 0.8f : h * 0.3f;
        float tilt = style == 2 ? -20 : 0;
        line(fade(70), 1);
        c.save();
        c.rotate(tilt, cx, cy);
        c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p);
        c.restore();
        p.setStyle(Paint.Style.FILL);

        Date date = new Date();
        text(c, android.text.format.DateFormat.getTimeFormat(main).format(date),
                cx, cy + 10 * dp, 38, Color.WHITE, true);
        if (clock != 0) text(c, android.text.format.DateFormat.format("EEE  d MMM", date)
                .toString().toUpperCase(), cx, cy + 36 * dp, 13, accent(), false);
        text(c, weather, cx, 80 * dp, 18, Color.WHITE, true);
        if (now - statsAt > 5000) readStats(now);
        text(c, stats, cx, 108 * dp, 12, accent(), false);
        text(c, "▲  ALL APPS", cx, h - 55 * dp, 15, Color.WHITE, true);
        text(c, "⚙", w - 40 * dp, h - 52 * dp, 26, accent(), true);

        int n = apps.size();
        Integer[] order = new Integer[n];
        double[] a = new double[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
            a[i] = angle + i * 2 * Math.PI / n;
        }
        Arrays.sort(order, Comparator.comparingDouble(i -> Math.sin(a[i])));
        boxes.clear();
        hits.clear();
        double t = Math.toRadians(tilt);
        for (int i : order) {
            double px = rx * Math.cos(a[i]), py = ry * Math.sin(a[i]);
            float depth = (float) Math.sin(a[i]);
            float x = cx + (float) (px * Math.cos(t) - py * Math.sin(t));
            float y = cy + (float) (px * Math.sin(t) + py * Math.cos(t));
            float half = (23 + 5 * depth) * dp;
            RectF box = new RectF(x - half, y - half, x + half, y + half);
            p.setColor(fade(45));
            c.drawCircle(x, y, half * 1.3f, p);
            MainActivity.App app = apps.get(i);
            app.icon.setAlpha((int) (215 + 40 * depth));
            app.icon.setBounds((int) box.left, (int) box.top,
                    (int) box.right, (int) box.bottom);
            app.icon.draw(c);
            boxes.add(box);
            hits.add(app);
        }
        postInvalidateOnAnimation();
    }

    private void hud(Canvas c, float cx, float cy, float w, long now) {
        for (int i = 0; i < 3; i++) {
            float r = w * 0.18f + i * 8 * dp;
            float start = (now / (20f + i * 12)) % 360 * (i == 1 ? -1 : 1);
            line(fade(180 - i * 50), i == 0 ? 3 : 1);
            RectF ring = new RectF(cx - r, cy - r, cx + r, cy + r);
            c.drawArc(ring, start, 100, false, p);
            c.drawArc(ring, start + 180, 60, false, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void background(Canvas c, float w, float h, long now) {
        int top = wall == 1 ? 0xFF1A0530 : wall == 2 ? 0xFF02130A : 0xFF031426;
        p.setShader(new LinearGradient(0, 0, 0, h, top, 0xFF010208, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        Random r = new Random(7);
        for (int i = 0; i < 140; i++) {
            float depth = 0.3f + r.nextFloat();
            float x = (r.nextFloat() * w - tiltX * depth * 4 * dp + w) % w;
            float y = (r.nextFloat() * h + now * depth * 0.012f + tiltY * depth * 3 * dp + h) % h;
            p.setColor(i % 4 == 0 ? accent() : 0x99FFFFFF);
            c.drawCircle(x, y, depth * 1.2f * dp, p);
        }

        float horizon = h * 0.78f, shift = (now % 1500) / 1500f;
        line(fade(60), 1);
        for (int i = -8; i <= 8; i++)
            c.drawLine(w / 2 + i * 12 * dp, horizon, w / 2 + i * 90 * dp, h, p);
        for (int i = 0; i < 8; i++) {
            float k = (i + shift) / 8;
            float y = horizon + (h - horizon) * k * k;
            c.drawLine(0, y, w, y, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void readStats(long now) {
        statsAt = now;
        BatteryManager b = (BatteryManager) main.getSystemService(Context.BATTERY_SERVICE);
        ActivityManager am = (ActivityManager) main.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(m);
        stats = "BATTERY " + b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                + "%   •   RAM " + (100 - m.availMem * 100 / m.totalMem) + "%";
    }

    private void line(int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width * dp);
        p.setColor(color);
    }

    private void text(Canvas c, String s, float x, float y, int size, int color, boolean glow) {
        p.setColor(color);
        p.setTextSize(size * dp);
        if (glow) p.setShadowLayer(14 * dp, 0, 0, accent());
        c.drawText(s, x, y, p);
        p.clearShadowLayer();
    }
}
