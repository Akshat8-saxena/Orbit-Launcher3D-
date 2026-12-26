package com.novaorbit.launcher;

import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.*;

public class OrbitView extends View {
    List<MainActivity.App> apps = new ArrayList<>();
    int style, clock, wall, speed = 1;
    String weather = "";
    private final MainActivity main;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<RectF> boxes = new ArrayList<>();
    private final List<MainActivity.App> hits = new ArrayList<>();
    private final float dp;
    private final GestureDetector gestures;
    private double angle, push;
    private long last;

    OrbitView(MainActivity m) {
        super(m);
        main = m;
        dp = getResources().getDisplayMetrics().density;
        p.setTextAlign(Paint.Align.CENTER);
        gestures = new GestureDetector(m, new GestureDetector.SimpleOnGestureListener() {
            public boolean onDown(MotionEvent e) { push = 0; return true; }
            public boolean onSingleTapUp(MotionEvent e) {
                MainActivity.App a = at(e.getX(), e.getY());
                if (a != null) main.open(a);
                else if (e.getY() > getHeight() - 100 * dp) main.drawer();
                else if (e.getY() < 110 * dp) main.city();
                return true;
            }
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                angle -= dx / (getWidth() * 0.36);
                return true;
            }
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (vy < -1000 && Math.abs(vy) > Math.abs(vx)) main.drawer();
                else push = vx / (getWidth() * 0.36);
                return true;
            }
            public void onLongPress(MotionEvent e) {
                MainActivity.App a = at(e.getX(), e.getY());
                if (a != null) main.appMenu(a); else main.settings();
            }
        });
    }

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
        background(c, w, h);

        long now = SystemClock.uptimeMillis();
        double dt = Math.min(now - last, 50) / 1000.0;
        last = now;
        double auto = speed == 0 ? 0 : speed == 1 ? 0.12 : 0.35;
        angle += (auto + push) * dt;
        push *= Math.pow(0.1, dt);

        float rx = w * 0.36f;
        float ry = style == 1 ? rx : style == 2 ? rx * 0.55f : h * 0.3f;
        float tilt = style == 2 ? -20 : 0;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp);
        p.setColor(0x6650AAFF);
        c.save();
        c.rotate(tilt, cx, cy);
        c.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, p);
        c.restore();
        p.setStyle(Paint.Style.FILL);

        Date date = new Date();
        text(c, android.text.format.DateFormat.getTimeFormat(main).format(date),
                cx, cy, 40, clock == 2);
        if (clock == 1) text(c, android.text.format.DateFormat.format("EEE, d MMM", date)
                .toString(), cx, cy + 30 * dp, 16, false);
        text(c, weather, cx, 80 * dp, 16, false);
        text(c, "▲ All apps", cx, h - 55 * dp, 16, false);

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
            float x = cx + (float) (px * Math.cos(t) - py * Math.sin(t));
            float y = cy + (float) (px * Math.sin(t) + py * Math.cos(t));
            float half = (27 + 5 * (float) Math.sin(a[i])) * dp;
            RectF box = new RectF(x - half, y - half, x + half, y + half);
            apps.get(i).icon.setBounds((int) box.left, (int) box.top,
                    (int) box.right, (int) box.bottom);
            apps.get(i).icon.draw(c);
            boxes.add(box);
            hits.add(apps.get(i));
        }
        postInvalidateOnAnimation();
    }

    private void text(Canvas c, String s, float x, float y, int size, boolean glow) {
        p.setColor(Color.WHITE);
        p.setTextSize(size * dp);
        if (glow) p.setShadowLayer(16 * dp, 0, 0, 0xFF3CA0FF);
        c.drawText(s, x, y, p);
        p.clearShadowLayer();
    }

    private void background(Canvas c, float w, float h) {
        c.drawColor(0xFF050816);
        if (wall == 1) {
            p.setShader(new RadialGradient(w / 2, h / 2, h * 0.6f,
                    0xFF3B1D6E, 0xFF050816, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }
        if (wall == 2) {
            p.setColor(0x3300E5FF);
            p.setStrokeWidth(dp);
            for (float x = 0; x < w; x += 40 * dp) c.drawLine(x, 0, x, h, p);
            for (float y = 0; y < h; y += 40 * dp) c.drawLine(0, y, w, y, p);
        } else {
            p.setColor(0x99FFFFFF);
            Random r = new Random(7);
            for (int i = 0; i < 120; i++)
                c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, r.nextFloat() * 1.5f * dp, p);
        }
    }
}
