# Fase 04 — Preparação da partida

**Objetivo:** implementar a configuração inicial da partida com distribuição
secreta de capitães e navios, conforme o manual, sobre a rede da fase 03.

**Pré-requisitos:** fases 01–03. Referências:
[04-preparacao](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/04-preparacao.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seção 5).

## Escopo

1. `Preparacao` (servidor):
   - embaralhar baralhos; distribuir 1 ficha de demanda e 1 modificação virada
     para baixo por porto; 1 ficha de mercador por zona (17 zonas);
   - revelar 2 missões; iniciar glória pública em zero;
   - sortear 1 capitão por jogador; escolha secreta escuna/caravela; revelação
     simultânea; posicionar no porto de origem;
   - tripulação/valores iniciais do navio; 10 ouros + 1 carta de glória;
   - sortear o primeiro jogador.
2. `Visao` pública/privada da preparação: cada jogador vê o próprio capitão e
   navio em segredo; a revelação simultânea torna público capitão/navio.
3. Validação do intervalo de jogadores: usar o intervalo **confirmado**; até lá,
   configurar limite em propriedade do plugin e recusar início fora dele,
   sem inferir o valor pelos componentes.

## Casos de uso

### UC-04.1 — Distribuir e revelar
**Aceite:** capitães sorteados e navios escolhidos em segredo; revelação
simultânea após todos confirmarem; cada navio no porto de origem do capitão.

### UC-04.2 — Aplicar recursos iniciais
**Aceite:** tripulação e locais de impacto conforme o navio; 10 ouros e 1 carta
de glória por jogador; primeiro jogador sorteado com aleatoriedade
equivalente, registrada.

### UC-04.3 — Impedir início inválido
**Aceite:** início abaixo/fora do intervalo confirmado é recusado com mensagem
clara; nenhum participante extra entra após o início.

## Verificação

1. Teste unitário do sorteio/distribuição com aleatoriedade injetada.
2. Em dois clientes, confirmar que a revelação é simultânea e que capitão/navio
   privados não vazam antes da revelação.
3. Reconexão durante a escolha secreta do navio restaura a decisão pendente
   sem duplicar a escolha.

## Commit local

```text
feat(plugin-mermar): fase 04 — preparação da partida e distribuição secreta
```

## Armadilhas e notas

- Aleatoriedade de produção separada da de teste.
- A quantidade de jogadores é pendência (seção 19): registrar e configurar,
  não inventar.
