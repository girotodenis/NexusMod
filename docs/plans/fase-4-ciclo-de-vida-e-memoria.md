# Fase 4 — Ciclo de vida e memória (hardening)

> Risco: **médio**. Não muda contratos públicos; adiciona testes, probes e
> documentação. Pré-requisito: Fases 1–3 concluídas. Escopo: branch `main`;
> `plugin-chat` e `chat-ia` estão fora de escopo.

## Objetivo

Garantir que as Fases 1–3 entreguem o comportamento desejado de ciclo de vida:

- **stateless por padrão** — UI criada sob demanda e descartada ao esconder;
- **sessão por plugin (`PluginScope`)** — estado que vive enquanto o plugin for
  útil e é fechado no unload;
- **zero vazamento** de memória e de classloader em ciclos de instalação,
  atualização, rollback e remoção.

## 1. Testes de vazamento e ciclo de vida

1. **Vazamento de classloader**: teste que instala um plugin, abre suas telas
   e painéis, desinstala, força `System.gc()` e verifica (via `WeakReference`
   ao `ClassLoader` do plugin; heap dump/MAT como diagnóstico local) que o
   classloader foi coletado.
   - Pré-condição: nenhum `static` no plugin apontando para o host nem para as
     próprias extensões; host sem referências após `unload`.
2. **Ciclos de hot reload**: executa N vezes
   `instalar → abrir tela/painel → atualizar versão → rollback → desinstalar`,
   medindo memória retida a cada ciclo (sem crescimento monotônico).
3. **Contributors e listeners**: após unload, `SettingsService` e
   `ThemeRegistry` não contêm contributors do plugin removido; `EventBus` não
   dispara para `@Observer` de plugin removido.
4. **Hooks idempotentes**: chamar `OnHide`/`OnDispose`/`stop`/`dispose` duas
   vezes seguidas não lança exceção nem duplica efeito.
5. **EDT**: criação/dispose de componentes Swing ocorre na EDT; nenhum
   listener fica registrado após `dispose` (probe de contagem de listeners).
6. **Side panels**: painel `DOCKED` sobrevive à navegação (por design);
   `OVERLAY` é descartado ao fechar; ambos são descartados no unload.

## 2. Ferramentas de apoio (na base)

7. `PluginLifecycleProbe` (test helper): instrumenta `load`/`start`/`stop`/
   `dispose` de um plugin fictício e contabiliza chamadas — usado nos testes
   acima.
8. `MemoryProbe`/fixture de plugin: plugin de teste com telas, painéis,
   contributors e listeners que permite forçar e medir retenção.
9. Documentar o modelo em [tutorial-desenvolvedor.md](../tutorial-desenvolvedor.md):
   - regra geral: UI criada sob demanda e descartada no hide/dispose;
   - `PluginScope` para estado que vive enquanto o plugin for útil;
   - lista do que o plugin deve liberar em `dispose()`.

## 3. Atualizações nos plugins

- **plugin-renda / plugin-teste / plugin-icons**: ajustar **apenas se** os
  testes da Fase 4 apontarem retenção (ex.: listeners não removidos, estáticos
  remanescentes, contribuições sem `unregister`). Sem mudanças preventivas.
- **plugin-chat**: fora de escopo (não usar `chat-ia`).

## 4. Critérios de aceite

- [ ] Teste de classloader: `WeakReference` ao classloader é coletado após
      `unload` + `System.gc()`.
- [ ] Ciclo de hot reload (N=10) sem crescimento monotônico de memória retida.
- [ ] `SettingsService`/`ThemeRegistry`/`EventBus` sem resíduos do plugin
      removido.
- [ ] Hooks idempotentes e regras de EDT verificados por teste.
- [ ] Documentação do modelo de ciclo de vida publicada.
- [ ] Commit local e comentado, somente com os testes verdes.

## 5. Riscos

- Testes de GC são naturalmente flaky em CI: usar `System.gc()` com
  `-XX:+UseG1GC`, asserções por `WeakReference` e tolerância a retries; heap
  dump/MAT apenas como diagnóstico local.
- A Fase 4 pode encontrar vazamentos que exijam uma rodada extra de correções
  nos plugins — planejar tempo para isso.
