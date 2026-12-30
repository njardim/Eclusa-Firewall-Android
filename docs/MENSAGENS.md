# Mensagens da Eclusa Firewall 1.0

Todos os textos que a app mostra, em inglês e em português, para validar. O número serve para indicar cada acerto.

É uma cópia de 2026-12-30. Os textos verdadeiros estão em `app/src/main/res/values/` e `values-pt/`: uma mudança faz-se lá, e em todas as línguas. Depois da validação este ficheiro pode ser apagado.

## Ecrã principal

| N.º | Onde | English | Português |
|---|---|---|---|
| 1 | Título | Eclusa Firewall | Eclusa Firewall |
| 2 | Cabeçalho da lista | Internet access | Acesso à Internet |
| 3 | Firewall desligada (o escudo aparece entre as duas partes) | Firewall OFF. Press 🛡 to turn ON. | Firewall DESLIGADA. Toque em 🛡 para a LIGAR. |
| 4 | Pesquisa | Enter text to filter | Introduza o texto a procurar |
| 5 | Apps do sistema que partilham o mesmo identificador | _Apps (UID 10123) | _Apps (UID 10123) |
| 6 | Por baixo do Google Play services | Delivers the notifications of most apps | Entrega as notificações da maioria das apps |
| 7 | O mesmo, quando está bloqueado (a primeira palavra a vermelho) | Blocked: other apps may miss notifications | Bloqueado: outras apps podem perder notificações |
| 8 | A carregar: título | Loading App List | A carregar a lista de apps |
| 9 | A carregar: texto | Only apps that use the Internet are shown | Só são mostradas as apps que usam a Internet |

## Menu

| N.º | Onde | English | Português |
|---|---|---|---|
| 10 | Opção | View System Apps | Ver apps do sistema |
| 11 | O mesmo, quando a lista mostra as do sistema | View User Apps | Ver apps do utilizador |
| 12 | Opção | Allow/Block All | Permitir/bloquear tudo |
| 13 | Opção | Allow Local: None | Permitir rede local: Nenhuma |
| 14 | Opção | Firewall on Boot | Ligar no arranque |
| 15 | Opção | Firewall New Apps | Bloquear apps novas |
| 16 | Opção | Always-on VPN | VPN sempre ativa |
| 17 | Opção | Sort View | Ordenar a lista |
| 18 | Opção | Refresh Apps | Atualizar apps |
| 19 | Opção | View Logs | Ver registos |
| 20 | Opção | Language | Idioma |
| 21 | Opção | Help | Ajuda |

## Ligar e desligar a firewall (na app e no widget)

| N.º | Onde | English | Português |
|---|---|---|---|
| 22 | Título | Enable Firewall | Ligar a firewall |
| 23 | Texto | This will enable the firewall. The apps that you blocked will lose Internet access. | A firewall vai ser ligada. As apps que bloqueou deixam de ter acesso à Internet. |
| 24 | Botões | Cancel · Enable | Cancelar · Ligar |
| 25 | Título | Disable Firewall | Desligar a firewall |
| 26 | Texto | This will disable the firewall. All apps will be able to access the Internet. | A firewall vai ser desligada. Todas as apps passam a ter acesso à Internet. |
| 27 | Botões | Cancel · Disable | Cancelar · Desligar |

## Widget de uma app

| N.º | Onde | English | Português |
|---|---|---|---|
| 28 | Título, com o ícone | (nome da app) | (nome da app) |
| 29 | Texto, se está permitida | Do you want to block Internet access for this app? | Pretende bloquear o acesso à Internet desta app? |
| 30 | Texto, se está bloqueada | Do you want to allow Internet access for this app? | Pretende permitir o acesso à Internet desta app? |
| 31 | Botões | Allow · Block | Permitir · Bloquear |

## Bloquear o Google Play services (lista, widget e “Bloquear tudo”)

| N.º | Onde | English | Português |
|---|---|---|---|
| 32 | Título | Warning! | Atenção! |
| 33 | Texto (%s = Google Play services) | %s delivers most of the notifications of your apps. If you block it, the apps with Internet access may stop getting notifications. | O %s entrega a maior parte das notificações das suas apps. Se o bloquear, as apps com acesso à Internet podem deixar de receber notificações. |
| 34 | Botões | Allow · Block | Permitir · Bloquear |

## VPN sempre ativa (uma vez, e no menu)

| N.º | Onde | English | Português |
|---|---|---|---|
| 35 | Título | Always-on VPN | VPN sempre ativa |
| 36 | Texto | Turn this ON so that no VPN app can replace Eclusa Firewall.<br><br>1. Tap OK, and then the gear next to Eclusa Firewall.<br>2. Turn ON “Always-on VPN”.<br>3. Leave “Block connections without VPN” OFF, or the apps that you allow lose Internet access. | Ative esta opção para que nenhuma app de VPN substitua a Eclusa Firewall.<br><br>1. Toque em OK e depois na roda dentada ao lado de Eclusa Firewall.<br>2. Ative “VPN sempre ativa”.<br>3. Deixe “Bloquear ligações sem VPN” DESATIVADA, senão as apps que permite perdem o acesso à Internet. |
| 37 | Botões | Cancel · OK | Cancelar · OK |

## Permitir/bloquear tudo

| N.º | Onde | English | Português |
|---|---|---|---|
| 38 | Título | Allow/Block All Apps | Permitir/bloquear todas as apps |
| 39 | Texto, nas apps do utilizador | To block or allow all user apps select the appropriate button below. | Para bloquear ou permitir todas as apps do utilizador, toque no botão correspondente. |
| 40 | Texto, nas do sistema | To block or allow all system apps select the appropriate button below. | Para bloquear ou permitir todas as apps do sistema, toque no botão correspondente. |
| 41 | Botões | Allow All · Cancel · Block All | Permitir tudo · Cancelar · Bloquear tudo |

## Permitir rede local

| N.º | Onde | English | Português |
|---|---|---|---|
| 42 | Título | Allow A Local Subnet | Permitir uma sub-rede local |
| 43 | Texto | To allow traffic to a subnet even from blocked apps enter the subnet below: | Para permitir o tráfego para uma sub-rede, mesmo das apps bloqueadas, introduza-a abaixo: |
| 44 | Texto, por baixo dos campos | (This is designed for a trusted local subnet. If you are not sure, press Clear.) | (Destina-se a uma sub-rede local de confiança. Se não tem a certeza, toque em Limpar.) |
| 45 | Botões | Clear · Cancel · Allow | Limpar · Cancelar · Permitir |
| 46 | Aviso breve, se estiver errada | This is not a valid subnet | Esta sub-rede não é válida |

## Bloquear apps novas

| N.º | Onde | English | Português |
|---|---|---|---|
| 47 | Título, ao ligar a opção | Warning! | Atenção! |
| 48 | Texto | New apps are blocked when they are installed, until you allow them.<br><br>This takes a moment, so a new app may reach the Internet for a short time. | As apps novas são bloqueadas quando são instaladas, até as permitir.<br><br>Isto demora um momento, por isso uma app nova pode aceder à Internet durante um curto período. |
| 49 | Botões | OK | OK |
| 50 | Título da janela com as apps novas | New Apps | Apps novas |
| 51 | Botões | OK | OK |

## Ordem e idioma

| N.º | Onde | English | Português |
|---|---|---|---|
| 52 | Título | Select sorting option | Escolha a ordem |
| 53 | Opção | Apps A-Z | Apps A-Z |
| 54 | Opção | Allowed apps A-Z | Apps permitidas A-Z |
| 55 | Opção | Blocked apps A-Z | Apps bloqueadas A-Z |
| 56 | Título | Language | Idioma |
| 57 | Primeira opção (seguem-se as 49 línguas) | System language | Idioma do sistema |

## Notificações

| N.º | Onde | English | Português |
|---|---|---|---|
| 58 | Texto | The firewall is ON | A firewall está LIGADA |
| 59 | Texto | The firewall is OFF | A firewall está DESLIGADA |
| 60 | Texto | The firewall is OFF! Another VPN replaced it, or Android stopped it. | A firewall está DESLIGADA! Outra VPN substituiu-a ou o Android parou-a. |
| 61 | Título (o texto são os nomes) | New apps blocked | Apps novas bloqueadas |
| 62 | Título, se a opção de bloquear novas estiver desligada | New apps found | Apps novas encontradas |
| 63 | Texto | Cannot start Firewall! Please try again... | Não foi possível ligar a firewall! Tente novamente... |
| 64 | %s = o erro do Android | Cannot start Firewall: %s | Não foi possível ligar a firewall: %s |
| 65 | Texto | Cannot start Firewall on boot! Start manually... | Não foi possível ligar a firewall no arranque! Ligue-a manualmente... |
| 66 | Texto | Cannot start Firewall after termination! Start manually... | Não foi possível ligar a firewall depois de ter sido terminada! Ligue-a manualmente... |

## Categorias de notificações (nas definições do Android)

| N.º | Onde | English | Português |
|---|---|---|---|
| 67 | Nome | Firewall ON or OFF | Firewall LIGADA ou DESLIGADA |
| 68 | Nome | New Apps | Apps novas |
| 69 | Nome | Problems with the firewall | Problemas com a firewall |

## Escolha dos widgets e mosaico rápido

| N.º | Onde | English | Português |
|---|---|---|---|
| 70 | Widget da firewall e mosaico | Eclusa Firewall | Eclusa Firewall |
| 71 | Widget de uma app | Firewall App | App na firewall |
| 72 | Título do ecrã de escolha | Select App | Escolha a app |

## Registos

| N.º | Onde | English | Português |
|---|---|---|---|
| 73 | Título | View Logs | Ver registos |
| 74 | Sem registos | The logs are OFF. To turn them ON, choose a level in the menu: from 1, what the firewall does, to 4, every detail. | Os registos estão DESLIGADOS. Para os LIGAR, escolha um nível no menu: de 1, o que a firewall faz, a 4, todos os pormenores. |
| 75 | Menu | Select Logging Level | Escolha o nível de registo |
| 76 | Título dos níveis | Logging Level | Nível de registo |
| 77 | Primeiro nível (seguem-se 1 a 4) | 0 (OFF) | 0 (DESLIGADO) |
| 78 | Menu | Log to Logcat | Escrever no Logcat |
| 79 | Menu | Share Logs | Partilhar registos |
| 80 | Menu | Clear Logs | Limpar registos |
| 81 | Menu | Refresh | Atualizar |
| 82 | Primeira linha, depois de limpar | Log Cleared | Registo limpo |

## Outras

| N.º | Onde | English | Português |
|---|---|---|---|
| 83 | Aviso breve, se o Android não tiver o ecrã ou a app | This phone has no app or screen for that | Este telemóvel não tem uma app ou um ecrã para isso |
| 84 | Janela “Ajuda”, se não houver navegador | (endereço do README) | (endereço do README) |
| 85 | Lida em voz alta a quem não vê o ecrã | Allowed | Permitida |
| 86 | O mesmo | Blocked | Bloqueada |
| 87 | O mesmo | Details | Pormenores |
| 88 | O mesmo | Menu | Menu |
