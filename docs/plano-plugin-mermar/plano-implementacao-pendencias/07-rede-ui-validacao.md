# Sessão 07 — Rede, UI e validação

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Fechar o produto: remover o perfil provisório quando os catálogos confirmados
estiverem prontos, concluir as pendências de sala/rede, a UI guiada e a
validação manual em dois dispositivos.

## Escopo

- **IM-03** — remover perfil provisório (`P01..P16`, 2/2/2/2).
- **IM-28** — descoberta automática de sala.
- **IM-29** — perda definitiva do anfitrião (migração).
- **IM-30** — abandono permanente de jogador.
- **IM-31** — persistência de sessão em disco.
- **IM-32** — UI: seleção guiada de alvos/armas/especialistas/saque.
- **IM-26 (UI)** — expor seleção item a item de saque no `AcoesPanel`.
- **IM-33** — validação manual em dois dispositivos físicos.
- **CM-14 (revisão final)** — checklist de direitos antes da distribuição.
- Atualização de `README.md`/relatórios de validação.

## Fora do escopo

- Implementação de regras de jogo (sessões 02–06).
- Novos catálogos oficiais que ainda não existam.

## Pré-requisitos e bloqueios

- **S00:** DR-03 (quantidade de jogadores) e decisões de produto para IM-28..
  IM-31; CM-14.
- **S02..S06:** catálogos e regras implementados para remover o perfil provisório
  e validar a partida completa.
- **S08 (recomendado antes desta sessão):** sala de rede local em menu e tela
  separados; a UI guiada e a validação final devem considerar a nova tela.
- **IM-33:** duas máquinas físicas na mesma rede local (validação externa).

## Planos detalhados

### IM-03 — Remover perfil provisório

- **Fonte:** relatório §04/§14 e atualização pós-fase 14.
- **Estado:** `Catalogo.carregarProvisorio()` atribui `P01..P16` e 2/2/2/2 aos
  capitães placeholder; catálogo oficial continua `conteudoCompleto()==false`.
- **Plano:** substituir gradativamente por `Catalogo.carregar()` quando CM-01 e
  CM-02 estiverem confirmados; usar perfil provisório apenas em
  `JogabilidadePlaceholderRedeTest`; atualizar UI/README.
- **Aceite:** partida padrão usa catálogo confirmado; perfil provisório não é
  usado silenciosamente.

### IM-28 — Descoberta automática de sala

- **Fonte:** relatório §03.
- **Estado:** conexão por endereço/porta; descoberta automática não decidida.
- **Decisão necessária:** método/tecnologia de descoberta (ou manter manual).
- **Plano:** se aprovada, definir protocolo na rede local e testes com
  `ServerSocket`/`Socket`; manter conexão manual como fallback documentado.

### IM-29 — Perda definitiva do anfitrião

- **Fonte:** relatório §03/§14.
- **Estado:** servidor é o anfitrião; clientes detectam desconexão e não
  reconectam; sem migração/persistência.
- **Decisão necessária:** política de migração/recuperação.
- **Plano:** após decisão, implementar eleição/migração ou declarar limitação
  definitiva; cobrir `ConsistenciaRedeFase14Test`.

### IM-30 — Abandono permanente de jogador

- **Fonte:** relatório §03/§14.
- **Estado:** após início, jogador permanece como desconectado; turnos/decisões
  aguardam; mesma identidade/token retoma; abandono permanente não decidido.
- **Decisão necessária:** expulsão, substituição ou encerramento.
- **Plano:** após decisão, implementar e testar; até lá, documentar limitação.

### IM-31 — Persistência de sessão em disco

- **Fonte:** relatório §03/§14.
- **Estado:** reconexão preserva identidade/token/sequências na mesma instância;
  reiniciar perde a sessão.
- **Decisão necessária:** necessidade/tecnologia de armazenamento.
- **Plano:** se aprovada, serializar estado canônico e decisões pendentes sem
  segredos alheios; testes de retomada após reinício.

### IM-32 — UI: seleção guiada

- **Fonte:** relatório §14.
- **Estado:** `AcoesPanel` cobre abas Turno/Porto/Decisão/Saque; seleção item a
  item de saque apenas no domínio; seleção guiada de alvos/armas/especialistas
  pendente.
- **Plano:** ampliar `AcoesPanel`/`MermarTelaController` para seleção de alvos,
  armas e especialistas, reutilizando decisões pendentes da visão privada;
  cobrir com `AcoesPanelTest` e teste de rede.
- **Também:** expor a seleção item a item de saque (IM-26) conectada ao domínio
  da sessão 06.

### IM-33 — Validação manual em dois dispositivos físicos

- **Fonte:** relatório §14.
- **Estado:** testes com sockets reais passaram; não houve segundo dispositivo
  físico.
- **Plano:** preparar checklist de partida completa (sala → preparação →
  rodadas → combate/evento → vitória), executar em duas máquinas na mesma rede e
  anexar evidência ao relatório de validação; registrar limitações reais.
- **Aceite:** checklist assinado/evidência anexada e limitações registradas no
  [relatório de validação](../relatorio-validacao-fase-14.md) ou novo relatório.

### CM-14 — Revisão final de direitos

- **Plano:** revisar o checklist de direitos (S00), conferir `README.md` e
  inspecionar o JAR (`jar tf`) para garantir que só há conteúdo autorizado ou
  próprio; nenhum PDF/ilustração embutido.
- **Aceite:** checklist atualizado e anexado; JAR inspecionado.

## Critérios de pronto da sessão

- [ ] IM-03: partida padrão usa `Catalogo.carregar()` e não há perfil provisório
      silencioso.
- [ ] IM-28..IM-31 concluídos conforme decisões ou formalmente documentados
      como limitação.
- [ ] IM-32 e IM-26(UI) funcionando com testes de UI/rede.
- [ ] IM-33 executado com evidência anexada (ou bloqueio externo registrado).
- [ ] README e relatórios atualizados; CM-14 revisado.
- [ ] `mvn -pl plugin-mermar test` e build completo verdes.

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test` e `mvn clean install` para validação
   completa/empacotamento.
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...` ou `docs(plugin-mermar): ...`). Nunca executar
   `git push`.
4. **Registrar bloqueios:** anotar no relatório o que dependeu de ambiente
   externo ou decisão de produto.
