package com.cs6650.loadclient;

import org.openapitools.client.ApiClient;
import org.openapitools.client.api.ProductApi;

public final class Clients {
    private Clients() {}

    // Create ONE ApiClient per thread and pass it into ProductApi.
    public static ProductApi newProductApi(String baseUrl) {
        ApiClient c = new ApiClient();
        c.setBasePath(baseUrl);
        c.setConnectTimeout(3_000);
        c.setReadTimeout(3_000);
        c.setWriteTimeout(3_000);
        return new ProductApi(c);
    }
}
