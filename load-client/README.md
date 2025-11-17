# Load Client for Distributed KV Store Testing

A load testing client for evaluating Leader-Follower and Leaderless distributed key-value stores.

## Building

```bash
mvn clean package
```

## Usage

### Leader-Follower Mode

```bash
java -Xms512m -Xmx1024m -jar target/load-client-1.0.0.jar \
  --nodes "http://10.0.0.222:8080,http://10.0.0.222:8081,http://10.0.0.222:8082,http://10.0.0.222:8083,http://10.0.0.222:8084" \
  --leader "http://10.0.0.222:8080" \
  --writePercent 10 --numKeys 50 \
  --total 10000 --concurrency 100 \
  --csv w5r1-10.csv
```

### Leaderless Mode

```bash
java -Xms512m -Xmx1024m -jar target/load-client-1.0.0.jar \
  --nodes "http://10.0.0.222:8091,http://10.0.0.222:8092,http://10.0.0.222:8093,http://10.0.0.222:8094,http://10.0.0.222:8095" \
  --writesToAnyNode true \
  --writePercent 10 --numKeys 50 \
  --total 10000 --concurrency 100 \
  --csv leaderless-10.csv
```

### Command Line Arguments

| Argument | Description | Default |
|----------|-------------|---------|
| `--nodes` | Comma-separated list of node URLs (required) | - |
| `--leader` | Leader node URL for Leader-Follower mode | First node |
| `--total` | Total number of operations | 200,000 |
| `--concurrency` | Number of concurrent threads | 400 |
| `--writePercent` | Percentage of write operations (0-100) | 10 |
| `--numKeys` | Number of unique keys | 100 |
| `--writesToAnyNode` | Enable leaderless mode | false |
| `--csv` | Output CSV file path | null |

---

# Core Implementation

## How does your test generator work?

The load client generates concurrent HTTP requests to test distributed KV store performance:

### 1. Setup Phase
```java
// Create HTTP client with connection pooling
HttpClient client = HttpClient.newBuilder()
    .connectTimeout(Duration.ofMillis(a.timeoutMs))
    .build();

// Create thread pool for concurrent operations
ExecutorService pool = Executors.newFixedThreadPool(a.concurrency);

// Track per-key state for stale read detection
AtomicLongArray lastWriteVersion = new AtomicLongArray(a.numKeys);
AtomicLongArray lastWriteTimeMs = new AtomicLongArray(a.numKeys);
```

### 2. Operation Loop
```java
for (int i = 0; i < a.total; i++) {
    pool.execute(() -> {
        // 1. Decide operation type (READ or WRITE)
        boolean isWrite = ThreadLocalRandom.current().nextInt(100) < args.writePercent;
        
        // 2. Select key from small keyspace
        int keyIdx = ThreadLocalRandom.current().nextInt(args.numKeys);
        String key = "k" + keyIdx;
        
        // 3. Select target node
        if (isWrite && !args.writesToAnyNode) {
            node = leaderBase;  // Leader-Follower: writes to leader
        } else {
            node = args.nodes[random];  // Random node
        }
        
        // 4. Send HTTP request and measure latency
        long t0 = System.nanoTime();
        HttpResponse response = client.send(request);
        long latencyMs = (System.nanoTime() - t0) / 1_000_000;
        
        // 5. Track version for stale read detection
        if (isWrite) {
            lastWriteVersion.set(keyIdx, version);
        } else {
            if (version < lastWriteVersion.get(keyIdx)) {
                staleReads.increment();  // STALE READ DETECTED
            }
        }
        
        // 6. Log to CSV
        csvQueue.offer(new Record(op, node, key, latencyMs, version, stale, ...));
    });
}
```

### 3. Statistics Calculation
After all operations complete, calculate mean, median, P99 from collected latencies.

---

## How does it guarantee that reads and writes frequently occur on the same Key?

**Small keyspace with random selection.**

```java
int keyIdx = ThreadLocalRandom.current().nextInt(args.numKeys);  // 0-49
String key = "k" + keyIdx;
```

### The Calculation:

With default settings:
- `--numKeys 50` = only 50 possible keys (k0 through k49)
- `--total 10000` = 10,000 operations
- `--concurrency 100` = 100 simultaneous threads

**Result:**
- Each key accessed: 10,000 ÷ 50 = **~200 times** on average
- Probability of hitting same key: 1/50 = **2% per operation**
- The load generator continually mixes read–write operations over the same small keyspace
- With 100 concurrent threads: **~2 operations on same key at any moment**

### Why this works:

1. **Limited key options** (50 keys) forces repeated access to same keys
2. **High concurrency** (100 threads) creates overlapping accesses
3. **Random selection** distributes load but ensures collisions
4. **No complex scheduling needed** - statistics guarantee temporal locality

### Evidence from results:

Time interval distribution shows:
- Mean: 247-577ms between write and subsequent read of same key
- Median shorter than mean = left-skewed distribution
- Many reads occur within milliseconds of writes → **local-in-time achieved**

Stale read detection:
- W=1, R=5 with 10% writes: **4,381 stale reads** detected
- This proves reads are hitting keys shortly after writes (during replication window)

---

## CSV Output Format

```csv
epoch_ms,op,node,key,latency_ms,status,version,stale,time_since_last_write_ms,is_coordinator
```

Each row contains complete information for analyzing latency distributions and stale read patterns.