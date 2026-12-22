# 06 — Capitão

> **Status:** base provisória implementada. As 16 habilidades continuam
> `confirmado="false"` no catálogo oficial, mas 9 habilidades com metadados
> estruturados suficientes são aplicadas provisoriamente
> (`MODIFICACOES_POR_UM_OURO`, `CARGA_ADICIONAL_E_MUNICOES_INICIAIS`,
> `REPARO_GRATUITO_PORTO_INGLES`, `OURO_ENTERRADO_PORTO_ADICIONAL`,
> `DADO_ADICIONAL_NAVEGACAO_NAO_PIRATAS`,
> `MUDAR_LOCAL_IMPACTO_UMA_VEZ_POR_BATALHA`,
> `EVITAR_IMPACTO_CANHAO_PIRATA_UMA_VEZ_POR_BATALHA`,
> `DUAS_CARTAS_GLORIA_SEM_LIMITE_MAO` e `IGNORAR_TEMPESTADES`). As 7
> habilidades com `confirmacao-pendente` (CAP-07, 08, 09, 12, 13, 15 e 16)
> seguem explicitamente bloqueadas.

## Objetivo

Manter os atributos e portos dos 16 capitães já jogáveis e implementar as 16
habilidades especiais estruturadas, respeitando as 7 habilidades com
ambiguidade registrada.

## Estado atual verificado

- `capitaes.xml`: 16 itens, todos `data-placeholder="true"`, com nome,
  porto-origem, perícias e habilidade especial em texto e metadado
  (`<habilidade codigo="..." confirmado="false">` + parâmetros).
- Os atributos e a nacionalidade derivada do mapa já são usados por
  `Preparacao`/`Partida`; a UI de capitães já exibe cartões.
- `HabilidadeCapitao` modela código, parâmetros e `confirmada`; hoje
  `bloqueada()` retorna `!confirmada` e nenhuma habilidade é aplicada
  automaticamente.
- 7 habilidades têm `confirmacao-pendente` (CAP-07, CAP-08, CAP-09, CAP-12,
  CAP-13, CAP-15, CAP-16), conforme `CatalogoSessao03Test`.
- `Partida` expõe `capitao` na visão pública/privada com `habilidadeEspecial`,
  mas não há resolvedor de habilidade.

## Decisões provisórias aplicadas

- **Classificação:** `HabilidadeCapitao.EfeitoProvisorio` registra os 9
  códigos implementados e seus parâmetros obrigatórios;
  `efeitoProvisorioAplicavel()`/`motivoPlaceholder()` separam “jogável
  provisoriamente” de “confirmada no catálogo” (`confirmada` e `bloqueada()`
  seguem falsos/verdadeiro). Habilidades com `confirmacao-pendente` ou fora do
  registro continuam bloqueadas.
- **CAP-01:** compra de modificação no estaleiro usa o parâmetro `custo` (1
  ouro) e registra a habilidade no resultado e na mensagem privada.
- **CAP-02:** capacidade de carga recebe `cargaAdicional` (1) e, na primeira
  sincronização do capitão, são adicionadas as munições iniciais
  `TIROS_DE_CORRENTE` e `TIROS_DE_ESTILHACOS`; a aplicação é idempotente por
  capitão/código e não duplica em reconexão ou sucessão.
- **CAP-03:** o primeiro ponto de reparo (parâmetro `pontos`) é gratuito apenas
  quando o porto atual tem a nação indicada (`INGLATERRA` no catálogo);
  os demais pontos seguem custando 2 ouros.
- **CAP-04:** ouro pode ser enterrado, recuperado e gasto no porto de origem
  ou nos portos nomeados em `portos` (Curaçao, Caracas, Cartagena e Trinidad),
  resolvidos pelo `MapaCatalogo`; portos fora da lista mantêm
  `OURO_ENTERRO_INVALIDO`.
- **CAP-05:** concede `dados` adicionais em Navegação em ataque mercante e em
  combate naval contra alvo não pirata; contra piratas e em contextos sem alvo
  (por exemplo tempestade) o modificador não é aplicado.
- **CAP-06:** em combate naval, antes de aplicar um impacto recebido com
  localização numérica, abre decisão privada para trocar o local (uma vez por
  batalha; parâmetro `usos`). Ataques mercantes não usam essa janela.
- **CAP-10:** em combate naval contra pirata, antes de rolar os locais, abre
  decisão privada para evitar um impacto de canhão do oponente (uma vez por
  batalha; parâmetro `usos`).
- **CAP-11:** o capitão recebe `cartasGloriaIniciais` (2) na revelação e na
  sucessão e seu limite de mão de glória é ilimitado (`limiteMao=sem-limite`),
  sem abrir descarte obrigatório e sem bloquear saques/uso de cartas.
- **CAP-14:** ignora a redução de ação e os impactos de fim de turno da
  tempestade, registrando evento público/privado da habilidade.
- **Estado e UI:** `CapitaesPanel` e `CartasJogadorPanel` exibem o status
  `Provisória aplicada`/`pendente` (e motivo em dica), `InformacoesPanel`
  mostra a habilidade do capitão privado e `capitaes` nas visões ganharam o
  objeto `habilidade` com código, parâmetros, status e motivo. O selo
  placeholder do catálogo permanece inalterado.
- **Testes:** `HabilidadeCapitaoTest` cobre as 9 habilidades, a classificação
  9/7 do catálogo, a idempotência de CAP-02, o limite de mão de CAP-11 e a
  sucessão com novo capitão; `CapitaesPanelTest` e `InformacoesPanelTest`
  verificam os estados na UI. `CatalogoSessao03Test` mantém a asserção de
  `bloqueada()` e das 7 pendências.

## Escopo

- Criar um ponto único de consulta/aplicação de habilidades de capitão.
- Implementar primeiro as 9 habilidades com regra já descrita de forma
  suficiente e parâmetros claros.
- Manter as 7 pendentes bloqueadas até decisão documentada.
- Preservar a troca de capitão por sucessão (`definirCapitao`).

## Fora do escopo

- Alterar atributos, portos ou nacionalidades dos capitães.
- Inventar efeito para habilidade com `confirmacao-pendente` sem decisão.
- Rebalancear habilidades ou mudar limite de mão/regras gerais sem plano
  próprio.

## Plano de implementação

1. **Classificação de habilidades**
   - Adicionar um enumerador/registro de códigos de habilidade implementados
     (ou `HabilidadeCapitao.efeitoProvisorioAplicavel()`) com parâmetros
     obrigatórios por código.
   - Separar “habilidade confirmada no catálogo” de “habilidade jogável
     provisoriamente” (mesmo padrão de `Evento`).

2. **Pontos de aplicação no domínio**
   - Identificar pontos de chamada para cada código:
     - CAP-01 `MODIFICACOES_POR_UM_OURO`: custo de modificação no estaleiro;
     - CAP-02 `CARGA_ADICIONAL_E_MUNICOES_INICIAIS`: recursos iniciais e
       capacidade;
     - CAP-03 `REPARO_GRATUITO_PORTO_INGLES`: serviço de reparo em porto
       inglês;
     - CAP-04 `OURO_ENTERRADO_PORTO_ADICIONAL`: portos adicionais para enterro;
     - CAP-05 `DADO_ADICIONAL_NAVEGACAO_NAO_PIRATAS`: modificador de teste
       contra não piratas/ataque mercante;
     - CAP-06 `MUDAR_LOCAL_IMPACTO_UMA_VEZ_POR_BATALHA`: decisão de impacto em
       combate;
     - CAP-10 `EVITAR_IMPACTO_CANHAO_PIRATA_UMA_VEZ_POR_BATALHA`;
     - CAP-11 `DUAS_CARTAS_GLORIA_SEM_LIMITE_MAO`;
     - CAP-14 `IGNORAR_TEMPESTADES`.
   - Para cada ponto, validar o contexto (porto/nação, ataque mercante,
     combate, limite por batalha) antes de aplicar.

3. **Habilidades pendentes**
   - CAP-07, 08, 09, 12, 13, 15 e 16 permanecem em modo bloqueado; ao tentar
     usar/elicitar, registrar motivo com o campo `confirmacao-pendente`.
   - Reavaliar cada uma quando a decisão for tomada; só então remover o
     bloqueio e adicionar teste.

4. **Estado e UI**
   - Exibir habilidade e status (`provisória aplicada`, `pendente`) no cartão
     do capitão e no painel de informações, sem alterar o selo provisório.
   - Registrar eventos públicos/privados quando a habilidade alterar recursos
     ou testes.

5. **Testes**
   - Testes unitários por código implementado em novo
     `HabilidadeCapitaoTest` ou em `PreparacaoTest`/`CombateRegrasTest`.
   - Teste de que `definirCapitao`/sucessão preserva a habilidade do novo
     capitão.
   - Atualizar `CatalogoSessao03Test` somente se a expectativa de
     `bloqueada()` mudar; manter asserção das 7 pendências.

## Riscos e pendências

- Habilidades de combate e limite “uma vez por batalha” dependem do estado de
  `Combate` e dos pontos de gancho já existentes.
- CAP-02 e CAP-11 afetam regras iniciais e limite de mão; precisam de cuidado
  para não duplicar efeito em reconexão/sucessão.

## Critérios de aceite

- As 9 habilidades sem ambiguidade têm efeito aplicado e testes.
- As 7 pendentes continuam explicitamente bloqueadas sem inventar efeito.
- Preparação, sucessão e partidas existentes não regridem.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=CatalogoSessao03Test,PreparacaoTest,CombateRegrasTest test`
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
   `git commit -m "feat(plugin-mermar): aplicar habilidades provisórias de capitão"`.

> **Registro da execução:** os testes da família e `HabilidadeCapitaoTest`
> passaram. Na suíte completa (`441` testes), restaram somente as 2 falhas
> pré-existentes não relacionadas de coordenadas do mapa
> (`CatalogoMetadadosTest.carregaMapaConferidoDaFonteEstruturadaCom17ZonasESimetriaValida`
> e `TabuleiroTest.mapaDeProducaoMontaTopologiaOficialComNomesEVizinhosDaPlanilha`,
> esperado 408 vs 370).
