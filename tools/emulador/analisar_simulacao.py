"""
Confere o que o app mostrou na simulação (simular_dias.py) com a grade e os avisos daquele dia.

    python3 tools/emulador/analisar_simulacao.py prints/simulacao-2-meses

Para cada tela de estação: a grade de referência é a que o Metrofor publicava naquela hora
(o arquivo do ramo `dados` no commit em vigor, se for do dia), e a do fim do dia (o último
commit do dia), para separar "o app errou" de "o Metrofor mudou depois". Confere:
- linha parada pelo aviso: nenhuma partida de hoje, frase de "não circula" e nada de bike;
- domingo sem aviso: "não circulam" e nenhuma partida;
- o primeiro horário da lista = a próxima partida do sentido da aba aberta;
- "amanhã" na lista só quando não há mais partida hoje.
Escreve relatorio.md e problemas.jsonl na pasta.
"""
import csv
import io
import json
import os
import re
import subprocess
import sys
import unicodedata
import zipfile
from collections import Counter, defaultdict
from datetime import date

RAIZ = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True, check=True).stdout.strip()
RAMO = "origin/dados"
LINHA_DA_TELA = {
    "sul-parangaba": ("1", "5"), "nordeste-parangaba": ("3", "31"), "oeste-caucaia": ("2", "42"),
    "aeroporto": ("7", "65"), "sobral-norte-grendene": ("4", "54"), "sobral-sul-sumare": ("5", "64"),
    "cariri-juazeiro": ("6", "51"),
}
HORA = re.compile(r"^\d\d:\d\d$")
_cache = {}


def git(*a, texto=True):
    r = subprocess.run(["git", "-C", RAIZ, *a], capture_output=True)
    if r.returncode:
        return None
    return r.stdout.decode() if texto else r.stdout


def no_commit(commit, caminho, texto=True):
    k = (commit, caminho, texto)
    if k not in _cache:
        _cache[k] = git("show", f"{commit}:{caminho}", texto=texto)
    return _cache[k]


def minutos(hhmm):
    h, m = hhmm.split(":")[:2]
    return int(h) * 60 + int(m)


def tipo_do_dia(d):
    return {5: "sabado", 6: "domingo"}.get(d.weekday(), "dia-util")


def grade(commit, dia):
    """{route_id: {destino: [minutos na parada por viagem], ...}} e nomes, se o arquivo for do dia."""
    k = ("grade", commit, dia)
    if k in _cache:
        return _cache[k]
    res = None
    indice = no_commit(commit, "indice.json")
    if indice:
        info = json.loads(indice).get("tipos", {}).get(tipo_do_dia(date.fromisoformat(dia)))
        if info and info.get("data") == dia:
            bruto = no_commit(commit, info["gtfs"], texto=False)
            if bruto:
                res = ler(bruto)
    _cache[k] = res
    return res


def ler(bruto):
    z = zipfile.ZipFile(io.BytesIO(bruto))

    def tab(n):
        with z.open(n) as fh:
            return list(csv.DictReader(io.TextIOWrapper(fh, encoding="utf-8-sig")))

    nomes = {s["stop_id"]: s["stop_name"].strip() for s in tab("stops.txt")}
    rota = {t["trip_id"]: t["route_id"] for t in tab("trips.txt")}
    viag = defaultdict(list)
    for r in tab("stop_times.txt"):
        viag[r["trip_id"]].append((int(r["stop_sequence"]), r["stop_id"], minutos(r["departure_time"] or r["arrival_time"])))
    g = defaultdict(lambda: defaultdict(lambda: defaultdict(list)))  # route -> stop -> destino -> [min]
    for tid, l in viag.items():
        l.sort()
        destino = nomes.get(l[-1][1], l[-1][1])
        for _, s, m in l[:-1]:
            g[rota.get(tid)][s][destino].append(m)
    return g


def ultimo_commit_do_dia(dia):
    return git("log", RAMO, "-1", "--format=%H", f"--before={dia}T23:59:59-03:00").strip()


def regras(commit):
    k = ("regras", commit)
    if k not in _cache:
        bruto = no_commit(commit, "regras.json")
        _cache[k] = json.loads(bruto) if bruto else {}
    return _cache[k]


def commit_completo(curto):
    k = ("c", curto)
    if k not in _cache:
        _cache[k] = git("rev-parse", curto).strip()
    return _cache[k]


def normal(nome):
    nome = unicodedata.normalize("NFKD", nome).encode("ascii", "ignore").decode().lower()
    return nome.split(" - ")[0].strip()


def parecido(a, b):
    a, b = normal(a), normal(b)
    return a == b or a.startswith(b) or b.startswith(a)


def nome_da_linha(rid):
    return {"1": "Linha Sul", "2": "Linha Oeste", "3": "Linha Nordeste", "7": "VLT Aeroporto",
            "4": "VLT Sobral - Linha Norte", "5": "VLT Sobral - Linha Sul", "6": "VLT Cariri"}[rid]


def analisar(r, problemas):
    tela = r["tela"]
    if tela not in LINHA_DA_TELA:
        if not r["textos"]:
            problemas.append((r, "tela vazia (o app pode ter fechado)"))
        return
    rid, stop = LINHA_DA_TELA[tela]
    t = r["textos"]
    junto = " | ".join(t)
    dia = r["dia"]
    agora = minutos(r["hora"])
    if not t:
        problemas.append((r, "tela vazia (o app pode ter fechado)"))
        return
    commit = commit_completo(r["commit"])
    ops = regras(commit).get("operacoes", {})
    op = ops.get(dia)
    parada = bool(op and nome_da_linha(rid) in (op.get("paradas") or []))
    domingo = date.fromisoformat(dia).weekday() == 6 and not op
    # A lista de partidas: horários depois de "Próximas partidas", com "amanhã" quando houver.
    lista = []
    if "Próximas partidas" in t:
        i = t.index("Próximas partidas") + 1
        while i < len(t) and (HORA.match(t[i]) or t[i] == "amanhã" or t[i].startswith("em ") or t[i].startswith("🔔")):
            if HORA.match(t[i]):
                lista.append([t[i], False])
            elif t[i] == "amanhã" and lista:
                lista[-1][1] = True
            i += 1
    hoje = [h for h, am in lista if not am]
    if parada or domingo:
        if hoje:
            problemas.append((r, f"{'linha parada' if parada else 'domingo sem operação'} mas a lista tem horário de hoje ({hoje[0]})"))
        if "não circula" not in junto:
            problemas.append((r, "linha parada/domingo sem a frase de que não circula"))
        if "Pode embarcar com bike" in junto:
            problemas.append((r, "oferece bike com a linha parada/domingo"))
        return
    # Sentido da aba aberta: o primeiro "sentido" seguido do destino.
    destino = t[t.index("sentido") + 1] if "sentido" in t else None
    for nome_ref, ref_commit in (("na hora", commit), ("no fim do dia", ultimo_commit_do_dia(dia))):
        g = grade(ref_commit, dia)
        if not g:
            continue
        por_destino = g.get(rid, {}).get(stop, {})
        alvo = next((d for d in por_destino if destino and parecido(d, destino)), None)
        if alvo is None:
            if nome_ref == "na hora":
                problemas.append((r, f"sentido '{destino}' não achado na grade ({sorted(por_destino)})"))
            break
        seguintes = sorted(m for m in por_destino[alvo] if m >= agora)
        esperado = f"{seguintes[0] // 60:02d}:{seguintes[0] % 60:02d}" if seguintes else None
        mostrado = hoje[0] if hoje else None
        if esperado != mostrado:
            if nome_ref == "na hora":
                problemas.append((r, f"próximo de hoje: app {mostrado or '—'}, grade {esperado or '— (acabou)'}"))
            else:
                r.setdefault("_fim_do_dia", f"no fim do dia a grade dizia {esperado or '—'}")
        break


def main():
    pasta = sys.argv[1]
    regs = [json.loads(l) for l in open(os.path.join(pasta, "textos.jsonl"), encoding="utf-8")]
    problemas = []
    for r in regs:
        analisar(r, problemas)
    tipos = Counter(re.sub(r"\(.*?\)|\d\d:\d\d|'[^']*'", "…", p) for _, p in problemas)
    with open(os.path.join(pasta, "problemas.jsonl"), "w", encoding="utf-8") as fh:
        for r, p in problemas:
            fh.write(json.dumps({"dia": r["dia"], "hora": r["hora"], "tela": r["tela"], "problema": p,
                                 "fim_do_dia": r.get("_fim_do_dia"),
                                 "foto": f"{r['dia']}/{r['hora'].replace(':', '')}-{r['tela']}.jpg"}, ensure_ascii=False) + "\n")
    with open(os.path.join(pasta, "relatorio.md"), "w", encoding="utf-8") as fh:
        fh.write(f"# Simulação: {regs[0]['dia']} a {regs[-1]['dia']}\n\n{len(regs)} telas, {len(problemas)} problemas.\n\n")
        for k, n in tipos.most_common():
            fh.write(f"- {n}× {k}\n")
        fh.write("\n## Lista\n\n")
        for r, p in problemas:
            fh.write(f"- {r['dia']} {r['hora']} {r['tela']}: {p}" + (f" ({r['_fim_do_dia']})" if r.get("_fim_do_dia") else "") + "\n")
    print(f"{len(regs)} telas, {len(problemas)} problemas")
    for k, n in tipos.most_common():
        print(f"  {n}× {k}")


if __name__ == "__main__":
    main()
