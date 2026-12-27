"""
Confere o que o app mostrou na simulação (simular_dias.py) com a grade e os avisos daquele dia.

    python3 tools/emulador/analisar_simulacao.py prints/simulacao-2-meses
    python3 tools/emulador/analisar_simulacao.py prints/simulacao-1.166   # com partes: parte1/, parte2/…

Para cada tela de estação: a grade de referência é a que o Metrofor publicava naquela hora
(o arquivo do ramo `dados` no commit em vigor, se for do dia), e a do fim do dia (o último
commit do dia), para separar "o app errou" de "o Metrofor mudou depois". Confere:
- linha parada pelo aviso: nenhuma partida de hoje, frase de "não circula" e nada de bike;
- domingo sem aviso: "não circulam" e nenhuma partida;
- o primeiro horário da lista = a próxima partida do sentido da aba aberta;
- "amanhã" na lista só quando não há mais partida hoje;
- o que o app previu (primeiro de amanhã, quando volta, "A semana") contra a grade que valeu
  naquele dia, separando o que o Metrofor só avisou depois;
- a tela do dia sem metrô: aparece quando nenhuma linha circula, e só então.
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
from datetime import date, timedelta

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
    g["_nomes"] = nomes
    for tid, l in viag.items():
        l.sort()
        g[rota.get(tid)]["_saidas"][""].append(l[0][2])
        destino = nomes.get(l[-1][1], l[-1][1])
        for _, s, m in l[:-1]:
            g[rota.get(tid)][s][destino].append(m)
    return g


# ---------- o previsto contra o que valeu

TITULO = "Hoje não tem metrô nem VLT"
LINHAS = {"Linha Sul": "1", "Linha Oeste": "2", "Linha Nordeste": "3", "VLT Sobral - Linha Norte": "4",
          "VLT Sobral - Linha Sul": "5", "VLT Cariri": "6", "VLT Aeroporto": "7"}
AVISO_15 = 15  # a mesma folga do app para "fecha mais cedo"


def mais(dia, n):
    return (date.fromisoformat(dia) + timedelta(days=n)).isoformat()


def valeu(dia):
    """A grade que o Metrofor publicou para o dia (o último commit do dia); None sem ela. Sem as
    linhas que o aviso parou: a grade do dia continua trazendo as viagens delas."""
    k = ("valeu", dia)
    if k not in _cache:
        g = grade(ultimo_commit_do_dia(dia), dia)
        op = aviso(ultimo_commit_do_dia(dia), dia) or {}
        fora = {LINHAS.get(n) for n in op.get("paradas") or []}
        _cache[k] = {rid: v for rid, v in g.items() if rid not in fora} if g else None
    return _cache[k]


def hm(m):
    return f"{m // 60:02d}:{m % 60:02d}"


def resumo(g, rid):
    """(primeira, última, quantas) saídas de uma linha, pelas do começo de cada viagem."""
    if not g or rid not in g:
        return None
    saidas = [m for m in g[rid].get("_saidas", {}).get("", [])]
    return (min(saidas), max(saidas), len(saidas)) if saidas else None


def aviso(commit, dia):
    return regras(commit).get("operacoes", {}).get(dia)


def avisou_depois(commit, dia):
    """O aviso daquele dia não existia na hora da tela e apareceu depois?"""
    return aviso(commit, dia) is None and aviso(ultimo_commit_do_dia(dia), dia) is not None


def comum_antes(dia, tipo):
    """A grade comum mais nova do tipo antes de `dia` (para dizer o que é "normal")."""
    for n in range(0, 30):
        d = mais(dia, -n)
        if tipo_do_dia(date.fromisoformat(d)) != tipo:
            continue
        op = aviso(ultimo_commit_do_dia(d), d)
        if op and not op.get("normal") and not op.get("grade_comum"):
            continue
        if valeu(d):
            return valeu(d)
    return None


def dia_da_volta(texto, hoje):
    """"Voltam amanhã…" ou "volta na segunda (28/12)…" → (dia, "HH:MM" ou None)."""
    m = re.search(r"[Vv]oltam? (amanhã|n[ao] [\wçá]+ \((\d+)/(\d+)\))", texto)
    if not m:
        return None
    if m.group(2):
        ano = int(hoje[:4]) + (1 if int(m.group(3)) < int(hoje[5:7]) else 0)
        d = f"{ano}-{int(m.group(3)):02d}-{int(m.group(2)):02d}"
    else:
        d = mais(hoje, 1)
    h = re.search(r"a partir das (\d\d:\d\d)", texto)
    return d, h.group(1) if h else None


def conferir_volta(r, texto, rid, paradas, commit, anotar):
    v = dia_da_volta(texto, r["dia"])
    if not v:
        return
    d, h = v
    g = valeu(d)
    if not g:
        return
    reais = [m for s in paradas for ms in g.get(rid, {}).get(s, {}).values() for m in ms]
    extra = ", o aviso só saiu depois" if avisou_depois(commit, d) else ""
    if not reais:
        anotar(f"previsto: volta em {d}, mas a linha não circulou{extra}")
    elif h and abs(min(reais) - minutos(h)) > 0:
        anotar(f"previsto: volta {d} às {h}, valeu {hm(min(reais))} ({min(reais) - minutos(h):+d} min){extra}")
    n = 1
    while mais(r["dia"], n) < d:
        meio = valeu(mais(r["dia"], n))
        if meio and rid in meio and any(meio[rid].get(s) for s in paradas) and date.fromisoformat(mais(r["dia"], n)).weekday() != 6:
            anotar(f"previsto: só volta em {d}, mas a linha circulou em {mais(r['dia'], n)}{extra}")
        n += 1


def analisar_inicio(r, problemas):
    t, dia = r["textos"], r["dia"]
    junto = " | ".join(t)
    commit = commit_completo(r["commit"])

    def anotar(p):
        problemas.append((r, p))

    if not t or "Metrô Ceará" not in t:
        anotar("a tela não é a inicial do app")
        return
    op = aviso(commit, dia)
    todas = bool(op and set(LINHAS) <= set(op.get("paradas") or []))
    domingo = date.fromisoformat(dia).weekday() == 6 and not op
    if (TITULO in t) != (todas or domingo):
        anotar("diz que não tem metrô num dia com metrô" if TITULO in t else "dia sem metrô, mas a tela é a de um dia comum")
        return
    if TITULO not in t:
        return
    onde = next((x for x in t if " · " in x and x.split(" · ")[-1] in LINHAS), None)
    if not onde:
        anotar("tela do dia sem metrô sem a estação")
        return
    nome, linha = onde.rsplit(" · ", 1)
    volta = next((x for x in t if re.search(r"[Vv]oltam? (amanhã|n[ao] )", x)), None)
    if volta is None:
        anotar("tela do dia sem metrô não diz quando volta")
    else:
        d = dia_da_volta(volta, dia)
        g = valeu(d[0]) if d else None
        nomes = (g or {}).get("_nomes", {})
        paradas = [s for s, n in nomes.items() if parecido(n, nome) and s in g.get(LINHAS[linha], {})]
        conferir_volta(r, volta, LINHAS[linha], paradas, commit, anotar)
    if any(x.startswith("A semana n") for x in t) != domingo:
        anotar("a semana deveria aparecer só no domingo")


def titulos_da_semana(t, dia):
    """{dia: título} da lista "A semana" (o texto da data vem antes do título)."""
    fora = {}
    for i, x in enumerate(t[:-1]):
        m = re.fullmatch(r"(?:(\d+)(?:/(\d+))? a )?(\d+)(?:/(\d+))?", x)
        if not m or not (m.group(1) or m.group(4)):
            continue
        for n in range(1, 8):
            d = date.fromisoformat(mais(dia, n))
            if m.group(1) is None:
                bate = (d.day, d.month) == (int(m.group(3)), int(m.group(4)))
            else:
                achar = lambda dd, mm: next((k for k in range(1, 8) if (lambda q: q.day == int(dd) and (mm is None or q.month == int(mm)))(date.fromisoformat(mais(dia, k)))), None)
                a, b = achar(m.group(1), m.group(2)), achar(m.group(3), m.group(4))
                bate = a is not None and b is not None and a <= n <= b
            if bate:
                fora[d.isoformat()] = t[i + 1]
    return fora


def analisar_semana(r, problemas):
    """A lista fechada: cada dia "Normal" ou "Sem metrô" contra o que valeu."""
    t, dia = r["textos"], r["dia"]
    commit = commit_completo(r["commit"])
    titulos = titulos_da_semana(t, dia)
    if len(titulos) != 7:
        problemas.append((r, f"a semana não mostra os 7 dias ({len(titulos)})"))
    for d, titulo in titulos.items():
        if tipo_do_dia(date.fromisoformat(d)) == "domingo" and not aviso(ultimo_commit_do_dia(d), d):
            if not titulo.startswith("Sem"):
                problemas.append((r, f"semana: {d} é domingo sem operação e diz '{titulo}'"))
            continue
        g = valeu(d)
        extra = ", o aviso só saiu depois" if avisou_depois(commit, d) else ""
        # Natal e Ano-Novo não têm grade publicada: vale o aviso de que tudo parou.
        parou = set(LINHAS) <= set((aviso(ultimo_commit_do_dia(d), d) or {}).get("paradas") or [])
        # Feriado ainda sem aviso (1.167): "costuma não ter metrô, aguarde o aviso" está certo.
        if parou and not titulo.startswith("Sem") and titulo not in ("Natal", "Ano-Novo"):
            problemas.append((r, f"semana: {d} diz '{titulo}', mas nenhuma linha circulou{extra}"))
        if not g:
            continue
        if titulo.startswith("Sem"):
            problemas.append((r, f"semana: {d} diz '{titulo}', mas teve metrô{extra}"))
        elif titulo == "Normal":
            comum = comum_antes(dia, "dia-util")
            for nome, rid in LINHAS.items():
                a, b = resumo(comum, rid), resumo(g, rid)
                if a and not b:
                    problemas.append((r, f"semana: {d} 'Normal', mas a {nome} parou{extra}"))
                elif a and b and (abs(a[0] - b[0]) >= AVISO_15 or abs(a[1] - b[1]) >= AVISO_15):
                    problemas.append((r, f"semana: {d} 'Normal', mas a {nome} rodou das {hm(b[0])} às {hm(b[1])} (comum: {hm(a[0])} às {hm(a[1])}){extra}"))


def analisar_dia_aberto(r, problemas):
    """Um dia aberto na semana: o que diz de cada linha contra o que valeu."""
    t, dia, d = r["textos"], r["dia"], r["tela"].removeprefix("semana-")
    commit = commit_completo(r["commit"])
    g = valeu(d)
    if not g:
        return
    extra = ", o aviso só saiu depois" if avisou_depois(commit, d) else ""
    comum = comum_antes(dia, "dia-util")
    for i, x in enumerate(t[:-1]):
        if x not in LINHAS:
            continue
        disse, real, util = t[i + 1], resumo(g, LINHAS[x]), resumo(comum, LINHAS[x])

        def anotar(p):
            problemas.append((r, f"semana, {d} aberto: {x} {p}{extra}"))
        if disse.startswith(("não circula", "parad")):
            if real:
                anotar(f"'{disse}', mas circulou das {hm(real[0])} às {hm(real[1])}")
        elif not real:
            anotar(f"'{disse}', mas não circulou")
        elif re.fullmatch(r"(só até )?\d\d:\d\d", disse):
            h = minutos(disse[-5:])
            if abs(real[1] - h) > 0:
                anotar(f"'{disse}', mas a última saiu {hm(real[1])}")
        elif disse in ("igual à semana", "normal") and util and (real[2] != util[2] or abs(real[1] - util[1]) >= AVISO_15):
            anotar(f"'{disse}', mas teve {real[2]} viagens até {hm(real[1])} (semana: {util[2]} até {hm(util[1])})")


def conferir_amanha(r, rid, stop, destino, lista, commit, problemas):
    """"05:55 amanhã" na lista e "primeiro de amanhã/segunda" no fim do dia."""
    dia = r["dia"]
    junto = " | ".join(r["textos"])

    def comparar(d, h, onde):
        g = valeu(d)
        if not g:
            return
        extra = ", o aviso só saiu depois" if avisou_depois(commit, d) else ""
        por = g.get(rid, {}).get(stop, {})
        alvo = next((x for x in por if destino and parecido(x, destino)), None)
        if alvo is None:
            problemas.append((r, f"previsto: {onde} {h} em {d}, mas a linha não circulou{extra}"))
        elif min(por[alvo]) != minutos(h):
            m = min(por[alvo])
            problemas.append((r, f"previsto: {onde} {h} em {d}, valeu {hm(m)} ({m - minutos(h):+d} min){extra}"))

    prev = [h for h, am in lista if am]
    if prev:
        comparar(mais(dia, 1), prev[0], "primeiro de amanhã")
    m = re.search(r"primeiro de amanhã: (\d\d:\d\d)", junto)
    if m and not prev:
        comparar(mais(dia, 1), m.group(1), "primeiro de amanhã")
    m = re.search(r"segunda: (\d\d:\d\d)", junto)
    if m:
        falta = (7 - date.fromisoformat(dia).weekday()) % 7 or 7
        comparar(mais(dia, falta), m.group(1), "primeiro de segunda")


def ultimo_commit_do_dia(dia):
    k = ("fim", dia)
    if k not in _cache:
        _cache[k] = git("log", RAMO, "-1", "--format=%H", f"--before={dia}T23:59:59-03:00").strip()
    return _cache[k]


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
        elif not r.get("_antiga"):
            (analisar_inicio if tela.startswith("inicio") else analisar_semana if tela == "semana" else analisar_dia_aberto)(r, problemas)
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
    conferir_amanha(r, rid, stop, destino, lista, commit, problemas)
    for nome_ref, ref_commit in (("na hora", commit), ("no fim do dia", ultimo_commit_do_dia(dia))):
        g = grade(ref_commit, dia)
        if not g:
            continue
        por_destino = g.get(rid, {}).get(stop, {})
        alvo = next((d for d in por_destino if destino and parecido(d, destino)), None)
        if alvo is None:
            # A linha não roda neste tipo de dia (VLT Aeroporto no sábado): basta a tela dizer.
            if nome_ref == "na hora" and not (not por_destino and "não opera hoje" in junto and not hoje):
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
    partes = [""] if os.path.exists(os.path.join(pasta, "textos.jsonl")) else sorted(
        p for p in os.listdir(pasta) if os.path.exists(os.path.join(pasta, p, "textos.jsonl")))
    regs = []
    for parte in partes:
        for l in open(os.path.join(pasta, parte, "textos.jsonl"), encoding="utf-8"):
            regs.append(dict(json.loads(l), _parte=parte))
    # Rodada de antes da 1.166 (sem a tela do dia sem metrô): só as telas de estação.
    if not any(TITULO in r["textos"] for r in regs):
        for r in regs:
            r["_antiga"] = True
    problemas = []
    for r in regs:
        analisar(r, problemas)
    # O que o Metrofor só anunciou depois da tela não é erro do app: vai à parte.
    depois = [x for x in problemas if x[1].endswith("o aviso só saiu depois")]
    problemas = [x for x in problemas if not x[1].endswith("o aviso só saiu depois")]
    tipos = Counter(re.sub(r"\(.*?\)|\d{4}-\d\d-\d\d|\d\d:\d\d|'[^']*'", "…", p) for _, p in problemas)
    with open(os.path.join(pasta, "problemas.jsonl"), "w", encoding="utf-8") as fh:
        for r, p in problemas:
            fh.write(json.dumps({"dia": r["dia"], "hora": r["hora"], "tela": r["tela"], "problema": p,
                                 "fim_do_dia": r.get("_fim_do_dia"),
                                 "foto": f"{r['_parte'] + '/' if r['_parte'] else ''}{r['dia']}/{r['hora'].replace(':', '')}-{r['tela']}.jpg"}, ensure_ascii=False) + "\n")
    with open(os.path.join(pasta, "relatorio.md"), "w", encoding="utf-8") as fh:
        fh.write(f"# Simulação: {regs[0]['dia']} a {regs[-1]['dia']}\n\n{len(regs)} telas, {len(problemas)} problemas.\n\n")
        for k, n in tipos.most_common():
            fh.write(f"- {n}× {k}\n")
        fh.write("\n## Lista\n\n")
        for r, p in problemas:
            fh.write(f"- {r['dia']} {r['hora']} {r['tela']}: {p}" + (f" ({r['_fim_do_dia']})" if r.get("_fim_do_dia") else "") + "\n")
        fh.write(f"\n## O Metrofor só avisou depois ({len(depois)})\n\n")
        for r, p in depois:
            fh.write(f"- {r['dia']} {r['hora']} {r['tela']}: {p}\n")
    print(f"{len(regs)} telas, {len(problemas)} problemas, {len(depois)} que o Metrofor só avisou depois")
    for k, n in tipos.most_common():
        print(f"  {n}× {k}")


if __name__ == "__main__":
    main()
