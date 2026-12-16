# Prompts de execução — Painéis laterais e ícones de rodapé

Use **um prompt por sessão**, na ordem numérica. Cada prompt é autocontido e
manda o agente ler o plano, o `ESTADO.md` e o arquivo da fase antes de codar.

| Ordem | Prompt | Fase |
| --- | --- | --- |
| 1 | [01-prompt.md](01-prompt.md) | Contratos de extensão de UI (rodapé e painel lateral) |
| 2 | [02-prompt.md](02-prompt.md) | Rodapé com ícones e menus de plugins |
| 3 | [03-prompt.md](03-prompt.md) | Painel lateral: dock, overlay e colapso |
| 4 | [04-prompt.md](04-prompt.md) | Exemplo, documentação e validação |

Regra: só cole o prompt da fase seguinte quando a fase anterior estiver marcada
como `[x]` no [`ESTADO.md`](../ESTADO.md). Se houver bloqueio, pare e corrija
antes de avançar.
