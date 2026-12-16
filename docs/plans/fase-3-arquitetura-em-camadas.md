# Fase 3 — Arquitetura em camadas (Clean Architecture)

> Risco: **alto** (breaking). Requer bump de versão da API e migração completa
> dos 3 plugins em escopo. Pré-requisito: Fases 1 e 2 concluídas. Escopo:
> branch `polirarq`; `plugin-chat` e `chat-ia` estão fora de escopo.

## Objetivo

- Separar formalmente **domain / application / infrastructure / presentation**.
- Tornar a API de plugins **pura** (sem `javax.swing`, sem `java.sql`, sem
  classes do host).
- Consolidar **annotations** para wiring (`@Service`, `@Inject`, `@Provides`) e
  **decorators** para cross-cutting.
- Remover definitivamente `CoreResourses`, `Session`, `OSGiFramework` gordo,
  eventos por string e o service locator.
- Formalizar o **ciclo de vida** na API: stateless por padrão + `PluginScope`
  (sessão do plugin), com `create`/`dispose` explícitos nas extensões de UI.
## 1. Mudanças na base (NexusMod)

### 1.1 Reorganização dos módulos Maven

1. Renomear/repartir os módulos (mantendo `pf4j-common` como módulo de
   compatibilidade durante 1 release):

   | Módulo atual | Módulo novo | Conteúdo |
   | --- | --- | --- |
   | `pf4j-common` | `nexusmod-api` | SPI puro: `PluginServices`, extensões de UI **descritivas**, DTOs, eventos, ports. Sem Swing/JDBC. |
   | *(parte de `pf4j-common`)* | `nexusmod-domain` | Entidades/regras: `PluginState`, `PluginVersion`, catálogo, `PluginRelease`. |
   | *(novo)* | `nexusmod-application` | Use-cases e ports: instalar, atualizar, checar catálogo, gerenciar plugins, ciclo de vida de plugins. |
   | `osgi` | `nexusmod-infrastructure` | SQLite, PF4J, HTTP, filesystem, backup. Implementações dos ports. |
   | `ui-core` | `nexusmod-presentation` | Swing + FlatLaf, composição da janela. |
   | `Main`/`HostBootstrap` | `nexusmod-bootstrap` | Composition root + DI (`ApplicationComposer`). |

   `pf4j-common` vira um módulo `@Deprecated` que re-exporta `nexusmod-api`
   para plugins ainda não migrados (1 release de transição).

2. **Regra de dependência** (a seta aponta para baixo):
   `api ← domain ← application ← infrastructure/presentation ← bootstrap`.
   Nenhum módulo de baixo nível importa um de alto nível.

### 1.2 API de plugins sem Swing/JDBC

3. Substituir `ControllerContent<T extends JPanel>`, `MenuItem` (com `Icon`) e
   os hooks que expõem Swing por **contratos descritivos**:

   - `ScreenDefinition` (id, título, `Supplier<Object>` opcional para a
     fábrica da tela fornecida pelo plugin, metadata de ícone);
   - `SidePanelDefinition` (id, modo DOCKED/OVERLAY, título, ícone como
     descrição);
   - `FooterActionDefinition` (id, ícone descrito, `active()`, itens de menu).

   O host (`nexusmod-presentation`) resolve a renderização Swing. O plugin pode
   continuar usando Swing **dentro dele** (suas views), mas o contrato com o
   host é descritivo e independente de toolkit.

4. `PluginServices` mantém os getters tipados (sem `Session`): repositórios
   (`PluginSettingsRepository`, `AppSettingsRepository`), `UnitOfWork`,
   `EventBus`, `PluginScope` (sessão do plugin) e os serviços de
   domínio/aplicação. Nada é `null`.
   - Extensões de UI descritivas ganham `create()`/`dispose()` explícitos:
     default **stateless** (criar/descartar por navegação); estado que
     sobrevive à navegação fica no `PluginScope`, fechado no unload.

### 1.3 Injeção de dependência por annotations

5. Criar anotações em `nexusmod-api` (ou `nexusmod-bootstrap`):
   - `@Service` (marca um serviço da aplicação);
   - `@Inject` (campo/construtor a injetar);
   - `@Provides` (método de factory no composer).

6. `ApplicationComposer` (DI leve, sem framework externo ou com um container
   mínimo) monta o grafo no bootstrap e injeta nos controllers/use-cases.
   **Zero** estáticos globais e **zero** `getInstance()`.

7. O host passa a detectar extensões por **anotação** (`@Extension` do PF4J e
   `@OnInit`/`@OnChange`/`@OnHide`/`@OnDispose`); interfaces de marker são
   removidas.

### 1.4 Decorators padronizados

8. A cadeia de serviços públicos é montada por decorators, em ordem estável e
   testável:

   ```text
   Retrying → Logging → (serviço real)
   ```

   Aplicar a `PluginInstallService`, `PluginCatalogClient` e
   `PluginUpdateService`.

## 2. Atualizações nos plugins

### plugin-renda — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-renda`

- Organizar internamente em `domain` (entidades `Carteira`, `Ativo`, `Acao`),
  `application` (use-cases e port `CarteiraRepository`), `infrastructure`
  (repositório SQLite via `UnitOfWork`) e `presentation` (telas Swing do
  plugin).
- Registrar a tela com `ScreenDefinition` (não mais `MenuItem` com `Icon`).
- Controllers recebem `CarteiraRepository` e serviços por construtor
  (`@Inject`), sem estáticos.
- Migrar lifecycle para `@OnInit`/`@OnDispose`.

### plugin-icons — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-icons`

- Expor `IconCatalog` como contrato puro (sem Swing) se outros plugins
  consumirem ícones.
- Migrar `OsgiPlugin` para `configure(PluginServices)`; registrar ícones via
  contrato descritivo se necessário.

### plugin-teste — `/home/dsgiroto/Projetos/aiterminal/projetos/plugin-teste`

- Reescrever o showcase como **exemplo canônico** da nova API:
  - telas via `ScreenDefinition`;
  - painéis via `SidePanelDefinition`;
  - rodapé via `FooterActionDefinition`;
  - tema via `ThemeContributor` (sem Swing no contrato);
  - configurações via `SettingsContributor` (descrição, não `JPanel`);
  - lifecycle por anotações;
  - eventos via `EventBus.publish` + `@Observer`;
  - injeção por `@Inject`.
- Manter os testes de integração cobrindo os novos contratos.

### plugin-chat — fora de escopo

Não será alterado nem validado nesta refatoração (não usar `chat-ia`).

## 3. Compatibilidade e migração

- **Bump de versão**: `nexusmod-api` 1.0.0; `pf4j-common` 0.0.1 → 1.0.0
  (`@Deprecated`) re-exportando a API por 1 release.
- Guia de migração no [tutorial-desenvolvedor.md](../tutorial-desenvolvedor.md):
  - `load(CoreResourses)` → `configure(PluginServices)`;
  - `ControllerContent<T extends JPanel>` → `ScreenDefinition`;
  - `Session` → repositórios/`UnitOfWork`;
  - eventos por string → eventos tipados.
- Publicar as versões migradas dos 3 plugins em escopo no catálogo (GitHub
  Pages) e validar o fluxo de atualização automática.

## 4. Critérios de aceite

- [ ] `mvn clean install` verde com a nova topologia de módulos.
- [ ] `nexusmod-api` sem `import javax.swing` e sem `import java.sql`
      (`grep` limpo).
- [ ] Os 3 plugins em escopo compilam apenas contra `nexusmod-api`.
- [ ] Nenhum `getInstance()`, campo `static` mutável ou service locator na
      base.
- [ ] `ApplicationComposer` monta o grafo e o app inicia sem estáticos.
- [ ] Decorators aplicados e testados isoladamente (log/retry).
- [ ] App montada carrega os 3 plugins em escopo e executa o fluxo de
      instalar/atualizar/remover sem reiniciar.
- [ ] Após unload + `System.gc()`, o classloader do plugin é coletado
      (vazamento zero) — prepara o terreno para os testes da Fase 4.
- [ ] Commit local e comentado, somente com os testes verdes.

## 5. Riscos

- Quebra de binário é esperada: exige janela de migração e publicação
  coordenada dos plugins.
- Extrair Swing/JDBC da API pode gerar boilerplate de adaptação no host;
  manter conversores em `nexusmod-presentation`/`nexusmod-infrastructure`.
- O DI por annotations deve permanecer simples (sem mágica de classpath scan
  além do PF4J) para não reintroduzir acoplamento implícito.
