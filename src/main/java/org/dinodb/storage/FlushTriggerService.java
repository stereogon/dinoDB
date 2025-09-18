package org.dinodb.storage;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Service responsible for triggering memtable flushes based on various
 * conditions
 */
public class FlushTriggerService {
  private static final Logger logger = LoggerFactory.getLogger(FlushTriggerService.class);

  private final LSMConfig config;
  private final FlushCallback flushCallback;
  private final ScheduledExecutorService scheduler;
  private final AtomicLong lastFlushTime = new AtomicLong(System.currentTimeMillis());

  @FunctionalInterface
  public interface FlushCallback {
    void triggerFlush();
  }

  public FlushTriggerService(LSMConfig config, FlushCallback flushCallback) {
    this.config = config;
    this.flushCallback = flushCallback;
    this.scheduler = Executors.newScheduledThreadPool(1);

    if (config.isEnableTimeBasedFlush()) {
      startTimeBasedFlushScheduler();
    }
  }

  /**
   * Start the time-based flush scheduler
   */
  private void startTimeBasedFlushScheduler() {
    scheduler.scheduleWithFixedDelay(
        this::checkTimeBasedFlush,
        config.getMemtableMaxAgeMs(),
        config.getMemtableMaxAgeMs(),
        TimeUnit.MILLISECONDS);
    logger.info("Time-based flush scheduler started with interval: {}ms", config.getMemtableMaxAgeMs());
  }

  /**
   * Check if time-based flush is needed
   */
  private void checkTimeBasedFlush() {
    long currentTime = System.currentTimeMillis();
    long timeSinceLastFlush = currentTime - lastFlushTime.get();

    if (timeSinceLastFlush >= config.getMemtableMaxAgeMs()) {
      logger.info("Time-based flush triggered after {}ms", timeSinceLastFlush);
      triggerFlush();
    }
  }

  /**
   * Check if size-based flush is needed
   */
  public boolean shouldFlushBySize(int currentSize) {
    return currentSize >= config.getMemtableMaxSize();
  }

  /**
   * Trigger a flush
   */
  public void triggerFlush() {
    lastFlushTime.set(System.currentTimeMillis());
    flushCallback.triggerFlush();
  }

  /**
   * Force a flush (manual trigger)
   */
  public void forceFlush() {
    logger.info("Manual flush triggered");
    triggerFlush();
  }

  /**
   * Get flush statistics
   */
  public long getTimeSinceLastFlush() {
    return System.currentTimeMillis() - lastFlushTime.get();
  }

  /**
   * Shutdown the flush trigger service
   */
  public void shutdown() {
    scheduler.shutdown();
    try {
      if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
        scheduler.shutdownNow();
      }
    } catch (InterruptedException e) {
      scheduler.shutdownNow();
      Thread.currentThread().interrupt();
    }
    logger.info("Flush trigger service shutdown");
  }
}
