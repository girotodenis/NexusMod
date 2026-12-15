# Fase 03 — Painel de chat reutilizável no ui-core

## Objetivo
Disponibilizar um componente Swing de chat reutilizável, pronto para ser
embutido pelo plugin de IA, com atualização segura na EDT.

## Entrega
- Em `ui-core`:
  - `ChatPanel` + `ChatController`: histórico de mensagens, campo de entrada,
    enviar/cancelar, indicador de streaming e tratamento de erro;
  - renderização simples de markdown/código e cartões para chamadas de
    ferramenta (executando, aguardando aprovação, sucesso, falha);
  - integração com `ChatProvider`, `ChatToolRegistry` e diálogo de aprovação
    recebidos por injeção (sem singletons);
  - todas as mutações de UI agendadas para a EDT; trabalho pesado fora dela.
- Componente instanciável sem alterar menus ou telas existentes da aplicação.

## Fora de escopo
- Criar o plugin de IA, registrar menu ou configurar provider real.
- Ferramentas de workspace/build/instalação.

## Áreas previstas
`ui-core/.../chat` (novo pacote), reutilizando `TaskNotificationManager` se
necessário, e testes em `ui-core/src/test`.

## Plano de execução
1. Separar estado/controlador do painel para permitir teste sem janela.
2. Implementar renderização de mensagens e streaming na EDT.
3. Adicionar cartões de ferramenta, aprovação e cancelamento.
4. Adicionar teste manual mínimo em componente/demo isolado.

## Critérios de aceite
- Enviar mensagem com provider falso exibe resposta em streaming e libera a
  entrada ao final.
- Cancelar interrompe a geração e mantém o histórico consistente.
- Aprovação negada impede a execução da ferramenta e aparece no histórico.
- A janela principal continua funcionando sem qualquer alteração de menu.

## Testes obrigatórios
- JUnit (headless) para `ChatController`/modelo com provider falso.
- Verificação de que callbacks de UI rodam na EDT e não bloqueiam.
- Teste de cancelamento e de erro do provider.
- Roteiro manual curto para abrir o painel isolado quando houver display.

## Guardrails
- Sem estado global/singleton que impeça descarregar o plugin depois.
- Nenhum listener/thread vaza ao fechar o painel.
- Não modificar layout ou comportamento das telas existentes.
