# Dados do Metrofor que embasam o app

Fatos e números de fontes públicas do Metrofor e do Governo do Ceará, consultados
em out/2026, que explicam decisões do app. Os documentos originais (PDFs,
planilhas, prints) ficam numa pasta local `referencias/`, fora do git: não são
nossos para republicar, somam mais de 500 MB e alguns trazem dados pessoais
(lista de credenciados com CPF, endereços de entrevistados). Aqui vão só os
números agregados, com a fonte de cada um.

## Fontes

| Fonte | Onde |
|---|---|
| GTFS oficial (licença Creative Commons Attribution) | [ce.gov.br/metrofor/gtfs](https://www.ce.gov.br/metrofor/gtfs/) → `info.metrofor.ce.gov.br/gtfs_file` |
| Painel de estatísticas (Looker Studio; transcrito em 30/10/2026) | [ce.gov.br/metrofor/institucional/estatisticas](https://www.ce.gov.br/metrofor/institucional/estatisticas/) |
| Relatórios de demanda trimestrais (2022–3º tri/2025) e Pesquisa Origem-Destino da Linha Sul 2022 | mesma página, subpáginas |
| Cartas anuais de políticas públicas e governança (2020–2025), relatórios de sustentabilidade, planejamento estratégico 2021 | [ce.gov.br/metrofor/governanca/relatorios](https://www.ce.gov.br/metrofor/governanca/relatorios/) |
| Demonstrativo de receitas, custos e despesas | [ce.gov.br/metrofor/governanca/demonstracoes-contabeis](https://www.ce.gov.br/metrofor/governanca/demonstracoes-contabeis/) |
| Convênio 01/2026 com o Sindiônibus, relatórios do SIC 2014–2025, atas dos conselhos | [ce.gov.br/metrofor/acesso-a-informacao](https://www.ce.gov.br/metrofor/acesso-a-informacao/) |
| Tabelas de preço, regulamento de negócios 2026, concessão de mídias | [ce.gov.br/metrofor/negocios](https://www.ce.gov.br/metrofor/negocios/) |
| Mapas oficiais da rede (2025) | [ce.gov.br/metrofor/mapas](https://www.ce.gov.br/metrofor/mapas/) |
| Notícias (operações especiais) | [ce.gov.br/metrofor](https://www.ce.gov.br/metrofor/) — lidas por `tools/operacoes.py` |

O site do governo envia o certificado TLS sem o intermediário: para baixar com
verificação, junte o intermediário da Amazon (`crt.r2m01.amazontrust.com/r2m01.cer`,
DER → PEM) ao repositório de CAs do sistema e use `curl --cacert`. Não desligue a
verificação.

## O sistema

| Linha | Veículo | Extensão | Estações | Funcionamento | Passagem (2025–26) |
|---|---|---|---|---|---|
| Sul (Linha 1, vermelha) | Trem Unidade Elétrica (TUE), 2 unidades = 1.780 lugares | 24,1 km, via dupla | 20 (4 subterrâneas) | seg–sáb, 5h30–23h | R$ 3,60 (meia R$ 1,80) |
| Oeste (Linha 2, verde) | VLT diesel, 4 carros = 756 lugares | 19,5 km, via singela | 10 | seg–sáb, 5h30–19h55 | R$ 1,00 |
| Nordeste / Parangaba–Mucuripe (Linha 3, azul) | VLT diesel | 13,3 km, via dupla | 11 | seg–sáb, 5h30–23h09 | gratuita (implantação) |
| Ramal Aeroporto (Linha 5, laranja) | VLT | 2,4–2,5 km | 2 | desde fev/2026 | — |
| Sobral, Norte (laranja) e Sul (vermelha) | VLT diesel, 378 lugares | 12,5 km (13,9 km na carta anual) | 12 | seg–sáb, 5h30–23h | R$ 1,00 |
| Cariri (vermelha) | VLT diesel, 378 lugares | 13,6 km | 9 | seg–sex 6h–19h, sáb 6h–13h30 | R$ 1,00 |

Domingo: sem operação, salvo operação especial (eleição, ENEM, eventos) — embora
o GTFS diga que há. A Linha Sul teve em média 134 viagens programadas por dia em 2025.
A Linha Leste (Centro–Papicu, 7,3 km, 8 estações previstas) está em obras: 50%
pronta em set/2026, entrega prevista para o fim de 2028. Detalhes e fontes em
`tools/site_turismo.json`, seção `linha_leste`.

**Cores.** O mapa oficial afixado nas estações numera e colore as linhas
(tabela acima). O GTFS usa outras cores (Nordeste e Aeroporto roxos, Oeste
verde-limão, Sobral Norte azul, Cariri verde); o app usa as do mapa
(`regras.json`, seção `cores`).

## Demanda

**Passageiros por ano** (painel; 2026 = jan–set):

| 2017 | 2018 | 2019 | 2020 | 2021 | 2022 | 2023 | 2024 | 2025 | 2026 |
|---|---|---|---|---|---|---|---|---|---|
| 9,29 mi | 13,23 mi | 16,74 mi | 9,57 mi | 12,28 mi | 15,73 mi | 16,85 mi | 16,68 mi | 16,50 mi | 12,09 mi |

**Média por dia útil:** 58.899 (2023, máximo da série), 58.106 (2024),
57.302 (2025), 56.569 (2026) — estável, com leve queda. Em 2026: Linha Sul
33.536, Nordeste 14.241, Oeste 4.900, Sobral 2.459, Cariri 1.324.

**Pessoas, não embarques (estimativa nossa, 21/11/2026):** os números acima contam
embarques. Com ida e volta, os 56,6 mil por dia útil são **~28 mil pessoas por dia**.
Como 64% usam de 4 a 6 vezes por semana (OD 2022) e o resto menos, as pessoas
distintas num mês devem ficar em **60–80 mil**. Com ~80% de Android, o teto teórico
do app fica em 45–55 mil; um app de transporte bom costuma alcançar 10–20% do
público, o que dá um teto realista de **5–10 mil ativos/mês**.
Não há dado oficial de pessoas distintas; dá para pedir ao SIC o número de
cartões distintos usados por mês.

**Embarques por estação desde 2017** (milhões; painel):

- **Linha Sul** (82,5 mi): José de Alencar 15,3 · Parangaba 8,9 · Maracanaú 7,7 ·
  Esperança 6,3 · Benfica 5,9 · São Benedito 5,3 · Carlito Benevides 4,7 ·
  Virgílio Távora 4,5 · Aracapé 4,1 · Rachel de Queiroz 3,4 · Manoel Sátiro 2,6 ·
  Jereissati 2,4 · Vila Pery 2,2 · Mondubim 1,9 · Porangabussu 1,9 · Alto Alegre 1,4 ·
  Couto Fernandes 1,3 · Juscelino Kubitschek 1,2 · Chico da Silva 1,2 · Padre Cícero 0,34.
- **Nordeste** (24,8 mi): Parangaba 7,5 · Papicu 3,3 · Antônio Sales 2,0 · Vila União 2,0 ·
  Iate 1,9 · Borges de Melo 1,8 · São João do Tauape 1,7 · Montese 1,5 ·
  Pontes Vieira 1,3 · Mucuripe 0,90 · Expedicionários 0,72.
- **Oeste** (17,9 mi): Moura Brasil 4,3 · Caucaia 2,7 · Jurema 2,1 · São Miguel 1,7 ·
  Araturi 1,5 · Álvaro Weyne 1,4 · Parque Albano 1,2 · Antônio Bezerra 1,2 ·
  Conjunto Ceará 0,91 · Padre Andrade 0,90.
- **Sobral** (9,2 mi): Boulevard do Arco, Campo dos Velhos, Cohab III e José Euclides
  (~1,0–1,45 cada) à frente; Dom José, Dom Expedito e Novo Recanto (~0,37) por último.
- **Cariri** (3,8 mi): Crato 1,16 · Juazeiro 0,65 · Fátima 0,50 · Teatro 0,46 ·
  Padre Cícero 0,29 · Muriti 0,29 · Escola 0,21 · Antônio Vieira 0,16 · São José 0,11.

As 6 primeiras da Linha Sul somam 60% dela; as 4 subterrâneas (José de
Alencar, São Benedito, Benfica, Chico da Silva), 34%.

**Quando e para onde** (relatório de demanda do 3º tri/2025):

- Pico das 6h às 8h e das 16h às 19h (45% da demanda); hora mais cheia, 17h–18h.
- Terça é o dia mais cheio; sábado tem ~13% da semana (Cariri 8,7%); domingo, "inexpressivo".
- Viagem média: Linha Sul 12,7 km (60% até ~13 estações); Sobral 2,7 km (~3 estações).
- Pares mais comuns na Linha Sul: José de Alencar–Esperança 5,4%, –Aracapé 4,2%,
  Parangaba–Maracanaú 3,8%, José de Alencar–Maracanaú 3,4%, Parangaba–José de Alencar 3,1%.
- 44% das viagens da Linha Sul ligam Fortaleza e Maracanaú.
- Tendência (3º tri 2025 × 2024): Nordeste +9%, Sul +1,4%, Oeste −13%, Cariri −7,6%, Sobral −32%.
- Bicicletas levadas nos trens, jan–set/2025: 30.709 (Sul 20.466, Nordeste 9.456,
  Sobral 787), +35% no ano.
- Embarques por hora em ago/2019 (apresentação do edital de Wi-Fi): às 6h lideram
  Maracanaú, Carlito e Esperança; às 18h, José de Alencar, São Benedito e Parangaba.

**Pesquisa Origem-Destino da Linha Sul 2022** (1.731 entrevistas, ~23 mil viagens/dia
expandidas): 64% usam de 4 a 6 vezes por semana; 62,5% chegam a pé (ônibus 12,4%,
carro 9,6%); a pé até a estação, mediana de 580 m, 75% até 1 km, 90% até 1,8 km;
31% com renda familiar de até 1 salário mínimo; 84% pagam inteira; 22% vão para a
José de Alencar.

## Qualidade da operação

| Pontualidade | 2019 | 2020 | 2021 | 2022 | 2023 |
|---|---|---|---|---|---|
| Linha Sul | 96,70 | 98,08 | 98,48 | 96,27 | 97,09 |
| Linha Oeste | 96,13 | 93,25 | 95,75 | 96,04 | 94,09 |
| Cariri | 95,43 | 92,94 | 97,82 | 93,92 | 94,24 |
| Sobral | 88,87 | 92,73 | 78,28 | 84,94 | 81,43 |
| Nordeste | 98,33 | 95,52 | 92,34 | 94,59 | 86,01 |

Regularidade (viagens feitas) em 2023: Sul 98,36, Oeste 99,76, Cariri 94,89,
Sobral 98,25, Nordeste 99,77 (carta anual 2023). O acompanhamento da operação
é por rádio, sem rastreamento digital dos trens (planejamento estratégico 2021).

## Passagem e bilhetagem

- Sem reajuste desde 2019. A passagem cobriu ~11% da receita em 2025
  (R$ 29,4 mi de bilhetes × R$ 237,3 mi de subvenção do Estado).
- Hoje só a Linha Sul e Sobral têm catraca eletrônica (cartões do Metrofor);
  pagamento em dinheiro ou Pix. Nas 4 estações subterrâneas o sinal do
  celular falha; Wi-Fi nas estações só existe como chamamento a empresas (2019, 2024).
- **Convênio 01/2026 com o Sindiônibus** (abr/2026): o Metrofor vai usar a
  bilhetagem dos ônibus em todas as linhas (Vai&Vem, Bilhete Único Metropolitano,
  vale-transporte, estudante, gratuidades), para integração tarifária e operacional
  com os ônibus. Quando entrar em operação, a seção `passagem` do `regras.json` muda.
- **Parangaba tem bloqueios separados por sentido** (observação de campo, fotos de
  09/12/2026): placa vermelha "Sentido Centro" (para Chico da Silva) e placa azul
  "Sentido Maracanaú" (para Carlito Benevides), em lados diferentes da estação. Quem
  entra pelo lado errado não precisa pagar de novo: pede ao segurança e ele deixa
  passar para o outro lado. Isso não está escrito em nenhuma fonte oficial que
  consultamos. Em 02/12/2026, num teste de campo, o erro veio do costume (sentido de
  sempre trocado): a integração Nordeste → Sul levou ~39 min em vez de 2, com um
  metrô perdido e passagem paga duas vezes. Está no site, na página da estação
  (seção "visto em campo", com as fotos e a fonte dita).

## Tags das notícias do site

- Conferido em 27/11/2026 pela API do WordPress: só 37 das 300 notícias mais
  recentes (mai/2020 a nov/2026) têm tags, e 16 das 34 de 2026. A mesma notícia
  de feriado ora vem só com `metrofor`, ora sem nada, e há tag com erro
  (`Operaççao Especial`). Em 2025, duas notícias têm hashtags do Instagram como
  nome da tag (`#LinhaSul #ArteNoMetro…`, `#crochetaço…`). A Black Friday
  (26/11/2026) é a única com `blackfriday`.
- Por isso as tags **não servem de critério**: o `tools/operacoes.py` continua
  lendo título e texto, e "Todas as notícias" (1.122) não depende delas.

## Volumes e compras

- O Guia do Passageiro só dava as medidas: embalado, altura + largura +
  comprimento até 160 cm e nenhum lado acima de 80 cm.
- A notícia de 26/11/2026 (Black Friday) trouxe pela primeira vez o horário:
  segunda a sexta das 9h às 15h e das 20h até o encerramento, sábado das 15h até o
  encerramento. Mochila, bolsa e mala podem em qualquer horário. São as mesmas
  janelas da bike na Sul e na Nordeste. Não há notícia anterior com esse horário
  entre as 1.168 guardadas. No app, o horário está no bloco `volumes` do
  `regras.json` (desde a 1.121).
- A mesma notícia lista shoppings perto das estações, com distância: Benfica (ao
  lado), Parangaba (300 m), Centro Fashion pela Moura Brasil (650 m), Iandê pela
  Caucaia (650 m), North Maracanaú (700 m), RioMar Kennedy pela Álvaro Weyne (1 km)
  e Iguatemi Bosque pela Antônio Sales (1,7 km).

## Procedimento de acesso e uso do sistema (POP)

- Em nov/2026 o Guia do Passageiro ganhou um link para o **POP-EST-000-003-02**
  ("Acesso de usuários e uso correto do sistema", revisão 02, aprovada em
  08/11/2023; PDF digitalizado de 16 páginas). É a norma interna em que o guia se
  baseia. O texto do guia não mudou. O PDF está no vigia (`guia_pop` em
  `tools/paginas.py`).
- Bate com o app: medidas dos volumes (160 cm somados, nenhum lado acima de 80
  cm), horário dos volumes (o anexo traz as janelas de 20h e de sábado; o item
  7.3 fala só em 9h–15h), mochila e mala a qualquer hora, bike convencional com 4
  por viagem, cão-guia.
- Novidades levadas ao "O que pode levar" em 28/11/2026: patinete comum ou
  elétrico de 2 rodas dobrado em capa com alça (a qualquer hora; com assento ou
  off-road, nunca); bike dobrável em bolsa fechada não conta nas 4 por viagem;
  bodyboard (96–110 cm) no horário dos volumes; skate e patins sem andar na
  estação; sem camisa, sem calça ou em roupa de banho não entra.
- Ficaram de fora do app: gaiola só embalada, colchão só o de berço dobrado,
  manequim só o busto, bagagem que uma pessoa só não carrega ou sacola arrastada
  no chão não passa, exemplos de proibidos (ferramentas, madeira, mesas e
  cadeiras, peixe e carne) e a tabela de eletrônicos que cabem (TV 32" = 144 cm,
  micro-ondas 25 L = 140, ventilador de coluna = 144).

## Acolhimento e emergências

Notícia do Metrofor de 09/12/2026, [Empatia no transporte público melhora rotina de passageiros e salva vidas](https://www.ce.gov.br/metrofor/2026/12/09/empatia-no-transporte-publico-melhora-rotina-de-passageiros-e-salva-vidas/).
Fala só do metrô de Fortaleza e região (Sul, Oeste, Nordeste), não de Sobral nem do Cariri.

- Quem precisa de ajuda (o exemplo é um casal com deficiência visual): o
  funcionário recebe na entrada, leva ao elevador, espera o metrô junto e a
  equipe ajuda no desembarque. Seguranças e agentes de estação se falam pelo
  rádio e acompanham a pessoa no trajeto. Dentro do trem, os agentes pedem que
  liberem o assento preferencial.
- Quem passa mal no trem é levado a uma estação, numa sala reservada, com água
  e acompanhamento; a equipe oferece ambulância. **160 casos** de jan a out/2026.
- Equipes treinadas em primeiros socorros e prevenção ao suicídio; **8 casos**
  de prevenção de jan a out/2026, todos com bom desfecho.
- Números gerais da reportagem: 59 km e 43 estações (bate com a soma das linhas
  Sul, Oeste, Nordeste e Aeroporto), 16 milhões de embarques por ano e 52,8 mil
  por dia. O 52,8 mil fica abaixo dos 56,6 mil por dia útil do painel; parece
  média que inclui o sábado (não conferido).
- No site (10/12/2026): "Precisa de ajuda para embarcar?" nas estações de
  Fortaleza e região e no FAQ; "Se passar mal" na página do vagão feminino; FAQ
  "Passei mal ou preciso de ajuda", com o CVV (188). Os 8 casos de prevenção
  ficaram de fora de propósito. O app não mudou.

## Outros canais de informação

- **Portal de horários e planejamento de viagens** do Metrofor (2025), em
  `info.metrofor.ce.gov.br` — a mesma base do GTFS.
- **"Metrofor App"** oficial só no iPhone (App Store; nota 1,4 em out/2026); não há
  versão para Android. O estudo da concessão de mídias (consulta pública em 2025)
  prevê que a concessionária modernize esse app, com tempo real e publicidade.
- Moovit também mostra metrô e VLT.

### Instagram do Metrofor (@oficialmetrofor) × site

Conferido em 20/11/2026 com prints do perfil (175 posts, 49,6 mil seguidores), por
causa do boato de que o Insta seria "mais atualizado que o site". **Não é**: o site
(`ce.gov.br/metrofor`, lido pelo vigia a cada 30 min) publica antes ou no mesmo dia.

| Assunto | Site | Instagram |
|---|---|---|
| Feriado da Consciência Negra (20/11) | 17/11 | 18/11 |
| Domingos do Enem (08 e 15/11) | 05/11 | 05/11 e 06/11 (+ lembrete em 13/11) |
| Finados (02/11) | antes do feriado | 29/10 |
| Eleições (04 e 25/10) e 12/10 | notícias normais | nenhum post entre 03/07 e o fim da eleição |

- **Na eleição o Insta fica desligado**: comunicado de 03/07/2026 avisa que os perfis
  foram desativados pela lei eleitoral (Lei 9.504/1997). Nesse período, só o site informa.
- **O conteúdo de operação é o mesmo** do site: horário por linha, linhas paradas,
  bike liberada a partir das 9h na Sul e na Nordeste no feriado. A regra da bike de
  20/11 já estava em `datas_especiais` do `regras.json` (branch `dados`), lida da
  notícia do site.
- **Extras só de divulgação** (não mudam horário): cemitérios perto das estações no
  Finados (São José–Parangaba, São João Batista–Chico da Silva/Moura Brasil, São
  Vicente de Paula–Mucuripe, Cágado–Maracanaú, Jardim da Esperança–Jereissati,
  Cigana–Caucaia, com distância a pé), 5 dicas de segurança, Hemoce perto da
  Porangabussu, nostalgia da CBTU, vagão feminino.
- **Ritmo baixo**: uns 2 a 4 posts por mês. As legendas mandam "consultar a
  ferramenta de horários no link da bio ou no site".
- **Linktree da bio** (`linktr.ee/oficialmetrofor`): os mesmos links que a Passagem
  já tem desde a 1.106, mais "Oportunidade de Negócio na Parangaba" e "Cadastro
  Cartão Múltiplo".
- **Comentários**: muita reclamação dos sábados com fim mais cedo antes do Enem
  ("ficar sem metrô pra voltar do trabalho") e de "sem nenhuma circulação de
  informação". O app avisa esses dias com antecedência, o que serve de argumento na
  divulgação.
- **Não conferido**: os stories dos destaques (Linha Sul, Nordeste, Oeste, VLT
  Sobral, VLT Cariri). Se trouxerem avisos de última hora (falha, atraso,
  paralisação) que o site não dá, aí sim valeria acompanhar. Ler o Insta por robô
  é frágil (exige login, muda de formato), então por enquanto a conferência é manual.

## Como os dados viraram decisões no app

| Dado | Decisão |
|---|---|
| GTFS diz que há metrô aos domingos | aviso de domingo; dias de operação especial lidos das notícias |
| GTFS põe estações de Sobral e do Cariri até 2 km fora do lugar | posição corrigida no `regras.json` (OpenStreetMap) |
| Cores do GTFS ≠ mapa das estações | cores do mapa oficial, com tom mais claro no tema escuro |
| 4 estações subterrâneas = 34% dos embarques da Sul; sem sinal nem Wi-Fi | aviso do Pix nessas estações; modo viagem segue pela tabela quando o GPS some |
| Viagem nº 1: periferia da Sul → José de Alencar | prioridade nos testes de campo (aviso de descida no trecho subterrâneo) |
| Parangaba (Sul + Nordeste) é o maior ponto de troca | roteiro com integração e viagem que segue sozinha entre trechos |
| Pico 6–8h e 16–19h, máximo 17–18h | faixas de `pico` do `regras.json` (sentado pelo terminal, tempo de integração) |
| 64% usam de 4 a 6 vezes por semana | widget e lembrete de saída |
| A pé até a estação: 75% até 1 km, 90% até 1,8 km | modo viagem pergunta acima de 1 km e some acima de 3 km |
| Pontualidade baixa na Nordeste (86%) e em Sobral (81%) | modo viagem segue o GPS, não só a grade |
| 31% com renda de até 1 salário mínimo | app leve, funciona sem internet; versão lite no navegador |
| Viagens curtas (≤ 4 estações) são previsíveis | modo viagem não é otimizado para elas; aviso a cada estação cobre quem não conhece a linha |
| Nenhum app do Metrofor no Android | razão de ser deste app |
