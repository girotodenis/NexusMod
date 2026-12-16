# Extensões de UI para plugins (tela central, painel lateral e rodapé)

Este guia mostra como um plugin do NexusMod escolhe e declara sua UI usando os
contratos de `com.dsg.nexusmod.ui` e `com.dsg.nexusmod.controller` (módulo
`pf4j-common`). O exemplo funcional fica no plugin `plugin-teste` (versão
`1.1.4`, itens de menu **Teste → Exemplo de Painéis** e ações no rodapé).

## 1. Tela central × painel lateral

| Necessidade | Ponto de extensão | Comportamento |
| --- | --- | --- |
| Tela principal, com formulário/tabela grande, navegação própria e cabeçalho da aplicação | `ItemMenu` + `ControllerContent` (ou `ControllerPlugin`) | Ocupa a área central inteira via `ControllerRoot.showContent(...)`; o menu lateral, o cabeçalho e o rodapé continuam visíveis. |
| Ferramenta auxiliar que acompanha a tela atual (inspector, fila, atalhos, chat, detalhes) | `SidePanelContributor` | Abre à direita da área central; pode ficar ao lado (`DOCKED`) ou flutuar por cima (`OVERLAY`). Não substitui a tela central. |

Use **tela central** quando a tela for o foco da tarefa e puder substituir o
conteúdo atual. Use **painel lateral** quando o usuário precisar continuar vendo
e usando a tela central enquanto consulta ou opera o painel. Os dois caminhos
convivem: um painel lateral aberto não impede a navegação entre telas centrais.

Um plugin pode declarar os dois caminhos (é o que o `plugin-teste` faz: tela
central em **Teste → Tela de Teste** / **Exemplo de Painéis** e painéis laterais
**Exemplo Docked** / **Exemplo Overlay**).

## 2. Como escolher `DOCKED` × `OVERLAY`

`SidePanelMode` define o modo do painel:

- **`DOCKED` (padrão):** o painel entra em um `JSplitPane` ao lado do conteúdo
  central. Abrir **encolhe** o conteúdo central; a divisória é arrastável e,
  ao fechar, o conteúdo volta à largura anterior. Vários painéis `DOCKED`
  convivem como abas, ordenadas por `order()`.
- **`OVERLAY`:** o painel é ancorado à direita e desenhado **por cima** do
  conteúdo central, sem redimensioná-lo (estilo drawer). Apenas um painel fica
  ativo por vez; abrir outro painel substitui o anterior.

Escolha `DOCKED` quando o conteúdo central precisa continuar legível junto do
painel e o usuário pode ajustar a largura. Escolha `OVERLAY` para consultas
rápidas, detalhes ou ferramentas que não devem alterar o tamanho da tela
central.

## 3. Configurando um `SidePanelContributor`

Declare uma classe anotada com `@Extension` implementando
`SidePanelContributor`:

```java
@Extension
public class MeuPainelDocked implements SidePanelContributor {
    @Override public String id() { return "meu-plugin.painel"; } // único e prefixado
    @Override public String title() { return "Meu painel"; }
    @Override public Icon icon() { return MiniIcone.de(16); }    // opcional (null permitido)

    @Override public SidePanelMode mode() { return SidePanelMode.DOCKED; }
    @Override public int preferredWidth() { return 380; } // padrão 380
    @Override public int minWidth() { return 280; }       // padrão 280
    @Override public int maxWidth() { return 520; }       // padrão 0 = até 50% da janela
    @Override public boolean collapsible() { return true; }   // padrão true
    @Override public boolean startCollapsed() { return false; } // padrão false
    @Override public int order() { return 10; }            // padrão 100

    @Override
    public ControllerContent<? extends JPanel> createController() {
        return new MeuPainelController();
    }
}
```

Para `OVERLAY`, basta retornar `SidePanelMode.OVERLAY` em `mode()`; as demais
propriedades funcionam do mesmo jeito. O conteúdo é fornecido pelo controller
retornado em `createController()`: ele deve implementar `ControllerContent` e
retornar o `JPanel` em `getPanel()`.

### Colapso e largura

- `collapsible = true` (padrão) mostra o botão **Recolher painel** no cabeçalho
  e permite recolher para uma faixa estreita de 36 px na borda direita; clicar
  na faixa expande novamente. Use `collapseSidePanel()` /
  `expandSidePanel()` / `isSidePanelCollapsed()` no `ControllerRoot`.
- `collapsible = false` oculta o botão de recolher e ignora chamadas de colapso.
- `startCollapsed = true` inicia o painel recolhido (quando colapsável).
- A largura efetiva fica entre `minWidth` e `maxWidth`; quando `maxWidth` é `0`
  ou inválido, a base aplica um limite seguro de 50% da janela. O usuário pode
  arrastar a divisória do modo `DOCKED`; a largura escolhida é persistida.

### Persistência e múltiplos painéis

A base persiste automaticamente, no namespace `system` do `SettingsService`:

- `sidePanel.<id>.open` — aberto/fechado;
- `sidePanel.<id>.collapsed` — recolhido/expandido;
- `sidePanel.<id>.width` — largura em pixels;
- `sidePanel.active` — id do painel ativo.

O estado é restaurado ao registrar o contribuidor somente se ele existir
(contribuidores de plugins removidos são ignorados). Ao re-registrar o mesmo
`id`, a base substitui o contribuidor anterior sem duplicar; use sempre um `id`
único, de preferência prefixado com o id do plugin.

## 4. Rodapé: `FooterAction`

`FooterAction` adiciona um ícone de 16 px no rodapé, à esquerda de
**Configurações globais**, ordenado por `order()` (padrão 100). O clique tem
dois modos:

1. **Ação direta:** `menuItems()` vazio → `onAction(root)` é executado ao
   clicar.
2. **Menu:** `menuItems()` retorna uma lista de `FooterMenuItem` recalculada a
   cada abertura. Itens podem ser habilitados/desabilitados e separados com
   `FooterMenuItem.separator()`. O `onAction(root)` não é chamado nesse modo.

```java
@Extension
public class MeuBotaoRodape implements FooterAction {
    @Override public String id() { return "meu-plugin.botao"; }
    @Override public String tooltip() { return "Abrir meu painel"; }
    @Override public Icon icon() { return MiniIcone.de(16); }
    @Override public int order() { return 10; }

    @Override
    public void onAction(ControllerRoot root) {
        root.toggleSidePanel("meu-plugin.painel");
    }

    @Override
    public boolean active() {
        return MeuEstado.painelVisivel();
    }
}
```

Para um menu:

```java
@Extension
public class MeuMenuRodape implements FooterAction {
    @Override public String id() { return "meu-plugin.menu"; }
    @Override public String tooltip() { return "Ações do meu plugin"; }
    @Override public Icon icon() { return MiniIcone.de(16); }

    @Override
    public List<FooterMenuItem> menuItems() {
        boolean aberto = MeuEstado.painelVisivel();
        return List.of(
            new FooterMenuItem(aberto ? "Fechar painel" : "Abrir painel", root -> {
                if (aberto) {
                    root.closeSidePanel();
                } else {
                    root.openSidePanel("meu-plugin.painel");
                }
            }),
            new FooterMenuItem("Recolher painel", null, aberto,
                    root -> root.collapseSidePanel()),
            FooterMenuItem.separator(),
            new FooterMenuItem("Configurações globais",
                    root -> root.fireEvent("app.openSettings", Boolean.TRUE))
        );
    }

    @Override
    public boolean active() { return MeuEstado.painelVisivel(); }
}
```

- `active()` controla o realce do ícone. Sempre que o estado mudar (inclusive
  por ação assíncrona), chame `root.refreshFooterActions()` para a base
  recriar/realçar os ícones. O estado do painel pode ser atualizado nos hooks
  `OnChange`/`OnHide` do controller do painel.
- `icon()` pode ser `null` (a base usa o ícone padrão de plugins) e ícones com
  outro tamanho são normalizados para 16 px.
- Itens de menu são estáticos quanto ao texto até a próxima abertura: calcule
  `menuItems()` dinamicamente com base no estado atual.

## 5. Tela central: `ItemMenu` + `ControllerContent`

```java
@Extension
public class MinhaTelaMenu implements ItemMenu {
    @Override
    public void addItemMenu(ControllerRoot root, Plugin plugin) {
        root.addMenuItem(MenuItem.builder()
                .group("Meu plugin")
                .text("Minha tela")
                .order(10)
                .icon(MiniIcone.de(20))
                .controller(MinhaTelaController::new)
                .build());
    }
}
```

O controller da tela deve implementar `ControllerContent<JPanel>` e retornar o
painel em `getPanel()`. A base associa o menu ao plugin automaticamente (via
`PluginContext`) e chama `showContent(...)` ao clicar. Prefira `() -> new
MinhaTelaController()` para telas sem estado, permitindo o descarte pelo GC ao
sair.

## 6. Ciclo de vida e threading

Para telas centrais e para o conteúdo de painéis laterais, a base chama os
hooks na EDT:

- **`OnInit(root)`** — primeira vez que o controller é exibido. Guarde o
  `ControllerRoot` e crie listeners/recursos que duram enquanto o controller
  existir.
- **`OnChange(root)`** — toda vez que o controller é exibido (inclusive ao
  reabrir/expandir/trocar de aba). Atualize a UI e recrie recursos temporários.
- **`OnHide()`** — quando a tela/painel deixa de estar visível (navegação,
  fechar painel, recolher ou trocar de painel). Pare timers/workers, remova
  listeners e libere recursos temporários; o controller pode ser exibido de
  novo depois.
- **`OnDispose()`** — descarte definitivo (plugin desativado/removido, troca de
  janela): limpe referências estáticas, conexões e executores.

Regras importantes:

- **UI sempre na EDT.** Crie/altere componentes Swing e chame os métodos de UI
  do `ControllerRoot` na EDT. Para trabalho demorado use `SwingWorker` ou
  threads próprias e aplique o resultado com `SwingUtilities.invokeLater`.
- **Limpeza automática:** ao desativar/remover ou atualizar um plugin, a base
  remove seus itens de menu, ações de rodapé e painéis laterais, chama
  `OnHide`/`OnDispose` e limpa a faixa/overlay. Não é necessário se inscrever em
  um mecanismo próprio; evite campos `static` apontando para telas, controllers
  ou serviços que prendam o classloader do plugin.
- **Não bloqueie a EDT** em `onAction`, `menuItems`, `createController` ou nos
  hooks de ciclo de vida.
- **Estado do painel:** `ControllerRoot` oferece `openSidePanel(id)`,
  `closeSidePanel()`, `toggleSidePanel(id)`, `collapseSidePanel()`,
  `expandSidePanel()`, `isSidePanelOpen()`, `isSidePanelCollapsed()` e
  `refreshFooterActions()`.

## 7. Exemplo completo no `plugin-teste`

A versão `1.1.4` do `plugin-teste` adiciona:

- `ExemploFooterDockedAction` (`@Extension FooterAction` com ação direta):
  alterna o painel `DOCKED` e usa `active()` para realce;
- `ExemploFooterMenuAction` (`@Extension FooterAction` com menu): abrir/fechar
  `DOCKED` e `OVERLAY`, recolher/expandir, item desabilitado quando não há painel
  visível e atalho para Configurações globais;
- `ExemploPainelDockedContributor` e `ExemploPainelOverlayContributor`:
  `SidePanelContributor` colapsáveis nos dois modos, com larguras e ordens
  distintas;
- `ExemploCentralController` + item **Teste → Exemplo de Painéis**: tela
  central com botões para comparar os dois caminhos;
- `ExemploPainelController`: demonstra `OnInit`/`OnChange`/`OnHide`/`OnDispose`
  e atualiza o realce do rodapé via `refreshFooterActions()`.

Os testes do plugin cobrem os quatro cenários (rodapé direto, menu com realce,
`DOCKED`/`OVERLAY`, colapso), persistência, restauração e remoção do plugin.
