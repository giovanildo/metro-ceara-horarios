// Horários, estações e relógio. Os dados vêm prontos do ramo "dados" do
// repositório (gerados todo dia por tools/build_web_data.py): o navegador não
// consegue baixar o GTFS direto do Metrofor.

export const BASE = "https://raw.githubusercontent.com/giovanildo/metro-ceara-horarios/dados/";
const DIA = 24 * 60;

// ---------- relógio (sempre no fuso de Fortaleza, seja qual for o do celular)

const partes = new Intl.DateTimeFormat("en-CA", {
  timeZone: "America/Fortaleza", year: "numeric", month: "2-digit", day: "2-digit",
  hour: "2-digit", minute: "2-digit", weekday: "short", hourCycle: "h23",
});

/** { data: "AAAA-MM-DD", minutos desde a meia-noite, diaSemana: 0 = domingo } */
export function agora(date = new Date()) {
  const p = Object.fromEntries(partes.formatToParts(date).map((x) => [x.type, x.value]));
  const semana = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"].indexOf(p.weekday);
  return { data: `${p.year}-${p.month}-${p.day}`, minutos: +p.hour * 60 + +p.minute, diaSemana: semana };
}

export function tipoDoDia(diaSemana) {
  return diaSemana === 6 ? "sabado" : diaSemana === 0 ? "domingo" : "dia-util";
}

export function somarDias(data, n) {
  const d = new Date(data + "T12:00:00Z");
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}

/**
 * Os dias de um aviso ("AAAA-MM-DD", em ordem): "hoje", "amanhã", "sábado (14/11)".
 * Três ou mais semanas seguidas no mesmo dia: "hoje e aos sábados até 16/1"; mais de três
 * dias corridos: "de hoje a sexta-feira (18/12)"; o resto, em lista. O mesmo no app (NoticeDays.kt).
 */
export function diasDoAviso(dias, hoje) {
  const nomes = ["domingo", "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira", "sexta-feira", "sábado"];
  const semanais = ["aos domingos", "às segundas", "às terças", "às quartas", "às quintas", "às sextas", "aos sábados"];
  const semana = (d) => new Date(d + "T12:00:00Z").getUTCDay();
  const curto = (d) => `${Number(d.slice(8))}/${Number(d.slice(5, 7))}`;
  const amanha = somarDias(hoje, 1);
  const r = dias.map((d) => (d === hoje ? "hoje" : d === amanha ? "amanhã" : `${nomes[semana(d)]} (${curto(d)})`));
  const passo = (n) => dias.every((d, i) => !i || d === somarDias(dias[i - 1], n));
  if (dias.length >= 3 && passo(7)) {
    const toda = semanais[semana(dias[0])];
    const fim = curto(dias.at(-1));
    return dias[0] <= amanha ? `${r[0]} e ${toda} até ${fim}` : `${toda}, de ${curto(dias[0])} a ${fim}`;
  }
  if (dias.length > 3 && passo(1)) return `de ${r[0]} a ${r.at(-1)}`;
  return r.length === 1 ? r[0] : `${r.slice(0, -1).join(", ")} e ${r.at(-1)}`;
}

export function hora(min) {
  const m = ((min % DIA) + DIA) % DIA;
  return `${String(Math.floor(m / 60)).padStart(2, "0")}:${String(m % 60).padStart(2, "0")}`;
}

export function falta(min) {
  if (min <= 0) return "agora";
  if (min < 60) return `em ${min} min`;
  return `em ${Math.floor(min / 60)}h${String(min % 60).padStart(2, "0")}`;
}

export function dataCurta(data) {
  const [, m, d] = data.split("-");
  return `${d}/${m}`;
}

// ---------- download (com cópia guardada: sem internet, usa a última)

async function json(nome) {
  const chave = "dados:" + nome;
  try {
    const r = await fetch(BASE + nome, { cache: "no-cache" });
    if (!r.ok) throw new Error(r.status);
    const texto = await r.text();
    try { localStorage.setItem(chave, texto); } catch { /* sem espaço: segue */ }
    return JSON.parse(texto);
  } catch (erro) {
    const guardado = localStorage.getItem(chave);
    if (guardado) return JSON.parse(guardado);
    throw erro;
  }
}

/**
 * A grade de um tipo de dia (ou a de dia útil, se ainda não houver). Com [prever], a
 * última de um dia comum ("normais"): a de um feriado não serve de previsão. A de um dia com
 * aviso que mantém a grade comum (sábados da escala 5x2) serve, se for mais nova e estiver
 * inteira: em 27/12/2026 o sábado "normal" ainda era o de 12/12, com a Nordeste antiga.
 */
async function carregarGrade(indice, tipo, prever = false) {
  const doTipo = (t) => {
    const dia = indice.tipos[t], normal = prever ? indice.normais?.[t] : null;
    if (normal && dia?.grade_comum && dia.data > normal.data && dia.viagens >= normal.viagens * 0.9) return dia;
    return normal || dia;
  };
  const info = doTipo(tipo) || doTipo("dia-util");
  if (!info) return null;
  const g = await json(info.arquivo);
  return new Grade(g);
}

/**
 * Mostrar de quando e de onde são os horários (a linha de situação e o aviso de cópia velha)?
 * regras.json > download_grade > mostrar_situacao; sem o campo, mostra (22/12/2026).
 */
export function situacaoVisivel(regras) {
  return regras?.download_grade?.mostrar_situacao !== false;
}

/** Dia com operação especial anunciada que muda o horário ("normal": a notícia diz que não muda). */
export function diaEspecial(regras, data) {
  const op = regras?.operacoes?.[data];
  return !!op && !op.normal;
}

export async function carregar() {
  const indice = await json("indice.json");
  // copia.js avisa quando a cópia está velha.
  globalThis.dispatchEvent?.(new CustomEvent("horarios-lidos", { detail: indice.atualizado }));
  const hoje = agora();
  const tipo = tipoDoDia(hoje.diaSemana);
  const [grade, regras, bike] = await Promise.all([
    carregarGrade(indice, tipo),
    json("regras.json").catch(() => null),
    json("bicicletar.json").catch(() => []),
  ]);
  // copia.js só avisa da cópia velha se a situação estiver ligada.
  globalThis.dispatchEvent?.(new CustomEvent("situacao", { detail: situacaoVisivel(regras) }));
  for (const l of regras?.lugares?.lista || []) l.estacao = nomeOficial(l.estacao);
  // Onde o GTFS põe a estação no lugar errado (Sobral, Escola do Cariri), vale a posição de regras.json.
  for (const [id, e] of Object.entries(grade?.estacoes || {})) {
    const posicao = infoEstacao(regras, id, e.nome)?.posicao;
    if (posicao) [e.lat, e.lon] = posicao;
  }
  // O próximo dia com metrô: amanhã, ou a segunda quando amanhã é domingo
  // (metrô e VLT normalmente não circulam, embora o GTFS diga que sim).
  const proximoEhSegunda = (hoje.diaSemana + 1) % 7 === 0;
  const proximoTipo = tipoDoDia(proximoEhSegunda ? 1 : (hoje.diaSemana + 1) % 7);
  // Operação especial anunciada no próximo dia: a grade dele só sai depois da meia-noite.
  // Aviso que mantém a grade comum nas linhas que rodam (escala 5x2) não é horário especial:
  // a previsão vale (25/12/2026).
  const dataDoProximo = somarDias(hoje.data, proximoEhSegunda ? 2 : 1);
  const proximoEspecial = diaEspecial(regras, dataDoProximo) && !regras?.operacoes?.[dataDoProximo]?.grade_comum;
  return {
    indice, grade, regras, bike, tipo, proximoEhSegunda, proximoEspecial,
    // As notícias do Metrofor que explicam as operações especiais (feriado, ENEM, eleição)
    // de hoje em diante, do regras.json: avisadas assim que aparecem, não só na véspera.
    // Dias com a mesma notícia viram um aviso só ({dias: [...]}), hoje incluído ({hoje: true}).
    // Sem operação anunciada, nenhuma.
    avisos: Object.keys(regras?.operacoes || {}).filter((d) => d >= hoje.data).sort()
      .reduce((l, d) => {
        const op = regras.operacoes[d];
        const igual = l.find((x) => x.titulo === op.titulo && x.link === op.link);
        if (igual) igual.dias.push(d);
        else l.push({ ...op, dias: [d], hoje: d === hoje.data });
        return l;
      }, []),
    // Um dia útil e um sábado comuns, para comparar em "A semana" (semana.js).
    comuns: () => Promise.all([carregarGrade(indice, "dia-util", true), carregarGrade(indice, "sabado", true)])
      .then(([util, sabado]) => ({ "dia-util": util, sabado: sabado?.tipo === "sabado" ? sabado : null })),
    proximoDia: () => (proximoEspecial ? Promise.resolve(null) : carregarGrade(indice, proximoTipo, true)),
  };
}

// ---------- estações renomeadas por lei (o GTFS do Metrofor ainda traz o nome antigo)

// Jereissati → Francisco Alves Marinho: Lei estadual 19.272, de 05/06/2025. O mesmo no app (StationNames.kt).
// Mostra o nome novo com o antigo entre parênteses. A regras.json continua com o nome do GTFS; as comparações passam pelos dois.
const RENOMEADAS = { "Jereissati": "Francisco Alves Marinho (Jereissati)" };
const ANTIGOS = Object.fromEntries(Object.entries(RENOMEADAS).map(([antigo, novo]) => [novo, antigo]));
export const nomeOficial = (nome) => RENOMEADAS[(nome || "").trim()] ?? nome;
/** O nome antigo de uma estação renomeada ("Jereissati"), ou undefined. */
export const nomeAntigo = (nome) => ANTIGOS[(nome || "").replace(/\s+-\s+(AE|NE)$/i, "").trim()];

// ---------- a grade de um dia

export class Grade {
  constructor(g) {
    this.data = g.data;
    this.tipo = g.tipo;
    this.linhas = g.linhas;
    this.estacoes = g.estacoes;
    for (const e of Object.values(this.estacoes || {})) e.nome = nomeOficial(e.nome);
    this.integracoes = g.integracoes || [];
    // A grade do dia às vezes só traz a ida (Linha Norte de Sobral, nos dias úteis):
    // a volta entra sem viagens, para a tela dizer que o Metrofor não a publicou.
    for (const linha of this.linhas) {
      const [so] = linha.sentidos;
      if (linha.sentidos.length === 1 && so.estacoes.length > 1) {
        linha.sentidos.push({ id: 1 - so.id, destino: this.estacoes[so.estacoes[0]]?.nome ?? "", estacoes: [...so.estacoes].reverse(),
          viagens: [], naoPublicado: true });
      }
    }
    /** stopId -> [{ linha, sentido, pos }] */
    this.passagens = new Map();
    for (const linha of this.linhas) {
      for (const sentido of linha.sentidos) {
        sentido.estacoes.forEach((id, pos) => {
          if (!this.passagens.has(id)) this.passagens.set(id, []);
          this.passagens.get(id).push({ linha, sentido, pos });
        });
      }
    }
  }

  linha(id) { return this.linhas.find((l) => l.id === id); }
  nome(stopId) { return this.estacoes[stopId]?.nome ?? stopId; }
  /** O nome e o nome antigo, para a busca achar pelos dois. */
  nomeBusca(stopId) { const n = this.nome(stopId); const a = nomeAntigo(n); return a && !n.includes(a) ? `${n} ${a}` : n; }

  /** Estações de uma linha, na ordem do primeiro sentido (a mais longa). */
  estacoesDaLinha(linha) {
    const s = [...linha.sentidos].sort((a, b) => b.estacoes.length - a.estacoes.length)[0];
    return s ? s.estacoes : [];
  }

  /** Sentidos em que dá para partir desta estação (o que termina nela só chega). */
  sentidosDePartida(linha, stopId) {
    const lista = linha.sentidos.filter((s) => {
      const pos = s.estacoes.indexOf(stopId);
      return pos >= 0 && pos < s.estacoes.length - 1;
    });
    // Pelo número do sentido: o 0 fica sempre à esquerda no trilho das abas.
    return (lista.length ? lista : linha.sentidos.filter((s) => s.estacoes.includes(stopId))).sort((a, b) => a.id - b.id);
  }

  /** Minutos de partida nesta estação, neste sentido, em ordem. */
  partidas(sentido, stopId) {
    const pos = sentido.estacoes.indexOf(stopId);
    if (pos < 0) return [];
    return sentido.viagens.map((v) => v[pos]).filter((m) => m != null).sort((a, b) => a - b);
  }
}

/**
 * As próximas `n` partidas a partir de `minutos`. Acabando as de hoje, segue
 * pelas de amanhã (marcadas), se houver a grade de amanhã. Igual ao app.
 */
export function proximas(hoje, minutos, n, amanha) {
  const lista = hoje.filter((m) => m >= minutos).slice(0, n).map((m) => ({ m, amanha: false }));
  if (lista.length < n && amanha) {
    for (const m of amanha.slice(0, n - lista.length)) lista.push({ m, amanha: true });
  }
  return lista;
}

export function minutosAte(p, minutos) {
  return p.m - minutos + (p.amanha ? DIA : 0);
}

// ---------- distância

export function distancia(lat1, lon1, lat2, lon2) {
  const r = Math.PI / 180;
  const dLat = (lat2 - lat1) * r, dLon = (lon2 - lon1) * r;
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * r) * Math.cos(lat2 * r) * Math.sin(dLon / 2) ** 2;
  return 2 * 6371000 * Math.asin(Math.min(1, Math.sqrt(a)));
}

export function metros(m) {
  return m < 1000 ? `${Math.round(m)} m` : `${(m / 1000).toFixed(1).replace(".", ",")} km`;
}

/** A partir desta espera (minutos), a tela da estação avisa — como no app (AppSettings.longGapMinutes). */
export const ESPERA_LONGA = 90;

/** Partida → a seguinte, quando a espera entre elas é de [minimo] minutos ou mais. */
export function esperasLongas(partidas, minimo = ESPERA_LONGA) {
  const r = new Map();
  for (let i = 0; i + 1 < partidas.length; i++) {
    if (partidas[i + 1] - partidas[i] >= minimo) r.set(partidas[i], partidas[i + 1]);
  }
  return r;
}

/** "45 min", "2h", "2h30". */
export function duracaoCurta(min) {
  if (min < 60) return `${min} min`;
  const h = Math.floor(min / 60), m = min % 60;
  return m ? `${h}h${String(m).padStart(2, "0")}` : `${h}h`;
}

/** "metrô" na Linha Sul, "VLT" nas outras — como no app. */
export function veiculo(nomeLinha) {
  return nomeLinha.trim().toLowerCase() === "linha sul" ? "metrô" : "VLT";
}

// ---------- regras do Metrofor (regras.json, o mesmo arquivo do app)

const minDe = (hhmm) => { const [h, m] = hhmm.split(":").map(Number); return h * 60 + m; };
const simples = (s) => s.normalize("NFD").replace(/[^A-Za-z0-9]/g, "").toLowerCase();

/**
 * Endereço (e posição corrigida, se houver) da estação, por stop_id. O nome tem de
 * bater: se o Metrofor renumerar as estações, nada vai para a estação errada.
 */
export function infoEstacao(regras, stopId, nome) {
  const e = regras?.estacoes?.[stopId];
  return e && simples(nomeOficial(e.nome)) === simples(nomeOficial(nome)) ? e : null;
}

/** O Metrofor avisou que esta linha não circula neste dia? */
export function linhaParada(regras, data, nomeLinha) {
  return (regras?.operacoes?.[data]?.paradas || []).some((n) => n.trim().toLowerCase() === nomeLinha.trim().toLowerCase());
}

/**
 * A frase de como a linha volta na segunda, para os avisos de domingo; null se não
 * se sabe. [data]: a segunda; [primeiro]: o primeiro metrô dela, em minutos.
 */
export function voltaDaSegunda(regras, data, nomeLinha, primeiro, verbo = "Voltam") {
  if (nomeLinha && linhaParada(regras, data, nomeLinha)) return "O Metrofor avisou que esta linha também não circula segunda.";
  if (diaEspecial(regras, data)) return "Segunda o horário é especial e só sai depois da meia-noite.";
  return primeiro === undefined ? null : `${verbo} segunda, a partir das ${hora(primeiro)}.`;
}

/** Avisos da linha toda (regras.json "avisos_das_linhas"), como o do vagão feminino da Linha Sul. */
export function avisosDaLinha(regras, nomeLinha) {
  const [, lista] = Object.entries(regras?.avisos_das_linhas || {})
    .find(([k]) => !k.startsWith("_") && k.trim().toLowerCase() === nomeLinha.trim().toLowerCase()) || [];
  return (Array.isArray(lista) ? lista : []).filter((a) => a && typeof a.texto === "string" && a.texto.trim());
}

/**
 * O aviso do Metrofor em uma linha, para quem ele não afeta ("sem VLT em Sobral e no Cariri"),
 * ou null: mostra inteiro. Igual ao app (ShortNotice.kt): só quando param as linhas de Sobral
 * e/ou do Cariri e o resto segue a grade comum. [minhas]: as linhas da pessoa (vazio = não se
 * sabe onde ela está; null = sempre inteiro).
 */
export function avisoCurto(regras, dias, minhas) {
  if (!minhas) return null;
  const nome = (l) => l.trim().toLowerCase();
  const ops = dias.map((d) => regras?.operacoes?.[d]).filter(Boolean);
  const paradas = [...new Set(ops.map((o) => [...new Set((o.paradas || []).map(nome))].sort().join("|")))];
  if (paradas.length !== 1 || !paradas[0]) return null;
  if (ops.some((o) => o.normal || !o.grade_comum || Object.keys(o.horarios || {}).some((k) => !k.startsWith("_")))) return null;
  if (minhas.some((l) => paradas[0].split("|").includes(nome(l)))) return null;
  const sobral = "vlt sobral - linha norte|vlt sobral - linha sul";
  return { [`vlt cariri|${sobral}`]: "sem VLT em Sobral e no Cariri", [sobral]: "sem VLT em Sobral", "vlt cariri": "sem VLT no Cariri" }[paradas[0]] ?? null;
}

/**
 * "Feriados e dias especiais": os dias que o Metrofor anunciou, de [hoje] em diante, um item por
 * dia. Dias seguidos na lista com o mesmo funcionamento viram um item só ("Sábados 2, 9 e 16/1");
 * hoje fica sempre separado. [linhas]: os nomes das linhas. Igual ao app (SpecialDays.kt).
 */
export function diasEspeciais(regras, hoje, linhas) {
  const nome = (l) => l.trim().toLowerCase();
  const semana = (d) => new Date(d + "T12:00:00Z").getUTCDay();
  const curto = (d) => `${Number(d.slice(8))}/${Number(d.slice(5, 7))}`;
  const paradasDe = (o) => new Set((o.paradas || []).map(nome));
  const horariosDe = (o) => Object.fromEntries(Object.entries(o.horarios || {}).filter(([k, v]) => !k.startsWith("_") && v?.length === 2)
    .map(([k, [a, b]]) => [nome(k), [minDe(a), minDe(b)]]));
  const marca = (o) => JSON.stringify([o.titulo, o.link, !!o.normal, !!o.grade_comum, [...paradasDe(o)].sort(), Object.entries(horariosDe(o)).sort()]);
  const INTERIOR = ["vlt sobral - linha norte", "vlt sobral - linha sul", "vlt cariri"];
  const grupos = [];
  for (const d of Object.keys(regras?.operacoes || {}).filter((k) => /^\d/.test(k) && k >= hoje).sort()) {
    const ultimo = grupos.at(-1);
    if (ultimo && ultimo.at(-1) !== hoje && marca(regras.operacoes[ultimo.at(-1)]) === marca(regras.operacoes[d])) ultimo.push(d);
    else grupos.push([d]);
  }
  const datas = (dias) => {
    const mesma = dias.every((d) => semana(d) === semana(dias[0]));
    const inicio = mesma ? ["Domingos", "Segundas", "Terças", "Quartas", "Quintas", "Sextas", "Sábados"][semana(dias[0])] : "Dias";
    const fim = curto(dias.at(-1));
    if (dias.length > 5) return mesma ? `${inicio}, de ${curto(dias[0])} a ${fim}` : `De ${curto(dias[0])} a ${fim}`;
    const mes = dias.every((d) => d.slice(0, 7) === dias[0].slice(0, 7));
    return `${inicio} ${dias.slice(0, -1).map((d) => (mes ? Number(d.slice(8)) : curto(d))).join(", ")} e ${fim}`;
  };
  return grupos.map((dias) => {
    const op = regras.operacoes[dias[0]];
    const paradas = paradasDe(op), horas = horariosDe(op), h = Object.values(horas);
    const faixa = h.length ? `${hora(Math.min(...h.map((x) => x[0])))} às ${hora(Math.max(...h.map((x) => x[1])))}` : null;
    const todas = linhas.length > 0 && linhas.every((l) => paradas.has(nome(l)));
    const normal = !todas && !!op.normal && !paradas.size;
    const soInterior = [...paradas].every((l) => INTERIOR.includes(l));
    const tituloParadas = () => {
      const cariri = paradas.has(INTERIOR[2]), sobral = paradas.has(INTERIOR[0]) && paradas.has(INTERIOR[1]);
      if (soInterior) {
        if (sobral && cariri) return "Sem VLT em Sobral e no Cariri";
        if (sobral) return "Sem VLT em Sobral";
        if (cariri && paradas.size === 1) return "Sem VLT no Cariri";
      }
      const n = linhas.filter((l) => paradas.has(nome(l)));
      return n.length === 0 ? "Operação especial" : n.length === 1 ? `${n[0]} não circula`
        : n.length === 2 ? `${n[0]} e ${n[1]} não circulam` : `${n.length} linhas não circulam`;
    };
    const titulo = todas ? "Sem metrô e VLT" : normal ? "Funcionamento normal" : paradas.size ? tituloParadas()
      // Domingo comum não tem metrô: o que importa é que neste tem.
      : faixa ? (semana(dias[0]) === 0 ? "Tem metrô e VLT" : "Horário especial") : "Operação especial";
    const texto = todas ? "Nenhuma linha circula." : normal ? "O Metrofor avisou que o horário não muda."
      : paradas.size && faixa ? `As outras, das ${faixa}; varia por linha.`
      : paradas.size && op.grade_comum ? `${soInterior ? "Em Fortaleza" : "As outras"}, funcionamento normal${dias.every((d) => semana(d) === 6) ? " de sábado" : ""}.`
      : paradas.size ? "Veja na notícia como ficam as outras linhas."
      : faixa ? `Das ${faixa}; varia por linha.` : op.titulo;
    const link = /^https:\/\//.test(op.link || "") ? op.link : null;
    const lugar = !link ? null : link.includes("instagram.com/") ? "Instagram do Metrofor" : link.includes("ce.gov.br/") ? "Site do Metrofor" : "Notícia";
    return {
      dias, titulo, link, parado: todas, hoje: dias[0] === hoje,
      semana: dias[0] === hoje ? "hoje" : dias[0] === somarDias(hoje, 1) ? "amanhã" : ["dom", "seg", "ter", "qua", "qui", "sex", "sáb"][semana(dias[0])],
      data: curto(dias[0]), ate: dias.length > 1 ? `até ${curto(dias.at(-1))}` : null,
      texto: dias.length > 1 ? `${datas(dias)}. ${texto}` : texto,
      linhas: todas || normal || (!paradas.size && !h.length) ? [] : linhas.map((l) => ({
        nome: l, texto: paradas.has(nome(l)) ? "não circula" : horas[nome(l)] ? horas[nome(l)].map(hora).join(" às ") : op.grade_comum ? "normal" : "veja a notícia",
      })),
      fonte: lugar && [lugar, op.publicada?.split("-").reverse().join("/")].filter(Boolean).join(", "),
    };
  });
}

/** "R$ 3,60 (meia R$ 1,80) · dinheiro ou Pix", ou null. */
export function passagemDaLinha(regras, nomeLinha) {
  const [, texto] = Object.entries(regras?.passagem || {})
    .find(([k]) => !k.startsWith("_") && k.trim().toLowerCase() === nomeLinha.trim().toLowerCase()) || [];
  return texto ?? null;
}

/**
 * As janelas de bike desta estação/linha hoje, ou null se lá não há aviso. Num dia
 * especial anunciado pelo Metrofor (regras.datas_especiais[data]), vale a regra do
 * dia; nos outros, a do dia da semana. O resultado diz também se é dia especial.
 */
export function janelasBike(regras, nomeEstacao, nomeLinha, diaSemana, data) {
  const reg = regraBike(regras, nomeEstacao, nomeLinha);
  if (!reg) return null;
  const especial = regras.datas_especiais?.[data];
  const vale = especial && (!especial.linhas?.length
    || especial.linhas.some((l) => l.trim().toLowerCase() === nomeLinha.trim().toLowerCase()));
  const lista = vale ? especial.bike
    : diaSemana === 6 ? reg.sabado : diaSemana === 0 ? (reg.domingo || []) : reg.dias_uteis;
  const janelas = lista.map(([ini, fim]) => ({ ini: minDe(ini), fim: fim == null ? null : minDe(fim) }))
    .sort((a, b) => a.ini - b.ini);
  janelas.especial = Boolean(vale);
  janelas.porViagem = reg.limite_por_viagem || null;
  janelas.fonteId = vale ? null : reg.fonte_id || null;
  return janelas;
}

/** O regulamento de bike desta estação/linha (a regra comum, sem a de dia especial), ou null. */
export function regraBike(regras, nomeEstacao, nomeLinha) {
  const bike = regras?.bike;
  if (!bike) return null;
  const achar = (tabela, nome) => Object.entries(tabela || {})
    .find(([k]) => !k.startsWith("_") && k.trim().toLowerCase() === nome.trim().toLowerCase())?.[1];
  const id = achar(bike.estacoes, nomeEstacao) ?? achar(bike.linhas, nomeLinha);
  return (id && bike.regulamentos[id]) || null;
}

/**
 * "Todas as notícias": as do site do Metrofor (regras.noticias, posto pelo espelho)
 * dos últimos [dias] dias até [hoje], da mais nova para a mais antiga, no máximo
 * [max]. Sai a que já é aviso de operação especial (mesmo link). Igual ao app.
 */
export function noticiasRecentes(regras, hoje, dias = 7, max = 3) {
  const antiga = somarDias(hoje, -dias);
  const avisadas = new Set(Object.entries(regras?.operacoes || {})
    .filter(([d, o]) => !d.startsWith("_") && d >= hoje && o?.link).map(([, o]) => o.link));
  return (regras?.noticias || [])
    .filter((n) => n?.titulo && n.data >= antiga && n.data <= hoje && !(n.link && avisadas.has(n.link)))
    .sort((a, b) => b.data.localeCompare(a.data))
    .slice(0, max);
}

/**
 * As janelas para levar compras e volumes grandes hoje (regras.volumes, iguais em
 * todas as linhas), ou null quando não há o que avisar: sem a regra, no domingo e
 * em dia de operação especial (a notícia do dia não fala de volumes). Igual ao app.
 */
export function janelasVolumes(regras, diaSemana, data) {
  const v = regras?.volumes;
  if (!v || diaSemana === 0 || regras.operacoes?.[data]) return null;
  const lista = diaSemana === 6 ? v.sabado : v.dias_uteis;
  const janelas = (lista || []).map(([ini, fim]) => ({ ini: minDe(ini), fim: fim == null ? null : minDe(fim) }))
    .sort((a, b) => a.ini - b.ini);
  janelas.medidas = v.medidas || null;
  janelas.fonteId = v.fonte_id || null;
  return janelas;
}

/** Igual ao app: { pode, limite } — limite = fim da janela atual, ou começo da próxima de hoje. */
export function bikeAgora(janelas, minutos) {
  for (const j of janelas) {
    if (minutos >= j.ini && (j.fim == null || minutos < j.fim)) return { pode: true, limite: j.fim };
  }
  return { pode: false, limite: janelas.map((j) => j.ini).find((i) => i > minutos) ?? null };
}

/** Passagem da integração de uma estação para outra (por nome, nos dois sentidos). */
export function passagem(regras, nomeDe, nomePara) {
  const n = (s) => s.trim().toLowerCase();
  for (const r of regras?.integracoes || []) {
    if (n(r.a) === n(nomeDe) && n(r.b) === n(nomePara)) return { tipo: r.passagem_a_para_b, motivo: r.motivo_a_para_b };
    if (n(r.b) === n(nomeDe) && n(r.a) === n(nomePara)) return { tipo: r.passagem_b_para_a, motivo: r.motivo_b_para_a };
  }
  return { tipo: "desconhecida" };
}

const MESES = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"];
/** "2026-11" ou "2026-11-02" → número de meses (ano*12 + mês-1), ou null. */
function mesNum(texto) {
  const m = /^(\d{4})-(\d{2})/.exec(texto || "");
  return m && +m[2] >= 1 && +m[2] <= 12 ? +m[1] * 12 + (+m[2] - 1) : null;
}
const mesTexto = (n) => `${MESES[n % 12]}/${Math.floor(n / 12)}`;

/**
 * A linha de fonte de uma informação (regras.json "fontes"), igual à do app:
 * "Fonte: site do Metrofor · conferido em nov/2026 · próxima conferência: mai/2027".
 * Estimativa ou observação do app não leva "Fonte:" nem próxima conferência.
 * Devolve { texto, link, titulo, detalhe } ou null.
 */
export function fonteLinha(regras, id, data) {
  const f = regras?.fontes?.[id];
  if (!f || id.startsWith("_")) return null;
  const app = f.tipo === "app";
  const partes = [app ? f.fonte : `Fonte: ${f.fonte}`];
  if (f.desde) partes.push(f.desde);
  const conferido = mesNum(f.conferido);
  if (f.diario) partes.push("acompanhado todo dia");
  else if (app) { if (conferido != null) partes.push(mesTexto(conferido)); }
  else {
    if (conferido != null) partes.push(`conferido em ${mesTexto(conferido)}`);
    if (conferido != null && f.revisar_em_meses > 0) {
      const proxima = conferido + f.revisar_em_meses;
      partes.push(mesNum(data) > proxima ? `conferência atrasada desde ${mesTexto(proxima)}: pode ter mudado`
        : `próxima conferência: ${mesTexto(proxima)}`);
    }
  }
  // O link curto na tela e o que a janela mostra, uma coisa por linha (igual ao app).
  const proxima = conferido != null && f.revisar_em_meses > 0 ? conferido + f.revisar_em_meses : null;
  const atrasada = proxima != null && mesNum(data) > proxima;
  const rotulo = app ? f.fonte : atrasada ? "Fonte · pode ter mudado" : "Fonte";
  const fatos = app ? [f.fonte + (conferido != null ? ` (${mesTexto(conferido)})` : "")] : [
    `Fonte: ${f.fonte}`,
    ...(f.desde ? [f.desde[0].toUpperCase() + f.desde.slice(1)] : []),
    ...(f.diario ? ["Acompanhado todo dia"] : []),
    ...(conferido != null ? [`Conferido em ${mesTexto(conferido)}`] : []),
    ...(proxima != null ? [atrasada ? `Conferência atrasada desde ${mesTexto(proxima)}: pode ter mudado` : `Próxima conferência: ${mesTexto(proxima)}`] : []),
  ];
  return {
    texto: partes.join(" · "), rotulo, fatos, atrasada,
    link: /^https:\/\//.test(f.link || "") ? f.link : null, titulo: f.titulo, detalhe: f.detalhe || null,
  };
}
