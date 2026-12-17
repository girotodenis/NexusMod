---
name: nexusmod-telemetria-auditoria
description: >
  Usar quando o plugin precisar CONSUMIR sinais do host (métricas/auditoria) via
  TelemetryExporterProvider/TelemetryExporter, ou PRODUZIR métricas/auditoria
  via PluginServices.telemetry() (imperativo ou declarativo com @Telemetria/
  @Auditoria/@AuditoriaInput). A base nunca persiste nem envia os dados.
---

# Telemetria e auditoria

O host produz e distribui sinais (métricas e auditoria) por um **hub
assíncrono** com fila limitada, redação e quotas. Plugins **consomem** por
`TelemetryExporterProvider` e **produzem** por `services.telemetry()`. A
persistência/exportação é responsabilidade do **plugin consumidor** — o núcleo
não grava em SQLite nem envia à rede.

> Referência: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seção 6.4.1; [plano-telemetria-auditoria.md](../../../docs/plano-telemetria-auditoria.md);
> exemplos completos em
> [plugin-demo-telemetria](../../../plugin-demo-telemetria/README.md) e
> [plugin-demo-auditoria](../../../plugin-demo-auditoria/README.md).

## 1. Consumir sinais do host

Implemente `TelemetryExporterProvider` (PF4J `ExtensionPoint`) como `@Extension`.
O host registra o exportador no load e o remove com `flush()`/`close()` no
unload; `subscription()` é lida no registro.

```java
package com.exemplo.nexusmod.meu;

import java.util.List;
import java.util.Set;

import org.pf4j.Extension;

import com.dsg.nexusmod.telemetry.AuditRecord;
import com.dsg.nexusmod.telemetry.MetricsSnapshot;
import com.dsg.nexusmod.telemetry.Severity;
import com.dsg.nexusmod.telemetry.TelemetryExporter;
import com.dsg.nexusmod.telemetry.TelemetryExporterProvider;
import com.dsg.nexusmod.telemetry.TelemetryKind;
import com.dsg.nexusmod.telemetry.TelemetrySubscription;

@Extension
public class MeuExportadorProvider implements TelemetryExporterProvider {

	private final MeuExportador exportador = new MeuExportador();

	@Override
	public TelemetryExporter exporter() {
		return exportador;
	}
}

final class MeuExportador implements TelemetryExporter {

	@Override
	public TelemetrySubscription subscription() {
		return new TelemetrySubscription(
				Set.of(TelemetryKind.AUDIT, TelemetryKind.METRICS), // espécies
				Set.of("PLUGIN", "SETTINGS"),                        // allowlist de categorias
				null,                                                // filtro por plugin (null = todos)
				Severity.INFO,                                       // severidade mínima
				100,                                                 // maxBatchSize
				500);                                                // maxBatchDelayMillis
	}

	@Override
	public void onAudit(List<AuditRecord> batch) {
		// nunca bloqueie: grave/exporte em buffer próprio ou thread de fundo
	}

	@Override
	public void onMetrics(MetricsSnapshot snapshot) {
		// snapshot contém JVM, processo, plugins, counters, timers e gauges
	}

	@Override
	public void flush() {
	}

	@Override
	public void close() {
	}
}
```

Detalhes da assinatura (`TelemetrySubscription`):

- `kinds` vazio = todas as espécies; `categories` vazio = todas as categorias;
  `pluginFilter` null/em branco = todos.
- Valores de lote inválidos caem em padrões seguros (`DEFAULT_MAX_BATCH_SIZE=100`,
  `DEFAULT_MAX_BATCH_DELAY_MILLIS=500`; máximo defensivo 10 000 / 60 000 ms).
- Os callbacks rodam **fora da thread produtora** e não devem bloquear. O host
  mede latência, isola exceções e põe o exportador em quarentena após falhas
  consecutivas.

## 2. Produzir (imperativo) — `services.telemetry()`

```java
TelemetryPort telemetry = services.telemetry();

telemetry.counter("operacoes", Map.of("operation", "sync")).increment();

Timer timer = telemetry.timer("sync.duration");
timer.record(() -> executarSync());

Gauge gauge = telemetry.gauge("fila.pendentes", () -> fila.size());
// gauge.close() remove o gauge

telemetry.audit(AuditRecord.of(
		System.currentTimeMillis(),
		"plugin",
		services.scope().session().pluginId(),
		"MEU_PLUGIN",
		"SYNC",
		Outcome.SUCCESS,
		Severity.INFO,
		"sincronização concluída"));
```

- **Nomes normalizados** para `plugin.<pluginId>.<nome>`; usar namespace de outro
  plugin resulta em no-op. Tags aceitas: prefixos `plugin.`, `operation.`,
  `source.`, `error.`, `result.`, `host.`, `telemetry.` ou chaves simples
  (`operation`, `result`, `status`).
- **Nenhum método lança exceção**: quota excedida, tags inválidas e payloads
  grandes são descartados/limitados e contabilizados no hub.
- `AuditRecord.of(...)` preenche opcionais; use o construtor completo
  (`AuditRecord(...)`) quando precisar de `targetType`/`targetId`/`metadata`
  (veja `AuditRecord` em `nexusmod-api`). Dados sensíveis nos metadados chegam
  **redigidos** ao consumidor (senhas/tokens mascarados pelo hub).

## 3. Produção declarativa (`@Telemetria` / `@Auditoria` / `@AuditoriaInput`)

Declare uma interface, anote a implementação e envolva com
`services.telemetry().envolver(...)`:

```java
public interface InvestimentoOperacoes {
	Investimento salvar(Investimento investimento);
}

public class InvestimentoService implements InvestimentoOperacoes {
	@Override
	@Telemetria(value = "investimento", operacao = "salvar") // ou @Telemetria("investimento")
	@Auditoria(value = "salvarInvestimento", categoria = "MEU_PLUGIN")
	public Investimento salvar(@AuditoriaInput Investimento investimento) {
		/* ... */
	}
}

InvestimentoOperacoes servico = services.telemetry().envolver(
		InvestimentoOperacoes.class,
		new InvestimentoService(/* deps */),
		"MEU_PLUGIN"); // categoria padrão quando @Auditoria não informa
```

- `@Telemetria(value, operacao)` mede `<recurso>.operacao` e conta
  sucesso/falha em `<recurso>.operacoes` (operação padrão = nome do método).
- `@Auditoria(value, categoria, alvoTipo, mensagem, desfecho, gravidade,
  desfechoFalha, ...)` registra o desfecho/severidade de sucesso e falha, inclui
  parâmetros `@AuditoriaInput` e o retorno em `metadata.resultado`, e usa o `id`
  do resultado como alvo.
- No `pom.xml` do plugin, habilite `<parameters>true</parameters>` no
  `maven-compiler-plugin` para preservar nomes de parâmetros `@AuditoriaInput`
  sem chave explícita.

## 4. Configuração do hub (namespace `system`)

Chaves: `telemetry.enabled`, `telemetry.metrics.intervalSeconds` (padrão 30),
`telemetry.metrics.sources`, `telemetry.audit.categories`,
`telemetry.exporters.enabled`, `telemetry.queue.maxRecords`,
`telemetry.message.maxLength`, `telemetry.metadata.maxBytes`,
`telemetry.plugin.eventsPerSecond`, `telemetry.closeTimeoutMillis`. A seção
**Configurações → Telemetria** expõe `enabled`, intervalo e exportadores.

## Verificação

1. Compile, instale e abra o app.
2. Abra o painel de observabilidade (ícone de ferramentas no rodapé) e confirme
   o exportador ativo, publicados/descartados/falhas.
3. Produza sinais (botões de teste) e confirme o recebimento no exportador e a
   redação de dados sensíveis.

## Armadilhas comuns

- Bloquear `onAudit`/`onMetrics` (gravação síncrona pesada) — use buffer/thread.
- Esquecer `flush()`/`close()` liberando recursos do exportador.
- Assumir que telemetria é persistida pela base — não é; grave você mesmo.
- Usar categoria/namespace de outro plugin na produção — vira no-op.
- `@AuditoriaInput` sem `<parameters>true</parameters>`: nomes de parâmetros
  podem vir como `arg0` em runtime.
