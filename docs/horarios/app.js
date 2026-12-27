import {
  agora, bikeAgora, carregar, dataCurta, distancia, falta, hora, infoEstacao, janelasBike, janelasVolumes, noticiasRecentes, metros, minutosAte, passagem,
  diaEspecial, linhaParada, voltaDaSegunda, passagemDaLinha, fonteLinha, proximas, somarDias, veiculo, avisosDaLinha,
  esperasLongas, duracaoCurta, regraBike, nomeOficial, diasDoAviso, avisoCurto, situacaoVisivel, tipoDoDia, diasEspeciais,
} from "./dados.js";
import { PERFIS, Roteador } from "./roteiro.js";
import { destinoIdaVolta, escolherMetro, escolherVia, mesmaEstacao, viagensSugeridas } from "./idavolta.js";
import {
  agruparNormais, diaDaLinha, diaDaSemana, diaDeTodas, diaMes, festaDoDia, intervalosDoSabado, meuDia, nomeDoDia, proximosDias, rotuloDosDias,
  temNovidade, textoDaVolta, textoSemana, todasParadas, volta,
} from "./semana.js";
import { FESTAS } from "./festas.js";
import { aoLado, buscarLugares, caminhada, emojiLugar, longe, metrosAPe, minutosAPe, pertoDaEstacao, serve } from "./lugares.js";

const AQUI_METROS = 1000; // até aqui, o trilho diz "Você está aqui" (padrão do app)
const PERTO_A_PE = 3000; // "Sua ida e volta": até aqui, a pessoa está na estação de casa ou do trabalho (padrão do app)
const PERTO_METROS = 3000; // a segunda estação mais perto aparece até esta distância (padrão do app)
const BICICLETAR_METROS = 3000; // o Bicicletar mais perto aparece até esta distância (padrão do app)
const BICICLETAR_ESTACAO_METROS = 600; // e, contado da estação escolhida, até esta (padrão do app)
const LONGE_DOS_TRILHOS = 30000; // acima disto, a estação mais perto não diz em que rede a pessoa está
/** O texto de "Compartilhar o app": o link vem logo depois (o mesmo texto do app). */
const TEXTO_DIVULGAR = "🚇 Quando passa o próximo metrô? O Metrô Ceará mostra os horários do metrô e do VLT de Fortaleza, do Cariri e de Sobral. Grátis, sem anúncios e sem cadastro. App não oficial.\n\nO link abre a Play Store no Android e o app no navegador no iPhone:";
/** O link que vai com TEXTO_DIVULGAR: a /play/ escolhe pelo celular de quem recebe. */
const LINK_DIVULGAR = "https://metrocearahorarios.com.br/play/?de=lite-passar";
// O app completo está na Play Store desde 11/11/2026. Os convites passam pela página /play/
// (23/11): aberta dentro do Instagram, a lite não consegue abrir play.google.com no Android;
// a /play/ chama a loja por intent://. Endereço completo: o link também vai em mensagens.
const PLAY_STORE = "https://metrocearahorarios.com.br/play/?de=lite";
/**
 * O fim dos textos de compartilhar, o mesmo do app (ShareArrival.footer): um link só, a /play/,
 * que manda o Android para a loja e o iPhone para a lite (quem manda não sabe o celular de quem
 * recebe; até 03/12 iam três links). A [origem] (avisar, estacao, aviso, bike, nome) vai como
 * ?de=lite-<origem>, que a /play/ põe no utm_source: o Play Console mostra de que mensagem veio.
 */
const rodapeLinks = (origem) => [
  "Metrô Ceará, horários do metrô e do VLT (Android e iPhone):",
  `https://metrocearahorarios.com.br/play/?de=lite-${origem}`,
].join("\n");
const PIX = "giovanildos@gmail.com";
const ANDROID = /Android/i.test(navigator.userAgent);
const IPHONE = /iPhone|iPad|iPod/i.test(navigator.userAgent);
// Aberta pelo ícone da tela inicial: não há o que instalar.
const INSTALADA = matchMedia("(display-mode: standalone)").matches || navigator.standalone === true;
/** O pedido de instalação que o Chrome oferece (só no Android, quando ele acha que pode). */
let pedidoInstalar = null;
window.addEventListener("beforeinstallprompt", (e) => {
  e.preventDefault();
  pedidoInstalar = e;
  render();
});
window.addEventListener("appinstalled", () => { pedidoInstalar = null; render(); });
const PROXIMAS = 4;
const tela = document.getElementById("tela");
const janela = document.getElementById("janela");

/** Só uma comodidade: quanto tempo antes avisar, lembrado da última vez. */
const AVISO_PADRAO = 15;
const AVISOS = [5, 10, 15, 20, 30, 45];

const estado = {
  dados: null,
  proximo: null, // a grade do próximo dia com metrô
  comuns: null, // as grades comuns de dia útil e de sábado (buscarComuns)
  pos: null, // { lat, lon }
  localizando: false,
  erroLocal: null,
  config: lerConfig(),
};

// ---------- utilidades

const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

function lerConfig() {
  try {
    return { antes: AVISO_PADRAO, ...JSON.parse(localStorage.getItem("config") || "{}") };
  } catch {
    return { antes: AVISO_PADRAO };
  }
}

function salvarConfig() {
  try { localStorage.setItem("config", JSON.stringify(estado.config)); } catch { /* segue */ }
}

// A cor do mapa oficial (regras.json "cores"); sem ela, a do GTFS. No tema escuro,
// o azul e o verde do mapa ficam apagados e usam o tom "escuro".
function cor(linha) {
  const nome = linha.nome.trim().toLowerCase();
  const c = Object.entries(estado.dados?.regras?.cores || {}).find(([n]) => n.trim().toLowerCase() === nome)?.[1];
  const escuro = matchMedia("(prefers-color-scheme: dark)").matches;
  return "#" + ((c && (escuro ? c.escuro || c.claro : c.claro)) || linha.cor);
}

/** O link curto embaixo de uma informação ("Fonte ›"); tocar abre a janela com a origem e as datas. */
function fonte(id, estilo = "", rotulo = null) {
  const f = id === "bike-hoje" ? { rotulo: "Fonte" } : fonteLinha(estado.dados?.regras, id, agora().data);
  return f ? `<p class="fonte" style="${estilo}"><a href="#" data-fonte="${esc(id)}">${esc(rotulo || f.rotulo)} ›</a></p>` : "";
}

/** A janela da fonte. "bike-hoje": a regra de bike do dia especial, que vem da notícia do dia. */
function abrirFonte(id) {
  const { regras } = estado.dados;
  const t = agora();
  const f = id === "bike-hoje"
    ? { titulo: "Bike no metrô hoje", fatos: ["Fonte: notícia do Metrofor de hoje · vale só para hoje"], link: regras?.operacoes?.[t.data]?.link }
    : fonteLinha(regras, id, t.data);
  if (!f) return;
  janela.innerHTML = `<h3>${esc(f.titulo)}</h3>${f.fatos.map((x) => `<p style="margin:6px 0">${esc(x)}</p>`).join("")}
    ${f.detalhe ? `<p class="dica">${esc(f.detalhe)}</p>` : ""}
    <div class="acoes"><button class="botao secundario" id="fechar-fonte">Fechar</button>
      ${f.link ? `<a class="botao" href="${esc(f.link)}" target="_blank" rel="noopener">Abrir a fonte</a>` : ""}</div>`;
  janela.showModal();
  janela.querySelector("#fechar-fonte").onclick = () => janela.close();
}
document.addEventListener("click", (e) => {
  const a = e.target.closest("[data-fonte]");
  if (!a) return;
  e.preventDefault();
  abrirFonte(a.dataset.fonte);
});

/** A pessoa está escolhendo algo (janela aberta ou campo em uso): não redesenhar agora. */
function ocupado() {
  return janela.open || document.getElementById("mais")?.open || document.activeElement?.matches("select, input");
}

// ---------- localização

/**
 * A mesma regra do app: a posição nova fica de fora se for menos precisa que a atual,
 * enquanto a atual for recente; depois disso, só entra se mostrar outro lugar.
 */
function posicaoPior(atual, nova) {
  if (nova.precisao <= Math.max(atual.precisao, 30)) return false;
  if (nova.em - atual.em <= 120000) return true;
  return distancia(atual.lat, atual.lon, nova.lat, nova.lon) <= nova.precisao * 2;
}

function localizar() {
  if (!("geolocation" in navigator)) {
    estado.erroLocal = "Este navegador não informa a localização.";
    render();
    return;
  }
  estado.localizando = true;
  estado.erroLocal = null;
  render();
  navigator.geolocation.watchPosition(
    (p) => {
      const nova = { lat: p.coords.latitude, lon: p.coords.longitude, precisao: p.coords.accuracy, em: Date.now() };
      const antes = estado.pos;
      estado.localizando = false;
      if (antes && posicaoPior(antes, nova)) return;
      estado.pos = nova;
      try { localStorage.setItem("localizacao", "sim"); } catch { /* segue */ }
      // Redesenhar no meio de uma escolha fecharia a lista: só se andou de verdade.
      const andou = !antes || distancia(antes.lat, antes.lon, nova.lat, nova.lon) > 20;
      if (andou && !ocupado()) render();
    },
    (e) => {
      estado.localizando = false;
      estado.erroLocal = e.code === 1
        ? "Sem permissão de localização. Libere nas configurações do navegador para ver a estação mais perto."
        : "Não deu para achar sua localização agora. Tente de novo em um lugar aberto.";
      render();
    },
    { enableHighAccuracy: true, maximumAge: 10000, timeout: 30000 },
  );
}

// ---------- partidas

/**
 * Domingo sem operação anunciada pelo Metrofor: metrô e VLT não circulam, embora o
 * GTFS traga a grade de dia útil. Nenhum horário aparece (hora na tela dá a impressão
 * de que hoje tem metrô): só o aviso e a hora em que volta na segunda.
 */
function domingoSemOperacao(t = agora()) {
  return t.diaSemana === 0 && !estado.dados.regras?.operacoes?.[t.data];
}

/** O primeiro horário de segunda na estação (minutos), para o aviso de domingo; undefined se não se sabe. */
function primeiroDeSegunda(linhaId, stopId) {
  const g = estado.proximo;
  const linha = g?.linha(linhaId);
  if (!linha || !g.estacoes[stopId]) return undefined;
  const v = g.sentidosDePartida(linha, stopId).map((s) => g.partidas(s, stopId)[0]).filter((m) => m !== undefined);
  return v.length ? Math.min(...v) : undefined;
}

/** Como a linha volta na segunda, em frase; só faz sentido no domingo e na véspera dele. */
function fraseDaSegunda(linhaId, stopId, verbo) {
  const t = agora();
  const data = somarDias(t.data, t.diaSemana === 6 ? 2 : 1);
  return voltaDaSegunda(estado.dados.regras, data, estado.dados.grade.linha(linhaId)?.nome, primeiroDeSegunda(linhaId, stopId), verbo);
}

/** Linha parada hoje pelo aviso do Metrofor (Natal, Ano-Novo, sábados sem VLT no interior). */
function paradaHoje(linha, t = agora()) {
  return linhaParada(estado.dados.regras, t.data, linha.nome || "");
}

/**
 * Linha parada hoje: quando ela volta, como no app (25/12/2026). O primeiro dia, nos próximos
 * 7, em que ela roda (pula domingo sem operação e outros dias parados); a hora só quando se sabe.
 */
function fraseDaVolta(linha, stopId, de = 1) {
  const t = agora();
  const regras = estado.dados.regras;
  const nomes = ["no domingo", "na segunda", "na terça", "na quarta", "na quinta", "na sexta", "no sábado"];
  const dataDoProximo = somarDias(t.data, estado.dados.proximoEhSegunda ? 2 : 1);
  for (let i = de; i < de + 7; i++) {
    const data = somarDias(t.data, i);
    const dia = (t.diaSemana + i) % 7;
    const op = regras?.operacoes?.[data];
    if (dia === 0 && !op) continue;
    if (linhaParada(regras, data, linha.nome || "")) continue;
    const [, m, d] = data.split("-").map(Number);
    const quando = i === 1 ? "amanhã" : `${nomes[dia]} (${d}/${m})`;
    if (op && !op.normal && !op.grade_comum) return `Volta ${quando}, com horário especial: veja o aviso do Metrofor.`;
    const primeiro = data === dataDoProximo ? primeiroDeSegunda(linha.id, stopId) : undefined;
    return primeiro === undefined ? `Volta ${quando}.` : `Volta ${quando}, a partir das ${hora(primeiro)}.`;
  }
  return "";
}

function partidasComAmanha(linha, sentido, stopId) {
  const g = estado.dados.grade;
  // Domingo sem operação e linha parada hoje: nenhum horário de hoje (25/12/2026).
  const hoje = domingoSemOperacao() || paradaHoje(linha) ? [] : g.partidas(sentido, stopId);
  let amanha = null;
  // Amanhã domingo: nada de horários de amanhã na lista; o fim do dia diz a segunda.
  // Amanhã com a linha também parada: nada de amanhã.
  const paradaAmanha = linhaParada(estado.dados.regras, somarDias(agora().data, 1), linha.nome || "");
  const ga = estado.dados.proximoEhSegunda || paradaAmanha ? null : estado.proximo;
  if (ga) {
    const s = ga.linha(linha.id)?.sentidos.find((x) => x.id === sentido.id);
    if (s) amanha = ga.partidas(s, stopId);
  }
  return { hoje, amanha };
}

/**
 * A notícia do Metrofor que explica a operação especial de hoje (e a de amanhã):
 * a manchete; tocar abre o dia em Feriados e dias especiais, onde estão cada linha e o link
 * da notícia. Com [minhas] (as linhas da pessoa, na tela inicial), o aviso que não a afeta
 * fica em uma linha. Com [depoisDe] ("AAAA-MM-DD"), só os que começam depois desse dia.
 */
function avisosMetrofor(soHoje = false, soProximos = false, minhas = null, depoisDe = "") {
  return estado.dados.avisos.filter((n) => (!soHoje || n.hoje) && (!soProximos || !n.hoje) && n.dias[0] > depoisDe).map((n) => {
    const curto = avisoCurto(estado.dados.regras, n.dias, minhas);
    if (curto) {
      const dias = n.hoje ? "Hoje" : diasDoAviso(n.dias, agora().data).replace(/^./, (c) => c.toUpperCase());
      return `<p class="aviso-metrofor"><a class="aviso-curto" href="#/dias-especiais/${esc(n.dias[0])}"><strong>${dias}:</strong> ${curto} ›</a></p>`;
    }
    const texto = `<strong>Metrofor, ${diasDoAviso(n.dias, agora().data)}:</strong> ${esc(n.titulo)}`;
    // O aviso pronto para mandar a um grupo (só o que muda o horário).
    const mandar = n.normal ? "" : BOTAO_COMPARTILHAR(textoOperacao(n));
    return `<p class="aviso-metrofor"><a href="#/dias-especiais/${esc(n.dias[0])}">${texto} ›</a></p>${mandar}`;
  }).join("");
}

/** As outras notícias do Metrofor, só para quem escolheu "Todas as notícias" (Mais → Notícias do Metrofor). */
function noticiasMetrofor() {
  if (estado.config.noticias !== "todas") return "";
  const t = agora();
  return noticiasRecentes(estado.dados.regras, t.data).map((n) => {
    const [, m, d] = n.data.split("-").map(Number);
    const dia = n.data === t.data ? "hoje" : n.data === somarDias(t.data, -1) ? "ontem" : `${d}/${m}`;
    const texto = `<strong>Metrofor, ${dia}:</strong> ${esc(n.titulo)}`;
    return /^https:\/\//.test(n.link || "")
      ? `<p class="aviso-metrofor"><a href="${esc(n.link)}" target="_blank" rel="noopener">${texto} ›</a></p>`
      : `<p class="aviso-metrofor">${texto}</p>`;
  }).join("");
}

/** Item do Mais: só as notícias que mudam o horário (padrão) ou todas. */
function telaNoticias() {
  const atual = estado.config.noticias === "todas" ? "todas" : "operacao";
  const opcoes = [
    ["operacao", "Só as que mudam o horário", "Feriado, Enem, eleição e linha parada, quando o Metrofor anuncia. É o padrão."],
    ["todas", "Todas as notícias", "Também as outras notícias do site do Metrofor dos últimos 7 dias, na tela inicial. Tocar abre a notícia."],
  ];
  tela.innerHTML = `<h2 class="titulo-aba">Notícias do Metrofor</h2>
    <p class="dica">O que aparece no topo da tela inicial. Fica só neste aparelho.</p>
    ${opcoes.map(([id, nome, desc]) => `<label class="estilo"><input type="radio" name="noticias" value="${id}" ${id === atual ? "checked" : ""}>
      <span><strong>${nome}</strong><small>${desc}</small></span></label>`).join("")}
    ${atual === "todas" ? `<p class="grupo">Últimos 7 dias</p>${noticiasMetrofor() || `<p class="dica">Nenhuma notícia nova nos últimos 7 dias.</p>`}` : ""}`;
  tela.querySelectorAll('input[name="noticias"]').forEach((i) => i.addEventListener("change", () => {
    estado.config.noticias = i.value;
    salvarConfig();
    telaNoticias();
  }));
}

/** "Último de hoje: 17:12 · primeiro de segunda: 05:44", para quando hoje acabou. */
function fimDoDia(linha, sentido, stopId) {
  const ultimo = domingoSemOperacao() || paradaHoje(linha) ? undefined : estado.dados.grade.partidas(sentido, stopId).at(-1);
  let primeiro;
  const g = estado.proximo;
  const s = g?.linha(linha.id)?.sentidos.find((x) => x.id === sentido.id);
  if (s) primeiro = g.partidas(s, stopId)[0];
  const partes = [];
  if (ultimo !== undefined) partes.push(`Último de hoje: ${hora(ultimo)}`);
  // Amanhã é domingo com operação anunciada (ENEM, eleição) e esta linha roda: o domingo vem antes da segunda.
  const domingo = somarDias(agora().data, 1);
  const domingoEspecial = estado.dados.proximoEhSegunda && diaEspecial(estado.dados.regras, domingo)
    && !linhaParada(estado.dados.regras, domingo, linha.nome || "");
  if (domingoEspecial) {
    const h = Object.entries(estado.dados.regras.operacoes[domingo].horarios || {})
      .find(([n]) => n.trim().toLowerCase() === (linha.nome || "").trim().toLowerCase())?.[1];
    const texto = h ? `amanhã (domingo): das ${h[0]} às ${h[1]}, aproximado`
      : "amanhã (domingo) tem operação especial; o horário sai depois da meia-noite";
    partes.push(partes.length ? texto : texto[0].toUpperCase() + texto.slice(1));
  }
  // Linha parada no próximo dia (Natal, Ano-Novo, sábado sem VLT no interior): não é "horário
  // especial", é "não circula", e diz quando volta (25/12/2026).
  const proximaData = somarDias(agora().data, estado.dados.proximoEhSegunda ? 2 : 1);
  if (linhaParada(estado.dados.regras, proximaData, linha.nome || "")) {
    const texto = `${estado.dados.proximoEhSegunda ? "segunda" : "amanhã"} não circula`;
    partes.push(partes.length ? texto : texto[0].toUpperCase() + texto.slice(1));
    const volta = fraseDaVolta(linha, stopId, estado.dados.proximoEhSegunda ? 3 : 2);
    if (volta) partes.push(volta.replace(/^Volta/, "volta").replace(/\.$/, ""));
    return partes.join(" · ");
  }
  if (primeiro !== undefined) {
    if (domingoEspecial) partes.push(`segunda: ${hora(primeiro)}`);
    else partes.push(`${partes.length ? "p" : "P"}rimeiro de ${estado.dados.proximoEhSegunda ? "segunda" : "amanhã"}: ${hora(primeiro)}`
      + (estado.dados.proximoEhSegunda ? " (domingo, só em operação especial)" : ""));
  } else if (estado.dados.proximoEspecial) {
    const texto = estado.dados.proximoEhSegunda
      ? "segunda o horário é especial e só sai depois da meia-noite de domingo"
      : "amanhã o horário é especial e só sai depois da meia-noite";
    partes.push(partes.length ? texto : texto[0].toUpperCase() + texto.slice(1));
  }
  return partes.join(" · ");
}

/** Um sentido: "sentido" pequeno em cima do nome da ponta, para não parecer uma estação de destino. */
function rotuloSentido(s) {
  return `<span class="sentido"><small>sentido</small>${esc(s.destino)}</span>`;
}

/** Metrô de lado com a seta na frente (abas): o sentido 0 vai para a esquerda. */
function tremDeLado(s, c) {
  return `<svg class="trem${s.id === 0 ? " esq" : ""}" width="36" height="20" viewBox="0 0 40 22" aria-hidden="true">
    <rect x="1" y="3" width="22" height="13" rx="4" fill="${c}"/><rect x="4" y="6" width="4" height="4" rx="1" fill="#fff"/>
    <rect x="11" y="6" width="4" height="4" rx="1" fill="#fff"/><rect x="18" y="6" width="4" height="4" rx="1" fill="#fff"/>
    <circle cx="6" cy="18.6" r="1.9" fill="${c}"/><circle cx="18" cy="18.6" r="1.9" fill="${c}"/>
    <path d="M27 9.5h11M34 5.5l4 4-4 4" stroke="${c}" stroke-width="2.4" fill="none" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
}

/** Seta curva e metrô de frente (cartões): o sentido 0 vira para a esquerda. */
function tremVirando(s, c) {
  return `<svg class="trem${s.id === 0 ? "" : " esq"}" width="40" height="20" viewBox="0 0 44 22" aria-hidden="true">
    <path d="M19 20v-8q0-5-5-5H6" stroke="${c}" stroke-width="3.4" fill="none" stroke-linecap="round" stroke-linejoin="round"/>
    <path d="M0.5 7 8 1v12z" fill="${c}"/><rect x="25" y="1.5" width="15" height="15.5" rx="4" fill="${c}"/>
    <rect x="27.5" y="4" width="10" height="5" rx="1.5" fill="#fff"/><circle cx="28.8" cy="13" r="1.4" fill="#fff"/><circle cx="36.2" cy="13" r="1.4" fill="#fff"/>
    <path d="M27.5 17l-2 4M37.5 17l2 4" stroke="${c}" stroke-width="2" stroke-linecap="round"/></svg>`;
}

/** Sentido no cartão: a seta curva com o metrô e o rótulo. */
function sentidoNoCartao(s, linha) {
  return `<span class="sentido-cartao">${tremVirando(s, cor(linha))}${rotuloSentido(s)}</span>`;
}

/** As abas dos sentidos como um trilho: a estação é a bolinha no meio (no terminal, na ponta). */
function trilhoDeSentidos(linha, stopId, sentidos, sentido) {
  const c = cor(linha);
  const unico = sentidos.length === 1 ? sentidos[0] : null;
  const ponto = !unico ? "meio" : unico.id === 0 ? "dir" : "esq";
  return `<nav class="trilho" style="--cor-linha:${c}"><span class="ponto-estacao ${ponto}"></span>${sentidos.map((s) => {
    const esq = s.id === 0, ativa = s === sentido;
    const trem = tremDeLado(s, c);
    return `<a href="#/estacao/${linha.id}/${stopId}/${s.id}" class="${esq ? "esq" : "dir"}${ativa ? " ativa" : ""}${unico ? " unica" : ""}"
      ${ativa ? 'aria-current="true"' : ""}>${esq ? trem : ""}${rotuloSentido(s)}${esq ? "" : trem}</a>`;
  }).join("")}</nav>`;
}

/** "Passa por A, B, C, D… até X · N estações" a partir desta estação (como no app). */
function viaDoSentido(s, stopId) {
  const i = s.estacoes.indexOf(stopId);
  const frente = i < 0 ? [] : s.estacoes.slice(i + 1).map((id) => estado.dados.grade.nome(id));
  if (!frente.length) return "";
  const fim = frente.at(-1), meio = frente.slice(0, -1);
  if (!meio.length) return `Próxima estação: <b>${esc(fim)}</b>, a última`;
  const vistos = meio.slice(0, 4).map(esc), mais = meio.length > 4;
  const nomes = mais || vistos.length === 1 ? vistos.join(", ") : `${vistos.slice(0, -1).join(", ")} e ${vistos.at(-1)}`;
  return `Passa por <b>${nomes}</b>${mais ? "…" : ""} até ${esc(fim)} · ${frente.length} estações`;
}

/** No cartão do início: o tempo que falta grande e a hora embaixo (como no app). */
function partidaGrande(p, minutos, sentido) {
  if (!p) return `<span class="hora">${textoPartida(p, minutos, sentido)}</span>`;
  return `<span class="hora grande"><b>${falta(minutosAte(p, minutos))}</b><small>${hora(p.m)}${p.amanha ? " (amanhã)" : ""}</small></span>`;
}

function textoPartida(p, minutos, sentido) {
  if (!p) return sentido?.naoPublicado ? "horários não publicados" : "sem mais partidas hoje";
  return `${hora(p.m)}${p.amanha ? " (amanhã)" : ""} · ${falta(minutosAte(p, minutos))}`;
}

// ---------- telas

function telaInicio() {
  const { grade } = estado.dados;
  const t = agora();
  // Como no app: Casa e Trabalho, as duas estações mais perto e os avisos do
  // Metrofor. "Para onde você vai?" fica em "Planeje sua viagem" (com Casa e
  // Trabalho de novo) e as linhas em Linhas, na barra de baixo. Dia sem metrô tem tela própria.
  // Os avisos do Metrofor ficam juntos, no topo, antes de tudo.
  const perto = estacoesDoInicio();
  if (semMetroHoje(t)) return telaSemMetro(t, perto[0]);
  // As linhas da pessoa: das estações perto (ou da escolhida), de Casa e de Trabalho. Longe de
  // tudo, null (aviso inteiro): num dia sem VLT, a grade pode vir sem Sobral e o Cariri.
  const minhas = perto[0]?.d > LONGE_DOS_TRILHOS ? null
    : [...perto.map((x) => x.linha), ...Object.values(lerLugares()).map((v) => grade.linha((v || "").split("|")[0]))].filter(Boolean).map((l) => l.nome);
  let html = avisosMetrofor(false, false, minhas) + noticiasMetrofor() + convite();
  // Com a ida e volta pronta, o bloco dela; senão, os atalhos de Casa e Trabalho.
  // A última viagem saiu da tela inicial (03/12): as recentes ficam em Planeje sua viagem.
  const ultima = null;
  // Quem está conhecendo a cidade não precisa dos atalhos de Casa e Trabalho.
  const visitante = lerSobreVoce().frequencia === "conhecendo";
  // Nem quem ainda não definiu nenhum dos dois: "Definir Casa" fica em Planeje sua viagem (como no app).
  const semLugares = !Object.values(lerLugares()).some(Boolean);
  const lugares = blocoIdaVolta(t) ?? (ultima || visitante || semLugares ? "" : atalhosLugares(t));
  // Casa e Trabalho podem ficar recolhidos numa linha "Mostrar", como o saldo dos
  // bancos; a escolha fica guardada até a pessoa tocar de novo.
  if (lugares) {
    const fechado = lerRecolhido().lugares;
    const [a, b] = lugaresAtuais();
    html += fechado
      ? botaoRecolher("lugares", `${a.emoji} ${b.emoji} ${a.nome} e ${b.nome}`, true)
      : botaoRecolher("lugares", "Seus lugares", false) + lugares;
  }

  if (!perto.length) {
    html += `<div class="cartao">
      <p>Veja de uma vez a próxima partida da estação mais próxima de você.</p>
      ${botaoLocalizar("botao")}
      <p style="margin-bottom:0"><a class="link-guia" href="#/minha-estacao"><strong>Escolher minha estação ›</strong></a></p>
      ${faixaViagem(t, ultima, null)}
    </div>`;
  } else {
    const chave = (x) => `${x.linha.id}|${x.id}`;
    const aberta = perto.some((x) => chave(x) === estado.aberta) ? estado.aberta : perto[0] && chave(perto[0]);
    for (const { linha, id, d } of perto) {
      const sentidos = grade.sentidosDePartida(linha, id);
      if (`${linha.id}|${id}` !== aberta) {
        // Compacta: só nome, linha e distância; os horários aparecem ao tocar.
        html += `<div class="cartao compacto"><button class="cabeca-compacta" data-abrir="${linha.id}|${id}">
          <span class="topo-compacto"><strong>${esc(grade.nome(id))}</strong> <span class="ponto" style="background:${cor(linha)}"></span>
            <span class="linha-nome">${esc(linha.nome)} · ${metros(d)} em linha reta</span></span></button></div>`;
        continue;
      }
      // Linha parada hoje (as outras rodam): nenhum horário, só o aviso com a volta.
      const filas = paradaHoje(linha, t) ? [] : sentidos.map((s) => {
        const { hoje, amanha } = partidasComAmanha(linha, s, id);
        const p = proximas(hoje, t.minutos, 1, amanha)[0];
        return { s, p, fim: p ? "" : fimDoDia(linha, s, id), via: viaDoCaminho(linha, s, id) };
      });
      const cabeca = `<h3>${esc(grade.nome(id))} <span class="ponto" style="background:${cor(linha)}"></span>
            <span class="linha-nome">${esc(linha.nome)}</span></h3>
          <span class="distancia">${d == null ? "★ Sua estação" : `${metros(d)} em linha reta, sem contar ruas nem trânsito`}</span>
          ${avisoParada(linha, t, id)}`;
      const estacao = `${linha.id}|${id}`;
      const estilo = estiloInicio();
      // Conte sobre você (como no app): a regra da bike aparece no padrão, só o "Não"
      // esconde; o elevador e a passagem, só para quem respondeu "Sim".
      const sv = lerSobreVoce();
      const tarifa = sv.meia ? passagemDaLinha(estado.dados.regras, linha.nome) : null;
      const extras = (sv.bike !== false ? avisoBike(linha, id, t, true) : "")
        + (sv.acesso
          ? linhaAcesso(infoEstacao(estado.dados.regras, id, grade.nome(id))?.acesso, `#/acesso/${linha.id}/${id}`, true) : "")
        + (tarifa ? `<p class="dica">Passagem: ${esc(tarifa)}${estado.dados.regras?.guia_passagem
          ? ` · <a class="link-guia" href="#/passagem">Meia e o que pode levar ›</a>` : ""}</p>` : "");
      // A última viagem também pode ficar recolhida numa linha "Mostrar".
      const viagens = ultima ? viagensDaEstacao(t, ultima, estacao) : [];
      const viagemFechada = viagens.length > 0 && lerRecolhido().viagem;
      const alternar = botaoRecolher("viagem", viagens.length > 1 ? "Suas últimas viagens" : "Sua última viagem", viagemFechada);
      if (estilo === "classico") {
        html += `<div class="cartao">
        <a class="cabeca" href="#/estacao/${linha.id}/${id}">${cabeca}
          ${filas.map((f) => `<div class="partida">${sentidoNoCartao(f.s, linha)}${partidaGrande(f.p, t.minutos, f.s)}</div>`
            + (f.fim ? `<p class="dica fim-do-dia">${f.fim}</p>` : "")).join("")}
        </a>${extras}${viagens.length ? alternar : ""}${viagemFechada ? "" : faixaDe(viagens, true)}</div>`;
      } else {
        html += `<div class="cartao"><a class="cabeca" href="#/estacao/${linha.id}/${id}">${cabeca}</a>
          <div data-ir="#/estacao/${linha.id}/${id}">${corpoEstilo(estilo, {
            linha, estacao, filas, minutos: t.minutos, aqui: d != null && d <= AQUI_METROS ? "Você está aqui" : esc(grade.nome(id)),
            viagens: viagemFechada ? [] : viagens, alternar: viagens.length ? alternar : "", recolhida: viagemFechada,
          })}</div>${extras}</div>`;
      }
    }
    // A estação escolhida à mão: trocar, ou passar para a localização.
    if (!estado.pos) {
      html += `<p><a class="link-guia" href="#/minha-estacao"><strong>Trocar de estação ›</strong></a></p>
        <p>${botaoLocalizar("botao secundario")}</p>`;
    }
    html += cartaoBicicletar(perto[0]);
  }

  tela.innerHTML = html + botaoInstalar();
  ligarInicio();
}

const botaoLocalizar = (classe) => `<button class="${classe}" id="localizar" ${estado.localizando ? "disabled" : ""}>
      ${estado.localizando ? "Procurando você…" : "Usar minha localização"}</button>
    ${estado.erroLocal ? `<p class="dica">${esc(estado.erroLocal)}</p>` : ""}`;

const botaoInstalar = () => (pedidoInstalar && !INSTALADA
  ? `<p><button class="botao secundario" id="instalar">📲 Adicionar à tela inicial</button></p>` : "");

/** Os toques da tela inicial, a de todo dia e a dos dias sem metrô. */
function ligarInicio() {
  document.getElementById("passar-app")?.addEventListener("click", passarApp);
  document.getElementById("bicicletar")?.addEventListener("click", explicarBicicletar);
  tela.querySelectorAll(".linha-bike").forEach((b) => b.addEventListener("click", () => explicarBike(b.dataset)));
  tela.querySelectorAll("[data-recolher]").forEach((b) => b.addEventListener("click", (e) => {
    e.stopPropagation();
    const r = lerRecolhido();
    r[b.dataset.recolher] = !r[b.dataset.recolher];
    try { localStorage.setItem("recolhido", JSON.stringify(r)); } catch { /* segue */ }
    render();
  }));
  document.getElementById("localizar")?.addEventListener("click", localizar);
  document.getElementById("instalar")?.addEventListener("click", instalar);
  document.getElementById("fechar-convite")?.addEventListener("click", () => {
    try { localStorage.setItem("convite-fechado", "1"); } catch { /* segue */ }
    render();
  });
  tela.querySelectorAll("[data-abrir]").forEach((b) => b.addEventListener("click", () => { estado.aberta = b.dataset.abrir; render(); }));
  document.getElementById("iv-inverter")?.addEventListener("click", (e) => {
    const auto = e.currentTarget.dataset.auto;
    estado.ivInvertido = estado.ivInvertido === auto ? null : auto;
    render();
  });
  document.getElementById("iv-abrir")?.addEventListener("click", (e) => {
    estado.viagem = { destino: e.currentTarget.dataset.destino, busca: "", hora: null, escolhido: 0 };
  });
  ligarViagens();
  tela.querySelectorAll("[data-ir]").forEach((c) => c.addEventListener("click", (e) => {
    if (!e.target.closest("a, button")) location.hash = c.dataset.ir;
  }));
}

// ---------- dia sem metrô: domingo comum, Natal, Ano-Novo ou outro em que o aviso para tudo

/** Nenhuma linha circula hoje: domingo sem operação ou todas paradas pelo aviso do Metrofor. */
function semMetroHoje(t = agora()) {
  return domingoSemOperacao(t) || todasParadas(estado.dados.regras, t.data, estado.dados.grade.linhas);
}

/**
 * As grades comuns (dia útil e sábado) que "A semana" compara, buscadas só quando alguma tela
 * pede. Sem internet nem cópia guardada, a semana sai sem a comparação.
 */
function buscarComuns() {
  if (estado.comuns || estado.buscandoComuns) return;
  estado.buscandoComuns = true;
  estado.dados.comuns().then((c) => { estado.comuns = c; }).catch(() => { estado.semComuns = true; })
    .finally(() => { estado.buscandoComuns = false; if (estado.comuns && !ocupado()) render(); });
}

const contexto = () => ({ regras: estado.dados.regras, comuns: estado.comuns ?? null });

/** "linha|estação" → { linha, id }, se ainda está na grade. */
function estacaoDe(valor) {
  const { grade } = estado.dados;
  const [l, id] = (valor || "").split("|");
  const linha = grade.linha(l);
  return linha && grade.estacoes[id] ? { linha, id } : null;
}

/**
 * A tela inicial quando nada circula (27/12/2026): primeiro a resposta e quando volta, depois
 * planejar esse dia e, só no domingo, o que muda na semana. Nenhum horário de hoje. No Natal e
 * no Ano-Novo, a mesma tela com desenho. [perto]: a estação da pessoa, se se sabe.
 */
function telaSemMetro(t, perto) {
  const { grade, regras } = estado.dados;
  buscarComuns();
  const ctx = contexto();
  const salvos = lerLugares();
  const casa = estacaoDe(salvos.casa), trabalho = estacaoDe(salvos.trabalho);
  // Sem localização nem estação escolhida, a de Casa serve.
  const eu = perto ?? casa;
  const v = eu ? volta(ctx, eu.linha, eu.id, t.data)
    : grade.linhas.map((l) => volta(ctx, l, null, t.data)).filter(Boolean)
      .reduce((a, x) => (!a || x.mais < a.mais ? { ...x, primeiro: undefined } : a), null);
  const domingo = domingoSemOperacao(t);
  const festa = domingo ? null : FESTAS[festaDoDia(t.data)];
  const frase = textoDaVolta(eu?.linha, v);

  // Casa e Trabalho definidos: a ida desse dia já vem pronta, se for dia de ir e as duas linhas voltarem nele.
  const iv = lerIdaVolta();
  const vai = v && !v.aguarda && casa && trabalho && salvos.casa !== salvos.trabalho && iv.dias.includes(diaDaSemana(v.data))
    && [casa, trabalho].every((x) => volta(ctx, x.linha, x.id, t.data)?.data === v.data);
  const l = lugaresAtuais().find((x) => x.chave === "trabalho");
  const ida = !vai ? "" : `<div class="sm-ida"><strong>${festa ? "Seu próximo dia de metrô" : `Sua ${nomeDoDia(v.data)}`}</strong>
      <span>${l.emoji} ${paraOnde("trabalho", iv.tipo)}: ${esc(semSufixo(grade.nome(casa.id)))} → ${esc(semSufixo(grade.nome(trabalho.id)))}</span></div>`;
  const de = vai ? casa : eu;
  // Feriado sem aviso: não há horário para planejar ainda.
  const planejar = !v || v.aguarda ? "" : `<button class="botao largo" id="sm-planejar" data-de="${de ? `${de.linha.id}|${de.id}` : ""}" data-para="${vai ? esc(salvos.trabalho) : ""}">
      ${vai ? `Ver horários de ${nomeDoDia(v.data)}` : `Planejar ${meuDia(v.data)}`}</button>`;
  const onde = eu ? `<p class="sm-onde"><span class="ponto" style="background:${festa ? "#fff" : cor(eu.linha)}"></span>
        ${esc(semSufixo(grade.nome(eu.id)))} · ${esc(eu.linha.nome)}${estado.pos ? "" : ` · <a href="#/minha-estacao">Trocar</a>`}</p>`
    : `<p class="sm-onde"><a href="#/minha-estacao">Escolher minha estação ›</a></p>`;
  // Parada fora do Natal e do Ano-Novo: o motivo é o do aviso.
  const op = !domingo && !festa ? regras.operacoes[t.data] : null;
  const motivo = op ? `<p class="sm-motivo">${esc(op.titulo)} <a href="#/dias-especiais/${esc(t.data)}">Ver o aviso ›</a></p>` : "";
  let html = `<section class="sem-metro${festa ? " festa" : ""}"${festa ? ` style="--festa:${festa.cor}"` : ""}>${festa ? festa.desenho : ""}
    <div>${festa ? `<p class="sm-saudacao">${festa.saudacao}</p>` : ""}<h2>Hoje não tem metrô nem VLT</h2>
      <p class="sm-volta">${esc(frase).replace(/\d\d:\d\d/, "<b>$&</b>")}</p>${onde}${motivo}${ida}${planejar}</div></section>`;

  // A semana, só no domingo; enquanto as grades não chegam, nada (sem piscar).
  const novidade = temNovidade(regras, t.data);
  if (domingo && (estado.comuns || estado.semComuns)) {
    const dias = agruparNormais(proximosDias(t.data, (d) => (eu ? diaDaLinha(ctx, eu.linha, d, eu.id) : diaDeTodas(ctx, grade.linhas, d))));
    html += `<section class="semana"><h2>${eu ? `A semana ${eu.linha.nome.startsWith("Linha") ? "na" : "no"} ${esc(eu.linha.nome)}` : "A semana do metrô e do VLT"}</h2>
      <p class="dica">${diaMes(somarDias(t.data, 1))} a ${diaMes(somarDias(t.data, 7))}${novidade ? "" : " · nenhuma mudança anunciada até agora"}</p>
      ${dias.map((d) => linhaDaSemana(d, !["normal", "feriado"].includes(d.tipo) && diaDaSemana(d.data) !== 0)).join("")}
      <div class="semana-pe"><a href="#/semana">Todas as linhas ›</a>${novidade
        ? BOTAO_COMPARTILHAR(`${textoSemana(ctx, grade.linhas, t.data, eu?.linha)}\n\n${rodapeLinks("semana")}`, "Mandar para alguém") : ""}</div></section>`;
  }

  // Os avisos que a tela ainda não disse: no domingo, os de depois da semana; no resto, os outros dias.
  const fim = domingo ? somarDias(t.data, 7) : t.data;
  html += avisosMetrofor(false, false, eu ? [eu.linha.nome] : null, fim);
  const b = eu ? bicicletarPerto(eu) : null;
  html += `<div class="para-hoje">${b ? `<button type="button" id="bicicletar" aria-haspopup="dialog">🚲 <span>Bicicletar a ${metros(b.d)}${estado.pos ? "" : " da estação"}: ${esc(b.nome)}</span></button>` : ""}
    <a href="../passatempos/">🧩 <span>Passatempo de hoje</span></a></div>`;
  html += domingo ? (novidade ? "" : `<p class="sm-passar"><button class="link-compartilhar" id="passar-app">Passar o app para alguém ›</button></p>`)
    : `<p class="sm-passar">${BOTAO_COMPARTILHAR(textoSemMetro(t, festa, eu, frase), "Avisar alguém que hoje não tem metrô")}</p>`;
  if (!estado.pos) html += `<p>${botaoLocalizar("botao secundario")}</p>`;
  tela.innerHTML = html + noticiasMetrofor() + convite() + botaoInstalar();
  ligarInicio();
  document.getElementById("sm-planejar")?.addEventListener("click", (e) => {
    const { de: origem, para } = e.currentTarget.dataset;
    estado.viagem = { destino: para, busca: "", hora: null, escolhido: 0, lugar: null, nota: null };
    location.hash = origem ? `#/viagem/${origem.replace("|", "/")}` : "#/viagem";
  });
}

/** O dia sem metrô para mandar a alguém. */
function textoSemMetro(t, festa, eu, frase) {
  const onde = eu ? ` (${semSufixo(estado.dados.grade.nome(eu.id))}, ${eu.linha.nome})` : "";
  return [`${festa ? `${festa.saudacao} ` : "🚇 "}Hoje, ${diaPorExtenso(t.data)}, não tem metrô nem VLT em Fortaleza, em Sobral e no Cariri.`, "",
    frase + onde, "", "Fonte: aviso do Metrofor.", "", rodapeLinks("sem-metro")].join("\n");
}

/** Um dia (ou os dias normais juntos) da semana; com [abre], tocar leva a ele em "Todas as linhas". */
function linhaDaSemana(d, abre) {
  const miolo = mioloDaSemana(d);
  return abre ? `<a class="semana-dia" href="#/semana/${d.data}">${miolo}</a>` : `<div class="semana-dia">${miolo}</div>`;
}

function mioloDaSemana(d) {
  const r = rotuloDosDias(d.dias);
  return `<i class="semana-cor ${d.tipo}"></i><span class="semana-quando"><b>${r.dia}</b>${r.data}</span>
    <span class="semana-oque">${esc(d.titulo)}${d.detalhe ? `<small>${esc(d.detalhe)}</small>` : ""}</span>`;
}

/**
 * "Todas as linhas" da semana: cada dia com o que muda; tocar abre linha por linha. [dia]: o que
 * já vem aberto. Como em Feriados e dias especiais, o dia aberto fica no estado.
 */
function telaSemana(dia) {
  const { regras, grade } = estado.dados;
  const t = agora();
  buscarComuns();
  const ctx = contexto();
  if (estado.semana?.hash !== location.hash) estado.semana = { hash: location.hash, aberto: dia ?? null };
  if (!estado.comuns && !estado.semComuns) { tela.innerHTML = `<p class="carregando">Carregando os horários…</p>`; return; }
  const eu = estacoesDoInicio()[0] ?? estacaoDe(lerLugares().casa);
  const dias = agruparNormais(proximosDias(t.data, (d) => diaDeTodas(ctx, grade.linhas, d)));
  const html = dias.map((d) => {
    // Domingo comum, feriado sem aviso e dia em que nada circula (ou nada muda): não há linha por linha para abrir.
    const op = regras?.operacoes?.[d.data];
    if (d.tipo === "normal" || d.tipo === "feriado" || (d.tipo === "parado" && !op)) return linhaDaSemana(d, false);
    const sabado = d.tipo === "sabado";
    const tabela = sabado && eu ? intervalosDoSabado(ctx, eu.linha.id, eu.id) : null;
    const texto = (x) => (x.tipo === "parado" ? (x.ate ? `parad${x.linha.nome.startsWith("Linha") ? "a" : "o"} até ${x.ate}` : "não circula")
      : x.horas ? (d.tipo === "cedo" ? hora(x.horas[1]) : x.horas.map(hora).join(" às "))
      : x.tipo === "sabado" ? (x.soAte ? `só até ${hora(x.soAte)}` : "outros horários")
      : x.tipo === "especial" ? "veja a notícia" : sabado ? "igual à semana" : "normal");
    const linhas = d.tipo === "parado" ? [] : d.porLinha.filter((x) => !tabela || x.linha.id !== eu.linha.id);
    return `<details class="semana-aberta" name="dia" data-dia="${d.data}" ${estado.semana.aberto === d.data ? "open" : ""}>
      <summary class="semana-dia">${mioloDaSemana(d)}</summary><div class="aberto">
      ${tabela ? `<p class="semana-minha"><span class="ponto" style="background:${cor(eu.linha)}"></span> <strong>${esc(eu.linha.nome)}, em ${esc(semSufixo(grade.nome(eu.id)))}</strong></p>
        <table><tr><th>Um ${veiculo(eu.linha.nome)} a cada</th><th>na semana</th><th>sábado</th></tr>
        ${tabela.map((x) => `<tr><td>${x.quando}</td><td>${x.util}</td><td><b>${x.sabado}</b></td></tr>`).join("")}</table>` : ""}
      ${linhas.some((x) => x.horas) ? `<small>${d.tipo === "cedo" ? "Última viagem, aproximada:" : "Primeira e última viagem, aproximadas:"}</small>` : ""}
      ${linhas.map((x) => `<div class="por-linha"><span class="ponto" style="background:${cor(x.linha)}"></span>${esc(x.linha.nome)}<b>${esc(texto(x))}</b></div>`).join("")}
      ${op ? `<p class="palavras">${esc(op.titulo)}</p>` : ""}
      ${/^https:\/\//.test(op?.link || "") ? `<p><a class="link-guia" href="${esc(op.link)}" target="_blank" rel="noopener">Ver a notícia ↗</a></p>` : ""}</div></details>`;
  }).join("");
  tela.innerHTML = `<div class="guia"><h2 style="font-size:1.4rem">A semana do metrô e do VLT</h2>
    <p class="dica">${diaMes(somarDias(t.data, 1))} a ${diaMes(somarDias(t.data, 7))} · toque num dia para ver cada linha</p>
    <section class="semana">${html}
    <div class="semana-pe">${BOTAO_COMPARTILHAR(`${textoSemana(ctx, grade.linhas, t.data, eu?.linha)}\n\n${rodapeLinks("semana")}`, "Mandar para alguém")}</div></section>
    <p class="dica">Fonte: quadro de horários e avisos do Metrofor. Se ele mudar, esta tela muda junto.</p></div>`;
  tela.querySelectorAll("details[data-dia]").forEach((d) => d.addEventListener("toggle", () => {
    if (!d.isConnected) return;
    if (d.open) estado.semana.aberto = d.dataset.dia;
    else if (estado.semana.aberto === d.dataset.dia) estado.semana.aberto = null;
  }));
}

/**
 * As estações da tela inicial, { linha, id, d }: com a localização, as mais perto; sem ela, a
 * que a pessoa escolheu (d null), ou nenhuma.
 */
function estacoesDoInicio() {
  const { grade } = estado.dados;
  if (!estado.pos) {
    const [l, id] = lerMinhaEstacao().split("|");
    const linha = grade.linha(l);
    return linha && grade.estacoes[id] ? [{ linha, id, d: null }] : [];
  }
  // As duas estações mais perto: a segunda é de outra linha quando houver uma
  // até 3 km; senão, a segunda mais perto da mesma linha (também até 3 km).
  const todas = grade.linhas.flatMap((linha) => grade.estacoesDaLinha(linha).map((id) => {
    const e = grade.estacoes[id];
    return { linha, id, d: distancia(estado.pos.lat, estado.pos.lon, e.lat, e.lon) };
  })).sort((a, b) => a.d - b.d);
  // Até 3 estações: a mais perto, a de outra linha até 3 km e a seguinte (primeiro
  // de uma linha que ainda não apareceu). Como os cartões da viagem, uma fica aberta
  // (no começo, a mais perto) e as outras compactas; tocar numa compacta abre ela.
  const perto = todas.length ? [todas[0]] : [];
  let resto = todas.slice(1).filter((x) => x.d <= PERTO_METROS && !(x.id === todas[0].id && x.linha.id === todas[0].linha.id));
  while (perto.length < 3 && resto.length) {
    const linhas = new Set(perto.map((x) => x.linha.id));
    const prox = resto.find((x) => !linhas.has(x.linha.id)) ?? resto[0];
    perto.push(prox);
    resto = resto.filter((x) => x !== prox && !(x.id === prox.id && x.linha.id === prox.linha.id));
  }
  return perto;
}

/** "linha|estação" que a pessoa escolheu para a tela inicial, sem dar a localização; "" se nenhuma. */
function lerMinhaEstacao() {
  try { return localStorage.getItem("minha-estacao") || ""; } catch { return ""; }
}

/**
 * O Bicicletar mais perto da pessoa (ou, sem a localização, da estação escolhida), debaixo
 * das estações; só "Não uso o Bicicletar" esconde.
 */
function bicicletarPerto(estacao) {
  if (lerSobreVoce().bicicletar === false) return null;
  const de = estado.pos || estado.dados.grade.estacoes[estacao.id];
  const b = (estado.dados.bike || [])
    .map((x) => ({ ...x, d: distancia(de.lat, de.lon, x.lat, x.lon) }))
    .reduce((a, x) => (!a || x.d < a.d ? x : a), null);
  return !b || b.d > (estado.pos ? BICICLETAR_METROS : BICICLETAR_ESTACAO_METROS) ? null : b;
}

function cartaoBicicletar(estacao) {
  const b = bicicletarPerto(estacao);
  return !b ? "" : `<div class="cartao" id="bicicletar" style="cursor:pointer"><p class="dica" style="margin-top:0">Bicicletar mais próximo ${estado.pos ? "de você" : "da estação"}</p>
    <strong>🚲 ${esc(b.nome)}</strong> <span class="linha-nome">nº ${esc(b.numero)}</span><br>
    <span class="distancia">${metros(b.d)} em linha reta</span>
    <div><button type="button" class="faixa-outro link-outro" aria-haspopup="dialog">O que é ›</button></div></div>`;
}

/** O que é o Bicicletar, sem nada que envelheça (preço, prazo, horário): isso fica no app e no site deles. */
function explicarBicicletar() {
  const doJson = estado.dados.regras?.bicicletar?.site;
  const site = /^https:\/\//.test(doJson || "") ? doJson : "https://www.bicicletar.com.br/";
  janela.innerHTML = `<h3>O que é o Bicicletar</h3>
    <p>São as bicicletas compartilhadas da Prefeitura de Fortaleza. Você pega uma bike em uma estação, pedala e devolve em outra, perto de onde vai.</p>
    <p>É uma boa para o caminho entre a estação do metrô ou do VLT e o seu destino.</p>
    <p><strong>Quer saber mais?</strong> Preços, regras, cadastro e bikes disponíveis estão no app Bicicletar e no site ${esc(new URL(site).host.replace(/^www\./, ""))}.</p>
    ${opcaoEsconder("Não uso o Bicicletar", "Esconde este cartão da tela inicial")}
    <div class="acoes"><button class="botao secundario" id="fechar-bicicletar">Fechar</button>
      <a class="botao" href="${esc(site)}" target="_blank" rel="noopener">Abrir o site ↗</a></div>`;
  janela.showModal();
  janela.querySelector("#fechar-bicicletar").onclick = () => janela.close();
  janela.querySelector(".esconder").onclick = () => esconderDoInicio("bicicletar", "Bicicletar escondido.");
}

/** "Não uso…" no fim da janela: esconde da tela inicial só o que ela explica, sem botão fixo lá. */
const opcaoEsconder = (rotulo, detalhe) => `<button type="button" class="esconder">${esc(rotulo)}<small>${esc(detalhe)}</small></button>`;

/** Grava o "não" de [campo] no Conte sobre você e mostra o aviso com "Desfazer" por alguns segundos. */
function esconderDoInicio(campo, aviso) {
  const antes = lerSobreVoce()[campo];
  const gravar = (valor) => {
    const sv = lerSobreVoce();
    if (valor === undefined) delete sv[campo]; else sv[campo] = valor;
    salvarSobreVoce(sv);
    render();
  };
  janela.close();
  gravar(false);
  document.getElementById("desfazer")?.remove();
  const faixa = document.createElement("div");
  faixa.id = "desfazer";
  faixa.setAttribute("role", "status");
  faixa.innerHTML = `<span>${esc(aviso)} Para voltar: Mais › Conte sobre você</span><button type="button">Desfazer</button>`;
  faixa.querySelector("button").onclick = () => { faixa.remove(); gravar(antes); };
  document.body.append(faixa);
  setTimeout(() => faixa.remove(), 10000);
}

// ---------- sua ida e volta (como no app; só neste navegador)

function lerIdaVolta() {
  const padrao = { tipo: "trabalho", chegar: null, sair: null, dias: [1, 2, 3, 4, 5] };
  try { return { ...padrao, ...JSON.parse(localStorage.getItem("ida-volta") || "{}") }; } catch { return padrao; }
}

function salvarIdaVolta(iv) {
  try { localStorage.setItem("ida-volta", JSON.stringify(iv)); } catch { /* segue */ }
}

const paraOnde = (destino, tipo) => (destino === "casa" ? "Para Casa" : tipo === "faculdade" ? "Para a Faculdade" : "Para o Trabalho");

/** O bloco do alto da tela inicial: o sentido de agora e qual metrô pegar. null até estar configurada. */
function blocoIdaVolta(t) {
  const { grade, regras } = estado.dados;
  const iv = lerIdaVolta();
  const salvos = lerLugares();
  if (iv.chegar == null || iv.sair == null || !salvos.casa || !salvos.trabalho) return null;
  const [lc, ec] = salvos.casa.split("|"), [lt, et] = salvos.trabalho.split("|");
  if (!grade.linha(lc) || !grade.estacoes[ec] || !grade.linha(lt) || !grade.estacoes[et]) return null;

  const ate = (id) => (estado.pos ? distancia(estado.pos.lat, estado.pos.lon, grade.estacoes[id].lat, grade.estacoes[id].lon) : null);
  const dc = ate(ec), dt = ate(et);
  const auto = destinoIdaVolta(t.minutos, iv.chegar, iv.sair, dc, dt, PERTO_A_PE);
  const invertido = estado.ivInvertido === auto;
  const destino = invertido ? (auto === "casa" ? "trabalho" : "casa") : auto;
  const outro = destino === "casa" ? "trabalho" : "casa";
  const alvoValor = salvos[destino];
  // Longe das duas, sai da estação mais perto, como o atalho sempre fez.
  const longeDasDuas = dc != null && Math.min(dc, dt) > PERTO_A_PE;
  // A não ser que a mais perto seja o próprio destino: daria "Casa → Casa".
  const maisPerto = !invertido && longeDasDuas ? origemPadrao() : "";
  const ehODestino = maisPerto && mesmaEstacao(maisPerto.split("|")[1], alvoValor.split("|")[1], new Roteador(grade, regras, perfilGuardado()).ligacoes);
  const origemValor = (!ehODestino && maisPerto) || salvos[outro];
  const [lo, eo] = origemValor.split("|"), [ld, ed] = alvoValor.split("|");

  const ida = destino === "trabalho";
  const hoje = !invertido && iv.dias.includes(t.diaSemana);
  const alvo = !hoje ? null : ida ? iv.chegar : iv.sair;
  const dia = diaDaViagem(t);
  const opcoes = dia && !dia.domingo
    ? new Roteador(grade, regras, perfilGuardado()).planejar({ linha: lo, est: eo }, { linha: ld, est: ed }, t.minutos - 2, Infinity, dia.evitar) : [];
  const e = escolherMetro(opcoes, ida, alvo, t.minutos);
  const v = veiculo(grade.linha(lo).nome);
  const cedo = e?.motivo === "cedo";
  const titulo = cedo ? "⚠️ Volte mais cedo hoje"
    : `${destino === "casa" ? "🏠" : iv.tipo === "faculdade" ? "🎓" : "💼"} ${paraOnde(destino, iv.tipo)}`;
  const cores = e ? [...new Set(e.principal.pernas.map((p) => p.linha))].map((id) => grade.linha(id)) : [grade.linha(lo)];
  const topo = `<div class="iv-topo"><strong>${titulo}</strong>
      <button class="iv-inverter" id="iv-inverter" data-auto="${auto}">⇄ ${paraOnde(outro, iv.tipo)}</button></div>
    <p class="iv-rota">${cores.map((l) => `<span class="ponto" style="background:${cor(l)}"></span>`).join("")}
      ${esc(semSufixo(grade.nome(eo)))} → ${esc(semSufixo(grade.nome(ed)))}</p>`;
  if (!e) {
    const texto = dia?.domingo ? textoVoltaSegunda(fraseDaSegunda(lo, eo, "Volta")) : `Não há mais ${v} para lá hoje.`;
    return `<div class="cartao iv">${topo}<p class="iv-sem">${texto}</p></div>`;
  }
  const a = alvo != null ? hora(alvo) : "";
  const faculdade = iv.tipo === "faculdade";
  const meta = {
    proximo: `Próximo ${v}`,
    chegar: `Para chegar até ${a}, pegue o das`,
    tarde: `Já não dá para chegar até ${a}. Próximo ${v}`,
    sair: faculdade ? `Sua aula termina às ${a}. Pegue o das` : `Você costuma sair às ${a}. Pegue o das`,
    cedo: `Você costuma sair às ${a}, mas hoje o último ${v} é o das`,
  }[e.motivo];
  const p = e.principal;
  const integracao = p.pernas.length > 1
    ? `<p class="iv-mini">${p.pernas.map((x) => `${hora(x.sai)} ${esc(semSufixo(grade.nome(x.de)))}`).join(" → ")}</p>
       ${p.trocas.map((x) => `<p class="iv-mini">Integração em ${esc(semSufixo(grade.nome(x.lig.deEst)))} · ${x.precisa} min para trocar de linha</p>`).join("")}` : "";
  const ultimo = e.ultimo == null ? "" : `<p class="iv-ultimo">🌙 ${e.ultimo === p.sai ? `Este é o último ${v} de hoje`
    : `Último ${v} ${paraOnde(destino, iv.tipo).replace("Para", "para")}: ${hora(e.ultimo)}`}</p>`;
  const outras = e.outras.map((o) => {
    const atrasa = ida && alvo != null && o.chega > alvo;
    return `<span class="iv-opcao"><b>${hora(o.sai)}</b><small class="${atrasa ? "iv-atrasa" : ""}">chega ${hora(o.chega)}${atrasa ? " · atrasa" : ""}</small></span>`;
  }).join("");
  return `<div class="cartao iv ${cedo ? "iv-alerta" : ""}">${topo}
    <a class="iv-abrir" id="iv-abrir" href="#/viagem/${lo}/${eo}" data-destino="${alvoValor}">
      <p class="iv-meta">${meta}</p>
      <div class="iv-hora"><b>${hora(p.sai)}</b><b class="iv-falta">${falta(p.sai - t.minutos)}</b></div>
      <p class="iv-chega">chega ${hora(p.chega)}</p>${integracao}${ultimo}
      ${outras ? `<div class="iv-opcoes">${outras}</div>` : ""}
    </a></div>`;
}

/** Sem Casa nem Trabalho: a viagem mais recente, se as estações dela estão na grade. */
function ultimaViagemGuardada() {
  const salvos = lerLugares();
  if (salvos.casa || salvos.trabalho) return null;
  const g = lerRecentes()[0];
  if (!g) return null;
  const { grade } = estado.dados;
  const [lo, eo] = g.origem.split("|"), [ld, ed] = g.destino.split("|");
  return grade.linha(lo) && grade.linha(ld) && grade.estacoes[eo] && grade.estacoes[ed] ? g : null;
}

/** As viagens a sugerir, com o metrô a pegar (o) e a chegada; sem metrô agora, o é null. */
function viagensDaEstacao(t, ultima, estacao) {
  const { grade, regras } = estado.dados;
  const roteador = new Roteador(grade, regras, perfilGuardado());
  const dia = diaDaViagem(t);
  return viagensSugeridas(ultima, estacao, roteador.ligacoes, (id) => semSufixo(grade.nome(id))).map((r) => {
    const [lo, eo] = r.origem.split("|"), [ld, ed] = r.destino.split("|");
    const o = dia && !dia.domingo
      ? roteador.planejar({ linha: lo, est: eo }, { linha: ld, est: ed }, t.minutos, 1, dia.evitar)[0] : null; // nada de metrô que já saiu
    const lugar = r.lugar ? buscarLugares(regras, r.lugar, 50).find((x) => x.nome === r.lugar) : null;
    // O primeiro metrô é de outra linha: a troca é logo aqui.
    const integAqui = Boolean(o) && o.pernas[0].linha !== lo;
    const troca = !o ? null : integAqui ? eo : o.pernas.length > 1 ? o.pernas[0].para : null;
    const integ = troca ? esc(semSufixo(grade.nome(troca))) : null;
    return {
      r, o, destino: esc(r.lugar || semSufixo(grade.nome(ed))), origemNome: esc(semSufixo(grade.nome(eo))),
      chegada: o ? o.chega + (lugar ? minutosAPe(lugar, fatorPerfil()) : 0) : null,
      integ, integAqui, aPe: Boolean(r.lugar),
      // Em minúsculas, para entrar no meio da frase.
      notas: [integ ? `integração em ${integ}` : lo !== ld ? "com integração" : "", r.lugar ? "a pé no fim" : ""].filter(Boolean).join(" · "),
      direta: lo === ld && !r.lugar,
    };
  });
}

/** Os atributos que fazem o toque abrir o roteiro da viagem. */
const dadosViagem = (v) => `data-origem="${v.r.origem}" data-destino="${v.r.destino}" data-lugar="${esc(v.r.lugar || "")}"`;

const primeiraMaiuscula = (t) => t.replace(/^./, (c) => c.toUpperCase());

/** O que falta dizer depois do metrô a pegar: a troca logo aqui já veio antes. */
const notasFaixa = (v) => primeiraMaiuscula(v.integAqui ? (v.aPe ? "a pé no fim" : "") : v.notas);

/** { lugares: true, viagem: true }: o que a pessoa recolheu na tela inicial. */
function lerRecolhido() {
  try { return JSON.parse(localStorage.getItem("recolhido") || "{}"); } catch { return {}; }
}

/** A linha "Esconder ˄" (aberto) ou a linha fina "Mostrar ˅" (recolhido). */
function botaoRecolher(chave, titulo, fechado) {
  return `<button type="button" class="recolher${fechado ? " fechado" : ""}" data-recolher="${chave}" aria-expanded="${!fechado}">
    <span>${esc(titulo)}</span><span class="acao">${fechado ? "Mostrar" : "Esconder"}<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${fechado
      ? "M7.4 8.6 12 13.2l4.6-4.6L18 10l-6 6-6-6z" : "M7.4 15.4 12 10.8l4.6 4.6L18 14l-6-6-6 6z"}"/></svg></span></button>`;
}

/** A faixa de sempre, em cor própria, com o botão de outro destino. */
function faixaDe(viagens, comEstacao) {
  if (!viagens.length) return "";
  const linhas = viagens.map((v) => {
    const titulo = comEstacao ? `Para ${v.destino}` : `${v.origemNome} → ${v.destino}`;
    return `<button class="faixa-linha" ${dadosViagem(v)}>
      <span class="faixa-texto"><strong>🕘 ${titulo}</strong>
        ${v.integAqui ? `<span>Integração aqui em ${v.integ}</span>` : ""}
        ${v.o ? `<span>Pegue o das ${hora(v.o.sai)}</span>` : ""}${v.o && notasFaixa(v) ? `<span>${notasFaixa(v)}</span>` : ""}</span>
      ${v.o ? `<span class="faixa-chega"><small>chega ~</small><b>${hora(v.chegada)}</b></span>` : ""}
    </button>`;
  }).join("");
  return `<div class="faixa-viagem">${linhas}${linksOutro(viagens[0].r.origem, "")}</div>`;
}

/** "Outro destino ›" (ou [primeiro]) e "Avisar alguém sobre essa viagem ›", com a mesma ação: o segundo só lembra que dá para avisar (como no app). */
function linksOutro(origem, classe, primeiro = "Outro destino ›") {
  return `<div class="links-outro">${[primeiro, `${ICONE_COMPARTILHAR} Avisar alguém sobre essa viagem ›`].map((t) =>
    `<button class="faixa-outro ${classe}" data-origem="${origem}">${t}</button>`).join("")}</div>`;
}

/** O símbolo de compartilhar (o mesmo do Android), na cor do texto. */
const ICONE_COMPARTILHAR = `<svg class="icone-compartilhar" viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M18 16.1c-.8 0-1.5.3-2 .8l-7.1-4.2c.1-.2.1-.5.1-.7s0-.5-.1-.7L16 7.2c.5.5 1.2.8 2 .8 1.7 0 3-1.3 3-3s-1.3-3-3-3-3 1.3-3 3c0 .2 0 .5.1.7L8 9.8C7.5 9.3 6.8 9 6 9c-1.7 0-3 1.3-3 3s1.3 3 3 3c.8 0 1.5-.3 2-.8l7.1 4.2c-.1.2-.1.4-.1.6 0 1.6 1.3 2.9 2.9 2.9s2.9-1.3 2.9-2.9-1.2-2.9-2.8-2.9z"/></svg>`;

/** No cartão da estação aberta: para onde a pessoa costuma ir dali, o metrô a pegar e a chegada. */
function faixaViagem(t, ultima, estacao) {
  return ultima ? faixaDe(viagensDaEstacao(t, ultima, estacao), Boolean(estacao)) : "";
}

// ---------- o jeito de mostrar os horários (no Conte sobre você; como no app)

// "Minha viagem primeiro" ("viagem") saiu na 1.125: sem a última viagem na tela
// inicial (1.124), virou a lista dos sentidos; quem tinha volta ao trilho (estiloInicio).
const ESTILOS = [
  ["trilho", "Trilho (padrão)", "A linha desenhada, com os dois sentidos"],
  ["lados", "Dois lados", "Um quadro para cada sentido, lado a lado"],
  ["pergunta", "Para onde vou", "Começa perguntando o destino"],
  ["frases", "Frases", "Quando sai e para que lado vai, em frases"],
  ["classico", "Clássico", "Os sentidos em lista"],
];

function estiloInicio() {
  try {
    const e = localStorage.getItem("estilo-inicio");
    return ESTILOS.some((x) => x[0] === e) ? e : "trilho";
  } catch { return "trilho"; }
}

/** A integração no caminho deste sentido ou, sem nenhuma, a próxima estação; só para referência, nunca o destino da pessoa. */
function viaDoCaminho(linha, s, stopId) {
  const { grade, regras } = estado.dados;
  const i = s.estacoes.indexOf(stopId);
  if (i < 0) return null;
  const { ligacoes } = new Roteador(grade, regras, perfilGuardado());
  const via = escolherVia(s.estacoes.slice(i + 1), (id) => ligacoes.some((l) => l.deLinha === linha.id && l.deEst === id));
  return via && semSufixo(grade.nome(via));
}

const saiEm = (min) => `sai ${falta(min)}`;
const Veiculo = (linha) => veiculo(linha.nome).replace(/^./, (c) => c.toUpperCase());

/** O tempo grande e a hora embaixo; sem partida, o motivo. */
function tempoSai(f, c) {
  if (!f.p) return `<span class="hora">${textoPartida(f.p, c.minutos, f.s)}</span>`;
  return `<span class="hora grande"><b>${saiEm(minutosAte(f.p, c.minutos))}</b><small>${hora(f.p.m)}${f.p.amanha ? " (amanhã)" : ""}</small></span>`;
}

const textoVia = (f) => (f.via ? `<small class="via-sentido">via ${esc(f.via)}</small>` : "");
const fimDe = (f) => (f.fim ? `<p class="dica fim-do-dia">${f.fim}</p>` : "");

function linhaSentido(f, c, comVia) {
  return `<div class="partida"><span><span class="sentido-cartao">${tremVirando(f.s, cor(c.linha))}${rotuloSentido(f.s)}</span>${comVia ? textoVia(f) : ""}</span>${tempoSai(f, c)}</div>${fimDe(f)}`;
}

/** "Desça em Parangaba · chega às 08:19", dentro do sentido que a viagem usa. */
function viagemNoSentido(v, f, curto = false) {
  const chega = hora(v.chegada);
  const texto = v.integ && curto ? `Integração em ${v.integ} · ${chega}`
    : v.integ && !v.aPe ? `Integração em ${v.integ} · para ${v.destino} · chega às ${chega}`
    : v.direta ? `Desça em ${v.destino} · chega às ${chega}`
    : `Para ${v.destino} · ${v.notas} · chega às ${chega}`;
  return f.p?.m === v.o.sai ? texto : `Pegue o das ${hora(v.o.sai)} · ${texto}`;
}

const blocoSaiChega = (v, c) => `${Veiculo(c.linha)} das ${hora(v.o.sai)} · chega às ${hora(v.chegada)}`;

function estiloTrilho(c, naLinha) {
  const em = [...c.filas].sort((a, b) => b.s.id - a.s.id);
  const topo = em.length > 1 ? em[0] : null, baixo = em[em.length - 1];
  const fim = (f, vs) => `<div class="no"><div class="no-fim"><span>${rotuloSentido(f.s)}${vs.length ? "" : textoVia(f)}</span>${tempoSai(f, c)}</div>${fimDe(f)}</div>`;
  // O ponto no trilho é onde este metrô para: com integração, a estação da troca.
  const textoPino = (v) => (v.integ
    ? `<strong>Integração em ${v.integ}</strong><strong>para ${v.destino}</strong><small>${veiculo(c.linha.nome)} das ${hora(v.o.sai)}${v.aPe ? " · a pé no fim" : ""}</small>`
    : `<strong>${v.destino}</strong><small>sua viagem · ${veiculo(c.linha.nome)} das ${hora(v.o.sai)}${v.notas ? ` · ${v.notas}` : ""}</small>`);
  const pino = (v) => `<div class="no"><button class="toque-viagem pino" ${dadosViagem(v)}><span>${textoPino(v)}</span><b>${hora(v.chegada)}</b></button></div>`;
  const de = (f) => naLinha.filter((v) => v.o.pernas[0].sentido.id === f.s.id);
  const ate = (a, b) => a.chegada - b.chegada;
  return `<div class="rail" style="--cor-linha:${cor(c.linha)}">
    ${topo ? fim(topo, de(topo)) + [...de(topo)].sort((a, b) => ate(b, a)).map(pino).join("") : ""}
    <div class="no aqui"><strong>${c.aqui}</strong></div>
    ${[...de(baixo)].sort(ate).map(pino).join("")}${fim(baixo, de(baixo))}</div>`;
}

function estiloLados(c, naLinha) {
  const filas = [...c.filas].sort((a, b) => a.s.id - b.s.id);
  return `<div class="lados">${filas.map((f) => {
    const vs = naLinha.filter((v) => v.o.pernas[0].sentido.id === f.s.id), v = vs[0];
    const corpo = `${tremVirando(f.s, cor(c.linha))}${rotuloSentido(f.s)}${v ? "" : textoVia(f)}${tempoSai(f, c)}${vs.map((x) => `<span class="lado-viagem">${viagemNoSentido(x, f, true)}</span>`).join("")}`;
    return v ? `<button class="toque-viagem lado sua" ${dadosViagem(v)}>${corpo}</button>` : `<div class="lado">${corpo}</div>`;
  }).join("")}</div>${filas.map(fimDe).join("")}`;
}

function estiloPergunta(c, naLinha) {
  return `<button class="faixa-outro pergunta" data-origem="${c.estacao}">🔍 Para onde você vai?</button>
    ${naLinha.map((v) => `<button class="toque-viagem chip" ${dadosViagem(v)}><span><strong>${v.destino}</strong><span>${saiEm(v.o.sai - c.minutos)}${v.notas ? ` · ${v.notas}` : ""}</span></span><b>chega ${hora(v.chegada)}</b></button>`).join("")}
    <p class="grupo">Próximas partidas daqui</p>
    ${c.filas.map((f) => linhaSentido(f, c, !naLinha.some((v) => v.o.pernas[0].sentido.id === f.s.id))).join("")}`;
}

function estiloFrases(c, naLinha) {
  return [...c.filas].sort((a, b) => a.s.id - b.s.id).map((f) => {
    const vs = naLinha.filter((v) => v.o.pernas[0].sentido.id === f.s.id);
    const topo = `${f.p ? `<b class="frase-tempo">${saiEm(minutosAte(f.p, c.minutos))}</b>` : ""}<strong>sentido ${esc(f.s.destino)}</strong>`;
    const linha = vs.length ? vs.map((v) => `<span class="frase-sua">${viagemNoSentido(v, f)}</span>`).join("")
      : f.p ? `<span>${f.via ? `Via ${esc(f.via)} · ${veiculo(c.linha.nome)}` : Veiculo(c.linha)} das ${hora(f.p.m)}</span>` : `<span>${textoPartida(f.p, c.minutos, f.s)}</span>`;
    return vs.length ? `<button class="toque-viagem frase sua" ${dadosViagem(vs[0])}>${topo}${linha}</button>${fimDe(f)}` : `<div class="frase">${topo}${linha}</div>${fimDe(f)}`;
  }).join("");
}

/** Os horários no jeito escolhido. Viagem que não usa um sentido daqui fica na faixa, sem inventar horário. */
function corpoEstilo(estilo, c) {
  const naLinha = c.viagens.filter((v) => v.o && v.o.pernas[0]?.linha === c.linha.id && c.filas.some((f) => f.p && f.s.id === v.o.pernas[0].sentido.id));
  const resto = c.viagens.filter((v) => !naLinha.includes(v));
  const miolo = !c.filas.length ? "" : { trilho: estiloTrilho, lados: estiloLados, pergunta: estiloPergunta, frases: estiloFrases }[estilo](c, naLinha);
  const rodape = resto.length ? faixaDe(resto, true)
    : estilo === "pergunta" && c.filas.length ? ""
    // Com a última viagem ou com Casa/Trabalho guardados (atalhos no topo), é "Outro destino"; sem eles, "Para onde você vai?". O Avisar vem embaixo nos dois.
    : linksOutro(c.estacao, "link-outro", c.viagens.length || Object.values(lerLugares()).some(Boolean) ? "Outro destino ›" : "Para onde você vai? ›");
  // Com a última viagem recolhida, fica só a linha "Mostrar", como no app.
  return miolo + (c.alternar ?? "") + (c.recolhida ? "" : rodape);
}

/** Item do Mais: o exemplo em cima e os jeitos embaixo. */
function telaPersonalizar() {
  const { grade } = estado.dados;
  const atual = estiloInicio();
  const m = agora().minutos;
  const linha = grade.linhas.find((l) => l.nome === "Linha Sul") ?? grade.linhas[0];
  const s = (id, destino) => ({ id, destino, naoPublicado: false });
  const sul = s(0, "Carlito Benevides");
  const c = {
    linha, estacao: "", minutos: m, aqui: "Você está aqui",
    filas: [{ s: sul, p: { m: m + 5 }, fim: "", via: "Parangaba" }, { s: s(1, "Chico da Silva"), p: { m: m + 4 }, fim: "", via: "São Benedito" }],
    // Sem viagem de exemplo: desde a 1.124 a tela inicial não mostra a última viagem.
    viagens: [],
  };
  const exemplo = atual === "classico"
    ? c.filas.map((f) => `<div class="partida">${sentidoNoCartao(f.s, linha)}${partidaGrande(f.p, m, f.s)}</div>`).join("")
    : corpoEstilo(atual, c);
  tela.innerHTML = `<h2 class="titulo-aba">Como os horários aparecem</h2>
    <p class="dica">Escolha o jeito que fica mais fácil para você. Dá para trocar quando quiser.</p>
    <p class="grupo">Como fica</p>
    <div class="cartao exemplo" aria-hidden="true"><h3>Benfica <span class="linha-nome">Linha Sul</span></h3>${exemplo}</div>
    ${ESTILOS.map(([id, nome, desc]) => `<label class="estilo"><input type="radio" name="estilo" value="${id}" ${id === atual ? "checked" : ""}>
      <span><strong>${nome}</strong><small>${desc}</small></span></label>`).join("")}`;
  tela.querySelectorAll('input[name="estilo"]').forEach((i) => i.addEventListener("change", () => {
    try { localStorage.setItem("estilo-inicio", i.value); } catch { /* segue */ }
    telaPersonalizar();
  }));
}

// ---------- conte sobre você (as 4 perguntas da lite; só neste navegador)

function lerSobreVoce() {
  try { return JSON.parse(localStorage.getItem("sobre-voce") || "{}"); } catch { return {}; }
}

function salvarSobreVoce(r) {
  try { localStorage.setItem("sobre-voce", JSON.stringify(r)); } catch { /* segue */ }
}

// Até 19/12/2026 o "Não" da bike escondia também o Bicicletar: quem respondeu assim
// continua sem os dois, agora que são separados. Uma vez só.
try {
  if (!localStorage.getItem("bike-separada")) {
    const r = lerSobreVoce();
    if (r.bike === false) salvarSobreVoce({ ...r, bicicletar: false });
    localStorage.setItem("bike-separada", "1");
  }
} catch { /* segue */ }

const FREQUENCIAS = [["todo-dia", "Todo dia ou quase"], ["as-vezes", "Às vezes"], ["conhecendo", "Estou conhecendo a cidade"]];

/**
 * Item do Mais e primeira visita (inicio = true, com "Pular"). Cada toque já grava.
 * Todo dia: nada muda; conhecendo a cidade: sem os atalhos de Casa e Trabalho.
 * Bike e Bicicletar (este só pelo Mais): aparecem sem resposta, e o "Não" de cada um esconde só ele.
 * Meia e elevador: no cartão aberto da tela inicial, só com "Sim".
 */
function telaSobreVoce(inicio) {
  const r = lerSobreVoce();
  const op = (campo, valor, rotulo) =>
    `<button type="button" class="sv-op ${r[campo] === valor ? "sel" : ""}" data-campo="${campo}" data-valor="${esc(JSON.stringify(valor))}">${esc(rotulo)}</button>`;
  const simNao = (campo) => op(campo, true, "Sim") + op(campo, false, "Não");
  tela.innerHTML = `<h2 class="titulo-aba">${inicio ? "Vamos deixar do seu jeito?" : "Conte sobre você"}</h2>
    <p class="dica">${inicio ? "4 perguntas rápidas. " : ""}Fica só neste aparelho. Não tem cadastro.</p>
    <h4 class="sv-pergunta">Com que frequência você anda de metrô ou VLT?</h4>
    <div class="sv-ops">${FREQUENCIAS.map(([v, n]) => op("frequencia", v, n)).join("")}</div>
    <h4 class="sv-pergunta">Você leva bicicleta no metrô ou no VLT?</h4>
    <div class="sv-ops">${simNao("bike")}</div>
    ${inicio ? "" : `<h4 class="sv-pergunta">Você usa o Bicicletar?</h4>
    <div class="sv-ops">${simNao("bicicletar")}</div>`}
    <h4 class="sv-pergunta">Você paga meia ou tem gratuidade?</h4>
    <div class="sv-ops">${simNao("meia")}</div>
    <h4 class="sv-pergunta">Você precisa de elevador ou rampa?</h4>
    <p class="dica">Também vale para quem anda com carrinho de bebê ou mala.</p>
    <div class="sv-ops">${simNao("acesso")}</div>
    ${inicio ? "" : `<a class="iv-linha" href="#/personalizar"><span>🎨 Como os horários aparecem</span><b>${esc(ESTILOS.find(([id]) => id === estiloInicio())?.[1] ?? "")} ›</b></a>`}
    <div class="sv-rodape">${inicio ? `<a class="sv-pular" href="#/">Pular</a>` : "<span></span>"}<a class="botao" href="#/">Pronto</a></div>`;
  tela.querySelectorAll(".sv-op").forEach((b) => b.addEventListener("click", () => {
    const atual = lerSobreVoce();
    atual[b.dataset.campo] = JSON.parse(b.dataset.valor);
    try { localStorage.setItem("sobre-voce", JSON.stringify(atual)); } catch { /* segue */ }
    telaSobreVoce(inicio);
  }));
}

/** Os toques que abrem o roteiro ou Sua viagem, nos cartões da tela inicial. */
function ligarViagens() {
  tela.querySelectorAll(".faixa-linha, .toque-viagem").forEach((b) => b.addEventListener("click", () => {
    const { origem, destino, lugar } = b.dataset;
    abrirViagem({ origem, destino, lugar: lugar || null });
  }));
  tela.querySelectorAll(".faixa-outro[data-origem]").forEach((b) => b.addEventListener("click", () => abrirViagem({ origem: b.dataset.origem, destino: "", lugar: null })));
}

/** Item do Mais: as estações, os horários e os dias. Grava a cada mudança. */
function telaIdaVolta() {
  const { grade } = estado.dados;
  const iv = lerIdaVolta();
  const salvos = lerLugares();
  const nome = (v) => {
    const [, e] = (v || "").split("|");
    return e && grade.estacoes[e] ? esc(semSufixo(grade.nome(e))) : "Escolher";
  };
  const faculdade = iv.tipo === "faculdade";
  const hm = (m) => (m == null ? "" : hora(m));
  const DIAS = [[1, "Seg"], [2, "Ter"], [3, "Qua"], [4, "Qui"], [5, "Sex"], [6, "Sáb"]];
  tela.innerHTML = `<h2 style="font-size:1.4rem">Sua ida e volta</h2>
    <p class="dica">O caminho que você faz quase todo dia. Fica só neste navegador.</p>
    <p class="grupo">Você vai para</p>
    <div class="chips"><button class="chip ${faculdade ? "" : "iv-marcado"}" data-tipo="trabalho">💼 Trabalho</button>
      <button class="chip ${faculdade ? "iv-marcado" : ""}" data-tipo="faculdade">🎓 Faculdade</button></div>
    <a class="iv-linha" href="#/lugar/casa/ida-volta"><span>🏠 Casa</span><b>${nome(salvos.casa)} ›</b></a>
    <a class="iv-linha" href="#/lugar/trabalho/ida-volta"><span>${faculdade ? "🎓 Faculdade" : "💼 Trabalho"}</span><b>${nome(salvos.trabalho)} ›</b></a>
    <p class="grupo">Seus horários</p>
    <label class="iv-linha"><span>Preciso chegar até</span><input type="time" id="iv-chegar" value="${hm(iv.chegar)}"></label>
    <label class="iv-linha"><span>${faculdade ? "Minha aula termina às" : "Costumo sair de lá às"}</span><input type="time" id="iv-sair" value="${hm(iv.sair)}"></label>
    <p class="grupo">Nos dias</p>
    <div class="chips">${DIAS.map(([d, n]) => `<button class="chip ${iv.dias.includes(d) ? "iv-marcado" : ""}" data-dia="${d}">${n}</button>`).join("")}</div>
    <p><a class="botao largo" href="#/">Salvar</a></p>`;
  const paraMinutos = (texto) => {
    const [h, m] = texto.split(":").map(Number);
    return Number.isNaN(h) || Number.isNaN(m) ? null : h * 60 + m;
  };
  tela.querySelectorAll("[data-tipo]").forEach((b) => b.addEventListener("click", () => {
    salvarIdaVolta({ ...lerIdaVolta(), tipo: b.dataset.tipo });
    telaIdaVolta();
  }));
  tela.querySelectorAll("[data-dia]").forEach((b) => b.addEventListener("click", () => {
    const atual = lerIdaVolta(), d = +b.dataset.dia;
    salvarIdaVolta({ ...atual, dias: atual.dias.includes(d) ? atual.dias.filter((x) => x !== d) : [...atual.dias, d] });
    telaIdaVolta();
  }));
  for (const [id, campo] of [["iv-chegar", "chegar"], ["iv-sair", "sair"]]) {
    document.getElementById(id).addEventListener("change", (e) => salvarIdaVolta({ ...lerIdaVolta(), [campo]: e.target.value ? paraMinutos(e.target.value) : null }));
  }
}

// ---------- viagens recentes (as 3 últimas vistas, como no app; só neste navegador)

function lerRecentes() {
  try { return JSON.parse(localStorage.getItem("recentes") || "[]"); } catch { return []; }
}

function salvarRecentes(l) {
  try { localStorage.setItem("recentes", JSON.stringify(l.slice(0, 3))); } catch { /* segue */ }
}

/** A viagem vista vai para o topo, sem repetir o mesmo trajeto. */
function guardarRecente(r) {
  const igual = (x) => x.origem === r.origem && x.destino === r.destino && (x.lugar || null) === (r.lugar || null);
  salvarRecentes([{ ...r, em: Date.now() }, ...lerRecentes().filter((x) => !igual(x))]);
}

function blocoRecentes() {
  const { grade, regras } = estado.dados;
  const t = agora();
  const dia = diaDaViagem(t);
  // Saída e chegada de quem sai agora; num domingo sem metrô, nenhum horário.
  const r2 = dia && !dia.domingo ? new Roteador(grade, regras, perfilGuardado()) : null;
  const itens = lerRecentes().map((r, i) => {
    const [lo, eo] = r.origem.split("|"), [ld, ed] = r.destino.split("|");
    const a = grade.linha(lo), b = grade.linha(ld);
    if (!a || !b || !grade.estacoes[eo] || !grade.estacoes[ed]) return "";
    const linhas = [a, ...(b.id !== a.id ? [b] : [])];
    const parada = linhas.some((l) => linhaParada(regras, dia?.data ?? t.data, l.nome));
    const o = r2 && !parada ? r2.planejar({ linha: lo, est: eo }, { linha: ld, est: ed }, t.minutos - 2, 1, dia.evitar)[0] : null;
    const lugar = r.lugar ? buscarLugares(regras, r.lugar, 50).find((x) => x.nome === r.lugar) : null;
    const horas = o ? `<span class="recente-horas"><b>chega ${hora(o.chega + (lugar ? minutosAPe(lugar, fatorPerfil()) : 0))}</b><small>sai ${hora(o.sai)}</small></span>` : "";
    return `<div class="recente"><button class="recente-abrir" data-r="${i}">🕘 <span><strong>${esc(semSufixo(grade.nome(eo)))} → ${esc(r.lugar || semSufixo(grade.nome(ed)))}</strong>
      <small>${linhas.map((l) => `<span class="ponto" style="background:${cor(l)}"></span>`).join("")} ${linhas.map((l) => esc(l.nome)).join(" → ")}${r.lugar ? " · a pé no fim" : ""}</small></span>${horas}</button>
      <button class="recente-tirar" data-tirar="${i}" aria-label="Remover dos recentes">✕</button></div>`;
  }).join("");
  return itens ? `<p class="grupo">Recentes</p>${itens}` : "";
}

/** Abre o roteiro de uma viagem recente. */
function abrirRecente(i) {
  const r = lerRecentes()[i];
  if (r) abrirViagem(r);
}

function abrirViagem(r) {
  estado.viagem = { destino: r.destino, lugar: r.lugar || null, nota: null, busca: "", hora: null, escolhido: 0 };
  const [lo, eo] = r.origem.split("|");
  location.hash = `#/viagem/${lo}/${eo}`;
}

/** Aba "Planeje sua viagem": "Para onde você vai?", os atalhos de Casa e Trabalho e as viagens recentes. */
function telaRotas() {
  tela.innerHTML = `<h2 class="titulo-aba">Planeje sua viagem</h2>
    <a class="para-onde" href="#/viagem">${LUPA} Para onde você vai?</a>
    ${atalhosLugares(agora())}${blocoRecentes()}`;
  tela.querySelectorAll("[data-r]").forEach((b) => b.addEventListener("click", () => abrirRecente(+b.dataset.r)));
  tela.querySelectorAll("[data-tirar]").forEach((b) => b.addEventListener("click", () => {
    salvarRecentes(lerRecentes().filter((_, i) => i !== +b.dataset.tirar));
    telaRotas();
  }));
}

/** Aba Linhas: toque numa linha para ver as estações. */
function telaLinhas() {
  const { grade } = estado.dados;
  tela.innerHTML = `<h2 class="titulo-aba">Linhas</h2>
    <p class="dica">Toque numa linha para ver as estações.</p>
    <div class="lista-linhas">${grade.linhas.map((l) =>
    `<a href="#/linha/${l.id}" style="--cor:${cor(l)}"><strong>${esc(l.nome)}</strong>
      <small>${esc(l.descricao)} · ${grade.estacoesDaLinha(l).length ? `${grade.estacoesDaLinha(l).length} estações` : "não opera hoje"}</small></a>`).join("")}</div>`;
}

/** A linha da estação mais perto de quem liberou a localização (para a Nina). */
function linhaMaisPerto() {
  const { grade } = estado.dados;
  if (!estado.pos) return null;
  let melhor = null;
  for (const linha of grade.linhas) {
    for (const id of grade.estacoesDaLinha(linha)) {
      const e = grade.estacoes[id];
      const d = distancia(estado.pos.lat, estado.pos.lon, e.lat, e.lon);
      if (!melhor || d < melhor.d) melhor = { d, nome: linha.nome };
    }
  }
  return melhor?.nome ?? null;
}

/**
 * Super NINA (regras.json "nina"): denúncia de importunação pelo WhatsApp. No
 * Mais, só o rostinho e "Nina", sem palavra que chame atenção de quem olha a
 * tela; o toque abre a conversa. Some perto de Sobral e do Cariri, onde ela não
 * atende. Nada aqui fica registrado.
 */
function linkNina() {
  const n = estado.dados.regras?.nina;
  const numero = String(n?.whatsapp || "").replace(/\D/g, "");
  if (numero.length < 12) return null;
  const linha = linhaMaisPerto()?.trim().toLowerCase();
  const linhas = (n.linhas || []).map((l) => l.trim().toLowerCase());
  return !linha || linhas.includes(linha) ? `https://wa.me/${numero}` : null;
}

const ROSTO_NINA = `<svg viewBox="0 0 48 48" aria-hidden="true"><rect width="48" height="48" rx="12" fill="#6b4a9e"/><g fill="#2b1d40"><circle cx="17" cy="17" r="6"/><circle cx="24" cy="13" r="6.5"/><circle cx="31" cy="17" r="6"/><circle cx="14" cy="24" r="5"/><circle cx="34" cy="24" r="5"/></g><circle cx="24" cy="24" r="8" fill="#c68a5e"/><path d="M12 44c1-8 6-11 12-11s11 3 12 11z" fill="#fff"/><path d="M33 6h9a2 2 0 0 1 2 2v5a2 2 0 0 1-2 2h-5l-3 3v-3h-1a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2z" fill="#fff"/><rect x="37.2" y="7.5" width="1.6" height="3.6" rx=".8" fill="#6b4a9e"/><circle cx="38" cy="12.8" r=".9" fill="#6b4a9e"/></svg>`;

/** O Mais da barra de baixo: sobe de baixo; fecha tocando fora, num item ou no voltar. */
function abrirMais() {
  const folha = document.getElementById("mais");
  const passagem = estado.dados.regras?.guia_passagem;
  // Como no app: Passatempos em "Para a viagem" (o jogo é para o metrô); a Nina fica só na
  // barra de baixo; o passeio pelo site, no Sobre (o fim do Conheça o app já convida para a
  // Play); passar o app
  // é o botão do rodapé.
  folha.innerHTML = `<div class="alca"></div><h3>Mais</h3>
    <h4>Para a viagem</h4>
    ${passagem ? `<a href="#/passagem"><span class="ic">🎫</span><span>Passagem<small>valores, meia, o que pode levar, ouvidoria</small></span></a>` : ""}
    <a href="../passatempos/"><span class="ic">🧩</span><span>Passatempos<small>caça-palavras e cruzadinha, um novo por dia</small></span></a>
    <h4>Seu dia a dia</h4>
    <a href="#/dias-especiais"><span class="ic">🗓️</span><span>Feriados e dias especiais<small>quando o metrô e o VLT mudam de horário ou param</small></span></a>
    <a href="#/ida-volta"><span class="ic">⇄</span><span>Sua ida e volta<small>casa, trabalho ou faculdade e seus horários</small></span></a>
    <h4>Do seu jeito</h4>
    <a href="#/sobre-voce"><span class="ic">🙋</span><span>Conte sobre você<small>o visual e o que você usa</small></span></a>
    <a href="#/noticias"><span class="ic">📰</span><span>Notícias do Metrofor<small>só as que mudam o horário ou todas</small></span></a>
    <h4>O app</h4>
    <a href="#/conheca"><span class="ic">🧭</span><span>Conheça o app<small>o que ele faz além do horário, com exemplos</small></span></a>
    <a href="#/fontes"><span class="ic">🔎</span>De onde vem cada informação</a>
    <a href="#/sobre"><span class="ic">ⓘ</span><span>Sobre o app<small>fale com quem faz o app, privacidade e o site</small></span></a>
    <div class="folha-rodape"><button type="button" class="botao secundario" id="mais-divulgar">▦ Passar o app para alguém</button>
      <p>Versão lite · app não oficial</p></div>`;
  folha.querySelectorAll("a").forEach((a) => a.addEventListener("click", () => folha.close()));
  folha.querySelector("#mais-divulgar").addEventListener("click", () => {
    folha.close();
    passarApp();
  });
  // Toque no fundo escuro (fora da folha) fecha.
  folha.onclick = (e) => { if (e.target === folha) folha.close(); };
  folha.showModal();
}
document.getElementById("abrir-mais").addEventListener("click", () => estado.dados && abrirMais());

/** A Nina na barra de baixo (só nela, não no Mais); some onde a Super NINA não atende. */
function abaNina() {
  const a = document.getElementById("aba-nina");
  const link = estado.dados ? linkNina() : null;
  if (!a.innerHTML) a.innerHTML = `${ROSTO_NINA}Nina`;
  if (link) a.href = link;
  a.hidden = !link;
  document.querySelector(".barra").classList.toggle("cinco", Boolean(link));
}

/** Marca na barra de baixo a aba da tela aberta. */
function marcarAba(parte) {
  const aba = { "": "inicio", rotas: "rotas", viagem: "rotas", lugar: "rotas", ir: "rotas",
    linhas: "linhas", linha: "linhas" }[parte] ?? "";
  document.querySelectorAll(".barra [data-aba]").forEach((el) => {
    el.classList.toggle("ativa", el.dataset.aba === aba);
    if (el.tagName === "A") el.toggleAttribute("aria-current", el.dataset.aba === aba);
  });
}

// ---------- Casa e Trabalho (a mesma ideia do app)

const LUGARES = [
  { chave: "casa", nome: "Casa", emoji: "🏠", pergunta: "Qual estação fica perto da sua casa?" },
  { chave: "trabalho", nome: "Trabalho", emoji: "💼", pergunta: "Qual estação fica perto do seu trabalho?" },
];

/** Casa e Trabalho, ou Casa e Faculdade, conforme "Sua ida e volta". */
function lugaresAtuais() {
  const faculdade = lerIdaVolta().tipo === "faculdade";
  return LUGARES.map((l) => (l.chave === "trabalho" && faculdade
    ? { ...l, nome: "Faculdade", emoji: "🎓", pergunta: "Qual estação fica perto da sua faculdade?" } : l));
}

/** { casa: "linha|estação", trabalho: … }: só a estação, guardada neste navegador. */
function lerLugares() {
  try { return JSON.parse(localStorage.getItem("lugares") || "{}"); } catch { return {}; }
}

function salvarLugar(chave, valor) {
  const l = lerLugares();
  if (valor) l[chave] = valor; else delete l[chave];
  try { localStorage.setItem("lugares", JSON.stringify(l)); } catch { /* segue */ }
}

/**
 * Cada lugar com a estação de hoje: o nome, a chegada de quem sai agora da
 * estação de origem, ou "aqui" (já é a estação de onde se sai).
 */
function infoLugares(t, origem = origemPadrao()) {
  const { grade, regras } = estado.dados;
  const salvos = lerLugares();
  const [lo, eo] = origem ? origem.split("|") : [];
  const dia = diaDaViagem(t);
  const r = lo && dia && !dia.domingo ? new Roteador(grade, regras, perfilGuardado()) : null;
  return lugaresAtuais().map((lugar) => {
    const [ld, ed] = (salvos[lugar.chave] || "").split("|");
    if (!grade.linha(ld) || !grade.estacoes[ed]) return { ...lugar, valor: null };
    const nome = semSufixo(grade.nome(ed));
    const aqui = Boolean(eo) && semSufixo(grade.nome(eo)) === nome;
    const o = !aqui && r && !linhaParada(regras, dia.data, grade.linha(ld).nome)
      ? r.planejar({ linha: lo, est: eo }, { linha: ld, est: ed }, t.minutos - 2, 1, dia.evitar)[0] : null;
    return { ...lugar, valor: `${ld}|${ed}`, estacao: nome, aqui, chega: o ? o.chega : null };
  });
}

/** Os atalhos debaixo de "Para onde você vai?"; o lugar onde a pessoa está vai para o fim. */
function atalhosLugares(t) {
  // Sem localização não se sabe de onde a pessoa sai: só o nome da estação.
  const lugares = infoLugares(t, estado.pos ? origemPadrao() : "").sort((a, b) => Boolean(a.aqui) - Boolean(b.aqui));
  const algum = lugares.some((l) => l.valor);
  return `<div class="lugares">${lugares.map((l) => !l.valor
    ? `<a class="lugar vazio" href="#/lugar/${l.chave}"><span class="emoji">${l.emoji}</span>Definir ${l.nome}</a>`
    : `<a class="lugar ${l.aqui ? "" : "cheio"}" href="#/ir/${l.chave}"><span class="emoji">${l.emoji}</span>
        <span><strong>${l.nome}</strong><small>${[l.aqui ? "" : esc(l.estacao),
          l.aqui ? "você está aqui" : l.chega != null ? `chega ${hora(l.chega)}` : ""].filter(Boolean).join(" · ")}</small></span></a>`,
  ).join("")}${algum ? `<a class="trocar-lugar" href="#/lugar/${lugares.find((l) => l.valor).chave}">Trocar</a>` : ""}</div>`;
}

/** Um toque no atalho: o roteiro até lá, saindo da estação mais perto (já nela, a lista). */
function irParaLugar(chave) {
  const l = infoLugares(agora()).find((x) => x.chave === chave);
  if (!l?.valor) { location.replace(`#/lugar/${chave}`); return; }
  estado.viagem = { destino: l.aqui ? "" : l.valor, busca: "", hora: null, escolhido: 0 };
  location.replace("#/viagem");
}

/** Escolher (ou apagar) a estação de Casa ou de Trabalho. */
function telaLugar(chave, de) {
  const depois = de === "ida-volta" ? "#/ida-volta" : "#/";
  const { grade } = estado.dados;
  const lugar = lugaresAtuais().find((l) => l.chave === chave) || LUGARES[0];
  const atual = lerLugares()[lugar.chave];
  const outro = lugaresAtuais().find((l) => l.chave !== lugar.chave);
  tela.innerHTML = `<h2 style="font-size:1.4rem">${lugar.emoji} ${lugar.pergunta}</h2>
    <p class="dica">O app guarda só a estação, não o seu endereço. Fica só neste navegador.</p>
    <div class="chips">${atual ? `<button class="chip" id="l-nenhuma">Nenhuma</button>` : ""}
      <a class="chip" href="#/lugar/${outro.chave}">${outro.emoji} Trocar ${outro.nome}</a>
      <a class="chip" href="${depois}">Voltar</a></div>
    ${CAMPO_ESTACAO}`;
  ligarEscolhaEstacao(atual, (valor) => {
    salvarLugar(lugar.chave, valor);
    location.replace(depois);
  });
  document.getElementById("l-nenhuma")?.addEventListener("click", () => {
    salvarLugar(lugar.chave, null);
    location.replace(depois);
  });
}

/**
 * "Escolher minha estação": a da tela inicial, para quem não quer dar a localização. Da
 * primeira visita ([primeira]), volta para o guia, na tela seguinte.
 */
function telaMinhaEstacao(primeira) {
  const voltar = primeira ? "#/conheca/inicio/1" : "#/";
  tela.innerHTML = `<h2 style="font-size:1.4rem">★ Qual é a sua estação?</h2>
    <p class="dica">Os horários dela aparecem na tela inicial. Fica só neste navegador.</p>
    <div class="chips"><a class="chip" href="${voltar}">Voltar</a></div>
    ${CAMPO_ESTACAO}`;
  ligarEscolhaEstacao(lerMinhaEstacao(), (valor) => {
    // Também é de onde a pessoa sai em "Para onde você vai?".
    try { localStorage.setItem("minha-estacao", valor); localStorage.setItem("origem", valor); } catch { /* segue */ }
    estado.erroLocal = null;
    location.replace(primeira ? "#/conheca/inicio/2" : "#/");
  });
}

const CAMPO_ESTACAO = `<label class="campo"><input id="l-busca" type="search" autocomplete="off" placeholder="Digite o nome da estação" style="width:100%"></label>
    <div id="l-lista"></div>`;

/** A busca e a lista de CAMPO_ESTACAO: marca a [atual] e chama [aoEscolher] com "linha|estação". */
function ligarEscolhaEstacao(atual, aoEscolher) {
  const { grade } = estado.dados;
  const lista = document.getElementById("l-lista");
  const mostrar = (busca) => {
    const agulha = semAcento(busca.trim());
    lista.innerHTML = grade.linhas.map((l) => {
      const ests = grade.estacoesDaLinha(l).filter((id) => !agulha || semAcento(semSufixo(grade.nomeBusca(id))).includes(agulha));
      return ests.length ? `<p class="grupo"><span class="ponto" style="background:${cor(l)}"></span>${esc(l.nome)}</p>
        ${ests.map((id) => `<button class="destino" data-v="${l.id}|${id}"><span>${esc(semSufixo(grade.nome(id)))}</span>
          ${atual === `${l.id}|${id}` ? "<small>escolhida</small>" : ""}</button>`).join("")}` : "";
    }).join("") || `<p class="vazio">Nenhuma estação com esse nome.</p>`;
    lista.querySelectorAll("button[data-v]").forEach((b) => b.addEventListener("click", () => aoEscolher(b.dataset.v)));
  };
  const busca = document.getElementById("l-busca");
  busca.addEventListener("input", () => mostrar(busca.value));
  mostrar("");
}

/**
 * A versão lite é a porta de entrada: uma linha fixa no topo convida a baixar
 * o app completo na Play Store. Fora do
 * Android, pergunta antes se a pessoa tem Android; no Android, diz o que a lite
 * não faz e pode ser fechada.
 */
function convite() {
  if (!ANDROID) return `<a class="convite" href="${PLAY_STORE}" target="_blank" rel="noopener">📲 Tem Android? Baixe o app completo na Play Store ›</a>`;
  // No Android, o que a lite não faz, e dá para fechar (fica fechado neste navegador).
  try { if (localStorage.getItem("convite-fechado")) return ""; } catch { /* segue */ }
  return `<div class="convite convite-android"><a href="${PLAY_STORE}" target="_blank" rel="noopener">📲 No app completo, o celular avisa a hora de descer. Baixe na Play Store ›</a>
    <button id="fechar-convite" aria-label="Fechar o convite">✕</button></div>`;
}

async function instalar() {
  if (!pedidoInstalar) return;
  pedidoInstalar.prompt();
  await pedidoInstalar.userChoice.catch(() => null);
  pedidoInstalar = null;
  render();
}

function lerNumero(chave) {
  try { return Number(localStorage.getItem(chave)) || 0; } catch { return 0; }
}

function telaLinha(linhaId) {
  const { grade } = estado.dados;
  const linha = grade.linha(linhaId);
  if (!linha) return telaNaoAchei();
  tela.innerHTML = `<h2><span class="ponto" style="background:${cor(linha)}"></span> ${esc(linha.nome)}</h2>
    <p class="dica">${esc(linha.descricao)}</p>
    <div class="lista-estacoes">${grade.estacoesDaLinha(linha).map((id) =>
      `<a href="#/estacao/${linha.id}/${id}">${esc(grade.nome(id))}</a>`).join("")}</div>
    ${grade.estacoesDaLinha(linha).length ? "" : `<p class="vazio">Esta linha não opera hoje.</p>`}`;
}

function telaEstacao(linhaId, stopId, sentidoId) {
  const { grade } = estado.dados;
  const linha = grade.linha(linhaId);
  if (!linha || !grade.estacoes[stopId]) return telaNaoAchei();
  const t = agora();
  const sentidos = grade.sentidosDePartida(linha, stopId);
  const sentido = sentidos.find((s) => String(s.id) === sentidoId) || sentidos[0];
  const { hoje, amanha } = partidasComAmanha(linha, sentido, stopId);
  const lista = proximas(hoje, t.minutos, PROXIMAS, amanha);
  const domingo = domingoSemOperacao(t);
  // Esperas longas na grade de hoje (a Linha Oeste fica até 2h30 sem VLT no meio do dia).
  const esperas = esperasLongas(hoje);

  let html = `<h2 style="font-size:1.4rem;margin-bottom:0">${esc(grade.nome(stopId))}</h2>
    <p class="dica" style="margin-top:2px"><span class="ponto" style="background:${cor(linha)}"></span> ${esc(linha.nome)}</p>`;
  const info = infoEstacao(estado.dados.regras, stopId, grade.nome(stopId));
  const endereco = info?.endereco;
  const tarifa = passagemDaLinha(estado.dados.regras, linha.nome);
  if (endereco || tarifa) {
    html += `<p class="dica">${[endereco && esc(endereco), tarifa && `Passagem: ${esc(tarifa)}`].filter(Boolean).join("<br>")}</p>`;
    html += fonte("passagem", "margin-top:-8px");
  }
  // Meia, gratuidade e onde tirar o cartão: o guia do regras.json.
  if (tarifa && estado.dados.regras?.guia_passagem) {
    html += `<p style="margin-top:-6px"><a class="link-guia" href="#/passagem">Meia, cartões e o que pode levar ›</a></p>`;
  }
  // Aviso livre da estação (regras.json), como o de estação subterrânea.
  if (info?.aviso) html += `<p class="aviso">${esc(info.aviso)}</p>${info.subterranea ? fonte("subterranea", "margin-top:-6px") : ""}`;
  // Avisos da linha toda (regras.json), como o do vagão feminino da Linha Sul.
  for (const a of avisosDaLinha(estado.dados.regras, linha.nome)) {
    html += `<p class="dica">${esc(a.texto)}</p>${a.fonte ? fonte(a.fonte, "margin-top:-8px") : ""}`;
  }
  html += linhaAcesso(info?.acesso, `#/acesso/${linha.id}/${stopId}`);
  html += trilhoDeSentidos(linha, stopId, sentidos, sentido);
  const via = viaDoSentido(sentido, stopId);
  if (via) html += `<p class="dica via">${via}</p>`;
  // Domingo comum: nenhum horário; o metrô volta na segunda, então vale também a notícia de amanhã.
  html += avisoDomingo(t, fraseDaSegunda(linha.id, stopId)) + avisosMetrofor(!domingo) + avisoParada(linha, t, stopId);
  // Domingo sem operação ou linha parada hoje: nenhum horário de hoje (25/12/2026).
  if (domingo || paradaHoje(linha, t)) {
    html += avisoBike(linha, stopId, t);
    html += `<a class="botao secundario largo" href="#/viagem/${linha.id}/${stopId}">${LUPA} Ir daqui para outra estação</a>`;
    html += blocoPerto(stopId);
    html += blocoNome(stopId);
    tela.innerHTML = html;
    return;
  }
  html += `<h2>Próximas partidas</h2>`;
  if (!lista.length) {
    const fim = fimDoDia(linha, sentido, stopId);
    const vazio = sentido.naoPublicado ? "O Metrofor não publicou os horários deste sentido hoje." : "Sem mais partidas hoje.";
    html += `<p class="vazio">${vazio}</p>${fim ? `<p class="dica">${fim}</p>` : ""}`;
  } else {
    html += `<div class="cartao proximas" style="padding:4px 0">${lista.map((p, i) =>
      `<button data-m="${p.m}" data-amanha="${p.amanha}">
        <span><span class="hora">${hora(p.m)}</span>${p.amanha ? "<small>amanhã</small>" : ""}${
          !p.amanha && esperas.has(p.m) ? `<span class="espera">Depois deste, o próximo só às ${hora(esperas.get(p.m))}</span>` : ""}</span>
        <span>${falta(minutosAte(p, t.minutos))}</span></button>`).join("")}</div>`;
  }
  // Os próximos horários de cada sentido, prontos para mandar (só com metrô ainda hoje).
  if (sentidos.some((s) => grade.partidas(s, stopId).some((m) => m >= t.minutos))) {
    html += BOTAO_COMPARTILHAR(textoEstacao(linha, stopId, t), "Compartilhar os próximos horários");
  }
  html += `<p class="dica">Toque em qualquer horário de hoje (aqui ou em "Todos os horários", mais abaixo) para criar um lembrete na agenda.</p>`;
  html += avisoBike(linha, stopId, t);
  html += avisoVolumes(linha, stopId, t);
  html += blocoIntegracao(stopId, t);
  html += `<a class="botao secundario largo" href="#/viagem/${linha.id}/${stopId}">${LUPA} Ir daqui para outra estação</a>`;
  html += blocoPerto(stopId);
  html += `<h2>Todos os horários</h2><div class="todos">${hoje.map((m) => {
    const passou = m < t.minutos;
    const seguinte = esperas.get(m);
    const espera = seguinte === undefined ? "" : `<span class="espera${seguinte < t.minutos ? " passou" : ""}">⏳ ${
      duracaoCurta(seguinte - m)} sem ${veiculo(linha.nome)}</span>`;
    return `<button data-m="${m}" data-amanha="false" class="${passou ? "passou" : ""}" ${passou ? "disabled" : ""}>${hora(m)}</button>${espera}`;
  }).join("")}</div>`;
  html += blocoNome(stopId);
  tela.innerHTML = html;

  tela.querySelectorAll("button[data-m]:not([disabled])").forEach((b) => b.addEventListener("click", () =>
    lembrete(linha, sentido, stopId, +b.dataset.m, b.dataset.amanha === "true")));
}

// ---------- acessibilidade da estação (regras.json, "acesso"), como no app

const WHATSAPP_RELATO = "https://wa.me/5585997619295?text=";
const EMAIL_RELATO = "giovanildos@gmail.com";

/** Como a cadeira de rodas chega à plataforma: elevador, plataforma elevatória, rampa ou só escada. */
function formaDeAcesso(a) {
  return a.elevador > 0 ? "elevador" : a.plataforma_elevatoria > 0 ? "plataforma" : a.rampa > 0 ? "rampa" : "escada";
}

/** "2 elevadores e escada rolante", "Acesso por rampa"; null sem elevador nem rampa. */
function resumoAcesso(a) {
  const f = formaDeAcesso(a);
  if (f === "elevador") {
    const e = `${a.elevador} ${a.elevador === 1 ? "elevador" : "elevadores"}`;
    return a.escada_rolante > 0 ? `${e} e escada rolante` : e;
  }
  return f === "rampa" ? "Acesso por rampa" : null;
}

/**
 * Na tela da estação: com elevador ou rampa, uma linha curta; sem elevador, o aviso,
 * para todos (quem leva carrinho de bebê também precisa saber). Sem dados, só para
 * quem escolheu "cadeira de rodas" ou disse que precisa de elevador ([precisa]).
 */
function linhaAcesso(a, href, precisa = false) {
  if (!a) {
    return precisa || perfilGuardado() === "cadeira_de_rodas"
      ? `<p class="dica">♿ Ainda não temos os dados de elevador e rampa desta estação. <a href="${href}">Você sabe? Conte pra gente ›</a></p>` : "";
  }
  const f = formaDeAcesso(a);
  if (f === "plataforma" || f === "escada") {
    return `<p class="aviso">♿ ${f === "plataforma"
      ? "<strong>Sem elevador.</strong> Para chegar à plataforma há uma plataforma elevatória, ligada por um funcionário. Peça na bilheteria."
      : "<strong>Sem elevador nem rampa.</strong> Peça ajuda a um funcionário da estação."}
      <br><a href="${href}"><strong>Elevador, rampa e escada ›</strong></a></p>`;
  }
  return `<p class="dica"><a href="${href}">♿ ${esc(resumoAcesso(a))} · ver tudo ›</a></p>`;
}

/** Elevador, plataforma elevatória, rampa e escada da estação, quem pode usar e o "Conte pra gente". */
function telaAcesso(linhaId, stopId) {
  const { grade, regras } = estado.dados;
  const linha = grade.linha(linhaId);
  if (!linha || !grade.estacoes[stopId]) return telaNaoAchei();
  const nome = semSufixo(grade.nome(stopId));
  const a = infoEstacao(regras, stopId, grade.nome(stopId))?.acesso;
  const item = (nomeItem, n, desc = "") => `<p class="item-acesso"><span><strong>${nomeItem}</strong>${desc ? `<br><span class="dica">${desc}</span>` : ""}</span>
    <strong class="${n > 0 ? "" : "nao-tem"}">${n > 0 ? n : "não tem"}</strong></p>`;
  let html = `<h2 style="font-size:1.4rem;margin-bottom:0">Acessibilidade</h2>
    <p class="dica" style="margin-top:2px"><span class="ponto" style="background:${cor(linha)}"></span> ${esc(nome)} · ${esc(linha.nome)}</p>`;
  if (!a) {
    html += `<p>Ainda não temos os dados de elevador e rampa desta estação.</p>`;
  } else {
    html += `<div class="tarifas">${item("🛗 Elevador", a.elevador)}
      ${a.plataforma_elevatoria > 0 ? item("♿ Plataforma elevatória", a.plataforma_elevatoria,
        "Sobe a escada com a cadeira de rodas. Um funcionário liga e acompanha: peça na bilheteria.") : ""}
      ${item("↗ Rampa", a.rampa)}${item("🪜 Escada", a.escada)}${item("⇅ Escada rolante", a.escada_rolante)}</div>`;
  }
  html += `<div class="aviso quadro"><strong>Dentro do metrô e do VLT</strong><br>Todos têm espaço para cadeira de rodas, com cinto de segurança.</div>
    <div class="aviso quadro"><strong>Quem pode usar o elevador e a plataforma</strong><br>Pessoa com deficiência ou mobilidade reduzida,
      idoso, gestante e quem está em situação de fragilidade, como quem leva carrinho de bebê. Os outros vão pela escada.</div>`;
  const msg = `Metrô Ceará · acessibilidade da estação ${nome} (${linha.nome}): `;
  html += `<h2>${a ? "Encontrou algo diferente?" : "Você sabe como é?"}</h2>
    <p class="dica">Elevador parado, plataforma sem funcionário, rampa bloqueada… Conte pra gente: ajuda quem vem depois.</p>
    <a class="botao largo" href="${WHATSAPP_RELATO}${encodeURIComponent(msg)}" target="_blank" rel="noopener">Contar pelo WhatsApp</a>
    <a class="botao secundario largo" href="mailto:${EMAIL_RELATO}?subject=${encodeURIComponent(`Acessibilidade: ${nome}`)}&body=${encodeURIComponent(msg)}">Contar por e-mail</a>`;
  if (a) html += fonte("acessibilidade") + `<p class="dica">Um elevador pode estar parado para manutenção.</p>`;
  html += `<p><a href="#/estacao/${linha.id}/${stopId}">‹ ${esc(nome)}</a></p>`;
  tela.innerHTML = html;
}

/** Com cadeira de rodas: onde o roteiro embarca, troca de linha e desce, e como se chega à plataforma. */
function acessoDoRoteiro(o, grade) {
  const { regras } = estado.dados;
  const ids = [o.pernas[0].de, ...o.trocas.flatMap((x) => [x.lig.deEst, x.lig.paraEst]), o.pernas.at(-1).para];
  const ests = [...new Set(ids)].map((id) => ({ nome: semSufixo(grade.nome(id)), a: infoEstacao(regras, id, grade.nome(id))?.acesso }));
  const avisos = [...new Set(ests.map(({ nome, a }) => !a ? `${nome}: ainda não temos os dados de elevador e rampa.`
    : formaDeAcesso(a) === "plataforma" ? `${nome} não tem elevador: peça a plataforma elevatória na bilheteria.`
    : formaDeAcesso(a) === "escada" ? `${nome} não tem elevador nem rampa: peça ajuda a um funcionário.` : null).filter(Boolean))];
  // Uma linha por estação: na integração, vale a primeira das duas plataformas de mesmo nome.
  const vistos = new Set();
  const notas = ests.filter(({ nome }) => !vistos.has(nome) && vistos.add(nome))
    .map(({ nome, a }) => a && resumoAcesso(a) && `${nome}: ${resumoAcesso(a).replace(/^./, (c) => c.toLowerCase())}`).filter(Boolean);
  return avisos.map((x) => `<p class="aviso">♿ ${esc(x)}</p>`).join("")
    + (notas.length ? `<p class="dica">♿ ${esc(notas.join(" · "))}</p>` : "");
}

/** "Perto desta estação": hospital, universidade, shopping a uma caminhada curta (regras.json). */
function blocoPerto(stopId) {
  const { grade, regras } = estado.dados;
  const e = grade.estacoes[stopId];
  const perto = e ? pertoDaEstacao(regras, grade.nome(stopId), e.lat, e.lon).slice(0, 8) : [];
  if (!perto.length) return "";
  const fator = fatorPerfil();
  return `<h2>Perto desta estação</h2><div class="perto">${perto.map((l) =>
    `<div class="destino"><span>${emojiLugar(l)} ${esc(l.nome)}</span><small>${caminhada(l, fator)}</small></div>`).join("")}</div>
    <p class="dica">Distância a pé pelas ruas, aproximada.</p>${fonte("lugares", "margin-top:-8px")}`;
}

/** Quantas vezes o tempo a pé, pelo jeito de se deslocar escolhido (o mesmo do roteiro). */
function fatorPerfil() {
  const perfil = perfilGuardado();
  return estado.dados.regras?.deslocamento?.[perfil] ?? PERFIS.find((p) => p.chave === perfil)?.fator ?? 1;
}

// ---------- roteiro com integração (a mesma regra do app: roteiro.js)

const semSufixo = (nome) => nome.replace(/\s+-\s+(AE|NE)$/i, "");

function perfilGuardado() {
  try { return localStorage.getItem("perfil") || "andando"; } catch { return "andando"; }
}

const LUPA = `<svg class="lupa" viewBox="0 0 24 24" aria-hidden="true"><path d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg>`;

/** "Benfica" acha "Benfica", "anto" acha "Antônio Sales": sem acento nem maiúscula. */
const semAcento = (s) => s.normalize("NFD").replace(/[̀-ͯ]/g, "").toLowerCase();

/** A estação de onde a pessoa sai: a mais perto (com localização) ou a última usada. */
function origemPadrao() {
  const { grade } = estado.dados;
  if (estado.pos) {
    let melhor = null;
    for (const l of grade.linhas) {
      for (const id of grade.estacoesDaLinha(l)) {
        const e = grade.estacoes[id];
        const d = distancia(estado.pos.lat, estado.pos.lon, e.lat, e.lon);
        if (!melhor || d < melhor.d) melhor = { v: `${l.id}|${id}`, d };
      }
    }
    if (melhor) return melhor.v;
  }
  try {
    const o = localStorage.getItem("origem") || "";
    const [l, e] = o.split("|");
    if (grade.linha(l) && grade.estacoes[e]) return o;
  } catch { /* segue */ }
  return "";
}

/**
 * O dia do roteiro: hoje, ou a segunda num domingo sem operação anunciada (grade
 * de segunda, sem linhas paradas amanhã). null enquanto a grade de segunda não chega.
 */
function diaDaViagem(t) {
  const domingo = domingoSemOperacao(t);
  const grade = domingo ? estado.proximo : estado.dados.grade;
  if (!grade) return null;
  const data = domingo ? somarDias(t.data, 1) : t.data;
  const evitar = new Set(grade.linhas.filter((l) => linhaParada(estado.dados.regras, data, l.nome)).map((l) => l.id));
  return { domingo, grade, data, diaSemana: domingo ? 1 : t.diaSemana, evitar };
}

const AMANHA_HORA_INICIAL = 7 * 60; // de noite, a hora atual não ajudaria
const DIAS_CURTOS = ["dom", "seg", "ter", "qua", "qui", "sex", "sáb"];

/**
 * O que o roteiro pode mostrar de amanhã: situacao "previsao" (com grade, data e
 * linhas paradas, como diaDaViagem), "especial", "domingo" ou "desconhecido".
 */
function diaDeAmanha(t, linhas = []) {
  const { regras } = estado.dados;
  // O próximo dia com metrô para esta viagem, como no app: pula domingo sem operação e dia em
  // que o aviso para uma das [linhas] (no Natal, o sábado). [mais]: quantos dias depois de hoje.
  let mais = 1;
  for (; mais <= 7; mais++) {
    const data = somarDias(t.data, mais);
    const diaSemana = (t.diaSemana + mais) % 7;
    if (diaSemana === 0 && !regras?.operacoes?.[data]) continue;
    if (linhas.some((l) => linhaParada(regras, data, l?.nome || ""))) continue;
    break;
  }
  if (mais > 7) return { situacao: "nenhum", mais: 1, data: somarDias(t.data, 1) };
  const data = somarDias(t.data, mais);
  const diaSemana = (t.diaSemana + mais) % 7;
  if (diaEspecial(regras, data) && !regras?.operacoes?.[data]?.grade_comum) return { situacao: "especial", mais, data };
  // A grade guardada é a do próximo dia (ou da segunda): só serve para um dia do mesmo tipo.
  const tipoGuardado = tipoDoDia(estado.dados.proximoEhSegunda ? 1 : (t.diaSemana + 1) % 7);
  // Mais adiante (no Ano-Novo de sexta, o VLT Cariri só volta na segunda), a grade comum daquele dia.
  let grade = diaSemana !== 0 && tipoDoDia(diaSemana) === tipoGuardado ? estado.proximo : null;
  if (!grade && diaSemana !== 0 && mais > 1) {
    buscarComuns();
    grade = estado.comuns?.[tipoDoDia(diaSemana)] ?? null;
  }
  if (!grade) return { situacao: "desconhecido", mais, data };
  const evitar = new Set(grade.linhas.filter((l) => linhaParada(regras, data, l.nome)).map((l) => l.id));
  // Lembrete e "Avisar alguém" sabem de hoje e amanhã; mais adiante ([depois]), só o roteiro.
  return { situacao: "previsao", amanha: mais === 1, depois: mais > 1, mais, domingo: false, grade, data, diaSemana, evitar };
}

/** "Amanhã, ter 10/11" ou, mais adiante (no Natal, o sábado), "Sáb 26/12". */
function rotuloAmanha(t, mais = 1) {
  const [, m, d] = somarDias(t.data, mais).split("-");
  const dia = DIAS_CURTOS[(t.diaSemana + mais) % 7];
  return mais === 1 ? `Amanhã, ${dia} ${d}/${m}` : `${dia[0].toUpperCase()}${dia.slice(1)} ${d}/${m}`;
}

/** Hoje esta viagem não tem metrô: domingo sem operação ou uma das linhas parada pelo aviso. */
function viagemSemMetroHoje(t, linhas) {
  return domingoSemOperacao(t) || linhas.some((l) => l && paradaHoje(l, t));
}

/** No lugar dos horários, quando amanhã não há o que prever. */
function avisoAmanha(dia) {
  const nomes = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
  const [y, m, d] = dia.data.split("-").map(Number);
  const nomeDia = `${nomes[new Date(y, m - 1, d).getDay()]} (${d}/${m})`;
  if (dia.situacao === "especial") {
    const link = estado.dados.regras?.operacoes?.[dia.data]?.link;
    const titulo = dia.mais === 1 ? "Amanhã o horário é especial." : `${nomeDia[0].toUpperCase()}${nomeDia.slice(1)}, o horário é especial.`;
    return `<div class="aviso"><strong>${titulo}</strong> Ele só sai depois da meia-noite.${
      /^https:\/\//.test(link || "") ? ` <a href="${esc(link)}" target="_blank" rel="noopener">Ver o aviso do Metrofor ›</a>` : ""}</div>`;
  }
  if (dia.situacao === "nenhum") {
    return `<div class="aviso"><strong>Sem metrô nem VLT nesta viagem nos próximos dias.</strong> Veja os avisos do Metrofor no topo da tela inicial.</div>`;
  }
  return dia.mais === 1
    ? `<div class="aviso"><strong>Ainda não temos os horários de amanhã.</strong> Eles saem depois da meia-noite.</div>`
    : `<div class="aviso"><strong>Ainda não temos os horários de ${nomeDia}.</strong> Eles saem quando o Metrofor publica a grade desse dia.</div>`;
}

/**
 * "Para onde você vai?": de onde (a estação mais perto, já escolhida), para onde
 * (busca sem acento, as estações por linha) e o roteiro, na mesma linha ou com
 * integração, saindo agora ou no horário escolhido. No lugar do modo viagem, que
 * só o app completo tem, o lembrete na agenda.
 */
function telaViagem(linhaId, estId) {
  const { grade, regras } = estado.dados;
  const t = agora();
  const v = estado.viagem ||= { destino: "", busca: "", hora: null, escolhido: 0, lugar: null, nota: null };
  const origem = linhaId && grade.linha(linhaId) && grade.estacoes[estId] ? `${linhaId}|${estId}` : origemPadrao();
  if (origem) try { localStorage.setItem("origem", origem); } catch { /* segue */ }
  const [lo, eo] = origem.split("|");
  const nome = (id) => semSufixo(grade.nome(id));

  const opcoesOrigem = grade.linhas.filter((l) => grade.estacoesDaLinha(l).length).map((l) =>
    `<optgroup label="${esc(l.nome)}">${grade.estacoesDaLinha(l).map((id) =>
      `<option value="${l.id}|${id}" ${origem === `${l.id}|${id}` ? "selected" : ""}>${esc(nome(id))}</option>`).join("")}</optgroup>`).join("");
  const destino = v.destino && v.destino.split("|");
  tela.innerHTML = `<h2 style="font-size:1.4rem">Sua viagem</h2>
    <div class="viagem-campos">
      <label class="campo">De<select id="v-origem">${origem ? "" : `<option value="">Escolha a estação</option>`}${opcoesOrigem}</select></label>
      <label class="campo">Para<input id="v-busca" type="search" autocomplete="off" placeholder="Estação ou lugar (ex.: Rodoviária)"
        value="${esc(v.lugar || v.nota || (destino ? nome(destino[1]) : v.busca))}"></label>
    </div>
    <div id="v-lista"></div><div id="v-resultado"></div>`;

  const lista = document.getElementById("v-lista");
  const resultado = document.getElementById("v-resultado");
  const mostrarLista = () => {
    resultado.innerHTML = "";
    lista.innerHTML = listaDestinos(lo, eo, v.busca, t);
    lista.querySelectorAll("button[data-dest]").forEach((b) => b.addEventListener("click", () => {
      v.destino = b.dataset.dest;
      v.lugar = b.dataset.lugar || null;
      v.nota = null;
      v.busca = "";
      v.escolhido = 0;
      // Hoje ou o próximo dia com metrô: resultadoViagem decide pelo destino novo.
      v.amanha = null;
      v.hora = null;
      render();
    }));
    // Lugar sem roteiro (longe dos trilhos, outra cidade, a pé daqui): só a explicação.
    lista.querySelectorAll("button[data-nota]").forEach((b) => b.addEventListener("click", () => {
      v.nota = b.dataset.nota;
      v.destino = "";
      v.lugar = null;
      v.busca = "";
      render();
    }));
  };
  const mostrarResultado = () => {
    lista.innerHTML = "";
    guardarRecente({ origem: `${lo}|${eo}`, destino: v.destino, lugar: v.lugar || null });
    resultado.innerHTML = resultadoViagem(lo, eo, v, t);
    resultado.querySelectorAll("button[data-i]").forEach((b) => b.addEventListener("click", () => {
      v.escolhido = +b.dataset.i;
      mostrarResultado();
    }));
    resultado.querySelector("#v-agora")?.addEventListener("click", () => { v.hora = null; v.escolhido = 0; mostrarResultado(); });
    resultado.querySelector("#v-hoje")?.addEventListener("click", () => { v.amanha = false; v.hora = null; v.escolhido = 0; mostrarResultado(); });
    resultado.querySelector("#v-amanha")?.addEventListener("click", () => { v.amanha = true; v.hora ??= AMANHA_HORA_INICIAL; v.escolhido = 0; mostrarResultado(); });
    // O destino vira a partida, e a partida o destino.
    resultado.querySelector("#v-inverter")?.addEventListener("click", () => {
      const [ld, ed] = v.destino.split("|");
      v.destino = `${lo}|${eo}`;
      v.escolhido = 0;
      location.replace(`#/viagem/${ld}/${ed}`);
    });
    resultado.querySelector("#v-hora")?.addEventListener("change", (e) => {
      const [h, m] = e.target.value.split(":").map(Number);
      v.hora = Number.isFinite(h) ? h * 60 + m : null;
      v.escolhido = 0;
      mostrarResultado();
    });
    resultado.querySelector("#perfil")?.addEventListener("change", (e) => {
      try { localStorage.setItem("perfil", e.target.value); } catch { /* segue */ }
      mostrarResultado();
    });
    resultado.querySelector("#v-avisar")?.addEventListener("click", (e) => avisarAlguem(e.currentTarget.dataset.texto));
    resultado.querySelector("#v-lembrete")?.addEventListener("click", (e) => {
      const { linha, sentido, est, m, amanha } = JSON.parse(e.currentTarget.dataset.p);
      const g = diaDaViagem(agora())?.grade || grade;
      lembrete(g.linha(linha), g.linha(linha).sentidos.find((x) => x.id === sentido), est, m, amanha);
    });
  };

  document.getElementById("v-origem").addEventListener("change", (e) => {
    const [l, id] = e.target.value.split("|");
    location.replace(`#/viagem/${l}/${id}`);
  });
  const busca = document.getElementById("v-busca");
  busca.addEventListener("focus", () => {
    if (v.destino || v.nota) { v.destino = ""; v.lugar = null; v.nota = null; busca.value = ""; mostrarLista(); }
  });
  busca.addEventListener("input", () => { v.busca = busca.value; v.destino = ""; v.lugar = null; v.nota = null; mostrarLista(); });
  if (v.nota) { lista.innerHTML = ""; resultado.innerHTML = notaLugar(v.nota, eo); }
  else if (v.destino && origem) mostrarResultado(); else mostrarLista();
}

/** As estações para onde dá para ir, por linha; com origem, o caminho e a hora de chegada saindo agora. */
function listaDestinos(lo, eo, busca, t) {
  const { grade, regras } = estado.dados;
  const agulha = semAcento(busca.trim());
  const r = lo ? new Roteador(grade, regras, perfilGuardado()) : null;
  const alcance = r ? r.alcancaveis(lo) : null;
  const dia = diaDaViagem(t);
  // Hora de chegada só para quem sai hoje: num domingo sem metrô, não há "agora".
  const rotas = dia && !dia.domingo && r ? r : null;
  const grupos = grade.linhas.filter((l) => !alcance || alcance.has(l.id)).map((l) => {
    const caminho = alcance?.get(l.id) || [];
    const chegaA = caminho.length ? caminho[caminho.length - 1].paraEst : null; // ali ainda nem embarcou
    const parada = linhaParada(regras, dia?.data ?? t.data, l.nome);
    const via = !lo ? "" : !caminho.length ? " · mesma linha"
      : caminho.length === 1 ? ` · integração em ${semSufixo(grade.nome(caminho[0].deEst))}` : ` · ${caminho.length} integrações`;
    const ests = grade.estacoesDaLinha(l).filter((id) => id !== chegaA && !(l.id === lo && id === eo))
      .filter((id) => !agulha || semAcento(semSufixo(grade.nomeBusca(id))).includes(agulha));
    if (!ests.length) return "";
    return `<p class="grupo"><span class="ponto" style="background:${cor(l)}"></span>${esc(l.nome)}${parada ? " · não circula" : via}</p>
      ${ests.map((id) => {
        const o = !parada && rotas?.planejar({ linha: lo, est: eo }, { linha: l.id, est: id }, t.minutos - 2, 1, dia.evitar)[0];
        // Linha parada hoje também se escolhe: o roteiro abre no próximo dia com metrô.
        return `<button class="destino" data-dest="${l.id}|${id}">
          <span>${esc(semSufixo(grade.nome(id)))}</span>${o ? `<small>chega ${hora(o.chega)}</small>` : ""}</button>`;
      }).join("")}`;
  }).join("");
  // Casa e Trabalho no topo, enquanto a busca está vazia.
  const lugares = agulha || !lo ? [] : infoLugares(t, `${lo}|${eo}`).filter((l) => l.valor);
  const topo = lugares.length ? `<p class="grupo">Seus lugares</p>${lugares.map((l) =>
    `<button class="destino" ${l.aqui ? "disabled" : `data-dest="${l.valor}"`}><span>${l.emoji} ${l.nome} · ${esc(l.estacao)}</span>
      <small>${l.aqui ? "você está aqui" : l.chega != null ? `chega ${hora(l.chega)}` : ""}</small></button>`).join("")}` : "";
  // Os destinos das viagens recentes, sem repetir, sem a origem e sem Casa e Trabalho.
  const salvos = Object.values(lerLugares());
  const vistos = new Set();
  const recentes = agulha || !lo ? "" : lerRecentes().filter((x) => {
    const chaveR = `${x.destino}|${x.lugar || ""}`;
    if (vistos.has(chaveR)) return false;
    vistos.add(chaveR);
    const [ld, ed] = x.destino.split("|");
    if (!grade.linha(ld) || !grade.estacoes[ed] || (alcance && !alcance.has(ld))) return false;
    return x.lugar || (semSufixo(grade.nome(ed)) !== semSufixo(grade.nome(eo)) && !salvos.includes(x.destino));
  }).map((x) => {
    const [ld, ed] = x.destino.split("|");
    const l = grade.linha(ld);
    const parada = linhaParada(regras, dia?.data ?? t.data, l.nome);
    const o = !parada && rotas?.planejar({ linha: lo, est: eo }, { linha: ld, est: ed }, t.minutos - 2, 1, dia.evitar)[0];
    const lugar = x.lugar ? buscarLugares(regras, x.lugar, 50).find((y) => y.nome === x.lugar) : null;
    return `<button class="destino" data-dest="${x.destino}" ${x.lugar ? `data-lugar="${esc(x.lugar)}"` : ""}>
      <span>🕘 ${esc(x.lugar || semSufixo(grade.nome(ed)))}<small class="recente-via">${x.lugar ? "a pé no fim" : esc(l.nome)}</small></span>
      ${o ? `<small>chega ${hora(o.chega + (lugar ? minutosAPe(lugar, fatorPerfil()) : 0))}</small>` : ""}</button>`;
  }).join("");
  const blocoRec = recentes ? `<p class="grupo">Recentes</p>${recentes}` : "";
  const achados = lugaresAchados(lo, eo, busca, t, r, alcance, rotas, dia);
  const blocoLugares = achados.length ? `<p class="grupo">Lugares</p>${achados.map(({ l, alvo, aqui, chega }) => {
    const fator = fatorPerfil();
    const estacao = `Estação ${esc(l.estacao)} · ${longe(l) ? metrosAPe(l.a_pe_m) : caminhada(l, fator)}`;
    const detalhe = [l.bairro || l.cidade, estacao].filter(Boolean).join(" · ");
    const direita = longe(l) ? "longe dos trilhos" : aqui ? "você está aqui" : !alvo ? "não dá para chegar daqui"
      : chega != null ? `chega ${hora(chega)}` : "";
    const acao = alvo && !longe(l) ? `data-dest="${alvo}" data-lugar="${esc(l.nome)}"` : `data-nota="${esc(l.nome)}"`;
    return `<button class="destino lugar-achado" ${acao}><span>${emojiLugar(l)} ${esc(l.nome)}
      <small class="${longe(l) || l.a_pe_m > 1000 ? "alerta" : ""}">${detalhe}</small></span><small>${direita}</small></button>`;
  }).join("")}` : "";
  return topo + blocoRec + (grupos || blocoLugares ? grupos + blocoLugares : `<p class="vazio">Nenhuma estação ou lugar com esse nome.</p>`);
}

/**
 * Os lugares achados pela busca, cada um com a estação de destino ("linha|estação"):
 * na linha da origem, se der (Parangaba tem metrô e VLT), senão a de chegada mais
 * cedo. Sem estação alcançável, outra cidade; com a da origem, a pé daqui.
 */
function lugaresAchados(lo, eo, busca, t, r, alcance, rotas, dia) {
  const { grade, regras } = estado.dados;
  const fator = fatorPerfil();
  return buscarLugares(regras, busca).map((l) => {
    const servidas = Object.keys(grade.estacoes).filter((id) => {
      const e = grade.estacoes[id];
      return serve(l, grade.nome(id), e.lat, e.lon);
    });
    const aqui = !!eo && servidas.some((id) => semSufixo(grade.nome(id)) === semSufixo(grade.nome(eo)));
    let melhor = null;
    if (lo && !aqui) {
      for (const linha of grade.linhas) {
        if (alcance && !alcance.has(linha.id)) continue;
        // Linha parada hoje só se não houver outra: a viagem fica para o próximo dia com metrô.
        const parada = linhaParada(regras, dia?.data ?? t.data, linha.nome);
        for (const id of grade.estacoesDaLinha(linha).filter((x) => servidas.includes(x))) {
          const o = parada ? null : rotas?.planejar({ linha: lo, est: eo }, { linha: linha.id, est: id }, t.minutos - 2, 1, dia.evitar)[0];
          const nota = parada ? Number.MAX_VALUE : linha.id === lo ? -1 : o ? o.chega : Infinity;
          if (!melhor || nota < melhor.nota) melhor = { alvo: `${linha.id}|${id}`, chega: o ? o.chega + minutosAPe(l, fator) : null, nota };
        }
      }
    }
    return { l, aqui, alvo: melhor?.alvo || null, chega: melhor?.chega ?? null };
  }).sort((a, b) => (!a.alvo && !a.aqui) - (!b.alvo && !b.aqui)); // os de outra cidade no fim
}

/** Por que o lugar não tem roteiro: longe dos trilhos, a pé daqui ou fora do alcance desta rede. */
function notaLugar(nome, eo) {
  const { grade, regras } = estado.dados;
  const l = buscarLugares(regras, nome, 50).find((x) => x.nome === nome);
  if (!l) return "";
  const fator = fatorPerfil();
  const origem = eo ? semSufixo(grade.nome(eo)) : "";
  const texto = longe(l)
    ? `<strong>Nenhuma estação fica perto deste lugar.</strong> A mais perto é a estação ${esc(l.estacao)}, a ${metrosAPe(l.a_pe_m)}:
      uns ${minutosAPe(l, fator)} minutos a pé. O metrô e o VLT não são a melhor opção para chegar lá.`
    : origem && semAcento(origem) === semAcento(l.estacao)
      ? `${esc(l.nome)} fica perto daqui: ${caminhada(l, fator)}, saindo da estação ${esc(l.estacao)}. Não precisa pegar o metrô.`
      : `${esc(l.nome)} fica em ${esc(l.cidade || l.estacao)}. Saindo de ${esc(origem)}, o metrô e o VLT não chegam lá.`;
  return `<div class="cartao neutro"><p style="margin:0"><strong>${emojiLugar(l)} ${esc(l.nome)}</strong></p><p>${texto}</p></div>`;
}

/** O roteiro escolhido: horário (agora ou escolhido), o cartão, os outros horários e o lembrete. */
function resultadoViagem(lo, eo, v, t) {
  const { regras } = estado.dados;
  const linhasDaViagem = [estado.dados.grade.linha(lo), estado.dados.grade.linha(v.destino.split("|")[0])];
  // Hoje sem metrô nesta viagem (Natal): já abre no próximo dia com metrô (como no app).
  v.amanha ??= viagemSemMetroHoje(t, linhasDaViagem);
  const proximoDia = diaDeAmanha(t, linhasDaViagem);
  const amanha = v.amanha ? proximoDia : null;
  const escolhaDia = `<div class="chips">
    <button class="chip ${v.amanha ? "" : "sel"}" id="v-hoje">Hoje</button>
    <button class="chip ${v.amanha ? "sel" : ""}" id="v-amanha">${rotuloAmanha(t, proximoDia.mais)}</button></div>`;
  if (amanha && amanha.situacao !== "previsao") return escolhaDia + avisoAmanha(amanha);
  // Domingo sem metrô: nenhum roteiro, só o aviso de quando volta.
  if (!amanha && domingoSemOperacao(t)) return escolhaDia + avisoDomingo(t, fraseDaSegunda(lo, eo));
  // Uma das linhas parada hoje: só quando ela volta; o outro dia já planeja para lá.
  const parada = !amanha && linhasDaViagem.find((l) => l && paradaHoje(l, t));
  if (parada) {
    const est = parada.id === lo ? eo : v.destino.split("|")[1];
    return escolhaDia + `<div class="aviso">O Metrofor avisou que esta linha não circula hoje. ${esc(fraseDaVolta(parada, est))}</div>`;
  }
  const dia = amanha || diaDaViagem(t);
  if (!dia) {
    return escolhaDia + (estado.dados.proximoEspecial
      ? `<p class="vazio">Segunda o horário é especial e só sai depois da meia-noite.</p>`
      : `<p class="vazio">Carregando os horários de segunda…</p>`);
  }
  const { grade } = dia;
  const [ld, ed] = v.destino.split("|");
  const perfil = perfilGuardado();
  const r = new Roteador(grade, regras, perfil);
  const horaEscolhida = v.amanha ? v.hora ?? AMANHA_HORA_INICIAL : v.hora;
  const apos = horaEscolhida ?? t.minutos - 2;
  const opcoes = r.planejar({ linha: lo, est: eo }, { linha: ld, est: ed }, apos, 4, dia.evitar);
  const lugar = v.lugar ? buscarLugares(regras, v.lugar, 50).find((x) => x.nome === v.lugar) : null;
  const ape = lugar ? { nome: lugar.nome, metros: lugar.a_pe_m, min: minutosAPe(lugar, fatorPerfil()), aoLado: aoLado(lugar) } : null;
  const nomeDestino = lugar?.nome || semSufixo(grade.nome(ed));
  const horaValor = horaEscolhida != null ? hora(horaEscolhida) : "";
  let html = `${escolhaDia}<div class="chips">
    ${v.amanha ? "" : `<button class="chip ${horaEscolhida == null ? "sel" : ""}" id="v-agora">Sair agora</button>`}
    <label class="chip ${horaEscolhida != null ? "sel" : ""}">${horaEscolhida != null ? "Sair às" : "Escolher horário"}
      <input type="time" id="v-hora" value="${horaValor}"></label></div>`;
  if (v.amanha) html += `<div class="cartao neutro previsao">📅 <strong>Previsão:</strong> horários de um dia comum. O Metrofor confirma depois da meia-noite.</div>`;
  if (!opcoes.length) {
    const ultimo = r.planejar({ linha: lo, est: eo }, { linha: ld, est: ed }, 0, 99, dia.evitar).map((o) => o.sai).sort((a, b) => b - a)[0];
    const quando = !v.amanha ? "hoje" : dia.depois ? rotuloAmanha(t, dia.mais).toLowerCase() : "amanhã";
    html += `<p class="vazio">${ultimo == null ? `Não há como chegar a ${esc(nomeDestino)} ${quando} saindo daqui.`
      : `Sem metrô ou VLT para ${esc(nomeDestino)} ${quando} depois das ${hora(ultimo)}.`}</p>`;
    return html;
  }
  // Cada horário um cartão (como nos apps de ônibus); o tocado abre com o roteiro.
  const i = Math.min(v.escolhido, opcoes.length - 1);
  if (!ape) html += `<p><button class="botao secundario" id="v-inverter">⇅ Inverter ida e volta</button></p>`;
  html += opcoes.map((x, k) => cartaoOpcao(x, k, k === i, v.hora == null && !v.amanha && k === 0, grade, dia, perfil, ape, t)).join("");
  html += `<label class="campo">Como você se desloca<select id="perfil">${PERFIS.map((x) =>
    `<option value="${x.chave}" ${x.chave === perfil ? "selected" : ""}>${esc(x.nome)}</option>`).join("")}</select></label>`;
  html += `<p class="dica">${ANDROID ? "No" : "Tem Android? No"} app completo, o <strong>modo viagem</strong> (experimental) avisa antes da sua estação,
    com a tela desligada. <a href="${PLAY_STORE}" target="_blank" rel="noopener">Baixe na Play Store ›</a></p>`;
  return html;
}

/** Um horário da viagem como cartão: número, duração, saída → chegada, integrações e linhas. */
function cartaoOpcao(o, k, aberto, proximo, grade, dia, perfil, ape, t) {
  const { regras } = estado.dados;
  const chega = o.chega + (ape?.min || 0);
  const dur = chega - o.sai;
  const duracao = dur < 60 ? `${dur} min` : `${Math.floor(dur / 60)}h${String(dur % 60).padStart(2, "0")}`;
  // A maior espera entre um trem e o próximo, numa integração.
  const espera = Math.max(0, ...o.pernas.slice(1).map((p, j) => p.sai - o.pernas[j].chega));
  const trocas = o.trocas.filter(Boolean);
  let integ = "Direto";
  if (trocas.length === 1) {
    const x = trocas[0];
    const tarifa = passagem(regras, grade.nome(x.lig.deEst), grade.nome(x.lig.paraEst));
    integ = `1 em ${esc(semSufixo(grade.nome(x.lig.deEst)))}${tarifa.tipo === "gratis" ? " · passagem grátis" : tarifa.tipo === "paga" ? " · passagem paga" : ""}`;
  } else if (trocas.length > 1) {
    integ = `${trocas.length}: ${trocas.map((x) => esc(semSufixo(grade.nome(x.lig.deEst)))).join(", ")}`;
  }
  const linhas = o.pernas.map((p) => { const l = grade.linha(p.linha); return `<span class="chip-linha" style="background:${cor(l)}">${esc(l.nome)}</span>`; })
    .join(`<span class="seta">→</span>`);
  let html = `<div class="opcao ${aberto ? "aberta" : ""}"><button class="opcao-topo" data-i="${k}" aria-expanded="${aberto}">
    <span class="opcao-linha1"><span class="num">${k + 1}</span><strong class="dur">${duracao}</strong>
      ${proximo ? `<span class="selo-op">Próximo</span>` : ""}${espera >= 10 ? `<span class="selo-op espera">espera ${espera} min</span>` : ""}</span>
    <span class="horas">${hora(o.sai)} → ${hora(chega)}</span>
    <span class="dica">Integrações: ${integ}</span>
    <span class="linhas-op">${linhas}</span></button>`;
  if (aberto) {
    html += cartaoRoteiro(o, grade, dia, perfil, ape);
    // No lugar do modo viagem: o lembrete da partida, para quem ainda não saiu.
    if (!dia.depois && (dia.amanha || o.sai >= t.minutos)) {
      const p = o.pernas[0];
      const dados = esc(JSON.stringify({ linha: p.linha, sentido: p.sentido.id, est: p.de, m: o.sai, amanha: Boolean(dia.amanha) }));
      html += `<button class="botao secundario largo" id="v-lembrete" data-p="${dados}">⏰ Lembrete na agenda</button>`;
    }
    if (!dia.depois) html += `<button class="botao secundario largo botao-icone" id="v-avisar" data-texto="${esc(textoAvisar(o, grade, Boolean(dia.amanha), ape))}">${ICONE_COMPARTILHAR} Avisar alguém</button>`;
  }
  return html + `</div>`;
}

/**
 * Quais estações de um trecho entram no "Avisar alguém", pelos índices (a mesma
 * regra do app, ShareArrival.pick): com 4 ou menos, todas; senão a primeira,
 * uma a cada 4 e a última. As de [fixas] (integração) entram sempre e recomeçam
 * a contagem; a da contagem que cairia colada numa delas, ou na última, sai.
 */
function estacoesDoAviso(n, fixas = []) {
  if (n <= 4) return [...Array(n).keys()];
  const f = [...new Set([0, ...fixas.filter((i) => i > 0 && i < n - 1), n - 1])].sort((a, b) => a - b);
  const saida = [];
  for (let k = 0; k < f.length - 1; k++) {
    const [a, b] = [f[k], f[k + 1]];
    saida.push(a);
    for (let i = a + 4; i < b; i += 4) if (b - i >= 2) saida.push(i);
  }
  return [...saida, n - 1];
}

/**
 * "Avisar alguém": a viagem pronta para mandar, o mesmo texto do app
 * (ShareArrival.kt): as estações com o horário da tabela do lado, uma parte
 * delas (estacoesDoAviso), e os links do app no fim.
 */
function textoAvisar(o, grade, amanha, ape) {
  const nome = (id) => semSufixo(grade.nome(id));
  const comLinha = (n) => n.startsWith("Linha") ? `${veiculo(n)} da ${n}` : n;
  const integra = new Set(grade.integracoes.flatMap((x) => [x.a, x.b]));
  const [p0] = o.pernas;
  const l0 = grade.linha(p0.linha).nome;
  const linhas = [`🚇 ${amanha ? "Amanhã vou pegar" : "Vou pegar"} o ${veiculo(l0)} das ${hora(p0.sai)} na estação ${nome(p0.de)} (${l0}, sentido ${p0.sentido.destino}).`, ""];
  o.pernas.forEach((p, n) => {
    if (n > 0) linhas.push(`🔄 Integração para o ${comLinha(grade.linha(p.linha).nome)}, sentido ${p.sentido.destino}`);
    // As estações do trecho com o horário do metrô escolhido; sem ele, só a partida e a chegada.
    const i = p.sentido.estacoes.indexOf(p.de);
    const j = p.sentido.estacoes.indexOf(p.para);
    const paradas = p.v && i >= 0 && j > i
      ? p.sentido.estacoes.slice(i, j + 1).map((id, k) => ({ id, m: p.v[i + k] })).filter((e) => e.m != null)
      : [{ id: p.de, m: p.sai }, { id: p.para, m: p.chega }];
    const fixas = paradas.map((e, k) => (integra.has(e.id) ? k : -1)).filter((k) => k >= 0);
    for (const k of estacoesDoAviso(paradas.length, fixas)) {
      const fim = n === o.pernas.length - 1 && k === paradas.length - 1;
      linhas.push(`${hora(paradas[k].m)} · ${nome(paradas[k].id)}${fim ? ", onde desço" : ""}`);
    }
  });
  if (ape) linhas.push(`🚶 De lá, a pé até ${ape.nome}${ape.min ? ` (uns ${ape.min} min).` : "."}`);
  linhas.push("", "Previsão pela tabela de horários.", "", rodapeLinks("avisar"));
  return linhas.join("\n");
}

/** O compartilhar do celular; sem ele (computador), o WhatsApp Web. */
async function avisarAlguem(texto) {
  if (navigator.share) {
    try { await navigator.share({ text: texto }); } catch { /* cancelou */ }
    return;
  }
  window.open("https://wa.me/?text=" + encodeURIComponent(texto), "_blank", "noopener");
}

// ---------- compartilhar: horários da estação, aviso especial, bike e o cartão do nome
// (os mesmos textos do app, ShareTexts.kt). Todos dizem o dia e terminam com os links do app.

const BOTAO_COMPARTILHAR = (texto, rotulo = "Compartilhar") =>
  `<button class="link-compartilhar" data-compartilhar="${esc(texto)}">${ICONE_COMPARTILHAR} ${rotulo}</button>`;

/** "2026-11-23" → "segunda (23/11)". */
function diaPorExtenso(data) {
  const d = new Date(data + "T12:00:00Z");
  const nomes = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
  return `${nomes[d.getUTCDay()]} (${d.getUTCDate()}/${d.getUTCMonth() + 1})`;
}
/** "09:00" → "9h"; "16:30" → "16h30". */
const horaH = (hhmm) => { const [h, m] = hhmm.split(":").map(Number); return m ? `${h}h${String(m).padStart(2, "0")}` : `${h}h`; };
const juntarE = (l) => (l.length <= 1 ? l[0] || "" : `${l.slice(0, -1).join(", ")} e ${l[l.length - 1]}`);
/** "das 9h às 15h e a partir das 20h". */
const janelasPorExtenso = (lista) => juntarE(lista.map(([ini, fim]) => (fim == null ? `a partir das ${horaH(ini)}` : `das ${horaH(ini)} às ${horaH(fim)}`)));
const rotuloLinha = (nome) => (nome.startsWith("Linha") ? `${veiculo(nome)} da ${nome}` : nome);

/** Os próximos 4 metrôs de cada sentido da estação, a partir de agora. */
function textoEstacao(linha, stopId, t) {
  const { grade } = estado.dados;
  const linhas = [`🚇 Próximos na estação ${semSufixo(grade.nome(stopId))}, hoje, ${diaPorExtenso(t.data)}, a partir das ${hora(t.minutos)}:`,
    "", rotuloLinha(linha.nome).replace(/^./, (c) => c.toUpperCase())];
  for (const s of grade.sentidosDePartida(linha, stopId).filter((x) => !x.naoPublicado)) {
    const prox = grade.partidas(s, stopId).filter((m) => m >= t.minutos).slice(0, 4);
    linhas.push(`sentido ${s.destino}: ${prox.length ? prox.map(hora).join(" · ") + (prox.length < 4 ? " (o último)" : "") : "não tem mais hoje"}`);
  }
  linhas.push("", "Pela tabela de horários do Metrofor.", "", rodapeLinks("estacao"));
  return linhas.join("\n");
}

/** O aviso de operação especial: dias, manchete, horário por linha (se igual em todos os dias), bike do dia e fonte. */
function textoOperacao(n) {
  const { regras } = estado.dados;
  const ops = n.dias.map((d) => regras?.operacoes?.[d]).filter(Boolean);
  const mesmas = ops.every((o) => JSON.stringify(o.horarios || {}) === JSON.stringify(n.horarios || {}));
  const linhas = [`⚠️ Metrofor, ${n.dias.map(diaPorExtenso).join(", ")}: horário especial no metrô e no VLT`, "", n.titulo];
  const horas = mesmas ? Object.entries(n.horarios || {}).filter(([k, v]) => !k.startsWith("_") && Array.isArray(v) && v.length === 2) : [];
  if (horas.length) linhas.push("", ...horas.map(([l, [a, b]]) => `${l}: ${a} às ${b}`));
  const bike = regras?.datas_especiais?.[n.dias[0]];
  if (bike?.bike?.length) linhas.push(`🚲 Bike: ${janelasPorExtenso(bike.bike)}${bike.linhas?.length ? ` (${juntarE(bike.linhas)})` : ""}`);
  const pub = /^\d{4}-\d{2}-\d{2}$/.test(n.publicada || "") ? `, notícia de ${n.publicada.slice(8)}/${n.publicada.slice(5, 7)}` : "";
  linhas.push("", `Fonte: Metrofor${pub}`, "", rodapeLinks("aviso"));
  return linhas.join("\n");
}

/** A regra de bike da semana inteira e o que vale hoje ([hoje]: a frase do aviso da tela). */
function textoBike(linha, stopId, t, hoje) {
  const { grade, regras } = estado.dados;
  const reg = regraBike(regras, grade.nome(stopId), linha.nome);
  if (!reg) return null;
  const dias = (l) => (l?.length ? janelasPorExtenso(l) : "não pode");
  const linhas = [`🚲 Bike no ${rotuloLinha(linha.nome)}:`, "", `Segunda a sexta: ${dias(reg.dias_uteis)}`, `Sábado: ${dias(reg.sabado)}`,
    "Domingo e feriado: confira o aviso do dia"];
  if (reg.limite_por_viagem) linhas.push(`Até ${reg.limite_por_viagem} bikes por viagem; se lotar, espera o próximo.`);
  if (regras.bike?.proibidas) linhas.push(regras.bike.proibidas);
  linhas.push("", `Hoje, ${diaPorExtenso(t.data)}: ${hoje.replace(/^./, (c) => c.toLowerCase())}.`, "",
    `Fonte: ${regras.fontes?.[reg.fonte_id]?.fonte || "regulamento de bikes do Metrofor"}`, "", rodapeLinks("bike"));
  return linhas.join("\n");
}

/** O slug da página da estação no site (tools/site.py), a chave de regras.nomes. */
function slugNome(nome) {
  return semSufixo(nomeOficial(nome)).replace(/\s*\(.*\)$/, "").normalize("NFD").replace(/\p{M}/gu, "")
    .toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
}

/** "Por que esse nome?" na tela da estação (regras.json "nomes"), com o cartão para mandar. */
function blocoNome(stopId) {
  const { grade, regras } = estado.dados;
  const n = regras?.nomes?.[slugNome(grade.nome(stopId))];
  if (!n?.texto) return "";
  const fonteNome = /^https:\/\//.test(n.link || "")
    ? `<a href="${esc(n.link)}" target="_blank" rel="noopener">${esc(n.fonte)}</a>` : esc(n.fonte || "");
  return `<h2>Por que esse nome?</h2><p>${esc(n.texto)}</p><p class="dica">Fonte: ${fonteNome}</p>
    <button class="link-compartilhar" data-cartao="${esc(stopId)}">${ICONE_COMPARTILHAR} Compartilhar</button>`;
}

/** Quebra [texto] em linhas que cabem em [largura] no canvas. */
function quebrarLinhas(ctx, texto, largura) {
  const linhas = [];
  let atual = "";
  for (const p of texto.split(/\s+/)) {
    const teste = atual ? `${atual} ${p}` : p;
    if (atual && ctx.measureText(teste).width > largura) { linhas.push(atual); atual = p; } else atual = teste;
  }
  if (atual) linhas.push(atual);
  return linhas;
}

/** O cartão "Por que esse nome?" (o mesmo do app): faixa vermelha com o nome, o texto e o app no rodapé. */
async function desenharCartao(nome, texto) {
  const L = 1080, PAD = 72, FONTE = "system-ui, -apple-system, Roboto, sans-serif";
  const c = document.createElement("canvas");
  const ctx = c.getContext("2d");
  ctx.font = `bold 72px ${FONTE}`;
  const titulo = quebrarLinhas(ctx, `Estação ${nome}`, L - 2 * PAD);
  ctx.font = `46px ${FONTE}`;
  const corpo = quebrarLinhas(ctx, texto, L - 2 * PAD);
  const topo = PAD + 44 + 16 + titulo.length * 80 + PAD * 0.8;
  const rodape = 150;
  c.width = L;
  c.height = Math.round(topo + PAD + corpo.length * 60 + PAD + rodape);
  ctx.fillStyle = "#fff"; ctx.fillRect(0, 0, L, c.height);
  ctx.fillStyle = "#CE0F2E"; ctx.fillRect(0, 0, L, topo);
  ctx.textBaseline = "top";
  ctx.fillStyle = "rgba(255,255,255,.9)"; ctx.font = `bold 36px ${FONTE}`; ctx.fillText("POR QUE ESSE NOME?", PAD, PAD);
  ctx.fillStyle = "#fff"; ctx.font = `bold 72px ${FONTE}`;
  titulo.forEach((l, i) => ctx.fillText(l, PAD, PAD + 60 + i * 80));
  ctx.fillStyle = "#222"; ctx.font = `46px ${FONTE}`;
  corpo.forEach((l, i) => ctx.fillText(l, PAD, topo + PAD + i * 60));
  const y = c.height - rodape;
  ctx.fillStyle = "#E6E3EA"; ctx.fillRect(PAD, y, L - 2 * PAD, 2);
  const icone = await new Promise((ok) => { const img = new Image(); img.onload = () => ok(img); img.onerror = () => ok(null); img.src = "icon-192.png"; });
  const lado = 76, iy = y + (rodape - lado) / 2;
  if (icone) ctx.drawImage(icone, PAD, iy, lado, lado);
  ctx.fillStyle = "#555"; ctx.font = `34px ${FONTE}`; ctx.textBaseline = "middle";
  ctx.fillText("Metrô Ceará · as histórias das estações", PAD + lado + 24, iy + lado / 2);
  return new Promise((ok) => c.toBlob(ok, "image/png"));
}

/** Manda o cartão do nome com a legenda; sem como mandar imagem, só a legenda. */
async function compartilharCartao(stopId) {
  const { grade, regras } = estado.dados;
  const slug = slugNome(grade.nome(stopId));
  const n = regras?.nomes?.[slug];
  if (!n) return;
  const nome = semSufixo(grade.nome(stopId)).replace(/\s*\(.*\)$/, "");
  const legenda = [`🚉 Por que esse nome? Estação ${nome}`, "", n.texto, "", `Fonte: ${n.fonte}`,
    `Na página da estação: https://metrocearahorarios.com.br/estacoes/${slug}/`, "", rodapeLinks("nome")].join("\n");
  try {
    const blob = await desenharCartao(nome, n.texto);
    const arquivo = blob && new File([blob], "por-que-esse-nome.png", { type: "image/png" });
    if (arquivo && navigator.canShare?.({ files: [arquivo] })) {
      try { await navigator.share({ files: [arquivo], text: legenda }); } catch { /* cancelou */ }
      return;
    }
  } catch { /* sem canvas: vai só o texto */ }
  avisarAlguem(legenda);
}

// Um tratador só para todos os botões de compartilhar (as telas são redesenhadas a cada 15 s).
document.addEventListener("click", (e) => {
  const b = e.target.closest?.("[data-compartilhar], [data-cartao]");
  if (!b) return;
  if (b.dataset.cartao) compartilharCartao(b.dataset.cartao);
  else avisarAlguem(b.dataset.compartilhar);
});

/** O cartão do roteiro: cada trecho na cor da linha, a integração com tempo e passagem, a chegada. */
function cartaoRoteiro(o, grade, dia, perfil, ape = null) {
  const { regras } = estado.dados;
  const rotulo = (l) => l.nome.startsWith("Linha") ? `${veiculo(l.nome).replace(/^./, (c) => c.toUpperCase())} da ${l.nome}` : l.nome;
  let html = `<div class="cartao neutro roteiro">`;
  o.pernas.forEach((p, i) => {
    const l = grade.linha(p.linha);
    html += `<div class="perna" style="--cor:${cor(l)}"><strong>${hora(p.sai)} ${esc(semSufixo(grade.nome(p.de)))}</strong>
      <span>${esc(rotulo(l))}, sentido ${esc(p.sentido.destino)}. Desça em ${esc(semSufixo(grade.nome(p.para)))} às ${hora(p.chega)}.</span></div>`;
    const x = o.trocas[i];
    if (x) {
      const tarifa = passagem(regras, grade.nome(x.lig.deEst), grade.nome(x.lig.paraEst));
      const t2 = tarifa.tipo === "gratis" ? " · passagem grátis" : tarifa.tipo === "paga" ? " · passagem paga" : "";
      const justa = x.sobra <= 1;
      html += `<div class="troca">Integração em ${esc(semSufixo(grade.nome(x.lig.deEst)))} · ${x.precisa} min para trocar de linha${t2}
        <span class="selo ${justa ? "justa" : ""}">${justa ? "Integração justa" : "Dá tempo"}</span>
        ${justa ? `<small>${x.seguinte != null ? `Se perder, o próximo ${veiculo(grade.linha(o.pernas[i + 1].linha).nome)} sai às ${hora(x.seguinte)}.` : "É o último do dia: se perder, não há outro."}</small>` : ""}</div>`;
    }
  });
  // O lugar procurado: a caminhada da estação até a porta, já contada na chegada.
  if (ape) {
    html += `<p class="dica">🚶 ${ape.aoLado ? `${esc(ape.nome)} fica ao lado da estação.`
      : `${esc(ape.nome)}: ${metrosAPe(ape.metros)} a pé, uns ${ape.min} min.`}</p>`;
  }
  html += `<p class="chegada">Chega às ${hora(o.chega + (ape?.min || 0))}</p>`;
  html += fonte("tempo_a_pe", "margin-top:-6px");
  if (o.antes != null) {
    html += `<p class="dica">O ${veiculo(grade.linha(o.pernas[0].linha).nome)} das ${hora(o.antes)} chega no mesmo horário, mas espera mais na integração.</p>`;
  }
  if (perfil === "cadeira_de_rodas") html += acessoDoRoteiro(o, grade);
  if (perfil === "bicicleta") {
    for (const p of o.pernas) {
      const l = grade.linha(p.linha);
      const j = janelasBike(regras, grade.nome(p.de), l.nome, dia.diaSemana, dia.data);
      if (!j) html += `<p class="aviso">Com bicicleta: a ${esc(l.nome)} não aceita bike.</p>`;
      else if (!bikeAgora(j, p.sai).pode) html += `<p class="aviso">Com bicicleta: a ${esc(l.nome)} não aceita bike às ${hora(p.sai)}.</p>`;
    }
  }
  return html + `</div>`;
}

/** "Compras e volumes grandes no metrô: pode levar agora, até as 15:00" — mesmas regras e frases do app. */
function avisoVolumes(linha, stopId, t) {
  const { grade, regras } = estado.dados;
  // Sem mais partidas (ou com a linha parada hoje), não há o que levar.
  const aindaHoje = grade.sentidosDePartida(linha, stopId).some((s) => grade.partidas(s, stopId).some((m) => m >= t.minutos));
  if (!aindaHoje || linhaParada(regras, t.data, linha.nome)) return "";
  const janelas = janelasVolumes(regras, t.diaSemana, t.data);
  if (!janelas) return "";
  const v = veiculo(linha.nome);
  const b = bikeAgora(janelas, t.minutos);
  const texto = b.pode
    ? (b.limite != null ? `Compras e volumes grandes no ${v}: pode levar agora, até as ${hora(b.limite)}`
      : `Compras e volumes grandes no ${v}: pode levar agora, até o fim da operação`)
    : b.limite != null ? `Compras e volumes grandes no ${v} só a partir das ${hora(b.limite)}`
      : janelas.length ? `Compras e volumes grandes no ${v}: não pode mais hoje` : `Hoje não pode levar compras e volumes grandes no ${v}`;
  // As medidas só quando ainda dá para levar hoje.
  const extra = (b.pode || b.limite != null) && janelas.medidas;
  return `<p class="bike">🛍️ ${texto}${extra ? `<br><span class="dica">${esc(extra)}</span>` : ""}</p>${fonte(janelas.fonteId, "margin-top:-8px")}`;
}

/**
 * "Pode embarcar com bike no metrô agora, até as 15:00" — mesmas regras e frases do app.
 * Com [curto] (tela inicial), só a frase; tocar abre a regra da semana (explicarBike).
 */
function avisoBike(linha, stopId, t, curto = false) {
  const { grade, regras } = estado.dados;
  // Sem mais partidas (ou com a linha parada hoje), não há o que embarcar.
  const aindaHoje = grade.sentidosDePartida(linha, stopId).some((s) => grade.partidas(s, stopId).some((m) => m >= t.minutos));
  if (!aindaHoje || linhaParada(regras, t.data, linha.nome)) return "";
  const janelas = janelasBike(regras, grade.nome(stopId), linha.nome, t.diaSemana, t.data);
  if (!janelas) return "";
  const v = veiculo(linha.nome);
  // Num dia especial, a regra da semana não vale: a janela diz também a de hoje.
  const botao = (texto, especial) => `<button type="button" class="linha-bike" aria-haspopup="dialog" data-linha="${esc(linha.id)}" data-est="${esc(stopId)}"
    data-hoje="${especial ? esc(texto) : ""}">🚲 ${texto} ›</button>`;
  if (t.diaSemana === 0 && !janelas.especial) {
    // Domingo é só operação especial: com ela anunciada mas sem regra de bike, não se sabe;
    // sem operação anunciada, já há o aviso de domingo (a grade de domingo comum vem igual
    // à de dia útil, então ter a grade do dia não indica operação).
    const naoSabe = "Operação especial: o Metrofor não informou se dá para embarcar com bike hoje";
    return !regras?.operacoes?.[t.data] ? "" : curto ? botao(naoSabe, true) : `<p class="bike">🚲 ${naoSabe}</p>`;
  }
  const b = bikeAgora(janelas, t.minutos);
  const texto = b.pode
    ? (b.limite != null ? `Pode embarcar com bike no ${v} agora, até as ${hora(b.limite)}` : `Pode embarcar com bike no ${v} agora, até o fim da operação`)
    : b.limite != null ? `Bike no ${v} só a partir das ${hora(b.limite)}`
      : janelas.length ? `Não há mais horário hoje para embarcar com bike no ${v}` : `Hoje não há embarque com bike no ${v}`;
  if (curto) return botao(texto, janelas.especial);
  // Dá para embarcar com bike hoje: o limite por viagem e as bikes que não entram.
  const extra = b.pode || b.limite != null
    ? [janelas.porViagem && `Até ${janelas.porViagem} bikes por viagem.`, regras?.bike?.proibidas].filter(Boolean).join(" ")
    : "";
  // A regra vem do regulamento ou, num dia especial, da notícia do dia.
  const origem = janelas.especial
    ? fonte("bike-hoje", "margin-top:-8px")
    : fonte(janelas.fonteId, "margin-top:-8px");
  // A regra da semana e a de hoje, prontas para mandar.
  const mandar = textoBike(linha, stopId, t, texto);
  return `<p class="bike">🚲 ${texto}${extra ? `<br><span class="dica">${esc(extra)}</span>` : ""}</p>${origem}${mandar ? BOTAO_COMPARTILHAR(mandar) : ""}`;
}

/** A regra da bike na semana inteira, com a opção de esconder a linha da tela inicial (como no app). */
function explicarBike({ linha: linhaId, est, hoje }) {
  const { grade, regras } = estado.dados;
  const linha = grade.linha(linhaId);
  const reg = linha && regraBike(regras, grade.nome(est), linha.nome);
  if (!reg) return;
  const v = veiculo(linha.nome);
  const dias = (l) => (l?.length ? janelasPorExtenso(l) : "não pode");
  const limites = [reg.limite_por_viagem && `Até ${reg.limite_por_viagem} bikes por viagem.`, regras.bike?.proibidas].filter(Boolean).join(" ");
  janela.innerHTML = `<h3>Bike no ${v}</h3>
    <p><strong>${esc(linha.nome)}</strong></p>
    ${hoje ? `<p><strong>Hoje:</strong> ${esc(hoje)}</p>` : ""}
    <p><strong>Segunda a sexta:</strong> ${dias(reg.dias_uteis)}<br><strong>Sábado:</strong> ${dias(reg.sabado)}<br>
      <strong>Domingo e feriado:</strong> confira o aviso do dia</p>
    ${limites ? `<p>${esc(limites)}</p>` : ""}${fonte(reg.fonte_id)}
    ${opcaoEsconder(`Não levo bike no ${v}`, "Esconde esta linha da tela inicial")}
    <div class="acoes"><button class="botao secundario" id="fechar-bike">Fechar</button></div>`;
  janela.showModal();
  janela.querySelector("#fechar-bike").onclick = () => janela.close();
  janela.querySelector(".esconder").onclick = () => esconderDoInicio("bike", `Bike no ${v} escondida.`);
}

/** O próximo metrô/VLT da outra linha que ainda dá para pegar a pé, e a passagem. */
function blocoIntegracao(stopId, t) {
  const { grade, regras } = estado.dados;
  const outras = grade.integracoes
    .filter((i) => i.a === stopId || i.b === stopId)
    .map((i) => ({ id: i.a === stopId ? i.b : i.a, caminhada: i.caminhada_min }));
  if (!outras.length) return "";
  let html = `<h2>Integração com</h2>`;
  for (const { id, caminhada } of outras) {
    const tarifa = passagem(regras, grade.nome(stopId), grade.nome(id));
    const textoTarifa = tarifa.tipo === "gratis" ? "Integração gratuita: não paga outra passagem"
      : tarifa.tipo === "paga" ? "Integração paga: é preciso pagar outra passagem" : "";
    for (const { linha } of [...new Map((grade.passagens.get(id) || []).map((p) => [p.linha.id, p])).values()]) {
      const sentidos = grade.sentidosDePartida(linha, id);
      html += `<div class="cartao neutro">
        <a class="cabeca" href="#/estacao/${linha.id}/${id}">
          <h3><span class="ponto" style="background:${cor(linha)}"></span> ${esc(linha.nome)}</h3>
          <span class="distancia">${esc(grade.nome(id))} · ${caminhada} min a pé</span>
          ${textoTarifa ? `<p class="dica" style="margin:6px 0 0">${textoTarifa}${tarifa.motivo ? ` (${esc(tarifa.motivo)})` : ""}</p>` : ""}
          ${sentidos.map((s) => {
            const { hoje, amanha } = partidasComAmanha(linha, s, id);
            const p = proximas(hoje, t.minutos + caminhada, 1, amanha)[0];
            return `<div class="partida">${sentidoNoCartao(s, linha)}<span class="hora">${textoPartida(p, t.minutos, s)}</span></div>`;
          }).join("")}
          <p class="dica" style="margin:10px 0 0">Toque para ver todos os horários de lá</p>
        </a><div class="fontes-linha">${textoTarifa ? fonte("integracao", "margin:0") : ""}${fonte("tempo_a_pe", "margin:0")}</div></div>`;
    }
  }
  return html;
}

/** Manda o convite com o link da lite: o compartilhar do celular ou, sem ele, a área de transferência. */
async function divulgarLink(avisar = () => {}) {
  if (navigator.share) {
    try { await navigator.share({ title: "Metrô Ceará", text: TEXTO_DIVULGAR, url: LINK_DIVULGAR }); } catch { /* cancelou */ }
  } else {
    navigator.clipboard?.writeText(`${TEXTO_DIVULGAR} ${LINK_DIVULGAR}`).then(() => avisar("Link copiado")).catch(() => avisar(LINK_DIVULGAR));
  }
}

/**
 * "Passar o app para alguém" (Mais): o QR grande para a outra pessoa apontar a câmera ali mesmo.
 * Leva à página /play/?de=qr-lite (tools/qr_passar.py): no Android abre a Play Store, no iPhone a lite.
 */
function passarApp() {
  janela.innerHTML = `<h3>Passar o app para alguém</h3>
    <p>Peça para a pessoa apontar a câmera do celular dela para o código.</p>
    <img class="qr qr-grande" src="qr-passar.png" alt="QR code que abre o Metrô Ceará na Play Store ou, no iPhone, a versão lite" width="280" height="280">
    <p class="dica">No Android, abre o app na Play Store. No iPhone, abre esta versão lite, no navegador.</p>
    <div class="acoes"><button class="botao secundario" id="fechar-qr">Fechar</button>
      <button class="botao" id="mandar-link">Mandar o link por mensagem</button></div>`;
  janela.showModal();
  janela.querySelector("#fechar-qr").onclick = () => janela.close();
  janela.querySelector("#mandar-link").onclick = () => { janela.close(); divulgarLink(); };
}

function telaSobre() {
  const { indice } = estado.dados;
  tela.innerHTML = `<div class="sobre">
    <h2 style="font-size:1.4rem">Sobre</h2>
    <p>Feito por um passageiro. Os horários oficiais estão no
      <a href="https://www.ce.gov.br/metrofor/" target="_blank" rel="noopener">site do Metrofor</a>; este app é mais uma opção.</p>
    <div class="aviso"><strong>App não oficial.</strong> Sem ligação com o Metrofor nem com o
      Governo do Ceará. Os horários são os que o próprio Metrofor publica.</div>

    <h2>Fale com quem faz o app</h2>
    <p>Sugestão, elogio ou algo errado no app? Mande uma mensagem. Quem responde é o passageiro que fez o app, não o
      Metrofor. Para reclamar do serviço, a ouvidoria do Metrofor está em <a href="#/passagem">Passagem</a>.</p>
    <a class="botao" href="https://wa.me/5585997619295?text=${encodeURIComponent("Olá! Uso o Metrô Ceará (versão lite) e quero falar sobre: ")}"
      target="_blank" rel="noopener">Falar pelo WhatsApp ↗</a>

    <h2>Versão lite e app completo</h2>
    <p>Esta é a versão lite: abre na hora, no navegador, em qualquer celular. Mostra a estação mais perto, os horários,
      a integração entre linhas, a regra de bike e o lembrete da hora de sair, e abre até sem internet.</p>
    <p>O <strong>app completo para Android</strong> acrescenta o <strong>modo viagem</strong>, ainda experimental: escolha o destino e guarde
      o celular, que ele avisa antes da sua estação, mesmo com a tela desligada.
      ${ANDROID ? "" : "No iPhone, use esta versão lite."}</p>
    ${ANDROID ? `<a class="botao" href="${PLAY_STORE}" target="_blank" rel="noopener">Baixar na Play Store</a>` : ""}

    ${INSTALADA ? "" : `<h2>Na tela inicial</h2>
    ${pedidoInstalar ? `<p>Deixe o app com ícone na tela inicial, como os outros apps:</p>
      <button class="botao secundario" id="instalar-sobre">📲 Adicionar à tela inicial</button>`
      : IPHONE ? `<p>Para ter o ícone na tela inicial: toque em <strong>Compartilhar</strong> (o quadrado com a seta;
      nas versões mais novas, dentro do botão •••) e depois em <strong>Adicionar à Tela de Início</strong>.</p>`
      : `<p>Para ter o ícone na tela inicial, use o menu do navegador: <strong>Adicionar à tela inicial</strong>
      (ou <strong>Instalar app</strong>).</p>`}`}

    <h2>Compartilhe</h2>
    <p>Aponte a câmera de outro celular: no Android abre o app na Play Store, no iPhone esta versão lite.</p>
    <img class="qr" src="qr-passar.png" alt="QR code que abre o Metrô Ceará na Play Store ou, no iPhone, a versão lite" width="200" height="200">
    <button class="botao" id="divulgar">Divulgar o app</button>

    <h2>De onde vêm os horários</h2>
    <p>Do GTFS público do Metrofor, atualizado várias vezes por dia. São os horários programados: o app não sabe de
      atrasos em tempo real.${indice.atualizado ? ` Última atualização: ${dataCurta(indice.atualizado.slice(0, 10))} às ${indice.atualizado.slice(11, 16)}.` : ""}
      Endereços e passagens: páginas das linhas no site do Metrofor. Posição de algumas estações de Sobral e do Cariri,
      que o GTFS põe no lugar errado: © colaboradores do OpenStreetMap. Lugares da busca e de "Perto desta estação",
      com a caminhada pelas ruas: © colaboradores do OpenStreetMap.</p>
    <a class="botao secundario" href="#/fontes">De onde vem cada informação</a>

    <h2>Conheça o site</h2>
    <p>Passeio pelas estações, os nomes e as histórias de cada uma.</p>
    <a class="botao secundario" href="../passeio/?de=sobre">Passeio pelo site ↗</a>

    <h2>Privacidade</h2>
    <p>Sem anúncios, sem cadastro e sem rastreadores. Sua localização é usada só no celular, para achar a estação mais
      perto; nada é enviado para ninguém.
      <a href="../privacidade.html">Política de privacidade</a>.</p>

    <h2>Código aberto</h2>
    <p>Qualquer pessoa pode ver e conferir tudo o que o app faz, no
      <a href="https://github.com/giovanildo/metro-ceara-horarios">GitHub</a> (licença GPL-3.0).
      Sugestões e problemas: <a href="https://github.com/giovanildo/metro-ceara-horarios/issues">por aqui</a>.</p>

    <h2>Apoie</h2>
    <p>O app é gratuito e feito no tempo livre. Se ele te ajuda, considere uma doação via Pix: <strong>${PIX}</strong></p>
    <button class="botao secundario" id="copiar-pix">Copiar chave Pix</button>
    <p class="dica" id="copiado" hidden></p>

    <p><a href="../">Página do app</a></p>
  </div>`;
  document.getElementById("instalar-sobre")?.addEventListener("click", instalar);
  const avisar = (texto) => { const el = document.getElementById("copiado"); el.textContent = texto; el.hidden = false; };
  document.getElementById("copiar-pix").addEventListener("click", () =>
    navigator.clipboard?.writeText(PIX).then(() => avisar("Chave Pix copiada")).catch(() => avisar(PIX)));
  document.getElementById("divulgar").addEventListener("click", () => divulgarLink(avisar));
}

// ---------- guia da passagem

/**
 * Quanto custa cada linha e, em telas próprias, a meia, a gratuidade e o VaiVem
 * Livre (regras.json "guia_passagem"). É muita regra que o app não controla: a
 * tela diz no topo que tudo vem do Metrofor, e cada tema termina num link para a
 * página dele.
 */
function telaPassagem(indice) {
  const regras = estado.dados.regras;
  const guia = regras?.guia_passagem;
  if (!guia) return telaNaoAchei();
  const link = (url) => (/^https:\/\//.test(url || "") ? esc(url) : null);
  // "mais_temas" vem depois dos temas de pagar menos; o índice conta os dois blocos.
  const extras = guia.mais_temas?.temas || [];
  const tema = indice != null ? [...(guia.temas || []), ...extras][Number(indice)] : null;
  if (indice != null && !tema) return telaNaoAchei();
  let html = "";
  if (!tema) {
    html += `<h2 style="font-size:1.4rem">Passagem</h2>
      <div class="cartao"><strong>ⓘ Informações do Metrofor</strong><br>${esc(guia.fonte)}
        ${regras?.fontes?.guia_passagem ? fonte("guia_passagem", "margin:4px 0 0") : `<br><small>Conferido em ${esc(guia.conferido)}</small>`}
        ${link(guia.link) ? `<br><a href="${link(guia.link)}" target="_blank" rel="noopener"><strong>Ver no site do Metrofor ›</strong></a>` : ""}</div>`;
    const linhas = Object.entries(regras.passagem || {}).filter(([k]) => !k.startsWith("_"));
    html += `<div class="tarifas">${linhas.map(([nome, texto]) =>
      `<p><span class="ponto" style="background:${cor({ nome, cor: "888888" })}"></span>
        <span><strong>${esc(nome)}</strong><br><span class="dica">${esc(texto)}</span></span></p>`).join("")}</div>`;
    if (guia.temas?.length) {
      html += `<h2>Pode pagar menos?</h2>` + guia.temas.map((t, i) =>
        `<a class="cartao tema" href="#/passagem/${i}"><strong>${esc([t.icone, t.titulo].filter(Boolean).join(" "))}</strong>
          <br>${esc(t.resumo)}<span class="seta">›</span></a>`).join("");
    }
    const inteira = guia.inteira;
    if (inteira) {
      html += `<div class="aviso quadro"><strong>${esc(inteira.titulo)}</strong><br>${esc(inteira.texto)}
        ${inteira.botao && link(inteira.link) ? `<br><a href="${link(inteira.link)}" target="_blank" rel="noopener">${esc(inteira.botao)} ↗</a>` : ""}</div>`;
    }
    // O que pode levar, cartões, achados e perdidos, ouvidoria.
    if (extras.length) {
      const base = (guia.temas || []).length;
      html += (guia.mais_temas.titulo ? `<h2>${esc(guia.mais_temas.titulo)}</h2>` : "") + extras.map((t, i) =>
        `<a class="cartao tema" href="#/passagem/${base + i}"><strong>${esc([t.icone, t.titulo].filter(Boolean).join(" "))}</strong>
          <br>${esc(t.resumo)}<span class="seta">›</span></a>`).join("");
    }
  } else {
    html += `<h2 style="font-size:1.4rem">${esc(tema.titulo)}</h2>
      ${(() => {
        // O nome do Metrofor fica à vista; datas e explicação, na janela da fonte.
        const f = fonteLinha(regras, "guia_passagem", agora().data);
        return f ? fonte("guia_passagem", "margin-top:-6px", f.atrasada ? f.rotulo : `Fonte: ${regras.fontes.guia_passagem.fonte}`)
          : `<p class="fonte-guia">Fonte: site do Metrofor · conferido em ${esc(guia.conferido)}</p>`;
      })()}`;
    // Prazos com data, como a renovação anual do cartão de estudante.
    const hoje = agora().data;
    for (const a of tema.avisos || []) {
      if (hoje >= a.de && hoje <= a.ate) html += `<div class="cartao rosa">${esc(a.texto)}</div>`;
    }
    if (tema.texto) html += `<p>${esc(tema.texto)}</p>`;
    for (const sec of tema.secoes || []) {
      html += `<h2>${esc(sec.titulo)}</h2>`;
      html += (sec.quadros || []).map((q) =>
        `<div class="aviso quadro"><strong>${esc(q.titulo)}</strong><br><span class="dica">${esc(q.texto)}</span></div>`).join("");
      if (sec.itens?.length) html += `<ul>${sec.itens.map((i) => `<li>${esc(i)}</li>`).join("")}</ul>`;
    }
    if (tema.alerta) html += `<div class="cartao rosa">${esc(tema.alerta)}</div>`;
    if (tema.nota) html += `<p class="dica">${esc(tema.nota)}</p>`;
    const url = link(tema.link) || link(guia.link);
    if (url) html += `<a class="botao secundario largo" href="${url}" target="_blank" rel="noopener">Conferir no site do Metrofor ↗</a>`;
    html += `<p><a href="#/passagem">‹ Passagem</a></p>`;
  }
  tela.innerHTML = `<div class="guia">${html}</div>`;
}

// ---------- feriados e dias especiais

/**
 * Os dias que o Metrofor anunciou, um embaixo do outro; tocar abre cada linha e a notícia (como
 * no app). [dia]: o que já vem aberto, do toque num aviso. A tela é refeita a cada 15 s, então
 * o dia aberto fica no estado (senão fecharia sozinho no meio da leitura).
 */
function telaDiasEspeciais(dia) {
  const { regras, grade } = estado.dados;
  const itens = diasEspeciais(regras, agora().data, grade.linhas.map((l) => l.nome));
  if (estado.diasEspeciais?.hash !== location.hash) {
    estado.diasEspeciais = { hash: location.hash, aberto: itens.find((i) => i.dias.includes(dia))?.dias[0] ?? null };
  }
  const cabeca = (i) => `<span class="data">${i.semana}<b>${i.data}</b>${i.ate || ""}</span>
    <span class="oque"><strong>${esc(i.titulo)}</strong>${esc(i.texto)}</span>`;
  const html = itens.map((i) => {
    const classe = `dia-especial${i.hoje ? " hoje" : ""}${i.parado ? " parado" : ""}`;
    if (!i.linhas.length && !i.link) return `<div class="${classe}"><div class="dia-linha">${cabeca(i)}</div></div>`;
    const op = regras.operacoes[i.dias[0]];
    return `<details class="${classe}" name="dia" data-dia="${esc(i.dias[0])}" ${estado.diasEspeciais.aberto === i.dias[0] ? "open" : ""}><summary>${cabeca(i)}</summary><div class="aberto">
      ${i.linhas.some((l) => /^\d/.test(l.texto)) ? `<small>Primeira e última viagem, aproximadas:</small>` : ""}
      ${i.linhas.map((l) => `<div class="por-linha"><span class="ponto" style="background:${cor(grade.linhas.find((x) => x.nome === l.nome))}"></span>${esc(l.nome)}<b>${esc(l.texto)}</b></div>`).join("")}
      ${op.titulo !== i.texto ? `<p class="palavras">${esc(op.titulo)}</p>` : ""}
      ${i.link ? `<p style="margin:10px 0 0"><a href="${esc(i.link)}" target="_blank" rel="noopener"><strong>Ver a notícia ↗</strong></a><br><small>${esc(i.fonte)}</small></p>` : ""}
      ${op.normal ? "" : BOTAO_COMPARTILHAR(textoOperacao({ ...op, dias: i.dias }))}
    </div></details>`;
  }).join("");
  tela.innerHTML = `<div class="guia"><h2 style="font-size:1.4rem">Feriados e dias especiais</h2>
    ${html ? `<p>Dias em que o Metrofor anunciou mudança. Toque para ver cada linha.</p>${html}`
      : `<div class="cartao neutro"><strong>Nenhum dia especial anunciado</strong><br>Quando o Metrofor anunciar mudança por feriado, eleição ou ENEM, ela aparece aqui.</div>`}
    <p class="dica">Aos domingos, metrô e VLT não circulam, a não ser quando o Metrofor anuncia.</p></div>`;
  tela.querySelectorAll("details[data-dia]").forEach((d) => d.addEventListener("toggle", () => {
    if (!d.isConnected) return;
    if (d.open) estado.diasEspeciais.aberto = d.dataset.dia;
    else if (estado.diasEspeciais.aberto === d.dataset.dia) estado.diasEspeciais.aberto = null;
  }));
}

// ---------- de onde vem cada informação

/** Os horários e cada fonte do regras.json, com a conferência e a próxima (como no app). */
function telaFontes() {
  const { indice, regras, grade } = estado.dados;
  const t = agora();
  const hoje = grade.data === t.data;
  const horaBaixada = indice.tipos?.[grade.tipo]?.atualizado?.slice(11, 16);
  let html = `<h2 style="font-size:1.4rem">De onde vem cada informação</h2>
    <p>Este app não é oficial. Para você poder confiar e conferir, cada informação diz de onde vem e quando foi conferida.
      A próxima conferência é a data em que vamos olhar a fonte de novo; até lá, nenhuma notícia do Metrofor indicou
      mudança. Estimativas do app não são dados do Metrofor.</p>
    <div class="fonte-item"><strong>Horários</strong>
      <p>O app baixa a grade do dia publicada pelo Metrofor. São os horários programados: o app não sabe de atrasos.</p>
      <p class="fonte">${hoje && indice.tipos?.[grade.tipo]?.gerada
        // Grade montada pelo gerador (tools/gerador.py, 23/12/2026), quando ninguém conseguiu baixar a do dia.
        ? `Montados a partir do último quadro oficial do Metrofor e dos avisos dele · hoje${horaBaixada ? ` às ${horaBaixada}` : ""} · valem só para hoje`
        : hoje ? `Fonte: GTFS do Metrofor · baixados hoje${horaBaixada ? ` às ${horaBaixada}` : ""} · valem só para hoje`
        : `Fonte: GTFS do Metrofor · grade de ${dataCurta(grade.data)} · o Metrofor publica a grade de cada dia`}</p></div>`;
  for (const id of Object.keys(regras?.fontes || {})) {
    const f = fonteLinha(regras, id, t.data);
    if (!f) continue;
    html += `<div class="fonte-item"><strong>${esc(f.titulo)}</strong>${f.detalhe ? `<p>${esc(f.detalhe)}</p>` : ""}
      <p class="fonte">${esc(f.texto)}</p>${f.link ? `<p><a href="${esc(f.link)}" target="_blank" rel="noopener">Abrir a fonte ↗</a></p>` : ""}</div>`;
  }
  html += `<p><a href="#/sobre">‹ Sobre</a></p>`;
  tela.innerHTML = `<div class="sobre">${html}</div>`;
}

// ---------- Conheça o app (no Mais): um recurso por vez, passando para o lado, como no app.
// Os mesmos do app e do site (tools/site.py RECURSOS_APP), com o que a lite tem; o modo viagem
// e o widget, só do Android, vão no último. A Nina não entra aqui: tem a sua tela só na primeira visita.
const RECURSOS_LITE = [
  { ic: "🏠", titulo: "Casa e Trabalho", texto: "Marque onde você mora e onde trabalha ou estuda. A tela inicial mostra qual metrô pegar na ida e na volta.",
    ir: "#/ida-volta" },
  { ic: "🔁", titulo: "Para onde você vai?", texto: "Diga o destino e a lite monta a viagem, com a integração entre as linhas e a hora de cada trecho.",
    ir: "#/rotas" },
  { ic: "💬", titulo: "Avisar alguém", texto: "Mande por mensagem a que horas você chega, estação por estação, pela tabela de horários. Fica em “Para onde você vai?”, depois de escolher a viagem.",
    ir: "#/rotas" },
  { ic: "⏰", titulo: "Lembrete na agenda", texto: "Toque num horário de hoje, na tela da estação, e crie um lembrete na agenda do celular para não perder o metrô." },
  { ic: "🚲", titulo: "Bike no metrô", texto: "Na tela de cada estação, a lite diz se dá para embarcar com a bicicleta agora e até que horas." },
  { ic: "📢", titulo: "Dias especiais e domingo", texto: "Quando o Metrofor muda o horário (feriado, eleição, ENEM), o aviso aparece no topo. No domingo comum, mostra que não tem operação." },
  { img: "../img/tela-3.jpg", titulo: "No app para Android", texto: "O modo viagem (experimental) avisa antes da sua estação, mesmo com a tela desligada, e o widget põe os horários na tela do celular.",
    ir: "../play/?de=lite-conheca", rotulo: "Baixar na Play Store" },
];

/**
 * A primeira visita, como a primeira abertura do app: o que a lite faz, como achar a estação
 * (pelo GPS, com o pedido do navegador, ou escolhida na lista) e a Nina (só onde ela atende).
 * Os recursos todos ficam no Conheça o app do Mais.
 */
function primeiraVisita() {
  return [
    { img: "../img/tela-1.jpg", titulo: "Horários do metrô e do VLT",
      texto: "Veja quando passa o próximo na estação mais perto de você. Depois da primeira visita, os horários funcionam até sem internet.",
      nota: "Feito por um passageiro. Os horários oficiais estão no site do Metrofor; este app é mais uma opção." },
    { ic: "📍", titulo: "Como achar a sua estação?", localizar: true,
      texto: "Com o GPS, a lite mostra sempre a estação mais perto de você, mesmo quando você muda de lugar. Se preferir, escolha a sua na lista. Dá para mudar depois, na tela inicial." },
    ...(linkNina() ? [{ ic: ROSTO_NINA.replace("<svg ", '<svg width="96" height="96" '), titulo: "Nina",
      texto: "O ícone da Nina, no rodapé, abre o WhatsApp para avisar quando alguém passar dos limites no metrô ou no VLT." }] : []),
  ];
}

/**
 * [primeira]: a primeira visita ([primeiraVisita]). "Pular" no topo leva à última tela,
 * que pergunta se a pessoa quer deixar do seu jeito (as perguntas do Conte sobre você)
 * ou pular; sem "Experimentar", para não sair no meio da apresentação.
 */
function telaConheca(inicio, primeira = false) {
  const itens = primeira ? [...primeiraVisita(), { final: true }] : RECURSOS_LITE;
  const n = itens.length;
  const atual = Math.min(Math.max(inicio, 0), n - 1);
  const final = `<section class="conheca-item conheca-final" aria-label="${n} de ${n}">
      <div class="conheca-emoji" aria-hidden="true">🙋</div><h3>Vamos deixar do seu jeito?</h3>
      <p>4 perguntas rápidas. Com elas, a lite mostra primeiro o que você mais usa.</p>
      <p>Você pode mudar depois em Mais › Conte sobre você.</p><p class="dica">Fica só neste aparelho. Não tem cadastro.</p></section>`;
  tela.innerHTML = `<div class="conheca">
    <div class="conheca-topo"><h2 style="font-size:1.4rem">${primeira ? "Boas-vindas" : "Conheça o app"}</h2>${primeira ? `<button type="button" class="conheca-pular">Pular</button>` : ""}</div>
    <div class="conheca-trilho" tabindex="0" aria-label="Recursos do app, um por vez">
      ${itens.map((r, i) => r.final ? final : `<section class="conheca-item" aria-label="${i + 1} de ${n}">
        <div class="conheca-cel">${r.img ? `<img src="${r.img}" alt="" loading="lazy">` : `<span aria-hidden="true">${r.ic}</span>`}</div>
        <h3>${esc(r.titulo)}</h3><p>${esc(r.texto)}</p>${r.nota ? `<p class="dica">${esc(r.nota)}</p>` : ""}</section>`).join("")}
    </div>
    <div class="conheca-bolinhas" aria-hidden="true">${itens.map(() => "<i></i>").join("")}</div>
    <div class="conheca-acoes"><a class="conheca-exp"></a><button type="button" class="botao">Próximo</button></div>
  </div>`;
  const trilho = tela.querySelector(".conheca-trilho");
  const bolinhas = [...tela.querySelectorAll(".conheca-bolinhas i")];
  const exp = tela.querySelector(".conheca-exp");
  const prox = tela.querySelector(".conheca-acoes .botao");
  let i = -1;
  const pular = tela.querySelector(".conheca-pular");
  const mostrar = (k) => {
    if (k === i) return;
    i = k;
    bolinhas.forEach((b, j) => b.classList.toggle("on", j === k));
    const r = itens[k];
    if (r.final) {
      exp.style.visibility = "visible";
      exp.href = "#/";
      exp.textContent = "Pular";
      prox.textContent = "Personalizar";
    } else if (r.localizar && !estado.pos && !lerMinhaEstacao()) {
      exp.style.visibility = "visible";
      exp.href = "#/minha-estacao/inicio";
      exp.textContent = "Escolher na lista";
      prox.textContent = "Usar o GPS";
    } else {
      // Na primeira visita, nada que saia da apresentação (só o convite para o app Android).
      const ir = primeira && r.ir?.startsWith("#") ? null : r.ir;
      exp.style.visibility = ir ? "visible" : "hidden";
      if (ir) { exp.href = ir; exp.textContent = r.rotulo || "Experimentar"; }
      prox.textContent = k === n - 1 ? "Concluir" : "Próximo";
    }
    if (pular) pular.hidden = Boolean(r.final);
    // Guarda o recurso no endereço (sem mudar de tela): a volta do "Experimentar" cai no mesmo.
    history.replaceState(null, "", primeira ? `#/conheca/inicio/${k}` : `#/conheca/${k}`);
  };
  trilho.addEventListener("scroll", () => mostrar(Math.round(trilho.scrollLeft / trilho.clientWidth)), { passive: true });
  prox.addEventListener("click", () => {
    if (itens[i].localizar && !estado.pos && !lerMinhaEstacao()) {
      // localizar() redesenha a tela: ela volta já na seguinte, pelo endereço.
      history.replaceState(null, "", `#/conheca/inicio/${i + 1}`);
      localizar();
    } else if (itens[i].final) location.hash = "#/sobre-voce/inicio";
    else if (i === n - 1) location.hash = "#/";
    else trilho.scrollTo({ left: (i + 1) * trilho.clientWidth, behavior: "smooth" });
  });
  pular?.addEventListener("click", () => trilho.scrollTo({ left: (n - 1) * trilho.clientWidth, behavior: "smooth" }));
  requestAnimationFrame(() => { trilho.scrollLeft = atual * trilho.clientWidth; mostrar(atual); });
}

function telaNaoAchei() {
  tela.innerHTML = `<p class="vazio">Não achei essa tela. <a href="#/">Voltar ao início</a></p>`;
}

function avisoDomingo(t, frase) {
  // Domingo com operação anunciada pelo Metrofor: a notícia dela explica.
  if (!domingoSemOperacao(t)) return "";
  return `<div class="aviso"><strong>Hoje é domingo: metrô e VLT não circulam.</strong> ${frase
    ?? "Só há operação aos domingos quando o Metrofor anuncia (eleição, ENEM, eventos)."}</div>`;
}

/** No cartão da estação, num domingo sem operação: no lugar dos horários. */
function textoVoltaSegunda(frase) {
  return frase ? `Hoje não circula. ${frase}` : "Hoje não circula.";
}

/** "O Metrofor avisou que esta linha não circula hoje. Volta amanhã…", se for o caso. */
function avisoParada(linha, t, stopId) {
  if (!linhaParada(estado.dados.regras, t.data, linha.nome)) return "";
  const volta = stopId ? fraseDaVolta(linha, stopId) : "";
  return `<div class="aviso">O Metrofor avisou que esta linha não circula hoje.${volta ? ` ${esc(volta)}` : ""}</div>`;
}

// ---------- lembrete na agenda (.ics: abre no Calendário do iPhone e na agenda do Android)

function lembrete(linha, sentido, stopId, minutos, amanha) {
  const { grade } = estado.dados;
  const t = agora();
  const v = veiculo(linha.nome);
  const nome = grade.nome(stopId);
  const antes = AVISOS.includes(estado.config.antes) ? estado.config.antes : AVISO_PADRAO;
  janela.innerHTML = `<h3>Lembrar na agenda</h3>
    <p>${amanha ? "Amanhã, o" : "O"} ${v} sai às ${hora(minutos)} de ${esc(nome)}.</p>
    <label class="campo"><span>Avisar quanto tempo antes</span>
      <select id="antes">${AVISOS.map((m) => `<option value="${m}" ${m === antes ? "selected" : ""}>${m} min antes</option>`).join("")}</select></label>
    <p class="dica">Por exemplo, o tempo que você leva até a estação. O lembrete vai para a agenda do celular.</p>
    <div class="acoes"><button class="botao secundario" id="cancelar">Cancelar</button>
      <button class="botao" id="agenda">Adicionar à agenda</button></div>`;
  janela.showModal();
  janela.querySelector("#cancelar").onclick = () => janela.close();
  janela.querySelector("#agenda").onclick = () => {
    estado.config.antes = +janela.querySelector("#antes").value;
    salvarConfig();
    const dia = amanha ? somarDias(t.data, 1) : t.data;
    baixarIcs({
      inicio: instante(dia, minutos),
      fim: instante(dia, minutos + 10),
      avisoMin: estado.config.antes,
      titulo: `Pegar o ${v} das ${hora(minutos)}`,
      local: `Estação ${nome}`,
      descricao: `${linha.nome}, sentido ${sentido.destino}. Lembrete criado pelo app Metrô Ceará.`,
    });
    janela.close();
  };
}

/** Instante UTC de um horário de Fortaleza (UTC−3, sem horário de verão). */
function instante(data, minutos) {
  const [a, m, d] = data.split("-").map(Number);
  return new Date(Date.UTC(a, m - 1, d, 0, minutos + 180));
}

function baixarIcs({ inicio, fim, avisoMin, titulo, local, descricao }) {
  const z = (d) => d.toISOString().replace(/[-:]/g, "").replace(/\.\d{3}/, "");
  const txt = (s) => s.replace(/\\/g, "\\\\").replace(/[,;]/g, (c) => "\\" + c).replace(/\n/g, "\\n");
  const ics = [
    "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Metro Ceara//Horarios//PT-BR", "CALSCALE:GREGORIAN",
    "BEGIN:VEVENT",
    `UID:${z(inicio)}-${Math.random().toString(36).slice(2)}@metro-ceara`,
    `DTSTAMP:${z(new Date())}`, `DTSTART:${z(inicio)}`, `DTEND:${z(fim)}`,
    `SUMMARY:${txt(titulo)}`, `LOCATION:${txt(local)}`, `DESCRIPTION:${txt(descricao)}`,
    "BEGIN:VALARM", "ACTION:DISPLAY", `DESCRIPTION:${txt(titulo)}`, `TRIGGER:-PT${avisoMin}M`, "END:VALARM",
    "END:VEVENT", "END:VCALENDAR", "",
  ].join("\r\n");
  const url = URL.createObjectURL(new Blob([ics], { type: "text/calendar;charset=utf-8" }));
  const a = Object.assign(document.createElement("a"), { href: url, download: "lembrete-metro.ics" });
  document.body.append(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 60000);
}

// ---------- roteamento e status

function render() {
  if (!estado.dados) return;
  const partes = location.hash.replace(/^#\/?/, "").split("/").map(decodeURIComponent);
  if (partes[0] === "linha") telaLinha(partes[1]);
  else if (partes[0] === "estacao") telaEstacao(partes[1], partes[2], partes[3]);
  else if (partes[0] === "sobre") telaSobre();
  else if (partes[0] === "passagem") telaPassagem(partes[1]);
  else if (partes[0] === "fontes") telaFontes();
  else if (partes[0] === "conheca") partes[1] === "inicio" ? telaConheca(Number(partes[2]) || 0, true) : telaConheca(Number(partes[1]) || 0);
  else if (partes[0] === "acesso") telaAcesso(partes[1], partes[2]);
  else if (partes[0] === "viagem") telaViagem(partes[1], partes[2]);
  else if (partes[0] === "lugar") telaLugar(partes[1], partes[2]);
  else if (partes[0] === "minha-estacao") telaMinhaEstacao(partes[1] === "inicio");
  else if (partes[0] === "ida-volta") telaIdaVolta();
  else if (partes[0] === "personalizar") telaPersonalizar();
  else if (partes[0] === "noticias") telaNoticias();
  else if (partes[0] === "dias-especiais") telaDiasEspeciais(partes[1]);
  else if (partes[0] === "semana") telaSemana(partes[1]);
  else if (partes[0] === "sobre-voce") telaSobreVoce(partes[1] === "inicio");
  else if (partes[0] === "ir") irParaLugar(partes[1]);
  else if (partes[0] === "rotas") telaRotas();
  else if (partes[0] === "linhas") telaLinhas();
  // "acompanhar" (links da 1.111, página retirada) e o que não for conhecido: a tela inicial.
  else telaInicio();
  marcarAba(partes[0]);
  abaNina();
  status();
}

function status() {
  const { grade, indice, regras } = estado.dados;
  const t = agora();
  const nomes = { "dia-util": "dia útil", sabado: "sábado", domingo: "domingo" };
  const el = document.getElementById("status");
  // A grade de um dia útil comum é igual à do dia útil anterior: a de outro dia do
  // mesmo tipo só preocupa (e vira aviso) quando o Metrofor anunciou operação para
  // hoje. Num domingo sem operação, nenhum horário na tela (nem esta linha).
  // Desligável pelo regras.json (download_grade > mostrar_situacao), como no app: desligada
  // em 22/12/2026, com o Metrofor recusando sem previsão de volta. As notícias seguem.
  const mostrar = situacaoVisivel(regras);
  const especial = mostrar && !domingoSemOperacao(t) && grade.data !== t.data && regras?.operacoes?.[t.data];
  el.classList.toggle("alerta", Boolean(especial));
  if (!mostrar) {
    el.textContent = "";
  } else if (especial) {
    el.textContent = "Hoje tem operação especial e os horários do dia ainda não chegaram. Veja a notícia do Metrofor.";
  } else if (!domingoSemOperacao(t) && grade.data === t.data) {
    const hora = indice.tipos?.[grade.tipo]?.atualizado?.slice(11, 16);
    el.textContent = `Horários de hoje, baixados do Metrofor${hora ? ` às ${hora}` : ""}.`;
  } else if (domingoSemOperacao(t)) {
    el.textContent = "";
  } else {
    el.textContent = `Horários de ${nomes[grade.tipo]}, publicados pelo Metrofor.`;
  }
}

async function iniciar() {
  // Primeira visita: o Conheça o app, que termina perguntando se a pessoa quer responder
  // o Conte sobre você ou pular. Uma vez só.
  const primeira = lerNumero("visitas") === 0 && !location.hash.replace(/^#\/?/, "");
  try { localStorage.setItem("visitas", String(lerNumero("visitas") + 1)); } catch { /* segue */ }
  if (primeira) history.replaceState(null, "", "#/conheca/inicio");
  try {
    estado.dados = await carregar();
  } catch {
    tela.innerHTML = `<p class="vazio">Não deu para baixar os horários. Confira a internet e tente de novo.</p>
      <button class="botao" onclick="location.reload()">Tentar de novo</button>`;
    return;
  }
  render();
  estado.dados.proximoDia().then((g) => { estado.proximo = g; render(); }).catch(() => {});
  // Quem já liberou a localização não precisa tocar no botão de novo.
  const p = await navigator.permissions?.query({ name: "geolocation" }).catch(() => null);
  if (p?.state === "granted" || localStorage.getItem("localizacao") === "sim") localizar();
}

/** A cópia dos horários é refeita a cada 15 min: mais velha que isto, vale buscar de novo. */
const RELER_DEPOIS_MIN = 15;
/** Entre duas buscas com a página aberta, para não insistir quando a cópia está parada. */
const RELER_INTERVALO_MIN = 5;
let ultimaBusca = Date.now();

/**
 * Página aberta há tempo, ou a pessoa voltou a ela: busca os horários de novo. Sem isto,
 * a aba ficava com a grade da hora em que carregou. Sem internet, fica a que já está na tela.
 */
async function reler() {
  if (!estado.dados || document.hidden || ocupado()) return;
  if (Date.now() - ultimaBusca < RELER_INTERVALO_MIN * 60000) return;
  if (Date.now() - new Date(estado.dados.indice.atualizado) < RELER_DEPOIS_MIN * 60000) return;
  ultimaBusca = Date.now();
  try {
    const dados = await carregar();
    const proximo = await dados.proximoDia().catch(() => estado.proximo);
    if (estado.comuns) estado.comuns = await dados.comuns().catch(() => estado.comuns);
    estado.dados = dados;
    estado.proximo = proximo;
    if (!ocupado()) render();
  } catch { /* fica a grade que já está na tela */ }
}

window.addEventListener("hashchange", () => { window.scrollTo(0, 0); render(); });
// O relógio anda sozinho: as contagens ("em 7 min") se atualizam.
setInterval(() => { if (!ocupado()) render(); reler(); }, 15000);
document.addEventListener("visibilitychange", reler);
iniciar();

// Guarda o próprio app no celular: abre até sem internet (no túnel, no modo avião).
if ("serviceWorker" in navigator) navigator.serviceWorker.register("sw.js").catch(() => {});
