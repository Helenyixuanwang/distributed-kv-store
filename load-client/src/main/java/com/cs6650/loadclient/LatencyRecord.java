package com.cs6650.loadclient;

// Define latency record
public final class LatencyRecord {
    public final long startEpochMillis;
    public final long latencyMillis;
    public final String method;
    public final int statusCode;

    public LatencyRecord(long startEpochMillis, long latencyMillis, String method, int statusCode) {
        this.startEpochMillis = startEpochMillis;
        this.latencyMillis = latencyMillis;
        this.method = method;
        this.statusCode = statusCode;
    }

    // Signal to writer to shutdown.
    public static final LatencyRecord STOP = new LatencyRecord(-1, -1, "STOP", -1);
}