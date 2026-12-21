# Fase 03 — Sala e rede local (java.net.Socket)

**Objetivo:** reunir jogadores humanos numa partida em rede local com um
**servidor autoritativo** usando apenas `java.net.Socket`/`ServerSocket`.

**Pré-requisitos:** fases 01–02. Referências:
[03-sala-rede-local](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/03-sala-rede-local.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seções 3 e 18)
e a skill [rede-socket](../skills/rede-socket/SKILL.md).

## Decisões de arquitetura

- **Anfitrião = servidor:** abre `ServerSocket` numa porta local; os demais
  conectam via `Socket`. O servidor detém o **estado canônico** da partida e
  valida toda ação; clientes enviam intenções e recebem apenas a visão
  autorizada (pública ou privada).
- **Framing:** mensagens UTF-8 com prefixo de tamanho (ex.: 4 bytes big-endian)
  + envelope JSON próprio (usando o modelo `com.dsg.nexusmod.json.*` do host,
  sem biblioteca externa).
- **Threads:** uma thread leitora por conexão; estado aplicado na EDT via
  `SwingUtilities.invokeLater`/`Platform.runLater` conforme a camada. Nunca
  bloquear a EDT com I/O.
- **Descoberta da sala:** anfitrião informa IP/porta; sem autodescoberta
  obrigatória nesta fase (alternativas futuras registradas, não decididas).
- **Ciclo de vida:** servidor e clientes iniciam/param junto com o plugin
  (`start()`/`stop()`) e são fechados no unload; reconexão restaura a visão e
  a decisão pendente.

## Escopo

1. `com.dsg.nexusmod.mermar.rede`:
   - `Protocolo` (enquadramento/envelope: tipo, partida, jogador, sequência,
     payload);
   - `ServidorPartida` (aceitar conexões, encaminhar, validar identidade);
   - `ClientePartida` (conectar, ler/escrever, reconectar com mesmo id);
   - `Heartbeat` (ping/pong e detecção de desconexão);
   - `BarramentoRede` que liga mensagens recebidas ao modelo/UI.
2. `Partida` e `Sala` mínimas (identidade dos participantes, prontidão,
   máximo/mínimo **a confirmar** — recusar início fora do intervalo validado).
3. Testes de protocolo (framing, ordem, reconexão, aplicação única de comando).

## Casos de uso

### UC-03.1 — Criar e localizar sala
**Aceite:** o anfitrião vê o estado da sala e o endereço IP/porta; outro
dispositivo na mesma rede conecta. Falha de conexão é exibida sem afirmar
sucesso.

### UC-03.2 — Entrar e preparar-se
**Aceite:** lista e prontidão atualizam em todos; o anfitrião só inicia com
todos prontos e dentro do intervalo confirmado; sem entrada nova após o início.

### UC-03.3 — Desconectar e retornar
**Aceite:** desconexão em decisão pendente aguarda sem avançar; retorno com a
mesma identidade restaura a visão autorizada e a decisão pendente; um comando
repetido por interrupção não é aplicado duas vezes.

## Verificação

1. `mvn -pl plugin-mermar test` (protocolo) verde.
2. Dois processos/dispositivos: criar sala, entrar, prontidão, limites e falha
   de conexão.
3. Derrubar a conexão durante decisão pendente, reconectar e confirmar estado
   consistente e aplicação única.
4. Confirmar que dados privados de outro jogador não são transmitidos na visão
   do participante.

## Commit local

```text
feat(plugin-mermar): fase 03 — sala e rede local com java.net.Socket
```

## Armadilhas e notas

- Não usar `static` para estado de rede/partida: manter no escopo do plugin.
- Reconexão deve usar idempotência (sequência/número de mensagem), não confiar
  apenas em TCP.
- Definir depois (não agora): descoberta automática, perda definitiva do
  anfitrião e abandono permanente.
