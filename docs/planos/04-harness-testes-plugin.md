# Fase 04 — Harness de teste e auto-teste de plugins

## Objetivo
Permitir que a base teste automaticamente um plugin (jar ou já instalado) e
devolva um relatório estruturado que a IA possa interpretar.

## Entrega
- `PluginTestService` (base + implementação no `osgi`) e `PluginTestReport`
  com passos, duração, status e mensagens:
  - validar/inspectar o jar;
  - instalar e iniciar via `PluginInstallService` (ou verificar instância já
    instalada), conferindo estado `STARTED` e contribuições registradas;
  - executar self-tests opcionais via novo extension point `PluginSelfTest`
    (nome, execução, timeout) e coletar resultado;
  - capturar trecho de logs da execução;
  - ao final, limpar/desfazer o estado criado sem prejudicar plugins existentes.
- Serviço exposto em `CoreResourses` e executado apenas sob demanda.

## Fora de escopo
- Chat/LLM, geração de código e execução automática no startup.

## Áreas previstas
`pf4j-common/.../osgi` (extension point/relatório), `osgi/.../test` (serviço),
`CoreResourses`, testes em `osgi/src/test`.

## Plano de execução
1. Definir relatório, passos e extension point de self-test.
2. Implementar execução com timeout por passo e coleta de diagnóstico.
3. Implementar cleanup/restauração do estado anterior em caso de falha.
4. Integrar com `PluginInstallService` e expor em `CoreResourses`.

## Critérios de aceite
- Plugin válido gera relatório com todos os passos aprovados.
- Jar inválido, falha no `start()` e self-test falho geram relatório com o
  passo/causa específicos.
- Plugin anterior instalado permanece intacto após teste que falha.
- Teste de plugin já instalado não o desinstala ao final.

## Testes obrigatórios
- JUnit com jars de fixture: sucesso, descritor inválido, falha de start,
  dependência ausente.
- Self-test com sucesso, falha e timeout.
- Verificação de cleanup e preservação de plugin anterior.

## Guardrails
- Nenhuma execução automática no bootstrap.
- Limitar tempo e tamanho de saída dos testes.
- Não remover arquivos/plugins fora do escopo criado pela própria execução.
