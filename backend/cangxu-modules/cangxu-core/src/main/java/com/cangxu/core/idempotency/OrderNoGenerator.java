package com.cangxu.core.idempotency;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 业务单号生成器
 */
public final class OrderNoGenerator {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final AtomicInteger SEQ = new AtomicInteger(100);

    private OrderNoGenerator() {
    }

    public static String next(String prefix) {
        int s = SEQ.updateAndGet(v -> v >= 999 ? 100 : v + 1);
        int rnd = ThreadLocalRandom.current().nextInt(10, 99);
        return prefix + "-" + LocalDateTime.now().format(FMT) + "-" + s + rnd;
    }
}
