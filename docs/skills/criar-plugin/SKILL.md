---
name: nexusmod-criar-plugin
description: >
  Usar quando for preciso CRIAR um plugin NexusMod do zero: projeto Maven
  (pom.xml), descritor plugin.properties, classe principal org.pf4j.Plugin,
  compilação, instalação e hot deploy em dist/target/NexusMod-app/plugins/.
  Para adicionar telas, painéis, telemetria etc. use as skills específicas
  depois desta.
---

# Criar um plugin do zero

Um plugin NexusMod é um **JAR** com quatro partes:

1. `plugin.properties` em `src/main/resources/`;
2. uma classe que estende `org.pf4j.Plugin`;
3. uma ou mais classes anotadas com `@Extension` implementando contratos de
   `nexusmod-api`;
4. dependência de `com.dsg.nexusmod:nexusmod-api:1.0.0` (escopo `compile`) e,
   quando necessário, das bibliotecas fornecidas pelo host (`slf4j-api`,
   `flatlaf`, `flatlaf-extras`) em escopo `provided`.

> Referência: [tutorial-desenvolvedor.md](../../../docs/tutorial-desenvolvedor.md)
> seção 5; exemplos reais em
> [plugin-demo-telemetria/pom.xml](../../../plugin-demo-telemetria/pom.xml) e
> [plugin-demo-auditoria/pom.xml](../../../plugin-demo-auditoria/pom.xml).

## Passo 1 — Instalar a API no repositório local

```bash
# na raiz do NexusMod
mvn -pl nexusmod-api -am install -DskipTests
```

Sem isso, o `mvn package` do plugin falha com `Could not find artifact
com.dsg.nexusmod:nexusmod-api`.

## Passo 2 — Criar o projeto Maven

Crie o plugin como um projeto Maven separado (ex.: `meu-plugin/`), com
`pom.xml`:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
	xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
	xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
	<modelVersion>4.0.0</modelVersion>
	<groupId>com.exemplo.nexusmod</groupId>
	<artifactId>meu-plugin</artifactId>
	<version>1.0.0</version>
	<packaging>jar</packaging>

	<properties>
		<maven.compiler.release>25</maven.compiler.release>
		<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
		<nexusmod.api.version>1.0.0</nexusmod.api.version>
	</properties>

	<dependencies>
		<dependency>
			<groupId>com.dsg.nexusmod</groupId>
			<artifactId>nexusmod-api</artifactId>
			<version>${nexusmod.api.version}</version>
			<scope>compile</scope>
		</dependency>
		<dependency>
			<groupId>org.slf4j</groupId>
			<artifactId>slf4j-api</artifactId>
			<version>2.0.17</version>
			<scope>provided</scope>
		</dependency>
		<dependency>
			<groupId>com.formdev</groupId>
			<artifactId>flatlaf</artifactId>
			<version>3.6</version>
			<scope>provided</scope>
		</dependency>
		<dependency>
			<groupId>org.junit.jupiter</groupId>
			<artifactId>junit-jupiter</artifactId>
			<version>5.13.4</version>
			<scope>test</scope>
		</dependency>
	</dependencies>

	<build>
		<resources>
			<resource>
				<directory>src/main/resources</directory>
				<filtering>true</filtering>
			</resource>
		</resources>
		<plugins>
			<plugin>
				<groupId>org.apache.maven.plugins</groupId>
				<artifactId>maven-compiler-plugin</artifactId>
				<version>3.16.0</version>
				<configuration>
					<release>25</release>
					<annotationProcessors>
						<annotationProcessor>org.pf4j.processor.ExtensionAnnotationProcessor</annotationProcessor>
					</annotationProcessors>
				</configuration>
			</plugin>
			<plugin>
				<groupId>org.apache.maven.plugins</groupId>
				<artifactId>maven-surefire-plugin</artifactId>
				<version>3.5.4</version>
				<configuration>
					<argLine>-Djava.awt.headless=true</argLine>
				</configuration>
			</plugin>
		</plugins>
	</build>
</project>
```

Pontos obrigatórios:

- `release`/`compiler.release` = **25** (mesma versão do host).
- `<annotationProcessor>org.pf4j.processor.ExtensionAnnotationProcessor</annotationProcessor>`
  é o que gera `META-INF/extensions.idx` para o PF4J descobrir as `@Extension`.
- `<filtering>true</filtering>` nos resources é necessário para que
  `${project.version}` do `plugin.properties` seja substituído.
- Se usar `@AuditoriaInput` sem chave explícita (skill de telemetria), adicione
  `<parameters>true</parameters>` na configuração do compilador para preservar
  nomes de parâmetros em runtime.

## Passo 3 — Descritor `src/main/resources/plugin.properties`

```properties
plugin.id=meu-plugin
plugin.name=Meu Plugin
plugin.version=${project.version}
plugin.provider=Seu Nome ou Empresa
plugin.description=Exemplo didático de plugin para o NexusMod
plugin.class=com.exemplo.nexusmod.meu.MeuPlugin
plugin.homepage=https://seu-usuario.github.io/meu-plugin/
plugin.minAppVersion=0.0.1
# dependências opcionais (formato PF4J): id@>=1.0.0,opcional?
# plugin.dependencies=icons-plugin@>=1.0.0
```

Regras:

- `plugin.id` único, apenas `[a-z0-9._-]`.
- `plugin.version` deve ser SemVer e corresponder à tag de publicação.
- `plugin.class` aponta para a classe que estende `org.pf4j.Plugin`.
- `plugin.minAppVersion` (opcional, padrão `0.0.0`) bloqueia bases mais antigas.
- `plugin.dependencies` é validado pelo PF4J; no catálogo, dependências
  obrigatórias ausentes são baixadas automaticamente.

## Passo 4 — Classe principal

```java
package com.exemplo.nexusmod.meu;

import org.pf4j.Plugin;
import org.pf4j.PluginWrapper;

public class MeuPlugin extends Plugin {

	public MeuPlugin(PluginWrapper wrapper) {
		super(wrapper);
	}

	@Override
	public void start() {
		// opcional: inicializar recursos nativos do plugin
	}

	@Override
	public void stop() {
		// opcional: parar recursos nativos em desativação/remoção/atualização
	}
}
```

O construtor `(PluginWrapper)` é obrigatório. As funcionalidades do plugin
entram nas classes `@Extension` (próximas skills), não aqui.

## Passo 5 — Compilar, instalar e testar

```bash
# no projeto do plugin
mvn clean package
cp target/meu-plugin-1.0.0.jar ../dist/target/NexusMod-app/plugins/
```

O host observa `plugins/` e detecta o JAR em até ~2 segundos (hot deploy),
sem reiniciar a aplicação. Alternativa: **Configurações → Plugins → instalar por
upload**.

## Verificação

1. Inicie o app (`cd dist && ./executar.sh`).
2. Abra **Configurações → Plugins** e confirme que **Meu Plugin** aparece
   carregado/ativo.
3. Confira `logs/` em busca de erros do classloader ou do PF4J.

## Armadilhas comuns

- Esquecer o `ExtensionAnnotationProcessor`: o plugin carrega, mas nenhuma
  `@Extension` é descoberta (o menu não aparece).
- `plugin.id` com caracteres inválidos (espaços, maiúsculas) quebra o namespace
  de settings e o catálogo.
- `Could not find artifact com.dsg.nexusmod:nexusmod-api`: rode o Passo 1.
- JAR copiado com a versão errada no nome: use exatamente
  `target/<artifactId>-<version>.jar`.
- Se o plugin aparecer desativado, verifique `system/plugins.disabled` e ative
  em **Configurações → Plugins**.
