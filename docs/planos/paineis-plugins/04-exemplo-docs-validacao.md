# Fase 04 — Exemplo, documentação para autores de plugins e validação final

## Objetivo
Fechar o plano com um exemplo/fixture funcional, documentação clara para
desenvolvedores de plugin (tela central × painel lateral, `DOCKED` × `OVERLAY`,
colapso e ícones de rodapé) e regressão completa da base.

## Depende de
- Fases 01–03.

## Entrega
- **Fixture/exemplo nos testes** (ou pequeno plugin de exemplo em `ui-core`/
  `osgi` de teste) demonstrando:
  - `FooterAction` com ação direta alternando um `SidePanelContributor`
    `DOCKED` colapsável;
  - `FooterAction` com `menuItems()` (ex.: abrir/fechar, recolher, configurações)
    e realce `active()`;
  - `SidePanelContributor` em modo `OVERLAY` com `collapsible` ativo;
  - plugin com `ItemMenu`/`ControllerContent` abrindo em tela central para
    comparar os dois caminhos.
- **Documentação para autores de plugin** (em `docs/` da base, ex.:
  `docs/extensoes-ui-plugins.md` ou seção no README do plano):
  - quando usar tela central (`ItemMenu`/`ControllerPlugin`) × painel lateral
    (`SidePanelContributor`);
  - como escolher `DOCKED` (encolhe o conteúdo) ou `OVERLAY` (abre por cima sem
    redimensionar);
  - como configurar `preferredWidth`/`minWidth`/`maxWidth`, `collapsible`,
    `startCollapsed`, `order`, título/ícone;
  - como declarar `FooterAction` (ação direta ou menu) e usar
    `refreshFooterActions()` para refletir estado;
  - ciclo de vida (`OnInit`/`OnChange`/`OnHide`/`OnDispose`), limpeza automática
    ao remover/atualizar plugin e regras de threading (UI na EDT);
  - exemplos mínimos de código (`@Extension`).
- **Validação final**:
  - base: `mvn -B -pl pf4j-common,osgi,ui-core -am test`,
    `mvn -B -DskipTests package`, `mvn -B -DskipTests install`;
  - `plugin-chat` (não modificado neste plano): `mvn -B test`,
    `mvn -B -DskipTests package` apenas para confirmar que nada quebrou;
  - roteiro manual (abaixo).

## Roteiro manual sugerido
1. Iniciar o app com os plugins atuais: menus, telas, rodapé e configurações
   funcionam como antes.
2. Instalar/usar o plugin de exemplo: ícone aparece no rodapé à esquerda de ⚙;
   clique alterna o painel `DOCKED`; verificar que o conteúdo central encolhe e
   volta ao fechar; arrastar divisória; recolher para a faixa e expandir.
3. Abrir o painel `OVERLAY`: confirmar que o conteúdo central não muda de
   tamanho e que o painel fica por cima; fechar e confirmar ausência de resíduo.
4. Abrir pelo menu do ícone (itens habilitados/desabilitados/separador) e testar
   remoção/atualização do plugin: ícone, painel e faixa devem sumir.
5. Navegar entre telas centrais com o painel lateral aberto; abrir configurações
   e notificações; confirmar que tudo coexiste.
6. Reiniciar o app e conferir restauração de largura/colapsado/painel ativo.

## Critérios de aceite
- Exemplo funciona nos quatro cenários (docked, overlay, colapsado, footer com
  menu) e é coberto por testes.
- Documentação permite a um desenvolvedor escolher entre tela central e painel
  lateral (e entre docked/overlay) sem ler o código da base.
- Suítes completas verdes; nenhuma regressão manual no roteiro.
- Nenhuma alteração no `plugin-chat`/assistente.

## Testes obrigatórios
- Testes do fixture/exemplo (UI headless) cobrindo rodapé, menu, modos, colapso,
  persistência e remoção.
- Execução completa dos comandos de validação da base e do `plugin-chat`.

## Guardrails
- Não alterar plugins existentes nem o `plugin-chat`.
- Atualizar `ESTADO.md` com fases `[x]`, arquivos/contratos, resultados e
  limitações; encerrar o plano.
