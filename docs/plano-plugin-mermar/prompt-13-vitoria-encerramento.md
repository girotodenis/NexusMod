# Fase 13 — Vitória e encerramento

**Objetivo:** implementar declaração de vitória, encerramento imediato,
desempates e a pontuação secreta do ouro enterrado.

**Pré-requisitos:** fases 01–12. Referências:
[13-vitoria-encerramento](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/13-vitoria-encerramento.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seções 16 e 17).

## Escopo

1. `OuroEnterrado`:
   - enterrar no porto de origem; escolher a quantia; anunciar sem revelar o
     valor; gastar ouro a bordo ou enterrado no porto de origem;
   - cada 10 ouros enterrados = 1 ponto secreto, até 5; recálculo ao variar.
2. `DeclaracaoVitoria`:
   - meta padrão 10 (pública + secreta); declarar; revelar o necessário para
     verificar; demais completam seus turnos da rodada;
   - desempate: 1º glória pública, 2º quantidade de ouro enterrado, depois
     vencedores conjuntos.
3. `EncerramentoImediato`: sem carta de evento no início da rodada, ou morte
   sem substituto; vence quem tiver mais pontos totais; desempate público →
   enterrado → conjuntos; sem novas ações após o resultado.
4. Exibir a condição de encerramento e o desempate utilizado.

## Casos de uso

### UC-13.1 — Enterrar ouro
**Aceite:** somente no porto de origem; ato anunciado sem quantia; pontos
secretos recalculados (10→1, máx. 5).

### UC-13.2 — Declarar vitória
**Aceite:** declaração verificável; rodada completada pelos demais; desempate
público → enterrado → conjuntos.

### UC-13.3 — Encerramento imediato
**Aceite:** as duas hipóteses da seção 17.2; resultado e desempate explicados;
nenhuma ação após o fim.

## Verificação

1. Teste do ouro enterrado (frações de 10, máx. 5, recálculo).
2. Teste de desempate com o exemplo da fronteira (seção 17.1).
3. Testes das duas hipóteses de encerramento imediato e bloqueio de novas ações.

## Commit local

```text
feat(plugin-mermar): fase 13 — vitória, encerramento e desempates
```

## Armadilhas e notas

- Desempate por glória pública **antes** do ouro enterrado, mesmo com menos
  pontos totais (exemplo da seção 17.1).
- O enterro não move a pontuação para a trilha pública.
