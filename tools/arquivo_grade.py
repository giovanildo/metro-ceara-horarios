#!/usr/bin/env python3
"""Arquivo da grade e gerador em modo sombra (etapa 1, 23/12/2026).

Uso (na tarefa dados-web.yml, depois do build_web_data.py):
    python3 tools/arquivo_grade.py <pasta do ramo dados> <pasta do ramo arquivo>

No ramo "arquivo" (o app e a lite nunca baixam daqui):
    planos.json          planos atuais (dia util, sabado) e moldes (feriado, enem, sabado_enem, eleicao)
    geradas/AAAA-MM-DD.json   a grade montada para hoje e os proximos 7 dias, com o "porque"
    reais/AAAA-MM-DD.zip      a primeira grade real do dia (do Metrofor ou copia manual), quando houver
    reais/AAAA-MM-DD.json     de onde e de que hora ela veio
    comparacao.jsonl     uma linha por dia com grade real: quanto a gerada acertou

Modo sombra: nada daqui chega aos usuarios. Cada grade real nova tambem ensina: num dia comum,
se a base mudou, o plano e atualizado; num dia especial, vira o molde daquele tipo.
"""
import json
import os
import sys
from datetime import datetime, timedelta, timezone

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gerador  # noqa: E402

FORTALEZA = timezone(timedelta(hours=-3))
DIAS_A_FRENTE = 7
TIPO_DO_INDICE = {0: "dia-util", 1: "dia-util", 2: "dia-util", 3: "dia-util", 4: "dia-util", 5: "sabado", 6: "domingo"}


def ler_json(caminho, padrao=None):
    try:
        with open(caminho, encoding="utf-8") as fh:
            return json.load(fh)
    except (OSError, ValueError):
        return padrao


def escrever(caminho, dados):
    os.makedirs(os.path.dirname(caminho), exist_ok=True)
    tmp = caminho + ".tmp"
    with open(tmp, "w", encoding="utf-8") as fh:
        json.dump(dados, fh, ensure_ascii=False, separators=(",", ":"))
    os.replace(tmp, caminho)


def real_de_hoje(out, hoje):
    """(bytes do zip, info do indice) da grade real de hoje publicada no ramo dados, ou (None, None).
    Grade montada pelo gerador (quando ele publicar) nao conta como real."""
    indice = ler_json(os.path.join(out, "indice.json"), {})
    info = (indice.get("tipos") or {}).get(TIPO_DO_INDICE[hoje.weekday()])
    if not info or info.get("data") != hoje.isoformat() or info.get("gerada"):
        return None, None
    try:
        with open(os.path.join(out, info["gtfs"]), "rb") as fh:
            return fh.read(), info
    except (OSError, KeyError):
        return None, None


def aprender(planos, regras, hoje, real):
    """Atualiza o plano (dia comum) ou o molde (dia especial) com a base real do dia. Devolve o que mudou."""
    tipo, _, _, _ = gerador.classificar(regras, hoje)
    compacta = gerador.compactar(real)
    if tipo in ("dia_util", "sabado"):
        atual = planos["planos"].get(tipo, {}).get("linhas")
        if atual == compacta:
            return None
        antes = gerador.expandir(atual) if atual else {}
        mudaram = sorted(l for l in set(real) | set(antes)
                         if gerador.viagens_de(real, l) != gerador.viagens_de(antes, l))
        planos["planos"][tipo] = {"desde": hoje.isoformat(), "linhas": compacta}
        return f"plano de {tipo} atualizado: {', '.join(mudaram) or 'formato'}"
    if tipo in ("feriado", "enem", "sabado_enem", "eleicao"):
        util, sab = gerador.plano_normal(planos, "dia_util"), gerador.plano_normal(planos, "sabado")
        planos.setdefault("moldes", {})[tipo] = {
            "data": hoje.isoformat(), "linhas": compacta,
            "tipo_linha": gerador.tipo_das_linhas(real, util, sab)}
        return f"molde de {tipo} atualizado com {hoje.isoformat()}"
    return None


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    out, arq = sys.argv[1], sys.argv[2]
    regras = ler_json(os.path.join(out, "regras.json"), {})
    if (regras.get("gerador") or {}).get("ligado") is False:
        print("gerador desligado no regras.json (gerador > ligado)")
        return
    planos = ler_json(os.path.join(arq, "planos.json"))
    if not planos:
        sys.exit("ramo arquivo sem planos.json")
    # DADOS_AGORA (só em teste): simula a data e a hora, como no build_web_data.py.
    agora = datetime.fromisoformat(os.environ["DADOS_AGORA"]) if os.environ.get("DADOS_AGORA") else datetime.now(FORTALEZA)
    hoje = gerador.hoje_fortaleza(agora)

    # 1. A grade real de hoje (a primeira do dia fica guardada como a base) ensina e e comparada.
    bruto, info = real_de_hoje(out, hoje)
    caminho_real = os.path.join(arq, "reais", hoje.isoformat() + ".zip")
    if bruto and not os.path.exists(caminho_real):
        real = gerador.ler_gtfs(bruto)
        gerada, exp = gerador.gerar(planos, regras, hoje)
        comp = gerador.comparar(real, gerada, exp.get("paradas") or ())
        os.makedirs(os.path.dirname(caminho_real), exist_ok=True)
        with open(caminho_real, "wb") as fh:
            fh.write(bruto)
        escrever(os.path.join(arq, "reais", hoje.isoformat() + ".json"),
                 {"atualizado": info.get("atualizado"), "gtfs": info.get("gtfs"), "viagens": info.get("viagens")})
        mudou = aprender(planos, regras, hoje, real)
        linha = {"data": hoje.isoformat(), "tipo": exp["tipo"], "como": exp.get("como"),
                 "real_de": info.get("atualizado"), **comp}
        if mudou:
            linha["aprendeu"] = mudou
            planos["atualizado"] = agora.isoformat(timespec="seconds")
            escrever(os.path.join(arq, "planos.json"), planos)
        with open(os.path.join(arq, "comparacao.jsonl"), "a", encoding="utf-8") as fh:
            fh.write(json.dumps(linha, ensure_ascii=False, separators=(",", ":")) + "\n")
        print(f"::notice title=Gerador (sombra)::{hoje:%d/%m}: a grade gerada acertou {comp['acerto']}% "
              f"das {comp['viagens']} viagens reais" + (f"; {mudou}" if mudou else ""))

    # 2. A grade gerada de hoje e dos proximos dias, com o "porque".
    for dia in gerador.proximos_dias(hoje, DIAS_A_FRENTE + 1):
        g, exp = gerador.gerar(planos, regras, dia)
        caminho = os.path.join(arq, "geradas", dia.isoformat() + ".json")
        nova = {**exp, "linhas": gerador.compactar(g)}
        antiga = ler_json(caminho, {})
        antiga.pop("gerada_em", None)
        # So regrava se a grade ou o "porque" mudou: sem um commit por rodada so pela hora.
        if antiga != json.loads(json.dumps(nova)):
            escrever(caminho, {**nova, "gerada_em": agora.isoformat(timespec="seconds")})
    g, exp = gerador.gerar(planos, regras, hoje)
    print(f"gerada para {hoje:%d/%m}: {exp['tipo']} — {exp.get('como')} ({exp.get('viagens', 0)} viagens)")


if __name__ == "__main__":
    main()
