package com.m99.customwatchapp.sensors;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Skeleton collector based on Android SensorManager.
 * Detects available sensors and can emit normalized SensorReading objects.
 * Source: sensor_manager.
 */
public class SensorManagerCollector implements SensorCollector, SensorEventListener {
    private static final String TAG = "GBW/SensorMgr";

    public interface ReadingListener {
        void onReading(SensorReading reading);
    }

    private final SensorManager sensorManager;
    private final ReadingListener listener;
    private final Map<Integer, String> sensorTypeToName = new LinkedHashMap<>();
    private final List<Sensor> activeSensors = new ArrayList<>();
    private final Map<String, Long> lastEmitMs = new java.util.HashMap<>();
    private boolean started = false;

    private volatile long hrIntervalMs = 2000L;
    private static final long MIN_STEPS_MS = 30000L;
    private static final long MIN_TEMP_MS = 60000L;
    private static final long MIN_DEFAULT_MS = 5000L;

    // TYPE_STEP_COUNTER is cumulative since boot. GB expects an absolute *daily* total,
    // so we keep a small local baseline/offset and emit steps since local midnight.
    private static final String STEPS_PREFS = "gbw_steps";
    private static final String KEY_DAY_START = "day_start";
    private static final String KEY_BASELINE = "baseline";
    private static final String KEY_OFFSET = "offset";
    private static final String KEY_LAST_CUM = "last_cum";
    private final SharedPreferences stepsPrefs;

    public void setHrIntervalMs(long ms) { this.hrIntervalMs = Math.max(500L, ms); }
    public long getHrIntervalMs() { return hrIntervalMs; }

    public SensorManagerCollector(Context context, ReadingListener listener) {
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.listener = listener;
        this.stepsPrefs = context.getSharedPreferences(STEPS_PREFS, Context.MODE_PRIVATE);
        // Known mappings - extend as needed. Not all are mandatory/supported on H20/M99.
        sensorTypeToName.put(Sensor.TYPE_HEART_RATE, "heart_rate");
        sensorTypeToName.put(Sensor.TYPE_STEP_COUNTER, "steps");
        sensorTypeToName.put(21, "heart_rate"); // Some vendors expose HR as type 21
        sensorTypeToName.put(65572, "spo2"); // common vendor SpO2
        sensorTypeToName.put(33121, "spo2"); // common vendor SpO2
        sensorTypeToName.put(Sensor.TYPE_AMBIENT_TEMPERATURE, "temperature");
    }

    @Override
    public String getSourceName() {
        return "sensor_manager";
    }

    public org.json.JSONArray listAllSensors() {
        org.json.JSONArray arr = new org.json.JSONArray();
        if (sensorManager == null) return arr;
        for (Sensor s : sensorManager.getSensorList(Sensor.TYPE_ALL)) {
            try {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("type", s.getType());
                o.put("name", s.getName());
                o.put("vendor", s.getVendor());
                o.put("stringType", s.getStringType());
                arr.put(o);
            } catch (Exception ignored) {}
        }
        return arr;
    }

    @Override
    public List<SensorCapability> getCapabilities() {
        if (sensorManager == null) return Collections.emptyList();
        Map<String, SensorCapability> caps = new LinkedHashMap<>();
        // Default known capabilities, mark supported when sensor exists.
        caps.put("heart_rate", SensorCapability.unsupported("heart_rate"));
        caps.put("spo2", SensorCapability.unsupported("spo2"));
        caps.put("steps", SensorCapability.unsupported("steps"));
        caps.put("temperature", SensorCapability.unsupported("temperature"));

        for (Map.Entry<Integer, String> e : sensorTypeToName.entrySet()) {
            Sensor s = sensorManager.getDefaultSensor(e.getKey());
            if (s != null) {
                String name = e.getValue();
                boolean realtime = name.equals("heart_rate") || name.equals("spo2");
                boolean history = name.equals("steps") || name.equals("heart_rate") || name.equals("spo2");
                caps.put(name, new SensorCapability(name, true, realtime, history, false, getSourceName()));
            }
        }
        return new ArrayList<>(caps.values());
    }

    @Override
    public boolean hasAnySupportedCapability() {
        for (SensorCapability c : getCapabilities()) {
            if (c.supported) return true;
        }
        return false;
    }

    @Override
    public void start() {
        if (started || sensorManager == null) return;
        started = true;
        activeSensors.clear();
        java.util.Set<String> registeredNames = new java.util.HashSet<>();
        for (Map.Entry<Integer, String> e : sensorTypeToName.entrySet()) {
            String name = e.getValue();
            if (registeredNames.contains(name)) continue;
            Sensor s = sensorManager.getDefaultSensor(e.getKey());
            if (s != null) {
                registeredNames.add(name);
                activeSensors.add(s);
                sensorManager.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL);
                Log.i(TAG, "Registered sensor: " + name + " type=" + e.getKey() + " name=" + s.getName());
            }
        }
    }

    @Override
    public void stop() {
        started = false;
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        activeSensors.clear();
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event == null || event.sensor == null) return;
        String sensorName = sensorTypeToName.get(event.sensor.getType());
        if (sensorName == null) return;

        long now = System.currentTimeMillis();
        long minMs = minIntervalMs(sensorName);
        Long last = lastEmitMs.get(sensorName);
        if (last != null && (now - last) < minMs) return;

        SensorReading reading = new SensorReading();
        reading.sensor = sensorName;
        reading.ts = now;
        reading.source = getSourceName();
        reading.quality = "ok";
        reading.accuracy = mapAccuracy(event.accuracy);
        reading.raw = buildRaw(event);

        if (event.values != null && event.values.length > 0) {
            double rawValue = (double) event.values[0];
            if ("steps".equals(sensorName)) {
                Double dailySteps = normalizeDailySteps(event.sensor.getType(), rawValue, now);
                if (dailySteps == null) return; // invalid/reset handling skipped this sample
                reading.valueNum = dailySteps;
                reading.unit = unitFor(sensorName);
            } else if ("heart_rate".equals(sensorName) || "spo2".equals(sensorName) || "temperature".equals(sensorName)) {
                reading.valueNum = rawValue;
                reading.unit = unitFor(sensorName);
            } else {
                reading.valueNum = rawValue;
            }
        }

        lastEmitMs.put(sensorName, now);
        if (listener != null) {
            listener.onReading(reading);
        }
    }

    private long minIntervalMs(String sensorName) {
        if ("heart_rate".equals(sensorName)) return hrIntervalMs;
        if ("spo2".equals(sensorName)) return hrIntervalMs;
        if ("steps".equals(sensorName)) return MIN_STEPS_MS;
        if ("temperature".equals(sensorName)) return MIN_TEMP_MS;
        return MIN_DEFAULT_MS;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // No-op in skeleton.
    }

    private String mapAccuracy(int accuracy) {
        switch (accuracy) {
            case SensorManager.SENSOR_STATUS_ACCURACY_HIGH: return "high";
            case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM: return "medium";
            case SensorManager.SENSOR_STATUS_ACCURACY_LOW: return "low";
            default: return "unknown";
        }
    }

    private String unitFor(String sensorName) {
        if ("heart_rate".equals(sensorName)) return "bpm";
        if ("spo2".equals(sensorName)) return "%";
        if ("steps".equals(sensorName)) return "count";
        if ("temperature".equals(sensorName)) return "C";
        return null;
    }

    /**
     * Convert TYPE_STEP_COUNTER cumulative-since-boot value to a daily step count.
     * Returns null when the sample should be skipped (no usable value).
     */
    private Double normalizeDailySteps(int sensorType, double cumulative, long now) {
        if (sensorType != Sensor.TYPE_STEP_COUNTER) {
            // Unknown/vendor step sensor: treat as absolute count, non-negative.
            return cumulative < 0 ? null : cumulative;
        }
        if (cumulative < 0) return null;

        long dayStart = getDayStartMs(now);
        long storedDayStart = stepsPrefs.getLong(KEY_DAY_START, -1L);
        long baseline = stepsPrefs.getLong(KEY_BASELINE, -1L);
        long offset = stepsPrefs.getLong(KEY_OFFSET, 0L);
        long lastCum = stepsPrefs.getLong(KEY_LAST_CUM, -1L);
        long cum = (long) cumulative;

        boolean changed = false;
        if (storedDayStart != dayStart) {
            // New local day: baseline becomes current counter, offset resets.
            storedDayStart = dayStart;
            baseline = cum;
            offset = 0L;
            changed = true;
        }
        if (baseline < 0) {
            baseline = cum;
            changed = true;
        }
        if (lastCum >= 0 && cum < lastCum) {
            // Counter reset (reboot). Preserve steps already counted today.
            long countedBeforeReset = Math.max(0L, (lastCum - baseline) + offset);
            baseline = 0L;
            offset = countedBeforeReset;
            changed = true;
        }
        if (cum != lastCum) {
            lastCum = cum;
            changed = true;
        }
        if (changed) {
            stepsPrefs.edit()
                    .putLong(KEY_DAY_START, storedDayStart)
                    .putLong(KEY_BASELINE, baseline)
                    .putLong(KEY_OFFSET, offset)
                    .putLong(KEY_LAST_CUM, lastCum)
                    .apply();
        }

        long daily = (cum - baseline) + offset;
        if (daily < 0) daily = 0;
        return (double) daily;
    }

    private static long getDayStartMs(long now) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private JSONObject buildRaw(SensorEvent event) {
        JSONObject raw = new JSONObject();
        try {
            raw.put("type", event.sensor.getType());
            raw.put("name", event.sensor.getName());
            JSONArray values = new JSONArray();
            if (event.values != null) {
                for (float v : event.values) values.put((double) v);
            }
            raw.put("values", values);
        } catch (JSONException ignored) { }
        return raw;
    }
}
