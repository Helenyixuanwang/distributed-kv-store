#!/bin/bash

# Leaderless Database Unit Test (SPEC Compliant, macOS Compatible)
# Tests inconsistency window in leaderless replication

GREEN='\033[0;32m'
RED='\033[0;31m'
BLUE='\033[0;34m'
YELLOW='\033[1;33m'
NC='\033[0m'

echo "=========================================="
echo "  LEADERLESS DATABASE UNIT TEST"
echo "  Testing Inconsistency Window (SPEC)"
echo "=========================================="
echo ""

# Node URLs
NODES=(
    "http://localhost:8091"
    "http://localhost:8092"
    "http://localhost:8093"
    "http://localhost:8094"
    "http://localhost:8095"
)

passed=0
failed=0

# ============================================
# TEST 1: Write to random node (Coordinator)
# ============================================
echo -e "${BLUE}[TEST 1]${NC} Write key-value pair to a random node (Write Coordinator)"

COORDINATOR_INDEX=$((RANDOM % 5))
COORDINATOR="${NODES[$COORDINATOR_INDEX]}"
TEST_KEY="test-key-$(date +%s)-$RANDOM"
TEST_VALUE="test-value-$(date +%s)"

echo "  Coordinator: Node $((COORDINATOR_INDEX + 1)) (port 809$((COORDINATOR_INDEX + 1)))"
echo "  Key: $TEST_KEY"
echo "  Value: $TEST_VALUE"
echo ""

# Start write in background
echo "  Starting write (will take ~1.2-1.4 seconds)..."
curl -s -X PUT "$COORDINATOR/v1/kv/$TEST_KEY" \
    -H "Content-Type: application/json" \
    -d "{\"value\":\"$TEST_VALUE\"}" > /tmp/write_response_$$.json &
WRITE_PID=$!

# ============================================
# TEST 2: Read during update window
# ============================================
echo ""
echo -e "${BLUE}[TEST 2]${NC} Read from other nodes DURING update window (expect inconsistency)"
echo ""

inconsistency_found=0

for i in 0 1 2 3 4; do
    if [ $i -eq $COORDINATOR_INDEX ]; then
        continue
    fi
    
    NODE="${NODES[$i]}"
    NODE_NUM=$((i + 1))
    
    # Wait a tiny bit then read
    sleep 0.05
    
    echo "  Attempting read from Node $NODE_NUM..."
    http_code=$(curl -s -w "%{http_code}" -o /tmp/read_$$.json "$NODE/v1/kv/$TEST_KEY")
    
    if [ "$http_code" = "404" ]; then
        echo -e "  ${GREEN}✓${NC} Node $NODE_NUM: HTTP 404 (INCONSISTENCY DETECTED!)"
        inconsistency_found=1
        ((passed++))
    elif [ "$http_code" = "200" ]; then
        echo "  → Node $NODE_NUM: HTTP 200 (data already replicated)"
    else
        echo "  → Node $NODE_NUM: HTTP $http_code"
    fi
    
    rm -f /tmp/read_$$.json
done

echo ""
if [ $inconsistency_found -eq 1 ]; then
    echo -e "${GREEN}✓ INCONSISTENCY WINDOW DEMONSTRATED${NC}"
    echo "  Found at least one node without data during write propagation"
    ((passed++))
else
    echo "✗ Did not observe inconsistency window"
    ((failed++))
fi

# Wait for write to complete
echo ""
echo "  Waiting for write coordinator to finish..."
wait $WRITE_PID

write_http_code=$(cat /tmp/write_response_$$.json | tail -c 3)
if grep -q "version" /tmp/write_response_$$.json 2>/dev/null; then
    echo -e "  ${GREEN}✓${NC} Write completed successfully (HTTP 201)"
    ((passed++))
else
    echo -e "  ${RED}✗${NC} Write may have failed"
    ((failed++))
fi
rm -f /tmp/write_response_$$.json

# ============================================
# TEST 3: Read from Coordinator after write
# ============================================
echo ""
echo -e "${BLUE}[TEST 3]${NC} Read from Coordinator AFTER write acknowledgment (expect consistency)"
echo ""

http_code=$(curl -s -w "%{http_code}" -o /tmp/coord_read_$$.json "$COORDINATOR/v1/kv/$TEST_KEY")

if [ "$http_code" = "200" ]; then
    if grep -q "\"value\":\"$TEST_VALUE\"" /tmp/coord_read_$$.json 2>/dev/null; then
        echo -e "${GREEN}✓${NC} Coordinator (Node $((COORDINATOR_INDEX + 1))): Returns consistent data"
        ((passed++))
    else
        echo -e "${RED}✗${NC} Coordinator: Wrong value returned"
        ((failed++))
    fi
else
    echo -e "${RED}✗${NC} Coordinator: HTTP $http_code (expected 200)"
    ((failed++))
fi
rm -f /tmp/coord_read_$$.json

# ============================================
# TEST 4: Read from all nodes after write
# ============================================
echo ""
echo -e "${BLUE}[TEST 4]${NC} Read from ALL nodes AFTER write acknowledgment (expect consistency)"
echo ""

all_consistent=1

for i in 0 1 2 3 4; do
    NODE="${NODES[$i]}"
    NODE_NUM=$((i + 1))
    
    http_code=$(curl -s -w "%{http_code}" -o /tmp/node_read_$$.json "$NODE/v1/kv/$TEST_KEY")
    
    if [ "$http_code" = "200" ]; then
        if grep -q "\"value\":\"$TEST_VALUE\"" /tmp/node_read_$$.json 2>/dev/null; then
            echo -e "${GREEN}✓${NC} Node $NODE_NUM: Consistent (value matches)"
            ((passed++))
        else
            echo -e "${RED}✗${NC} Node $NODE_NUM: Inconsistent value"
            ((failed++))
            all_consistent=0
        fi
    else
        echo -e "${RED}✗${NC} Node $NODE_NUM: HTTP $http_code (expected 200)"
        ((failed++))
        all_consistent=0
    fi
    
    rm -f /tmp/node_read_$$.json
done

echo ""
if [ $all_consistent -eq 1 ]; then
    echo -e "${GREEN}✓ ALL NODES CONSISTENT${NC} after write acknowledgment"
    ((passed++))
else
    echo -e "${RED}✗ CONSISTENCY VIOLATION${NC}"
    ((failed++))
fi

# ============================================
# Summary
# ============================================
echo ""
echo "=========================================="
echo "           TEST SUMMARY"
echo "=========================================="
echo "Passed: $passed"
echo "Failed: $failed"
echo ""

if [ $failed -eq 0 ] && [ $inconsistency_found -eq 1 ]; then
    echo -e "${GREEN}✓✓✓ ALL TESTS PASSED ✓✓✓${NC}"
    echo ""
    echo "Successfully demonstrated:"
    echo "  ✓ W=N: Write to all nodes"
    echo "  ✓ R=1: Read from local node"
    echo "  ✓ Inconsistency window during propagation"
    echo "  ✓ Eventual consistency after write completes"
    echo ""
    echo "Your Leaderless service meets the SPEC requirements!"
    exit 0
else
    echo -e "${YELLOW}Tests completed with $failed failures${NC}"
    if [ $inconsistency_found -eq 0 ]; then
        echo ""
        echo "Note: Inconsistency window not demonstrated."
        echo "Try running the test multiple times or under load."
    fi
    exit $failed
fi
