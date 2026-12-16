# Fase 2 — Quebra das classes "deus" e injeção de dependências

> Risco: **médio**. SPI antigo é mantido como `default`/`@Deprecated`.
> Pré-requisito: Fase 1 concluída e validada. Escopo: branch `polirarq`;
> `plugin-chat` e `chat-ia` estão fora de escopo.

## Objetivo

- **Eliminar o service locator** `CoreResourses` (6 campos, 3 construtores) em
  favor de injeção de dependências tipada.
- **Quebrar as classes "deus"** (`Pf4jOSGiAdapter`, `DefaultPluginUpdateService`,
  `GlobalSettingsController`, `JPanelApp`, `AppController`).
- **Segregar interfaces** (`OSGiFramework`, `ControllerRoot`, `Session`).
- **Consolidar Decorators** para preocupações transversais.
- **Remover a herança** remanescente (`ModelAbstract`, `AbstractController`).
- **Preparar o caminho do ciclo de vida**: sessão por plugin (`PluginScope`),
  `unregister` simétrico, dispose explícito de painéis/contributors e hooks
  idempotentes (ver Fase 4 para a verificação de vazamentos).

## 1. Mudanças na base (NexusMod)

### 1.1 Novo SPI de serviços (`pf4j-common`)

1. Criar `com.dsg.nexusmod.osgi.PluginServices` com getters **tipados e
   não-nulos** (ou `Optional` quando o serviço for opcional):

   ```java
   SettingsService settings();
   PluginInstallService install();
   HostEnvironment environment();
   EventBus events();
   PluginUpdateService updates();
   PluginScope scope(); // sessão viva enquanto o plugin for útil
   Session session(); // será substituído por repositórios (1.4)
   ```

2. No `OsgiPlugin`, adicionar:

   ```java
   default void configure(PluginServices services) { /* nada */ }
   @Deprecated
   default void load(CoreResourses resourses) { /* compat */ }
   ```

   O host passa a chamar `configure(services)`; `load(CoreResourses)` continua
   chamado para plugins antigos (compatibilidade binária). `CoreResourses`
   vira uma implementação `@Deprecated` de `PluginServices`.

3. Migrar `registerPluginOrder` do `Main` para um `ExtensionPointRegistry`
   (`Map<Class<?>, BiConsumer<?, Plugin>>`) preenchido por configuração no
   `HostBootstrap` — nenhum novo ponto de extensão exige editar o `Main`.

### 1.2 Quebra das classes "deus" (`osgi`)

4. `Pf4jOSGiAdapter` (hoje ~1100 linhas) → dividir em:
   - `Pf4jLifecycleAdapter` (start/stop/load/unload);
   - `PluginInstallCoordinator` (instalação/upgrade/rollback/compensação);
   - `PluginDependencyResolver` (resolução de dependências obrigatórias);
   - `PluginDescriptorReader` (leitura/validação de `plugin.xml`);
   - `PluginStateStore` (persistência de desativados, `isPluginDisabled`).

   `Pf4jOSGiAdapter` vira uma façade `@Deprecated` que delega às novas
   classes durante a transição.

5. `DefaultPluginUpdateService` (~850 linhas) → dividir em:
   - `PluginUpdateScheduler` (agendamento);
   - `PluginCatalogChecker` (verificação manual/automática);
   - `PluginUpdateNotifier` (publicação de `PluginUpdateStatus`);
   - `PluginRollbackCoordinator` (rollback/recuperação).

6. Extrair do `Main`/`HostBootstrap` os use-cases de manutenção:
   `StartupRecovery`, `UpdateServiceFactory`, `PluginLoaderFactory`,
   `UiHooksFactory`.

### 1.3 Quebra das classes "deus" (`ui-core`)

7. `GlobalSettingsController` (~1470 linhas) → dividir por seção:
   - `PluginsSettingsSection` (lista, ativar/desativar, remover);
   - `CatalogSettingsSection` (URL do catálogo, disponíveis, instalar);
   - `AppearanceSettingsSection` (tema, cabeçalho, menu);
   - `SystemMetricsSection` (métricas de JVM);
   - `PluginUpdateSection` (verificar, atualizar, rollback).

   Cada seção vira um controller/use-case independente com injeção por
   construtor.

8. `JPanelApp` (~1580 linhas) → dividir em componentes compostos:
   - `HeaderBar`, `FooterBar`, `SidePanelHost`, `WindowStateStore`,
     `ContentHost`.

9. `ControllerRoot` (interface gorda) → segregar:
   - `MenuHost` (`addMenuItem`, `removeMenu`, `removeMenuByPlugin`);
   - `SidePanelHost` (painéis laterais);
   - `NotificationService` (`addNotification`);
   - `WindowService` (`getFrame`, `updateAll`);
   - `ThemeService` (aplicar tema salvo).

   `ControllerRoot` vira interface agregadora `@Deprecated` (extends as novas),
   para plugins antigos continuarem compilando.

10. Eventos: remover os overloads de string (`fireEvent(String, T)` e
    `registerEvent(String, ...)`); todos os callers usam `EventBus.publish`
    (classes tipadas) e listeners `@Observer`.

### 1.4 Dados: `Session` → repositórios

11. Criar em `pf4j-common`:
    - `UnitOfWork` (begin/commit/rollback, **sem** `SQLException`);
    - `PluginSettingsRepository` (get/set/getAll por plugin);
    - `AppSettingsRepository` (chaves globais da base).

    `Session` fica `@Deprecated`. `DatabaseSession` implementa o `UnitOfWork`
    e traduz `SQLException` para exceção de domínio. Plugins não veem mais
    `java.sql.*`.

### 1.5 Decorators para cross-cutting

12. Formalizar decorators no host, aplicados na montagem dos serviços:
    - `LoggingPluginInstallService` (Fase 1) vira o padrão;
    - `RetryingPluginCatalogClient` (retry com backoff na checagem);
    - `LoggingPluginUpdateService` (log de início/fim/erro das verificações).

    Regra: nenhuma classe de serviço implementa log/retry no próprio corpo —
    isso vira decorator.

### 1.6 Ciclo de vida e memória

13. **`PluginScope`/`PluginSession`**: contrato em `pf4j-common` representando
    a sessão do plugin (estado compartilhado entre telas), criado no `load` e
    fechado no `dispose`. O host injeta via `PluginServices.scope()`; plugins
    **não** usam `static` para guardar estado/serviços.
14. **`unregister` simétrico**: adicionar
    `SettingsService.unregister(SettingsContributor)` e
    `ThemeRegistry.unregister(ThemeContributor)` (e equivalentes para
    listeners); o host chama no unload/update do plugin.
15. **Side panels**: criação lazy (postergar `createController()` até a
    primeira abertura) e dispose no `removeMenuByPlugin`; `OVERLAY` pode ser
    efêmero (descartado ao fechar) — `DOCKED` continua persistente.
16. **Uninstall via API limpa a UI**: o unload publica um evento tipado
    (`PluginUnloaded`) que o `AppController` escuta para remover menus,
    painéis, footer, controllers e contributors — sem depender da tela de
    configurações.
17. **Hooks idempotentes**: `LifecycleDispatcher` garante que
    `OnHide`/`OnDispose` (e `OsgiPlugin.stop`/`dispose`) podem ser chamados
    mais de uma vez sem efeito colateral.

## 2. Atualizações nos plugins

### plugin-renda — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-renda`

- Migrar `OsgiPluginImpl` para `configure(PluginServices services)`.
- Remover o campo estático `RendaActivator.resourses`; injetar o que for
  necessário (ex.: `SettingsService`) nos controllers pelo construtor.
- Usar `PluginScope` para estado compartilhado entre telas (não `static`).
- Trocar `ControllerRoot` por `MenuHost` (o plugin só usa `addMenuItem`).
- Se o plugin persistir dados, trocar `Session` por `PluginSettingsRepository`
  ou `UnitOfWork` + repositório próprio.
- Manter `MenuItem.builder()` e `ItemMenu` (não mudam nesta fase).

### plugin-icons — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-icons`

- Migrar `OsgiPluginImpl` para `configure(PluginServices)`.
- Se não consome serviços, manter o método vazio; apenas recompilar/testar.

### plugin-teste — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-teste`

- Migrar o showcase para os novos contratos:
  - `ControllerRoot` → `MenuHost`/`SidePanelHost`/`NotificationService`;
  - `fireEvent(String, ...)` → `EventBus.publish` + listeners `@Observer`;
  - `configure(PluginServices)` no lugar de `load(CoreResourses)`.
- Remover o estático `TesteActivator.resourses`; usar `PluginScope`.
- Manter `ThemeContributor`, `SettingsContributor`, `FooterAction`,
  `SidePanelContributor` (contratos estáveis).
- Atualizar os testes de integração de UI para exercitar os novos contratos.

### plugin-chat — fora de escopo

Não será alterado nem validado nesta refatoração (não usar `chat-ia`).

## 3. Compatibilidade

- Plugins antigos continuam carregando via `load(CoreResourses)`.
- `CoreResourses`, `Session`, `ControllerRoot`, `Pf4jOSGiAdapter` e
  `DefaultPluginUpdateService` viram `@Deprecated` façades.
- Quebra real apenas na Fase 3.

## 4. Critérios de aceite

- [ ] `mvn clean install` verde.
- [ ] Nenhum `import com.dsg.nexusmod.osgi.CoreResourses` nos 3 plugins em
      escopo.
- [ ] Nenhum `import com.dsg.ui.*` ou `import com.dsg.nexusmod.osgi.pf4j.*`
      no código de produção dos plugins.
- [ ] `grep -r "extends ModelAbstract\|extends AbstractController"` vazio na
      base e nos plugins.
- [ ] `grep -r "fireEvent(\""` vazio na base (sem eventos por string).
- [ ] Plugin antigo (JAR compilado contra `pf4j-common` 0.0.1) ainda carrega
      na base (teste de compatibilidade no `osgi`).
- [ ] Fluxo instalar/atualizar/rollback continua funcionando no app montado.
- [ ] Após unload, `SettingsService`/`ThemeRegistry` não contêm contributors
      do plugin removido.
- [ ] Hooks idempotentes: chamar `OnHide`/`OnDispose`/`stop`/`dispose` duas
      vezes não lança exceção.
- [ ] Commit local e comentado, somente com os testes verdes.

## 5. Riscos

- A divisão de `Pf4jOSGiAdapter` mexe no caminho crítico de instalação: manter
  os testes `PluginInstallerTest`/`Pf4jOSGiAdapterInstallTest` verdes a cada
  extração.
- `PluginServices` com getters não-nulos exige que o `HostBootstrap` injete
  tudo antes de `loadPlugins()`; validar a ordem de inicialização.
- Migração do `ui-core` pode introduzir regressão visual; validar com o smoke
  test e os testes de UI existentes.
- Uninstall via API pode não limpar a UI se o evento `PluginUnloaded` não for
  tratado — cobrir com teste de integração.
