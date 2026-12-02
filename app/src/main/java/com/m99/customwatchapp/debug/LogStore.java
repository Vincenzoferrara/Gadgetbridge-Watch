package com.m99.customwatchapp.debug;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/** Small in-memory ring buffer for app logs, readable via UI and debug HTTP server. */
public class LogStore {
    private static final int MAX_LINES = 500;
    private static final LogStore INSTANCE = new LogStore();

    private final Deque<String> lines = new ArrayDeque<>();
    private final SimpleDateFormat fmt = new SimpleDateFormat("HH:mm:ss.SSS", Locale.US);

    private LogStore() {}

    public static LogStore getInstance() { return INSTANCE; }

    public synchronized void add(String msg) {
        String line = fmt.format(new Date()) + " " + (msg == null ? "null" : msg);
        if (lines.size() >= MAX_LINES) {
            lines.removeFirst();
        }
        lines.addLast(line);
    }

    public synchronized List<String> snapshot() {
        return new ArrayList<>(lines);
    }

    public synchronized String tail(int n) {
        List<String> all = new ArrayList<>(lines);
        int from = Math.max(0, all.size() - Math.max(0, n));
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < all.size(); i++) {
            sb.append(all.get(i)).append('\n');
        }
        return sb.toString();
    }

    public synchronized void clear() {
        lines.clear();
    }

    public synchronized int size() { return lines.size(); }
}
