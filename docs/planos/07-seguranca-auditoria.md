# Fase 07 — Segredos, permissões, aprovação e auditoria

## Objetivo
Endurecer o fluxo de geração/instalação por IA para uso real: proteger chaves,
limitar permissões e registrar o que foi feito.

## Entrega
- `SecretStore` para chaves de API (preferência por credential store do SO,
  fallback local protegido), migrando a chave do `SettingsService` sem logs.
- `ToolPermissionPolicy` centralizável: escrita apenas em
  `HostEnvironment.getStagingDir()`, instalação apenas via serviço base,
  comandos externos permitidos somente no executor de build, bloqueio de
  caminhos absolutos/`..`/symlink para fora do workspace.
- Fluxo de aprovação reforçado no chat (detalhes da operação, tempo limite,
  negar por padrão para operações destrutivas).
- Auditoria estruturada (prompt resumido, ferramenta, argumentos sensíveis
  redigidos, resultado, duração, plugin/versão, sucesso/falha) com retenção e
  consulta pela tela de logs/settings.
- Limites configuráveis: tamanho de arquivo/resposta, número de iterações,
  timeout de build/teste e truncamento de saída.

## Fora de escopo
- Assinatura criptográfica de jars, sandbox de JVM separado ou controle de
  acesso por usuário do SO.

## Áreas previstas
`pf4j-common/.../security` (contratos), implementação no `osgi`/`plugin-ia`,
`SettingsContributor` do plugin-ia e testes nos respectivos módulos.

## Plano de execução
1. Criar `SecretStore` e migrar leitura/gravação da chave.
2. Centralizar validação de caminhos/permissões antes das ferramentas.
3. Persistir auditoria redigida e expor consulta básica.
4. Cobrir com testes de negação, vazamento e limites.

## Critérios de aceite
- Chave configurada não aparece em log, chat, auditoria ou exceção.
- Tentativas de escrita/leitura fora do workspace são negadas antes de tocar o
  sistema de arquivos.
- Aprovação negada ou expirada gera registro de auditoria e nenhum efeito.
- Auditoria permite reconstruir uma operação de geração/instalação bem-sucedida
  e uma falha com rollback.

## Testes obrigatórios
- JUnit para `SecretStore` e redação de segredos.
- Política: caminhos válidos/inválidos, traversal, symlink, comando não
  permitido, operação destrutiva sem aprovação.
- Auditoria: eventos gravados, limitação de tamanho e falha de escrita não
  derruba a aplicação.

## Guardrails
- Configuração ausente mantém comportamento atual (sem quebrar settings).
- Auditoria nunca impede a inicialização; erros de I/O são tolerados/logados.
- Aprovações e diálogos sempre na EDT; operações continuam fora dela.
