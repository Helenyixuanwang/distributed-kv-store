# cs6650-A4

A distributed key-value store implementation featuring **Leader-Follower** and **Leaderless** replication architectures with configurable consistency guarantees.

## Project Structure

```
cs6650-A4/
├── kv-common/              # Shared DTOs and interfaces
├── kv-leader-follower/     # Leader-Follower database service
├── kv-store/               # Core KV storage implementation
├── leaderless-service/     # Leaderless database service
└── load-client/            # Load testing client
```

### Module Descriptions

| Module | Description |
|--------|-------------|
| **kv-common** | Shared data transfer objects (DTOs), exceptions, and service interfaces used by all other modules |
| **kv-leader-follower** | Leader-Follower distributed database with configurable W and R quorum values |
| **kv-store** | Core key-value storage engine with versioning support |
| **leaderless-service** | Leaderless distributed database with W=N, R=1 configuration |
| **load-client** | Performance testing tool for measuring latency, throughput, and stale reads |

## Key Features

- **Configurable Quorum Settings**: W=5/R=1, W=1/R=5, W=3/R=3
- **Leaderless Replication**: W=N ensures all nodes updated before acknowledgment
- **Stale Read Detection**: Track version numbers to identify consistency violations
- **Simulated Network Delays**: 200ms leader-to-follower + 100ms follower processing delays
- **Comprehensive Load Testing**: Local-in-time access patterns for realistic consistency testing

## Quick Start

### Build All Services

```bash
mvn -pl kv-common,kv-store,kv-leader-follower,leaderless-service -am clean package -DskipTests
```

<<<<<<< HEAD
This module implements the **leaderless coordination layer** for the distributed key–value store using a Dynamo-style consistency model.  

My work focuses on implementing **R = 1** (local reads) and **W = N** (full write quorum), ensuring both functional correctness and observable consistency behaviors required by the assignment.

### What I Implemented

- **Local Reads (R = 1)**  
  All `GET` requests only read from the node's own kv-store sidecar.  
  This enables fast responses but may return stale values when replicas diverge.

- **Strong Write Quorum (W = N)**  
  A `PUT` is considered successful only when:
  1. The local sidecar successfully writes the value  
  2. *Every* remote node acknowledges the replication request

  If any node is down or times out, the write fails with HTTP `503`.

- **Peer Replication Logic**  
  The leaderless-service sends `ReplicateRequest` to all peers concurrently and aggregates acknowledgements.

- **Partial Write Behavior**  
  Even when a write fails to meet W quorum, sidecars that already applied the update retain it.  
  This matches Dynamo’s semantics and is expected in the assignment.

- **Versioning and Idempotent Replication**  
  Replicated writes carry an explicit version, ensuring consistent updates across nodes.

### Why This Matters in the Assignment

This module demonstrates the key concepts the assignment requires:

- **R=1 → possible stale reads**  
- **W=N → strict write durability under full availability**  
- **Network partitions or node failures → write rejection (503)**  
- **Dynamo-style eventual consistency → partial propagation observable**

These behaviors are explicitly required and will appear in your measurements during testing.

## Leaderless Testing Instructions (Local Docker)

### Write & Verify Replication
=======
### Run Leader-Follower Cluster

```bash
cd kv-leader-follower
./start-w5r1.sh
```

### Run Leaderless Cluster

```bash
cd leaderless-service
docker build --platform linux/arm64 -t leaderless-service:latest .
docker-compose up -d
```

### Run Load Tests

```bash
cd load-client
mvn clean package -DskipTests

java -Xms512m -Xmx1024m -jar target/load-client-1.0.0.jar \
  --nodes "http://localhost:8080,http://localhost:8081,http://localhost:8082,http://localhost:8083,http://localhost:8084" \
  --leader "http://localhost:8080" \
  --writePercent 10 --numKeys 50 \
  --total 10000 --concurrency 100 \
  --csv results.csv
```

## Assignment Requirements Covered

### 1. Leader-Follower Database
- ✓ Configurable W and R values (W=5/R=1, W=1/R=5, W=3/R=3)
- ✓ Simulated delays (200ms + 100ms)
- ✓ Strong consistency with quorum guarantees

### 2. Leaderless Database
- ✓ W=N, R=1 configuration
- ✓ Any node can be Write Coordinator
- ✓ Eventual consistency with inconsistency window

### 3. Load Testing
- ✓ Local-in-time access patterns (small keyspace)
- ✓ Stale read detection with version tracking
- ✓ CSV output for latency analysis
- ✓ Support for 1%, 10%, 50%, 90% write ratios

### 4. Unit Tests
- ✓ Leader-Follower consistency tests
- ✓ Leaderless inconsistency window tests
- ✓ `local_read` endpoint for internal testing

## Detailed Documentation

Each module contains its own README with specific instructions:

- **kv-common/README.md** - Shared DTOs and interfaces
- **kv-leader-follower/README.md** - Leader-Follower service setup and configuration
- **kv-store/README.md** - Core storage implementation details
- **leaderless-service/README.md** - Leaderless service setup and configuration
- **load-client/README.md** - Load testing usage, code walkthrough, and graph generation

## API Endpoints

### Public API (All Services)
- `PUT /v1/kv/{key}` - Write key-value pair
- `GET /v1/kv/{key}` - Read key-value pair
- `GET /v1/health` - Health check

### Debug API
- `GET /v1/debug/local_read/{key}` - Read local data (bypasses quorum)

### Internal API (Replication)
- `POST /v1/internal/replicate` - Receive replication updates

## Performance Results

See `load-client/README.md` for detailed analysis including:
- Latency distribution graphs (reads/writes)
- Long tail analysis (CDF plots)
- Time interval distributions
- Stale read statistics
- Throughput comparisons

## Architecture Highlights

### Leader-Follower
- Single leader coordinates all writes
- Followers receive async replication
- Quorum-based consistency guarantees
- R + W > N ensures no stale reads

### Leaderless
- Any node can coordinate writes
- W=N ensures all nodes updated
- R=1 enables fast local reads
- No single point of failure


