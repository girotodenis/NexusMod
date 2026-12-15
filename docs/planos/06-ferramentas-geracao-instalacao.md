# Fase 06 — Ferramentas de geração, build, instalação e teste

## Objetivo
Fechar o fluxo principal: o usuário pede no chat, o agente gera o plugin,
compila, inspeciona, instala, testa e recebe diagnósticos para corrigir.

## Entrega
- Ferramentas no `plugin-ia` registradas no `ChatToolRegistry`:
  - workspace: listar/ler/gravar arquivos e criar projeto a partir do template
    (caminhos relativos restritos ao workspace do plugin);
  - `build_plugin`: executa `PluginWorkspaceService` e devolve saída/erro;
  - `inspect_plugin`: valida o jar antes de instalar;
  - `install_plugin`: chama `PluginInstallService.install` (com opções e
    aprovação do usuário), podendo substituir versão e aplicar rollback;
  - `test_plugin`: chama `PluginTestService` e devolve relatório resumido;
  - `uninstall_plugin`: remove plugin com confirmação.
- Loop do agente com feedback estruturado: falha de build/start/validação volta
  ao LLM com código e mensagem; sucesso informa estado/versão/relatório.
- Atualização de menus/estado da UI após instalação/remoção bem-sucedida.
- Aprovação antes de operações de escrita/build/instalação/remoção, exibindo
  resumo/diff do que será feito.

## Fora de escopo
- Múltiplos agentes paralelos, marketplace de plugins e cofre de segredos.

## Áreas previstas
`plugin-ia/.../tools`, integração com `PluginWorkspaceService`,
`PluginInstallService`, `PluginTestService`, `ChatPanel`/aprovação e testes em
`plugin-ia/src/test` e `osgi/src/test` (fixtures).

## Plano de execução
1. Implementar ferramentas de arquivos/template com validação de caminho.
2. Implementar tools de build/inspect/install/test/uninstall com resultados
   tipados e resumos para o LLM.
3. Integrar aprovação e atualização de UI no fluxo de install/uninstall.
4. Testar o loop completo com provider roteirizado; corrigir tratamento de erro
   e iteração de correção.

## Critérios de aceite
- Provider roteirizado cria plugin simples, compila, instala e testa sem
  intervenção humana (fora aprovações simuladas).
- Erro de compilação ou falha de start retorna diagnóstico ao modelo, que
  consegue corrigir e tentar novamente no mesmo workspace.
- Plugin instalado aparece na aplicação e pode ser desinstalado com rollback do
  estado quando aplicável.
- Nenhum comando/escrita sai do workspace e da pasta de plugins.

## Testes obrigatórios
- JUnit com provider falso + build runner falso/real e host temporário:
  caminho felizes, erro de build, erro de start com rollback, plugin já
  existente, aprovação negada.
- Teste de sanitização de caminhos e limites de tamanho/saída.
- Roteiro manual com provider real: pedir um plugin simples pelo chat e ver o
  menu aparecer após aprovação.

## Guardrails
- Operações sensíveis sempre passam por aprovação; negar não pode deixar efeito.
- Timeouts em build/instalação/teste; nunca bloquear a EDT.
- Falha em uma tool nunca desinstala plugin pré-existente.
