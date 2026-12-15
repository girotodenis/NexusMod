# Fase 05 — Plugin de IA: módulo, chat e provider

## Objetivo
Criar o plugin instalável que registra uma tela de chat e conversa com um
provedor de LLM, ainda com ferramentas mínimas (sem gerar/instalar plugins).

## Entrega
- Novo módulo `plugin-ia` (adicionado ao build e empacotado como jar), com:
  - `Plugin` activator + `OsgiPlugin` para obter `CoreResourses`;
  - contribuição de menu/controller abrindo o `ChatPanel` da fase 3;
  - `SettingsContributor` para configurar provider (endpoint/modelo/chave
    inicialmente via `SettingsService`), com validação e mensagem quando não
    configurado;
  - adaptador `ChatProvider` compatível com API HTTP de chat configurável,
    streaming tratado fora da EDT;
  - loop de conversa com limite de iterações e cancelamento;
  - ferramenta-exemplo mínima (ex.: listar arquivos do workspace) para validar
    o despacho de tool call sem efeitos de instalação.
- Plugin registrado apenas quando instalado; aplicação continua igual sem ele.

## Fora de escopo
- Ferramentas de criar/alterar/build/instalar/testar plugins (fase 6).
- Criptografia/cofre de segredos e política de permissões (fase 7).

## Áreas previstas
Novo `plugin-ia/` (pom, descriptors, código e testes), `pom.xml` raiz e
dependências de `pf4j-common`/`ui-core`; nenhum acoplamento do `osgi` ao plugin.

## Plano de execução
1. Criar módulo e estrutura mínima do plugin com menu e painel.
2. Implementar configuração do provider e adaptador HTTP com erros tipados.
3. Implementar loop de conversa com tool call e cancelamento.
4. Registar ferramenta-exemplo e validar em execução real no app.

## Critérios de aceite
- Com provider falso, uma mensagem gera resposta e executa a ferramenta-exemplo.
- Sem chave/endpoint, a tela mostra orientação e não gera exceções.
- Cancelar a geração interrompe o stream e mantém o chat utilizável.
- Desinstalar/parar o plugin libera painel/threads e a aplicação segue normal.

## Testes obrigatórios
- JUnit com `ChatProvider` falso para conversa, tool call, erro e cancelamento.
- Teste de carregamento/descarga do plugin com fixture ou jar gerado.
- Roteiro manual: instalar jar, abrir chat, configurar provider e conversar.

## Guardrails
- Chave nunca deve aparecer em logs nem em mensagens de erro do chat.
- Nenhum estado `static` guardando tela/controller/serviços.
- Rede só fora da EDT e com timeout/cancelamento; testes não usam rede real.
