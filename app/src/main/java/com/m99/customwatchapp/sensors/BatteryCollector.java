package com.m99.customwatchapp.sensors;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/** Battery collector via ACTION_BATTERY_CHANGED. Source: battery_manager. */
public class BatteryCollector implements SensorCollector {
    private static final String TAG = "GBW/Battery";
    private final Context context;
    private final SensorManagerCollector.ReadingListener listener;
    private BroadcastReceiver receiver;
    private long lastEmitMs = 0;
    private static final long MIN_INTERVAL_MS = 60_000L;

    public BatteryCollector(Context context, SensorManagerCollector.ReadingListener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    @Override
    public String getSourceName() { return "battery_manager"; }

    @Override
    public List<SensorCapability> getCapabilities() {
        List<SensorCapability> caps = new ArrayList<>();
        caps.add(new SensorCapability("battery", true, true, true, false, getSourceName()));
        return caps;
    }

    @Override
    public void start() {
        if (receiver != null) return;
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent intent) {
                handleIntent(intent);
            }
        };
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent sticky = context.registerReceiver(receiver, filter);
        if (sticky != null) handleIntent(sticky);
        Log.i(TAG, "BatteryCollector started");
    }

    @Override
    public void stop() {
        if (receiver != null) {
            try { context.unregisterReceiver(receiver); } catch (Exception ignored) { }
            receiver = null;
        }
    }

    @Override
    public boolean hasAnySupportedCapability() { return true; }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        long now = System.currentTimeMillis();
        if (now - lastEmitMs < MIN_INTERVAL_MS) return;
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level < 0 || scale <= 0) return;
        lastEmitMs = now;
        SensorReading r = new SensorReading();
        r.sensor = "battery";
        r.ts = now;
        r.unit = "%";
        r.source = getSourceName();
        r.quality = "ok";
        r.accuracy = "high";
        r.valueNum = (level * 100.0) / scale;
        if (listener != null) listener.onReading(r);
    }
}
