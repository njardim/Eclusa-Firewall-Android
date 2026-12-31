# Os ícones da Eclusa Firewall

![Todos os ícones da app, em tema claro, em tema escuro e dentro da app](icons.png)

Foram desenhados de raiz para a Eclusa, e nenhum vem de terceiros. **Os originais são os próprios ficheiros da app,** em `app/src/main/res/`: desenhos vetoriais do Android, em texto. Não há ficheiros de um programa de desenho, nem nada para exportar.

## Mudar um ícone

1. Propor a alteração antes de a fazer, como manda o [plano](PLANO.md#regras).
2. Editar o ficheiro do ícone, ou a cor em `values/colors.xml`.
3. Refazer as imagens. O mesmo comando desenha a folha acima, o ícone da loja (`metadata/en-US/images/icon.png`) e as imagens do README, sempre a partir dos ícones da app:

```bash
tools/pictures/make.sh
```

4. Ver na folha se tudo se distingue bem nos dois temas, e mostrá-la ao responsável do projeto.
5. Correr os testes: ver [CLAUDE.md](../CLAUDE.md).

## O escudo

É um escudo com uma comporta ao meio, que segura a água de um dos lados: uma eclusa. Desenha-se numa grelha de 24 × 24, e a comporta é o espaço vazio entre as duas metades.

| Parte | Traço (`pathData`) |
|---|---|
| Metade esquerda | `M11.1,2.31L3.75,4.86V11.84C3.75,16.7 6.9,19.9 11.1,21.62Z` |
| Metade direita | `M12.9,2.31L20.25,4.86V11.84C20.25,16.7 17.1,19.9 12.9,21.62Z` |
| Água, por cima da metade esquerda | `M3.75,10.6q1.8375,-1.7 3.675,0t3.675,0V21.62C6.9,19.9 3.75,16.7 3.75,11.84Z` |
| Janela, só na versão de uma cor | `M5.25,5.93L9.6,4.42V10.4q-1.0875,1.3 -2.175,0t-2.175,0Z` |

**A forma está em três ficheiros, e muda-se nos três:** `ic_shield`, `ic_shield_on` e `ic_shield_off`. Tudo o resto os usa: o ícone da app, os widgets, o ícone da loja e o logótipo das imagens.

## Os ficheiros

Estão em `drawable/`, exceto o `ic_launcher`, que está em `mipmap-anydpi/`.

| Ficheiro | O que é |
|---|---|
| `ic_launcher` | O ícone da app, e o widget da firewall quando está ligada. É o `ic_shield_on` sobre azul-escuro. Quem usa ícones com a cor do tema vê o `ic_shield` |
| `widget_off` | O mesmo ícone em cinzento: o widget da firewall quando está desligada |
| `widget_shield_on`, `widget_shield_off` | Os dois ícones anteriores, a um quarto do tamanho, no canto do widget de cada app |
| `widget2_preview` | O widget de uma app, na lista de widgets do Android |
| `ic_shield_on`, `ic_shield_off` | O escudo no topo da app, a cores e em cinzento |
| `ic_shield` | O escudo de uma só cor: notificações, mosaico rápido e ícones com a cor do tema |
| `ic_alert` | A notificação de um problema com a firewall desligada |
| `state_allowed`, `state_blocked` | O estado de cada app na lista |
| `ic_app` | Uma app que não tem ícone, ou enquanto ele não chega |
| `ic_apps` | Várias apps que o Android trata como uma só |
| `ic_search`, `ic_clear`, `ic_more` | Pesquisar, limpar a pesquisa e menu |

## As cores

Estão todas em `values/colors.xml`. O branco dos desenhos é `#FFFFFF`, e os quadrados de `ic_app` e `ic_apps` têm as suas próprias cores no ficheiro.

| Nome | Cor | Onde |
|---|---|---|
| `brand` | `#35B8C6` | A água, e os destaques da app |
| `brand_dark` | `#0E2C48` | O fundo do ícone da app |
| `off_light` | `#A9B3BC` | O escudo em cinzento |
| `off_water` | `#77828C` | A água em cinzento |
| `off_dark` | `#434B54` | O fundo do ícone em cinzento |
| `allowed` | `#2FB67C` | App permitida |
| `blocked` | `#E5484D` | App bloqueada |
| `background` | `#121212` | O fundo dos ecrãs |
| `floating` | `#262B31` | O fundo das janelas e dos menus |

## O que não se pode perder

- **O escudo pequeno dos widgets é uma réplica exata do ícone grande.** Não se desenha à parte: é o mesmo ficheiro, reduzido. Há um teste que o confirma.
- **`ic_shield_on` e `ic_shield_off` têm 76 dp.** Com menos, ficam desfocados nos widgets, porque o Android desenha-os nesse tamanho e depois amplia-os. Também há um teste.
- **`ic_shield` e `ic_alert` são só brancos.** É o Android que lhes dá cor, conforme o tema.
- **Os 15% de margem no `ic_launcher` e no `widget_off`.** Com menos, os cantos do escudo chegam à borda nos telefones com ícones redondos.
- **Com a firewall desligada, tudo nos widgets fica cinzento.** O ícone de cada app passa para tons entre `off_dark` e `off_light`, em `Widget2Provider`.

Os ícones das apps inventadas, que só aparecem nas imagens do README e da loja, são outra coisa: estão em `tools/pictures/icons.js`, e o [plano](PLANO.md#as-imagens-do-readme-e-da-loja) explica-os.
