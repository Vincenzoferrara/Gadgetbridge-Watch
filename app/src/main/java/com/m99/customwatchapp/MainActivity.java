package com.m99.customwatchapp;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.m99.customwatchapp.db.SampleEntity;
import com.m99.customwatchapp.debug.LogStore;
import com.m99.customwatchapp.sync.WatchForegroundService;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final int REQ_PERMS = 100;

    private TextView statusView;
    private TextView hrValueView;
    private TextView hrMetaView;
    private TextView hrLastView;
    private TextView stepsValueView;
    private TextView stepsMetaView;
    private TextView stepsLastView;
    private TextView hrIntervalView;
    private TextView capsView;
    private TextView logView;
    private Button httpToggleBtn;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService dbExec = Executors.newSingleThreadExecutor();
    private volatile String latestHrText = "--";
    private volatile String latestHrMeta = "nessun dato";
    private volatile String latestStepsText = "--";
    private volatile String latestStepsMeta = "nessun dato";
    private volatile String capsText = "-";

    private final Runnable refreshRunnable = new Runnable() {
        @Override public void run() {
            refreshAsync();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(buildUi());
        requestBasePermissions();
        WatchForegroundService.start(this);
        render();
    }

    @Override protected void onResume() { super.onResume(); handler.post(refreshRunnable); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(refreshRunnable); }
    @Override protected void onDestroy() { super.onDestroy(); dbExec.shutdownNow(); }

    private ScrollView buildUi() {
        int pad = dp(12);
        int padS = dp(8);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        // --- Top buttons ---
        TextView title = boldText("Gadgetbridge Watch", 18);
        root.addView(title);
        statusView = normalText("Avvio...", 13);
        root.addView(statusView);
        root.addView(space(dp(8)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        httpToggleBtn = new Button(this);
        httpToggleBtn.setTextSize(12);
        httpToggleBtn.setOnClickListener(v -> toggleHttpServer());
        Button refreshBtn = new Button(this);
        refreshBtn.setTextSize(12);
        refreshBtn.setText("Refresh");
        refreshBtn.setOnClickListener(v -> { WatchForegroundService svc = WatchForegroundService.getInstance(); if (svc != null) svc.sendHelloAndCaps(); refreshAsync(); });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        bp.setMarginEnd(dp(4));
        btnRow.addView(httpToggleBtn, bp);
        LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        btnRow.addView(refreshBtn, bp2);
        root.addView(btnRow);

        root.addView(sectionTitle("Metriche live (confronto GB)"));
        LinearLayout metrics = card();
        hrMetaView = normalText("Battiti (HR)", 12);
        hrMetaView.setGravity(Gravity.CENTER_HORIZONTAL);
        hrValueView = boldText("--", 30);
        hrValueView.setGravity(Gravity.CENTER_HORIZONTAL);
        hrLastView = normalText("nessun dato", 11);
        hrLastView.setGravity(Gravity.CENTER_HORIZONTAL);
        stepsMetaView = normalText("Passi", 12);
        stepsMetaView.setGravity(Gravity.CENTER_HORIZONTAL);
        stepsValueView = boldText("--", 30);
        stepsValueView.setGravity(Gravity.CENTER_HORIZONTAL);
        stepsLastView = normalText("nessun dato", 11);
        stepsLastView.setGravity(Gravity.CENTER_HORIZONTAL);
        metrics.addView(hrMetaView);
        metrics.addView(hrValueView);
        metrics.addView(hrMetaView2("bpm"));
        metrics.addView(hrLastView);
        metrics.addView(space(dp(8)));
        metrics.addView(stepsMetaView);
        metrics.addView(stepsValueView);
        metrics.addView(hrMetaView2("passi totali"));
        metrics.addView(stepsLastView);
        root.addView(metrics);

        root.addView(sectionTitle("Impostazioni"));
        LinearLayout settings = card();
        settings.addView(normalText("Intervallo lettura battiti (HR)", 13));
        LinearLayout hrRow = new LinearLayout(this);
        hrRow.setOrientation(LinearLayout.HORIZONTAL);
        hrRow.setGravity(Gravity.CENTER_VERTICAL);
        Button minus = smallBtn("-");
        Button plus = smallBtn("+");
        hrIntervalView = boldText("2s", 18);
        hrIntervalView.setGravity(Gravity.CENTER);
        hrIntervalView.setPadding(dp(12), 0, dp(12), 0);
        minus.setOnClickListener(v -> adjustHrInterval(-1));
        plus.setOnClickListener(v -> adjustHrInterval(1));
        hrRow.addView(minus);
        hrRow.addView(hrIntervalView);
        hrRow.addView(plus);
        settings.addView(hrRow);
        settings.addView(normalText("Usato per confronto con GB sul telefono.", 11));
        root.addView(settings);

        root.addView(sectionTitle("Sensori / capability"));
        LinearLayout capsCard = card();
        capsView = normalText("-", 12);
        capsCard.addView(capsView);
        root.addView(capsCard);

        root.addView(sectionTitle("Log"));
        LinearLayout logCard = card();
        Button clear = smallBtn("Clear log");
        clear.setOnClickListener(v -> { LogStore.getInstance().clear(); render(); });
        logCard.addView(clear);
        logView = normalText("", 11);
        logCard.addView(logView);
        root.addView(logCard);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        return scroll;
    }

    private TextView hrMetaView2(String text) {
        TextView t = normalText(text, 11);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        return t;
    }

    private void adjustHrInterval(int delta) {
        WatchForegroundService svc = WatchForegroundService.getInstance();
        int cur = svc != null ? svc.getHrIntervalSec() : WatchForegroundService.DEFAULT_HR_INTERVAL_SEC;
        int next = Math.max(1, Math.min(60, cur + delta));
        if (svc != null) svc.setHrIntervalSec(next);
        else {
            getSharedPreferences(WatchForegroundService.PREFS, MODE_PRIVATE).edit().putInt(WatchForegroundService.PREF_HR_INTERVAL_SEC, next).apply();
        }
        render();
    }

    private void toggleHttpServer() {
        WatchForegroundService svc = WatchForegroundService.getInstance();
        if (svc == null) { WatchForegroundService.start(this); render(); return; }
        if (svc.isHttpServerRunning()) svc.stopHttpServer(); else svc.startHttpServer();
        render();
    }

    private void refreshAsync() {
        dbExec.execute(() -> {
            WatchForegroundService svc = WatchForegroundService.getInstance();
            String hr = "--", hrMeta = "nessun dato";
            String steps = "--", stepsMeta = "nessun dato";
            String caps = "-";
            try {
                if (svc != null && svc.getDatabase() != null) {
                    SampleEntity hrS = svc.getDatabase().watchDao().getLatestSample("heart_rate");
                    if (hrS != null && hrS.valueNum != null) {
                        hr = String.format(Locale.US, "%.0f", hrS.valueNum);
                        hrMeta = "ultimo: " + age(hrS.ts) + " fa";
                    }
                    SampleEntity stS = svc.getDatabase().watchDao().getLatestSample("steps");
                    if (stS != null && stS.valueNum != null) {
                        steps = String.format(Locale.US, "%.0f", stS.valueNum);
                        stepsMeta = "ultimo: " + age(stS.ts) + " fa";
                    }
                }
                if (svc != null && svc.getCapabilities() != null) {
                    StringBuilder sb = new StringBuilder();
                    for (com.m99.customwatchapp.sensors.SensorCapability c : svc.getCapabilities()) {
                        sb.append(c.supported ? "● " : "○ ").append(c.sensor);
                        if (c.supported) sb.append(" (").append(c.source).append(")");
                        sb.append("\n");
                    }
                    caps = sb.length() == 0 ? "-" : sb.toString().trim();
                }
            } catch (Exception ignored) { }
            latestHrText = hr; latestHrMeta = hrMeta;
            latestStepsText = steps; latestStepsMeta = stepsMeta;
            capsText = caps;
            handler.post(this::render);
        });
    }

    private String age(long ts) {
        long d = Math.max(0, System.currentTimeMillis() - ts) / 1000;
        if (d < 60) return d + "s";
        if (d < 3600) return (d / 60) + "m";
        return (d / 3600) + "h";
    }

    private void render() {
        WatchForegroundService svc = WatchForegroundService.getInstance();
        boolean httpRunning = svc != null && svc.isHttpServerRunning();
        int hrSec = svc != null ? svc.getHrIntervalSec() : getSharedPreferences(WatchForegroundService.PREFS, MODE_PRIVATE).getInt(WatchForegroundService.PREF_HR_INTERVAL_SEC, WatchForegroundService.DEFAULT_HR_INTERVAL_SEC);

        StringBuilder st = new StringBuilder();
        st.append(svc != null ? "Servizio: ON" : "Servizio: OFF");
        st.append(" | BLE: ").append(svc != null && svc.isBleStarted() ? "ON" : "OFF");
        st.append("\nHTTP: ").append(httpRunning ? "ON " + getLocalIpv4() + ":" + svc.getHttpPort() : "OFF");
        if (svc != null) st.append("\nUltimo: ").append(svc.getLastLog());
        statusView.setText(st.toString());
        httpToggleBtn.setText(httpRunning ? "Stop HTTP" : "Start HTTP");

        hrValueView.setText(latestHrText);
        hrLastView.setText(latestHrMeta);
        stepsValueView.setText(latestStepsText);
        stepsLastView.setText(latestStepsMeta);
        hrIntervalView.setText(hrSec + "s");
        capsView.setText(capsText);
        logView.setText(LogStore.getInstance().tail(25));
    }

    // --- UI helpers ---
    private LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = dp(10);
        l.setPadding(p, p, p, p);
        l.setBackgroundColor(0xFF1E1E1E);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        l.setLayoutParams(lp);
        return l;
    }
    private TextView sectionTitle(String s) {
        TextView t = boldText(s, 13);
        t.setPadding(0, dp(8), 0, dp(4));
        t.setTextColor(0xFF90CAF9);
        return t;
    }
    private TextView boldText(String s, int size) { TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTypeface(Typeface.DEFAULT_BOLD); t.setTextColor(0xFFFFFFFF); return t; }
    private TextView normalText(String s, int size) { TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(0xFFDDDDDD); return t; }
    private Button smallBtn(String s) { Button b = new Button(this); b.setText(s); b.setTextSize(12); b.setMinHeight(0); b.setMinimumHeight(0); b.setPadding(dp(10), dp(6), dp(10), dp(6)); return b; }
    private Space space(int h) { Space s = new Space(this); s.setMinimumHeight(h); return s; }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void requestBasePermissions() {
        List<String> missing = new java.util.ArrayList<>();
        String[] perms;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms = new String[] { Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.BODY_SENSORS };
        } else {
            perms = new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.BODY_SENSORS };
        }
        for (String p : perms) if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        if (!missing.isEmpty()) ActivityCompat.requestPermissions(this, missing.toArray(new String[0]), REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) { WatchForegroundService.start(this); render(); }
    }

    private String getLocalIpv4() {
        try {
            for (NetworkInterface nif : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nif.isUp() || nif.isLoopback()) continue;
                for (InetAddress addr : Collections.list(nif.getInetAddresses())) {
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) return addr.getHostAddress();
                }
            }
        } catch (Exception ignored) { }
        return "<watch-ip>";
    }
}
