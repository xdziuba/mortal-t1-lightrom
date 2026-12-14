package pl.tvhome.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ChangedPackages;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Minimal TV home screen: clock, a row of favourite apps and a grid of all apps.
 * No wallpapers, no network, no background services. Built from code, no XML layouts.
 */
public class MainActivity extends Activity {
    private static final int COLUMNS = 5;
    private static final int TILE_W = 152, TILE_H = 86, GAP = 20; // dp, 16:9 TV banner
    private static final String PREFS = "home", KEY_FAVS = "favorites", KEY_HIDDEN = "hidden";
    private static final String[] DEFAULT_FAVS = {
            "org.smarttube.stable",
            "com.android.vending",
            "com.android.tv.settings",
    };
    // Still opens videos from file managers, just has no tile on the home screen.
    private static final String[] DEFAULT_HIDDEN = {"com.rockchips.mediacenter"};
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final int LABEL = 0xFF9AA3B2;

    private static final class App {
        String pkg, label;
        ComponentName component;
        Drawable banner, icon;
        boolean system, leanback, extra;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Map<String, App> apps = new HashMap<>();
    private final List<App> all = new ArrayList<>(); // every launchable app, by label
    private final List<App> sorted = new ArrayList<>();
    private final List<App> tucked = new ArrayList<>(); // phone-style system apps + apps hidden by the user
    private boolean showTucked;
    private final List<String> favs = new ArrayList<>();
    private final Set<String> hidden = new HashSet<>();
    private final Runnable reload = this::reloadApps;
    private SharedPreferences prefs;
    private float density;
    private ScrollView scroll;
    private HorizontalScrollView favScroll;
    private LinearLayout favRow, grid;
    private TextView favEmpty;
    private BroadcastReceiver packageReceiver;
    private int changeSeq, loadGen;
    private String focusKey;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        density = getResources().getDisplayMetrics().density;
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String saved = prefs.getString(KEY_FAVS, null);
        if (saved == null) favs.addAll(Arrays.asList(DEFAULT_FAVS));
        else for (String p : saved.split(",")) if (!p.isEmpty()) favs.add(p);
        String h = prefs.getString(KEY_HIDDEN, null);
        if (h == null) hidden.addAll(Arrays.asList(DEFAULT_HIDDEN));
        else for (String p : h.split(",")) if (!p.isEmpty()) hidden.add(p);
        setContentView(buildUi());
        ChangedPackages cp = getPackageManager().getChangedPackages(0);
        changeSeq = cp != null ? cp.getSequenceNumber() : 0;
        registerPackageReceiver();
        reloadApps();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Catches installs/updates that happened while another app was in front.
        ChangedPackages cp = getPackageManager().getChangedPackages(changeSeq);
        if (cp != null) {
            changeSeq = cp.getSequenceNumber();
            scheduleReload();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        goTop(); // Home pressed while already home
    }

    @Override
    public void onBackPressed() {
        goTop(); // a home screen has nowhere to go back to
    }

    @Override
    protected void onDestroy() {
        if (packageReceiver != null) unregisterReceiver(packageReceiver);
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            App a = focusedApp();
            if (a != null) {
                showOptions(a);
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    // ---------------------------------------------------------------- UI

    private View buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1A2130, 0xFF0C0F15}));

        LinearLayout column = vertical();
        column.setClipChildren(true); // scrolled tiles must not draw over the clock
        column.setPadding(px(36), px(26), px(36), 0);
        root.addView(column, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.BOTTOM);
        top.setPadding(px(8), 0, 0, 0);
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        style(clock, 34, Color.WHITE, true);
        TextClock date = new TextClock(this);
        date.setFormat24Hour("EEEE, d MMMM");
        date.setFormat12Hour("EEEE, d MMMM");
        style(date, 16, 0xFFB8C0CC, false);
        date.setPadding(px(16), 0, 0, px(5));
        top.addView(clock);
        top.addView(date);
        column.addView(top);

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        LinearLayout content = vertical();
        content.setPadding(0, px(4), 0, px(48));
        scroll.addView(content, new ViewGroup.LayoutParams(MATCH, WRAP));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, 0, 1f);
        slp.topMargin = px(8);
        column.addView(scroll, slp);

        content.addView(header("Ulubione"));
        favScroll = new HorizontalScrollView(this);
        favScroll.setHorizontalScrollBarEnabled(false);
        favScroll.setClipChildren(false);
        favScroll.setClipToPadding(false);
        favRow = new LinearLayout(this);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRow.setClipChildren(false);
        favRow.setClipToPadding(false);
        favRow.setPadding(px(8), px(10), px(8), px(6));
        favScroll.addView(favRow);
        content.addView(favScroll);
        favEmpty = new TextView(this);
        style(favEmpty, 15, 0xFF8A93A3, false);
        favEmpty.setText("Brak ulubionych. Na aplikacji poniżej przytrzymaj OK lub naciśnij Menu "
                + "i wybierz „Dodaj do ulubionych”.");
        favEmpty.setPadding(px(8), 0, 0, px(8));
        content.addView(favEmpty);

        content.addView(header("Wszystkie aplikacje"));
        grid = vertical();
        grid.setPadding(px(8), px(10), px(8), 0);
        content.addView(grid);

        TextView hint = new TextView(this);
        style(hint, 13, 0xFF6F7887, false);
        hint.setText("Przytrzymaj OK lub naciśnij Menu na aplikacji: ulubione, kolejność, "
                + "ukrywanie, informacje, odinstalowanie.");
        hint.setPadding(px(8), px(14), 0, 0);
        content.addView(hint);
        return root;
    }

    private void rebuild() {
        String keep = focusKey;
        favRow.removeAllViews();
        int n = 0;
        for (String p : favs) {
            App a = apps.get(p);
            if (a == null) continue;
            favRow.addView(tile(a, true), rowParams(n++ > 0));
        }
        favEmpty.setVisibility(n == 0 ? View.VISIBLE : View.GONE);

        grid.removeAllViews();
        List<App> shown = new ArrayList<>(sorted);
        if (showTucked) shown.addAll(tucked);
        LinearLayout row = null;
        for (int i = 0; i < shown.size(); i++) {
            if (i % COLUMNS == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(WRAP, WRAP);
                rp.bottomMargin = px(12);
                grid.addView(row, rp);
            }
            row.addView(tile(shown.get(i), false), rowParams(i % COLUMNS > 0));
        }
        if (!tucked.isEmpty()) {
            TextView toggle = new TextView(this);
            style(toggle, 15, LABEL, false);
            toggle.setText(showTucked ? "Zwiń ukryte i systemowe"
                    : "Pokaż ukryte i systemowe (" + tucked.size() + ")");
            toggle.setPadding(px(16), px(10), px(16), px(10));
            toggle.setFocusable(true);
            toggle.setTag("toggle");
            final GradientDrawable off = new GradientDrawable();
            off.setCornerRadius(px(20));
            off.setColor(0xFF1E2533);
            final GradientDrawable on = new GradientDrawable();
            on.setCornerRadius(px(20));
            on.setColor(0xFF2E3A50);
            on.setStroke(px(2), Color.WHITE);
            toggle.setBackground(off);
            toggle.setOnFocusChangeListener((v, has) -> {
                v.setBackground(has ? on : off);
                ((TextView) v).setTextColor(has ? Color.WHITE : LABEL);
                if (has) focusKey = "toggle";
            });
            toggle.setOnClickListener(v -> {
                showTucked = !showTucked;
                focusKey = "toggle";
                rebuild();
            });
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(WRAP, WRAP);
            tp.topMargin = px(6);
            grid.addView(toggle, tp);
        }
        focus(keep);
    }

    private View tile(final App app, boolean fav) {
        LinearLayout wrap = vertical();
        wrap.setFocusable(true);
        wrap.setTag((fav ? "f:" : "a:") + app.pkg);

        FrameLayout card = new FrameLayout(this);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(px(10));
        cardBg.setColor(0xFF263042);
        card.setBackground(cardBg);
        card.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        card.setClipToOutline(true);
        if (app.banner != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(app.banner);
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            card.addView(iv, new FrameLayout.LayoutParams(MATCH, MATCH));
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(app.icon);
            card.addView(iv, new FrameLayout.LayoutParams(px(54), px(54), Gravity.CENTER));
        }
        final GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(px(10));
        ring.setColor(Color.TRANSPARENT);
        ring.setStroke(px(3), Color.WHITE);
        wrap.addView(card, new LinearLayout.LayoutParams(px(TILE_W), px(TILE_H)));

        final TextView label = new TextView(this);
        style(label, 14, LABEL, false);
        label.setText(app.label);
        label.setSingleLine();
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setPadding(px(2), px(6), px(2), 0);
        wrap.addView(label, new LinearLayout.LayoutParams(px(TILE_W), WRAP));

        wrap.setOnFocusChangeListener((v, has) -> {
            card.setForeground(has ? ring : null);
            label.setTextColor(has ? Color.WHITE : LABEL);
            float s = has ? 1.08f : 1f;
            v.animate().scaleX(s).scaleY(s).setDuration(100).start();
            if (has) focusKey = (String) v.getTag();
        });
        wrap.setOnClickListener(v -> launch(app));
        wrap.setOnLongClickListener(v -> {
            showOptions(app);
            return true;
        });
        return wrap;
    }

    private void focus(String key) {
        View v = key != null ? scroll.findViewWithTag(key) : null;
        if (v == null && favRow.getChildCount() > 0) v = favRow.getChildAt(0);
        if (v == null && grid.getChildCount() > 0) v = ((ViewGroup) grid.getChildAt(0)).getChildAt(0);
        if (v != null) v.requestFocus();
    }

    private void goTop() {
        if (scroll == null) return;
        if (showTucked) {
            showTucked = false;
            focusKey = null;
            rebuild();
        }
        scroll.scrollTo(0, 0);
        favScroll.scrollTo(0, 0);
        focus(null);
    }

    private App focusedApp() {
        View f = getCurrentFocus();
        Object tag = f != null ? f.getTag() : null;
        if (!(tag instanceof String) || ((String) tag).length() < 3) return null;
        return apps.get(((String) tag).substring(2));
    }

    // ---------------------------------------------------------------- apps

    private void scheduleReload() {
        ui.removeCallbacks(reload);
        ui.postDelayed(reload, 300);
    }

    private void reloadApps() {
        final int gen = ++loadGen;
        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Map<String, App> found = new LinkedHashMap<>();
            collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, found);
            collect(pm, Intent.CATEGORY_LAUNCHER, found);
            List<App> list = new ArrayList<>(found.values());
            Collator c = Collator.getInstance(new Locale("pl", "PL"));
            Collections.sort(list, (a, b) -> c.compare(a.label, b.label));
            ui.post(() -> {
                if (gen != loadGen || isDestroyed()) return;
                apps.clear();
                for (App a : list) apps.put(a.pkg, a);
                all.clear();
                all.addAll(list);
                partition();
                rebuild();
            });
        }, "load-apps").start();
    }

    private void partition() {
        sorted.clear();
        tucked.clear();
        for (App a : all) (a.extra || hidden.contains(a.pkg) ? tucked : sorted).add(a);
    }

    private void collect(PackageManager pm, String category, Map<String, App> out) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo ri : pm.queryIntentActivities(query, 0)) {
            ActivityInfo ai = ri.activityInfo;
            if (ai == null || out.containsKey(ai.packageName) || getPackageName().equals(ai.packageName)) {
                continue;
            }
            App a = new App();
            a.pkg = ai.packageName;
            a.component = new ComponentName(ai.packageName, ai.name);
            CharSequence l = ri.loadLabel(pm);
            a.label = l != null ? l.toString() : ai.packageName;
            a.leanback = Intent.CATEGORY_LEANBACK_LAUNCHER.equals(category);
            if (a.leanback) a.banner = ai.loadBanner(pm); // falls back to the app's banner
            a.icon = ri.loadIcon(pm);
            int fl = ai.applicationInfo.flags;
            a.system = (fl & ApplicationInfo.FLAG_SYSTEM) != 0;
            // Phone-only apps that ship with the system (camera, calculator, keyboard...) are hidden
            // behind a toggle; phone apps you installed yourself stay visible.
            a.extra = !a.leanback && a.system && (fl & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            out.put(a.pkg, a);
        }
    }

    private void launch(App a) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .addCategory(a.leanback ? Intent.CATEGORY_LEANBACK_LAUNCHER : Intent.CATEGORY_LAUNCHER)
                .setComponent(a.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        start(i, a.label);
    }

    private void start(Intent i, String what) {
        try {
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "Nie można otworzyć: " + what, Toast.LENGTH_SHORT).show();
        }
    }

    // ---------------------------------------------------------------- favourites

    private void showOptions(final App a) {
        List<String> visible = visibleFavs();
        int idx = visible.indexOf(a.pkg);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (idx >= 0) {
            if (idx > 0) {
                labels.add("Przesuń w lewo");
                actions.add(() -> moveFav(a.pkg, -1));
            }
            if (idx < visible.size() - 1) {
                labels.add("Przesuń w prawo");
                actions.add(() -> moveFav(a.pkg, 1));
            }
            labels.add("Usuń z ulubionych");
            actions.add(() -> {
                favs.remove(a.pkg);
                saveFavs("a:" + a.pkg);
            });
        } else {
            labels.add("Dodaj do ulubionych");
            actions.add(() -> {
                favs.remove(a.pkg);
                favs.add(a.pkg);
                saveFavs("f:" + a.pkg);
            });
        }
        if (hidden.contains(a.pkg)) {
            labels.add("Przywróć na ekran główny");
            actions.add(() -> {
                hidden.remove(a.pkg);
                saveHidden("a:" + a.pkg);
            });
        } else if (!a.extra) {
            labels.add("Ukryj z ekranu głównego");
            actions.add(() -> {
                hidden.add(a.pkg);
                favs.remove(a.pkg);
                prefs.edit().putString(KEY_FAVS, TextUtils.join(",", favs)).apply();
                saveHidden("toggle");
            });
        }
        labels.add("Informacje o aplikacji");
        actions.add(() -> start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + a.pkg)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), a.label));
        if (!a.system) {
            labels.add("Odinstaluj");
            actions.add(() -> start(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.pkg)), a.label));
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(a.label)
                .setItems(labels.toArray(new String[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    private List<String> visibleFavs() {
        List<String> v = new ArrayList<>();
        for (String p : favs) if (apps.containsKey(p)) v.add(p);
        return v;
    }

    private void moveFav(String pkg, int dir) {
        List<String> v = visibleFavs();
        int i = v.indexOf(pkg), j = i + dir;
        if (i < 0 || j < 0 || j >= v.size()) return;
        Collections.swap(v, i, j);
        for (String p : favs) if (!v.contains(p)) v.add(p); // keep favourites of apps not installed now
        favs.clear();
        favs.addAll(v);
        saveFavs("f:" + pkg);
    }

    private void saveFavs(String focusAfter) {
        prefs.edit().putString(KEY_FAVS, TextUtils.join(",", favs)).apply();
        focusKey = focusAfter;
        rebuild();
    }

    private void saveHidden(String focusAfter) {
        prefs.edit().putString(KEY_HIDDEN, TextUtils.join(",", hidden)).apply();
        focusKey = focusAfter;
        partition();
        rebuild();
    }

    // ---------------------------------------------------------------- helpers

    private void registerPackageReceiver() {
        packageReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent i) {
                scheduleReload();
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addAction(Intent.ACTION_PACKAGE_REPLACED);
        f.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(packageReceiver, f, Context.RECEIVER_EXPORTED);
        else registerReceiver(packageReceiver, f);
    }

    private LinearLayout vertical() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setClipChildren(false);
        l.setClipToPadding(false);
        return l;
    }

    private LinearLayout.LayoutParams rowParams(boolean gap) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(WRAP, WRAP);
        if (gap) p.leftMargin = px(GAP);
        return p;
    }

    private TextView header(String s) {
        TextView t = new TextView(this);
        style(t, 18, 0xFFE6EAF0, true);
        t.setText(s);
        t.setPadding(px(8), px(14), 0, px(2));
        return t;
    }

    private void style(TextView t, float sp, int color, boolean medium) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (medium) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    private int px(float dp) {
        return Math.round(dp * density);
    }
}
