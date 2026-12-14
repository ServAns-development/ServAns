package xyz.matumaka.servans.paper;

import xyz.matumaka.servans.common.ServAnsLogger;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Serialises database work off the server thread.
 *
 * <p>Writes run one at a time so session and sample updates keep their order.
 * The queue is bounded: if the database cannot keep up, samples are dropped and
 * counted rather than piling up until the server runs out of memory. Dropping a
 * sample loses one data point; an unbounded queue eventually loses the server.</p>
 */
public final class AsyncWorker implements AutoCloseable {
    /** Roughly two hours of samples at the default interval before dropping. */
    private static final int MAX_QUEUED_TASKS = 512;
    private static final long SHUTDOWN_GRACE_SECONDS = 20;
    private static final long DROP_WARNING_INTERVAL_MILLIS = 60_000L;

    private final ServAnsLogger logger;
    private final ThreadPoolExecutor workers;
    private final ScheduledExecutorService timers;
    private final AtomicLong droppedTasks = new AtomicLong();
    private final AtomicLong lastDropWarning = new AtomicLong();

    public AsyncWorker(ServAnsLogger logger) {
        this.logger = logger;
        this.workers = new ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(MAX_QUEUED_TASKS),
            runnable -> {
                Thread thread = new Thread(runnable, "ServAns-Database");
                thread.setDaemon(true);
                return thread;
            },
            (task, executor) -> onRejected()
        );
        this.timers = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "ServAns-Timer");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void execute(Runnable task) {
        try {
            workers.execute(wrap(task));
        } catch (RejectedExecutionException error) {
            onRejected();
        }
    }

    public void scheduleAtFixedRate(Runnable task, long initialDelaySeconds, long periodSeconds) {
        timers.scheduleAtFixedRate(wrap(task), initialDelaySeconds, periodSeconds, TimeUnit.SECONDS);
    }

    public void schedule(Runnable task, long delaySeconds) {
        timers.schedule(wrap(task), delaySeconds, TimeUnit.SECONDS);
    }

    /** Number of background tasks dropped because the queue was full. */
    public long droppedTasks() {
        return droppedTasks.get();
    }

    private void onRejected() {
        long dropped = droppedTasks.incrementAndGet();
        long now = System.currentTimeMillis();
        long previous = lastDropWarning.get();
        if (now - previous >= DROP_WARNING_INTERVAL_MILLIS && lastDropWarning.compareAndSet(previous, now)) {
            logger.warn("ServAns database queue is full (" + MAX_QUEUED_TASKS + " tasks). Dropping background tasks ("
                + dropped + " dropped so far) until the database catches up.");
        }
    }

    private Runnable wrap(Runnable task) {
        return () -> {
            try {
                task.run();
            } catch (Throwable error) {
                logger.error("Background task failed", error);
            }
        };
    }

    @Override
    public void close() {
        timers.shutdownNow();
        workers.shutdown();
        try {
            if (!workers.awaitTermination(SHUTDOWN_GRACE_SECONDS, TimeUnit.SECONDS)) {
                logger.warn("Database queue did not drain within " + SHUTDOWN_GRACE_SECONDS + " seconds");
                workers.shutdownNow();
            }
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            workers.shutdownNow();
        }
    }
}
