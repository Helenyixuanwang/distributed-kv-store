package com.cs6650.kvcommon.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class KVEntry {
    private String key;
    private String value;
    private long version;
    private long timestamp;
    private String lastModifiedBy;

    // Constructor for new entries
    public KVEntry(String key, String value) {
        this.key = key;
        this.value = value;
        this.version = 1;
        this.timestamp = System.currentTimeMillis();
    }

    // Check if this entry is newer than another
    public boolean isNewerThan(KVEntry other) {
        if (this.version > other.version) {
            return true;
        } else if (this.version == other.version) {
            return this.timestamp > other.timestamp;
        }
        return false;
    }

    // Increment version for updates
    public void incrementVersion() {
        this.version++;
        this.timestamp = System.currentTimeMillis();
    }
}
