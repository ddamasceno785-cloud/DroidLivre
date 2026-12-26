# DroidLivre

<img src="docs/logo.png" alt="Logo da DroidLivre" width="160">

Loja de apps livres para Android, no estilo dos catálogos do F-Droid, com
instalação direta pelo [Shizuku](https://shizuku.rikka.app/), pelo
instalador do celular e por outros métodos. Feita para aparelhos onde o instalador normal do
Android está bloqueado ou instável — por exemplo, com a trava de FRP presa
ativa — mas o Shizuku funciona.

A DroidLivre não é afiliada ao F-Droid, ao Google nem ao Shizuku. Os
catálogos e apps vêm dos repositórios de terceiros listados abaixo.

| Tema claro | Tema escuro |
|---|---|
| <img src="docs/previa-clara.png" alt="Prévia da DroidLivre em tema claro" width="280"> | <img src="docs/previa-escura.png" alt="Prévia da DroidLivre em tema escuro" width="280"> |

*Prévias do layout; no aparelho, os ícones são os reais de cada app.*

## Funções

- Catálogo em seções (atualizados recentemente, novidades e prateleiras por
  categoria), grade de categorias, busca por nome ou pacote e página do app
  com informações, "o que há de novo", descrição e permissões.
- Abertura imediata e carregamento progressivo: a interface abre na hora e
  o catálogo vai populando a lista aos poucos durante a sincronização.
- Download de APK com verificação SHA-256 contra o índice do repositório
  antes de instalar. Se o hash não conferir, o download é descartado.
- Aba de atualizações comparando os apps instalados com o catálogo.
- Tema claro, escuro ou seguindo o sistema, aplicado na hora, com contraste
  revisado nos dois temas.
- Fonte GitHub: 58 apps open source que publicam APK nas releases
  oficiais (Obtainium, Shizuku, Seal, Mihon, LocalSend, Immich, Jellyfin,
  Organic Maps e mais), integrados ao catálogo com prateleira própria
  "Do GitHub". Dá para buscar repositórios direto no GitHub dentro da loja
  e adicionar o projeto escolhido — só entra quem publica APK na release —
  ou adicionar manualmente por dono/repo. A página do app mostra o
  repositório, estrelas, linguagem e licença.
- Capturas de tela na página de cada app, em carrossel com ampliação em
  tela cheia (apps do GitHub usam as imagens do README do projeto).
- Início com destaque do dia e chips de categorias; pesquisa avançada com
  sugestões, buscas recentes, filtros por fonte/categoria/instalados e
  ordenação, sem perder a velocidade.
- Animações suaves no visual mais recente do Android (transições com mola,
  cartões que respondem ao toque, esqueletos de carregamento), respeitando
  a configuração de animações do sistema.
- Recomendações "Para você" e prateleiras "Porque você gosta de…":
  aprendem localmente, sem conta e sem enviar dados, quais tipos de app
  você instala, abre e busca — sem repetir apps entre prateleiras nem
  recomendar os já instalados. Dá para desligar e apagar o aprendizado.
- Auto-atualização: a loja confere as releases do próprio repositório no
  GitHub, avisa quando sai versão nova e, se você ligar o interruptor,
  baixa e instala sozinha pelo método escolhido.
- Botão "Baixar arquivo do app": salva só o APK em `Downloads/DroidLivre/`,
  com verificação SHA-256 quando houver, sem instalar nada.
- Cores da interface derivadas da logo, nos dois temas.

## Métodos de instalação

A **central de instaladores** nos Ajustes mostra o estado real de cada
método neste aparelho e deixa escolher o padrão; na página de cada app,
"Outros instaladores…" usa outro método só naquela vez. Se um método
falhar, a loja oferece escolher outro.

- **Shizuku** (padrão): instala e atualiza direto como shell
  (`pm install -r -t`), sem passar pelo instalador do sistema. Requer o
  Shizuku ativo e autorizado. É o caminho para aparelhos onde o instalador
  normal está bloqueado.
- **InstallerX Revived**: envia o APK baixado e verificado para o
  InstallerX instalar, se ele estiver instalado.
- **Sessão do Android**: `PackageInstaller` do sistema, com confirmação
  na tela.
- **Instalador do celular**: caminho normal do Android. Em aparelho com
  trava de FRP ativa, esse caminho pode ser recusado pelo sistema.
- **Root**: instala como root (`su`), só habilitado se o root responder
  no teste feito pela própria loja.
- **Salvar e compartilhar**: baixa o arquivo para `Downloads/DroidLivre/`
  e abre o compartilhamento para outro instalador escolhido por você.

## Lojas incluídas

Repositórios no formato F-Droid, todos verificados antes de entrar.
Ligadas por padrão: F-Droid oficial, NewPipe, Molly, Briar, Bitwarden,
Session e Threema. Desligadas por padrão, um toque para ligar nos Ajustes:
IzzyOnDroid, Guardian Project, microG e KDE (nightly). Quando um app existe
em mais de uma loja, fica a versão mais nova e a página dele mostra de qual
loja veio.

### Lojas personalizadas

Em Ajustes → Lojas e repositórios → Adicionar loja personalizada, qualquer
repositório no formato F-Droid pode entrar, por HTTPS — a URL do
repositório ou a URL com `?fingerprint=…` que a loja divulga. Loja em HTTP
é recusada, porque o índice manda baixar e instalar APKs. Lojas
personalizadas podem ser ligadas, desligadas e removidas, e ficam salvas
entre aberturas. A fingerprint, quando informada, fica registrada; os
downloads continuam conferidos por SHA-256 contra o índice.

## Requisitos

- Android 8.0 (API 26) ou mais novo.
- Para instalar pelo Shizuku: Shizuku instalado, ativo e autorizado.
  Pelo instalador do celular, o Shizuku não é necessário.

## Privacidade

Sem conta, sem rastreamento e sem servidor próprio. A DroidLivre só acessa
os repositórios que você deixar ligados, para baixar catálogos, ícones e os
APKs que você pedir. Catálogo, ícones e APKs baixados ficam em cache local
e podem ser apagados nos Ajustes.

## Como compilar

Sem Gradle: `aapt2 -> javac -> d8 -> zipalign -> apksigner` (ver
`build.sh`). Requer JDK 17 e Android SDK (build-tools 34 e platform
android-34). Aponte `TOOLCHAIN` para a pasta que contém `jdk-17/` e `sdk/`,
ou ajuste `JAVA_HOME`, `BUILD_TOOLS` e `ANDROID_JAR`:

```bash
TOOLCHAIN=~/android-toolchain ./build.sh
```

O APK sai em `build/DroidLivre-0.9.0.apk`. Se não houver keystore, o build
gera uma local (`droidlivre.keystore`, fora do Git pelo `.gitignore`).
Guarde essa chave: versões novas precisam da mesma assinatura para
instalar por cima.

As bibliotecas oficiais do Shizuku 13.1.5 (api, provider, aidl e shared,
do Maven Central) estão em `libs/`. Os quatro módulos são necessários:
sem aidl/shared, o app fecha na abertura ao receber a conexão do Shizuku.

Testes simulados na JVM (parser do índice real, ícones, hash, validação de
URL de loja personalizada):

```bash
./run_tests.sh <index-v1.json> [apk-para-conferir-hash] [nome=outro-indice.json ...]
```

## Estrutura

- `src/dev/davi/lojalivre/` — código Java do app (pacote
  `dev.davi.lojalivre`, mantido desde as primeiras versões para instalar
  por cima sem perder dados).
- `res/` — ícone e logo.
- `libs/` — bibliotecas oficiais do Shizuku.
- `test/` — testes simulados na JVM.
- `docs/` — logo e prévias.

## Licença

MIT — ver [LICENSE](LICENSE). Copyright (c) 2026 Davi Damasceno.

Os repositórios e apps exibidos pertencem aos seus respectivos projetos
(F-Droid, IzzyOnDroid, NewPipe, Molly, Briar, Bitwarden, Session, Threema,
Guardian Project, microG, KDE e lojas personalizadas que você adicionar).
