---
name: nexusmod-dados-eventos-ciclo-de-vida
description: >
  Usar quando o plugin precisar de PERSISTÊNCIA (SQLite via UnitOfWork,
  configurações via SettingsService/repositórios), EVENTOS (EventBus/@Observer),
  ESTADO POR PLUGIN (PluginScope/PluginSession) ou precisar respeitar o CICLO DE
  VIDA/threading/memória (hooks, EDT, liberação de recursos).
---

# Dados, eventos e ciclo de vida

> Referência: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seções 7 e 8; contratos em
> [PluginServices.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/osgi/PluginServices.java),
> [UnitOfWork.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/osgi/UnitOfWork.java)
> e [EventBus.java](../../../nexusmod-api/src/main/java/com/dsg/nexusmod/events/EventBus.java).

## 1. `PluginServices` — tudo o que o host injeta

```java
@Extension
public class MinhaExtensao {

	@Inject
	private PluginServices services;

	// services.pluginSettings() -> PluginSettingsRepository (namespace do plugin)
	// services.appSettings()    -> AppSettingsRepository (namespace system)
	// services.unitOfWork()     -> UnitOfWork (SQL sem java.sql.*)
	// services.settings()       -> SettingsService chave/valor
	// services.install()        -> PluginInstallService (inspect/install/uninstall)
	// services.environment()    -> HostEnvironment (appHome, pluginsDir, stagingDir)
	// services.events()         -> EventBus tipado
	// services.updates()        -> PluginUpdateService
	// services.scope()          -> PluginScope (session() por plugin)
	// services.telemetry()      -> TelemetryPort (skill telemetria-auditoria)
}
```

## 2. SQLite via `UnitOfWork`

Banco em `${app.home}/db/app.db`. `queryRows` fecha o `ResultSet` e mapeia cada
linha:

```java
UnitOfWork uow = services.unitOfWork();

uow.update(
		"CREATE TABLE IF NOT EXISTS meu_item (id INTEGER PRIMARY KEY, nome TEXT NOT NULL)");
uow.update("INSERT INTO meu_item (nome) VALUES (?)", "Exemplo");

List<String> nomes = uow.queryRows(
		"SELECT nome FROM meu_item ORDER BY nome",
		row -> row.string("nome"));

Long total = uow.queryRows(
		"SELECT COUNT(*) AS total FROM meu_item",
		row -> row.longValue("total")).get(0);
```

Transações (sem exceções checadas; falhas lançam `DataAccessException`):

```java
try {
	uow.begin();
	uow.update("UPDATE meu_item SET nome = ? WHERE id = ?", "Novo", 1L);
	uow.commit();
} catch (RuntimeException e) {
	uow.rollback();
	throw e;
}
```

## 3. Configurações

```java
// Privadas do plugin (namespace = plugin.id)
PluginSettingsRepository mine = services.pluginSettings();
String valor = mine.get("meu-plugin", "chave", "padrao");
mine.set("meu-plugin", "chave", "novo valor");
Map<String, String> todas = mine.getAll("meu-plugin");

// Globais da base (namespace system)
AppSettingsRepository app = services.appSettings();
String tema = app.get("theme", "flat-darcula");

// Genérica por namespace
SettingsService settings = services.settings();
String outro = settings.get("meu-plugin", "chave", "padrao");
```

A tabela `app_settings(plugin_id, key, value)` é criada automaticamente; o
namespace `system` é reservado ao host (aparência, painéis, plugins desativados,
catálogo, atualizações). Veja a skill configuracoes-temas para
`SettingsContributor`.

## 4. Estado por plugin — `PluginScope`/`PluginSession`

Estado que vive enquanto o plugin estiver carregado (caches, use-cases,
repositórios):

```java
PluginSession session = services.scope().session();

Optional<MeuAmbiente> existente = session.get("meu-plugin.ambiente", MeuAmbiente.class);
MeuAmbiente ambiente = existente.orElseGet(() -> {
	MeuAmbiente novo = new MeuAmbiente(services);
	session.put("meu-plugin.ambiente", novo);
	return novo;
});
```

- O host **fecha e limpa** a sessão no unload — nunca chame `close()`
  manualmente.
- Use isso em vez de campos `static` para estado/UI.

## 5. Eventos — `EventBus` e `@Observer`

```java
// assinar
Subscription sub = services.events().subscribe(
		CarteiraAlteradaEvent.class,
		evento -> atualizarPainel(evento));
sub.unsubscribe(); // ou sub.close()

// publicar
services.events().publish(new OpenSettingsRequested());
```

Extensões podem declarar métodos `@Observer` (um parâmetro, **não estáticos**);
`async = true` entrega em thread virtual. O host registra/desassina no
carregamento e no unload:

```java
@Observer(async = true)
void onCarteiraAlterada(CarteiraAlteradaEvent evento) {
	// atualizar estado interno
}
```

Eventos úteis: `LoadMenuRequested`, `OpenSettingsRequested`,
`MenuToggleRequested`, `MenuItemBadgeChanged`, `MenuItemVisibilityChanged`,
`PluginNotificationChanged`, `PluginUnloaded`, `CarteiraAlteradaEvent` e
`Progress` (barra do rodapé).

## 6. Ciclo de vida, threading e memória

| Hook | Quando | O que fazer |
| --- | --- | --- |
| `@OnInit` | Primeira exibição (controller/painel) ou carregamento da extensão | Criar listeners/recursos; recebe `UiHost` (controller/painel) ou `PluginServices` (extensão). |
| `@OnChange` | Toda exibição (reabrir, expandir, trocar aba) | Atualizar UI/recursos temporários. |
| `@OnHide` | Deixou de estar visível | Parar timers/workers, remover listeners temporários. |
| `@OnDispose` | Descarte definitivo (navegação, fechar `OVERLAY`, desativar/remover plugin) | Cancelar `Subscription`, limpar referências e executores. |

Os hooks são **idempotentes** (`@OnHide`/`@OnDispose` duas vezes não repetem
efeito). Hooks de telas/painéis rodam na **EDT**; hooks de extensões rodam no
carregamento/descarga via `ApplicationComposer`.

Regras práticas:

- **UI sempre na EDT.** Trabalho demorado vai para `SwingWorker`/thread própria;
  aplique o resultado com `SwingUtilities.invokeLater`. Não bloqueie a EDT nas
  fábricas, ações ou hooks.
- **Fábricas sob demanda**: devolva uma instância nova a cada chamada; para
  estado duradouro use `PluginScope`, não listas estáticas.
- **Libere em `@OnDispose`** (e no temporário, em `@OnHide`): assinaturas do
  `EventBus`, listeners Swing em componentes compartilhados, timers,
  `SwingWorker`s, executores/threads, caches e referências a telas/controllers/
  `PluginServices`.
- **Zero retenção de classloader**: nunca guarde telas/models/controllers/
  `PluginServices` em campos `static` do plugin.
- **Observáveis**: use `ObservableModel<T>` (observers por `WeakReference`);
  remova o observer em `@OnHide` quando não for mais necessário.
- **Painéis `DOCKED`** mantêm o controller ao fechar (só `@OnHide`); **`OVERLAY`**
  é descartado (`@OnHide` + `@OnDispose`). No unload, ambos são removidos e
  limpos.

### Instalação programática (opcional)

```java
PluginInstallService installer = services.install();
PluginInspection insp = installer.inspect(Path.of("/caminho/plugin.jar"));
PluginInstallResult res = installer.install(
		Path.of("/caminho/plugin.jar"),
		PluginInstallOptions.defaults().withStart(false));
PluginUninstallResult rem = installer.uninstall("meu-plugin");
```

Resultados tipados com `success()`, `errorCode()`, `message()`,
`rollbackAttempted()`, `rollbackSucceeded()`.

## Verificação

1. Teste unitário do acesso a dados (headless) e do ciclo de vida.
2. Instale/remova o plugin no app e confirme (por log) `@OnDispose`/`stop()` e
   a ausência de vazamentos (observatório/classloader).
3. Confirme a persistência após reiniciar.

## Armadilhas comuns

- Usar `java.sql.*` diretamente: a API não expõe — use `UnitOfWork`.
- Esquecer `rollback()` em falha de transação.
- Chamar `session.close()` manualmente — o host cuida.
- Guardar estado em `static` e vazar o classloader no unload.
- Bloquear a EDT e congelar a janela.
