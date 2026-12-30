#!/usr/bin/env python3
"""Gera o site (o guia das estações e linhas) em docs/, a partir dos mesmos dados
do app e da lite: app/src/main/assets/regras.json e a grade do Metrofor publicada
no ramo "dados" (tools/build_web_data.py).

Uso:
    python3 tools/site.py               # baixa a grade do ramo dados (raw.githubusercontent)
    python3 tools/site.py PASTA         # usa indice.json e horarios-*.json de uma pasta local

Gera (e só mexe nestes caminhos; a lite em docs/horarios/ fica intocada):
    docs/estacoes/index.html            todas as estações, por cidade e linha
    docs/estacoes/<estacao>/index.html  uma página por estação
    docs/linhas/index.html              todas as linhas
    docs/linhas/<linha>/index.html      uma página por linha
    docs/perguntas-frequentes/index.html  as dúvidas comuns, respondidas com os mesmos dados
    docs/passeio/index.html             o passeio pelo site (PASSEIO), no desenho do trilho
    docs/conheca-o-app/index.html       o que o app faz além do horário (RECURSOS_APP)
    docs/mulheres/index.html            Super NINA e vagão feminino (tools/site_nina.json)
    docs/site/passeio.js                a faixa "3 de 8" do passeio, gerada a partir do PASSEIO
    docs/sitemap.xml                    reescrito com as páginas fixas e as geradas
    docs/index.html                     só os trechos <!--gerado:...--> (mapas, busca, números);
                                        o resto da página principal é feito à mão

O que é fixo (endereço, acessibilidade, lugares perto, primeiro e último horário,
intervalo) vai no HTML, para o Google ler. O "agora" (próximas partidas de hoje)
a página busca sozinha no navegador, como a lite (docs/site/agora.js). Por isso
basta gerar de novo quando mudar regras.json ou a grade comum de dia útil/sábado,
não todo dia. A tarefa .github/workflows/site.yml faz isso sozinha.
"""
import html
import json
import os
import re
import statistics
import subprocess
import sys
import unicodedata
import urllib.request
from collections import defaultdict
from datetime import datetime, timedelta, timezone

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DOCS = os.path.join(RAIZ, "docs")
REGRAS = os.path.join(RAIZ, "app", "src", "main", "assets", "regras.json")
FOTOS = os.path.join(RAIZ, "tools", "site_fotos.json")
HISTORIA = os.path.join(RAIZ, "tools", "site_historia.json")
VIDEOS = os.path.join(RAIZ, "tools", "site_videos.json")
LITERATURA = os.path.join(RAIZ, "tools", "site_literatura.json")
NOMES_ESTACOES = os.path.join(RAIZ, "tools", "site_nomes.json")
TURISMO = os.path.join(RAIZ, "tools", "site_turismo.json")
NINA = os.path.join(RAIZ, "tools", "site_nina.json")
CHANGELOGS = os.path.join(RAIZ, "fastlane", "metadata", "android", "pt-BR", "changelogs")
FOTOS_NO_TOPO = 4  # as outras fotos da estação ficam no fim da página e só carregam ao rolar
RAW = "https://raw.githubusercontent.com/giovanildo/metro-ceara-horarios/dados/"
SITE = "https://metrocearahorarios.com.br/"
FORTALEZA = timezone(timedelta(hours=-3))

# Páginas fixas que continuam no sitemap (feitas à mão).
FIXAS = ["", "horarios/", "privacidade.html"]

# Nomes como o GTFS escreve -> como a placa da estação escreve.
NOMES = {
    "Expedicionarios": "Expedicionários",
    "Alto da Brasilia": "Alto da Brasília",
    "Antonio Vieira": "Antônio Vieira",
    # Renomeada pela Lei estadual 19.272/2025; o GTFS do Metrofor ainda traz o nome antigo (o mesmo no app e na lite).
    "Jereissati": "Francisco Alves Marinho",
}
# Nome oficial -> nome antigo, para a faixa ("Antiga Jereissati"), a busca e a página antiga (redireciona).
ANTIGOS = {"Francisco Alves Marinho": "Jereissati"}

# Linha (route_id do GTFS) -> cidade/sistema. A Linha Sul e a Oeste passam por
# Maracanaú, Pacatuba e Caucaia, mas o sistema é o de Fortaleza.
SISTEMA = {"1": "Fortaleza", "2": "Fortaleza", "3": "Fortaleza", "7": "Fortaleza",
           "4": "Sobral", "5": "Sobral", "6": "Cariri"}
ORDEM_SISTEMAS = ["Fortaleza", "Cariri", "Sobral"]

LUGAR_TIPO = {
    "onibus": ("🚌", "Terminais e rodoviárias"), "aviao": ("✈️", "Aeroporto"),
    "hospital": ("🏥", "Saúde"), "universidade": ("🎓", "Universidades e faculdades"),
    "escola": ("🏫", "Escolas"), "shopping": ("🛍️", "Shoppings"), "mercado": ("🧺", "Mercados e feiras"),
    "teatro": ("🎭", "Teatros e cinemas"), "museu": ("🏛️", "Museus"), "cultura": ("🎨", "Cultura"),
    "igreja": ("⛪", "Igrejas"), "praca": ("🌳", "Praças"), "parque": ("🌳", "Parques e lagoas"),
    "praia": ("🏖️", "Praias"), "estadio": ("🏟️", "Estádios e esportes"),
    "governo": ("🏢", "Órgãos públicos"), "justica": ("⚖️", "Justiça"),
}
PERTO_M = 1000           # como a lite: em "Perto desta estação", só caminhada curta
METROS_POR_MINUTO = 75   # como a lite e o app
WHATSAPP = "https://wa.me/5585997619295?text="

# Notícia do Metrofor de 09/12/2026 sobre o acolhimento das equipes (linhas Sul, Oeste e Nordeste).
# Vale só para Fortaleza e região: a reportagem não fala de Sobral nem do Cariri.
NOTICIA_ACOLHIMENTO = ("https://www.ce.gov.br/metrofor/2026/12/09/empatia-no-transporte-publico-melhora-rotina-de-passageiros-e-salva-vidas/",
                       "Metrofor, 09/12/2026: empatia no transporte público")


def fonte_acolhimento():
    link, texto = NOTICIA_ACOLHIMENTO
    return f'<span class="dica">Fonte: <a href="{link}" target="_blank" rel="noopener">{texto}</a></span>'


def ajuda_funcionario(veic="o metrô ou o VLT", onde=""):
    return ("<p><strong>Precisa de ajuda para embarcar?</strong> " + (onde + "procure" if onde else "Procure") + " um funcionário na entrada da estação. "
            f"Ele acompanha você até o elevador, espera {veic} junto e avisa a equipe para ajudar no desembarque. "
            "Lá dentro, os agentes pedem que liberem o assento preferencial. ")


# ---------- utilidades

def esc(s):
    return html.escape(str(s), quote=True)


def slug(texto):
    s = unicodedata.normalize("NFD", texto)
    s = "".join(c for c in s if unicodedata.category(c) != "Mn").lower()
    return re.sub(r"[^a-z0-9]+", "-", s).strip("-")


def simples(s):
    return re.sub(r"[^a-z0-9]", "", slug(s))


def hora(m):
    m %= 24 * 60
    return f"{m // 60:02d}:{m % 60:02d}"


def nome_estacao(nome_gtfs):
    nome = re.sub(r"\s+-\s+(AE|NE)$", "", nome_gtfs, flags=re.I)
    return NOMES.get(nome, nome)


def nome_linha(nome):
    return nome.replace(" - ", " · ")


def da(linha):
    return "do" if linha["nome"].startswith("VLT") else "da"


def para_a(linha):
    return "o" if linha["nome"].startswith("VLT") else "a"


def veiculo(linha_nome):
    return "metrô" if linha_nome.strip().lower() == "linha sul" else "VLT"


def carregar_json(nome, pasta):
    if pasta:
        with open(os.path.join(pasta, nome), encoding="utf-8") as fh:
            return json.load(fh)
    req = urllib.request.Request(RAW + nome, headers={"User-Agent": "metro-ceara-horarios/site"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.loads(r.read().decode("utf-8"))


GERADO = re.compile(r"Página gerada em \d{2}/\d{2}/\d{4}\.")


def escrever(caminho, texto):
    """Página em que só a data de geração mudaria fica como está: o site só muda com conteúdo novo."""
    if os.path.exists(caminho):
        with open(caminho, encoding="utf-8") as fh:
            if GERADO.sub("", fh.read()) == GERADO.sub("", texto):
                return
    os.makedirs(os.path.dirname(caminho), exist_ok=True)
    with open(caminho, "w", encoding="utf-8") as fh:
        fh.write(texto)


# ---------- os dados

class Dados:
    def __init__(self, regras, util, sabado):
        self.regras = regras
        self.util = util
        self.sabado = sabado
        self.cores = {k: v for k, v in regras.get("cores", {}).items() if not k.startswith("_")}
        self.linhas = util["linhas"]
        self._estacoes()
        self.fotos = {}  # tools/site_fotos.json, do tools/site_fotos.py (Wikimedia Commons)
        if os.path.exists(FOTOS):
            with open(FOTOS, encoding="utf-8") as fh:
                self.fotos = json.load(fh)
            # As fotos do Commons seguem na pasta do nome antigo (a categoria lá ainda é "Estação Jereissati").
            for novo, antigo in ANTIGOS.items():
                if slug(antigo) in self.fotos and slug(novo) not in self.fotos:
                    self.fotos[slug(novo)] = self.fotos[slug(antigo)]
        self.videos = []  # tools/site_videos.json: vídeos públicos do YouTube, escolhidos à mão
        if os.path.exists(VIDEOS):
            with open(VIDEOS, encoding="utf-8") as fh:
                self.videos = json.load(fh).get("videos", [])
        self.literatura, self.leitura = [], []  # tools/site_literatura.json: trechos conferidos no texto original
        self.artes, self.quem_da_nome = [], {}
        self.turismo = {}  # tools/site_turismo.json: guia para quem visita e a Linha Leste
        if os.path.exists(TURISMO):
            with open(TURISMO, encoding="utf-8") as fh:
                self.turismo = json.load(fh)
        self.nina = {}  # tools/site_nina.json: Super NINA e vagão feminino, cada frase com a sua fonte
        if os.path.exists(NINA):
            with open(NINA, encoding="utf-8") as fh:
                self.nina = json.load(fh)
        self.nomes = {}  # tools/site_nomes.json: por que cada estação tem esse nome (só o que tem fonte)
        if os.path.exists(NOMES_ESTACOES):
            with open(NOMES_ESTACOES, encoding="utf-8") as fh:
                self.nomes = json.load(fh).get("estacoes", {})
        if os.path.exists(LITERATURA):
            with open(LITERATURA, encoding="utf-8") as fh:
                lit = json.load(fh)
            self.literatura, self.leitura = lit.get("obras", []), lit.get("leitura_no_metrofor", [])
            self.artes = lit.get("artes", [])
            self.quem_da_nome = {q["estacao"]: q for q in lit.get("quem_da_nome", [])}

    def cor(self, linha, escuro=False):
        c = self.cores.get(linha["nome"])
        return "#" + (c["escuro" if escuro else "claro"] if c else linha["cor"])

    def info(self, stop_id, nome_gtfs):
        """regras.json "estacoes": o nome tem de bater (igual à lite)."""
        e = self.regras.get("estacoes", {}).get(stop_id)
        return e if e and simples(e["nome"]) == simples(nome_gtfs) else {}

    def _estacoes(self):
        g = self.util
        # As integrações na mesma estação (Parangaba, Expedicionários) viram uma página só.
        junto = {}
        for i in g.get("integracoes", []):
            if i["obs"].lower().startswith(("mesma", "passarela")):
                junto[i["b"]] = i["a"]
        grupos = defaultdict(lambda: {"stops": [], "linhas": []})
        for linha in self.linhas:
            maior = max(linha["sentidos"], key=lambda s: len(s["estacoes"]))
            for stop in maior["estacoes"]:
                chave = junto.get(stop, stop)
                grupo = grupos[chave]
                if stop not in grupo["stops"]:
                    grupo["stops"].append(stop)
                grupo["linhas"].append((linha, stop))
        # Slug: o nome; se dois sistemas têm o mesmo (Padre Cícero), o de fora de Fortaleza leva a cidade.
        por_nome = defaultdict(list)
        for chave, grupo in grupos.items():
            nome = nome_estacao(g["estacoes"][chave]["nome"])
            sistema = SISTEMA.get(grupo["linhas"][0][0]["id"], "Fortaleza")
            grupo.update(chave=chave, nome=nome, sistema=sistema)
            por_nome[slug(nome)].append(grupo)
        for s, lista in por_nome.items():
            for grupo in lista:
                grupo["slug"] = s if len(lista) == 1 or grupo["sistema"] == "Fortaleza" else f"{s}-{slug(grupo['sistema'])}"
        for grupo in grupos.values():
            info = {}
            for stop in grupo["stops"]:
                i = self.info(stop, g["estacoes"][stop]["nome"])
                info = {**i, **{k: v for k, v in info.items() if v}}
            grupo["info"] = info
            e = g["estacoes"][grupo["chave"]]
            grupo["posicao"] = info.get("posicao") or [e["lat"], e["lon"]]
        self.estacoes = list(grupos.values())
        self.por_stop = {stop: grupo for grupo in self.estacoes for stop in grupo["stops"]}

    def estacoes_da_linha(self, linha):
        maior = max(linha["sentidos"], key=lambda s: len(s["estacoes"]))
        # Na ordem do sentido 0 (o da esquerda nas abas do app), quando ele é o maior.
        s0 = next((s for s in linha["sentidos"] if s["id"] == 0), maior)
        return s0["estacoes"] if len(s0["estacoes"]) == len(maior["estacoes"]) else maior["estacoes"]

    @staticmethod
    def partidas(grade, linha_id, sentido_id, stop):
        linha = next((l for l in grade["linhas"] if l["id"] == linha_id), None)
        sentido = linha and next((s for s in linha["sentidos"] if s["id"] == sentido_id), None)
        if not sentido or stop not in sentido["estacoes"]:
            return []
        pos = sentido["estacoes"].index(stop)
        return sorted(v[pos] for v in sentido["viagens"] if v[pos] is not None)

    def sentidos_de_partida(self, linha, stop):
        lista = [s for s in linha["sentidos"] if stop in s["estacoes"] and s["estacoes"].index(stop) < len(s["estacoes"]) - 1]
        return sorted(lista, key=lambda s: s["id"])

    def lugares_perto(self, grupo):
        nomes = {simples(grupo["nome"])} | {simples(nome_estacao(self.util["estacoes"][s]["nome"])) for s in grupo["stops"]}
        lista = [l for l in self.regras.get("lugares", {}).get("lista", [])
                 if l.get("estacao") and l.get("a_pe_m") is not None and l["a_pe_m"] <= PERTO_M
                 and simples(nome_estacao(l["estacao"])) in nomes]
        return sorted(lista, key=lambda l: l["a_pe_m"])

    def stop_pelo_nome(self, nome):
        return next((sid for sid, e in self.util["estacoes"].items() if simples(e["nome"]) == simples(nome)), None)

    def linha_do_stop(self, sid):
        return next(l for l in self.linhas if any(sid in s["estacoes"] for s in l["sentidos"]))

    def passagem(self, linha):
        for k, v in self.regras.get("passagem", {}).items():
            if not k.startswith("_") and k.strip().lower() == linha["nome"].strip().lower():
                return v
        # Sem preço publicado (VLT Aeroporto): a integração pode dizer que está gratuita.
        for i in self.regras.get("integracoes", []):
            for chave in ("motivo_a_para_b", "motivo_b_para_a"):
                motivo = i.get(chave, "")
                if linha["nome"].lower() in motivo.lower() and "gratuit" in motivo.lower():
                    return "Gratuito, " + re.sub(r"^.*?gratuit[oa]\s*", "", motivo, flags=re.I)
        return None


def intervalo(partidas, de, ate):
    """O intervalo típico (mediana) entre partidas nessa faixa de horário, em minutos."""
    p = [m for m in partidas if de * 60 <= m < ate * 60]
    gaps = [b - a for a, b in zip(p, p[1:]) if b > a]
    return round(statistics.median(gaps)) if len(gaps) >= 2 else None


def texto_intervalo(partidas):
    pico = intervalo(partidas, 6, 8) or intervalo(partidas, 16, 19)
    fora = intervalo(partidas, 9, 16)
    if pico and fora and abs(pico - fora) >= 3:
        return f"a cada ~{pico} min no pico, ~{fora} min no resto do dia"
    um = fora or pico
    return f"a cada ~{um} min" if um else None


# ---------- moldura das páginas

CABECA = """<!doctype html>
<html lang="pt-BR">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>{titulo}</title>
<meta name="description" content="{descricao}">
<link rel="canonical" href="{url}">
<link rel="icon" type="image/png" href="{raiz}img/icon.png">
<meta name="theme-color" content="{tema}">
<meta property="og:type" content="website">
<meta property="og:locale" content="pt_BR">
<meta property="og:site_name" content="Metrô Ceará">
<meta property="og:title" content="{titulo}">
<meta property="og:description" content="{descricao}">
<meta property="og:url" content="{url}">
<meta property="og:image" content="{imagem}">
<link rel="stylesheet" href="{raiz}site/site.css">
{extra}</head>
<body>
<a class="pular" href="#conteudo">Pular para o conteúdo</a>
<nav class="topo"><div class="largura">
  <a class="marca" href="{raiz}"><img src="{raiz}img/icon.png" alt="" width="32" height="32"><span class="marca-nome">Metrô Ceará</span></a>
  <span class="menu"><a href="{raiz}estacoes/">Estações</a><a href="{raiz}linhas/">Linhas</a><a class="opcional" href="{raiz}perguntas-frequentes/">Dúvidas</a><a class="opcional" href="{raiz}fortaleza-de-metro/">Fortaleza de metrô</a><a class="opcional" href="{raiz}noticias/">Notícias</a><a class="opcional" href="{raiz}literatura/">Literatura e artes</a><a class="duas-linhas" href="{raiz}mulheres/#vagao">Vagão Feminino</a><a href="{raiz}mulheres/#nina">Nina</a><a class="abrir" href="{raiz}horarios/">Horários<span class="so-largo"> agora</span></a></span>
</div></nav>
"""

RODAPE = """<footer class="rodape"><div class="largura">
  <p><strong>Metrô Ceará</strong> é um guia independente, feito por um passageiro. <strong>Não é o site oficial do Metrofor</strong>
  nem do Governo do Ceará. Os horários vêm do quadro oficial do Metrofor (<a href="{raiz}noticias/horarios-do-app/">como estão agora</a>); endereços, passagem e acessibilidade, do site
  do Metrofor (conferidos em {conferido}). Lugares por perto: © colaboradores do OpenStreetMap. Fotos das estações: Wikimedia Commons, com o autor e a licença em cada uma; as marcadas “foto do guia, em campo” são de quem faz este guia. Vídeos: YouTube, com o canal de cada um.</p>
  <p>Viu algo errado? <a href="{whats}">Conte pelo WhatsApp</a> · <a href="{raiz}perguntas-frequentes/">Perguntas frequentes</a> · <a href="{raiz}">Sobre o app</a> · <a href="{raiz}historia/">História do app</a> · <a href="{raiz}noticias/">Notícias</a> · <a href="{raiz}literatura/">Literatura e artes</a> · <a href="{raiz}nomes-das-estacoes/">Nomes das estações</a> · <a href="{raiz}mulheres/">Vagão feminino e Nina</a> · <a href="{raiz}privacidade.html">Privacidade</a></p>
  <p class="gerado">Página gerada em {gerado}.</p>
</div></footer>
<script src="{raiz}site/passeio.js" defer></script>
{scripts}</body>
</html>
"""


def mes_ano(aaaa_mm):
    """"2026-11" -> "nov/2026"; outro formato volta como veio."""
    if not re.match(r"\d{4}-\d{2}$", aaaa_mm):
        return aaaa_mm
    meses = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"]
    return f"{meses[int(aaaa_mm[5:]) - 1]}/{aaaa_mm[:4]}"


def pagina(d, *, caminho, titulo, descricao, corpo, tema="#CE0F2E", extra="", scripts="", imagem=None):
    nivel = caminho.count("/")
    raiz = "../" * nivel
    url = SITE + caminho
    conferido = d.regras.get("fontes", {}).get("passagem", {}).get("conferido", "")
    conferido = mes_ano(conferido)
    return (CABECA.format(titulo=esc(titulo), descricao=esc(descricao), url=esc(url), raiz=raiz, tema=tema, site=SITE, extra=extra,
                          imagem=esc(imagem or SITE + "img/previa.png"))
            + corpo
            + RODAPE.format(conferido=esc(conferido), whats=esc(WHATSAPP + "Metrô Ceará, site: " + url + " — "),
                            raiz=raiz, gerado=datetime.now(FORTALEZA).strftime("%d/%m/%Y"), scripts=scripts))


def migalhas(raiz, itens):
    partes = [f'<a href="{raiz}">Início</a>'] + [f'<a href="{raiz}{h}">{esc(t)}</a>' if h is not None else f"<span>{esc(t)}</span>" for t, h in itens]
    return '<p class="migalhas">' + " › ".join(partes) + "</p>"


def selo(d, linha, raiz, com_link=True):
    estilo = f'style="--cor:{d.cor(linha)};--cor-escuro:{d.cor(linha, True)}"'
    texto = esc(nome_linha(linha["nome"]))
    if com_link:
        return f'<a class="selo" {estilo} href="{raiz}linhas/{slug(linha["nome"])}/">{texto}</a>'
    return f'<span class="selo" {estilo}>{texto}</span>'


def json_ld(obj):
    return '<script type="application/ld+json">' + json.dumps(obj, ensure_ascii=False).replace("</", "<\\/") + "</script>\n"


# ---------- página da estação

def pagina_estacao(d, grupo):
    raiz = "../../"
    nome, info = grupo["nome"], grupo["info"]
    linhas = [l for l, _ in grupo["linhas"]]
    cor = d.cor(linhas[0])
    nomes_linhas = " e ".join(nome_linha(l["nome"]) for l in linhas)
    veic = "metrô" if any(veiculo(l["nome"]) == "metrô" for l in linhas) else "VLT"
    if len({veiculo(l["nome"]) for l in linhas}) > 1:
        veic = "metrô e VLT"

    h = [f'<header class="faixa" style="--cor:{cor};--cor-escuro:{d.cor(linhas[0], True)}"><div class="largura">',
         migalhas(raiz, [("Estações", "estacoes/"), (nome, None)]),
         f'<p class="sobretitulo">Estação de {veic} · {esc(grupo["sistema"])}</p>',
         f"<h1>{esc(nome)}</h1>",
         (f'<p class="nome-antigo">Antiga {esc(ANTIGOS[nome])}</p>' if nome in ANTIGOS else ""),
         '<p class="selos">' + "".join(selo(d, l, raiz) for l in linhas) + "</p>"]
    # Quem dá nome à estação entra no lugar da epígrafe (o trecho continua em "Na literatura")
    h.append(quem_da_nome(d, grupo["slug"]) or epigrafe(d, grupo["slug"]))
    if info.get("endereco"):
        h.append(f'<p class="endereco">📍 {esc(info["endereco"])}</p>')
    lat, lon = grupo["posicao"]
    h.append(f'<p class="acoes"><a class="botao claro" href="{raiz}horarios/#/estacao/{linhas[0]["id"]}/{grupo["linhas"][0][1]}">Abrir na versão lite</a>'
             f'<a class="botao vazado" href="https://www.google.com/maps/dir/?api=1&amp;destination={lat},{lon}" target="_blank" rel="noopener">Como chegar ›</a></p>')
    h.append("</div></header>")
    h.append('<main id="conteudo" class="largura">')

    # Agora (preenchido pelo agora.js; sem JS, fica o convite para a lite)
    paradas = []
    for linha, stop in grupo["linhas"]:
        sentidos = d.sentidos_de_partida(linha, stop)
        paradas.append({"linha": linha["id"], "stop": stop, "nome": nome_linha(linha["nome"]), "cor": d.cor(linha),
                        "sentidos": [{"id": s["id"], "destino": nome_estacao(s["destino"])} for s in sentidos]})
    h.append(f'<section class="agora" data-paradas="{esc(json.dumps(paradas, ensure_ascii=False))}">'
             '<h2>Próximas partidas</h2><div class="agora-lista"><p class="dica">Carregando os horários de hoje…</p></div>'
             f'<noscript><p>Veja as próximas partidas na <a href="{raiz}horarios/">versão lite</a>.</p></noscript></section>')

    if info.get("aviso"):
        h.append(f'<p class="aviso">⚠️ {esc(info["aviso"])}</p>')

    fotos = d.fotos.get(grupo["slug"], [])
    if fotos:
        h.append(fotos_do_topo(fotos, nome, raiz))

    # Horários
    h.append('<section><h2>Horários</h2><div class="grade-cartoes">')
    for linha, stop in grupo["linhas"]:
        for s in d.sentidos_de_partida(linha, stop):
            util = d.partidas(d.util, linha["id"], s["id"], stop)
            sab = d.partidas(d.sabado, linha["id"], s["id"], stop)
            linhas_tab = []
            if util:
                linhas_tab.append(f"<tr><th>Segunda a sexta</th><td>{hora(util[0])}</td><td>{hora(util[-1])}</td></tr>")
            linhas_tab.append(f"<tr><th>Sábado</th><td>{hora(sab[0])}</td><td>{hora(sab[-1])}</td></tr>" if sab
                              else '<tr><th>Sábado</th><td colspan="2">sem viagens publicadas</td></tr>')
            linhas_tab.append('<tr><th>Domingo</th><td colspan="2">sem operação (só em dias especiais)</td></tr>')
            iv = texto_intervalo(util)
            h.append(f'<article class="cartao" style="--cor:{d.cor(linha)};--cor-escuro:{d.cor(linha, True)}">'
                     f'<p class="cartao-linha">{esc(nome_linha(linha["nome"]))}</p>'
                     f'<h3>Sentido {esc(nome_estacao(s["destino"]))}</h3>'
                     f'<table class="horarios"><thead><tr><th></th><th>Primeiro</th><th>Último</th></tr></thead><tbody>{"".join(linhas_tab)}</tbody></table>'
                     + (f'<p class="dica">Nos dias úteis, passa {esc(iv)}.</p>' if iv else "")
                     + f'<p class="dica"><a href="{raiz}horarios/#/estacao/{linha["id"]}/{stop}/{s["id"]}">Ver todos os horários ›</a></p></article>')
    h.append("</div>")
    h.append('<p class="dica">Em feriado, eleição, ENEM e eventos o Metrofor costuma mudar o horário: as próximas partidas acima já '
             'mostram o aviso quando há operação especial anunciada.</p></section>')

    # Na linha: vizinhas
    h.append('<section><h2>Na linha</h2>')
    for linha, stop in grupo["linhas"]:
        ordem = d.estacoes_da_linha(linha)
        i = ordem.index(stop)
        h.append(f'<div class="trilho-mini" style="--cor:{d.cor(linha)};--cor-escuro:{d.cor(linha, True)}">'
                 f'<p class="cartao-linha"><a href="{raiz}linhas/{slug(linha["nome"])}/">{esc(nome_linha(linha["nome"]))} ›</a>'
                 f' <span class="dica">· {i + 1}ª de {len(ordem)} estações</span></p><ol>')
        for j in range(max(0, i - 2), min(len(ordem), i + 3)):
            g = d.por_stop[ordem[j]]
            classe = ' class="aqui"' if j == i else (' class="ponta"' if j in (0, len(ordem) - 1) else "")
            texto = esc(g["nome"])
            h.append(f"<li{classe}>" + (f"<strong>{texto}</strong>" if j == i else f'<a href="{raiz}estacoes/{g["slug"]}/">{texto}</a>') + "</li>")
        h.append("</ol></div>")
    h.append("</section>")

    # Passagem e integração
    h.append(por_que_o_nome(d, grupo, raiz) + historia_da_estacao(grupo["slug"]))
    h.append('<section><h2>Passagem</h2><ul class="lista">')
    for linha in linhas:
        p = d.passagem(linha)
        h.append(f"<li>{selo(d, linha, raiz, False)} {esc(p) if p else 'veja no site do Metrofor'}</li>")
    h.append("</ul>")
    h.append(texto_integracoes(d, grupo, raiz))
    h.append(f'<p class="dica"><a href="{raiz}horarios/#/passagem">Meia passagem, gratuidades e como pagar ›</a></p></section>')
    h.append(visto_em_campo(grupo["slug"], raiz))

    # Acessibilidade
    a = info.get("acesso")
    h.append('<section><h2>Acessibilidade</h2>')
    if a:
        itens = [("🛗", "Elevador", a.get("elevador", 0)), ("↗", "Rampa", a.get("rampa", 0)),
                 ("⇅", "Escada rolante", a.get("escada_rolante", 0)), ("🪜", "Escada", a.get("escada", 0))]
        if a.get("plataforma_elevatoria"):
            itens.insert(1, ("♿", "Plataforma elevatória", a["plataforma_elevatoria"]))
        h.append('<div class="numeros">' + "".join(
            f'<p class="numero{"" if n else " zero"}"><span class="emoji">{e}</span><strong>{n if n else "não tem"}</strong><span>{t}</span></p>'
            for e, t, n in itens) + "</div>")
        h.append('<p class="dica">Dados do Metrofor. Um elevador pode estar parado para manutenção.</p>')
    else:
        h.append("<p>Ainda não temos os dados de elevador e rampa desta estação.</p>")
    if info.get("subterranea"):
        h.append("<p>Estação subterrânea: fica debaixo da terra, e o sinal do celular costuma falhar lá dentro.</p>")
    if grupo["sistema"] == "Fortaleza":
        h.append(ajuda_funcionario("o metrô ou o VLT" if " e " in veic else "o " + veic) + fonte_acolhimento() + "</p>")
    h.append(f'<p class="dica">Todos os metrôs e VLTs têm espaço para cadeira de rodas. Encontrou algo diferente? '
             f'<a href="{esc(WHATSAPP + "Metrô Ceará · acessibilidade da estação " + nome + ": ")}">Conte pelo WhatsApp</a>.</p></section>')

    # Perto
    perto = d.lugares_perto(grupo)
    if perto:
        h.append(f'<section><h2>Perto da estação</h2><p class="dica">{len(perto)} lugares a até 1 km a pé, pelas ruas.</p><div class="perto">')
        por_tipo = defaultdict(list)
        for l in perto:
            por_tipo[l["tipo"]].append(l)
        for tipo in sorted(por_tipo, key=lambda t: por_tipo[t][0]["a_pe_m"]):
            emoji, titulo = LUGAR_TIPO.get(tipo, ("📍", "Outros"))
            h.append(f'<div class="grupo-perto"><h3>{emoji} {esc(titulo)}</h3><ul>')
            for l in por_tipo[tipo]:
                minutos = max(1, -(-l["a_pe_m"] // METROS_POR_MINUTO))
                h.append(f'<li><span>{esc(l["nome"])}</span><span class="dica">{minutos} min a pé</span></li>')
            h.append("</ul></div>")
        h.append("</div></section>")

    videos = videos_da_estacao(d, grupo, raiz)
    if videos:
        h.append(videos)
    h.append(literatura_de(d, raiz, estacao=grupo["slug"]))
    if fotos:
        h.append(fotos_do_fim(fotos, nome, raiz))
    h.append(neste_site(d, grupo, raiz))
    h.append(chamada_app(raiz))
    h.append("</main>")

    descricao = (f"Estação {nome} ({nomes_linhas}): próximas partidas, primeiro e último {veic.split(' ')[0]}, "
                 f"passagem, acessibilidade{', o que tem perto' if perto else ''} e como chegar.")
    ld = {"@context": "https://schema.org", "@type": "TrainStation", "name": f"Estação {nome}",
          "geo": {"@type": "GeoCoordinates", "latitude": lat, "longitude": lon},
          "url": SITE + f"estacoes/{grupo['slug']}/"}
    if info.get("endereco"):
        ld["address"] = info["endereco"]
    if fotos:
        ld["image"] = [SITE + "img/estacoes/" + f["arquivo"] for f in fotos[:3]]
    extra = json_ld(ld) + json_ld({"@context": "https://schema.org", "@type": "BreadcrumbList", "itemListElement": [
        {"@type": "ListItem", "position": 1, "name": "Início", "item": SITE},
        {"@type": "ListItem", "position": 2, "name": "Estações", "item": SITE + "estacoes/"},
        {"@type": "ListItem", "position": 3, "name": nome}]})
    return pagina(d, caminho=f"estacoes/{grupo['slug']}/", titulo=f"Estação {nome} — horários do {veic} ({nomes_linhas}) | Metrô Ceará",
                  descricao=descricao, corpo="\n".join(h), tema=cor, extra=extra,
                  scripts=f'<script type="module" src="{raiz}site/agora.js"></script>\n' + (SCRIPT_VIDEO.format(raiz=raiz) if videos else ""),
                  imagem=SITE + "img/estacoes/" + fotos[0].get("capa_jpg", fotos[0]["arquivo"]) if fotos else None)


# O que quem faz o guia viu na estação, com fotos dele (docs/img/guia/, fora do site_fotos.py, que apaga o que
# não é do Commons; 960×720 em WebP, sem os metadados da câmera). A fonte é dita na página: observação de campo, não informação oficial.
EM_CAMPO = {
    "parangaba": {
        "titulo": "Entrada por sentido",
        "texto": [
            "Na Parangaba, a Linha Sul tem bloqueios separados para cada sentido, em lados diferentes da estação. "
            "Antes de pagar, olhe a placa em cima do bloqueio:",
            ["<strong>Sentido Centro</strong> (placa vermelha): para Benfica, José de Alencar e Chico da Silva.",
             "<strong>Sentido Maracanaú</strong> (placa azul): para Mondubim, Esperança e Carlito Benevides."],
            "<strong>Entrou do lado errado? Não pague de novo.</strong> Peça ao segurança da estação: ele deixa você "
            "passar para o outro lado. Vale também para quem chega do VLT da Linha Nordeste e vai seguir na Linha Sul.",
        ],
        "fonte": "Fonte: eu mesmo, o passageiro que faz este guia, em campo. Não é um aviso do Metrofor. "
                 "Em 02/12/2026, na integração do VLT para a Linha Sul, entrei pelo lado do costume, que era o errado, "
                 "e com pressa paguei a passagem de novo. Depois o segurança explicou que bastava ter pedido a ele. "
                 "As fotos são minhas, de 09/12/2026.",
        "fotos": [("parangaba/bloqueios-sentido-centro.webp", "Bloqueios do sentido Centro, com placa vermelha"),
                  ("parangaba/bloqueios-sentido-maracanau.webp", "Bloqueios do sentido Maracanaú, com placa azul")],
        "data": "09/12/2026",
    },
}


def visto_em_campo(est, raiz):
    c = EM_CAMPO.get(est)
    if not c:
        return ""
    h = [f'<section id="em-campo"><h2>{esc(c["titulo"])} <span class="dica">· visto em campo</span></h2>']
    for parte in c["texto"]:
        h.append('<ul class="lista">' + "".join(f"<li>{i}</li>" for i in parte) + "</ul>" if isinstance(parte, list) else f"<p>{parte}</p>")
    h.append('<div class="grade-fotos">')
    for arquivo, legenda in c["fotos"]:
        src = f"{raiz}img/guia/{arquivo}"
        h.append(f'<figure><a href="{src}"><img src="{src}" alt="{esc(legenda)}" width="960" height="720" loading="lazy" decoding="async"></a>'
                 f'<figcaption>{esc(legenda)} · foto do guia, em campo · {c["data"][3:]}</figcaption></figure>')
    h.append(f'</div><p class="dica">{esc(c["fonte"])}</p></section>')
    return "".join(h)


def galeria(fotos, nome, raiz, *, inicio=0, titulo="Fotos", ident="fotos", rodape=""):
    """Grade de fotos com o crédito de cada uma (exigência da licença: autor, licença e link).
    As 4 primeiras da estação carregam na hora; as outras, só quando a pessoa rola até elas."""
    h = [f'<section class="fotos" id="{ident}"><h2>{titulo}</h2><div class="grade-fotos">']
    for n, f in enumerate(fotos, start=inicio):
        src = f'{raiz}img/estacoes/{f["arquivo"]}'
        lic = esc(f["licenca"])
        if f.get("licenca_url"):
            lic = f'<a href="{esc(f["licenca_url"])}" target="_blank" rel="noopener license">{lic}</a>'
        quando = f' · {f["data"][5:7]}/{f["data"][:4]}' if re.match(r"\d{4}-\d{2}", f.get("data", "")) else ""
        h.append(f'<figure><a href="{src}"><img src="{src}" alt="Estação {esc(nome)}, foto {n + 1}" width="{f["largura"]}" '
                 f'height="{f["altura"]}"{"" if n < FOTOS_NO_TOPO else " loading=\"lazy\""} decoding="async"></a>'
                 f'<figcaption><a href="{esc(f["pagina"])}" target="_blank" rel="noopener">{esc(f["autor"])}</a> · {lic}{quando}</figcaption></figure>')
    h.append(f"</div>{rodape}</section>")
    return "".join(h)


def fotos_do_topo(fotos, nome, raiz):
    resto = len(fotos) - FOTOS_NO_TOPO
    mais = (f'<a href="#mais-fotos">Mais {resto} foto{"s" if resto > 1 else ""} no fim da página ↓</a> · ' if resto > 0 else "")
    rodape = (f'<p class="dica">{mais}Fotos do Wikimedia Commons (reduzidas para o site), de quem fotografou e liberou o uso. '
              'Toque no nome para ver a original.</p>')
    return galeria(fotos[:FOTOS_NO_TOPO], nome, raiz, rodape=rodape)


def fotos_do_fim(fotos, nome, raiz):
    resto = fotos[FOTOS_NO_TOPO:]
    if not resto:
        return ""
    return galeria(resto, nome, raiz, inicio=FOTOS_NO_TOPO, ident="mais-fotos",
                   titulo=f'Mais fotos da estação {esc(nome)} <span class="dica">· {len(resto)}</span>',
                   rodape='<p class="dica">Fotos do Wikimedia Commons. <a href="#fotos">Voltar ao começo das fotos ↑</a></p>')


def frase_integracao(i, de, para, chave):
    """Um sentido da integração, com a passagem (regras.json), como item de lista."""
    texto = {"gratis": "não paga outra passagem", "paga": "paga outra passagem"}.get(i.get(f"passagem_{chave}"))
    if not texto:
        return ""
    motivo = i.get(f"motivo_{chave}")
    return (f"<li>{da(de).capitalize()} {esc(nome_linha(de['nome']))} para {para_a(para)} {esc(nome_linha(para['nome']))}: {texto}"
            + (f" ({esc(motivo)})" if motivo else "") + ".</li>")


def texto_integracoes(d, grupo, raiz):
    """As integrações desta estação, com a passagem em cada sentido (regras.json)."""
    itens = []
    for i in d.regras.get("integracoes", []):
        sa, sb = d.stop_pelo_nome(i.get("a", "")), d.stop_pelo_nome(i.get("b", ""))
        if not sa or not sb or (sa not in grupo["stops"] and sb not in grupo["stops"]):
            continue
        la, lb = d.linha_do_stop(sa), d.linha_do_stop(sb)
        outra = d.por_stop[sb if sa in grupo["stops"] else sa]
        onde = "" if outra is grupo else f' com a estação <a href="{raiz}estacoes/{outra["slug"]}/">{esc(outra["nome"])}</a>'
        itens.append(f"<p><strong>Integração</strong>{onde}: {i['caminhada_min']} min a pé.</p><ul class=\"lista\">"
                     + frase_integracao(i, la, lb, "a_para_b") + frase_integracao(i, lb, la, "b_para_a") + "</ul>")
    return "".join(itens)


def duracao_video(seg):
    return f"{seg // 60} min" if seg >= 60 else f"{seg} s"


def tempo_video(seg):
    return f"{seg // 60}:{seg % 60:02d}"


def video_tocador(v, raiz, *, inicio=0, legenda=""):
    """Miniatura guardada no site com o botão ▶; o video.js troca pelo vídeo (youtube-nocookie) só no toque.
    Sem JS, o link abre o vídeo no YouTube. Abrir a página não carrega nada do YouTube."""
    url = f"https://www.youtube.com/watch?v={v['id']}" + (f"&amp;t={inicio}s" if inicio else "")
    return (f'<figure class="video"><a class="video-tocar" href="{url}" target="_blank" rel="noopener" data-id="{v["id"]}"'
            + (f' data-inicio="{inicio}"' if inicio else "")
            + f'><img src="{raiz}img/videos/{v["id"]}.jpg" alt="" width="480" height="360" loading="lazy">'
            f'<span class="video-play" aria-hidden="true">▶</span><span class="visualmente-oculto">Assistir: {esc(v["titulo"])}</span></a>'
            f'<figcaption><strong>{esc(legenda or v["titulo"])}</strong><br>'
            f'<span class="dica">{duracao_video(v["duracao"])}{" · " + v["data"][:4] if v.get("data") else ""} · <a href="{esc(v["canal_url"])}" target="_blank" rel="noopener">{esc(v["canal"])}</a>, no YouTube</span></figcaption></figure>')


AVISO_VIDEOS = ('<p class="dica">Vídeos públicos do YouTube, de quem gravou e publicou; o crédito é de cada canal. '
                'O vídeo só carrega do YouTube quando você toca para assistir.</p>')
SCRIPT_VIDEO = '<script src="{raiz}site/video.js" defer></script>\n'


def videos_da_linha(d, linha, raiz):
    vs = [v for v in d.videos if slug(linha["nome"]) in v.get("linhas", [])]
    if not vs:
        return ""
    h = [f'<section class="videos" id="videos"><h2>Vídeos <span class="dica">· {len(vs)}</span></h2><div class="grade-videos">']
    for v in vs:
        h.append(video_tocador(v, raiz))
        if v.get("resumo"):
            h[-1] = h[-1].replace("</figcaption>", f'<br><span class="dica">{esc(v["resumo"])}</span></figcaption>')
    h.append("</div>" + AVISO_VIDEOS + "</section>")
    return "".join(h)


def videos_da_estacao(d, grupo, raiz):
    trechos = [(v, c) for v in d.videos for c in v.get("capitulos", []) if grupo["slug"] in c.get("estacoes", [])]
    if not trechos:
        return ""
    h = [f'<section class="videos" id="videos"><h2>Em vídeo{f" <span class=\"dica\">· {len(trechos)}</span>" if len(trechos) > 1 else ""}</h2><div class="grade-videos">']
    for v, c in trechos:
        legenda = c.get("titulo") or v["titulo"]
        if c["inicio"]:
            legenda += f' (a partir de {tempo_video(c["inicio"])})'
        h.append(video_tocador(v, raiz, inicio=c["inicio"], legenda=legenda))
    h.append("</div>" + AVISO_VIDEOS + "</section>")
    return "".join(h)


def citacao(o, raiz, *, completa=False):
    """Um trecho: a frase entre aspas, quem escreveu e onde ler. Na página da estação, sem o link de fora (fica na página literatura/)."""
    h = [f'<article class="citacao" id="{o["id"]}">']
    if o.get("trecho"):
        h.append(f'<blockquote><p>“{esc(o["trecho"])}”</p></blockquote>')
    h.append(f'<p class="citacao-autor"><strong>{esc(o["autor"])}</strong>, <cite>{esc(o["obra"])}</cite> ({o["ano"]}'
             + (f', {esc(o["tipo"])}' if o.get("tipo") else "") + ")"
             + (' <span class="dica">· grafia da época</span>' if o.get("grafia_antiga") else "") + "</p>")
    if o.get("contexto"):
        h.append(f'<p class="dica">{esc(o["contexto"])}</p>')
    if completa:
        h.append(f'<p class="dica"><a href="{esc(o["link"])}" target="_blank" rel="noopener">{esc(o["link_texto"])} ›</a>'
                 + (" · domínio público, texto completo" if o.get("dominio_publico") else "") + "</p>")
    else:
        h.append(f'<p class="dica"><a href="{raiz}literatura/#{o["id"]}">Literatura e artes ›</a></p>')
    h.append("</article>")
    return "".join(h)


def epigrafe(d, alvo):
    """O trecho que abre a página da estação ou da linha, logo abaixo do nome; o toque desce até "Na literatura"."""
    o = next((o for o in d.literatura if alvo in o.get("epigrafe", []) and o.get("trecho")), None)
    if not o:
        return ""
    return (f'<p class="epigrafe"><a href="#literatura">“{esc(o["trecho"])}”'
            f'<span>— {esc(o["autor"])}, <cite>{esc(o["obra"])}</cite> ({o["ano"]})</span></a></p>')


def links_fontes(fontes):
    return " · ".join(f'<a href="{esc(f["link"])}" target="_blank" rel="noopener">{esc(f["texto"])}</a>' for f in fontes)


def por_que_o_nome(d, grupo, raiz):
    n = d.nomes.get(grupo["slug"])
    if not n:
        return ""
    return (f'<section class="por-que-o-nome" id="nome"><h2>Por que esse nome?</h2><p>{esc(n["texto"])}</p>'
            f'<p class="dica">Fonte: {links_fontes(n["fontes"])} · <a href="{raiz}nomes-das-estacoes/">Os nomes de todas as estações ›</a></p></section>')


# Histórias de como a estação surgiu, contadas por quem pesquisou. Só entra o que tem fonte, com crédito e link
# (texto nosso; as fotos são de quem publicou e não entram sem autorização).
HISTORIA_ESTACAO = {
    "conjunto-esperanca": {
        "titulo": "Uma estação conquistada pelos moradores",
        "texto": "Nos anos 80, o trem passava direto pelo Conjunto Esperança. Os moradores se organizaram, "
                 "fizeram um abaixo-assinado e conquistaram a estação.",
        "fontes": [{"texto": "Patrimônio para Todos, no Instagram", "link": "https://www.instagram.com/p/Dg3Dvv4G1Kc/"}],
    },
}


def historia_da_estacao(est):
    c = HISTORIA_ESTACAO.get(est)
    if not c:
        return ""
    return (f'<section class="por-que-o-nome" id="historia"><h2>{esc(c["titulo"])}</h2><p>{esc(c["texto"])}</p>'
            f'<p class="dica">Fonte: {links_fontes(c["fontes"])}</p></section>')


def pagina_nomes(d):
    raiz = "../"
    vistos, h = set(), ['<header class="faixa" style="--cor:#CE0F2E;--cor-escuro:#CE0F2E"><div class="largura">',
                        migalhas(raiz, [("Nomes das estações", None)]),
                        '<h1>Por que esses nomes?</h1>'
                        '<p class="endereco">Bairros, lagoas em tupi, escritores, padres, prefeitos, pracinhas da Segunda Guerra e '
                        'até um agente de estação: a origem do nome de cada estação do metrô e dos VLTs do Ceará, com a fonte. '
                        'Onde ainda não achamos, a página diz.</p></div></header><main id="conteudo" class="largura">']
    sabidas = 0
    for sistema in ORDEM_SISTEMAS:
        for linha in [l for l in d.linhas if SISTEMA.get(l["id"]) == sistema]:
            itens = []
            for stop in d.estacoes_da_linha(linha):
                g = d.por_stop[stop]
                if g["slug"] in vistos:
                    continue
                vistos.add(g["slug"])
                n = d.nomes.get(g["slug"])
                sabidas += bool(n)
                antigo = f' <span class="dica">(antiga {esc(ANTIGOS[g["nome"]])})</span>' if g["nome"] in ANTIGOS else ""
                texto = (f'{esc(n["texto"])} <span class="dica">Fonte: {links_fontes(n["fontes"])}</span>' if n else
                         '<span class="dica">Ainda não achamos a origem desse nome.</span>')
                itens.append(f'<li id="{g["slug"]}"><a href="{raiz}estacoes/{g["slug"]}/"><strong>{esc(g["nome"])}</strong></a>{antigo} · {texto}</li>')
            if itens:
                cor, cor_e = d.cor(linha), d.cor(linha, True)
                h.append(f'<section><h2><span class="ponto-linha" style="--cor:{cor};--cor-escuro:{cor_e}"></span>{esc(nome_linha(linha["nome"]))}</h2>'
                         f'<ul class="lista nomes">{"".join(itens)}</ul></section>')
    h.append(f'<section><h2>Sabe a origem de um nome que falta?</h2><p>Temos a origem de {sabidas} das {len(d.estacoes)} estações. '
             f'Se você sabe de onde vem o nome de outra, ou viu algum erro, <a href="{esc(WHATSAPP + "Metrô Ceará · nome de estação: ")}">conte pelo WhatsApp</a>.</p></section>')
    h.append(chamada_app(raiz))
    h.append("</main>")
    return pagina(d, caminho="nomes-das-estacoes/", titulo="Por que esses nomes? A origem das estações do metrô e VLT do Ceará | Metrô Ceará",
                  descricao="Parangaba era Arronches, Caucaia era Soure, Rachel de Queiroz era Pajuçara: a origem do nome de cada estação do metrô e dos VLTs de Fortaleza, Cariri e Sobral, com a fonte.",
                  corpo="\n".join(h))


def pagina_redireciona(para, nome_antigo, nome_novo):
    return (f'<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">'
            f'<title>Estação {esc(nome_antigo)}, hoje {esc(nome_novo)} | Metrô Ceará</title>'
            f'<link rel="canonical" href="{SITE}{para}"><meta http-equiv="refresh" content="0; url=../../{para}">'
            f'<meta name="robots" content="noindex"></head><body><p>A estação {esc(nome_antigo)} agora se chama '
            f'<a href="../../{para}">{esc(nome_novo)}</a>.</p></body></html>\n')


# ---------- Fortaleza de metrô: guia para quem visita (tools/site_turismo.json)

AZUL_TURISMO = "#014687"


def linha_por_nome(d, nome):
    return next((l for l in d.linhas if l["nome"].strip().lower() == nome.strip().lower()), None)


def lugar_por_nome(d, nome):
    return next((l for l in d.regras.get("lugares", {}).get("lista", []) if l["nome"] == nome), None)


def minutos_a_pe(m):
    return max(1, -(-m // METROS_POR_MINUTO))


def km(m):
    return f"{m / 1000:.1f}".replace(".", ",") + " km"


def partidas_da_linha(d, grade, linha):
    """Todas as partidas da linha no dia, saindo da primeira estação de cada sentido."""
    return sorted(m for s in linha["sentidos"] for m in d.partidas(grade, linha["id"], s["id"], s["estacoes"][0]))


def preencher_turismo(d, texto):
    """Troca os marcadores do site_turismo.json ({pe:...}, {intervalo:...}) pelo que a grade e o regras.json dizem hoje."""
    def troca(m):
        tipo, arg = m.group(1), m.group(2)
        if tipo in ("pe", "km"):
            l = lugar_por_nome(d, arg)
            if not l:
                raise SystemExit(f"site_turismo.json: lugar não achado no regras.json: {arg}")
            return f"{minutos_a_pe(l['a_pe_m'])} min" if tipo == "pe" else km(l["a_pe_m"])
        if tipo == "paradas":
            nome, de, ate = arg.split("|")
            linha = linha_por_nome(d, nome)
            a, b = d.stop_pelo_nome(de), d.stop_pelo_nome(ate)
            for sentido in linha["sentidos"]:
                e = sentido["estacoes"]
                if a in e and b in e and e.index(a) < e.index(b):
                    return str(e.index(b) - e.index(a))
            raise SystemExit(f"site_turismo.json: paradas não achadas: {arg}")
        linha = linha_por_nome(d, arg)
        if not linha:
            raise SystemExit(f"site_turismo.json: linha não achada: {arg}")
        if tipo == "passagem":
            return (d.passagem(linha) or "").split(" (")[0].split(" ·")[0]
        util = partidas_da_linha(d, d.util, linha)
        if tipo == "intervalo":  # um sentido só: juntar os dois daria a metade do intervalo
            s0 = max(linha["sentidos"], key=lambda s: len(s["viagens"]))
            return texto_intervalo(d.partidas(d.util, linha["id"], s0["id"], s0["estacoes"][0])) or "algumas vezes por hora"
        if tipo == "horario":
            return f"das {hora_falada(hora(util[0]))} às {hora_falada(hora(util[-1]))}" if util else "sem horário publicado"
        if tipo == "sabado":
            sab = partidas_da_linha(d, d.sabado, linha)
            return hora_falada(hora(sab[-1])) if sab else "(sem viagens no sábado)"
        raise SystemExit(f"site_turismo.json: marcador desconhecido: {m.group(0)}")
    return re.sub(r"\{(\w+):([^}]+)\}", troca, texto)


def roda_no_sabado(d, nome):
    linha = linha_por_nome(d, nome)
    return bool(linha and partidas_da_linha(d, d.sabado, linha))


def fatos_do_roteiro(d, r):
    linhas = [linha_por_nome(d, n) for n in r["linhas"]]
    pagas = [p for p in (d.passagem(l) for l in linhas) if p and not p.lower().startswith("gratuit")]
    preco = pagas[0].split(" (")[0].split(" ·")[0] if pagas else "De graça"
    dias = "Seg a sáb" if all(roda_no_sabado(d, n) for n in r["linhas"]) else "Seg a sex"
    trocas = len(r["linhas"]) - 1
    return [preco, dias] + ([f"{trocas} integraç{'ão' if trocas == 1 else 'ões'}"] if trocas else ["Sem integração"])


def cartao_roteiro(d, r, raiz, *, breve=False):
    cor = d.cor(linha_por_nome(d, r["cor"])) if linha_por_nome(d, r["cor"]) else AZUL_TURISMO
    sobre = "Em breve" if breve else " + ".join(r["linhas"])
    fatos = "" if breve else '<div class="tur-fatos">' + "".join(f'<span class="tur-fato">{esc(f)}</span>' for f in fatos_do_roteiro(d, r)) + "</div>"
    tag = "div" if breve else "a"
    href = "" if breve else f' href="{raiz}fortaleza-de-metro/{r["slug"]}/"'
    return (f'<{tag} class="tur-roteiro{" tur-breve" if breve else ""}"{href} style="--cor:{cor}"><div class="tur-roteiro-topo">'
            f'<small>{esc(sobre)}</small><h3>{esc(r["titulo"])}</h3></div><div class="tur-roteiro-corpo"><p>{esc(r["resumo"])}</p>{fatos}</div></{tag}>')


def cartao_leste(d, raiz):
    ll = d.turismo.get("linha_leste")
    if not ll:
        return ""
    a = ll["andamento"]
    return (f'<a class="tur-roteiro tur-leste" href="{raiz}linhas/linha-leste/"><div class="tur-roteiro-topo">'
            f'<small>Em obras · prevista para o {esc(ll["previsao"])}</small><h3>Linha Leste: do Centro ao Papicu por baixo da Aldeota</h3></div>'
            f'<div class="tur-roteiro-corpo"><p>{esc(ll["extensao"])}, quase toda subterrânea, em {esc(ll["tempo"].lstrip("~"))} do Centro ao Papicu. Vai levar à Catedral (Estação Sé), '
            f'à Central de Artesanato (Luíza Távora) e ao Papicu, com integração com as linhas Sul, Oeste e Nordeste. Ainda não tem horário nem passagem.</p>'
            f'<div class="tur-fatos"><span class="tur-fato">{esc(a["valor"])} pronta ({esc(a["data"])})</span>'
            f'<span class="tur-fato">{len(ll["estacoes"])} estações previstas</span><span class="tur-fato">Ver a obra ›</span></div></div></a>')


def pagina_turismo(d):
    raiz = "../"
    t = d.turismo
    sul, oeste, nordeste, aero = (linha_por_nome(d, n) for n in ("Linha Sul", "Linha Oeste", "Linha Nordeste", "VLT Aeroporto"))
    curto = lambda l: (d.passagem(l) or "").replace(" · ", ", ")
    sub = [g["nome"] for g in d.estacoes if g["info"].get("subterranea")]
    por_slug = {g["slug"]: g for g in d.estacoes}
    aeroporto, rodoviaria = lugar_por_nome(d, "Aeroporto de Fortaleza (Pinto Martins)"), lugar_por_nome(d, "Rodoviária de Fortaleza")
    h = [f'<header class="faixa" style="--cor:{AZUL_TURISMO};--cor-escuro:{AZUL_TURISMO}"><div class="largura">',
         migalhas(raiz, [("Fortaleza de metrô", None)]),
         '<p class="sobretitulo">Guia para quem visita</p><h1>Fortaleza de metrô</h1>',
         '<p class="endereco">Do aeroporto à praia, do Centro histórico à lagoa de Iracema: o que dá para conhecer de metrô e VLT, '
         'quanto custa, quando ir e onde os trilhos não chegam.</p>',
         f'<p class="acoes"><a class="botao claro" href="#roteiros">Ver os roteiros</a><a class="botao vazado" href="{raiz}horarios/">Horários agora ›</a></p>',
         '</div></header><main id="conteudo" class="largura">']
    h.append('<section><h2>Antes de sair</h2><div class="tur-cards">'
             '<div class="tur-card tur-alerta"><div class="tur-ico">📅</div><h3>Domingo não tem metrô</h3><p>Metrô e VLT rodam de segunda a sábado. '
             'No domingo, só em dia especial, como eleição e Enem, quando o Metrofor anuncia. Programe o passeio para a semana.</p></div>'
             f'<div class="tur-card tur-alerta"><div class="tur-ico">🕔</div><h3>Sábado acaba cedo</h3><p>No sábado a Linha Sul sai pela última vez às '
             f'{preencher_turismo(d, "{sabado:Linha Sul}")}.' + ("" if roda_no_sabado(d, "VLT Aeroporto") else " O VLT do Aeroporto não roda no fim de semana.") + "</p></div>"
             f'<div class="tur-card tur-ok"><div class="tur-ico">🎟️</div><h3>Quanto custa</h3><p>Linha Sul: {esc(curto(sul))}. Linha Oeste: {esc(curto(oeste))}. '
             f'Linha Nordeste: {esc(curto(nordeste).lower())}. VLT do Aeroporto: {esc(curto(aero).lower())}.</p></div>'
             f'<div class="tur-card tur-info"><div class="tur-ico">📶</div><h3>Sinal fraco no Centro</h3><p>Nas estações subterrâneas ({esc(juntar(sub))}) '
             'o celular costuma falhar. Deixe o Pix aberto antes de descer.</p></div></div></section>')
    h.append('<section><h2>Chegando na cidade</h2><div class="tur-duas">'
             f'<div class="tur-card"><div class="tur-ico">✈️</div><h3>Do aeroporto</h3><p>A Estação Aeroporto fica a {minutos_a_pe(aeroporto["a_pe_m"])} min a pé do terminal. '
             'O VLT vai até a Expedicionários, onde você troca, sem pagar de novo, para a Linha Nordeste (rumo ao Mucuripe ou à Parangaba).</p>'
             f'<p><strong>Nos dias úteis, {preencher_turismo(d, "{horario:VLT Aeroporto}")}, {preencher_turismo(d, "{intervalo:VLT Aeroporto}")}.</strong> '
             'À noite e no fim de semana não tem VLT: vá de ônibus ou aplicativo. '
             f'<a href="{raiz}fortaleza-de-metro/aeroporto-mucuripe/">O roteiro até o Mucuripe ›</a></p></div>'
             f'<div class="tur-card"><div class="tur-ico">🚌</div><h3>Da rodoviária</h3><p>A Rodoviária fica a {minutos_a_pe(rodoviaria["a_pe_m"])} min a pé '
             f'da <a href="{raiz}estacoes/{slug(nome_estacao(rodoviaria["estacao"]))}/">Estação {esc(rodoviaria["estacao"])}</a>, da Linha Nordeste '
             f'({esc(curto(nordeste).lower())}). De lá: Mucuripe para um lado; Parangaba e a Linha Sul para o outro.</p></div></div></section>')
    chegam = "".join(f'<a class="tur-chip" href="{raiz}estacoes/{c["estacao"]}/">{c["emoji"]} {esc(c["nome"])} <small>· {esc(c.get("detalhe") or "Estação " + por_slug[c["estacao"]]["nome"])}</small></a>'
                     for c in t.get("chegam", []))
    fora = []
    for nome in t.get("nao_chegam", []):
        l = lugar_por_nome(d, nome)
        if l:
            fora.append(f'<span class="tur-chip tur-nao">{esc(nome)} <small>· {km(l["a_pe_m"])} a pé da {esc(nome_estacao(l["estacao"]))}</small></span>')
    if t.get("linha_leste"):
        fora.append(f'<a class="tur-chip tur-nao" href="{raiz}linhas/linha-leste/">Aldeota <small>· a Linha Leste vai chegar ({esc(t["linha_leste"]["previsao"])})</small></a>')
    h.append(f'<section><h2>Onde os trilhos chegam</h2><div class="tur-chips">{chegam}</div>'
             '<h3>E onde não chegam</h3><p class="dica">A estação mais perto e quanto falta. O resto do caminho é de ônibus ou aplicativo.</p>'
             f'<div class="tur-chips">{"".join(fora)}</div></section>')
    h.append(f"<section>{cartao_leste(d, raiz)}</section>")
    h.append('<section id="roteiros"><h2>Roteiros</h2><div class="tur-duas">'
             + "".join(cartao_roteiro(d, r, raiz) for r in t.get("roteiros", []))
             + "".join(cartao_roteiro(d, {**r, "linhas": []}, raiz, breve=True) for r in t.get("em_breve", []))
             + "</div></section>")
    if t.get("temas"):
        h.append('<section><h2>Passeios por tema <span class="dica">· em breve</span></h2><div class="tur-chips">'
                 + "".join(f'<span class="tur-chip">{esc(x)}</span>' for x in t["temas"]) + "</div></section>")
    h.append(f'<p class="dica">Os horários, as passagens e as distâncias desta página vêm da programação do Metrofor e são atualizados sozinhos. '
             f'Viu algo errado ou tem uma dica de passeio? <a href="{esc(WHATSAPP + "Metrô Ceará · turismo: ")}">Conte pelo WhatsApp</a>.</p>')
    h.append(chamada_app(raiz))
    h.append("</main>")
    return pagina(d, caminho="fortaleza-de-metro/", titulo="Fortaleza de metrô: guia para quem visita | Metrô Ceará",
                  descricao="Do aeroporto à praia de VLT, o Centro histórico a pé: o que conhecer em Fortaleza de metrô, quanto custa, quando ir (domingo não tem) e onde os trilhos não chegam.",
                  corpo="\n".join(h), tema=AZUL_TURISMO)


def historia_do_roteiro(d, ref):
    if "obra" in ref:
        o = next((o for o in d.literatura if o["id"] == ref["obra"]), None)
        return o and (f"📖 {o['obra']}", f"“{o['trecho']}” — {o['autor']} ({o['ano']})")
    if "arte" in ref:
        a = next((a for a in d.artes if a["id"] == ref["arte"]), None)
        return a and (f"🎨 {a['titulo']}", f"{a['texto']} ({a['quando']})")
    if "nome" in ref:
        n = d.nomes.get(ref["nome"])
        return n and ("🏷️ Por que esse nome?", n["texto"])
    return None


def pagina_roteiro(d, r):
    raiz = "../../"
    linha_cor = linha_por_nome(d, r["cor"])
    cor = d.cor(linha_cor)
    por_slug = {g["slug"]: g for g in d.estacoes}
    fatos = fatos_do_roteiro(d, r)
    h = [f'<header class="faixa" style="--cor:{cor};--cor-escuro:{d.cor(linha_cor, True)}"><div class="largura">',
         migalhas(raiz, [("Fortaleza de metrô", "fortaleza-de-metro/"), (r["titulo"], None)]),
         f'<p class="sobretitulo">Roteiro · {esc(" + ".join(r["linhas"]))}</p><h1>{esc(r["titulo"])}</h1>',
         '<div class="numeros claros">' + "".join(f'<p class="numero"><strong>{esc(f)}</strong></p>' for f in fatos) + "</div>",
         '</div></header><main id="conteudo" class="largura">']
    if r.get("aviso"):
        h.append(f'<p class="tur-aviso">{esc(preencher_turismo(d, r["aviso"]))}</p>')
    passos = []
    for i, p in enumerate(r["passos"], start=1):
        c = d.cor(linha_por_nome(d, p["linha"]))
        passos.append(f'<li style="--cl:{c}"><span class="tur-n">{i}</span><h3>{esc(p["titulo"])}</h3><p>{esc(preencher_turismo(d, p["texto"]))}</p>'
                      + (f'<p class="dica">{esc(p["nota"])}</p>' if p.get("nota") else "") + "</li>")
    partida = r.get("partida")
    botao = ""
    if partida:
        g, l = por_slug[partida["estacao"]], linha_por_nome(d, partida["linha"])
        stop = next(s for ln, s in g["linhas"] if ln["id"] == l["id"])
        botao = (f'<p class="acoes"><a class="botao" href="{raiz}horarios/#/estacao/{l["id"]}/{stop}">Próxima partida agora ›</a>'
                 f'<a class="botao vazado-escuro" href="{raiz}estacoes/{g["slug"]}/">Estação {esc(g["nome"])} ›</a></p>')
    h.append(f'<section><h2>Passo a passo</h2><ol class="tur-passos">{"".join(passos)}</ol>{botao}</section>')
    if r.get("leste"):
        h.append(f'<p class="tur-aviso tur-aviso-leste">🚧 {esc(r["leste"])} '
                 f'<a href="{raiz}linhas/linha-leste/">A Linha Leste ›</a></p>')
    ver = r.get("ver", {})
    if ver.get("tipos") or ver.get("longe"):
        g = por_slug[ver["estacao"]]
        itens = []
        if ver.get("tipos"):
            for l in d.lugares_perto(g):
                if l["tipo"] in ver["tipos"]:
                    emoji = LUGAR_TIPO.get(l["tipo"], ("📍", ""))[0]
                    itens.append(f'<li><span>{emoji} {esc(l["nome"])}</span><span class="dica">{minutos_a_pe(l["a_pe_m"])} min a pé</span></li>')
        for nome in ver.get("longe", []):
            l = lugar_por_nome(d, nome)
            if l:
                itens.append(f'<li><span>🚌 {esc(nome)}</span><span class="dica">{km(l["a_pe_m"])} · ônibus ou aplicativo</span></li>')
        titulo = f"O que ver perto da estação {esc(g['nome'])}" if ver.get("tipos") else "Perto, mas não a pé"
        h.append(f'<section><h2>{titulo}</h2><ul class="tur-ver">{"".join(itens)}</ul></section>')
    hist = [x for x in (historia_do_roteiro(d, ref) for ref in r.get("historia", [])) if x]
    if hist:
        h.append('<section><h2>A história no caminho</h2><div class="tur-duas">'
                 + "".join(f'<div class="tur-card"><h3>{esc(a)}</h3><p>{esc(b)}</p></div>' for a, b in hist)
                 + f'</div><p class="dica"><a href="{raiz}literatura/">Literatura e artes nos trilhos ›</a> · <a href="{raiz}nomes-das-estacoes/">Os nomes das estações ›</a></p></section>')
    vids = [v for v in d.videos if v["id"] in r.get("videos", [])]
    if vids:
        h.append('<section class="videos"><h2>Veja antes de ir</h2><div class="grade-videos">' + "".join(video_tocador(v, raiz) for v in vids)
                 + "</div>" + AVISO_VIDEOS + "</section>")
    h.append(f'<p class="dica"><a href="{raiz}fortaleza-de-metro/">‹ Todos os roteiros</a></p>')
    h.append(chamada_app(raiz))
    h.append("</main>")
    return pagina(d, caminho=f"fortaleza-de-metro/{r['slug']}/", titulo=f"{r['titulo']}: roteiro de metrô e VLT em Fortaleza | Metrô Ceará",
                  descricao=f"{r['resumo']} Passo a passo, quanto custa, quando ir e o que ver.", corpo="\n".join(h), tema=cor,
                  scripts=SCRIPT_VIDEO.format(raiz=raiz) if vids else "")


def pagina_linha_leste(d):
    raiz = "../../"
    ll = d.turismo["linha_leste"]
    cor = ll["cor"]
    por_slug = {g["slug"]: g for g in d.estacoes}
    a = ll["andamento"]
    h = [f'<header class="faixa" style="--cor:{cor};--cor-escuro:{cor}"><div class="largura">',
         migalhas(raiz, [("Linhas", "linhas/"), ("Linha Leste", None)]),
         '<p class="sobretitulo">Metrô · Fortaleza · em obras</p><h1>Linha Leste</h1>',
         '<p class="endereco">Centro – Papicu, por baixo da Aldeota. Ainda não funciona: não tem horário nem passagem.</p>',
         '<div class="numeros claros">'
         f'<p class="numero"><strong>{esc(ll["previsao"])}</strong><span>previsão de entrega</span></p>'
         f'<p class="numero"><strong>{esc(a["valor"])}</strong><span>da obra pronta ({esc(a["data"])})</span></p>'
         f'<p class="numero"><strong>{esc(ll["extensao"])}</strong><span>quase toda subterrânea</span></p>'
         f'<p class="numero"><strong>{esc(ll["tempo"])}</strong><span>do Centro ao Papicu</span></p></div>',
         '</div></header><main id="conteudo" class="largura">',
         f'<p class="tur-aviso tur-aviso-leste">Os números da obra mudam a cada notícia; cada um aqui tem a data. Andamento: {esc(a["valor"])} em {esc(a["data"])}, '
         f'segundo <a href="{esc(a["link"])}" target="_blank" rel="noopener">{esc(a["fonte"])}</a>.</p>']
    itens = []
    for i, e in enumerate(ll["estacoes"], start=1):
        selo_linha = ""
        if e.get("integra"):
            l = linha_por_nome(d, e["integra"])
            if l:
                selo_linha = " " + selo(d, l, raiz)
        nova = ' <span class="tur-fato">voltou ao projeto</span>' if e.get("nova") else ""
        nome = (f'<a href="{raiz}estacoes/{e["estacao"]}/">{esc(e["nome"])}</a>' if e.get("estacao") in por_slug else esc(e["nome"]))
        itens.append(f'<li style="--cl:{cor}"><span class="tur-n">{i}</span><h3>{nome}{selo_linha}{nova}</h3><p>{esc(e["texto"])}</p></li>')
    h.append('<section><h2>Estações previstas</h2><p class="dica">Nomes e ordem previstos no projeto atual. Sé, Luíza Távora e Leonardo Mota tinham saído '
             f'do projeto em 2018; voltaram, e a obra delas foi licitada em 2026.</p><ol class="tur-passos">{"".join(itens)}</ol></section>')
    if ll.get("tuneis"):
        h.append('<section><h2>Os túneis e a linha</h2><ul class="tur-ver">' + "".join(
            f'<li><span>{esc(x["texto"])}</span>' + (f'<span class="dica">{esc(x["data"])}</span>' if x.get("data") else "") + "</li>"
            for x in ll["tuneis"]) + "</ul></section>")
    h.append('<section><h2>A história da obra</h2><ul class="tur-ver">' + "".join(f"<li><span>{esc(x)}</span></li>" for x in ll["historia"]) + "</ul></section>")
    h.append(f'<section><h2>Depois do Papicu</h2><p>{esc(ll["depois"])}</p></section>')
    h.append(f'<p class="dica">Fontes: {links_fontes(ll["fontes"])}. Para o passeio de hoje, veja <a href="{raiz}fortaleza-de-metro/">Fortaleza de metrô</a>.</p>')
    h.append("</main>")
    return pagina(d, caminho="linhas/linha-leste/", titulo="Linha Leste do metrô de Fortaleza (em obras): estações e previsão | Metrô Ceará",
                  descricao=f"A Linha Leste ligará o Centro ao Papicu em {ll['tempo'].lstrip('~')}: as estações previstas (Sé, Colégio Militar, Luíza Távora, Nunes Valente, Leonardo Mota), o andamento da obra e a previsão de entrega ({ll['previsao']}).",
                  corpo="\n".join(h), tema=cor)


def tem_literatura(d, estacao):
    return any(estacao in o.get("estacoes", []) for o in d.literatura + d.artes)


def quem_da_nome(d, estacao):
    q = d.quem_da_nome.get(estacao)
    if not q:
        return ""
    return f'<p class="quem-da-nome"><strong>Quem dá nome à estação</strong>{esc(q["texto"])} <a href="{esc(q["link"])}" target="_blank" rel="noopener">Saiba mais ›</a></p>'


def cartao_arte(a, raiz, *, completa=False):
    h = [f'<article class="arte" id="{a["id"]}"><p class="arte-quando">{esc(a["quando"])}</p><h3>{esc(a["titulo"])}</h3>',
         f'<p>{esc(a["texto"])}</p>']
    if completa:
        h.append(f'<p class="dica">Fonte: <a href="{esc(a["link"])}" target="_blank" rel="noopener">{esc(a["fonte"])} ›</a></p>')
    else:
        h.append(f'<p class="dica"><a href="{esc(a["link"])}" target="_blank" rel="noopener">{esc(a["fonte"])} ›</a> · '
                 f'<a href="{raiz}literatura/#{a["id"]}">Literatura e artes ›</a></p>')
    h.append("</article>")
    return "".join(h)


def literatura_de(d, raiz, *, linha=None, estacao=None):
    def daqui(o):
        return (linha and linha in o.get("linhas", [])) or (estacao and estacao in o.get("estacoes", []))
    itens = [o for o in d.literatura if daqui(o)]
    artes = [a for a in d.artes if daqui(a)]
    h = []
    if itens:
        h.append('<section class="literatura" id="literatura"><h2>Na literatura</h2><div class="grade-citacoes">'
                 + "".join(citacao(o, raiz) for o in itens) + "</div></section>")
    if artes:
        h.append(f'<section class="literatura" id="{"artes" if itens else "literatura"}"><h2>Na arte</h2><div class="grade-citacoes">'
                 + "".join(cartao_arte(a, raiz) for a in artes) + "</div></section>")
    return "".join(h)


GRUPOS_LITERATURA = [("romances", "Nos romances"), ("cronicas", "Nas crônicas"), ("cordel", "No cordel")]
GRUPOS_ARTES = [
    ("estacoes", "arte-estacoes", "Arte nas estações",
     "Murais, exposições e música nas estações e ao redor delas. Exposições acabam e murais desbotam: as datas dizem quando foi."),
    ("trens", "arte-trens", "Arte nos trens", ""),
    ("espacos", "arte-espacos", "Estações antigas que viraram espaço de arte", ""),
    ("musica", "musica", "Na música", ""),
]


def pagina_literatura(d):
    raiz = "../"
    nomes_linhas = {slug(l["nome"]): nome_linha(l["nome"]) for l in d.linhas}
    por_slug = {g["slug"]: g for g in d.estacoes}
    h = ['<header class="faixa" style="--cor:#CE0F2E;--cor-escuro:#CE0F2E"><div class="largura">',
         migalhas(raiz, [("O trem na literatura e nas artes", None)]),
         '<h1>O trem na literatura e nas artes</h1>'
         '<p class="endereco">O metrô e os VLTs do Ceará andam, em boa parte, sobre as linhas dos trens antigos. '
         'Esses trens passaram por romances, crônicas e cordéis, e as estações ganharam murais, exposições e música. '
         'Cada trecho foi conferido no texto original; cada obra de arte, numa fonte.</p>',
         '<nav aria-label="Nesta página" class="selos-texto"><a href="#romances">Romances</a> · <a href="#cronicas">Crônicas</a> · '
         '<a href="#cordel">Cordel</a> · <a href="#arte-estacoes">Arte nas estações</a> · <a href="#arte-trens">Nos trens</a> · '
         '<a href="#arte-espacos">Estações que viraram arte</a> · <a href="#musica">Música</a></nav>',
         '</div></header><main id="conteudo" class="largura">']
    for grupo, titulo in GRUPOS_LITERATURA:
        obras = [o for o in d.literatura if o.get("grupo") == grupo]
        if not obras:
            continue
        h.append(f'<section id="{grupo}"><h2>{titulo}</h2><div class="grade-citacoes">')
        for o in obras:
            onde = [f'<a href="{raiz}estacoes/{e}/">Estação {esc(por_slug[e]["nome"])}</a>' for e in o.get("estacoes", []) if e in por_slug]
            onde += [f'<a href="{raiz}linhas/{l}/">{esc(nomes_linhas[l])}</a>' for l in o.get("linhas", []) if l in nomes_linhas]
            bloco = citacao(o, raiz, completa=True)
            if onde:
                bloco = bloco.replace("</article>", f'<p class="selos-texto">No site: {" · ".join(onde)}</p></article>')
            h.append(bloco)
        h.append("</div></section>")
    for grupo, ident, titulo, intro in GRUPOS_ARTES:
        artes = [a for a in d.artes if a.get("grupo") == grupo]
        if not artes:
            continue
        h.append(f'<section id="{ident}"><h2>{titulo}</h2>' + (f"<p>{intro}</p>" if intro else "") + '<div class="grade-citacoes">')
        for a in artes:
            onde = [f'<a href="{raiz}estacoes/{e}/">Estação {esc(por_slug[e]["nome"])}</a>' for e in a.get("estacoes", []) if e in por_slug]
            onde += [f'<a href="{raiz}linhas/{l}/">{esc(nomes_linhas[l])}</a>' for l in a.get("linhas", []) if l in nomes_linhas]
            bloco = cartao_arte(a, raiz, completa=True)
            if onde:
                bloco = bloco.replace("</article>", f'<p class="selos-texto">No site: {" · ".join(onde)}</p></article>')
            h.append(bloco)
        h.append("</div></section>")
    if d.quem_da_nome:
        h.append('<section id="nomes"><h2>Quem dá nome às estações</h2><ul class="lista">')
        for e, q in d.quem_da_nome.items():
            if e in por_slug:
                h.append(f'<li><a href="{raiz}estacoes/{e}/"><strong>Estação {esc(por_slug[e]["nome"])}</strong></a> · {esc(q["texto"])}</li>')
        h.append("</ul></section>")
    if d.leitura:
        h.append('<section><h2>Leitura nas estações</h2><p>O próprio Metrofor já levou livros para os passageiros:</p><ul class="lista">')
        for x in d.leitura:
            h.append(f'<li><strong>{mes_ano(x["data"])}</strong> · {esc(x["texto"])} '
                     f'<a href="{esc(x["link"])}" target="_blank" rel="noopener">Notícia do Metrofor ›</a></li>')
        h.append("</ul></section>")
    h.append('<section><h2>Conhece outro?</h2><p>Um poema, conto, cordel, crônica, mural, música ou filme que fale do metrô, do VLT ou dos trens do Ceará? '
             f'<a href="{esc(WHATSAPP + "Metrô Ceará · literatura: ")}">Conte pelo WhatsApp</a>. '
             'As citações são trechos curtos, com o autor e a fonte; para ler a obra, siga o link de cada uma.</p></section>')
    h.append(chamada_app(raiz))
    h.append("</main>")
    return pagina(d, caminho="literatura/", titulo="O trem na literatura e nas artes do Ceará | Metrô Ceará",
                  descricao="Iracema, O Quinze, crônicas e cordel; murais, trens pintados, Chico da Silva, Belchior e a Estação das Artes: a cultura cearense nos trilhos do metrô e dos VLTs.",
                  corpo="\n".join(h))


# ---------- passeio pelo site, "Conheça o app" e "Neste site também tem"

# As paradas do passeio, em ordem. Daqui saem a página do passeio e o docs/site/passeio.js
# (a faixa "3 de 8" que aparece no topo de cada página para quem começou o passeio).
PASSEIO = [
    ("horarios/", "Horários agora", "o próximo metrô ou VLT de qualquer estação, sem instalar nada"),
    ("linhas/", "As linhas", "Sul, Oeste, Nordeste, VLT Aeroporto, Cariri e Sobral"),
    ("nomes-das-estacoes/", "Por que esses nomes?", "quem dá nome a cada estação"),
    ("fortaleza-de-metro/", "Fortaleza de metrô", "onde o metrô chega (e onde não chega)"),
    ("literatura/", "Na literatura e nas artes", "o trem nos livros, nas músicas e nos quadros"),
    ("passatempos/", "Passatempos", "caça-palavras e cruzadinha, um novo por dia"),
    ("conheca-o-app/", "Conheça o app", "o que ele faz além do horário"),
    ("historia/", "História do app", "como ele nasceu, feito por um passageiro"),
]

PASSEIO_JS = """// Gerado por tools/site.py (PASSEIO): não edite à mão.
// A faixa do passeio pelo site: só aparece para quem tocou numa parada da página
// "Passeio pelo site" (fica guardado só neste aparelho). Mostra em que parada a
// pessoa está, leva à próxima e o ✕ encerra. Carregada pelas páginas do site, pela
// lite (docs/horarios/) e pelos passatempos.
(() => {
  const PARADAS = __PARADAS__;
  const CHAVE = "passeio";
  const script = document.currentScript;
  if (!script) return;
  const raiz = new URL("../", script.src);
  const ler = () => { try { const n = parseInt(localStorage.getItem(CHAVE), 10); return n >= 0 && n < PARADAS.length ? n : null; } catch { return null; } };
  const guardar = (n) => { try { n === null ? localStorage.removeItem(CHAVE) : localStorage.setItem(CHAVE, String(n)); } catch { /* sem guardar, sem faixa */ } };

  // Tocar numa parada (na página do passeio ou na faixa) começa ou segue o passeio.
  document.addEventListener("click", (e) => {
    const a = e.target.closest && e.target.closest("[data-passeio]");
    if (a) guardar(parseInt(a.dataset.passeio, 10));
  });

  let atual = ler();
  if (atual === null) return;
  const caminho = location.pathname.startsWith(raiz.pathname)
    ? location.pathname.slice(raiz.pathname.length).replace(/index\\.html$/, "") : null;
  const aqui = PARADAS.findIndex((p) => p[0] === caminho);
  if (aqui >= 0) { atual = aqui; guardar(aqui); }
  const naParada = aqui >= 0;

  const estilo = document.createElement("style");
  estilo.textContent = `
    .passeio-faixa { position: sticky; top: 0; z-index: 30; display: flex; align-items: center; gap: 10px;
      background: #1b1a1f; color: #fff; padding: 9px 14px; font: 600 15px/1.3 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
    .topo .passeio-faixa { position: static; margin: 0 -16px; }
    .passeio-faixa .bolinhas { display: flex; gap: 4px; align-items: center; flex: none; }
    .passeio-faixa .bolinhas i { width: 9px; height: 9px; border-radius: 50%; border: 2px solid #fff; box-sizing: border-box; }
    .passeio-faixa .bolinhas i.feita { background: #fff; }
    .passeio-faixa .bolinhas i.aqui { width: 13px; height: 13px; background: #CE0F2E; border-color: #CE0F2E; }
    .passeio-faixa .conta { font-weight: 400; white-space: nowrap; }
    .passeio-faixa a { color: #fff; text-decoration: none; margin-left: auto; text-align: right; }
    .passeio-faixa button { background: none; border: 0; color: #fff; opacity: .75; font-size: 18px; padding: 0 2px 0 6px; cursor: pointer; }
    @media (max-width: 359px) { .passeio-faixa .bolinhas { display: none; } }`;
  document.head.appendChild(estilo);

  const faixa = document.createElement("div");
  faixa.className = "passeio-faixa";
  faixa.setAttribute("role", "navigation");
  faixa.setAttribute("aria-label", "Passeio pelo site");
  const bolinhas = PARADAS.map((_, i) => `<i class="${i < atual ? "feita" : i === atual ? "aqui" : ""}"></i>`).join("");
  const ultima = atual === PARADAS.length - 1;
  let link;
  if (!naParada) {
    link = `<a href="${new URL(PARADAS[atual][0], raiz)}" data-passeio="${atual}">Voltar ao passeio: ${PARADAS[atual][1]} ›</a>`;
  } else if (ultima) {
    link = `<a href="${new URL("passeio/", raiz)}" class="fim">Fim da linha! Ver o passeio ›</a>`;
  } else {
    link = `<a href="${new URL(PARADAS[atual + 1][0], raiz)}" data-passeio="${atual + 1}">Próxima: ${PARADAS[atual + 1][1]} ›</a>`;
  }
  faixa.innerHTML = `<span class="bolinhas" aria-hidden="true">${bolinhas}</span>`
    + `<span class="conta">${atual + 1} de ${PARADAS.length}</span>${link}`
    + `<button type="button" aria-label="Sair do passeio">✕</button>`;
  faixa.querySelector("button").addEventListener("click", () => { guardar(null); faixa.remove(); });
  faixa.querySelector(".fim")?.addEventListener("click", () => guardar(null));

  const topo = document.querySelector("nav.topo .largura") || null;
  if (topo) {
    faixa.style.flexBasis = "calc(100% + 32px)";
    topo.style.flexWrap = "wrap";
    topo.appendChild(faixa);
  } else {
    const cabeca = document.querySelector("body > header");
    if (cabeca) cabeca.after(faixa); else document.body.prepend(faixa);
  }
})();
"""


def passeio_js():
    paradas = [[c, t] for c, t, _ in PASSEIO]
    return PASSEIO_JS.replace("__PARADAS__", json.dumps(paradas, ensure_ascii=False))


def pagina_passeio(d):
    raiz = "../"
    h = ['<header class="faixa"><div class="largura">',
         migalhas(raiz, [("Passeio pelo site", None)]),
         "<h1>Passeio pelo site</h1>",
         f'<p class="endereco">{len(PASSEIO)} paradas, uns 10 minutos. Desce onde quiser: em cada página, uma faixa no topo '
         "mostra a parada e leva à próxima.</p></div></header>",
         '<main id="conteudo" class="largura"><section><ol class="passeio">']
    for i, (caminho, titulo, texto) in enumerate(PASSEIO):
        fim = i == len(PASSEIO) - 1
        rotulo = f"Parada {i + 1}" + (" · fim da linha" if fim else "")
        classe = ' class="fim"' if fim else ""
        h.append(f'<li{classe}><a href="{raiz}{caminho}" data-passeio="{i}">'
                 f'<span class="n">{rotulo}</span><strong>{esc(titulo)}</strong><small>{esc(texto)}</small></a></li>')
    h.append(f'</ol><p class="acoes"><a class="botao cheio" href="{raiz}{PASSEIO[0][0]}" data-passeio="0">Começar o passeio ›</a></p>'
             '<p class="dica">A faixa do passeio fica guardada só neste aparelho. O ✕ dela encerra o passeio.</p></section>')
    h.append("</main>")
    return pagina(d, caminho="passeio/", titulo="Passeio pelo site | Metrô Ceará",
                  descricao="Um passeio pelo guia do metrô e do VLT do Ceará em 8 paradas: horários, linhas, a origem dos nomes das estações, "
                            "Fortaleza de metrô, literatura, passatempos e o app.",
                  corpo="\n".join(h))


# O que o app faz além do horário: os mesmos 8 do "Conheça o app" do Mais (app e lite).
# "onde": só no Android ou também na versão lite (o "Horários agora"), para quem tem iPhone saber.
RECURSOS_APP = [
    ("🏠", "Casa e Trabalho", "Marque onde você mora e onde trabalha ou estuda. A tela inicial mostra qual metrô pegar na ida e na volta.",
     "tela-1.jpg", "Tela inicial com Casa e Trabalho no topo", "Android e versão lite"),
    ("🔔", "Aviso na hora de descer", "Acompanha o caminho e avisa antes da sua estação, mesmo com a tela desligada. "
     "Se quiser, mostra e fala cada estação. Em teste.",
     "tela-3.jpg", "Trajeto da viagem com o aviso para descer", "Só no Android"),
    ("💬", "Avisar alguém", "Mande por mensagem a que horas você chega, estação por estação, pela tabela de horários.",
     None, None, "Android e versão lite"),
    ("⏰", "Hora de sair", "Toque no sininho de um horário e o app avisa quando for hora de sair de casa, nos dias que você escolher. "
     "Na versão lite, vira um lembrete na agenda.", "tela-5.jpg", "Horários de uma estação com o aviso da hora de sair", "Android e versão lite"),
    ("📱", "Na tela do celular", "Ponha os próximos horários da sua estação na tela inicial do celular, sem abrir o app.",
     "tela-4.jpg", "Widgets na tela inicial com os próximos horários", "Só no Android"),
    ("🚲", "Bike no metrô", "Mostra em que horários pode embarcar com a bicicleta em cada estação.", None, None, "Android e versão lite"),
    ("📢", "Dias especiais e domingo", "Quando o Metrofor muda o horário (feriado, eleição, ENEM), o aviso aparece no topo; toque nele para ver cada linha. "
     "No domingo comum, mostra que não tem operação.", None, None, "Android e versão lite"),
    ("💜", "Nina", "Um toque abre o WhatsApp da Super NINA, o canal de denúncia de importunação sexual no metrô e nos VLTs de Fortaleza e região. "
     "No app aparece só o nome Nina, para ser discreto. Como funciona e o vagão feminino: na página Vagão feminino e Nina.", None, None, "Android e versão lite"),
]
RECURSOS_APP.insert(1, ("🔁", "Para onde você vai?", "Diga o destino e o app monta a viagem, com a integração entre as linhas e a hora de cada trecho.",
                        "tela-6.jpg", "Viagem de São Benedito a Papicu com a integração em Parangaba", "Android e versão lite"))


def pagina_conheca_app(d):
    raiz = "../"
    h = ['<header class="faixa"><div class="largura">',
         migalhas(raiz, [("Conheça o app", None)]),
         "<h1>Conheça o app</h1>",
         f'<p class="endereco">{len(RECURSOS_APP)} coisas que ele faz além do horário. Grátis, sem anúncios e sem cadastro.</p>'
         "</div></header>",
         '<main id="conteudo" class="largura"><section class="recursos">']
    for emoji, titulo, texto, img, alt, onde in RECURSOS_APP:
        figura = (f'<img src="{raiz}img/{img}" alt="{esc(alt)}" loading="lazy" width="96" height="170">' if img
                  else f'<span class="recurso-emoji" aria-hidden="true">{emoji}</span>')
        h.append(f'<article class="recurso">{figura}<div><h3>{"" if img is None else emoji + " "}{esc(titulo)}</h3>'
                 f'<p>{esc(texto)}</p><span class="onde">{esc(onde)}</span></div></article>')
    h.append("</section>")
    h.append(f'<aside class="chamada"><div><h2>Experimente agora</h2><p>A <strong>versão lite</strong> abre no navegador, em qualquer celular '
             f'(iPhone também). O <strong>app para Android</strong> tem tudo, com o aviso na hora de descer (em teste) e o widget.</p></div>'
             f'<p class="acoes"><a class="botao" href="{raiz}horarios/">▶ Abrir a versão lite</a>'
             f'<a class="botao vazado-escuro" href="{raiz}play/?de=conheca-o-app">App para Android</a></p></aside>')
    h.append("</main>")
    return pagina(d, caminho="conheca-o-app/", titulo="Conheça o app Metrô Ceará: o que ele faz além do horário",
                  descricao="Casa e Trabalho, aviso na hora de descer (em teste), avisar alguém, hora de sair, widget, bike no metrô, "
                            "dias especiais e Nina: o que o app de horários do metrô e VLT do Ceará faz.",
                  corpo="\n".join(h))


# ---------- notícias do site (tools/site_noticias.json, 23/12/2026)

NOTICIAS = os.path.join(RAIZ, "tools", "site_noticias.json")


def carregar_noticias():
    try:
        with open(NOTICIAS, encoding="utf-8") as fh:
            return json.load(fh).get("noticias", [])
    except (OSError, ValueError):
        return []


def data_noticia(iso):
    meses = ["janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto",
             "setembro", "outubro", "novembro", "dezembro"]
    a, m, d = iso.split("-")
    return f"{int(d)} de {meses[int(m) - 1]} de {a}"


def paragrafo_noticia(t):
    """'Rótulo: resto' vira <strong>Rótulo:</strong> resto, se o rótulo for curto."""
    rotulo, _, resto = t.partition(": ")
    if resto and len(rotulo) <= 40 and "." not in rotulo:
        return f"<p><strong>{esc(rotulo)}:</strong> {esc(resto)}</p>"
    return f"<p>{esc(t)}</p>"


def pagina_noticias(d, noticias):
    raiz = "../"
    h = ['<header class="faixa"><div class="largura">', migalhas(raiz, [("Notícias", None)]),
         "<h1>Notícias</h1>",
         '<p class="endereco">Notícias do app Metrô Ceará, feito por um passageiro. Não são notícias do Metrofor: '
         f'as dele ficam no <a href="https://www.ce.gov.br/metrofor/" target="_blank" rel="noopener">site do Metrofor</a> '
         "e aparecem como avisos no app.</p>",
         "</div></header>", '<main id="conteudo" class="largura"><section><ul class="lista">']
    for n in noticias:
        h.append(f'<li><a href="{esc(n["slug"])}/"><strong>{esc(n["titulo"])}</strong></a>'
                 f'<br><span class="dica">{esc(data_noticia(n["data"]))}</span><br>{esc(n.get("resumo", ""))}</li>')
    h.append("</ul></section></main>")
    return pagina(d, caminho="noticias/", titulo="Notícias | Metrô Ceará",
                  descricao="Notícias do app Metrô Ceará, de horários do metrô e VLT do Ceará: o que muda no app e por quê.",
                  corpo="\n".join(h))


def pagina_noticia(d, n):
    raiz = "../../"
    h = ['<header class="faixa"><div class="largura">',
         migalhas(raiz, [("Notícias", f"{raiz}noticias/"), (n["titulo"], None)]),
         f"<h1>{esc(n['titulo'])}</h1>",
         f'<p class="endereco">Notícia do app Metrô Ceará, não do Metrofor · {esc(data_noticia(n["data"]))}</p>',
         "</div></header>", '<main id="conteudo" class="largura"><section>']
    h += [paragrafo_noticia(t) for t in n.get("texto", [])]
    links = []
    for i, l in enumerate(n.get("links", [])):
        url = l["url"] if l["url"].startswith("https://") else raiz + l["url"]
        alvo = ' target="_blank" rel="noopener"' if l["url"].startswith("https://") else ""
        links.append(f'<a class="botao{"" if i == 0 else " vazado-escuro"}" href="{esc(url)}"{alvo}>{esc(l["texto"])}</a>')
    if links:
        h.append(f'<p class="acoes">{" ".join(links)}</p>')
    h.append(f'<p><a href="{raiz}noticias/">‹ Todas as notícias</a></p></section></main>')
    return pagina(d, caminho=f"noticias/{n['slug']}/", titulo=f"{n['titulo']} | Metrô Ceará",
                  descricao=n.get("resumo", ""), corpo="\n".join(h))


def pagina_mudou_para(para, titulo):
    """Endereço antigo que passou para outro (redireciona e não entra na busca)."""
    return (f'<!doctype html><html lang="pt-BR"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">'
            f'<title>{esc(titulo)} | Metrô Ceará</title>'
            f'<link rel="canonical" href="{SITE}{para}"><meta http-equiv="refresh" content="0; url=../../{para}">'
            f'<meta name="robots" content="noindex"></head><body><p><a href="../../{para}">{esc(titulo)}</a></p></body></html>\n')


# ---------- Nina e vagão feminino (tools/site_nina.json)

def fonte_link(n, chave):
    f = n["fontes"][chave]
    return f'<a href="{esc(f["link"])}" target="_blank" rel="noopener">{esc(f["texto"])}</a>'


def com_fonte(n, item, tag="p"):
    """Uma frase e, logo depois, de onde ela veio."""
    return f'<{tag}>{esc(item["texto"])} <span class="dica">Fonte: {fonte_link(n, item["fonte"])}</span></{tag}>'


def varios_com_fonte(n, lista, tag="p"):
    """Frases seguidas da mesma fonte: o "Fonte:" vai só na última delas, para não repetir."""
    h = []
    for i, x in enumerate(lista):
        if i + 1 < len(lista) and lista[i + 1]["fonte"] == x["fonte"]:
            h.append(f"<{tag}>{esc(x['texto'])}</{tag}>")
        else:
            h.append(com_fonte(n, x, tag))
    return "".join(h)


def numeros_com_fonte(n, lista):
    h = ['<div class="numeros">']
    for x in lista:
        h.append(f'<p class="numero"><strong>{esc(x["valor"])}</strong><span>{esc(x["rotulo"])}</span>'
                 f'<span class="dica">{fonte_link(n, x["fonte"])}</span></p>')
    h.append("</div>")
    return "".join(h)


def pagina_nina(d):
    raiz = "../"
    n = d.nina
    ni, va, rede = n["nina"], n["vagao"], n["rede"]
    whats = d.regras.get("nina", {}).get("whatsapp", "5585933007001")
    fone = f"({whats[2:4]}) {whats[4:9]}-{whats[9:]}"
    sul = linha_por_nome(d, "Linha Sul")
    cor = "#6b4a9e"  # o roxo do rostinho da Nina no app
    h = [f'<header class="faixa" style="--cor:{cor};--cor-escuro:#4a3270"><div class="largura">',
         migalhas(raiz, [("Vagão feminino e Nina", None)]),
         '<p class="sobretitulo">Metrô e VLT · Fortaleza e região</p><h1>Vagão feminino e Nina</h1>',
         '<p class="endereco">Como funciona o vagão só para mulheres da Linha Sul, como denunciar importunação sexual no metrô e no VLT '
         'e onde pedir apoio. Tudo com a fonte ao lado.</p>',
         f'<p class="acoes"><a class="botao" href="https://wa.me/{esc(whats)}" target="_blank" rel="noopener">💬 Super NINA no WhatsApp: {esc(fone)}</a></p>',
         '</div></header><main id="conteudo" class="largura">',
         f'<p class="tur-aviso"><strong>Está acontecendo agora?</strong> Procure na hora um funcionário do trem ou da estação, ou peça a alguém que avise. '
         f'A Super NINA registra a denúncia, mas não chama ninguém na hora. <span class="dica">Fonte: {fonte_link(n, ni["nao_aciona"]["fonte"])}</span></p>',
         '<p class="dica">Nesta página: <a href="#vagao">Vagão feminino</a> · <a href="#nina">Super NINA</a> · <a href="#passo-a-passo">Passo a passo</a> · '
         '<a href="#videos">Vídeos</a> · <a href="#apoio">Onde pedir apoio</a> · <a href="#fontes">Fontes</a></p>']

    # Vagão feminino
    estilo = f' style="--cor:{d.cor(sul)};--cor-escuro:{d.cor(sul, True)}"' if sul else ""
    h.append(f'<section id="vagao"{estilo}><h2>🚺 Vagão feminino {selo(d, sul, raiz) if sul else ""}</h2>')
    h.append('<ul class="lista">' + varios_com_fonte(n, va["regras"], "li") + "</ul>")
    h.append(com_fonte(n, va["onde_nao"]))
    h.append(f'<p>{esc(va["no_app"])} Os horários da bike estão na página de cada estação, como a de '
             f'<a href="{raiz}estacoes/parangaba/">Parangaba</a>.</p>')
    h.append("<h3>Na prática</h3>" + varios_com_fonte(n, va["fiscalizacao"]))
    h.append("<h3>Se passar mal</h3>" + varios_com_fonte(n, va["passou_mal"]))
    h.append("<h3>Números</h3>" + numeros_com_fonte(n, va["numeros"])
             + f'<p class="dica">{esc(va["numeros_aviso"])} Fonte: {fonte_link(n, va["numeros_aviso_fonte"])}.</p>')
    h.append('<div class="grade-citacoes">')
    for f in va["falas"]:
        h.append(f'<article class="citacao"><blockquote><p>“{esc(f["trecho"])}”</p></blockquote>'
                 f'<p class="citacao-autor">{esc(f["quem"])}</p><p class="dica">{fonte_link(n, f["fonte"])}</p></article>')
    h.append("</div></section>")

    # Super NINA
    h.append('<section id="nina"><h2>💜 Super NINA</h2>'
             f'<p class="acoes"><a class="botao" href="https://wa.me/{esc(whats)}" target="_blank" rel="noopener">💬 Abrir a Super NINA no WhatsApp</a></p>')
    h.append(varios_com_fonte(n, ni["o_que_e"] + [ni["tambem_por"]]))
    h.append(f'<p>No <a href="{raiz}conheca-o-app/">app Metrô Ceará</a> e na <a href="{raiz}horarios/">versão lite</a>, o item <strong>Nina</strong> '
             '(na barra de baixo e no Mais) abre direto essa conversa no WhatsApp. Aparece só o nome, para ser discreto para quem olha a tela, '
             'e só para quem está perto das linhas de Fortaleza e região. O app não vê nem guarda nada do que você escreve lá: a conversa é com a Super NINA.</p>')
    h.append("</section>")

    h.append('<section id="passo-a-passo"><h2>Passo a passo</h2><ol class="tur-passos">')
    for i, p in enumerate(ni["passos"], start=1):
        h.append(f'<li style="--cl:{cor}"><span class="tur-n">{i}</span><h3>{esc(p["titulo"])}</h3><p>{esc(p["texto"])}</p>'
                 f'<p class="dica">Fonte: {fonte_link(n, p["fonte"])}</p></li>')
    h.append("</ol>" + com_fonte(n, ni["lei"]) + "</section>")

    h.append(f'<section id="historia-nina"><h2>De onde veio a Nina</h2><ol class="linha-tempo" style="--cor:{cor}">')
    for x in ni["historia"]:
        h.append(f'<li><p class="dia"><time>{esc(x["quando"])}</time></p><p>{esc(x["texto"])} <span class="dica">Fonte: {fonte_link(n, x["fonte"])}</span></p></li>')
    h.append("</ol></section>")

    h.append('<section id="numeros-nina"><h2>O que os números dizem</h2>' + numeros_com_fonte(n, ni["numeros"])
             + f'<p class="dica">{esc(ni["numeros_aviso"])} Fonte: {fonte_link(n, ni["numeros_aviso_fonte"])}.</p></section>')

    em = n["estacao_da_mulher"]
    h.append(f'<section id="estacao-da-mulher"><h2>Estação da Mulher, na Parangaba</h2><p>{esc(em["texto"])}</p>'
             f'<p class="dica">{esc(em["aviso"])} Fonte: {fonte_link(n, em["fonte"])} · <a href="{raiz}estacoes/{em["estacao"]}/">Estação Parangaba ›</a></p></section>')

    # Vídeos
    h.append(f'<section class="videos" id="videos"><h2>Vídeos <span class="dica">· {len(n["videos"])}</span></h2><div class="grade-videos">')
    for v in n["videos"]:
        h.append(video_tocador(v, raiz).replace("</figcaption>", f'<br><span class="dica">{esc(v["resumo"])}</span></figcaption>'))
    h.append("</div>" + AVISO_VIDEOS + "</section>")

    # Fotos: só as livres (Commons) ficam no site; as oficiais, no link
    por_slug = {g["slug"]: g for g in d.estacoes}
    h.append('<section class="fotos" id="fotos"><h2>Fotos</h2><div class="grade-fotos">')
    for est, arquivo in n["fotos"]["estacoes"]:
        f = next((x for x in d.fotos.get(est, []) if x["arquivo"] == arquivo), None)
        if not f or est not in por_slug:
            continue
        src = f'{raiz}img/estacoes/{f["arquivo"]}'
        lic = esc(f["licenca"])
        if f.get("licenca_url"):
            lic = f'<a href="{esc(f["licenca_url"])}" target="_blank" rel="noopener license">{lic}</a>'
        nome = por_slug[est]["nome"]
        h.append(f'<figure><a href="{src}"><img src="{src}" alt="Plataforma da estação {esc(nome)}, Linha Sul" width="{f["largura"]}" height="{f["altura"]}" loading="lazy" decoding="async"></a>'
                 f'<figcaption><a href="{raiz}estacoes/{est}/">{esc(nome)}</a> · <a href="{esc(f["pagina"])}" target="_blank" rel="noopener">{esc(f["autor"])}</a> · {lic}</figcaption></figure>')
    h.append('</div><p class="dica">Plataformas da Linha Sul, fotos do Wikimedia Commons (de quem fotografou e liberou o uso). '
             'Não achamos foto de uso livre do vagão feminino nem da campanha da Super NINA; as fotos oficiais ficam nas notícias do Metrofor e não são copiadas para cá:</p><ul class="lista">')
    h += [f'<li><a href="{esc(n["fontes"][o["fonte"]]["link"])}" target="_blank" rel="noopener">{esc(o["texto"])}</a></li>' for o in n["fotos"]["oficiais"]]
    h.append("</ul></section>")

    # Rede de apoio
    h.append(f'<section id="apoio"><h2>Onde pedir apoio</h2><p>Lugares públicos de acolhimento, orientação e atendimento especializado, '
             f'na lista que o Metrofor publicou. <span class="dica">Fonte: {fonte_link(n, rede["fonte"])}</span></p><div class="duas-colunas">')
    for c in rede["cidades"]:
        h.append(f'<div><h3>{esc(c["cidade"])}</h3><ul class="lista">')
        for l in c["lugares"]:
            tels = " · ".join(f'<a href="tel:+55{re.sub(r"[^0-9]", "", t)}">{esc(t)}</a>' for t in l["telefones"])
            h.append(f'<li><strong>{esc(l["nome"])}</strong><br>{esc(l["endereco"])}<br>{tels}</li>')
        h.append("</ul></div>")
    h.append('</div><ul class="lista">' + "".join(com_fonte(n, x, "li") for x in rede["outros"]) + "</ul></section>")

    # Transparência
    h.append(f'<section id="fontes"><h2>Fontes e como esta página foi feita</h2>'
             f'<p>Este site é independente, feito por um passageiro: <strong>não é o Metrofor, nem a Etufor, nem a Secretaria das Mulheres</strong>, '
             f'e não recebe denúncias. Cada informação acima tem a sua fonte ao lado; aqui estão todas juntas, conferidas em {esc(n["conferido"])}. '
             'Os números de jornal vêm de dados da Etufor, do Metrofor e da Secretaria da Mulher, e as matérias podem divergir entre si: '
             'quando divergem, fica a versão do Metrofor.</p><ul class="lista">')
    h += [f'<li><a href="{esc(f["link"])}" target="_blank" rel="noopener">{esc(f["texto"])}</a></li>' for f in n["fontes"].values()]
    h.append('</ul><p class="dica">Achou algo desatualizado? Conte pelo WhatsApp do rodapé.</p></section>')
    h.append("</main>")
    return pagina(d, caminho="mulheres/", titulo="Vagão feminino e Nina: metrô e VLT de Fortaleza | Metrô Ceará",
                  descricao=f"Como funciona o vagão feminino da Linha Sul do metrô de Fortaleza, como denunciar importunação sexual no metrô e nos VLTs "
                            f"pela Super NINA (WhatsApp {fone}) e onde pedir apoio, com a fonte de cada informação.",
                  corpo="\n".join(h), tema=cor, scripts=SCRIPT_VIDEO.format(raiz=raiz))


def primeira_frase(texto, limite=95):
    frase = re.split(r"(?<=[.!?])\s", texto, maxsplit=1)[0]
    return frase if len(frase) <= limite else frase[:limite].rsplit(" ", 1)[0] + "…"


def neste_site(d, grupo, raiz):
    """O pé da página da estação: para quem chegou pelo Google direto aqui, o que mais tem no site."""
    itens = []
    linha, stop = grupo["linhas"][0]
    ordem = d.estacoes_da_linha(linha)
    i = ordem.index(stop)
    j = i + 1 if i + 1 < len(ordem) else i - 1
    if 0 <= j < len(ordem) and j != i:
        vizinha = d.por_stop[ordem[j]]
        ponta = d.por_stop[ordem[-1] if j > i else ordem[0]]["nome"]
        itens.append(("🚉", f"Estação vizinha: {vizinha['nome']}", f"na {nome_linha(linha['nome'])}, sentido {ponta}",
                      f"estacoes/{vizinha['slug']}/"))
    outras = sorted(s for s in d.nomes if s != grupo["slug"] and s in {g["slug"] for g in d.estacoes})
    if outras:
        s = outras[sum(map(ord, grupo["slug"])) % len(outras)]
        nome_outra = next(g["nome"] for g in d.estacoes if g["slug"] == s)
        itens.append(("✍️", "Os nomes de todas as estações", f"{nome_outra}: {primeira_frase(d.nomes[s]['texto'])}",
                      f"nomes-das-estacoes/#{s}"))
    itens.append(("🎨", "O trem na literatura e nas artes", "livros, músicas e quadros com os trilhos do Ceará", "literatura/"))
    if grupo["sistema"] == "Fortaleza" and d.turismo:
        itens.append(("🧭", "Fortaleza de metrô", "passeios de metrô e VLT, e onde os trilhos não chegam", "fortaleza-de-metro/"))
    else:
        itens.append(("📱", "Conheça o app", "o que ele faz além do horário", "conheca-o-app/"))
    itens.append(("🚇", "Passeio pelo site", f"{len(PASSEIO)} paradas para ver tudo o que tem aqui", "passeio/"))
    return ('<section class="neste-site" id="neste-site"><h2>Neste site também tem</h2>'
            + "".join(f'<a href="{raiz}{href}"><span class="e" aria-hidden="true">{e}</span><span><strong>{esc(t)}</strong>'
                      f'<small>{esc(sub)}</small></span></a>' for e, t, sub, href in itens)
            + "</section>")


def surpresas(d):
    """O 🎲 da página principal: um nome de estação ou um trecho de literatura, sorteado pelo inicio.js."""
    nomes = {g["slug"]: g["nome"] for g in d.estacoes}
    itens = [f"estacoes/{s}/#nome" for s in sorted(d.nomes) if s in nomes]
    itens += [f"literatura/#{o['id']}" for o in d.literatura if o.get("id")]
    return (f'<a class="surpresa" href="nomes-das-estacoes/" data-itens="{esc(json.dumps(itens))}">'
            "🎲 Me mostre algo que eu não sei</a>")


def chamada_app(raiz):
    return (f'<aside class="chamada"><div><h2>Leve no bolso</h2><p>Na <strong>versão lite</strong>, a próxima partida da estação mais perto, '
            f'em qualquer celular, sem instalar. O <strong>app para Android</strong> também avisa a hora de descer (em teste).</p></div>'
            f'<p class="acoes"><a class="botao" href="{raiz}horarios/">Abrir a versão lite</a><a class="botao vazado-escuro" href="{raiz}#baixar">App para Android</a></p></aside>')


# ---------- página da linha

def pagina_linha(d, linha):
    raiz = "../../"
    nome = nome_linha(linha["nome"])
    cor, cor_e = d.cor(linha), d.cor(linha, True)
    ordem = d.estacoes_da_linha(linha)
    veic = veiculo(linha["nome"])
    sistema = SISTEMA.get(linha["id"], "Fortaleza")
    viagens = sum(len(s["viagens"]) for s in linha["sentidos"])
    duracoes = [max(m for m in v if m is not None) - min(m for m in v if m is not None)
                for s in linha["sentidos"] for v in s["viagens"] if v[0] is not None and v[-1] is not None]
    duracao = round(statistics.median(duracoes)) if duracoes else None
    passagem = d.passagem(linha)

    h = [f'<header class="faixa" style="--cor:{cor};--cor-escuro:{cor_e}"><div class="largura">',
         migalhas(raiz, [("Linhas", "linhas/"), (nome, None)]),
         f'<p class="sobretitulo">{"Metrô" if veic == "metrô" else "VLT"} · {esc(sistema)}</p>',
         f"<h1>{esc(nome)}</h1>",
         f'<p class="endereco">{esc(linha["descricao"])}</p>',
         epigrafe(d, slug(linha["nome"])),
         '<div class="numeros claros">',
         f'<p class="numero"><strong>{len(ordem)}</strong><span>estações</span></p>']
    if duracao:
        h.append(f'<p class="numero"><strong>~{duracao} min</strong><span>de ponta a ponta</span></p>')
    h.append(f'<p class="numero"><strong>{viagens}</strong><span>viagens por dia útil</span></p>')
    if passagem:
        h.append(f'<p class="numero"><strong>{esc(passagem.split(",")[0] if passagem.startswith("Gratuit") else passagem.split(" (")[0].split(" ·")[0])}</strong><span>passagem</span></p>')
    h.append("</div></div></header>")
    h.append('<main id="conteudo" class="largura">')
    if passagem:
        h.append(f"<p><strong>Passagem:</strong> {esc(passagem)}.</p>")

    # Trilho vertical com todas as estações
    h.append(f'<div class="duas-colunas"><section><h2>Estações</h2><ol class="trilho" style="--cor:{cor};--cor-escuro:{cor_e}">')
    for j, stop in enumerate(ordem):
        g = d.por_stop[stop]
        marcas = []
        outras = [l for l, _ in g["linhas"] if l["id"] != linha["id"]]
        for l in outras:
            marcas.append(selo(d, l, raiz, False))
        if g["info"].get("subterranea"):
            marcas.append('<span class="marca-texto">subterrânea</span>')
        if g["info"].get("acesso", {}).get("elevador"):
            marcas.append('<span class="marca-texto">elevador</span>')
        if tem_literatura(d, g["slug"]):
            marcas.append(f'<a class="marca-texto marca-livro" href="{raiz}estacoes/{g["slug"]}/#literatura" title="Aparece na literatura ou na arte">📖 cultura</a>')
        classe = ' class="ponta"' if j in (0, len(ordem) - 1) else ""
        h.append(f'<li{classe}><a href="{raiz}estacoes/{g["slug"]}/">{esc(g["nome"])}</a> {" ".join(marcas)}</li>')
    h.append("</ol></section>")

    # Horários por sentido
    h.append("<section><h2>Horários</h2>")
    for s in sorted(linha["sentidos"], key=lambda s: s["id"]):
        origem = s["estacoes"][0]
        util = d.partidas(d.util, linha["id"], s["id"], origem)
        sab = d.partidas(d.sabado, linha["id"], s["id"], origem)
        iv = texto_intervalo(util)
        h.append(f'<article class="cartao" style="--cor:{cor};--cor-escuro:{cor_e}"><h3>Sentido {esc(nome_estacao(s["destino"]))}</h3>'
                 f'<p class="dica">Saindo de {esc(d.por_stop[origem]["nome"])}</p><table class="horarios"><thead><tr><th></th><th>Primeiro</th><th>Último</th></tr></thead><tbody>'
                 + (f"<tr><th>Segunda a sexta</th><td>{hora(util[0])}</td><td>{hora(util[-1])}</td></tr>" if util else
                    '<tr><th>Segunda a sexta</th><td colspan="2">sem viagens publicadas</td></tr>')
                 + (f"<tr><th>Sábado</th><td>{hora(sab[0])}</td><td>{hora(sab[-1])}</td></tr>" if sab else
                    '<tr><th>Sábado</th><td colspan="2">sem viagens publicadas</td></tr>')
                 + '<tr><th>Domingo</th><td colspan="2">sem operação</td></tr></tbody></table>'
                 + (f'<p class="dica">Nos dias úteis, passa {esc(iv)}.</p>' if iv else "") + "</article>")
    pico = d.regras.get("pico", {})
    if pico.get("faixas"):
        faixas = " e ".join(f"das {a[:2].lstrip('0')}h às {b[:2].lstrip('0')}h" for a, b in pico["faixas"])
        h.append(f'<p class="dica">Horários mais cheios: {faixas} (Relatório de Demanda do Metrofor, 2025).</p>')
    h.append("<p class=\"dica\">Domingo: o metrô e o VLT só circulam em dias especiais (eleição, ENEM, eventos), "
             "quando o Metrofor anuncia.</p></section></div>")

    videos = videos_da_linha(d, linha, raiz)
    if videos:
        h.append(videos)
    h.append(literatura_de(d, raiz, linha=slug(linha["nome"])))
    outras = [l for l in d.linhas if l["id"] != linha["id"]]
    h.append('<section><h2>Outras linhas</h2><p class="selos">' + "".join(selo(d, l, raiz) for l in outras) + "</p></section>")
    h.append(chamada_app(raiz))
    h.append("</main>")

    pontas = f"{d.por_stop[ordem[0]]['nome']} a {d.por_stop[ordem[-1]]['nome']}"
    descricao = (f"{nome} ({'metrô' if veic == 'metrô' else 'VLT'} de {sistema}): as {len(ordem)} estações de {pontas}, "
                 f"primeiro e último horário, intervalo e passagem.")
    return pagina(d, caminho=f"linhas/{slug(linha['nome'])}/", titulo=f"{nome} — estações e horários | Metrô Ceará",
                  descricao=descricao, corpo="\n".join(h), tema=cor,
                  scripts=SCRIPT_VIDEO.format(raiz=raiz) if videos else "")


# ---------- índices

def indice_estacoes(d):
    raiz = "../"
    h = ['<header class="faixa" style="--cor:#CE0F2E;--cor-escuro:#CE0F2E"><div class="largura">',
         migalhas(raiz, [("Estações", None)]),
         f"<h1>Estações</h1><p class=\"endereco\">As {len(d.estacoes)} estações de metrô e VLT de Fortaleza, do Cariri e de Sobral.</p>",
         '<p><input class="filtro" type="search" placeholder="Procurar estação…" aria-label="Procurar estação" data-filtro></p>',
         '</div></header><main id="conteudo" class="largura">']
    for sistema in ORDEM_SISTEMAS:
        linhas = [l for l in d.linhas if SISTEMA.get(l["id"]) == sistema]
        h.append(f"<section><h2>{esc(sistema)}</h2><div class=\"colunas-linhas\">")
        for linha in linhas:
            h.append(f'<div class="bloco-linha">{selo(d, linha, raiz)}<ol class="trilho" style="--cor:{d.cor(linha)};--cor-escuro:{d.cor(linha, True)}">')
            ordem = d.estacoes_da_linha(linha)
            for j, stop in enumerate(ordem):
                g = d.por_stop[stop]
                classe = ' class="ponta"' if j in (0, len(ordem) - 1) else ""
                h.append(f'<li{classe} data-nome="{esc(slug(g["nome"]))}"><a href="{g["slug"]}/">{esc(g["nome"])}</a></li>')
            h.append("</ol></div>")
        h.append("</div></section>")
    h.append("</main>")
    # ?q= vem da busca da página principal, quando o texto não é o nome exato de uma estação.
    script = ("<script>const f=document.querySelector('[data-filtro]');const filtrar=()=>{const q=f.value.normalize('NFD')"
              ".replace(/[\\u0300-\\u036f]/g,'').toLowerCase().replace(/[^a-z0-9]+/g,'-').replace(/^-|-$/g,'');"
              "document.querySelectorAll('li[data-nome]').forEach(li=>li.hidden=!!q&&!li.dataset.nome.includes(q))};"
              "f.addEventListener('input',filtrar);const q=new URLSearchParams(location.search).get('q');if(q){f.value=q;filtrar()}</script>\n")
    return pagina(d, caminho="estacoes/", titulo="Estações de metrô e VLT do Ceará — horários e endereços | Metrô Ceará",
                  descricao="Todas as estações do metrô e do VLT de Fortaleza, Cariri e Sobral: horários, endereço, passagem, acessibilidade e o que tem perto.",
                  corpo="\n".join(h), scripts=script)


def indice_linhas(d):
    raiz = "../"
    h = ['<header class="faixa" style="--cor:#CE0F2E;--cor-escuro:#CE0F2E"><div class="largura">',
         migalhas(raiz, [("Linhas", None)]),
         f'<h1>Linhas</h1><p class="endereco">{len(d.linhas)} linhas de metrô e VLT em três cidades.</p></div></header>',
         '<main id="conteudo" class="largura">']
    for sistema in ORDEM_SISTEMAS:
        h.append(f'<section><h2>{esc(sistema)}</h2><div class="grade-cartoes">')
        for linha in [l for l in d.linhas if SISTEMA.get(l["id"]) == sistema]:
            ordem = d.estacoes_da_linha(linha)
            p = d.passagem(linha)
            h.append(f'<a class="cartao cartao-link" style="--cor:{d.cor(linha)};--cor-escuro:{d.cor(linha, True)}" href="{slug(linha["nome"])}/">'
                     f'<p class="cartao-linha">{"Metrô" if veiculo(linha["nome"]) == "metrô" else "VLT"}</p>'
                     f'<h3>{esc(nome_linha(linha["nome"]))}</h3>'
                     f'<p>{esc(d.por_stop[ordem[0]]["nome"])} ⟷ {esc(d.por_stop[ordem[-1]]["nome"])}</p>'
                     f'<p class="dica">{len(ordem)} estações' + (f" · {esc(p.split(' ·')[0])}" if p else "") + "</p></a>")
        if sistema == "Fortaleza" and d.turismo.get("linha_leste"):
            ll = d.turismo["linha_leste"]
            h.append(f'<a class="cartao cartao-link" style="--cor:{ll["cor"]};--cor-escuro:{ll["cor"]}" href="linha-leste/">'
                     f'<p class="cartao-linha">Metrô · em obras</p><h3>Linha Leste</h3><p>Chico da Silva ⟷ Papicu</p>'
                     f'<p class="dica">{len(ll["estacoes"])} estações previstas · {esc(ll["previsao"])}</p></a>')
        h.append("</div></section>")
    h.append("</main>")
    return pagina(d, caminho="linhas/", titulo="Linhas de metrô e VLT do Ceará | Metrô Ceará",
                  descricao="As linhas do metrô e do VLT de Fortaleza, Cariri e Sobral: estações, horários e passagem de cada uma.",
                  corpo="\n".join(h))


# ---------- perguntas frequentes

def hora_falada(h):
    """"09:00" -> "9h"; "16:30" -> "16h30"."""
    hh, mm = h.split(":")
    return f"{int(hh)}h" + ("" if mm == "00" else mm)


def janelas_bike(janelas):
    if not janelas:
        return "não pode"
    return " e ".join(f"a partir das {hora_falada(a)}" if b is None else f"das {hora_falada(a)} às {hora_falada(b)}" for a, b in janelas)


def juntar(nomes):
    nomes = list(nomes)
    return nomes[0] if len(nomes) == 1 else ", ".join(nomes[:-1]) + " e " + nomes[-1]


def linha_de_fonte(d, ids):
    """De onde veio a resposta (regras.json "fontes"), com o link e a data da conferência."""
    partes = []
    for i in ids:
        f = d.regras.get("fontes", {}).get(i)
        if not f:
            continue
        nome = esc(f["fonte"])
        if f.get("link"):
            nome = f'<a href="{esc(f["link"])}" target="_blank" rel="noopener">{nome}</a>'
        quando = "acompanhado todo dia" if f.get("diario") else (f"conferido em {mes_ano(f['conferido'])}" if f.get("conferido") else "")
        partes.append(("" if f.get("tipo") == "app" else "Fonte: ") + nome + (f" · {quando}" if quando else ""))
    return "".join(f'<p class="dica">{p}</p>' for p in partes)


def tabela_horarios_linhas(d, raiz):
    """Primeira e última partida de cada linha, saindo das pontas."""
    def faixa(grade, linha):
        p = [m for s in linha["sentidos"] if s["estacoes"] for m in d.partidas(grade, linha["id"], s["id"], s["estacoes"][0])]
        return f"{hora(min(p))}–{hora(max(p))}" if p else "sem viagens"

    h = ['<table class="horarios compacta"><thead><tr><th></th><th>Segunda a sexta</th><th>Sábado</th></tr></thead><tbody>']
    for sistema in ORDEM_SISTEMAS:
        for linha in [l for l in d.linhas if SISTEMA.get(l["id"]) == sistema]:
            h.append(f"<tr><th>{selo(d, linha, raiz)}</th><td>{faixa(d.util, linha)}</td><td>{faixa(d.sabado, linha)}</td></tr>")
    h.append("</tbody></table>")
    return "".join(h)


def resposta_passagem(d, raiz):
    h = ['<ul class="lista">']
    for sistema in ORDEM_SISTEMAS:
        for linha in [l for l in d.linhas if SISTEMA.get(l["id"]) == sistema]:
            p = d.passagem(linha)
            h.append(f"<li>{selo(d, linha, raiz, False)} {esc(p) if p else 'veja no site do Metrofor'}</li>")
    h.append("</ul>")
    temas = {t["titulo"]: t for t in d.regras.get("guia_passagem", {}).get("temas", [])}
    meia = temas.get("Meia de estudante")
    if meia:
        h.append("<p><strong>Meia de estudante:</strong></p><ul class=\"lista\">")
        for q in meia["secoes"][0].get("quadros", []):
            h.append(f"<li>{esc(q['titulo'])}: {esc(q['texto'])}</li>")
        h.append("</ul>")
    if "Gratuidade" in temas:
        h.append(f"<p><strong>Quem não paga:</strong> {esc(temas['Gratuidade']['resumo'])}</p>")
    h.append(f'<p><a href="{raiz}horarios/#/passagem">Onde tirar o cartão, o que levar e as outras regras ›</a></p>')
    return "".join(h)


def resposta_integracao(d):
    h = ["<p>Depende de onde e em que sentido você troca de linha:</p>"]
    for i in d.regras.get("integracoes", []):
        sa, sb = d.stop_pelo_nome(i.get("a", "")), d.stop_pelo_nome(i.get("b", ""))
        if not sa or not sb:
            continue
        ga, gb = d.por_stop[sa], d.por_stop[sb]
        la, lb = d.linha_do_stop(sa), d.linha_do_stop(sb)
        onde = f"Em {esc(ga['nome'])}" if ga is gb else f"Entre {esc(ga['nome'])} e {esc(gb['nome'])}"
        h.append(f"<p><strong>{onde}</strong> ({i['caminhada_min']} min a pé):</p><ul class=\"lista\">"
                 + frase_integracao(i, la, lb, "a_para_b") + frase_integracao(i, lb, la, "b_para_a") + "</ul>")
    h.append('<p class="dica">Onde está "paga outra passagem", é a nossa conclusão: a estação cobra na entrada e o Metrofor '
             "não anunciou integração de passagem nesses pontos.</p>")
    return "".join(h)


def resposta_bike(d):
    bike = d.regras.get("bike", {})
    por_linha = {k: v for k, v in bike.get("linhas", {}).items() if not k.startswith("_")}
    h = []
    for id_regra, regra in bike.get("regulamentos", {}).items():
        nomes = [nome_linha(k) for k, v in por_linha.items() if v == id_regra]
        if not nomes:
            continue
        h.append(f"<p><strong>{esc(juntar(nomes))}:</strong></p><ul class=\"lista\">"
                 f"<li>Segunda a sexta: {janelas_bike(regra.get('dias_uteis', []))}.</li>"
                 f"<li>Sábado: {janelas_bike(regra.get('sabado', []))}.</li>"
                 f"<li>Até {regra['limite_por_viagem']} bikes por viagem.</li></ul>")
    if bike.get("proibidas"):
        h.append(f"<p><strong>{esc(bike['proibidas'])}</strong></p>")
    sem_regra = [nome_linha(l["nome"]) for l in d.linhas if l["nome"] not in por_linha]
    if sem_regra:
        h.append(f"<p>{esc(juntar(sem_regra))}: não encontramos regra publicada. Pergunte na estação antes de levar a bike.</p>")
    h.append('<p class="dica">Em feriado e operação especial, vale o que o Metrofor anunciar para o dia.</p>')
    return "".join(h)


def pagina_faq(d):
    raiz = "../"
    subterraneas = [g["nome"] for g in d.estacoes if g["info"].get("subterranea")]
    com_dados = sum(1 for g in d.estacoes if g["info"].get("acesso"))
    # As páginas das linhas do Metrofor e a grade publicada discordam sobre o fim do sábado: vale a grade, com o aviso.
    data_sabado = d.sabado.get("data", "")
    quando_sabado = f" de {data_sabado[8:10]}/{data_sabado[5:7]}/{data_sabado[:4]}" if re.match(r"\d{4}-\d{2}-\d{2}", data_sabado) else ""
    aviso_sabado = (f'<p class="dica">Sábado: horários da programação{quando_sabado}. O horário de fim varia de um sábado para outro, '
                    "e em algumas linhas o site do Metrofor diz outro. Confira as próximas partidas no dia.</p>")

    perguntas = [
        ("domingo", "O metrô e o VLT funcionam domingo e feriado?",
         "<p><strong>Domingo: normalmente, não.</strong> O metrô e o VLT só circulam em domingo especial, como eleição, ENEM e eventos grandes, "
         "quando o Metrofor anuncia uma operação especial. Nas eleições de 2026 e no ENEM de 2025, a operação foi gratuita.</p>"
         "<p><strong>Feriado: costuma ter operação especial, com horário menor.</strong> Nos feriados de 2026, as linhas Sul, Nordeste e Oeste "
         "começaram por volta das 5h30 e foram até o início da noite. Na maioria deles, os VLTs de Sobral e do Cariri não circularam. "
         "O horário muda de um feriado para outro.</p>"
         f'<p>A <a href="{raiz}horarios/">versão lite</a> e o app mostram o aviso assim que o Metrofor anuncia.</p>',
         ["operacoes"]),
        ("horarios", "A que horas começam e terminam o metrô e o VLT?",
         "<p>Da primeira à última partida de cada linha, saindo das pontas:</p>" + tabela_horarios_linhas(d, raiz)
         + f'<p>Na sua estação o horário é outro. Veja em <a href="{raiz}estacoes/">Estações</a> ou nas '
         f'<a href="{raiz}horarios/">próximas partidas de agora</a>.</p>'
         + aviso_sabado,
         []),
        ("passagem", "Quanto custa a passagem? Como funciona a meia?", resposta_passagem(d, raiz), ["passagem", "guia_passagem"]),
        ("integracao", "A integração entre as linhas é paga?", resposta_integracao(d), ["integracao"]),
        ("bike", "Posso levar bicicleta no metrô e no VLT?", resposta_bike(d), ["bike", "bike_sobral"]),
        ("acessibilidade", "As estações têm elevador e rampa?",
         f'<p>Depende da estação. A <a href="{raiz}estacoes/">página de cada estação</a> mostra quantos elevadores, rampas e escadas ela tem '
         f"(temos os dados de {com_dados} das {len(d.estacoes)} estações). Todos os metrôs e VLTs têm espaço para cadeira de rodas.</p>"
         + ajuda_funcionario(onde="No metrô e no VLT de Fortaleza e região, ") + fonte_acolhimento() + "</p>"
         "<p>Os números vêm de tabelas do Metrofor de 2015, e um elevador pode estar parado para manutenção. "
         f'Encontrou algo diferente? <a href="{esc(WHATSAPP + "Metrô Ceará · acessibilidade: ")}">Conte pelo WhatsApp</a>.</p>',
         ["acessibilidade"]),
        ("ajuda", "Passei mal ou preciso de ajuda na viagem. O que faço?",
         "<p><strong>Avise um funcionário</strong>: o segurança do vagão, o agente da estação ou quem estiver mais perto. "
         "Se não conseguir, peça a outro passageiro que avise. No metrô e no VLT de Fortaleza e região, as equipes falam entre si pelo rádio "
         "e acompanham a pessoa do embarque ao desembarque.</p>"
         "<p>Quem passa mal no trem é levado até uma estação, para uma sala reservada, com água e alguém junto até melhorar. "
         "Se precisar, a equipe oferece ambulância. De janeiro a outubro de 2026, foram 160 atendimentos assim.</p>"
         "<p>Os funcionários também são treinados para acolher quem está passando por um momento difícil. "
         "Se for o seu caso, pode falar com qualquer um deles. Fora do metrô, o CVV conversa de graça, a qualquer hora, "
         'pelo <a href="tel:188">188</a> ou pelo chat em <a href="https://cvv.org.br" target="_blank" rel="noopener">cvv.org.br</a>.</p>'
         f"<p>{fonte_acolhimento()}</p>",
         []),
        ("exato", "O horário é exato? Por que às vezes muda?",
         "<p>São os horários programados, que o Metrofor publica para cada dia. Eles não mostram onde o metrô está agora, "
         "então um atraso não aparece.</p>"
         "<p>Eles mudam porque o Metrofor pode trocar a programação de um dia para o outro, e às vezes durante o próprio dia. "
         "Por isso os horários são baixados de novo todo dia.</p>",
         []),
        ("instalar", "Precisa instalar? Funciona sem internet e no iPhone?",
         f'<p>Para ver os horários, não precisa instalar nada. A <a href="{raiz}horarios/">versão lite</a> abre no navegador de qualquer celular, '
         "iPhone também, e pode ficar com um ícone na tela inicial. Depois de aberta uma vez, ela funciona sem internet, com os últimos horários guardados.</p>"
         f'<p>O <a href="{raiz}#baixar">app para Android</a> também avisa a hora de descer (em teste), mesmo com a tela desligada. '
         "Ele é grátis e está na Play Store.</p>"
         + (f"<p>Em {esc(juntar(subterraneas))}, que são estações subterrâneas, o sinal do celular costuma falhar. "
            "Leve dinheiro ou deixe o Pix aberto antes de descer.</p>" if subterraneas else ""),
         ["subterranea"]),
        ("oficial", "O Metrô Ceará é do Metrofor?",
         "<p><strong>Não.</strong> É um guia independente, feito por um passageiro, sem vínculo com o Metrofor, o Governo do Ceará ou a Prefeitura de Fortaleza. "
         "As informações vêm do que o Metrofor publica, e cada uma diz a fonte. Não tem anúncio nem cadastro, e o "
         '<a href="https://github.com/giovanildo/metro-ceara-horarios" target="_blank" rel="noopener">código é aberto</a>.</p>'
         '<p>Reclamação sobre o serviço do metrô ou do VLT é com o <a href="https://www.ce.gov.br/metrofor/" target="_blank" rel="noopener">Metrofor</a>. '
         f'Erro no guia, <a href="{esc(WHATSAPP + "Metrô Ceará · perguntas frequentes: ")}">conte pelo WhatsApp</a>.</p>',
         []),
    ]

    h = ['<header class="faixa" style="--cor:#CE0F2E;--cor-escuro:#CE0F2E"><div class="largura">',
         migalhas(raiz, [("Perguntas frequentes", None)]),
         '<h1>Perguntas frequentes</h1><p class="endereco">O que mais se pergunta sobre o metrô e o VLT de Fortaleza, do Cariri e de Sobral.</p>',
         '</div></header><main id="conteudo" class="largura"><nav aria-label="Perguntas"><ul class="lista">']
    h += [f'<li><a href="#{i}">{esc(q)}</a></li>' for i, q, _, _ in perguntas]
    h.append("</ul></nav>")
    h += [f'<section id="{i}"><h2>{esc(q)}</h2>{r}{linha_de_fonte(d, f)}</section>' for i, q, r, f in perguntas]
    h.append(chamada_app(raiz))
    h.append("</main>")

    def so_texto(r):
        return re.sub(r"\s+([.,:;)])", r"\1", " ".join(html.unescape(re.sub(r"<[^>]+>", " ", r)).split()))

    ld = json_ld({"@context": "https://schema.org", "@type": "FAQPage", "mainEntity": [
        {"@type": "Question", "name": q, "acceptedAnswer": {"@type": "Answer", "text": so_texto(r)}} for _, q, r, _ in perguntas]})
    return pagina(d, caminho="perguntas-frequentes/", titulo="Perguntas frequentes sobre metrô e VLT no Ceará | Metrô Ceará",
                  descricao="Funciona domingo? Até que horas? Quanto custa? Pode levar bike? As respostas sobre o metrô e o VLT de Fortaleza, Cariri e Sobral, com a fonte de cada uma.",
                  corpo="\n".join(h), extra=ld)


# ---------- história do app (linha do tempo das versões)

MESES = ["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"]


def data_curta(iso):
    """"2026-10-25" -> "25 out"."""
    return f"{int(iso[8:10])} {MESES[int(iso[5:7]) - 1]}"


def versoes_novas(depois_de):
    """Versões depois da 1.<depois_de>, lidas dos changelogs do fastlane (versionCode N = versão 1.(N-1)).
    A data é a do commit que criou o arquivo, que entra junto com o bump. Versões do mesmo dia viram uma parada só."""
    por_dia = defaultdict(list)
    for nome in os.listdir(CHANGELOGS):
        if not re.fullmatch(r"\d+\.txt", nome) or int(nome[:-4]) - 1 <= depois_de:
            continue
        caminho = os.path.join(CHANGELOGS, nome)
        try:
            data = subprocess.run(["git", "log", "--diff-filter=A", "-1", "--format=%ad", "--date=short", "--", caminho],
                                  cwd=RAIZ, capture_output=True, text=True, check=True).stdout.strip()
        except (OSError, subprocess.CalledProcessError):
            data = ""
        if not data:  # ainda sem commit: a parada entra quando o bump for commitado
            continue
        with open(caminho, encoding="utf-8") as fh:
            itens = [l.lstrip("•").strip() for l in fh if l.strip()]
        por_dia[data].append((int(nome[:-4]) - 1, itens))
    paradas = []
    for data in sorted(por_dia):
        vs = sorted(por_dia[data])
        versao = f"1.{vs[0][0]}" + (f" – 1.{vs[-1][0]}" if len(vs) > 1 else "")
        paradas.append({"data": data, "versao": versao, "itens": [i for _, itens in vs for i in itens]})
    return paradas


def pagina_historia():
    with open(HISTORIA, encoding="utf-8") as fh:
        h = json.load(fh)
    raiz = "../"
    fases = list(h["fases"])
    ultima = max(int(p["versao"].split()[-1].split(".")[1]) for f in fases for p in f["paradas"] if p.get("versao"))
    novas = versoes_novas(ultima)
    if novas:
        fases.append({**h["fase_automatica"], "paradas": novas})
    corpo = ['<header class="faixa" style="--cor:#CE0F2E;--cor-escuro:#CE0F2E"><div class="largura">',
             migalhas(raiz, [("História do app", None)]),
             '<h1>História do app</h1>',
             '<p class="endereco">Começou com uma tela só, o próximo metrô para o Carlito Benevides, para não depender mais da planilha '
             'nem da tabela impressa na estação. Feito por um passageiro, foi crescendo com as ideias e as sugestões de quem usa.</p>',
             '<div class="numeros claros">']
    corpo += [f'<p class="numero"><strong>{data_curta(m["data"])}</strong><span>{esc(m["nome"])}</span></p>' for m in h["marcos"]]
    corpo += ['</div></div></header><main id="conteudo" class="largura">']
    for f in fases:
        paradas = f["paradas"]
        periodo = data_curta(paradas[0]["data"])
        if paradas[-1]["data"] != paradas[0]["data"]:
            periodo += f" a {data_curta(paradas[-1]['data'])}"
        corpo.append(f'<section class="fase" style="--cor:{f["cor"]};--cor-escuro:{f["cor_escuro"]}">'
                     f'<h2>{esc(f["nome"])} <span class="periodo">{periodo}</span></h2><p class="fase-texto">{esc(f["texto"])}</p><ol class="linha-tempo">')
        for s in paradas:
            versao = f'<span class="versao">v{esc(s["versao"])}</span>' if s.get("versao") else ""
            itens = "".join(f"<li>{esc(i)}</li>" for i in s["itens"])
            classe = ' class="destaque"' if s.get("destaque") else ""
            corpo.append(f'<li{classe}><p class="dia"><time datetime="{s["data"]}">{data_curta(s["data"])}</time>{versao}</p><ul>{itens}</ul></li>')
        corpo.append("</ol></section>")
    corpo.append('<p class="dica">A página ganha uma parada a cada versão nova. As datas vêm do histórico do <a href="https://github.com/giovanildo/metro-ceara-horarios" target="_blank" rel="noopener">código aberto</a> do app.</p>')
    corpo.append(chamada_app(raiz))
    corpo.append("</main>")
    return corpo


# ---------- mapa (posições reais das estações) e página principal

# Estações com nome escrito no mapa; as outras só têm o ponto (o nome aparece ao tocar).
ROTULOS = {
    "Fortaleza": ["Chico da Silva", "Moura Brasil", "Caucaia", "Carlito Benevides", "Parangaba", "Iate",
                  "Papicu", "Expedicionários", "Aeroporto", "Maracanaú", "Mondubim"],
    "Cariri": ["Crato", "Juazeiro do Norte", "Fátima", "Muriti"],
    "Sobral": ["Novo Recanto", "Cohab III", "Cohab II", "Sumaré", "Campo dos Velhos", "Dom José"],
}
# Lado do nome quando o da direita bate em outro (estações vizinhas).
ESQUERDA = {"Caucaia", "Parangaba", "Mondubim", "Carlito Benevides",
            "Maracanaú", "Crato", "Muriti", "Novo Recanto", "Cohab II", "Campo dos Velhos"}
ACIMA = {"Iate", "Sumaré", "Fátima", "Moura Brasil"}
ABAIXO = {"Juazeiro do Norte", "Chico da Silva"}


def mapa_svg(d, sistema, largura, raiz="", mx=120):
    """As linhas de uma cidade desenhadas pelas posições das estações (latitude e longitude)."""
    import math
    linhas = [l for l in d.linhas if SISTEMA.get(l["id"]) == sistema]
    grupos = {id(d.por_stop[s]): d.por_stop[s] for l in linhas for s in d.estacoes_da_linha(l)}.values()
    lats = [g["posicao"][0] for g in grupos]
    lons = [g["posicao"][1] for g in grupos]
    k = math.cos(math.radians(sum(lats) / len(lats)))
    my = 26  # margem de cima e de baixo; mx (lados) dá espaço para os nomes
    escala = (largura - 2 * mx) / max((max(lons) - min(lons)) * k, 1e-9)
    altura = round((max(lats) - min(lats)) * escala + 2 * my)
    if altura > largura * 1.1:  # cidade "em pé": a escala vem da altura
        escala = (largura * 1.1 - 2 * my) / (max(lats) - min(lats))
        altura = round(largura * 1.1)
    x0 = (largura - (max(lons) - min(lons)) * k * escala) / 2

    def xy(g):
        lat, lon = g["posicao"]
        return round(x0 + (lon - min(lons)) * k * escala, 1), round(my + (max(lats) - lat) * escala, 1)

    partes = [f'<svg class="mapa" viewBox="0 0 {largura} {altura}" role="img" aria-label="Mapa das linhas de {esc(sistema)}">']
    for l in linhas:
        pontos = " ".join(f"{x},{y}" for x, y in (xy(d.por_stop[s]) for s in d.estacoes_da_linha(l)))
        partes.append(f'<polyline class="trilho-mapa" style="--cor:{d.cor(l)};--cor-escuro:{d.cor(l, True)}" points="{pontos}"/>')
    rotulos = set(ROTULOS.get(sistema, []))
    for g in sorted(grupos, key=lambda g: g["nome"] in rotulos):
        x, y = xy(g)
        cores = {d.cor(l) for l, _ in g["linhas"]}
        l0 = g["linhas"][0][0]
        integra = len(g["linhas"]) > 1
        a = [f'<a href="{raiz}estacoes/{g["slug"]}/" style="--cor:{d.cor(l0)};--cor-escuro:{d.cor(l0, True)}"><title>{esc(g["nome"])}</title>',
             f'<circle class="alvo" cx="{x}" cy="{y}" r="11"/>',
             f'<circle class="ponto{" integra" if integra or len(cores) > 1 else ""}" cx="{x}" cy="{y}" r="{6.5 if integra else 4.5}"/>']
        if g["nome"] in rotulos:
            if g["nome"] in ACIMA or g["nome"] in ABAIXO:
                a.append(f'<text x="{x}" y="{y - 12 if g["nome"] in ACIMA else y + 22}" text-anchor="middle">{esc(g["nome"])}</text>')
            else:
                esq = g["nome"] in ESQUERDA
                a.append(f'<text x="{x - 11 if esq else x + 11}" y="{y + 4.5}" text-anchor="{"end" if esq else "start"}">{esc(g["nome"])}</text>')
        a.append("</a>")
        partes.append("".join(a))
    partes.append("</svg>")
    return "".join(partes)


def trechos_da_inicial(d):
    """O que a página principal (docs/index.html, feita à mão) recebe pronto do gerador."""
    raiz = ""
    def legenda(sistema):
        return '<p class="selos">' + "".join(selo(d, l, raiz) for l in d.linhas if SISTEMA.get(l["id"]) == sistema) + "</p>"
    opcoes = "".join(f'<option value="{esc(g["nome"])}" data-slug="{g["slug"]}">' for g in sorted(d.estacoes, key=lambda g: slug(g["nome"])))
    opcoes += "".join(f'<option value="{esc(ANTIGOS[g["nome"]])}" data-slug="{g["slug"]}">' for g in d.estacoes if g["nome"] in ANTIGOS)
    return {
        "estacoes": str(len(d.estacoes)),
        "linhas": str(len(d.linhas)),
        "busca": f'<datalist id="lista-estacoes">{opcoes}</datalist>',
        "mapa-fortaleza": mapa_svg(d, "Fortaleza", 400, mx=62) + legenda("Fortaleza"),
        "mapa-cariri": mapa_svg(d, "Cariri", 480, mx=60) + legenda("Cariri"),
        "mapa-sobral": mapa_svg(d, "Sobral", 480, mx=90) + legenda("Sobral"),
        "literatura": trecho_do_dia(d),
        "surpresa": surpresas(d),
    }


def trecho_do_dia(d):
    """Cartão da página principal: um trecho por dia (o inicio.js escolhe pelo dia do ano; sem JS, fica o primeiro)."""
    por_slug = {g["slug"]: g["nome"] for g in d.estacoes}
    nomes_linhas = {slug(l["nome"]): nome_linha(l["nome"]) for l in d.linhas}
    itens = []
    for o in d.literatura:
        if not o.get("trecho"):
            continue
        if o.get("estacoes") and o["estacoes"][0] in por_slug:
            onde = (f'estacoes/{o["estacoes"][0]}/', f'Estação {por_slug[o["estacoes"][0]]}')
        elif o.get("linhas") and o["linhas"][0] in nomes_linhas:
            onde = (f'linhas/{o["linhas"][0]}/', nomes_linhas[o["linhas"][0]])
        else:
            onde = (f'literatura/#{o["id"]}', "Ler mais")
        itens.append({"trecho": o["trecho"], "autor": o["autor"], "obra": o["obra"], "ano": o["ano"], "url": onde[0], "onde": onde[1]})
    if not itens:
        return ""
    p = itens[0]
    return (f'<div class="trecho-do-dia" data-trechos="{esc(json.dumps(itens, ensure_ascii=False))}">'
            f'<blockquote><p>“{esc(p["trecho"])}”</p></blockquote>'
            f'<p class="citacao-autor">— <strong>{esc(p["autor"])}</strong>, <cite>{esc(p["obra"])}</cite> ({p["ano"]})</p>'
            f'<p class="acoes-texto"><a class="onde" href="{p["url"]}">{esc(p["onde"])} ›</a> · '
            f'<a href="literatura/">Literatura e artes nos trilhos ›</a></p></div>')


def preencher(caminho, trechos):
    """Troca o miolo de cada <!--gerado:nome-->...<!--/gerado:nome--> do arquivo."""
    with open(caminho, encoding="utf-8") as fh:
        texto = fh.read()
    for nome, conteudo in trechos.items():
        texto, n = re.subn(rf"(<!--gerado:{nome}-->).*?(<!--/gerado:{nome}-->)",
                           lambda m: m.group(1) + conteudo + m.group(2), texto, flags=re.S)
        if not n:
            print(f"aviso: {os.path.basename(caminho)} sem o trecho {nome}")
    escrever(caminho, texto)


def sitemap(caminhos):
    linhas = ['<?xml version="1.0" encoding="UTF-8"?>', '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">']
    linhas += [f"  <url><loc>{SITE}{c}</loc></url>" for c in caminhos]
    return "\n".join(linhas + ["</urlset>", ""])


def carregar_dados(pasta=None):
    with open(REGRAS, encoding="utf-8") as fh:
        regras = json.load(fh)
    indice = carregar_json("indice.json", pasta)
    # A grade comum de cada tipo: a de um dia de operação especial não serve de referência.
    normais = {**indice.get("tipos", {}), **indice.get("normais", {})}
    util = carregar_json(normais["dia-util"]["arquivo"], pasta)
    sabado = carregar_json(normais["sabado"]["arquivo"], pasta) if "sabado" in normais else {"linhas": []}
    return Dados(regras, util, sabado), util, sabado


def main():
    pasta = sys.argv[1] if len(sys.argv) > 1 else None
    d, util, sabado = carregar_dados(pasta)

    caminhos = list(FIXAS) + ["estacoes/", "linhas/", "perguntas-frequentes/", "historia/", "literatura/", "nomes-das-estacoes/", "passeio/", "conheca-o-app/"]
    if d.nina:
        escrever(os.path.join(DOCS, "mulheres", "index.html"), pagina_nina(d))
        caminhos.append("mulheres/")
    escrever(os.path.join(DOCS, "historia", "index.html"),
             pagina(d, caminho="historia/", titulo="História do app | Metrô Ceará",
                    descricao="Como o Metrô Ceará foi feito: as versões do app de horários de metrô e VLT do Ceará, dia a dia, do primeiro dia à Play Store.",
                    corpo="\n".join(pagina_historia())))
    escrever(os.path.join(DOCS, "perguntas-frequentes", "index.html"), pagina_faq(d))
    escrever(os.path.join(DOCS, "literatura", "index.html"), pagina_literatura(d))
    escrever(os.path.join(DOCS, "nomes-das-estacoes", "index.html"), pagina_nomes(d))
    escrever(os.path.join(DOCS, "passeio", "index.html"), pagina_passeio(d))
    escrever(os.path.join(DOCS, "conheca-o-app", "index.html"), pagina_conheca_app(d))
    noticias = carregar_noticias()
    if noticias:
        escrever(os.path.join(DOCS, "noticias", "index.html"), pagina_noticias(d, noticias))
        caminhos.append("noticias/")
        for nt in noticias:
            escrever(os.path.join(DOCS, "noticias", nt["slug"], "index.html"), pagina_noticia(d, nt))
            caminhos.append(f"noticias/{nt['slug']}/")
    # 23/12/2026: a primeira notícia nasceu em /avisos/horarios-do-app/ e passou para /noticias/.
    escrever(os.path.join(DOCS, "avisos", "horarios-do-app", "index.html"),
             pagina_mudou_para("noticias/horarios-do-app/", "Como estão os horários do app"))
    escrever(os.path.join(DOCS, "site", "passeio.js"), passeio_js())
    if d.turismo:
        escrever(os.path.join(DOCS, "fortaleza-de-metro", "index.html"), pagina_turismo(d))
        caminhos.append("fortaleza-de-metro/")
        for r in d.turismo.get("roteiros", []):
            escrever(os.path.join(DOCS, "fortaleza-de-metro", r["slug"], "index.html"), pagina_roteiro(d, r))
            caminhos.append(f"fortaleza-de-metro/{r['slug']}/")
        if d.turismo.get("linha_leste"):
            escrever(os.path.join(DOCS, "linhas", "linha-leste", "index.html"), pagina_linha_leste(d))
            caminhos.append("linhas/linha-leste/")
    for novo, antigo in ANTIGOS.items():  # o endereço antigo continua chegando à estação
        escrever(os.path.join(DOCS, "estacoes", slug(antigo), "index.html"), pagina_redireciona(f"estacoes/{slug(novo)}/", antigo, novo))
    escrever(os.path.join(DOCS, "estacoes", "index.html"), indice_estacoes(d))
    escrever(os.path.join(DOCS, "linhas", "index.html"), indice_linhas(d))
    for linha in d.linhas:
        c = f"linhas/{slug(linha['nome'])}/"
        escrever(os.path.join(DOCS, c, "index.html"), pagina_linha(d, linha))
        caminhos.append(c)
    for grupo in sorted(d.estacoes, key=lambda g: g["slug"]):
        c = f"estacoes/{grupo['slug']}/"
        escrever(os.path.join(DOCS, c, "index.html"), pagina_estacao(d, grupo))
        caminhos.append(c)
    escrever(os.path.join(DOCS, "sitemap.xml"), sitemap(caminhos))
    preencher(os.path.join(DOCS, "index.html"), trechos_da_inicial(d))
    print(f"{len(d.estacoes)} estações e {len(d.linhas)} linhas em docs/ "
          f"(grade de dia útil de {util.get('data')}, sábado de {sabado.get('data')})")


if __name__ == "__main__":
    main()
