package com.m99.customwatchapp.sync;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.m99.customwatchapp.ble.NusGattServer;
import com.m99.customwatchapp.db.SampleEntity;
import com.m99.customwatchapp.db.WatchDatabase;
import com.m99.customwatchapp.debug.DebugHttpServer;
import com.m99.customwatchapp.debug.LogStore;
import com.m99.customwatchapp.notifications.NotificationHelper;
import com.m99.customwatchapp.protocol.Envelope;
import com.m99.customwatchapp.protocol.MessageType;
import com.m99.customwatchapp.protocol.ProtocolCodec;
import com.m99.customwatchapp.protocol.ProtocolHandler;

import androidx.emoji2.bundled.BundledEmojiCompatConfig;
import androidx.emoji2.text.EmojiCompat;
import com.m99.customwatchapp.sensors.BatteryCollector;
import com.m99.customwatchapp.sensors.SensorCapability;
import com.m99.customwatchapp.sensors.SensorManagerCollector;
import com.m99.customwatchapp.sensors.SensorReading;
import com.m99.customwatchapp.sensors.SensorRegistry;
import com.m99.customwatchapp.sensors.SleepCollector;

import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Foreground service stub: owns BLE NUS server, DB, sensor registry, and protocol wiring.
 */
public class WatchForegroundService extends Service implements NusGattServer.Listener, SensorManagerCollector.ReadingListener {
    private static final String TAG = "GBW/Service";
    private static final String CHANNEL_ID = "gbw_watch";
    private static final int NOTIF_ID = 1001;
    public static final String PREFS = "gbw_prefs";
    private static final String PREF_HTTP_ENABLED = "http_log_server_enabled";
    public static final String PREF_HR_INTERVAL_SEC = "hr_interval_sec";
    public static final int DEFAULT_HR_INTERVAL_SEC = 2;

    private static volatile WatchForegroundService INSTANCE;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private WatchDatabase db;
    private SensorRegistry sensorRegistry;
    private SensorManagerCollector sensorManagerCollector;
    private com.m99.customwatchapp.sensors.ActivityCollector activityCollector;
    private NusGattServer nusGattServer;
    private ProtocolHandler protocolHandler;
    private SyncManager syncManager;
    private DebugHttpServer debugHttpServer;
    private volatile boolean bleStarted = false;
    private volatile String lastLog = "service starting";

    public static WatchForegroundService getInstance() { return INSTANCE; }

    public static void start(Context context) {
        Intent i = new Intent(context, WatchForegroundService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(i);
        } else {
            context.startService(i);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        INSTANCE = this;
        createNotificationChannel();
        startForeground(NOTIF_ID, buildNotification("Gadgetbridge Watch running"));

        try {
            EmojiCompat.init(new BundledEmojiCompatConfig(this));
        } catch (Exception e) {
            Log.w(TAG, "EmojiCompat init failed", e);
        }
        NotificationHelper.init(this);

        db = WatchDatabase.getInstance(this);
        int hrSec = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(PREF_HR_INTERVAL_SEC, DEFAULT_HR_INTERVAL_SEC);
        sensorManagerCollector = new SensorManagerCollector(this, this);
        sensorManagerCollector.setHrIntervalMs(hrSec * 1000L);
        activityCollector = new com.m99.customwatchapp.sensors.ActivityCollector(this, this, db.watchDao(), io);
        sensorRegistry = new SensorRegistry();
        sensorRegistry.register(new BatteryCollector(this, this));
        sensorRegistry.register(sensorManagerCollector);
        sensorRegistry.register(new SleepCollector(this, this));
        sensorRegistry.register(activityCollector);

        nusGattServer = new NusGattServer(this, this);
        syncManager = new SyncManager(db.watchDao(), nusGattServer);
        protocolHandler = new ProtocolHandler(nusGattServer, this::handleCommand, syncManager, this::handleNotification);
        nusGattServer.setProtocolHandler(protocolHandler);

        bleStarted = nusGattServer.start();
        onLog(bleStarted ? "BLE NUS started" : "BLE NUS not started");
        sensorRegistry.startAll();

        if (isHttpEnabledPref()) {
            startHttpServer();
        }

        // Send hello/caps best-effort on startup (useful when a client is already connected later).
        sendHelloAndCaps();
        Log.i(TAG, "Service created, bleStarted=" + bleStarted);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        try { stopHttpServer(); } catch (Exception ignored) { }
        try { sensorRegistry.stopAll(); } catch (Exception ignored) { }
        try { nusGattServer.stop(); } catch (Exception ignored) { }
        try { syncManager.shutdown(); } catch (Exception ignored) { }
        io.shutdown();
        if (INSTANCE == this) INSTANCE = null;
        Log.i(TAG, "Service destroyed");
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private ProtocolHandler.ProtocolResult handleCommand(String cmd, JSONObject payload, Envelope request) throws Exception {
        switch (cmd) {
            case "get_caps":
                JSONObject caps = sensorRegistry.buildCapsPayload("Gadgetbridge Watch", "H20/M99", "0.1.5-proto");
                nusGattServer.send(ProtocolCodec.caps(caps));
                return ProtocolHandler.ProtocolResult.ok();
            case "ping":
                return ProtocolHandler.ProtocolResult.ok();
            case "set_realtime":
                // Stub: accept and store desired state; real impl should toggle collectors per sensor.
                String sensor = payload != null ? payload.optString("sensor", null) : null;
                boolean enabled = payload != null && payload.optBoolean("enabled", false);
                int interval = payload != null ? payload.optInt("interval_sec", 5) : 5;
                JSONObject extra = new JSONObject();
                extra.put("sensor", sensor);
                extra.put("enabled", enabled);
                extra.put("interval_sec", interval);
                onLog("set_realtime stub sensor=" + sensor + " enabled=" + enabled);
                return ProtocolHandler.ProtocolResult.ok(extra);
            default:
                return ProtocolHandler.ProtocolResult.error("unsupported_command", "Unknown cmd: " + cmd);
        }
    }

    private void handleNotification(JSONObject payload, Envelope request) throws Exception {
        onLog("Notification from phone: " + (payload != null ? payload.optString("app_name", payload.optString("app_id", "?")) : "?")
                + " / " + (payload != null ? payload.optString("title", "") : ""));
        NotificationHelper.showFromPayload(this, payload);
    }

    @Override
    public void onReading(SensorReading reading) {
        // Persist to DB + outbox. Keep simple; avoid main thread DB.
        io.execute(() -> {
            try {
                SampleEntity entity = new SampleEntity();
                entity.sensor = reading.sensor;
                entity.ts = reading.ts;
                entity.valueNum = reading.valueNum;
                entity.valueText = reading.valueText;
                entity.unit = reading.unit;
                entity.accuracy = reading.accuracy;
                entity.confidence = reading.confidence;
                entity.source = reading.source;
                entity.quality = reading.quality;
                entity.rawJson = reading.raw != null ? reading.raw.toString() : null;
                entity.startTs = reading.startTs;
                entity.endTs = reading.endTs;
                entity.durationMs = reading.durationMs;
                entity.state = reading.state;
                entity.synced = false;
                long id = db.watchDao().insertSampleWithOutbox(entity);
                entity.id = id;
                // Best-effort realtime notify as protocol sample.
                JSONObject payload = reading.toPayloadJson();
                payload.put("id", id);
                nusGattServer.send(ProtocolCodec.sample(payload));
            } catch (Exception e) {
                Log.e(TAG, "Failed to persist/send reading", e);
            }
        });
    }

    @Override
    public void onLog(String message) {
        lastLog = message;
        LogStore.getInstance().add(message);
        Log.i(TAG, message == null ? "null" : message);
    }

    @Override
    public void onLineReceived(String line) {
        // ProtocolHandler already handles; hook available for debugging/metrics.
    }

    public List<SensorCapability> getCapabilities() {
        return sensorRegistry != null ? sensorRegistry.getAllCapabilities() : java.util.Collections.emptyList();
    }

    public org.json.JSONArray getAllSensorsJson() {
        return sensorManagerCollector != null ? sensorManagerCollector.listAllSensors() : new org.json.JSONArray();
    }

    public String getLastLog() { return lastLog; }
    public boolean isBleStarted() { return bleStarted; }
    public WatchDatabase getDatabase() { return db; }

    public boolean isHttpEnabledPref() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean(PREF_HTTP_ENABLED, false);
    }

    public void setHttpEnabledPref(boolean enabled) {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean(PREF_HTTP_ENABLED, enabled).apply();
    }

    public synchronized boolean startHttpServer() {
        if (debugHttpServer != null && debugHttpServer.isAlive()) return true;
        try {
            debugHttpServer = new DebugHttpServer(this, DebugHttpServer.DEFAULT_PORT);
            debugHttpServer.start();
            setHttpEnabledPref(true);
            onLog("HTTP log server started on port " + DebugHttpServer.DEFAULT_PORT);
            return true;
        } catch (Exception e) {
            onLog("HTTP log server start failed: " + e.getMessage());
            Log.w(TAG, "HTTP server start failed", e);
            debugHttpServer = null;
            return false;
        }
    }

    public synchronized void stopHttpServer() {
        if (debugHttpServer != null) {
            try { debugHttpServer.stop(); } catch (Exception ignored) { }
            debugHttpServer = null;
            setHttpEnabledPref(false);
            onLog("HTTP log server stopped");
        }
    }

    public synchronized boolean isHttpServerRunning() {
        return debugHttpServer != null && debugHttpServer.isAlive();
    }

    public int getHttpPort() { return DebugHttpServer.DEFAULT_PORT; }

    public int getHrIntervalSec() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getInt(PREF_HR_INTERVAL_SEC, DEFAULT_HR_INTERVAL_SEC);
    }

    public void setHrIntervalSec(int sec) {
        int clamped = Math.max(1, Math.min(60, sec));
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(PREF_HR_INTERVAL_SEC, clamped).apply();
        if (sensorManagerCollector != null) sensorManagerCollector.setHrIntervalMs(clamped * 1000L);
        onLog("HR interval set to " + clamped + "s");
    }

    public void sendHelloAndCaps() {
        io.execute(() -> {
            try {
                nusGattServer.send(ProtocolCodec.hello("Gadgetbridge Watch", "H20/M99", "0.1.5-proto"));
                JSONObject caps = sensorRegistry.buildCapsPayload("Gadgetbridge Watch", "H20/M99", "0.1.5-proto");
                nusGattServer.send(ProtocolCodec.caps(caps));
            } catch (Exception e) {
                Log.w(TAG, "hello/caps send failed", e);
            }
        });
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "Gadgetbridge Watch", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("BLE sync and sensor collection");
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String text) {
        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Gadgetbridge Watch")
                .setContentText(text)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setOngoing(true)
                .build();
    }
}
