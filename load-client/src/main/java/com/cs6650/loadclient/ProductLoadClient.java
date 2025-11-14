package com.cs6650.loadclient;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;
import java.util.concurrent.ThreadLocalRandom;


/**
 * Assignment 4 load tester for KV store (Leader-Follower & Leaderless).
 *
 * It:
 *  - Sends PUT /v1/kv/{key} and GET /v1/kv/{key}
 *  - Respects a read/write ratio (--writePercent)
 *  - Uses a small keyspace (--numKeys) to create "local-in-time" accesses
 *  - Tracks latency, stale reads, and time since last write to the same key
 *  - Writes CSV with per-request metrics for offline analysis in Python
 */

public class ProductLoadClient {

	// ---------- CLI args ----------
	private static class Args {
		String[] nodes;           // all node base URLs (e.g. http://n1:8080,...)
		String leader;            // write coordinator (if null, nodes[0])
		int total = 200_000;      // --total
		int concurrency = 400;    // --concurrency
		int timeoutMs = 4000;     // --timeoutMs
		int writePercent = 10;    // --writePercent (0-100)
		int numKeys = 100;        // --numKeys (small keyspace -> local in time)
		boolean writesToAnyNode = false; // --writesToAnyNode (true for leaderless)
		String csvPath = null;    // --csv output.csv (optional but recommended)
		boolean noMetrics = false; // --noMetrics disables per-request metrics/CSV
	}

	public static void main(String[] argv) throws Exception {
		Args a = parseArgs(argv);
		if (a == null) {
			usageAndExit();
			return;
		}

		// HTTP client
		HttpClient client = HttpClient.newBuilder()
				.connectTimeout(Duration.ofMillis(a.timeoutMs))
				.version(HttpClient.Version.HTTP_1_1)
				.build();

		// Decide leader
		final String leaderBase = (a.leader != null) ? a.leader : a.nodes[0];

		// CSV writer (optional; DISABLED when --noMetrics)
		final BlockingQueue<Record> csvQueue =
				(!a.noMetrics && a.csvPath != null) ? new LinkedBlockingQueue<>(1_000_000) : null;
		final Thread csvWriter =
				(csvQueue != null) ? new Thread(new CsvWriter(csvQueue, a.csvPath), "csv-writer") : null;
		if (csvWriter != null) csvWriter.start();

		// metrics (disabled when --noMetrics)
		final long[] latencies = a.noMetrics ? null : new long[a.total];
		final AtomicInteger latIdx = a.noMetrics ? null : new AtomicInteger(0);
		final LongAdder ok = new LongAdder();
		final LongAdder bad = new LongAdder();
		final LongAdder staleReads = new LongAdder();

		// per-key last write version & time (for staleness + read/write interval)
		final AtomicLongArray lastWriteVersion = new AtomicLongArray(a.numKeys);
		final AtomicLongArray lastWriteTimeMs  = new AtomicLongArray(a.numKeys);

		// executor
		ExecutorService pool = Executors.newFixedThreadPool(a.concurrency);
		Semaphore inflight = new Semaphore(a.concurrency);
		CountDownLatch done = new CountDownLatch(a.total);

		// main run
		Instant start = Instant.now();

		for (int i = 0; i < a.total; i++) {
			inflight.acquire();
			final int opIndex = i;
			pool.execute(() -> {
				final long t0 = a.noMetrics ? 0L : System.nanoTime();
				int status = -1;
				long latencyMs = -1;
				String op = null;
				String node = null;
				String key = null;
				long version = 0L;
				int stale = 0;
				long intervalMs = -1;
				int isCoordinator = 0;

				try {
					// choose op type
					boolean isWrite = ThreadLocalRandom.current().nextInt(100) < a.writePercent;
					op = isWrite ? "WRITE" : "READ";

					// choose key for locality
					int keyIdx = ThreadLocalRandom.current().nextInt(a.numKeys);
					key = "k" + keyIdx;

					// choose node
					if (isWrite) {
						if (a.writesToAnyNode) {
							// leaderless mode: any node may coordinate
							node = a.nodes[ThreadLocalRandom.current().nextInt(a.nodes.length)];
						} else {
							// leader-follower mode: all writes -> leader
							node = leaderBase;
						}
					} else {
						// reads can go to any node
						node = a.nodes[ThreadLocalRandom.current().nextInt(a.nodes.length)];
					}

					isCoordinator = node.equals(leaderBase) ? 1 : 0;

					long nowMsBefore = System.currentTimeMillis();

					if (isWrite) {
						// PUT /v1/kv/{key}
						String url = node + "/v1/kv/" + key;
						// simple value; actual value content doesn't matter for assignment
						String valueJson = "{\"value\":\"v" + opIndex + "\"}";
						HttpRequest req = HttpRequest.newBuilder(URI.create(url))
								.timeout(Duration.ofMillis(a.timeoutMs))
								.header("Content-Type", "application/json")
								.PUT(HttpRequest.BodyPublishers.ofString(valueJson))
								.build();

						HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
						status = resp.statusCode();

						if (status >= 200 && status < 300) {
							ok.increment();
							version = parseVersion(resp.body());

							long now = System.currentTimeMillis();
							// update per-key write state
							lastWriteVersion.set(keyIdx, version);
							lastWriteTimeMs.set(keyIdx, now);
						} else {
							bad.increment();
						}
					} else {
						// GET /v1/kv/{key}
						String url = node + "/v1/kv/" + key;
						HttpRequest req = HttpRequest.newBuilder(URI.create(url))
								.timeout(Duration.ofMillis(a.timeoutMs))
								.GET()
								.build();

						HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
						status = resp.statusCode();

						if (status >= 200 && status < 300) {
							ok.increment();
							version = parseVersion(resp.body());

							long now = System.currentTimeMillis();
							long lastVer = lastWriteVersion.get(keyIdx);
							long lastTs = lastWriteTimeMs.get(keyIdx);
							if (lastVer > 0 && version < lastVer && !node.equals(leaderBase)) {
								stale = 1;
								staleReads.increment();
							}
							if (lastTs > 0) {
								intervalMs = now - lastTs;
							}
						} else {
							// treat non-200 as failure; no version / interval
							bad.increment();
						}
					}

					if (!a.noMetrics) {
						long t1 = System.nanoTime();
						latencyMs = TimeUnit.NANOSECONDS.toMillis(t1 - t0);

						int idx = latIdx.getAndIncrement();
						if (idx < latencies.length) latencies[idx] = latencyMs;

						if (csvQueue != null) {
							long epochMs = System.currentTimeMillis();
							csvQueue.offer(new Record(epochMs, op, node, key,
									latencyMs, status, version, stale, intervalMs, isCoordinator));
						}
					}


				} catch (IOException | InterruptedException e) {
					bad.increment();
					if (e instanceof InterruptedException) {
						Thread.currentThread().interrupt();
					}
				} finally {
					inflight.release();
					done.countDown();
				}
			});
		}

		done.await();
		Instant lastResponse = Instant.now();

		// stop CSV writer
		if (csvQueue != null) {
			csvQueue.offer(Record.POISON);
			csvWriter.join(5_000);
		}
		pool.shutdownNow();

		// compute stats (combined) when metrics enabled
		Stats s = null;
		if (!a.noMetrics) {
			s = Stats.of(Arrays.copyOf(Objects.requireNonNull(latencies), Objects.requireNonNull(latIdx).get()));
		}

		long produceMillis = Duration.between(start, lastResponse).toMillis();
		double produceTps = (a.total * 1000.0) / Math.max(1, produceMillis);

		if (a.noMetrics) {
			System.out.printf(Locale.US,
					"\n=== KV Load Test ===\n" +
							"Nodes              : %s\n" +
							"Leader             : %s\n" +
							"Total requests     : %,d\n" +
							"Concurrency        : %,d\n" +
							"Timeout (ms)       : %,d\n" +
							"Write %%            : %d%%\n" +
							"Num keys           : %,d\n" +
							"No-Metrics         : %s\n" +
							"Success (2xx)      : %,d\n" +
							"Failures (!2xx/err): %,d\n" +
							"Produce duration   : %,d ms (%.2f req/s)\n" +
							"Stale reads        : %,d\n",
					String.join(",", a.nodes), leaderBase,
					a.total, a.concurrency, a.timeoutMs, a.writePercent, a.numKeys, true,
					ok.sum(), bad.sum(), produceMillis, produceTps,
					staleReads.sum()
			);
		} else {
			System.out.printf(Locale.US,
					"\n=== KV Load Test ===\n" +
							"Nodes              : %s\n" +
							"Leader             : %s\n" +
							"Total requests     : %,d\n" +
							"Concurrency        : %,d\n" +
							"Timeout (ms)       : %,d\n" +
							"Write %%            : %d%%\n" +
							"Num keys           : %,d\n" +
							"Success (2xx)      : %,d\n" +
							"Failures (!2xx/err): %,d\n" +
							"Produce duration   : %,d ms (%.2f req/s)\n" +
							"Latency ms (all)   : mean=%.1f  median=%.1f  p99=%.1f  min=%d  max=%d\n" +
							"Stale reads        : %,d\n",
					String.join(",", a.nodes), leaderBase,
					a.total, a.concurrency, a.timeoutMs, a.writePercent, a.numKeys,
					ok.sum(), bad.sum(), produceMillis, produceTps,
					s.mean, s.median, s.p99, s.min, s.max,
					staleReads.sum()
			);
			if (a.csvPath != null) {
				System.out.println("CSV written to: " + a.csvPath);
			}
		}
	}


	// ---------- Simple JSON parsing for "version" field ----------
	// We deliberately avoid bringing in a JSON library; this is good enough
	// for the simple { "key":"...", "value":"...", "version":123, ... } responses.
	private static long parseVersion(String body) {
		if (body == null || body.isEmpty()) return 0L;
		int idx = body.indexOf("\"version\"");
		if (idx < 0) return 0L;
		idx = body.indexOf(':', idx);
		if (idx < 0) return 0L;
		int start = idx + 1;
		int end = start;
		while (end < body.length() && (Character.isWhitespace(body.charAt(end)) || body.charAt(end) == '\"')) {
			end++;
		}
		start = end;
		while (end < body.length() && (Character.isDigit(body.charAt(end)))) {
			end++;
		}
		if (start == end) return 0L;
		try {
			return Long.parseLong(body.substring(start, end));
		} catch (NumberFormatException e) {
			return 0L;
		}
	}

	// ---------- Stats ----------
	private static final class Stats {
		final double mean, median, p99;
		final int min, max;
		Stats(double mean, double median, double p99, int min, int max) {
			this.mean = mean; this.median = median; this.p99 = p99; this.min = min; this.max = max;
		}
		static Stats of(long[] a) {
			int n = a.length;
			if (n == 0) return new Stats(0,0,0,0,0);
			Arrays.sort(a, 0, n);
			long sum = 0; int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE;
			for (int i = 0; i < n; i++) {
				sum += a[i];
				if (a[i] < min) min = (int)a[i];
				if (a[i] > max) max = (int)a[i];
			}
			double mean = sum / (double) n;
			double median = (n % 2 == 1) ? a[n/2] : (a[n/2 - 1] + a[n/2]) / 2.0;
			int p99Index = (int)Math.ceil(0.99 * n) - 1;
			if (p99Index < 0) p99Index = 0;
			double p99 = a[p99Index];
			return new Stats(mean, median, p99, min, max);
		}
	}

	// ---------- CSV support ----------
	private static final class Record {
		final long epochMs;
		final String op;           // READ / WRITE
		final String node;         // base URL
		final String key;          // key string
		final long latencyMs;
		final int status;
		final long version;
		final int stale;           // 0 or 1
		final long intervalMs;     // ms since last write, or -1
		final int isCoordinator;   // 1 if node == leader, else 0

		static final Record POISON = new Record(-1, "", "", "", 0, 0,0,0,0,0);

		Record(long epochMs, String op, String node, String key,
			   long latencyMs, int status, long version, int stale,
			   long intervalMs, int isCoordinator) {
			this.epochMs = epochMs;
			this.op = op;
			this.node = node;
			this.key = key;
			this.latencyMs = latencyMs;
			this.status = status;
			this.version = version;
			this.stale = stale;
			this.intervalMs = intervalMs;
			this.isCoordinator = isCoordinator;
		}
	}

	private static final class CsvWriter implements Runnable {
		private final BlockingQueue<Record> q;
		private final String path;
		CsvWriter(BlockingQueue<Record> q, String path) {
			this.q = q;
			this.path = path;
		}
		@Override
		public void run() {
			try (PrintWriter out = new PrintWriter(path)) {
				out.println("epoch_ms,op,node,key,latency_ms,status,version,stale,time_since_last_write_ms,is_coordinator");
				while (true) {
					Record r = q.take();
					if (r == Record.POISON) break;
					out.printf(Locale.US,
							"%d,%s,%s,%s,%d,%d,%d,%d,%d,%d%n",
							r.epochMs,
							r.op,
							r.node,
							r.key,
							r.latencyMs,
							r.status,
							r.version,
							r.stale,
							r.intervalMs,
							r.isCoordinator
					);
				}
			} catch (IOException | InterruptedException e) {
				// best-effort only
				if (e instanceof InterruptedException) {
					Thread.currentThread().interrupt();
				}
			}
		}
	}

	// ---------- Arg parsing & usage ----------
	private static Args parseArgs(String[] args) {
		Args a = new Args();
		for (int i = 0; i < args.length; i++) {
			switch (args[i]) {
				case "--nodes":
					a.nodes = args[++i].split(",");
					break;
				case "--leader":
					a.leader = args[++i];
					break;
				case "--total":
					a.total = Integer.parseInt(args[++i]); break;
				case "--concurrency":
					a.concurrency = Integer.parseInt(args[++i]); break;
				case "--timeoutMs":
					a.timeoutMs = Integer.parseInt(args[++i]); break;
				case "--writePercent":
					a.writePercent = Integer.parseInt(args[++i]); break;
				case "--numKeys":
					a.numKeys = Integer.parseInt(args[++i]); break;
				case "--csv":
					a.csvPath = args[++i]; break;
				case "--writesToAnyNode":
					a.writesToAnyNode = Boolean.parseBoolean(args[++i]); break;
				case "--noMetrics":
					a.noMetrics = true; break;
				default:
					System.err.println("Unknown arg: " + args[i]);
					return null;
			}
		}
		if (a.nodes == null || a.nodes.length == 0) return null;
		if (a.writePercent < 0 || a.writePercent > 100) {
			System.err.println("--writePercent must be between 0 and 100");
			return null;
		}
		if (a.numKeys <= 0) {
			System.err.println("--numKeys must be > 0");
			return null;
		}
		if (a.noMetrics) {
			a.csvPath = null;
		}
		return a;
	}

	private static void usageAndExit() {
		System.err.println(
				"Usage (Leader-Follower example):\n" +
						"  java com.cs6650.loadclient.ProductLoadClient \\\n" +
						"    --nodes 'http://leader:8080,http://f1:8080,http://f2:8080,http://f3:8080,http://f4:8080' \\\n" +
						"    --leader 'http://leader:8080' \\\n" +
						"    --writePercent 10 --numKeys 100 \\\n" +
						"    --total 200000 --concurrency 400 \\\n" +
						"    --csv lf-w10-r90.csv [--timeoutMs 4000] [--noMetrics]\n\n" +
						"Leaderless example:\n" +
						"  java com.cs6650.loadclient.ProductLoadClient \\\n" +
						"    --nodes 'http://n1:8080,http://n2:8080,http://n3:8080,http://n4:8080,http://n5:8080' \\\n" +
						"    --writesToAnyNode true \\\n" +
						"    --writePercent 10 --numKeys 100 \\\n" +
						"    --total 200000 --concurrency 400 \\\n" +
						"    --csv ll-w10-r90.csv\n"
		);
		System.exit(2);
	}
}