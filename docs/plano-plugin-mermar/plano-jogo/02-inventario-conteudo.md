# 02 — Inventário do conteúdo do jogo base

**Objetivo:** transformar as fontes disponíveis em um catálogo conferível, sem presumir que estão completas. **Pré-requisito:** etapa 01.

## Casos de uso

### UC-02.1 — Conferir o tabuleiro
Como responsável pelo conteúdo, quero identificar cada zona marítima, suas ligações e direções, porto associado, nacionalidade e efeitos locais, para que movimentos, perseguições e serviços sejam fiéis ao jogo.

**Aceite:** registrar as 17 zonas; conferir cada ligação nos dois sentidos e cada direção impressa; distinguir a zona sem porto; associar cada regra local à fonte e à página ou imagem. Ausência ou ilegibilidade bloqueia o fechamento do mapa, sem preencher lacunas por suposição.

### UC-02.2 — Inventariar peças e baralhos
Como responsável pelo conteúdo, quero identificar cada capitão, navio, carta, ficha e respectiva quantidade, para preparar partidas válidas.

**Aceite:** comparar o inventário com as quantidades do manual, página 2; discriminar cópias, valores, habilidades, efeitos, imagens e fontes por item. Identificar explicitamente, sem tratá-los como completos, cartas de carga, fichas, navios e quaisquer outros componentes não encontrados ou não legíveis.

### UC-02.3 — Conferir efeitos e direitos
Como responsável, quero associar cada habilidade e carta às condições, escolhas, efeitos, duração, descarte e fonte, para viabilizar sua automação.

**Aceite:** classificar cada item como confirmado, divergente ou ausente; fazer uma matriz de cobertura por família e não declarar completude por ter apenas nomes ou texto parcial. Registrar autorização de uso/distribuição ou bloquear incorporação de material protegido.

## Verificação da etapa

- Demonstrar uma conferência dos totais e da procedência dos itens, incluindo duplicatas.
- Validar que o catálogo permite localizar separadamente descrição e multiplicidade.
- Listar o que impede uma partida fiel completa e solicitar as fontes ou decisões faltantes.
- Dados provisórios podem apoiar etapas seguintes em ambiente de teste; a etapa e a entrega final permanecem bloqueadas até a conferência integral.
