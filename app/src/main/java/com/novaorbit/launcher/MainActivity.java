package com.novaorbit.launcher;

import android.app.*;
import android.content.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.*;
import java.util.*;

public class MainActivity extends Activity {
    static class App {
        String name, pkg;
        Drawable icon;
    }
    private OrbitView orbit;
    private final List<App> apps = new ArrayList<>();
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("orbit", MODE_PRIVATE);
        orbit = new OrbitView(this);
        setContentView(orbit);
    }

    @Override
    protected void onResume() {
        super.onResume();
        apps.clear();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(query, 0)) {
            if (r.activityInfo.packageName.equals(getPackageName())) continue;
            App a = new App();
            a.name = r.loadLabel(getPackageManager()).toString();
            a.pkg = r.activityInfo.packageName;
            a.icon = r.loadIcon(getPackageManager());
            apps.add(a);
        }
        apps.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        refresh();
        if (System.currentTimeMillis() - prefs.getLong("weatherAt", 0) > 1800000) weather();
    }

    private Set<String> pins() {
        return new HashSet<>(prefs.getStringSet("pins", new HashSet<>()));
    }

    private int score(App a) {
        return (pins().contains(a.pkg) ? 1000000 : 0) + prefs.getInt(a.pkg, 0);
    }

    private void refresh() {
        List<App> top = new ArrayList<>(apps);
        top.sort((a, b) -> score(b) - score(a));
        orbit.apps = top.subList(0, Math.min(12, top.size()));
        orbit.style = prefs.getInt("orbit", 0);
        orbit.clock = prefs.getInt("clock", 0);
        orbit.wall = prefs.getInt("wall", 0);
        orbit.speed = prefs.getInt("speed", 1);
        orbit.weather = prefs.getString("weather", "Set city ›");
        orbit.invalidate();
    }

    void open(App a) {
        Intent i = getPackageManager().getLaunchIntentForPackage(a.pkg);
        if (i == null) return;
        prefs.edit().putInt(a.pkg, prefs.getInt(a.pkg, 0) + 1).apply();
        startActivity(i);
    }

    void appMenu(App a) {
        boolean pinned = pins().contains(a.pkg);
        String[] items = {pinned ? "Unpin from orbit" : "Pin to orbit", "App info"};
        new AlertDialog.Builder(this).setTitle(a.name).setItems(items, (d, i) -> {
            if (i == 0) {
                Set<String> p = pins();
                if (pinned) p.remove(a.pkg); else p.add(a.pkg);
                prefs.edit().putStringSet("pins", p).apply();
                refresh();
            } else {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + a.pkg)));
            }
        }).show();
    }

    void drawer() {
        Dialog dialog = new Dialog(this, android.R.style.Theme_Material_NoActionBar);
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(0xF2030A18);
        box.setPadding((int) (10 * dp), (int) (16 * dp), (int) (10 * dp), 0);
        EditText search = new EditText(this);
        search.setHint("Search apps");
        search.setSingleLine();
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(30 * dp);
        pill.setStroke((int) (2 * dp), orbit.accent());
        search.setBackground(pill);
        search.setPadding((int) (20 * dp), (int) (12 * dp), (int) (20 * dp), (int) (12 * dp));
        GridView grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing((int) (18 * dp));
        grid.setPadding(0, (int) (18 * dp), 0, 0);
        List<App> shown = new ArrayList<>(apps);
        int size = (int) (52 * dp);
        ArrayAdapter<App> adapter = new ArrayAdapter<App>(this,
                android.R.layout.simple_list_item_1, shown) {
            @Override
            public View getView(int pos, View old, ViewGroup parent) {
                TextView t = (TextView) super.getView(pos, old, parent);
                App a = getItem(pos);
                t.setText(a.name);
                t.setTextSize(12);
                t.setSingleLine();
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setGravity(Gravity.CENTER);
                t.setPadding(0, 0, 0, 0);
                Drawable icon = a.icon.getConstantState().newDrawable().mutate();
                icon.setAlpha(255);
                icon.setBounds(0, 0, size, size);
                t.setCompoundDrawables(null, icon, null, null);
                return t;
            }
        };
        grid.setAdapter(adapter);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                String q = s.toString().toLowerCase();
                shown.clear();
                for (App a : apps) if (a.name.toLowerCase().contains(q)) shown.add(a);
                adapter.notifyDataSetChanged();
            }
        });
        grid.setOnItemClickListener((p, v, i, id) -> { dialog.dismiss(); open(shown.get(i)); });
        grid.setOnItemLongClickListener((p, v, i, id) -> { appMenu(shown.get(i)); return true; });
        box.addView(search);
        box.addView(grid);
        dialog.setContentView(box);
        dialog.show();
    }

    void settings() {
        String[] items = {"Orbit style", "Clock style", "Theme", "Spin speed", "Weather city"};
        new AlertDialog.Builder(this).setTitle("Settings").setItems(items, (d, i) -> {
            if (i == 0) pick("orbit", "Ellipse", "Circle", "Tilted");
            else if (i == 1) pick("clock", "Time only", "With date");
            else if (i == 2) pick("wall", "Cyan HUD", "Neon Magenta", "Matrix Green");
            else if (i == 3) pick("speed", "Off", "Slow", "Fast");
            else city();
        }).show();
    }

    private void pick(String key, String... names) {
        int current = prefs.getInt(key, key.equals("speed") ? 1 : 0);
        new AlertDialog.Builder(this).setSingleChoiceItems(names,
                Math.min(current, names.length - 1), (d, i) -> {
            prefs.edit().putInt(key, i).apply();
            refresh();
            d.dismiss();
        }).show();
    }

    void city() {
        EditText input = new EditText(this);
        input.setText(prefs.getString("city", ""));
        input.setHint("e.g. Moradabad");
        new AlertDialog.Builder(this).setTitle("Weather city").setView(input)
                .setPositiveButton("Save", (d, i) -> {
                    prefs.edit().putString("city", input.getText().toString().trim()).apply();
                    weather();
                }).show();
    }

    private void weather() {
        String city = prefs.getString("city", "");
        if (city.isEmpty()) return;
        new Thread(() -> {
            try {
                JSONObject place = get("https://geocoding-api.open-meteo.com/v1/search?count=1&name="
                        + URLEncoder.encode(city, "UTF-8"))
                        .getJSONArray("results").getJSONObject(0);
                double temp = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m&latitude="
                        + place.getDouble("latitude") + "&longitude=" + place.getDouble("longitude"))
                        .getJSONObject("current").getDouble("temperature_2m");
                prefs.edit().putString("weather", Math.round(temp) + "°C " + city)
                        .putLong("weatherAt", System.currentTimeMillis()).apply();
                runOnUiThread(this::refresh);
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Weather unavailable",
                        Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream();
             Scanner s = new Scanner(in, "UTF-8").useDelimiter("\\A")) {
            return new JSONObject(s.next());
        }
    }

    @Override
    public void onBackPressed() {}
}
