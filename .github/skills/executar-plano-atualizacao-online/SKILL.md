---
name: executar-plano-atualizacao-online
description: 'Executa uma fase numerada do plano de atualização online de plugins do NexusMod. Use ao implementar, continuar ou validar qualquer fase em docs/planos/atualizacao-online-plugins, mantendo os contratos entre fases e registrando o handoff no ESTADO.md.'
---

# Execução do plano de atualização online de plugins

Fonte canônica do desenho: `docs/atualizacao-online-plugins.md`.
Planos por fase: `docs/planos/atualizacao-online-plugins/`.
Controle entre sessões: `docs/planos/atualizacao-online-plugins/ESTADO.md`.

## Ritual obrigatório antes de alterar código

1. Ler `docs/planos/atualizacao-online-plugins/README.md` e `ESTADO.md`.
2. Identificar a fase solicitada e ler o arquivo `NN-*.md` correspondente.
3. Confirmar no `ESTADO.md` que as fases das quais ela depende estão `[x]`.
   Se não estiverem, parar e informar o bloqueio — não implementar fases
   futuras junto para "adiantar".
4. Conferir `git status` e preservar alterações de outras sessões/fases.
5. Marcar a fase como `[~]` no `ESTADO.md` ao iniciar.

## Regras de implementação

- Implementar somente a **Entrega** da fase; respeitar **Fora de escopo**.
- Mudanças na base (`pf4j-common`, `osgi`, `ui-core`) devem ser aditivas;
  preservar construtores e assinaturas existentes sempre que possível.
- Não quebrar hot deploy, carregamento de plugins, menus ou boot do app.
- Rede sempre com timeout, limite de tamanho e HTTPS; testes offline com
  `com.sun.net.httpserver.HttpServer` e diretórios temporários.
- Nunca bloquear a EDT; notificações de UI via `SwingUtilities.invokeLater`.
- Falhas de operação devem ser tipadas e nunca deixar plugin ausente ou
  parcialmente instalado.
- Usar JUnit 5 já configurado no POM raiz; adicionar dependência de teste no
  módulo apenas se ainda não existir.

## Validação mínima ao final da fase

```bash
mvn -B -pl pf4j-common,osgi,ui-core -am test
mvn -B -DskipTests package
```

Rodar também os testes específicos criados na fase e conferir que testes
anteriores continuam passando. Em fases com UI, registrar e executar o roteiro
manual descrito no plano.

## Encerramento e handoff

1. Atualizar `ESTADO.md`:
   - status `[x]` e data da fase;
   - resumo do que foi entregue e nomes de classes/contratos criados;
   - comandos/testes executados e resultado;
   - próxima fase sugerida e pendências/bloqueios;
   - adicionar linha no histórico de sessões.
2. Não avançar para a próxima fase no mesmo turno.
