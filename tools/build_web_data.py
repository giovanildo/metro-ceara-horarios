#!/usr/bin/env python3
"""Gera os horarios em JSON para a versao web (PWA), a partir do GTFS oficial.

Uso:
    python3 tools/build_web_data.py SAIDA            # baixa o feed mais recente
    python3 tools/build_web_data.py SAIDA feed.zip   # usa um zip local

Como o app Android, guarda uma grade por tipo de dia: o feed do Metrofor traz
a grade do dia em que e baixado (dia util, sabado ou operacao especial). Cada
execucao atualiza so o arquivo do tipo de hoje e mantem os outros que ja
estiverem em SAIDA. Feed vazio ou quebrado nao substitui a grade boa.

Dia com operacao especial anunciada (regras.json "operacoes"): a grade do dia
vai para horarios-<tipo>-especial.json e gtfs-<tipo>-especial.zip, e "tipos"
aponta para ela (o app ate a 1.70 e a lite antiga usam "tipos"). "normais"
continua com a ultima grade comum do tipo: e a que o app usa para prever
amanha. Sem isso, a grade de Finados virou a previsao da terca seguinte.

Arquivos em SAIDA:
    indice.json                 data e arquivo de cada tipo de dia: "tipos" (a grade de
                                hoje) e "normais" (a ultima sem operacao especial)
    horarios-<tipo>.json        linhas, sentidos, estacoes e viagens (versao lite)
    gtfs-<tipo>.zip             o GTFS original do Metrofor (o app Android baixa daqui)
    bicicletar.json             estacoes do Bicicletar
    regras.json                 app/src/main/assets/regras.json mais as datas especiais
                                de bike (tools/datas_especiais.py) e as operacoes especiais
                                (tools/operacoes.py) tiradas das noticias
    paginas.json                paginas oficiais lidas hoje, para comparar com as conferidas (tools/paginas.py)
    mudancas.jsonl              uma linha por mudanca de horario do Metrofor (tools/mudancas.py)
    noticias.json               ultimas noticias do site do Metrofor: titulo, data e link
                                (lido pelo app ate a versao 1.45; desde a 1.122 as mesmas
                                vao no regras.json, "noticias", para "Todas as noticias")
"""
import html
import io
import json
import os
import re
import ssl
import sys
import time
import urllib.request
import zipfile
from email.utils import parsedate_to_datetime
from collections import defaultdict
from datetime import datetime, timedelta, timezone

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_db as gtfs  # noqa: E402  (mesmo tratamento de nomes, cores e Bicicletar)
import datas_especiais  # noqa: E402
import mudancas  # noqa: E402
import operacoes  # noqa: E402
import paginas  # noqa: E402
from agente import AGENTE

FORTALEZA = timezone(timedelta(hours=-3))  # sem horario de verao
TIPOS = {5: "sabado", 6: "domingo"}  # weekday() -> tipo; o resto e dia util


def tipo_do_dia(dia):
    return TIPOS.get(dia.weekday(), "dia-util")


def grade(zf):
    """O feed num formato compacto: por sentido, a ordem das estacoes e cada
    viagem como uma lista de minutos alinhada a essa ordem (null = nao para)."""
    routes = gtfs.read(zf, "routes.txt")
    stops = gtfs.read(zf, "stops.txt")
    trips = gtfs.read(zf, "trips.txt")
    stop_times = gtfs.read(zf, "stop_times.txt")
    feed_info = (gtfs.read(zf, "feed_info.txt") or [{}])[0]

    by_trip = defaultdict(list)
    for row in stop_times:
        by_trip[row["trip_id"]].append(row)
    for rows in by_trip.values():
        rows.sort(key=lambda r: int(r["stop_sequence"]))

    trips_by_dir = defaultdict(list)
    headsign = {}
    for t in trips:
        key = (t["route_id"], int(t["direction_id"]))
        trips_by_dir[key].append(t["trip_id"])
        headsign.setdefault(key, gtfs.pretty(t["trip_headsign"].strip()))

    linhas = []
    for r in sorted(routes, key=lambda r: int(r["route_id"])):
        sentidos = []
        for (route_id, direction_id) in sorted(k for k in trips_by_dir if k[0] == r["route_id"]):
            ids = trips_by_dir[(route_id, direction_id)]
            # A sequencia de estacoes vem da viagem mais longa (como no banco do app).
            ordem = [row["stop_id"] for row in max((by_trip[i] for i in ids), key=len)]
            pos = {stop_id: n for n, stop_id in enumerate(ordem)}
            viagens = []
            for i in ids:
                v = [None] * len(ordem)
                for row in by_trip[i]:
                    if row["stop_id"] in pos:
                        v[pos[row["stop_id"]]] = gtfs.to_minutes(row["departure_time"])
                if any(m is not None for m in v):
                    viagens.append(v)
            viagens.sort(key=lambda v: next(m for m in v if m is not None))
            sentidos.append({
                "id": direction_id,
                "destino": headsign[(route_id, direction_id)],
                "estacoes": ordem,
                "viagens": viagens,
            })
        linhas.append({
            "id": r["route_id"],
            "nome": gtfs.pretty((r["route_short_name"] or r["route_long_name"]).strip()),
            "descricao": gtfs.pretty(r["route_desc"].strip()),
            "cor": r["route_color"].strip() or "777777",
            "cor_texto": r["route_text_color"].strip() or "FFFFFF",
            "sentidos": sentidos,
        })

    estacoes = {
        s["stop_id"]: {"nome": gtfs.pretty(s["stop_name"].strip()),
                       "lat": float(s["stop_lat"]), "lon": float(s["stop_lon"])}
        for s in stops
    }

    by_name = {}
    for s in stops:
        by_name.setdefault(s["stop_name"].strip().lower(), s)
    integracoes = []
    for name_a, name_b, walk, note in gtfs.TRANSFERS:
        a, b = by_name.get(name_a.lower()), by_name.get(name_b.lower())
        if not a or not b or gtfs.haversine(a, b) > gtfs.MAX_TRANSFER_METERS:
            print(f"aviso: integracao ignorada: {name_a} / {name_b}")
            continue
        integracoes.append({"a": a["stop_id"], "b": b["stop_id"], "caminhada_min": walk, "obs": note})

    return {
        "linhas": linhas,
        "estacoes": estacoes,
        "integracoes": integracoes,
        "versao_feed": feed_info.get("feed_version", ""),
    }


def baixar_feed(source):
    """Os bytes do GTFS: de um zip local ou do Metrofor (certificado costuma estar vencido)."""
    if source:
        with open(source, "rb") as fh:
            return fh.read()
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    # Os enderecos vem do regras.json ("download_grade"); com mais de um, as tentativas alternam.
    urls = gtfs.feed_urls()
    # O site do Metrofor as vezes nao responde (dois "timed out" em 02/11) e
    # volta minutos depois: tenta de novo antes de perder a rodada. Poucas vezes: na
    # tarefa do GitHub, ou a maquina conecta logo ou quase nunca conecta (18/12: de
    # 110 rodadas, 97 na 1a tentativa, 2 na 2a e 11 em nenhuma), e quem resolve e
    # repetir em outra maquina (dados-web.yml). Quando responde, leva uns 2 s.
    esperas = [10, 30]
    for tentativa in range(len(esperas) + 1):
        url = urls[tentativa % len(urls)]
        req = urllib.request.Request(url, headers={"User-Agent": AGENTE})
        print(f"baixando {url} (tentativa {tentativa + 1})", flush=True)
        try:
            with urllib.request.urlopen(req, context=ctx, timeout=20) as resp:
                return resp.read()
        except OSError as e:
            if tentativa == len(esperas):
                raise
            print(f"falhou ({e}); nova tentativa em {esperas[tentativa]} s", flush=True)
            time.sleep(esperas[tentativa])


NOTICIAS_URL = "https://www.ce.gov.br/metrofor/feed/"


def avisos_do_metrofor():
    """As noticias mais recentes do feed do site (certificado incompleto: sem verificacao)."""
    ctx = ssl.create_default_context()
    ctx.check_hostname = False
    ctx.verify_mode = ssl.CERT_NONE
    req = urllib.request.Request(NOTICIAS_URL, headers={"User-Agent": AGENTE})
    with urllib.request.urlopen(req, context=ctx, timeout=60) as resp:
        xml = resp.read().decode("utf-8", "replace")
    avisos = []
    for item in re.findall(r"<item>(.*?)</item>", xml, re.S):
        titulo = re.search(r"<title>(.*?)</title>", item, re.S)
        data = re.search(r"<pubDate>(.*?)</pubDate>", item, re.S)
        link = re.search(r"<link>(.*?)</link>", item, re.S)
        if not titulo or not data:
            continue
        texto = html.unescape(re.sub(r"<!\[CDATA\[|\]\]>", "", titulo.group(1))).strip()
        dia = parsedate_to_datetime(data.group(1).strip()).astimezone(FORTALEZA).date().isoformat()
        aviso = {"data": dia, "titulo": texto}
        if link and link.group(1).strip().startswith("https://"):
            aviso["link"] = link.group(1).strip()
        avisos.append(aviso)
    return avisos[:5]


def leitura_boa(saude, fonte):
    """Grava quando a fonte foi lida com sucesso: tools/vigia.py avisa se isso parar."""
    saude[fonte] = datetime.now(FORTALEZA).isoformat(timespec="seconds")


def regras_com_datas_especiais(out, saude):
    """O regras.json do app com as datas especiais de bike das noticias do Metrofor.

    As datas postas a mao em regras.json ("datas_especiais") ganham das tiradas
    das noticias. Se o site falhar, ficam as datas da publicacao anterior.
    """
    with open(gtfs.RULES, encoding="utf-8") as fh:
        regras = json.load(fh)
    manuais = regras.get("datas_especiais", {})
    try:
        automaticas = datas_especiais.buscar()
        leitura_boa(saude, "datas_bike")
        print(f"datas especiais de bike nas noticias: {', '.join(automaticas) or 'nenhuma'}")
    except Exception as e:  # noqa: BLE001
        print(f"datas especiais: {e}; mantidas as da publicacao anterior")
        try:
            with open(os.path.join(out, "regras.json"), encoding="utf-8") as fh:
                anteriores = json.load(fh).get("datas_especiais", {})
            automaticas = {d: r for d, r in anteriores.items() if not d.startswith("_") and "_fonte" in r}
        except (OSError, ValueError):
            automaticas = {}
    regras["datas_especiais"] = {**automaticas, **manuais}
    regras["operacoes"] = operacoes_das_noticias(out, regras.get("operacoes", {}), saude)
    regras["operacoes"] = com_comunicado(regras, datetime.now(FORTALEZA).date())
    return regras


def com_comunicado(regras, hoje, dias=7):
    """O nosso comunicado (regras.json > comunicado) como aviso de "funcionamento normal" de hoje
    e dos proximos dias (7), para aparecer no topo de TODAS as versoes do app (desde a 1.46) e da lite, que so
    sabem mostrar os avisos de operacao (23/12/2026, pedido dele: compativel com todas as versoes).
    O titulo diz de quem e, porque as versoes poem "Metrofor," na frente. Cuidados:
    - "normal": nao mexe na grade nem notifica (as notificacoes, desde a 1.77, so avisam operacao
      que muda o horario);
    - nunca no domingo: desde a 1.60, domingo com aviso conta como domingo com operacao;
    - nunca num dia que ja tem aviso do Metrofor (o dele vale mais).
    Com 7 dias, ele aparece mesmo quando os proximos dias tem aviso do Metrofor (24 a 27/12).
    A tarefa refaz a cada rodada, entao os dias andam sozinhos."""
    c = regras.get("comunicado") or {}
    ops = dict(regras.get("operacoes") or {})
    if not c.get("ativo") or not c.get("titulo_aviso"):
        return ops
    for i in range(dias):
        dia = hoje + timedelta(days=i)
        d = dia.isoformat()
        if dia.weekday() == 6 or d in ops:
            continue
        ops[d] = {"titulo": c["titulo_aviso"], "link": c.get("link", ""), "publicada": c.get("desde", d),
                  "normal": True, "comunicado": True}
    return ops


def operacoes_das_noticias(out, manuais, saude):
    """Os dias de operacao especial anunciados nas noticias; os postos a mao em
    regras.json ganham. Se o site falhar, ficam os da publicacao anterior."""
    try:
        automaticas = operacoes.buscar()
        leitura_boa(saude, "operacoes")
        print(f"operacoes especiais nas noticias: {', '.join(automaticas) or 'nenhuma'}")
    except Exception as e:  # noqa: BLE001
        print(f"operacoes especiais: {e}; mantidas as da publicacao anterior")
        try:
            with open(os.path.join(out, "regras.json"), encoding="utf-8") as fh:
                automaticas = {d: o for d, o in json.load(fh).get("operacoes", {}).items()
                               if not d.startswith("_") and "link" in o}
        except (OSError, ValueError):
            automaticas = {}
    # "_sobre" e "_fonte..." explicam o arquivo, não são datas: a lite compara as
    # chaves com a data de hoje ("_" vem depois dos dígitos) e mostraria um aviso vazio.
    manuais = {d: o for d, o in manuais.items() if not d.startswith("_")}
    return {**automaticas, **manuais}


def conferir_paginas(out, regras, agora):
    """Le as paginas oficiais uma vez por dia e adia a conferencia das que nao mudaram.
    E um extra: nada aqui pode derrubar a rodada dos horarios."""
    caminho = os.path.join(out, "paginas.json")
    try:
        try:
            with open(caminho, encoding="utf-8") as fh:
                estado = json.load(fh)
        except (OSError, ValueError):
            estado = {}
        estado = paginas.atualizar(estado, agora)
        escrever(caminho, estado)
        paginas.adiar_conferencias(regras, estado, paginas.ler_conferidas())
    except Exception as e:  # noqa: BLE001
        print(f"paginas oficiais: {e}")


# Ate aqui (minutos depois da meia-noite) o Metrofor pode ainda servir a grade de
# ontem, e o feed nao diz de que dia e. O cron-job.org dispara de hora em hora, tambem
# nessa faixa: a rodada atualiza o resto e deixa a grade quieta. O app faz o mesmo.
GRADE_DEPOIS_DE = 40


def cedo_demais(agora):
    return agora.hour * 60 + agora.minute < GRADE_DEPOIS_DE


def vez_da_copia(regras, saude, agora):
    """Hora de ir ao Metrofor? So no primeiro disparo depois de cada horario de
    download_grade > copias (22/12/2026: os apps baixam da copia, e so esta tarefa vai
    ao Metrofor, poucas vezes por dia). Sem a lista, toda rodada vai, como antes.
    Conta a tentativa, nao o sucesso: um Metrofor recusando nao vira um pedido a cada
    disparo; as outras maquinas da mesma rodada insistem (GRADE_INSISTIR)."""
    copias = (regras.get("download_grade") or {}).get("copias")
    if not copias:
        return True
    minutos = agora.hour * 60 + agora.minute
    vencidos = []
    for h in copias:
        try:
            hh, mm = (int(x) for x in str(h).split(":"))
        except ValueError:
            continue
        if 0 <= hh < 24 and 0 <= mm < 60 and hh * 60 + mm <= minutos:
            vencidos.append(agora.replace(hour=hh, minute=mm, second=0, microsecond=0))
    if not vencidos:
        return False
    ultima = saude.get("grade_tentativa")
    try:
        return not ultima or datetime.fromisoformat(ultima) < max(vencidos)
    except ValueError:
        return True


def avisar_se_voltou(ultima, agora, horas=24):
    """Depois de mais de [horas] sem a grade (ou sem nunca ter lido), a tarefa abre uma
    issue: verde na rodada nao quer dizer que o Metrofor voltou (22/12/2026). O texto vai
    para o arquivo de GRADE_VOLTOU; sem a variavel (fora da tarefa), nada."""
    caminho = os.environ.get("GRADE_VOLTOU")
    if not caminho:
        return
    try:
        antes = datetime.fromisoformat(ultima) if ultima else None
    except ValueError:
        antes = None
    if antes and (agora - antes) < timedelta(hours=horas):
        return
    # Sem leitura boa guardada, conta desde o inicio do bloqueio (21/12/2026, ~09:15).
    inicio = antes or datetime(2026, 12, 21, 9, 15, tzinfo=FORTALEZA)
    dias = max(1, (agora - inicio).days)
    with open(caminho, "w", encoding="utf-8") as fh:
        fh.write(
            f"# 🎉🚇 VOLTOU!!! O Metrofor liberou a grade de novo!\n\n"
            f"Depois de **{dias} {'dia' if dias == 1 else 'dias'}** de portas fechadas, a tarefa conseguiu baixar a grade "
            f"direto do Metrofor em **{agora.strftime('%d/%m às %H:%M')}**! 🥳\n\n"
            f"O app e a lite já estão recebendo os horários oficiais de novo. Valeu a paciência — "
            f"e o gerador segurou as pontas direitinho enquanto isso. 💪\n\n"
            f"## Para fechar com chave de ouro\n"
            f"- [ ] Religar o cron-job.org (de hora em hora)\n"
            f"- [ ] Decidir se volta a mostrar a situação dos horários (`regras.json` › `download_grade` › `mostrar_situacao`)\n"
            f"- [ ] Decidir quantas cópias por dia (`download_grade` › `copias`, hoje só 05:00)\n"
            f"- [ ] Se a ouvidoria tiver respondido, agradecer à equipe do Metrofor 🙏\n\n"
            f"Bora! 🚆✨\n\n"
            # A mencao garante o e-mail, mesmo sem acompanhar o repositorio (Watch).
            f"@giovanildo\n")


def grade_comum(regras, dia):
    """Dia com aviso, mas com a grade de sempre nas linhas que rodam (os sabados sem VLT em
    Sobral e no Cariri): o registro de mudancas o compara como um dia comum."""
    return bool(regras.get("operacoes", {}).get(dia, {}).get("grade_comum"))


def leitura_anterior(guardada, normal, hoje, especial, comum):
    """Com qual grade comparar a de hoje no registro de mudancas, ou None. [guardada]: a
    ultima deste tipo de dia; [normal]: a ultima de dia sem aviso."""
    if especial and not comum:
        # Um feriado comparado com outro dia nao diz nada: so com ele mesmo.
        return guardada if guardada and guardada["data"] == hoje and "-especial" in guardada.get("gtfs", "") else None
    candidatas = [normal, guardada if guardada and guardada.get("grade_comum") else None]
    return max((c for c in candidatas if c), key=lambda c: c["atualizado"], default=None)


def comparar_com_anterior(out, bruto, anterior, agora, tipo, especial):
    """Anota em mudancas.jsonl se os horarios mudaram desde a ultima leitura. Devolve o
    zip a guardar: o anterior, se o conteudo e o mesmo (o feed sai com outra hora nos
    arquivos a cada pedido, e guardar cada um incharia o ramo dados). E um extra: nada
    aqui pode derrubar a rodada dos horarios."""
    try:
        caminho = os.path.join(out, (anterior or {}).get("gtfs") or "")
        if not os.path.isfile(caminho):
            return bruto
        with open(caminho, "rb") as fh:
            antes = fh.read()
        if mudancas.conteudo(antes) == mudancas.conteudo(bruto):
            print("mesma grade da leitura anterior")
            return antes
        linha = mudancas.registro(
            antes, bruto, anterior["atualizado"], agora.isoformat(timespec="seconds"), tipo, especial)
        if linha:
            mudancas.anotar(out, linha)
            print("mudou:", mudancas.frase(linha))
    except Exception as e:  # noqa: BLE001
        print(f"registro de mudancas: {e}")
    return bruto


def dia_especial(regras, dia):
    """Dia com operacao anunciada que muda o horario ("normal": a noticia diz que nao muda)."""
    op = regras.get("operacoes", {}).get(dia)
    return isinstance(op, dict) and not op.get("normal")


def escrever(path, data):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(data, fh, ensure_ascii=False, separators=(",", ":"))
    os.replace(tmp, path)


def atualizar_grade(out, source, indice, normais, agora, tipo, especial, comum=False):
    """Baixa o feed e guarda a grade de hoje, no arquivo do tipo de dia."""
    hoje = agora.date().isoformat()
    bruto = baixar_feed(source)
    dados = grade(zipfile.ZipFile(io.BytesIO(bruto)))
    total = sum(len(s["viagens"]) for l in dados["linhas"] for s in l["sentidos"])
    if not dados["linhas"] or not dados["estacoes"] or total == 0:
        # Mesma protecao do app: feed vazio ou quebrado nao apaga a grade boa.
        print(f"feed sem viagens ({len(dados['linhas'])} linhas, {total} viagens): grade de {tipo} mantida")
    else:
        sufixo = "-especial" if especial else ""
        arquivo = f"horarios-{tipo}{sufixo}.json"
        escrever(os.path.join(out, arquivo), {"data": hoje, "tipo": tipo, **dados})
        # O zip original vai junto: o app Android baixa daqui, com certificado
        # válido, em vez de ir ao site do Metrofor.
        zip_nome = f"gtfs-{tipo}{sufixo}.zip"
        # Grade montada pelo gerador (GRADE_GERADA, tools/publicar_gerada.py): nao e leitura do
        # Metrofor, entao nao entra no registro de mudancas.
        gerada = os.environ.get("GRADE_GERADA")
        if not gerada:
            anterior = leitura_anterior(indice["tipos"].get(tipo), normais.get(tipo), hoje, especial, comum)
            bruto = comparar_com_anterior(out, bruto, anterior, agora, tipo, especial and not comum)
        tmp = os.path.join(out, zip_nome + ".tmp")
        with open(tmp, "wb") as fh:
            fh.write(bruto)
        os.replace(tmp, os.path.join(out, zip_nome))
        indice["tipos"][tipo] = {
            "data": hoje, "arquivo": arquivo, "viagens": total,
            "gtfs": zip_nome, "bytes": len(bruto), "atualizado": agora.isoformat(timespec="seconds"),
        }
        if especial and comum:
            indice["tipos"][tipo]["grade_comum"] = True
        if gerada:
            indice["tipos"][tipo]["gerada"] = True
            indice["tipos"][tipo]["gerada_chave"] = gerada
        if not especial:
            normais[tipo] = indice["tipos"][tipo]
        print(f"{arquivo}: {len(dados['linhas'])} linhas, {total} viagens"
              + (" (operacao especial: a previsao segue com a grade comum)" if especial else ""))


# Saida quando so a grade falhou: o resto (avisos de operacao especial, noticias,
# Bicicletar) foi gerado e pode ser publicado; a tarefa tenta a grade em outra maquina.
SO_A_GRADE_FALHOU = 75
# Saida quando nao era hora de ir ao Metrofor: o resto foi publicado, e a rodada nao
# conta como falha nem diz "Horarios de" no commit.
GRADE_NAO_ERA_HORA = 76


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    out = sys.argv[1]
    source = sys.argv[2] if len(sys.argv) > 2 else None
    os.makedirs(out, exist_ok=True)

    # DADOS_AGORA (só em teste): simula a data e a hora, para ensaiar um dia especial.
    agora = datetime.fromisoformat(os.environ["DADOS_AGORA"]) if os.environ.get("DADOS_AGORA") else datetime.now(FORTALEZA)
    hoje, tipo = agora.date().isoformat(), tipo_do_dia(agora)
    indice_path = os.path.join(out, "indice.json")
    indice = {"tipos": {}}
    if os.path.exists(indice_path):
        with open(indice_path, encoding="utf-8") as fh:
            indice = json.load(fh)

    saude = indice.setdefault("saude", {})
    saude.setdefault("desde", agora.isoformat(timespec="seconds"))

    # As regras vem antes: dizem se hoje e dia de operacao especial.
    regras = regras_com_datas_especiais(out, saude)
    conferir_paginas(out, regras, agora)
    especial = dia_especial(regras, hoje)
    normais = indice.setdefault("normais", {})
    for t, info in indice["tipos"].items():
        # Primeira rodada com "normais": vale a grade guardada, se nao for de dia especial.
        if t not in normais and not dia_especial(regras, info["data"]):
            normais[t] = info

    grade_falhou = grade_pulada = False
    if cedo_demais(agora) and not source:
        print("antes das 00:40 o Metrofor pode servir a grade de ontem: grade mantida")
        grade_pulada = True
    elif not source and not os.environ.get("GRADE_INSISTIR") and not vez_da_copia(regras, saude, agora):
        print("fora dos horarios de copia (download_grade > copias): grade mantida")
        grade_pulada = True
    else:
        if not source:
            saude["grade_tentativa"] = agora.isoformat(timespec="seconds")
        # 21/12: o Metrofor ficou horas respondendo 403, e a rodada morria aqui sem
        # publicar o aviso de Natal que saiu nas noticias. Agora a grade guardada fica
        # e o resto segue.
        try:
            atualizar_grade(out, source, indice, normais, agora, tipo, especial, grade_comum(regras, hoje))
            indice["atualizado"] = agora.isoformat(timespec="seconds")
            if not source:
                avisar_se_voltou(saude.get("grade"), agora)
                # A ultima vez que o Metrofor entregou a grade: o app diz "nao libera desde..."
                # quando usa a copia. Copia feita a mao (source) nao conta.
                leitura_boa(saude, "grade")
        except Exception as e:  # noqa: BLE001
            print(f"grade do Metrofor: {e}; mantida a anterior, o resto segue", flush=True)
            grade_falhou = True

    bikes = gtfs.load_bike_stations()
    if bikes:
        leitura_boa(saude, "bicicletar")
        escrever(os.path.join(out, "bicicletar.json"), [
            {"numero": n, "nome": nome, "bairro": bairro, "vagas": vagas, "lat": lat, "lon": lon}
            for n, nome, bairro, vagas, lat, lon in bikes
        ])

    # As ultimas noticias sao um extra: se o site falhar, ficam as da publicacao
    # anterior e os horarios seguem normalmente. Vao no regras.json ("noticias"),
    # para quem escolheu "Todas as noticias" no app e na lite, e no noticias.json,
    # que os apps ate a 1.45 ainda leem.
    try:
        noticias = avisos_do_metrofor()
        escrever(os.path.join(out, "noticias.json"), noticias)
        leitura_boa(saude, "noticias")
    except Exception as e:  # noqa: BLE001
        print(f"avisos do Metrofor: {e}")
        try:
            with open(os.path.join(out, "noticias.json"), encoding="utf-8") as fh:
                noticias = json.load(fh)
        except (OSError, ValueError):
            noticias = []
    regras["noticias"] = noticias
    escrever(os.path.join(out, "regras.json"), regras)
    escrever(indice_path, indice)
    if grade_falhou:
        sys.exit(SO_A_GRADE_FALHOU)
    if grade_pulada:
        sys.exit(GRADE_NAO_ERA_HORA)


if __name__ == "__main__":
    main()
