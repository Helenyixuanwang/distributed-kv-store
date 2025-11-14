package com.cs6650.loadclient;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.concurrent.BlockingQueue;

/**
 * Get LatencyRecord objects from a BlockingQueue and writes them to a CSV file.
 */
public class CsvWriter implements Runnable {
    private final BlockingQueue<LatencyRecord> queue;
    private final String path;

    public CsvWriter(BlockingQueue<LatencyRecord> queue, String path) {
        this.queue = queue;
        this.path = path;
    }

    @Override
    public void run() {
        try (BufferedWriter out = new BufferedWriter(new FileWriter(path))) {
            out.write("start_Epoch_ms, request_type, latency_ms, status_code\n");

            while(true) {
                LatencyRecord r = queue.take();
                if (r == LatencyRecord.STOP) break;
                out.write(r.startEpochMillis + ",POST," + r.latencyMillis + "," + r.statusCode + "\n");
            }
            out.flush();
        } catch (IOException | InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}