# 04 — Rumor

> **Status:** base provisória implementada (Fases A e B parciais). As 25
> cartas continuam `data-placeholder="true"` e sem efeito confirmado; a
> investigação aceita rumores com dados estruturados mínimos e aplica os
> efeitos `O_COVARDE`, `POSTO_COMERCIAL_HOLANDES`, `LAS_TRES_TORRES`,
> `PERDIDO_NO_MAR`, `CASAMENTO`, `ABANDONADO`, `VISITA_AO_MARQUES` e
> `GRANDE_SUPRIMENTO`. Códigos ainda não implementados retornam
> `EFEITO_NAO_IMPLEMENTADO` antes de rolar; carta sem ação/local/perícia ou sem
> metadados mínimos do efeito continua em `EFEITO_PLACEHOLDER`.

## Objetivo

Permitir obter, investigar e resolver os 25 rumores do catálogo oficial aplicando
os efeitos individuais e opções já descritos nos metadados.

## Estado atual verificado

- `cartas.xml`: 25 cartas `RUMOR`, todas `data-placeholder="true"`.
- Cobertura de metadados:
  - `efeito` em 25/25 (24 códigos únicos);
  - `local` em 21/25, `acao` em 21/25, `pericia` em 24/25,
    `recompensa-ouro` em 7/25;
  - opções como `opcao-1`, `opcao-2`, `adversario-tripulacao`,
    `adversario-lideranca`, `recompensa-carga` e outros parâmetros em `meta`.
- `Rumor` já expõe local, ação, perícia, recompensa, flags de revelação e
  mantenção na visão privada.
- `Partida.executarRumorPorto` compra o rumor por 2 ouros e testa Influência;
  `executarInvestigarRumorPorto` e `executarInvestigacaoRumorNoMar` investigam.
- `Partida.validarRumorInvestigavel` bloqueia quando
  `rumor.placeholder() || !rumor.efeitoConfirmado() || rumor.acao() == null
  || rumor.pericia() == null`.
- `resolverInvestigacaoRumor` já trata sucesso/falha genéricos: descarte,
  recompensa em ouro, manutenção visível, glória pública e mensagens privadas.
  Ele **não** aplica os códigos de efeito/opções individuais nem combates.
- Testes: `RumorTest`, `CatalogoSessao04Test`, `RastreioMercanteTest` (fluxos
  relacionados).

## Decisões provisórias aplicadas

- **Prontidão:** `Rumor.efeitoProvisorioAplicavel()`/`motivoPlaceholder()`
  exigem código de efeito, ação, local e perícia; para efeitos implementados,
  também os metadados mínimos (`opcao-1`/`opcao-2` em `O_COVARDE` e
  `LAS_TRES_TORRES`, `recompensa-ouro` + `recompensa-carga` em
  `POSTO_COMERCIAL_HOLANDES`, `recompensa-ouro` em `PERDIDO_NO_MAR`,
  `bonus-ouro` em `CASAMENTO` e `custo-por-carta` em `GRANDE_SUPRIMENTO`).
  21 das 25 cartas oficiais ficam com metadados provisórios; R19/R20/R21/R25
  permanecem bloqueados por ausência de ação/local (e/ou perícia).
- **Validação antes da rolagem:** `validarRumorInvestigavel` aplica
  `EFEITO_PLACEHOLDER` para dados insuficientes e `EFEITO_NAO_IMPLEMENTADO`
  para código fora do resolvedor antes de executar o teste, sem consumir ação,
  ouro ou efeitos pela metade.
- **Fluxo comum:** `resolverInvestigacaoRumor` mantém teste, revelação,
  descarte/manutenção, ouro fixo (`recompensa-ouro`), glória e mensagens
  genéricas; o efeito individual roda apenas no sucesso, em
  `aplicarEfeitoRumor` (`ResultadoEfeitoRumor`), sem repetir rolagens.
- **O covarde (`O_COVARDE`, Fase B):** escolha privada via `JanelaSuspensao`
  com as opções transcritas (`opcao-1`/`opcao-2`). Opção 1 concede 5 ouros e
  até 4 cargas do baralho; opção 2 concede 10 ouros adicionais e duas
  recompensas inglesas.
- **Posto comercial holandês (`POSTO_COMERCIAL_HOLANDES`, Fase A):** concede os
  10 ouros fixos, repara gratuitamente os locais do navio exceto tripulação,
  entrega até 5 cargas do baralho e adiciona uma recompensa holandesa.
- **Las Tres Torres (`LAS_TRES_TORRES`, Fase B):** abre escolha entre 15 ouros
  + recompensa espanhola ou 5 ouros + um novo rumor secreto; a segunda opção
  só é oferecida sem recompensa espanhola (verificação antes da escolha). Sem
  escolha disponível, a opção 1 é aplicada diretamente.
- **Perdido no mar (`PERDIDO_NO_MAR`, Fase A):** concede os 10 ouros fixos e
  zera todas as recompensas holandesas existentes.
- **Casamento (`CASAMENTO`, Fase A):** registra bônus de venda no turno por
  carta vendida em Nassau (`bonus-ouro`), exceto a mercadoria `excecao`
  (`madeira`); o bônus é aplicado em `executarVendaPorto` e expira no fim do
  turno.
- **Abandonado (`ABANDONADO`, Fase A):** a carta permanece visível; em Havana,
  recrutamento e obtenção de rumores são gratuitos, dispensam teste e a entrada
  no porto ignora restrições por recompensa/guerra.
- **Visita ao marquês (`VISITA_AO_MARQUES`, Fase A):** mantido visível; em
  portos franceses dispensa o teste de Influência para reivindicar missão e
  obter rumor, preservando os custos.
- **Grande suprimento (`GRANDE_SUPRIMENTO`, Fase A):** registra no turno a
  compra em St. Maarten por `custo-por-carta` (1 ouro) por carta, aplicada em
  `executarCompraPorto` e expirada no fim do turno.
- **Genérico de fixture:** `RUMOR_PADRAO` e `RUMOR_TESTE` seguem aceitos sem
  efeito individual, preservando os testes existentes.
- **Bloqueios/códigos restantes:** os demais códigos (`ILHA_DO_TESOURO`,
  `O_NAVIO_DE_ESCRAVOS`, `MUITAS_BRUXAS`, `NOBRES_ESPANHOIS`, `CORES_FALSAS`,
  `NAVIOS_BARATOS_E_REPAROS`, `ALAN_MACCALL`, `CAVERNAS_COSTEIRAS`,
  `MILHARES_DE_PRODUTOS`, `O_ESTOQUE_PIRATA`, `FILHA_TAGARELA`,
  `DONALDO_DOZE_BOLSOS`, `UM_EMPREGADOR_DESESPERADO`, `TESOURO_INDIANO`,
  `A_DAMA_DE_BRANCO` e `NAVIO_FANTASMA`) retornam `EFEITO_NAO_IMPLEMENTADO`
  quando possuem dados estruturais e `EFEITO_PLACEHOLDER` quando faltam
  ação/local/perícia; efeitos de combate, especialista e reativos ficam para as
  fases seguintes.
- **Estado e UI:** `Rumor.paraJson()` expõe `dadosProvisorios`,
  `motivoPlaceholder` e `opcoes`; cada investigação registra `ResolucaoRumor`
  na visão privada (`recursos.resolucaoRumor`) e em mensagem privada. O
  `CartasJogadorPanel` exibe o rumor em mãos ou a última resolução; a visão
  pública não recebe carta, opção ou detalhe de efeito antes da revelação.

## Escopo

- Liberar a investigação de rumores com metadados completos (local, ação,
  perícia, efeito) mantendo o selo provisório.
- Implementar o resolvedor por código de efeito, em fases, sem inventar regras
  para os campos `confirmacao-pendente`.
- Manter sigilo: a visão pública nunca pode revelar carta, opção ou resultado
  privado antes da revelação definida pela carta.

## Fora do escopo

- Alterar o custo de obtenção do rumor (2 ouros) ou limite de um rumor secreto
  por jogador.
- Confirmar direitos/texto do catálogo.
- Criar efeitos genéricos para códigos sem parâmetros/dados mínimos.

## Plano de implementação

1. **Prontidão provisória**
   - Criar helper (`Rumor.efeitoProvisorioAplicavel()` ou equivalente em
     `Partida`) verificando `detalhes.efeito().codigo()` não vazio e os campos
     mínimos do código (`local`/`acao`/`pericia` quando exigidos).
   - Manter bloqueio com `EFEITO_PLACEHOLDER` para carta sem metadado ou com
     `confirmacao-pendente` que impeça decidir o efeito.

2. **Separação do fluxo comum e do efeito individual**
   - Manter em `resolverInvestigacaoRumor` o núcleo comum: teste de perícia,
     revelação, descarte/manutenção, glória e mensagem.
   - Extrair um `ResultadoEfeitoRumor`/`AplicarEfeitoRumor` com `switch` por
     `efeitoCodigo`, semelhante ao resolvedor de eventos.

3. **Fases de implementação dos códigos**
   - **Fase A — simples:** efeitos com ouro/carga/recompensa/glória direta
     (ex.: `POSTO_COMERCIAL_HOLANDES`, `ABANDONADO`, `CASAMENTO`), aplicados
     somente com metadados numéricos presentes.
   - **Fase B — escolhas:** efeitos com `opcao-1`/`opcao-2` (ex.: `O_COVARDE`,
     `MUITAS_BRUXAS`). Usar `JanelaSuspensao`/decisão privada e opções já
     existentes.
   - **Fase C — combate/adversário:** efeitos com tripulação/liderança
     (`ILHA_DO_TESOURO`, `O_NAVIO_DE_ESCRAVOS`, `ALAN_MACCALL` etc.) usando o
     fluxo de combate de tripulação e conferindo dados faltantes antes de
     abrir a janela.
   - **Fase D — cartas/efeitos residuais:** efeitos que dependem de outras
     famílias (Glória/Especialista/Recrutamento) só são liberados quando a
     família dependente estiver implementada; caso contrário permanecem
     bloqueados com motivo explícito.

4. **Estado e UI**
   - Mostrar no painel privado o efeito/resolução do rumor (texto sem expor a
     carta a terceiros).
   - Garantir que `Rumor.paraJson()` e a visão privada incluam dados
     necessários ao painel de decisão sem vazar para a visão pública.

5. **Testes**
   - `RumorTest`: obter, investigar com sucesso/falha, limite de rumor, rumor
     especial visível e efeito provisório por fase.
   - Novo teste com `Catalogo.carregar()` + `AleatoriedadeNeutra` para um rumor
     oficial oficialmente placeholder sendo investigado (Fase A).
   - Teste de bloqueio para código sem metadado mínimo e para opção pendente.

## Riscos e pendências

- R02/R09/R20/R21 têm ambiguidades de símbolo/texto no catálogo; registrar
  decisão antes de automatizar.
- Combate de tripulação com dano/morte precisa respeitar as regras já
  implementadas em `Combate`/`Partida` sem duplicar rolagens.

## Critérios de aceite

- Rumores com metadados válidos deixam de falhar em `validarRumorInvestigavel`
  por `placeholder`.
- Efeito individual e opções são aplicados; códigos ainda não implementados
  retornam erro claro e não consomem efeitos pela metade.
- `RumorTest` existente permanece verde.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=RumorTest,CatalogoSessao04Test,RastreioMercanteTest test`
2. Rodar a suíte do plugin:
   `mvn -pl plugin-mermar test`
   - registrar falhas pré-existentes não relacionadas (por exemplo, divergências
     conhecidas de coordenadas do mapa) sem tentar corrigi-las neste trabalho;
   - não considerar a família concluída se houver falha nova causada pela
     mudança.
3. Revisar `git status` e o diff para garantir que somente os arquivos desta
   família foram adicionados, sem misturar alterações não relacionadas.
4. Com os testes passando, fazer o commit local:
   `git add <arquivos da família>` e
   `git commit -m "feat(plugin-mermar): aplicar efeitos provisórios de rumor"`.
