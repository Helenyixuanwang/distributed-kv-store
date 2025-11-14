package com.cs6650.loadclient;

import org.openapitools.client.api.ProductApi;
import org.openapitools.client.model.CreateProduct201Response;
import org.openapitools.client.model.Product;

import java.util.Locale;
import java.util.Random;

public class LatencyProbe {
    private static final Random RND = new Random();
    private static final String ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final String[] MF_WORDS = {
            "Factory","Plant","Supplier","Distributor","Wonka","Production","Supply",
            "Wayne","Motors","Samsung","Foxconn","Airbus","Boeing"
    };

    public static void main(String[] args) throws Exception {
        final String base = (args.length > 0) ? args[0] : "http://localhost:8080/v1";
        final int N = (args.length > 1) ? Integer.parseInt(args[1]) : 10_000;

        ProductApi api = Clients.newProductApi(base);

        // Warmup about 100 requests to let JIT/HTTP connection settle
        for (int i = 0; i < 100; i++) {
            api.createProduct(nextProduct());
        }

        long startNanos = System.nanoTime();
        int ok = 0, fail = 0;

        for (int i = 0; i < N; i++) {
            try {
                CreateProduct201Response resp = api.createProduct(nextProduct());
                if (resp != null && resp.getProductId() != null) ok++;
                else fail++;
            } catch (Exception e) {
                fail++;
            }
        }
        long endNanos = System.nanoTime();

        double totalMs = (endNanos - startNanos) / 1_000_000.0;
        double avgMs = totalMs / N;
        double throughputReqPerSec = N / (totalMs / 1000.0);

        System.out.println("---- Single-thread Latency Probe ----");
        System.out.printf(Locale.US, "Requests: %d (ok=%d, fail=%d)%n", N, ok, fail);
        System.out.printf(Locale.US, "Total time: %.3f ms%n", totalMs);
        System.out.printf(Locale.US, "Avg latency: %.3f ms/req%n", avgMs);
        System.out.printf(Locale.US, "Throughput (1 thread): %.2f req/s%n", throughputReqPerSec);
    }

    // random product matching generated model
    private static Product nextProduct() {
        return new Product()
                .sku(randomSku10())
                .manufacturer(randomManufacturer())
                .categoryId(1 + RND.nextInt(100_000))
                .weight(100 + RND.nextInt(901))
                .someOtherId(1 + RND.nextInt(Integer.MAX_VALUE));
    }

    private static String randomSku10() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) sb.append(ALNUM.charAt(RND.nextInt(ALNUM.length())));
        return sb.toString();
    }

    private static String randomManufacturer() {
        int n = 2 + RND.nextInt(2); //
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append(' ');
            sb.append(MF_WORDS[RND.nextInt(MF_WORDS.length)]);
        }
        return sb.toString();
    }
}