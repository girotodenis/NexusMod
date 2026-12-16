package com.dsg.nexusmod.updates;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Coordena o monitoramento da pasta de plugins (leitura) com operações
 * transacionais de captura/carga (escrita).
 */
public class PluginOperationLock {

    public interface Lease extends AutoCloseable {
        @Override
        void close();
    }

    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock(true);

    public Lease acquireRead() {
        return acquire(lock.readLock());
    }

    public Lease acquireWrite() {
        return acquire(lock.writeLock());
    }

    public boolean isWriteLocked() {
        return lock.isWriteLocked();
    }

    public int getReadLockCount() {
        return lock.getReadLockCount();
    }

    private static Lease acquire(Lock target) {
        target.lock();
        return new LockLease(target);
    }

    private static final class LockLease implements Lease {
        private final Lock lock;
        private final AtomicBoolean released = new AtomicBoolean();

        private LockLease(Lock lock) {
            this.lock = lock;
        }

        @Override
        public void close() {
            if (released.compareAndSet(false, true)) {
                lock.unlock();
            }
        }
    }
}
