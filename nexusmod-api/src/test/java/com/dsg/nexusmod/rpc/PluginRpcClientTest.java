package com.dsg.nexusmod.rpc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;

import com.dsg.nexusmod.events.EventBus;
import com.dsg.nexusmod.events.Subscription;
import com.dsg.nexusmod.json.JsonObject;

/**
 * Testes de {@link PluginRpcClient} com um {@link EventBus} fake em memória.
 */
class PluginRpcClientTest {

    @Test
    void callRecebeRespostaDeSucessoECancelaAssinaturaTemporaria() {
        FakeEventBus bus = new FakeEventBus();
        bus.subscribe(PluginRpcRequest.class, request -> {
            assertNotNull(request.payload());
            assertTrue(request.payload().getBoolean("force").orElseThrow());
            bus.publish(PluginRpcResponse.success(request,
                    JsonObject.builder().put("accessToken", "token-1").build()));
        });

        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            JsonObject payload = JsonObject.builder().put("force", true).build();
            PluginRpcResponse response = client
                    .call("oauth.session", "accessToken", payload, Duration.ofSeconds(2))
                    .join();

            assertTrue(response.success());
            assertEquals("oauth.session", response.capability());
            assertEquals("accessToken", response.action());
            assertEquals("token-1", response.payload().getString("accessToken").orElseThrow());
            assertEquals(0, bus.subscriptionCount(PluginRpcResponse.class));

            PluginRpcRequest sent = requests(bus).get(0);
            assertEquals("oauth.session", sent.capability());
            assertEquals("accessToken", sent.action());
            assertEquals(2000, sent.timeoutMillis());
            assertEquals(payload, sent.payload());
            assertNotNull(sent.correlationId());
        }
    }

    @Test
    void callRecebeRespostaDeFalhaENormalizaPayloadNulo() {
        FakeEventBus bus = new FakeEventBus();
        bus.subscribe(PluginRpcRequest.class, request -> {
            assertEquals(JsonObject.empty(), request.payload());
            bus.publish(PluginRpcResponse.failure(request, "not_configured", "sem configuração"));
        });

        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            PluginRpcResponse response = client
                    .call("oauth.session", "state", null, Duration.ofMillis(500))
                    .join();

            assertFalse(response.success());
            assertEquals("not_configured", response.errorCode());
            assertEquals("sem configuração", response.errorMessage());
            assertEquals(JsonObject.empty(), response.payload());
            assertEquals(0, bus.subscriptionCount(PluginRpcResponse.class));
        }
    }

    @Test
    void callIsolaCorrelacaoECancelaAssinaturaDeCadaChamada() {
        FakeEventBus bus = new FakeEventBus();
        List<PluginRpcRequest> captured = new CopyOnWriteArrayList<>();
        bus.subscribe(PluginRpcRequest.class, captured::add);

        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            CompletableFuture<PluginRpcResponse> futuro1 = client.call(
                    "oauth.session", "state", JsonObject.builder().put("id", "1").build(),
                    Duration.ofSeconds(5));
            CompletableFuture<PluginRpcResponse> futuro2 = client.call(
                    "oauth.session", "state", JsonObject.builder().put("id", "2").build(),
                    Duration.ofSeconds(5));

            assertEquals(2, captured.size());
            PluginRpcRequest req1 = captured.get(0);
            PluginRpcRequest req2 = captured.get(1);
            assertNotEquals(req1.correlationId(), req2.correlationId());
            assertEquals(2, bus.subscriptionCount(PluginRpcResponse.class));

            bus.publish(new PluginRpcResponse("oauth.session", "state", "correlacao-desconhecida",
                    true, JsonObject.builder().put("valor", "errado").build(), null, null));
            assertFalse(futuro1.isDone());
            assertFalse(futuro2.isDone());

            bus.publish(PluginRpcResponse.success(req2,
                    JsonObject.builder().put("valor", "dois").build()));
            assertTrue(futuro2.isDone());
            assertFalse(futuro1.isDone());
            assertEquals("dois", futuro2.join().payload().getString("valor").orElseThrow());
            assertEquals(1, bus.subscriptionCount(PluginRpcResponse.class));

            bus.publish(new PluginRpcResponse("oauth.session", "outraAcao", req1.correlationId(),
                    true, JsonObject.empty(), null, null));
            assertFalse(futuro1.isDone());

            bus.publish(PluginRpcResponse.success(req1,
                    JsonObject.builder().put("valor", "um").build()));
            assertTrue(futuro1.isDone());
            assertEquals("um", futuro1.join().payload().getString("valor").orElseThrow());
            assertEquals(0, bus.subscriptionCount(PluginRpcResponse.class));
        }
    }

    @Test
    void callExpiraNoTimeoutELimpaAssinatura() {
        FakeEventBus bus = new FakeEventBus();
        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            CompletableFuture<PluginRpcResponse> futuro = client.call(
                    "oauth.session", "state", null, Duration.ofMillis(40));

            CompletionException exception = assertThrows(CompletionException.class, futuro::join);
            assertInstanceOf(TimeoutException.class, exception.getCause());
            assertTrue(futuro.isCompletedExceptionally());
            assertEquals(0, bus.subscriptionCount(PluginRpcResponse.class));
        }
    }

    @Test
    void cancelarFuturoLimpaAssinaturaENaoAceitaRespostaTardia() {
        FakeEventBus bus = new FakeEventBus();
        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            CompletableFuture<PluginRpcResponse> futuro = client.call(
                    "oauth.session", "state", null, Duration.ofSeconds(5));
            assertEquals(1, bus.subscriptionCount(PluginRpcResponse.class));

            assertTrue(futuro.cancel(true));
            assertTrue(futuro.isCancelled());
            assertThrows(CancellationException.class, futuro::join);
            assertEquals(0, bus.subscriptionCount(PluginRpcResponse.class));

            PluginRpcRequest sent = requests(bus).get(0);
            bus.publish(PluginRpcResponse.success(sent, JsonObject.builder().put("x", "y").build()));
            assertTrue(futuro.isCancelled());
        }
    }

    @Test
    void notificacoesFiltramTopicosECancelamIndividualmente() {
        FakeEventBus bus = new FakeEventBus();
        List<JsonObject> recebidosEstado = new ArrayList<>();
        List<JsonObject> recebidosOutro = new ArrayList<>();

        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            Subscription estado = client.onNotification("oauth.state.changed", recebidosEstado::add);
            client.onNotification("outro.topico", recebidosOutro::add);
            assertEquals(2, bus.subscriptionCount(PluginNotification.class));

            bus.publish(new PluginNotification("oauth.state.changed",
                    JsonObject.builder().put("state", "authenticated").build()));
            bus.publish(new PluginNotification("outro.topico", JsonObject.empty()));
            bus.publish(new PluginNotification("nao.assinado", JsonObject.empty()));

            assertEquals(1, recebidosEstado.size());
            assertEquals("authenticated", recebidosEstado.get(0).getString("state").orElseThrow());
            assertEquals(1, recebidosOutro.size());

            estado.unsubscribe();
            assertEquals(1, bus.subscriptionCount(PluginNotification.class));
            bus.publish(new PluginNotification("oauth.state.changed", JsonObject.empty()));
            assertEquals(1, recebidosEstado.size());
        }
        assertEquals(0, bus.subscriptionCount(PluginNotification.class));
    }

    @Test
    void capabilityChangedFiltraPorCapability() {
        FakeEventBus bus = new FakeEventBus();
        List<PluginCapabilityChanged> recebidos = new ArrayList<>();

        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            client.onCapabilityChanged("oauth.session", recebidos::add);
            client.onCapabilityChanged("outra.capability", change -> {
            });

            bus.publish(new PluginCapabilityChanged("outra.capability", "outro", true));
            bus.publish(new PluginCapabilityChanged("oauth.session", "keycloak", true));
            bus.publish(new PluginCapabilityChanged("oauth.session", "keycloak", false));

            assertEquals(2, recebidos.size());
            assertEquals("keycloak", recebidos.get(0).providerId());
            assertTrue(recebidos.get(0).available());
            assertFalse(recebidos.get(1).available());
        }
        assertEquals(0, bus.subscriptionCount(PluginCapabilityChanged.class));
    }

    @Test
    void closeCancelaAssinaturasEFuturosPendentesERejeitaNovasOperacoes() {
        FakeEventBus bus = new FakeEventBus();
        PluginRpcClient client = new PluginRpcClient(bus);
        client.onNotification("topico", payload -> {
        });
        client.onCapabilityChanged("oauth.session", change -> {
        });
        CompletableFuture<PluginRpcResponse> futuro = client.call(
                "oauth.session", "state", null, Duration.ofSeconds(5));

        client.close();
        client.close();

        assertEquals(0, bus.subscriptionCount(PluginNotification.class));
        assertEquals(0, bus.subscriptionCount(PluginCapabilityChanged.class));
        assertEquals(0, bus.subscriptionCount(PluginRpcResponse.class));
        assertTrue(futuro.isCancelled());
        assertThrows(CancellationException.class, futuro::join);

        assertThrows(IllegalStateException.class, () -> client.call(
                "oauth.session", "state", null, Duration.ofSeconds(1)));
        assertThrows(IllegalStateException.class, () -> client.onNotification("topico", payload -> {
        }));
        assertThrows(IllegalStateException.class, () -> client.onCapabilityChanged("oauth.session", change -> {
        }));
    }

    @Test
    void validaArgumentosDeEntrada() {
        assertThrows(IllegalArgumentException.class, () -> new PluginRpcClient(null));

        FakeEventBus bus = new FakeEventBus();
        try (PluginRpcClient client = new PluginRpcClient(bus)) {
            assertThrows(IllegalArgumentException.class, () -> client.call(
                    " ", "state", null, Duration.ofSeconds(1)));
            assertThrows(IllegalArgumentException.class, () -> client.call(
                    "oauth.session", "", null, Duration.ofSeconds(1)));
            assertThrows(IllegalArgumentException.class, () -> client.call(
                    "oauth.session", "state", null, null));
            assertThrows(IllegalArgumentException.class, () -> client.call(
                    "oauth.session", "state", null, Duration.ZERO));
            assertThrows(IllegalArgumentException.class, () -> client.call(
                    "oauth.session", "state", null, Duration.ofMillis(-1)));
            assertThrows(IllegalArgumentException.class, () -> client.call(
                    "oauth.session", "state", null, Duration.ofNanos(500_000)));
            assertThrows(IllegalArgumentException.class, () -> client.onNotification(" ", payload -> {
            }));
            assertThrows(IllegalArgumentException.class, () -> client.onNotification("topico", null));
            assertThrows(IllegalArgumentException.class, () -> client.onCapabilityChanged(" ", change -> {
            }));
            assertThrows(IllegalArgumentException.class, () -> client.onCapabilityChanged(
                    "oauth.session", null));
        }
    }

    private static List<PluginRpcRequest> requests(FakeEventBus bus) {
        return bus.published().stream()
                .filter(PluginRpcRequest.class::isInstance)
                .map(PluginRpcRequest.class::cast)
                .toList();
    }

    /**
     * {@link EventBus} fake em memória, síncrono na thread do publicador, que
     * registra assinaturas ativas e eventos publicados.
     */
    private static final class FakeEventBus implements EventBus {

        private final List<TestSubscription> subscriptions = new CopyOnWriteArrayList<>();
        private final List<Object> published = new CopyOnWriteArrayList<>();

        @Override
        public <T> Subscription subscribe(Class<T> eventType, Consumer<T> listener) {
            if (eventType == null || listener == null) {
                throw new IllegalArgumentException("eventType e listener não podem ser nulos");
            }
            TestSubscription subscription = new TestSubscription(eventType, listener);
            subscriptions.add(subscription);
            return subscription;
        }

        @Override
        public <T> void publish(T event) {
            if (event == null) {
                return;
            }
            published.add(event);
            for (TestSubscription subscription : subscriptions) {
                subscription.deliver(event);
            }
        }

        long subscriptionCount(Class<?> eventType) {
            return subscriptions.stream()
                    .filter(subscription -> subscription.eventType == eventType)
                    .count();
        }

        List<Object> published() {
            return published;
        }

        private final class TestSubscription implements Subscription {

            private final Class<?> eventType;
            private final Consumer<Object> listener;
            private volatile boolean active = true;

            @SuppressWarnings("unchecked")
            private TestSubscription(Class<?> eventType, Consumer<?> listener) {
                this.eventType = eventType;
                this.listener = (Consumer<Object>) listener;
            }

            private void deliver(Object event) {
                if (active && eventType.isInstance(event)) {
                    listener.accept(eventType.cast(event));
                }
            }

            @Override
            public void unsubscribe() {
                if (active) {
                    active = false;
                    subscriptions.remove(this);
                }
            }
        }
    }
}
