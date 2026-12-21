# Plano de implementação — plugin-mermar

> Plano em fases para construir o **plugin-mermar**, um jogo digital do
> **Merchants & Marauders (jogo base)** executado como plugin PF4J do NexusMod,
> com **Swing + Java2D** (tabuleiro pintado na tela embutida da janela
> principal, sem engine externa) e **java.net.Socket** (partidas em rede local
> com jogadores humanos).

## Como usar este plano

1. Leia este `README.md` e a fase atual. As regras do jogo estão em
   [`plano-jogo`](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/00-indice.md);
   cada fase referencia os arquivos de regras e catálogos correspondentes.
2. Execute as fases **na ordem** (01 → 14). Cada fase é autocontida: tem
   objetivo, pré-requisitos, casos de uso, critérios de aceite, verificação e
   o **commit local** que a encerra. A próxima fase depende da conclusão da
   anterior.
3. Antes de programar regras com dados ausentes, leia
   [Divergências e dados pendentes](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md)
   (seção 19). **Não invente** conteúdo de cartas, mapa, atributos ou
   permissões: use marcadores claros (ex.: `TODO`, catálogos placeholder
   identificados) e registre o bloqueio.
4. Ao concluir uma fase, rode suas verificações, faça o commit local e informe
   o que foi feito, testado e o que ficou bloqueado.

## Decisões fixas do plugin

| Decisão | Valor |
| --- | --- |
| Caminho do plugin | `/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/plugin-mermar/` (raiz do NexusMod) |
| `plugin.id` | `mermar` |
| Pacote Java | `com.dsg.nexusmod.mermar` |
| Engine | **Swing + Java2D** — sem engine externa; `JPanel` pintado com `Graphics2D` |
| UI | **Swing/FlatLaf nativo do host** (FlatLaf `provided`); tabuleiro e HUD em Java2D |
| Rede | **java.net.Socket / ServerSocket** — servidor autoritativo no anfitrião |
| Modelo de estado | Servidor (anfitrião) detém o estado canônico; cada cliente recebe somente a visão autorizada (pública ou privada) |
| Git | **Apenas commits locais; nunca executar `git push`** |
| Conteúdo do jogo | Regras do [plano-jogo](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/00-indice.md); dados ausentes ficam como placeholder marcado |

## Sequência de fases

Pendências de conteúdo atuais: [Relatório de pendências de conteúdo](relatorio-pendencias-conteudo.md).
Plano de execução das pendências: [Plano de implementação das pendências](plano-implementacao-pendencias.md).
Validação da fase 14: [Relatório de validação](relatorio-validacao-fase-14.md).
Uso e operação do plugin: [plugin-mermar/README.md](../../plugin-mermar/README.md).

| Fase | Arquivo | Entrega |
| --- | --- | --- |
| 01 | [Escopo, scaffolding e tela Swing](prompt-01-escopo-scaffolding-swing.md) | Projeto Maven `plugin-mermar/` carregando com uma tela central Java2D mínima |
| 02 | [Inventário e catálogos](prompt-02-inventario-catalogos.md) | Estruturas de dados de capitães, navios, cartas e fichas, com placeholders marcados |
| 03 | [Sala e rede local (Socket)](prompt-03-sala-rede-socket.md) | Criar/entrar sala, conexão, framing, heartbeat e reconexão |
| 04 | [Preparação da partida](prompt-04-preparacao-partida.md) | Sorteio e distribuição secreta de capitães e navios, primeiro jogador |
| 05 | [Tabuleiro e informações](prompt-05-tabuleiro-informacoes.md) | Mapa com 17 zonas, portos, visão pública/privada coerente |
| 06 | [Rodadas, ações e movimento](prompt-06-rodadas-turnos-movimento.md) | Ciclo de rodada, turno com 3 ações, dados e navegação |
| 07 | [Comércio e portos](prompt-07-comercio-portos.md) | Venda, compra, estaleiro, modificações e recrutamento |
| 08 | [Missões, rumores e glória](prompt-08-missoes-rumores-gloria.md) | Objetivos, cartas, especialistas e efeitos |
| 09 | [Rastreio, mercantes e recompensas](prompt-09-rastreio-mercantes-recompensas.md) | Ataque mercante, reposição, recompensas e prêmios |
| 10 | [Eventos e NPCs](prompt-10-eventos-npcs.md) | Eventos, perseguição e comportamento dos NPCs |
| 11 | [Combate naval e de tripulação](prompt-11-combate.md) | Batalhas, localização de dano e armas especiais |
| 12 | [Saque e sucessão](prompt-12-saque-sucessao.md) | Espólio, morte, aposentadoria e navio capturado |
| 13 | [Vitória e encerramento](prompt-13-vitoria-encerramento.md) | Condições de fim, desempates e ouro enterrado |
| 14 | [Validação final e entrega](prompt-14-validacao-final-entrega.md) | Partidas completas em rede, regressão e documentação |

## Skills de apoio (padrão do repositório)

As fases usam duas skills criadas junto com este plano, registradas no
[catálogo de skills](../skills/README.md):

- [swing-jogo](../skills/swing-jogo/SKILL.md) — desenhar um tabuleiro Java2D
  numa tela central de plugin NexusMod.
- [rede-socket](../skills/rede-socket/SKILL.md) — comunicação em rede local com
  `java.net.Socket` dentro de um plugin NexusMod.

## Definição de pronto (produto)

- Uma partida do jogo base pode começar e terminar em rede local, dentro da
  janela principal do NexusMod, sem arbitragem manual das regras.
- Cada participante recebe somente as informações que as regras permitem.
- Desconexão e retomada não duplicam jogadas nem expõem segredos.
- Todos os casos de uso das fases 01–14 foram executados; divergências e
  conteúdo ausente estão registrados e não foram inventados.
- O plugin tem instruções de instalação, início, conexão, testes e limitações
  reais.

## Fora do escopo inicial

Expansões, módulos caseiros, variante solo, combate simplificado, jogo pela
internet, bots para substituir jogadores e qualquer conteúdo sem autorização de
uso/distribuição. A existência de arquivos desses temas na pasta de fontes não
os inclui no jogo base.
