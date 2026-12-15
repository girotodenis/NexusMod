# Como rodar o NexusMod no VS Code

Guia prático para configurar, compilar e executar o **NexusMod** dentro do
VS Code.

> ⚠️ Ponto mais importante: a classe principal
> `com.dsg.nexusmod.Main` localiza a aplicação (plugins e banco) em
> `dist/target/NexusMod-app`. Por isso o **diretório de trabalho deve ser a
> pasta `dist/`** (ou use `-Dapp.home=<caminho absoluto>`). Rodando da raiz do
> repositório, a aplicação detecta `dist/target/NexusMod-app` automaticamente.

---

## 1. Pré-requisitos

| Ferramenta | Versão sugerida | Como verificar |
|---|---|---|
| JDK | 25+ | `java -version` |
| Apache Maven | 3.9+ | `mvn -version` |

O projeto compila com `maven.compiler.release=25`, então é necessário um
JDK 25 ou superior.

---

## 2. Abrir o projeto no VS Code

1. Instale o **Extension Pack for Java**:
   - Extensão: `vscjava.vscode-java-pack` (Language Support, Debugger, Maven,
     Test Runner, etc.)
2. Abra a **pasta raiz** do projeto (a que contém o `pom.xml` principal):
   ```
   code /caminho/para/NexusMod
   ```
3. Aguarde o Java Language Server terminar de importar o projeto Maven
   (aparece no rodapé o progresso da importação).

> Dica: se você tiver vários JDKs instalados, configure no `settings.json`:
> ```json
> {
>   "java.configuration.runtimes": [
>     {
>       "name": "JavaSE-17",
>       "path": "/caminho/do/jdk-17"
>     }
>   ]
> }
> ```

---

## 3. Compilar o projeto

### 3.1 Pela linha de comando (recomendado na primeira vez)

```bash
mvn clean install
```

Isso compila todos os módulos e **monta a aplicação final** em:

```
dist/target/NexusMod-app/
├── bin/osgi-0.0.1.jar        # JAR principal (main)
├── lib/*.jar                 # dependências
├── plugins/*.jar             # plugins (configurar, renda, teste, theme)
└── db/app.db                 # banco SQLite (criado na 1ª execução)
```

### 3.2 Pelo painel do Maven no VS Code

1. Abra a aba **Maven** (ícone "m" na barra lateral).
2. Expanda `NexusMod` → `Lifecycle`.
3. Rode `clean` e depois `install`.

### 3.3 Problema comum: mirror Maven inacessível

Se aparecer um erro como:

```
Could not transfer artifact ... from/to dpf-m2
(https://sistemas.dpf.gov.br/...): Nome ou serviço desconhecido
```

é porque o `~/.m2/settings.xml` está apontando para um Nexus interno
indisponível. Duas opções:

- **Ajustar o mirror** no `~/.m2/settings.xml` para o Maven Central; ou
- **Ignorar temporariamente** usando um settings limpo:

```bash
# cria um settings sem mirror (usa o Maven Central)
cat > /tmp/mvn-central-settings.xml <<'EOF'
<?xml version="1.0" encoding="UTF-8"?>
<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"
          xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
          xsi:schemaLocation="http://maven.apache.org/SETTINGS/1.0.0
                              https://maven.apache.org/xsd/settings-1.0.0.xsd">
  <mirrors/>
</settings>
EOF

mvn -s /tmp/mvn-central-settings.xml clean install
```

---

## 4. Executar a aplicação

### 4.1 Com o `launch.json` (debug — recomendado)

Este repositório já inclui um [.vscode/launch.json](.vscode/launch.json). Se ele
não existir, crie o arquivo `.vscode/launch.json` na raiz com este conteúdo:

```json
{
  "version": "0.2.0",
  "configurations": [
    {
      "type": "java",
      "name": "NexusMod",
      "request": "launch",
      "mainClass": "com.dsg.nexusmod.Main",
      "projectName": "osgi",
      "cwd": "${workspaceFolder}/dist",
      "vmArgs": "--enable-native-access=ALL-UNNAMED"
    }
  ]
}
```

> O `vmArgs` acima evita o aviso do JDK 24+ sobre o acesso nativo do driver
> SQLite (`java.lang.System::load`).

Depois:
1. Pressione `F5` (ou menu **Run** → **Start Debugging**).
2. Escolha a configuração **NexusMod**.

O detalhe essencial é o `"cwd": "${workspaceFolder}/dist"` — sem ele os plugins
não são encontrados.

> Alternativa sem `launch.json`: abra
> `osgi/src/main/java/com/dsg/nexusmod/Main.java` e clique no **Run | Debug**
> que aparece sobre o método `main`. Depois, se a janela abrir sem menu, ajuste
> o diretório de trabalho conforme acima.

### 4.2 Pela linha de comando (modo mais garantido)

A partir da **pasta `dist`** (repare no `cd dist`):

```bash
cd dist
java -cp "target/NexusMod-app/bin/osgi-0.0.1.jar:target/NexusMod-app/lib/*" \
     com.dsg.nexusmod.Main
```

Ou usando o JAR executável (o manifesto já resolve o `../lib`):

```bash
cd dist
java -jar target/NexusMod-app/bin/osgi-0.0.1.jar
```

No Windows, troque `:` por `;` no classpath.

### 4.3 Script `executar.sh`

O [dist/executar.sh](dist/executar.sh) agora usa `java` do `PATH` (com fallback
para `JAVA_HOME`) e passa `-Dapp.home` apontando para a aplicação montada, então
basta:

```bash
cd dist
./executar.sh
```

O `-Dapp.home` também pode ser usado diretamente para forçar a localização dos
plugins e do banco:

```bash
java -Dapp.home=/caminho/para/dist/target/NexusMod-app \
     -jar /caminho/para/dist/target/NexusMod-app/bin/osgi-0.0.1.jar
```

---

## 5. Estrutura resumida do projeto

```
NexusMod/                     # raiz (pom.xml principal, packaging=pom)
├── pf4j-common/              # API compartilhada com os plugins (PF4J)
├── ui-core/                  # UI base (Swing + FlatLaf)
├── osgi/                     # módulo principal — contém o Main
├── dist/                     # monta a aplicação executável final
├── plugin-configurar/        # plugin: tela de configuração de plugins
├── plugin-renda/             # plugin: carteiras/ativos
├── plugin-teste/             # plugin: tela de testes/notificações
├── plugin-theme-mac-ligth/   # plugin: tema FlatMacLight
└── plugin-ia-teste/          # fora do build (comentado no pom raiz)
```

---

## 6. Troubleshooting rápido

| Sintoma | Causa provável | Solução |
|---|---|---|
| Janela abre vazia, sem menu | Diretório de trabalho errado | Rode com `cwd = .../NexusMod/dist` |
| `Could not transfer ... dpf-m2` | Mirror Maven indisponível | Use `-s /tmp/mvn-central-settings.xml` |
| `Could not find or load main class` | Módulos ainda não compilados | Rode `mvn clean install` primeiro |
| `Cannot find the class file for ...` no debug | Classpath não resolvido | Compile antes e use `projectName: osgi` |
| `HeadlessException` | Sem display gráfico | Rode numa sessão com GUI (Linux/Windows) |
