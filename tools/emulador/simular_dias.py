"""
Simula uma pessoa usando o app todo dia, num período do passado, no emulador ligado.

    python3 tools/emulador/maquina_do_tempo.py &           # o espelho do passado
    python3 tools/emulador/simular_dias.py 2026-10-21 2026-12-25 prints/simulacao

Para cada dia e cada horário de [MOMENTOS]: põe o espelho e o relógio do emulador naquela
hora, abre o app (que baixa do espelho como faria naquele dia, guardando o que já tinha de
antes, como um celular de verdade), e guarda a tela inicial e a de uma estação de cada linha:
o texto (textos.jsonl) e a imagem (JPEG). A análise é à parte (analisar_simulacao.py).

Precisa: versão de teste instalada, adb root, a pessoa no ponto de [GPS].
No fim, o relógio volta ao automático.
"""
import json
import os
import subprocess
import sys
import time
import urllib.request
import xml.etree.ElementTree as ET
from datetime import date, timedelta
from io import BytesIO

from PIL import Image

ADB = os.path.expanduser("~/Android/Sdk/platform-tools/adb")
PACOTE = "io.github.giova.metroceara"
ESPELHO = "http://127.0.0.1:8800"
MOMENTOS = ["06:10", "12:30", "22:40"]
GPS = (-38.5638658, -3.7757912)  # Parangaba: Linha Sul e Nordeste na tela inicial
# (nome, stop_id, route_id): uma estação de cada linha.
ESTACOES = [
    ("sul-parangaba", "5", "1"),
    ("nordeste-parangaba", "31", "3"),
    ("oeste-caucaia", "42", "2"),
    ("aeroporto", "65", "7"),
    ("sobral-norte-grendene", "54", "4"),
    ("sobral-sul-sumare", "64", "5"),
    ("cariri-juazeiro", "51", "6"),
]


def adb(*args, binario=False):
    r = subprocess.run([ADB, *args], capture_output=True)
    return r.stdout if binario else r.stdout.decode(errors="replace")


def textos():
    adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
    xml = adb("exec-out", "cat", "/sdcard/u.xml")
    try:
        raiz = ET.fromstring(xml[xml.index("<?xml"):])
    except (ValueError, ET.ParseError):
        return []
    return [n.get("text") for n in raiz.iter("node") if n.get("text")]


def foto(caminho):
    png = adb("exec-out", "screencap", "-p", binario=True)
    try:
        im = Image.open(BytesIO(png)).convert("RGB")
        im.thumbnail((540, 1200))
        im.save(caminho, quality=70)
    except Exception:
        pass


def preparar():
    adb("root")
    time.sleep(2)
    adb("shell", "settings", "put", "global", "auto_time", "0")
    adb("shell", "am", "force-stop", PACOTE)
    # Um celular "novo" no começo do período: sem grade baixada nem regras guardadas.
    for f in ("no_backup/schedules", "files/regras.json"):
        adb("shell", "run-as", PACOTE, "rm", "-rf", f)
    adb("shell", f"run-as {PACOTE} sh -c 'echo http://10.0.2.2:8800/ > files/debug_mirror.txt'")
    adb("shell", f"run-as {PACOTE} sh -c 'echo \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\"?><map></map>\" > shared_prefs/metrofor_schedules.xml'")
    adb("emu", "geo", "fix", str(GPS[0]), str(GPS[1]))


def momento(dia, hora, pasta, saida):
    t = f"{dia.isoformat()}T{hora}:00-03:00"
    commit = urllib.request.urlopen(f"{ESPELHO}/_tempo?t={t}").read().decode()
    hh, mm = hora.split(":")
    adb("shell", "date", f"{dia.month:02d}{dia.day:02d}{hh}{mm}{dia.year}.00")
    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-n", f"{PACOTE}/.MainActivity")
    adb("emu", "geo", "fix", str(GPS[0]), str(GPS[1]))
    time.sleep(14)
    nome = hora.replace(":", "")
    telas = [("inicio", None, None)] + ESTACOES
    for tela, stop, route in telas:
        if stop:
            adb("shell", "am", "start", "-n", f"{PACOTE}/.MainActivity",
                "--es", "widget_stop", stop, "--es", "widget_route", route)
            time.sleep(3)
        registro = {"dia": dia.isoformat(), "hora": hora, "tela": tela, "commit": commit[:10],
                    "relogio": adb("shell", "date", "+%Y-%m-%dT%H:%M").strip(), "textos": textos()}
        saida.write(json.dumps(registro, ensure_ascii=False) + "\n")
        saida.flush()
        foto(os.path.join(pasta, f"{nome}-{tela}.jpg"))
        if stop:
            adb("shell", "input", "keyevent", "4")
            time.sleep(1)


def main():
    inicio, fim, destino = date.fromisoformat(sys.argv[1]), date.fromisoformat(sys.argv[2]), sys.argv[3]
    os.makedirs(destino, exist_ok=True)
    preparar()
    try:
        with open(os.path.join(destino, "textos.jsonl"), "a", encoding="utf-8") as saida:
            dia = inicio
            while dia <= fim:
                pasta = os.path.join(destino, dia.isoformat())
                os.makedirs(pasta, exist_ok=True)
                for hora in MOMENTOS:
                    momento(dia, hora, pasta, saida)
                print(dia.isoformat(), "ok", flush=True)
                dia += timedelta(days=1)
    finally:
        adb("shell", "settings", "put", "global", "auto_time", "1")


if __name__ == "__main__":
    main()
