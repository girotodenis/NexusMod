---
name: nexusmod-painel-lateral
description: >
  Usar quando o plugin precisar adicionar um PAINEL LATERAL (DOCKED ou OVERLAY)
  via SidePanelProvider + SidePanelDefinition. Para tela central, rodapé ou
  configurações use as skills correspondentes.
---

# Adicionar um painel lateral

O painel lateral fica à direita e **não substitui** a tela central. O controller
é o mesmo tipo usado em telas (`ControllerContent<JPanel>` ou `JPanel`).

> Referência: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seção 6.2; contrato em
> [SidePanelDefinition.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/ui/SidePanelDefinition.java).

## Modos e ciclo de vida

| Modo | Comportamento |
| --- | --- |
| `DOCKED` (padrão) | Entra em um `JSplitPane` e reduz a área central; divisória arrastável, largura persistida. Vários painéis `DOCKED` convivem como abas ordenadas por `order()`. Ao fechar, recebe `@OnHide` e **mantém** o controller para reabrir. |
| `OVERLAY` | Desenhado por cima do conteúdo (estilo drawer), sem redimensionar a central; apenas um ativo por vez. Ao fechar, recebe `@OnHide` + `@OnDispose` e é **descartado**; reabrir cria novo controller. |

## Provider

```java
package com.exemplo.nexusmod.meu;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SidePanelDefinition;
import com.dsg.nexusmod.ui.SidePanelMode;
import com.dsg.nexusmod.ui.SidePanelProvider;

@Extension
public class MeuPainelProvider implements SidePanelProvider {

	@Override
	public List<SidePanelDefinition> sidePanels() {
		return List.of(SidePanelDefinition.builder()
				.id("meu-plugin.painel") // único, prefixado
				.title("Meu painel")
				.iconDescription("FileChooser.detailsViewIcon")
				.mode(SidePanelMode.DOCKED)
				.preferredWidth(380)
				.minWidth(280)
				.maxWidth(0) // 0 = sem limite explícito (host aplica 50% seguro)
				.collapsible(true)
				.startCollapsed(false)
				.order(10)
				.factory(() -> new MeuPainelController())
				.build());
	}
}
```

Valores padrão do builder: `mode = DOCKED`, `preferredWidth = 380`,
`minWidth = 280`, `maxWidth = 0`, `collapsible = true`, `order = 100`.

## Controller

Mesmo padrão da tela central (`ControllerContent<JPanel>` com hooks
`@OnInit`/`@OnChange`/`@OnHide`/`@OnDispose`). A diferença é o ciclo de vida
descrito na tabela acima.

## Controlando o painel a partir do `UiHost`

Controllers recebem `UiHost` nos hooks e podem chamar (interface
`SidePanelHost`):

```java
host.openSidePanel("meu-plugin.painel");
host.closeSidePanel();
host.toggleSidePanel("meu-plugin.painel");
host.collapseSidePanel();
host.expandSidePanel();
boolean aberto = host.isSidePanelOpen();
boolean recolhido = host.isSidePanelCollapsed();
host.refreshFooterActions(); // reavalia active() das ações do rodapé
```

## Persistência automática

A base persiste no namespace `system`: `sidePanel.<id>.open`,
`sidePanel.<id>.collapsed`, `sidePanel.<id>.width` e `sidePanel.active`.

## Verificação

1. Compile, instale e abra o app.
2. O painel deve aparecer (DOCKED) ou abrir pelo rodapé/menu (OVERLAY).
3. Feche um painel `OVERLAY` e confirme `@OnHide` + `@OnDispose`; reabra e
   confirme uma **nova** instância do controller.
4. Para `DOCKED`, recolha e expanda e confirme a largura persistida após
   reiniciar.

## Armadilhas comuns

- Reutilizar `id` de outro painel: o registro novo substitui o anterior.
- `maxWidth` negativo: use `0` para "sem limite".
- Esquecer que `OVERLAY` é descartado ao fechar (não guarde estado só na
  instância; use `PluginScope` para estado duradouro).
- Bloquear a EDT na `factory()` ou nos hooks.
