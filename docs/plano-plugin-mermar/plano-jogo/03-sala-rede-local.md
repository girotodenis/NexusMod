# 03 — Sala e rede local

**Objetivo:** reunir jogadores humanos em uma partida local. **Pré-requisitos:** etapas 01–02; decisões técnicas e intervalo de jogadores confirmados.

## Casos de uso

### UC-03.1 — Criar e localizar uma sala
Como anfitrião, quero criar uma sala e apresentar uma forma de acesso na rede local, para que os demais jogadores ingressem.

**Aceite:** o anfitrião vê o estado da sala e as instruções de conexão; outro dispositivo na mesma rede consegue entrar. A forma de localização depende da tecnologia aprovada. Falhas de conexão são exibidas de forma clara, sem afirmar sucesso.

### UC-03.2 — Entrar e preparar-se
Como jogador, quero entrar com uma identificação, ver os participantes e indicar que estou pronto.

**Aceite:** a lista e a prontidão aparecem atualizadas a todos; entradas acima do máximo e início abaixo do mínimo confirmado são recusados; o anfitrião só inicia quando todos os participantes estiverem prontos. Não permitir entrada como novo jogador após o início sem regra aprovada.

### UC-03.3 — Desconectar e retornar
Como jogador, quero ser informado de uma desconexão e recuperar meu lugar, para continuar sem perder ou repetir decisões.

**Aceite:** enquanto uma decisão necessária estiver indisponível, a partida aguarda sem avançar automaticamente; o retorno ao mesmo lugar restaura a visão autorizada e a decisão pendente. Um comando repetido por interrupção não é aplicado duas vezes. Identidade e reconexão serão detalhadas tecnicamente depois.

## Pendências

Definir acesso à sala, identificação, perda definitiva do anfitrião, abandono permanente e eventual persistência em disco. Até decisão, não expulsar, substituir por bot, reiniciar nem revelar informações secretas automaticamente.

## Verificação da etapa

- Testar entrada de pelo menos dois dispositivos, prontidão, limites e falha de conexão.
- Interromper conexão em uma decisão pendente, reconectar e confirmar estado consistente e uma única aplicação da jogada.
- Demonstrar que dados privados de outro jogador não são enviados como parte da visão do participante; aprofundar nos testes da etapa 05.
