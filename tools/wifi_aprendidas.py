#!/usr/bin/env python3
"""Junta as redes Wi-Fi das estações enviadas pelos celulares (05/12/2026).

No app, o modo viagem aprende as redes METROFOR que a tabela do APK não tem
(data/WifiLearning.kt) e a pessoa pode mandar por e-mail um texto assim:

    --- redes-wifi v1 ---
    versao 1.137
    aparelho 7f3a91c2
    1a2b3c4d | Carlito Benevides
    --- fim ---

Uso:
    python3 tools/wifi_aprendidas.py ENVIO [ENVIO...]   # arquivos .txt/.eml ou pastas
    python3 tools/wifi_aprendidas.py -                   # cola o texto e Ctrl+D
    python3 tools/wifi_aprendidas.py                     # só recalcula e mostra

Cada envio é somado em tools/wifi_envios.json (quem mandou -> rede -> estação; só
códigos e os resumos das redes). "Quem mandou" é o remetente do e-mail, quando o
arquivo é um .eml (cabeçalho From:), guardado só como um resumo (hash), nunca o
endereço; sem cabeçalho, o código do aparelho. Assim apagar os dados do app (que
sorteia outro código de aparelho) e mandar de novo não vale por duas pessoas. Uma
rede vai para o regras.json ("wifi_estacoes", que o app baixa sem versão nova)
quando pelo menos APARELHOS remetentes diferentes mandaram a mesma estação e
nenhuma outra estação teve metade disso ou mais. O app só manda redes que o GPS
confirmou numa estação. Redes que já estão em assets/estacoes-wifi.json ficam de
fora. Depois: conferir o diff, commit e push (o espelho publica o regras.json).
"""

import hashlib
import json
import os
import re
import sys
from collections import Counter, defaultdict

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
REGRAS = os.path.join(RAIZ, "app", "src", "main", "assets", "regras.json")
TABELA = os.path.join(RAIZ, "app", "src", "main", "assets", "estacoes-wifi.json")
ENVIOS = os.path.join(RAIZ, "tools", "wifi_envios.json")

APARELHOS = 5
INICIO = "--- redes-wifi v1 ---"
FIM = "--- fim ---"
CODIGO = re.compile(r"^[0-9a-f]{8}$")
SOBRE = (
    "Redes Wi-Fi do Metrofor aprendidas pelos celulares no modo viagem e confirmadas por "
    f"pelo menos {APARELHOS} aparelhos diferentes (tools/wifi_aprendidas.py). Somadas à tabela "
    "do APK (assets/estacoes-wifi.json); mesma chave: 8 primeiros caracteres do SHA-256 do BSSID."
)


def blocos(texto):
    """Os envios de um texto: (aparelho, {rede: estação}). E-mail citado (> ) também vale."""
    linhas = [re.sub(r"^(>\s*)+", "", l).strip() for l in texto.replace("\r", "").split("\n")]
    achados, atual, aparelho = [], None, None
    for l in linhas:
        if l == INICIO:
            atual, aparelho = {}, None
        elif l == FIM and atual is not None:
            if aparelho and atual:
                achados.append((aparelho, atual))
            atual = None
        elif atual is not None:
            if l.startswith("aparelho "):
                aparelho = l.split(" ", 1)[1].strip()
            elif "|" in l:
                codigo, estacao = (p.strip() for p in l.split("|", 1))
                if CODIGO.match(codigo) and estacao:
                    atual[codigo] = estacao
    return achados


def remetente(texto):
    """Resumo do endereço do cabeçalho From: (e-mail salvo como .eml), ou None."""
    m = re.search(r"^From:.*?([\w.+-]+@[\w-]+(\.[\w-]+)+)", texto, re.M | re.I)
    if not m:
        return None
    return "de-" + hashlib.sha256(m.group(1).lower().encode()).hexdigest()[:12]


def ler_entradas(args):
    if args == ["-"]:
        yield "stdin", sys.stdin.read()
        return
    for caminho in args:
        if os.path.isdir(caminho):
            for nome in sorted(os.listdir(caminho)):
                cheio = os.path.join(caminho, nome)
                if os.path.isfile(cheio):
                    yield cheio, open(cheio, encoding="utf-8", errors="replace").read()
        else:
            yield caminho, open(caminho, encoding="utf-8", errors="replace").read()


def confirmadas(envios, conhecidas):
    """rede -> estação das que têm APARELHOS aparelhos de acordo e nenhuma dúvida forte."""
    votos = defaultdict(Counter)
    for redes in envios.values():
        for codigo, estacao in redes.items():
            votos[codigo][estacao] += 1
    saida = {}
    for codigo, contagem in votos.items():
        if codigo in conhecidas:
            continue
        (estacao, n), *resto = contagem.most_common()
        segunda = resto[0][1] if resto else 0
        if n >= APARELHOS and segunda * 2 < n:
            saida[codigo] = estacao
    return saida, votos


def fim_do_objeto(texto, inicio):
    """Índice logo depois do } que fecha o { em texto[inicio] (sem contar chaves em strings)."""
    nivel, em_string, escape = 0, False, False
    for i in range(inicio, len(texto)):
        c = texto[i]
        if em_string:
            if escape:
                escape = False
            elif c == "\\":
                escape = True
            elif c == '"':
                em_string = False
        elif c == '"':
            em_string = True
        elif c == "{":
            nivel += 1
        elif c == "}":
            nivel -= 1
            if nivel == 0:
                return i + 1
    raise ValueError("objeto sem fim")


def gravar_regras(redes):
    texto = open(REGRAS, encoding="utf-8").read()
    regras = json.loads(texto)
    por_estacao = defaultdict(list)
    for codigo, estacao in redes.items():
        por_estacao[estacao].append(codigo)
    partes = [f'    "_sobre": {json.dumps(SOBRE, ensure_ascii=False)}']
    for estacao in sorted(por_estacao):
        partes.append(f"    {json.dumps(estacao, ensure_ascii=False)}: {json.dumps(sorted(por_estacao[estacao]))}")
    bloco = "{\n" + ",\n".join(partes) + "\n  }"
    chave = '"wifi_estacoes": '
    if chave in texto:
        inicio = texto.index(chave) + len(chave)
        novo = texto[:inicio] + bloco + texto[fim_do_objeto(texto, inicio):]
    else:
        fim = texto.rstrip().rindex("}")
        novo = texto[:fim].rstrip() + ",\n\n  " + chave + bloco + "\n}\n"
    depois = json.loads(novo)
    # Não grava arquivo que mude outra seção além de "wifi_estacoes".
    assert {k: v for k, v in depois.items() if k != "wifi_estacoes"} == \
        {k: v for k, v in regras.items() if k != "wifi_estacoes"}
    if novo != texto:
        open(REGRAS, "w", encoding="utf-8").write(novo)
        return True
    return False


def main():
    envios = json.load(open(ENVIOS, encoding="utf-8")) if os.path.exists(ENVIOS) else {}
    novos = 0
    for origem, texto in ler_entradas(sys.argv[1:]):
        achados = blocos(texto)
        if not achados:
            print(f"(sem bloco de redes) {origem}")
        quem_mandou = remetente(texto)
        for aparelho, redes in achados:
            chave = quem_mandou or aparelho
            antes = envios.get(chave, {})
            envios[chave] = {**antes, **redes}
            novos += len(set(redes) - set(antes))
            print(f"{origem}: {'remetente ' + chave if quem_mandou else 'aparelho ' + aparelho}, {len(redes)} redes")
    if novos or not os.path.exists(ENVIOS):
        with open(ENVIOS, "w", encoding="utf-8") as fh:
            json.dump(envios, fh, ensure_ascii=False, indent=1, sort_keys=True)
            fh.write("\n")

    tabela = json.load(open(TABELA, encoding="utf-8"))["estacoes"]
    conhecidas = {c for lista in tabela.values() for c in lista}
    redes, votos = confirmadas(envios, conhecidas)
    print(f"\n{len(envios)} remetentes, {len(votos)} redes enviadas, {len(redes)} confirmadas "
          f"({APARELHOS}+ remetentes de acordo).")
    for codigo, contagem in sorted(votos.items(), key=lambda kv: -sum(kv[1].values())):
        if codigo in conhecidas:
            continue
        marca = "OK " if codigo in redes else "   "
        print(f"  {marca}{codigo}  " + ", ".join(f"{e} ({n})" for e, n in contagem.most_common()))
    if gravar_regras(redes):
        print("\nregras.json atualizado: confira o diff, commit e push.")
    else:
        print("\nregras.json sem mudança.")


if __name__ == "__main__":
    main()
