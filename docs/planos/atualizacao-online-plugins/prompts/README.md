# Prompts de execução — atualização online de plugins

Use **um prompt por sessão**, na ordem numérica. Cada prompt é autocontido e
manda o agente ler a skill, o plano da fase e o `ESTADO.md` antes de codar.

| Ordem | Prompt | Fase |
| --- | --- | --- |
| 1 | [01-prompt.md](01-prompt.md) | Contratos de atualização e SemVer |
| 2 | [02-prompt.md](02-prompt.md) | Configuração e cliente HTTP do catálogo XML |
| 3 | [03-prompt.md](03-prompt.md) | Backup local, download e validação de JAR |
| 4 | [04-prompt.md](04-prompt.md) | Instalação transacional, rollback e lock |
| 5 | [05-prompt.md](05-prompt.md) | Serviço de atualização e agendamento |
| 6 | [06-prompt.md](06-prompt.md) | UI: catálogo, verificação, badge e atualização |
| 7 | [07-prompt.md](07-prompt.md) | UI de rollback |
| 8 | [08-prompt.md](08-prompt.md) | Recuperação, limpeza, notificação e docs |

Regra: só cole o prompt da fase seguinte quando a fase anterior estiver
marcada como `[x]` no
[`ESTADO.md`](../ESTADO.md). Se houver bloqueio, pare e corrija antes de
avançar.
