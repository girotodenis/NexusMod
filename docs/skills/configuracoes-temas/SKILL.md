---
name: nexusmod-configuracoes-temas-preload
description: >
  Usar quando o plugin precisar contribuir uma SEÇÃO DE CONFIGURAÇÕES
  (SettingsContributor + SettingsField), um TEMA/Look & Feel (ThemeContributor)
  ou TAREFAS DE PRÉ-CARREGAMENTO na splash screen (StartupPreloadProvider).
---

# Configurações, temas e pré-carregamento

> Referência: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seção 6.4; contratos em
> [SettingsContributor.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/ui/SettingsContributor.java),
> [SettingsField.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/ui/SettingsField.java),
> [ThemeContributor.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/ui/ThemeContributor.java)
> e
> [StartupPreloadProvider.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/startup/StartupPreloadProvider.java).

## 1. Seção de configurações (`SettingsContributor`)

```java
package com.exemplo.nexusmod.meu;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.SettingsContributor;
import com.dsg.nexusmod.ui.SettingsField;

@Extension
public class MeuSettingsContributor implements SettingsContributor {

	@Override
	public String id() {
		return "meu-plugin";
	}

	@Override
	public String title() {
		return "Meu Plugin";
	}

	@Override
	public List<SettingsField> fields() {
		return List.of(
				SettingsField.bool("recurso.x", "Ativar recurso X", false),
				SettingsField.text("mensagem", "Mensagem", "Olá!"));
	}
}
```

- `id()` é o **namespace** dos valores persistidos.
- Tipos suportados: `SettingsField.bool(...)` (persistido como `"true"`/`"false"`)
  e `SettingsField.text(...)`.
- As seções fixas (**Plugins**, **Aparência**) vêm antes; contribuições de
  plugins aparecem depois.

Ler/escrever os valores (o host grava ao editar na UI):

```java
String ativo = services.settings().get("meu-plugin", "recurso.x", "false");
services.settings().set("meu-plugin", "mensagem", "novo valor");
```

## 2. Tema (`ThemeContributor`)

```java
package com.exemplo.nexusmod.meu;

import org.pf4j.Extension;

import com.dsg.nexusmod.ui.ThemeContributor;

@Extension
public class MeuTemaContributor implements ThemeContributor {

	@Override
	public String id() {
		return "meu-tema";
	}

	@Override
	public String name() {
		return "Meu Tema";
	}

	@Override
	public String lookAndFeelClassName() {
		return "com.formdev.flatlaf.themes.FlatMacLightLaf";
	}
}
```

- A classe informada deve ser um `LookAndFeel` com **construtor público sem
  argumentos**, carregada pelo classloader do plugin.
- O tema aparece em **Configurações → Aparência**.

## 3. Pré-carregamento na splash screen (`StartupPreloadProvider`)

Tarefas executadas durante a inicialização, **antes** de exibir a janela
principal:

```java
package com.exemplo.nexusmod.meu;

import java.util.List;

import org.pf4j.Extension;

import com.dsg.nexusmod.startup.StartupPreloadProvider;
import com.dsg.nexusmod.startup.StartupPreloadTask;
import com.dsg.nexusmod.startup.StartupProgress;

@Extension
public class MeuPreloadProvider implements StartupPreloadProvider {

	@Override
	public List<StartupPreloadTask> preloadTasks() {
		return List.of(new StartupPreloadTask() {
			@Override
			public String description() {
				return "Pré-carregar catálogo local";
			}

			@Override
			public void run(StartupProgress progress) throws Exception {
				progress.report(10, "Lendo cache...");
				// trabalho demorado (fora da EDT)
				progress.report(100, "Concluído");
			}
		});
	}
}
```

- `StartupProgress.report(int percent, String message)` (0–100) atualiza a
  splash; `report(String)` é atalho sem percentual.
- `run(...)` roda fora da EDT e pode lançar `Exception`.

## Verificação

1. Seção: abra **Configurações** e confirme a seção e a persistência dos
   valores após reiniciar.
2. Tema: aplique em **Aparência** e confirme o Look & Feel.
3. Preload: inicie o app e confirme a mensagem/progresso na splash screen.

## Armadilhas comuns

- Usar `id()` diferente do namespace lido com `settings().get(...)` — devem
  coincidir.
- `lookAndFeelClassName()` sem construtor público sem argumentos: o host não
  consegue instanciar.
- Tarefa de preload longa demais/que lança: pode atrasar a janela principal;
  mantenha-a enxuta e trate falhas.
- Alterar `fields()` dinamicamente não atualiza a tela já aberta; o host lê a
  lista ao registrar a contribuição.
