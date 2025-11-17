## kv-common

### Overview
This part implements the **base Key–Common Store** used as the foundation for **Leader–Follower** and **Leaderless** databases

It contains main module:

- `kv-common` - shared Java library providing DTOs, exceptions, and the KVService interface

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


