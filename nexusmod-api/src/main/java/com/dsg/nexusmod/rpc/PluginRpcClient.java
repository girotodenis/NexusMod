package com.dsg.nexusmod.rpc;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.Subscription;
import com.dsg.nexusmod.json.JsonObject;

/**
 * Cliente utilitário de RPC sobre {@link EventBus} para plugins.
 *
 * <p>Publica {@link PluginRpcRequest} e correlaciona o {@link PluginRpcResponse}
 * correspondente por {@code capability}, {@code action} e
 * {@code correlationId}, além de oferecer assinatura de
 * {@link PluginNotification} por {@code topic} e de
 * {@link PluginCapabilityChanged} por {@code capability}. Não faz I/O nem
 * parsing e é thread-safe.</p>
 *
 * <p><strong>Threads:</strong> o {@link EventBus} do host entrega eventos de
 * forma síncrona na thread do publicador, e o timeout de cada chamada é
 * concluído pela thread do agendador de timeout. Portanto os callbacks de
 * {@link #onNotification(String, Consumer)} e
 * {@link #onCapabilityChanged(String, Consumer)} e os dependentes do
 * {@link CompletableFuture} devolvido por
 * {@link #call(String, String, JsonObject, Duration)} podem executar fora da
 * EDT. Quem tocar componentes Swing deve agendar o trabalho com
 * {@code SwingUtilities.invokeLater}.</p>
 *
 * <p>O cliente deve ser fechado com {@link #close()} (por exemplo em
 * {@code @OnDispose} ou no unload do plugin) para cancelar assinaturas ativas
 * e chamadas pendentes.</p>
 */
public final class PluginRpcClient implements AutoCloseable {

    private final EventBus events;
    private final Object lifecycle = new Object();
    private final Map<String, PendingCall> pendingCalls = new HashMap<>();
    private final Set<ManagedSubscription> subscriptions = new LinkedHashSet<>();
    private boolean closed;

    /**
     * Cria um cliente de RPC sobre o barramento informado.
     *
     * @param events barramento de eventos do host; não pode ser {@code null}
     * @throws IllegalArgumentException se {@code events} for {@code null}
     */
    public PluginRpcClient(EventBus events) {
        RpcArguments.requireNonNull(events, "events");
        this.events = events;
    }

    /**
     * Envia uma requisição de RPC e aguarda a resposta correlacionada.
     *
     * <p>Gera um {@code correlationId} único, assina temporariamente
     * {@link PluginRpcResponse} filtrando {@code capability}, {@code action} e
     * correlação, publica um {@link PluginRpcRequest} com
     * {@code timeoutMillis} e devolve um futuro que é concluído com a resposta.
     * A assinatura temporária é cancelada na conclusão, no timeout, no
     * cancelamento do futuro e no {@link #close()}.</p>
     *
     * <p>Se {@code timeout} expirar sem resposta, o futuro é concluído
     * excepcionalmente com {@link TimeoutException}. Se o futuro for cancelado
     * (ou o cliente fechado), o {@code get}/{@code join} lança
     * {@link java.util.concurrent.CancellationException}.</p>
     *
     * @param capability capability de destino (ex.: {@code "oauth.session"});
     *                   obrigatória e não vazia
     * @param action     ação a executar (ex.: {@code "accessToken"});
     *                   obrigatória e não vazia
     * @param payload    payload da requisição; {@code null} vira
     *                   {@link JsonObject#empty()}
     * @param timeout    tempo máximo de espera; positivo e com pelo menos 1 ms
     * @return futuro concluído com a resposta correlacionada
     * @throws IllegalArgumentException se algum argumento for inválido
     * @throws IllegalStateException    se o cliente já tiver sido fechado
     */
    public CompletableFuture<PluginRpcResponse> call(
            String capability, String action, JsonObject payload, Duration timeout) {
        RpcArguments.requireText(capability, "capability");
        RpcArguments.requireText(action, "action");
        RpcArguments.requireNonNull(timeout, "timeout");
        long timeoutMillis = timeout.toMillis();
        if (timeout.isZero() || timeout.isNegative() || timeoutMillis <= 0) {
            throw new IllegalArgumentException("timeout deve ser positivo e ter pelo menos 1 ms");
        }
        JsonObject effectivePayload = RpcArguments.payloadOrEmpty(payload);
        String correlationId = UUID.randomUUID().toString();
        PluginRpcRequest request = new PluginRpcRequest(
                capability, action, correlationId, effectivePayload, timeoutMillis);
        CompletableFuture<PluginRpcResponse> future = new CompletableFuture<>();
        PendingCall pending = new PendingCall(correlationId, future);

        synchronized (lifecycle) {
            ensureOpen();
            pendingCalls.put(correlationId, pending);
        }

        Subscription subscription;
        try {
            subscription = events.subscribe(PluginRpcResponse.class, response -> {
                if (matches(response, capability, action, correlationId) && pending.terminate(false)) {
                    future.complete(response);
                }
            });
        } catch (RuntimeException exception) {
            pending.terminate(false);
            throw exception;
        }
        pending.setSubscription(subscription);
        future.whenComplete((response, error) -> pending.terminate(false));

        if (pending.isTerminated()) {
            return future;
        }
        try {
            events.publish(request);
        } catch (RuntimeException exception) {
            if (pending.terminate(false)) {
                future.completeExceptionally(exception);
            }
            return future;
        }
        if (!future.isDone()) {
            scheduleTimeout(pending, timeoutMillis);
        }
        return future;
    }

    /**
     * Assina notificações de um tópico.
     *
     * <p>O listener recebe apenas {@link PluginNotification} cujo
     * {@code topic} seja igual ao informado. A entrega ocorre na thread do
     * publicador do evento (não necessariamente na EDT).</p>
     *
     * @param topic           tópico a observar; obrigatório e não vazio
     * @param payloadListener callback com o payload da notificação;
     *                        não pode ser {@code null}
     * @return assinatura cancelável
     * @throws IllegalArgumentException se algum argumento for inválido
     * @throws IllegalStateException    se o cliente já tiver sido fechado
     */
    public Subscription onNotification(String topic, Consumer<JsonObject> payloadListener) {
        RpcArguments.requireText(topic, "topic");
        RpcArguments.requireNonNull(payloadListener, "payloadListener");
        synchronized (lifecycle) {
            ensureOpen();
            Subscription raw = events.subscribe(PluginNotification.class, notification -> {
                if (topic.equals(notification.topic())) {
                    payloadListener.accept(notification.payload());
                }
            });
            ManagedSubscription managed = new ManagedSubscription(raw);
            subscriptions.add(managed);
            return managed;
        }
    }

    /**
     * Assina mudanças de disponibilidade de uma capability.
     *
     * <p>O listener recebe apenas {@link PluginCapabilityChanged} cuja
     * {@code capability} seja igual à informada. A entrega ocorre na thread do
     * publicador do evento (não necessariamente na EDT).</p>
     *
     * @param capability capability a observar; obrigatória e não vazia
     * @param listener   callback da mudança; não pode ser {@code null}
     * @return assinatura cancelável
     * @throws IllegalArgumentException se algum argumento for inválido
     * @throws IllegalStateException    se o cliente já tiver sido fechado
     */
    public Subscription onCapabilityChanged(
            String capability, Consumer<PluginCapabilityChanged> listener) {
        RpcArguments.requireText(capability, "capability");
        RpcArguments.requireNonNull(listener, "listener");
        synchronized (lifecycle) {
            ensureOpen();
            Subscription raw = events.subscribe(PluginCapabilityChanged.class, event -> {
                if (capability.equals(event.capability())) {
                    listener.accept(event);
                }
            });
            ManagedSubscription managed = new ManagedSubscription(raw);
            subscriptions.add(managed);
            return managed;
        }
    }

    /**
     * Cancela todas as assinaturas ativas e futuros pendentes.
     *
     * <p>Futuros pendentes são cancelados e seus {@code get}/{@code join}
     * lançam {@link java.util.concurrent.CancellationException}. A operação é
     * idempotente; após o fechamento, novas chamadas e assinaturas lançam
     * {@link IllegalStateException}.</p>
     */
    @Override
    public void close() {
        List<ManagedSubscription> activeSubscriptions;
        List<PendingCall> calls;
        synchronized (lifecycle) {
            if (closed) {
                return;
            }
            closed = true;
            activeSubscriptions = new ArrayList<>(subscriptions);
            subscriptions.clear();
            calls = new ArrayList<>(pendingCalls.values());
            pendingCalls.clear();
        }
        for (ManagedSubscription subscription : activeSubscriptions) {
            subscription.unsubscribe();
        }
        for (PendingCall call : calls) {
            call.terminate(true);
        }
    }

    private void scheduleTimeout(PendingCall pending, long timeoutMillis) {
        CompletableFuture.delayedExecutor(timeoutMillis, TimeUnit.MILLISECONDS).execute(() -> {
            if (pending.terminate(false)) {
                pending.future().completeExceptionally(
                        new TimeoutException("Timeout aguardando resposta de RPC"));
            }
        });
    }

    private static boolean matches(
            PluginRpcResponse response, String capability, String action, String correlationId) {
        return capability.equals(response.capability())
                && action.equals(response.action())
                && correlationId.equals(response.correlationId());
    }

    private void ensureOpen() {
        if (closed) {
            throw new IllegalStateException("PluginRpcClient já foi fechado");
        }
    }

    private final class PendingCall {

        private final String correlationId;
        private final CompletableFuture<PluginRpcResponse> future;
        private Subscription subscription;
        private boolean terminated;

        private PendingCall(String correlationId, CompletableFuture<PluginRpcResponse> future) {
            this.correlationId = correlationId;
            this.future = future;
        }

        private CompletableFuture<PluginRpcResponse> future() {
            return future;
        }

        private synchronized void setSubscription(Subscription subscription) {
            if (terminated) {
                subscription.unsubscribe();
            } else {
                this.subscription = subscription;
            }
        }

        private synchronized boolean isTerminated() {
            return terminated;
        }

        private boolean terminate(boolean cancelFuture) {
            Subscription toUnsubscribe;
            synchronized (this) {
                if (terminated) {
                    return false;
                }
                terminated = true;
                toUnsubscribe = subscription;
                subscription = null;
            }
            synchronized (lifecycle) {
                pendingCalls.remove(correlationId, this);
            }
            if (toUnsubscribe != null) {
                toUnsubscribe.unsubscribe();
            }
            if (cancelFuture && !future.isDone()) {
                future.cancel(false);
            }
            return true;
        }
    }

    private final class ManagedSubscription implements Subscription {

        private final Subscription delegate;
        private final AtomicBoolean closed = new AtomicBoolean();

        private ManagedSubscription(Subscription delegate) {
            this.delegate = delegate;
        }

        @Override
        public void unsubscribe() {
            if (closed.compareAndSet(false, true)) {
                synchronized (lifecycle) {
                    subscriptions.remove(this);
                }
                delegate.unsubscribe();
            }
        }
    }
}
