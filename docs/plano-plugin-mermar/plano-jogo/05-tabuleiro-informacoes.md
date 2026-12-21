# 05 — Tabuleiro e informações

**Objetivo:** tornar a partida compreensível sem revelar segredos. **Pré-requisitos:** etapas 01–04.

## Casos de uso

### UC-05.1 — Consultar a mesa
Como jogador, quero ver zonas, portos, navios, demanda, missões disponíveis, recompensas e glória pública, para planejar minhas ações.

**Aceite:** cada posição e condição pública acompanha o estado real da partida; diferenciar navio em porto de navio no mar; informar jogador ativo, rodada, ações restantes e decisões pendentes.

### UC-05.2 — Consultar meus recursos
Como jogador, quero consultar meu capitão, navio, danos, ouro, carga, cartas, missão e rumor, para decidir sem revelar segredos indevidamente.

**Aceite:** apresentar ao dono os dados privados pertinentes e apenas informações autorizadas aos demais. Transações públicas e quantidade de ouro exata são conceitos distintos; não revelar automaticamente a quantidade enterrada nem a mão adversária.

### UC-05.3 — Acompanhar ações e escolhas
Como jogador, quero saber o que aconteceu e por que uma ação não está disponível, sem receber detalhes ocultos.

**Aceite:** o histórico público identifica ações e efeitos públicos; mensagens privadas revelam apenas dados do destinatário. Em escolhas de resolução, indicar quem deve agir e permitir apenas opções legais.

## Verificação da etapa

- Em dois dispositivos, comparar visões do mesmo estado e confirmar que dados privados não aparecem em interface, histórico nem dados transmitidos ao outro participante.
- Verificar atualizações após movimento, transação, revelação explícita e reconexão.
- Garantir leitura e seleção utilizáveis na plataforma que vier a ser escolhida.
