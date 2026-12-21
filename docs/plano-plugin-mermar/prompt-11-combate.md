# Fase 11 — Combate naval e de tripulação

**Objetivo:** resolver batalhas sem intervenção manual nas regras, com janelas
de reação e reconexão segura.

**Pré-requisitos:** fases 01–10. Referências:
[11-combate](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/11-combate.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seção 13).

## Escopo

1. `Combate` (servidor autoritativo):
   - **Rodada naval:** agressor declara primeiro; 1ª rodada só atirar; depois
     atirar/abordar/fugir; teste de navegação; +1 dado se manobrabilidade ≥ +2
     (referência provisória — seção 19); comparar sucessos e desempate por soma
     dos numéricos; sem sucessos = ninguém vence;
   - **Atirar:** vencedor = 1 impacto por canhão; perdedor/empate = 1 por
     sucesso, limitado a canhões; impactos simultâneos na mesma rodada;
   - **Abordar/fugir:** condições da seção 13.1; dupla fuga encerra sem disputa
     (efeitos como Puas observados).
2. `LocalizacaoDano`: rolar dado de localização (1 carga, 2 mastros,
   3 tripulação, 4 canhões; sucesso = alvo escolhe entre os 5, incluindo
   casco); numéricos antes dos sucessos; local em zero = destruído; impactos
   excedentes vão ao casco (exceções das armas); efeitos da tabela 13.2.
3. `ArmasEspeciais`: ganchos (repetir dados ao abordar), tiros de corrente
   (sucessos→mastros), estilhaços (sucessos→tripulação), com exceções de
   transferência ao casco; conversão falha→sucesso no ataque mercante.
4. `Abordagem`/`Tripulacao`: impactos devidos antes; liderança simultânea;
   dano limitado à tripulação antes da rodada; perda simultânea e desempates;
   missões/rumores que iniciam combate de tripulação.
5. Reconexão durante escolha: suspender sem rerrolar nem aplicar 2×.

## Casos de uso

### UC-11.1 — Resolver rodada naval
**Aceite:** declaração, restrições por rodada, teste/desempate e impactos
conforme 13.1; dano simultâneo preservado.

### UC-11.2 — Aplicar impactos e armas
**Aceite:** ordem numérica→sucesso; escolha do alvo quando aplicável;
redirecionamento ao casco e exceções; efeitos por local; armas nas janelas
corretas.

### UC-11.3 — Abordar, fugir e tripulação
**Aceite:** processamento antes da abordagem; fuga condicionada; dupla fuga;
liderança simultânea; desempates.

### UC-11.4 — Interromper e retomar
**Aceite:** janelas de reação de ambos os lados; NPC controlado por outro
jogador; desconexão suspende sem duplicar.

## Verificação

1. Cenários controlados: 1º disparo, empate, vantagem de manobrabilidade,
   tiro do perdedor, dano simultâneo.
2. Mastro destruído, redirecionamento, munição especial, abordagem após tiros,
   dupla fuga.
3. Tripulação a zero simultânea, desempate, reação e reconexão.

## Commit local

```text
feat(plugin-mermar): fase 11 — combate naval, dano, armas e tripulação
```

## Armadilhas e notas

- Manobrabilidade +2 é provisória até confirmação (seção 19).
- Impactos da mesma rodada são simultâneos: perder canhões/afundar não cancela
  o disparo devido.
