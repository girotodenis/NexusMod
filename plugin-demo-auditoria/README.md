# Plugin Demo Auditoria

Plugin de demonstração das capacidades de auditoria do NexusMod.

## O que demonstra

- Consumo filtrado de auditoria via `TelemetryExporterProvider` / `TelemetryExporter`:
  - assinatura apenas de `TelemetryKind.AUDIT`;
  - allowlist de categorias (`PLUGIN`, `PLUGIN_LIFECYCLE`, `SETTINGS`, `UPDATE`,
    `APP`, `DEMO_AUDITORIA`, `DEMO_TELEMETRIA`, `RENDA`, `NEGOCIO`);
  - lotes assíncronos com atraso e tamanho definidos na assinatura.
- Persistência pelo plugin consumidor em JSON Lines (`logs/demo-auditoria.jsonl`).
- Produção de eventos próprios via `PluginServices.telemetry()` com
  `Outcome`, `Severity`, metadados e correlação atribuída pelo host.
- Redação pelo hub: o botão **Emitir DENIED com dados sensíveis** envia
  `password` e URL com credenciais/token; o registro recebido chega mascarado
  (`***`) e sem query string/userinfo.
- Tela **Demos → Demo Auditoria** com tabela ao vivo dos registros recebidos.

## Compilar e instalar

```bash
cd plugin-demo-auditoria
mvn -DskipTests package
cp target/plugin-demo-auditoria-1.0.0.jar ../dist/target/NexusMod-app/plugins/
```

O host detecta o JAR em até ~2 segundos.
