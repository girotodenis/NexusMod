# Template do repositório de um plugin

Copie o conteúdo deste diretório para a raiz do repositório do plugin (por
exemplo `girotodenis/plugin-renda`) junto com o projeto Maven do
plugin.

## Estrutura esperada no repositório do plugin

```text
plugin-renda/
├── .github/
│   └── workflows/
│       └── publicar-pages.yml
├── pom.xml                          # build Maven do plugin
├── scripts/
│   └── gerar-site.py
├── src/main/resources/
│   └── plugin.properties
└── src/main/java/...                # código do plugin (PF4J)
```

## Configuração do descritor

`src/main/resources/plugin.properties`:

```properties
plugin.id=renda-plugin
plugin.version=1.0.0
plugin.provider=Tela Renda Provider
plugin.description=Modulo de controle de investimentos
plugin.class=com.dsg.nexusmod.renda.RendaActivator
plugin.homepage=https://girotodenis.github.io/plugin-renda/
```

- `plugin.homepage` é opcional para o PF4J e informa a URL da GitHub Pages do
  plugin.
- `plugin.version` deve ser igual à versão da tag usada para publicar.
- `plugin.dependencies` (opcional) lista dependências no formato PF4J, por
  exemplo `plugin.dependencies=base-plugin@>=1.0.0,opcional?`. Ao instalar
  pelo catálogo, dependências obrigatórias ausentes são instaladas
  automaticamente a partir do catálogo, inclusive em vários níveis.

## Habilitar o GitHub Pages

No repositório: **Settings → Pages → Build and deployment → Source:
GitHub Actions**.

O workflow `publicar-pages.yml` é disparado por tags `v*` (ex.: `v1.0.0`).
Ele executa:

1. validação de `plugin.version` contra a tag;
2. `mvn -B -DskipTests package`;
3. localização do JAR em `target/`;
4. `python3 scripts/gerar-site.py --jar <jar> --output site`;
5. upload/deploy do diretório `site/` no GitHub Pages.

## Publicar

```bash
git tag v1.0.0
git push origin v1.0.0
```

Saída publicada em:

```text
https://girotodenis.github.io/plugin-renda/
├── index.html
├── plugin.xml
├── SHA256SUMS.txt
└── releases/
    └── renda-plugin-1.0.0.jar
```

## Testar a geração do site localmente

```bash
mvn -B -DskipTests package
python3 scripts/gerar-site.py --jar target/plugin-renda-*.jar --output site
```

Abra `site/index.html` ou confira `site/plugin.xml` e `site/SHA256SUMS.txt`.

## Depois de publicar

Atualize o repositório central do catálogo (`plugins.xml`) com a nova versão,
o SHA-256, o tamanho e a URL do JAR. Veja
[`../indice-repo/README.md`](../indice-repo/README.md).
