package com.dsg.nexusmod.updates;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

/**
 * Testa {@link PluginOperationLock}, verificando a semântica de múltiplos leases
 * de leitura compartilhados, exclusão mútua com leases de escrita e a
 * idempotência na liberação dos leases.
 */
class PluginOperationLockTest {

    /**
     * Verifica que vários leitores podem adquirir leases simultaneamente, mas um
     * lease de escrita bloqueia novos leitores até ser liberado.
     *
     * O cenário adquire um lease de leitura e confirma que outro leitor entra em
     * paralelo. Em seguida adquire um lease de escrita e tenta obter um novo lease de
     * leitura em outra thread, que deve ficar bloqueada. A ação fecha o lease de
     * escrita e verifica que o leitor bloqueado é liberado. O resultado esperado é
     * que a leitura compartilhada funcione e a escrita seja exclusiva.
     */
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

    /**
     * Verifica que um lease de leitura ativo impede a aquisição de um lease de
     * escrita até ser liberado.
     *
     * O cenário mantém um lease de leitura e tenta adquirir escrita em outra thread,
     * constatando que não há progresso no prazo de espera. A ação fecha o lease de
     * leitura e valida que o escritor prossegue. O resultado esperado é que a escrita
     * só seja concedida após a liberação da leitura.
     */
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

    /**
     * Verifica que fechar um lease mais de uma vez é seguro e libera o bloqueio
     * subjacente.
     *
     * O cenário adquire um lease de escrita, confirma o estado bloqueado, fecha o
     * lease duas vezes e verifica que o bloqueio de escrita foi removido. Repete o
     * processo com um lease de leitura, validando que a contagem de leitores retorna
     * a zero após fechamentos repetidos.
     */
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
