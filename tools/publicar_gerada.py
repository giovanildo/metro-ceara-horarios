#!/usr/bin/env python3
"""Etapa 2 do gerador (23/12/2026): publica a grade montada quando nao ha grade real do dia.

Uso (na tarefa dados-web.yml, depois do build_web_data.py):
    python3 tools/publicar_gerada.py <pasta do ramo dados> <pasta do ramo arquivo>

So publica se regras.json > gerador > publicar for true e se o dia ainda nao tem grade real (do
Metrofor ou copia manual): a real sempre ganha. Monta o zip no formato do Metrofor (os arquivos
fixos vem da ultima grade real publicada) e roda o build_web_data.py com ele, marcado como gerado
(GRADE_GERADA): o indice.json leva "gerada": true, e nada entra no registro de mudancas.
Dia sem operacao (domingo comum, Natal, Ano-Novo) nao publica nada: o aviso ja diz.
Saida 0 = nada a fazer ou publicado; "publicada=1" vai para $GITHUB_OUTPUT quando publicou.
"""
import hashlib
import json
import os
import subprocess
import sys
import tempfile
from datetime import datetime, timedelta, timezone

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gerador  # noqa: E402

FORTALEZA = timezone(timedelta(hours=-3))
TIPO_DO_INDICE = {5: "sabado", 6: "domingo"}


def ler_json(caminho, padrao=None):
    try:
        with open(caminho, encoding="utf-8") as fh:
            return json.load(fh)
    except (OSError, ValueError):
        return padrao


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    out, arq = sys.argv[1], sys.argv[2]
    regras = ler_json(os.path.join(out, "regras.json"), {})
    cfg = regras.get("gerador") or {}
    if not cfg.get("ligado", True) or not cfg.get("publicar"):
        print("publicação da grade montada desligada (regras.json > gerador > publicar)")
        return
    planos = ler_json(os.path.join(arq, "planos.json"))
    if not planos:
        print("sem planos.json no ramo arquivo: nada publicado")
        return
    # DADOS_AGORA (só em teste): simula a data e a hora, como no build_web_data.py.
    agora = datetime.fromisoformat(os.environ["DADOS_AGORA"]) if os.environ.get("DADOS_AGORA") else datetime.now(FORTALEZA)
    hoje = gerador.hoje_fortaleza(agora)
    indice = ler_json(os.path.join(out, "indice.json"), {"tipos": {}})
    tipo_idx = TIPO_DO_INDICE.get(hoje.weekday(), "dia-util")
    info = (indice.get("tipos") or {}).get(tipo_idx) or {}
    if info.get("data") == hoje.isoformat() and not info.get("gerada"):
        print("o dia já tem grade real: a montada não entra")
        return
    g, exp = gerador.gerar(planos, regras, hoje)
    if not g:
        print(f"{hoje:%d/%m}: {exp['motivo']} — nada a publicar")
        return
    chave = hashlib.sha1(json.dumps([gerador.compactar(g), exp.get("horas"), exp.get("paradas")],
                                    sort_keys=True, ensure_ascii=False).encode()).hexdigest()[:12]
    if info.get("data") == hoje.isoformat() and info.get("gerada_chave") == chave:
        print("grade montada de hoje já publicada, sem mudança")
        return
    # Os arquivos fixos (agencia, linhas, estacoes, calendario) vem da ultima grade real publicada.
    modelo_info = info if info.get("gtfs") else (indice.get("tipos") or {}).get("dia-util") or {}
    with open(os.path.join(out, modelo_info["gtfs"]), "rb") as fh:
        modelo = fh.read()
    bruto = gerador.gtfs_zip(g, modelo)
    with tempfile.NamedTemporaryFile(suffix=".zip", delete=False) as tmp:
        tmp.write(bruto)
    env = {**os.environ, "GRADE_GERADA": chave}
    r = subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), "build_web_data.py"),
                        out, tmp.name], env=env)
    os.unlink(tmp.name)
    if r.returncode not in (0, 76):
        sys.exit(r.returncode)
    print(f"::notice title=Grade montada::{hoje:%d/%m} publicada pelo gerador ({exp['tipo']}: {exp.get('como')}; "
          f"{exp.get('viagens')} viagens)")
    saida = os.environ.get("GITHUB_OUTPUT")
    if saida:
        with open(saida, "a", encoding="utf-8") as fh:
            fh.write("publicada=1\n")


if __name__ == "__main__":
    main()
