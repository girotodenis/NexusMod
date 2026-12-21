# Fase 08 — Missões, rumores, glória e especialistas

**Objetivo:** implementar objetivos e cartas (missões, rumores, glória,
especialistas) com os efeitos **confirmados** disponíveis; demais efeitos
ficam como placeholders marcados.

**Pré-requisitos:** fases 01–07. Referências:
[08-missoes-rumores-gloria](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/08-missoes-rumores-gloria.md),
[gloria.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/gloria.md),
[rumores.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/rumores.md),
[missoes.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/missoes.md),
[regras-e-mecanicas.md](/home/dsgiroto/Projetos/aiterminal/projetos/NexusMod/docs/plano-plugin-mermar/plano-jogo/regras-e-mecanicas.md) (seção 9).

## Escopo

1. `Missao`:
   - reivindicação no porto indicado; tentativa frustrada mantém disponível;
     nova tentativa no mesmo porto no próximo turno e com ação de porto;
   - missão reivindicada visível; revelar nova missão no local (se houver);
   - limite normal de 1 por jogador (escolha ao reivindicar nova);
   - conclusão = 1 glória + 1 carta + benefícios confirmados.
2. `Rumor`:
   - pagar 2, testar influência; sucesso compra e mantém em segredo (limite 1,
     rejeitado volta ao baralho);
   - investigar: local, ação e teste da carta; revelação quando exigida;
   - falha = falso e descarta; verdadeiro resolvido = 1 glória + 1 carta.
3. `Gloria` (trilha pública): as 6 realizações gerais da seção 9.3; cartas de
   glória com limite de mão 4 (quinta carta → escolher descarte antes de usar);
   janelas de uso fora/durante combate.
4. `Especialista`: contratado conforme a carta, exposto, efeito enquanto
   válido; mais de um, mas não dois do mesmo tipo.
5. Todo efeito individual não confirmado é representado por placeholder
   identificado e **bloqueado** em jogo (não resolvido por suposição).

## Casos de uso

### UC-08.1 — Reivindicar e concluir missão
**Aceite:** requisitos/porto validados; tentativa frustrada disponível; nova
tentativa no próximo turno; conclusão concede glória/carta/benefícios.

### UC-08.2 — Obter e investigar rumor
**Aceite:** custo/teste aplicados; carta em segredo; investigação valida
local/ação/teste; falso descarta; verdadeiro concede glória e revela.

### UC-08.3 — Cartas de glória e especialistas
**Aceite:** limite de mão 4; janelas de uso respeitadas; especialista exposto,
não duplicado; efeitos não confirmados bloqueados e identificados.

## Verificação

1. Testes de missão (sucesso/falha/nova tentativa/limite) e de rumor
   (verdadeiro/falso/limite).
2. Testes de mão de glória (4→quinta→descarte) e janelas de combate.
3. Auditoria de catálogos: cada efeito implementado é real ou placeholder
   marcado (nenhum inventado).

## Commit local

```text
feat(plugin-mermar): fase 08 — missões, rumores, glória e especialistas
```

## Armadilhas e notas

- Rumor e mão são segredos: validar sem revelar ao adversário.
- Efeito de carta não pode ser inferido pelo título (seção 9.4).
