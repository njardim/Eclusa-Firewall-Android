# Lançar uma versão

O GitHub compila, assina e anexa o APK quando se publica uma release: ver [build.yml](../.github/workflows/build.yml). A chave de assinatura só se cria uma vez, antes da 1.0.

## Lançar

1. Mudar `appVersion` em `app/build.gradle` e escrever as novidades em `metadata/en-US/changelogs/`, num ficheiro com o código da versão: `100.txt` para a 1.0, `101.txt` para a 1.1. Fazer o merge para `main`.
2. Publicar a release a partir de `main`, com a versão como tag: `v1.0`. Se a tag e a versão não coincidirem, a CI recusa.
3. Quando a CI acabar, o APK aparece na release.
4. Em **Actions**, abrir o job **sign** e procurar `SHA-256 digest`. Tem de ser igual à impressão digital da chave, embora ali apareça em minúsculas e sem os dois pontos.

Se faltar a chave ou a palavra-passe estiver errada, o job falha e a release fica sem APK. Corrige-se o segredo e corre-se o job outra vez.

Cada merge para `main` guarda também um APK em **Artifacts**, na execução da CI. Com a chave no GitHub, fica assinado como o da release: serve para testar antes de publicar, e a release instala-se por cima. Para o gerar sem uma alteração nova, abre-se em **Actions** a última execução de `main` e usa-se **Re-run all jobs**.

Enquanto não houver chave, é um APK de teste. Cada um pode ter uma assinatura diferente, e nesse caso é preciso desinstalar o anterior.

## Criar a chave

Os comandos são para Windows, no PowerShell. O Android Studio só é preciso porque traz o `keytool`: sem ele, instala-se o Java 21 da [Adoptium](https://adoptium.net) e, num PowerShell novo, escreve-se `keytool` no lugar do caminho entre aspas e do `&`. Os comandos foram escritos sem os poder correr em Windows; a criação da chave e a assinatura foram testadas em Linux.

**A palavra-passe e a chave nunca se escrevem numa conversa nem na pasta do projeto.** Gerar primeiro a palavra-passe num gestor de palavras-passe: 24 ou mais caracteres (64 foram testados), só letras sem acentos e números. O `keytool` pede-a duas vezes e não mostra nada no ecrã.

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -keystore "$HOME\eclusa.p12" -storetype PKCS12 -alias eclusa -keyalg RSA -keysize 4096 -validity 10950 -dname "CN=Eclusa Firewall, O=Cristallumnis, C=PT"
```

Mostrar a impressão digital e guardar a linha `SHA256`:

```powershell
& "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -list -v -keystore "$HOME\eclusa.p12"
```

Guardar o ficheiro `eclusa.p12` e a palavra-passe em dois sítios seguros. Se a chave se perder, ninguém consegue atualizar a app sem a desinstalar. Se alguém a roubar, pode assinar atualizações falsas.

## Pôr a chave no GitHub

O repositório tem de ser público: nos privados, o GitHub Free não deixa criar ambientes.

Copiar a chave em texto para a área de transferência:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$HOME\eclusa.p12")) | Set-Clipboard
```

1. Em **Settings → Environments**, abrir o ambiente `release`, ou criá-lo com esse nome exato.
2. Em **Deployment branches and tags**, escolher **Selected branches and tags** e juntar duas regras: o ramo `main` e a tag `v*`.
3. Em **Environment secrets**, juntar `SIGNING_KEY`, com o texto copiado, e `SIGNING_PASSWORD`, com a palavra-passe.
4. Copiar outro texto qualquer, para a chave sair da área de transferência, e apagá-la do histórico do Windows (Win+V).

Têm de ser segredos do ambiente, e não do repositório. Assim só `main` e as tags `v*` conseguem usar a chave.
