package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

class PluginOperationLockTest {

    @Test
    void readLeasesAreSharedAndWriteLeaseIsExclusive() throws Exception {
        PluginOperationLock lock = new PluginOperationLock();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            try (PluginOperationLock.Lease read = lock.acquireRead()) {
                Future<Boolean> otherReader = executor.submit(() -> {
                    try (PluginOperationLock.Lease second = lock.acquireRead()) {
                        return true;
                    }
                });
                assertTrue(otherReader.get(2, TimeUnit.SECONDS));
            }

            PluginOperationLock.Lease write = lock.acquireWrite();
            CountDownLatch acquired = new CountDownLatch(1);
            Future<Boolean> blockedReader = executor.submit(() -> {
                try (PluginOperationLock.Lease read = lock.acquireRead()) {
                    acquired.countDown();
                    return true;
                }
            });
            assertFalse(acquired.await(200, TimeUnit.MILLISECONDS));
            write.close();
            assertTrue(acquired.await(2, TimeUnit.SECONDS));
            assertTrue(blockedReader.get(2, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void readLeaseBlocksWriteUntilReleased() throws Exception {
        PluginOperationLock lock = new PluginOperationLock();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            PluginOperationLock.Lease read = lock.acquireRead();
            CountDownLatch writeAcquired = new CountDownLatch(1);
            Future<Boolean> writer = executor.submit(() -> {
                try (PluginOperationLock.Lease write = lock.acquireWrite()) {
                    writeAcquired.countDown();
                    return true;
                }
            });
            assertFalse(writeAcquired.await(200, TimeUnit.MILLISECONDS));
            read.close();
            assertTrue(writeAcquired.await(2, TimeUnit.SECONDS));
            assertTrue(writer.get(2, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void leaseReleaseIsIdempotentAndFreesLock() {
        PluginOperationLock lock = new PluginOperationLock();

        PluginOperationLock.Lease write = lock.acquireWrite();
        assertTrue(lock.isWriteLocked());
        write.close();
        write.close();
        assertFalse(lock.isWriteLocked());

        PluginOperationLock.Lease read = lock.acquireRead();
        assertTrue(lock.getReadLockCount() > 0);
        read.close();
        read.close();
        assertTrue(lock.getReadLockCount() == 0);
    }
}
