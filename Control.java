package com.example.glassphone;

import android.app.NotificationManager;
import android.content.*;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

/** The customisable control centre (caches toggle & slider state to avoid IPC during draws). */
class Control extends FrameLayout {
    static final String[] IDS = {"net", "media", "bright", "volume", "torch", "rotate", "dnd", "ringer",
            "camera", "calc", "clock", "saver", "settings"};
    static final String[] NAMES = {"Connectivity", "Media", "Brightness", "Volume", "Torch", "Rotation lock",
            "Do not disturb", "Silent", "Camera", "Calculator", "Alarms", "Battery saver", "Settings"};
    static final String DEFAULT = "net:2:2,media:2:2,rotate:1:1,ringer:1:1,bright:1:2,volume:1:2,dnd:2:1,torch:1:1,clock:1:1,calc:1:1,camera:1:1,settings:1:1";
    private static final String[] TOGGLE_KEYS = {"torch", "airplane", "wifi", "bt", "data", "rotate", "dnd", "ringer", "saver"};

    final Main main;
    boolean editing, sliderHeld;
    private float startX, startY, lastY, speed;
    private long lastTime;
    private boolean closing;
    private final List<Tile> tiles = new ArrayList<Tile>();
    private final Map<String, Boolean> activeCache = new HashMap<String, Boolean>();
    private float brightCache = 0.5f;
    private float volumeCache = 0.5f;
    private final ScrollView scroll;
    private final ViewGroup board;
    private final TextView edit, add, style;
    private CameraManager camera;
    private String torchId;
    private boolean torch;
    private CameraManager.TorchCallback torchWatch;

    Control(Main m) {
        super(m);
        main = m;
        setBackgroundColor(0x99000000);
        setClickable(true);
        LinearLayout column = new LinearLayout(m);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(m.dp(26), m.dp(8), m.dp(18), m.dp(8));
        LinearLayout bar = new LinearLayout(m);
        add = button("+"); edit = button("Edit"); style = button("Glass");
        bar.addView(add, new LinearLayout.LayoutParams(m.dp(44), m.dp(44)));
        bar.addView(new View(m), new LinearLayout.LayoutParams(0, 1, 1));
        bar.addView(edit, new LinearLayout.LayoutParams(-2, m.dp(44)));
        bar.addView(style, new LinearLayout.LayoutParams(-2, m.dp(44)));
        bar.setPadding(0, m.dp(4), 0, m.dp(20));
        column.addView(bar, -1, -2);
        board = new Board(m);
        scroll = new ScrollView(m);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(board, -1, -2);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        addView(column, -1, -1);
        edit.setOnClickListener(new OnClickListener() { public void onClick(View v) { setEditing(!editing); } });
        add.setOnClickListener(new OnClickListener() { public void onClick(View v) { addMenu(); } });
        style.setOnClickListener(new OnClickListener() { public void onClick(View v) { main.glassMenu(); } });

        try {
            camera = (CameraManager) m.getSystemService(Context.CAMERA_SERVICE);
            if (camera != null) {
                for (String id : camera.getCameraIdList()) {
                    Boolean flash = camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (flash != null && flash) { torchId = id; break; }
                }
                if (torchId != null) {
                    torchWatch = new CameraManager.TorchCallback() {
                        @Override public void onTorchModeChanged(String id, boolean on) {
                            if (torchId != null && torchId.equals(id)) {
                                torch = on;
                                activeCache.put("torch", on);
                                for (Tile t : tiles) if ("torch".equals(t.id)) t.invalidate();
                            }
                        }
                    };
                    camera.registerTorchCallback(torchWatch, null);
                }
            }
        } catch (Exception e) { torchId = null; }
        load();
    }

    /** Swipe up anywhere (except on a slider) to close; the panel follows the finger. */
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        float x = e.getRawX(), y = e.getRawY();
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            animate().cancel();
            setTranslationY(0f);
            setAlpha(1f);
            startX = x; startY = lastY = y; speed = 0;
            lastTime = e.getEventTime();
            closing = sliderHeld = false;
            return super.dispatchTouchEvent(e);
        }
        if (action == MotionEvent.ACTION_MOVE) {
            long dt = e.getEventTime() - lastTime;
            if (dt > 0) speed = (y - lastY) / dt;
            lastY = y;
            lastTime = e.getEventTime();
            float up = startY - y;
            if (!closing && !editing && !sliderHeld && !scroll.canScrollVertically(1)
                    && up > ViewConfiguration.get(main).getScaledTouchSlop() && up > Math.abs(x - startX) * 1.5f) {
                closing = true;
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
            if (closing) {
                float move = Math.min(0f, y - startY);
                setTranslationY(move);
                setAlpha(Math.max(0.3f, 1f + move / Math.max(1, getHeight())));
                return true;
            }
        }
        if (closing && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            closing = false;
            if (action == MotionEvent.ACTION_UP && (startY - y > main.dp(90) || speed < -0.6f * Glass.density)) main.dismissControl();
            else animate().translationY(0f).alpha(1f).setDuration(180);
            return true;
        }
        return closing || super.dispatchTouchEvent(e);
    }

    void release() {
        try {
            if (torchWatch != null && camera != null) camera.unregisterTorchCallback(torchWatch);
        } catch (Exception ignored) { }
    }

    private TextView button(String s) {
        TextView t = new TextView(main);
        t.setText(s);
        t.setTextColor(-1);
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        t.setPadding(main.dp(14), 0, main.dp(14), 0);
        t.setShadowLayer(main.dp(3), 0, 1, 0xaa000000);
        t.setBackground(new Glass(t, 22));
        return t;
    }

    String label(String id) {
        int i = Arrays.asList(IDS).indexOf(id);
        return i < 0 ? id : NAMES[i];
    }

    private void load() {
        tiles.clear();
        board.removeAllViews();
        for (String s : main.prefs.getString("tiles", DEFAULT).split(",")) {
            String[] a = s.split(":");
            if (a.length == 3 && Arrays.asList(IDS).contains(a[0])) {
                try {
                    int w = Math.max(1, Math.min(4, Integer.parseInt(a[1])));
                    int h = Math.max(1, Math.min(4, Integer.parseInt(a[2])));
                    put(a[0], w, h);
                } catch (NumberFormatException ignored) { }
            }
        }
        refresh();
    }

    private void put(String id, int w, int h) {
        Tile t = new Tile(this, id, w, h);
        tiles.add(t);
        board.addView(t);
    }

    private void save() {
        StringBuilder b = new StringBuilder();
        for (Tile t : tiles) b.append(t.id).append(':').append(t.w).append(':').append(t.h).append(',');
        main.prefs.edit().putString("tiles", b.toString()).apply();
    }

    void setEditing(boolean on) {
        editing = on;
        edit.setText(on ? "Done" : "Edit");
        refresh();
    }

    void refresh() {
        for (String k : TOGGLE_KEYS) activeCache.put(k, queryActive(k));
        brightCache = queryLevel("bright");
        volumeCache = queryLevel("volume");
        for (Tile t : tiles) t.invalidate();
    }

    void remove(Tile t) { tiles.remove(t); board.removeView(t); save(); }

    void resize(Tile t) {
        int[][] sizes;
        if (t.slider()) sizes = new int[][]{{1, 2}, {2, 1}, {4, 1}};
        else if (t.id.equals("net")) sizes = new int[][]{{2, 2}, {4, 4}};
        else if (t.id.equals("media")) sizes = new int[][]{{2, 2}, {4, 1}, {4, 2}};
        else sizes = new int[][]{{1, 1}, {2, 1}, {2, 2}};
        int next = 0;
        for (int i = 0; i < sizes.length; i++) if (sizes[i][0] == t.w && sizes[i][1] == t.h) next = (i + 1) % sizes.length;
        t.w = sizes[next][0];
        t.h = sizes[next][1];
        board.requestLayout();
        t.invalidate();
        save();
    }

    void drop(Tile t, float x, float y) {
        int target = -1;
        for (int i = 0; i < tiles.size(); i++) {
            Tile o = tiles.get(i);
            if (o != t && x >= o.getLeft() && x < o.getRight() && y >= o.getTop() && y < o.getBottom()) target = i;
        }
        t.setTranslationX(0);
        t.setTranslationY(0);
        t.setElevation(0);
        if (target >= 0) { tiles.remove(t); tiles.add(target, t); save(); }
        board.requestLayout();
    }

    private void addMenu() {
        final List<String> ids = new ArrayList<String>();
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < IDS.length; i++) {
            boolean used = false;
            for (Tile t : tiles) used |= t.id.equals(IDS[i]);
            if (!used) { ids.add(IDS[i]); names.add(NAMES[i]); }
        }
        if (ids.isEmpty()) { main.toast("All controls are already added"); return; }
        main.sheet("Add control", names.toArray(new String[0]), new Main.Pick() {
            public void pick(int i) {
                String id = ids.get(i);
                boolean tall = id.equals("bright") || id.equals("volume");
                boolean big = id.equals("net") || id.equals("media");
                put(id, big ? 2 : 1, big || tall ? 2 : 1);
                save();
                refresh();
            }
        });
    }

    private AudioManager audio() { return (AudioManager) main.getSystemService(Context.AUDIO_SERVICE); }

    private boolean global(String key) { return Settings.Global.getInt(main.getContentResolver(), key, 0) == 1; }

    boolean active(String id) {
        Boolean b = activeCache.get(id);
        return b != null && b;
    }

    private boolean queryActive(String id) {
        try {
            switch (id) {
                case "torch": return torch;
                case "airplane": return global(Settings.Global.AIRPLANE_MODE_ON);
                case "wifi": return global(Settings.Global.WIFI_ON);
                case "bt": return global("bluetooth_on");
                case "data": return global("mobile_data");
                case "rotate": return Settings.System.getInt(main.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 1) == 0;
                case "dnd":
                    NotificationManager nm = (NotificationManager) main.getSystemService(Context.NOTIFICATION_SERVICE);
                    return nm != null && nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
                case "ringer":
                    AudioManager am = audio();
                    return am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
                case "saver":
                    PowerManager pm = (PowerManager) main.getSystemService(Context.POWER_SERVICE);
                    return pm != null && pm.isPowerSaveMode();
            }
        } catch (Exception e) { return false; }
        return false;
    }

    float level(String id) {
        return id.equals("volume") ? volumeCache : brightCache;
    }

    private float queryLevel(String id) {
        try {
            if (id.equals("volume")) {
                AudioManager am = audio();
                if (am == null) return 0.5f;
                int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                return Math.max(0f, Math.min(1f, am.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max));
            }
            // MIUI may use a wider raw range than 255; square root approximates the system slider curve
            int raw = Settings.System.getInt(main.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
            return (float) Math.sqrt(Math.max(0f, Math.min(1f, raw / (float) maxBrightness())));
        } catch (Exception e) {
            return 0.5f;
        }
    }

    private int maxBrightness() {
        int id = main.getResources().getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android");
        return id != 0 ? Math.max(1, main.getResources().getInteger(id)) : 255;
    }

    private boolean canWrite() {
        if (Settings.System.canWrite(main)) return true;
        main.toast("Allow Glass Home to modify system settings, then come back");
        open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + main.getPackageName())));
        return false;
    }

    boolean setLevel(String id, float v) {
        if (id.equals("volume")) {
            try {
                AudioManager am = audio();
                if (am == null) return false;
                am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(v * am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0);
                volumeCache = v;
            } catch (SecurityException e) { return false; }
            return true;
        }
        if (!canWrite()) return false;
        ContentResolver r = main.getContentResolver();
        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, Math.max(1, Math.round(v * v * maxBrightness())));
        brightCache = v;
        return true;
    }

    private boolean open(Intent i) {
        try { main.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (Exception e) { main.toast("Not available on this phone"); return false; }
    }

    private void media(int key) {
        AudioManager am = audio();
        if (am == null) return;
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    private boolean policy() {
        NotificationManager n = (NotificationManager) main.getSystemService(Context.NOTIFICATION_SERVICE);
        if (n != null && n.isNotificationPolicyAccessGranted()) return true;
        main.toast("Allow Do Not Disturb access for Glass Home, then come back");
        open(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        return false;
    }

    void tap(String k) {
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        switch (k) {
            case "torch":
                try {
                    if (camera != null && torchId != null) camera.setTorchMode(torchId, !torch);
                    else main.toast("Torch is busy or unavailable");
                } catch (Exception e) { main.toast("Torch is busy or unavailable"); }
                break;
            case "wifi": case "data":
                try {
                    main.startActivity(new Intent("android.settings.panel.action.INTERNET_CONNECTIVITY")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    open(new Intent(Settings.ACTION_WIFI_SETTINGS));
                }
                break;
            case "bt": open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); break;
            case "airplane": open(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); break;
            case "rotate":
                if (canWrite()) Settings.System.putInt(main.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, active("rotate") ? 1 : 0);
                break;
            case "dnd":
                if (policy()) {
                    NotificationManager nm = (NotificationManager) main.getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) nm.setInterruptionFilter(
                            active("dnd") ? NotificationManager.INTERRUPTION_FILTER_ALL : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                }
                break;
            case "ringer":
                if (policy()) {
                    AudioManager am = audio();
                    if (am != null) am.setRingerMode(active("ringer") ? AudioManager.RINGER_MODE_NORMAL : AudioManager.RINGER_MODE_SILENT);
                }
                break;
            case "play": media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); break;
            case "prev": media(KeyEvent.KEYCODE_MEDIA_PREVIOUS); break;
            case "next": media(KeyEvent.KEYCODE_MEDIA_NEXT); break;
            case "camera": open(new Intent("android.media.action.STILL_IMAGE_CAMERA")); break;
            case "calc": open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR)); break;
            case "clock": open(new Intent("android.intent.action.SHOW_ALARMS")); break;
            case "saver": open(new Intent("android.settings.BATTERY_SAVER_SETTINGS")); break;
            case "settings": open(new Intent(Settings.ACTION_SETTINGS)); break;
        }
        postDelayed(new Runnable() { public void run() { refresh(); } }, 250);
    }

    /** Four-column first-fit grid. */
    private class Board extends ViewGroup {
        Board(Context c) { super(c); setClipChildren(false); setClipToPadding(false); }

        private List<int[]> place() {
            List<int[]> out = new ArrayList<int[]>();
            boolean[][] used = new boolean[200][4];
            for (Tile t : tiles) {
                search:
                for (int y = 0; y + t.h <= used.length; y++) for (int x = 0; x + t.w <= 4; x++) {
                    boolean free = true;
                    for (int j = 0; j < t.h; j++) for (int i = 0; i < t.w; i++) free &= !used[y + j][x + i];
                    if (!free) continue;
                    for (int j = 0; j < t.h; j++) for (int i = 0; i < t.w; i++) used[y + j][x + i] = true;
                    out.add(new int[]{x, y});
                    break search;
                }
            }
            return out;
        }

        @Override protected void onMeasure(int ws, int hs) {
            int width = MeasureSpec.getSize(ws), gap = main.dp(12), cell = Math.max(1, (width - 3 * gap) / 4), rows = 0;
            List<int[]> at = place();
            for (int i = 0; i < at.size(); i++) {
                Tile t = tiles.get(i);
                rows = Math.max(rows, at.get(i)[1] + t.h);
                t.measure(MeasureSpec.makeMeasureSpec(t.w * cell + (t.w - 1) * gap, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(t.h * cell + (t.h - 1) * gap, MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width, Math.max(0, rows * (cell + gap)));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int gap = main.dp(12), cell = Math.max(1, (r - l - 3 * gap) / 4);
            List<int[]> at = place();
            for (int i = 0; i < at.size(); i++) {
                Tile v = tiles.get(i);
                int x = at.get(i)[0] * (cell + gap), y = at.get(i)[1] * (cell + gap);
                v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
            }
        }
    }
}
