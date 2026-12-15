# Plano de execução — plugin de IA que gera e instala plugins via chat

## Objetivo final
Ter um plugin instalável (`plugin-ia`) que, a partir de uma conversa no chat,
usa ferramentas para criar o código de outro plugin, compilar, inspecionar,
instalar, testar e devolver diagnósticos ao usuário.

## Pré-requisito já entregue
Base de instalação observável: `PluginInstallService` (`inspect`, `install`,
`uninstall`), resultados tipados, rollback, `HostEnvironment` e exposição via
`CoreResourses`. Coberto por `Pf4jOSGiAdapterInstallTest`.

## Regras gerais para todas as fases
1. Cada fase deve terminar com `mvn -DskipTests package` e a suíte de testes
   passando; nenhuma fase pode quebrar plugins existentes nem o bootstrap.
2. Mudanças em módulos base devem ser aditivas e compatíveis com os
   construtores/assinaturas atuais.
3. Capacidades novas de IA/UI ficam em ponto de extensão ou em módulo de plugin
   opcional; a aplicação continua iniciando sem o plugin instalado.
4. Toda operação com risco (arquivo, build, instalação, desinstalação) retorna
   resultado tipado, tem timeout e não bloqueia a EDT.
5. Cada fase inclui testes automatizados do comportamento novo e, quando houver
   UI, um roteiro manual curto.

## Ordem das fases

| Ordem | Fase | Entrega coesa | Depende de |
|---|---|---|---|
| 1 | [01-workspace-scaffold-build](01-workspace-scaffold-build.md) | Workspace, template e build de plugin na base | Pré-requisito |
| 2 | [02-contratos-chat-ferramentas](02-contratos-chat-ferramentas.md) | Contratos de conversa, provider e ferramentas | — |
| 3 | [03-painel-chat-ui](03-painel-chat-ui.md) | Painel de chat reutilizável no `ui-core` | Fase 2 |
| 4 | [04-harness-testes-plugin](04-harness-testes-plugin.md) | Smoke test e auto-teste de plugins | Pré-requisito |
| 5 | [05-plugin-ia-chat-basico](05-plugin-ia-chat-basico.md) | Módulo `plugin-ia` com chat e provider | Fases 2 e 3 |
| 6 | [06-ferramentas-geracao-instalacao](06-ferramentas-geracao-instalacao.md) | Loop completo: gerar, compilar, instalar e testar | Fases 1, 4 e 5 |
| 7 | [07-seguranca-auditoria](07-seguranca-auditoria.md) | Segredos, permissões, aprovação e auditoria | Fases 5 e 6 |

## Fluxo final
`Chat (UI) → plugin-ia → ChatProvider/LLM → ChatToolRegistry → tools →`
`PluginWorkspaceService → PluginInstallService → PluginTestService →`
`resultado estruturado → LLM → usuário` e atualização de menus/estado ao final.

## Critério de conclusão do projeto
Um usuário consegue pedir no chat a criação de um plugin simples, aprovar as
operações, vê-lo compilado, instalado e testado, e receber um relatório claro
(inclusive de falhas), sem reiniciar a aplicação nem comprometer os plugins
existentes.
