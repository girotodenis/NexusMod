package com.dsg.nexusmod.updates;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Coordena o monitoramento da pasta de plugins (leitura) com operações
 * transacionais de captura/carga (escrita).
 *
 * <p>Usa um {@link ReentrantReadWriteLock} em modo justo (fair) para evitar
 * starvation: várias leituras podem ocorrer em paralelo (por exemplo, o
 * {@code PluginLoader} inspecionando JARs em {@code plugins/}), enquanto uma
 * troca, instalação, remoção ou rollback exige exclusividade (lock de escrita).
 * O lock de escrita impede que o watcher capture um estado intermediário
 * durante a substituição atômica de um JAR.</p>
 *
 * <p>Os locks são adquiridos por meio de {@link Lease}, um {@link AutoCloseable}
 * que deve ser fechado (preferencialmente em try-with-resources) para liberar
 * o lock. {@link Lease#close()} é idempotente: chamadas repetidas não
 * desbloqueiam duas vezes.</p>
 *
 * @see PluginInstaller
 */
public class PluginOperationLock {

    /**
     * Cessão temporária de um lock de leitura ou escrita.
     *
     * <p>Deve ser fechada ao final da seção crítica; o fechamento libera o
     * lock subjacente.</p>
     */
    public interface Lease extends AutoCloseable {
        /**
         * Libera o lock adquirido. A implementação garante que apenas a
         * primeira chamada desbloqueia o lock; chamadas subsequentes são
         * ignoradas. Este método não lança exceções verificadas.
         */
        @Override
        void close();
    }

    /** Lock de leitura/escrita justo que sustenta as operações de plugins. */
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock(true);

    /**
     * Adquire o lock de leitura, permitindo monitoramento concorrente da pasta
     * de plugins.
     *
     * @return uma {@link Lease} que deve ser fechada para liberar o lock
     */
    public Lease acquireRead() {
        return acquire(lock.readLock());
    }

    /**
     * Adquire o lock de escrita, com exclusividade sobre leitores e outros
     * escritores, durante operações transacionais de troca de JAR.
     *
     * @return uma {@link Lease} que deve ser fechada para liberar o lock
     */
    public Lease acquireWrite() {
        return acquire(lock.writeLock());
    }

    /**
     * Informa se o lock de escrita está atualmente detido por alguma thread.
     *
     * @return {@code true} se houver uma operação transacional em andamento
     */
    public boolean isWriteLocked() {
        return lock.isWriteLocked();
    }

    /**
     * Retorna quantas threads detêm o lock de leitura neste momento.
     *
     * @return contagem de leitores ativos
     */
    public int getReadLockCount() {
        return lock.getReadLockCount();
    }

    /**
     * Adquire o lock especificado de forma bloqueante e devolve a cessão
     * correspondente.
     *
     * @param target lock de leitura ou escrita a ser adquirido
     * @return cessão que libera o lock ao ser fechada
     */
    private static Lease acquire(Lock target) {
        target.lock();
        return new LockLease(target);
    }

    /**
     * Implementação de {@link Lease} baseada em um {@link Lock}, protegida
     * contra liberação duplicada por {@link AtomicBoolean}.
     */
    private static final class LockLease implements Lease {
        /** Lock efetivamente adquirido. */
        private final Lock lock;
        /** Garante que o {@code unlock} ocorra no máximo uma vez. */
        private final AtomicBoolean released = new AtomicBoolean();

        /**
         * Cria a cessão para o lock já adquirido.
         *
         * @param lock lock previamente adquirido que será liberado no
         *             {@link #close()}
         */
        private LockLease(Lock lock) {
            this.lock = lock;
        }

        /**
         * Libera o lock somente na primeira chamada; chamadas subsequentes não
         * têm efeito.
         */
        @Override
        public void close() {
            if (released.compareAndSet(false, true)) {
                lock.unlock();
            }
        }
    }
}
