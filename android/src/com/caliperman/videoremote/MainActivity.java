package com.caliperman.videoremote;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** v0.4.5: dark, card-based home screen matching the watch UI.
 *  Status cards + setup checklist + usage; diagnostics kept tidy at
 *  the bottom. Chain unchanged: watch -> Bluetooth -> Pebble app pkjs
 *  -> 127.0.0.1:18765 -> accessibility gestures. */
public class MainActivity extends Activity {
    private static final int BG = Color.parseColor("#0B0B0F");
    private static final int CARD = Color.parseColor("#17171F");
    private static final int CARD_EDGE = Color.parseColor("#26262F");
    private static final int TEXT = Color.parseColor("#F2F2F5");
    private static final int MUTED = Color.parseColor("#9A9AA6");
    private static final int ACCENT = Color.parseColor("#00AAFF");
    private static final int GREEN = Color.parseColor("#2ECC71");
    private static final int RED = Color.parseColor("#E74C3C");
    private static final int AMBER = Color.parseColor("#F5A623");

    private TextView accValue, serverValue, cmdValue, diagText;

    private TextView chkAppInfo, chkAcc, chkBattery, chkNotif;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int fill, int stroke, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp((int) radiusDp));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(CARD, CARD_EDGE, 16));
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private LinearLayout statusRow(String label, TextView value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));
        TextView l = text(label, 15, MUTED, false);
        l.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(l);
        value.setGravity(Gravity.END);
        row.addView(value);
        return row;
    }

    private Button actionButton(String label, boolean primary) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(15);
        b.setAllCaps(false);
        b.setTextColor(primary ? Color.BLACK : TEXT);
        b.setBackground(rounded(primary ? ACCENT : CARD_EDGE, 0, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(50));
        lp.bottomMargin = dp(12);
        b.setLayoutParams(lp);
        return b;
    }

    private LinearLayout checkRow(String title, String desc,
                                  TextView state, View.OnClickListener go) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(7), 0, dp(7));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        texts.addView(text(title, 15, TEXT, true));
        texts.addView(text(desc, 13, MUTED, false));
        row.addView(texts);
        state.setPadding(dp(10), 0, 0, 0);
        row.addView(state);
        if (go != null) row.setOnClickListener(go);
        return row;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try { Diag.init(this); } catch (Throwable ignored) {}
        try { CmdServer.ensureStarted(this); } catch (Throwable ignored) {}
        KeepAliveService.start(this);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        android.Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
        } catch (Throwable ignored) {}
        try {
            getWindow().setStatusBarColor(BG);
            getWindow().setNavigationBarColor(BG);
        } catch (Throwable ignored) {}

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(20), dp(28), dp(20), dp(28));

        // Header: icon + name + subtitle
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(20));
        ImageView icon = new ImageView(this);
        try { icon.setImageDrawable(getPackageManager()
                .getApplicationIcon(getPackageName())); } catch (Throwable ignored) {}
        icon.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(56)));
        header.addView(icon);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(14), 0, 0, 0);
        titles.addView(text("ScrollPad", 24, TEXT, true));
        String ver = "?";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Throwable ignored) {}
        titles.addView(text(getString(R.string.subtitle, ver), 13, MUTED, false));
        header.addView(titles);
        root.addView(header);

        // First-time setup guide (Honor restricted-settings workaround)
        LinearLayout guide = card();
        guide.addView(text(getString(R.string.guide_title), 13, ACCENT, true));
        chkAppInfo = text("-", 14, MUTED, true);
        chkAcc = text("-", 14, MUTED, true);
        chkBattery = text("-", 14, MUTED, true);
        chkNotif = text("-", 14, MUTED, true);
        guide.addView(checkRow(getString(R.string.step1_title),
                getString(R.string.step1_desc),
                chkAppInfo,
                v -> safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))));
        guide.addView(checkRow(getString(R.string.step2_title),
                getString(R.string.step2_desc), chkAcc,
                v -> safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        guide.addView(checkRow(getString(R.string.step3_title),
                getString(R.string.step3_desc), chkBattery,
                v -> requestBatteryExemption()));
        guide.addView(checkRow(getString(R.string.step4_title),
                getString(R.string.step4_desc), chkNotif,
                v -> requestNotif()));
        guide.addView(checkRow(getString(R.string.step5_title),
                getString(R.string.step5_desc),
                text(getString(R.string.go_settings), 14, RED, true),
                v -> openStartupManager()));
        TextView guideNote = text(getString(R.string.guide_note),
                13, MUTED, false);
        guideNote.setPadding(0, dp(8), 0, 0);
        guide.addView(guideNote);
        root.addView(guide);

        // Status card
        LinearLayout statusCard = card();
        statusCard.addView(text(getString(R.string.status_title), 13, ACCENT, true));
        accValue = text("-", 15, TEXT, true);
        serverValue = text("-", 15, TEXT, true);
        cmdValue = text("-", 15, TEXT, true);
        statusCard.addView(statusRow(getString(R.string.status_acc), accValue));
        statusCard.addView(statusRow(getString(R.string.status_server), serverValue));
        statusCard.addView(statusRow(getString(R.string.status_cmds), cmdValue));
        root.addView(statusCard);

        // Test gesture
        Button test = actionButton(getString(R.string.test_button), true);
        test.setOnClickListener(v -> {
            Diag.lastTestResult = getString(R.string.test_queued);
            handler.postDelayed(() -> {
                RemoteService svc = RemoteService.instance;
                if (svc == null) {
                    Diag.lastTestResult = getString(R.string.test_fail_acc) + Diag.now();
                } else {
                    boolean ok = svc.perform("next");
                    Diag.lastTestResult = (ok ? getString(R.string.test_sent) : getString(R.string.test_rejected))
                            + Diag.now();
                }
            }, 3000);
        });
        root.addView(test);

        // v0.6.3: direct PebbleKit2 startApp (MacroDroid only as fallback)
        Button launch = actionButton(getString(R.string.launch_button), false);
        launch.setOnClickListener(v -> WatchLauncher.launch(this, "button"));
        root.addView(launch);

        // v0.6.4: restore swiped-away keep-alive notification
        Button restore = actionButton(getString(R.string.restore_notif_button), false);
        restore.setOnClickListener(v -> {
            KeepAliveService.restoreNotification(this);
            Toast.makeText(this, R.string.restore_notif_done,
                    Toast.LENGTH_SHORT).show();
        });
        root.addView(restore);


        // Usage
        LinearLayout usage = card();
        usage.addView(text(getString(R.string.usage_title), 13, ACCENT, true));
        String[][] rows = {
                {getString(R.string.u_swipe_up), getString(R.string.u_next)},
                {getString(R.string.u_swipe_down), getString(R.string.u_prev)},
                {getString(R.string.u_tap), getString(R.string.u_pause)},
                {getString(R.string.u_double), getString(R.string.u_like)},
                {getString(R.string.u_vol_keys), getString(R.string.u_vol)},
                {getString(R.string.u_select), getString(R.string.u_pause_now)},
        };
        for (String[] r : rows) {
            usage.addView(statusRow(r[0], text(r[1], 15, TEXT, false)));
        }
        TextView note = text(getString(R.string.usage_note),
                13, MUTED, false);
        note.setPadding(0, dp(8), 0, 0);
        usage.addView(note);
        root.addView(usage);

        // Diagnostics, tidy
        LinearLayout diag = card();
        diag.addView(text(getString(R.string.diag_title), 13, ACCENT, true));
        diagText = text("-", 13, MUTED, false);
        diagText.setTypeface(Typeface.MONOSPACE);
        diagText.setPadding(0, dp(6), 0, 0);
        diag.addView(diagText);
        root.addView(diag);

        if (getIntent() != null && getIntent().getBooleanExtra("launch_watch", false)) {
            WatchLauncher.launch(this, "notification");
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(root);
        setContentView(scroll);
    }


    private void safeStart(Intent i) {
        try { startActivity(i); } catch (Throwable ignored) {}
    }

    /** Honor/Huawei 启动管理 has no public API; try known system-manager
     *  components in order (Honor package first), fall back to app details. */
    private void openStartupManager() {
        String[][] candidates = {
                {"com.hihonor.systemmanager",
                 "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.hihonor.systemmanager",
                 "com.hihonor.systemmanager.appcontrol.activity.StartupAppControlActivity"},
                {"com.huawei.systemmanager",
                 "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"},
                {"com.huawei.systemmanager",
                 "com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity"},
                {"com.huawei.systemmanager",
                 "com.huawei.systemmanager.optimize.process.ProtectActivity"},
        };
        for (String[] c : candidates) {
            try {
                Intent i = new Intent();
                i.setComponent(new ComponentName(c[0], c[1]));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (getPackageManager().resolveActivity(i, 0) != null) {
                    startActivity(i);
                    return;
                }
            } catch (Throwable ignored) {}
        }
        safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    private void requestNotif() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{
                        android.Manifest.permission.POST_NOTIFICATIONS}, 1);
                return;
            }
        } catch (Throwable ignored) {}
        safeStart(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    private void requestBatteryExemption() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                safeStart(new Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName())));
                return;
            }
        } catch (Throwable ignored) {}
        safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
    }

    private boolean batteryExempt() {
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void setState(TextView t, boolean ok, String okText, String badText) {
        t.setText(ok ? okText : badText);
        t.setTextColor(ok ? GREEN : RED);
    }

    private void refresh() {
        try {
            boolean acc = RemoteService.instance != null;
            setState(accValue, acc, getString(R.string.on), getString(R.string.off));
            boolean listening = Diag.serverState != null
                    && Diag.serverState.contains("listening");
            serverValue.setText(listening
                    ? getString(R.string.running) + Diag.serverUptime() : Diag.serverState);
            serverValue.setTextColor(listening ? GREEN : AMBER);
            cmdValue.setText(Diag.cmdCount + getString(R.string.cmd_unit)
                    + (Diag.lastCmd.equals("-") ? ""
                       : " · " + Diag.lastCmd + " " + Diag.lastCmdAt));
            cmdValue.setTextColor(TEXT);

            setState(chkAppInfo, acc, getString(R.string.done), getString(R.string.go_unrestrict));
            setState(chkAcc, acc, getString(R.string.on), getString(R.string.go_enable));
            setState(chkBattery, batteryExempt(), getString(R.string.exempt), getString(R.string.go_settings));
            boolean notif = android.os.Build.VERSION.SDK_INT < 33
                    || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                            == android.content.pm.PackageManager.PERMISSION_GRANTED;
            setState(chkNotif, notif, getString(R.string.allowed), getString(R.string.go_allow));

            diagText.setText(
                    "server  " + Diag.serverState + "  up " + Diag.serverUptime() + "\n"
                    + "last    " + Diag.lastCmd + " @ " + Diag.lastCmdAt + "\n"
                    + "exec    " + Diag.lastExecResult + "\n"
                    + "gesture " + Diag.lastGestureResult + "\n"
                    + "test    " + Diag.lastTestResult + "\n"
                    + "launch  " + Diag.launchResult);
        } catch (Throwable ignored) {}
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra("launch_watch", false)) {
            WatchLauncher.launch(this, "notification");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        KeepAliveService.restoreNotification(this);
        handler.post(refresher);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }
}
