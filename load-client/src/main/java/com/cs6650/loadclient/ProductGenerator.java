package com.cs6650.loadclient;

import org.openapitools.client.model.Product;

import java.util.Random;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

public class ProductGenerator implements Runnable {
    private final BlockingQueue<Product> queue;
    private final int totalToGenerate;

    public ProductGenerator(BlockingQueue<Product> queue, int totalToGenerate) {
        this.queue = queue;
        this.totalToGenerate = totalToGenerate;
    }

    public static BlockingQueue<Product> newBuffer(int capacity) {
        return new ArrayBlockingQueue<>(capacity);
    }

    private static final Random RND = new Random();
    private static final String ALNUM = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final String[] MF_WORDS = {
            "Factory","Plant","Supplier","Distributor","Wonka","Production","Supply",
            "Wayne","Motors","Samsung","Foxconn","Airbus","Boeing"
    };

    // Generators
    private static String randomSku10() {
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            sb.append(ALNUM.charAt(RND.nextInt(ALNUM.length())));
        }
        return sb.toString();
    }

    private static String randomManufacturer() {
        int n = 2 + RND.nextInt(2); // 2 or 3 words
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            if (i > 0) sb.append(' ');
            sb.append(MF_WORDS[RND.nextInt(MF_WORDS.length)]);
        }
        return sb.toString();
    }

    private static int randomCategoryId() {
        return 1 + RND.nextInt(100_000);
    }

    private static int randomWeightGrams() {
        return 100 + RND.nextInt(901);
    }

    private static int positiveIntNonZero() {
        return 1 + RND.nextInt(Integer.MAX_VALUE);
    }

    // Producer
    @Override
    public void run() {
        try {
            for (int i = 0; i < totalToGenerate; i++) {
                Product p = new Product()
                        .sku(randomSku10())
                        .manufacturer(randomManufacturer())
                        .categoryId(randomCategoryId())
                        .weight(randomWeightGrams())
                        .someOtherId(positiveIntNonZero());

                queue.put(p); // blocks when full
            }
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }
}
