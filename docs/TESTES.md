# Testar a Eclusa Firewall

Os testes automáticos correm com um comando (ver [CLAUDE.md](../CLAUDE.md)). Este ficheiro explica como preparar uma máquina nova e como confirmar ao vivo o que eles não conseguem ver: o túnel verdadeiro, o arranque do telefone e o que o Android faz às outras apps.

## Preparar uma sessão nova na cloud

O Java 21 já costuma vir instalado, o Android SDK não:

```bash
export ANDROID_HOME=$HOME/android-sdk
mkdir -p "$ANDROID_HOME/cmdline-tools" /tmp/clt && cd /tmp/clt
curl -fsSLO https://dl.google.com/android/repository/commandlinetools-linux-9862592_latest.zip
unzip -q commandlinetools-linux-9862592_latest.zip && mv cmdline-tools "$ANDROID_HOME/cmdline-tools/latest"
yes | "$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" --licenses > /dev/null
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.0" "build-tools;36.0.0"
```

**Se o Maven Central responder 429** (demasiados pedidos, o que já aconteceu na cloud), usa-se o espelho da Google. Vai em `~/.gradle/init.d/mirror.gradle`, nunca no repositório. Os checksums continuam a ser verificados:

```groovy
settingsEvaluated { s ->
    [s.pluginManagement.repositories, s.dependencyResolutionManagement.repositories].each { repos ->
        repos.all { r ->
            if (r instanceof MavenArtifactRepository && r.url.toString().startsWith('https://repo.maven.apache.org/')) {
                r.url = 'https://maven-central.storage-download.googleapis.com/maven2/'
            }
        }
    }
}
```

## Emulador

Faltam mais três pacotes: `platform-tools`, `emulator` e uma imagem. Usaram-se `system-images;android-37.0;default;x86_64` (Android 17) e `system-images;android-34;default;x86_64` (Android 14).

```bash
echo no | "$ANDROID_HOME/cmdline-tools/latest/bin/avdmanager" create avd -n a17 -k "system-images;android-37.0;default;x86_64"
```

Na cloud não há aceleração por hardware, por isso é preciso desligá-la. As variáveis de proxy têm de ser retiradas antes de arrancar:

```bash
env -u HTTPS_PROXY -u HTTP_PROXY -u https_proxy -u http_proxy ANDROID_I_WANT_MY_TCG=yes "$ANDROID_HOME/emulator/emulator" -avd a17 -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -accel off -no-snapshot -memory 6144 -cores 4 -no-metrics
```

- **É muito lento:** o arranque demora vários minutos. Os tempos medidos ali não dizem quanto demora num telefone.
- **O Android reinicia sozinho se não se alargarem os limites de tempo.** Logo que o `adb` responda:

```bash
adb root && adb shell "setprop ro.hw_timeout_multiplier 20; stop; start"
```

- Não correr os testes automáticos ao mesmo tempo: a máquina não chega para os dois.
- Uma captura de ecrã pode deitar abaixo o Android do emulador. É um defeito gráfico do emulador, não da app.
- A imagem `default` não traz o Google Play services.

## O que confirmar ao vivo

As apps de teste ficam fora do repositório. Basta uma que tente ligar-se de segundo a segundo a um servidor nosso e o escreva no log. No Android 17 tem de ter `targetSdk` 36 ou menos, ou a permissão `ACCESS_LOCAL_NETWORK`: sem isso é o próprio Android que a impede de chegar à rede local, e parece bloqueada pela Eclusa.

A autorização de VPN dá-se sem tocar no ecrã, só para testes:

```bash
adb shell appops set com.cristallumnis.eclusa ACTIVATE_VPN allow
```

| Situação | O que tem de acontecer |
|---|---|
| App bloqueada, app permitida | A primeira não faz nenhuma ligação nem consulta DNS; a segunda liga |
| App instalada de novo, ou reinstalada depois de bloqueada | Fica bloqueada em poucos segundos |
| App permitida que o Android arquiva e depois restaura | Continua permitida |
| Reinício com a firewall ligada, sem meter o PIN | O túnel existe antes de arrancarem as apps que pedem para abrir com o telefone |
| Reinício com a firewall desligada à mão | Continua desligada |
| Processo da app morto | A firewall volta sozinha (cerca de 15 s no emulador) |
| Paragem forçada, e outra VPN ligada entretanto | A Eclusa pergunta antes de se ligar |
| Outra app fica com a VPN | A Eclusa mostra que está desligada, e avisa |

Para ver se o túnel existe e a quem se aplica: `adb shell dumpsys connectivity | grep "ni{VPN"`.

**Só num telefone:** a gestão de bateria do fabricante, as horas em repouso, a chegada de notificações pelo Google Play services e o aspeto dos widgets no ecrã inicial.
