package com.smykhailo.mono;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {

    private TextView status;
    private Button btnAccess, btnPerm;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);
        int p = dp(24);
        root.setPadding(p, dp(56), p, p);

        TextView title = text("SM Mono", 30, Color.WHITE);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title);
        root.addView(text("Медіаплеєр на локскріні в чорно-білому", 15, 0xFF9E9E9E));
        root.addView(space(28));

        status = text("", 15, Color.WHITE);
        root.addView(status);
        root.addView(space(20));

        btnAccess = button("1. Дати доступ до сповіщень", v ->
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        root.addView(btnAccess);
        root.addView(space(10));

        btnPerm = button("2. Дозволити показ сповіщень", v ->
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1));
        root.addView(btnPerm);
        root.addView(space(24));

        Switch en = sw("Увімкнено", "enabled");
        root.addView(en);
        Switch hide = sw("Ховати оригінальний кольоровий плеєр", "hide");
        root.addView(hide);
        root.addView(space(24));

        root.addView(text("Якщо кольоровий плеєр все одно лишається поруч з ч/б - вимкни в налаштуваннях плеєра категорію сповіщень про відтворення:", 13, 0xFF9E9E9E));
        root.addView(space(10));
        root.addView(button("Сповіщення плеєра", v -> {
            String pkg = MonoListener.lastSourcePkg != null
                    ? MonoListener.lastSourcePkg : "com.google.android.apps.youtube.music";
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, pkg);
            try { startActivity(i); } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
            }
        }));
        root.addView(space(24));
        root.addView(text("by @savchenko_mykhailo", 12, 0xFF616161));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.BLACK);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] perms, int[] res) {
        refresh();
    }

    private void refresh() {
        boolean access = hasAccess();
        boolean perm = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        btnAccess.setAlpha(access ? 0.4f : 1f);
        btnPerm.setAlpha(perm ? 0.4f : 1f);
        String s;
        if (!access) s = "○ Немає доступу до сповіщень";
        else if (!perm) s = "○ Немає дозволу показувати сповіщення";
        else s = "● Працює" + (MonoListener.lastSourcePkg != null ? "\nДжерело: " + MonoListener.lastSourcePkg : "\nВвімкни музику");
        status.setText(s);
        if (MonoListener.instance != null) MonoListener.instance.refresh();
    }

    private boolean hasAccess() {
        String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        String me = new ComponentName(this, MonoListener.class).flattenToString();
        for (String s : flat.split(":")) if (s.equals(me)) return true;
        return false;
    }

    // ---------- tiny UI helpers ----------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String t, int sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    private View space(int h) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(h)));
        return v;
    }

    private Button button(String t, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextColor(Color.BLACK);
        b.setTextSize(15);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(28));
        b.setBackground(bg);
        b.setStateListAnimator(null);
        b.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));
        b.setOnClickListener(l);
        return b;
    }

    private Switch sw(String t, String key) {
        Switch s = new Switch(this);
        s.setText(t);
        s.setTextColor(Color.WHITE);
        s.setTextSize(15);
        s.setPadding(0, dp(10), 0, dp(10));
        s.setChecked(MonoListener.prefs(this).getBoolean(key, true));
        s.setOnCheckedChangeListener((v, c) -> {
            MonoListener.prefs(this).edit().putBoolean(key, c).apply();
            if (MonoListener.instance != null) MonoListener.instance.refresh();
        });
        return s;
    }
}
