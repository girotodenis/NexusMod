# 05 — Glória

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
