# Sessão 06 — Combate, saque e vitória

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Fechar as regras de combate (modificações, repetição parcial de dados, cartas
de glória reativas, controle de NPC) e as regras de saque/sucessão/ouro
enterrado.

## Escopo

- **DR-02** — manobrabilidade (decisão S00; implementação aqui).
- **DR-06** — saque e navio do sucessor (decisão S00; implementação aqui).
- **DR-07** — ouro enterrado: gasto e exceções locais (decisão S00; implementação
  aqui).
- **IM-22** — ControleNpc: escolha digital, disputa e reconexão.
- **IM-23** — modificações de combate (`CASCO_REFORCADO`,
  `CANHOES_GIRATORIOS`, `ARMAS_DE_LONGO_ALCANCE`).
- **IM-24** — repetição parcial de dados na janela digital.
- **IM-25** — cartas de glória reativas específicas de combate.
- **IM-26** — saque: seleção item a item (domínio; UI em S07).
- **IM-27** — gasto do ouro enterrado.
- Partes de combate de **CM-09** (modificações) e **CM-10** (armas).

## Fora do escopo

- Catálogo/inventário de modificações e armas (S03).
- Efeitos individuais de glória fora de combate (S04).
- UI guiada/seleção item a item na interface (S07).
- Rede/sala (S07).

## Pré-requisitos e bloqueios

- **S00:** decisões DR-02, DR-04, DR-06, DR-07; conferência de conteúdo de
  CM-09/CM-10 (combate) e CM-08 (valores de saque).
- **S03:** catálogos de carga, modificações e armas.
- **S04:** catálogo de glória e janelas reativas (IM-16).
- **S05:** eventos/NPCs/mercantes (NPC em combate, pilha/retorno).

## Planos detalhados

### DR-02 — Manobrabilidade (implementação)

- **Fonte:** relatório §11;
  [regras-e-mecanicas.md](../plano-jogo/regras-e-mecanicas.md) §19;
  [01-analise-e-fontes.md](../plano-jogo/01-analise-e-fontes.md) item 4.
- **Estado atual:** diferença ≥ 2 usada como referência provisória para dado
  adicional.
- **Decisão:** confirmada na S00.
- **Plano:** alterar a constante/regra no único ponto de cálculo (`Combate`) e
  documentar; testes `CombateRegrasTest`/`CombateNavalTest` cobrindo o limiar.

### DR-06 — Saque e navio do sucessor (implementação)

- **Fonte:** relatório §12; regras §14/§15.
- **Estado atual:** `Saque` preserva oportunidade e aplica limites (capacidade,
  4 cartas de glória, 1 rumor, 1 arma/tipo, 1 especialista/tipo); sucessão usa
  escolha inicial anterior ou `definirNavioSucessao`.
- **Decisão:** confirmada na S00 (limites exatos de escolha/quantidade e momento
  de definir o navio do novo capitão).
- **Plano:** ajustar `Saque`/`Sucessao` e testes (`SaqueSucessaoTest`); registrar
  em regras.

### DR-07 — Ouro enterrado: gasto e exceções locais (implementação)

- **Fonte:** relatório §13; regras §16.
- **Estado atual:** gasto no porto de origem pode consumir ouro a bordo e saldo
  enterrado; fora do porto de origem só a bordo; `fonteOuro=ENTERRADO` opcional.
- **Decisão:** confirmada na S00 (limites por local/tipo e exceções locais).
- **Plano:** estender `OuroEnterrado`/`Partida` conforme decisão e cobrir com
  `VitoriaEncerramentoTest`.

### IM-22 — ControleNpc: escolha digital, disputa e reconexão

- **Fonte:** relatório §10/§11.
- **Estado:** `ControleNpc` designa outro jogador (não o oponente), valida
  escolhas, impede fuga quando NPC não tem menos canhões nem tripulação;
  controlador desconectado mantém decisão aguardando
  (`AGUARDANDO_CONTROLADOR`), sem bot/reatribuição.
- **Decisão necessária:** escolha digital do controlador, tratamento de disputa e
  reconexão em combate (decisão de produto, S00).
- **Plano:** definir fluxo na sala/turno; estender comandos de rede/UI; cobrir
  `ConsistenciaRedeFase14Test` com controlador e desconexão.

### IM-23 — Modificações de combate

- **Fonte:** relatório §11.
- **Estado:** `PUAS` implementada; `CASCO_REFORCADO`, `CANHOES_GIRATORIOS` e
  `ARMAS_DE_LONGO_ALCANCE` sem detalhamento confirmado.
- **Plano:** após confirmação (CM-09/DR), implementar efeitos nas janelas de
  combate e cobrir `CombateNavalTest`/`CombateRegrasTest`.

### IM-24 — Repetição parcial de dados

- **Fonte:** relatório §11.
- **Estado:** `ArmasEspeciais.repetirDados` existe; janela digital oferece
  repetir todos os dados.
- **Plano:** estender janela/UI para selecionar subconjunto de dados; cobrir
  domínio e painel (`AcoesPanelTest`/`ConsistenciaRedeFase14Test`).

### IM-25 — Cartas de glória reativas específicas de combate

- **Fonte:** relatório §11.
- **Estado:** dependem de conteúdo confirmado (CM-05) e janelas (IM-16).
- **Plano:** implementar por carta confirmada nas janelas
  `COMBATE_NAVAL`/`COMBATE_TRIPULACAO`/`ATAQUE_MERCANTE`; testes específicos.

### IM-26 — Saque: seleção item a item (domínio)

- **Fonte:** relatório §12/§14.
- **Estado:** `Partida.aplicarSaque`/`saquearTudo`/`capturarNavio` no domínio;
  UI tem `APLICAR_SAQUE` em `TUDO`/`CAPTURAR`/`NENHUM`.
- **Plano:** concluir/validar a seleção item a item no domínio com visão privada
  e limites; expor na UI em S07 (IM-32); cobrir rede/UI e testes de regressão.
- **Dependências:** DR-06, CM-08 (valores de saque).

### IM-27 — Gasto do ouro enterrado

- **Fonte:** relatório §13.
- **Estado:** gasto restrito ao porto de origem; `fonteOuro=ENTERRADO` opcional.
- **Plano:** após DR-07, ampliar locais/tipos e exceções locais; cobrir
  `VitoriaEncerramentoTest`; manter regra atual até decisão.

## Observações de CM-09/CM-10 para esta sessão

- **CM-09 (modificações):** implementar efeitos confirmados de
  `CASCO_REFORCADO`, `CANHOES_GIRATORIOS` e `ARMAS_DE_LONGO_ALCANCE` e manter
  `MODIFICACAO_PENDENTE` para carta sem classificação.
- **CM-10 (armas especiais):** implementar os efeitos individuais confirmados nas
  janelas de combate; manter a arma genérica apenas com a conversão
  falha→sucesso do ataque mercante.

## Critérios de pronto da sessão

- [ ] DR-02, DR-06 e DR-07 aplicados e documentados, com testes verdes.
- [ ] IM-22..IM-25 implementados conforme conteúdo/decisões confirmados.
- [ ] IM-26 validado no domínio com testes de saque/captura.
- [ ] IM-27 ampliado conforme DR-07 (ou bloqueio registrado).
- [ ] `mvn -pl plugin-mermar test` verde (incluindo `CombateNavalTest`,
      `CombateRegrasTest`, `SaqueSucessaoTest`, `VitoriaEncerramentoTest`).

## Encerramento da sessão (obrigatório)

1. **Testar:** `mvn -pl plugin-mermar test`.
2. **Revisar:** `git status` e `git diff`; sem artefatos de build/logs/banco.
3. **Commit local:** adicionar os arquivos da sessão e criar commit local
   (`feat(plugin-mermar): ...`). Nunca executar `git push`.
4. **Registrar bloqueios:** anotar no relatório o que continuar pendente de
   conteúdo/decisão.
