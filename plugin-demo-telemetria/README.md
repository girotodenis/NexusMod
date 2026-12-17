# Plugin Demo Telemetria

Plugin de demonstração das capacidades de telemetria do NexusMod.

## O que demonstra

- Consumo de sinais do host via `TelemetryExporterProvider` / `TelemetryExporter`:
  - snapshots de métricas (`MetricsSnapshot`) assinados em lotes;
  - registros de auditoria (`AuditRecord`) assinados em lotes.
- Produção de telemetria própria via `PluginServices.telemetry()`:
  - contador (`operacoes`), timer (`trabalho`), gauge (`eventos.recebidos`);
  - auditoria na categoria `DEMO_TELEMETRIA`.
- Persistência pelo plugin consumidor em `logs/demo-telemetria-export.log`.
- Tela **Demos → Demo Telemetria** com dados recebidos e botões para produzir
  contador, timer e auditoria manual.

## Compilar e instalar

```bash
cd plugin-demo-telemetria
mvn -DskipTests package
cp target/plugin-demo-telemetria-1.0.0.jar ../dist/target/NexusMod-app/plugins/
```

O host detecta o JAR em até ~2 segundos. Os snapshots de métricas seguem o
intervalo configurado (`telemetry.metrics.intervalSeconds`, padrão 30 s) em
**Configurações → Telemetria**.
