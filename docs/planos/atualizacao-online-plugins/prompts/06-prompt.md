# Prompt — Fase 06: UI de catálogo, verificação e atualização

Você está no workspace `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`.
Execute **somente a Fase 06** do plano de atualização online de plugins.

Antes de alterar qualquer arquivo:
1. Leia `.github/skills/executar-plano-atualizacao-online/SKILL.md`.
2. Leia `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
3. Leia o plano `docs/planos/atualizacao-online-plugins/06-ui-catalogo-atualizacao.md`.
4. Confirme no `ESTADO.md` que a **Fase 05** está `[x]`. Se não, pare e
   informe.
5. Marque a Fase 06 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status`.

Escopo: implementar apenas a **Entrega** do plano 06 em `ui-core`:
`PluginUpdateUiModel` (puro/testável) e `GlobalSettingsController` com campo e
botões Salvar/Restaurar padrão para URL do catálogo, botão Verificar
atualizações, badge de nova versão, origem do plugin, botão Atualizar com
confirmação e diálogo de progresso, ciclo de vida correto do listener
(`onInit`/`onChage`/`onHide`/`onDispose`), tratamento de erros e
`SwingUtilities.invokeLater` em toda atualização Swing. Preserve funcionalidades
existentes do painel e construtores antigos (serviço nulo não quebra). Não
implemente UI de rollback (Fase 07) nem recuperação/notificação única (Fase
08). Atualize o `ui-core/pom.xml` apenas com dependência de teste JUnit se
necessário.

Valide ao final:

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Critérios: URL inválida mostra erro e não persiste; URL válida persiste e
dispara verificação; Verificar não congela UI; badge/botão refletem status;
Atualizar exibe confirmação/progresso, instala e atualiza a lista; falha mostra
erro mantendo versão anterior; listener não acumula/vaza ao sair da tela.
Execute e registre o roteiro manual curto do plano no `ESTADO.md` (pode usar
catálogo/JAR locais).

Encerramento: atualize `ESTADO.md` com Fase 06 `[x]`, testes/roteiro e próxima
fase sugerida (07) e histórico. Não inicie a Fase 07. Não faça commit/push sem
pedido explícito.
