# Fase 02 — Contratos de chat e ferramentas

## Objetivo
Definir na base os contratos neutros de conversa, streaming, ferramentas e
aprovação, sem acoplar a um provedor de LLM nem à UI.

## Entrega
- Em `pf4j-common`:
  - `ChatMessage`/`ChatRole`, histórico de conversa e eventos de streaming;
  - `ChatProvider` (enviar mensagens, streaming e cancelamento);
  - `ChatTool` como extension point (nome único, descrição, schema simples dos
    argumentos, execução com contexto e timeout);
  - `ToolCall`/`ToolResult` tipados (sucesso, erro, saída truncada);
  - `ChatToolRegistry` para registrar/descobrir ferramentas por nome;
  - contrato de aprovação (`ToolApprovalHandler`/decisão) para operações
    sensíveis.
- Serviços acessíveis por `CoreResourses` (getters opcionais).

## Fora de escopo
- Implementação de provedor HTTP/OpenAI, chaves de API e UI Swing.
- Ferramentas concretas de geração/instalação.

## Áreas previstas
`pf4j-common/.../chat` (novo pacote), `CoreResourses`, testes em
`osgi/src/test` ou módulo de teste da base.

## Plano de execução
1. Modelar mensagens, papéis e pedido de cancelamento.
2. Definir `ChatProvider` com streaming incremental e erro tipado.
3. Definir `ChatTool`, registro, validação de argumentos e execução isolada.
4. Definir o gancho de aprovação e documentar que execução ocorre fora da EDT.

## Critérios de aceite
- Um provider falso percorre uma conversa com streaming e cancelamento.
- Ferramenta registrada é localizada pelo nome, recebe argumentos e devolve
  `ToolResult`; nomes duplicados são rejeitados.
- Exceção/timeout de ferramenta vira erro estruturado, sem derrubar a sessão.
- `pf4j-common` continua sem dependências de UI, HTTP ou cliente de LLM.

## Testes obrigatórios
- JUnit com provider falso (streaming, cancelamento, erro).
- Registro de ferramentas: duplicidade, argumento inválido, timeout, exceção.
- Fluxo de aprovação: permitido, negado e cancelado.

## Guardrails
- Apenas classes/contratos novos; não alterar construtores existentes.
- Nenhuma chamada de rede ou thread daemon persistente nos testes.
- Compatibilidade total com plugins atuais que não usam os novos contratos.
