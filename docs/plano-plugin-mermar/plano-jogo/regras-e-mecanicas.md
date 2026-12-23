# Regras e mecânicas — jogo base

Este documento consolida, em redação funcional própria, as mecânicas identificadas nos materiais fornecidos para orientar a construção de uma versão digital em rede local. Usa-se **rodada** para o ciclo de evento e turnos dos participantes, e **turno** para as ações de um jogador.

## Status e limites

- **Escopo:** jogo base, com jogadores humanos, sem expansões, modo solo ou variantes caseiras.
- **Uso no desenvolvimento:** esta é a referência textual de regras. Não é necessário abrir um PDF para implementar as regras descritas aqui.
- **Não é uma base de dados completa:** ainda faltam o mapa exato, atributos de todas as embarcações e capitães, efeitos individuais e multiplicidades confirmadas das cartas e fichas. Não inventar esses dados nem declarar o jogo completo até que sejam disponibilizados e conferidos em formato utilizável.
- **Pontos em aberto:** a seção 19 registra divergências e lacunas. Não decidir silenciosamente.
- **Direitos:** a disponibilidade dos materiais não comprova autorização para reproduzir ou distribuir textos, imagens ou outros conteúdos. Este arquivo resume regras e não concede licenças.
- **Fonte de referência:** manual em português, páginas impressas 2–15; outras traduções e guia rápido foram usados como apoio. Os números de páginas servem apenas para rastreabilidade histórica.

## 1. Objetivo e visão geral

Cada jogador controla um capitão e uma embarcação no Caribe. É possível negociar, cumprir missões, investigar rumores, atacar mercantes e combater outros capitães ou personagens não jogadores, chamados **NPCs**.

A meta padrão é **10 pontos de glória**, somando a glória pública com os pontos secretos do ouro enterrado. Atingir a meta permite uma declaração de vitória; a rodada é terminada antes de determinar o vencedor, salvo as hipóteses de encerramento imediato descritas na seção 17.

No começo de cada rodada, resolve-se um evento. Em seguida, cada jogador realiza seu turno, em ordem. No próprio turno, pode gastar até três ações principais.

## 2. Componentes e conceitos

### 2.1 Tabuleiro

- Existem 17 zonas marítimas. Uma zona pode conter embarcações, mercador, porto e outros elementos.
- Estar no porto e estar no mar da mesma zona são posições diferentes.
- Cada porto tem características próprias, nacionalidade ou exceções que precisam constar no catálogo do tabuleiro.
- O jogo possui trilhas de glória, recompensas e mercadores, além de reservas de fichas e baralhos.

### 2.2 Capitão

Um capitão tem porto de origem, nacionalidade, habilidades especiais e quatro perícias:

| Perícia | Uso principal |
|---|---|
| Navegação | Manobras de combate e ataque a mercantes |
| Rastrear | Encontrar alvos e resolver alguns rumores |
| Liderança | Recrutamento e combate de tripulação |
| Influência | Contatos, rumores e certas missões |

Uma habilidade especial pode criar exceções. Sua descrição específica deve estar no catálogo de capitães confirmado.

### 2.3 Embarcação

O tipo determina os valores de rigidez, carga, tripulação, canhões e manobrabilidade. Os locais de impacto são casco, carga, mastros, tripulação e canhões.

- A rigidez estabelece o valor inicial de casco e mastros.
- Carga e tripulação indicam capacidades máximas; canhões indicam poder de fogo; manobrabilidade afeta ataques mercantes e combate.
- Os valores sujeitos ao limite geral não podem ultrapassar 5, inclusive após modificações.
- Cada jogador possui apenas uma embarcação por vez.
- Tipos: escuna, caravela, fragata, galeão e Man-o-War. Escuna e caravela são as escolhas iniciais; o Man-o-War não é comprado no estaleiro.

### 2.4 Pirataria e recompensas

Um capitão jogador com ao menos uma recompensa de alguma nação é considerado pirata. Os NPCs piratas também são piratas; mercadores são não piratas. **Recompensa** é o nível de procura atribuído por uma nação; **prêmio** é o ouro recebido ao derrotar um alvo elegível.

### 2.5 Cartas e fichas

O inventário informado no manual é:

| Família | Quantidade |
|---|---:|
| Eventos | 34 |
| Glória | 70 |
| Capitães | 16 |
| Carga | 64 |
| Embarcações | 20 |
| Rumores | 25 |
| Missões | 25 |
| Fichas de demanda | 24 |
| Fichas de mercador | 17 |
| Modificações de embarcação | 16 |
| Armas especiais | 12 |
| Fichas de recompensa | 20 |

Os totais não provam que todos os dados e efeitos estejam disponíveis nos arquivos recebidos. A conferência individual continua necessária.

## 3. Informação pública e privada

1. A posição das embarcações, o capitão revelado, as recompensas, as missões expostas e a glória da trilha são públicos, salvo efeito específico.
2. Cartas na mão, rumor não revelado, carga e valores de ouro devem seguir as regras de segredo e revelação aplicáveis; não divulgar o estado interno completo aos outros clientes.
3. Ganhos e gastos de ouro são anunciados quando as regras exigem, mas o total exato a bordo é normalmente privado.
4. Ao enterrar ouro, anuncia-se que houve um enterro; a quantia e o total enterrado permanecem secretos até uma revelação exigida.
5. Durante uma seleção de alvo de NPC, o sistema pode comparar informações privadas sem revelá-las indevidamente.
6. Descartes e revelações tornam públicos os dados que a regra ou o efeito aplicável mandar revelar. A visibilidade de cada carta e efeito individual deve ser conferida no catálogo.

## 4. Dados e testes de perícia

Cada dado tem seis faces equiprováveis: números de 1 a 4 e duas faces de sucesso, representadas por caveiras. Normalmente rola-se a quantidade de dados indicada pela perícia, ajustada por efeitos válidos.

- Um teste comum tem sucesso com pelo menos uma caveira.
- Alguns efeitos utilizam a **quantidade** de sucessos, não apenas sucesso ou falha.
- Em disputas de combate, compara-se primeiro a quantidade de sucessos; quando a regra mandar desempatar, soma-se o valor das faces numéricas, isto é, dos dados que não foram sucesso.
- Se não houver sucessos em um embate de navegação, ninguém vence o embate. As particularidades da batalha estão na seção 13.
- O sistema deve preservar e exibir os resultados às pessoas autorizadas e permitir testes controlados sem interferir na aleatoriedade das partidas reais.

## 5. Preparação

### 5.1 Mesa

1. Embaralhar os baralhos apropriados; cartas de embarcação ficam disponíveis separadamente.
2. Distribuir aleatoriamente uma ficha de demanda e uma modificação virada para baixo junto a cada porto. As demandas restantes ficam na reserva. Na versão digital do `plugin-mermar`, os tokens de demanda são sempre públicos (virados para cima), tanto na distribuição inicial quanto na reposição.
3. Colocar uma ficha de mercador virada para baixo em cada uma das 17 zonas marítimas, inclusive a zona sem porto.
4. Revelar duas missões e colocá-las nos locais indicados.
5. Iniciar em zero a glória pública de todos e manter as demais reservas preparadas.

### 5.2 Jogadores

1. Cada jogador recebe aleatoriamente um capitão e escolhe em segredo uma escuna ou uma caravela.
2. Quando todos terminarem, revelar simultaneamente os capitães e as embarcações escolhidas.
3. Colocar cada navio no porto de origem do respectivo capitão.
4. Ajustar os locais de impacto aos valores iniciais do navio; tripulação começa conforme a embarcação.
5. Entregar 10 ouros e uma carta de glória a cada jogador.
6. Sortear o primeiro jogador usando uma escolha aleatória equivalente ao procedimento das cartas de capitão.

O intervalo permitido de jogadores ainda não está confirmado. A sala deve obedecer ao intervalo que vier a ser validado, sem inferi-lo exclusivamente pela quantidade de componentes.

## 6. Rodada e turno

### 6.1 Início de rodada

1. Antes de comprar o evento, verificar a trilha de mercadores e repor as fichas quando aplicável, conforme seção 10.
2. Se não existir carta de evento para comprar, encerrar imediatamente a partida.
3. Comprar o evento; ativar e mover os NPCs indicados, na ordem dos ícones.
4. Resolver o efeito do evento no momento indicado: imediatamente, durante turnos ou no fim da rodada. Manter ou descartar a carta conforme seu efeito.
5. Jogadores realizam seus turnos em ordem, começando pelo primeiro jogador.

### 6.2 Turno do jogador

O jogador dispõe de até três ações principais, podendo combinar:

- **Mover:** deslocar-se para zona adjacente ou entre porto e mar.
- **Rastrear:** tentar encontrar um alvo elegível na zona.
- **Ação de porto:** realizar atividades portuárias estando no porto.

Efeitos obrigatórios, decisões reativas, batalhas e janelas de carta devem ser concluídos na ordem correta antes de a ação suspensa prosseguir. O jogador pode encerrar seu turno sem gastar todas as ações. A ação de porto é limitada a uma por turno.

## 7. Movimento

1. Uma ação move uma embarcação entre zonas marítimas adjacentes, ou entre um porto e o mar de sua própria zona.
2. Sair de um porto, atravessar para uma zona adjacente e entrar no porto de destino custa três ações.
3. Não atravessar fronteiras que não sejam adjacentes no mapa confirmado.
4. Aplicar proibições de porto decorrentes de recompensas, as exceções e os efeitos locais.
5. Ao deixar um porto, a carga precisa respeitar a capacidade atual do navio; descartar o excedente conforme a regra aplicável.
6. A entrada no mar com NPC hostil pode causar rastreio e combate antes da continuação da jogada.

## 8. Ação de porto

Uma ação principal de porto permite realizar atividades portuárias. Cada atividade pode ser executada uma vez nessa ação e precisa terminar antes de outra começar. Se houver venda, ela deve ser a primeira atividade. As demais podem ser escolhidas na ordem desejada.

### 8.1 Vender mercadorias

- Selecionar cargas para venda. O preço normal é 3 ouros por carta.
- A mercadoria correspondente à demanda do porto vale 6 ouros por carta.
- Após vender a mercadoria em demanda, substituir aleatoriamente a ficha de demanda por uma da reserva; não efetuar novas vendas nesse turno depois da troca. Na versão digital do `plugin-mermar`, os tokens de demanda são sempre públicos (virados para cima), inclusive os repostos.
- Vender pelo menos três cartas da mercadoria demandada na mesma venda rende um ponto de glória e uma carta de glória.
- As cargas vendidas vão para o descarte apropriado.

### 8.2 Comprar mercadorias

1. Consultar seis cartas de carga disponíveis em segredo. Descartar e substituir cartas da mercadoria em demanda conforme a regra do mercado.
2. A oferta de um tipo tem preço unitário de 3 ouros com uma carta, 2 com duas e 1 com três ou mais. **A base exata da contagem tem divergência de tradução; veja seção 19.**
3. Escolher as cartas, pagar e guardar as compradas; descartar as demais.
4. Ao comprar no mesmo porto em turnos consecutivos, consultar somente três cartas no turno subsequente.
5. A carga pode exceder temporariamente a capacidade enquanto o jogador estiver no porto; é necessário ajustá-la ao sair. Na versão digital do `plugin-mermar`, a compra no porto não ultrapassa a capacidade disponível do navio; excedentes vindos de outras fontes continuam sendo descartados ao sair.
6. Quando o baralho de carga acabar, embaralhar o descarte disponível para formar um novo baralho.

O procedimento físico de mostrar cartas a outro jogador para conferir preço serve à verificação; a versão digital deve validar a compra sem revelar informações que o adversário não tenha direito de receber.

### 8.3 Estaleiro

| Serviço ou navio | Compra | Venda |
|---|---:|---:|
| Escuna | 10 | 5 |
| Caravela | 10 | 5 |
| Fragata | 35 | 10 |
| Galeão | 35 | 10 |
| Reparo, por ponto | 2 | — |
| Modificação | 3 | +1 no valor do navio |
| Arma especial, por ficha | 3 | 1 |

- Reparos cobrem danos dos locais, exceto tripulação, recuperada por recrutamento.
- Ao comprar um navio, vender o anterior na mesma operação; ajustar seu preço em +1 por modificação e -1 por ponto de dano, sem contar perda de tripulação.
- Transferir a tripulação para o novo navio, respeitando sua capacidade. Modificações geralmente não são transferíveis; efeitos de porto podem permitir exceção.
- Não vender um navio se não for possível concluir a compra de outro.
- Man-o-War não pode ser comprado ou vendido; pode ser adquirido por abordagem e abandonado ao adquirir outro navio.
- A primeira compra de fragata ou galeão por cada capitão gera um ponto e uma carta de glória.
- Armas especiais custam 3 ouros cada; é permitido possuir uma de cada tipo.

### 8.4 Modificações

O porto pode ter uma modificação disponível; sua ficha é revelada publicamente assim que um capitão atraca no porto (e também ao abrir uma ação de porto). Não é permitido ter duas modificações do mesmo tipo. Após a compra, aquele porto fica sem essa ficha.

| Modificação | Efeito geral |
|---|---|
| Dormitórios extras | Aumenta a capacidade de tripulação em 1; a tripulação extra precisa ser recrutada |
| Velas e amarrações avançadas | Aumenta a manobrabilidade em 1 |
| Casco reforçado | Pode absorver um impacto após a localização ser determinada; reativação custa 3 ouros no porto |
| Porão estendido | Aumenta a capacidade e o local de carga em 1 |
| Puas | Pode causar um impacto após declaração de fuga; é reativada depois do combate |
| Abertura para canhão extra | Aumenta a capacidade e o local de canhões em 1 |
| Canhões giratórios | Podem causar impacto em tripulação no combate de abordagem, conforme seu teste |
| Armas de longo alcance | Disparam antes da primeira rodada naval, conforme o teste e as restrições do efeito |

Respeitar o limite de 5 e os detalhes e condições de cada ficha confirmada. Quando uma embarcação modificada é vendida, afundada ou abandonada, redistribuir suas modificações em portos elegíveis conforme a regra; há exceções locais a conferir no catálogo.

### 8.5 Recrutar

Testar liderança. No sucesso, completar a tripulação até a capacidade; na falha, permitir contratação por 2 ouros por tripulante. Não ultrapassar a capacidade atual.

### 8.6 Obter rumor, reivindicar missão e enterrar ouro

Essas atividades seguem, respectivamente, as seções 9 e 17. Enterrar ouro é permitido no porto de origem, salvo efeito ou regra local específica confirmada.

## 9. Missões, rumores, glória e especialistas

### 9.1 Missões

- Cada missão tem porto de reivindicação, requisitos e benefício.
- Uma tentativa frustrada deixa a missão disponível, salvo instrução contrária da carta. Uma nova tentativa de reivindicação no mesmo porto aguarda o próximo turno e outra ação de porto.
- Quando uma missão é reivindicada, ela fica visível ao jogador e aos demais; revelar uma nova missão no local correspondente, enquanto houver carta disponível.
- O limite normal é uma missão por jogador. Ao reivindicar uma nova, escolher qual conservar conforme a regra.
- Concluir a missão concede um ponto de glória e uma carta de glória, além de seus benefícios.

### 9.2 Rumores

- Pagar 2 ouros e testar influência para tentar obter um rumor.
- No sucesso, comprar e manter a carta em segredo. O limite normal é uma; ao receber outra, escolher qual manter e devolver o rumor rejeitado ao baralho para embaralhamento.
- Para investigar, cumprir local, ação e teste indicados na carta. Revelar a carta quando exigido.
- Falha no teste significa rumor falso e descarte; sucesso resolve o efeito e normalmente descarta a carta, salvo disposição diferente.
- Um rumor verdadeiro resolvido rende um ponto e uma carta de glória.
- Aplicar habilidades específicas que alterem limites ou condições.

### 9.3 Glória

As realizações gerais que geram um ponto de glória pública e uma carta incluem:

1. Derrotar e sobreviver a um combate contra outro jogador ou NPC.
2. Vender pelo menos três cartas da mercadoria em demanda em uma venda.
3. Saquear com sucesso pelo menos 12 ouros em um ataque mercante.
4. Completar missão.
5. Resolver rumor verdadeiro.
6. Comprar fragata ou galeão, uma vez por capitão.

O ouro enterrado contribui separadamente como pontuação secreta; não gera automaticamente carta de glória no momento do enterro.

### 9.4 Cartas de glória e especialistas

- O limite normal da mão é quatro cartas. Ao comprar uma quinta, escolher uma para descartar antes de jogar qualquer uma delas.
- Fora do combate, cartas podem ser usadas no turno do dono conforme seus textos. Em combate, somente efeitos permitidos naquela janela de combate são válidos.
- Para efeitos no turno de outro jogador, respeitar as janelas de anúncio, oportunidade dos demais participantes e ordem de resolução. Em combate, a ordem de resolução começa pelo agressor quando aplicável.
- Especialistas são contratados conforme os custos e condições de suas cartas, ficam expostos e aplicam seus efeitos enquanto válidos. Pode-se contratar mais de um especialista, mas não dois do mesmo tipo.
- O catálogo precisa informar gatilhos, escolhas, custo, duração, descarte, visibilidade e efeitos individuais; não presumir que o título de uma carta define seu comportamento.

## 10. Rastreio e ataque mercante

### 10.1 Rastrear

O jogador escolhe um alvo na mesma zona: outro jogador no mar, um NPC ou a ficha de mercador. Testa a perícia Rastrear; uma falha ainda consome a ação. Um mesmo alvo não pode ser rastreado duas vezes no mesmo turno, mas outro alvo pode ser escolhido.

No sucesso contra jogador ou NPC, inicia-se o fluxo de combate. No sucesso contra mercador, aplica-se o procedimento abaixo.

### 10.2 Encontrar o mercador

1. Remover e revelar a ficha para conhecer sua nacionalidade.
2. Oferecer a escolha de nacionalidade prevista entre a ficha e a zona, se houver alternativa válida.
3. O jogador decide se ataca ou deixa o mercador partir. Ao deixar partir, a ficha encontrada permanece na zona e fica revelada para todos os jogadores. Ao atacar, a ficha encontrada segue para a trilha de mercadores.
4. Ao optar pelo ataque, receber imediatamente a recompensa da nação afetada.
5. Um ataque mercante não pode ser realizado se algum local de impacto do navio atacante estiver destruído.

### 10.3 Resolver ataque

1. Revelar três cartas de carga.
2. Testar navegação. Cada sucesso pode ser gasto, um de cada vez, para adicionar uma carta, descartar uma carta ou trocar uma carta. Uma carta recém-comprada pode ser alterada por outro sucesso.
3. Após o teste, armas especiais podem ser gastas para converter falhas em sucessos; aplicar uma conversão por ficha utilizada.
4. Nas cartas restantes, aplicar os ícones de impacto aos locais indicados, inclusive se o mercador fugir.
5. Somar os valores dos ícones de fuga. Se essa soma for igual ou superior à manobrabilidade do atacante, o mercador escapa.
6. O ataque somente tem êxito se o mercador não escapar **e** nenhum local do atacante for destruído; casco destruído causa morte. A frase resumida de uma tradução é ambígua, mas os exemplos e efeitos exigem ambas as condições.
7. No sucesso, somar os valores de saque em ouro e permitir guardar as cargas restantes dentro da capacidade. Um saque de 12 ou mais ouros concede glória.

### 10.4 Reposição de mercadores

No início da rodada, **antes do evento**, se houver oito fichas na trilha de mercadores, redistribuir as fichas sem olhar para restabelecer uma por zona. A reposição não ocorre imediatamente ao colocar a oitava ficha no meio de uma rodada.

## 11. Recompensas e prêmios

### 11.1 Receber e remover recompensa

- Iniciar combate contra um não pirata, inclusive ataque mercante, gera uma recompensa da nação afetada.
- Derrotar uma embarcação naval gera outra recompensa da nação da embarcação, mesmo que já tenha havido uma ao iniciar a batalha.
- Cada nação tem trilha própria; o valor máximo é 5 por nação.
- Alguns efeitos permitem perdão ou redução. Ao chegar a zero em uma nação, retirar a respectiva recompensa.

### 11.2 Consequências

- Em regra, não se entra nos portos de uma nação que procura o capitão.
- O porto de origem é uma exceção; Port Royal e outras situações podem ter regras e testes próprios.
- Navios navais podem perseguir capitães procurados; NPCs piratas não perseguem capitães que já sejam piratas.
- A nacionalidade do capitão e guerras em vigor também podem influenciar hostilidade e elegibilidade a prêmios.

### 11.3 Prêmios

- Ao derrotar um jogador pirata, cada nível de recompensa elegível vale 5 ouros, observadas as restrições da nação pagadora e da guerra em vigor.
- Um não pirata que derrota um NPC pirata recebe 5 ouros por escuna ou 15 por fragata, nas condições do jogo.
- O cálculo é distinto de receber recompensa por uma ação hostil.

## 12. Eventos e NPCs

### 12.1 Entrada e substituição

- Eventos podem colocar navios navais e piratas em jogo no local e no momento determinados.
- Em regra, há no máximo um navio naval por nação e dois navios piratas de NPC em jogo: uma escuna e uma fragata.
- Um evento de NPC de um tipo já presente pode substituir o capitão ativo e movimentar o navio conforme a carta, preservando a pilha anterior para possível retorno.
- O retorno após derrota e sua localização e momento seguem o evento e a regra de substituição; consultar o catálogo completo de efeitos antes de implementar exceções.

### 12.2 Prioridade de perseguição

NPCs navais priorizam:

1. Capitães com recompensa da própria nação naval.
2. Capitães com recompensas de outras nações.
3. Em guerra, capitães da nacionalidade inimiga.

NPCs piratas priorizam capitães não piratas, nesta ordem:

1. Com ouro a bordo.
2. Com carga a bordo.
3. Sem ouro nem carga.

Quando houver vários alvos elegíveis, comparar a intensidade da primeira prioridade, depois da segunda e da terceira. Persistindo empate completo, escolher aleatoriamente. A busca compara dados reais sem os divulgar.

### 12.3 Movimento e rastreio

- Um NPC ativado pelo evento normalmente segue sua direção; se ela não estiver disponível, procura a próxima direção possível no sentido horário.
- Se houver alvo elegível na mesma zona ou em zona adjacente, a perseguição tem prioridade sobre a direção; o NPC termina na zona do alvo. Um alvo no porto pode influenciar a perseguição sem ser automaticamente atacado ali.
- NPC hostil rastreia quando o jogador entra em sua zona marítima, inclusive ao sair do porto, ou inicia seu turno no mar nessa zona.
- Para um capitão naval, usar no rastreio o maior entre a perícia indicada e o nível de recompensa que o alvo tem daquela nação.
- NPCs piratas não rastreiam jogadores em zona compartilhada com navio naval; dois Man-o-Wars associados à guerra na mesma zona não rastreiam jogadores.
- Caso vários NPCs hostis encontrem o mesmo jogador, determinar aleatoriamente a ordem das batalhas.

### 12.4 NPC em combate

Outro jogador controla as decisões de combate do NPC, seguindo as regras; o sistema continua responsável pela validação e resolução. Se houver disputa sobre quem controla, aplica-se a escolha prevista entre os jogadores, incluindo o participante à esquerda como padrão do jogo físico.

O NPC só pode escolher fuga se tiver menos canhões **ou** menos tripulação que o oponente. Se sobreviver, seus danos são restaurados para o próximo combate. A escolha de um controlador digital e o tratamento de sua desconexão são decisões de produto, não substituem essa regra por um bot.

## 13. Combate

### 13.1 Rodada naval

1. O agressor declara primeiro. Na primeira rodada, a única ação é atirar; nas posteriores, podem existir atirar, abordar ou fugir.
2. Cada capitão testa navegação. A embarcação com manobrabilidade pelo menos 2 pontos maior recebe um dado adicional, sujeito à confirmação descrita na seção 19.
3. Comparar sucessos; em empate com sucessos, comparar a soma dos dados numéricos. Se persistir empate, ninguém vence a disputa; resolver tiros aplicáveis antes da próxima rodada.
4. **Atirar:** quem vence causa um impacto por canhão; quem perde ou empata causa um impacto por sucesso, limitado ao seu número de canhões.
5. **Abordar:** quem vence aborda, respeitando a aplicação de tiros e as condições de sobrevivência e tripulação.
6. **Fugir:** quem vence foge se o oponente não tiver obtido sucesso. Se ambos escolherem fugir, o combate termina sem disputa, observados efeitos como Puas.
7. Se nenhum participante obteve sucesso, ninguém vence a disputa e inicia-se nova rodada, após qualquer efeito aplicável.

Os impactos de canhão da mesma rodada são simultâneos: perder um canhão ou afundar nessa rodada não elimina o disparo já devido.

### 13.2 Localização e dano

Para cada impacto de canhão, rolar um dado de localização:

| Resultado numérico | Local atingido |
|---|---|
| 1 | Carga |
| 2 | Mastros |
| 3 | Tripulação |
| 4 | Canhões |

Resultados de sucesso normalmente permitem ao alvo escolher entre os cinco locais, incluindo casco. Resolver impactos numéricos antes dos de sucesso. Um impacto reduz o local em um ponto; ao chegar a zero, o local é destruído. Novos impactos nesse local são direcionados ao casco, salvo exceção aplicável.

| Local | Efeito de dano ou destruição |
|---|---|
| Casco | Ao ser destruído, o navio afunda e o capitão morre |
| Carga | Cada dano reduz a capacidade; descartar aleatoriamente cargas que excedam a capacidade por esse dano |
| Mastros | Destruídos: apenas um dado no embate de navegação e apenas a ação de atirar |
| Tripulação | Destruída: não pode escolher abordagem e perde automaticamente combate de tripulação iniciado |
| Canhões | Menos poder de fogo para cada dano; destruídos, não causam impactos de canhão |

Um navio sobrevivente ainda pode navegar com locais destruídos, mas continua sujeito aos efeitos de combate e não pode realizar ataque mercante até reparar.

### 13.3 Armas especiais

- **Ganchos:** após a disputa de navegação em que o jogador escolheu abordar, pode descartar a ficha para repetir qualquer quantidade de seus dados.
- **Tiros de corrente:** após rolar localizações, a ficha direciona os impactos de sucesso aos mastros; aplicar a exceção que impede transferir ao casco impactos em mastros destruídos nessa rodada de uso.
- **Tiros de estilhaços:** funciona de forma equivalente direcionando sucessos à tripulação, com a exceção correspondente de transferência ao casco.
- Uma ficha de arma especial também pode ser consumida como conversão de falha em sucesso no ataque mercante, conforme seção 10.

### 13.4 Abordagem e combate de tripulação

Impactos de canhão devidos são aplicados antes de iniciar combate de tripulação. Se quem tentava abordar afundar, morre; se perder a última tripulação, a batalha naval continua. Danos aos mastros depois de vencer a manobra não desfazem, por si só, a abordagem.

Em cada rodada de tripulação:

1. Ambos testam liderança simultaneamente.
2. Cada sucesso causa um impacto à tripulação inimiga, limitado à quantidade de tripulação de quem causa dano antes da rolagem.
3. Perder toda a tripulação implica perder a batalha e a morte do capitão, sujeito ao desempate abaixo.
4. Se ambos perderem sua última tripulação na mesma rodada, vence quem obteve mais sucessos; em empate, comparar a soma dos dados numéricos. Persistindo empate, o combate termina sem vencedor.

Algumas missões e rumores podem iniciar combate de tripulação diretamente. Armas, especialistas, cartas e habilidades podem atuar em momentos específicos.

## 14. Saque e navio capturado

### 14.1 Jogador derrotado

Ao vencer um combate de tripulação contra outro jogador, o vencedor pode saquear os itens permitidos: ouro a bordo, cargas, cartas de glória, rumor, armas especiais, especialistas e navio. Respeitar limites e escolhas de transferência. A missão do derrotado é descartada. Especialistas aceitos podem ser transferidos sem custo; os demais são descartados.

Afundar um navio não equivale automaticamente a uma vitória por abordagem para fins de saque. Aplicar o prêmio elegível ao derrotar um pirata.

### 14.2 Embarcação naval

Ao vencer sua tripulação:

1. Comprar três cargas e somar seus valores de saque para determinar o ouro.
2. Descartar aleatoriamente uma carga para cada impacto recebido no local de carga do navio derrotado.
3. As cargas restantes podem ser aproveitadas conforme capacidade; permitir reivindicar o navio quando elegível.

### 14.3 NPC pirata e captura

NPCs piratas não possuem ouro nem carga para saquear; pode haver prêmio pela derrota, conforme seção 11.

Após vencer combate de tripulação contra NPC ou jogador, o vencedor pode abandonar seu navio e reivindicar o do adversário. Pode transferir carga, ouro, armas especiais e cartas conforme limites, mas não as modificações do antigo navio, salvo regra expressa aplicável. O jogador não passa a controlar dois navios.

## 15. Morte, sucessão e aposentadoria

### 15.1 Morte

Após resolver o saque devido, descartar capitão, cartas e embarcação restantes, posses a bordo e recompensas, conforme aplicável. Manter glória pública e ouro enterrado; este passa a estar no porto de origem do novo capitão.

O jogador recebe outro capitão e retorna no próximo turno aplicável. Preparar novamente navio e carta inicial:

- Se houver NPC pirata na zona de origem do capitão sorteado, pode-se sortear outro.
- Sem ouro enterrado, receber 10 ouros do jogo.
- Com menos de 10 ouros enterrados, pegar todo esse ouro e receber do jogo a diferença até 10.
- Com 10 ou mais enterrados, não receber os 10 ouros iniciais do jogo; aplicar a escolha e movimentação de ouro permitidas no porto de origem.

Se um capitão morrer e não houver capitão substituto, a partida termina imediatamente.

### 15.2 Aposentadoria

Um jogador que inicia seu turno em um porto pode aposentar o capitão **antes de executar qualquer ação**. No turno seguinte, segue a preparação de sucessão prevista para morte. Não permitir aposentadoria no mar ou após já ter agido.

## 16. Ouro enterrado

- A ação normal de enterrar ocorre no porto de origem. Escolher quanto do ouro a bordo será colocado no tesouro.
- Anunciar o ato sem revelar a quantia aos demais.
- No próprio porto de origem, o jogador pode gastar ouro a bordo ou enterrado, conforme as regras.
- Cada grupo completo de 10 ouros enterrados vale um ponto de glória secreto, até o limite de cinco pontos na meta padrão de 10.
- Recalcular a pontuação secreta quando o ouro enterrado variar. Ela não é movida para a trilha pública no momento do depósito.

## 17. Final da partida e desempates

### 17.1 Declaração de vitória

Um jogador que alcança pelo menos 10 pontos considerando glória pública e pontos secretos pode declarar a meta. Revela-se o necessário para verificar a declaração; os demais completam seus turnos da rodada.

Ao final, se mais de um jogador tiver atingido ao menos 10 pontos, comparar **primeiro a glória na trilha pública**, sem os pontos do ouro enterrado. Se persistir empate, comparar a quantidade de ouro enterrado. Se ainda houver empate, declarar vencedores conjuntos.

Exemplo de fronteira: A tem 8 pontos públicos e 20 ouros enterrados; B tem 7 públicos e 50 ouros enterrados. Ambos atingem a meta; A vence pela glória pública, mesmo que B tenha mais pontos totais.

### 17.2 Encerramento imediato

A partida termina imediatamente quando:

1. Não há carta de evento para comprar no início da rodada; ou
2. Um capitão morre e não existe capitão substituto.

Nessas hipóteses, vence quem tiver mais pontos de glória, incluindo os pontos secretos. Para desempates, comparar glória pública e depois ouro enterrado; empate persistente produz vencedores conjuntos.

Não permitir novas ações depois do resultado. A apresentação deve explicar a condição de encerramento e o desempate utilizado.

## 18. Requisitos digitais derivados

Estes itens são adaptações de produto, não regras adicionais do jogo físico:

- Manter uma única situação de partida coerente entre todos os dispositivos da rede local.
- Validar turno, identidade, custo, local, alvos, limites e decisões pendentes antes de aplicar uma ação.
- Separar a visão pública das visões privadas; não enviar segredos de outros jogadores junto com a atualização pública.
- Registrar decisões pendentes, janelas de reação e resultados de dados para que uma reconexão não repita um efeito ou uma rolagem.
- Ao desconectar alguém necessário para uma decisão, aguardar sem escolher automaticamente, até que exista política de recuperação aprovada.
- Deixar em aberto tecnologia, descoberta de sala, armazenamento, perda definitiva do anfitrião e abandono permanente.

## 19. Divergências e dados pendentes

| Item | Situação | Ação necessária |
|---|---|---|
| Preço de mercadorias | O manual principal descreve o desconto pela quantidade de cartas iguais **na oferta sorteada**; a tradução alternativa descreve pela quantidade **comprada**. | Confirmar interpretação oficial antes de implementar; manter testes que distingam comprar uma de uma oferta de três. |
| Manobrabilidade | Uma passagem geral sugere razão, enquanto a seção específica de combate informa diferença de 2 ou mais. | Usar diferença de 2 como referência provisória, sujeita à confirmação. |
| Mapa | Existem 17 zonas, mas adjacências, direções, portos, nacionalidades e efeitos locais não foram inventariados integralmente. | Disponibilizar catálogo conferido em formato textual ou estruturado. |
| Cartas e capitães | Os catálogos reúnem [16 capitães](capitaes.md), [25 missões](missoes.md), [34 eventos](eventos.md), [70 cartas de glória](gloria.md) e [25 rumores](rumores.md). Ainda há divergências e falta confirmação individual de efeitos, atributos, cópias, gatilhos e direitos; as cartas de carga ainda não estão inventariadas integralmente. | Disponibilizar e conferir catálogo próprio autorizado em formato utilizável. |
| Embarcações e fichas | O [catálogo de navios](navios.md) registra os cinco tipos e 20 cartas identificadas; faltam conferência de correspondência com o jogo base, limites de miniaturas e inventário completo de fichas e efeitos. | Completar e conferir o inventário antes de declarar cobertura do jogo base. |
| Quantidade de jogadores | O mínimo permitido ainda não foi confirmado. | Confirmar intervalo de participantes. |
| Casos de esgotamento e colisão de efeitos | Nem todo baralho esgotado, exceção de carta ou interação foi detalhado neste resumo. | Registrar regra confirmada por caso e teste correspondente; não aplicar fallback inventado. |
| Conteúdo protegido | Não há licença de reprodução ou distribuição comprovada. | Usar conteúdo autorizado e verificar direitos antes da distribuição. |

Os casos de uso e testes sequenciais estão no [índice do plano](00-indice.md). Em caso de conflito, não presumir que um resumo resolve uma regra específica em aberto: registrar a divergência e pedir uma decisão.

### 19.1 Decisões formalmente bloqueadas — registro da Sessão 00 (21/12/2026)

Nenhuma fonte autorizada nova foi apresentada em 21/12/2026. As decisões
DR-01..DR-08 continuam em aberto e foram registradas como bloqueadas; o
detalhamento, os pontos de código/teste e o inventário de esgotamento de
baralhos estão no
[relatório de pendências](../relatorio-pendencias-conteudo.md#sessão-00--decisões-e-conferência-de-conteúdo-registro).
Responsável pendente: dono do projeto e/ou fonte autorizada do manual do jogo
base.

| ID | Decisão | Estado atual (provisório) | Confirmação necessária |
|---|---|---|---|
| DR-01 | Preço de compra (`OFERTA` vs `COMPRA`) | `InterpretacaoPrecoCompra.OFERTA` padrão; `Partida.definirInterpretacaoPrecoCompra`; testes distinguem 1 de oferta 3. | Interpretação oficial do manual principal vs tradução alternativa. |
| DR-02 | Manobrabilidade | `Combate.DIFERENCA_MANOBRABILIDADE_BONUS = 2`. | Página 4 (“duas ou mais vezes”) vs página 14 (diferença ≥ 2) e erratas. |
| DR-03 | Quantidade de jogadores | `rede.properties` 2–5 com `intervaloConfirmado=false`; recusa fora do intervalo. | Mínimo/máximo oficiais. |
| DR-04 | Esgotamento de baralhos e colisão de janelas | Casos parciais implementados (evento encerra com `SEM_CARTA_EVENTO`; carga reembaralha descarte; uma decisão pendente por vez); casos não decididos bloqueados. | Regra confirmada por baralho/ficha esgotado e para simultaneidade/conflito de janelas. |
| DR-05 | Prêmios e guerra | `premioElegivel` exclui nações em guerra com a nacionalidade do vencedor; trilha de recompensas placeholder. | Restrições oficiais da nação pagadora e da guerra em vigor. |
| DR-06 | Saque e navio do sucessor | `Saque` preserva oportunidade e aplica limites provisórios; `Sucessao` usa escolha inicial ou `definirNavioSucessao`. | Limites exatos de itens saqueáveis e momento de definir o navio do sucessor. |
| DR-07 | Ouro enterrado: gasto e exceções locais | Gasto no porto de origem pode consumir ouro a bordo e saldo enterrado; fora dele só a bordo; `fonteOuro=ENTERRADO` opcional. | Limites por local/tipo de compra e exceções locais de enterro (portos de capitães). |
| DR-08 | Port Royal e exceções de porto proibido | `portoPermitido` usa porto de origem, `ehPortRoyal` (id/nome) e `excecaoPortoProibido`; guerra tratada separadamente. | Regra exata de Port Royal e demais exceções, após CM-01. |

**Revisão da Sessão 06 (21/12/2026):** as decisões DR-02, DR-06 e DR-07
continuam bloqueadas. A regra provisória de manobrabilidade (diferença ≥ 2),
os limites de saque/sucessão e o gasto do ouro enterrado no porto de origem
foram revalidados com testes; a seleção item a item de saque (domínio/rede) e a
escolha de subconjunto de dados por ganchos foram implementadas sem alterar os
bloqueios de conteúdo (CM-05/CM-09/CM-10) nem ampliar locais/tipos do ouro
enterrado.

### 19.2 Divergências de identidade e grafia (CM-15)

Registradas com IDs e alternativas; nenhuma correção foi aplicada sem fonte
autorizada. Detalhes no
[relatório de pendências](../relatorio-pendencias-conteudo.md#sessão-00--decisões-e-conferência-de-conteúdo-registro).

| Divergência | Afetados | Alternativas em aberto |
|---|---|---|
| Grafias do mapa e Maracaibo | `Trinidade`, `Mar do Carige`, `Mar do caribe`, `Totuga`, `Base-Terre`; `O - Petite Goave` repetida; `Maracaibo` fora das 17 zonas. | Normalizar grafias, remover duplicata e confirmar Maracaibo. |
| Laurens de Graaf | N05 (Curaçao; 3/1/3) e N09 (Nassau; 3/2/2). | Mesmo personagem em duas cartas ou erro em uma delas. |
| Adrien van Obdam | G56 (Comissário, St. Maarten) e G57 (Médico, Curaçao). | Manter como impresso ou corrigir nome/tipo. |
| G63 Andrew Cobb | Mestre carpinteiro com efeito de repetição de Navegação de mestre em velejar. | Efeito de carpinteiro (como G62) ou correção de tipo/carta. |
| G55/G56 — negação | Comissário de bordo e imunidade de Malandragem. | “Podem” vs “não podem” afetar negativamente; escopo do bônus. |
| R20/R21 — símbolo | Símbolo de porto com texto de Rastrear no mar. | Prevalecer símbolo ou texto. |
| Gaspar de Rivera | “Vantagem” vs “recompensas”. | Confirmar versão, condição e navio espanhol acionador. |

**Conteúdo protegido (CM-14):** o JAR do plugin foi inspecionado em 21/12/2026 e
contém somente classes e recursos placeholder, sem PDF, imagem ou texto oficial
protegido; a autorização de uso/distribuição por família continua pendente.
