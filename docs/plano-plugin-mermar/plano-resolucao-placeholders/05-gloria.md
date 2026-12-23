# 05 — Glória

> **Status:** base provisória implementada (Fases 1 e 2 parciais). As 70 cartas
> continuam `data-placeholder="true"` e sem efeito confirmado; cartas oficiais
> com janela e dados mínimos podem ser usadas e os efeitos
> `NAVEGAR_PERFEITAMENTE`, `PERDOAR`, `MALANDRAGEM` e `ATIVIDADE_NAVAL` são
> aplicados. Os 16 especialistas com local/tipo/efeito estruturados podem ser
> contratados. Códigos não implementados retornam `EFEITO_NAO_IMPLEMENTADO`
> antes de consumir a carta e cartas sem janela/dados mínimos continuam em
> `EFEITO_PLACEHOLDER`.

## Objetivo

Permitir usar as 54 cartas de efeito e contratar os 16 especialistas do
catálogo de Glória, implementando os efeitos individuais de forma incremental e
mantendo as regras de mão/descarte existentes.

## Estado atual verificado

- `cartas.xml`: 70 cartas `GLORIA`, todas `data-placeholder="true"`:
  - 54 cartas de efeito (45 códigos únicos);
  - 16 cartas de especialista (`CARTA-GLORIA-55..70`), com `especialista`,
    `local` e tipo em `TipoEspecialista` (8 tipos);
  - 40 cartas com metadado `janelas`.
- `Gloria` exige `detalhes.janelas()` para `podeSerUsadaEm`; hoje
  `executarUsoCartaGloria` bloqueia `gloria.placeholder() ||
  !gloria.efeitoConfirmado()` e só implementa `NAVEGAR_PERFEITAMENTE`.
- `Partida.executarEspecialistaPorto` bloqueia especialista placeholder e já
  possui o fluxo de teste de Liderança, contratação grátis ou pagamento de 2
  ouros com decisão pendente; o efeito individual do especialista é apenas
  metadado (`Especialista.exigirEfeitoConfirmado`).
- Testes de referência: `GloriaEspecialistaTest`, `CatalogoSessao04Test`,
  `PartidaTest`/`CombateRegrasTest` nos pontos de janela.
- As seis causas de ganho de glória pública (`COMBATE_VENCIDO`,
  `VENDA_DEMANDA`, `SAQUE_MERCANTE`, `MISSAO_CONCLUIDA`, `RUMOR_VERDADEIRO` e
  `PRIMEIRA_FRAGATA_OU_GALEAO`) estão cobertas por `GloriaGanhoTest`, com os
  limites de 3 cartas em demanda, 12 ouros no ataque mercante e compra única de
  fragata ou galeão por capitão.

## Decisões provisórias aplicadas

- **Prontidão:** `Gloria.efeitoProvisorioAplicavel()`/`motivoPlaceholder()`
  exigem código de efeito, janela explícita e ausência de especialista na
  carta de efeito; `efeitoConfirmado()` continua falso no catálogo oficial.
  Cartas sem esses dados permanecem em `EFEITO_PLACEHOLDER`.
- **Janelas dos efeitos liberados:** `CARTA-GLORIA-24/25`
  (`NAVEGAR_PERFEITAMENTE`) receberam `janelas="FORA_COMBATE"` a partir de "no
  próprio turno"; `CARTA-GLORIA-22/26/53` (`PERDOAR`) e `CARTA-GLORIA-23`
  (`MALANDRAGEM`) receberam `janelas="FORA_COMBATE"` como efeitos ativos de
  turno/porto. As demais cartas sem janela explícita continuam bloqueadas.
- **Validação antes do consumo:** `executarUsoCartaGloria` verifica prontidão,
  janela permitida e código implementado antes de descartar a carta; efeito
  não implementado retorna `EFEITO_NAO_IMPLEMENTADO` sem consumir carta ou
  ação. O resolvedor `aplicarEfeitoGloria` cobre `NAVEGAR_PERFEITAMENTE`,
  `PERDOAR`, `MALANDRAGEM` e `ATIVIDADE_NAVAL`; os demais códigos retornam
  `EFEITO_NAO_IMPLEMENTADO` quando os dados da carta forem suficientes.
- **Navegar perfeitamente:** mantém o teste de Navegação e as ações adicionais
  (`1` em falha; sucessos em sucesso), agora também para cartas oficiais
  provisórias na janela `FORA_COMBATE`.
- **Perdoar (`PERDOAR`):** remove níveis de recompensa da nação escolhida a
  3 ouros por nível, até o ouro disponível; trilha zerada é removida. Sem
  recompensa ou ouro mínimo (3) há rejeição antes de consumir a carta; com
  mais de uma nação com recompensa, abre `JanelaSuspensao` privada.
- **Malandragem (`MALANDRAGEM`):** exige estar em porto e rouba 5 ouros de
  outro jogador elegível (com ao menos 5 ouros e sem especialista comissário
  de bordo); com mais de um alvo abre `JanelaSuspensao`. Alvo com menos de 5
  ouros e reservas (ouro enterrado) continuam pendentes de confirmação e não
  são tocados.
- **Atividade naval (`ATIVIDADE_NAVAL`):** valida turno, uma ação disponível,
  5 ouros e NPC ativo com zona adjacente; paga, consome uma ação e move o NPC.
  A escolha de NPC e destino é privada (`JanelaSuspensao`) quando há mais de
  uma opção. A pendência `navio-npc-naval-ou-pirata` segue registrada.
- **Compra de navio:** a primeira compra de fragata ou galeão concede um ponto
  e uma carta de glória uma única vez por capitão, independentemente do tipo;
  a elegibilidade é restaurada na sucessão.
- **Especialistas:** `executarEspecialistaPorto` aceita carta com tipo, local
  e efeito estruturados mesmo com `placeholder=true`, mantendo Liderança,
  pagamento de 2 ouros e decisão de desistência; `Especialista.paraJson`
  expõe `dadosProvisorios`/`motivoPlaceholder`. O efeito individual continua
  provisório (`exigirEfeitoConfirmado` permanece bloqueado).
- **Efeitos de especialista implementados:** `MESTRE_CARPINTEIRO` repara um
  impacto em casco, carga ou mastros ao fim do turno (exceto G63, que mantém a
  pendência `efeito-impresso-repeticao-navegacao`); comissário de bordo
  concede imunidade a `MALANDRAGEM`. Os demais tipos aguardam ganchos de
  combate/reação e confirmação de metadados.
- **Estado e UI:** cada uso registra `ResolucaoGloria` na visão privada
  (`recursos.resolucaoGloria`) e em mensagem privada, sem expor a carta a
  terceiros. `CartasCatalogo` mostra a situação (efeito provisório aplicável,
  bloqueado por metadado ou efeito não implementado, especialista contratável)
  e `CartasJogadorPanel` distingue cartas aplicáveis de bloqueadas e exibe a
  última resolução.
- **Bloqueios/códigos restantes:** efeitos reativos, de combate/ataque
  mercante, permanentes e os que dependem de outras famílias (`APRENDIZ_ADEPTO`,
  `SOBREVIVENTE`, `CONTRABANDO`, `MOTIM`, `EXPLORACAO_HABIL`,
  `FALSAS_ACUSACOES`, `TRAMAR`, `O_AZARADO`, `TRAIDO`, `NEBLINA`, `ESCOLTA`,
  `REPAROS_EMERGENCIAIS`, `BRINDEM_RAPAZES`, `PRESA_FACIL`,
  `RERROLAR_COMBATE_DE_TRIPULACAO`, `RECARGA_RAPIDA`, `RERROLAR_CANHAO`,
  `RERROLAR_NAVEGACAO`, `TIRO_FROUXO`, `EVITAR_ABORDAGEM`, `RAJADA_DE_VENTO`,
  `NAVIO_COM_UMA_HISTORIA`, `AMIZADE_CONVENIENTE`, `VITIMA_DE_INFLUENCIA`,
  `DIARIO_DO_CAPITAO`, `SUBORNO_NO_MAR`, `GRANDE_ESCAPADA`, `ACABAR_COM_O_RUM`,
  `SALVE_O_QUE_PUDER`, `NOVOS_TRUQUES`, `INTERROGAR`, `ACUMULAR_EM_QUALQUER_PORTO`
  e `ELE_FOI_POR_ALI`) continuam em `EFEITO_NAO_IMPLEMENTADO` quando possuem
  dados mínimos, ou em `EFEITO_PLACEHOLDER` quando falta janela/código.
- **Testes:** `GloriaEspecialistaTest` cobre a carta oficial
  `NAVEGAR_PERFEITAMENTE`, bloqueio de efeito não implementado, contratação de
  especialista oficial, `PERDOAR`, `MALANDRAGEM` (com imunidade do comissário),
  `ATIVIDADE_NAVAL` e reparo do carpinteiro; `CatalogoSessao04Test`,
  `CartasCatalogoPanelTest` e `AcoesPanelTest` verificam metadados e estados da
  UI.

## Escopo

- Liberar `NAVEGAR_PERFEITAMENTE` nas cartas oficiais provisórias já
  implementadas.
- Permitir contratação de especialistas com dados estruturados completos.
- Implementar efeitos individuais por código, começando pelos que possuem
  janelas e dados suficientes.
- Preservar o limite de 4 cartas na mão, descarte obrigatório, descarte da carta
  usada e registro em `RegistrosGloria`.

## Fora do escopo

- Confirmar efeitos ambíguos (`confirmacao-pendente` no catálogo).
- Implementar efeitos que dependem de outras famílias ainda bloqueadas
  (missões/rumores) sem integração definida.
- Alterar o texto/ilustração ou remover o selo provisório.

## Plano de implementação

1. **Prontidão provisória de cartas de efeito**
   - Adicionar verificação equivalente a `efeitoProvisorioAplicavel()` em
     `Gloria`: código de efeito presente, janelas permitidas e eventuais
     parâmetros mínimos do código.
   - Em `executarUsoCartaGloria`, substituir o bloqueio por `gloria.placeholder()`
     pela verificação de prontidão provisória; manter bloqueio se a janela
     exigida faltar ou se o efeito não estiver implementado.

2. **Catálogo de resolvedores de efeito**
   - Extrair um método `aplicarEfeitoGloria(Gloria, ContextoUso, ...)` com
     `switch`/mapa por `efeito().codigo()`.
   - Começar por `NAVEGAR_PERFEITAMENTE` (já existente) e por efeitos com
     efeito direto e parâmetros completos; cada código deve retornar um
     resultado auditável (efeito aplicado, detalhe, recursos alterados).
   - Para códigos que exigem decisão do jogador, usar `JanelaSuspensao` e
     registrar `DecisaoPendente` apenas depois da validação de dados.

3. **Especialistas**
   - Em `executarEspecialistaPorto`, aceitar especialista com
     `local`/`tipo`/`efeito` estruturados mesmo com `placeholder=true`.
   - Manter o fluxo atual de teste de Liderança e pagamento; adicionar um
     resolvedor de efeito passivo/ativo por `TipoEspecialista` apenas quando
     houver metadado suficiente para a regra.
   - Expor no painel/catálogo que o especialista segue provisório, sem impedir
     a contratação quando os dados mínimos estiverem presentes.

4. **Fases sugeridas de efeitos**
   - **Fase 1:** efeitos que alteram apenas estado já modelado (ações, dados,
     rerrolagens, movimentação, janelas de combate) e `NAVEGAR_PERFEITAMENTE`.
   - **Fase 2:** efeitos de recursos/cartas (Perdão, Compra, Recrutamento,
     cartas adicionais) usando os fluxos existentes.
   - **Fase 3:** efeitos complexos (permanentes, alteração de regra de combate,
     descarte/reaproveitamento) com testes dedicados.

5. **UI e testes**
   - Atualizar `CartasCatalogo`/`CartasJogadorPanel` para distinguir “efeito
     provisório aplicado” de “bloqueado”.
   - `GloriaEspecialistaTest`: testar uso de carta oficial provisória
     (`NAVEGAR_PERFEITAMENTE`), contratação de especialista oficial e bloqueio
     de efeito não implementado.
   - Testes de combate existentes (`CombateNavalTest`, `CombateRegrasTest`)
     devem continuar verdes.

## Riscos e pendências

- Muitos efeitos têm texto resumido e campos `confirmacao-pendente`; o plano
  deve manter bloqueio pontual por código/campo, não liberar por inferência.
- Janelas `COMBATE_NAVAL`, `COMBATE_TRIPULACAO`, `ATAQUE_MERCANTE` e
  `FORA_COMBATE` precisam de validação antes de consumir a ação.

## Critérios de aceite

- Cartas oficiais provisórias com `NAVEGAR_PERFEITAMENTE` e janela válida
  funcionam no contexto permitido.
- Especialistas oficiais com local/tipo estruturados podem ser contratados.
- Efeitos não implementados retornam `EFEITO_NAO_IMPLEMENTADO` sem consumir a
  carta ou ação indevidamente.

## Validação e commit local

Após concluir a implementação:

1. Rodar os testes específicos da família:
   `mvn -pl plugin-mermar -Dtest=GloriaEspecialistaTest,CatalogoSessao04Test,CombateNavalTest,CombateRegrasTest test`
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
   `git commit -m "feat(plugin-mermar): aplicar efeitos provisórios de glória e especialistas"`.
