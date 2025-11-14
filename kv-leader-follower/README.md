# Leader-Follower KV Service

Leader-Follower replication implementation for CS6650 Assignment 4.

## Architecture

- **N=5**: 1 Leader + 4 Followers
- **Three configurations**:
    - W=5, R=1: Strong write consistency, fast reads
    - W=1, R=5: Fast writes, strong read consistency
    - W=3, R=3: Quorum-based balanced approach

## Quick Start

### Prerequisites

- Java 17+
- Maven 3.6+
- Docker & Docker Compose

### Build
```bash
mvn clean package
```

### Run with Docker

#### W=5, R=1 (Strong writes)
```bash
./start-w5r1.sh
```

#### W=1, R=5 (Strong reads)
```bash
./start-w1r5.sh
```

#### W=3, R=3 (Quorum)
```bash
./start-w3r3.sh
```

#### Stop all
```bash
./stop-all.sh
```

## API Endpoints

### Write
```bash
curl -X PUT http://localhost:8080/v1/kv/mykey \
  -H "Content-Type: application/json" \
  -d '{"value":"myvalue"}'
```

### Read
```bash
curl http://localhost:8080/v1/kv/mykey
```

### Local Read (Debug)
```bash
curl http://localhost:8081/v1/debug/local_read/mykey
```

### Health Check
```bash
curl http://localhost:8080/v1/health
```

## Testing

### Manual Test

1. Start cluster:
```bash
./start-w5r1.sh
```

2. Write to leader:
```bash
curl -X PUT http://localhost:8080/v1/kv/test \
  -H "Content-Type: application/json" \
  -d '{"value":"hello"}'
```

3. Read from leader:
```bash
curl http://localhost:8080/v1/kv/test
```

4. Read from follower:
```bash
curl http://localhost:8081/v1/kv/test
```

5. Test inconsistency window (local read):
```bash
# Write and immediately read from follower
curl -X PUT http://localhost:8080/v1/kv/test2 \
  -H "Content-Type: application/json" \
  -d '{"value":"world"}' &
sleep 0.05
curl http://localhost:8082/v1/debug/local_read/test2
```

## Configuration

### Environment Variables

- `MODE`: LF (Leader-Follower)
- `NODE_ID`: Unique node identifier
- `ROLE`: LEADER or FOLLOWER
- `PORT`: HTTP port
- `R`: Read quorum
- `W`: Write quorum
- `N`: Total replicas (5)
- `PEERS`: Comma-separated peer URLs (Leader only)
- `LEADER_URL`: Leader URL (Followers only)
- `DELAY_LEADER_TO_FOLLOWER`: 200ms
- `DELAY_FOLLOWER_UPDATE`: 100ms
- `DELAY_FOLLOWER_READ`: 50ms

## Performance Characteristics

### W=5, R=1
- Write latency: ~1000ms (all nodes must ack)
- Read latency: ~0ms (leader only)
- Best for: Read-heavy workloads

### W=1, R=5
- Write latency: ~0ms (async replication)
- Read latency: ~250ms (read from all nodes)
- Best for: Write-heavy workloads

### W=3, R=3
- Write latency: ~600ms (quorum)
- Read latency: ~150ms (quorum)
- Best for: Balanced workloads

## Project Structure
```
kv-leader-follower/
├── src/main/java/com/cs6650/kvstore/leaderfollower/
│   ├── LeaderFollowerApplication.java
│   ├── config/
│   │   └── LeaderFollowerConfig.java
│   ├── service/
│   │   ├── LeaderKVService.java
│   │   └── FollowerKVService.java
│   └── controller/
│       └── KVController.java
├── Dockerfile
├── docker-compose-w5r1.yml
├── docker-compose-w1r5.yml
├── docker-compose-w3r3.yml
└── README.md
```

## Troubleshooting

### Port conflicts
```bash
# Check what's using port 8080
lsof -i :8080

# Stop conflicting containers
docker ps
docker stop <container_id>
```

### Build errors
```bash
# Clean and rebuild
mvn clean install

# Rebuild Docker image
docker-compose -f docker-compose-w5r1.yml build --no-cache
```

### Check logs
```bash
# All containers
docker-compose -f docker-compose-w5r1.yml logs

# Specific container
docker logs kv-leader-w5r1
docker logs kv-follower1-w5r1
```