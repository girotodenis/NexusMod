# 13 — Vitória e encerramento

**Objetivo:** identificar o fim da partida e apresentar o resultado correto. **Pré-requisitos:** etapas 01–12. **Fonte:** manual, páginas 3–4.

## Casos de uso

### UC-13.1 — Declarar vitória por glória
Como jogador com glória suficiente, quero declarar o objetivo e permitir que os demais completem a rodada.

**Aceite:** somar glória pública e um ponto por cada 10 ouros enterrados, limitado a cinco pontos secretos na partida padrão de 10. Permitir declaração quando elegível e revelar o necessário conforme manual; não encerrar antes de todos completarem seus turnos na rodada. Não presumir que atingir dez encerre imediatamente.

### UC-13.2 — Encerrar por limite
Como jogador, quero que a partida termine quando um limite previsto ocorrer.

**Aceite:** encerrar imediatamente se não houver carta de evento no início da rodada ou se um capitão morrer sem substituto. Não confundir estas situações com o fechamento ao final da rodada após declaração de vitória.

### UC-13.3 — Determinar vencedor
Como participante, quero compreender o resultado e os desempates.

**Aceite:** após declaração e conclusão da rodada, se vários jogadores atingirem a meta, comparar diretamente a glória da trilha pública e depois o ouro enterrado, mesmo que seus totais sejam diferentes. No encerramento imediato, comparar primeiro a pontuação total incluindo ouro enterrado; em empate, comparar glória pública e depois ouro enterrado. Persistindo empate, declarar vencedores conjuntos. Mostrar as informações que a conclusão exige e impedir novas jogadas após o encerramento.

## Verificação da etapa

- Testar 9 e 10 pontos, 9/10/50/60 ouros enterrados e limite de cinco pontos secretos.
- Testar que os demais turnos são concluídos após declaração; testar ambas as condições de encerramento imediato.
- Testar jogadores acima da meta com totais diferentes, mas ordem inversa de glória pública; testar desempates por ouro enterrado e empate persistente em ambos os tipos de encerramento.
