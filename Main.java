package com.example.glassphone;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.io.InputStream;
import java.text.Collator;
import java.util.*;

public class Main extends Activity {
    interface Pick { void pick(int i); }

    static class App {
        String pkg, cls, label, search;
        Bitmap icon;
        String key() { return pkg + "/" + cls; }
    }

    SharedPreferences prefs;
    private Bitmap wall, ccBack;
    private List<App> apps = new ArrayList<App>();
    private final List<App> shown = new ArrayList<App>();
    private BaseAdapter adapter;
    private FrameLayout root, scene;
    private View dim;
    private LinearLayout page, dock;
    private GridView grid;
    private FrameLayout drawer;
    private Control control;
    private View sheet;
    private boolean loading, reload;

    int dp(float f) { return Math.round(getResources().getDisplayMetrics().density * f); }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { loadApps(); }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getPreferences(0);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        android.util.DisplayMetrics m = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(m);
        Glass.screenW = Math.max(1, m.widthPixels);
        Glass.screenH = Math.max(1, m.heightPixels);
        Glass.density = m.density;
        InputStream in = null;
        try {
            in = getAssets().open("wall.png");
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            wall = BitmapFactory.decodeStream(in, null, opts);
        } catch (Exception e) {
            wall = null;
        } finally {
            if (in != null) try { in.close(); } catch (Exception ignored) { }
        }
        applyGlass();
        build();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        loadApps();
    }

    @Override protected void onDestroy() {
        try { unregisterReceiver(packages); } catch (Exception ignored) { }
        if (control != null) control.release();
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        if (control != null) control.refresh();
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        closeSheet();
        closeControl();
        closeDrawer(false);
    }

    @Override public void onBackPressed() {
        if (sheet != null) closeSheet();
        else if (control.getVisibility() == View.VISIBLE) dismissControl();
        else if (drawer.getVisibility() == View.VISIBLE) closeDrawer(true);
    }

    private static int clampIdx(int idx, int len) {
        return idx < 0 ? 0 : (idx >= len ? len - 1 : idx);
    }

    private void applyGlass() {
        int[] tints = {0x1effffff, 0x40101828, 0x40206cd8, 0x40d0508c, 0x40208c64};
        float[] bends = {0f, .6f, 1f, 1.6f};
        int[] blurs = {0, 2, 4, 7};
        Glass.tint = tints[clampIdx(prefs.getInt("tint", 1), tints.length)];
        Glass.bend = bends[clampIdx(prefs.getInt("bend", 2), bends.length)];
        if (wall != null) Glass.backdrop = Glass.blur(wall, Glass.screenW, Glass.screenH, blurs[clampIdx(prefs.getInt("blur", 1), blurs.length)]);
        if (root != null) invalidateTree(root);
    }

    private void invalidateTree(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) invalidateTree(((ViewGroup) v).getChildAt(i));
    }

    void glassMenu() {
        final String[] keys = {"tint", "blur", "bend"};
        final String[][] options = {{"Clear", "Smoke", "Blue", "Pink", "Green"}, {"None", "Light", "Medium", "Heavy"}, {"Flat", "Gentle", "Liquid", "Extra"}};
        final String[] titles = {"Tint", "Blur", "Refraction"};
        final int[] def = {1, 1, 2};
        String[] rows = new String[3];
        for (int i = 0; i < 3; i++) rows[i] = titles[i] + ":  " + options[i][clampIdx(prefs.getInt(keys[i], def[i]), options[i].length)];
        sheet("Glass style (tap to change)", rows, new Pick() {
            public void pick(int i) {
                prefs.edit().putInt(keys[i], (prefs.getInt(keys[i], def[i]) + 1) % options[i].length).apply();
                applyGlass();
                glassMenu();
            }
        });
    }

    private TextView text(String s, float sp) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(-1);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(dp(4), 0, dp(1), 0xcc000000);
        return t;
    }

    void sheet(String title, String[] items, final Pick pick) {
        closeSheet();
        final FrameLayout shade = new FrameLayout(this);
        shade.setBackgroundColor(0x55000000);
        shade.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { closeSheet(); } });
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        Glass g = new Glass(box, 32);
        g.overlay = 0x66000000;
        box.setBackground(g);
        box.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.setClickable(true);
        box.addView(text(title, 16), -1, -2);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < items.length; i++) {
            final int n = i;
            TextView row = text(items[i], 15);
            row.setPadding(0, dp(13), 0, dp(13));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { closeSheet(); pick.pick(n); }
            });
            list.addView(row, -1, -2);
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        box.addView(sv, new LinearLayout.LayoutParams(-1, -2, 1));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(14), dp(80), dp(14), dp(48));
        shade.addView(box, lp);
        sheet = shade;
        root.addView(shade, -1, -1);
    }

    private void closeSheet() {
        if (sheet != null) root.removeView(sheet);
        sheet = null;
    }

    /** Lightweight dim overlay replacing RenderEffect GPU blur for smooth 60 FPS on MIUI. */
    private void blurScene(boolean on) {
        if (dim != null) dim.setBackgroundColor(on ? 0x55000000 : 0x14000000);
    }

    private void openDrawer() {
        if (control.getVisibility() == View.VISIBLE) closeControl();
        grid.setSelection(0);
        blurScene(true);
        drawer.animate().cancel();
        drawer.setVisibility(View.VISIBLE);
        drawer.setTranslationY(root.getHeight() / 3f);
        drawer.setAlpha(0f);
        page.setVisibility(View.INVISIBLE);
        drawer.animate().translationY(0f).alpha(1f).withLayer().setDuration(200)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(new Runnable() {
            public void run() { invalidateTree(drawer); }
        });
    }

    private void closeDrawer(boolean animate) {
        if (drawer.getVisibility() != View.VISIBLE) return;
        closeSheet();
        drawer.animate().cancel();
        drawer.setVisibility(View.GONE);
        drawer.setTranslationY(0f);
        drawer.setAlpha(1f);
        page.setVisibility(View.VISIBLE);
        blurScene(false);
        if (animate) {
            page.animate().cancel();
            page.setAlpha(0f);
            page.animate().alpha(1f).setDuration(160);
        } else {
            page.setAlpha(1f);
        }
    }

    void openControl() {
        if (control.getVisibility() == View.VISIBLE) return;
        if (drawer.getVisibility() == View.VISIBLE) closeDrawer(false);
        control.animate().cancel();
        blurScene(true);
        page.setVisibility(View.INVISIBLE);
        control.setVisibility(View.VISIBLE);
        control.setAlpha(0f);
        control.setTranslationY(-dp(60));
        if (wall != null) {
            if (ccBack == null) ccBack = Glass.blur(wall, Glass.screenW, Glass.screenH, 7);
            android.graphics.drawable.BitmapDrawable bg = new android.graphics.drawable.BitmapDrawable(getResources(), ccBack);
            bg.setColorFilter(0xff666666, PorterDuff.Mode.MULTIPLY);
            control.setBackground(bg);
        }
        control.refresh();
        control.animate().alpha(1f).translationY(0f).withLayer().setDuration(260)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(new Runnable() {
            public void run() { invalidateTree(control); }
        });
    }

    void dismissControl() {
        control.animate().cancel();
        control.animate().alpha(0f).translationY(-root.getHeight() / 3f).withLayer().setDuration(220)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(new Runnable() { public void run() { closeControl(); } });
    }

    void closeControl() {
        if (control.getVisibility() != View.VISIBLE) return;
        control.animate().cancel();
        control.setEditing(false);
        control.setVisibility(View.GONE);
        control.setTranslationY(0f);
        control.setAlpha(1f);
        page.setVisibility(View.VISIBLE);
        page.setAlpha(1f);
        blurScene(false);
    }

    private void build() {
        root = new FrameLayout(this) {
            float x, y;
            boolean eligible;
            // the grid claims drags even at the top of the list; refuse so swipe-down can close the drawer
            @Override public void requestDisallowInterceptTouchEvent(boolean disallow) {
                if (disallow && drawer.getVisibility() == VISIBLE && !grid.canScrollVertically(-1)) return;
                super.requestDisallowInterceptTouchEvent(disallow);
            }
            private boolean swipe(MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    x = e.getX(); y = e.getY();
                    eligible = sheet == null && control.getVisibility() != VISIBLE;
                } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && eligible) {
                    float dx = Math.abs(e.getX() - x), dy = e.getY() - y;
                    if (Math.abs(dy) < dp(60) || Math.abs(dy) < 2 * dx) return false;
                    if (drawer.getVisibility() == VISIBLE) {
                        if (dy < 0 || grid.canScrollVertically(-1)) return false;
                        closeDrawer(true);
                    } else if (dy > 0) openControl();
                    else openDrawer();
                    eligible = false;
                    return true;
                }
                return false;
            }
            @Override public boolean onInterceptTouchEvent(MotionEvent e) { return swipe(e); }
            @Override public boolean onTouchEvent(MotionEvent e) {
                if (e.getActionMasked() != MotionEvent.ACTION_DOWN) swipe(e);
                return true;
            }
        };
        scene = new FrameLayout(this);
        ImageView back = new ImageView(this);
        back.setImageBitmap(wall);
        back.setScaleType(ImageView.ScaleType.CENTER_CROP);
        scene.addView(back, -1, -1);
        dim = new View(this);
        dim.setBackgroundColor(0x14000000);
        scene.addView(dim, -1, -1);
        root.addView(scene, -1, -1);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setFocusableInTouchMode(true);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(68);
        time.setTextColor(-1);
        time.setGravity(Gravity.CENTER);
        try { time.setTypeface(Typeface.createFromAsset(getAssets(), "o.ttf")); } catch (Exception e) { time.setTypeface(Typeface.DEFAULT); }
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextColor(0xeeffffff);
        date.setGravity(Gravity.CENTER);
        page.addView(time, -1, -2);
        page.addView(date, -1, -2);

        page.addView(new View(this), new LinearLayout.LayoutParams(-1, 0, 1));

        grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(dp(18));
        grid.setVerticalScrollBarEnabled(false);
        grid.setSelector(android.R.color.transparent);
        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View old, ViewGroup parent) {
                LinearLayout cell = old != null ? (LinearLayout) old : cell(true);
                bind(cell, shown.get(i));
                return cell;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int i, long id) { launch(v, shown.get(i)); }
        });
        grid.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> p, View v, int i, long id) { menu(shown.get(i)); return true; }
        });

        dock = new LinearLayout(this);
        dock.setBackground(new Glass(dock, 100));
        dock.setPadding(dp(16), dp(12), dp(16), dp(12));
        dock.setMinimumHeight(dp(80));
        LinearLayout.LayoutParams d = new LinearLayout.LayoutParams(-1, -2);
        d.topMargin = dp(10);
        d.leftMargin = d.rightMargin = dp(4);
        page.addView(dock, d);
        root.addView(page, -1, -1);

        drawer = new FrameLayout(this);
        FrameLayout panel = new FrameLayout(this);
        Glass g = new Glass(panel, 36);
        g.overlay = 0x33000000;
        panel.setBackground(g);
        panel.setPadding(dp(8), dp(14), dp(8), dp(8));
        grid.setVerticalSpacing(dp(22));
        grid.setOverScrollMode(View.OVER_SCROLL_NEVER);
        panel.addView(grid, -1, -1);
        drawer.addView(panel, -1, -1);
        drawer.setVisibility(View.GONE);
        root.addView(drawer, -1, -1);

        control = new Control(this);
        control.setVisibility(View.GONE);
        root.addView(control, -1, -1);

        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                int top = in.getSystemWindowInsetTop(), bottom = in.getStableInsetBottom();
                page.setPadding(dp(14), top + dp(8), dp(14), bottom + dp(10));
                control.setPadding(0, top, 0, bottom);
                drawer.setPadding(dp(8), top + dp(4), dp(8), bottom + dp(8));
                return in;
            }
        });
        setContentView(root);
        page.requestFocus();
    }

    /** Labels and icons are prepared once, off the UI thread. */
    private void loadApps() {
        if (loading) { reload = true; return; }
        loading = true;
        final PackageManager pm = getPackageManager();
        final int size = dp(56);
        new Thread() {
            @Override public void run() {
                final List<App> out = new ArrayList<App>();
                for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                    if (r.activityInfo.packageName.equals(getPackageName())) continue;
                    try {
                        App a = new App();
                        a.pkg = r.activityInfo.packageName;
                        a.cls = r.activityInfo.name;
                        a.label = r.loadLabel(pm).toString();
                        a.search = a.label.toLowerCase(Locale.getDefault());
                        Drawable icon = r.loadIcon(pm);
                        a.icon = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                        icon.setBounds(0, 0, size, size);
                        icon.draw(new Canvas(a.icon));
                        out.add(a);
                    } catch (Exception e) {
                        android.util.Log.w("GlassHome", "skipped app", e);
                    }
                }
                final Collator order = Collator.getInstance();
                Collections.sort(out, new Comparator<App>() {
                    public int compare(App a, App b) { return order.compare(a.label, b.label); }
                });
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing() || isDestroyed()) { loading = false; return; }
                        apps = out;
                        loading = false;
                        shown.clear();
                        shown.addAll(apps);
                        adapter.notifyDataSetChanged();
                        fillDock();
                        if (reload) { reload = false; loadApps(); }
                    }
                });
            }
        }.start();
    }

    private LinearLayout cell(boolean label) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(new ImageView(this), dp(56), dp(56));
        if (label) {
            TextView t = text("", 12);
            t.setSingleLine();
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(dp(3), dp(5), dp(3), 0);
            c.addView(t, -1, -2);
        }
        return c;
    }

    private void bind(LinearLayout c, App a) {
        ((ImageView) c.getChildAt(0)).setImageBitmap(a.icon);
        c.setContentDescription(a.label);
        if (c.getChildCount() > 1) ((TextView) c.getChildAt(1)).setText(a.label);
    }

    private List<String> dockKeys() {
        String s = prefs.getString("dock2", null);
        if (s != null) return new ArrayList<String>(s.length() == 0 ? new ArrayList<String>() : Arrays.asList(s.split(",")));
        List<String> out = new ArrayList<String>();
        Intent[] wanted = {new Intent(Intent.ACTION_DIAL), new Intent(Intent.ACTION_VIEW, Uri.parse("sms:")),
                new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com")), new Intent("android.media.action.STILL_IMAGE_CAMERA")};
        for (Intent i : wanted) {
            ResolveInfo r = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (r == null) continue;
            for (App a : apps) if (a.pkg.equals(r.activityInfo.packageName)) { out.add(a.key()); break; }
        }
        return out;
    }

    private void fillDock() {
        dock.removeAllViews();
        for (String key : dockKeys()) for (final App a : apps) {
            if (!a.key().equals(key)) continue;
            final LinearLayout c = cell(false);
            bind(c, a);
            c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { launch(v, a); } });
            c.setOnLongClickListener(new View.OnLongClickListener() { public boolean onLongClick(View v) { menu(a); return true; } });
            dock.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
            break;
        }
    }

    private void launch(View v, App a) {
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(a.pkg, a.cls)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
                    android.app.ActivityOptions.makeClipRevealAnimation(v, 0, 0, v.getWidth(), v.getHeight()).toBundle());
        } catch (Exception e) {
            toast("Couldn't open " + a.label);
        }
    }

    private void menu(final App a) {
        final List<String> keys = dockKeys();
        final boolean docked = keys.contains(a.key());
        sheet(a.label, new String[]{docked ? "Remove from dock" : "Add to dock", "App info"}, new Pick() {
            public void pick(int i) {
                if (i == 1) {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)));
                    return;
                }
                // drop entries for uninstalled apps so they don't use up dock slots
                Set<String> installed = new HashSet<String>();
                for (App x : apps) installed.add(x.key());
                keys.retainAll(installed);
                if (docked) keys.remove(a.key());
                else if (keys.size() < 5) keys.add(a.key());
                else toast("Dock is full");
                prefs.edit().putString("dock2", TextUtils.join(",", keys)).apply();
                fillDock();
            }
        });
    }
}
