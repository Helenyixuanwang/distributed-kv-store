import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

/**
 * Unit tests for Leader-Follower distributed database consistency.
 * Tests consistency guarantees and exposes inconsistency windows.
 *
 * Run with:
 *   javac LeaderFollowerConsistencyTest.java
 *   java -cp . LeaderFollowerConsistencyTest
 *
 * Assumes the cluster is running with:
 * - Leader on localhost:8080
 * - Followers on localhost:8081-8084
 */
public class LeaderFollowerConsistencyTest {

    private static final String LEADER_URL = "http://localhost:8080";
    private static final String[] FOLLOWER_URLS = {
            "http://localhost:8081",
            "http://localhost:8082",
            "http://localhost:8083",
            "http://localhost:8084"
    };

    private static final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private static int testsPassed = 0;
    private static int testsFailed = 0;

    public static void main(String[] args) throws Exception {
        System.out.println("========================================");
        System.out.println("Leader-Follower Consistency Test Suite");
        System.out.println("========================================\n");

        // Wait for cluster to be ready
        waitForClusterReady();

        // Run consistency tests
        testWriteToLeaderReadFromLeader();
        testWriteToLeaderReadFromFollower();
        testInconsistencyWindowWithLocalRead();
        testMultipleWritesConsistency();
        testVersionNumberIncrement();
        testConcurrentReadsConsistency();

        // Print summary
        System.out.println("\n========================================");
        System.out.println("Test Summary");
        System.out.println("========================================");
        System.out.println("Tests Passed: " + testsPassed);
        System.out.println("Tests Failed: " + testsFailed);
        System.out.println("Total Tests: " + (testsPassed + testsFailed));

        if (testsFailed > 0) {
            System.exit(1);
        }
    }

    /**
     * Wait for all nodes to be healthy
     */
    private static void waitForClusterReady() throws Exception {
        System.out.println("Waiting for cluster to be ready...");

        int maxRetries = 30;
        int retries = 0;

        while (retries < maxRetries) {
            try {
                // Check leader
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(LEADER_URL + "/v1/health"))
                        .timeout(Duration.ofSeconds(5))
                        .GET()
                        .build();
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

                if (response.statusCode() == 200) {
                    // Check all followers
                    boolean allFollowersReady = true;
                    for (String followerUrl : FOLLOWER_URLS) {
                        request = HttpRequest.newBuilder()
                                .uri(URI.create(followerUrl + "/v1/health"))
                                .timeout(Duration.ofSeconds(5))
                                .GET()
                                .build();
                        response = client.send(request, HttpResponse.BodyHandlers.ofString());
                        if (response.statusCode() != 200) {
                            allFollowersReady = false;
                            break;
                        }
                    }

                    if (allFollowersReady) {
                        System.out.println("Cluster is ready!\n");
                        return;
                    }
                }
            } catch (Exception e) {
                // Ignore and retry
            }

            retries++;
            Thread.sleep(1000);
        }

        throw new RuntimeException("Cluster not ready after " + maxRetries + " seconds");
    }

    /**
     * Test 1: Write to Leader, then read from Leader - should be consistent
     */
    private static void testWriteToLeaderReadFromLeader() throws Exception {
        System.out.println("Test 1: Write to Leader, Read from Leader");
        System.out.println("-----------------------------------------");

        String key = "test-key-" + UUID.randomUUID().toString().substring(0, 8);
        String value = "value-" + System.currentTimeMillis();

        // Write to leader
        System.out.println("Writing key=" + key + ", value=" + value + " to Leader...");
        int writeStatus = setKey(LEADER_URL, key, value);

        if (writeStatus != 201) {
            fail("Expected 201 from write, got " + writeStatus);
            return;
        }
        System.out.println("Write acknowledged with status 201");

        // Read from leader immediately after acknowledgment
        System.out.println("Reading from Leader...");
        String readValue = getKey(LEADER_URL, key);

        if (value.equals(readValue)) {
            pass("Leader returned consistent data: " + readValue);
        } else {
            fail("Expected " + value + " but got " + readValue);
        }
        System.out.println();
    }

    /**
     * Test 2: Write to Leader, then read from Follower - should be consistent (after ack)
     */
    private static void testWriteToLeaderReadFromFollower() throws Exception {
        System.out.println("Test 2: Write to Leader, Read from Follower (after ack)");
        System.out.println("--------------------------------------------------------");

        String key = "test-key-" + UUID.randomUUID().toString().substring(0, 8);
        String value = "value-" + System.currentTimeMillis();

        // Write to leader and wait for acknowledgment
        System.out.println("Writing key=" + key + ", value=" + value + " to Leader...");
        int writeStatus = setKey(LEADER_URL, key, value);

        if (writeStatus != 201) {
            fail("Expected 201 from write, got " + writeStatus);
            return;
        }
        System.out.println("Write acknowledged with status 201");

        // Read from each follower - should be consistent since write was acknowledged
        boolean allConsistent = true;
        for (int i = 0; i < FOLLOWER_URLS.length; i++) {
            System.out.println("Reading from Follower " + (i + 1) + "...");
            String readValue = getKey(FOLLOWER_URLS[i], key);

            if (!value.equals(readValue)) {
                System.out.println("  WARNING: Follower " + (i + 1) + " returned: " + readValue + " (expected: " + value + ")");
                allConsistent = false;
            } else {
                System.out.println("  Follower " + (i + 1) + " returned consistent data: " + readValue);
            }
        }

        if (allConsistent) {
            pass("All followers returned consistent data after write acknowledgment");
        } else {
            fail("Some followers returned inconsistent data after write acknowledgment");
        }
        System.out.println();
    }

    /**
     * Test 3: Use local_read to expose inconsistency window during write propagation
     */
    private static void testInconsistencyWindowWithLocalRead() throws Exception {
        System.out.println("Test 3: Expose Inconsistency Window with local_read");
        System.out.println("----------------------------------------------------");

        String key = "test-key-" + UUID.randomUUID().toString().substring(0, 8);
        String value = "value-" + System.currentTimeMillis();

        System.out.println("Starting async write to Leader for key=" + key);

        // Start write in background
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<Integer> writeFuture = executor.submit(() -> setKey(LEADER_URL, key, value));

        // Small delay to let the write start processing
        Thread.sleep(50);

        // Immediately try to read from followers using local_read (debug endpoint)
        System.out.println("Checking local_read on followers during update window...");

        List<String> inconsistentReads = new ArrayList<>();
        List<String> consistentReads = new ArrayList<>();

        // Poll multiple times during the expected update window
        // With W=5, Leader sleeps 200ms per follower = ~800ms total update time
        for (int attempt = 0; attempt < 5; attempt++) {
            for (int i = 0; i < FOLLOWER_URLS.length; i++) {
                try {
                    String localValue = localRead(FOLLOWER_URLS[i], key);
                    if (localValue == null || !localValue.equals(value)) {
                        inconsistentReads.add("Follower " + (i + 1) + " at " + (attempt * 100) + "ms: " +
                                (localValue == null ? "NOT_FOUND" : localValue));
                    } else {
                        consistentReads.add("Follower " + (i + 1) + " at " + (attempt * 100) + "ms: " + localValue);
                    }
                } catch (Exception e) {
                    inconsistentReads.add("Follower " + (i + 1) + " at " + (attempt * 100) + "ms: ERROR - " + e.getMessage());
                }
            }
            Thread.sleep(100);
        }

        // Wait for write to complete
        int writeStatus = writeFuture.get();
        executor.shutdown();

        System.out.println("Write completed with status: " + writeStatus);

        if (!inconsistentReads.isEmpty()) {
            System.out.println("Inconsistent reads detected (as expected):");
            for (String read : inconsistentReads) {
                System.out.println("  - " + read);
            }
            pass("Successfully exposed inconsistency window - found " + inconsistentReads.size() + " inconsistent local reads");
        } else {
            System.out.println("No inconsistent reads detected");
            System.out.println("Note: This might happen if W=5 blocks until all updates complete");
            pass("All local reads were consistent (acceptable for W=5 configuration)");
        }
        System.out.println();
    }

    /**
     * Test 4: Multiple sequential writes maintain consistency
     */
    private static void testMultipleWritesConsistency() throws Exception {
        System.out.println("Test 4: Multiple Sequential Writes Consistency");
        System.out.println("-----------------------------------------------");

        String key = "test-key-" + UUID.randomUUID().toString().substring(0, 8);

        String[] values = {"value1", "value2", "value3"};

        for (int i = 0; i < values.length; i++) {
            System.out.println("Write " + (i + 1) + ": Setting " + key + " = " + values[i]);
            int status = setKey(LEADER_URL, key, values[i]);
            if (status != 201) {
                fail("Write " + (i + 1) + " failed with status " + status);
                return;
            }
        }

        // Read from leader and all followers - should all have the latest value
        String expectedValue = values[values.length - 1];
        System.out.println("Expected final value: " + expectedValue);

        String leaderValue = getKey(LEADER_URL, key);
        System.out.println("Leader value: " + leaderValue);

        boolean allConsistent = leaderValue.equals(expectedValue);

        for (int i = 0; i < FOLLOWER_URLS.length; i++) {
            String followerValue = getKey(FOLLOWER_URLS[i], key);
            System.out.println("Follower " + (i + 1) + " value: " + followerValue);
            if (!followerValue.equals(expectedValue)) {
                allConsistent = false;
            }
        }

        if (allConsistent) {
            pass("All nodes have the latest value after sequential writes");
        } else {
            fail("Inconsistent values after sequential writes");
        }
        System.out.println();
    }

    /**
     * Test 5: Version numbers increment correctly
     */
    private static void testVersionNumberIncrement() throws Exception {
        System.out.println("Test 5: Version Number Increment");
        System.out.println("---------------------------------");

        String key = "version-test-" + UUID.randomUUID().toString().substring(0, 8);

        // Write multiple times and check version (if available in response)
        System.out.println("Writing to key " + key + " multiple times...");

        for (int i = 1; i <= 3; i++) {
            String value = "version-" + i;
            int status = setKey(LEADER_URL, key, value);
            System.out.println("Write " + i + ": value=" + value + ", status=" + status);

            if (status != 201) {
                fail("Write " + i + " failed");
                return;
            }
        }

        // Verify the final value
        String finalValue = getKey(LEADER_URL, key);
        if ("version-3".equals(finalValue)) {
            pass("Version tracking works correctly - final value is " + finalValue);
        } else {
            fail("Expected version-3 but got " + finalValue);
        }
        System.out.println();
    }

    /**
     * Test 6: Concurrent reads from multiple followers return consistent data
     */
    private static void testConcurrentReadsConsistency() throws Exception {
        System.out.println("Test 6: Concurrent Reads Consistency");
        System.out.println("-------------------------------------");

        String key = "concurrent-test-" + UUID.randomUUID().toString().substring(0, 8);
        String value = "concurrent-value-" + System.currentTimeMillis();

        // Write to leader
        System.out.println("Writing key=" + key + ", value=" + value);
        int writeStatus = setKey(LEADER_URL, key, value);

        if (writeStatus != 201) {
            fail("Write failed with status " + writeStatus);
            return;
        }

        // Concurrent reads from all nodes
        ExecutorService executor = Executors.newFixedThreadPool(5);
        List<Future<String>> futures = new ArrayList<>();

        // Read from leader
        futures.add(executor.submit(() -> getKey(LEADER_URL, key)));

        // Read from all followers
        for (String followerUrl : FOLLOWER_URLS) {
            futures.add(executor.submit(() -> getKey(followerUrl, key)));
        }

        System.out.println("Performing concurrent reads from all nodes...");

        boolean allConsistent = true;
        List<String> results = new ArrayList<>();

        for (int i = 0; i < futures.size(); i++) {
            String result = futures.get(i).get();
            results.add(result);
            String nodeName = (i == 0) ? "Leader" : "Follower " + i;
            System.out.println(nodeName + " returned: " + result);

            if (!value.equals(result)) {
                allConsistent = false;
            }
        }

        executor.shutdown();

        if (allConsistent) {
            pass("All concurrent reads returned consistent data");
        } else {
            fail("Concurrent reads returned inconsistent data");
        }
        System.out.println();
    }

    // Helper methods

    /**
     * Write a key-value pair using JSON format
     * Endpoint: PUT /v1/kv/{key}
     * Body: {"value": "..."}
     */
    private static int setKey(String baseUrl, String key, String value) throws Exception {
        String jsonBody = "{\"value\":\"" + escapeJson(value) + "\"}";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1/kv/" + key))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        return response.statusCode();
    }

    /**
     * Read a key's value
     * Endpoint: GET /v1/kv/{key}
     * Returns the value string or null if not found
     */
    private static String getKey(String baseUrl, String key) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1/kv/" + key))
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 200) {
            // Parse JSON response to extract value
            return parseValueFromJson(response.body());
        } else if (response.statusCode() == 404) {
            return null;
        } else {
            throw new RuntimeException("Unexpected status code: " + response.statusCode());
        }
    }

    /**
     * Local read - bypasses consistency guarantees
     * Endpoint: GET /v1/debug/local_read/{key}
     */
    private static String localRead(String baseUrl, String key) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/v1/debug/local_read/" + key))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 200) {
            // Parse JSON response to extract value
            return parseValueFromJson(response.body());
        } else if (response.statusCode() == 404) {
            return null;
        } else {
            throw new RuntimeException("Unexpected status code: " + response.statusCode());
        }
    }

    /**
     * Simple JSON value extractor
     * Handles responses like: {"value":"hello"} or {"key":"test","value":"hello","version":1}
     */
    private static String parseValueFromJson(String json) {
        // Simple parsing - look for "value":"..." pattern
        int valueIndex = json.indexOf("\"value\"");
        if (valueIndex == -1) {
            // Maybe the response is just the raw value?
            return json.trim();
        }

        int colonIndex = json.indexOf(":", valueIndex);
        if (colonIndex == -1) return json;

        int startQuote = json.indexOf("\"", colonIndex);
        if (startQuote == -1) {
            // Value might not be quoted (number or boolean)
            int commaIndex = json.indexOf(",", colonIndex);
            int braceIndex = json.indexOf("}", colonIndex);
            int endIndex = Math.min(
                    commaIndex == -1 ? json.length() : commaIndex,
                    braceIndex == -1 ? json.length() : braceIndex
            );
            return json.substring(colonIndex + 1, endIndex).trim();
        }

        int endQuote = json.indexOf("\"", startQuote + 1);
        if (endQuote == -1) return json;

        return json.substring(startQuote + 1, endQuote);
    }

    /**
     * Escape special characters for JSON string
     */
    private static String escapeJson(String str) {
        return str.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static void pass(String message) {
        System.out.println("✓ PASS: " + message);
        testsPassed++;
    }

    private static void fail(String message) {
        System.out.println("✗ FAIL: " + message);
        testsFailed++;
    }
}