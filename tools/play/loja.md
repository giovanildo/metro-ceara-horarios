# Play Store — textos e respostas para o Play Console

Tudo o que o Play Console pede, pronto para colar. Os campos estão na ordem do
Console. As regras mudam: se algum campo não bater com o que está aqui, siga o
Console.

## Criar app

- **Nome do app:** Metrô Ceará (não oficial)
- **Idioma padrão:** Português (Brasil) – pt-BR
- **App ou jogo:** App
- **Gratuito ou pago:** Gratuito
- **Declarações:** aceitar as políticas e as leis de exportação dos EUA.

## Página principal da loja (Crescimento > Presença na loja > Página principal)

**Nome (até 30 caracteres):**

```
Metrô Ceará (não oficial)
```

O título precisa se distanciar do oficial: "Metrô Ceará Fortaleza horários"
(sem "não oficial") foi recusado em 15/11/2026 por falsificação de identidade
(nome de órgão de governo sem distanciamento). Com "(não oficial)" sobram 17
caracteres, então "horários" e "Fortaleza" ficam na descrição curta, que também
conta na busca. Se um dia trocar, a alternativa é "Metrô Fortaleza (não
oficial)" (29).

**Descrição curta (até 80 caracteres):**

```
Horários do metrô e VLT de Fortaleza, Cariri e Sobral e aviso antes da estação.
```

**Descrição completa (até 4.000 caracteres):**

O texto fica num lugar só,
[`fastlane/metadata/android/pt-BR/full_description.txt`](../../fastlane/metadata/android/pt-BR/full_description.txt)
(HTML simples, que o Console aceita). Copie o arquivo inteiro.

Regras que o Google cobra (Política de declarações enganosas, app com
informação de governo):

- **Aviso de não oficial no topo**, fácil de ver: "Não representa o Metrofor,
  o Governo do Ceará nem nenhum órgão público."
- **Fontes oficiais com links que funcionam.** O robô do Google confere o
  certificado HTTPS de forma estrita. Em 17/11/2026 a atualização foi
  rejeitada ("Link da fonte corrompido ou inacessível") porque a descrição
  citava `https://www.ce.gov.br/metrofor/`: o servidor do `ce.gov.br` manda o
  certificado sem o intermediário (Amazon RSA 2048 M01). O navegador do celular
  completa sozinho, o robô não. **Nunca pôr link do `ce.gov.br` em texto da
  loja**; usar a página de horários `https://info.metrofor.ce.gov.br/horarios`
  e o Bicicletar `https://dados.fortaleza.ce.gov.br/dataset/estacoes-bicicletar`.
  Em 23/11/2026 veio a mesma rejeição com links que abriam: o texto colava
  pontuação no link (`…bicicletar.`, `…gtfs_file).`, que dão 404) e o
  `gtfs_file` só baixa um .zip. Agora cada link fica sozinho num item, com
  espaço depois, e só links que abrem uma página. Dentro do
  app, da lite e do site os links do `ce.gov.br` continuam (lá abrem no
  navegador).
- Antes de enviar, testar cada link sem desligar a verificação:
  `python3 tools/links_da_loja.py` testa todos os textos de
  `fastlane/metadata/android/` (certificado verificado, página HTML e não
  download, nada de pontuação colada). O vigia roda o mesmo teste todo dia e
  abre uma issue `loja:*` quando um link quebra. Se a Play rejeitar com o
  teste passando, contestar com a saída do teste em vez de mexer no texto.

**Gráficos:**

- Ícone do app: `tools/play/imagens/icone-512.png` (512×512, PNG 32 bits)
- Gráfico de recursos: `tools/play/imagens/destaque-1024x500.png`
- Capturas de tela do telefone: `tools/play/imagens/tela-*.png` (1080×1920, proporção 9:16 exigida)

**Categoria e contato (Página da loja > Configurações da loja):**

- **Categoria:** Mapas e navegação
- **Tags:** transporte público, horários
- **E-mail:** giovanildos@gmail.com
- **Site:** https://metrocearahorarios.com.br/
- **Telefone:** deixar em branco (opcional)

## Conteúdo do app (Política > Conteúdo do app)

| Formulário | Resposta |
|---|---|
| **Política de privacidade** | https://metrocearahorarios.com.br/privacidade.html |
| **Acesso ao app** | Todas as funcionalidades estão disponíveis sem restrições de acesso (sem login). |
| **Anúncios** | Não, o app não contém anúncios. |
| **Classificação do conteúdo** | Categoria: "Referência, notícias ou educação" (ou "Utilitário/produtividade"). Responder **não** a violência, sexo, linguagem, drogas, jogos de azar, interação entre usuários, compartilhamento de localização com outros usuários e compras. Resultado esperado: Livre. |
| **Público-alvo e conteúdo** | Faixa etária: **13 a 15, 16 a 17 e 18 ou mais** (não marcar menores de 13: isso ativa as regras de apps para crianças). O app não é atraente principalmente para crianças. |
| **App de notícias** | Não. |
| **Apps governamentais** | **Não** é desenvolvido por ou em nome de órgão de governo. |
| **Recursos financeiros** | O app não oferece recursos financeiros. |
| **Saúde** | Não é app de saúde. |
| **ID de publicidade** | Não usa o ID de publicidade. |

### Segurança dos dados

**Muda com a 1.169 (modo cooperativo).** Até a 1.168 a resposta era "não coleta". Atualizar no Console **junto com o envio
da 1.169**, com a política nova já no ar (`docs/privacidade.html`).

| Pergunta | Resposta |
|---|---|
| O app coleta ou compartilha algum dos tipos de dados exigidos? | **Sim** |
| Os dados são criptografados em trânsito? | **Sim** (HTTPS) |
| O app permite criar conta? | **Não** |
| Dá para pedir a exclusão dos dados? | Os dados não dizem de quem são, então não há como achar os de uma pessoa; cada viagem se apaga sozinha em 7 dias. Escolher a opção de exclusão automática (até 90 dias), se o formulário mostrar; senão, "Não". |
| Tipo de dado | **Localização › Localização exata** (o nome da estação e a hora mostram onde a pessoa esteve, mesmo sem a posição do GPS) |
| Coletado ou compartilhado? | **Coletado.** Compartilhado: **não** |
| Processado de forma efêmera? | **Não** (fica 7 dias) |
| Obrigatório ou opcional? | **Opcional**: vem desligado, e o app funciona igual sem ele |
| Finalidade | **Funcionalidade do app** |

Por que o resto continua fora do formulário:

- A posição do GPS é usada só no aparelho e nunca sai dele: pela definição da Google, dado processado só no dispositivo não
  conta como "coletado".
- O download dos horários não envia nada que identifique a pessoa. O endereço de conexão serve só para barrar excesso de envios.
- O registro de viagem e as redes Wi-Fi aprendidas (códigos das redes, estação e um código sorteado na instalação) só saem por
  e-mail que a própria pessoa envia pelo app de e-mail dela, depois de ver o texto inteiro.
- O código sorteado de cada viagem não é um ID do aparelho: muda a cada viagem.

### Permissões de serviço em primeiro plano (localização)

Tipo: **Localização** (`FOREGROUND_SERVICE_LOCATION`). Texto da justificativa:

```
O app usa a localização num serviço em primeiro plano em duas funções, sempre iniciadas por um toque da pessoa:
1) Aviso de descer: depois que a pessoa escolhe o destino e toca em "Me avise a hora de descer", o app acompanha a viagem de metrô ou VLT e avisa antes da estação dela, inclusive com a tela desligada. Uma notificação fixa mostra o destino e a hora prevista, com o botão "Encerrar", e o serviço termina sozinho ao chegar.
2) Botão ↻ do widget da tela inicial: ao tocar, o app pega a localização uma vez (no máximo 20 segundos, com a notificação "Procurando onde você está…") para mostrar no widget os horários da estação mais perto, e encerra em seguida.
A posição é usada só no aparelho e não é enviada para ninguém. Só se a pessoa ligar o modo cooperativo, que vem desligado, o app envia o nome das estações por onde o metrô passou e a hora. O app não pede a localização "o tempo todo".
```

- **Vídeo:** link do YouTube (não listado) com `tools/play/video-modo-viagem.mp4`. Ele ainda mostra a tela de antes da 1.169
  (botão "Iniciar modo viagem"); a função é a mesma. Refazer com `tools/video/build_fgs.py` se a Google pedir.
- Até a 1.168 havia um item 3, o modo alarme (`ArrivalAlarmService`), que saiu na 1.169: tirar do texto no Console.
- Impacto se a tarefa for adiada/interrompida: a pessoa perde o aviso de descer (o relógio do sistema ainda toca com a última
  previsão); no widget, ele continua mostrando a estação anterior, de onde a pessoa já saiu.

### Permissões de localização (localização exata)

Política de escopo mínimo de localização: quem pede `ACCESS_FINE_LOCATION` precisa
declarar o motivo até 27/01/2027 (o Console mostra 28/01), senão não consegue
lançar atualizações. **Enviada em 03/12/2026**, em análise. O Console resume a
mudança como "Permissões de localização em segundo plano", mas o app não pede
`ACCESS_BACKGROUND_LOCATION`.

- **Recursos do usuário:** Pesquisar nas proximidades (estação mais perto, no app e
  no ↻ do widget), Navegação (aviso de descer, com o trajeto) e Fronteira geográfica virtual (aviso
  ao chegar perto da estação de descida). **Rastreamento em tempo real fica
  desmarcado**: o app não mostra a posição a ninguém (o Avisar alguém manda só a
  previsão de chegada).
- **Por que a aproximada não serve:** as estações ficam a cerca de 1 km uma da
  outra, e a localização aproximada erra até ~2 km.
- **Botão de localização:** só é obrigatório para targetSdk 37+ (o app está no
  36). Ao subir o targetSdk, ele serve para a busca da estação, mas não para o
  aviso de descer, que precisa de posições seguidas com a tela desligada.

Texto do motivo (nomes da 1.169; o enviado em 03/12 ainda dizia "Modo viagem" — trocar se o Console pedir ajuste ou reabrir o formulário):

```
O Metrô Ceará mostra os horários do metrô e do VLT do Ceará (Fortaleza, Cariri e Sobral). A localização é usada só em funções que a pessoa aciona, e o app funciona sem ela: a pessoa pode escolher a estação manualmente.

1) Estação mais próxima. Ao abrir o app ou tocar no botão de atualizar do widget, o app pega a posição uma vez para mostrar os horários da estação mais perto. As estações ficam a cerca de 1 km uma da outra, e várias a menos que isso. A localização aproximada (ACCESS_COARSE_LOCATION) pode errar em até cerca de 2 km. Nesse caso o app mostraria outra estação e, com ela, horários errados, às vezes até do sentido ou da linha errada.

2) Aviso de descer. A pessoa escolhe o destino e toca em "Me avise a hora de descer". O app acompanha o metrô estação por estação e avisa antes da estação de descida, inclusive com a tela desligada, por meio de um serviço em primeiro plano com notificação fixa visível. Para saber entre quais estações o trem está, e avisar a tempo de a pessoa se preparar para descer, é preciso precisão de dezenas de metros. Com a localização aproximada, o trem pareceria parado ou pularia estações, e o aviso chegaria tarde ou na estação errada. O acompanhamento termina sozinho ao chegar ao destino.

Sobre o botão de localização: hoje o app é destinado ao Android 16 (API 36). Quando passar a ser destinado ao Android 17, o botão serve para a busca da estação mais próxima, que é um uso único. Mas ele não atende ao aviso de descer, que precisa de posições seguidas durante toda a viagem (de alguns minutos até cerca de uma hora), com a tela desligada e sem a pessoa tocar no celular.

O app não pede localização em segundo plano (ACCESS_BACKGROUND_LOCATION). A posição é usada só no aparelho e não é enviada a servidores nem a terceiros. A única exceção é quando a própria pessoa decide mandar por e-mail o registro de uma viagem, que ela confere antes de enviar. Se a pessoa ligar o modo cooperativo, que vem desligado, o app envia o nome das estações por onde o metrô passou e a hora, sem a posição.

Política de privacidade: https://metrocearahorarios.com.br/privacidade.html
```

## Assinatura (Configuração > Integridade do app)

"Usar outra chave" > "Exportar e enviar uma chave do Java keystore" — siga
`tools/play/exportar-chave.sh`. Assim a loja usa a mesma chave do APK do
GitHub, e quem já instalou recebe as atualizações da loja.

## Teste fechado

- Criar a faixa **Teste fechado**, enviar `app/build/outputs/bundle/release/app-release.aab`
  (gerado com `./gradlew bundleRelease`).
- Países: Brasil.
- Testadores: lista de e-mails (contas Google) ou um Grupo Google; pelo menos
  12, recomendável 15–20. Eles precisam aceitar o convite pelo link e manter o
  app instalado por 14 dias seguidos.
- Notas da versão: o changelog da versão, de `fastlane/metadata/android/pt-BR/changelogs/`.

**Mensagem para convidar testadores:**

```
Oi! Fiz um app gratuito com os horários do metrô e do VLT de Fortaleza (não oficial), e preciso de testadores para publicá-lo na Play Store. É só: 1) me passar o e-mail da sua conta Google; 2) tocar no link que eu mandar e em "Tornar-se testador"; 3) instalar pela Play Store e deixar instalado por 14 dias, abrindo de vez em quando. Se puder, me conte o que achou. Valeu!
```
