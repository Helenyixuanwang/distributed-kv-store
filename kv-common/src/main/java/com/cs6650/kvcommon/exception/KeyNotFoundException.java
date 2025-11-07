package com.cs6650.kvcommon.exception;

import lombok.Getter;

@Getter
public class KeyNotFoundException extends RuntimeException {
    private final String key;

    public KeyNotFoundException(String key) {
        super("Key not found: " + key);
        this.key = key;
    }
}
