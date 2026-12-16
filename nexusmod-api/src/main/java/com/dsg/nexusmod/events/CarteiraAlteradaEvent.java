package com.dsg.nexusmod.events;

/**
 * Evento de domínio publicado pelo plugin-renda quando uma carteira é salva.
 *
 * <p>Serve como exemplo de evento de domínio tipado trafegado pelo
 * {@link EventBus}: outros plugins ou a apresentação podem se inscrever para
 * reagir à alteração sem acoplamento direto com o plugin emissor. Sendo um
 * {@code record}, é imutável e seguro para compartilhamento entre threads.</p>
 *
 * @param carteiraId identificador da carteira alterada; pode ser {@code null}
 *                   conforme o emissor
 * @param nome       nome da carteira alterada
 * @see EventBus
 */
public record CarteiraAlteradaEvent(Long carteiraId, String nome) {
}
