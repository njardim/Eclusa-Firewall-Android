# Lançar uma versão

O GitHub compila, assina e anexa o APK quando se publica uma release: ver [build.yml](../.github/workflows/build.yml).

## Passos

1. Mudar `appVersion` em `app/build.gradle` e escrever as novidades, em inglês, em `metadata/en-US/changelogs/`, num ficheiro com o código da versão: `101.txt` para a 1.1, `102.txt` para a 1.2. Refazer as [imagens](PLANO.md#as-imagens-do-readme-e-da-loja), porque os ecrãs mostram a versão. Fazer o merge para `main`.
2. Testar num telefone o APK que esse merge deixa em **Artifacts**, na execução da CI. Está assinado com a mesma chave, por isso instala-se por cima da versão anterior e mantém as regras. Para fazer um APK sem um merge novo: **Actions → Build and test → Run workflow**, em `main`.
3. Em **Releases → Draft a new release**, criar a tag a partir de `main`, com a versão: `v1.1`. Se a tag e a versão não coincidirem, a CI recusa. O título é só o número: `1.1`. Escrever as [notas](#as-notas-da-release) e publicar.
4. Em poucos minutos o APK aparece na release, como `Eclusa-Firewall-1.1.apk`.
5. Em **Actions**, abrir o job **sign** e comparar o `SHA-256 digest` com a impressão digital abaixo.
6. Atualizar o [plano](PLANO.md).

Uma release publicada não se substitui: quem já a instalou não recebe outra com o mesmo número. As correções saem na versão seguinte.

## As notas da release

São em inglês, para quem usa a app, e seguem sempre a mesma estrutura. As da [1.0](https://github.com/njardim/Eclusa-Firewall-Android/releases/tag/v1.0) servem de modelo. Uma secção sem nada para dizer não aparece.

| Secção | O que tem |
|---|---|
| (sem título) | Três a cinco frases: o que a versão traz de mais importante, e `**Requires Android 14 or newer.**`. Se faltar, a CI acrescenta-o no início |
| What's new | As funções novas |
| What's changed | O que passou a funcionar de outra forma |
| Bugs fixed | O que falhava, e em que situação |
| Privacy and security | Permissões, dados e bibliotecas atualizadas |
| Known limitations | Só as que mudaram, com ligação ao README para as outras |
| Upgrading from 1.0 | Se se instala por cima, e o que acontece às regras. Na 1.0 foi "Installing" |
| Packages | O APK, a impressão digital do certificado e a licença |
| Full changelog | `https://github.com/njardim/Eclusa-Firewall-Android/compare/v1.0...v1.1`, e a lista dos PRs. Na 1.0 não havia |

Cada ponto começa pelo nome da função a negrito e continua numa frase simples. Sem emojis.

## A chave de assinatura

Existe desde 2026-12-30, é um ficheiro PKCS12 e **não se cria outra**: o Android só atualiza a app se a chave for a mesma. É válida até 2056. Impressão digital SHA-256 do certificado, que é pública:

```text
43:14:BD:E3:79:E6:47:05:DF:2A:F8:E6:90:C6:BC:B1:0D:AF:FB:CE:BF:65:AA:CF:18:08:BE:EF:F9:CC:C9:68
```

- **O responsável do projeto guarda o ficheiro `eclusa.p12` e a palavra-passe, com cópias em sítios seguros.** Se a chave se perder, ninguém consegue atualizar a app sem a desinstalar. Se alguém a roubar, pode assinar atualizações falsas.
- **Nunca se escrevem numa conversa nem na pasta do projeto.**
- No GitHub estão no ambiente `release` (**Settings → Environments**), que só `main` e as tags `v*` devem poder usar:

| Segredo | O que é |
|---|---|
| `SIGNING_KEY` | O ficheiro `eclusa.p12` em base64 |
| `SIGNING_PASSWORD` | A palavra-passe com que se criou o `eclusa.p12` |

Se for preciso pôr a chave outra vez, por exemplo num repositório novo, este comando do PowerShell copia-a em texto para a área de transferência. Depois copia-se outra coisa qualquer, para a tirar de lá, e apaga-se do histórico do Windows (Win+V):

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\eclusa.p12")) | Set-Clipboard
```

O repositório tem de ser público: nos privados, o GitHub Free não deixa criar ambientes. Numa transferência para outra conta os segredos mantêm-se.

O `keytool`, que vem com o Java 21 da [Adoptium](https://adoptium.net), mostra a impressão digital e confirma a palavra-passe:

```powershell
keytool -list -v -keystore "$HOME\eclusa.p12"
```

## Atualizar as bibliotecas

Uma vez por mês o Dependabot abre até dois PRs: um com as bibliotecas e as ferramentas de compilação, outro com as ações dos workflows. **Servem de aviso, e não se faz merge deles:** o das bibliotecas falha sempre, porque não traz os checksums, e com o merge o `dependabot[bot]` passaria a aparecer nos contributors. Quando as versões novas estão em `main`, o Dependabot fecha os PRs dele sozinho.

Num PR nosso:

1. Se houver um Gradle novo, começar por ele. O checksum está em [gradle.org/release-checksums](https://gradle.org/release-checksums/), em "Binary-only (-bin) ZIP". Correr o comando duas vezes, para mudar também o próprio wrapper:

```bash
./gradlew wrapper --gradle-version <versão> --gradle-distribution-sha256-sum <checksum>
```

Esse comando apaga a primeira linha de `gradle/wrapper/gradle-wrapper.properties`, que a licença exige: `# Modified for Eclusa Firewall: see LICENSE`. Voltar a pô-la.
2. Mudar as versões em `build.gradle` e em `app/build.gradle`.
3. Acrescentar os checksums e correr todos os testes:

```bash
./gradlew --write-verification-metadata sha256 testDebugUnitTest assembleDebug assembleRelease lintDebug
```

4. Ver no `git diff` se só entraram as bibliotecas que se esperava.
5. Para as ações, copiar do PR do Dependabot o commit e a versão de cada uma.

## Se a CI falhar

| O que diz | O que fazer |
|---|---|
| `429 … Too Many Requests` | O servidor das bibliotecas recusou um download. Não é um defeito da app: esperar uns minutos e correr outra vez. A CI guarda as bibliotecas, e por isso só acontece quando elas ou o Gradle mudam, ou depois de uma semana sem correr |
| `Dependency verification failed` | Há uma biblioteca sem checksum: ver [Atualizar as bibliotecas](#atualizar-as-bibliotecas) |
| `keystore password was incorrect` | O `SIGNING_PASSWORD` não é a palavra-passe do `eclusa.p12`. Corrigir o segredo |
| `There is no key to sign the APK` | Faltam os segredos, ou o ambiente não se chama `release` |
| `The tag is …, but the version … is …` | A tag não é a versão que está em `app/build.gradle` |

Para correr outra vez, usar **Re-run failed jobs** na mesma execução. Uma release que ficou sem APK recebe-o assim, sem ser preciso publicá-la de novo. Passado um dia usa-se **Re-run all jobs**, porque o APK por assinar só fica guardado 24 horas.
