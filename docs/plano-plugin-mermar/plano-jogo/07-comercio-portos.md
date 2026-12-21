# 07 — Comércio e serviços de porto

**Objetivo:** oferecer as atividades de porto com custos, limites e decisões corretos. **Pré-requisitos:** etapas 01–06. **Fonte:** manual, páginas 7–9.

## Casos de uso

### UC-07.1 — Realizar ação de porto
Como jogador em um porto, quero gastar uma ação principal para realizar atividades permitidas.

**Aceite:** a ação de porto é permitida uma vez por turno; dentro dela, cada atividade disponível pode ser realizada uma vez e deve terminar antes da próxima. Se optar por vender, deve fazê-lo como primeira atividade. Apresentar serviços e restrições locais sem cobrar uma ação principal por serviço.

### UC-07.2 — Vender e comprar cargas
Como comerciante, quero vender cargas e comprar mercadorias disponíveis com preços e demanda corretos.

**Aceite:** vendas rendem 3 ouros por carta, ou 6 para a demanda; vender pelo menos três cartas da mercadoria demandada gera glória conforme as regras; substituir a demanda depois da venda aplicável. Comprar apresenta seis cartas elegíveis, substituindo mercadorias em demanda; o preço unitário por tipo é 3 para uma, 2 para duas e 1 para três ou mais. A quantidade usada para definir o desconto é uma divergência pendente entre oferta e compra, descrita em [regras e mecânicas](regras-e-mecanicas.md). Confirmar antes de implementar. Aplicar a regra de três cartas ao comprar no mesmo porto em turnos consecutivos, embaralhamento de descarte e capacidade ao sair do porto.

### UC-07.3 — Usar estaleiro e recrutar
Como capitão, quero reparar, equipar ou trocar meu navio e recrutar tripulação.

**Aceite:** reparar dano não relacionado à tripulação por 2 ouros por ponto; recrutar conforme teste de liderança ou custo aplicável em caso de falha. Respeitar preço de compra/venda, danos, modificações, disponibilidade, armas e limites do navio; uma troca deixa apenas um navio e preserva a tripulação conforme as regras. Aplicar glória por compra elegível uma vez por capitão. Consultar tabelas e exceções no manual.

### UC-07.4 — Enterrar e gastar ouro
Como jogador no porto de origem, quero enterrar parte do ouro e usá-lo quando permitido.

**Aceite:** anunciar que houve enterro sem revelar seu valor; manter total privado; permitir gasto de ouro enterrado no porto de origem conforme o manual. O cálculo da glória secreta e as condições de vitória são da etapa 13.

### UC-07.5 — Acessar missão e rumor
Como jogador, quero poder reivindicar missão e buscar rumor durante a ação de porto.

**Aceite:** o acesso aparece apenas quando permitido; custo, testes e resolução são implementados na etapa 08, sem duplicar atividade ou cobrar nova ação principal.

## Verificação da etapa

- Testar venda antes/depois de outra atividade, repetição, múltiplas atividades e três cartas em demanda.
- Testar os três preços unitários, reposição da demanda, limite de compra consecutiva e excesso de carga ao sair.
- Testar ouro insuficiente, reparo, recrutamento, troca de navio, modificações e enterro privado.
