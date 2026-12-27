#!/usr/bin/env python3
"""Feriados que mudam de data todo ano, calculados pela Pascoa (27/12/2026).

Uma vez por ano a tarefa feriados.yml poe no "calendario" do regras.json as datas dos dois anos
seguintes. O app, a lite e o gerador da grade so leem de la.

Uso:
    python3 tools/feriados.py             mostra as datas dos dois anos seguintes
    python3 tools/feriados.py --gravar    poe no regras.json as que faltam
"""
import json
import os
import re
import sys
from datetime import date, timedelta

REGRAS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../app/src/main/assets/regras.json")

# Dias a partir da Pascoa -> tipo no calendario. Carnaval e Cinzas so servem para "A semana" dizer
# "aguarde o aviso do Metrofor"; o gerador da grade nao usa esses dois tipos.
MOVEIS = {-47: "carnaval", -46: "cinzas", -2: "feriado", 60: "feriado"}  # -2 Sexta-feira Santa, 60 Corpus Christi


def pascoa(ano):
    """O domingo de Pascoa do ano (algoritmo de Meeus, calendario gregoriano)."""
    a, b, c = ano % 19, ano // 100, ano % 100
    h = (19 * a + b - b // 4 - (b - (b + 8) // 25 + 1) // 3 + 15) % 30
    l = (32 + 2 * (b % 4) + 2 * (c // 4) - h - c % 4) % 7
    n = h + l - 7 * ((a + 11 * h + 22 * l) // 451) + 114
    return date(ano, n // 31, n % 31 + 1)


def moveis(*anos):
    """{"2027-02-09": "carnaval", ...} dos anos pedidos."""
    return {(pascoa(ano) + timedelta(days=n)).isoformat(): tipo for ano in anos for n, tipo in MOVEIS.items()}


def acrescentar(texto, datas):
    """O texto do regras.json com as [datas] que faltam no fim do "calendario"; as que ja estao la
    ficam como estao (uma corrigida a mao ganha da conta). O resto do arquivo nao muda."""
    calendario = json.loads(texto)["calendario"]
    novas = [f',\n      "{d}": "{t}"' for d, t in sorted(datas.items()) if d not in calendario]
    if not novas:
        return texto
    # O fim do bloco: a ultima entrada antes do "}" que fecha o calendario.
    fim = re.compile(r'"calendario": \{\n(?:      ".*\n)*      ".*"(?=\n  \})').search(texto).end()
    texto = texto[:fim] + "".join(novas) + texto[fim:]
    assert json.loads(texto)["calendario"] == {**datas, **calendario}
    return texto


if __name__ == "__main__":
    ano = date.today().year
    datas = moveis(ano + 1, ano + 2)
    print(json.dumps(datas, indent=2))
    if "--gravar" in sys.argv:
        with open(REGRAS, encoding="utf-8") as fh:
            antes = fh.read()
        depois = acrescentar(antes, datas)
        if depois != antes:
            with open(REGRAS, "w", encoding="utf-8") as fh:
                fh.write(depois)
