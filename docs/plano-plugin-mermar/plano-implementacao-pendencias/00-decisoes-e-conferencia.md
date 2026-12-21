# Sessão 00 — Decisões e conferência de conteúdo

> **Plano mestre:** [plano-implementacao-pendencias.md](../plano-implementacao-pendencias.md)
> · **Índice das sessões:** [README.md](README.md)

## Objetivo

Consolidar as decisões de regra em aberto (seção 19 e correlatas), registrar
direitos de uso e resolver divergências de identidade/grafia, além de obter e
conferir o conteúdo autorizado que destrava as sessões seguintes.

## Escopo

- **DR-01..DR-08** — decisões de regra.
- **CM-14** — direitos de uso e distribuição.
- **CM-15** — identidades duplicadas e grafias divergentes.
- **Conferência de conteúdo de CM-01..CM-13** — registrar por família o que
  está conferido, divergente ou ausente; a incorporação em código fica nas
  sessões indicadas.

## Fora do escopo

- Implementação de código das famílias (sessões 01..06), salvo ajustes mínimos
  de parâmetro/teste necessários para registrar uma decisão adotada.

## Pré-requisitos

- Nenhum.

## Matriz de conferência de conteúdo

| ID | Família | Fonte de leitura | O que confirmar | Sessão que consome | Resultado (21/12/2026) |
|---|---|---|---|---|---|
| CM-01 | Mapa (17 zonas) | [zonas-e-vizinhos.md](../plano-jogo/zonas-e-vizinhos.md) | Adjacências/direções, portos, nacionalidades, efeitos locais, zona sem porto; grafias e Maracaibo | S02 | **Divergente/ausente** — 17 zonas/16 portos listados, mas há grafias e Maracaibo sem confirmação visual |
| CM-02 | Capitães (16) | [capitaes.md](../plano-jogo/capitaes.md) | 4 atributos, habilidades, nacionalidade derivada do porto | S03 | **Divergente** — 16 capitães com atributos; habilidades resumidas e Gaspar de Rivera em conflito |
| CM-03 | Embarcações (20) | [navios.md](../plano-jogo/navios.md) | 5 tipos/atributos, 20 cartas, miniaturas | S03 | **Divergente/ausente** — 5 tipos e 20 cartas identificados; correspondência e miniaturas não confirmadas |
| CM-04 | Eventos (34) | [eventos.md](../plano-jogo/eventos.md) | 16 eventos + 18 NPCs, efeitos, "final do turno", N05/N09 | S05 | **Divergente** — 34 cartas listadas; N05/N09 duplicados e pendências por evento |
| CM-05 | Glória (70) | [gloria.md](../plano-jogo/gloria.md) | 54 efeitos + 16 especialistas e ambiguidades por carta | S04 | **Divergente** — 70 cartas; G56/G57, G63, G55/G56 e demais ambiguidades registradas |
| CM-06 | Missões (25) | [missoes.md](../plano-jogo/missoes.md) | 25 cartas e pendências individuais | S04 | **Divergente** — 25 cartas; 23 cartas com pendência individual |
| CM-07 | Rumores (25) | [rumores.md](../plano-jogo/rumores.md) | 25 cartas, pendências individuais e R20/R21 | S04 | **Divergente** — 25 cartas; R10/R14 repetidos e R20/R21 com símbolo divergente |
| CM-08 | Carga (64) | [relatório](../relatorio-pendencias-conteudo.md) §Catálogos/§07/§09/§12 | Inventário, mercadoria, ícones, saque | S03 | **Ausente** — inventário integral das 64 cartas não existe |
| CM-09 | Modificações (16) | [relatório](../relatorio-pendencias-conteudo.md) §07/§11 | Efeitos individuais, exceções locais, combate | S03 / S06 | **Divergente/ausente** — só efeitos gerais de 4 tipos; classificação e exceções locais ausentes |
| CM-10 | Armas especiais (12) | [relatório](../relatorio-pendencias-conteudo.md) §07/§11 | Tipos e efeitos individuais | S03 / S06 | **Divergente/ausente** — 12 cartas sem nomes/efeitos individuais confirmados |
| CM-11 | Fichas de demanda (24) | [relatório](../relatorio-pendencias-conteudo.md) §Catálogos/§07 | Valores, posições, mercadorias | S03 | **Ausente** — valores, posições e mercadorias não conferidos |
| CM-12 | Fichas de mercador (17) | [relatório](../relatorio-pendencias-conteudo.md) §Catálogos/§09 | Nacionalidades, efeitos, distribuição | S05 | **Ausente** — nacionalidades, efeitos e distribuição não conferidos |
| CM-13 | Fichas de recompensa (20) | [relatório](../relatorio-pendencias-conteudo.md) §Catálogos/§05/§09 | Trilhas, valores, posições | S02 | **Ausente** — trilhas, valores e posições não conferidos |

**Legenda do resultado:** **conferido** = dados completos e sem divergência conhecida;
**divergente** = catálogo existe com pendências/contradições; **ausente** = conteúdo
não inventariado. Nenhuma família foi marcada como conferida nesta rodada; o
detalhamento está no
[registro da Sessão 00](../relatorio-pendencias-conteudo.md#sessão-00--decisões-e-conferência-de-conteúdo-registro).

## Inconsistências já observadas (registrar e confirmar)

1. **Mapa:** `Trinidade`, `Mar do Carige`, `Mar do caribe`, `Totuga`,
   `Base-Terre`; vizinhança `O - Petite Goave` repetida em Santo Domingo;
   `Maracaibo` aparece nos portos espanhóis, mas não entre as 17 zonas da
   tabela.
2. **Eventos/NPCs:** N05 e N09 têm o mesmo nome "Laurens de Graaf" com locais e
   atributos diferentes.
3. **Glória:** Adrien van Obdam aparece em G56 (comissário) e G57 (médico);
   G63 (carpinteiro Andrew Cobb) descreve repetição de Navegação de mestre em
   velejar; G55/G56 mencionam efeito negativo com negação duvidosa.
4. **Rumores:** R20 e R21 mostram símbolo visual de ação de porto junto de texto
   de Rastrear no mar.
5. **Capitães:** Gaspar de Rivera diverge entre versões ("vantagem" vs
   "recompensas").

## Planos detalhados — decisões de regra

### DR-01 — Preço de compra (`OFERTA` vs `COMPRA`)

- **Fonte:** relatório §07; [regras-e-mecanicas.md](../plano-jogo/regras-e-mecanicas.md)
  §19.
- **Estado atual:** `InterpretacaoPrecoCompra` com `OFERTA` como padrão e
  `COMPRA` como alternativa; `Partida.definirInterpretacaoPrecoCompra` testável;
  fixture distingue 1 de oferta 3 (custa 1 em `OFERTA`, 3 em `COMPRA`).
- **Decisão necessária:** confirmar interpretação oficial do manual.
- **Plano:** manter as duas leituras e os testes até a decisão; ao confirmar,
  fixar o padrão no catálogo/constante e documentar; remover/ajustar o switch
  apenas se acordado.
- **Testes/aceite:** testes existentes continuam distinguindo as duas leituras
  e a partida usa o padrão confirmado.
- **Consome em:** S03 (comércio).

### DR-02 — Manobrabilidade

- **Fonte:** relatório §11; regras §19;
  [01-analise-e-fontes.md](../plano-jogo/01-analise-e-fontes.md) item 4.
- **Estado atual:** diferença ≥ 2 usada como referência provisória para dado
  adicional.
- **Decisão necessária:** confirmar a leitura da página 4 ("duas ou mais vezes")
  vs página 14 (diferença de 2 ou mais) e erratas.
- **Plano:** isolar a regra em um único ponto de cálculo (`Combate`) e teste;
  após decisão, alterar apenas a constante/regra e documentar.
- **Testes/aceite:** `CombateRegrasTest`/`CombateNavalTest` cobrindo o limiar.
- **Consome em:** S06 (combate).

### DR-03 — Quantidade de jogadores

- **Fonte:** relatório §03 e §04; regras §19.
- **Estado atual:** intervalo provisório configurável em
  `plugin-mermar/src/main/resources/mermar/rede.properties`
  (`mermar.sala.minJogadores`, `mermar.sala.maxJogadores`,
  `mermar.sala.intervaloConfirmado=false`), padrão 2–5; início recusado fora do
  intervalo.
- **Decisão necessária:** confirmar mínimo/máximo do manual.
- **Plano:** após decisão, fixar ou manter configurável com
  `intervaloConfirmado=true`; atualizar UI/mensagens e testes.
- **Testes/aceite:** `SalaTest`/`PreparacaoRedeTest` cobrindo recusa fora do
  intervalo e aceite dentro do confirmado.
- **Consome em:** S07 (rede/UI).

### DR-04 — Esgotamento de baralhos e colisão de janelas/efeitos

- **Fonte:** relatório §06, §07, §08, §10, §11; regras §19.
- **Estado atual:** casos parciais implementados (descarte de carga embaralhado
  ao acabar; baralho de evento sem carta encerra com `SEM_CARTA_EVENTO`; uma
  decisão pendente por vez).
- **Decisão necessária:** regra confirmada para cada baralho esgotado (evento,
  glória, missão, rumor, carga, modificação, arma), simultaneidade e conflito de
  janelas.
- **Plano:**
  1. Inventariar por baralho o comportamento atual e o que falta.
  2. Para cada caso confirmado, registrar a regra e cobrir com teste.
  3. Manter bloqueio explícito (sem fallback inventado) enquanto não houver
     decisão.
- **Testes/aceite:** um teste por caso de esgotamento/conflito decidido.
- **Consome em:** S03, S04, S05 (baralhos e janelas).

### DR-05 — Prêmios e guerra

- **Fonte:** relatório §09; regras §11.3.
- **Estado atual:** regra provisória exclui nações em guerra com a nacionalidade
  do vencedor; `definirGuerra`/`encerrarGuerra`; trilha placeholder.
- **Decisão necessária:** restrições oficiais da nação pagadora e da guerra em
  vigor.
- **Plano:** isolar elegibilidade em método único; após confirmação, atualizar
  regra, testes (`RecompensaPremioTest`) e documentação.
- **Consome em:** S02 (trilha/prêmios) e S05 (evento de guerra).

### DR-06 — Saque e navio do sucessor

- **Fonte:** relatório §12; regras §14/§15.
- **Estado atual:** `Saque` preserva oportunidade e aplica limites (capacidade,
  4 cartas de glória, 1 rumor, 1 arma/tipo, 1 especialista/tipo); sucessão usa
  escolha inicial anterior ou `definirNavioSucessao`.
- **Decisão necessária:** limites exatos de escolha/quantidade de itens
  saqueáveis e momento de definir o navio do novo capitão.
- **Plano:** ajustar `Saque`/`Sucessao` e testes (`SaqueSucessaoTest`) após
  decisão; registrar em regras.
- **Consome em:** S06 (saque/sucessão).

### DR-07 — Ouro enterrado: gasto e exceções locais

- **Fonte:** relatório §13; regras §16.
- **Estado atual:** gasto no porto de origem pode consumir ouro a bordo e saldo
  enterrado; fora do porto de origem só a bordo; `fonteOuro=ENTERRADO` opcional.
- **Decisão necessária:** limites por local/tipo de compra e exceções locais de
  enterro (portos especiais citados em fichas de capitão).
- **Plano:** estender `OuroEnterrado`/`Partida` conforme decisão e cobrir com
  `VitoriaEncerramentoTest`; manter bloqueio até confirmação.
- **Consome em:** S06 (vitória/ouro enterrado).

### DR-08 — Port Royal e exceções de porto proibido

- **Fonte:** relatório §06 e §09.
- **Estado atual:** proibição usa nacionalidade do porto, com exceção do porto
  de origem e `excecaoPortoProibido`; Port Royal reconhecido por id/nome.
- **Decisão necessária:** regra exata de Port Royal e demais exceções.
- **Plano:** após CM-01, substituir reconhecimento heurístico por efeito local
  confirmado e cobrir em `MovimentoTest`/`Porto`/`RecompensaPremioTest`.
- **Consome em:** S02 (mapa/tabuleiro).

## Planos detalhados — direitos e divergências

### CM-14 — Direitos de uso e distribuição

- **Fonte:** relatório §"Pendências que bloqueiam" item 5, §02 e §14; §19
  "Conteúdo protegido"; [01-analise-e-fontes.md](../plano-jogo/01-analise-e-fontes.md) item 6.
- **Estado atual:** nenhum PDF/conteúdo protegido foi embutido no JAR; nomes e
  textos resumidos permanecem placeholders no catálogo oficial.
- **Bloqueio/decisão:** os PDFs disponíveis não comprovam licença.
- **Plano de implementação:**
  1. Manter a regra de não incorporar PDFs nem reproduções/ilustrações das
     cartas no JAR.
  2. Registrar, por família/itens, a autorização de uso/distribuição (nome,
     texto resumido, dados) com data e escopo.
  3. Antes de publicar, revisar `README.md` e os recursos para garantir que só
     há conteúdo autorizado ou próprio.
- **Testes e aceite:** checklist de direitos anexado ao relatório de validação;
  nenhum arquivo protegido no JAR (`jar tf` inspecionado).
- **Dependências:** nenhuma; bloqueia CM-02..CM-13 para distribuição.
- **Revisão final em:** S07.

### CM-15 — Identidades duplicadas e grafias

- **Fonte:** inconsistências listadas acima;
  [eventos.md](../plano-jogo/eventos.md) §4.2;
  [gloria.md](../plano-jogo/gloria.md) §4;
  [zonas-e-vizinhos.md](../plano-jogo/zonas-e-vizinhos.md).
- **Estado atual:** N05/N09 "Laurens de Graaf" com locais/atributos diferentes;
  Adrien van Obdam em G56/G57; G63 diverge do tipo; typos do mapa/Maracaibo.
- **Bloqueio/decisão:** confirmação com fonte autorizada.
- **Plano de implementação:**
  1. Registrar cada divergência em `regras-e-mecanicas.md` ou no relatório de
     pendências com IDs afetados e alternativa.
  2. Após decisão, corrigir nomes/atributos no catálogo e nos testes de fixture.
- **Testes e aceite:** nenhum item confirmado mantém grafia divergente sem
  registro de decisão.
- **Dependências:** fonte autorizada.

## Registro de execução (21/12/2026)

Nesta rodada não foi apresentada nova fonte autorizada nem decisão do
responsável. O resultado foi registrado sem alterar código ou catálogo:

- **DR-01..DR-08:** todas mantidas em aberto e formalmente bloqueadas, com
  responsável pendente (dono do projeto/fonte autorizada do manual). O registro
  e o inventário de esgotamento do DR-04 estão em
  [regras-e-mecanicas.md §19.1](../plano-jogo/regras-e-mecanicas.md) e no
  [relatório de pendências](../relatorio-pendencias-conteudo.md#sessão-00--decisões-e-conferência-de-conteúdo-registro).
- **CM-14:** checklist de direitos registrado no relatório; o JAR inspecionado
  contém somente classes e recursos placeholder, sem PDF/imagem/texto oficial.
  A autorização por família continua pendente.
- **CM-15:** divergências de mapa, N05/N09, Adrien van Obdam, G63, G55/G56,
  R20/R21 e Gaspar de Rivera registradas com IDs e alternativas; correções no
  catálogo/fixtures ficam bloqueadas até a decisão.
- **Matriz CM-01..CM-13:** preenchida na tabela acima (divergente/ausente em
  todas as famílias; nenhuma conferida).
- **Código:** nenhum comportamento alterado; placeholders e bloqueios mantidos.

## Critérios de pronto da sessão

- [x] Decisões DR-01..DR-08 registradas como formalmente bloqueadas, com
      responsável pendente, em `regras-e-mecanicas.md` §19.1 e no relatório.
- [x] CM-14: checklist de direitos registrado; nenhum PDF/protegido no JAR.
- [x] CM-15: divergências registradas com IDs e alternativas; correções no
      catálogo/fixtures permanecem bloqueadas até a decisão.
- [x] Matriz de conferência preenchida por família (conferido/divergente/ausente).
- [x] Nenhum comportamento de código alterado sem fonte/regra confirmada.

> **Encerramento:** sessão concluída dentro do que é executável sem fonte
> autorizada; os bloqueios externos restantes estão descritos no relatório e
> impedem declarar as famílias conferidas.

## Encerramento da sessão (obrigatório)

1. **Testar:** rodar `mvn -pl plugin-mermar test` quando houver ajuste de
   código/teste; para mudanças somente documentais, validar os links e o
   conteúdo alterado.
2. **Revisar:** `git status` e `git diff` para confirmar que só há mudanças
   desta sessão.
3. **Commit local:** adicionar os arquivos da sessão e criar um commit local
   (`docs(plugin-mermar): ...` ou `feat(plugin-mermar): ...`). Nunca executar
   `git push`.
4. **Registrar bloqueios:** anotar no relatório de pendências o que continuar
   bloqueado por falta de fonte/decisão.
