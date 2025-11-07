package com.cs6650.kvcommon.exception;

import lombok.Getter;

@Getter
public class ReplicationException extends RuntimeException {
    private final int requiredAcks;
    private final int receivedAcks;

    public ReplicationException(int required, int received) {
        super(String.format("Replication failed: required %d but got %d",
                required, received));
        this.requiredAcks = required;
        this.receivedAcks = received;
    }
}