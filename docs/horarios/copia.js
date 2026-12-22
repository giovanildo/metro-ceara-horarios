// Aviso de cópia velha. A lite lê os horários de uma cópia (ramo "dados"), refeita
// de hora em hora (cron-job.org, desde 21/12) e pela reserva do GitHub; se o Metrofor mudar a grade e a cópia falhar, ela fica para trás.
// Com mais de LIMITE minutos, a tela diz de quando são os horários.

import { agora, hora } from "./dados.js";

/** A cópia normal tem até ~1 h (rodadas de hora em hora); daqui para cima, uma rodada falhou. */
export const LIMITE = 75;

/** O texto do aviso, ou null se a cópia é recente ou de outro dia (a tela já avisa quando não há grade de hoje). */
export function avisoDeCopia(atualizado, date = new Date()) {
  const quando = new Date(atualizado);
  if (!atualizado || Number.isNaN(quando.getTime())) return null;
  if ((date - quando) / 60000 <= LIMITE) return null;
  const copia = agora(quando);
  if (copia.data !== agora(date).data) return null;
  return `Horários conferidos às ${hora(copia.minutos)}. O Metrofor pode ter mudado depois.`;
}

if (globalThis.document) {
  let atualizado = null;
  // Desligado pelo regras.json (download_grade > mostrar_situacao): nenhum aviso de cópia velha.
  let visivel = true;
  const mostrar = () => {
    const el = document.getElementById("copia-velha");
    const texto = visivel ? avisoDeCopia(atualizado) : null;
    el.hidden = !texto;
    if (texto && el.textContent !== texto) el.textContent = texto;
  };
  // dados.js avisa a cada vez que lê os horários; o relógio cobre a tela deixada aberta.
  addEventListener("horarios-lidos", (e) => { atualizado = e.detail; mostrar(); });
  addEventListener("situacao", (e) => { visivel = e.detail; mostrar(); });
  setInterval(mostrar, 30000);
  document.addEventListener("visibilitychange", () => { if (!document.hidden) mostrar(); });
}
