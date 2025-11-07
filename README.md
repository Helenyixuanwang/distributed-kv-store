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
