#!/usr/bin/env python3
"""Quando o Metrofor muda a grade: compara dois GTFS e anota a diferenca.

O Metrofor nao avisa quando muda os horarios (o feed nao tem ETag nem data de
modificacao, e o zip sai diferente a cada pedido por causa da hora dos
arquivos). A tarefa dados-web.yml ja baixa o feed: tools/build_web_data.py
chama anotar() antes de guardar a grade nova, e cada mudanca vira uma linha em
mudancas.jsonl, no ramo "dados". Nada disso aparece no app nem na lite.

Cada linha do arquivo:
    de, ate      a mudanca aconteceu entre estas duas leituras (hora de Fortaleza)
    tipo         dia-util, sabado ou domingo
    virada       true: a leitura anterior era de outro dia
    especial     true: dia de operacao especial (os sabados so com linha parada, "grade_comum"
                 em regras.json, contam como sabado comum)
    sentidos     por linha e sentido: viagens mudadas, novas e tiradas, e "horarios"
                 com [antes, depois] da 1a partida de cada viagem mudada

Uso:
    python3 tools/mudancas.py                # resumo do que esta publicado
    python3 tools/mudancas.py ARQUIVO.jsonl  # resumo de um arquivo local
    python3 tools/mudancas.py --historico REPO SAIDA.jsonl
                                             # refaz tudo pelo historico do ramo dados
    python3 tools/mudancas.py --teste
"""
import collections
import io
import json
import os
import statistics
import subprocess
import sys
import urllib.request
import zipfile
from datetime import datetime, timedelta, timezone

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_db as gtfs  # noqa: E402

FORTALEZA = timezone(timedelta(hours=-3))
ARQUIVO = "mudancas.jsonl"
URL = "https://raw.githubusercontent.com/giovanildo/metro-ceara-horarios/dados/" + ARQUIVO
# Viagem deslocada ate 2x isto (minutos) e a mesma viagem; mais que isso, uma saiu e outra entrou.
CUSTO_FALTA = 10


def conteudo(bruto):
    """O que o zip traz, sem as horas dos arquivos: igual = mesma grade."""
    with zipfile.ZipFile(io.BytesIO(bruto)) as zf:
        return sorted((i.filename, i.file_size, i.CRC) for i in zf.infolist())


def viagens(bruto):
    """{(linha, sentido): [{estacao: minuto}]}, em ordem de partida."""
    with zipfile.ZipFile(io.BytesIO(bruto)) as zf:
        linhas = {r["route_id"]: gtfs.pretty((r["route_short_name"] or r["route_long_name"]).strip())
                  for r in gtfs.read(zf, "routes.txt")}
        onde = {t["trip_id"]: (linhas.get(t["route_id"], t["route_id"]), gtfs.pretty(t["trip_headsign"].strip()))
                for t in gtfs.read(zf, "trips.txt")}
        por_viagem = collections.defaultdict(dict)
        for r in gtfs.read(zf, "stop_times.txt"):
            minuto = gtfs.to_minutes(r["departure_time"])
            if minuto is not None:
                por_viagem[r["trip_id"]][r["stop_id"]] = minuto
    grupos = collections.defaultdict(list)
    for trip, paradas in por_viagem.items():
        if trip in onde:
            grupos[onde[trip]].append(paradas)
    for lista in grupos.values():
        lista.sort(key=lambda v: (min(v.values()), max(v.values())))
    return dict(grupos)


def deslocamento(a, b):
    """Quantos minutos a viagem b sai depois da a (mediana nas estacoes em comum)."""
    comuns = a.keys() & b.keys()
    return statistics.median(b[e] - a[e] for e in comuns) if comuns else None


def casar(antes, depois):
    """Pares (antes, depois) de viagens, em ordem; None = entrou ou saiu. O numero
    da viagem no feed nao serve: ele muda quando a grade e refeita."""
    n, m = len(antes), len(depois)
    custo = [[0.0] * (m + 1) for _ in range(n + 1)]
    for i in range(n, -1, -1):
        for j in range(m, -1, -1):
            if i == n or j == m:
                custo[i][j] = CUSTO_FALTA * ((n - i) + (m - j))
                continue
            d = deslocamento(antes[i], depois[j])
            custo[i][j] = min(
                CUSTO_FALTA + custo[i + 1][j], CUSTO_FALTA + custo[i][j + 1],
                abs(d) + custo[i + 1][j + 1] if d is not None else float("inf"))
    pares, i, j = [], 0, 0
    while i < n or j < m:
        d = deslocamento(antes[i], depois[j]) if i < n and j < m else None
        if d is not None and custo[i][j] == abs(d) + custo[i + 1][j + 1]:
            pares.append((antes[i], depois[j]))
            i, j = i + 1, j + 1
        elif i < n and (j == m or custo[i][j] == CUSTO_FALTA + custo[i + 1][j]):
            pares.append((antes[i], None))
            i += 1
        else:
            pares.append((None, depois[j]))
            j += 1
    return pares


def hora(minuto):
    return f"{minuto // 60 % 24:02d}:{minuto % 60:02d}"


def comparar(antes, depois):
    """A lista "sentidos" do registro; vazia se nenhum horario mudou."""
    a, b = viagens(antes), viagens(depois)
    sentidos = []
    for chave in sorted(a.keys() | b.keys()):
        mudadas, novas, tiradas, horarios, minutos = 0, 0, 0, [], collections.Counter()
        for x, y in casar(a.get(chave, []), b.get(chave, [])):
            if x == y:
                continue
            horarios.append([hora(min(x.values())) if x else None, hora(min(y.values())) if y else None])
            if x is None:
                novas += 1
            elif y is None:
                tiradas += 1
            else:
                mudadas += 1
                # O maior deslocamento da viagem: pode mudar so um pedaco dela.
                minutos[max((y[e] - x[e] for e in x.keys() & y.keys()), key=abs)] += 1
        if horarios:
            sentidos.append({
                "linha": chave[0], "sentido": chave[1], "mudadas": mudadas, "novas": novas, "tiradas": tiradas,
                "minutos": {str(k): v for k, v in sorted(minutos.items())}, "horarios": horarios})
    return sentidos


def registro(antes, depois, de, ate, tipo, especial):
    """Uma linha do arquivo, ou None se os horarios sao os mesmos."""
    if conteudo(antes) == conteudo(depois):
        return None
    sentidos = comparar(antes, depois)
    if not sentidos:
        return None
    linha = {"de": de, "ate": ate, "tipo": tipo}
    if de[:10] != ate[:10]:
        linha["virada"] = True
    if especial:
        linha["especial"] = True
    return {**linha, "sentidos": sentidos}


def anotar(pasta, linha):
    with open(os.path.join(pasta, ARQUIVO), "a", encoding="utf-8") as fh:
        fh.write(json.dumps(linha, ensure_ascii=False, separators=(",", ":")) + "\n")


def frase(linha):
    """"18/12 entre 07:34 e 07:58 · Linha Sul: 46 mudadas (+5 min: 46)"."""
    de, ate = datetime.fromisoformat(linha["de"]), datetime.fromisoformat(linha["ate"])
    quando = f"{ate:%d/%m} entre {de:%H:%M} e {ate:%H:%M}"
    if linha.get("virada"):
        quando = f"{ate:%d/%m} {ate:%H:%M}, ante {de:%d/%m}"
    por_linha = collections.defaultdict(lambda: [0, 0, 0, collections.Counter()])
    for s in linha["sentidos"]:
        t = por_linha[s["linha"]]
        for i, campo in enumerate(("mudadas", "novas", "tiradas")):
            t[i] += s[campo]
        t[3].update({int(k): v for k, v in s["minutos"].items()})
    partes = []
    for nome, (mudadas, novas, tiradas, minutos) in por_linha.items():
        itens = []
        if mudadas:
            itens.append(f"{mudadas} mudadas (" + ", ".join(f"{k:+d} min: {v}" for k, v in minutos.most_common(3)) + ")")
        if novas:
            itens.append(f"{novas} novas")
        if tiradas:
            itens.append(f"{tiradas} tiradas")
        partes.append(f"{nome}: " + ", ".join(itens))
    return quando + (" (especial)" if linha.get("especial") else "") + " · " + "; ".join(partes)


def resumo(linhas):
    no_dia = [x for x in linhas if not x.get("virada")]
    for x in no_dia[-40:]:
        print(frase(x))
    dias = collections.Counter(x["ate"][:10] for x in no_dia)
    horas = collections.Counter(x["ate"][11:13] for x in no_dia)
    nomes = collections.Counter(n for x in no_dia for n in {s["linha"] for s in x["sentidos"]})
    print(f"\n{len(no_dia)} mudancas durante o dia, em {len(dias)} dias; {len(linhas) - len(no_dia)} de um dia para outro")
    print("por linha:", dict(nomes.most_common()))
    print("por hora da leitura:", dict(sorted(horas.items())))


def historico(repo, saida):
    """Refaz o registro pelas versoes guardadas no ramo dados. Antes das 00:40 pula, como a tarefa."""
    def git(*args):
        return subprocess.check_output(["git", "-C", repo, *args])
    vistos, total = {}, 0
    leitura = subprocess.Popen(["git", "-C", repo, "cat-file", "--batch"], stdin=subprocess.PIPE, stdout=subprocess.PIPE)

    def blob(nome):
        leitura.stdin.write((nome + "\n").encode())
        leitura.stdin.flush()
        cabeca = leitura.stdout.readline().split()
        if cabeca[-1] == b"missing":
            return None
        dados = leitura.stdout.read(int(cabeca[2]))
        leitura.stdout.read(1)
        return dados
    with open(saida, "w", encoding="utf-8") as fh:
        for commit in git("rev-list", "--reverse", "dados").decode().split():
            indice = blob(commit + ":indice.json")
            if not indice:
                continue
            for tipo, info in json.loads(indice)["tipos"].items():
                ate, nome = info.get("atualizado"), info.get("gtfs")
                if not ate or not nome or ate[11:16] < "00:40":
                    continue
                especial = "-especial" in nome and not info.get("grade_comum")
                chave = (tipo, especial)
                if vistos.get(chave, ("",))[0] == ate:
                    continue
                bruto = blob(f"{commit}:{nome}")
                if not bruto:
                    continue
                antes = vistos.get(chave)
                vistos[chave] = (ate, bruto)
                if antes and not (especial and antes[0][:10] != ate[:10]):
                    linha = registro(antes[1], bruto, antes[0], ate, tipo, especial)
                    if linha:
                        fh.write(json.dumps(linha, ensure_ascii=False, separators=(",", ":")) + "\n")
                        total += 1
    print(f"{total} mudancas em {saida}")


def teste():
    def feed(partidas, numero=1):
        buf = io.BytesIO()
        with zipfile.ZipFile(buf, "w") as zf:
            zf.writestr("routes.txt", "route_id,route_short_name,route_long_name\n1,,Linha Sul\n")
            zf.writestr("trips.txt", "trip_id,trip_headsign,route_id\n"
                        + "".join(f"{numero + i},Carlito,1\n" for i in range(len(partidas))))
            zf.writestr("stop_times.txt", "departure_time,stop_id,trip_id\n" + "".join(
                f"{hora(p + k * 3)}:00,{k},{numero + i}\n" for i, p in enumerate(partidas) for k in range(3)))
        return buf.getvalue()
    base = [456, 474, 496, 518]
    assert comparar(feed(base), feed(base, 900)) == []  # so o numero das viagens mudou
    s, = comparar(feed(base), feed([456, 479, 501, 523], 900))
    assert (s["mudadas"], s["novas"], s["tiradas"], s["minutos"]) == (3, 0, 0, {"5": 3}), s
    assert s["horarios"][0] == ["07:54", "07:59"], s
    s, = comparar(feed(base), feed([456, 474, 518]))
    assert (s["mudadas"], s["novas"], s["tiradas"]) == (0, 0, 1) and s["horarios"] == [["08:16", None]], s
    s, = comparar(feed(base), feed([430] + base))
    assert (s["mudadas"], s["novas"], s["tiradas"]) == (0, 1, 0), s
    dia = "2026-12-18T0"
    assert registro(feed(base), feed(base, 9), dia + "7:34:00-03:00", dia + "7:58:00-03:00", "dia-util", False) is None
    r = registro(feed(base), feed([456, 479, 501, 523]), dia + "7:34:00-03:00", dia + "7:58:00-03:00", "dia-util", False)
    assert "virada" not in r and frase(r) == "18/12 entre 07:34 e 07:58 · Linha Sul: 3 mudadas (+5 min: 3)", frase(r)
    print("ok")


def main():
    if sys.argv[1:2] == ["--teste"]:
        return teste()
    if sys.argv[1:2] == ["--historico"]:
        return historico(sys.argv[2], sys.argv[3])
    if len(sys.argv) > 1:
        with open(sys.argv[1], encoding="utf-8") as fh:
            texto = fh.read()
    else:
        with urllib.request.urlopen(URL, timeout=20) as resp:
            texto = resp.read().decode("utf-8")
    resumo([json.loads(x) for x in texto.splitlines() if x.strip()])


if __name__ == "__main__":
    main()
