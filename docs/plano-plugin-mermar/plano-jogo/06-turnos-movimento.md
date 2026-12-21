# 06 — Rodadas, ações e movimento

**Objetivo:** controlar a passagem de tempo e as ações básicas. **Pré-requisitos:** etapas 01–05. **Fonte:** manual, páginas 4 e 7; eventos e NPCs serão completados na etapa 10.

## Casos de uso

### UC-06.1 — Resolver rodada e turno
Como jogador, quero que o jogo indique quando posso agir e quantas ações restam.

**Aceite:** no início da rodada, resolver primeiro os preparativos e o evento aplicável; em seguida, jogadores agem na ordem definida. Cada turno oferece até três ações principais; passar encerra ações restantes. Impedir que outro jogador execute ação de turno, sem impedir suas respostas ou decisões reativas permitidas.

### UC-06.2 — Mover e entrar em porto
Como jogador, quero mover entre zonas adjacentes e entre uma zona e seu porto, gastando uma ação por movimento.

**Aceite:** impedir destinos não adjacentes e acesso a portos proibidos; aplicar exceções do manual, efeitos de porto, limites de carga ao sair e encontros com NPCs. Uma sequência porto → mar → zona adjacente → porto custa três ações. Efeitos que exigem escolha suspendem a resolução no ponto correto.

### UC-06.3 — Testar perícias
Como jogador, quero que as rolagens respeitem minha perícia e os modificadores válidos, para obter resultados auditáveis pelos envolvidos.

**Aceite:** usar dados com quatro faces numeradas e duas faces de sucesso; quantidade de dados determinada pela perícia e efeitos aplicáveis. Distinguir teste com pelo menos um sucesso, quantidade de sucessos e desempate, conforme o contexto. Exibir resultados sem divulgar dados privados não autorizados.

## Verificação da etapa

- Testar mudança de rodada, ordem, até três ações, passagem e proibição de jogadas fora do turno.
- Testar movimentos válidos, inválidos e de entrada/saída de porto.
- Usar resultados controlados em testes para sucesso, falha e modificadores, sem fixar os resultados de partidas reais.
