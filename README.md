# NexusMod

NexusMod é uma base modular desenvolvida com PF4J (Plugin Framework for Java), projetada para servir como ponto de partida para a construção de aplicações desktop modulares. Este projeto tem como objetivo ser um estudo de viabilidade, explorando a flexibilidade e escalabilidade proporcionadas pela arquitetura de aplicativos modulares baseados em plugins na linguagem Java.

## Objetivo

O principal objetivo do NexusMod é fornecer uma base sólida para aplicações desktop modulares, facilitando o desenvolvimento de projetos que compartilhem componentes e promovendo a reutilização de código. Além disso, este projeto busca explorar o potencial do PF4J, avaliando sua aplicabilidade em projetos reais.

## Características

- Arquitetura Modular: Construído com base no PF4J, permitindo a criação de módulos independentes e reutilizáveis.
- Extensibilidade: Suporte para adicionar ou substituir módulos sem necessidade de alterar a base do projeto.
- Foco em Projetos Desktop: Otimizado para o desenvolvimento de aplicações desktop.
- Propósito Educacional: Voltado para o aprendizado e experimentação com tecnologias de modularidade.

## Requisitos

Para executar ou desenvolver com o NexusMod, você precisará dos seguintes requisitos:

- **Java 25+** (JDK instalado)
- **Apache Maven 3.9+** para gerenciamento de dependências e build

## Estrutura do Projeto

A estrutura do projeto é modular e usa PF4J como framework de plugins:
NexusMod/
├── osgi/ # Módulo principal do sistema (classe Main)
├── pf4j-common/ # lib compartilhada (API do plugin)
├── ui-core/ # UI base (Swing + FlatLaf)
├── dist/ # monta a estrutura executável do projeto
├── plugin-configurar/ # plugin de configuração de plugins
├── plugin-renda/ # plugin de carteiras/ativos
├── plugin-teste/ # plugin de testes/notificações
├── plugin-theme-mac-ligth/ # plugin de tema
├── plugin-ia-teste/ # experimento (fora do build)
└── README.md # Este arquivo

## Instalação

Siga as etapas abaixo para configurar e executar o projeto localmente:

1. Clone este repositório:
  
   git clone https://github.com/girotodenis/NexusMod.git
   cd NexusMod

2. Compile o projeto usando o Maven:
   mvn clean install

3. Execute a aplicação (o diretório de trabalho deve ser `dist/`):
   cd dist
   java -jar target/NexusMod-app/bin/osgi-0.0.1.jar

> Para rodar e depurar no VS Code, veja o [GUIA_VSCODE.md](GUIA_VSCODE.md).

