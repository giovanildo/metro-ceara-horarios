// A tela inicial dos dias sem metrô (domingo comum, Natal, Ano-Novo) e "A semana": o que
// muda em cada um dos próximos 7 dias. Só contas e textos, sem desenhar nada.
// Pedido de 27/12/2026: a semana só aparece no domingo; o sábado diz que é diferente.
//
// [ctx] = { regras, comuns }: comuns são as grades de um dia útil e de um sábado comuns
// ({ "dia-util", sabado }), ou null enquanto não chegam (aí não se compara nada).

import { diaEspecial, hora, linhaParada, somarDias, tipoDoDia, veiculo } from "./dados.js";

const DIAS = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
const CURTOS = ["Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"];
const MUDA_MIN = 15; // fechar (ou abrir) com esta diferença do dia comum já é "mais cedo" ("mais tarde")
const BEM_ANTES = 120; // o sábado que acaba tantos minutos antes do dia útil é "só até…"

export const diaDaSemana = (data) => new Date(data + "T12:00:00Z").getUTCDay();
export const diaMes = (data) => `${Number(data.slice(8))}/${Number(data.slice(5, 7))}`;
const regiao = (nome) => (/sobral/i.test(nome) ? "sobral" : /cariri/i.test(nome) ? "cariri" : "fortaleza");
const juntar = (l) => (l.length <= 1 ? l[0] || "" : `${l.slice(0, -1).join(", ")} e ${l.at(-1)}`);
const masculino = (data) => [0, 6].includes(diaDaSemana(data));

/** O feriado em que nenhuma linha circula, para o motivo e a roupa da tela; null nos outros dias. */
export function festaDoDia(data) {
  return { "12-25": "natal", "01-01": "ano-novo" }[data.slice(5)] ?? null;
}
const NOME_DA_FESTA = { natal: "Natal", "ano-novo": "Ano-Novo" };

/** O Metrofor avisou que nenhuma linha circula neste dia? */
export function todasParadas(regras, data, linhas) {
  return linhas.length > 0 && linhas.every((l) => linhaParada(regras, data, l.nome || ""));
}

// ---------- o sábado comparado ao dia útil

/** As partidas de cada sentido na estação (sem ela, no começo de cada sentido). */
function partidasPorSentido(grade, linhaId, stopId) {
  const linha = grade?.linha(linhaId);
  if (!linha) return [];
  const sentidos = stopId && grade.estacoes[stopId] ? grade.sentidosDePartida(linha, stopId) : linha.sentidos;
  return sentidos.map((s) => ({ id: s.id, partidas: grade.partidas(s, stopId ?? s.estacoes[0]) }));
}

/**
 * O sábado desta linha: { circula, igual, desde, ultimo, soAte }. [desde]: a primeira partida que
 * muda (minutos); [soAte]: acaba bem antes do dia útil. null sem as grades para comparar.
 */
export function compararSabado(ctx, linhaId, stopId = null) {
  if (!ctx.comuns?.sabado || !ctx.comuns["dia-util"]) return null;
  const util = partidasPorSentido(ctx.comuns["dia-util"], linhaId, stopId);
  const sab = partidasPorSentido(ctx.comuns.sabado, linhaId, stopId);
  const todas = (l) => l.flatMap((s) => s.partidas);
  if (!todas(sab).length) return { circula: false };
  // Até 2 minutos não é outro horário.
  const novas = (a, b) => a.filter((m) => !b.some((x) => Math.abs(x - m) <= 2));
  const mudam = util.flatMap(({ id, partidas }) => {
    const s = sab.find((x) => x.id === id)?.partidas ?? [];
    return [...novas(s, partidas), ...novas(partidas, s)];
  });
  const ultimo = Math.max(...todas(sab));
  return {
    circula: true, igual: !mudam.length, desde: mudam.length ? Math.min(...mudam) : null, ultimo,
    soAte: Math.max(...todas(util)) - ultimo >= BEM_ANTES,
  };
}

const horaCheia = (min) => `${Math.round(min / 60)}h`;

/**
 * "Um metrô a cada": [{ quando, util, sabado }], quando o sábado tem intervalos regulares
 * (a Linha Sul). null nas outras, que não dão uma tabela curta.
 */
export function intervalosDoSabado(ctx, linhaId, stopId = null) {
  const c = compararSabado(ctx, linhaId, stopId);
  if (!c?.circula || c.igual) return null;
  const util = partidasPorSentido(ctx.comuns["dia-util"], linhaId, stopId);
  const sab = partidasPorSentido(ctx.comuns.sabado, linhaId, stopId);
  // Onde o sábado troca de intervalo: sequências de 4 ou mais espaços iguais.
  const base = sab.find((s) => s.partidas.length > 8)?.partidas;
  if (!base) return null;
  const espacos = base.slice(1).map((m, i) => m - base[i]);
  const trocas = [];
  let regulares = 0;
  for (let i = 0; i < espacos.length;) {
    let j = i;
    while (j < espacos.length && espacos[j] === espacos[i]) j++;
    if (j - i >= 4) { trocas.push(base[i]); regulares += j - i; }
    i = j;
  }
  if (regulares < espacos.length * 0.8) return null;
  const cortes = [c.desde, ...trocas.filter((m) => m > c.desde + 60)].map((m) => Math.round(m / 60) * 60);
  if (cortes.length > 3) return null;
  // Os intervalos que se repetem no período (o de uma troca, sozinho, fica de fora).
  const cada = (lista, ini, fim) => {
    const d = lista.flatMap(({ partidas: p }) => p.slice(1).map((m, i) => [p[i], m - p[i]]))
      .filter(([m]) => m >= ini && m < fim).map(([, espaco]) => espaco);
    const comuns = [...new Set(d)].filter((x) => d.filter((y) => y === x).length >= d.length * 0.2).sort((a, b) => a - b);
    if (!comuns.length) return "–";
    return comuns.length === 1 ? `${comuns[0]} min` : `${comuns[0]} a ${comuns.at(-1)} min`;
  };
  const limites = [0, ...cortes, 48 * 60];
  return limites.slice(1).map((fim, i) => ({
    quando: i === 0 ? `até umas ${horaCheia(fim)}`
      : fim > 24 * 60 ? `das ${horaCheia(limites[i])} em diante` : `das ${horaCheia(limites[i])} às ${horaCheia(fim)}`,
    util: cada(util, limites[i], fim), sabado: cada(sab, limites[i], fim),
  }));
}

// ---------- um dia

/** O último dos dias seguidos (de 7 em 7) em que o aviso para esta linha: "16/1"; null se é um só. */
function paradaAte(regras, data, nome) {
  let fim = data;
  while (linhaParada(regras, somarDias(fim, 7), nome)) fim = somarDias(fim, 7);
  return fim === data ? null : diaMes(fim);
}

/** [primeira, última] viagem da linha na notícia, em minutos; undefined se ela não disser. */
function horasDaNoticia(op, nome) {
  const [, h] = Object.entries(op?.horarios || {}).find(([k]) => k.trim().toLowerCase() === nome.trim().toLowerCase()) || [];
  if (!Array.isArray(h) || h.length !== 2) return undefined;
  return h.map((x) => { const [a, b] = x.split(":").map(Number); return a * 60 + b; });
}

/** O tipo do feriado no calendário (regras.json), enquanto o Metrofor não avisa; null nos outros dias. */
function feriadoSemAviso(regras, data, nome) {
  if (regras?.operacoes?.[data]) return null;
  const cal = regras?.calendario ?? {};
  const tipo = cal[data] ?? cal[data.slice(5)] ?? (festaDoDia(data) ? "sem_operacao" : null);
  // Feriado só da cidade de Fortaleza: Sobral e Cariri seguem normais.
  return tipo === "feriado_fortaleza" && regiao(nome) !== "fortaleza" ? null : tipo;
}

/**
 * O feriado sem aviso: nunca "Normal" (em 20/12/2026 a semana dizia isso do Natal, que o Metrofor
 * só avisou no dia 21). Diz o que costuma acontecer, sem dar horário.
 */
function diaDeFeriado(tipo, data, v) {
  const feriado = (titulo, detalhe) => ({ tipo: "feriado", titulo, detalhe: `${detalhe}aguarde o aviso do Metrofor` });
  if (tipo === "sem_operacao") return feriado(NOME_DA_FESTA[festaDoDia(data)] ?? "Feriado", `costuma não ter ${v}, `);
  if (tipo === "vespera") return feriado(`Véspera de ${NOME_DA_FESTA[festaDoDia(somarDias(data, 1))] ?? "feriado"}`, "costuma fechar mais cedo, ");
  if (tipo === "feriado") return feriado("Feriado", "");
  if (tipo === "carnaval") return feriado("Carnaval", "");
  if (tipo === "cinzas") return feriado("Quarta de Cinzas", "");
  if (tipo === "feriado_fortaleza") return feriado("Feriado em Fortaleza", "");
  return null;
}

/**
 * Como a linha fica no dia: { tipo, titulo, detalhe, horas, ate, soAte }. tipo: "normal",
 * "sabado", "parado", "cedo", "tarde", "especial" ou "feriado" (ainda sem aviso do Metrofor).
 */
export function diaDaLinha(ctx, linha, data, stopId = null) {
  const { regras } = ctx;
  const nome = linha.nome || "";
  const v = veiculo(nome);
  const op = regras?.operacoes?.[data];
  const semana = diaDaSemana(data);
  const parado = (detalhe = "") => ({ tipo: "parado", titulo: `Sem ${v}`, detalhe });
  if (semana === 0 && !op) return parado();
  if (linhaParada(regras, data, nome)) {
    const ate = paradaAte(regras, data, nome);
    return { ...parado(NOME_DA_FESTA[festaDoDia(data)] ?? (ate ? `aviso do Metrofor, até ${ate}` : "aviso do Metrofor")), ate };
  }
  if (diaEspecial(regras, data) && !op.grade_comum) {
    const horas = horasDaNoticia(op, nome);
    if (!horas) return { tipo: "especial", titulo: "Horário especial", detalhe: "veja o aviso do Metrofor" };
    const [ini, fim] = horas;
    const faixa = `das ${hora(ini)} às ${hora(fim)}, aproximado`;
    // Domingo comum não tem metrô: o que importa é que neste tem.
    if (semana === 0) return { tipo: "especial", titulo: `Tem ${v}`, detalhe: faixa, horas };
    const comum = partidasPorSentido(ctx.comuns?.[tipoDoDia(semana)], linha.id, null).flatMap((s) => s.partidas);
    if (comum.length) {
      const cedo = Math.max(...comum) - fim >= MUDA_MIN, tarde = ini - Math.min(...comum) >= MUDA_MIN;
      if (cedo && !tarde) return { tipo: "cedo", titulo: "Fecha mais cedo", detalhe: `última viagem por volta das ${hora(fim)}`, horas };
      if (tarde && !cedo) return { tipo: "tarde", titulo: "Começa mais tarde", detalhe: `primeira viagem por volta das ${hora(ini)}`, horas };
      if (!cedo && !tarde) return { tipo: "normal", titulo: "Normal", detalhe: "", horas };
    }
    return { tipo: "especial", titulo: "Horário especial", detalhe: faixa, horas };
  }
  const c = semana === 6 ? compararSabado(ctx, linha.id, stopId) : null;
  if (c && !c.circula) return parado("não circula aos sábados");
  const feriado = diaDeFeriado(feriadoSemAviso(regras, data, nome), data, v);
  if (feriado) return feriado;
  if (semana === 6) {
    if (!c) return { tipo: "sabado", titulo: "Horário de sábado", detalhe: "" };
    if (!c.igual) {
      return {
        tipo: "sabado", titulo: "Horário de sábado", soAte: c.soAte ? c.ultimo : null,
        detalhe: c.soAte ? `só até ${hora(c.ultimo)}` : `diferente da semana a partir das ${horaCheia(c.desde)}`,
      };
    }
  }
  return { tipo: "normal", titulo: "Normal", detalhe: "" };
}

/** "Linha Oeste e VLT Aeroporto, Sobral e Cariri". */
function nomesDasLinhas(linhas) {
  const nomes = linhas.map((l) => l.nome);
  const ordem = ["Aeroporto", "Sobral", "Cariri"];
  const vlts = [...new Set(nomes.filter((x) => x.startsWith("VLT ")).map((x) => x.slice(4).split(" - ")[0]))]
    .sort((a, b) => ordem.indexOf(a) - ordem.indexOf(b));
  return juntar([...nomes.filter((x) => !x.startsWith("VLT ")), ...(vlts.length ? [`VLT ${juntar(vlts)}`] : [])]);
}

/** O dia somando todas as linhas; [porLinha]: { linha, ...diaDaLinha } de cada uma. */
export function diaDeTodas(ctx, linhas, data) {
  const porLinha = linhas.map((linha) => ({ linha, ...diaDaLinha(ctx, linha, data) }));
  const tem = (tipo) => porLinha.some((x) => x.tipo === tipo);
  const paradas = porLinha.filter((x) => x.tipo === "parado").map((x) => x.linha);
  const sem = paradas.length ? `sem ${nomesDasLinhas(paradas)}` : "";
  const dia = (tipo, titulo, detalhe) => ({ porLinha, tipo, titulo, detalhe });
  if (paradas.length === linhas.length) return dia("parado", "Sem metrô e VLT", NOME_DA_FESTA[festaDoDia(data)] ?? "");
  // Vale para todas; o que muda de uma linha para outra só o aviso vai dizer.
  const comFeriado = porLinha.find((x) => x.tipo === "feriado");
  if (comFeriado) {
    const f = diaDeFeriado(feriadoSemAviso(ctx.regras, data, comFeriado.linha.nome || ""), data, "metrô e VLT");
    return dia(f.tipo, f.titulo, f.detalhe);
  }
  if (tem("cedo")) return dia("cedo", "Fecha mais cedo", sem);
  if (tem("tarde")) return dia("tarde", "Começa mais tarde", sem);
  if (tem("especial")) return dia("especial", diaDaSemana(data) === 0 ? "Tem metrô e VLT" : "Horário especial", sem || "varia por linha");
  if (diaDaSemana(data) === 6) return dia("sabado", "Horário de sábado", sem);
  if (paradas.length) return dia("especial", "Algumas linhas não circulam", sem);
  return dia("normal", "Normal", "");
}

// ---------- a semana

/** Os 7 dias depois de [hoje]; [dia]: como fica cada um. */
export function proximosDias(hoje, dia) {
  return [1, 2, 3, 4, 5, 6, 7].map((n) => { const data = somarDias(hoje, n); return { data, ...dia(data) }; });
}

/** Junta os dias normais seguidos: [{ dias: [...], ...dia }]. */
export function agruparNormais(dias) {
  return dias.reduce((l, d) => {
    const u = l.at(-1);
    if (d.tipo === "normal" && u?.tipo === "normal") u.dias.push(d.data);
    else l.push({ ...d, dias: [d.data] });
    return l;
  }, []);
}

/** { dia: "Seg a qua", data: "28 a 30" } ou { dia: "Quinta", data: "31/12" }. */
export function rotuloDosDias(dias) {
  const a = dias[0], b = dias.at(-1);
  if (dias.length === 1) return { dia: DIAS[diaDaSemana(a)].replace(/^./, (c) => c.toUpperCase()), data: diaMes(a) };
  return {
    dia: `${CURTOS[diaDaSemana(a)]} a ${CURTOS[diaDaSemana(b)].toLowerCase()}`,
    data: a.slice(0, 7) === b.slice(0, 7) ? `${Number(a.slice(8))} a ${Number(b.slice(8))}` : `${diaMes(a)} a ${diaMes(b)}`,
  };
}

/** Algum aviso do Metrofor muda um dos próximos 7 dias? */
export function temNovidade(regras, hoje) {
  return [1, 2, 3, 4, 5, 6, 7].some((n) => diaEspecial(regras, somarDias(hoje, n)));
}

// ---------- quando volta

/**
 * O próximo dia em que a linha circula: { data, mais, primeiro, especial }. [primeiro]: a primeira
 * partida na estação, em minutos, se se sabe; [especial]: a grade é só daquele dia; [aguarda]: é
 * feriado, e o Metrofor ainda não avisou como vai ser. null se não voltar em 10 dias.
 */
export function volta(ctx, linha, stopId, hoje) {
  for (let mais = 1; mais <= 10; mais++) {
    const data = somarDias(hoje, mais);
    const { tipo } = diaDaLinha(ctx, linha, data, stopId);
    // Natal e Ano-Novo sem aviso ainda: o costume é não circular.
    const feriado = tipo === "feriado" ? feriadoSemAviso(ctx.regras, data, linha.nome || "") : null;
    if (tipo === "parado" || feriado === "sem_operacao") continue;
    // A véspera começa na hora de sempre: só o fim costuma mudar.
    if (feriado && feriado !== "vespera") return { data, mais, especial: false, aguarda: true };
    if (diaEspecial(ctx.regras, data) && !ctx.regras.operacoes[data].grade_comum) return { data, mais, especial: true };
    const p = partidasPorSentido(ctx.comuns?.[tipoDoDia(diaDaSemana(data))], linha.id, stopId).flatMap((s) => s.partidas);
    return { data, mais, especial: false, primeiro: p.length ? Math.min(...p) : undefined };
  }
  return null;
}

/**
 * "Voltam amanhã, segunda, a partir das 05:44." ou, quando a linha demora mais,
 * "O VLT Cariri volta na segunda (4/1), a partir das 06:05. Até lá, não circula." Sem a linha
 * (não se sabe onde a pessoa está), só o dia.
 */
export function textoDaVolta(linha, v) {
  if (!v) return "Veja os avisos do Metrofor para saber quando voltam.";
  const dia = DIAS[diaDaSemana(v.data)];
  if (v.aguarda) {
    const d = v.mais === 1 ? `Amanhã, ${dia},` : `${masculino(v.data) ? "O próximo" : "A próxima"} ${dia} (${diaMes(v.data)})`;
    return `${d} é feriado: aguarde o aviso do Metrofor para saber os horários.`;
  }
  const quando = v.especial ? ", com horário especial, que só sai depois da meia-noite"
    : v.primeiro === undefined ? "" : `, a partir das ${hora(v.primeiro)}`;
  if (v.mais === 1) return `Voltam amanhã, ${dia}${quando}.`;
  const no = `${masculino(v.data) ? "no" : "na"} ${dia} (${diaMes(v.data)})`;
  if (!linha) return `Voltam ${no}${quando}.`;
  return `${linha.nome.startsWith("Linha") ? "A" : "O"} ${linha.nome} volta ${no}${quando}. Até lá, não circula.`;
}

/** "minha segunda", "meu sábado". */
export function meuDia(data) {
  return `${masculino(data) ? "meu" : "minha"} ${DIAS[diaDaSemana(data)]}`;
}

/** "segunda", "sábado". */
export const nomeDoDia = (data) => DIAS[diaDaSemana(data)];

// ---------- para mandar no grupo

/** A semana em texto; no dia que fecha cedo, a última viagem das linhas da região de quem manda. */
export function textoSemana(ctx, linhas, hoje, minhaLinha) {
  const minha = regiao(minhaLinha?.nome || "");
  const dias = agruparNormais(proximosDias(hoje, (d) => diaDeTodas(ctx, linhas, d))).map((d) => {
    const r = rotuloDosDias(d.dias);
    const rotulo = d.dias.length > 1 ? r.dia : `${CURTOS[diaDaSemana(d.data)]} ${r.data}`;
    // "Natal" é nome próprio; os outros títulos continuam a frase.
    const titulo = d.tipo === "feriado" ? d.titulo : d.titulo.replace(/^./, (c) => c.toLowerCase());
    if (d.tipo === "parado") return `${rotulo}: ${titulo}${d.detalhe ? ` (${d.detalhe})` : ""}`;
    // Nas linhas da região: a última viagem do dia que fecha cedo e quem tem outro horário no sábado.
    const minhas = d.porLinha.filter((x) => x.tipo === d.tipo && regiao(x.linha.nome) === minha);
    const mais = !minhas.length ? ""
      : d.tipo === "cedo" ? `. Última viagem por volta de: ${minhas.map((x) => `${x.linha.nome} ${hora(x.horas[1])}`).join(", ")}`
      : d.tipo === "sabado" ? `. ${minhas.map((x) => `${x.linha.nome} ${x.soAte ? `só até ${hora(x.soAte)}` : "com horários diferentes da semana"}`).join(", ")}` : "";
    return `${rotulo}: ${[titulo, d.detalhe].filter(Boolean).join(", ")}${mais}`;
  });
  return [`🚇 Metrô e VLT nesta semana (${diaMes(somarDias(hoje, 1))} a ${diaMes(somarDias(hoje, 7))})`, "", ...dias, "",
    "Fonte: horários e avisos do Metrofor."].join("\n");
}
