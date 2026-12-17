---
name: nexusmod-rodape-cabecalho
description: >
  Usar quando o plugin precisar adicionar ações/ícones no RODAPÉ (ação direta
  ou menu), contribuições no CABEÇALHO, notificações ou navegação via UiHost.
  Para telas, painéis e configurações use as skills correspondentes.
---

# Ações no rodapé, cabeçalho e notificações

> Referência: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seções 6.3 e 6.5; contratos em
> [FooterActionDefinition.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/ui/FooterActionDefinition.java)
> e
> [HeaderContributionProvider.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/ui/HeaderContributionProvider.java).

## 1. Ação direta no rodapé (`FooterActionProvider`)

Quando `items()` está vazio, a ação é um botão com `onAction`:

```java
package com.exemplo.nexusmod.meu;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.FooterActionDefinition;
import com.dsg.nexusmod.ui.FooterActionProvider;

@Extension
public class MeuBotaoRodape implements FooterActionProvider {

	@Override
	public List<FooterActionDefinition> footerActions() {
		return List.of(FooterActionDefinition.builder()
				.id("meu-plugin.botao")
				.tooltip("Abrir meu painel")
				.iconDescription("FileChooser.detailsViewIcon")
				.order(10)
				.onAction(host -> host.toggleSidePanel("meu-plugin.painel"))
				.active(() -> MeuEstado.painelVisivel())
				.build());
	}
}
```

## 2. Menu no rodapé

Quando `items()` devolve itens, a ação vira um menu (recalculado a cada
abertura):

```java
@Extension
public class MeuMenuRodape implements FooterActionProvider {

	@Override
	public List<FooterActionDefinition> footerActions() {
		return List.of(FooterActionDefinition.builder()
				.id("meu-plugin.menu")
				.tooltip("Ações do meu plugin")
				.iconDescription("FileChooser.detailsViewIcon")
				.items(() -> {
					boolean aberto = MeuEstado.painelVisivel();
					return List.of(
							new FooterActionDefinition.Item(
									aberto ? "Fechar painel" : "Abrir painel",
									host -> {
										if (aberto) {
											host.closeSidePanel();
										} else {
											host.openSidePanel("meu-plugin.painel");
										}
									}),
							new FooterActionDefinition.Item("Recolher painel", null, aberto,
									host -> host.collapseSidePanel()),
							FooterActionDefinition.Item.separator(),
							new FooterActionDefinition.Item("Configurações globais",
									host -> MeuEventos.publicar(new OpenSettingsRequested())));
				})
				.active(() -> MeuEstado.painelVisivel())
				.build());
	}
}
```

Construtores de `Item` disponíveis:

- `new Item(String text, Consumer<UiHost> action)`
- `new Item(String text, String iconDescription, boolean enabled, Consumer<UiHost> action)`
- `Item.separator()`

Regras:

- `active()` controla o realce do ícone; quando o estado mudar (inclusive por
  ação assíncrona), chame `host.refreshFooterActions()`.
- `iconDescription` é chave `UIManager`/recurso, resolvida pelo host e
  normalizada para 16 px.

## 3. Contribuição no cabeçalho (`HeaderContributionProvider`)

Adiciona componentes à direita do título do cabeçalho. A `factory()` deve
devolver um componente Swing (`JPanel`/`Component`); objetos não-Swing são
ignorados com log.

```java
package com.exemplo.nexusmod.meu;

import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.HeaderContributionDefinition;
import com.dsg.nexusmod.ui.HeaderContributionProvider;

@Extension
public class MeuHeaderProvider implements HeaderContributionProvider {

	@Override
	public List<HeaderContributionDefinition> headerContributions() {
		return List.of(HeaderContributionDefinition.builder()
				.id("meu-plugin.status")
				.title("Status do meu plugin")
				.order(0)
				.factory(() -> {
					JPanel painel = new JPanel();
					painel.add(new JLabel("● Conectado"));
					return painel;
				})
				.disposer(obj -> { /* liberar recursos, se houver */ })
				.build());
	}
}
```

## 4. `UiHost` — navegação, menus e notificações

`UiHost` (recebido nos hooks dos controllers/painéis e nas ações) agrega:

- `MenuHost`: `addMenuItem(ScreenDefinition)`, `openScreen(...)`,
  `showContent(Object)`, `removeMenu(String)`, `removeMenuByPlugin(String)`.
- `SidePanelHost`: métodos de abertura/fechamento/recolhimento (skill
  painel-lateral).
- `NotificationService`: `addNotification(String, TaskNotificationType)`.

```java
host.addNotification("Sincronização concluída", TaskNotificationType.SUCCESS);
```

Progresso no rodapé:

```java
services.events().publish(new Progress(45, "Processando itens..."));
```

## Verificação

1. Compile, instale e abra o app.
2. Confirme o ícone no rodapé (à esquerda das Configurações) e o comportamento
   da ação/menu.
3. Confirme a contribuição à direita do título do cabeçalho.
4. Remova o plugin e confirme que ícones/contribuições desaparecem (limpeza
   automática).

## Armadilhas comuns

- `active()` que lança exceção: envolva em estado seguro (deve retornar
  boolean, nunca bloquear).
- Não atualizar o realce: esqueceu `refreshFooterActions()` após mudar estado.
- `factory()` do header devolvendo objeto não-Swing: é silenciosamente
  ignorado.
- Esquecer `disposer` quando a contribuição registra listeners próprios.
