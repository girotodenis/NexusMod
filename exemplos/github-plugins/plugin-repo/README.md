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
plugin.minAppVersion=0.0.1
```

- `plugin.homepage` é opcional para o PF4J e informa a URL da GitHub Pages do
  plugin.
- `plugin.minAppVersion` (opcional, padrão `0.0.0`) informa a versão mínima do
  NexusMod exigida pela versão publicada. Também pode ser sobrescrito com
  `--min-app-version` no script de geração.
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

O `plugin.xml` gerado no site é o arquivo de metadados da versão publicada:
contém `version`, `downloadUrl`, `sha256`, `sizeBytes`, `minAppVersion`,
`notes` e `publishedAt`. O app consulta esse arquivo a partir da URL do plugin
no catálogo, então um novo deploy do plugin já basta para publicar uma
atualização.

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

Nenhuma alteração no catálogo central é necessária para atualizações de
plugins já cadastrados: o app relê o `plugin.xml` do plugin a cada verificação.
O catálogo central (`plugins.xml`) só precisa ser atualizado quando um plugin
novo for adicionado, e contém apenas `id`, `name`, `description` e `url`. Veja
[`../indice-repo/README.md`](../indice-repo/README.md).
