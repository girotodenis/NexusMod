# Fase 14 — Validação final e entrega

**Objetivo:** comprovar que o jogo base completo funciona do início ao fim em
rede local, dentro da janela principal do NexusMod, e entregar documentação
honesta de uso e limitações.

**Pré-requisitos:** fases 01–13 concluídas e pendências de conteúdo/direitos
registradas. Referências:
[14-validacao-final](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/14-validacao-final.md),
[Definição de pronto](README.md#definição-de-pronto-produto).

## Escopo

1. **Partida completa em rede:** sala → preparação → rodadas → resultado, em
   dispositivos distintos, com evidências das escolhas, do processamento e do
   vencedor.
2. **Caminhos alternativos:** cenários controlados de comércio, rastreio,
   mercante, missões, rumores, eventos, NPC, combate, saque, morte,
   aposentadoria, encerramentos e desempates; interações entre cartas,
   habilidades, modificações e regras locais; rastrear catálogo → cobertura.
3. **Consistência na rede:** desconectar/reconectar durante preparação, turno,
   reação e combate; retomada exata, aplicação única e visões autorizadas;
   registrar o comportamento aprovado para perda do anfitrião e abandono (ou
   documentar a limitação real).
4. **Entrega:** `plugin-mermar/README.md` com instalação, início, conexão,
   testes, requisitos (JDK 25, sem engine externa), conteúdo
   autorizado, limitações e pendências; instruções de hot deploy no NexusMod.

## Casos de uso

### UC-14.1 — Jogar partida completa
**Aceite:** partida real da sala ao resultado, sem árbitro manual; evidências
registradas.

### UC-14.2 — Cobrir caminhos alternativos
**Aceite:** cenários da seção 2 executados; cobertura rastreada por catálogo;
nenhuma regra obrigatória usa conteúdo fictício.

### UC-14.3 — Verificar consistência na rede
**Aceite:** reconexão nas fases críticas sem duplicação nem vazamento; perda do
anfitrião/abandono conforme decisão aprovada ou limitação documentada.

### UC-14.4 — Entregar e operar
**Aceite:** documentação compatível com a tecnologia aprovada; sem distribuir
recursos protegidos.

## Verificação

1. Partida completa observada do início ao resultado.
2. Regressão das fases 01–13 verde (`mvn -pl plugin-mermar test`).
3. Instruções de instalação experimentadas em ambiente limpo.

## Commit local

```text
feat(plugin-mermar): fase 14 — validação final, rede e entrega
```

## Armadilhas e notas

- Não declarar produto completo com pendências de regra, licença, conexão ou
  recuperação ocultas.
- Documentar limitações reais (mapa/cartas placeholder, intervalo de jogadores
  a confirmar).
