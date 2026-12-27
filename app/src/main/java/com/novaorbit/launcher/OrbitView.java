package com.novaorbit.launcher;

import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.hardware.*;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.provider.MediaStore;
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
    private final List<MainActivity.App> dock = new ArrayList<>();
    private final Set<String> docked = new HashSet<>();
    private final float dp;
    private final GestureDetector gestures;
    private final SensorManager sensors;
    private double angle, push;
    private float tiltX, tiltY;
    private long last, born, statsAt;
    private int battery, ram;

    OrbitView(MainActivity m) {
        super(m);
        main = m;
        dp = getResources().getDisplayMetrics().density;
        sensors = (SensorManager) m.getSystemService(Context.SENSOR_SERVICE);
        p.setTextAlign(Paint.Align.CENTER);
        loadDock();
        gestures = new GestureDetector(m, new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) { push = 0; return true; }
            public boolean onSingleTapUp(MotionEvent e) {
                MainActivity.App a = at(e.getX(), e.getY());
                if (a != null) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    main.open(a);
                } else if (e.getY() > getHeight() - 90 * dp) {
                    if (e.getX() > getWidth() - 80 * dp) main.settings(); else main.drawer();
                } else if (e.getY() < 150 * dp) main.city();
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

        private void loadDock() {
        PackageManager pm = main.getPackageManager();
        Intent[] wanted = {
                new Intent(Intent.ACTION_DIAL),
                new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://google.com")),
                new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)};
        for (Intent i : wanted) {
            ResolveInfo r = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (r == null || pm.getLaunchIntentForPackage(r.activityInfo.packageName) == null) {
                r = null;
                for (ResolveInfo other : pm.queryIntentActivities(i, 0)) {
                    if (pm.getLaunchIntentForPackage(other.activityInfo.packageName) != null) {
                        r = other;
                        break;
                    }
                }
            }
            if (r == null || !docked.add(r.activityInfo.packageName)) continue;
            MainActivity.App a = new MainActivity.App();
            a.pkg = r.activityInfo.packageName;
            a.name = r.activityInfo.applicationInfo.loadLabel(pm).toString();
            a.icon = r.activityInfo.applicationInfo.loadIcon(pm);
            dock.add(a);
        }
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
        if (v == VISIBLE) born = SystemClock.uptimeMillis();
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
        float w = getWidth(), h = getHeight(), cx = w / 2, cy = h * 0.48f;
        boolean wide = w > h;
        long now = SystemClock.uptimeMillis();
        double dt = Math.min(now - last, 50) / 1000.0;
        last = now;
        angle += ((speed == 0 ? 0 : speed == 1 ? 0.12 : 0.35) + push) * dt;
        push *= Math.pow(0.1, dt);
        if (now - statsAt > 5000) readStats(now);

        background(c, w, h, now);
        hud(c, cx, cy, wide ? h * 0.17f : w * 0.18f, now);

        float k = Math.min(1f, (now - born) / 600f);
        k = 1 - (1 - k) * (1 - k);
        float rx = w * (wide ? 0.30f : 0.38f);
        float ry = style == 1 ? rx : style == 2 ? rx * 0.8f : h * 0.25f;
        if (wide) {
            ry = h * 0.34f;
            if (style == 1) rx = ry;
        }
        rx *= k;
        ry *= k;
        float tilt = style == 2 ? (wide ? -8 : -20) : 0;
        line(fade(70), 1);
        c.save();
        c.rotate(tilt, cx, cy);
        c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p);
        c.restore();

        Date date = new Date();
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        text(c, android.text.format.DateFormat.getTimeFormat(main).format(date),
                cx, cy + 8 * dp, 34, Color.WHITE, true);
        if (clock != 0) text(c, android.text.format.DateFormat.format("EEE  d MMM", date)
                .toString().toUpperCase(), cx, cy + 32 * dp, 12, accent(), false);
        float tx = wide ? 110 * dp : cx;
        text(c, weather, tx, (wide ? 40 : 72) * dp, 19, Color.WHITE, true);
        text(c, "BATTERY " + battery + "%   •   RAM " + ram + "%",
                tx, (wide ? 66 : 100) * dp, 12, accent(), false);
        text(c, hour < 12 ? "GOOD MORNING" : hour < 17 ? "GOOD AFTERNOON" : "GOOD EVENING",
                tx, (wide ? 96 : 138) * dp, 15, Color.WHITE, true);
        text(c, "▲  ALL APPS", tx, h - (wide ? 28 : 48) * dp, 15, Color.WHITE, true);
        text(c, "⚙", w - 40 * dp, h - (wide ? 28 : 45) * dp, 26, accent(), true);

        boxes.clear();
        hits.clear();
        drawDock(c, w, h, wide);

        List<MainActivity.App> ring = new ArrayList<>();
        for (MainActivity.App app : apps) if (!docked.contains(app.pkg)) ring.add(app);
        if (!wide && ring.size() > 8) ring = ring.subList(0, 8);
        int n = ring.size();
        Integer[] order = new Integer[n];
        double[] ang = new double[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
            ang[i] = angle + i * 2 * Math.PI / n;
        }
        Arrays.sort(order, Comparator.comparingDouble(i -> Math.sin(ang[i])));
        double t = Math.toRadians(tilt);
        for (int i : order) {
            double px = rx * Math.cos(ang[i]), py = ry * Math.sin(ang[i]);
            float depth = (float) Math.sin(ang[i]);
            float x = cx + (float) (px * Math.cos(t) - py * Math.sin(t));
            float y = cy + (float) (px * Math.sin(t) + py * Math.cos(t));
            float half = (22 + 4 * depth) * dp;
            MainActivity.App app = ring.get(i);
            icon(c, app, x, y, half, (int) (235 + 20 * depth));
            String name = app.name.length() > 10 ? app.name.substring(0, 9) + "…" : app.name;
            text(c, name, x, y + half + 14 * dp, 11, Color.WHITE, false);
        }
        postInvalidateOnAnimation();
    }

    private void icon(Canvas c, MainActivity.App a, float x, float y, float half, int alpha) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(fade(45));
        c.drawCircle(x, y, half * 1.25f, p);
        a.icon.setAlpha(alpha);
        a.icon.setBounds((int) (x - half), (int) (y - half),
                (int) (x + half), (int) (y + half));
        a.icon.draw(c);
        boxes.add(new RectF(x - half, y - half, x + half, y + half));
        hits.add(a);
    }

        private void drawDock(Canvas c, float w, float h, boolean wide) {
        if (dock.isEmpty()) return;
        float step = (wide ? 60 : 72) * dp, span = step * (dock.size() - 1);
        float x = wide ? w - 46 * dp : (w - span) / 2;
        float y = wide ? (h - span) / 2 - 20 * dp : h - 120 * dp;
        float pad = (wide ? 30 : 38) * dp;
        RectF panel = new RectF(x - pad, y - pad,
                (wide ? x : x + span) + pad, (wide ? y + span : y) + pad);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x88000000);
        c.drawRoundRect(panel, pad, pad, p);
        line(fade(130), 1);
        c.drawRoundRect(panel, pad, pad, p);
        for (int i = 0; i < dock.size(); i++)
            icon(c, dock.get(i), x + (wide ? 0 : i * step), y + (wide ? i * step : 0),
                    22 * dp, 255);
        }

    private void hud(Canvas c, float cx, float cy, float r, long now) {
        for (int i = 0; i < 2; i++) {
            float rr = r + i * 9 * dp;
            float start = (now / (20f + i * 14)) % 360 * (i == 0 ? 1 : -1);
            RectF ring = new RectF(cx - rr, cy - rr, cx + rr, cy + rr);
            line(fade(170 - i * 70), i == 0 ? 3 : 1);
            c.drawArc(ring, start, 100, false, p);
            c.drawArc(ring, start + 180, 60, false, p);
        }
        float out = r + 18 * dp;
        line(fade(40), 3);
        c.drawCircle(cx, cy, out, p);
        line(accent(), 3);
        c.drawArc(new RectF(cx - out, cy - out, cx + out, cy + out),
                -90, battery * 3.6f, false, p);
        double s = (System.currentTimeMillis() % 60000) / 60000.0 * 2 * Math.PI - Math.PI / 2;
        p.setStyle(Paint.Style.FILL);
        p.setColor(Color.WHITE);
        c.drawCircle(cx + (float) (out * Math.cos(s)), cy + (float) (out * Math.sin(s)),
                4 * dp, p);
    }

    private void background(Canvas c, float w, float h, long now) {
        int top = wall == 1 ? 0xFF1A0530 : wall == 2 ? 0xFF02130A : 0xFF031426;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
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

        float s = (now % 6000) / 700f;
        if (s < 1) {
            line(fade((int) (220 * (1 - s))), 2);
            float x = w * (1 - s), y = h * 0.18f + s * h * 0.15f;
            c.drawLine(x, y, x + 60 * dp, y - 24 * dp, p);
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
    }

    private void readStats(long now) {
        statsAt = now;
        BatteryManager b = (BatteryManager) main.getSystemService(Context.BATTERY_SERVICE);
        ActivityManager am = (ActivityManager) main.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(m);
        battery = b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        ram = (int) (100 - m.availMem * 100 / m.totalMem);
    }

    private void line(int color, float width) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width * dp);
        p.setColor(color);
    }

    private void text(Canvas c, String s, float x, float y, int size, int color, boolean glow) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setTextSize(size * dp);
        if (glow) p.setShadowLayer(14 * dp, 0, 0, accent());
        c.drawText(s, x, y, p);
        p.clearShadowLayer();
    }
}
