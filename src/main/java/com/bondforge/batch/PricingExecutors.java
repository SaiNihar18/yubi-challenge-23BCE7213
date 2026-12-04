package com.bondforge.batch;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Creates the thread pool that prices batches.
 *
 * <ul>
 *   <li><b>Fixed size</b>, one thread per CPU core by default. Pricing is pure computation, so more
 *       threads than cores would only add switching between them.</li>
 *   <li><b>Bounded queue</b>, so a huge batch cannot fill memory with waiting tasks.</li>
 *   <li><b>CallerRunsPolicy</b>: when the queue is full, the thread that submits the task runs it
 *       itself. That slows down submission exactly when workers are busy (back-pressure).</li>
 *   <li>Named daemon threads ({@code pricing-1}, ...) so they are easy to spot in a thread dump.</li>
 * </ul>
 */
public final class PricingExecutors {

    private PricingExecutors() {
    }

    /** Thread count to use: the configured value, or the number of cores when it is 0. */
    public static int threadCount(int configured) {
        if (configured < 0) {
            throw new IllegalArgumentException("threads must not be negative, got " + configured);
        }
        return configured == 0 ? Runtime.getRuntime().availableProcessors() : configured;
    }

    public static ThreadPoolExecutor create(int threads, int queueCapacity) {
        int size = threadCount(threads);
        AtomicInteger counter = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "pricing-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        return new ThreadPoolExecutor(size, size, 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(queueCapacity), factory, new ThreadPoolExecutor.CallerRunsPolicy());
    }
}
