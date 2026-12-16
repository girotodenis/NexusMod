# Fase 1 — Estabilização e desacoplamento leve

> Risco: **baixo** (aditiva). Nenhum plugin publicado deixa de funcionar.
> Pré-requisito: trabalhar na branch `polirarq` (ver [README](./README.md));
> `plugin-chat` e `chat-ia` estão fora de escopo.

## Objetivo

Remover acoplamentos triviais e preparar o terreno, **sem quebrar
compatibilidade**:

- eliminar os estáticos globais (`Main`, `DatabaseManager`, `ContextApp`);
- introduzir **annotations de ciclo de vida** no lugar das interfaces de
  marker `OnInit`/`OnChange`/`OnHide`/`OnDispose`;
- introduzir **composição** no lugar da herança de `ModelAbstract<T>` e
  `AbstractController<T>`;
- estabilizar contratos (`Plugin` imutável + enum, eventos tipados, overloads
  genéricos em `OSGiFramework`);
- deixar `pf4j-common` apenas com contratos (sem implementações).

## Escopo

**Dentro**: itens abaixo. **Fora**: quebra de `CoreResourses`, quebra das
classes "deus", repositórios/camadas (ficam para as Fases 2 e 3).

## 1. Mudanças na base (NexusMod)

### 1.1 `pf4j-common` — contratos

1. **Anotações de ciclo de vida**: criar `com.dsg.nexusmod.ui.OnInit`,
   `OnChange`, `OnHide`, `OnDispose` como **anotações** (novo pacote
   `com.dsg.nexusmod.ui.lifecycle` ou manter no mesmo pacote com novos nomes,
   ex.: `@OnInit`). As interfaces atuais continuam existindo como
   `@Deprecated` para compatibilidade.
   - O host (`AppController`) passa a detectar as **anotações** primeiro e
     depois as interfaces (fallback), para que plugins antigos sigam
     funcionando.
2. **Composição para modelos observáveis**: criar
   `com.dsg.nexusmod.model.ObservableModel<T>` (classe final de composição que
   encapsula valor + observers com `WeakReference`) e o `ModelObserver<T>` já
   existente. Marcar `ModelAbstract<T>` como `@Deprecated`.
3. **`Plugin` imutável + enum**:
   - adicionar `PluginState` (enum) e `PluginState state()` no `Plugin`;
   - adicionar `String version()` e manter `getVersao()` como `@Deprecated`
     delegando;
   - deprecar `setState(String)`/`setOrdem(int)`/`getState()` (o `Main` deixa
     de comparar `PluginState.STARTED.name().equals(...)` e passa a usar o
     enum).
4. **EventBus tipado + `@Observer`** (novo, em `com.dsg.nexusmod.events`):
   - `EventBus` (interface pura, sem Swing/JDBC) com
     `<T> Subscription subscribe(Class<T>, Consumer<T>)` e
     `<T> void publish(T)`; `Subscription` é `AutoCloseable`.
   - Anotação `@Observer` (`@Target(METHOD)`, `@Retention(RUNTIME)`) com
     atributo `boolean async() default false`.
   - O host (`ObserverRegistrar`, no módulo `osgi`) varre **cada instância de
     extensão** (`@Extension`) ao carregá-la, valida a assinatura dos métodos
     `@Observer` (1 parâmetro, não estático) e assina no `EventBus` com
     `WeakReference` + tag do plugin; desassina tudo no `stop`/unload do
     plugin.
   - Entrega síncrona na thread de quem publica; `async=true` entrega em
     thread virtual. Exceção num listener é logada e não interrompe os demais.
   - Classes de evento iniciais: `LoadMenuRequested`, `OpenSettingsRequested`,
     `PluginNotificationChanged` (records).
   - Compatibilidade: `fireEvent(String, T)`/`registerEvent(String, ...)` de
     `ControllerRoot` ficam `@Deprecated` delegando ao `EventBus` (chave = nome
     da classe do evento).
5. **Remover implementação de `pf4j-common`**: mover
   `com.dsg.nexusmod.ui.DefaultThemeRegistry` para o módulo `osgi` (pacote
   `com.dsg.nexusmod.ui.internal` ou `com.dsg.nexusmod.theme`). `pf4j-common`
   fica só com interfaces/records/DTOs.
6. **ISP aditivo em `OSGiFramework`**: criar as interfaces de papel
   `PluginLifecycle`, `PluginRepository`, `PluginStateStore`,
   `PluginExtensionRegistry` e fazer `OSGiFramework extends` elas (métodos
   antigos continuam). Adicionar overload genérico:
   `default <T> void registerPlugin(Class<T> type, BiConsumer<T, Plugin> handler)`
   e deprecar o `registerPlugin(Class, BiConsumer)` raw.

### 1.2 `ui-core`

7. **`ContextApp` → implementação do `EventBus`**: a implementação do barramento
   criado em 1.4 (`HostEventBus`, no `ui-core` ou `osgi`) substitui o mapa de
   listeners do `ContextApp`. `ContextApp` vira `@Deprecated` façade estática
   que delega ao `EventBus` default. `AppController` passa a receber o
   `EventBus` por construtor.
8. **`AbstractController<T>` → composição**: criar
   `com.dsg.ui.controller.ActionDispatcher` (registra ação por `actionCommand`
   e despacha `ActionEvent`) e `com.dsg.ui.controller.Action` (já existe).
   Deprecar `AbstractController`; os usos internos migram para o dispatcher.
9. **Migrar eventos internos**: substituir os `fireEvent("app.loadMenu", ...)`,
   `fireEvent("menu.toggle", ...)`, `fireEvent("app.openSettings", ...)` e
   `fireEvent("ConfiguracaoController.notificacao", ...)` por
   `events.publish(new LoadMenuRequested())`, `events.publish(new
   OpenSettingsRequested())` e `events.publish(new
   PluginNotificationChanged(...))`.

### 1.3 `osgi`

10. **Composition root sem estáticos**: criar `com.dsg.nexusmod.HostBootstrap`
    (ou `HostApplication`) com campos de instância e o fluxo de `main`; o
    `Main` vira apenas `new HostBootstrap().start(args)`.
    - `DatabaseManager` → `com.dsg.nexusmod.database.SqliteConnectionProvider`
      (instância) + `DatabaseSession` recebendo a conexão por construtor;
      manter `DatabaseManager` como `@Deprecated` façade.
    - `SessionFactory`/`AppServices` montados no bootstrap e injetados.
11. **Decorator de log (padrão a consolidar)**: criar
    `com.dsg.nexusmod.osgi.LoggingPluginInstallService implements
    PluginInstallService` que decora a instalação real e loga
    início/fim/erro. Usar no `HostBootstrap` — serve de modelo para os
    decorators da Fase 2.
12. **Higiene de nomes** no `plugin-configurar` (módulo fora do build atual,
    mas que ainda compila): `ConfiguacaoActivator` → `ConfiguracaoActivator`,
    `ListPluginObsever` → `ListPluginObserver`, `PluginlObserver` →
    `PluginObserver`; remover o `Controller` marker vazio se não for usado.

## 2. Atualizações nos plugins

### plugin-renda — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-renda`

- **Obrigatório (herança → composição)**: os modelos `AtivosModel`,
  `CarteiraModel` e `CarteirasModel` param de `extends ModelAbstract<T>` e
  passam a **compor** `ObservableModel<T>` (ou um `Subject<T>` injetado). A API
  pública das telas (`addObserver`/`notifyObservers`) continua a mesma.
- **Opcional/aditivo**: trocar `implements OnInit/OnChange/OnHide` por
  `@OnInit`/`@OnChange`/`@OnHide` nos controllers, após a base suportar as
  anotações.
- **Opcional (eventos de domínio)**: publicar `CarteiraAlteradaEvent` via
  `EventBus` ao salvar uma carteira; serve de exemplo de integração entre
  plugins (outro plugin ouve com `@Observer`).
- Validar com `mvn test` (o `ui-core` continua sendo dependência de teste
  somente).

### plugin-icons — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-icons`

- Sem mudança obrigatória (consome apenas `OsgiPlugin`/`CoreResourses`).
- Apenas recompilar/testar após instalar a nova `pf4j-common`.

### plugin-teste — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-teste`

- **Adotar `EventBus` + `@Observer`** no showcase: substituir chamadas de
  `fireEvent("app.loadMenu", ...)` por `events.publish(new LoadMenuRequested())`
  e criar um listener de exemplo (`@Extension` com método `@Observer`) que
  reage a `LoadMenuRequested`/`OpenSettingsRequested`.
- **Adotar anotações de ciclo de vida** (`@OnInit`/`@OnChange`/`@OnHide`/
  `@OnDispose`) nos controllers de exemplo, mantendo as interfaces como
  fallback até a Fase 2.
- Manter `ThemeContributor`/`SettingsContributor`/`FooterAction`/
  `SidePanelContributor` como estão.

### plugin-chat — fora de escopo

Não será alterado nem validado nesta refatoração (não usar `chat-ia`).

## 3. Compatibilidade

- Tudo é aditivo: interfaces antigas viram `@Deprecated` e continuam
  funcionais; `ModelAbstract`/`AbstractController` seguem compilando (deprecated)
  até a Fase 2 removê-los.
- `DatabaseManager`/`ContextApp` continuam disponíveis como façade.

## 4. Critérios de aceite

- [ ] `mvn clean install` verde na base.
- [ ] `grep -r "extends ModelAbstract"` sem resultados nos 3 plugins em
      escopo.
- [ ] `grep -r "extends AbstractController"` sem resultados na base.
- [ ] Os 3 plugins em escopo passam `mvn test`.
- [ ] Teste de integração: um `@Observer` de um plugin recebe um evento
      publicado por outro plugin (ex.: `plugin-renda` publica
      `CarteiraAlteradaEvent` e `plugin-teste` o recebe).
- [ ] App montada inicia e carrega os plugins (smoke test em `dist`).
- [ ] Commit local e comentado, somente com os testes verdes.

## 5. Riscos

- Ordem de inicialização dos eventos durante a migração de strings → tipados:
  manter os dois caminhos ativos na mesma versão e remover as strings só na
  Fase 2.
- `ModelAbstract` tem observers com `WeakReference`; a versão por composição
  deve preservar esse comportamento (sem vazamento de telas).
