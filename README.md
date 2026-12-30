# Metrô Ceará — horários

App Android **não oficial** com os horários das linhas do Metrofor (Fortaleza,
Sobral e Cariri). Sempre que é aberto, o app **baixa os horários do dia
publicados pelo Metrofor** (veja [Horários do dia](#horários-do-dia)). Sem internet,
tudo continua funcionando com a última cópia guardada no aparelho e, em último
caso, com a grade que vem no APK.

## Baixar

**Página do app, para divulgar:** <https://metrocearahorarios.com.br/>
— o guia das estações e linhas, com a apresentação do app (o que faz e como
instalar, para quem não é programador); gera uma prévia bonita ao colar o link
no WhatsApp.

**[▶ Baixar na Play Store](https://play.google.com/store/apps/details?id=io.github.giova.metroceara)** — publicado em 11/11/2026, grátis,
Android 7 ou mais novo (por enquanto só no Brasil). A página do app oferece
esse caminho (e a versão lite); o APK abaixo fica para quem chega pelo GitHub.
Quem instalou o APK e quer passar para a loja precisa desinstalar antes: as
assinaturas são diferentes.

**[⬇ Baixar a última versão (APK)](https://github.com/giovanildo/metro-ceara-horarios/releases/latest)**
— Android 7 ou mais novo. Ao abrir o arquivo, permita instalar apps dessa fonte;
se o Play Protect avisar "app não verificado", toque em *Mais detalhes →
Instalar mesmo assim*. Para atualizar sozinho, use o
[Obtainium](https://github.com/ImranR98/Obtainium) com o endereço deste
repositório.

O material de divulgação (stories, vídeos, cartazes, posts do Instagram e do
Facebook) é gerado pelos scripts de [`tools/video/`](tools/video/) numa pasta
`divulgacao/` que fica fora do repositório.

A tela inicial destaca uma estação com a próxima partida de cada sentido — nos
terminais, só o sentido em que dá para partir (o que termina ali só teria
chegadas). A tela de horários de um terminal também mostra só esse sentido.
Cada sentido aparece com "sentido" pequeno em cima do nome da ponta da linha (no
app e na lite; o widget mantém a seta, por falta de espaço), para não parecer o
nome de uma estação de destino. Na tela da estação, as abas são um trilho na cor
da linha: a estação é a bolinha no meio (no terminal, na ponta) e cada aba tem
um metrô indo para a sua ponta. O sentido 0 da linha fica sempre à esquerda. Nos
cartões do início e das integrações, uma seta curva com o metrô de frente vira
para o mesmo lado (`ui/DirectionLabel.kt`). Na tela da estação, debaixo das abas, vem por
onde ele passa: "Passa por **Padre Cícero, Porangabussu, Couto Fernandes,
Juscelino Kubitscheck**… até Carlito Benevides · 16 estações" (as 4 primeiras
estações do caminho; `data/DirectionVia.kt`). Pelo
GPS, aparecem **duas estações**: a mais próxima e a mais próxima de **outra
linha**, até 3 km (ajustável); sem outra linha por perto, a segunda mais próxima
da mesma linha (`nearestTwo`, em `data/Geo.kt`). Perto de São Benedito, São
Benedito e Moura Brasil (Oeste); em Parangaba, a Sul e a Nordeste; em Mondubim,
Mondubim e Manoel Sátiro. Uma **terceira** entra quando há outra estação até a
mesma distância (primeiro de uma linha que ainda não apareceu;
`nearestStations`). Como os cartões da viagem, **só uma fica aberta** (no
começo, a mais perto), com o tempo que falta ("em 7 min") grande e a hora
embaixo; as outras ficam **compactas**, só com nome, linha e distância
("Jereissati · Linha Sul · 2,3 km em linha reta"). Tocar numa compacta
abre ela, com os horários; tocar na aberta leva à estação. No app e na lite. A busca **"Para onde você vai?"** fica na
aba **Planeje sua viagem** e sai da estação em destaque ([abaixo](#para-onde-você-vai-roteiro-na-mesma-linha-ou-com-integração)). A
estação em destaque pode vir de duas fontes:

- **A mais próxima de você**, o que exige `ACCESS_FINE_LOCATION`. A permissão só
  é pedida quando você toca no botão, nunca ao abrir o app, e as features de
  localização estão declaradas com `required="false"` — o app instala e funciona
  em aparelho sem GPS. A distância mostrada é **em linha reta** e a tela diz isso
  ("1,5 km em linha reta, sem contar ruas nem trânsito"; na lite também), para
  ninguém achar que o app considera ruas, mão de direção ou trânsito. Uma posição
  menos precisa não substitui a atual por 2 minutos (ajustável); depois disso, só
  entra se contradisser a atual, pelo dobro da margem de erro informada
  ([`data/HomeFix.kt`](app/src/main/java/io/github/giova/metroceara/data/HomeFix.kt)).
  Os registros de campo mostravam a rede, com 600 m ou mais de incerteza, tomando o
  lugar de uma posição de 5 m, e a distância pulava de 1,5 km para 765 m.
  **O Wi-Fi da estação vem antes do GPS** (05/12/2026): se o celular vê a rede
  Wi-Fi do Metrofor de uma estação, a pessoa está nela. A estação aparece na hora
  com "Você está aqui" e, no lugar da distância, "Você está nesta estação" (até a
  1.163, "Pelo Wi-Fi da estação": podia parecer que era preciso se conectar), também
  nas subterrâneas (Benfica, São Benedito, José de Alencar, Chico da Silva),
  onde o GPS some. Com o app na tela e a estação vindo da posição (não a
  fixada), ele pede uma busca de redes ao abrir e depois só lê, a cada 10 s, o
  que o Android já buscou (de graça; `WifiHere.strongest`, a rede mais forte
  quando duas estações coladas aparecem). Enquanto o Wi-Fi foi visto há até
  1 min (`HOME_WIFI_HOLD_MILLIS`), o GPS não troca a estação; ao sair, a rede
  some e o GPS volta. Como Sua ida e volta, "Para onde você vai?" e a distância
  até a partida saem dessa estação, melhoram juntos. Só as 18 estações da Linha
  Sul com rede na tabela; segue a chave **Wi-Fi das estações** (Configurações →
  Ajustes finos → Sensores e localização). Eventos `home_wifi` e `home_gps_skip` com `kept=wifi` no
  registro de testes.
- **Uma estação escolhida à mão.** Não exige permissão nenhuma, e ganha da
  localização quando existe, porque é uma escolha explícita. Desde a 1.153 ela se
  escolhe numa lista com busca: no [guia da primeira abertura](#conheça-o-app-e-o-site)
  ou em "Escolher minha estação ›", no cartão da tela inicial; antes, só pela estrela
  na tela de partidas, que continua valendo. O cartão dela tem **Trocar** e, embaixo,
  "Usar minha localização", que só solta a escolhida se a permissão for dada.

Sem permissão e sem estação escolhida, o app continua inteiro: o cartão vira um
convite com os dois caminhos e o resto funciona igual. Na lite a escolhida fica em
`localStorage["minha-estacao"]` (`#/minha-estacao`), e lá a localização, quando
existe, vem primeiro.

### Barra de baixo e o Mais

Embaixo, uma barra com ícone e nome em cada botão
([`ui/RoutesScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/RoutesScreen.kt)):
**Início** (a tela inicial, só horário), **Planeje sua viagem** ("Para onde
você vai?" e Casa e Trabalho), **Linhas** (a lista das linhas; tocar abre as
estações), **Nina** (abre direto o WhatsApp da Super NINA; ver
[Nina](#nina-super-nina)) e **Mais**, uma lista que sobe de baixo por cima da tela
([`ui/HomeMenu.kt`](app/src/main/java/io/github/giova/metroceara/ui/HomeMenu.kt)):
em quatro grupos: **Para a viagem** (Passagem, [Passatempos](#passatempos)), **Seu dia a dia**
([Feriados e dias especiais](#feriados-e-dias-especiais), Sua ida e
volta, Suas rotinas), **Do seu jeito** (Conte sobre você, Configurações) e **O app**
(Conheça o app, De onde vem cada informação, Sobre o app; ver [Conheça o app e o site](#conheça-o-app-e-o-site)).
No rodapé, o botão **Passar o app para alguém** e a versão do app (ajuda quando
alguém manda print). Desde a 1.142 (variante B das prévias de 08/12): 9 itens em vez
de 12 (10 com os Feriados e dias especiais, da 1.165); a Nina fica só na barra, o passeio pelo site foi para o fim do Conheça o app
e para o Sobre. Regras da organização: até 7 itens por grupo, sem lista dentro de
lista, título claro com subtítulo. Na lite, só os que ela tem (com Notícias do
Metrofor em Do seu jeito). Ícone sem nome não serve para
todo mundo, por isso cada botão diz o que faz; com letra grande, "Planeje sua
viagem" quebra em duas linhas (com a Nina são cinco botões, e a letra da barra
fica um pouco menor para continuar em duas linhas). A aba aberta volta depois de abrir uma linha.
Com o trajeto aberto, a barra e as abas dão lugar à tela do trilho; ao terminar
ou encerrar a viagem, o app volta ao Início.

### Feriados e dias especiais

No Mais, em Seu dia a dia (app e lite, 1.165, 26/12/2026): os dias que o Metrofor anunciou, de
hoje em diante, um embaixo do outro, do `regras.json` › `operacoes`. Cada item diz a data e o
que muda ("Sem metrô e VLT", "Horário especial", "Sem VLT em Sobral e no Cariri"); tocar abre como
fica cada linha, as palavras do aviso, o link da notícia com a data e o Compartilhar. Dias
seguidos na lista com o mesmo funcionamento viram um item só ("Sábados 2, 9 e 16/1"); hoje fica
sempre separado, com contorno. Linha que a notícia não cita mostra "veja a notícia": o app não
inventa horário. Tocar num aviso do Metrofor (tela inicial ou da estação) abre a lista já no dia
dele, e a notificação de dia especial também; só as outras notícias ("Todas as notícias") abrem
direto a notícia. Com dois avisos ou mais, o app cria o próprio grupo de notificações, que abre a
lista: no grupo que o Android monta sozinho, o toque só abria a tela inicial. A regra está em
[`data/SpecialDays.kt`](app/src/main/java/io/github/giova/metroceara/data/SpecialDays.kt)
(testes em `SpecialDaysTest`) e em `diasEspeciais` (`docs/horarios/dados.js`): mudar os dois juntos.

### Nina (Super NINA)

A **Super NINA** é o canal de denúncia de importunação sexual pelo WhatsApp
((85) 93300-7001), do Metrofor com a Etufor e a Secretaria das Mulheres; desde
dez/2025 vale no metrô e nos VLTs de Fortaleza, Caucaia, Maracanaú e Pacatuba
(não em Sobral e no Cariri). Na barra de baixo (desde a 1.101; até a 1.141 também no Mais), o item é só um **rostinho** (desenho do
app, `res/drawable/ic_nina.xml`, não a personagem da campanha) e o nome
**Nina**: nenhuma palavra que chame atenção de quem olha a tela. O toque abre
direto a conversa (`wa.me`); o TalkBack lê "Nina: abre o WhatsApp da Super
NINA". O toque não fica registrado em lugar nenhum. O número e as linhas
atendidas vêm do `regras.json` ("nina", com a fonte), então mudam sem versão
nova; perto de uma estação de Sobral ou do Cariri, o botão da barra some. A Super NINA
registra a denúncia mas não manda ajuda na hora (com a importunação
acontecendo, o Metrofor orienta procurar um funcionário); isso fica na fonte,
em "De onde vem cada informação", e não no menu, a pedido, para não alarmar
quem olha a tela. A explicação aparece uma vez, na 3ª tela do
[guia da primeira abertura](#conheça-o-app-e-o-site) (desde a 1.141).

**Premissa (06/12/2026):** não é esconder a Nina, é tornar **ridiculamente
simples acionar** a Super NINA; entre explicar e deixar acessível, acessível
ganha. O nome curto na barra é discrição para quem está do lado, não segredo.
Por isso ela está em quatro lugares, todos a um toque do WhatsApp: a barra de
baixo, o Mais, o botão do modo viagem (`TripRailScreen`) e, desde a 1.141, o
**atalho do ícone do app** (segurar o dedo no ícone → "Nina";
[`ui/NinaShortcut.kt`](app/src/main/java/io/github/giova/metroceara/ui/NinaShortcut.kt),
atalho dinâmico que o `AppRoot` põe ou tira pela mesma regra da barra: some perto
de Sobral e do Cariri). A explicação completa fica no site, na página
[Vagão feminino e Nina](docs/mulheres/index.html).

### Passatempos

No grupo Para a viagem do Mais (app e lite; até a 1.141, primeiro item com destaque): o **Caça-estações** (a história do dia, do
"Por que esse nome?" das estações, com as palavras em destaque escondidas num
quadro 10×10) e a **Cruzadinha** (palavras cruzadas 5×5 com dicas do Ceará e
teclado na tela). Um jogo novo por dia, igual para todos (sorteio pela data de
Fortaleza), em rodízio: 31 histórias e 32 grades. As páginas moram no site
(`docs/passatempos/`); o app leva uma cópia nos assets, copiada pela tarefa
Gradle `copyPassatempos` a cada build, e abre num WebView
([`ui/PassatemposScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/PassatemposScreen.kt))
com o endereço do site: abre **sem sinal** (estações subterrâneas) e, com
internet, baixa a versão do site para a próxima vez, então histórias e grades
novas chegam sem versão nova. Links para as estações abrem no navegador. Na
lite, o item leva a `../passatempos/` (fora do service worker: precisa de internet).

**Regra (16/11):** um por dia, **sem sequência de dias, sem notificação, sem
placar** e sem "jogar os anteriores"; sem cadastro, progresso só no aparelho
(localStorage), partida que cabe numa viagem. O limite diário existe para não
prender ninguém; o que vicia é a sequência com notificação, e isso fica de fora.

### Fale com quem faz o app

No Sobre (app e lite, 1.165, 26/12/2026): um botão que abre o WhatsApp de quem faz o app, com a versão já
na mensagem. O texto separa os assuntos: quem responde é o passageiro que fez o app; reclamação
do serviço vai para a ouvidoria do Metrofor, em Passagem.

### Conheça o app e o site

O Conheça o app é item do grupo **O app** do Mais (desde a 1.117); o Conheça o site foi item também até a 1.141.

**Primeira abertura depois de instalar** (desde a 1.141; da 1.118 à 1.140 era o
Conheça o app inteiro, com 9 telas): um guia curto de **4 telas**
(`FirstRunGuide` em [`ui/TourScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/TourScreen.kt)),
porque quem acabou de instalar quer ver o horário, e pouca gente passava da
terceira tela:

1. **Horários do metrô e do VLT**: o que o app faz, com o print da tela inicial;
2. **Como achar a sua estação?** (desde a 1.153; antes, "Por que a localização?",
   com Permitir e Agora não). **Usar o GPS** chama o pedido do Android (o mesmo
   `permissionLauncher` do "Usar minha localização") e já passa para a próxima;
   **Escolher na lista** abre as estações e segue depois da escolha. Quem já deu a
   permissão ou já escolheu vê só "Próximo";
3. **Nina**: o rostinho e uma frase só, dizendo para que serve o ícone do
   rodapé (abre o WhatsApp para avisar quando alguém "passar dos limites" no
   metrô ou no VLT; 09/12, antes era uma explicação longa), vista uma vez só.
   Sem "importunação", "denúncia", 190, polícia nem o nome do Metrofor (08/12). O mesmo texto em `first_nina_text` e em `primeiraVisita()`
   da lite. Só aparece se o `regras.json` tem o bloco "nina";
4. **Vamos deixar o app do seu jeito?**, com **Personalizar** (as perguntas do
   Conte sobre você começam direto na primeira; voltar dela retorna a essa tela)
   e **Pular**.

**Pular** no topo leva à última tela; o voltar do Android também. Quem atualiza
não vê. A marca "já viu" fica no `metrofor_primeira_abertura`, **fora do backup do
Android** (`res/xml/backup_rules.xml` e `data_extraction_rules.xml`, desde a
1.119): o backup devolve as configurações a quem reinstala, e com a marca junto o
guia não aparecia (na 1.118).
Na lite, a primeira visita abre `#/conheca/inicio` com as mesmas telas
(`primeiraVisita()` no `app.js`, título "Boas-vindas"; a Nina só onde ela atende,
o Usar o GPS chama a localização do navegador e o Escolher na lista abre
`#/minha-estacao/inicio`), e o Personalizar leva a
`#/sobre-voce/inicio`.

- **Conheça o app** ([`ui/TourScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/TourScreen.kt)):
  um recurso por vez, passando para o lado (`HorizontalPager`), com bolinhas,
  "Experimentar" e "Próximo"/"Concluir". São 8: Casa e Trabalho, Para onde você
  vai?, Me avise a hora de descer, Avisar alguém, hora de sair, widget, bike e dias especiais.
  Cinco mostram a tela real (`res/drawable-nodpi/tour_*.webp`, as mesmas de
  `docs/img/tela-*.jpg`); os outros três, um desenho marcado "Exemplo" (o da
  bike usa o `BikeBoardingNotice` de verdade). "Experimentar" abre o lugar
  certo (Sua ida e volta, Para onde você vai?, Suas rotinas) e, na volta, o
  tour continua no mesmo recurso (`tourPage` no `AppRoot`); no widget, o botão
  é **Pôr na tela** (`requestPinAppWidget`, o 2×2; onde o Android não deixa,
  um aviso com o caminho à mão). Bike e dias especiais não têm botão. A Nina
  não entra aqui: ela tem a sua tela só no guia da primeira abertura. Na lite, `#/conheca/<n>` (`telaConheca` no `app.js`): os 7 que
  ela tem, num carrossel com `scroll-snap`, e o último convida para o app
  Android (aviso de descer e widget); o número no endereço faz a volta do
  "Experimentar" cair no mesmo recurso.
- **Passeio pelo site ↗** abre no navegador o [Passeio pelo site](#site-e-página-de-apresentação):
  no app, botão no último recurso do Conheça o app (`passeio/?de=app`) e no Sobre
  (`?de=sobre`); na lite, só no Sobre (o fim do Conheça o app já convida para a Play).

### Conte sobre você: perguntas, jeito dos horários e ordem

O app faz muita coisa, mas o propósito é simples: a pessoa ver logo quando
passa o próximo metrô. Por isso a tela inicial é uma lista de blocos e, no
padrão, mostra só o que serve a todos; o que depende de a pessoa configurar
(Casa, Trabalho e rotinas) entra quando ela usa:

1. os **avisos do Metrofor**, todos juntos e acima de tudo, de hoje e dos
   próximos dias (na lite também; só no app dá para mover o bloco). Se a pessoa
   esconder o bloco, o aviso de hoje continua acima das estações, porque os
   horários do dia são outros. Toda operação especial anunciada
   (ENEM, eleição, feriado) aparece desde o dia em que a notícia sai, não só na
   véspera, juntando os dias da mesma notícia ("Metrofor, domingo (8/11) e
   domingo (15/11):"). Desde a 1.152 a notícia que vale hoje e nos próximos dias é
   um aviso só, com os dias por extenso (`NoticeDays`; na lite, `diasDoAviso`):
   "hoje e aos sábados até 16/1" quando se repete toda semana, "de hoje a
   sexta-feira (18/12)" só para mais de três dias corridos, e lista no resto. Desde a 1.153, o aviso que **não afeta a pessoa** fica em uma
   linha ("Hoje: sem VLT em Sobral e no Cariri ›"), e tocar abre ele inteiro
   ([`data/ShortNotice.kt`](app/src/main/java/io/github/giova/metroceara/data/ShortNotice.kt);
   na lite, `avisoCurto`): só quando param apenas as linhas de Sobral e/ou do Cariri,
   o resto segue a grade comum (`grade_comum`) e nenhuma das linhas paradas é de uma
   estação perto, da escolhida, de Casa ou de Trabalho. Feriado, ENEM e eleição ficam
   inteiros, e também para quem está a mais de 30 km de qualquer estação (num dia sem
   VLT a grade pode vir sem as de lá). Com o app fechado, a cada ~3 h o app confere o
   `regras.json` (só baixa se mudou) e **notifica** a operação nova, uma vez por
   dia anunciado ([`alerts/`](app/src/main/java/io/github/giova/metroceara/alerts/),
   WorkManager); se o app estiver aberto, o aviso já está na tela e não há
   notificação. No Android 13+, sem a permissão de notificação, quando há aviso
   aparece no fim da tela inicial (até a 1.152, debaixo do aviso) o convite "Quer receber uma notificação…?" (**Avisar** / **Agora
   não**); recusado ou negado, não volta;
2. **Sua ida e volta**, para quem configurou; só com as estações, os atalhos
   **Trabalho e Casa** (sempre debaixo da busca, em Planeje sua viagem). Desde a
   1.152 o bloco fica fora da tela inicial até a pessoa definir um dos dois;
3. **as estações mais próximas** (sempre aparecem: é o motivo do app), uma aberta
   e as outras compactas. Desde a 1.124 a última viagem não aparece mais aqui: as
   viagens recentes ficam em Planeje sua viagem;
4. as **rotinas** (desde a 1.152, só depois de criar a primeira);
5. o **Bicicletar** (no padrão desde a 1.152; some com "Não uso o Bicicletar").

No cartão da estação aberta, a **regra da bike** também aparece no padrão (some com
"Não levo bike"); a passagem da meia e o **elevador ou rampa**, só para quem responde
"Sim" no Conte sobre você. O que fica fora do padrão está em `HomeLayout.DEFAULT_HIDDEN`.
Quem já tinha lugares ou rotinas salvos, ou escolheu o que aparece, continua como estava.

**Esconder pela janela de cada coisa** (1.152): nada de botão fixo na tela inicial.
Tocar na linha da bike abre a regra da semana, com "Não levo bike no metrô"; tocar no
cartão do Bicicletar explica o que ele é, com "Não uso o Bicicletar". Cada opção esconde
só aquilo que a janela explica, com **Desfazer** na hora e a volta em Mais → Conte sobre
você. Até a 1.151 as duas eram uma chave só; quem a tinha desligado segue sem as duas
(`HomeLayout.splitBike`; na lite, `localStorage["bike-separada"]`).

**Esconder / Mostrar** (1.101; [`ui/CollapsibleRow.kt`](app/src/main/java/io/github/giova/metroceara/ui/CollapsibleRow.kt)),
como o saldo escondido dos apps de banco: o bloco de Casa e Trabalho (ou Sua ida e
volta) tem em cima "Seus lugares · **Esconder ˄**"; escondido, vira uma linha fina
"🏠 💼 Casa e Trabalho · **Mostrar ˅**". A escolha fica guardada
(`HomeLayout.placesCollapsed`) até a pessoa tocar de novo; os
avisos e as estações nunca se escondem. Na aba Planeje sua viagem, Casa e Trabalho
aparecem sempre. Na lite é igual (`localStorage["recolhido"]`).

"Para onde você vai?" e as linhas ficam nas abas da barra de baixo, não na
tela inicial (`HomeBlock.inRoutes`); uma ordem guardada antes disso continua
valendo para os outros blocos.

**Conte sobre você** (no Mais; [`ui/ProfileScreens.kt`](app/src/main/java/io/github/giova/metroceara/ui/ProfileScreens.kt),
v1.98) junta tudo o que deixa a tela inicial do jeito da pessoa, sem cadastro e
sem "perfil" (que lembra login). Na **primeira abertura depois de instalar**
(`HomeLayoutStore.shouldAskProfile`: `firstInstallTime == lastUpdateTime`; quem
atualiza de uma versão anterior não vê), depois do [guia da primeira abertura](#conheça-o-app-e-o-site),
cuja última tela faz a apresentação, as **6 perguntas**, uma por tela, com
**Pular** em todas e cada resposta gravada na hora:

1. **Com que frequência você anda de metrô ou VLT?** (`RideFrequency`): *Todo dia
   ou quase* mostra Trabalho e Casa e as rotinas; *Estou conhecendo a cidade*
   esconde os dois; *Às vezes* não muda nada;
2. **Você vai ao trabalho ou à escola…?** O "Sim" mostra Trabalho e Casa e já
   pede as duas estações ali mesmo;
3. **Você leva bicicleta no metrô ou no VLT?** (a regra da bike no cartão: sem resposta
   ela aparece, só o "Não" esconde; o Bicicletar tem chave própria no resumo);
4. **Você paga meia ou tem gratuidade?** (a passagem e o guia da meia no cartão);
5. **Você precisa de elevador ou rampa?** (a acessibilidade da estação no cartão);
6. **Como você quer ver os horários?** (a prévia em cima e os cinco jeitos).

No fim, e depois pelo Mais, o resumo "Pronto! Seu app ficou assim", onde tudo muda
ali mesmo: a frequência (**Mudar**), os interruptores, Casa e Trabalho, o jeito dos
horários e a **Ordem da tela inicial**. A pergunta "qual linha você mais usa"
chegou a existir e saiu: só mudava a ordem das estações num caso raro, e Casa e
Trabalho já dizem a linha. A tela da estação continua mostrando tudo.

**Ordem da tela inicial** tem a prévia da tela inicial em cima, na largura toda
e sem receber toques, e embaixo cada bloco com liga/desliga à esquerda e **↑ ↓**
à direita. Setas em vez de arrastar: um toque cada, funciona com letra grande e
o TalkBack lê "Subir Trabalho e Casa". Mover mostra "agora é o 1º" com
**Desfazer**; **Voltar ao padrão** pede confirmação e não mexe em Casa, Trabalho
nem nos ajustes. As estações têm cadeado. O bloco de aviso só move e esconde o
de amanhã: o de hoje aparece sempre acima das estações. Tudo fica no
aparelho (`data/HomeLayout.kt`, preferências `metrofor_home_layout`, à parte das
Configurações). A lite só segue a ordem padrão, para continuar enxuta.

A localização usa o `LocationManager` do próprio Android, sem Play Services.
Para achar a posição, o app pede **ao mesmo tempo** ao provedor do Google
(`fused`, o mesmo do Maps, quando o aparelho tem), à rede (Wi-Fi e antenas) e
ao GPS, e fica com a primeira posição boa (até 500 m de erro), esperando até
30 s; sem nada a tempo, usa a última posição guardada de até 30 min. Pedir só
ao GPS fazia a primeira localização falhar em quem acabou de instalar o app —
GPS frio não acha satélites em segundos dentro de casa ou do trem — e só abrir o
Maps destravava. Se mesmo assim falhar, o app continua escutando enquanto a
tela está aberta, e a estação aparece sozinha quando a posição chegar.
Com a tela inicial aberta e a estação vindo do GPS, o app segue a posição
continuamente (a cada 10 s ou 30 m): ao descer em outra estação, o destaque
muda sozinho. Uma estação escolhida à mão continua tendo prioridade.

### Integração entre linhas

Nas estações de troca de linha, a tela de horários mostra um bloco **"Integração
com"** a outra linha: o nome da estação de lá, o tempo a pé e, em cada sentido, o
primeiro trem **que ainda dá para pegar** (partida depois de agora + caminhada).
Tocar no bloco abre a outra estação já no sentido mostrado. Nos terminais, o
sentido que só chega ali fica de fora. Os pontos vêm da tabela `transfer` do
banco, que o gerador e o download diário montam a partir de
[`app/src/main/assets/regras.json`](app/src/main/assets/regras.json) (seção
`integracoes`):

| Integração | Linhas | A pé |
|---|---|---|
| Parangaba ↔ Parangaba - NE | Sul ↔ Nordeste | 2 min |
| Expedicionários ↔ Expedicionários - AE | Nordeste ↔ VLT Aeroporto | 3 min |
| Chico da Silva ↔ Moura Brasil | Sul ↔ Oeste | 5 min (~200 m) |

**Passagem.** A regra fica no mesmo `regras.json`, em cada integração
(`passagem_a_para_b` / `passagem_b_para_a`: `gratis`, `paga` ou `desconhecida`),
porque não vem do GTFS, e vale **por sentido** (de → para), com um motivo
opcional:

| De → Para | Passagem |
|---|---|
| Chico da Silva → Moura Brasil (Sul → Oeste) | paga |
| Moura Brasil → Chico da Silva (Oeste → Sul) | paga |
| Parangaba → Parangaba - NE (Sul → Nordeste) | **gratuita** — a Linha Nordeste está gratuita durante a implantação |
| Parangaba - NE → Parangaba (Nordeste → Sul) | paga — entrar na estação da Linha Sul cobra |
| Expedicionários → Expedicionários - AE (Nordeste → VLT Aeroporto) | **gratuita** — o VLT Aeroporto está gratuito durante a operação assistida (notícia de 10/03/2026) |
| Expedicionários - AE → Expedicionários (VLT Aeroporto → Nordeste) | **gratuita** — a Linha Nordeste está gratuita durante a implantação (notícia de 03/02/2026) |

Sem regra (`UNKNOWN`) o app não fala de passagem, para não informar errado.
Quando a Nordeste ou o VLT Aeroporto começarem a cobrar, basta trocar as entradas que citam o motivo.

Na Parangaba, a catraca da Linha Sul depende do sentido: "Sentido Centro" e
"Sentido Maracanaú" ficam em lados diferentes. Quem entra do lado errado pode pedir
ao segurança para passar sem pagar de novo (detalhes em
[DADOS-DO-METROFOR.md](DADOS-DO-METROFOR.md#passagem-e-bilhetagem)). O app ainda
não avisa isso.

### "Para onde você vai?" (roteiro na mesma linha ou com integração)

O jeito de ir de uma estação a outra é um só, como num app de corrida: a barra
**"Para onde você vai?"**, na aba **Planeje sua viagem**, abre a tela **Sua viagem**
([`ui/JourneyScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/JourneyScreen.kt)).
A tela de cada estação tem o botão **"Ir daqui para outra estação"**, que abre a
mesma tela saindo dali.

- **De:** já vem com a estação em destaque (GPS ou fixada) ou com a estação de
  onde a pessoa veio. Tocar troca, numa lista de todas as estações com busca.
- **Para:** busca sem acento ("anto" acha Antônio Sales e Antônio Bezerra) numa
  lista por linha, com o caminho no título ("Linha Sul · mesma linha", "Linha
  Nordeste · integração em Parangaba", "VLT Aeroporto · 2 integrações") e a
  chegada de quem sai agora ("chega 13:57"). Linhas que não se alcançam da
  origem ficam de fora; linha que o Metrofor avisou que não circula aparece
  apagada ("não circula hoje").
- **Lugares**, não só estações: "rodoviaria", "hgf", "UFC" ou "castelão" acham
  o lugar e a estação mais perto dele, com a caminhada ("Fátima · Estação Borges
  de Melo · 630 m · 9 min a pé") e a chegada já contando ela. O roteiro termina
  a pé até a porta. Ver [Lugares](#lugares-busca-e-perto-desta-estação).
- **Casa e Trabalho**, como num app de corrida: dois atalhos no topo da tela
  inicial
  ([`ui/PlaceShortcuts.kt`](app/src/main/java/io/github/giova/metroceara/ui/PlaceShortcuts.kt)).
  Na primeira vez, "🏠 Definir Casa" e "💼 Definir Trabalho" abrem a escolha da
  estação ("O app guarda só a estação, não o seu endereço"). Depois, cada
  atalho mostra a estação e a chegada de quem sai agora da estação em destaque
  ("Mondubim · chega 18:12"); um toque abre o roteiro direto, pronto para o
  aviso de descer. O lugar onde a pessoa já está vira "você está aqui" e vai para
  o fim, então de manhã, em casa, o Trabalho fica na frente e, no fim do dia,
  a Casa. Tocar e segurar troca a estação (com "Nenhuma" para apagar), e
  **Sua ida e volta** também. Na lista do **Para**, os dois
  aparecem no topo, em "Seus lugares", enquanto a busca está vazia. Guardados
  só no aparelho (`data/Places.kt`, estação e linha).
- **Sua ida e volta** (no Mais; `data/Commute.kt`, `ui/CommuteScreen.kt`,
  `ui/CommuteCard.kt`; na lite, `idavolta.js` e `#/ida-volta`): Trabalho ou
  Faculdade, as duas estações, "preciso chegar até", "costumo sair de lá às" (ou
  "minha aula termina às") e os dias. Com tudo preenchido, um bloco no topo da
  tela inicial troca os atalhos e mostra o sentido de agora e qual metrô pegar:
  - **o sentido** vem da localização: perto de uma das duas estações (até o
    limite de caminhada das Configurações), vai para a outra. Sem localização, ou
    longe das duas, vem do relógio: entre a saída e a próxima chegada, a primeira
    metade ainda é a volta e a segunda já é a ida, o que serve também para
    faculdade à noite e para quem trabalha de madrugada. Longe das duas, sai da
    estação mais perto, a não ser que ela seja o próprio destino (mesmo ponto
    ou integração a pé): aí sai da outra guardada. Com uma estação guardada
    fora da grade do dia, voltam os atalhos. O **⇄** inverte até o app mudar de sentido sozinho;
  - **o metrô em destaque**: na ida, o último que chega até a hora marcada, com
    "atrasa" no seguinte; na volta, o primeiro depois da hora de sair. Invertido
    ou fora dos dias marcados, o próximo. Se o dia acaba antes da hora de sair
    (operação especial), **Volte mais cedo hoje**, com o último;
  - nas últimas partidas do dia, **Último metrô para Casa: 23:25**; no domingo
    sem operação, nenhum horário, só quando o metrô volta. As contas usam a grade
    do aparelho, então funciona sem sinal e no subterrâneo. Só as estações e os
    horários ficam guardados, neste celular.
- **A última viagem na estação aberta** (1.93 a 1.123; **saiu da tela inicial na
  1.124**, 03/12/2026: as viagens recentes ficam em Planeje sua viagem; o código
  continua, sem uso na tela inicial: `StationTrips`, `suggestionsFrom`; na lite,
  `faixaViagem`, `viagensSugeridas`). Como era: quem não guardou Casa nem Trabalho via, dentro
  do cartão da estação aberta e numa faixa de outra cor, o metrô a pegar e a chegada
  ("Pegue o das 08:11", "chega ~ 08:19"). A regra só compara a estação do cartão com
  as duas da viagem: na origem, mostra o destino; no destino, a volta; em outra
  estação, as duas, o destino primeiro. A estação e a do outro lado da integração
  contam como a mesma (`isSameStation`), e com destino em estação de duas linhas vale
  o lado da linha de quem sai. Sem localização, aparecem a viagem e a volta como foram
  feitas ("Benfica → Parangaba"). Tocar abre Planeje sua viagem já preenchida, e
  **Outro destino** abre com o "De" preenchido e o "Para" vazio. Sem metrô agora,
  mostra só o destino, sem inventar a chegada.
- **Como os horários aparecem** (no Mais, em Conte sobre você → Mudar, e na última pergunta; `HomeStyle`, `HomeStyleScreen`,
  `ui/HomeStationStyles.kt`; na lite, `#/personalizar`, `corpoEstilo`): cinco jeitos de
  mostrar os horários da estação aberta, com um exemplo em cima, porque cada pessoa
  entende melhor um. **Trilho** (padrão: a linha na cor dela e os dois sentidos),
  **Dois lados**, **Para onde vou**, **Frases** e **Clássico**. O exemplo não tem
  viagem, como a tela inicial desde a 1.124. **Minha viagem primeiro** saiu na 1.125
  disso (03/12/2026): sem a última viagem, virou a lista dos sentidos, quase o
  Clássico; quem tinha esse jeito volta ao Trilho (`HomeStyle.of`, `estiloInicio`). Fora o Clássico, os tempos aparecem como "sai em 5 min".
  A viagem que não usa um sentido da estação, ou sem metrô agora, fica na faixa de
  sempre, para nenhum jeito inventar horário. O trilho só diz "Você está aqui" a até
  1 km (`tripMaxMeters`); mais longe, mostra o nome da estação. Com integração, o
  ponto no trilho é a estação da troca ("Integração em Parangaba, para Papicu"), que é
  onde aquele metrô para; com mais de uma, só a primeira, e o roteiro completo abre no
  toque. Se o primeiro metrô é de outra linha, a viagem fica na faixa, com "Integração
  aqui em Parangaba".
- **"via"** (`viaStation`; na lite, `escolherVia`): a primeira estação com integração no
  caminho daquele sentido (Maracanaú → "sentido Chico da Silva, via Parangaba"); sem
  integração à frente, ou só no terminal, a próxima estação. Sem "via" se a próxima já
  for o terminal. Nunca aparece no sentido da viagem da pessoa: ali é "Para X" ou
  "Desça em X".
- **Resultado**, numa folha que sobe por baixo:
  - **Hoje** ou **Amanhã, ter 10/11** (`data/TomorrowPlan.kt`). Tocar em Amanhã abre
    o relógio (começa às 07:00); os horários vêm da grade prevista, com o aviso
    "Previsão: horários de um dia comum", e no lugar do aviso de descer fica **Avisar a
    hora de sair**. Com operação especial anunciada, domingo sem operação ou sem
    grade para prever, nenhum horário: só o aviso. No domingo, Amanhã já mostra a
    segunda. Só um dia à frente: quanto mais longe, maior a chance de a previsão errar;
  - **Sair agora** ou **Escolher horário** (relógio de 24 h; "Sair às 17:30");
  - **cada horário um cartão**, como nos apps de ônibus
    ([`ui/JourneyOptions.kt`](app/src/main/java/io/github/giova/metroceara/ui/JourneyOptions.kt)):
    número, duração ("11 min", "1h06"), saída → chegada, integrações ("Direto",
    "1 em Parangaba · passagem grátis") e as linhas na cor de cada uma, com os
    selos **Próximo** (o primeiro, saindo agora) e **espera N min** (troca de
    linha de 10 min ou mais). Sem filtros nem km: nos trilhos quase sempre há
    um caminho só e as opções diferem no horário;
  - o cartão tocado abre com o **roteiro**: cada trecho na cor da linha ("13:02
    Carlito Benevides · Metrô da Linha Sul, sentido Chico da Silva. Desça em
    Parangaba às 13:26."), a integração com o tempo de troca da pessoa, a
    passagem e um selo (**Dá tempo** ou **Integração justa**, com o próximo
    caso perca), a chegada, a dica "o metrô das 07:32 chega no mesmo horário,
    mas espera mais na integração", a caminhada até a estação e os avisos de
    bike;
  - **⇅** ao lado do título inverte ida e volta (não aparece quando o destino
    é um lugar);
- **Recentes:** em "Planeje sua viagem", debaixo de Casa e Trabalho, as 3
  últimas viagens vistas ("São Benedito → Papicu", com as linhas na cor de
  cada uma; lugar com "a pé no fim") e, à direita, a saída e a chegada de quem
  sai agora (sem horário no domingo sem operação). Os destinos delas também
  ficam na lista do **Para**, debaixo de "Seus lugares", enquanto a busca está
  vazia. Entra quando o resultado aparece, o mesmo
  trajeto sobe em vez de repetir, e Casa ou Trabalho saindo da estação de
  agora não aparecem (já têm atalho). Um toque abre o resultado; tocar e
  segurar remove; **Configurações → Seus dados → Viagens recentes → Limpar** apaga todas.
  Só no aparelho (`data/RecentTrips.kt`, preferências `metrofor_recent_trips`;
  na lite, `localStorage` "recentes", com ✕ para remover).
  - saindo agora: **Me avise a hora de descer** (perto da estação, até o limite das
    Configurações). O app acompanha o metrô da opção escolhida, não o próximo.
    Num trecho só, a viagem começa como sempre (com a oferta de ir sentado pelo
    terminal); com integração, o roteiro inteiro.
  - no horário escolhido: **Avisar a hora de sair** (o aviso do app), para a
    partida do roteiro.
  - em qualquer opção aberta: **Avisar alguém** (ver abaixo).
- **Avisar alguém** (1.109, ideia tirada do "compartilhar status da viagem" dos
  apps de corrida): abre o compartilhar do Android com a viagem pronta para
  mandar pelo WhatsApp ou outro app. Sem servidor, sem conta e sem
  localização: só sai do celular o texto que a pessoa escolhe enviar. Desde a
  1.113, a mensagem traz as estações com o horário do lado:
  ```
  🚇 Vou pegar o metrô das 07:00 na estação Carlito Benevides (Linha Sul, sentido Chico da Silva).

  07:00 · Carlito Benevides
  07:08 · Raquel de Queiroz
  07:18 · Mondubim
  07:24 · Parangaba
  🔄 Integração para o VLT da Linha Nordeste, sentido Iate
  07:30 · Parangaba
  07:36 · Expedicionarios
  07:54 · Pontes Vieira
  08:00 · Papicu, onde desço

  Previsão pela tabela de horários.

  Metrô Ceará, horários do metrô e do VLT:
  Android: https://play.google.com/store/apps/details?id=io.github.giova.metroceara
  iPhone: https://metrocearahorarios.com.br/horarios/
  Site: https://metrocearahorarios.com.br/
  ```
  **Quais estações entram** (`ShareArrival.pick()`, por trecho): com 4 ou
  menos, todas; senão a primeira, depois uma a cada 4, e a de descida sempre.
  Toda estação de **integração** do caminho (as do `regras.json`, mesmo sem
  troca nela, como Parangaba numa viagem só na Linha Sul) entra e recomeça a
  contagem; a da contagem que cairia colada numa delas, ou na última, fica de
  fora. Com integração, cada trecho conta separado, com a linha "🔄 Integração
  para…" entre eles; com um lugar buscado, "🚶 De lá, a pé até Y (uns N min)."
  no fim; na aba Amanhã, "Amanhã vou pegar…". Emoji só onde ajuda a ler (🚇 🔄
  ⏱️ 🚶). O fim leva um link só, a página `/play/`, porque quem manda não sabe o
  celular de quem recebe: ela abre a Play Store no Android e a lite no iPhone. O texto sai de
  `data/ShareArrival.kt` (testes em `ShareArrivalTest`); a lite tem o mesmo em
  `textoAvisar()` e `estacoesDoAviso()` — mudar os dois juntos. As estações de
  cada opção vêm da viagem escolhida (`LegView.stations`; na aba Amanhã, da
  grade de amanhã, `tripTimes(…, tomorrow = true)`). O botão também fica no
  trajeto da viagem (embaixo de "chega ~"): dentro do metrô vira "Estou no metrô da
  Linha Sul, sentido…", com a lista a partir da **próxima estação** e o
  **atraso percebido já somado** aos horários do trecho atual ("⏱️ O metrô
  está uns 3 min atrasado; os horários já contam isso."); os trechos seguintes
  vão pela tabela; sentado pelo terminal, o terminal entra na lista. Na
  estação de partida antes da hora, continua "Vou pegar…". Na simulação, não
  aparece. Na **tela inicial**, debaixo do link da estação — "Outro
  destino ›" para quem guardou Casa ou Trabalho (os atalhos já estão no topo),
  "Para onde você vai? ›" para quem não guardou —, **"Avisar alguém sobre essa
  viagem ›"** (com o símbolo de compartilhar) fica logo abaixo e tem a **mesma
  ação** (abre a busca; desde a 1.127 também sem Casa nem Trabalho, porque
  tinha sumido junto com a última viagem na 1.124): ele só deixa a função à vista na tela inicial
  (escolha de 21/11/2026; compartilhar direto dali foi descartado).
- **Acompanhe a viagem** (1.111 e 1.112, **retirado na 1.113**): o Avisar
  alguém levava um link para uma página da lite (`#/acompanhar/…`) em que quem
  recebia via o metrô andando pela tabela de horários. Saiu porque a página
  não tinha como saber de atraso (sem servidor e sem tempo real do Metrofor)
  e o texto com as estações já basta para quem recebe; no lugar, o texto
  ganhou os horários com o atraso percebido. Um link antigo abre a tela inicial
  da lite. Ideia de Pedro Alisson; prévias em `prints/avisar-ao-vivo/` e
  `prints/avisar-texto/` (fora do git). Os códigos `routeId`/`fromStop`/
  `toStop` do `JourneyLeg` (JSON `rid`/`fid`/`tid`) ficaram, sem uso por ora.
- **Domingo sem operação anunciada:** nenhum roteiro nem aviso de descer. O
  resultado mostra só o aviso "Hoje é domingo: metrô e VLT não circulam.
  Voltam segunda, a partir das 05:30." (o primeiro horário de segunda na
  estação de partida). Se o Metrofor avisou que a linha não circula na segunda,
  ou se a segunda tem operação especial, o aviso diz isso no lugar do horário.

**Como o roteiro é calculado** ([`data/Router.kt`](app/src/main/java/io/github/giova/metroceara/data/Router.kt),
Kotlin puro, com testes em `app/src/test`). A rede é pequena, com até três
integrações (Caucaia → Aeroporto passa por Chico da Silva, Parangaba e
Expedicionários). O app testa cada trem do primeiro trecho e, em cada
integração, o primeiro trem que ainda dá para pegar. Entre os que chegam no
mesmo horário, sugere **o último que sai**, desde que a integração não fique
justa: saindo do Benfica, o metrô das 07:53 pega o mesmo VLT das 08:10 que o
das 07:40, com 9 min de espera em vez de 22. Saindo agora, conta a caminhada
da pessoa até a estação de partida (até 3 min, ela já está lá). Também
conta como integração a estação que serve duas linhas (Campo dos Velhos, em
Sobral), com 1 min. Uma linha que o Metrofor avisou que não circula hoje fica
de fora. Sem roteiro possível: "Sem metrô ou VLT para Papicu hoje depois das
22:19".

**Tempo de troca de linha**
([`data/TransferTime.kt`](app/src/main/java/io/github/giova/metroceara/data/TransferTime.kt)).
É o tempo a pé da estação (`caminhada_min`) vezes o jeito de se deslocar da
pessoa (arredondado para cima), mais o pico e o ajuste fino. O que é escolha da
pessoa fica nas **Configurações → Como você se desloca**: o jeito de se deslocar e
"Minutos a mais em toda integração". O que é medida do sistema fica no
`regras.json`, para corrigir sem versão nova:

| Como você se desloca | Tempo base × | `regras.json` |
|---|---|---|
| Andando (padrão) | 1 | `deslocamento.andando` |
| Sem pressa, com criança ou idoso | 1,5 | `deslocamento.sem_pressa` |
| Com bicicleta (o roteiro confere a regra de bike de cada trecho) | 1,5 | `deslocamento.bicicleta` |
| Cadeira de rodas ou mobilidade reduzida (o roteiro avisa onde não tem elevador) | 2 | `deslocamento.cadeira_de_rodas` |

| Horário | A mais | `regras.json` |
|---|---|---|
| Pico (6h–8h e 16h–19h) | +1 min | `pico.integracao_min` |
| Pico máximo (17h–18h, Relatório de Demanda) | +2 min | `pico.maximo`, `pico.integracao_maximo_min` |

**Na viagem (do começo ao fim, sozinha).** "Me avise a hora de descer" acompanha o
roteiro inteiro, trecho por trecho, sem a pessoa tocar em nada
([`data/Journey.kt`](app/src/main/java/io/github/giova/metroceara/data/Journey.kt)
e `TripService`):

- **No trecho:** a notificação fixa mostra "Benfica → Papicu · chegada 08:40 ·
  Agora: Linha Sul, em Couto Fernandes · Integração em Parangaba às 08:01 ·
  Linha Nordeste às 08:10", com uma barra de progresso da viagem inteira. O
  **trilho** no app mostra as estações de todos os trechos, cada um na cor da
  sua linha, com a caminhada da integração no meio.
- **Antes da integração:** "Prepare-se: integração em Parangaba · Faltam 2
  estações para Parangaba. Depois, Linha Nordeste às 08:10."
- **Na integração:** "Desça em Parangaba e vá para a Linha Nordeste, 2 min a pé.
  VLT às 08:10, sentido Iate. Passagem grátis." O serviço calcula o próximo
  trecho na hora, com o mesmo `Router`, e passa a acompanhá-lo: "Indo para a
  Linha Nordeste · VLT às 08:10, sentido Iate · em 8 min".
- **Perdeu o VLT:** se, depois de uma integração, o GPS ainda vê a pessoa na
  plataforma **3 min depois da partida**, sem tê-la visto na estação seguinte,
  vem "Você perdeu o VLT das 08:10 · Próximo às 08:50, sentido Iate. Chegada
  em Papicu às 09:20.", com vibração e voz. O roteiro é refeito com o trem
  seguinte, e a chegada se atualiza (`TripEstimator.missedDeparture`, com
  testes).
- **No destino final:** o aviso de descida de sempre e "Você chegou".
- Duas ou três integrações (São Benedito → Aeroporto) seguem igual. A
  **simulação** também passa pelos trechos sozinha.

Os textos usam o artigo certo da linha ("vá para a Linha Nordeste", "o VLT
Aeroporto") e o singular ("Falta 1 estação").

**Versão lite.** A mesma barra **"Para onde você vai?"** (aba Planeje sua viagem, `#/rotas`) e o
botão **"Ir daqui para outra estação"** na estação abrem a tela **Sua viagem**
(`#/viagem`): "De" (a estação mais perto, com localização, ou a última usada),
"Para" com a busca sem acento e a lista por linha, e o mesmo resultado (Sair
agora / Escolher horário, um cartão por horário, ⇅ Inverter ida e volta), calculado por
[`docs/horarios/roteiro.js`](docs/horarios/roteiro.js) com a mesma regra. "Como você se
desloca" fica nessa tela e o navegador lembra. Na lite não há aviso de descer: no
lugar do botão, o **lembrete na agenda** e o convite para o app completo. O
**Hoje / Amanhã** segue a mesma regra do app; em Amanhã, já aparece "Sair às 07:00",
que a pessoa muda ali mesmo.
**Casa e Trabalho** também estão na lite, guardados no navegador
(`localStorage` "lugares"): os atalhos no topo da tela inicial levam ao roteiro
(`#/ir/casa`), a escolha da estação é uma tela própria (`#/lugar/casa`, com
"Nenhuma") e o link **Trocar** faz o papel de tocar e segurar. Sem a
localização, a tela inicial não sabe de onde a pessoa sai e os atalhos mostram
só a estação; com ela, a chegada ou "você está aqui". Na lista do **Para**,
"Seus lugares" no topo, como no app. Os **lugares** (busca e "Perto desta
estação") também, pelo mesmo `regras.json`
([`docs/horarios/lugares.js`](docs/horarios/lugares.js)).

### Widget na tela inicial

Dois widgets, escolhidos na lista de widgets do celular (segurar num espaço
vazio da tela inicial → Widgets → Metrô Ceará):

- **Estação: próximos horários** (4×2): a estação, a linha e os **dois
  próximos** horários de cada sentido ("18:16  18:34"), mais o aviso do dia.
- **Estação: próximo horário** (2×2): o próximo de cada sentido, em número
  grande.

A estação é a **escolhida à mão** (na lista ou pela estrela); sem ela, **a última aberta** no app;
sem nenhuma, **a mais perto de você** na última vez que o app achou a
localização (a do topo da tela inicial). Sem nenhuma das três, o widget pede
para abrir o app com a localização ligada ou fixar a estação. Os horários saem
da grade já baixada e o aviso, do `regras.json`, sem internet.

O **↻** no canto (sempre visível) procura a **estação mais perto pelo GPS**: o
widget mostra "Procurando a estação mais perto…" e, em poucos segundos, troca de
estação. Ela passa na frente da fixada e da última aberta até a pessoa fixar
uma estação com a estrela. O GPS só é ligado quando a pessoa toca no ↻: um
serviço em primeiro plano de poucos segundos
([`widget/WidgetLocateService.kt`](app/src/main/java/io/github/giova/metroceara/widget/WidgetLocateService.kt),
com notificação enquanto procura), que o Android permite porque o toque foi da
pessoa, sem a permissão de localização "o tempo todo". A posição é sempre nova
(sem aproveitar posição guardada: no trem, a de 1 min atrás já está quase 1 km
para trás). Antes do GPS, o ↻ olha o **Wi-Fi da estação** (05/12/2026): se a
última busca de redes do Android viu a rede de uma estação, é ela, sem ligar o
GPS (com o celular parado na tela inicial do Android essa busca pode ser antiga,
e aí vale o GPS). Sem localização, fica a estação de antes ("Não achei sua
localização agora."); sem permissão, o ↻ abre o app, que pede.
Depois do último horário do dia, mostra o primeiro de amanhã ("05:47
amanhã") ou de segunda. O aviso do dia é a notícia da operação especial, "O
Metrofor avisou que esta linha não circula hoje." ou, num domingo sem
operação, "Domingo: metrô e VLT não circulam. Voltam segunda às 05:30." (ou
que a linha não circula segunda, ou "Segunda: horário especial"), sem
as linhas de horário. Tocar abre a tela
da estação no app. Segue o tema do celular, claro ou escuro.

O widget ([`widget/StationWidget.kt`](app/src/main/java/io/github/giova/metroceara/widget/StationWidget.kt),
com `RemoteViews`, sem biblioteca nova) se redesenha **um minuto depois de cada
partida mostrada**, com um alarme sem hora exata, que quase não gasta bateria e
não exige permissão. Também se redesenha quando o app baixa a grade ou as
regras, quando a estrela muda e quando outra estação é aberta, e de 30 em 30
minutos, que é o mínimo do Android. A versão lite não tem widget, porque os
navegadores não permitem.

### Aviso de descer e trajeto (modo único, 30/12/2026)

**Em teste** (o topo do trajeto diz isso). Até a 1.168 havia dois modos: o **modo viagem**, de
acessibilidade, com o trilho na tela, e o **modo alarme**, do dia a dia, que só avisava a hora de
descer. Agora é uma coisa só, por decisão de quem faz o app: em "Sua viagem", saindo agora, o botão
**Me avise a hora de descer**. Nas telas do passageiro não existe mais a palavra "modo"; no código e
neste arquivo, "modo viagem" é a viagem com o trajeto aberto.

- **Começa recolhido.** O app segue a viagem em silêncio e fica livre: no Início, o cartão "Aviso
  ligado: X · Chega ~HH:MM" (`TripCard`), com **Ver o trajeto** e **Encerrar**; nas outras telas, a
  faixa no topo (`TripBanner`). A notificação não faz som: "X · chega ~HH:MM / O metrô está 4 min
  atrasado. Eu aviso antes de você descer."
- **Ver o trajeto** abre o trilho da mesma viagem, sem reiniciar nada, e **Recolher** fecha. O voltar do
  celular só tira o app da frente: se recolhesse, mudaria sem querer a escolha que fica lembrada.
- **A voz é um toque à parte**, no topo do trajeto ("Voz desligada" / "Voz ligada"): fala cada estação.
- **O app lembra as duas escolhas** para a próxima viagem (`TripTracker.isExpanded`, `isVoiceEnabled`).
  Quem já usava a voz começa com o trajeto aberto; quem tinha desligado o som do aviso passa para "Só
  vibrar" (`TripTracker.migrate`).
- **Um motor só:** o [`TripService`](app/src/main/java/io/github/giova/metroceara/trip/TripService.kt)
  sobre o `TripEstimator`. O `ArrivalAlarmService`, o detector de partida pelo acelerômetro e a
  conferência antes do aviso saíram.

**O aviso de descer** ([`data/TripAlert.kt`](app/src/main/java/io/github/giova/metroceara/data/TripAlert.kt),
testes em `TripAlertTest`):

- **Quando:** 2 estações antes **ou** 4 min antes da de descer, o que vier primeiro (Ajustes finos → Aviso
  de descer). Em minutos porque no túnel as estações são coladas. Descendo já na próxima, avisa na
  metade do trecho. Com o metrô atrasado ou adiantado, a hora vai junto.
- **É o único som da viagem** com a voz desligada, e um em cada descida: numa integração, o texto é
  "Desça às ~07:24. Depois, metrô às 07:30, sentido Iate. Eu continuo com você até Papicu.", e o app segue sozinho
  no trecho seguinte. A volta no terminal e o metrô perdido saem sem som.
- **Ok** tira o aviso da tela; **Ainda não cheguei** toca de novo em 2 min (Configurações → Avisos) ou assim que
  o metrô for visto na estação de descer.
- **O som** (Configurações → Avisos → "Som do aviso de descer"): **Discreto** (padrão: som curto e
  vibração leve), **Só vibrar** ou **Alarme** (o toque de alarme, que soa mesmo no vibrar, para quem
  cochila). O Android não deixa trocar o som de um canal depois de criado, então são três canais
  (`arrival_alarm_soft`, `arrival_alarm_vibrate`, `arrival_alarm`).
- **Se o Android fechar o app no caminho:** a viagem fica guardada ([`data/TripBackup.kt`](app/src/main/java/io/github/giova/metroceara/data/TripBackup.kt),
  fora do backup) e o relógio do sistema, marcado para 30 s depois da hora prevista, dá o aviso
  ([`trip/TripAlarmReceiver.kt`](app/src/main/java/io/github/giova/metroceara/trip/TripAlarmReceiver.kt)).
  Reabrir o app volta a acompanhar. Para tocar no minuto certo o Android pede "Alarmes e lembretes".
- **O fim:** 1 min depois de o GPS ou o Wi-Fi ver o metrô na estação de descer, sem som nem tela de
  resumo. Se ninguém o vir lá, desiste 15 min depois da chegada prevista. Com a voz ligada, vale a
  chegada falada e com resumo, como antes.
- Nas quatro viagens gravadas, o aviso saiu de 0,3 a 0,5 min antes da parada na estação do aviso, inclusive com o app
  fechado e reaberto no caminho. **Falta testar no metrô, e medir a bateria**, que agora trabalha a viagem toda.
- **O metrô escolhido é conferido na hora do toque** (`ScheduleRepository.current`): o número da viagem só
  vale na grade de onde veio, e a do dia pode baixar durante a escolha.
- **A partida é a estação do roteiro**, e não a da busca (30/12/2026): Parangaba é uma estação em cada linha, e com o
  GPS na da Nordeste o botão respondia "Não há mais viagens hoje neste sentido" para quem ia pela Sul.
- **A pergunta da segunda olhada:** quem abre o app de novo na mesma estação de 1 a 20 min
  depois está esperando. O Início pergunta "Quer que eu avise a hora de descer?" e a folha "Onde você
  vai descer?" traz Trabalho, Casa e as viagens recentes dali (`SecondLook`, `AlarmPrompt.kt`), em viagens
  de 10 min ou mais. "Agora
  não" vale pelo resto do dia. "Na estação" = Wi-Fi dela ou GPS a até 150 m, visto há até 30 s. O app
  guarda só a última estação e a hora, por 2 h (`metrofor_visits`, fora do backup).
- No registro de testes: `trip_start`, `trip_option` (trajeto, voz), `trip_alert` (`by`: station, snooze,
  arrived ou clock_only), `trip_snooze`, `trip_ack`, `trip_clock`, `trip_resume`, `trip_end`.

O pedido sai do resultado da busca **"Para onde você vai?"**
([acima](#para-onde-você-vai-roteiro-na-mesma-linha-ou-com-integração)). Quem está na estação
de partida (até ~3 min a pé) vê também o metrô que **pode estar atrasado**: o
que devia ter saído há mais que "Contar o trem que saiu há até" (2 min) e até
"Mostrar o metrô ou VLT atrasado de até" (10 min), com a marca **"Pode estar
atrasado"** e a explicação ao abrir; o "Próximo" continua aberto por padrão.
Iniciado nele, o app segue esse metrô (sem oferecer ir sentado pelo
terminal) e o atraso medido pelo GPS entra nos horários.
A tela inicial e a lite não mudam. O serviço em
primeiro plano, com notificação fixa, segue a viagem com a tela desligada (o
ícone pequeno das notificações é a silhueta do trem, `drawable/ic_notification.xml`:
o Android só usa a forma, e o ícone do app, de fundo cheio, virava um quadrado).

**O trilho** ([`ui/TripRailScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/TripRailScreen.kt),
montado por [`data/TripRail.kt`](app/src/main/java/io/github/giova/metroceara/data/TripRail.kt)):
o destino fica em cima, as estações que já passaram embaixo, apagadas, e quem
viaja fica sempre na mesma altura, em letra grande. A cada estação confirmada o
trilho desliza (0,7 s), e só aí: uma bolinha andando pelo relógio mentiria no
túnel. Correção do GPS para trás não dá ré na frente da pessoa, troca direto.
Com as animações do Android desligadas, a troca também é direta; para o TalkBack,
o trilho inteiro é uma frase só, a mesma "Em X · próxima: Y · destino em N
estações · chegada ~H".

- Cada estação à frente traz o horário previsto; o **sino** marca onde sai o
  aviso de descida; "mais N estações até X" aparece no topo quando o trajeto
  não cabe.
- **Sem posição confirmada**, a linha à frente e o trem ficam tracejados.
- **Antes de embarcar**, ou andando na integração, o trilho fica parado e um
  quadro diz "Metrô às 13:40, em 6 min · sentido X". O quadro fica até o metrô
  sair (horário + atraso + 30 s), mesmo com o GPS já pondo a pessoa na plataforma
  (`TripProgress.waiting`): em 02/12/2026, na integração em Parangaba, ele sumia
  6 min antes do metrô das 19:04.
- **Lugar buscado:** se o destino veio de "Buscar lugares", a estação final diz
  "desce aqui · para Mercado Central". Lugares nas outras estações não: a tela
  serve para bater o olho, e entre duas estações o app não sabe onde o metrô está.
- **Na tela só fica o essencial:** a voz, "Avisar alguém", a Nina (rostinho e nome, só onde ela
  atende; o toque não é registrado), "Recolher" e "Encerrar", com confirmação.
- **Ao chegar**, com a voz ligada, uma tela curta com o horário, o tempo de viagem e as estações
  (`TripArrival`). A saída é a do metrô que a pessoa pegou de fato (o horário
  da grade corrigido pelo atraso medido na primeira estação depois da origem),
  não a do planejado: em 10/11 ela pegou o metrô anterior ao escolhido e o
  resumo dizia "14 min" numa viagem de 36. Quem encerra antes vai direto ao Início, e quem abre o app
  mais de 30 min depois de chegar não vê o resumo.

Por trás da tela, o serviço segue a viagem assim:

- **Onde o trem está.** Pelo GPS, quando a posição é precisa (≤150 m) e está a
  até 300 m de uma estação do caminho. Cada estação confirmada mede o atraso
  em relação à grade. Quando o sinal some (dentro do trem, no trecho
  subterrâneo), a posição passa a sair **da tabela de horários**, corrigida
  por esse atraso. Há uma terceira fonte, **o Wi-Fi da estação** (abaixo, em "Wi-Fi,
  aviso de descer e o que foi testado em campo"). A tela e a notificação só avisam
  quando a posição **não** foi confirmada ("posição estimada", "presumida pela
  tabela de horários"): desde a 1.164 (26/12/2026) não dizem mais "pelo GPS" nem
  "pelo Wi-Fi da estação", porque quem viaja quer saber se a estação está certa, não
  como o app descobriu. A fonte continua no registro de testes e, para testar em
  campo, volta às telas com a chave **Mostrar de onde vem a posição** (área dos 7
  toques, `DevLog.showSource`, desligada de fábrica; evento `show_source_option`).
  Posições da **rede de celular/Wi-Fi** só contam quando não há posição de
  satélite nos últimos 15 s: elas erram até ~150 m e chegaram a pôr a pessoa
  na estação errada. **No começo da viagem**, até o GPS achar a pessoa numa
  estação, a tabela não passa da estação de partida — o trem pode estar
  atrasado, e a tabela não sabe disso; se o GPS não aparecer no tempo de "GPS
  perdido" (quem começa já no túnel), a tabela volta a andar. Os dois ajustes
  vieram do registro de testes de campo.
  **Depois de embarcar, com o satélite respondendo, só o GPS faz a viagem
  andar**: cada estação passa pelo raio dele. Enquanto o metrô não chega à
  próxima, o atraso sobe (é no mínimo o que já passou do horário dela). Em
  04/11 o metrô passou de Jereissati, ficou 6 min parado em Carlito Benevides
  (fora da viagem) e a tabela já o punha em Maracanaú e Virgílio Távora.
  O atraso vale pela **chegada** à estação: o tempo parado na plataforma não
  conta (na origem, sim: continuar lá depois do horário é atraso da partida).
  **No túnel** (sem satélite, depois de o GPS ter visto o metrô fora da origem),
  a chegada às estações **subterrâneas** (`"subterranea": true` no
  `regras.json`) é estimada **1,5 min antes**: o metrô recupera tempo entre
  Padre Cícero e Chico da Silva, e sem isso a estimativa ficou duas estações
  atrás e o aviso "2 estações antes" saiu a 1 min de Chico. O **destino** não
  adianta (só se o aviso de descida for nele mesmo): em 10/11 o metrô não
  recuperou tempo e "Você chegou a José de Alencar" saiu 1,5 min antes de ela
  chegar. Assim o aviso de descida continua cedo e a chegada vem na hora, ou
  antes, se a rede pegar a estação. Ali também vale a
  rede de celular com até 300 m de erro, só para andar para a frente. Uma
  posição de satélite solta depois de um tempo sem sinal (pode ser velha: veio
  uma de Padre Cícero com o metrô já perto de Chico) só conta a partir da
  segunda seguida, e posições com mais de 30 s são ignoradas. As viagens de
  04/11 e 10/11 estão em `app/src/test/resources/campo/` e o
  `TripFieldReplayTest` as repassa ao estimador.
- **Tempos medidos na Linha Sul** (1.168, 29/12/2026). A grade é em minutos inteiros e erra
  sempre nos mesmos trechos: de Alto Alegre a Raquel de Queiroz ela dá 4 min e o metrô
  leva 1,9. Por isso, de Carlito Benevides a Padre Cícero, a chegada prevista na
  viagem usa o tempo real entre as estações ([`MeasuredTimes`](app/src/main/java/io/github/giova/metroceara/data/MeasuredTimes.kt)):
  a mediana de 9 a 12 corridas por trecho, gravadas de 14/10 a 23/12/2026 pelo app de
  coleta do desenvolvedor, um celular só. O túnel (poucas viagens) e o VLT (nenhuma)
  seguem pela grade, e os **horários das estações e o planejamento da viagem não
  mudam**. Como a grade tem folga, a chegada durante a viagem pode sair até
  uns 2 min antes da mostrada ao planejar.
  - **O atraso vale pela parada.** O GPS vê o metrô a até 300 m da estação, uns 30 s
    antes de parar, e a rede da estação aparece uns 8 s antes (em Vila Pery, vindo de
    Parangaba, 35 s depois). Só vale nas estações com tempo medido; a troca de estação
    na tela e os avisos continuam na mesma hora.
  - **Onde fica:** bloco `tempos_medidos` do `regras.json`, em minutos por trecho e
    sentido. Dá para corrigir sem versão nova, e tirar o bloco volta tudo à grade. Valor
    absurdo (trecho fora de 0,5 a 10 min) descarta a linha. **O app usa a cópia do
    espelho**, então a tabela só vale depois de publicada.
  - **Resultado** no `MeasuredTimesTest`, que repassa quatro viagens gravadas ao
    estimador (simulação: falta ver no metrô). Erro médio a 5 ou mais estações: de 1,2
    para 0,5 min, de 1,1 para 0,4 e de 1,4 para 1,0. Na quarta, com pane, ficou igual
    (0,7). De 1 a 4 estações, melhorou nas quatro. Pane não dá para prever. As viagens
    ajudaram a montar a tabela; com uma tabela feita só das corridas anteriores, o ganho
    nas três primeiras foi quase o mesmo (0,5, 0,4 e 0,9).
  - **Conferir em campo:** o evento `trip_start` do registro de testes traz `expected`,
    a hora esperada em cada estação.
- **Quando o GPS é dado como perdido.** Depois de **1 minuto** sem nenhuma
  posição boa (12 tentativas, uma a cada 5 s) — menos que os ~2 min entre duas
  estações. Indo para uma estação **subterrânea**, bastam **30 s**: o sinal
  some de vez ao entrar no túnel, e em 10/11 a tela ficou mais de 1 min com
  "pelo GPS" em Padre Cícero com a pessoa já em Benfica. A partir daí a tela mostra um quadro em destaque, de fundo neutro
  e letra legível (ícone vermelho só para chamar atenção): "**Sem GPS há N
  min** — Posição estimada pela tabela de horários. Confira o nome das
  estações pela janela." A notificação fixa ganha
  "sem GPS há N min", e todo aviso baseado na tabela diz isso: a estação vira
  "Provavelmente Parangaba" e o aviso de descida termina com "(pela tabela de
  horários)"; sem GPS, a chegada diz "presumida", mesmo que a última estação
  tenha vindo dele. A tabela é a "média" da viagem: os horários programados do
  Metrofor, deslocados pelo atraso que o GPS mediu na última estação vista.
- **Localização desligada** (desde a 1.145, 10/12/2026). Sem a localização do
  celular ligada, o Android não dá o GPS **nem mostra o Wi-Fi** ao app, e a
  viagem segue só pela tabela. Numa viagem real de 10/12 isso deu erros e
  atrasos sem nenhum aviso. Agora o `TripService` percebe na hora quando a
  localização é desligada ou religada (aviso do sistema e a cada atualização),
  e o trilho troca o quadro "Sem GPS" por "**Localização desligada** — Sem ela
  o celular não mostra o GPS nem o Wi-Fi ao app, e a viagem segue só pela
  tabela de horários.", com o botão **Ligar**, que abre o ajuste de
  localização do celular (`ActiveTrip.locationOff`). O registro ganha
  `trip_location` (`on`).
- **Voz em cada estação**, opcional e desligada por padrão: a cada
  estação alcançada, uma notificação curta e a voz do sistema (o "Conversão de
  texto em voz" do Android, em pt-BR) dizem o nome da estação ("Padre
  Cícero."). Quantas faltam só entra quando faltam 3 ("Porangabussu. Faltam 3
  estações para Parangaba."): em toda estação ficava repetitivo, e com 2 já vem
  o aviso de descida, que também é falado. A voz sai pelo canal de navegação: toca no fone e abaixa a
  música. Sem voz pt-BR instalada no aparelho, fica só a notificação.
- **Notificações para ler no relógio.** Os relógios que espelham as
  notificações do celular (Coros, Xiaomi, Amazfit, Galaxy Watch…) mostram só o
  começo do texto, então o essencial vem primeiro: a estação no título do aviso
  ("Benfica: prepare-se para descer", "Parangaba: prepare-se para a
  integração"); na notificação fixa, no trem, a estação atual no título ("Em
  Benfica") e, no texto, a próxima parada e o destino ("Próxima: Couto
  Fernandes · Até Parangaba em 5 estações · chegada ~07:43"); antes de embarcar, o destino e a chegada no título ("Até
  Parangaba · chegada ~08:01"); e "(simulação)" e "(pela tabela de horários)"
  no fim. A voz continua com a frase completa.
- **Próxima parada.** Desde a 1.79 (pedido de uma anotação de campo), o cartão
  diz onde o metrô está e qual é a próxima: "Em Padre Cícero · próxima: Benfica
  · destino em 4 estações · chegada ~15:58". Quando a próxima já é o destino,
  ela não se repete ("destino em 1 estação" diz isso). Sem GPS, vale o mesmo
  "presumida" da estação atual.
- **Distância até a partida.** Se a pessoa está a mais de **1 km** da estação de
  partida (ajustável), o app pergunta antes de iniciar: **Simular a viagem**,
  **Esperar o GPS** ou Cancelar.
  - **Simulação:** segue só a tabela de horários e ignora o GPS, com estações,
    aviso de descida, voz, integração e próximo trecho, para testar ou mostrar o
    app de casa. Tudo vem marcado: "Simulação · Linha Sul" no cartão,
    "Até Parangaba · chegada ~08:01 (simulação)" e "Parangaba: prepare-se para
    descer (simulação)" nas notificações, e "Simulação." na voz. O registro de testes marca
    `"simulated": true` no `trip_start`. O trecho seguinte de um roteiro simulado
    também é simulado.
  - **Esperar o GPS:** a viagem de verdade, para quem ainda vai até a estação.
  - **Em qualquer viagem que não é simulação**, a tabela só avança sozinha
    quando o GPS some (o túnel). Com o GPS bom mostrando a pessoa longe de todas
    as estações da viagem, e sem ela ter passado por nenhuma, o app espera em
    "Aguardando o metrô em…". Antes disso, quem começava em casa via a viagem
    "andar" pela tabela e o app dizer "Você chegou" (log de 25/10, a 1,4 km da
    Carlito Benevides, com testes em `TripEstimatorTest`).

  A mais de **1 km** (ajustável), a opção some,
  na tela inicial e na de partidas; no roteiro, o botão vira "Avisar a hora de
  sair", com a frase "“Me avise a hora de descer” aparece quando você estiver perto de…". A distância vem do GPS da tela inicial ou,
  com estação fixada, da última posição guardada no aparelho; sem posição
  conhecida, o app deixa iniciar.
  **Antes da distância, o Wi-Fi da estação** (desde 05/12/2026, `trip/WifiHere.kt`):
  se a rede do Metrofor da estação de partida está à vista, a opção aparece e a
  viagem começa direto, sem o aviso de longe, mesmo com o GPS velho ou longe. O app
  só **lê** as redes que o Android já buscou (de graça; com a tela ligada ele busca
  sozinho a cada poucos segundos) e nunca liga o Wi-Fi: com o Planeje sua viagem
  aberto, pede uma busca ao abrir e lê a cada 10 s; no toque em Iniciar (também no
  atalho de Casa/Trabalho), lê uma vez; fora disso, nada. Sem a rede (estação sem
  Wi-Fi, como Juscelino Kubitscheck, Padre Cícero e o VLT Nordeste, ou Wi-Fi
  desligado), vale a distância do GPS como antes. Segue a chave **Wi-Fi das
  estações** de Configurações → Ajustes finos → Sensores e localização. Evento `wifi_here` (estações
  vistas) e `trip_wifi_here` (viagem liberada pelo Wi-Fi) no registro de testes.
- **Ir sentado pelo terminal.** Perto de um terminal (até 3 estações,
  ajustável; 0 desliga), indo no sentido contrário a ele, o app pergunta "Como
  você quer ir?": **direto** ou **sentado** — seguir até o terminal, onde o trem
  esvazia, e voltar nele. Mostra os horários dos dois e quanto o sentado custa
  (em geral um intervalo, ~18 min na Linha Sul). No terminal avisa "fique no
  trem, ele volta às HH:MM"; na volta, as estações repetidas são reconhecidas
  como volta (o GPS sempre casa com a próxima ocorrência à frente). O trem não
  sai do terminal antes do horário: adiantamento medido na ida é descartado ali.
  Num horário mais à frente na lista, o sentado parte dali em diante: ele sai
  no outro sentido, então nunca é o metrô escolhido, que continua sendo o
  "direto". **Em qualquer horário**, com "direto" como primeira opção. Até a 1.78 a
  pergunta só aparecia no pico (6h às 8h e 16h às 19h, ~45% dos passageiros
  segundo o Relatório de Demanda do Metrofor, 3º tri/2025), mas em 04/11 ele
  embarcou em Maracanaú às 15h para voltar sentado e o app não ofereceu: a
  viagem começou direto, sem Carlito, e o app não soube acompanhar o metrô
  parado lá. As faixas continuam em `regras.json` (`pico`) e aparecem na
  pergunta como explicação.
- Durante a viagem, o cartão da estação em destaque some da tela inicial: o da
  viagem já diz onde a pessoa está.
- **Lembrete dos pertences** (ligado por padrão; desliga nas Configurações): o
  aviso de descida termina com "Não esqueça seus pertences." e, na chegada, vem
  "Você chegou a X. Confira se está levando tudo." — com a voz ligada. Não entra no aviso de cada estação, para não virar ruído.
- A viagem **encerra sozinha ao chegar** — uns 8 s depois, só o tempo de a voz
  terminar de falar — e deixa na barra o aviso "Você chegou a X." (com o
  lembrete dos pertences, se ligado). Sem chegar, encerra 30 min depois da
  chegada prevista.
- Precisa da permissão de localização (o Android não deixa o serviço rodar sem
  ela) e, no Android 13+, pede também a de notificações.

O app mostra a **estação do Bicicletar mais próxima** com nome, número e
distância, em dois lugares (são 253 estações no banco, também offline). A
capacidade de vagas, que o banco também guarda, não aparece: não é quantas
bicicletas há agora e confundia.

- **Na tela inicial**, num cartão próprio, no padrão desde a 1.152. Tocar nele abre
  "O que é o Bicicletar", sem preço, prazo nem horário (que mudam), com "Abrir o
  site ↗" (endereço em `bicicletar` > `site` do `regras.json`) e "Não uso o
  Bicicletar". Com GPS, a
  distância é medida a partir de **você**, até 3 km — acima disso (fora de
  Fortaleza, por exemplo) o cartão some. Com estação fixada, é medida a partir
  da estação, até 600 m.
- **Na tela de partidas** de cada estação, medida a partir dela e escondida
  acima de 600 m, porque a essa distância deixa de ajudar.

Nas linhas Sul e Nordeste e no VLT de Sobral, o app diz também **se dá para embarcar com
bicicleta agora** (no metrô ou no VLT, conforme a linha; o aviso some quando
não há mais partidas no dia), na tela de partidas e no cartão da tela inicial (tocar ali
abre a regra da semana inteira e a opção "Não levo bike"). As
janelas vêm do regulamento
[*Bike é bem-vinda no metrô*](https://www.ce.gov.br/metrofor/wp-content/uploads/sites/75/2023/03/Regula_Bikes_2023.pdf)
(Metrofor, 2023): segunda a sexta das 9h às 15h e a partir das 20h; sábado a
partir das 15h. No **VLT de Sobral** (notícia do Metrofor de 19/08/2025):
segunda a sexta das 9h às 16h30 e das 19h às 23h, sábado a partir das 13h, 2
bikes por viagem em cada linha. A **Linha Oeste** e o **VLT do Cariri** ficam sem
aviso: o Relatório de Demanda do Metrofor (3º tri/2025, p. 20) só registra bikes
na Sul, na Nordeste e em Sobral. Quando as fontes do Metrofor divergem, vale a
mais recente. Dobrável fechada na bolsa conta como bagagem. No
domingo o aviso de bike some, porque nesse dia só há operação especial e a regra
dela não é conhecida — a não ser que o Metrofor a tenha anunciado (abaixo). Num
domingo com operação anunciada e sem regra de bike, o aviso diz "Operação
especial: o Metrofor não informou se dá para embarcar com bike hoje", em vez de
calar. Num domingo comum, só fica o aviso de domingo: a grade do dia não serve
de sinal de operação (o feed de domingo comum vem igual ao de dia útil).

Na tela da estação (app e lite), quando dá para embarcar com bike hoje (agora
ou mais tarde), o aviso ganha uma segunda linha: **"Até 4 bikes por viagem.
Bike elétrica ou de carga não pode."** (2 no VLT de Sobral). Sem ela, quem tem
bike elétrica lia "Pode embarcar com bike agora" e ia até a estação à toa. O
limite vem do regulamento e das notícias (Sul e Nordeste: 4, desde 2022;
Sobral: 2, em 2020 e 2025), em `limite_por_viagem` de cada regulamento; a
proibição vem do regulamento (cargueiras, motorizadas ou com carga presa) e do
Guia do Passageiro, em `bike.proibidas`.

**Feriados e dias especiais.** Nas operações especiais, o Metrofor anuncia em
notícia a regra da bike do dia: nos feriados, "nas linhas Sul e Nordeste, o
embarque com bicicletas estará liberado entre 9h e 15h"; nos domingos do ENEM e
nas vésperas de Natal e Ano-Novo, "não haverá embarque com bicicletas"; na
eleição de 2024, "a partir das 9h até o encerramento"; nos domingos do Enem 2026,
"permitido durante todo o horário operacional" (liberada o dia todo); no feriado
de 20/11/2026, "das 9h até o encerramento da operação, na Linha Sul". A tarefa do espelho lê
sozinha essas notícias ([`tools/datas_especiais.py`](tools/datas_especiais.py),
pela API do WordPress do site, notícias dos últimos 45 dias com "bicicletas"),
tira a data (`quinta-feira (19)`, `(20/11)`, `dias 9 e 16 de novembro`,
conferindo o dia da semana), as linhas e as janelas, e publica em
`datas_especiais` do `regras.json` do espelho. Nesse dia, o app e a lite usam a
regra do dia no lugar da do dia da semana, até num domingo ("Hoje não há
embarque com bike no metrô", "Não há mais horário hoje…"). É conservador: notícia
sem data clara ou com regra que ele não entende fica de fora, e vale a regra
normal. Conferido com as 31 notícias de bike do site (2012–2026): acertou as 13
datas especiais de out/2024 a jun/2026. Uma data posta à mão em `datas_especiais`
do `regras.json` ganha da tirada das notícias.

As regras ficam na seção `bike` de
[`app/src/main/assets/regras.json`](app/src/main/assets/regras.json): cada
regulamento tem janelas de horário (`["09:00", "15:00"]`, ou `["20:00", null]` =
até o fim da operação) para dias úteis, sábado e domingo. Há uma tabela **por
linha** (`linhas`, hoje Sul e Nordeste com o regulamento de 2023 e as duas
linhas de Sobral com o de 2025; linha
fora dela não tem aviso) e outra de **exceções por estação** (`estacoes`, vazia
hoje), que vale antes da da linha. Mudou o regulamento ou alguma estação tem
regra própria: é só editar o arquivo e gerar uma versão nova. Ficam fora das
Configurações de propósito — são regra do Metrofor, não preferência de quem usa
o app.

### Compras e volumes grandes: o horário na tela da estação (1.121)

A notícia do Metrofor de 26/11/2026 (Black Friday) trouxe pela primeira vez o
**horário para levar compras e volumes grandes**. Antes só havia as medidas, no
Guia do Passageiro: embalado, altura + largura + comprimento até 160 cm e
nenhum lado acima de 80 cm. O horário é de segunda a sexta, das 9h às 15h e das
20h até o fim da operação, e no sábado, das 15h até o fim. Mochila, bolsa e mala
podem a qualquer hora. Vale para o metrô e os VLTs.

Na tela da estação (app e lite), logo abaixo do aviso de bike, uma linha diz o
que vale agora: "Compras e volumes grandes no metrô: pode levar agora, até as
15:00", "… só a partir das 20:00" ou "… não pode mais hoje". Enquanto ainda dá
para levar no dia, a segunda linha traz as medidas. Embaixo vai a fonte. O aviso
não aparece no domingo, em dia de operação especial (a notícia do dia não fala
de volumes) nem depois do último metrô do dia.

A regra fica no bloco `volumes` do `regras.json`, com janelas no mesmo formato
das de bike (`dias_uteis`, `sabado`, `domingo`), as `medidas` da segunda linha e
a fonte `volumes`. O app lê com `VolumeRule` e decide com `volumeBoarding`, em
[`BikeBoarding.kt`](app/src/main/java/io/github/giova/metroceara/data/BikeBoarding.kt)
(testes em `VolumeBoardingTest`), e mostra com `VolumeBoardingNotice`. Na lite,
o mesmo trabalho é feito por `janelasVolumes` ([`docs/horarios/dados.js`](docs/horarios/dados.js))
e `avisoVolumes` ([`docs/horarios/app.js`](docs/horarios/app.js)). O tema "O que pode levar"
também ganhou o horário.

### Estação renomeada: Jereissati → Francisco Alves Marinho

A Lei estadual 19.272, de 05/06/2025, deu à estação Jereissati (Linha Sul,
Maracanaú) o nome de **Francisco Alves Marinho**, agente da estação
ferroviária de Maracanaú. O GTFS do Metrofor ainda traz "Jereissati". O app
([`StationNames.kt`](app/src/main/java/io/github/giova/metroceara/data/StationNames.kt)),
a lite (`RENOMEADAS` em [`docs/horarios/dados.js`](docs/horarios/dados.js)) e o site
(`NOMES`/`ANTIGOS` em `tools/site.py`) mostram o nome novo e a busca acha
pelos dois. No app e na lite, desde a 1.108, o nome aparece como
"Francisco Alves Marinho (Jereissati)", como as pessoas ainda conhecem a
estação; no site, o título fica com o nome novo e a faixa do topo diz
"Antiga Jereissati". A troca é feita na leitura: o banco, a
grade baixada e o `regras.json` continuam com o nome do GTFS (as versões
antigas do app conferem o id da estação por ele), e as comparações passam
pelos dois nomes. O endereço antigo do site (`estacoes/jereissati/`)
redireciona. Se o Metrofor passar a usar o nome novo no GTFS, nada quebra.

### Endereço, passagem e posição das estações

A tela da estação (no app e na lite) mostra, logo abaixo dos sentidos, o
**endereço** da estação e a **passagem** da linha ("Passagem: R$ 3,60 (meia
R$ 1,80) · dinheiro ou Pix"). Os dois vêm das páginas das linhas no site do
Metrofor e ficam no `regras.json`: `estacoes` (por `stop_id` do GTFS) e
`passagem` (por linha). O VLT Aeroporto não tem página e fica sem.

**Cores das linhas.** O GTFS pinta a Nordeste e o VLT Aeroporto do mesmo roxo,
a Linha Norte de Sobral de azul e o Cariri de verde, mas o mapa oficial
afixado nas estações numera e colore as linhas de outro jeito: em Fortaleza,
Linha 1 Vermelha (Sul), 2 Verde (Oeste), 3 Azul (Nordeste) e 5 Laranja (Ramal
Aeroporto); em Sobral, 1 Laranja (Norte) e 2 Vermelha (Sul); no Cariri, 1
Vermelha. A seção `cores` do `regras.json` traz a cor do mapa por linha, com
um tom `escuro` para o tema escuro (o azul e o verde do mapa ficam apagados
nele), e vale no lugar da do GTFS em todo o app (lista de linhas, estação,
integração, viagem, widget) e na lite. Linha fora da lista fica com a do GTFS.

Cada estação pode ter também um **`aviso`**, texto livre que aparece logo
abaixo da passagem, destacado, no app e na lite; como o `regras.json` é baixado
do espelho, mudar, tirar ou pôr um aviso chega a todos **sem versão nova**. O
primeiro é o das quatro estações **subterrâneas** da Linha Sul (Benfica, São
Benedito, José de Alencar e Chico da Silva, marcadas com `"subterranea": true`),
onde o sinal do celular falha e o Pix fica difícil: "Estação subterrânea: o
sinal do celular costuma falhar. Leve dinheiro ou deixe o Pix aberto antes de
descer." Nesse trecho o GPS também some: nos registros de 14 a 21/10, as
posições lá embaixo vieram da rede (25–100 m de precisão), o que bastou para
marcar as estações; num caso, 2 min sem posição, e o app seguiu pela tabela.

**Avisos da linha toda.** O que vale para todas as estações de uma linha fica
em `avisos_das_linhas` (por nome da linha, cada aviso com `texto` e a chave da
sua `fonte`), e aparece na tela da estação, abaixo do guia da passagem, com o
seu "Fonte ›", no app e na lite. O primeiro é o **vagão feminino** da Linha Sul
(desde 03/07/2026, notícias do Metrofor): "Vagão feminino: o primeiro e o
último vagão, só para mulheres, cis e trans, o dia todo. Também podem ir nele
crianças até 12 anos com a mãe e quem leva bike, nos horários da bike." A
posição e as exceções não estão nas notícias; vêm de uma reportagem em vídeo
(YouTube `EAvBIQW1gQg`, aos 0:37 e 1:02), citada no detalhe da fonte
`vagao_feminino`. Quem leva bike pode ficar no feminino porque é o vagão com
espaço para ela. Mudar o texto ou pôr um
aviso em qualquer linha chega sem versão nova; o app lê o bloco desde a 1.103.

Na mesma seção `estacoes`, `posicao` corrige as estações que o **GTFS põe no
lugar errado**. Conferindo as cinco linhas com mapas do Google My Maps e com o
OpenStreetMap (as duas fontes concordam, a até 70 m), Fortaleza bate com o
GTFS, mas em Sobral seis estações estavam longe (Novo Recanto a 2 km, Junco a
1,2 km, Grendene, Campo dos Velhos, Cohab II e Alto da Brasília a 220–790 m) e,
no Cariri, a Escola a 270 m. Isso confundia a estação mais perto e o modo
viagem. As posições usadas são as do OpenStreetMap. Cada entrada leva também o
`nome` da estação: se um dia o Metrofor renumerar as estações e o nome não
bater mais, a entrada é ignorada, em vez de ir para a estação errada.

### Letra grande e leitor de tela (TalkBack)

Regras tiradas do diagnóstico de 26/12/2026 (letra em 130% e 200%, TalkBack no emulador), no
app desde a 1.166:

- **Título é título:** nome de tela e de seção leva `Modifier.asHeading()`
  (`ui/Accessibility.kt`), para a pessoa pular de título em título em vez de ouvir tudo.
- **Chave, opção e controle têm nome:** a linha inteira é a chave (`toggleable`) ou a opção
  (`selectable`), e o `Switch`/`RadioButton` de dentro fica sem clique próprio; o controle
  deslizante diz o nome e o valor com a unidade ("15 min", não "15.0").
- **Texto não empurra botão:** texto ao lado de um botão leva `weight(1f)`. Sem isso, o
  botão de atualizar da tela inicial sumia com a letra em 130%.
- **Texto por cima da cor da linha** usa `onRouteColor` (`ui/theme/Theme.kt`): branco, ou
  preto quando o branco não chega ao contraste de 4,5 (o laranja do VLT Aeroporto e de
  Sobral dava 2,5). `RouteTextColorTest` confere todas as cores.
- **Letra grande empilha:** com `bigText()` (uns 150% num celular comum, antes em tela
  estreita), o horário vai para baixo do sentido e os quadros "lado a lado" ficam um embaixo
  do outro. Etiquetas e botões em fila usam `FlowRow`, que passa para baixo o que não cabe.
- **Onde não dá para crescer, a letra para:** na barra de baixo, em 130% (`tabFontScale`); no
  widget pequeno, no que a altura dele permite, com o horário maior que os nomes
  (`fitWidgetText`).
- **O que se ouve pode ser diferente do que se vê:** `Modifier.spokenAs` troca só a leitura,
  sem mexer na tela. "Parangaba → Caucaia" vira "Parangaba para Caucaia" (`spokenArrows`),
  "seg a sex" vira "segunda a sexta" (`spokenDays`) e "Fonte ›" diz de que informação é.

Ainda em aberto: na lite, com a letra em 200%, "sai em 20 min" sai cortado em dia útil; e falta
ouvir num celular de verdade se a voz do app e a do TalkBack se atropelam no modo viagem.

### Acessibilidade das estações (elevador, rampa, plataforma elevatória)

Na tela da estação (no app e na lite), logo abaixo da passagem, uma linha diz
como se chega à plataforma: **"♿ 2 elevadores e escada rolante · ver tudo ›"**
ou "♿ Acesso por rampa". Onde **não tem elevador**, vira um aviso destacado,
para todos (quem leva carrinho de bebê também precisa saber): em Maracanaú,
"Sem elevador. Para chegar à plataforma há uma plataforma elevatória, ligada
por um funcionário. Peça na bilheteria." O toque abre a tela **Acessibilidade**
([`ui/AccessScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/AccessScreen.kt);
na lite, `#/acesso/<linha>/<estação>`): quantos elevadores, plataformas
elevatórias, rampas, escadas e escadas rolantes, o espaço para cadeira de rodas
dentro do metrô e do VLT, quem pode usar o elevador e a fonte.

- **Cadeira de rodas** em Configurações > Como você se desloca: além de dobrar
  o tempo da integração, o roteiro olha a estação de embarque, as duas da
  integração e a de chegada. Sem elevador, um alerta ("Maracanaú não tem
  elevador: peça a plataforma elevatória na bilheteria."); com elevador ou
  rampa, uma nota ("♿ Parangaba: 2 elevadores e escada rolante · Papicu: 1
  elevador"). Estação sem dado aparece como "ainda não temos os dados", na
  tela da estação só para quem escolheu cadeira de rodas.
- **Conte pra gente**: na tela Acessibilidade, a pessoa escolhe o que encontrou
  (elevador parado, plataforma sem funcionário, rampa bloqueada, dados errados)
  e a mensagem sai pronta pelo WhatsApp ou por e-mail. É como o dado se mantém
  em dia até a resposta oficial.

Os números ficam em `estacoes` > `acesso` do `regras.json` (`elevador`,
`escada_rolante`, `rampa`, `escada`, `plataforma_elevatoria`) e mudam sem
versão nova. Vêm das tabelas de acessibilidade por linha do Metrofor (Gerência
de Projetos, nov/2015; cópia em `referencias/acessibilidade-2015/`, fora do
git), conferidas com as notícias: as inaugurações da Linha Sul em 2012 batem na
maioria das estações, e Maracanaú sem elevador aparece em três notícias
(2012, 2013, 2017). **Conferido no local em 04/11/2026:** Maracanaú tem mesmo
a plataforma elevatória, ligada por um funcionário, e o elevador de Carlito
Benevides funciona e é usado. Três nomes de 2015 foram trocados pelos de hoje (Rodoviária
= Borges de Melo, Bezerra de Menezes = Antônio Bezerra, Cruzamento José
Euclides = José Euclides). Ficaram **sem dado** Padre Cícero, Expedicionários,
Boulevard do Arco (reconstruída em 2021) e Campo dos Velhos (é a "Coração de
Jesus" da tabela, mas ela diz "sem rampa" e o mesmo PDF diz que as estações de
Sobral têm rampas). O `_fonte` da seção lista o que cada notícia confirma ou
contradiz. O próximo passo é pedir a tabela atualizada pelo SIC.

### De onde vem cada informação (fonte e data)

O app não é oficial. Para dar credibilidade, **cada informação diz de onde vem
e até quando foi conferida**. Embaixo da passagem, do aviso de bike, da
integração, do Bicicletar, da acessibilidade, dos lugares, do guia da passagem
e do aviso das estações subterrâneas há um link curto, no app e na lite:
**"Fonte ›"** (ou **"Estimativa do app ›"**, ou **"Fonte · pode ter mudado ›"**
quando a conferência atrasou, que não pode ficar escondido). Tocar abre uma
janela com uma coisa por linha e o botão "Abrir a fonte":

> **Passagem e endereço das estações**
> Fonte: site do Metrofor
> Preço sem reajuste desde mar/2019
> Conferido em nov/2026
> Próxima conferência: mai/2027

A primeira versão (1.69) mostrava tudo isso numa frase embaixo de cada
informação; ficou transparente, mas verboso demais, e virou o link (1.70). No
guia da passagem o nome do Metrofor continua à vista ("Fonte: site e notícias
do Metrofor ›"). A lista inteira, com uma explicação de cada uma, fica em
Sobre → **"De onde vem cada informação"** (na lite, `#/fontes`), começando pelos
horários ("baixados hoje às 14:06 · valem só para hoje").

Decisões, conversadas com o autor do app:

- **Idade não é confiabilidade.** A passagem de 2019 está certa; a grade de
  ontem pode estar errada. Por isso a linha separa *desde quando vale*
  (`desde`), *quando foi conferida* (`conferido`) e *até quando dá para confiar
  sem conferir de novo*, que depende do tipo da informação
  (`revisar_em_meses`: passagem e bike 6, acessibilidade e lugares 12, cores
  24; horários valem para o dia).
- **"Próxima conferência", não "válido até".** O app não controla o Metrofor e
  não pode prometer validade; pode se comprometer a olhar de novo. Passada a
  data sem reconferir, a linha diz "conferência atrasada desde …: pode ter
  mudado".
- **Sem cores** de confiável a defasado: as cores já são das linhas, e cor
  sozinha não chega a todo mundo.
- **Estimativa não parece dado oficial.** O que é conta do app (tempo a pé,
  chegada, "dá tempo") ou observação nas viagens de teste (sinal nas
  subterrâneas) aparece sem "Fonte:" e sem próxima conferência: "Tempo a pé:
  estimativa do app".
- **Regra do dia especial** (bike em feriado) vem da notícia do dia: "Regra de
  hoje: notícia do Metrofor · vale só para hoje".

Tudo fica na seção `fontes` do `regras.json` (`titulo`, `tipo` = `metrofor`,
`terceiros` ou `app`, `fonte`, `detalhe` para a lista, `link`, `desde`,
`conferido` AAAA-MM, `revisar_em_meses`, `diario`), lida por
[`data/Sources.kt`](app/src/main/java/io/github/giova/metroceara/data/Sources.kt)
(com testes) e por `fonteLinha` na lite; cada regulamento de bike aponta para a
sua com `fonte_id`. Reconferir sem mudança só sobe o `conferido`.
[`tools/fontes.py`](tools/fontes.py) lista as fontes e, com `--vencidas`, só as
que passaram da data (sai com 1 se houver).

### Guia da passagem (meia, gratuidade, o que pode levar, ouvidoria)

Abaixo da passagem, a tela da estação (no app e na lite) tem o link **"Meia,
cartões e o que pode levar ›"**. Ele abre a tela **Passagem**
([`ui/FareGuideScreen.kt`](app/src/main/java/io/github/giova/metroceara/ui/FareGuideScreen.kt);
na lite, `#/passagem`), com a passagem de cada linha, um quadro para quem paga
inteira na Linha Sul (o Cartão Múltiplo com nome, pedido pelo site) e três
temas, cada um numa tela própria:

- **Meia de estudante**: onde vale o cartão do Metrofor e onde basta a carteira,
  onde tirar o cartão (só Parangaba e Benfica em Fortaleza, em dia útil), o que
  levar e a renovação anual;
- **Gratuidade**: quem só mostra o documento e quem precisa do Cartão Gratuidade
  (onde tirar e o que levar), além de dizer que declaração não vale;
- **Procurando emprego**: o VaiVem Livre, 40 passagens grátis por mês com
  cadastro no IDT. Esse programa não aparece na página de gratuidades do Metrofor.

Desde a 1.106, um segundo bloco, **"Bom saber antes de ir"** (`mais_temas`
no `regras.json`, no mesmo formato dos temas), traz mais quatro telas:

- **O que pode levar**: o tamanho máximo do volume (altura + largura +
  comprimento até 160 cm, nenhum lado acima de 80 cm), o horário das compras e
  volumes grandes (desde 26/11/2026, ver abaixo), o que não pode
  embarcar, as regras dentro do vagão (lanche só na estação, fone de ouvido,
  roupa completa) e o cão-guia, garantido pela Lei federal 11.126/2005. Desde
  28/11/2026 também patinete dobrado em capa (a qualquer hora), bike dobrável
  em bolsa (fora da conta das 4 por viagem), bodyboard e skate, tirados do
  Procedimento Operacional POP-EST-000-003-02, que o Guia passou a citar em
  nov/2026;
- **Cartões do metrô**: Unitário (vale só no dia da compra), Múltiplo,
  Estudante e Gratuidade;
- **Perdeu alguma coisa?**: falar com um funcionário ou consultar pelo
  número do documento no site de serviços do Metrofor;
- **Reclamar, sugerir ou elogiar**: a Ouvidoria (telefone 155, Ceará
  Transparente, atendimento na sede).

O troco máximo da bilheteria (R$ 50 na Linha Sul, R$ 20 na Oeste e em Sobral)
vai junto da passagem de cada linha. Essas informações vêm dos links do
Linktree oficial do Metrofor: o Guia do Passageiro (`ce.gov.br/metrofor/guia`),
a notícia dos cartões (24/08/2023) e a página da Ouvidoria, que o
`tools/paginas.py` acompanha todo dia. Versões do app anteriores à 1.106
ignoram `mais_temas`.

São muitas regras que o app não controla. Por isso a tela diz logo no topo que
**tudo vem do site do Metrofor**, com a data da conferência, e cada tema começa
com "Fonte: site do Metrofor · conferido em …" e termina no botão **"Conferir
no site do Metrofor"**, que abre a página daquele assunto.

Todo o texto fica na seção `guia_passagem` do `regras.json` e muda sem versão
nova. Um tema pode ter `avisos` com data (`de` e `ate`, AAAA-MM-DD), que só
aparecem nesse período no topo da tela do tema. Servem para prazos como a
renovação do cartão de estudante, que o Metrofor pede quase todo ano
(2019–2022, 2025), com prazo em junho. Sem a seção, ou com erro nela, o link
some e o resto das regras continua valendo.

**Quanto isso muda** (notícias do Metrofor de 2008 a 2026): o preço da Linha
Sul está em R$ 3,60 desde mar/2019; a regra da meia é a mesma desde 2017; a
lista de gratuidades segue a lei. O que muda com frequência é o calendário: a
renovação dos estudantes e, de vez em quando, a do Cartão Gratuidade, além de
programas novos, como o VaiVem Livre (2025) e o cadastro online do Cartão
Múltiplo (2024). Quando o convênio com o Sindiônibus (Bilhete Único nos
trilhos) entrar em operação, é preciso reescrever a seção.

### Lugares (busca e "Perto desta estação")

Quem não sabe o nome da estação procura o lugar: na tela **Sua viagem**, o
**Para** ("Estação ou lugar (ex.: Rodoviária)") acha também 401 lugares de
Fortaleza e da região metropolitana, de Sobral e do Cariri: hospitais, UPAs e
postos de saúde, universidades e escolas estaduais, terminais e rodoviárias,
aeroporto, shoppings, cinemas, mercados e atacadões, praias, lagoas, praças,
museus, teatros, igrejas, Detran, Vapt Vupt, delegacias, câmaras e fóruns. A busca é
sem acento, por qualquer palavra do nome e por apelidos ("hgf", "hgcc", "ijf",
"pv", "joao thome", "cinema", "upa"); praias, lagoas e parques com calçadão
também respondem a "calçadão", "corrida" e "caminhada". Os lugares vêm depois das estações, cada um com bairro,
estação e caminhada; os de outra cidade vão para o fim ("não dá para chegar
daqui").

- **O roteiro termina a pé**: a última linha do cartão diz "Rodoviária de
  Fortaleza: 630 m a pé, uns 9 min", e a chegada já conta a caminhada, no passo
  de **Como você se desloca**. A estação de destino é a do lugar na linha da
  origem, se houver (Parangaba tem metrô e VLT); senão, a de chegada mais cedo.
- **Longe dos trilhos** (mais de 2 km a pé da estação, como Castelão, Unifor,
  Horto): sem roteiro, só a explicação ("Nenhuma estação fica perto deste
  lugar. A mais perto é a estação Aeroporto, a 5,1 km…").
- **Perto desta estação**: na tela da estação, até 8 lugares a menos de 1 km,
  do mais perto ao mais longe ("Shopping Benfica · ao lado da estação", "UFC ·
  Reitoria · 500 m · 7 min a pé"). É o "entorno das estações" que o estudo da
  concessão pede ao app oficial.

Os lugares ficam na seção `lugares` do `regras.json`, um por linha, e mudam sem
versão nova
([`data/Landmarks.kt`](app/src/main/java/io/github/giova/metroceara/data/Landmarks.kt)).
As posições são do OpenStreetMap, e a escolha foi conferida com os pontos de
referência das páginas das estações do Metrofor (2011 e 2015). A ampliação para
401 seguiu os motivos de viagem da Pesquisa Origem-Destino da Linha Sul (2022):
depois de casa (50%) e trabalho (31%), vêm saúde (5%) e lazer (4%). Ficaram de
preferência lugares a até uns 2 km de uma estação; os famosos mais longe
(Praia do Futuro, Unifor, Castelão) entram como "longe dos trilhos". Para acrescentar
um lugar, basta `nome`, `tipo` e `posicao` ([lat, lon]), e `busca` com os
apelidos, se houver; depois rodar

```sh
python3 tools/lugares.py               # completa só os lugares novos
python3 tools/lugares.py --recalcular  # recalcula todos (estação mudou etc.)
```

O [`tools/lugares.py`](tools/lugares.py) preenche a estação mais perto a pé
(entre as três mais perto em linha reta), a caminhada pelas ruas (rota a pé do
OpenStreetMap, routing.openstreetmap.de) e o bairro (Nominatim). A caminhada fica
entre 1,1 e 1,5 vez a linha reta: a posição da estação fica no meio dos trilhos,
e a rota às vezes engatava numa rua do outro lado e dava a volta no quarteirão
(o Terminal do Papicu, colado na estação, dava 1 km). Para 200 lugares, leva uns
10 minutos (o Nominatim aceita uma consulta por segundo). O script troca só o
bloco `lugares` (as outras seções ficam como estão, e ele confere isso) e não grava
se o arquivo mudou enquanto rodava. A estação do lugar é
gravada pelo nome; o app confere também a posição, porque há nomes repetidos
(Padre Cícero em Fortaleza e no Cariri).

### Compartilhar: horários da estação, aviso especial, bike e o nome da estação (1.114)

Além do Avisar alguém, quatro textos prontos para mandar pelo WhatsApp ou outro
app. Todos dizem a que dia se referem (mensagem encaminhada vive dias) e terminam
com o mesmo link da `/play/` (Play Store no Android, lite no iPhone). Textos em `data/ShareTexts.kt`
(testes em `ShareTextsTest`); na lite, `textoEstacao()`, `textoOperacao()`,
`textoBike()` e `compartilharCartao()` em `app.js`, com um tratador de clique só
para os botões `data-compartilhar`/`data-cartao`. Prévias em
`prints/compartilhar-texto/` e `prints/divulgar-pelo-uso/12.png` (fora do git).

- **Horários da estação:** ícone de compartilhar no topo da tela da estação
  (na lite, "Compartilhar os próximos horários" debaixo das próximas partidas),
  só quando ainda há metrô hoje. Manda os próximos 4 de cada sentido da linha a
  partir de agora ("hoje, segunda (23/11), a partir das 17:05"), "(o último)"
  quando sobram menos, "não tem mais hoje" no sentido que já acabou.
- **Aviso de operação especial:** "Compartilhar" debaixo do aviso do Metrofor
  (só o que muda o horário, não o de funcionamento normal): os dias, a manchete,
  o horário de cada linha da tabela da notícia (`hoursByLine`, na ordem dela; só
  se for igual em todos os dias do aviso), a bike do dia (`datas_especiais`) e
  "Fonte: Metrofor, notícia de 17/11" (`publicada`).
- **Bike:** "Compartilhar" no aviso de bike da estação: a regra da semana inteira
  do regulamento (`normalBikeRule()`, sem a de dia especial: "das 9h às 15h e a
  partir das 20h"), o limite por viagem, as bikes que não entram, a frase de hoje
  (a mesma do aviso, `bikeBoardingText()`) e a fonte do regulamento.
- **Por que esse nome?** (33 estações): a seção no fim da tela da estação, com
  o texto, a fonte e "Compartilhar", que manda um **cartão** (imagem 1080 px:
  faixa vermelha com o nome, o texto, o ícone e "Metrô Ceará · as histórias das
  estações") e, na legenda, o texto, a fonte, a página da estação no site e os
  links. No app, `NameStoryCard.kt` desenha com `Canvas`/`StaticLayout`, grava em
  `cache/compartilhar/` e entrega pelo `FileProvider` (caminho `compartilhar` em
  `res/xml/arquivos.xml`); na lite, `desenharCartao()` em canvas e
  `navigator.share({ files })` (sem suporte a arquivo, só a legenda). Os textos
  vêm do bloco `nomes` do `regras.json`, pela chave = slug da página da estação
  no site (`NameStory.slug()` / `slugNome()`), copiado de `tools/site_nomes.json`
  (a mesma pesquisa do site) por:

```
python3 tools/nomes.py   # reescreve só o bloco "nomes"; muda sem versão nova
```

### Boca a boca: origem nos links, Passar o app, convite para avaliar (1.115) e no domingo (1.116)

Quatro coisas para o app crescer pelo uso, sem anúncio:

- **Origem nos links:** todo texto de compartilhar (Avisar alguém, horários da
  estação, aviso especial, bike, cartão do nome) termina com um link só (desde a
  1.126; antes eram três: Android, iPhone e site), a página `/play/?de=<de onde>-<qual
  texto>`: `app-avisar`, `app-estacao`, `app-aviso`, `app-bike`, `app-nome` e os
  mesmos com `lite-`. A `/play/` abre a Play Store no Android (o `de` vira
  `utm_source` no referrer) e a lite no iPhone. O Play Console (Aquisição de
  usuários › origem) mostra quantas instalações vieram de cada mensagem. No app,
  `ShareArrival.footer(origin)` e `ShareArrival.pass()`; na lite,
  `rodapeLinks(origem)` em `app.js` — mudar os dois juntos.
- **Passar o app para alguém** (botão no rodapé do Mais desde a 1.142; antes, último item, no lugar de "Compartilhar
  o app"): abre o QR code grande, para a outra pessoa apontar a câmera ali
  mesmo, e embaixo "Mandar o link por mensagem": desde a 1.126, duas frases e o
  link da `/play/?de=app-passar` (lite: `lite-passar`), que serve ao Android e ao
  iPhone (antes, ~10 linhas e o link da lite para todo mundo). No app (`ui/PassAppDialog.kt`) a tela ocupa tudo e fica no brilho
  máximo; na lite é uma janela (`passarApp()`). O QR leva a
  `/play/?de=qr-app` (app) ou `?de=qr-lite` (lite): no Android abre a Play
  Store, no iPhone vai direto para a lite. O Sobre (app e lite) mostra o mesmo
  QR. Imagens geradas por `python3 tools/qr_passar.py`
  (`res/drawable-nodpi/qr_passar.png` e `docs/horarios/qr-passar.png`).
- **Convite para avaliar** (só app): **tirado em 18/12/2026**, esperando decisão
  (ver [Perguntas tiradas do app](#perguntas-tiradas-do-app-18122026)).
- **Convite no domingo** (app e lite, 1.116): desde 27/12/2026 faz parte da
  [tela do dia sem metrô](#dia-sem-metrô-e-a-semana-27122026); "Passar o app para
  alguém" só aparece no domingo sem mudança anunciada para a semana.

### Dia sem metrô e "A semana" (27/12/2026)

No app desde a 1.166; na lite desde 27/12/2026. Quando nenhuma linha circula (domingo sem
operação, Natal, Ano-Novo ou outro dia em que o aviso para todas), a tela inicial é outra:

- **A resposta primeiro:** "Hoje não tem metrô nem VLT", quando a linha da pessoa volta e um
  botão que abre o planejamento nesse dia. Com Casa e Trabalho guardados, a ida já vem pronta.
- **Natal e Ano-Novo** têm desenho e saudação; noutra parada geral, o motivo é a manchete do
  aviso, com o link. Nesses dias há "Avisar alguém que hoje não tem metrô".
- **"A semana"**, só no domingo: os próximos 7 dias da linha, com o que muda (fecha mais cedo,
  sem metrô, sábado diferente). Tocar num dia abre todas as linhas e, no sábado, a tabela "um
  metrô a cada" comparada com a semana. "Mandar para alguém" manda o resumo com o link.
- **Feriado sem aviso** (1.167): enquanto o Metrofor não avisa, o dia nunca aparece como "Normal".
  Diz o que costuma acontecer ("Natal: costuma não ter metrô, aguarde o aviso do Metrofor"), sem dar
  horário. Os feriados vêm do `calendario` do `regras.json`, o mesmo do gerador da grade: vésperas
  e os só de Fortaleza (13/4) incluídos. Os móveis (Carnaval, Quarta de Cinzas, Sexta-feira Santa e
  Corpus Christi) são calculados pela Páscoa uma vez por ano: todo 1º de dezembro, a tarefa
  [`feriados.yml`](.github/workflows/feriados.yml) roda o [`tools/feriados.py`](tools/feriados.py) e
  põe no `calendario` os dos dois anos seguintes. O app, a lite e o gerador só leem. Carnaval e Cinzas servem só para a semana: na grade gerada, só a notícia vale.
  Quando o aviso sai, vale o aviso. Se a volta cai num feriado assim, a tela diz isso e não
  oferece planejar.
- Depois vêm os avisos que a tela ainda não disse, o Bicicletar perto e o passatempo.

A regra é a mesma nos dois: `data/WeekPlan.kt` no app (testes em `WeekPlanTest.kt`, com o
quadro real em `semana-grades.txt`) e `docs/horarios/semana.js` na lite; mudou uma, mude a
outra. Telas: `ui/NoServiceHome.kt` e `ui/WeekScreen.kt`; na lite, `telaSemMetro` e
`telaSemana`. Os links usam `app-semana`, `app-sem-metro`, `lite-semana` e `lite-sem-metro`.

**A previsão é sempre a de um dia comum.** O aviso de um dia que passou sai do `regras.json`;
sem ele, a grade curta de 24/12 parecia comum e virava a previsão da segunda. O app agora usa
a grade comum guardada à parte e a confere com a do espelho (`normais` do `indice.json`), a
cada abertura e também no domingo (`ScheduleStore.bestForecast` e `syncForecasts`, desde a 1.166).

**Aviso que chega com o app aberto** (1.167, só no app): as regras são baixadas antes da grade e, se
os avisos mudaram, as telas são refeitas na hora. Antes, no domingo do Enem, a tela dizia "Hoje não
tem metrô nem VLT" por até um minuto. A lite não tinha isso: só desenha depois de ler os avisos.

O `regras.json` é a **fonte única** das regras que não vêm do GTFS (bike,
integrações, passagem, endereços, posições corrigidas, acessibilidade, horários de pico e lugares): o app (`data/Regras.kt`), o
`tools/build_db.py` e a versão lite leem o mesmo arquivo.

**Mudar uma regra não exige versão nova do app.** A tarefa do espelho publica
uma cópia de `app/src/main/assets/regras.json` no ramo `dados` a cada rodada, e
o app a confere sempre que abre (antes da grade, porque a montagem da grade usa
as integrações) e passa a usá-la na hora; a lite lê a mesma cópia. Desde a 1.76
o app só baixa o arquivo (~120 KB) quando ele mudou: guarda a etiqueta de
versão (ETag) que o GitHub manda e a reenvia; se nada mudou, a resposta é um
304 sem conteúdo (`regras_sync` no registro de testes). Sem a cópia guardada, ou
com erro nela, baixa inteiro. Então basta
editar o arquivo na `main` (pelo próprio site do GitHub, se quiser) e rodar a
tarefa (Actions → "Dados da versão web" → Run workflow) ou esperar a próxima
rodada: em minutos ou horas os celulares recebem. Um arquivo com erro no
espelho é ignorado: o app segue com a última cópia boa e, sem nenhuma, com a do
APK. Com tudo ilegível, segue sem avisos de bike e de passagem, em vez de fechar.

**Permissões** (1.165, 26/12/2026, `ui/PermissionsSection.kt`): faltando a localização exata ou as
notificações, a primeira seção de Configurações diz para que serve cada uma, com **Permitir**;
quando o Android já não mostra a pergunta, o botão leva aos ajustes do celular. Com tudo
permitido, encolhe para uma linha no fim. Antes, quem tocava em "Agora não" no convite das
notificações não tinha onde voltar atrás.

**Mais → Configurações** abre o que muda o dia a dia em cinco seções (Aparência;
Avisos — sair, destino, pertences o som do aviso de descer e o "Ainda não cheguei"; Notícias do Metrofor;
Como você se desloca; Seus dados — viagens recentes, registro de viagens e redes Wi-Fi
aprendidas). O que quase ninguém mexe fica em **Ajustes finos**, no fim dela
(`FineSettingsScreen`): uma lista com três telas curtas (`FinePage` →
`FineSettingsPage`), cada uma com uma frase no topo e até 7 valores — **Aviso de descer**
(7), **Telas e distâncias** (segunda estação, Bicicletar,
caminhada, atrasado, próximo demora) e **Sensores e localização** (a chave
abaixo e o GPS da tela inicial) — e Restaurar padrões. A página "Modo alarme" saiu em
30/12/2026, com o modo único. São as distâncias
e os tempos que antes eram fixos no código (`data/Settings.kt`; padrões entre
parênteses):

Em **Sensores e localização** (04/12/2026; até a 1.141 era a seção Sensores da viagem da tela principal), uma chave ligada por padrão, para
comparar em campo ou economizar bateria; o GPS fica sempre, porque sem ele não há
viagem: **Wi-Fi das estações** (`useStationWifi`: a viagem
reconhece a estação pelas redes do Metrofor, o Planeje sua viagem libera o aviso
de descer quando a rede da estação de partida está à vista, e a tela inicial e o ↻ do
widget mostram a estação onde a pessoa está; desligado, nada disso usa as
redes, mas o
registro de testes, se ligado, ainda grava as redes, para comparar o que o Wi-Fi
teria dito). `trip_start` registra `use_wifi` no registro de testes.

Na seção **Aparência**: **Tema** — "Como o celular" (padrão), "Claro" ou
"Escuro"; os ícones da barra de status acompanham o tema do app — e **Cores do
papel de parede** (Android 12+, ligado por padrão; desligado, o app usa as
próprias cores, em vermelho). Nas outras seções:

| Ajuste | Padrão | Faixa |
|---|---|---|
| Segunda estação até | 3 km | 500 m – 5 km |
| Bicicletar perto de você até | 3 km | 500 m – 5 km |
| Bicicletar perto da estação até | 600 m | 200 m – 1,5 km |
| Avisar antes do destino | 2 estações | 1 – 4 |
| Avisar pelo menos | 4 min | 1 – 10 min |
| "Ainda não cheguei" avisa de novo em | 2 min | 1 – 5 min |
| Perguntar antes de começar a viagem a partir de | 1 km | 500 m – 3 km |
| Esconder o aviso de descer a partir de | 1 km | 1 – 10 km |
| Somar a caminhada até a estação até | 3 km | 1 – 10 km |
| Considerar o GPS perdido depois de | 1 min | 30 s – 5 min |
| Contar o trem que saiu há até | 2 min | 0 – 10 min |
| Mostrar o metrô ou VLT atrasado de até | 10 min | 0 (não mostrar) – 20 min |
| Avisar quando o próximo demora | 1h30 | 0 (não avisar) – 3h, de 15 em 15 min |
| Encerrar a viagem sozinho depois de | 30 min | 10 – 60 min |
| Oferecer ir sentado pelo terminal até | 3 estações | 0 (não oferecer) – 5 |
| Atualizar sua posição (tela inicial) a cada | 10 s | 5 – 60 s |
| Segurar a posição mais certa por | 2 min | 30 s – 5 min |

**Espera longa (1.112):** na tela da estação, quando o metrô ou VLT seguinte só
passa 1h30 ou mais depois, o horário em "Próximas partidas" ganha, em vermelho,
"Depois deste, o próximo só às 11:45", e "Todos os horários" ganha um marcador
entre os dois ("⏳ 2h30 sem VLT"; apagado quando a espera já acabou). Nasceu de
um story de passageiro (23/11) com prints do app: a Linha Oeste fica até 2h30
sem VLT no meio do dia (Moura Brasil 09:15 → 11:45; Caucaia de 1h30 a 1h45).
Com 1h30, entram a Oeste e o VLT do Cariri no meio do dia; Sobral (63 min) não.
O cálculo é `longGaps`/`formatGap` em `data/Clock.kt` (teste em `LongGapTest`);
o limite é o ajuste `longGapMinutes`. A lite faz o mesmo (`esperasLongas` e
`ESPERA_LONGA` = 90 em `docs/horarios/dados.js`, limite fixo). Por enquanto, só na
tela da estação: não na tela inicial, no widget nem em Sua viagem.

**Avisar a hora de sair:** em qualquer estação, **tocar num horário** que ainda
não passou (nas próximas partidas ou em "Todos os horários") marca o aviso do
próprio app, sem janela nem botão (`LeaveToggle`, em `ui/LeaveReminder.kt`). Uma
confirmação curta aparece embaixo: "Aviso às 13:59 (15 min antes) para o metrô das
14:14." O horário ganha o sininho ("🔔 13:59" nas próximas partidas; o botão
destacado em "Todos os horários"), e **tocar de novo tira** o aviso ("Aviso das
13:59 tirado."). A antecedência fica nas **Configurações → Avisos** (5 a 45
min, padrão 15, `AppSettings.leaveBeforeMinutes`). No primeiro toque, o Android
pede a permissão de notificação, e o app explica uma vez só "Alarmes e lembretes".
Se a antecedência já passou para aquela partida, o app avisa que não dá ("Faltam
só 8 min para a partida"). No resultado de **"Para onde você vai?"**, o botão
**Avisar a hora de sair** funciona igual: marca, e vira "🔔 Aviso às 13:59 (toque
para tirar)". Até a 1.62 havia também uma janela, o alarme do relógio e a agenda,
que saíram para simplificar.

**Como o aviso funciona.** O app agenda o aviso
  ([`data/LeaveAlerts.kt`](app/src/main/java/io/github/giova/metroceara/data/LeaveAlerts.kt),
  `AlarmManager`). Na hora, [`trip/LeaveReceiver.kt`](app/src/main/java/io/github/giova/metroceara/trip/LeaveReceiver.kt)
  confere a grade do dia (domingo sem operação, linha que o Metrofor avisou que
  parou, horário que sumiu numa operação especial: vale o seguinte) e mostra,
  **mesmo com a tela bloqueada**, "Hora de sair: metrô das 12:14 · São Benedito,
  sentido Carlito Benevides. Se perder, o próximo é às 12:44", com a **contagem
  até a partida** ("parte em 24:40", atualizada pelo próprio Android) e os botões
  **Iniciar viagem** (com destino: abre o roteiro calculado) ou **Ver horários**,
  **Mais 5 min** e **Cancelar**. A notificação some 2 min depois da partida. Para
  chegar no minuto certo, o Android 14+ pede que a pessoa libere "Alarmes e
  lembretes" (`SCHEDULE_EXACT_ALARM`): a janela explica e leva à tela do
  Android; sem isso, o aviso pode atrasar alguns minutos. Pede também a
  permissão de notificação, se faltar. Os avisos voltam a ser marcados depois de
  reiniciar o celular, de atualizar o app e de liberar o horário exato, e um
  aviso já dado não se repete ao abrir o app.

A lite não consegue avisar sozinha (o navegador não deixa): ela baixa um evento de
agenda (`.ics`).

**Rotinas** (o trajeto do dia a dia): no resultado de "Para onde você vai?",
**"Repetir este trajeto (rotina)"** abre a tela da rotina (`ui/RoutinesScreen.kt`)
já preenchida: nome, de, para, dias (segunda a sexta por padrão), **Chegar até**
(a hora do roteiro, arredondada) ou **Sair a partir de**, e quanto tempo antes
avisar. Nos dias marcados, umas horas antes (nunca antes das 00:50, quando a
grade do dia já saiu), o app calcula o metrô do dia pela grade e pelo roteiro
(`RoutinePlanner`): "chegar até" pega o que sai mais tarde e ainda chega a
tempo. **Domingo sem operação não avisa; em feriado e operação especial vale a
grade do dia, e linha parada fica de fora.** O aviso é o mesmo de "Avisar pelo
app", com **Hoje não vou** no lugar de Cancelar. A tela **Suas rotinas** (com uma
linha "Rotinas: …" na tela inicial, quando há alguma) mostra cada
uma com a chave de ligar e o aviso já marcado ("Aviso marcado: sair às 11:44
para o metrô das 12:14").

A caminhada até a estação só entra no "Sair agora" quando a pessoa está a até o
limite de caminhada (Configurações, 3 km, separado do limite do aviso de descer): mais longe, ela está planejando, e
somar 2 h a pé deixaria o roteiro vazio.

O aviso de distância nunca fica maior que o limite em que o aviso de descer some
(mexer num ajusta o outro). "Restaurar padrões" volta tudo. Os parâmetros
técnicos do GPS (precisão mínima, raio de estação) continuam fixos em
`data/Trip.kt`, porque mexer neles exige entender o algoritmo.

Um ícone de **informação** no topo abre a tela **Sobre**: o aviso de que o app
não é oficial, de onde vêm os dados, a licença, o **endereço do projeto** por
extenso (toque abre; botão "Copiar link"), a seção **"Versão lite, para
qualquer celular"** (para quem tem iPhone ou não quer instalar: o que ela faz,
que só o aviso da hora de descer é exclusivo do app, o endereço e os botões "Abrir a
versão lite" e "Copiar link"), um botão **"Divulgar o app"** que
abre o compartilhamento do Android (WhatsApp etc.) com uma mensagem pronta e o
link da [versão lite](https://metrocearahorarios.com.br/horarios/),
um **QR code** para outra pessoa abrir o app apontando a câmera para a tela
(`res/drawable-nodpi/qr_passar.png`, sempre sobre fundo branco: Play Store no
Android, lite no iPhone; ver [Boca a boca](#boca-a-boca-origem-nos-links-passar-o-app-e-convite-para-avaliar-1115)). **Não há
pedido de doação dentro do app**: a Play Store restringe pedir dinheiro fora do
sistema de pagamento dela, então o Pix fica só na página do app e na versão
lite.

## Horários do dia

O GTFS do Metrofor é gerado a cada requisição e, pelo que observamos, traz a
**grade do dia em que é baixado**, embora o `calendar.txt` diga que vale todos
os dias:

| Baixado em | Linha Sul |
|---|---|
| quinta, 24/09 | 5h30 – 23h18, 53 viagens por sentido (dia útil) |
| sábado, 03/10 | 5h30 – 17h08, 37 viagens por sentido |
| domingo, 04/10 (eleição) | 7h30 – 18h10 (operação especial) |

Por isso o app baixa a grade **sempre que é aberto ou volta para a frente**. Da
1.76 à 1.156 ele baixava direto do Metrofor
(`https://info.metrofor.ce.gov.br/gtfs_file`, em `data/ScheduleStore.kt`); **desde a
1.157 baixa primeiro da cópia no GitHub**, e o Metrofor fica como segundo servidor
(ver "Ordem dos servidores", abaixo). Direto do Metrofor, sem comparar com a guardada: são
~30 KB, e qualquer mudança chega na abertura seguinte. A grade muda também
**durante o dia**: em 04/11 o Metrofor publicou seis versões da Linha Sul até as
12h27 (40–50 viagens deslocadas de −2 a +10 min de manhã; às 10h17, 39 viagens
adiadas ~6 min, desfeito às 12h27). Baixando direto, o app vê cada versão na
hora; pelo espelho, só quando a tarefa rodava. Em 18/12, entre 07:42 e 07:44, a
Linha Sul passou a sair 5 min mais tarde (07:54 → 07:59 em Carlito Benevides).
A **tela da estação já aberta relê os horários** quando chega uma grade nova:
até a 1.149 ela seguia com os antigos até a pessoa sair da estação (a tela
inicial já relia); corrigido na 1.150. Antes das **00:40** o app não
baixa: o feed não diz de que dia é e o Metrofor pode ainda servir a de ontem.
Nesse intervalo, sem a grade de hoje, a tela diz "O Metrofor publica os
horários de hoje depois da meia-noite e quarenta. Até lá, o app mostra os que
já tem." (em cinza, e não "Conecte-se à internet"); com o app aberto, ele
baixa sozinho às 00:40. Num **domingo sem operação anunciada** o app não baixa a do
dia, que é cópia da de dia útil e não mostraria nada: só confere as previsões de segunda e
de sábado.
Não há reserva no espelho: se o Metrofor falhar, o app fica com a última grade
guardada do mesmo tipo de dia, e o banco do APK é o último recurso. Se o
Metrofor responde mas recusa (21/12/2026: "403 Proibido" para tudo que não era
navegador, app incluído), a tela com a grade do APK diz "O Metrofor não liberou os de
hoje agora; o app tenta de novo sempre que você abre." em vez de "Conecte-se à
internet", que culparia a conexão da pessoa (`HttpRefused` em `ScheduleStore.kt`).
**Reserva pelo GitHub (1.155, 21/12/2026)**, como um DNS secundário: três tentativas
no Metrofor, com 3 s e 10 s entre elas ("Tentando de novo (2 de 3)…" na tela) e, se
nenhuma der, a cópia do ramo `dados` (`indice.json` → o zip do tipo de dia), só se
for de hoje e mais nova que a grade guardada (`mirrorIsBetter`). Sem internet não
repete nem busca a cópia. Com a cópia, a tela dizia a frase inteira: "Horários de hoje,
cópia das 11:25. O Metrofor não liberou agora…" ou, quando a tarefa sabia,
"…não libera os horários desde 21/12 às 09:00" (`saude.grade` no `indice.json`, gravado
só quando a tarefa baixa do Metrofor; cópia feita à mão não conta). Desde 22/12/2026
(app a partir da 1.159) é só "Horários de hoje, atualizados às 11:25.", sem falar do
Metrofor nem de cópia, e só aparece com `mostrar_situacao` ligado.

**Ordem dos servidores (22/12/2026, app a partir da 1.157):** o app baixa a grade
**primeiro da cópia do GitHub**, e só a tarefa `dados-web.yml` vai ao Metrofor. Decisão
do dono, para desafogar o servidor do Metrofor (um pedido por abertura de cada celular
vira seis por dia) e para não depender dele no dia a dia. Tudo no `regras.json` ›
`download_grade`, mudando sem versão nova:
- `ordem`: `["github", "metrofor"]` (padrão), `["metrofor", "github"]` ou só um deles.
  O primeiro é o **primário**: 3 tentativas, com as esperas de `esperas_seg` (padrão
  `[3, 5]`: 3 s e 5 s; até 5 esperas de 1 a 30 s). Os outros, **uma tentativa só**.
  A cópia vale se for de hoje, de qualquer hora (`syncFromMirror`); sem a de hoje,
  passa ao próximo. Sem internet, não passa ao próximo (falharia igual).
- `copias`: os horários em que a tarefa vai ao Metrofor (hora de Fortaleza). De 22 a 23/12/2026
  eram 00:45, 06:00, 08:00, 11:00, 14:00 e 18:00; desde 23/12, a pedido dele, **só 05:00**: a
  grade base do dia já está lá antes dos ajustes da manhã, e o gerador cobre o resto. A tarefa
  vai ao Metrofor só no primeiro disparo depois de cada
  um (`vez_da_copia`, que conta a tentativa em `saude.grade_tentativa`, para um
  Metrofor recusando não virar um pedido a cada disparo). A 2ª e a 3ª máquina da
  mesma rodada insistem (`GRADE_INSISTIR`). Nos outros disparos o script sai com
  **76** e a tarefa publica só avisos, notícias e Bicicletar, com o commit "Avisos
  de … (sem ir ao Metrofor: fora dos horários de cópia)". Sem `copias`, toda
  rodada vai ao Metrofor, como antes.
- **Verde não é "baixou do Metrofor"** (22/12/2026): cada rodada traz no topo um aviso
  "Grade: Baixada do Metrofor agora.", "O Metrofor recusou ou não respondeu…" ou "Não foi
  ao Metrofor (fora dos horários de cópia ou antes das 00:40)…"; nesta última, o passo
  "Grade do Metrofor" aparece pulado (cinza). Quando o Metrofor volta a entregar depois de
  mais de um dia sem a grade (`avisar_se_voltou`, pela `saude.grade`), a tarefa abre a issue
  "🎉 VOLTOU! O Metrofor liberou a grade de novo!" (pedido dele: "um e-mail bem empolgado"),
  com quantos dias durou, a lista do que fazer depois (religar o cron-job.org, decidir
  `mostrar_situacao` e `copias`, agradecer ao Metrofor) e a menção ao dono, para o e-mail
  chegar mesmo sem acompanhar o repositório.
- A cópia que a tarefa leu do Metrofor naquela hora (`saude.grade` ≥ `atualizado`,
  `ScheduleSource.relayed`) aparece como grade do Metrofor ("Horários de hoje,
  baixados do Metrofor em…" e, em Fonte, "lido pela cópia do app no GitHub às…").
  A feita à mão diz só "Horários de hoje, atualizados às…" (a partir da 1.159). Testado no emulador com o 403 real nas três ordens: GitHub primeiro (~4 s),
  Metrofor primeiro (3 tentativas e a cópia em ~17 s) e só GitHub, com e sem internet.
  Os apps até a 1.156 seguem como antes: Metrofor primeiro e a cópia como reserva.

**Linha parada hoje** (25/12/2026, app a partir da 1.161 e lite): com o aviso do Metrofor dizendo
que a linha não circula hoje (Natal, Ano-Novo, sábados sem VLT em Sobral e no Cariri), a tela
inicial e a da estação não mostram nenhum horário de hoje, como no domingo sem operação. No aviso,
dizem quando a linha volta: "Volta amanhã, a partir das 05:30", "Volta na segunda (28/12), a partir
das 05:47" ou, sem grade prevista para o dia, só "Volta amanhã". A volta é o primeiro dia, nos
próximos 7, em que a linha roda: pula domingo sem operação e outros dias parados; dia de operação
especial diz "com horário especial: veja o aviso do Metrofor". No app, `ScheduleRepository.stopReturn`
e `StopReturn`; na lite, `fraseDaVolta`. Antes, a tela dizia "sai em 5h26", com a grade comum, logo
abaixo do aviso de que a linha não circula.

**Amanhã com a linha parada** (25/12/2026, app a partir da 1.162 e lite): o fim do dia ("Último de
hoje…") dizia "amanhã o horário é especial e só sai depois da meia-noite" diante de qualquer aviso
do dia seguinte, até no Natal. Agora, com a linha parada amanhã (ou na segunda, quando amanhã é
domingo): "Último de hoje: 18:43 · amanhã não circula · volta no sábado (26/12)". Aviso que mantém a
grade comum nas linhas que rodam (`grade_comum`, escala 5x2) não é horário especial: o app e a lite
preveem amanhã com a grade de sempre. No app, `DayEnd.nextStopped` e `ScheduleStore.commonGrade`; na
lite, `fimDoDia` e `proximoEspecial`.

**Linha fora da grade do dia** (25/12/2026, app): o VLT Aeroporto não roda aos sábados (a grade de
sábado do Metrofor não traz nenhuma viagem dele), e a estação dizia "Sem mais partidas hoje neste
sentido". Agora diz "Esta linha não opera hoje. Volta na segunda (28/12), a partir das 07:15", na
estação e na tela inicial; na sexta à noite, "amanhã não circula · volta na segunda". Achado na
simulação de dois meses (`tools/emulador/simular_dias.py`). No código, `ScheduleRepository.offToday`
e `stopReturnText(…, announced = false)`.

**Tipo de dia nunca baixado** (25/12/2026, app): num celular recém-instalado, a primeira cópia do
GitHub traz também a última grade de dia útil e de sábado que faltam (`ScheduleStore.seedMissing`),
com a data delas. Antes, num sábado sem a grade do dia, o app usava a de dia útil do APK (o VLT
Aeroporto aparecia com horários num sábado) e não sabia prever amanhã. A grade de um dia com aviso que
manteve a grade comum (escala 5x2) também serve de previsão.

**Planejar para o próximo dia com metrô** (25/12/2026, app e lite): em "Planeje sua viagem", a
estação de uma linha parada hoje (Natal) ou fora da grade do dia (VLT Aeroporto no sábado) também se
escolhe. O resultado abre direto no próximo dia com metrô para aquela viagem: o botão mostra "Amanhã,
sáb 26/12" ou, mais adiante, "Seg 28/12". O dia vem dos avisos do Metrofor (`regras.json` >
`operacoes`): pula domingo sem operação e dia em que o aviso para uma das linhas; dia de horário
especial só mostra o aviso. Os horários são da grade comum daquele tipo de dia. Para dois dias ou
mais à frente, só o roteiro, sem o aviso da hora de sair e sem "Avisar alguém". No app,
`ScheduleRepository.nextServiceDay` e `NextDay`; a lista de destinos usa as estações e integrações do
banco do APK para a linha que a grade de hoje não traz. Na lite, `diaDeAmanha(t, linhas)`; a lite
ainda não mostra o VLT Aeroporto aos sábados (a grade dela vem sem a linha).

**Gerador de grade, etapa 1: modo sombra** (23/12/2026). A grade do Metrofor é feita de poucos
planos que se repetem (dia útil, sábado e moldes de feriado, domingo de ENEM, sábado de ENEM e
eleição), e cada sentido tem um tempo fixo entre as estações. [`tools/gerador.py`](tools/gerador.py)
monta a grade de qualquer dia sem baixar nada:
1. escolhe o tipo do dia pela notícia (`regras.json` › `operacoes`), pelo calendário
   (`regras.json` › `calendario`: feriados fixos, vésperas, Natal e Ano-Novo, mais os móveis que
   a tarefa `feriados.yml` põe lá todo ano) ou pelo dia da semana;
2. corta pelos horários anunciados e tira as linhas paradas;
3. nos dias especiais, usa o molde; a linha que no molde era recorte da grade normal é refeita
   do plano atual, viagem a viagem;
4. aos sábados, Nordeste, Oeste e Sobral vêm do plano de dia útil, que é igual.

[`tools/arquivo_grade.py`](tools/arquivo_grade.py) roda na tarefa depois do `build_web_data.py`
e guarda no ramo **`arquivo`**, que o app e a lite nunca baixam: `planos.json`, a grade gerada de
hoje e dos próximos 7 dias (`geradas/`, com o porquê), a primeira grade real do dia quando houver
(`reais/`) e o acerto de cada dia (`comparacao.jsonl`). Cada grade real nova também ensina: num dia
comum, se a base mudou, o plano é atualizado; num dia especial, ela vira o molde daquele tipo.
Nada é publicado para os usuários (`regras.json` › `gerador`: `ligado`, `publicar: false`).

O teste com o histórico (21/10 a 22/12) e o relatório completo estão no KB ("Padrões da grade"):
- dia útil: 99,3% das viagens exatas;
- sábado: 94,4%;
- dias especiais com molde: de 96% a 100%;
- sem baixar nada por dois meses: ~97%;
- véspera de 24/12: igual ao quadro publicado pelo Metrofor em 214 de 215 partidas.

**Etapa 2, pronta e desligada** (23/12/2026): [`tools/publicar_gerada.py`](tools/publicar_gerada.py)
roda antes de "Publicar se mudou" e, se o dia não tem grade real (do Metrofor ou cópia manual,
que sempre ganham), publica a grade montada no ramo `dados`, no mesmo formato. O zip sai de
`gerador.gtfs_zip`: os arquivos fixos (agência, linhas, estações, calendário) vêm da última grade
real, e cada viagem copia o letreiro e as estações de uma viagem real do mesmo destino. O
`build_web_data.py` recebe a montada com `GRADE_GERADA` e marca `"gerada": true` no `indice.json`,
sem registrar mudança na grade. Uma linha parada continua no arquivo, como o Metrofor faz, porque o
aviso é que diz "parada hoje"; sem ela, a linha sumiria das telas. Domingo comum, Natal e
Ano-Novo não publicam nada. A montada só é republicada se mudar, e o commit sai como "Horários
de … montados pelo gerador". Na lite, "De onde vem cada informação" diz "Montados a partir do último
quadro oficial do Metrofor e dos avisos dele"; no app, o mesmo a partir da 1.160
(`ScheduleSource.generated`). Para ligar: `regras.json` › `gerador` › `publicar: true`.
`DADOS_AGORA` (só em teste) simula a data nos três scripts.
Ensaio de 24/12, com a data simulada: idêntico ao quadro publicado pelo Metrofor (Sul até 18:48, Oeste até 18:15,
Cariri até 18:07, Aeroporto até 16:45, Sobral até 17:57; Nordeste até 18:40, como na notícia
corrigida); as tabelas fixas passaram pelo `build_db.py` (o mesmo importador do app) iguais às
da grade real.

**Situação dos horários desligável** (22/12/2026): `regras.json` › `download_grade` ›
`mostrar_situacao`. Com `false`, o app (a partir da 1.159) não mostra de quando e de onde
são os horários, nem na tela inicial (a data do último download, "cópia das…", "vieram
com o app", "Hoje tem operação especial e os horários do dia ainda não chegaram") nem no
fim da tela da estação; a lite apaga a linha `#status` e o aviso de cópia velha
(`situacaoVisivel` em `dados.js`, evento `situacao` para o `copia.js`). As notícias do
Metrofor continuam, e "De onde vem cada informação" segue com a origem e a hora.
Desligado pelo dono enquanto o Metrofor recusa sem previsão de volta: aviso de grade velha
sem perspectiva de grade nova só assusta. `true` (ou sem o campo) volta como antes, sem
versão nova.

**Identificador nos pedidos ao Metrofor** (22/12/2026): os scripts (GTFS, notícias,
páginas oficiais, Bicicletar) se identificam como `metro-ceara-horarios/1.0 (app nao
oficial; +https://metrocearahorarios.com.br)`, definido num lugar só,
[`tools/agente.py`](tools/agente.py). Antes, as notícias e as páginas iam como
`Mozilla/5.0 (metro-ceara-horarios)`, que começava como navegador. O app manda o mesmo
(`ScheduleStore.USER_AGENT`, na grade, no regras.json e nos passatempos) a partir da
versão seguinte à 1.157; até ela, `metro-ceara-horarios/1.0`.

**Endereço da grade configurável** (21/12/2026, lido pelo app a partir da 1.156): o
bloco `download_grade` › `enderecos` do `regras.json` diz de onde baixar a grade, na
ordem; com mais de um, as três tentativas alternam entre eles. Só vale `https` num
domínio do governo do Ceará (`ce.gov.br` e subdomínios), sem usuário na URL; o resto é
ignorado e, sem nenhum válido, vale o endereço do código (`FEED_URL`). O app
(`Regras.feedUrls`, `ScheduleStore.feedUrls`), a tarefa do GitHub e o verificador
semanal (`build_db.feed_urls`) leem o mesmo bloco. Mudar o endereço é editar o
`regras.json` da `main`: a rodada seguinte da tarefa publica, e o app pega na próxima
abertura, sem versão nova. Testado no emulador trocando o arquivo guardado pelo app.

**Cópia feita à mão** (21/12/2026, com o Metrofor recusando robôs e o navegador
conseguindo): baixe o arquivo pelo navegador em `info.metrofor.ce.gov.br/gtfs_file` e
publique no ramo `dados` com `python3 tools/build_web_data.py <pasta com o ramo dados>
<arquivo.zip>`; depois troque, no `indice.json`, o `atualizado` gerado pela hora real
do download (a lite e o app mostram essa hora) e marque a linha nova de `mudancas.jsonl`
com `"manual": true`. Com um arquivo local, a tarefa não grava `saude.grade`. Foi assim
às 11:25 de 21/12 (commit "Horários de 2026-12-21 (baixados à mão…)" no ramo `dados`). O banco é
montado com o mesmo resultado de `tools/build_db.py` (`data/GtfsImporter.kt`,
uma tradução direta do script, que gera tabelas idênticas para o mesmo feed), e
o app guarda a última grade de cada tipo de dia (dia útil, sábado e domingo) com
a data do download. Um download cortado (app fechado no meio) é refeito na
próxima abertura. De onde vêm os horários ("Horários
de hoje, baixados do Metrofor em 28/11 às 02:42.") fica em **Fonte ›**, na tela
da estação. No topo da tela inicial (1.123), a **data e a hora do último
download** aparecem só quando ele foi há **mais de uma hora** (o app não
conseguiu baixar ao abrir): um ícone de atualização com "28/11 às 13:10", em
cinza, sem frase, para não se misturar às notícias do Metrofor logo acima (o
TalkBack lê a frase inteira); a conta é refeita com o app aberto. Como **aviso
em vermelho**, com o texto inteiro, a linha aparece sempre que importa: a grade
do APK, ou dia com operação especial anunciada sem a grade do dia ("Hoje tem
operação especial e os horários do dia ainda não chegaram. Veja a notícia do
Metrofor. Última atualização com o Metrofor: 27/11 às 22:10."). A lite tem
um aviso próprio, porque lê o espelho, renovado de hora em hora (e pela reserva do GitHub): com a cópia de
hoje feita há **mais de 75 min** (35 até 21/12, quando o cron passou a de hora em hora; uma rodada falhou, ou o celular está
sem internet), ela mostra no topo "Horários conferidos às 07:34. O Metrofor pode
ter mudado depois." (`docs/horarios/copia.js`). Cópia de outro dia fica de fora.
Com a página aberta, ou ao voltar a ela, a lite busca os horários de novo quando a cópia
tem mais de 15 min (`reler` em `app.js`, no máximo uma vez a cada 5 min); até 18/12/2026
ela só buscava ao carregar, e uma aba deixada aberta ficava com a grade velha.

A **versão lite** não consegue baixar do Metrofor (o site não libera acesso de
outras páginas) e lê o **espelho**: a tarefa do GitHub
([`dados-web.yml`](.github/workflows/dados-web.yml)) baixa o feed e guarda, no
ramo `dados`, o zip original e o JSON de cada tipo de dia, com o `indice.json`
dizendo a data, o tamanho e a hora de cada um. Ela roda de madrugada (00:47,
01:17, 01:47, 02:47 e 04:17 de Fortaleza, porque o Metrofor publica a grade do
dia logo depois da meia-noite e o GitHub chega a atrasar ~5 h), às 10:00, 15:00
e 20:00 e, desde 04/11, a cada 30 min das 05:17 às 23:47, para a lite
acompanhar as mudanças do dia. Um agendador externo
(cron-job.org) dispara a tarefa pela API do GitHub, sem atraso: a cada 15 min de
18/12 a 21/12/2026 e, **desde 21/12, de hora em hora** (decisão do dono do projeto). Na
tarde de 21/12 ele **pausou** o agendamento por causa do 403 do Metrofor: até reativar,
só o agendamento do GitHub dispara, e cada rodada sem a grade fica vermelha e manda o
e-mail de falha (a 3ª máquina falha de propósito no passo "Grade do Metrofor"). Entre 00:00 e 00:40 a rodada atualiza
as regras e as notícias, mas não mexe na grade (`cedo_demais`); o agendamento
do GitHub fica como reserva. Se só a grade falhar (21/12: o Metrofor respondeu 403
por horas), a rodada mantém a grade anterior e publica mesmo assim os avisos de
operação especial e as notícias; o passo "Grade do Metrofor" falha para a próxima
máquina tentar a grade. O download do feed tenta três vezes (espera 10 s e
depois 30 s), porque o site do Metrofor às vezes não responde. Se nenhuma der
certo, a rodada se repete em outra máquina do GitHub, até três no total: desde
10/12 algumas máquinas não conseguem conexão com o Metrofor, e insistir na mesma
quase nunca resolve. O e-mail de falha só sai se as três falharem. Para testar a
troca de máquina: Run workflow com "simular_falha". A lite mostra a origem dos horários no rodapé.

**Registro das mudanças de horário** (18/12/2026, só para estudo: não aparece no app
nem na lite). O Metrofor não avisa quando muda a grade, e o feed não tem ETag nem data.
Por isso, a mesma tarefa compara cada grade com a anterior e anota o que mudou em
`mudancas.jsonl`, no ramo `dados`: entre quais leituras, em que linha e sentido, quantas
viagens e quantos minutos ([`tools/mudancas.py`](tools/mudancas.py)). Se uma rodada falhar,
a seguinte pega a mudança, com um intervalo maior; o que muda e volta entre duas leituras
não aparece. O que veio antes foi refeito pelo histórico do ramo (`--historico`), desde
outubro. Para ver o resumo: `python3 tools/mudancas.py`; para testar: `--teste`. Com a
grade igual à da leitura anterior, o zip guardado também fica o mesmo. Dia de operação
especial só é comparado com ele mesmo. A exceção são os dias com `"grade_comum": true` em
`operacoes` (os sábados só sem VLT em Sobral e no Cariri): esses contam como um sábado
comum, e o primeiro sábado sem aviso também se compara com eles.

Detalhes que valem saber:

- **Certificado.** Em out/2026 o certificado de `*.metrofor.ce.gov.br` vinha
  com a cadeia incompleta, e por isso o app passou um tempo baixando só do
  espelho. Em 04/11 o de `info.metrofor.ce.gov.br` estava correto (Let's
  Encrypt, cadeia até a ISRG Root X1), e o app voltou a baixar de lá com a
  verificação normal do Android, sem aceitar certificado inválido. A ISRG Root
  X1 só existe no Android a partir do 7.1.1; como o app aceita o 7.0, ela vai
  junto (`res/raw/isrg_root_x1.pem`), valendo só para esse domínio
  (`res/xml/network_security_config.xml`). Se o certificado voltar a falhar, o
  app segue com a última grade guardada (`sync_fail` no registro de testes). A
  tarefa do espelho desliga a verificação (são dados públicos).
- **Nada de trava por "grade menor".** Como a grade muda de verdade de um dia
  para outro, o app só recusa um feed que não dá para ler ou que não tem linhas
  nem estações. Zero viagens é aceito: num domingo comum pode ser exatamente a
  verdade.
- **Domingo.** O aviso de domingo ("não circulam") aparece a não ser
  que o Metrofor tenha anunciado operação especial para o dia (veja
  **Operação especial**, abaixo). A grade do dia não serve de sinal: num domingo
  comum (18/10/2026) o feed trouxe a grade de dia útil inteira, e no da eleição
  (25/10) uma grade própria. Por isso, num domingo **sem operação anunciada**,
  **nenhum horário aparece** (`isSundayWithoutService`, em `data/Clock.kt`):
  hora na tela dá a impressão de que hoje tem metrô, e a pessoa vai à estação
  à toa. A tela inicial é outra (ver
  [Dia sem metrô e "A semana"](#dia-sem-metrô-e-a-semana-27122026)): na semana, a hora
  vem sempre ao lado do nome do dia. Widget, tela da estação e roteiro mostram só "Hoje é
  domingo: metrô e VLT não circulam. Voltam segunda, a partir das 05:30." (sem
  a grade de segunda conhecida, "Só há operação aos domingos quando o Metrofor
  anuncia"). Linha anunciada como parada na segunda e segunda com operação
  especial têm aviso próprio (`ScheduleRepository.mondayReturn`; na lite e no
  site, `voltaDaSegunda`). Saem as próximas partidas, os horários de segunda, o próximo da
  integração, o roteiro e o modo viagem; a tela da estação traz também a
  notícia de amanhã (feriado na segunda). Até a v1.79 a tela mostrava os
  horários de segunda. A lite e a página da estação no site fazem o mesmo.
- **Depois da última viagem do dia**, as partidas de "amanhã" vêm da grade do
  tipo de dia de amanhã, e não da de hoje repetida: num domingo de eleição,
  segunda mostra a grade de dia útil. Se amanhã for sábado e essa grade nunca
  tiver sido baixada, o app não inventa horário. A previsão usa a última grade
  de um **dia comum** do mesmo tipo: a de um feriado não serve (a de Finados
  virou a previsão da terça seguinte). Por isso, a cada grade de dia comum
  baixada, o app guarda uma cópia à parte (`normal_<tipo>.db`). Desde a 1.166 a
  previsão usa primeiro essa cópia, que o app confere a cada abertura com a última
  grade comum do espelho. A lite usa a
  última comum do espelho (`normais` no índice).
  **Se amanhã tiver operação especial anunciada**, o app não prevê: a grade
  desse dia só sai depois da meia-noite, e o fim do dia diz "amanhã o horário é
  especial e só sai depois da meia-noite" (o widget, "Amanhã: horário
  especial"). A lite faz o mesmo. **Se amanhã for domingo**, a
  lista não mostra horários de amanhã (metrô e VLT normalmente não circulam,
  embora o GTFS diga que sim).
- **Operação especial (feriado, domingo, ENEM, eleição).** O Metrofor publica
  uma notícia para todo dia com horário diferente do normal, e é ela que
  aparece, abaixo da linha "Horários de hoje…": "**Metrofor, hoje:** Eleições
  2026: Veja os horários do metrô e VLTs em operação gratuita de 2º turno ›" (e
  "**Metrofor, amanhã:**" na véspera). Tocar (no app e na lite) abre o dia em
  [Feriados e dias especiais](#feriados-e-dias-especiais), onde estão cada linha e o
  link da notícia. Num dia
  sem operação anunciada não aparece nada: notícias sem relação com o horário
  (campanhas, obras, balanços) ficam de fora. A tela da estação também mostra a
  do dia, e numa linha que a notícia diz que não circula ("Não haverá operação
  no VLT de Sobral e no VLT do Cariri") aparece "O Metrofor avisou que esta
  linha não circula hoje.", sem o aviso de bike. As partidas continuam visíveis.

  A tarefa do espelho lê as notícias dos últimos 45 dias pela API do site
  ([`tools/operacoes.py`](tools/operacoes.py)) e publica em `operacoes` do
  `regras.json`: por data, a manchete, o link, se o horário segue normal e as
  linhas paradas. **Uma notícia vira um aviso só** (21/12/2026): app e lite juntam os
  dias de mesmo título, e a notícia de Natal saía duas vezes (24 e 31 com horário, 25 e
  1º com a manchete). Agora o dia sem nenhuma linha diz "Sem metrô e VLT." e, se a mesma
  notícia ainda tiver textos diferentes, eles viram um só: "Em 24/12 e 31/12, tem metrô
  e VLT, das 05:27 às 18:48 (varia por linha). Em 25/12 e 1/1, sem metrô e VLT."
  (`um_aviso_por_noticia`). **Quando a notícia traz a tabela de horários** ("Linha Sul:
  10h30 às 19h10", "VLT de Sobral – Linha Norte: 10h30 às 19h33"), o leitor
  guarda a primeira e a última hora de cada linha em `horarios` e troca a
  manchete por um aviso que responde se vai ter metrô: "**Metrofor, amanhã:**
  Tem metrô e VLT de graça, das 10:30 às 19:33 (varia por linha), na operação
  do Enem." (com "menos VLT de Sobral e VLT do Cariri" quando alguma linha
  para). Como vem no `regras.json`, chega também a versões antigas do app. O leitor pega só títulos de operação ("horários especiais",
  "operação especial", "funcionamento normal", "não altera horários", "terá
  metrô e VLT"; ou a abertura "terão operação/horários/viagens especiais" com a
  data), deixa de
  fora mudança que vale dali em diante ("novos horários", "passa a operar",
  "volta a operar") e tira as datas de "(21/4)", "19 de março", "sexta-feira
  (7)" ou "Quarta-feira de Cinzas (18)", conferindo o dia da semana. Separa o
  que cada data diz: na Semana Santa de 2024, "na quinta-feira, todas as linhas
  funcionam normalmente" não vira aviso, e só a sexta fica especial. Também
  entende as tabelas do Carnaval ("SOBRAL E REGIÃO DO CARIRI / Terça - 13/2/2024
  Não haverá operação"). Quando duas notícias falam do mesmo dia, vale a que
  trata dele (o feriado de 15/11/2025, e não a do ENEM, que só cita a véspera),
  e as linhas paradas das duas se somam. **Conferido com todas as 1.168
  notícias do site (2008–2026):** desde 2022, as 72 notícias de operação caem
  nas 116 datas certas, incluindo os sábados de encerramento antecipado, como
  as vésperas do ENEM e os dois sábados da eleição de 2026. É conservador: sem
  data clara, a notícia fica de fora. Em 14/11/2026, depois que a notícia do 2º
  domingo do Enem escapou, uma busca nas notícias de 2019 a 2025 achou as
  manchetes que escapavam ("Metrô e VLT terão catracas livres no próximo
  domingo (6/10)", a eleição de 2024; "Confira a programação do Metrô e VLTs
  durante o feriadão", a Páscoa de 2025; "Não haverá operação de trens…",
  "Feriado de São José", "horário diferenciado", "Veja como será operação…",
  "Operação de São João", "madrugadas"): 19 datas a mais desde 2020, todas
  conferidas no texto, e nenhuma das antigas mudou. "Suspenso" ficou de fora (as
  suspensões da pandemia vêm como intervalo de datas). Uma data posta à mão em `operacoes` do
  `regras.json` ganha da tirada das notícias.

  O `noticias.json` do espelho, com as 5 últimas notícias sem filtro, continua
  sendo publicado para quem ainda tem o app até a versão 1.45.

  **Todas as notícias (opcional, desde a 1.122).** O padrão continua sendo só a
  notícia que muda o horário. Quem quiser escolhe **Todas as notícias**: no app,
  em Configurações → Notícias do Metrofor; na lite, em Mais → Notícias
  do Metrofor (guardado no navegador, em `config.noticias`). Com essa opção, a
  tela inicial mostra também as outras notícias do site dos últimos 7 dias, até
  3, da mais nova para a mais antiga: "Metrofor, 26/11: manchete ›", e o toque
  abre a notícia. A notícia que já é aviso de operação especial não aparece duas
  vezes (mesmo link). As manchetes chegam no próprio `regras.json` publicado
  (`noticias`, as mesmas 5 do `noticias.json`; se o site falhar, ficam as da
  publicação anterior), então o app não faz nenhuma conexão nova e nunca vai
  direto ao site do Metrofor. O app usa `Regras.recentNews` (testes em
  `RecentNewsTest`), `MetroforNewsList` e `AppSettings.allNews`. A lite usa
  `noticiasRecentes` ([`docs/horarios/dados.js`](docs/horarios/dados.js)) e
  `noticiasMetrofor`/`telaNoticias` ([`docs/horarios/app.js`](docs/horarios/app.js)).
- **Sem mais partidas hoje**, além da frase, aparece o último horário de hoje e
  o primeiro do próximo dia com metrô — amanhã, ou a segunda quando amanhã é
  domingo: "Último de hoje: 17:12 · primeiro de segunda: 05:44 (domingo, só em
  operação especial)" (tela inicial,
  em cada sentido, e tela da estação; `ScheduleRepository.dayEnd`). A versão
  lite faz igual. **Se amanhã for domingo com operação anunciada** (ENEM,
  eleição) e a linha rodar, o domingo vem antes da segunda, com o horário
  aproximado da linha tirado da notícia: "Último de hoje: 17:08 · amanhã
  (domingo): das 10:30 às 19:10, aproximado · segunda: 05:30" (sem a tabela na
  notícia, "amanhã (domingo) tem operação especial; o horário sai depois da
  meia-noite"). O widget mostra "Amanhã (domingo): 10:30 às 19:10".
- **Download ruim nunca substitui a grade boa.** A grade nova é montada num
  arquivo temporário e só entra no lugar da atual se passar por três checagens:
  o tamanho recebido bate com o anunciado pelo servidor e com o do índice
  (conexão que cai no meio pode entregar menos bytes sem erro); o zip está completo (o índice no fim do
  arquivo existe e promete o mesmo número de arquivos que foram lidos); e o
  banco montado tem linhas e viagens. Qualquer falha mantém a cópia que já
  existe, e o app tenta de novo depois.
- **Banco corrompido não derruba o app.** Antes de abrir um banco, o app confere
  se ele tem tamanho e as tabelas de horário. Uma cópia ruim do banco do APK é
  refeita a partir do APK; uma grade baixada ruim é descartada, e o app usa a do
  APK até baixar de novo. (Já vimos, no emulador, a cópia do APK ficar com 0
  bytes e o app fechar ao abrir — sem descobrir como se formou.)
- **Bicicletar** não vem do GTFS: as estações são copiadas do banco do APK.
- **Gere o banco do APK num dia útil.** Rodar `tools/build_db.py` num sábado ou
  domingo embarcaria a grade daquele dia como reserva para todos os dias.

## Como os dados chegam aqui

O Metrofor publica um feed [GTFS](https://gtfs.org) em
`https://info.metrofor.ce.gov.br/gtfs_file` (linkado na
[página oficial de GTFS](https://www.ce.gov.br/metrofor/gtfs/)), gerado a partir
do sistema INFO-Metrofor e sob licença Creative Commons Attribution.

Os números do Metrofor que explicam as escolhas do app (demanda por estação e
por hora, pesquisa origem-destino, pontualidade por linha, cores do mapa
oficial, bilhetagem) estão em [DADOS-DO-METROFOR.md](DADOS-DO-METROFOR.md),
com a fonte de cada um.

`tools/build_db.py` baixa esse feed e o converte num SQLite achatado para a
consulta que o app faz o tempo todo — *"quais as próximas partidas nesta
estação, nesta linha, neste sentido?"*:

```bash
python3 tools/build_db.py            # baixa o feed mais recente
python3 tools/build_db.py feed.zip   # ou usa um zip local
```

A saída é `app/src/main/assets/metrofor.db` (~200 KB), com 7 linhas,
64 estações e 3.877 partidas. É a reserva que vai no APK; no dia a dia o app
usa a grade que ele mesmo baixa.

Junto do banco o script grava `metrofor.db.version`, com o carimbo de geração.
O app lê esse arquivo minúsculo direto dos assets a cada arranque e só reinstala
o banco quando o carimbo muda — então basta rodar o gerador e recompilar, sem
precisar mexer no `versionCode`.

O script também normaliza a capitalização, porque o feed vem todo em Title Case
(`Vlt Sobral`, `Chico Da Silva`, `Cohab Iii`).

## Mantendo os dados atualizados

### Vigia dos dados

A rodada de dados foi feita para não quebrar: se uma fonte falha, fica o dado
anterior e o app segue. O preço é que a falha não aparece. Por isso, uma vez por
dia, a tarefa [`vigia.yml`](.github/workflows/vigia.yml) roda o
[`tools/vigia.py`](tools/vigia.py), que confere o que foi publicado no ramo
`dados` e abre uma issue com o rótulo `vigia`, atribuída ao dono do repositório,
só no que precisa de gente:

| Alerta | Quando dispara |
|---|---|
| Grade parada | mais de 24 h sem grade válida |
| Fonte sem leitura | notícias, operações e regras de bike há 3 dias; Bicicletar há 7 |
| Silêncio nas notícias | mais de 60 dias sem notícia nova (o site pode ter mudado) |
| Notícia nova | **toda** notícia do Metrofor dos últimos 10 dias, uma issue cada, com o que o leitor de operação entendeu: "(entendi)" lista os dias, o aviso que o app vai mostrar e o horário de cada linha; "(NÃO entendi)" quando o título ou o texto parece de operação e nenhum dia saiu; "(nada muda)" no resto. Desde 2023 seriam ~5 por mês, 5 delas "NÃO entendi" |
| Estação ou linha | estação do feed fora do `regras.json` ou com outro nome; linha sem cor |
| Página oficial | tarifas, gratuidades, meia, bike ou Cariri diferente da versão conferida, ou sem leitura há 7 dias |
| Notícia sobre regra | título sobre passagem, gratuidade, bike, linha nova ou Nina, nos últimos 10 dias |
| Página alterada | outra página do site, nos últimos 10 dias, sobre passagem, cartão, bike, linhas, estações ou horários (fora licitação, publicidade e relatórios) |
| Conferência vencendo | fonte do `regras.json` que vence neste mês ou no próximo |
| Link da loja | link da descrição da loja (`fastlane/metadata/android/`) que o revisor da Play acharia quebrado: erro de certificado, fora do ar, 404, baixa arquivo em vez de abrir página, colado em pontuação, ou descrição sem link de fonte ([`tools/links_da_loja.py`](tools/links_da_loja.py)) |

A parte das notícias também roda na rodada de dados, de hora em hora
(`vigia.py --so-noticias --issues`, sem fechar nada e sem derrubar a rodada se
falhar, nem quando só a grade do Metrofor falha): a notícia nova chega por e-mail em até uma hora. Foi pedida em 14/11/2026,
quando a notícia de 12/11 ("Segundo domingo de Enem terá metrô e VLT
gratuitamente") passou sem o leitor entender e ninguém viu.

Uma falha isolada não vira alerta: o site do Metrofor às vezes não responde e
volta na rodada seguinte. Por isso os limites olham a última leitura **boa** de
cada fonte, que o `build_web_data.py` grava em `indice.json` (`saude`).

Quando o problema some, a issue fecha sozinha. Notícia e página alterada são aviso
único: a issue fica aberta até alguém fechar e não volta depois. Para calar um alerta de estação ou
linha que não é problema, feche a issue como **não planejado**. Os outros não se
calam assim: voltam no dia seguinte se continuar errado.

```bash
python3 tools/vigia.py            # só mostra o que encontrou
python3 tools/vigia.py /tmp/d     # usa uma pasta gerada pelo build_web_data.py
python3 tools/vigia.py --issues   # abre e fecha as issues (precisa do gh)
python3 tools/vigia.py --so-noticias   # só a issue de cada notícia nova
```

### Páginas oficiais conferidas

[`tools/paginas.py`](tools/paginas.py) compara, uma vez por dia, as páginas em que
as regras se apoiam com a última versão que alguém leu
([`tools/paginas_conferidas.json`](tools/paginas_conferidas.json)). A rodada guarda
a leitura em `paginas.json`, no ramo `dados`. São elas: tarifas, gratuidades,
meia passagem, bike (página e PDF do regulamento), bilhetagem do Cariri e,
desde 18/11/2026, o Guia do Passageiro, a notícia dos cartões e a Ouvidoria. Desde
28/11/2026, também o PDF do Procedimento Operacional ligado ao Guia
(`guia_pop`, POP-EST-000-003-02).

Se as páginas da regra de bike estão iguais às conferidas, o `conferido` avança
**só no `regras.json` publicado**, e o `detalhe` diz que foi uma comparação
automática. Passagem e guia da passagem ficam de fora: também dependem de páginas
das linhas, notícias, OpenStreetMap e Ceará Digital, que essa comparação não vê, e
continuam com a conferência à mão (o vigia lembra quando vence). Se a página mudou, a data para e o vigia abre uma issue com
a diferença. Depois de ler a página e acertar o `regras.json`:

```bash
python3 tools/paginas.py                     # compara o site com o conferido
python3 tools/paginas.py --aceitar tarifas   # esta página foi lida e o app está certo
```

O site do governo não envia o certificado intermediário: ele fica em
`tools/certificados/` (vale até 2030), e a verificação continua ligada.

### Conferência local

`tools/check_updates.py` compara as fontes com o último estado conhecido e diz
o que mudou:

```bash
python3 tools/check_updates.py           # compara e informa
python3 tools/check_updates.py --notify  # avisa na área de trabalho
```

Ele compara o **conteúdo** das fontes, nunca os bytes: o Metrofor gera o zip do
GTFS a cada requisição, então o arquivo muda sempre e o conteúdo quase nunca.
Comparar o arquivo daria alarme falso toda semana.

Para agendar isso semanalmente, num timer de usuário do systemd (sem root):

```bash
bash tools/install-weekly-check.sh            # instala e ativa
bash tools/install-weekly-check.sh --remove   # desfaz
```

Roda segunda-feira às 10h e, com `Persistent=true`, recupera a execução se a
máquina estiver desligada na hora. Quando algo mudar, aparece uma notificação —
aí é rodar `tools/build_db.py` e recompilar. Com o download diário no celular,
isso só serve para renovar a reserva do APK; como o conteúdo muda conforme o
dia da semana, espere avisos quando a checagem não cair num dia útil.

### Painel do dono (fora deste repositório)

Desde 17/12/2026 há um painel de administração num projeto à parte (Firebase,
repositório privado, só a conta do dono entra). Ele não guarda cópia dos dados
daqui: lê no navegador o `indice.json` e o `regras.json` do ramo `dados`, as
issues e a última release pela API do GitHub e o `tools/site_fotos.json`.
Os limites de "dado atrasado" repetem os do `tools/vigia.py`: quem mudar um
limite ou acrescentar uma fonte no vigia deve mudar o painel também. Mudar o
formato desses arquivos (nomes de campos de `saude`, `fontes`, `operacoes`,
`noticias`) também afeta o painel.

## Limitações conhecidas dos dados

Estas vêm do feed oficial, não do app:

1. **O `calendar.txt` tem um único serviço valendo os sete dias da semana.** O
   feed não distingue dia útil, sábado e domingo, então o app mostra o mesmo
   quadro todo dia e exibe um aviso na tela de horários. Se você conferir os
   quadros publicados e eles divergirem, é preciso modelar os dias à mão.
   **Domingo é o caso mais grave:** metrô e VLTs normalmente não circulam, a
   não ser em operação especial (eleição, ENEM, eventos), mas o feed diz que
   sim. Por isso, no domingo sem operação anunciada pelo Metrofor, a tela inicial
   diz que não tem metrô nem VLT e quando eles voltam, e a de partidas põe um aviso
   em destaque, sem os horários do dia.
2. **O `calendar_dates.txt` está desatualizado**: lista feriados de 2025,
   enquanto o feed diz valer até 2027. O app ignora esse arquivo.
3. **Não há `transfers.txt`.** As três baldeações reais foram derivadas por
   distância entre estações de linhas diferentes e estão declaradas em
   `app/src/main/assets/regras.json`, que o gerador lê:
   - Parangaba ↔ Parangaba-NE (Linha Sul ↔ Linha Nordeste)
   - Expedicionários ↔ Expedicionários-AE (Linha Nordeste ↔ VLT Aeroporto)
   - Chico da Silva ↔ Moura Brasil (Linha Sul ↔ Linha Oeste, ~200 m a pé)

   O app as mostra no bloco "Integração com", na tela de horários.
4. **Não há GTFS-RT.** Tudo aqui é horário programado: o app não sabe de
   atrasos nem da posição real dos trens.
5. **O Bicicletar não tem disponibilidade em tempo real.** O GeoJSON da AMC traz
   posição e capacidade de vagas, nunca quantas bicicletas estão na estação
   agora — por isso o app mostra só a distância. O sistema não está no registro oficial do
   [GBFS](https://github.com/MobilityData/gbfs) — só Brasília, no Brasil — e o
   site oficial bloqueia acesso automatizado (HTTP 403). O arquivo usado é de
   22/07/2025.
6. **Não há dados de ônibus.** A integração temporal da Etufor é uma regra
   tarifária, não um horário; o GTFS de ônibus de Fortaleza é
   [publicado à parte](https://dados.fortaleza.ce.gov.br/dataset/?tags=gtfs).
7. **Posições erradas em Sobral e no Cariri.** Veja
   [Endereço, passagem e posição das estações](#endereço-passagem-e-posição-das-estações):
   o app corrige pelo `regras.json`.
8. **Nos dias úteis, a Linha Norte de Sobral só tem um sentido.** A grade traz
   as viagens para Cohab III, mas não as de volta para Novo Recanto (sábado e
   domingo têm os dois). O app não inventa horários: mostra a volta como
   "horários não publicados". Vale para qualquer linha que venha com um sentido só.
9. **Linha sem viagens no dia.** O VLT Aeroporto aparece no GTFS de sábado sem
   nenhuma viagem; o app e a lite mostram "não opera hoje" no lugar do número
   de estações.
10. **As páginas das linhas não batem com a grade no sábado.** Sul, Oeste,
   Nordeste e Sobral dizem "segunda a sábado até 20h/23h", mas a grade de
   sábado acaba à tarde (de 15h a 17h). O app segue a grade, que o Metrofor
   publica para o dia.
11. O domínio `metrofor.ce.gov.br` já teve **certificado HTTPS expirado ou com
   a cadeia incompleta** e redireciona para `ce.gov.br/metrofor`. Por isso os
   scripts desligam a verificação de certificado. O app baixa o feed de
   `info.metrofor.ce.gov.br` com a verificação normal (veja
   [Horários do dia](#horários-do-dia)).
12. **O Metrofor nem sempre responde ao GitHub.** Desde 10/12/2026 parte das
   máquinas do GitHub não consegue conexão com `info.metrofor.ce.gov.br` (16
   falhas em 298 rodadas até 18/12; antes, 1 em 602), enquanto de uma rede
   comum o download funciona. A causa não foi confirmada. A tarefa da lite
   troca de máquina quando isso acontece (veja
   [Horários do dia](#horários-do-dia)); o app não depende dela.

## Build

O jeito mais curto, a partir da raiz do projeto:

```bash
bash tools/setup-dev.sh
```

O script instala **JDK 21**, **Gradle 9.8** e o **Android SDK 37** dentro do seu
diretório de usuário (`~/.local/opt` e `~/Android/Sdk`), sem usar `sudo` e sem
tocar no sistema, confere o checksum de cada download, gera o
`gradle-wrapper.jar` e compila o APK de debug
em `app/build/outputs/apk/debug/`.

Ele é idempotente: se você já tiver um JDK 21 (por exemplo via
`sudo apt install openjdk-21-jdk`), ele reaproveita e pula a etapa.

Os testes do cálculo de roteiros (`app/src/test`, sem Android, com os horários
reais de Benfica → Papicu) rodam com:

```bash
./gradlew testDebugUnitTest
```

O GitHub roda os mesmos testes sozinho: a tarefa
[`testes.yml`](.github/workflows/testes.yml) dispara a cada push na `main` que
mexa no app, no Gradle ou no build (os commits do bot com dados novos em
`app/src/main/assets` também entram: dado que quebra a leitura aparece ali). Se
falhar, o relatório dos testes fica anexado à execução, em Actions. Para rodar à
mão: Actions → "Testes" → Run workflow.

Em terminais novos, carregue o ambiente antes de usar `gradle` ou `adb`:

```bash
. ~/.local/opt/android-env.sh
./gradlew assembleDebug
```

Abrindo em Android Studio (Ladybug ou mais novo), nada disso é necessário: ele
resolve o SDK e o wrapper sozinho.

## Estrutura

```
tools/build_db.py                    GTFS oficial -> SQLite embarcado
tools/build_web_data.py              espelho: grade do dia, Bicicletar e regras.json no ramo dados
tools/datas_especiais.py             regra de bike de dias especiais, das notícias do Metrofor
tools/operacoes.py                   dias de operação especial e linhas paradas, das notícias
tools/fontes.py                      fontes do regras.json e quais estão com a conferência vencida
tools/vigia.py                       confere os dados publicados e abre issue quando algo para
tools/paginas.py                     páginas oficiais das regras, comparadas com a versão conferida
tools/site.py                        site: páginas das estações e linhas, mapas e sitemap em docs/
tools/site_previa.py                 prévia de link do site (docs/img/previa.png) com o mapa
tools/site_fotos.py                  fotos das estações do Wikimedia Commons (docs/img/estacoes/)
tools/site_historia.json             linha do tempo das versões (página História do app)
tools/site_videos.json               vídeos do YouTube nas páginas das linhas e estações
tools/site_literatura.json           o trem na literatura e nas artes (página e blocos nas estações)
tools/site_nomes.json                por que cada estação tem esse nome (só o que tem fonte)
tools/site_turismo.json              guia Fortaleza de metrô (roteiros) e a Linha Leste em obras
tools/site_nina.json                 página Vagão feminino e Nina (cada frase com a sua fonte)
app/src/main/assets/metrofor.db      banco gerado (não editar à mão)
app/src/main/assets/regras.json      regras fora do GTFS: bike, integrações, passagem,
                                     guia da passagem, endereços, acessibilidade, cores,
                                     operações especiais, lugares, redes Wi-Fi das estações
DADOS-DO-METROFOR.md                 números e fontes do Metrofor por trás das decisões
NOTICE                               nome e ícone ficam fora da GPL
app/src/main/java/.../data/          modelos, abertura do banco, consultas, relógio
app/src/main/java/.../ui/            telas Compose: linhas -> estações -> partidas
app/src/main/java/.../widget/        widget da tela inicial (RemoteViews)
```

O app não usa Room nem navigation-compose: são três telas e cinco consultas
SQL, e o banco é somente-leitura.

O build usa **AGP 9**, que compila Kotlin nativamente — por isso não existe
plugin `org.jetbrains.kotlin.android` aqui, só o do compilador do Compose.
`compileSdk` está em 37 para acompanhar as bibliotecas, mas `targetSdk` ficou
em 36 de propósito: subir o `targetSdk` muda comportamento em tempo de
execução, e o app ainda não foi testado em aparelho. É a origem do único aviso
de lint que sobrou.

## Registro das viagens (enviado por e-mail, se a pessoa quiser)

Para receber registros de outras pessoas sem que nada saia do celular sozinho
([`data/TripLog.kt`](app/src/main/java/io/github/giova/metroceara/data/TripLog.kt)).
Vem **ligado**: guarda cada viagem com o aviso de descer em `files/viagens/`, um
arquivo por viagem, com as mesmas linhas do registro de testes (os eventos
`trip_*`), **do embarque até o fim**. As posições de antes do embarque (a
caminhada até a estação, que pode mostrar onde a pessoa mora) e as da tela
inicial ficam de fora. Os arquivos somem depois de **7 dias**.

Em **Configurações › Seus dados**: desligar, ver quantas viagens há,
**Enviar por e-mail** e Apagar. O envio abre a tela de compartilhar com o
e-mail montado: para giovanildos@gmail.com, assunto "Registro de viagem · v1.56
· 29/10 · Benfica → Carlito Benevides" (ou "… · 5 viagens"), um **resumo** de
cada viagem no corpo (hora, linha, trecho, como terminou, erro da chegada,
minutos sem GPS, versão do app e do Android, aparelho) e as viagens num `.zip`
anexo. A pessoa vê tudo antes de mandar pelo app de e-mail dela, então para a
Play Store não é coleta pelo app.

O app **não convida** mais a mandar o registro depois de uma viagem com problema
(ver [Perguntas tiradas do app](#perguntas-tiradas-do-app-18122026)): só pelas
Configurações. Cada fim de viagem ainda grava `trip_review` (problemas, erro da
chegada, maior tempo sem GPS), pela regra de
[`trip/TripReview.kt`](app/src/main/java/io/github/giova/metroceara/trip/TripReview.kt):
3 min ou mais sem GPS, chegada mais de 3 min diferente da prevista na hora do
aviso de descida, viagem encerrada pela pessoa depois de embarcar e antes do
destino, ou o app desistiu de esperar.

### Perguntas tiradas do app (18/12/2026)

Quatro momentos em que o app perguntava algo por conta própria saíram na 1.151, e
está em aberto se algum volta:

| Pergunta | Quando aparecia |
|---|---|
| "Em que estação você está?" | app aberto, rede Wi-Fi de estação forte e desconhecida, no máximo a cada 6 h |
| "Ajude a reconhecer as estações" (enviar as redes) | na estação confirmada pelo GPS ou na chegada, no máximo 1 por semana |
| "Ajude o app a chegar a mais gente" (avaliar na Play) | na chegada de uma viagem acompanhada, da 3ª em diante, no máximo 2 vezes |
| "Essa viagem teve algum problema?" (notificação) | depois de viagem com problema, no máximo 1 por semana |

O que continua: o app aprende o Wi-Fi das estações sozinho, pelo GPS, e a pessoa
ainda manda as redes e o registro das viagens em **Configurações › Seus dados**.
As regras do Wi-Fi ficaram em `WifiLearning.State` (`askNow`, `inviteNow`), com
testes e com as escolhas de "Não perguntar mais" guardadas; as telas, o
`ReviewInvite` e o `TripLog.InviteState` voltam pelo histórico do git.

## Registro de testes de campo (só para desenvolvimento)

Escondido de quem usa o app: na tela **Sobre**, toque 7 vezes na linha da
versão para liberar as **Opções de desenvolvedor**. Lá dá para ligar o
**Registro de testes**, ver quanto está guardado, **salvar na pasta Downloads**
e apagar. Desligado por padrão; quando desligado não grava nada.

Ligado, grava um evento por linha (JSON) em `files/devlog/AAAA-MM-DD.jsonl`,
no fuso de Fortaleza, guardando no máximo 7 dias e 20 MB (sai o mais antigo;
5 MB até 26/11/2026, antes dos sinais de rádio e do magnetômetro).
O botão de salvar junta tudo em `Download/metro-ceara-log-AAAA-MM-DD.log`
(no Android 9 ou anterior, na pasta do app em `Android/data/…/files/Download`).
Sem pasta escolhida, nada sai do aparelho sozinho: o arquivo é copiado pelo
cabo ou pelo gerenciador de arquivos.

**Cópia na nuvem** (`data/DevLogCloud.kt`), como o backup do gioBank: em
"Escolher pasta", o seletor de pasta do Android dá ao app permissão para uma
pasta — de preferência no Google Drive; o app do Drive cuida de mandar para a
nuvem, sem login nem biblioteca da Google. O app mantém lá **um arquivo por
dia**, `metro-ceara-log-AAAA-MM-DD.log`, regravado com o conteúdo do dia (o
arquivo local continua sendo a fonte), no máximo uma vez por minuto — durante a
viagem chegam eventos a cada segundo — e na hora em `app_start`, `log_on`,
`trip_end`, `sync_ok` e em "Enviar agora". **Se não der para gravar no arquivo
do dia, cria o mesmo nome com `-2`** (depois `-3`…) e passa a usar esse. A tela
mostra a pasta, a última cópia e o erro, se houver. Se o Drive não aparecer no
seletor de pasta, qualquer pasta do celular funciona igual.

Toda linha leva a versão do app em `"v"` (um registro ligado no meio do dia
não tem o `app_start`); é por ela que se sabe o que cada evento grava. Até a
1.54 as linhas não têm `"v"`, o `log_on` não tem os dados do aparelho e não há
`trip_option`. Eventos (`"ev"`): `app_start` (versão, Android,
aparelho), `schedule_source`
(de onde veio a grade em uso), `sync_start`/`sync_ok`/`sync_fail` (download dos
horários; o `sync_ok` resume viagens e horários por linha), `loc_request`/
`loc_ok`/`loc_fail` (pedido de localização, se veio de toque ou da abertura, provedor, tempo, precisão),
`home_gps` (posição exata e estação mais próxima na tela inicial),
`home_gps_skip` (posição recusada por ser menos precisa, com a mantida),
`trip_start` (linha, paradas e horários previstos, aviso), `trip_gps` (cada
posição durante a viagem; `ignored` com o teste "Ignorar o GPS"),
`trip_location` (desde a 1.145: localização do celular desligada ou religada
durante a viagem), `trip_progress` (mudança de estação, se veio do GPS
ou da tabela, atraso, GPS sem sinal), `trip_alert`, `trip_station`,
`trip_turnaround`, `trip_option` (som do aviso ou "Avisar cada estação" ligado
ou desligado durante a viagem), `trip_review` (desde a 1.56: problemas da
viagem, erro da chegada, maior tempo sem GPS), `trip_end` (motivo),
`widget_locate` (desde a 1.56: o ↻ do widget, estação achada ou `no_fix`),
`crash` (erro que derrubou o app), `log_on`/`log_off` (o `log_on` leva os
mesmos dados do `app_start`) e, desde 02/12/2026, `sensors`: **todos os sensores
que o Android oferece aos apps** no aparelho (tipo, nome e "wakeup"), uma vez por
dia e por versão e ao ligar o registro, para comparar os celulares de teste (o
S20 FE não tem barômetro; o sensor de pegada e o Hall da Samsung não devem
aparecer para apps).

**Movimento nas viagens** (desde a 1.107, `trip/MotionRecorder.kt`): uma segunda
opção, **Gravar movimento nas viagens**, desligada por padrão e só com o registro
ligado (`DevLog.motionEnabled`). Serve para estudar se as paradas do metrô no
túnel, onde não há GPS, aparecem no acelerômetro (análise de 19/11/2026); não muda
nada na viagem. Durante o modo viagem, o acelerômetro, o giroscópio e o magnetômetro são lidos ~50 vezes por segundo
(com a tela apagada, o sensor junta as medições e entrega a cada 5 s) e o registro
leva **um resumo por segundo**, ~150 KB a cada 15 min. Eventos: `motion_start`
(os sensores do aparelho: fabricante, nome, wakeup, fila; `gyro` desde a 1.120, `magnet` desde 27/11/2026, `light` desde 02/12/2026), `motion` (`at` = a hora
da medição, não da gravação; `n` medições no segundo; médias de `x`, `y`, `z` em
m/s², com a gravidade — a inclinação mostra freada e arrancada; `mag`, a
intensidade média; `sd`, o quanto ela variou — a vibração, quase zero parado;
`rng`; `rot` e `rot_max`, a rotação média e a maior do giroscópio em rad/s,
desde a 1.120 — o metrô freando quase não gira o celular, a mão mexendo sim, então
separa "celular na mão" de "metrô andando"; `mf`, `mf_sd` e `mf_rng`, a
intensidade média do campo magnético em µT, o quanto variou e a maior menos a menor,
desde 27/11/2026 — o motor elétrico puxando ou freando mexe no campo e, parado, ele
fica estável; a intensidade não muda quando o celular gira, então vale também com o
celular na mão, quando o acelerômetro não serve; `lux`, a última leitura do sensor
de luz, desde 02/12/2026 — só muda com a tela acesa e o celular fora do bolso, e
pode marcar a entrada no túnel; `hpa`, a pressão do barômetro, se o
celular tiver), `motion_stop`,
`motion_option` (opção trocada) e `motion_count`. Nenhum começa com `trip_`, então
não vão para o registro da viagem que a pessoa pode mandar (`TripLog`).

**Contador:** a tela mostra quantas viagens já gravaram movimento e quantas
passaram pelo túnel (até a estação alcançada, a viagem passou da superfície para
uma estação subterrânea, ou o contrário). Só conta viagem de verdade (não
simulação) com 5 min ou mais gravados. Na 10ª pelo túnel (`DevLog.MOTION_GOAL`),
uma notificação avisa uma vez que já dá para mandar os registros; o botão Zerar
recomeça a contagem. Como o aparelho guarda só 7 dias, a cópia na nuvem precisa
ficar ligada até lá.

**Torres e redes nas viagens** (desde 27/11/2026, `trip/RadioRecorder.kt`): a
terceira opção, **Gravar torres e redes nas viagens**, também desligada por padrão
e só com o registro ligado (`DevLog.radioEnabled`). A ideia é ver se cada estação
subterrânea tem uma "assinatura" de rádio que diga onde o metrô está quando o GPS
some (análise de 27/11/2026: na viagem desse dia, a rede do celular já tinha
corrigido Benfica). Não muda nada na viagem. Eventos: `radio_start` (permissões,
Wi-Fi ligado, operadora), `cell` a cada 5 s (cada torre que o celular vê, em `c`:
o tipo — `lte`, `nr`, `wcdma`, `gsm` —, se é a que está em uso (`reg`), `ci`,
`pci`, `tac`/`lac`, o sinal em `dbm` e a idade da medição em `age`), `radio_stop`
e `radio_option`. As torres usam a permissão de localização que o app já tem; o
Wi-Fi vem abaixo.

**Mais dados para entender a viagem** (10/12/2026, só com o registro ligado; nada
muda no app de quem não liga). Na análise de 09/12 não dava para saber os
liga/desliga do celular, o que a pessoa viu e ouviu, nem por que o app mudou de
estação. Agora:
- **O estado do celular** (`data/DeviceStateLog.kt`): `device_state` com
  localização (geral, GPS e rede), Wi-Fi, modo avião, dados móveis (null quando o
  Android pede permissão de telefone), conexão em uso (`wifi`, `cell`, `none`,
  `…-sem-internet`), economia de bateria, modo soneca do Android, economia de
  bateria da localização, app liberado da otimização de bateria, nível da bateria e
  carregador. Sai no `log_on`, no começo de cada viagem e de cada alarme (`why`) e a
  cada mudança (`why` = o aviso do sistema, ou `net`).
- **O que a pessoa viu e ouviu** (`trip/NoticeLog.kt`): `notice` (tipo, título e
  texto de cada aviso da viagem: `station`, `turnaround`,
  `arrived`, `missed`, `alert`, `review`, `motion_goal`;
  o mesmo texto repetido sai uma vez), `voice` (cada frase falada), `screen`
  (tela acesa, apagada, desbloqueada) e `app_visible` (app na tela ou não).
- **Por que a viagem mudou** (`TripEstimator.onDecision`): `decision` com `kind` =
  `station` (mudou de estação), `delay` (só o atraso mudou, 0,3 min ou mais) ou
  `ignored` (leitura que não mudou nada, com `reason`: `gps_wifi_hold`,
  `gps_back_unsure`, `gps_back_wifi`, `network_wifi`, `gps_imprecise`,
  `wifi_back_wait`, `wifi_too_far`…; a mesma em sequência sai uma vez). Leva a
  fonte (`wifi`, `gps`, `network`, `network_tunnel`, `wifi_back`, `wifi_stall`,
  `gps_hold`, `schedule`), de onde para onde, o atraso e o que as outras diziam:
  estação do último Wi-Fi e a idade dele, idade do último satélite e a estação em
  que a grade com o atraso estaria.

### Modo cooperativo (29/12/2026)

Configurações → Modo cooperativo → **Ajudar quem está esperando**. Vem **desligado**; ligar passa por
uma folha que diz o que sai do celular (`CooperativeSection.kt`). O app envia ao servidor
(projeto Firebase `metro-ceara-cooperativo`, repositório à parte) as estações da **Linha Sul** por onde
o metrô passou com a pessoa, o sentido, a hora, o horário da tabela e um código sorteado por viagem
([`MetroPassage`](app/src/main/java/io/github/giova/metroceara/data/MetroPassage.kt),
[`Cooperative`](app/src/main/java/io/github/giova/metroceara/trip/Cooperative.kt)). **Nunca** vão a posição
do GPS, o código da rede Wi-Fi, a estação onde a pessoa começou ou algo que diga quem ela é. Os outros
passageiros ainda não veem nada: a meta é a hora provável de chegada para quem espera.

- **De onde vem a medida:** a viagem com aviso de descer (`gps`, `wifi`) ou só o app aberto (`abertura`,
  `OpenChain`): duas estações vistas pelo Wi-Fi num tempo que o metrô faz. Uma estação só não envia
  nada, porque pode ser alguém esperando. O que veio da tabela nunca é enviado.
- **Sem internet**, espera numa fila por até 5 h e sai na próxima passagem ou quando a pessoa volta ao app;
  desligar apaga a fila.
- O servidor apaga as viagens em 7 dias e guarda só as médias de atraso por estação, tipo de dia e hora.
- **Atraso na tela inicial (30/12/2026, em teste):** `+6 min`, `−3 min`, `no horário` ou `já passou` ao lado do horário do Metrofor, que nunca
  muda, com o fato medido embaixo ("Passou em Raquel de Queiroz às 07:14, 6 min depois da tabela"). Adiantado ou já passado, o
  horário da tabela entra no lugar do "sai em 15 min", que desmentia a etiqueta (`DelayNote.hidesCountdown`). **Desligado para o público:** aparece com
  a opção "Mostrar atrasos medidos" (7 toques na versão), ou para todos com `"mostrar_atraso": true`. As regras, com testes, estão em
  [`DelayNotes`](app/src/main/java/io/github/giova/metroceara/data/DelayNote.kt): na dúvida não mostra. Vale medida de até 10 min (6, se
  atrasado) em que GPS e Wi-Fi concordam ou com dois celulares no mesmo metrô; mais de 8 min, só com dois. O pedido
  ([`LiveDelays`](app/src/main/java/io/github/giova/metroceara/trip/LiveDelays.kt)) é igual para todos e não diz a estação da pessoa. No
  registro de testes: `live_fetch` e `live_delay`.
  - **O número é o atraso na estação em que o metrô foi visto**, contra a tabela do Metrofor; não é uma previsão para a estação da
    pessoa. Como a tabela dá tempo demais em alguns trechos, o metrô pode chegar antes do que ele sugere. Levar o atraso até a
    estação da pessoa com os [tempos medidos](app/src/main/java/io/github/giova/metroceara/data/MeasuredTimes.kt) foi estudado e adiado
    (30/12/2026): são poucas viagens, de um celular só, e a manhã é mais lenta. Os testes em campo decidem.
  - **Não ligar `mostrar_atraso` para a 1.169 nem para a 1.170.** Se a conta mudar, a versão nova usa outra chave: esta vale para toda versão que a lê.
- **A 1.170 é só dos testadores (30/12/2026; a 1.169 não saiu, porque a Play já tinha recebido o código 170):** 5 a 10 convidados no teste interno da Play, onde deve ficar bastante tempo. Gerada com
  `-Ptestadores` (`BuildConfig.TESTERS`), ela já vem com o modo cooperativo e o atraso ligados, para quem nunca mexeu nas opções; quem
  quiser desliga em Configurações. **Sem o parâmetro sai a do público, com os dois desligados.** A dos testadores nunca é promovida para
  todos: a do público é outra, com número maior. Uma correção urgente para o público sai da tag `v1.168`, não da `main`, que já tem este código.
- **Desligar para todos sem versão nova:** `"cooperativo": {"ligado": false}` no `regras.json` (some a
  opção e param os envios).
- No registro de testes: `coop_passage`, `coop_send` e `coop_option`. Nas quatro viagens gravadas, a hora
  enviada erra 4 s (mediana de 112; `MetroPassageTest`).
- **Privacidade (1.169):** a [política](docs/privacidade.html#cooperativo), a tela Sobre, a página e a ficha da loja
  já dizem o que sai do celular. A política tem de estar no ar antes da versão, **inclusive no teste interno da Play**, que é por onde a
  1.170 começa. No **lançamento para todos**, falta trocar no Play Console
  a Segurança dos dados para "coleta localização exata, opcional" junto com o envio (respostas prontas em
  [`loja.md`](tools/play/loja.md)).

### Wi-Fi, aviso de descer e o que foi testado em campo

De 27/11 a 04/12/2026 houve um APK de teste à parte (build `campo`, "Metrô Ceará
teste", pacote `io.github.giova.metroceara.teste`), com as permissões que o app da
Play não tinha. Em 04/12/2026 ele foi juntado ao app: voltou a haver **um APK só**,
e o que deu certo (Wi-Fi do Metrofor e modo alarme) vai para todo mundo. As
permissões de Wi-Fi (`ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`) são "normais": o
Android dá sem perguntar nada à pessoa, e o app só lê as redes, não conecta a
nenhuma. O registro de testes continua só para o desenvolvedor (7 toques).

- **Wi-Fi** (dentro de "Torres e redes"): uma busca a cada 30 s — o Android deixa
  um app fazer 4 a cada 2 min; a busca recusada vira `wifi_scan` — e `wifi` a cada
  resultado novo, com as redes em `w`: o endereço resumido em 8 letras (`h`, os
  primeiros caracteres do SHA-256: o mesmo em toda viagem, sem guardar o endereço),
  o sinal (`l`), a frequência (`f`) e a idade (`age`). O nome da rede (`s`) só vai
  se parecer do metrô, do governo ou pública; redes de casas e lojas ficam só no
  código. Não conecta a nenhuma rede. **Achado da 1ª viagem (27/11/2026, Padre
  Cícero → Carlito):** cada estação tem as suas redes **"METROFOR"** ou
  **"METROFOR-WIFI"** (2,4 e 5 GHz, endereços próprios), vistas só com o metrô nela
  ou chegando (até ~100 m) — nas 13 estações com gabarito do GPS; Benfica, que é
  subterrânea, também tem (visto por quem testou). É o sinal mais promissor para
  saber a estação no túnel, sem GPS.
- **Estação pelo Wi-Fi** (desde 03/12/2026): nas viagens de 02/12, com dois
  celulares e o GPS de um deles como gabarito, as redes METROFOR acertaram 18 de
  20 paradas, sem nenhuma leitura errada, inclusive no túnel (Benfica, São
  Benedito, José de Alencar, Chico da Silva). Uma volta inteira sem GPS saiu só
  pelo Wi-Fi e mostrou o metrô 3 a 7 min adiantado. Não têm rede: Juscelino
  Kubitscheck, Padre Cícero e as estações do VLT Nordeste. A tabela
  fica no `regras.json` (`"wifi_estacoes"`, desde 05/12/2026; o app baixa sem
  versão nova, então tirar ou pôr uma estação é só editar ali) e liga cada
  código de rede a uma estação (Benfica ficou fora de 05/12 a 18/12/2026, para um
  teste, e voltou); no túnel entram só as redes estáveis com o metrô
  parado na plataforma (as do caminho dariam a chegada até 1 min antes).
  [`data/StationWifi.kt`](app/src/main/java/io/github/giova/metroceara/data/StationWifi.kt)
  escolhe a rede mais forte da tabela (≥ −90 dBm); o `RadioRecorder` reconhece a
  cada busca (evento `wifi_station`), também com "Torres e redes" desligado; e
  `TripEstimator.onWifiStation` trata a estação como o GPS numa estação: para a
  frente até 3 adiante, atraso pela chegada − 15 s (a rede aparece uns 15 s depois
  de o metrô entrar nos 300 m da estação), posição confirmada por 1 min, e sem
  o adiantamento de 1,5 min do túnel quando o Wi-Fi foi visto há pouco. Nas viagens
  de 04/12 as mesmas redes voltaram nas mesmas estações, inclusive no túnel.
- **Wi-Fi como padrão onde há rede** (05/12/2026): em 8 viagens (02/12, que fez a
  tabela, e 27/11 e 04/12, que ela nunca viu), 651 leituras com estação e nenhuma
  errada; em nenhuma o Wi-Fi voltou de estação ou trocou a ordem; todas as
  estações do meio do caminho com rede foram reconhecidas; a rede aparece 11 a 18 s
  antes de o metrô parar e some com a saída. Por isso, onde a estação tem rede, é o
  Wi-Fi que diz onde o metrô está:
  - com a rede aparecendo (até 15 s depois da última leitura), a **grade não passa**
    da estação dele; parado além de 1,5 min com ela à vista, o atraso cresce;
  - a **posição pela rede de celular** não muda a estação com o Wi-Fi visto há
    menos de 1 min, e o GPS de satélite também não a faz voltar;
  - se a grade passou à frente (metrô parado fora do horário, sem GPS), **duas
    leituras seguidas** (até 30 s uma da outra) de uma estação para trás trazem a
    viagem de volta para ela, com o atraso de quem ainda está lá;
  - o **GPS de satélite continua andando para a frente** quando a rede da estação
    já sumiu (o metrô saiu dela): ele vê a próxima estação uns 15 s antes do
    Wi-Fi, e o aviso de descida tem de vir cedo.
  - **Wi-Fi antes do GPS** (10/12/2026, ordem de confiança Wi-Fi → GPS → tabela
    com o atraso): com a rede de uma estação à vista agora (até 15 s), o GPS
    **não troca de estação**, nem para a frente (o raio de 300 m dele pegava a
    próxima com o metrô ainda parado); e a **1ª leitura da rede numa estação mede
    o atraso**, mesmo que o GPS já tenha posto a pessoa nela. Testes em
    `TripWifiTest`.
  Reproduzidas as 4 viagens com GPS ou Wi-Fi, a chegada ao destino ficou igual à
  de antes, e as estações do meio passaram a aparecer quando o metrô deixa a
  anterior (antes a grade as mostrava até 40 s antes, com o metrô ainda parado).
- **Aprender as redes que faltam** (05/12/2026,
  [`data/WifiLearning.kt`](app/src/main/java/io/github/giova/metroceara/data/WifiLearning.kt)):
  nos dias de teste apareceram ~22 redes METROFOR fortes fora da tabela, e as pontas
  (Carlito na origem, Couto, Chico da Silva) falhavam. Duas partes:
  - **No celular, sem enviar nada.** No modo viagem, com o **GPS de satélite**
    (provedor `gps`, ≤ 30 m, posição de até 10 s) a até 100 m de uma estação do
    trajeto, as redes do Metrofor com sinal ≥ −75 dBm vistas até 15 s
    depois, que a tabela do `regras.json` não tem, são anotadas como
    dessa estação (`RadioRecorder.onMetrofor` → `TripService.learnWifi`). Uma rede
    passa a valer neste celular com **5 visitas** à mesma estação (buscas a menos de
    20 min uma da outra são a mesma visita) e nenhuma outra estação com metade
    disso ou mais. `StationWifi.load` soma as aprendidas em tudo que usa a tabela
    (viagem, tela inicial, widget). Até 300 redes guardadas;
    segue a chave Wi-Fi das estações. Evento `wifi_learn` no registro de testes.
    **Também com o app aberto na estação** (05/12/2026): a tela inicial olha as
    redes METROFOR a cada 5 s; com a posição boa (≤ 30 m, medida há até 15 s) a até
    100 m de uma estação, as redes vistas há até 15 s são aprendidas do mesmo jeito
    (`WifiLearning.isSure`; até 29/12/2026 a posição valia 2 min e as redes, 1 min: com o
    app aberto no metrô, redes do túnel podiam ser anotadas como de Padre Cícero; simulado
    com as viagens gravadas no app Coleta de Dados), sem perguntar nada (o convite para
    enviar saiu em 18/12/2026). As visitas confirmadas
    pelo GPS ficam marcadas (`Seen.sure`) e **só elas vão no envio**
    (`State.confirmed`), já antes das 5 visitas, porque o script ainda exige 5
    pessoas. Os textos do app não dizem como a rede é reconhecida (pedido de
    05/12/2026: evitar quem tente criar estações com o roteador do celular).
  - **Onde o GPS não ajuda** (estação subterrânea), a pergunta "Em que estação você
    está?" saiu em 18/12/2026: com o app aberto, essas estações não são mais
    aprendidas; só entram pela tabela do `regras.json`.
    **Teste com 1 visita** (06/12/2026, área de testes dos 7 toques, "Aprender o
    Wi-Fi com 1 visita", `DevLog.wifiQuick`): para testar uma estação nova, a rede confirmada pelo GPS já vale na 1ª
    visita (`WifiLearning.visitsToLearn`). Só no celular de quem ligou. Evento
    `wifi_quick_option`.
    **Ignorar o GPS nas viagens** (desde a 1.145, 10/12/2026, área de testes dos 7
    toques, `DevLog.ignoreGps`): para testar o túnel sem desligar a localização
    (desligada, o Android também esconde o Wi-Fi), o modo viagem deixa de usar as
    posições de satélite e de rede e anda só pelo Wi-Fi das estações e pela tabela.
    As posições continuam no registro, com `ignored`, para comparar depois. Vale na
    hora, até numa viagem em andamento. Evento `ignore_gps_option`.
  - **Para todo mundo, se a pessoa quiser.** Em
    Configurações → Seus dados → **Redes aprendidas neste
    celular**, **Ver e enviar** mostra o texto inteiro, como vai no e-mail (e Esquecer
    apaga). O texto:

    ```
    Redes Wi-Fi das estações que o meu celular aprendeu no Metrô Ceará, para melhorar o reconhecimento da estação.

    • Carlito Benevides: 1 rede
    • Couto Fernandes: 2 redes

    Vai só o código de cada rede (um resumo que não revela o endereço dela) e a estação. Nada de localização, horário ou outras redes.

    --- redes-wifi v1 ---
    versao 1.137
    aparelho 7f3a91c2
    aaaa1111 | Carlito Benevides
    bbbb2222 | Couto Fernandes
    dddd4444 | Couto Fernandes
    --- fim ---
    ```

    O "aparelho" é sorteado na instalação (4 bytes aleatórios), só para contar
    aparelhos diferentes. Ao tocar em Enviar, as redes contam como enviadas.
  - **Do lado do desenvolvedor:** salvar os e-mails (texto ou .eml) numa pasta e
    rodar `python3 tools/wifi_aprendidas.py PASTA` (ou `-` e colar). Ele soma os
    envios em `tools/wifi_envios.json` (quem mandou → rede → estação) e põe no bloco
    `wifi_estacoes` do `regras.json` só as redes que **5 remetentes diferentes**
    mandaram com a mesma estação. Ele só acrescenta: o que já está no bloco (as
    redes medidas e as publicadas antes) fica como está, e uma estação tirada à mão
    volta só se 5 remetentes a mandarem de novo. Num .eml, quem mandou é o resumo (hash) do
    endereço do `From:`, nunca o endereço; assim apagar os dados do app, que sorteia
    outro código de aparelho, não vale por duas pessoas. Sem cabeçalho, vale o código
    do aparelho. Nenhuma outra estação pode ter metade disso ou mais. O
    espelho publica o `regras.json` e os celulares recebem sem versão nova
    (`Regras.wifiStations`).
- **Modo alarme** (03 a 30/12/2026): o aviso antes de descer; juntado ao modo viagem (ver "Aviso de
  descer e trajeto" acima).
- **Bluetooth:** testado em 27/11/2026 (busca BLE, evento `ble`) e retirado: em
  Benfica e na volta para Carlito não apareceu nenhum aparelho característico das
  estações, só celulares de passageiros, e a busca parava com a tela apagada.
- **Som:** gravado pelo app de 27/11 a 04/12/2026 (`TripAudioRecorder`, eventos
  `audio_start`/`audio_stop`) e retirado em 04/12/2026: quem testa passa a gravar
  com um gravador de som à parte. Nas viagens de 27/11 e 04/12 os graves (abaixo de
  150 Hz) marcaram as paradas, inclusive Juscelino Kubitscheck e Padre Cícero, que
  não têm Wi-Fi. O som pega as conversas de quem estiver perto: fica só com quem
  testa, não vai para o git nem para pasta compartilhada, e é apagado depois de
  processado. O app não usa o microfone.

## Versão lite (web)

Para quem tem iPhone (e para quem prefere não instalar APK) há uma versão
web instalável (PWA), a **versão lite**, neste mesmo repositório. Fica de
fora de propósito o que depende do celular em segundo plano: modo viagem, voz,
registro de testes — esses ficam só no app de Android. A tela inicial segue a
mesma ordem padrão do app (os avisos do Metrofor, de hoje e dos próximos dias;
Trabalho e Casa, depois que a pessoa define um deles; as estações mais próximas com o
tempo que falta grande e a regra da bike; o Bicicletar mais perto),
sem a escolha da ordem. **Conte sobre você** (`#/sobre-voce`; na primeira
visita, `#/sobre-voce/inicio`, com Pular) tem 4 perguntas numa tela só, gravadas em
`localStorage["sobre-voce"]`: a frequência (*conhecendo a cidade* esconde os atalhos
de Casa e Trabalho), bike (só o "Não" esconde a regra do cartão), meia e elevador ou
rampa ("Sim" põe a passagem e o acesso no cartão aberto da tela inicial), e o link para
o jeito dos horários. Aberta pelo Mais, tem também "Você usa o Bicicletar?". A mesma barra de baixo do app:
Início, Planeje sua viagem (`#/rotas`), Linhas (`#/linhas`), Nina (o link do WhatsApp, só onde a
Super NINA atende) e Mais (Passagem, Sua ida e volta, Conte sobre você,
Nina, De onde vem cada informação, Sobre, Compartilhar; um `<dialog>` que sobe
de baixo). O navegador não consegue baixar
o GTFS direto do Metrofor — o site não libera acesso a partir de outras
páginas —, então os horários chegam prontos:

- [`tools/build_web_data.py`](tools/build_web_data.py) baixa o feed e gera JSON,
  reaproveitando o tratamento do `build_db.py` (nomes, cores, Bicicletar) e as
  integrações do `regras.json`. Como no app, guarda **uma grade por tipo de
  dia** (`horarios-dia-util.json`, `horarios-sabado.json`,
  `horarios-domingo.json`), atualizando só a do dia; `indice.json` diz a data
  de cada uma. Feed vazio ou quebrado não substitui a grade boa. Em dia de
  operação especial anunciada, a grade vai para `horarios-<tipo>-especial.json`
  e `gtfs-<tipo>-especial.zip`: `tipos` no índice aponta para ela (é a de hoje,
  e as versões antigas do app seguem certas) e `normais` mantém a última grade
  comum de cada tipo, que a lite usa para prever amanhã. Cada sentido
  traz a ordem das estações e as viagens como listas de minutos alinhadas a
  ela (`null` = não para): a grade de um dia útil inteiro tem ~23 KB. Junto
  vai o zip original (`gtfs-<tipo>.zip`), que as versões até a 1.75 do app
  Android baixam (da 1.76 à 1.156 o app baixava do Metrofor; desde a 1.157 volta a
  baixar daqui primeiro, nos horários de cópia de `download_grade.copias`).
- A tarefa [`dados-web.yml`](.github/workflows/dados-web.yml) roda o script
  de madrugada, às 10:00, 15:00 e 20:00 e a cada 30 min das 05:17 às 23:47 de Fortaleza (reserva), e de hora em hora pelo cron-job.org (ou à mão, em Actions → "Dados da versão
  web" → Run workflow); desde 22/12/2026 só vai ao Metrofor no primeiro disparo depois de
  cada horário de `download_grade.copias` (os outros atualizam avisos, notícias e Bicicletar) e publica o resultado no ramo **`dados`**, fora da
  `main`, para não encher o histórico do app. A web lê de
  `raw.githubusercontent.com/giovanildo/metro-ceara-horarios/dados/…`.
  O commit diário também mantém a tarefa viva (o GitHub desliga tarefas
  agendadas de repositórios parados há 60 dias).

Para gerar localmente: `python3 tools/build_web_data.py /tmp/dados`.

A versão web em si fica em [`docs/horarios/`](docs/horarios/) e é publicada pelo mesmo
GitHub Pages da página do app, em `metrocearahorarios.com.br/horarios/`.
É HTML, CSS e JavaScript puros, sem framework nem etapa de build:

- `copia.js` — o aviso de horários conferidos há mais de 75 min (lê a hora da cópia
  que o `dados.js` informa).
- `dados.js` — download dos JSON (com a última cópia guardada no aparelho, para
  abrir sem internet), relógio sempre no fuso de Fortaleza, grade do tipo de
  dia, próximas partidas (acabando as de hoje, seguem as de amanhã, pela grade
  comum; com amanhã domingo, o fim do dia mostra a segunda; com operação
  especial no próximo dia, o aviso no lugar dos horários) e
  distância. É a tradução das mesmas regras do app.
- `app.js` — as telas: início (estação mais perto de cada linha até 3 km, com a
  próxima partida em cada sentido; a localização só é pedida ao tocar no
  botão), linhas, estação (abas por sentido, sem o sentido que termina nela;
  endereço e passagem, com o link para o guia da passagem em `#/passagem`,
  e a acessibilidade da estação em `#/acesso/…`;
  próximas partidas e todos os horários), **Sua viagem**
  (`#/viagem`, a busca "Para onde você vai?", com os atalhos Casa e Trabalho
  em `#/lugar/…` e `#/ir/…`; cada opção aberta tem **Avisar alguém**, com o
  mesmo texto do app pelo compartilhar do navegador — no computador, o
  WhatsApp Web —, com as estações e os horários da tabela; ver Avisar
  alguém, acima) e
  configurações. Na inicial, "Avisar alguém sobre essa viagem ›" fica debaixo
  de "Outro destino ›" (com Casa ou Trabalho guardados no navegador) ou de
  "Para onde você vai? ›" (sem eles), com a mesma ação, como no app.
- **Integração** e **bike**, com as mesmas regras e frases do app (lidas do
  `regras.json` publicado no ramo `dados`): na tela da estação, o próximo
  metrô/VLT da outra linha que ainda dá para pegar a pé, com a passagem, e se
  dá para embarcar com bike agora.
- **Lembrete na agenda**, como no app: em qualquer estação, sem configuração.
  Em vez de abrir a agenda, baixa um arquivo `.ics` com o evento na hora da
  partida e o aviso escolhido na própria janela ("5 a 45 min antes", lembrado
  da última vez) — o iPhone abre no Calendário, o Android na agenda. A versão
  lite não tem mais tela de Configurações.
- `manifest.webmanifest` e os ícones permitem "Adicionar à tela inicial". No
  Android, quando o Chrome oferece a instalação (`beforeinstallprompt`), a
  tela inicial e a tela Sobre mostram o botão **"📲 Adicionar à tela
  inicial"**; no iPhone, a tela Sobre explica o caminho pelo Compartilhar. Aberta
  pelo ícone (modo standalone), nada disso aparece.
- Tela **Sobre**: aviso de não oficial, o que a versão lite faz e o que o app
  completo acrescenta, QR code (`qr-passar.png`, o mesmo do "Passar o app
  para alguém" do Mais) e botão "Divulgar o app"
  (compartilhamento do celular, ou cópia do link), origem dos horários,
  privacidade, código aberto e Pix.
- `sw.js` (service worker) guarda o próprio app no celular: abre sem internet
  (no túnel, no modo avião). O app vem do cache na hora e a versão nova chega
  por trás, valendo na abertura seguinte; os horários tentam a internet
  primeiro e, sem ela, usam a última cópia.

A página do app (`docs/index.html`) aponta para a versão lite no topo ("Tem
iPhone ou não quer instalar?") e ensina a pô-la na tela inicial do iPhone.

Para testar localmente: `python3 -m http.server -d docs 8000` e abrir
`http://localhost:8000/horarios/` (no emulador, `adb reverse tcp:8000 tcp:8000`).

## Emulador

[`tools/emulador/ui.sh`](tools/emulador/ui.sh) reúne as funções usadas nos
testes e gravações: `tap "texto"` (toca pelo texto ou content-desc), `txt`,
`wait_text`, `fix lon lat` (GPS), `at HHMM` (relógio, com `adb root`), `demo
HHMM` (barra de status limpa) e `shot nome`. Uso: `. tools/emulador/ui.sh`.

## Site e página de apresentação

`docs/` é o site público (GitHub Pages, publicado a partir de
`main`/`docs`): `metrocearahorarios.com.br`. Desde 07/11 é
também um **guia das estações e linhas**, o oposto da lite: a lite é enxuta e
serve a quem está na plataforma; o site é "maximalista", para quem planeja ou
chega pelo Google ("horário metrô Parangaba"). Tudo no mesmo endereço, que o
Google já conhece, em pastas próprias — a lite em `docs/horarios/` não é tocada.

- **Notícias** (`/noticias/`, desde 23/12/2026): notícias do app, não do Metrofor, em
  [`tools/site_noticias.json`](tools/site_noticias.json), da mais nova para a mais antiga. Cada uma
  vira `/noticias/<slug>/`; o parágrafo que começa por um rótulo curto ("O que aconteceu: …") sai
  com o rótulo em negrito. "Notícias" fica no menu do topo e no rodapé. A primeira, "Como estão os
  horários do app", conta que o Metrofor deixou de liberar o arquivo de horários e como o app monta
  a grade agora. A página inicial e o rodapé apontam para ela, e o endereço em que ela nasceu
  (`/avisos/horarios-do-app/`) redireciona. O app e a lite não mostram as notícias do site.
  Na página inicial, o quadro "Avisos do Metrofor e do app" mostra primeiro a notícia que estiver
  em `data-noticia-titulo`/`data-noticia-link` da seção (`docs/index.html`), como "Do app Metrô
  Ceará: …", e depois os avisos do Metrofor (`docs/site/inicio.js`); a notícia aparece mesmo sem
  aviso do Metrofor.
- **Página principal** (`docs/index.html`, feita à mão): busca de estação,
  mapa de Fortaleza desenhado pelas posições reais das estações (cada ponto
  leva à página da estação), avisos do Metrofor dos próximos dias (ao vivo),
  **Por onde começar?** (desde 24/11: cinco caminhos pelo que a pessoa quer
  fazer — horário agora, ir a um lugar, linhas e estações, histórias e nomes,
  passeio pelo site — e o **🎲 Me mostre algo que eu não sei**, que sorteia o
  nome de uma estação ou um trecho de literatura; a lista vem do `site.py`
  no trecho `surpresa`, o sorteio fica no `inicio.js`), atalhos, mapas do
  Cariri e de Sobral e, embaixo, a apresentação do app — o que faz, por que
  é seguro, como instalar, `#baixar`/`#instalar` e apoio.
- **Uma página por estação** (`docs/estacoes/<estação>/`, 62) e **por linha**
  (`docs/linhas/<linha>/`, 7), mais as listas `docs/estacoes/` (com filtro;
  aceita `?q=`) e `docs/linhas/`. A estação traz próximas partidas, primeiro
  e último horário (dia útil, sábado, domingo), intervalo típico, vizinhas na
  linha, passagem, integração com a passagem em cada sentido, acessibilidade
  (nas de Fortaleza e região, também "Precisa de ajuda para embarcar?": o
  funcionário acompanha da entrada ao desembarque; `ajuda_funcionario` no
  `site.py`, fonte na notícia do Metrofor de 09/12/2026),
  lugares a até 1 km a pé e links para a lite e o Google Maps; título,
  descrição e dados estruturados (`TrainStation`, `BreadcrumbList`) para o
  Google. Parangaba e Expedicionários (duas linhas na mesma estação) são uma
  página só; Padre Cícero do Cariri é `padre-cicero-cariri`.
  No fim da estação, antes do "Leve no bolso", **Neste site também tem**
  (`neste_site`, `#neste-site`), para quem chegou pelo Google direto ali: a
  estação vizinha, o nome curioso de outra estação, literatura, Fortaleza de
  metrô (no Cariri e em Sobral, Conheça o app) e o passeio.
- **[Passeio pelo site](docs/passeio/index.html)** (desde 24/11): 8 paradas no
  desenho do trilho (`PASSEIO` no `site.py`: Horários agora, As linhas, Por que
  esses nomes?, Fortaleza de metrô, Literatura e artes, Passatempos, Conheça o
  app, História do app). Tocar numa parada começa o passeio, e cada página
  passa a mostrar no topo a **faixa** "3 de 8 · Próxima: … ›" com ✕ para sair
  (fora do roteiro, "Voltar ao passeio"; na última, "Fim da linha!"). A faixa é
  o [`docs/site/passeio.js`](docs/site/passeio.js), **gerado** pelo `site.py`
  a partir do `PASSEIO` (não edite à mão); a parada fica no `localStorage` do
  aparelho. Ele vai no rodapé de todas as páginas geradas e, à mão, na
  principal, nos passatempos e na lite (`docs/horarios/index.html`).
- **[Conheça o app](docs/conheca-o-app/index.html)** (desde 24/11): os mesmos
  recursos do tour do app (`RECURSOS_APP` no `site.py`), cada um dizendo se é
  "Só no Android" ou "Android e versão lite", com as telas de `docs/img/`.
  Desde 06/12 inclui a Nina.
- **[Vagão feminino e Nina](docs/mulheres/index.html)** (desde 06/12,
  `docs/mulheres/`, `pagina_nina` no `site.py`, dados em
  [`tools/site_nina.json`](tools/site_nina.json)): o vagão feminino da Linha Sul
  (regras, fiscalização, "Se passar mal" desde 10/12, números, falas de
  passageiras) e depois a Super NINA
  (o que é, passo a passo, de onde veio, números), a Estação da Mulher na
  Parangaba, 4 vídeos, fotos livres da Linha Sul (as oficiais só por link,
  sem licença livre), a rede de apoio com telefone que liga num toque e todas
  as fontes. **Cada frase leva a sua fonte ao lado** (`"fonte"` = chave em
  `"fontes"`), número de jornal com o período e quem informou, e aviso quando
  os números não se somam. No topo, o botão do WhatsApp e "Está acontecendo
  agora? Procure um funcionário"; a parte da Nina repete o botão. O número vem
  do `regras.json` ("nina"), o mesmo do app. No menu do topo de todas as
  páginas, **Vagão Feminino** (`#vagao`) e **Nina** (`#nina`) levam a ela;
  no rodapé, "Vagão feminino e Nina". Para caber no celular (≤ 440 px), o
  ícone do canto sai e o botão "Horários agora" vira "Horários"
  (`.so-largo` no `site.css`). Conferida em 06/12/2026; rever a cada 6 meses
  ou com notícia nova.
- **Passagem para a Play Store** (`docs/play/`, feita à mão, `noindex`): o
  link da Play na bio do Instagram não abre no Android (o toque não faz nada,
  23/11; o navegador do Instagram não entrega `play.google.com` ao app da
  loja). Use `metrocearahorarios.com.br/play/?de=instagram`:
  no Android a página chama a loja por `intent://` (com a loja na web como
  reserva) e mostra o botão "Abrir na Play Store"; no iPhone vai direto à lite; no
  computador, à loja na web, com "Tem iPhone? Use a versão lite" embaixo (desde
  03/12, para quem abre a mensagem no WhatsApp Web). `?de=` vira `utm_source` no referrer da loja.
  Testado na bio em 23/11: abre a Play Store. Desde então os convites da lite
  (`PLAY_STORE` em `docs/horarios/app.js`, `?de=lite`, também na mensagem de
  compartilhar) e o botão `#baixar` da página principal (`?de=site`) passam
  por ela; o `downloadUrl` dos dados estruturados segue com a loja direto.
- **[Perguntas frequentes](docs/perguntas-frequentes/index.html)**: 10 dúvidas
  (domingo e feriado, horários, passagem e meia, integração, bike, elevador,
  passei mal ou preciso de ajuda, horário exato, instalar/sem internet/iPhone, se é do Metrofor), com a fonte
  de cada resposta (`fontes` do `regras.json`) e dados estruturados `FAQPage`.
  Passagem, integração, bike e horários saem dos dados; o texto das outras
  fica em `pagina_faq`. A de ajuda (desde 10/12) diz para avisar um
  funcionário, conta o atendimento a quem passa mal e indica o CVV (188); por
  cuidado, não traz números de casos de suicídio. Link em "Dúvidas" no menu do computador e no rodapé.
- **[Passatempos](docs/passatempos/index.html)**: Caça-estações e Cruzadinha
  (ver [Passatempos](#passatempos)). Fora do menu e do sitemap, `noindex`;
  chega-se pelo Mais do app e da lite e pela parada 6 do passeio. Cada jogo é um arquivo único, com os
  dados dentro (histórias com as palavras escolhidas à mão; grades montadas
  por gerador a partir de um banco de palavras com dica escrita à mão).
- **[História do app](docs/historia/index.html)**: a linha do tempo das
  versões, dia a dia, em cinco fases (cada uma com a cor de uma linha do mapa),
  com quatro marcos no topo (primeira versão, lite, site, Play Store). O
  conteúdo fica em [`tools/site_historia.json`](tools/site_historia.json),
  escrito para o passageiro (sem bastidores nem números de commits), até a
  1.99. **As versões seguintes entram sozinhas a cada bump**: o `site.py` lê
  `fastlane/metadata/android/pt-BR/changelogs/<versionCode>.txt` das versões
  que ainda não estão no JSON (data = commit que criou o arquivo; versões do
  mesmo dia viram uma parada) e põe na fase `fase_automatica`. Por isso o
  changelog do bump também é o texto do site. Para reescrever uma versão à mão,
  mova-a para uma fase do JSON. A tarefa `site.yml` roda quando muda um
  changelog. Link no rodapé de todas as páginas.
- **Gerado por [`tools/site.py`](tools/site.py)**, a partir do `regras.json`
  e da grade comum (`normais`) de dia útil e sábado do ramo `dados`. O que é
  fixo vai escrito no HTML; as próximas partidas e os avisos cada página busca
  no navegador ([`docs/site/agora.js`](docs/site/agora.js) e
  [`docs/site/inicio.js`](docs/site/inicio.js)) com o **mesmo código da lite**
  (`docs/horarios/dados.js`) — mudou esse arquivo, confira o site também. Na página
  principal, o gerador só troca os trechos `<!--gerado:nome-->…<!--/gerado:nome-->`
  (mapas, lista da busca, número de estações e linhas). Também reescreve o
  `sitemap.xml`. A tarefa [`site.yml`](.github/workflows/site.yml) roda sozinha
  quando muda o `regras.json` e toda segunda, para pegar a grade comum, e só
  publica se o conteúdo mudou (a data de geração sozinha não conta). Por isso a
  `main` pode ganhar commits "Site: dados atualizados": faça `git pull --rebase`
  antes de publicar. Para gerar à mão:

  ```bash
  python3 tools/site.py          # baixa a grade do ramo dados
  python3 tools/site.py /tmp/d   # ou usa uma pasta gerada pelo build_web_data.py
  ```

  Os nomes que o GTFS escreve sem acento são corrigidos só no site (`NOMES`);
  quais estações têm o nome escrito no mapa e de que lado ficam `ROTULOS`,
  `ESQUERDA`, `ACIMA` e `ABAIXO`. O visual mora em
  [`docs/site/site.css`](docs/site/site.css), com tema escuro.
- **Fotos das estações** (desde 07/11): 409 fotos de 44 estações, do
  [Wikimedia Commons](https://commons.wikimedia.org/wiki/Category:Fortaleza_Metro)
  (CC BY-SA e CC0; a maioria de Joelkaula e Ruan Moreira).
  [`tools/site_fotos.py`](tools/site_fotos.py) percorre as categorias de cada
  estação, baixa em 960 px, grava em WebP sem os metadados do arquivo (some o
  GPS) em `docs/img/estacoes/<estação>/`, faz uma cópia da capa em JPG para a
  prévia de link e escreve `tools/site_fotos.json` com autor, licença, link e
  data. Só aceita CC BY, CC BY-SA, CC0 e domínio público; pula foto cujo nome
  diz que é de outra estação (categoria trocada no Commons). Escolhas feitas
  olhando: `CAPA` (a primeira) e `NO_FIM`. Na página, as 4 primeiras ficam no
  topo e as outras no fim, carregando só ao rolar (`FOTOS_NO_TOPO` no
  `site.py`); cada uma com autor, licença e mês, como a licença pede. Rodar de
  novo baixa só o que é novo e apaga o que saiu do Commons:

  ```bash
  python3 tools/site_fotos.py && python3 tools/site.py
  ```
- **Visto em campo** (desde 10/12): o que quem faz o guia observou na estação,
  com fotos dele, fica em `EM_CAMPO` no [`tools/site.py`](tools/site.py) e vira a
  seção "visto em campo" da página da estação. A página sempre diz que a fonte é
  o próprio autor, em campo, e não um aviso do Metrofor. As fotos ficam em
  `docs/img/guia/<estação>/`, fora de `docs/img/estacoes/` (que o `site_fotos.py`
  limpa), em WebP de 960×720, sem os metadados da câmera e com rostos borrados.
  Os originais ficam em `referencias/`, fora do git. A primeira é a
  Parangaba: bloqueios separados por sentido e o pedido ao segurança se entrar do
  lado errado (fotos de 09/12/2026).
- **Vídeos do YouTube** (desde 15/11): 33 vídeos públicos, escolhidos à mão,
  em [`tools/site_videos.json`](tools/site_videos.json). Cada vídeo tem `linhas`
  (slug da página da linha onde aparece, na seção "Vídeos") e `capitulos`
  (`inicio` em segundos e as `estacoes` cuja página ganha a seção "Em vídeo",
  abrindo o vídeo naquele momento; `inicio` 0 sem `titulo` = vídeo inteiro da
  estação). As viagens do canal Arlindo Pereira têm capítulo por estação (Linha
  Sul, VLT Aeroporto e as duas de Sobral): 44 das 62 estações têm vídeo.
  Critério: viagens e estações em operação, de preferência recentes; sem
  reportagem de obra nem vídeo anterior a 2019. **Privacidade:** a miniatura
  fica no site (`docs/img/videos/<id>.jpg`, a `hqdefault` do YouTube, baixada
  uma vez à mão) e o [`docs/site/video.js`](docs/site/video.js) só troca pelo
  vídeo (`youtube-nocookie.com`) no toque; sem JS, o link abre no YouTube. A
  política de privacidade diz isso. Para pôr um vídeo, acrescente o bloco no
  JSON, baixe a miniatura e rode o `site.py`; o site.yml também roda quando o
  JSON muda (mas não baixa a miniatura).
- **O trem na literatura** (desde 15/11): página `literatura/` (link no rodapé)
  e bloco "Na literatura" nas linhas e estações ligadas a cada trecho, de
  [`tools/site_literatura.json`](tools/site_literatura.json): Iracema (notas
  sobre Porangaba, Mocoribe e Pacatuba), O Quinze, Luzia-Homem, crônicas de
  Rachel de Queiroz, Wilton Bezerra e Pedro Salgueiro, o cordel do centenário
  da estação do Crato e as ações de leitura do Metrofor (das notícias). Cada
  trecho foi conferido no texto original e é citação curta, com autor e
  fonte; obras em domínio público levam ao texto inteiro (Wikisource). A
  busca de 15/11 não achou literatura sobre o metrô e os VLTs atuais: tudo é
  dos trens antigos que andavam nas mesmas linhas.
  **Destaque:** o trecho marcado em `epigrafe` abre a página da estação ou
  da linha, logo abaixo do nome; o trilho da linha marca com "📖 literatura"
  as estações que têm trecho; a página principal tem o cartão "O trem na
  literatura" com um trecho por dia (`trecho_do_dia` no `site.py`, a troca
  diária fica no `docs/site/inicio.js`); "Literatura" no menu do topo
  (só no computador).
  **Artes** (desde 15/11): no mesmo JSON, `artes` (murais, exposições,
  trens pintados, estações antigas que viraram espaço de arte, música;
  `grupo` estacoes | trens | espacos | musica, sempre com data e fonte,
  porque exposição acaba e mural desbota) e `quem_da_nome` (Chico da Silva,
  Rachel de Queiroz, José de Alencar), que aparece na faixa do topo no lugar
  da epígrafe. A página virou "O trem na literatura e nas artes" (mesmo
  endereço `literatura/`) e as estações ganham o bloco "Na arte"; no
  trilho, a marca virou "📖 cultura".
- **Por que esse nome?** (desde 15/11): seção na página de cada estação e a
  página `nomes-das-estacoes/` (link no rodapé), de
  [`tools/site_nomes.json`](tools/site_nomes.json). Só entra o que tem fonte
  (Wikipédia, Diário do Nordeste, Assembleia Legislativa, TJCE, O Povo,
  Diocese de Sobral): 33 das 62 estações. As origens prováveis sem fonte e as
  não encontradas ficam listadas em `pendentes`, e a página diz "ainda não
  achamos" e convida a contar pelo WhatsApp.
- **História da estação** (desde 19/12): bloco logo depois do nome, com crédito
  e link para quem contou (`HISTORIA_ESTACAO` no `site.py`). A primeira é a da
  Conjunto Esperança, conquistada pelos moradores (Patrimônio para Todos).
- **Fortaleza de metrô** (desde 15/11): guia para quem visita em
  `fortaleza-de-metro/` (no menu do computador e um atalho em "Explore" na
  página inicial): antes de sair (domingo sem metrô, sábado mais curto,
  passagens, sinal fraco no subterrâneo), chegando pelo aeroporto e pela
  rodoviária, onde os trilhos chegam e onde não chegam, os roteiros
  (`fortaleza-de-metro/aeroporto-mucuripe/` e `.../centro-historico/`) e
  dois "em breve". Os textos ficam em
  [`tools/site_turismo.json`](tools/site_turismo.json), mas tudo o que muda
  vem de marcadores que o `site.py` preenche a cada geração: `{pe:Lugar}`
  (minutos a pé, dos lugares do `regras.json`), `{km:Lugar}`,
  `{intervalo:Linha}` (um sentido só), `{horario:Linha}`, `{sabado:Linha}`,
  `{paradas:Linha|De|Até}` e `{passagem:Linha}`; marcador que não se resolve
  derruba a geração, para não publicar dado errado. A história de cada
  roteiro puxa da literatura, das artes e dos nomes; os vídeos, do
  `site_videos.json`.
- **Linha Leste (em obras)** em `linhas/linha-leste/` e um cartão na lista
  de linhas e no guia: previsão (fim de 2028), andamento com data e fonte,
  as 8 estações previstas (Sé, Luíza Távora e Leonardo Mota voltaram ao
  projeto; licitadas em 2026), os túneis, a história da obra. Não tem horário
  nem passagem. A cada notícia nova (o vigia abre issue), atualizar
  `linha_leste` no JSON, com a data de quando o número foi dito, não a de
  quando o vídeo ou a matéria foi publicado.
- **Prévia de link** (a imagem que aparece ao mandar o endereço no WhatsApp):
  `docs/img/previa.png`, 1200×630, com o nome e o mapa de Fortaleza. Sai de
  [`tools/site_previa.py`](tools/site_previa.py), que monta a página com o
  mesmo mapa do `tools/site.py` e tira o print com o Chrome sem janela
  (`python3 tools/site_previa.py`). O WhatsApp guarda a prévia antiga por um
  tempo; para ver a nova logo, mande o link com algo no fim (`?v=2`).
- **Google Search Console** (desde 07/11): propriedade "Prefixo do URL"
  `https://giovanildo.github.io/metro-ceara-horarios/` (o endereço antigo;
  o domínio novo precisa de propriedade própria), verificada pelo arquivo
  [`docs/googlee146230595bf6c09.html`](docs/googlee146230595bf6c09.html) —
  **não apague esse arquivo**: sem ele, o Google desfaz a verificação. O
  `sitemap.xml` foi enviado lá; o relatório Desempenho mostra por quais
  pesquisas as pessoas chegam às páginas.

**Domínio próprio (13/12/2026):** o site e a lite ficam em
`metrocearahorarios.com.br`, registrado no registro.br (vence em 11/12/2027;
renovar antes). O DNS é o do próprio Registro.br: quatro registros A e quatro
AAAA para os IPs do GitHub Pages, `www` em CNAME para `giovanildo.github.io` e
um TXT `_github-pages-challenge-giovanildo` que prova ao GitHub que o domínio é
da conta (não apague). O arquivo [`docs/CNAME`](docs/CNAME) diz ao GitHub Pages
qual domínio servir; o endereço `giovanildo.github.io/metro-ceara-horarios/`
redireciona (301) para o mesmo caminho no domínio novo, então QR codes e links
antigos continuam valendo. A lite no domínio novo é outra origem para o
navegador: o que estava salvo nela (Casa, Trabalho, recentes) não vem junto.

O endereço mais antigo, `giovanildo.github.io/metro-fortaleza-horarios/`, é servido
pelo repositório [`metro-fortaleza-horarios`](https://github.com/giovanildo/metro-fortaleza-horarios),
que só leva ao endereço novo: qualquer caminho (inclusive `/app/` e as âncoras)
vai para o mesmo caminho aqui, e o service worker de quem instalou a versão
lite antiga se desliga e abre a nova. Não apague esse repositório enquanto
houver QR codes ou links antigos por aí.

**A versão lite é a porta de entrada.** A instalação de um APK de fora da loja
mostra avisos que espantam o usuário comum; a versão lite abre na hora, sem
nenhum. Por isso o botão principal da página é **"Horários agora"**
(`app/`), e o secundário, **"App para Android"**, desce até o bloco
`#baixar`. A página não oferece mais instalar o APK direto (desde 27/10):
o bloco `#baixar` da seção "Como instalar o app completo" leva à Play Store
(botão **"▶ Baixar na Play Store"**, desde 11/11/2026, quando o app foi
publicado; antes convidava a ser testador beta pelo WhatsApp) e avisa quem
tem o APK do GitHub que precisa desinstalar antes de instalar pela loja.
O vídeo de instalação do Android saiu da página; o do iPhone ficou. O "Divulgar o app" do app Android também leva à
versão lite; o QR (desde a 1.115) passa pela `/play/`: Play Store no Android, lite no iPhone. Dentro dela, uma linha fixa no topo da tela inicial convida a
baixar o app completo ("No app completo, o celular avisa a hora de descer. Baixe
na Play Store ›" no Android, com ✕ para fechar; "Tem Android? Baixe o app
completo na Play Store ›" nos outros aparelhos, sem ✕) e abre a página da loja
(`PLAY_STORE` em `docs/horarios/app.js`; a dica de Sua viagem, o Mais e o texto de
compartilhar também levam a ela). Tem
as marcações que o Google e as redes sociais leem (título, descrição, Open
Graph com `img/previa.png` de 1200×630 para a prévia do link no WhatsApp,
dados estruturados `SoftwareApplication`, `robots.txt` e `sitemap.xml`).

A **política de privacidade** (`docs/privacidade.html`, link no rodapé da página,
na tela Sobre da versão lite e na tela Sobre do app — a Play Store exige o link
também dentro do app) cobre o app e a versão lite: sem cadastro, anúncios ou
rastreadores; a posição do GPS é usada só no aparelho; a internet serve para baixar os
horários e as regras. Desde 30/12/2026 ela explica também o
[modo cooperativo](#modo-cooperativo-29122026) (a partir da 1.169, desligado de fábrica): o que sai, o que não
sai, onde fica e por quanto tempo. É o link exigido pela Play Store — ao mudar algo que
trate dados, atualize a página (e a data) antes.

As capturas em `docs/img/tela-*.jpg` e em `fastlane/…/phoneScreenshots/` são
as mesmas da loja (`tools/play/imagens/tela-*.png`, 1080×1920); ao refazer
essas, refaça aquelas. As de `docs/img` são reduzidas a 540×960 (JPEG); na Play, a
troca é à mão, no Console.

A 3 (o trajeto com o aviso para descer) foi refeita em 30/12/2026, com o modo único; é também a do
tour do app (`res/drawable-nodpi/tour_modo_viagem.webp`, 540×960).
Para repetir: emulador com `adb shell wm size 1080x1920`, uma viagem Benfica → Vila
Pery com os horários da grade, e `geo fix` em cada estação **antes** da hora dela; se o
relógio chega primeiro, o aviso sai com "(pela tabela de horários)". No fim,
`wm size reset` e `auto_time 1`.

## Publicando uma versão no GitHub

A release é assinada com uma chave própria, que fica **só na máquina de quem
publica** (`~/.android/metro-ceara-release.jks`), com as senhas em
`keystore.properties` na raiz — os dois fora do git. **Guarde uma cópia do
`.jks` e das senhas num lugar seguro**: sem eles, as próximas versões não
instalam por cima, e cada pessoa teria que desinstalar o app.

```bash
./gradlew assembleRelease            # app/build/outputs/apk/release/app-release.apk
./gradlew -Ptestadores bundleRelease # a versão dos convidados do teste interno da Play; nunca promover para todos
cp app/build/outputs/apk/release/app-release.apk metro-ceara.apk
gh release create vX.Y metro-ceara.apk --notes-file notas.md
```

O arquivo vai sempre com o nome `metro-ceara.apk`, para o link
`releases/latest/download/metro-ceara.apk` (e o QR code) nunca mudarem.

## Publicação na Play Store

**No ar desde 11/11/2026**, em produção, só no Brasil: <https://play.google.com/store/apps/details?id=io.github.giova.metroceara>.
O acesso à produção foi concedido no dia seguinte ao pedido (depois dos 14 dias
de teste fechado com 12 testadores); a 1.98 foi aprovada em ~25 min. O teste
fechado continua, com os mesmos testadores, para receber versões antes de
todo mundo. O Console avisa que o AAB não tem símbolos de depuração nativos:
a única biblioteca nativa é a do AndroidX (`libandroidx.graphics.path.so`), que
já vem sem símbolos, então não há o que enviar.

Em 17/11/2026 uma atualização foi rejeitada pela Política de declarações
enganosas: a descrição citava `https://www.ce.gov.br/metrofor/` como fonte, e
o robô do Google não abre esse endereço porque o servidor manda o certificado
HTTPS sem a cadeia intermediária. A descrição passou a ter o aviso "não
representa o Metrofor, o Governo do Ceará nem nenhum órgão público" no topo e
fontes que passam na verificação (`info.metrofor.ce.gov.br` e o portal de
dados abertos da Prefeitura). Link do `ce.gov.br` não vai em texto da loja
(veja [`loja.md`](tools/play/loja.md)).

Em 23/11/2026 veio a mesma rejeição com os links abrindo, do Brasil e do
exterior: o texto colava pontuação nos links (`…bicicletar.` e `…gtfs_file).`
dão 404) e o `gtfs_file` só baixa um .zip. As fontes viraram uma lista, um link
por item com espaço depois, só com páginas. Antes de colar um texto no Console:

```bash
python3 tools/links_da_loja.py   # testa os links como o robô do Google
```

O vigia roda o mesmo teste todo dia. Se a Play rejeitar com o teste passando, o
caminho é a contestação, com a saída do teste como prova.

O material para o Play Console fica em [`tools/play/`](tools/play/):

- [`loja.md`](tools/play/loja.md) — tudo o que o Console pede, pronto para
  colar: nome ("Metrô Ceará (não oficial)": sem o "não oficial" o Google
  recusou o título em 15/11/2026 por falsificação de identidade; "horários" e
  "Fortaleza" ficam na descrição curta), descrições curta e completa,
  categoria e contato, e as respostas de cada formulário de "Conteúdo do app"
  (política de privacidade, anúncios, classificação, público-alvo 13+,
  segurança dos dados — até a 1.168, **não coleta**; desde a 1.169, **localização exata,
  opcional**, por causa do modo cooperativo —, app governamental — não —, e a
  justificativa do serviço em primeiro plano com localização do aviso de descer e
  a declaração da localização exata, `ACCESS_FINE_LOCATION`, que a política de
  escopo mínimo de localização exige até 27/01/2027 e foi enviada em 03/12/2026),
  além da mensagem para convidar os testadores do teste fechado.
- `imagens/` — ícone 512×512 (PNG com transparência), gráfico de recursos
  1024×500 e 7 capturas 1080×1920 (a loja exige proporção 16:9 ou 9:16; as telas
  de 1080×2400 são cortadas embaixo): tela inicial, estação (Parangaba, com o vagão
  feminino), aviso de descida, widget, aviso da hora de sair, viagem com integração e
  "sentado, pelo terminal" (refeitas na 1.108, 21/11; a 3, a 4 e a 6 são de antes); o site usa as 7, com o widget em 2º lugar. Na do widget, a ponta dos ícones de
  outros apps, que sobra no corte de 1920, foi coberta com o fundo logo acima. A tela do aviso de descida é a tela real da
  viagem com o cartão real da notificação, recortado da barra de notificações,
  colado no topo como o balão que aparece no aparelho.
- `video-modo-viagem.mp4` — a viagem acompanhada, ainda com as telas de antes da 1.169 (iniciar, notificação fixa,
  tela bloqueada, aviso de descida), para subir no YouTube como "não listado" e
  pôr o link na declaração do serviço em primeiro plano.
- [`exportar-chave.sh`](tools/play/exportar-chave.sh) — exporta a chave de
  assinatura do APK do GitHub para a Play Store usar a mesma (Play App
  Signing com chave própria), com o `pepk.jar` e a chave pública que o
  Console fornece. Ferramenta, chave pública e o zip exportado ficam fora do
  git.

O pacote da loja é o AAB: `./gradlew bundleRelease` →
`app/build/outputs/bundle/release/app-release.aab`, assinado com a mesma chave
do APK. O app não tem nada que a análise costuma barrar: fala com o site do
Metrofor com a verificação normal de certificado e não pede doação.

## Publicação no F-Droid

O app **não está** no [F-Droid](https://f-droid.org) e não há envio planejado: ele está na
Play Store, e o APK sai nas Releases. O preparo fica guardado, caso alguém peça. O F-Droid
compila a partir deste repositório, e o que já está pronto aqui é:

- **Textos e imagens da loja** em `fastlane/metadata/android/pt-BR/`: título,
  descrições, ícone, capturas de tela e `changelogs/<versionCode>.txt`.
- **A receita** em `fdroid/io.github.giova.metroceara.yml`, para copiar
  para `metadata/` no [fdroiddata](https://gitlab.com/fdroid/fdroiddata).
- **Uma tag por versão** (`v1.7`, …): com `UpdateCheckMode: Tags`, o F-Droid
  acha versões novas sozinho.

Para cada versão nova: subir `versionCode`/`versionName`, escrever
`changelogs/<versionCode>.txt`, criar a tag `vX.Y` e dar push com `--tags`.

Para o primeiro envio, alguém com conta no GitLab faz um fork do fdroiddata,
copia a receita e abre um *merge request* (o guia é
[Submitting to F-Droid](https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/)).
Duas coisas para explicar no pedido: o `app/src/main/assets/metrofor.db` é
**dado**, não código — é gerado por `tools/build_db.py` a partir do GTFS público
e serve só de reserva, porque o app baixa os horários do dia sozinho; e o
build usa AGP 9 com `compileSdk` 37, que o servidor de build do F-Droid precisa
suportar.

## Licença

Copyright (C) 2026 Giovanildo

Este programa é software livre: você pode redistribuí-lo e/ou modificá-lo sob
os termos da Licença Pública Geral GNU, conforme publicada pela Free Software
Foundation, na versão 3 da licença ou (a seu critério) qualquer versão
posterior.

Este programa é distribuído na esperança de que seja útil, mas **sem nenhuma
garantia**, nem mesmo a garantia implícita de comercialização ou adequação a
um fim específico. Veja a [Licença Pública Geral GNU](LICENSE) para mais
detalhes.

### Nome e ícone

A licença cobre **o código**, não a identidade do app. O nome "Metrô Ceará" e
o ícone (o trem sobre a renda com a jandaia) não fazem parte da GPL: quem
distribuir uma cópia ou uma versão modificada, em loja de aplicativos ou em
qualquer outro lugar, deve usar outro nome e outro ícone. Citar o projeto pelo
nome ("baseado no Metrô Ceará") é permitido. Detalhes em [NOTICE](NOTICE).

### Sobre os dados

A licença acima cobre **o código**, não os dados. O `metrofor.db` versionado
aqui é gerado a partir de fontes públicas de terceiros, cada uma com seus
próprios termos:

- **Horários e estações do metrô** — feed GTFS publicado pelo
  [Metrofor](https://www.ce.gov.br/metrofor/gtfs/), empresa do Governo do
  Estado do Ceará, sob licença Creative Commons Attribution.
- **Cores das linhas** — mapas oficiais da rede afixados nas estações
  ([site do Metrofor](https://www.ce.gov.br/metrofor/mapas/)).
- **Endereços e passagens** — páginas das linhas no
  [site do Metrofor](https://www.ce.gov.br/metrofor/linhas/).
- **Posição de algumas estações de Sobral e do Cariri** — © colaboradores do
  [OpenStreetMap](https://www.openstreetmap.org/copyright) (ODbL).
- **Estações do Bicicletar** — GeoJSON publicado pela AMC no
  [portal de dados abertos da Prefeitura de Fortaleza](https://dados.fortaleza.ce.gov.br/organization/amc).

Este é um app **não oficial**, sem vínculo com o Metrofor, a AMC, a Prefeitura
de Fortaleza ou o Governo do Ceará.

### Sobre o nome e a marca

"Metrofor" é o nome da Companhia Cearense de Transportes Metropolitanos. O app
cita o nome **só para dizer de onde vêm os dados** (uso nominativo): ele se
chama "Metrô Ceará", não usa "Metrofor" no nome nem no ícone, não reproduz
o logotipo, e traz o aviso de não oficial na tela inicial e na tela Sobre. As
cores das linhas são as do mapa afixado nas estações e servem só para
identificá-las. Quem for publicar o app em loja deve manter esses cuidados —
nome, ícone e descrição sem sugerir vínculo oficial.

Pelo mesmo motivo, o app **não segue o manual de identidade visual do Governo
do Ceará** (2023–2026: brasão, assinatura "CEARÁ – Governo do Estado", fontes
Kanit e Maitree, grafismo verde e laranja). Avaliado em out/2026, ele faria o
app parecer oficial — o que a Play Store não aceita sem comprovação — e vale
só até o fim da gestão. A identidade do app é própria: o ícone de renda com a
jandaia e o vermelho do app.

Onde há espaço, o nome vem acompanhado da linha "Fortaleza · Cariri ·
Sobral", e as descrições citam as três cidades, para a busca.

### Ícone

O trem sobre uma toalhinha de renda de bilro, com a jandaia-verdadeira (ave
símbolo do Ceará) pousada nele e as três faixas das linhas embaixo. A figura é
descrita uma vez só em [`tools/icone/icone.py`](tools/icone/icone.py), que gera
`tools/icone/icone.svg`, o vetor do Android 7 (`drawable/ic_launcher.xml`), o
ícone adaptável do Android 8+ (`drawable-anydpi-v26/ic_launcher.xml`, com fundo
e frente: o desenho encolhe para a zona segura e preenche o círculo, o squircle
ou o quadrado de cada aparelho) e os PNGs do site, da versão lite, da loja e
do F-Droid
(precisa do Google Chrome). Depois, `python3 tools/play/destaque.py` refaz o
gráfico de recursos da loja e a prévia de link do site, e
`python3 tools/video/qr_stories.py` os stories. O ícone da notificação continua
sendo só a silhueta do trem.
