package com.dsg.nexusmod.events;

/**
 * Evento de domínio publicado pelo plugin-renda quando uma carteira é salva.
 */
public record CarteiraAlteradaEvent(Long carteiraId, String nome) {
}
