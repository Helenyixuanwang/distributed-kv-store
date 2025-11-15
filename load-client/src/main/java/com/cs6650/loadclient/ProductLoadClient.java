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
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;

/**
 * Assignment 4 load tester for KV store (Leader-Follower & Leaderless).
 *
 * Key features:
 *  - Sends PUT /v1/kv/{key} and GET /v1/kv/{key}
 *  - Respects a read/write ratio (--writePercent)
 *  - Uses LOCAL-IN-TIME access patterns:
 *    Option 1: Small keyspace (--numKeys) with random access
 *    Option 2: Burst mode - write then immediately read same key (--burstReads)
 *  - Tracks latency, stale reads, and time since last write to the same key
 *  - Writes CSV with per-request metrics for offline analysis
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
		int burstReads = 0;       // --burstReads N: after each write, do N immediate reads
		boolean writesToAnyNode = false; // --writesToAnyNode (true for leaderless)
		String csvPath = null;    // --csv output.csv (optional but recommended)
		boolean noMetrics = false; // --noMetrics disables per-request metrics/CSV
		boolean hotKeys = false;  // --hotKeys: use zipfian distribution (80/20 rule)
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
		final long[] latencies = a.noMetrics ? null : new long[a.total * (1 + a.burstReads)];
		final AtomicInteger latIdx = a.noMetrics ? null : new AtomicInteger(0);
		final LongAdder ok = new LongAdder();
		final LongAdder bad = new LongAdder();
		final LongAdder staleReads = new LongAdder();
		final LongAdder totalOps = new LongAdder();

		// per-key last write version & time (for staleness + read/write interval)
		final AtomicLongArray lastWriteVersion = new AtomicLongArray(a.numKeys);
		final AtomicLongArray lastWriteTimeMs = new AtomicLongArray(a.numKeys);

		// Zipfian distribution for hot keys (if enabled)
		final double[] zipfianCDF = a.hotKeys ? computeZipfianCDF(a.numKeys, 1.0) : null;

		// executor
		ExecutorService pool = Executors.newFixedThreadPool(a.concurrency);
		Semaphore inflight = new Semaphore(a.concurrency);
		CountDownLatch done = new CountDownLatch(a.total);

		// main run
		Instant start = Instant.now();

		for (int i = 0; i < a.total; i++) {
			inflight.acquire();
			final int opIndex = i;
			final Args args = a;

			pool.execute(() -> {
				try {
					// choose op type
					boolean isWrite = ThreadLocalRandom.current().nextInt(100) < args.writePercent;

					// choose key for locality (small keyspace or hot keys)
					int keyIdx;
					if (zipfianCDF != null) {
						keyIdx = sampleZipfian(zipfianCDF);
					} else {
						keyIdx = ThreadLocalRandom.current().nextInt(args.numKeys);
					}
					String key = "k" + keyIdx;

					if (isWrite) {
						// Perform write
						long version = performWrite(client, args, leaderBase, key, opIndex,
								lastWriteVersion, lastWriteTimeMs, keyIdx,
								ok, bad, latencies, latIdx, csvQueue, totalOps);

						// Burst reads: immediately read the same key multiple times
						if (args.burstReads > 0 && version > 0) {
							for (int r = 0; r < args.burstReads; r++) {
								// Small delay to let async replication progress (but not complete)
								Thread.sleep(ThreadLocalRandom.current().nextInt(10, 50));

								// Read from random node (including followers)
								String readNode = args.nodes[ThreadLocalRandom.current().nextInt(args.nodes.length)];
								performRead(client, args, leaderBase, readNode, key, keyIdx,
										lastWriteVersion, lastWriteTimeMs,
										ok, bad, staleReads, latencies, latIdx, csvQueue, totalOps);
							}
						}
					} else {
						// Regular read
						String node = args.nodes[ThreadLocalRandom.current().nextInt(args.nodes.length)];
						performRead(client, args, leaderBase, node, key, keyIdx,
								lastWriteVersion, lastWriteTimeMs,
								ok, bad, staleReads, latencies, latIdx, csvQueue, totalOps);
					}

				} catch (Exception e) {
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
		if (!a.noMetrics && latIdx != null) {
			s = Stats.of(Arrays.copyOf(Objects.requireNonNull(latencies), latIdx.get()));
		}

		long produceMillis = Duration.between(start, lastResponse).toMillis();
		double produceTps = (totalOps.sum() * 1000.0) / Math.max(1, produceMillis);

		if (a.noMetrics) {
			System.out.printf(Locale.US,
					"\n=== KV Load Test ===\n" +
							"Nodes              : %s\n" +
							"Leader             : %s\n" +
							"Total base ops     : %,d\n" +
							"Burst reads/write  : %d\n" +
							"Total actual ops   : %,d\n" +
							"Concurrency        : %,d\n" +
							"Timeout (ms)       : %,d\n" +
							"Write %%            : %d%%\n" +
							"Num keys           : %,d\n" +
							"Hot keys (Zipfian) : %s\n" +
							"Success (2xx)      : %,d\n" +
							"Failures (!2xx/err): %,d\n" +
							"Produce duration   : %,d ms (%.2f req/s)\n" +
							"Stale reads        : %,d\n",
					String.join(",", a.nodes), leaderBase,
					a.total, a.burstReads, totalOps.sum(),
					a.concurrency, a.timeoutMs, a.writePercent, a.numKeys, a.hotKeys,
					ok.sum(), bad.sum(), produceMillis, produceTps,
					staleReads.sum()
			);
		} else {
			System.out.printf(Locale.US,
					"\n=== KV Load Test ===\n" +
							"Nodes              : %s\n" +
							"Leader             : %s\n" +
							"Total base ops     : %,d\n" +
							"Burst reads/write  : %d\n" +
							"Total actual ops   : %,d\n" +
							"Concurrency        : %,d\n" +
							"Timeout (ms)       : %,d\n" +
							"Write %%            : %d%%\n" +
							"Num keys           : %,d\n" +
							"Hot keys (Zipfian) : %s\n" +
							"Success (2xx)      : %,d\n" +
							"Failures (!2xx/err): %,d\n" +
							"Produce duration   : %,d ms (%.2f req/s)\n" +
							"Latency ms (all)   : mean=%.1f  median=%.1f  p99=%.1f  min=%d  max=%d\n" +
							"Stale reads        : %,d\n",
					String.join(",", a.nodes), leaderBase,
					a.total, a.burstReads, totalOps.sum(),
					a.concurrency, a.timeoutMs, a.writePercent, a.numKeys, a.hotKeys,
					ok.sum(), bad.sum(), produceMillis, produceTps,
					s != null ? s.mean : 0, s != null ? s.median : 0,
					s != null ? s.p99 : 0, s != null ? s.min : 0, s != null ? s.max : 0,
					staleReads.sum()
			);
			if (a.csvPath != null) {
				System.out.println("CSV written to: " + a.csvPath);
			}
		}
	}

	// ---------- Perform Write Operation ----------
	private static long performWrite(HttpClient client, Args args, String leaderBase,
									 String key, int opIndex,
									 AtomicLongArray lastWriteVersion, AtomicLongArray lastWriteTimeMs,
									 int keyIdx, LongAdder ok, LongAdder bad,
									 long[] latencies, AtomicInteger latIdx,
									 BlockingQueue<Record> csvQueue, LongAdder totalOps)
			throws IOException, InterruptedException {

		long t0 = args.noMetrics ? 0L : System.nanoTime();
		String node;

		if (args.writesToAnyNode) {
			// leaderless mode: any node may coordinate
			node = args.nodes[ThreadLocalRandom.current().nextInt(args.nodes.length)];
		} else {
			// leader-follower mode: all writes -> leader
			node = leaderBase;
		}

		String url = node + "/v1/kv/" + key;
		String valueJson = "{\"value\":\"v" + opIndex + "\"}";
		HttpRequest req = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofMillis(args.timeoutMs))
				.header("Content-Type", "application/json")
				.PUT(HttpRequest.BodyPublishers.ofString(valueJson))
				.build();

		HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
		int status = resp.statusCode();
		long version = 0L;

		if (status >= 200 && status < 300) {
			ok.increment();
			version = parseVersion(resp.body());
			long now = System.currentTimeMillis();
			lastWriteVersion.set(keyIdx, version);
			lastWriteTimeMs.set(keyIdx, now);
		} else {
			bad.increment();
		}

		totalOps.increment();

		if (!args.noMetrics) {
			long t1 = System.nanoTime();
			long latencyMs = TimeUnit.NANOSECONDS.toMillis(t1 - t0);

			int idx = latIdx.getAndIncrement();
			if (latencies != null && idx < latencies.length) {
				latencies[idx] = latencyMs;
			}

			if (csvQueue != null) {
				long epochMs = System.currentTimeMillis();
				int isCoordinator = node.equals(leaderBase) ? 1 : 0;
				csvQueue.offer(new Record(epochMs, "WRITE", node, key,
						latencyMs, status, version, 0, -1, isCoordinator));
			}
		}

		return version;
	}

	// ---------- Perform Read Operation ----------
	private static void performRead(HttpClient client, Args args, String leaderBase,
									String node, String key, int keyIdx,
									AtomicLongArray lastWriteVersion, AtomicLongArray lastWriteTimeMs,
									LongAdder ok, LongAdder bad, LongAdder staleReads,
									long[] latencies, AtomicInteger latIdx,
									BlockingQueue<Record> csvQueue, LongAdder totalOps)
			throws IOException, InterruptedException {

		long t0 = args.noMetrics ? 0L : System.nanoTime();

		String url = node + "/v1/kv/" + key;
		HttpRequest req = HttpRequest.newBuilder(URI.create(url))
				.timeout(Duration.ofMillis(args.timeoutMs))
				.GET()
				.build();

		HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString());
		int status = resp.statusCode();
		long version = 0L;
		int stale = 0;
		long intervalMs = -1;

		if (status >= 200 && status < 300) {
			ok.increment();
			version = parseVersion(resp.body());

			long now = System.currentTimeMillis();
			long lastVer = lastWriteVersion.get(keyIdx);
			long lastTs = lastWriteTimeMs.get(keyIdx);

			// Check for stale read (version less than last known write)
			if (lastVer > 0 && version < lastVer) {
				stale = 1;
				staleReads.increment();
			}
			if (lastTs > 0) {
				intervalMs = now - lastTs;
			}
		} else {
			bad.increment();
		}

		totalOps.increment();

		if (!args.noMetrics) {
			long t1 = System.nanoTime();
			long latencyMs = TimeUnit.NANOSECONDS.toMillis(t1 - t0);

			int idx = latIdx.getAndIncrement();
			if (latencies != null && idx < latencies.length) {
				latencies[idx] = latencyMs;
			}

			if (csvQueue != null) {
				long epochMs = System.currentTimeMillis();
				int isCoordinator = node.equals(leaderBase) ? 1 : 0;
				csvQueue.offer(new Record(epochMs, "READ", node, key,
						latencyMs, status, version, stale, intervalMs, isCoordinator));
			}
		}
	}

	// ---------- Zipfian distribution for hot keys ----------
	private static double[] computeZipfianCDF(int n, double skew) {
		double[] cdf = new double[n];
		double sum = 0;
		for (int i = 1; i <= n; i++) {
			sum += 1.0 / Math.pow(i, skew);
		}
		double cumulative = 0;
		for (int i = 0; i < n; i++) {
			cumulative += (1.0 / Math.pow(i + 1, skew)) / sum;
			cdf[i] = cumulative;
		}
		return cdf;
	}

	private static int sampleZipfian(double[] cdf) {
		double r = ThreadLocalRandom.current().nextDouble();
		for (int i = 0; i < cdf.length; i++) {
			if (r <= cdf[i]) return i;
		}
		return cdf.length - 1;
	}

	// ---------- Simple JSON parsing for "version" field ----------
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
		final String op;
		final String node;
		final String key;
		final long latencyMs;
		final int status;
		final long version;
		final int stale;
		final long intervalMs;
		final int isCoordinator;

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
				case "--burstReads":
					a.burstReads = Integer.parseInt(args[++i]); break;
				case "--hotKeys":
					a.hotKeys = true; break;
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
						"  java ProductLoadClient \\\n" +
						"    --nodes 'http://leader:8080,http://f1:8080,http://f2:8080,http://f3:8080,http://f4:8080' \\\n" +
						"    --leader 'http://leader:8080' \\\n" +
						"    --writePercent 10 --numKeys 100 \\\n" +
						"    --total 200000 --concurrency 400 \\\n" +
						"    --csv lf-w10-r90.csv [--timeoutMs 4000] [--burstReads 3] [--hotKeys]\n\n" +
						"Leaderless example:\n" +
						"  java ProductLoadClient \\\n" +
						"    --nodes 'http://n1:8080,http://n2:8080,http://n3:8080,http://n4:8080,http://n5:8080' \\\n" +
						"    --writesToAnyNode true \\\n" +
						"    --writePercent 10 --numKeys 100 \\\n" +
						"    --total 200000 --concurrency 400 \\\n" +
						"    --csv ll-w10-r90.csv\n\n" +
						"Local-in-time options:\n" +
						"  --numKeys N       : Use small keyspace (default: 100) for temporal locality\n" +
						"  --burstReads N    : After each write, immediately do N reads of same key\n" +
						"  --hotKeys         : Use Zipfian distribution (80/20 rule) for key access\n"
		);
		System.exit(2);
	}
}