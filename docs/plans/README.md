# Planos de implementação — SOLID, Arquitetura Limpa e "menos herança, mais Decorator/Annotation"

Este diretório contém o plano de refatoração da base **NexusMod** para:

1. **Simplificar a arquitetura** e separar bem as responsabilidades (SRP, ISP,
   DIP);
2. **Preparar futuras melhorias** com camadas claras e contratos estáveis;
3. **Reduzir herança** em favor de **composição, Decorator e Annotations**.

O plano é dividido em três fases, da mais segura (aditiva) à mais estrutural
(quebra de compatibilidade).

## Fases

| Fase | Documento | Objetivo | Risco |
| --- | --- | --- | --- |
| 1 | [fase-1-estabilizacao-e-desacoplamento-leve.md](./fase-1-estabilizacao-e-desacoplamento-leve.md) | Higiene, contratos estáveis, remoção de estáticos globais, anotações de ciclo de vida e composição no lugar de `ModelAbstract`/`AbstractController` | Baixo (aditiva) |
| 2 | [fase-2-quebra-das-god-classes-e-injecao-de-dependencias.md](./fase-2-quebra-das-god-classes-e-injecao-de-dependencias.md) | Eliminar service locator (`CoreResourses`), quebrar classes "deus", segregar interfaces, decorators para cross-cutting | Médio |
| 3 | [fase-3-arquitetura-em-camadas.md](./fase-3-arquitetura-em-camadas.md) | Camadas limpas (domain/application/infrastructure/presentation), API sem Swing/JDBC, wiring por annotations | Alto (breaking) |
| 4 | [fase-4-ciclo-de-vida-e-memoria.md](./fase-4-ciclo-de-vida-e-memoria.md) | Hardening: vazamento de classloader, hot reload, EDT, idempotência | Médio |

## Princípios transversais

Estes princípios valem para todas as fases:

- **Menos herança**: nenhum novo `abstract class` para reuso de comportamento.
  `ModelAbstract<T>` e `AbstractController<T>` são os alvos a eliminar.
- **Mais composição**: comportamento observável, despacho de ações e ciclo de
  vida passam a ser objetos compõem-se (ex.: `ObservableModel<T>`,
  `ActionDispatcher`, `LifecycleDispatcher`).
- **Mais Decorator**: preocupações transversais (log, retry, cache) viram
  decorators que envolvem serviços. Esse padrão vira regra.
- **Mais Annotation**: pontos de extensão, eventos e ciclo de vida usam
  anotações (`@Extension` do PF4J já existe; adicionar `@Observer`, `@OnInit`,
  `@OnChange`, `@OnHide`, `@OnDispose`, e depois `@Service`/`@Inject` no
  wiring). Interfaces de marker viram anotações.
- **Compatibilidade**: Fases 1 e 2 são aditivas; Fase 3 é breaking e controlada.

## Modelo de eventos (pub/sub entre plugins)

Substitui o `ContextApp`/`ControllerRoot.fireEvent(String, T)` atual por um
barramento tipado e anotado, disponível para a base **e** para os plugins via
`PluginServices.events()`.

### Contratos (em `pf4j-common` / `nexusmod-api`, sem Swing/JDBC)

```java
public interface EventBus {
    <T> Subscription subscribe(Class<T> eventType, Consumer<T> listener);
    <T> void publish(T event);

    interface Subscription extends AutoCloseable {
        @Override void close();
    }
}

@Retention(RUNTIME)
@Target(METHOD)
public @interface Observer {
    boolean async() default false; // true = entrega em thread virtual
}
```

### Regras de funcionamento

- **Publicar**: `events.publish(new CarteiraAlteradaEvent(...))` — entrega
  síncrona na thread de quem publicou (default). `async = true` entrega numa
  thread virtual do executor do host.
- **Assinar por anotação**: qualquer classe de extensão (`@Extension`) pode
  declarar métodos `@Observer` com exatamente 1 parâmetro (o tipo do evento).
  O host (`ObserverRegistrar`), ao instanciar cada extensão, varre esses
  métodos, valida a assinatura e assina automaticamente; desassina quando o
  plugin é parado/removido (ou quando a instância é coletada — `WeakReference`).
- **Assinar programaticamente**: `EventBus.subscribe(Evento.class, e -> ...)`
  retorna uma `Subscription` (`AutoCloseable`) para cancelar.
- **Entre plugins**: um plugin publica e qualquer outro (ou a própria base)
  ouve, sem conhecer a classe do publicador — apenas a classe do evento.
- **Isolamento de falhas**: exceção num listener é logada e não interrompe os
  demais nem o publicador.
- **Compatibilidade**: `fireEvent(String, T)`/`registerEvent(String, ...)`
  viram `@Deprecated` delegando ao `EventBus` (chave = nome da classe do
  evento); são removidos na Fase 2.

### Exemplo entre plugins

```java
// plugin-renda publica
events.publish(new CarteiraAlteradaEvent("plugin-renda", carteiraId));

// plugin-teste escuta (classe @Extension)
@Extension
public class CarteiraListener {
    @Observer
    void onCarteiraAlterada(CarteiraAlteradaEvent evento) { /* ... */ }
}
```

### Entrega na EDT

O `EventBus` da API é puro (sem Swing). A entrega na EDT é feita por um
decorator na apresentação (`EdtEventBus implements EventBus`) que repassa via
`SwingUtilities.invokeLater` — mantém a API sem Swing e reforça o objetivo
"Decorator".

## Ciclo de vida e memória — distribuição pelas fases

Preocupação: plugins/componentes ficarem carregados segurando componentes em
memória até o fim do app. Objetivo: **stateless por padrão** (UI criada sob
demanda e descartada ao esconder) + **sessão opcional por plugin** (estado que
vive enquanto o plugin for útil).

| Cuidado | Onde é tratado |
| --- | --- |
| Sessão por plugin (`PluginScope`/`PluginSession`) entregue via `PluginServices`, fechada no `dispose` | Fase 2 (contrato) e Fase 3 (API pura) |
| `unregister` simétrico em `SettingsService`/`ThemeRegistry`/listeners | Fase 2 |
| Side panels com criação lazy e dispose explícito no unload; `OVERLAY` opcionalmente efêmero | Fase 2 |
| Remover estáticos nos plugins (`resourses`) em favor de `PluginScope` injetado | Fase 2 |
| Hooks idempotentes (`OnHide`/`OnDispose`/`stop`/`dispose` toleram reentrada) | Fase 2 (dispatcher) e Fase 4 (testes) |
| Uninstall via API também limpa UI/contributors (evento de remoção) | Fase 2 |
| Contratos descritivos de UI com ciclo de vida explícito (`create`/`dispose`) | Fase 3 |
| Testes de vazamento de classloader e ciclos de hot reload | Fase 4 |

## Escopo e branch (importante)

- **Branch de trabalho: `main`**. **Nunca usar a branch `chat-ia`.**
- **Fora de escopo**: o `plugin-chat` e os contratos existentes apenas na
  `chat-ia` (`com.dsg.nexusmod.chat.*`, `security.*`, `workspace.*`,
  `test.*`, `PluginManagementService`, `PluginWorkspaceService`,
  `PluginTestService` etc.) **não** fazem parte desta refatoração e **não**
  devem ser alterados nem usados como base.

```bash
cd /home/dsgiroto/Projetos/aiterminal/projetos/NexusMod
git checkout main
git checkout -b feature/solid-clean-1
mvn clean install
```

## Política de compatibilidade

- **Fase 1**: somente mudanças **aditivas** — novos métodos `default`,
  overloads novos, classes novas; métodos/classes antigos ficam `@Deprecated`.
- **Fase 2**: o SPI `OsgiPlugin.load(CoreResourses)` é mantido como
  `default`/`@Deprecated`, delegando ao novo SPI `configure(PluginServices)`.
  Plugins antigos continuam carregando sem recompilar.
- **Fase 3**: quebra de compatibilidade controlada — bump de versão da API
  (`pf4j-common` → `1.0.0`), módulo de compatibilidade temporário e guia de
  migração para os 3 plugins em escopo.

## Matriz de impacto nos plugins

| Plugin | Caminho | Contratos que consome hoje | Fase 1 | Fase 2 | Fase 3 |
| --- | --- | --- | --- | --- | --- |
| plugin-renda | `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-renda` | `OsgiPlugin`, `CoreResourses`, `ItemMenu`, `MenuItem`, `ControllerContent`, `ControllerRoot`, `ModelAbstract`/`ModelObserver` (herança nos modelos), hooks `On*` | Trocar `ModelAbstract` por composição `ObservableModel`; adotar anotações de ciclo de vida | Migrar para `configure(PluginServices)` + `MenuHost`; remover estático `resourses` | Camadas internas + `ScreenDefinition` |
| plugin-icons | `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-icons` | `OsgiPlugin`, `CoreResourses` | Sem mudança obrigatória | Migrar para `configure(PluginServices)` | Mínima |
| plugin-teste | `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-teste` | `ItemMenu`, `ThemeContributor`, `SettingsContributor`, `SettingsService`, `SidePanelContributor`, `FooterAction`, `TaskNotificationType`, `Progress`, `ControllerRoot`, `ControllerContent`, `AbstractEventListener`, hooks `On*` | Adotar `EventBus`/`@Observer` e anotações de ciclo de vida (opcional) | Migrar showcase para `MenuHost`/`SidePanelHost`/`NotificationService` + `configure(PluginServices)` | Reescrever showcase como referência da nova API |

> `plugin-chat` está **fora de escopo**: não será alterado nem validado nesta
> refatoração (a base de trabalho é `main`).

## Como validar cada fase

Depois de cada fase, rodar na ordem:

```bash
# 1. Base (a partir de main)
cd /home/dsgiroto/Projetos/aiterminal/projetos/NexusMod
mvn -q clean install          # compila, testa e monta dist/

# 2. Instalar a API localmente (os plugins dependem de pf4j-common/ui-core)
mvn -q -pl pf4j-common,osgi,ui-core -am install -DskipTests

# 3. Cada plugin (plugin-chat está fora de escopo)
for p in plugin-renda plugin-icons plugin-teste; do
  (cd /home/dsgiroto/Projetos/aiterminal/projetos/$p && mvn -q test)
done

# 4. Smoke test da aplicação montada
cd dist && ./executar.sh
```

## Regras de commit

- **Sempre local**: os commits ficam no repositório local; **não** fazer
  `git push`.
- **Mensagem clara e comentada**: descrever o que mudou e por quê
  (ex.: `refactor(osgi): extrai PluginInstallCoordinator de Pf4jOSGiAdapter`).
- **Só commitar com testes passando**: executar a validação da fase antes do
  commit; commit com build/teste quebrado não é aceito.
- Commits pequenos e atômicos: um item da fase = um commit.

## Critérios de aceite gerais

- `mvn clean install` verde na base (suíte completa, incluindo os testes de
  `osgi` e `ui-core`).
- Os 3 plugins em escopo (plugin-renda, plugin-icons, plugin-teste) compilam e
  passam os testes **sem** imports de classes internas do host (`com.dsg.ui.*`,
  `com.dsg.nexusmod.osgi.pf4j.*`).
- Nenhum código de produção da base nem dos plugins usa `extends
  ModelAbstract` ou `extends AbstractController` ao final da Fase 2.
- A aplicação montada inicia, carrega os 3 plugins em escopo e permite
  instalar/atualizar um plugin sem reiniciar (fluxo existente preservado).
- Nenhum log de erro de `SQLException` vazando para código de plugin ao final
  da Fase 2.
- Após desinstalar um plugin e `System.gc()`, o classloader do plugin é
  coletado (teste da Fase 4).

## Ordem de execução

1. Fase 1 → validar → `mvn clean install` verde + plugins verdes.
2. Fase 2 → validar → mesmos critérios.
3. Fase 3 → validar → migração completa dos 3 plugins em escopo.
4. Fase 4 → validar → testes de vazamento/ciclo de vida verdes.
