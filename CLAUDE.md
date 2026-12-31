# Eclusa Firewall

Este ficheiro é carregado no início de cada sessão do Claude Code e traz consigo o plano, que tem a
definição do projeto, as regras, as decisões e os próximos passos:

@docs/PLANO.md

O que se segue só interessa a quem mexe no código. O que a app faz está no `README.md`.

## Compilar e testar

É o que a CI corre, e tem de passar antes de cada push. A CI não corre enquanto o PR é rascunho, por isso
esta é a única verificação até lá:

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease lintDebug
```

- Precisa de Java 21 e do Android SDK, com os pacotes `platforms;android-37.0` e `build-tools;36.0.0`.
  Numa sessão nova na cloud o SDK não vem instalado: os comandos estão em `docs/TESTES.md`.
- Os testes correm sem telefone, em Android 14 a 17 simulados (Robolectric). O que depende do Android
  verdadeiro, como o arranque e o túnel, confirma-se também num emulador ou num telefone,
  como explica o mesmo ficheiro.
- Uma correção traz um teste que falha sem ela. Não se desliga nenhum teste para a CI passar.

## Onde está cada coisa

Código em `app/src/main/java/com/cristallumnis/eclusa/`, testes em `app/src/test/`.

| Ficheiro | O que faz |
|---|---|
| `ServiceFW` | A firewall: a VPN que não leva a lado nenhum, só com as apps bloqueadas lá dentro |
| `Global` | O arranque da app, a procura das apps instaladas e as notificações |
| `Rules` | A regra de cada app, guardada por nome de pacote e não por UID |
| `ActivityMain`, `AppListActivity`, `AppInfoAdapter` | O ecrã principal e a lista de apps |
| `StateWidget`, `Widget1Provider`, `Widget2Provider`, `ActivityConfirm` | Os widgets, e a pergunta antes de mudarem algo |
| `MyQSTileService` | O mosaico das definições rápidas |
| `Logs`, `ActivityLogs` | Os registos |

## Convenções

- Código, comentários, commits, PRs e README em inglês. `CLAUDE.md` e `docs/` em português europeu.
- Um texto novo na app entra em inglês e em todas as traduções: `TranslationTest` falha se faltar uma.
  Uma língua nova entra também em `localeFilters`, em `app/build.gradle`.
- `PlatformTest` falha se a app pedir uma permissão nova.
- Uma biblioteca nova, ou uma versão nova, precisa do seu checksum em `gradle/verification-metadata.xml`:
  os passos estão em `docs/LANCAMENTO.md`.
- Um ficheiro que diga no topo "Modified for Eclusa Firewall" mantém essa linha: a licença exige-a.
- Os commits feitos com o Claude dizem-no, com `Co-Authored-By`.
- As alterações vão num ramo e entram em `main` por PR. O merge é do responsável do projeto.
- O PR abre-se em rascunho e só se marca como pronto quando está acabado: é isso que lança a CI. Se for preciso
  voltar a mexer nele, passa outra vez a rascunho. Um PR só com documentos ou imagens não a lança.
- As imagens do README e da loja fazem-se com `tools/pictures/make.sh`. O plano explica como.
- Os ícones da app são os ficheiros vetoriais em `res/drawable/`. Antes de mexer neles, ler `docs/ICONES.md`.
