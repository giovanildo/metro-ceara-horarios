"""
Simula uma pessoa usando o app todo dia, num período do passado, no emulador ligado.

    python3 tools/emulador/maquina_do_tempo.py &           # o espelho do passado
    python3 tools/emulador/simular_dias.py 2026-10-21 2026-12-25 prints/simulacao

Para cada dia e cada horário de [MOMENTOS]: põe o espelho e o relógio do emulador naquela
hora, abre o app (que baixa do espelho como faria naquele dia, guardando o que já tinha de
antes, como um celular de verdade), e guarda a tela inicial e a de uma estação de cada linha:
o texto (textos.jsonl) e a imagem (JPEG). A análise é à parte (analisar_simulacao.py).

Nos dias sem metrô (domingo, Natal), guarda também "A semana" com cada dia aberto e a tela
inicial de quem está no Cariri e em Sobral.

Para dividir o período entre vários emuladores (um espelho por emulador, em portas diferentes):
    SIM_SERIAL=emulator-5556 SIM_PORTA=8802 SIM_AQUECER=7 python3 tools/emulador/simular_dias.py …
SIM_AQUECER: dias antes do começo em que o app só é aberto uma vez, sem guardar telas, para
chegar ao período com as grades que um celular em uso teria.

Precisa: versão de teste instalada, adb root, a pessoa no ponto de [GPS].
No fim, o relógio volta ao automático.
"""
import json
import os
import re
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
PORTA = os.environ.get("SIM_PORTA", "8800")
ESPELHO = f"http://127.0.0.1:{PORTA}"
SERIAL = ["-s", os.environ["SIM_SERIAL"]] if os.environ.get("SIM_SERIAL") else []
AQUECER = int(os.environ.get("SIM_AQUECER", "0"))
MOMENTOS = ["06:10", "12:30", "22:40"]
GPS = (-38.5638658, -3.7757912)  # Parangaba: Linha Sul e Nordeste na tela inicial
# Outras cidades, só nos dias sem metrô.
OUTRAS = [("inicio-cariri", (-39.3153, -7.2131)), ("inicio-sobral", (-40.3497, -3.6861))]
SEM_METRO = "Hoje não tem metrô nem VLT"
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
    r = subprocess.run([ADB, *SERIAL, *args], capture_output=True)
    return r.stdout if binario else r.stdout.decode(errors="replace")


def nos():
    """Os textos da tela, cada um com o meio dele: [(texto, x, y)]."""
    adb("shell", "rm", "-f", "/sdcard/u.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
    xml = adb("exec-out", "cat", "/sdcard/u.xml")
    try:
        raiz = ET.fromstring(xml[xml.index("<?xml"):])
    except (ValueError, ET.ParseError):
        return []
    achados = []
    for n in raiz.iter("node"):
        if n.get("text"):
            x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", n.get("bounds")))
            achados.append((n.get("text"), (x1 + x2) // 2, (y1 + y2) // 2))
    return achados


def textos():
    return [t for t, _, _ in nos()]


def tocar(texto):
    """Toca no texto, se estiver na tela."""
    for t, x, y in nos():
        if t == texto:
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(2)
            return True
    return False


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
    # Emulador recém-ligado para na tela de bloqueio, e a tela apaga quando o relógio pula.
    adb("shell", "locksettings", "set-disabled", "true")
    adb("shell", "svc", "power", "stayon", "true")
    adb("shell", "settings", "put", "system", "screen_off_timeout", "2147483647")
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    # Fecha a estação que uma rodada anterior tenha deixado aberta.
    adb("shell", "am", "start", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    for _ in range(3):
        if "Início" in textos():
            break
        adb("shell", "input", "keyevent", "4")
        time.sleep(1)
    adb("shell", "am", "force-stop", PACOTE)
    # Um celular "novo" no começo do período: sem grade baixada nem regras guardadas.
    for f in ("no_backup/schedules", "files/regras.json"):
        adb("shell", "run-as", PACOTE, "rm", "-rf", f)
    adb("shell", f"run-as {PACOTE} sh -c 'echo http://10.0.2.2:{PORTA}/ > files/debug_mirror.txt'")
    adb("shell", f"run-as {PACOTE} sh -c 'echo \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\"?><map></map>\" > shared_prefs/metrofor_schedules.xml'")
    adb("emu", "geo", "fix", str(GPS[0]), str(GPS[1]))


def abrir(gps=GPS):
    adb("shell", "am", "force-stop", PACOTE)
    adb("emu", "geo", "fix", str(gps[0]), str(gps[1]))
    adb("shell", "am", "start", "-n", f"{PACOTE}/.MainActivity")
    adb("emu", "geo", "fix", str(gps[0]), str(gps[1]))
    time.sleep(14)


def viajar(dia, hora):
    """Põe o espelho e o relógio naquela hora. Devolve o commit do ramo."""
    t = f"{dia.isoformat()}T{hora}:00-03:00"
    commit = urllib.request.urlopen(f"{ESPELHO}/_tempo?t={t}").read().decode()
    hh, mm = hora.split(":")
    adb("shell", "date", f"{dia.month:02d}{dia.day:02d}{hh}{mm}{dia.year}.00")
    return commit


def momento(dia, hora, pasta, saida):
    commit = viajar(dia, hora)
    abrir()
    nome = hora.replace(":", "")

    def guardar(tela):
        t = textos()
        relogio = adb("shell", "date", "+%Y-%m-%dT%H:%M").strip()
        # O relógio automático voltando sozinho faria o app mostrar outro dia sem ninguém notar.
        if not relogio.startswith(dia.isoformat()):
            raise SystemExit(f"o relógio do emulador saiu do dia: {relogio} em vez de {dia}")
        registro = {"dia": dia.isoformat(), "hora": hora, "tela": tela, "commit": commit[:10],
                    "relogio": relogio, "textos": t}
        saida.write(json.dumps(registro, ensure_ascii=False) + "\n")
        saida.flush()
        foto(os.path.join(pasta, f"{nome}-{tela}.jpg"))
        return t

    inicio = guardar("inicio")
    if SEM_METRO in inicio and hora == "12:30":
        semana(dia, guardar)
        for tela, gps in OUTRAS:
            abrir(gps)
            guardar(tela)
        abrir()
    for tela, stop, route in ESTACOES:
        adb("shell", "am", "start", "-n", f"{PACOTE}/.MainActivity",
            "--es", "widget_stop", stop, "--es", "widget_route", route)
        time.sleep(3)
        guardar(tela)
        adb("shell", "input", "keyevent", "4")
        time.sleep(1)


def semana(dia, guardar):
    """"A semana" com todas as linhas e cada dia aberto, um de cada vez."""
    if not tocar("Todas as linhas ›"):
        return
    fechada = guardar("semana")
    for n in range(1, 8):
        d = dia + timedelta(days=n)
        curta = f"{d.day}/{d.month}"
        if curta in fechada and tocar(curta):
            guardar(f"semana-{d.isoformat()}")
            tocar(curta)
    adb("shell", "input", "keyevent", "4")
    time.sleep(1)


def main():
    inicio, fim, destino = date.fromisoformat(sys.argv[1]), date.fromisoformat(sys.argv[2]), sys.argv[3]
    os.makedirs(destino, exist_ok=True)
    preparar()
    for n in range(AQUECER, 0, -1):
        viajar(inicio - timedelta(days=n), "12:30")
        abrir()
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
