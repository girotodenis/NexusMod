# Prompt — Fase 01: Contratos de extensão de UI

Você está no workspace base `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`
(repositório `girotodenis/NexusMod`, branch `chat-ia`).

Execute **somente a Fase 01** do plano `docs/planos/paineis-plugins/`.

Antes de alterar qualquer arquivo:
1. Leia `docs/planos/paineis-plugins/README.md`,
   `docs/planos/paineis-plugins/ESTADO.md` e
   `docs/planos/paineis-plugins/01-contratos-ui-extensoes.md`.
2. Confirme no `ESTADO.md` que não há fase anterior pendente (a Fase 01 é a
   primeira do plano). Se não, pare e informe.
3. Marque a Fase 01 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** da Fase 01 em `pf4j-common` — contratos
aditivos `FooterAction`/`FooterMenuItem`, `SidePanelContributor`,
`SidePanelMode` (`DOCKED`/`OVERLAY`) e os métodos `default` correspondentes em
`ControllerRoot` (`refreshFooterActions`, `openSidePanel`, `closeSidePanel`,
`toggleSidePanel`, `collapseSidePanel`, `expandSidePanel`, `isSidePanelOpen`,
`isSidePanelCollapsed`). Não implemente rodapé/dock nem altere `ItemMenu`/
`ControllerPlugin`/`plugin-chat`.

Valide ao final:

```bash
cd /home/dsgiroto/Projetos/aiterminal/projetos/NexusMod
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: contratos aditivos compilando; defaults documentados (`DOCKED`,
largura 380, colapsável, não iniciar colapsado); implementações fake existentes
continuam compilando; suíte atual sem regressão.

Encerramento: atualize `docs/planos/paineis-plugins/ESTADO.md` marcando a Fase 01
como `[x]` (data, resumo, contratos, testes, próxima fase sugerida) e faça
commit local (sem push). Não inicie a Fase 02.
