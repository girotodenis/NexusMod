---
name: nexusmod-tela-central
description: >
  Usar quando o plugin precisar adicionar uma TELA CENTRAL ao menu lateral
  (ScreenProvider + ScreenDefinition + ControllerContent). Para painel lateral,
  rodapé, configurações ou telemetria use as skills correspondentes.
---

# Adicionar uma tela central

Uma tela central ocupa a área de conteúdo e aparece no menu lateral (grupo →
item). Ela é **criada sob demanda** na primeira abertura e **descartada** ao
navegar para outra tela; reabrir cria uma nova instância.

> Referência canônica: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seção 5.4; exemplos reais em
> [AuditoriaTelaProvider.java](../../../plugin-demo-auditoria/src/main/java/com/dsg/nexusmod/demo/auditoria/AuditoriaTelaProvider.java)
> e
> [TelemetriaTelaProvider.java](../../../plugin-demo-telemetria/src/main/java/com/dsg/nexusmod/demo/telemetria/TelemetriaTelaProvider.java).

## Quando usar tela central

| Necessidade | Ponto de extensão |
| --- | --- |
| Conteúdo principal (formulário, tabela, editor) | **`ScreenProvider`** |
| Ferramenta auxiliar que acompanha a tela atual | `SidePanelProvider` (skill painel-lateral) |
| Atalho global no rodapé | `FooterActionProvider` (skill rodape-cabecalho) |

## Estrutura

1. **Controller** implementando `ControllerContent<T>` (retorna o `JPanel`).
2. **Provider** `@Extension` implementando `ScreenProvider`, que devolve uma
   `ScreenDefinition` com `id`, `title`, `group`, `order`, `iconDescription` e
   `factory`.

## Passo 1 — Controller (`ControllerContent<JPanel>`)

```java
package com.exemplo.nexusmod.meu;

import java.awt.BorderLayout;

import javax.swing.JLabel;
import javax.swing.JPanel;

import com.dsg.nexusmod.controller.ControllerContent;
import com.dsg.nexusmod.controller.UiHost;
import com.dsg.nexusmod.ui.lifecycle.OnChange;
import com.dsg.nexusmod.ui.lifecycle.OnDispose;
import com.dsg.nexusmod.ui.lifecycle.OnHide;
import com.dsg.nexusmod.ui.lifecycle.OnInit;

public class MinhaTelaController implements ControllerContent<JPanel> {

	private final JPanel panel = new JPanel(new BorderLayout());
	private final JLabel label = new JLabel("Olá, NexusMod!");

	public MinhaTelaController() {
		panel.add(label, BorderLayout.CENTER);
	}

	@Override
	public JPanel getPanel() {
		return panel;
	}

	@OnInit
	public void onInit(UiHost host) {
		// primeira exibição: criar listeners/recursos usados enquanto a instância viver
	}

	@OnChange
	public void onChange(UiHost host) {
		// toda exibição (inclusive reabrir): atualizar dados/UI
	}

	@OnHide
	public void onHide() {
		// saiu de vista: parar timers/workers, remover listeners temporários
	}

	@OnDispose
	public void onDispose() {
		// descarte definitivo: cancelar subscriptions e liberar recursos
	}
}
```

Regras do controller:

- `getPanel()` devolve o componente Swing; o host o insere na área central.
- Os hooks usam as anotações de `com.dsg.nexusmod.ui.lifecycle`. Em
  controllers/painéis, um parâmetro compatível recebe `UiHost`; métodos sem
  parâmetro também são aceitos.
- O host **não injeta** campos em controllers criados pelo plugin — passe
  dependências pelo **construtor**.

## Passo 2 — Provider (`ScreenProvider` + `@Extension`)

```java
package com.exemplo.nexusmod.meu;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.di.Inject;
import com.dsg.nexusmod.osgi.PluginServices;
import com.dsg.nexusmod.ui.ScreenDefinition;
import com.dsg.nexusmod.ui.ScreenProvider;

@Extension
public class MinhaTelaProvider implements ScreenProvider {

	@Inject
	private PluginServices services;

	@Override
	public List<ScreenDefinition> screens() {
		return List.of(ScreenDefinition.builder()
				.id("meu-plugin.tela")
				.title("Minha Tela")
				.group("Meu Plugin")
				.order(10)
				.iconDescription("FileChooser.detailsViewIcon")
				.factory(() -> new MinhaTelaController())
				.build());
	}
}
```

- `id` deve ser único e prefixado com o `plugin.id`.
- `group` cria o grupo no menu; omita para item sem grupo.
- `order` ordena itens (menor primeiro).
- `iconDescription` é uma chave `UIManager`/nome de recurso resolvida pelo
  host (normalizada para 16 px).

### Dependências e estado

- Para telas **sem estado**: retorne uma nova instância a cada chamada de
  `factory()`.
- Para **estado duradouro** (caches, use-cases, repositórios): use
  `services.scope().session()` (veja a skill dados-eventos-ciclo-de-vida), **não**
  campos `static`.
- Injete no controller as dependências obtidas do `PluginServices`:

  ```java
  .factory(() -> new MinhaTelaController(services.unitOfWork(), services.settings()))
  ```

- A `factory()` é chamada na EDT sob demanda; não faça I/O pesado nela.

## Verificação

1. `mvn clean package` no plugin e copie o JAR para
   `dist/target/NexusMod-app/plugins/`.
2. No app, o item **Meu Plugin → Minha Tela** deve aparecer no menu lateral.
3. Ao navegar para outra tela, confirme (por log) que `@OnHide` e `@OnDispose`
   foram chamados.

## Armadilhas comuns

- Esquecer `@Extension` no provider: o PF4J não o registra.
- Usar campos `static` para guardar estado/UI: impede a coleta do classloader
  no unload.
- Bloquear a EDT em `factory()` ou nos hooks (use `SwingWorker`/thread própria
  e `SwingUtilities.invokeLater`).
- Esquecer de liberar recursos em `@OnDispose` (timers, `Subscription`,
  listeners) — veja a skill dados-eventos-ciclo-de-vida.
