# Plano da Eclusa Firewall

Atualizado em 2027-01-01.

## Regras

1. **Ler sempre este plano antes de fazer alterações.**
2. **Não alterar funcionalidades ou características da aplicação sem o consentimento prévio do responsável do projeto.** Primeiro propõe-se, e só se altera depois de haver acordo. Assim ninguém perde tempo a corrigir algo que foi feito sem estarmos sincronizados.
3. **A informação do projeto está sempre na pasta do projeto.** Tem de ser possível continuar o trabalho a partir de qualquer sessão ou conversa só com o que está aqui, sem passar informação de uma para outra. Por isso, cada decisão, cada passo concluído e cada passo novo escreve-se neste plano, no mesmo PR da alteração a que diz respeito. O repositório é público: chaves, palavras-passe e dados pessoais nunca se escrevem aqui.
4. **Um trabalho de cada vez, nunca em paralelo.** Só há um thread a trabalhar de cada vez, com um único agente, que faz as tarefas em sequência. Vale também entre threads diferentes: um só começa quando o outro acaba ou fica em pausa. Não se lançam subagentes nem threads em paralelo, mesmo que assim demore mais tempo, porque aumentam de forma drástica o consumo de tokens, e é preciso poupar.

O `CLAUDE.md`, na raiz, carrega este plano em cada sessão do Claude Code. Noutro tipo de conversa, é preciso pedir que o leia.

## Como trabalhamos

- As conversas são em português europeu.
- Uma alteração ao aspeto ou aos textos mostra-se antes, com uma imagem ou com a frase proposta. Só entra depois de aprovada.
- Quem decide e faz o merge é o responsável do projeto. O Claude abre o PR, corre os testes e diz o que ficou por confirmar.
- **Para testar no telefone, usa-se o APK que a CI assina depois do merge para `main`:** instala-se por cima da versão oficial e mantém as regras. Um APK feito antes do merge tem outra assinatura, e só se instala depois de desinstalar a oficial.
- Nas revisões ao código, primeiro apresentam-se os resultados. Só se corrige o que o responsável escolher.

## O projeto

**A Eclusa Firewall é uma app para Android que bloqueia o acesso das outras apps à Internet.** O utilizador decide, app a app, quem tem rede. É gratuita, de código aberto (Apache 2.0), sem anúncios nem contas, e não precisa de root. Uma eclusa é uma comporta que só abre quando mandamos.

**Para quem:** qualquer pessoa com Android 14 ou mais recente, sem conhecimentos técnicos.

**Como funciona:** o Android deixa que uma app faça de VPN. A Eclusa põe as apps bloqueadas num túnel que não leva a lado nenhum e não toca nas outras. Não vê o tráfego de ninguém, e ela própria não tem acesso à Internet.

**O que não consegue fazer** está no [README](../README.md#what-it-cannot-do), e tem de continuar lá, à vista. Mantém as apps sem rede, mas as apps maliciosas procuram formas de contornar qualquer firewall, como falhas do próprio Android. Se não se confia numa app, desinstala-se.

| | |
|---|---|
| Nome | Eclusa Firewall |
| Identificador | `com.cristallumnis.eclusa` (depois de publicado, já não se pode trocar) |
| Versão | 1.0. As seguintes são 1.1, 1.2 e assim por diante |
| Android | 14 ou mais recente |
| Línguas | 49, uma variante de cada. O português é o europeu |
| Repositório | `njardim/Eclusa-Firewall-Android`. Vai passar para a Cristallumnis em breve |

## Princípios

- **Segurança primeiro.** Nenhuma correção ou comodidade pode abrir uma porta na firewall.
- **Sem remendos.** O código tem de ser sólido e bem estruturado. Corrige-se a causa, não o sintoma.
- **Instala-se e funciona.** Nada pode depender de um comando no computador ou de algo fora da app.
- **O mínimo de permissões.** Não ter acesso à Internet é um dos motivos para confiar na app.
- **Pouco barulho.** Só os avisos e as perguntas que fazem falta, em palavras que qualquer pessoa entenda.
- **Responde logo.** Um toque tem efeito imediato.

## Decisões tomadas

| Tema | Decisão |
|---|---|
| DNS | As apps bloqueadas nunca fazem consultas DNS, e não há opção para o permitir. Com um DNS privado, o Android pode avisar que o servidor não está acessível quando se muda uma regra. Aceitamos esse aviso, e o README explica-o |
| Apps novas | Ficam bloqueadas até o utilizador as permitir. As que já lá estavam começam permitidas |
| Arranque | A firewall volta sozinha quando o telefone liga, antes do PIN, mas só se estava ligada |
| VPN sempre ativa | Só o utilizador a pode ligar, nas definições do Android. A app sugere-o uma vez |
| Google Play services | Pergunta sempre antes de o bloquear, também em "Bloquear tudo", porque entrega as notificações das outras apps |
| Registos | Desligados até o utilizador escolher um nível |
| Widgets | O da firewall e o de cada app, com o ícone e o nome da app e o nosso escudo em baixo à direita: a cores se tem acesso, cinzento se não tem. O nome e o ícone são os que a lista mostra, também quando várias apps partilham a mesma regra. Com a firewall desligada fica tudo cinzento. Um toque pede sempre confirmação |
| Ícones | O escudo com a comporta, a cores ou em cinzento. Os originais são os próprios ficheiros da app, e [ICONES.md](ICONES.md) explica como mudá-los |
| Título | No ecrã principal, a versão da app ao lado do nome, em letras pequenas e a cinzento. Se não couber, é ela que desaparece, e não o nome |
| Menu | "Atualizar apps" vem antes de "Ordenar a lista" |
| Lista de apps | O cabeçalho é "Acesso à Internet (x)". O x diz quantas apps da lista que se está a ver, a do utilizador ou a do sistema, têm acesso nesse momento: as permitidas ou, com a firewall desligada, todas. Pesquisar não o muda. A pesquisa procura no nome e no código da app, e mostra sempre o código |
| Textos | "App", e não "aplicação". ON e OFF em maiúsculas; em português, LIGADA e DESLIGADA. "Servidor DNS". Os botões usam o mesmo verbo que a pergunta |
| Apresentação | A app e o README falam só da Eclusa Firewall. O ficheiro `LICENSE` e os avisos no topo dos ficheiros alterados ficam, porque a licença os exige. O crédito ao código de origem está no ficheiro `NOTICE` |
| README | O responsável do projeto reviu o texto em 2026-12-31. Os limites dizem-se em poucas linhas, sem repetir o que já se subentende |
| CI | Não corre a cada commit. Um PR abre-se em rascunho, e a CI só corre quando fica pronto para rever, depois do merge para `main`, numa release ou a pedido. Alterações só a documentos ou imagens não a lançam. Antes de cada push corre-se o mesmo na máquina de quem altera |
| Histórico | Começa na 1.0. O anterior está guardado num repositório privado |

**Já tentado e posto de lado,** para não voltar ao mesmo:

- juntar vários toques e aplicá-los 2 segundos depois: a app deixava de responder logo;
- uma opção para permitir o DNS, com uma janela a explicá-la: demasiado barulho e uma porta aberta;
- abrir o DNS só enquanto o Android o testa: deixava sair consultas a cada mudança de regra;
- fechar o aviso do DNS pela app: obrigava a dar-lhe acesso a todas as notificações do telefone;
- bloquear no arranque com uma permissão dada por `adb`: dependia de um computador;
- pedir ao utilizador que exclua a Eclusa da hibernação, que para as apps sem uso ao fim de alguns meses: não está provado que afete uma VPN, e era mais uma pergunta. Pelo código do Android 17, a VPN sempre ativa, um widget ou abrir a app contam como uso.

## Ponto da situação

- **A 1.0 é a primeira versão, e está nas [releases](https://github.com/njardim/Eclusa-Firewall-Android/releases).** Saiu em 2026-12-31 do commit `8cf71bb`, e voltou a ser publicada em 2027-01-01 a partir do `07ed0df`, que só muda o README. A tag `v1.0` aponta para este. A assinatura do APK foi verificada, e a app lá dentro é igual à que se instalou no telefone para testar.
- Os testes automáticos passam em Android 14 a 17, e a CI compila e testa cada PR quando fica pronto.
- A última revisão adversarial é de 2027-01-01, e abrange todo o código. Não encontrou forma de uma app bloqueada ter rede com a firewall ligada, nem código morto. O que o responsável escolheu está corrigido na 1.1: ver a fase 2.
- A versão assinada está instalada num Samsung, também dentro do Knox, e funciona. No Knox corre uma segunda Eclusa, independente, só para as apps desse espaço. Falta a confirmação ao fim de várias horas: ver a fase 1.
- O repositório é novo e tem os "Issues" ligados. O anterior está privado e arquivado, e não se apaga: tem o histórico completo do código.

## Próximos passos

### Fase 1: confirmar a 1.0 no telefone

- [ ] Reiniciar sem meter o PIN e ver se aparece o ícone de VPN, e quanto tempo demora.
- [ ] Bloquear uma app, deixar o telefone umas horas em repouso e confirmar que continua sem rede.
- [ ] Confirmar que chega uma notificação de uma app permitida, com o ecrã desligado.
- [ ] Reiniciar, abrir o Knox e ver se a Eclusa de lá se liga sozinha, sem a abrir. No espaço privado do Android 15 não liga, e o README já o diz.

Uma release publicada não se substitui: se aparecer um problema, a correção sai na versão seguinte.

### Fase 2: a 1.1

O responsável do projeto pediu estas alterações em 2027-01-01:

- [x] No menu, trocar a ordem de "Ordenar a lista" e "Atualizar apps".
- [x] Mostrar a versão ao lado do título da app.
- [x] Mostrar no cabeçalho da lista quantas apps têm acesso à Internet.
- [x] Rever todo o código à procura de falhas, código morto ou repetido, e código por otimizar. Corrigiu-se:
  - o túnel abre logo quando um perfil de trabalho é pausado e retomado, sem esperar pelo serviço;
  - uma app desinstalada sai logo da lista e do widget, e já não aparece como nova;
  - o widget de apps que partilham uma regra mostra o nome e o ícone da lista;
  - uma app não consegue parecer duas no aviso de apps novas;
  - um toque desenha os widgets uma só vez, os ícones da lista ocupam menos de metade da memória, e "Bloquear tudo" guarda as regras de uma vez;
  - os registos leem-se, pesquisam-se e partilham-se sem prender o ecrã.

Falta ainda:

- [ ] Validar os textos da app: a lista está em [MENSAGENS.md](MENSAGENS.md). Os acertos entram nesta versão.
- [ ] Ver o que os utilizadores reportaram nos "Issues".
- [ ] Atualizar o plugin da Google (`com.android.application`) para a 9.6, se já for final, e com ele o Gradle: passos em [LANCAMENTO.md](LANCAMENTO.md#atualizar-as-bibliotecas).
- [ ] Mudar a versão, refazer as imagens e lançar: passos em [LANCAMENTO.md](LANCAMENTO.md).

### Fase 3: marca e distribuição

- [ ] Pesquisar a marca "Eclusa" (TMview e INPI).
- [ ] Ver o que pede o [registo de programadores da Google](https://developer.android.com/developer-verification), que se aplica também a apps fora da Play Store.
- [ ] Transferir o repositório para a Cristallumnis e corrigir o endereço na app (`HELP_URL`, em `Global.java`), no `SECURITY.md` e nestes documentos.
- [ ] Pedir a falantes nativos que revejam as traduções, quase todas feitas com IA.
- [ ] Decidir onde mais distribuir a app, além do GitHub.

### Por decidir

- Trocar o ícone da "Apps Direct", nas imagens do README e da loja, por um desenhado por nós? O atual usa a cabeça do robô do Android, que tem licença própria da Google.
- Proteger `main` e as tags `v*` com regras (Settings → Rules), para ninguém as apagar nem lhes reescrever o histórico? Não exigir que a CI passe: um PR só com documentos não a corre e ficaria bloqueado.
- Guardar um APK de teste em cada PR? Hoje a CI só os guarda depois do merge para `main`.
- Guardar as bibliotecas entre execuções da CI? O servidor delas recusa por vezes um download (`429`), e a CI falha sem o código ter culpa. Já aconteceu mais do que uma vez, mas com menos execuções deve acontecer menos.

## Segurança no GitHub

Em **Settings → Advanced Security** estão ligados a "Secret Protection" com "Push protection", os alertas e as "Security updates" do Dependabot com "Automatic dependency submission", e o "Private vulnerability reporting". O resto está em ficheiros:

| Ficheiro | O que faz |
|---|---|
| [SECURITY.md](../SECURITY.md) | Diz como comunicar uma falha em privado. É público, em inglês |
| [codeql.yml](../.github/workflows/codeql.yml) | Procura falhas no código e nos workflows, em `main` e uma vez por semana. Não corre em PRs |
| [dependabot.yml](../.github/dependabot.yml) | Uma vez por mês, avisa das versões novas. Atualizá-las: passos em [LANCAMENTO.md](LANCAMENTO.md#atualizar-as-bibliotecas) |

**O que já se viu, para não analisar outra vez:**

- **CodeQL, 3 avisos, nenhum é uma falha.** Fecham-se com "Dismiss alert":
  - `backup-enabled`: a cópia de segurança leva as regras, de propósito. Os registos ficam de fora.
  - `log-injection`: o ficheiro de registo já retira quebras de linha, e só o Android e a própria Eclusa conseguem enviar ordens ao serviço.
  - `relative-path-command`: o `logcat` é o do Android. Outra app não consegue trocá-lo.
- **Dependabot, 10 alertas em 2026-12-31, nenhum na app.** São de bibliotecas que o plugin da Google usa para compilar, e o APK não leva nenhuma. A versão 9.6 desse plugin, que em 2026-12-31 ainda não é final, resolve a maior parte, incluindo o único crítico: confirmou-se num ensaio. Atualizar quando sair.
- Não ligar a configuração automática do CodeQL, que corre em cada commit de um PR, nem "Immutable releases", enquanto a CI juntar o APK depois de a release estar publicada.

## Os documentos

| Ficheiro | O que tem |
|---|---|
| [CLAUDE.md](../CLAUDE.md) | Como compilar, onde está cada coisa e as convenções |
| [TESTES.md](TESTES.md) | Como preparar uma máquina nova e testar ao vivo |
| [LANCAMENTO.md](LANCAMENTO.md) | A chave de assinatura e como lançar uma versão |
| [MENSAGENS.md](MENSAGENS.md) | Todos os textos da app, em inglês e português |
| [ICONES.md](ICONES.md) | O escudo e todos os outros ícones, as cores e como mudá-los |
| [README.md](../README.md) | O que a app faz, para os utilizadores |

## As imagens do README e da loja

**Não se retocam nem se geram com IA: refazem-se com um comando**, que corre em cerca de um minuto:

```bash
tools/pictures/make.sh
```

A própria app desenha os ecrãs e os widgets, e o resto (telefones, fundo, frases) está em ficheiros de texto. Sem alterações, saem byte a byte iguais às que lá estão, como se confirmou em 2026-12-31. Por isso, depois de uma alteração só muda o que se quis mudar, e `git status` mostra quais. Com outra versão do Chromium pode haver diferenças mínimas no contorno das letras.

| Para mudar | Ficheiro, em `tools/pictures/` |
|---|---|
| As apps dos ecrãs e dos widgets, e quais estão bloqueadas | `PicturesTest.java` |
| Os ícones das apps inventadas | `icons.js` |
| O escudo e os outros ícones da app | Os da própria app: ver [ICONES.md](ICONES.md) |
| As frases, o fundo, os telefones e a ordem | `pictures.js` |

Se o aspeto da app mudar, basta correr o comando. Os ficheiros são `docs/hero.jpg`, `docs/screens.jpg`, `docs/icons.png` e os de `metadata/en-US/images/`. As apps são inventadas de propósito: não se mostram ícones de apps verdadeiras.
