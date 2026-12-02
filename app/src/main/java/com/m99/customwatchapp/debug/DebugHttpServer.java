package com.m99.customwatchapp.debug;

import com.m99.customwatchapp.db.SampleEntity;
import com.m99.customwatchapp.db.WatchDatabase;
import com.m99.customwatchapp.sensors.SensorCapability;
import com.m99.customwatchapp.sync.WatchForegroundService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import fi.iki.elonen.NanoHTTPD;

/**
 * Tiny debug HTTP server. Enable from UI; read from PC via:
 *   curl http://<watch-ip>:8765/logs?tail=200
 */
public class DebugHttpServer extends NanoHTTPD {
    public static final int DEFAULT_PORT = 8765;

    private final WatchForegroundService service;
    private final ExecutorService queryExec = Executors.newSingleThreadExecutor();

    public DebugHttpServer(WatchForegroundService service, int port) {
        super(port);
        this.service = service;
    }

    @Override
    public void stop() {
        super.stop();
        queryExec.shutdownNow();
    }

    @Override
    public Response serve(IHTTPSession session) {
        try {
            String uri = session.getUri();
            Map<String, String> params = session.getParms();
            if ("/".equals(uri) || "/status".equals(uri)) return status();
            if ("/logs".equals(uri)) return withTimeout(() -> logs(params), 3);
            if ("/clear".equals(uri)) {
                LogStore.getInstance().clear();
                return text("ok\n");
            }
            if ("/caps".equals(uri)) return caps();
            if ("/samples".equals(uri)) return withTimeout(() -> samples(params), 4);
            if ("/sensors".equals(uri)) return sensors();
            return newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain; charset=utf-8", "not found\n");
        } catch (Exception e) {
            return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain; charset=utf-8",
                    "error: " + e + "\n");
        }
    }

    private Response withTimeout(Callable<Response> task, int seconds) {
        try {
            Future<Response> f = queryExec.submit(task);
            return f.get(seconds, TimeUnit.SECONDS);
        } catch (Exception e) {
            return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, "text/plain; charset=utf-8",
                    "timeout/error: " + e + "\n");
        }
    }

    private Response status() throws Exception {
        JSONObject o = new JSONObject();
        o.put("app", "gadgetbridge-watch");
        o.put("fw", "0.1.5-proto");
        o.put("serviceRunning", service != null);
        o.put("lastLog", service != null ? service.getLastLog() : null);
        o.put("logLines", LogStore.getInstance().size());
        if (service != null) {
            JSONArray caps = new JSONArray();
            for (SensorCapability c : service.getCapabilities()) {
                JSONObject jc = new JSONObject();
                jc.put("sensor", c.sensor);
                jc.put("supported", c.supported);
                jc.put("realtime", c.realtime);
                jc.put("history", c.history);
                jc.put("derived", c.derived);
                jc.put("source", c.source);
                caps.put(jc);
            }
            o.put("capabilities", caps);
            o.put("bleStarted", service.isBleStarted());
            o.put("httpPort", DEFAULT_PORT);
        }
        return json(o.toString(2) + "\n");
    }

    private Response logs(Map<String, String> params) {
        int tail = 200;
        try { tail = Integer.parseInt(params.get("tail")); } catch (Exception ignored) { }
        return text(LogStore.getInstance().tail(tail));
    }

    private Response caps() throws Exception {
        if (service == null) return text("service not running\n");
        JSONArray caps = new JSONArray();
        for (SensorCapability c : service.getCapabilities()) {
            JSONObject jc = new JSONObject();
            jc.put("sensor", c.sensor);
            jc.put("supported", c.supported);
            jc.put("realtime", c.realtime);
            jc.put("history", c.history);
            jc.put("derived", c.derived);
            jc.put("source", c.source);
            caps.put(jc);
        }
        return json(caps.toString(2) + "\n");
    }

    private Response sensors() throws Exception {
        if (service == null) return text("service not running\n");
        return json(service.getAllSensorsJson().toString(2) + "\n");
    }

    private Response samples(Map<String, String> params) throws Exception {
        if (service == null) return text("service not running\n");
        int limit = 50;
        try { limit = Integer.parseInt(params.get("limit")); } catch (Exception ignored) { }
        limit = Math.max(1, Math.min(500, limit));
        long sinceId = 0;
        try { sinceId = Long.parseLong(params.get("since_id")); } catch (Exception ignored) { }
        WatchDatabase db = service.getDatabase();
        List<SampleEntity> rows = db.watchDao().getSamplesSince(sinceId, limit);
        JSONArray arr = new JSONArray();
        for (SampleEntity s : rows) {
            JSONObject o = new JSONObject();
            o.put("id", s.id);
            o.put("sensor", s.sensor);
            o.put("ts", s.ts);
            o.put("valueNum", s.valueNum);
            o.put("valueText", s.valueText);
            o.put("unit", s.unit);
            o.put("accuracy", s.accuracy);
            o.put("confidence", s.confidence);
            o.put("source", s.source);
            o.put("quality", s.quality);
            o.put("synced", s.synced);
            arr.put(o);
        }
        return json(arr.toString(2) + "\n");
    }

    private Response text(String body) {
        return newFixedLengthResponse(Response.Status.OK, "text/plain; charset=utf-8", body == null ? "" : body);
    }

    private Response json(String body) {
        return newFixedLengthResponse(Response.Status.OK, "application/json; charset=utf-8", body == null ? "{}" : body);
    }
}
