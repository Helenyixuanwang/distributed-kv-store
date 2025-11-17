# Leaderless Replication Component

This module implements the **leaderless coordination layer** for the distributed key–value store using a Dynamo-style consistency model.  
Each logical node consists of two services:

- **leaderless-service** — handles client `GET`/`PUT` requests and coordinates replication
- **kv-store (sidecar)** — stores the actual key–value data locally for that node

My work focuses on implementing **R = 1** (local reads) and **W = N** (full write quorum), ensuring both functional correctness and observable consistency behaviors required by the assignment.

## Implementation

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

## Why This Matters in the Assignment

This module demonstrates the key concepts the assignment requires:

- **R=1 → possible stale reads**
- **W=N → strict write durability under full availability**
- **Network partitions or node failures → write rejection (503)**
- **Dynamo-style eventual consistency → partial propagation observable**

These behaviors are explicitly required and will appear in measurements during testing.

## Leaderless Testing Instructions (Local Docker)

### Unit test: leaderless_unit_test

A bash script that tests the inconsistency window in a Leaderless distributed KV store with W=N, R=1 configuration.

#### Purpose

This test validates:
1. **Inconsistency window detection** - reads during write propagation show temporary inconsistency
2. **Eventual consistency** - all nodes consistent after write acknowledgment
3. **W=N behavior** - coordinator waits for all nodes before returning

#### How to Run

##### 1. Start the Leaderless Cluster

```bash
// Under root directory
mvn -pl kv-common,kv-store,leaderless-service,kv-leader-follower -am clean package -DskipTests

cd leaderless-service/

docker-compose up -d
```

##### 2. Make Script Executable

```bash
chmod +x leaderless_unit_test.sh
```

##### 3. Run the Test

```bash
./leaderless_unit_test.sh
```

##### 4. Stop the Cluster 

```bash
docker-compose down
```

#### Test Cases

##### Test 1: Write to Random Node (Coordinator)
- Selects random node as Write Coordinator
- Sends async PUT request (runs in background)
- Write takes ~1.2-1.4 seconds due to W=N coordination

##### Test 2: Read During Update Window
- Immediately reads from other nodes while write is in progress
- **Expected**: 404 errors (data not yet replicated) = **Inconsistency Detected!**

##### Test 3: Read from Coordinator After Write
- After write completes, reads from the Coordinator
- **Expected**: Returns correct value ✓

##### Test 4: Read from All Nodes After Write
- After write completes, reads from every node
- **Expected**: All nodes return consistent data ✓

### Write & Verify Replication
```bash
curl -i -X PUT 'http://localhost:8091/v1/kv/test' \
-H 'Content-Type: application/json' -d '{"value":"hello"}'


for p in 8091 8092 8093 8094 8095; do
curl -s "http://localhost:$p/v1/kv/test"
done
```

### Quorum Failure (W = N)
```bash
docker stop l4

curl -i -X PUT 'http://localhost:8091/v1/kv/test' \
-H 'Content-Type: application/json' -d '{"value":"after-down"}'

docker start l4
```

### Local Read (R = 1)
```bash
curl -s "http://localhost:8092/v1/kv/test"
curl -s "http://localhost:8092/v1/debug/local_read/test"
```

### Observe Partial Writes After Failure
```bash
for p in 8091 8092 8093 8094 8095; do
curl -s "http://localhost:$p/v1/kv/test"
done
```


