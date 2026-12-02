package com.m99.customwatchapp.protocol;

/** Protocol v0 message types. */
public final class MessageType {
    private MessageType() {}

    public static final String HELLO = "hello";
    public static final String CAPS = "caps";
    public static final String SAMPLE = "sample";
    public static final String SAMPLE_BATCH = "sample_batch";
    public static final String SYNC_REQ = "sync_req";
    public static final String SYNC_ACK = "sync_ack";
    public static final String CMD = "cmd";
    public static final String CMD_ACK = "cmd_ack";
    public static final String ERROR = "error";
    public static final String PING = "ping";
    public static final String PONG = "pong";
    public static final String CHUNK = "chunk";
    public static final String NOTIFICATION = "notification";
}
