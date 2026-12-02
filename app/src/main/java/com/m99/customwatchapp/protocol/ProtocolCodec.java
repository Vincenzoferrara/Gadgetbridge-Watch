package com.m99.customwatchapp.protocol;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.UUID;

/** Simple JSON codec/builders for protocol v0 messages. */
public class ProtocolCodec {

    public static String newMsgId() {
        return UUID.randomUUID().toString();
    }

    public static Envelope hello(String device, String model, String fw) throws JSONException {
        JSONObject payload = new JSONObject();
        payload.put("device", device);
        payload.put("model", model);
        payload.put("fw", fw);
        return new Envelope(MessageType.HELLO, newMsgId(), now(), "watch", payload);
    }

    public static Envelope caps(JSONObject capabilitiesPayload) throws JSONException {
        return new Envelope(MessageType.CAPS, newMsgId(), now(), "watch", capabilitiesPayload);
    }

    public static Envelope sample(JSONObject samplePayload) throws JSONException {
        return new Envelope(MessageType.SAMPLE, newMsgId(), now(), "watch", samplePayload);
    }

    public static Envelope sampleBatch(long fromId, long toId, int count, boolean hasMore, JSONArray samples) throws JSONException {
        JSONObject payload = new JSONObject();
        payload.put("from_id", fromId);
        payload.put("to_id", toId);
        payload.put("count", count);
        payload.put("has_more", hasMore);
        payload.put("samples", samples);
        return new Envelope(MessageType.SAMPLE_BATCH, newMsgId(), now(), "watch", payload);
    }

    public static Envelope cmdAck(String forMsgId, boolean ok, JSONObject extra) throws JSONException {
        JSONObject payload = new JSONObject();
        payload.put("for", forMsgId);
        payload.put("ok", ok);
        if (extra != null) {
            JSONArray names = extra.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.getString(i);
                    payload.put(k, extra.get(k));
                }
            }
        }
        return new Envelope(MessageType.CMD_ACK, newMsgId(), now(), "watch", payload);
    }

    public static Envelope error(String forMsgId, String code, String message) throws JSONException {
        JSONObject payload = new JSONObject();
        if (forMsgId != null) payload.put("for", forMsgId);
        payload.put("code", code);
        payload.put("message", message);
        return new Envelope(MessageType.ERROR, newMsgId(), now(), "watch", payload);
    }

    public static Envelope pong(String forMsgId) throws JSONException {
        JSONObject payload = new JSONObject();
        if (forMsgId != null) payload.put("for", forMsgId);
        return new Envelope(MessageType.PONG, newMsgId(), now(), "watch", payload);
    }

    public static String encode(Envelope envelope) throws JSONException {
        return envelope.toJson().toString();
    }

    public static Envelope decode(String line) throws JSONException {
        return Envelope.fromJsonString(line);
    }

    public static long now() {
        return System.currentTimeMillis();
    }
}
