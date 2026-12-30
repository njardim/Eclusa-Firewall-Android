# Plano da Eclusa Firewall

Atualizado em 2026-12-30.

## Regras

1. **Ler sempre este plano antes de fazer alterações.**
2. **Não alterar funcionalidades ou características da aplicação sem o consentimento prévio do responsável do projeto.** Primeiro propõe-se, e só se altera depois de haver acordo. Assim ninguém perde tempo a corrigir algo que foi feito sem estarmos sincronizados.
3. **A informação do projeto está sempre na pasta do projeto.** Tem de ser possível continuar o trabalho a partir de qualquer sessão ou conversa só com o que está aqui, sem passar informação de uma para outra. Por isso, cada decisão, cada passo concluído e cada passo novo escreve-se neste plano, no mesmo PR da alteração a que diz respeito. O repositório é público: chaves, palavras-passe e dados pessoais nunca se escrevem aqui.

O `CLAUDE.md`, na raiz, carrega este plano em cada sessão do Claude Code. Noutro tipo de conversa, é preciso pedir que o leia.

## O projeto

**A Eclusa Firewall é uma app para Android que bloqueia o acesso das outras apps à Internet.** O utilizador decide, app a app, quem tem rede. É gratuita, de código aberto (Apache 2.0), sem anúncios nem contas, e não precisa de root. Uma eclusa é uma comporta que só abre quando mandamos.

**Para quem:** qualquer pessoa com Android 14 ou mais recente, sem conhecimentos técnicos.

**Como funciona:** o Android deixa que uma app faça de VPN. A Eclusa põe as apps bloqueadas num túnel que não leva a lado nenhum e não toca nas outras. Não vê o tráfego de ninguém, e ela própria não tem acesso à Internet.

**O que não consegue fazer** está no [README](../README.md#what-it-cannot-do), e tem de continuar lá, à vista. Trava apps comuns, mas não serve de garantia contra uma app feita para a contornar.

| | |
|---|---|
| Nome | Eclusa Firewall |
| Identificador | `com.cristallumnis.eclusa` (depois de publicado, já não se pode trocar) |
| Versão | 1.0, por lançar. As seguintes são 1.1, 1.2 e assim por diante |
| Android | 14 ou mais recente |
| Línguas | 49, uma variante de cada. O português é o europeu |
| Repositório | `njardim/Eclusa-Firewall-Android`. Vai passar para a Cristallumnis depois da 1.0 |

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
| Widgets | O da firewall e o de cada app, com o ícone e o nome da app e o nosso escudo em baixo à direita: a cores se tem acesso, cinzento se não tem. Com a firewall desligada fica tudo cinzento. Um toque pede sempre confirmação |
| Lista de apps | O cabeçalho é "Acesso à Internet". A pesquisa procura no nome e no código da app, e mostra sempre o código |
| Textos | "App", e não "aplicação". ON e OFF em maiúsculas; em português, LIGADA e DESLIGADA. "Servidor DNS". Os botões usam o mesmo verbo que a pergunta |
| Apresentação | A app e o README falam só da Eclusa Firewall. O ficheiro `LICENSE` e os avisos no topo dos ficheiros alterados ficam, porque a licença os exige. O crédito ao código de origem está no ficheiro `NOTICE` |
| Histórico | Começa na 1.0. O anterior fica guardado num repositório privado |

**Já tentado e posto de lado,** para não voltar ao mesmo:

- juntar vários toques e aplicá-los 2 segundos depois: a app deixava de responder logo;
- uma opção para permitir o DNS, com uma janela a explicá-la: demasiado barulho e uma porta aberta;
- abrir o DNS só enquanto o Android o testa: deixava sair consultas a cada mudança de regra;
- fechar o aviso do DNS pela app: obrigava a dar-lhe acesso a todas as notificações do telefone;
- bloquear no arranque com uma permissão dada por `adb`: dependia de um computador.

## Ponto da situação

- As correções da última revisão entram na 1.0, e não na 1.1: não trazem funções novas, e o último APK de teste já as tinha.
- A app está completa para a 1.0, com testes automáticos, e a CI compila e testa cada alteração.
- A última revisão adversarial, de 2026-12-26, não encontrou falhas críticas nem altas. Os cinco problemas que encontrou, três médios e dois baixos, estão corrigidos.
- Num Samsung já se confirmou que bloquear e permitir apps, ligar e desligar a firewall e os widgets funcionam. No Knox corre uma segunda Eclusa, independente, só para as apps desse espaço.

## Próximos passos

### Fase 1: confirmar no telefone

- [ ] Reiniciar sem meter o PIN e ver se aparece o ícone de VPN, e quanto tempo demora.
- [ ] Bloquear uma app, deixar o telefone umas horas em repouso e confirmar que continua sem rede.
- [ ] Confirmar que chega uma notificação de uma app permitida, com o ecrã desligado.
- [ ] Validar os textos da app: a lista está em [MENSAGENS.md](MENSAGENS.md).

### Fase 2: preparar o repositório

- [x] Criar um repositório com o código da 1.0 num só commit, e os "Issues" ligados.
- [ ] Confirmar que está tudo bem.
- [ ] No repositório anterior, por esta ordem: apagar os segredos do ambiente `release`, mudar o nome para `Eclusa-Firewall-Android-OLD`, torná-lo privado e arquivá-lo. **Não o apagar:** tem o histórico completo do código.
- [ ] Mudar o nome do novo para `Eclusa-Firewall-Android` e torná-lo público. Com esse nome, a ligação da Ajuda na app (`HELP_URL`, em `Global.java`) já está certa.

### Fase 3: lançar a 1.0

- [ ] Pesquisar a marca "Eclusa" (TMview e INPI) antes de publicar.
- [ ] Ver o que pede o [registo de programadores da Google](https://developer.android.com/developer-verification), que se aplica também a apps fora da Play Store.
- [x] Criar a chave de assinatura e guardar cópias.
- [ ] Pôr a chave neste repositório, depois de ele ser público: passos em [LANCAMENTO.md](LANCAMENTO.md).
- [ ] Desinstalar a versão de teste, instalar o APK assinado que a CI guarda e repetir nele os testes da fase 1. A assinatura é outra, por isso as regras perdem-se desta vez.
- [ ] Publicar a release `v1.0` e confirmar a assinatura. O APK oficial instala-se por cima do anterior e mantém as regras.

### Fase 4: depois da 1.0

- [ ] Transferir o repositório para a Cristallumnis e corrigir o endereço na app (`HELP_URL`) e na tabela acima.
- [ ] Pedir a falantes nativos que revejam as traduções, quase todas feitas com IA.
- [ ] Decidir onde mais distribuir a app, além do GitHub.
- [ ] Recolher o que os utilizadores reportarem e acordar o que entra na 1.1. Ainda não há funcionalidades novas acordadas.

### Por decidir

- Guardar um APK de teste em cada PR? Hoje a CI só os guarda depois do merge para `main`.
