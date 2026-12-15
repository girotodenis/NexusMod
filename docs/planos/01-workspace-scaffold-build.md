# Fase 01 — Workspace, scaffold e build de plugins

## Objetivo
Permitir que a base prepare um projeto de plugin a partir de um template
mínimo e gere um jar compilado, com resultado tipado e diagnóstico — sem UI nem
LLM.

## Entrega
- API `PluginWorkspaceService` no `pf4j-common` e implementação no módulo `osgi`:
  - criar/abrir workspace de plugin em `HostEnvironment.getStagingDir()`;
  - gravar e listar arquivos com caminhos relativos validados (sem `..`/absoluto);
  - aplicar template de plugin válido (pom, `plugin.properties`, activator
    `extends Plugin`, descritor mínimo);
  - compilar via executor de build configurável (Maven do sistema) capturando
    `exitCode`, saída e erro;
  - localizar o jar gerado e validá-lo com `PluginInstallService.inspect`.
- `PluginBuildResult` tipado (`success`, `jarPath`, `exitCode`, `output`,
  `errorCode`) e `PluginWorkspaceService` exposto em `CoreResourses` (getter
  opcional, tolerante a `null`).

## Fora de escopo
- Instalar automaticamente o jar gerado.
- Interface de chat, chamadas a LLM e ferramentas do agente.

## Áreas previstas
`pf4j-common/.../osgi` (contratos), `osgi/.../workspace` (implementação),
`CoreResourses`, `Main`, testes em `osgi/src/test`.

## Plano de execução
1. Definir contratos e resultado tipado do build/workspace.
2. Criar layout de workspace e template mínimo compilável.
3. Implementar build com timeout e captura de saída; validar jar via `inspect`.
4. Injetar o serviço no bootstrap e expor em `CoreResourses`.

## Critérios de aceite
- Criar projeto a partir do template gera estrutura e `plugin.properties` válidos.
- Build com sucesso retorna `jarPath` existente e `inspect` válido.
- Build com falha retorna `errorCode` e saída legível, sem instalar nada.
- Caminhos fora do workspace são rejeitados.

## Testes obrigatórios
- JUnit com diretório temporário: scaffold, leitura/escrita, sanitização de caminho.
- Build runner falso para sucesso/falha/timeout (sem exigir Maven nem rede).
- Teste de integração opcional marcado para compilar o template quando o
  toolchain estiver disponível.

## Guardrails
- Nenhuma alteração no fluxo de inicialização além de injetar o serviço.
- Não executar instalação/desinstalação nesta fase.
- Comandos de build limitados ao workspace e com timeout.
