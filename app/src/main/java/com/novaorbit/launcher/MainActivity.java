package com.novaorbit.launcher;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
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
        orbit.loadWallpaper(wallFile());
    }

    private File wallFile() {
        return new File(getFilesDir(), "wall.jpg");
    }

    @Override
    protected void onResume() {
        super.onResume();
        apps.clear();
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(query, 0)) {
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

    private App find(String pkg) {
        for (App a : apps) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    private Set<String> pins() {
        return new HashSet<>(prefs.getStringSet("pins", new HashSet<>()));
    }

    private List<String> dockPkgs() {
        String saved = prefs.getString("dock", null);
        if (saved != null) {
            List<String> list = new ArrayList<>(Arrays.asList(saved.split(",")));
            list.remove("");
            return list;
        }
        PackageManager pm = getPackageManager();
        Intent[] wanted = {
                new Intent(Intent.ACTION_DIAL),
                new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://google.com")),
                new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)};
        List<String> found = new ArrayList<>();
        for (Intent i : wanted) {
            List<ResolveInfo> options = new ArrayList<>();
            ResolveInfo best = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (best != null) options.add(best);
            options.addAll(pm.queryIntentActivities(i, 0));
            for (ResolveInfo r : options) {
                String pkg = r.activityInfo.packageName;
                if (find(pkg) != null) {
                    if (!found.contains(pkg)) found.add(pkg);
                    break;
                }
            }
        }
        return found;
    }

    private int score(App a) {
        return (pins().contains(a.pkg) ? 1000000 : 0) + prefs.getInt(a.pkg, 0);
    }

    private void refresh() {
        List<App> dock = new ArrayList<>();
        for (String pkg : dockPkgs()) {
            App a = find(pkg);
            if (a != null) dock.add(a);
        }
        List<App> top = new ArrayList<>(apps);
        top.removeAll(dock);
        top.sort((a, b) -> score(b) - score(a));
        orbit.apps = top.subList(0, Math.min(12, top.size()));
        orbit.dock = dock;
        orbit.style = prefs.getInt("orbit", 0);
        orbit.clock = prefs.getInt("clock", 0);
        orbit.wall = prefs.getInt("wall", 0);
        orbit.speed = prefs.getInt("speed", 1);
        orbit.haptic = prefs.getBoolean("haptic", true);
        orbit.parallax = prefs.getBoolean("parallax", true);
        orbit.name = prefs.getString("name", "");
        orbit.weather = prefs.getString("weather", "Set city ›");
        orbit.invalidate();
    }

    void open(App a, View from, int x, int y) {
        Intent i = getPackageManager().getLaunchIntentForPackage(a.pkg);
        if (i == null) return;
        prefs.edit().putInt(a.pkg, prefs.getInt(a.pkg, 0) + 1).apply();
        startActivity(i, ActivityOptions.makeScaleUpAnimation(from, x, y, 1, 1).toBundle());
    }

    void appMenu(App a) {
        Set<String> pins = pins();
        List<String> dock = dockPkgs();
        boolean pinned = pins.contains(a.pkg), docked = dock.contains(a.pkg);
        String[] items = {pinned ? "Unpin from orbit" : "Pin to orbit",
                docked ? "Remove from dock" : "Add to dock", "App info"};
        new AlertDialog.Builder(this).setTitle(a.name).setItems(items, (d, i) -> {
            if (i == 0) {
                if (pinned) pins.remove(a.pkg); else pins.add(a.pkg);
                prefs.edit().putStringSet("pins", pins).apply();
            } else if (i == 1) {
                if (docked) dock.remove(a.pkg);
                else if (dock.size() < 4) dock.add(a.pkg);
                else Toast.makeText(this, "Dock is full", Toast.LENGTH_SHORT).show();
                prefs.edit().putString("dock", TextUtils.join(",", dock)).apply();
            } else {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + a.pkg)));
            }
            refresh();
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
        grid.setOnItemClickListener((p, v, i, id) -> {
            open(shown.get(i), v, v.getWidth() / 2, v.getHeight() / 2);
            dialog.dismiss();
        });
        grid.setOnItemLongClickListener((p, v, i, id) -> { appMenu(shown.get(i)); return true; });
        box.addView(search);
        box.addView(grid);
        dialog.setContentView(box);
        dialog.show();
    }

    void settings() {
        String[] items = {"Orbit style", "Clock style", "Theme", "Spin speed",
                "Wallpaper photo", "Remove photo",
                "Haptics: " + (orbit.haptic ? "On" : "Off"),
                "Parallax: " + (orbit.parallax ? "On" : "Off"),
                "Your name", "Weather city"};
        new AlertDialog.Builder(this).setTitle("Settings").setItems(items, (d, i) -> {
            if (i == 0) pick("orbit", "Ellipse", "Circle", "Tilted");
            else if (i == 1) pick("clock", "Glow digital", "Minimal");
            else if (i == 2) pick("wall", "Cyan HUD", "Neon Magenta", "Matrix Green");
            else if (i == 3) pick("speed", "Off", "Slow", "Fast");
            else if (i == 4) startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 1);
            else if (i == 5) {
                wallFile().delete();
                orbit.loadWallpaper(wallFile());
            } else if (i == 6) toggle("haptic");
            else if (i == 7) toggle("parallax");
            else if (i == 8) ask("name", "Your name");
            else city();
        }).show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 1 || result != RESULT_OK || data == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData());
             OutputStream out = new FileOutputStream(wallFile())) {
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
        } catch (IOException e) {
            Toast.makeText(this, "Could not load photo", Toast.LENGTH_SHORT).show();
        }
        orbit.loadWallpaper(wallFile());
    }

    private void toggle(String key) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, true)).apply();
        refresh();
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
        ask("city", "Weather city");
    }

    private void ask(String key, String title) {
        EditText input = new EditText(this);
        input.setText(prefs.getString(key, ""));
        new AlertDialog.Builder(this).setTitle(title).setView(input)
                .setPositiveButton("Save", (d, i) -> {
                    prefs.edit().putString(key, input.getText().toString().trim()).apply();
                    if (key.equals("city")) weather();
                    refresh();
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
