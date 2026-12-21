# Plano de construção — Merchants & Marauders em rede local

## Objetivo

Construir uma versão digital do **jogo base**, com regras automatizadas e jogadores humanos na mesma rede local. Os jogadores fazem escolhas; o jogo valida e resolve as regras, preservando as informações secretas de cada pessoa. O controle dos NPCs durante combates segue o manual: é feito por outro jogador, com as restrições aplicáveis.

Esta é uma especificação funcional, não uma escolha de linguagem, plataforma, framework, protocolo ou banco de dados. Esses detalhes serão informados depois.

## Como uma IA deve executar este plano

1. Leia este índice, as [regras e mecânicas](regras-e-mecanicas.md), os catálogos de [capitães](capitaes.md), [navios](navios.md), [missões](missoes.md), [eventos](eventos.md), [glória](gloria.md) e [rumores](rumores.md), a [análise](01-analise-e-fontes.md) e a etapa atual. Use o Markdown como referência de desenvolvimento, sem depender de PDFs.
2. Execute as etapas na ordem abaixo. Cada etapa é um arquivo independente com objetivo, casos de uso e critérios verificáveis; a próxima depende da conclusão das anteriores, salvo indicação explícita.
3. Antes de programar, verifique se as decisões técnicas necessárias foram fornecidas. Não invente regras, conteúdo de cartas, dados do tabuleiro ou permissões de uso. Registre bloqueios e consulte o responsável.
4. Implemente cada caso de uso de ponta a ponta, incluindo apresentação, validação, integração e testes adequados à tecnologia escolhida. Preserve o funcionamento das etapas anteriores.
5. Ao concluir uma etapa, execute suas verificações e informe o que foi feito, o que foi testado e o que permanece bloqueado. Não marque como concluída uma etapa que dependa de conteúdo ausente ou regras não confirmadas.
6. Utilize exemplos e dados artificiais somente em testes ou protótipos claramente identificados. Eles não substituem o conteúdo completo do jogo base.

## Sequência

| Etapa | Arquivo | Entrega |
|---|---|---|
| 01 | [Análise e fontes](01-analise-e-fontes.md) | Escopo, regras centrais, fontes e pendências |
| 02 | [Inventário e conteúdo](02-inventario-conteudo.md) | Levantamento verificável do mapa e dos componentes |
| 03 | [Sala e rede local](03-sala-rede-local.md) | Criar e entrar na partida com jogadores reais |
| 04 | [Preparação da partida](04-preparacao.md) | Configuração inicial e distribuição secreta |
| 05 | [Tabuleiro e informações](05-tabuleiro-informacoes.md) | Visualização pública e privada coerente |
| 06 | [Rodadas, ações e movimento](06-turnos-movimento.md) | Ciclo de jogo, dados e navegação |
| 07 | [Comércio e portos](07-comercio-portos.md) | Venda, compra e demais serviços do porto |
| 08 | [Missões, rumores e glória](08-missoes-rumores-gloria.md) | Objetivos, cartas, especialistas e efeitos |
| 09 | [Rastrear, mercantes e recompensas](09-mercantes-recompensas.md) | Ataque mercante e consequências de pirataria |
| 10 | [Eventos e NPCs](10-eventos-npcs.md) | Eventos, perseguições e comportamento dos NPCs |
| 11 | [Combate naval e tripulação](11-combate.md) | Combates, armas e efeitos de danos |
| 12 | [Saque e sucessão](12-saque-sucessao.md) | Espólio, morte e aposentadoria |
| 13 | [Vitória e encerramento](13-vitoria-encerramento.md) | Condições de fim e desempate |
| 14 | [Validação final](14-validacao-final.md) | Partidas completas, rede, regressão e entrega |

## Definição de pronto do produto

- Uma partida do jogo base, com todos os componentes e efeitos confirmados, pode começar e terminar em rede local, sem arbitragem manual das regras.
- Cada participante recebe somente informações que as regras permitem; a interface apresenta claramente ações disponíveis, consequências e decisões pendentes.
- Fluxos de desconexão e retomada são tratados sem duplicar jogadas ou expor dados privados.
- Todos os cenários das etapas foram executados; divergências de fonte e conteúdo faltante foram resolvidas e registradas.
- O projeto tem instruções de instalação, início, conexão, testes e limitações reais, de acordo com a tecnologia posteriormente escolhida.

## Fora do escopo inicial

Expansões, módulos caseiros, variante solo, combate simplificado, jogo pela internet, bots para substituir jogadores e escolhas técnicas ainda não aprovadas. O fato de haver arquivos desses temas na pasta não os inclui automaticamente no jogo base.
