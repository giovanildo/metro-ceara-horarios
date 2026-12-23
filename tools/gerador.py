"""Gera a grade de um dia sem baixar nada do Metrofor (etapa 1, modo sombra, 23/12/2026).

A grade do Metrofor e feita de poucos planos que se repetem (ver o relatorio "Padroes da grade"
no KB): dia util, sabado e moldes de dias especiais (feriado, domingo de ENEM, sabado de ENEM,
eleicao). Cada sentido de cada linha tem um tempo fixo entre as estacoes. Este modulo escolhe o
plano do dia pelas noticias (regras.json > operacoes) e pelo calendario (regras.json > calendario),
corta pelos horarios anunciados e tira as linhas paradas.

Testado contra o historico de 22/10 a 22/12/2026: dia util 99,3% das viagens exatas (aprendendo
a cada copia), sabado 94,4%, dias especiais com molde 96 a 100%; a vespera de 24/12 bate com o
quadro publicado pelo Metrofor em 214 de 215 partidas.
"""
import csv
import io
import zipfile
from datetime import date, timedelta

# Linhas em que o sabado e igual ao dia util: no sabado, vale o plano mais recente do dia util.
IGUAIS_NO_SABADO = ("linha nordeste", "linha oeste", "vlt sobral - linha norte", "vlt sobral - linha sul")
# Em feriado estadual ou nacional, Sobral e Cariri nao operam (padrao das noticias de 2025-2026).
PARADAS_NO_FERIADO = ("vlt sobral - linha norte", "vlt sobral - linha sul", "vlt cariri")
# Uma viagem do molde que sumiu do plano atual e trocada pela mais proxima ate esta distancia.
TROCA_MAX_MIN = 20


def chave(nome):
    """Nome de linha comparavel entre o GTFS ("Vlt Cariri") e as noticias ("VLT Cariri")."""
    return " ".join((nome or "").lower().split())


def minutos(hhmm):
    h, m = str(hhmm).split(":")[:2]
    return int(h) * 60 + int(m)


# ---------- leitura do GTFS ----------

def ler_gtfs(bruto):
    """{linha: {sentido(destino): [[(parada, minuto), ...] por viagem]}} de um zip GTFS em bytes."""
    z = zipfile.ZipFile(io.BytesIO(bruto))

    def tabela(nome):
        with z.open(nome) as fh:
            return list(csv.DictReader(io.TextIOWrapper(fh, encoding="utf-8-sig")))

    rotas = {r["route_id"]: r["route_long_name"].strip() for r in tabela("routes.txt")}
    paradas = {s["stop_id"]: s["stop_name"].strip() for s in tabela("stops.txt")}
    viagens = {t["trip_id"]: t for t in tabela("trips.txt")}
    horarios = {}
    for r in tabela("stop_times.txt"):
        horarios.setdefault(r["trip_id"], []).append(
            (int(r["stop_sequence"]), r["stop_id"], minutos(r["departure_time"] or r["arrival_time"])))
    g = {}
    for tid, lista in horarios.items():
        t = viagens.get(tid)
        if not t:
            continue
        lista.sort()
        linha = rotas.get(t["route_id"], t["route_id"])
        sentido = paradas.get(lista[-1][1], lista[-1][1])
        g.setdefault(linha, {}).setdefault(sentido, []).append([[paradas.get(s, s), m] for _, s, m in lista])
    for sentidos in g.values():
        for vs in sentidos.values():
            vs.sort(key=lambda v: v[0][1])
    return g


# ---------- forma compacta (um perfil de tempo por sentido) ----------

def compactar(g):
    out = {}
    for linha, sentidos in g.items():
        out[linha] = {}
        for s, vs in sentidos.items():
            perfis = {tuple((p, m - v[0][1]) for p, m in v) for v in vs}
            if len(perfis) == 1:
                out[linha][s] = {"perfil": [list(x) for x in perfis.pop()], "partidas": [v[0][1] for v in vs]}
            else:
                out[linha][s] = {"viagens": vs}
    return out


def expandir(c):
    g = {}
    for linha, sentidos in c.items():
        g[linha] = {}
        for s, d in sentidos.items():
            if "viagens" in d:
                g[linha][s] = [[list(x) for x in v] for v in d["viagens"]]
            else:
                g[linha][s] = [[[p, t + off] for p, off in d["perfil"]] for t in d["partidas"]]
    return g


def viagens_de(g, linha):
    return {(s, tuple(tuple(x) for x in v)) for s, vs in g.get(linha, {}).items() for v in vs}


# ---------- montagem ----------

def plano_normal(planos, tipo):
    """Dia util, ou sabado com as linhas iguais ao dia util tiradas do plano de dia util."""
    util = expandir(planos["planos"]["dia_util"]["linhas"])
    if tipo != "sabado" or "sabado" not in planos["planos"]:
        return util
    sab = expandir(planos["planos"]["sabado"]["linhas"])
    for linha in util:
        if chave(linha) in IGUAIS_NO_SABADO:
            sab[linha] = util[linha]
    return sab


def cortar(g, horas):
    """Fica so a viagem que sai da primeira estacao dentro do horario anunciado da linha."""
    if not horas:
        return g
    janelas = {chave(l): (minutos(i), minutos(f)) for l, (i, f) in horas.items()}
    out = {}
    for linha, sentidos in g.items():
        jan = janelas.get(chave(linha))
        if not jan:
            out[linha] = sentidos
            continue
        out[linha] = {s: [v for v in vs if jan[0] <= v[0][1] <= jan[1]] for s, vs in sentidos.items()}
    return out


def recorte_pelo_molde(molde_linha, atual_linha):
    """Refaz uma linha que no molde era recorte do plano normal: cada viagem do molde que ainda
    existe no plano atual fica; a que sumiu vira a mais proxima do plano atual."""
    out = {}
    for s, vs in molde_linha.items():
        cand = {v[0][1]: v for v in atual_linha.get(s, [])}
        usados, novas = set(), []
        for v in vs:
            t = v[0][1]
            if t in cand and t not in usados:
                novas.append(cand[t])
                usados.add(t)
                continue
            perto = sorted((abs(c - t), c) for c in cand if c not in usados and abs(c - t) <= TROCA_MAX_MIN)
            if perto:
                novas.append(cand[perto[0][1]])
                usados.add(perto[0][1])
        out[s] = novas
    return out


def tipo_das_linhas(molde, util, sab):
    """Para cada linha do molde: 'dia_util' ou 'sabado' se ela e recorte desse plano; senao 'proprio'."""
    out = {}
    for linha in molde:
        v = viagens_de(molde, linha)
        if v and v <= viagens_de(util, linha):
            out[linha] = "dia_util"
        elif v and v <= viagens_de(sab, linha):
            out[linha] = "sabado"
        else:
            out[linha] = "proprio"
    return out


def calendario_do_dia(regras, dia):
    cal = regras.get("calendario") or {}
    d = dia.isoformat()
    return cal.get(d) or cal.get(d[5:])


def classificar(regras, dia):
    """(tipo, horas, paradas, motivo). tipo: dia_util, sabado, corte_util, corte_sabado, feriado,
    enem, sabado_enem, eleicao, sem_operacao."""
    op = (regras.get("operacoes") or {}).get(dia.isoformat())
    cal = calendario_do_dia(regras, dia)
    texto = ((op or {}).get("titulo", "") + " " + (op or {}).get("link", "")).lower()
    horas = (op or {}).get("horarios") or None
    paradas = [chave(p) for p in (op or {}).get("paradas", [])]
    wd = dia.weekday()
    if op and op.get("normal"):
        return ("sabado" if wd == 5 else "dia_util"), None, [], "notícia: funcionamento normal"
    if cal == "sem_operacao" or (op and len(paradas) >= 7 and not horas):
        return "sem_operacao", None, paradas, "sem circulação (calendário ou notícia)"
    if wd == 6:
        if not op:
            return "sem_operacao", None, [], "domingo sem operação anunciada"
        if "enem" in texto:
            return "enem", horas, paradas, "notícia: domingo de ENEM"
        if "elei" in texto:
            return "eleicao", horas, paradas, "notícia: eleição"
        return "corte_util", horas, paradas, "notícia: domingo com operação (sem molde próprio)"
    if wd == 5:
        if op and "enem" in texto:
            return "sabado_enem", horas, paradas, "notícia: sábado antes do ENEM"
        if horas:
            return "corte_sabado", horas, paradas, "notícia: horários especiais no sábado"
        return "sabado", None, paradas, "sábado" + (" com linhas paradas (notícia)" if paradas else "")
    if cal in ("feriado", "feriado_fortaleza") or (op and "feriado" in texto and not cal == "vespera"):
        if cal == "feriado" and not op:
            paradas = list(PARADAS_NO_FERIADO)
        return "feriado", horas, paradas, f"feriado ({'notícia' if op else 'calendário'})"
    if cal == "vespera" or horas:
        return "corte_util", horas, paradas, "véspera ou horários especiais (" + ("notícia" if op else "calendário") + ")"
    return "dia_util", None, paradas, "dia útil" + (" com linhas paradas (notícia)" if paradas else "")


def gerar(planos, regras, dia):
    """(grade expandida, explicacao). grade {} = sem operacao."""
    tipo, horas, paradas, motivo = classificar(regras, dia)
    exp = {"data": dia.isoformat(), "tipo": tipo, "motivo": motivo, "horas": horas, "paradas": paradas}
    if tipo == "sem_operacao":
        exp["como"] = "sem viagens"
        return {}, exp
    if tipo in ("dia_util", "sabado"):
        g = plano_normal(planos, tipo)
        exp["como"] = f"plano de {tipo} desde {planos['planos'][tipo if tipo in planos['planos'] else 'dia_util'].get('desde')}"
    elif tipo in ("corte_util", "corte_sabado"):
        base = "sabado" if tipo == "corte_sabado" else "dia_util"
        g = cortar(plano_normal(planos, base), horas)
        exp["como"] = f"plano de {base} cortado nos horários da notícia"
    else:
        molde = (planos.get("moldes") or {}).get(tipo)
        normal = "sabado" if tipo == "sabado_enem" else "dia_util"
        if not molde:
            g = cortar(plano_normal(planos, normal), horas)
            exp["como"] = f"sem molde de {tipo}: plano de {normal} cortado (primeira vez: guardar a cópia real deste dia)"
        else:
            gm = expandir(molde["linhas"])
            util, sab = plano_normal(planos, "dia_util"), plano_normal(planos, "sabado")
            g = {}
            for linha, sentidos in gm.items():
                t = molde.get("tipo_linha", {}).get(linha, "proprio")
                if t == "dia_util":
                    g[linha] = recorte_pelo_molde(sentidos, util.get(linha, {}))
                elif t == "sabado":
                    g[linha] = recorte_pelo_molde(sentidos, sab.get(linha, {}))
                else:
                    g[linha] = sentidos
            g = cortar(g, horas)
            exp["como"] = f"molde de {tipo} de {molde.get('data')}, recortes refeitos do plano atual"
    # Linha parada continua no arquivo, com o plano normal, como o Metrofor faz: o app e a lite
    # mostram "parada hoje" pelo aviso (regras.json > operacoes). Sem ela no arquivo, a linha
    # sumiria das telas naquele dia.
    if paradas:
        normal = plano_normal(planos, "sabado" if dia.weekday() == 5 else "dia_util")
        for linha, sentidos in normal.items():
            if chave(linha) in paradas:
                g[linha] = sentidos
    exp["viagens"] = sum(len(vs) for l, s in g.items() if chave(l) not in paradas for vs in s.values())
    return g, exp


def gtfs_zip(g, modelo):
    """O zip GTFS da grade [g], no mesmo formato do Metrofor: os arquivos fixos (agencia, linhas,
    estacoes, calendario) vem da ultima grade real [modelo, bytes]; viagens e horarios sao refeitos.
    Cada viagem copia a estrutura de uma viagem do modelo com o mesmo destino na mesma linha
    (sentido, letreiro, estacoes), trocando so os horarios."""
    zm = zipfile.ZipFile(io.BytesIO(modelo))

    def tabela(nome):
        with zm.open(nome) as fh:
            texto = io.TextIOWrapper(fh, encoding="utf-8-sig")
            leitor = csv.DictReader(texto)
            return leitor.fieldnames, list(leitor)

    _, rotas = tabela("routes.txt")
    _, estacoes = tabela("stops.txt")
    campos_v, viagens = tabela("trips.txt")
    campos_h, horarios = tabela("stop_times.txt")
    nome_rota = {r["route_id"]: r["route_long_name"].strip() for r in rotas}
    nome_est = {e["stop_id"]: e["stop_name"].strip() for e in estacoes}
    por_viagem = {}
    for h in horarios:
        por_viagem.setdefault(h["trip_id"], []).append(h)
    # molde de viagem por (linha, destino): a primeira viagem do modelo com esse destino
    moldes = {}
    for v in viagens:
        hs = sorted(por_viagem.get(v["trip_id"], []), key=lambda h: int(h["stop_sequence"]))
        if not hs:
            continue
        k = (chave(nome_rota.get(v["route_id"], "")), nome_est.get(hs[-1]["stop_id"], ""))
        moldes.setdefault(k, (v, hs))
    novas_v, novas_h, seq = [], [], {}
    for linha, sentidos in g.items():
        for destino, vs in sentidos.items():
            k = (chave(linha), destino)
            if k not in moldes:
                raise ValueError(f"sem modelo para {linha} → {destino}")
            mv, mh = moldes[k]
            pos = {nome_est.get(h["stop_id"], ""): h for h in mh}
            for viagem in vs:
                seq[mv["route_id"]] = seq.get(mv["route_id"], 0) + 1
                tid = f"{mv['route_id']}{seq[mv['route_id']]:03d}"
                novas_v.append({**mv, "trip_id": tid})
                for i, (parada, minuto) in enumerate(viagem, 1):
                    h = pos.get(parada)
                    if h is None:
                        raise ValueError(f"estação {parada} fora do modelo em {linha} → {destino}")
                    hhmm = f"{minuto // 60:02d}:{minuto % 60:02d}:00"
                    novas_h.append({**h, "trip_id": tid, "stop_sequence": str(i),
                                    "departure_time": hhmm, "arrival_time": hhmm})
    saida = io.BytesIO()
    with zipfile.ZipFile(saida, "w", zipfile.ZIP_DEFLATED) as zs:
        for nome in zm.namelist():
            if nome in ("trips.txt", "stop_times.txt"):
                continue
            zs.writestr(nome, zm.read(nome))
        for nome, campos, linhas in (("trips.txt", campos_v, novas_v), ("stop_times.txt", campos_h, novas_h)):
            texto = io.StringIO()
            w = csv.DictWriter(texto, fieldnames=campos, lineterminator="\n")
            w.writeheader()
            w.writerows(linhas)
            zs.writestr(nome, texto.getvalue())
    return saida.getvalue()


def comparar(real, gerada, paradas=()):
    """Acerto da gerada contra a real, linha a linha (viagem inteira, todas as estacoes).
    Linha parada pela noticia fica de fora: o arquivo do Metrofor a mostra rodando."""
    linhas, tot, certas, a_mais = {}, 0, 0, 0
    for linha in real:
        if chave(linha) in paradas:
            continue
        r, g = viagens_de(real, linha), viagens_de(gerada, linha)
        tot += len(r)
        certas += len(r & g)
        a_mais += len(g - r)
        if r != g:
            linhas[linha] = {"certas": len(r & g), "reais": len(r), "a_mais": len(g - r)}
    return {"acerto": round(100 * certas / tot, 1) if tot else None, "viagens": tot, "certas": certas,
            "a_mais": a_mais, "linhas_com_diferenca": linhas}


def proximos_dias(hoje, n):
    return [hoje + timedelta(days=i) for i in range(n)]


def hoje_fortaleza(agora):
    return date(agora.year, agora.month, agora.day)
