"""Reel "O que diz quem usa": avaliações da Play Store, no visual de reel_vitrine.py.

    python3 tools/video/reel_avaliacoes.py            # story e post em divulgacao/instagram-avaliacoes/
    python3 tools/video/reel_avaliacoes.py story      # só um formato (dá para rodar os dois em paralelo)
    python3 tools/video/reel_avaliacoes.py --previa   # folha de quadros em prints/historias/

As frases são trechos literais das avaliações públicas, sem o nome de quem escreveu.
loja-avaliacao.png: quadro da gravação de tela de 26/12/2026, sem a barra de status. Ao refazer,
atualizar a captura, a quantidade de avaliações e a data (a nota sempre com a quantidade junto).
"""
import math
import os
import sys

from PIL import Image, ImageDraw

import reel_vitrine as rv

OUT = os.path.join(rv.ROOT, "divulgacao", "instagram-avaliacoes")
AMARELO = (255, 193, 7)
TINTA = (28, 30, 38)
CINZA = (105, 108, 120)


def estrela(d, cx, cy, r, cor):
    pts = []
    for i in range(10):
        a = -math.pi / 2 + i * math.pi / 5
        k = r if i % 2 == 0 else r * 0.45
        pts.append((cx + k * math.cos(a), cy + k * math.sin(a)))
    d.polygon(pts, fill=cor)


def quebra(d, texto, fnt, larg):
    linhas, linha = [], []
    for p in rv.palavras(texto):
        if linha and d.textlength(" ".join(w for w, _ in linha + [p]), font=fnt) > larg:
            linhas.append(linha)
            linha = []
        linha.append(p)
    return linhas + [linha]


def cena_frase(texto, sub, frase, data, dur, primeira=False):
    """Título e um quadro branco com 5 estrelas e a frase; *trecho* sai em vermelho."""
    cache = {}

    def monta(fm):
        cw, m = W - 130, 64
        fnt = rv.F(rv.BOLD, 68 if fm.story else 60)
        fr = rv.F(rv.MED, 32)
        d = ImageDraw.Draw(Image.new("RGB", (1, 1)))
        linhas = quebra(d, frase, fnt, cw - 2 * m)
        lh = int(fnt.size * 1.28)
        ch = m + 70 + 44 + lh * len(linhas) + 40 + 44 + m
        c = Image.new("RGBA", (cw * 2, ch * 2), (255, 255, 255, 255))
        d = ImageDraw.Draw(c)
        for i in range(5):
            estrela(d, 2 * (m + 34 + i * 78), 2 * (m + 35), 2 * 36, AMARELO)
        c = c.resize((cw, ch), Image.LANCZOS)
        d = ImageDraw.Draw(c)
        y = m + 70 + 44
        for linha in linhas:
            x = m
            for p, dest in linha:
                d.text((x, y), p, font=fnt, fill=rv.VERMELHO if dest else TINTA)
                x += d.textlength(p + " ", font=fnt)
            y += lh
        d.text((m, y + 40), f"Avaliação na Play Store · {data}", font=fr, fill=CINZA)
        c.putalpha(rv.mascara(c.size, 44))
        return c, rv.sombra(c.size, 44, 34, 190)

    def fn(fm, t):
        if fm.nome not in cache:
            cache[fm.nome] = monta(fm)
        c, (sm, pad) = cache[fm.nome]
        a = 1.0 if primeira else rv.ease(t / 0.35)
        s = (1.0 if primeira else 0.9 + 0.1 * rv.pop(t / 0.45)) * (0.97 + 0.03 * t / dur)
        im = fm.fundo.convert("RGBA")
        w, h = int(c.width * s), int(c.height * s)
        topo, base = fm.cel_y - 60, fm.h - (300 if fm.story else 60)
        x, y = (W - w) // 2, (topo + base - h) // 2
        im.alpha_composite(rv.com_alpha(sm, a), (max(0, (W - sm.width) // 2), y - pad + 24),
                           (max(0, (sm.width - W) // 2), 0))
        im.alpha_composite(rv.com_alpha(c.resize((w, h), Image.LANCZOS), a), (x, y))
        im = rv.titulo(im, fm, texto, sub, t, instantaneo=primeira)
        return rv.saida(im, fm, t, dur)
    return fn, dur


W = rv.W
CENAS = [
    cena_frase("O que diz *quem usa*", "Metrô Ceará, o app de horários do metrô e VLT",
               "“…ele avisa antes para *não perder a parada.”*", "09/12/2026", 3.6, primeira=True),
    cena_frase("O que diz *quem usa*", "Metrô Ceará, o app de horários do metrô e VLT",
               "“Metrofor deveria verificar esse app de tão bom que ele é, *rápido e prático,* "
               "parabéns para quem criou!”", "23/12/2026", 4.4),
    cena_frase("O que diz *quem usa*", "Metrô Ceará, o app de horários do metrô e VLT",
               "“RECOMENDO VIU *BAIXEM SEM MEDO!”*", "28/11/2026", 2.6),
    rv.cena_tela("Nota *5,0* na Play Store", "5 avaliações até 26/12/2026", "loja-avaliacao.png",
                 recorte=(28, 146, 1052, 670), anel=(69, 496, 325, 628), t_zoom=0.9, dur=3.0),
    rv.cena_tela("Veja quanto falta para o *próximo metrô*", None, "maracanau-inicio.png",
                 recorte=(42, 474, 1038, 965), anel=(655, 715, 1005, 830), t_zoom=0.9, dur=3.0),
    rv.cena_final(3.4),
]


def main():
    previa = "--previa" in sys.argv
    dst = rv.PREVIA if previa else OUT
    os.makedirs(dst, exist_ok=True)
    for fm in (rv.Formato("story", 1920, True), rv.Formato("post", 1350, False)):
        if {"story", "post"} & set(sys.argv) and fm.nome not in sys.argv:
            continue
        base = os.path.join(dst, f"avaliacoes-{fm.nome}")
        if previa:
            rv.folha(CENAS, fm, base + ".png")
        else:
            rv.video(CENAS, fm, base + ".mp4")


if __name__ == "__main__":
    main()
