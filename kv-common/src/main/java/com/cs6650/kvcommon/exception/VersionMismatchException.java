package com.cs6650.kvcommon.exception;

public class VersionMismatchException extends RuntimeException {
    private final int expectedVersion;
    public VersionMismatchException(int expectedVersion) {
        super("Expected version " + expectedVersion);
        this.expectedVersion = expectedVersion;
    }
    public int getExpectedVersion() { return expectedVersion; }
}
