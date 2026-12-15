# Prompt — Fase 07: UI de rollback

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 07** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/07-ui-rollback.md`.
4. Confirme no `ESTADO.md` que a **Fase 06** está `[x]`. Se não, pare e
   informe.
5. Marque a Fase 07 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** do plano 07 em `ui-core`: estender
`PluginUpdateUiModel` com decisões de rollback (sem backup, candidato único,
múltiplos candidatos ordenados, estados de operação, pós-rollback com update
disponível) e adicionar na `PluginRow` botão "Voltar para X" ou seletor de
versões + botão, com confirmação, progresso indeterminado, chamada
`service.rollback(id, versão)` em background, atualização via
`SwingUtilities.invokeLater`, tratamento de erro e refresh coerente. Rollback de
plugin desativado deve permanecer desativado; após rollback a atualização deve
voltar a aparecer quando aplicável. Não altere core/backend nem implemente
rollback remoto ou Fase 08.

Valide ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: sem backup não exibe controles; único/múltiplos candidatos corretos;
rollback restaura versão, recarrega menus via hooks e preserva estado
ativo/desativado; pós-rollback exibe atualização disponível e rollback
reversível; falha mostra erro mantendo versão atual. Execute e registre o
roteiro manual de rollback no `ESTADO.md`.

Encerramento: atualize `ESTADO.md` com Fase 07 `[x]`, testes/roteiro e próxima
fase sugerida (08) e histórico. Não inicie a Fase 08. Não faça commit/push sem
pedido explícito.
