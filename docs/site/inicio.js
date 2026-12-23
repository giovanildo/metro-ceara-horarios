// Página principal: a busca de estação e os avisos do Metrofor dos próximos dias
// (os mesmos da lite: docs/horarios/dados.js, regras.json "operacoes").
import { carregar, agora, diasDoAviso } from "../horarios/dados.js";

const semAcento = (s) => s.normalize("NFD").replace(/[̀-ͯ]/g, "").toLowerCase().trim();
const esc = (s) => String(s).replace(/[&<>"]/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" })[c]);

// Busca: nome exato (ou escolhido na lista) vai direto para a estação; o resto, para a lista filtrada.
const form = document.querySelector(".busca");
const opcoes = [...document.querySelectorAll("#lista-estacoes option")];
function estacao(texto) {
  const q = semAcento(texto);
  return q && opcoes.find((o) => semAcento(o.value) === q);
}
form?.addEventListener("submit", (e) => {
  const o = estacao(form.q.value);
  if (o) { e.preventDefault(); location.href = `estacoes/${o.dataset.slug}/`; }
});
form?.q.addEventListener("change", () => {
  const o = estacao(form.q.value);
  if (o) location.href = `estacoes/${o.dataset.slug}/`;
});

// Avisos: os do Metrofor (operação especial de hoje em diante) e, antes deles, a notícia do app
// que estiver no data-noticia-* da seção (23/12/2026), dita como do app, não do Metrofor.
const quadro = document.querySelector(".avisos");
function avisoDoApp() {
  const t = quadro?.dataset.noticiaTitulo, l = quadro?.dataset.noticiaLink;
  return t && l ? `<p class="aviso-dia"><a href="${esc(l)}"><strong>Do app Metrô Ceará:</strong> ${esc(t)} ›</a></p>` : "";
}
if (quadro && avisoDoApp()) {
  quadro.querySelector(".avisos-lista").innerHTML = avisoDoApp();
  quadro.hidden = false;
}
carregar().then((dados) => {
  if (!quadro || !dados.avisos.length) return;
  const nomes = ["domingo", "segunda", "terça", "quarta", "quinta", "sexta", "sábado"];
  const dia = (d) => {
    const [a, m, n] = d.split("-").map(Number);
    return `${nomes[new Date(Date.UTC(a, m - 1, n)).getUTCDay()]} (${n}/${m})`;
  };
  quadro.querySelector(".avisos-lista").innerHTML = avisoDoApp() + dados.avisos.slice(0, 3).map((a) => {
    const quando = a.hoje ? diasDoAviso(a.dias, agora().data) : a.dias.map(dia).join(", ");
    const texto = `<strong>${esc(quando[0].toUpperCase() + quando.slice(1))}:</strong> ${esc(a.titulo)}`;
    return /^https:\/\//.test(a.link || "")
      ? `<p class="aviso-dia"><a href="${esc(a.link)}" target="_blank" rel="noopener">${texto} ›</a></p>`
      : `<p class="aviso-dia">${texto}</p>`;
  }).join("");
  quadro.hidden = false;
}).catch(() => {});

// O trem na literatura: um trecho por dia (a lista vem pronta do tools/site.py no data-trechos).
const caixa = document.querySelector(".trecho-do-dia");
try {
  const trechos = JSON.parse(caixa?.dataset.trechos || "[]");
  if (trechos.length) {
    const hoje = new Date();
    const dia = Math.floor((hoje - new Date(hoje.getFullYear(), 0, 0)) / 864e5);
    const t = trechos[dia % trechos.length];
    caixa.querySelector("blockquote p").textContent = `“${t.trecho}”`;
    caixa.querySelector(".citacao-autor").innerHTML = `— <strong>${esc(t.autor)}</strong>, <cite>${esc(t.obra)}</cite> (${t.ano})`;
    const onde = caixa.querySelector("a.onde");
    onde.href = t.url;
    onde.textContent = `${t.onde} ›`;
  }
} catch { /* fica o trecho que veio no HTML */ }

// 🎲 "Me mostre algo que eu não sei": sorteia um nome de estação ou um trecho de literatura
// (a lista vem pronta do tools/site.py no data-itens; sem JS, o link leva aos nomes das estações).
const surpresa = document.querySelector("a.surpresa");
surpresa?.addEventListener("click", (e) => {
  try {
    const itens = JSON.parse(surpresa.dataset.itens || "[]");
    if (!itens.length) return;
    e.preventDefault();
    location.href = itens[Math.floor(Math.random() * itens.length)];
  } catch { /* segue o link normal */ }
});
