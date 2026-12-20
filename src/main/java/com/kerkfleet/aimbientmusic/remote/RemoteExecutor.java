package com.kerkfleet.aimbientmusic.remote;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded daemon executor for remote HTTP, downloads, and file writes.
 */
public final class RemoteExecutor implements AutoCloseable {

    private final ThreadPoolExecutor executor;

    /**
     * Creates the shared remote pool: two daemon threads and a bounded queue.
     */
    public RemoteExecutor() {
        this.executor = new ThreadPoolExecutor(
                RemoteLimits.EXECUTOR_THREADS,
                RemoteLimits.EXECUTOR_THREADS,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(RemoteLimits.EXECUTOR_QUEUE_CAPACITY),
                new RemoteThreadFactory(),
                new ThreadPoolExecutor.AbortPolicy());
        this.executor.allowCoreThreadTimeOut(false);
    }

    /**
     * Executor used by {@link java.net.http.HttpClient}.
     *
     * @return bounded daemon executor
     */
    public ExecutorService executor() {
        return executor;
    }

    /**
     * Submits work. Rejects when the queue is full rather than running on the caller.
     *
     * @param task work to run off the caller thread
     */
    public void execute(Runnable task) {
        try {
            executor.execute(task);
        } catch (RejectedExecutionException rejected) {
            throw new IllegalStateException("Remote executor is saturated or shut down", rejected);
        }
    }

    /**
     * True when every worker thread has stopped.
     *
     * @return termination state
     */
    public boolean isTerminated() {
        return executor.isTerminated();
    }

    /**
     * True after {@link #close()} and before workers finish.
     *
     * @return shutdown state
     */
    public boolean isShutdown() {
        return executor.isShutdown();
    }

    @Override
    public void close() {
        executor.shutdownNow();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private static final class RemoteThreadFactory implements ThreadFactory {
        private final AtomicInteger sequence = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "aimbient-remote-" + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}
