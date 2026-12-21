# 04 — Preparação da partida

**Objetivo:** começar uma partida de acordo com o manual. **Pré-requisitos:** etapas 01–03 e conteúdo inicial conferido. **Fonte:** manual, páginas 3–7.

## Casos de uso

### UC-04.1 — Preparar mesa
Como anfitrião, quero iniciar a partida com os baralhos e peças posicionados, para que todos joguem nas mesmas condições.

**Aceite:** embaralhar os baralhos aplicáveis; distribuir demandas, modificações e mercantes como no manual, inclusive mercante na zona sem porto; revelar duas missões nos locais indicados; iniciar a trilha de glória em zero. Respeitar fichas de reserva e quantidades efetivamente conferidas.

### UC-04.2 — Receber capitão e escolher navio
Como jogador, quero receber um capitão aleatório e escolher privadamente entre escuna e caravela, antes da revelação conjunta.

**Aceite:** escolhas de outros jogadores permanecem ocultas até todos concluírem; depois, revelar capitães e navios, posicionar cada embarcação no porto de origem, iniciar características e tripulação conforme a carta, distribuir 10 ouros e uma carta de glória. O jogo escolhe aleatoriamente o primeiro jogador conforme o manual.

### UC-04.3 — Lidar com preparação incompleta
Como jogador, quero ser informado se falta conteúdo ou um participante se desconecta, para que uma partida incompleta não comece incorretamente.

**Aceite:** exibir o motivo, preservar escolhas válidas sem revelá-las antes da hora e aguardar retorno ou decisão permitida; não substituir cartas ausentes por dados inventados em uma partida real.

## Verificação da etapa

- Testar distribuição sem duplicações indevidas e localização inicial de cada jogador.
- Inspecionar as visões de dois jogadores antes e depois da revelação.
- Verificar atributos, ouro, carta de glória e estados de baralhos e reservas.
