package com.krikbuzz.service;

import java.util.List;

public final class Scoring {
    public static final List<String> BUCKETS = List.of("0-5", "6-10", "11+");
    public static String bucket(int runs) { return BUCKETS.get(runs <= 5 ? 0 : runs <= 10 ? 1 : 2); }
    public static int points(String predicted, int runs) {
        int gap = Math.abs(BUCKETS.indexOf(predicted) - BUCKETS.indexOf(bucket(runs)));
        return gap == 0 ? 10 : gap == 1 ? 3 : 0;
    }
}
