package com.m99.customwatchapp.sensors;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Aggregates collectors and produces capability reports. */
public class SensorRegistry {
    private final List<SensorCollector> collectors = new ArrayList<>();

    public void register(SensorCollector collector) {
        if (collector != null) collectors.add(collector);
    }

    public List<SensorCollector> getCollectors() {
        return collectors;
    }

    public List<SensorCapability> getAllCapabilities() {
        Map<String, SensorCapability> merged = new LinkedHashMap<>();
        for (SensorCollector collector : collectors) {
            for (SensorCapability cap : collector.getCapabilities()) {
                SensorCapability existing = merged.get(cap.sensor);
                if (existing == null || (!existing.supported && cap.supported)) {
                    merged.put(cap.sensor, cap);
                }
            }
        }
        return new ArrayList<>(merged.values());
    }

    public JSONObject buildCapsPayload(String device, String model, String fw) throws JSONException {
        JSONObject payload = new JSONObject();
        payload.put("device", device);
        payload.put("model", model);
        payload.put("fw", fw);
        JSONObject caps = new JSONObject();
        for (SensorCapability cap : getAllCapabilities()) {
            caps.put(cap.sensor, cap.toJson());
        }
        payload.put("capabilities", caps);
        return payload;
    }

    public void startAll() {
        for (SensorCollector c : collectors) c.start();
    }

    public void stopAll() {
        for (SensorCollector c : collectors) c.stop();
    }
}
