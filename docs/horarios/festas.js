// A roupa da tela inicial no Natal e no Ano-Novo, os dois dias do ano em que nenhuma linha
// circula. Só enfeite: a informação ("Hoje não tem metrô nem VLT") é a mesma dos outros dias.

/** O trem do ícone do app, com os trilhos; [extra]: o que vai por cima dele. */
const trem = (extra = "") => `<path d="M0 101H398M0 109H398" stroke="#fff" stroke-opacity=".45" stroke-width="2.5"/>
  ${Array.from({ length: 20 }, (_, i) => `<path d="M${8 + i * 20} 98v14" stroke="#fff" stroke-opacity=".3" stroke-width="3"/>`).join("")}
  <g transform="translate(149,24) scale(.92)"><path fill="#fff" fill-rule="evenodd" d="M38,24h32a10,10 0,0 1,10 10v38a10,10 0,0 1,-10 10h-32a10,10 0,0 1,-10 -10v-38a10,10 0,0 1,10 -10zM36,36h36v18h-36zM34,64a4,4 0,1 0,8 0a4,4 0,1 0,-8 0zM66,64a4,4 0,1 0,8 0a4,4 0,1 0,-8 0z"/>${extra}</g>`;

const luzes = Array.from({ length: 14 }, (_, i) => `<circle cx="${14 + i * 28.5}" cy="${(17 + 13 * Math.abs(Math.sin((i * Math.PI) / 4))).toFixed(1)}" r="4.5"
  fill="${["#ffd54a", "#ff6b6b", "#8fd3ff", "#fff"][i % 4]}"/>`).join("");

const gorro = `<path d="M33 25Q42 2 74 4Q66 10 72 25z" fill="#e5383b"/><rect x="29" y="20" width="48" height="8" rx="4" fill="#fff" stroke="#17603f" stroke-width="1.5"/>
  <circle cx="76" cy="6" r="5.5" fill="#fff"/>`;

const fogo = (x, y, r, cor) => Array.from({ length: 12 }, (_, i) => {
  const a = (i * Math.PI) / 6, p = (f) => `${(x + Math.cos(a) * r * f).toFixed(1)} ${(y + Math.sin(a) * r * f).toFixed(1)}`;
  return `<path d="M${p(0.35)}L${p(1)}" stroke="${cor}" stroke-width="2.5" stroke-linecap="round"/>`;
}).join("");

const desenho = (miolo) => `<svg viewBox="0 0 398 116" aria-hidden="true">${miolo}</svg>`;

/** { cor: fundo do cartão, saudacao, desenho } de cada festa (semana.js, festaDoDia). */
export const FESTAS = {
  natal: {
    cor: "#17603f", saudacao: "Feliz Natal! 🎄",
    desenho: desenho(`<path d="M0 10Q57 38 114 10Q171 38 228 10Q285 38 342 10Q399 38 456 10" fill="none" stroke="#fff" stroke-opacity=".5" stroke-width="1.5"/>${luzes}${trem(gorro)}`),
  },
  "ano-novo": {
    cor: "#1d2b5c", saudacao: "Feliz Ano-Novo! 🎆",
    desenho: desenho(fogo(70, 46, 30, "#ffd54a") + fogo(325, 42, 32, "#ff8a8f") + fogo(128, 26, 15, "#8fd3ff") + fogo(268, 72, 14, "#b8f2c9") + trem()),
  },
};
