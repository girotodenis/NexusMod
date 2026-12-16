# Prompt — Fase 04: Exemplo, documentação e validação final

Você está no workspace base `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod`
(repositório `girotodenis/NexusMod`, branch `chat-ia`) e no repositório do plugin
`/home/dsgiroto/Projetos/aiterminal/projetos/plugin-chat` (branch `main`).

Execute **somente a Fase 04** do plano `docs/planos/paineis-plugins/`.

Antes de alterar qualquer arquivo:
1. Leia `docs/planos/paineis-plugins/README.md`,
   `docs/planos/paineis-plugins/ESTADO.md` e
   `docs/planos/paineis-plugins/04-exemplo-docs-validacao.md`.
2. Confirme no `ESTADO.md` que as **Fases 01–03** estão `[x]`. Se não, pare e
   informe.
3. Marque a Fase 04 como `[~]` no `ESTADO.md` e preserve alterações alheias no
   `git status` dos dois repositórios.

Escopo: implementar apenas a **Entrega** da Fase 04 — fixture/exemplo de plugin
nos testes demonstrando `FooterAction` (ação direta e menu) com realce,
`SidePanelContributor` `DOCKED` colapsável e `OVERLAY`, e tela central via
`ItemMenu` para comparação; documentação para autores de plugin (escolha entre
tela central × painel lateral, `DOCKED` × `OVERLAY`, colapso, largura, rodapé,
lifecycle, `@Extension` de exemplo); rodar a regressão completa da base e do
`plugin-chat` (sem alterá-lo).

Valide ao final:

```bash
cd /home/dsgiroto/Projetos/aiterminal/projetos/NexusMod
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
mvn -B -DskipTests install

cd /home/dsgiroto/Projetos/aiterminal/projetos/plugin-chat
mvn -B test
mvn -B -DskipTests package
```

Critérios: exemplo cobre os cenários e testes passam; documentação permite
escolher entre tela central e lateral (docked/overlay) sem ler a base; suítes
completas verdes nos dois repositórios; `plugin-chat` inalterado.

Encerramento: atualize `docs/planos/paineis-plugins/ESTADO.md` marcando a Fase 04
como `[x]` (data, resumo, contratos/arquivos, hashes locais, comandos/testes,
limitações) e faça commits locais (sem push).
