# 08 — Missões, rumores e cartas de glória

**Objetivo:** automatizar objetivos e efeitos das cartas do jogo base. **Pré-requisitos:** etapas 01–07 e inventário de cartas confirmado. **Fonte:** manual, páginas 9 e 12; texto individual das cartas verificadas.

## Casos de uso

### UC-08.1 — Reivindicar e cumprir missão
Como jogador, quero assumir uma missão disponível no porto e cumprir seus requisitos.

**Aceite:** validar local e pré-requisitos; em tentativa fracassada, manter missão disponível quando a carta não disser o contrário; ao reivindicar, repor a oferta conforme o baralho e permitir a escolha aplicável se já houver missão. Acompanhar progresso, condições, recompensa e glória por conclusão.

### UC-08.2 — Obter e investigar rumor
Como jogador, quero pagar e testar influência para obter um rumor privado e investigá-lo no lugar adequado.

**Aceite:** cobrar 2 ouros, realizar teste e entregar carta apenas no sucesso; respeitar limite e substituição previstos, inclusive habilidades que modifiquem o limite. Na investigação, revelar conforme a regra, resolver sucesso ou fracasso e aplicar benefício e glória quando verdadeiro.

### UC-08.3 — Receber e usar glória
Como jogador, quero receber glória e cartas quando uma conquista permitir e jogar cartas no momento correto.

**Aceite:** registrar as causas de pontuação da página 3; glória pública gera carta quando a regra mandar, sem tratar ouro enterrado como ganho público imediato. Ao exceder quatro cartas na mão, exigir escolha de descarte antes de jogar qualquer carta. Resolver janelas de reação, ordem de declaração, resolução e efeitos individuais, sem revelar carta antes do momento devido.

### UC-08.4 — Contratar especialistas
Como jogador, quero contratar especialistas e aproveitar seus efeitos.

**Aceite:** aplicar custo e condições da carta, manter especialistas visíveis quando contratados e impedir duas cópias do mesmo tipo; respeitar momento, duração e interações de cada efeito conferido.

## Verificação da etapa

- Testar missão fracassada e concluída; rumor secreto, falso e verdadeiro.
- `GloriaGanhoTest` cobre as seis causas de ganho de glória pública e carta,
  incluindo os limites de venda em demanda, saque mercante e compra de fragata
  ou galeão uma vez por capitão.
- Testar quinta carta, descarte obrigatório, uso permitido e proibido e interação entre jogadores.
- `GloriaCartasTest` cobre individualmente `CARTA-GLORIA-01..70` (uso das 54
  cartas de efeito e contratação dos 16 especialistas), com handlers
  provisórios para os 37 códigos de efeito; `GloriaEspecialistaTest` cobre
  janelas, bloqueios, contratação e efeitos de especialistas.
- Para cada carta e habilidade real, manter caso de teste ou evidência de verificação para seus efeitos e exceções; conteúdo ausente impede declarar esta etapa completa.
