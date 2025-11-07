package com.cs6650.kvcommon.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Response for GET /v1/debug/metrics (optional).
 * Designed to be stable and easy to plot from your load generator.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MetricsSnapshot(
        long totalRequests,
        long totalReads,
        long totalWrites,
        double p50ReadMs,
        double p95ReadMs,
        double p99ReadMs,
        double p50WriteMs,
        double p95WriteMs,
        double p99WriteMs,
        long staleReads
) {}
