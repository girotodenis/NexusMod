# 12 — Saque, morte e aposentadoria

**Objetivo:** concluir batalhas e permitir que o jogador continue com outro capitão. **Pré-requisitos:** etapas 01–11. **Fonte:** manual, página 15.

## Casos de uso

### UC-12.1 — Resolver espólio
Como vencedor, quero receber os benefícios permitidos pelo tipo de alvo e resultado.

**Aceite:** distinguir afundamento de vitória em combate de tripulação; aplicar saque de jogador, embarcação naval ou pirata NPC conforme manual, com limites de carga, cartas, armas e especialistas. Permitir reivindicar embarcação quando elegível, sem transferir modificações proibidas; distribuir modificações removidas conforme regra. Aplicar prêmio e glória quando cabíveis.

### UC-12.2 — Substituir capitão morto
Como jogador cujo capitão morreu, quero continuar a partida com outro capitão no momento apropriado.

**Aceite:** tratar espólio antes de descartar o que resta; remover capitão, navio, pertences e recompensas segundo o manual, preservando glória pública e ouro enterrado. Preparar novo capitão e navio no turno apropriado; aplicar regra específica de ouro inicial, opção relacionada a NPC pirata no porto e compra de carta inicial. O ouro enterrado passa ao porto de origem do novo capitão.

### UC-12.3 — Aposentar capitão
Como jogador em um porto, quero aposentar meu capitão antes de qualquer ação do turno.

**Aceite:** permitir somente no momento previsto; encerrar esse turno e iniciar sucessão no turno seguinte segundo as regras aplicáveis. Bloquear aposentadoria no mar ou após uma ação.

### UC-12.4 — Esgotar capitães
Como jogador, quero que a partida termine quando um capitão morrer e não houver substituto.

**Aceite:** encaminhar imediatamente ao encerramento e desempate da etapa 13, sem criar um capitão inexistente.

## Verificação da etapa

- Comparar saque por afundamento e por abordagem; verificar prêmios e transferência de navio e especialistas.
- Testar morte com zero, menos de 10 e pelo menos 10 ouros enterrados conforme manual.
- Testar aposentadoria válida e inválida, bem como ausência de capitão substituto.
