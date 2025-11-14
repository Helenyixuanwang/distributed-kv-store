# cs6650-A4

## NOTE:

Check file common_API.pdf during implementation for consistency

## KV-Store (kv-common & kv-store)

### Overview
This part implements the **base Key–Value Store** used as the foundation for **Leader–Follower** and **Leaderless** databases

It contains two main modules:

- `kv-common` - shared Java library providing DTOs, exceptions, and the KVService interface
- `kv-store` - standalone REST service implementing the in-memory key-value store

The KV Store supports unconditional writes, idempotent replication, and exposes the endpoints defined in the assignment specification.

### kv-common (Library)
The `kv-common` module defines all shared data types and interfaces used by other modules.

#### Contents

- **DTOs**
  - `SetRequest` – request body for client write (`value` required, optional `version`).
  - `GetResponse` – `{ key, value, version, timestamp, node }`.
  - `WriteAck` – `{ version }` returned by `PUT /v1/kv/{key}`.
  - `LocalReadResponse` – `{ key, value?, version?, nodeId }` for debug reads.
  - `ReplicateRequest` – internal write propagation `{ key, value, version, originId? }`.
  - `NodeStatus` – used by `/v1/health`.
  - `ErrorResponse` – `{ error, message, expectedVersion?, details? }`.
    
- **Interfaces**
  ```
  SetResponse set(String key, SetRequest request);
  GetResponse get(String key);
  GetResponse localRead(String key);
  boolean applyReplica(ReplicateRequest req);
  ```
- Exceptions: `KeyNotFoundException`, `VersionMismatchException`

These definitions guarantee that all modules—leader, follower, or coordinator—share the same API contract.

#### Usage
Add as Maven dependency in any module:
```
<dependency>
  <groupId>com.cs6650</groupId>
  <artifactId>kv-common</artifactId>
  <version>1.0.0</version>
</dependency>
```

### kv-store (Service) 
Implements an in-memory, thread-safe key–value store using `ConcurrentHashMap`.
Supports unconditional writes (auto-incrementing version) and basic read operations.

#### Endpoints
- `PUT /v1/kv/{key}` – store or update a key’s value
- `GET /v1/kv/{key}` – retrieve the current value
- `GET /v1/debug/local_read/{key}` – read from the local node (for debugging)
- `POST /v1/internal/replicate` - Apply replicated write from another node
- `GET /v1/health` - Node status/metadata

#### Example
```
# Write
curl -X PUT http://localhost:8080/v1/kv/test \
  -H "Content-Type: application/json" \
  -d '{"value":"hello world"}'

# Read
curl http://localhost:8080/v1/kv/test

# Local read (debug)
curl http://localhost:8080/v1/debug/local_read/test

# Replicate (simulate leader push)
curl -X POST http://localhost:8080/v1/internal/replicate \
  -H "Content-Type: application/json" \
  -d '{"key":"test","value":"from-leader","version":5,"originId":"node-1"}'

# Health check
curl http://localhost:8080/v1/health
```
###  KV Core & API Implementation

This module provides the **core key–value storage logic** and exposes the universal API endpoints used by all nodes (leader, follower, or leaderless).  
It is implemented in the `kv-store` service using `InMemoryKVService` and `KVController`.

#### Implementation Summary

| Component | Description |
|------------|--------------|
| **`InMemoryKVService`** | Implements `KVService` interface. Maintains a thread-safe `ConcurrentHashMap<String, KVEntry>` for key storage. Handles unconditional writes, version incrementing, timestamp tracking, and replication application. |
| **`KVController`** | REST controller mapping client requests to service calls. Provides endpoints defined in the shared API spec (`common_API.pdf`). |
| **Error Handling** | Custom exception handlers for `KeyNotFoundException`, validation errors, and unexpected server errors. Returns structured JSON `ErrorResponse` objects with proper HTTP status codes (400, 404, 500). |

#### Endpoints Implemented

| Method | Path | Description | Returns | Status |
|---------|------|--------------|----------|--------|
| **PUT** | `/v1/kv/{key}` | Set or update a key’s value | `{ "version": n }` | **201 Created** |
| **GET** | `/v1/kv/{key}` | Retrieve value + version + metadata | `{ "key","value","version","timestamp","node" }` | **200 OK** |
| **GET** | `/v1/debug/local_read/{key}` | Local node read for debugging | `{ "key","value","version","nodeId" }` | **200 OK** |
| **POST** | `/v1/internal/replicate` | Apply replication write from peer node | *(no body)* | **204 No Content** |
| **GET** | `/v1/health` | Node health status | `{ "status","nodeId","mode","uptime" }` | **200 OK** |

#### Error Responses

| Scenario | Example Command | Response | Status |
|-----------|-----------------|-----------|---------|
| **Missing key** | `GET /v1/kv/unknown` | `{ "error":"NotFound","code":"KEY_NOT_FOUND","message":"Key not found" }` | 404 |
| **Invalid JSON** | `PUT /v1/kv/test` with `{"wrongField":123}` | `{ "error":"BadRequest","message":"Invalid request body" }` | 400 |

#### Local Testing

```bash
# Build and package both modules
mvn clean package

# Run the KV Store service
cd kv-store
mvn spring-boot:run

# Test endpoints
curl -X PUT http://localhost:8080/v1/kv/test \
  -H "Content-Type: application/json" \
  -d '{"value":"hello"}'

curl http://localhost:8080/v1/kv/test
curl http://localhost:8080/v1/health

Automated Tests

Unit and integration tests are provided under src/test/java:

Test File	Purpose
InMemoryKVServiceTests.java	Validates set/get logic, versioning, and replication behavior
KVControllerTests.java	Verifies REST endpoints, JSON responses, and error handling
KvStoreApplicationTests.java	Ensures Spring context loads successfully

All tests pass (mvn test → BUILD SUCCESS ✅).
[INFO] Tests run: 5, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS

 
✅ Deliverable Summary

Implemented KV Core & API logic

Verified universal endpoints per shared specification

Added unit and integration tests

Confirmed Maven build success (mvn clean package & mvn test)

Validated all API endpoints via curl commands

Ready for integration with Leader/Follower and replication layers
```
## Leaderless Replication Component

This module implements the **leaderless coordination layer** for the distributed key–value store using a Dynamo-style consistency model.  
Each logical node consists of two services:

- **leaderless-service** — handles client `GET`/`PUT` requests and coordinates replication  
- **kv-store (sidecar)** — stores the actual key–value data locally for that node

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


