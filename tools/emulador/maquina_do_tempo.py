"""
Máquina do tempo: um espelho local que entrega o ramo `dados` como ele estava num momento
do passado, para o app de teste (versão debug) no emulador viver dias passados.

    python3 tools/emulador/maquina_do_tempo.py [porta]      # padrão 8800

- GET /_tempo?t=2026-11-02T06:10:00-03:00 → passa a servir o ramo como estava nessa hora
  (o último commit do ramo `dados` até ela).
- GET /<arquivo> → o arquivo daquele commit (indice.json, gtfs-*.zip, regras.json…).

O regras.json sai com três ajustes, para o teste nunca pedir nada ao Metrofor e mostrar o app
como ele é hoje: "download_grade" › "enderecos" aponta para um endereço local que recusa na
hora, "mostrar_situacao" fica como no regras.json atual (desligado desde 21/12/2026) e o
"calendario" de feriados é o do projeto (só entrou nos dados em 23/12/2026).

No emulador, o app lê o endereço deste espelho de files/debug_mirror.txt
(http://10.0.2.2:8800/), só na versão de teste (ScheduleStore.debugMirror).
Precisa do histórico completo do ramo: git fetch --unshallow origin dados.
"""
import bisect
import hashlib
import http.server
import json
import subprocess
import sys
import urllib.parse
from datetime import datetime

RAIZ = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True, check=True).stdout.strip()
RAMO = "origin/dados"
with open(f"{RAIZ}/app/src/main/assets/regras.json", encoding="utf-8") as _f:
    CALENDARIO = json.load(_f)["calendario"]


def git(*args, texto=True):
    r = subprocess.run(["git", "-C", RAIZ, *args], capture_output=True, check=True)
    return r.stdout.decode() if texto else r.stdout


# Os commits do ramo, do mais antigo ao mais novo: (hora em segundos, hash).
COMMITS = sorted(
    (int(t), h) for t, h in (l.split() for l in git("log", RAMO, "--format=%ct %H").splitlines())
)
HORAS = [t for t, _ in COMMITS]
estado = {"commit": COMMITS[-1][1], "t": None}
cache = {}


def no_commit(caminho):
    chave = (estado["commit"], caminho)
    if chave not in cache:
        try:
            cache[chave] = git("show", f"{estado['commit']}:{caminho}", texto=False)
        except subprocess.CalledProcessError:
            cache[chave] = None
    return cache[chave]


def regras_ajustadas(bruto):
    regras = json.loads(bruto)
    dg = regras.setdefault("download_grade", {})
    dg["enderecos"] = ["https://127.0.0.1:1/gtfs_file"]
    dg["ordem"] = ["github", "metrofor"]
    dg["esperas_seg"] = [0, 0]
    dg["mostrar_situacao"] = False
    regras["calendario"] = CALENDARIO
    return json.dumps(regras, ensure_ascii=False).encode()


class Espelho(http.server.BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def responder(self, codigo, corpo=b"", tipo="application/octet-stream", etag=None):
        self.send_response(codigo)
        self.send_header("Content-Type", tipo)
        self.send_header("Content-Length", str(len(corpo)))
        if etag:
            self.send_header("ETag", etag)
        self.end_headers()
        self.wfile.write(corpo)

    def do_GET(self):
        url = urllib.parse.urlparse(self.path)
        if url.path == "/_tempo":
            t = urllib.parse.parse_qs(url.query)["t"][0]
            seg = int(datetime.fromisoformat(t).timestamp())
            i = bisect.bisect_right(HORAS, seg) - 1
            estado["commit"], estado["t"] = COMMITS[max(i, 0)][1], t
            return self.responder(200, estado["commit"].encode(), "text/plain")
        caminho = url.path.lstrip("/")
        corpo = no_commit(caminho)
        if corpo is None:
            return self.responder(404)
        if caminho == "regras.json":
            corpo = regras_ajustadas(corpo)
            etag = '"' + hashlib.sha256(corpo).hexdigest()[:16] + '"'
            if self.headers.get("If-None-Match") == etag:
                return self.responder(304, etag=etag)
            return self.responder(200, corpo, "application/json", etag)
        self.responder(200, corpo, "application/json" if caminho.endswith(".json") else "application/zip")


if __name__ == "__main__":
    porta = int(sys.argv[1]) if len(sys.argv) > 1 else 8800
    print(f"espelho do passado em http://0.0.0.0:{porta}/ ({len(COMMITS)} commits)", flush=True)
    http.server.ThreadingHTTPServer(("0.0.0.0", porta), Espelho).serve_forever()
