#!/usr/bin/env python3
"""Arma las páginas de contenido de stradaos.org en varios idiomas.

- Cada idioma tiene su propia dirección (como SimpMusic): español en la raíz (/guia.html) y los demás con prefijo
  (/en/guia.html, /fr/guia.html, /it/…, /pt/…, /ar/…), con hreflang entre ellas.
- El cuerpo de cada página está en docs/web/<idioma>/<ruta>.html y empieza con <!--title: …--> y <!--desc: …-->.
  Si una página no existe en un idioma, no se crea; el menú de ese idioma enlaza a la versión en inglés (o español).
- Enlaces internos en los cuerpos: href="@/guia.html" (la misma página en el idioma actual o la de respaldo),
  href="@home" (portada), href="@img/…" (imágenes). <!--ad--> marca un espacio de anuncio entre secciones.
- Novedades se arma con changelogs/*.md (español e inglés). Las guías (docs/web/<idioma>/guias/*.html) tienen su
  índice /guias/ y orden fijo (GUIDES).
- También escribe sitemap.xml (con alternativas por idioma) y robots.txt.

Uso: python3 .github/scripts/paginas.py   (lo corre pages.yml antes de publicar; también se puede correr a mano).
"""
import datetime
import html
import json
import os
import re
import sys
import urllib.request

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
SITE = os.path.join(ROOT, 'site')
SRC = os.path.join(ROOT, 'docs', 'web')
BASE = 'https://stradaos.org'

LANGS = ['es', 'en', 'fr', 'it', 'pt', 'ar']
RTL = {'ar'}
NAME = {'es': 'Español', 'en': 'English', 'fr': 'Français', 'it': 'Italiano', 'pt': 'Português', 'ar': 'العربية'}
HTML_LANG = {'es': 'es', 'en': 'en', 'fr': 'fr', 'it': 'it', 'pt': 'pt-BR', 'ar': 'ar'}
OG_LOCALE = {'es': 'es_ES', 'en': 'en_US', 'fr': 'fr_FR', 'it': 'it_IT', 'pt': 'pt_BR', 'ar': 'ar_AR'}
HOME = {'es': '/', 'en': '/?lang=en', 'fr': '/?lang=fr', 'it': '/', 'pt': '/?lang=pt', 'ar': '/'}  # la portada tiene sus propios idiomas
FALLBACK = ['en', 'es']

# orden de las guías en el índice /guias/
GUIDES = ['pantalla-android-real', 'android-4', 'tipos-de-pantalla', 'musica-bluetooth', 'escaner-obd2',
          'android-auto-carplay', 'mapa-sin-conexion', 'stradaos-link', 'temas', 'mantenimientos']

UI = {
    'es': dict(home='Inicio', download='Descargar', guides='Guías', faq='Preguntas', news='Novedades', about='Acerca de',
               donate='Donar', install='Guía de instalación', privacy='Privacidad', terms='Términos de uso',
               contact='Contacto', report='Reportar un problema', c_prod='Producto', c_proj='Proyecto', c_legal='Legal',
               c_comm='Comunidad', langs='Idiomas', read='Leer la guía', updated='Actualizado',
               g_title='Guías de StradaOS', g_desc='Artículos prácticos sobre pantallas Android de carro: cómo saber qué tiene la tuya, música, OBD-II, mapas, Android Auto y más, escritos a partir del soporte real a usuarios.',
               g_lead='Artículos prácticos escritos a partir de lo que más nos consultan en GitHub, Reddit y Facebook. Cada uno explica el porqué, no solo los pasos, para que puedas resolverlo en tu propia pantalla.',
               also='Esta página también está en', free='StradaOS es gratis, de código abierto (GPL-3.0) y no se vende. Descárgalo solo desde stradaos.org o desde GitHub. Hecho en Colombia 🇨🇴.',
               legal='Proyecto independiente, no afiliado a Google, Apple ni a ningún fabricante de vehículos o pantallas. Android Auto es marca de Google LLC y CarPlay, de Apple Inc. No manipules la pantalla mientras conduces.',
               more='Más guías'),
    'en': dict(home='Home', download='Download', guides='Guides', faq='FAQ', news="What's new", about='About',
               donate='Donate', install='Install guide', privacy='Privacy', terms='Terms of use',
               contact='Contact', report='Report a problem', c_prod='Product', c_proj='Project', c_legal='Legal',
               c_comm='Community', langs='Languages', read='Read the guide', updated='Updated',
               g_title='StradaOS guides', g_desc='Practical articles about Android car screens: how to tell what yours really runs, music, OBD-II, maps, Android Auto and more, written from real user support.',
               g_lead='Practical articles written from what people ask us most on GitHub, Reddit and Facebook. Each one explains the why, not just the steps, so you can solve it on your own screen.',
               also='This page is also available in', free='StradaOS is free, open source (GPL-3.0) and not for sale. Only download it from stradaos.org or GitHub. Made in Colombia 🇨🇴.',
               legal='Independent project, not affiliated with Google, Apple or any vehicle or screen maker. Android Auto is a trademark of Google LLC and CarPlay of Apple Inc. Don\'t operate the screen while driving.',
               more='More guides'),
    'fr': dict(home='Accueil', download='Télécharger', guides='Guides', faq='FAQ', news='Nouveautés', about='À propos',
               donate='Faire un don', install="Guide d'installation", privacy='Confidentialité', terms="Conditions d'utilisation",
               contact='Contact', report='Signaler un problème', c_prod='Produit', c_proj='Projet', c_legal='Mentions légales',
               c_comm='Communauté', langs='Langues', read='Lire le guide', updated='Mis à jour',
               g_title='Guides StradaOS', g_desc="Articles pratiques sur les écrans Android de voiture : savoir ce que le vôtre exécute vraiment, musique, OBD-II, cartes, Android Auto et plus, écrits à partir du support réel aux utilisateurs.",
               g_lead="Des articles pratiques écrits à partir des questions qu'on nous pose le plus sur GitHub, Reddit et Facebook. Chacun explique le pourquoi, pas seulement les étapes, pour que vous puissiez résoudre le problème sur votre propre écran.",
               also='Cette page existe aussi en', free="StradaOS est gratuit, open source (GPL-3.0) et n'est pas à vendre. Téléchargez-le uniquement sur stradaos.org ou GitHub. Fait en Colombie 🇨🇴.",
               legal="Projet indépendant, non affilié à Google, Apple ni à aucun fabricant de véhicules ou d'écrans. Android Auto est une marque de Google LLC et CarPlay, d'Apple Inc. Ne manipulez pas l'écran en conduisant.",
               more="Plus de guides"),
    'it': dict(home='Home', download='Scarica', guides='Guide', faq='Domande', news='Novità', about='Chi siamo',
               donate='Dona', install='Guida di installazione', privacy='Privacy', terms="Termini d'uso",
               contact='Contatti', report='Segnala un problema', c_prod='Prodotto', c_proj='Progetto', c_legal='Note legali',
               c_comm='Comunità', langs='Lingue', read='Leggi la guida', updated='Aggiornato',
               g_title='Guide di StradaOS', g_desc="Articoli pratici sugli schermi Android per auto: come capire cosa esegue davvero il tuo, musica, OBD-II, mappe, Android Auto e altro, scritti a partire dal supporto reale agli utenti.",
               g_lead="Articoli pratici scritti a partire da ciò che ci chiedono di più su GitHub, Reddit e Facebook. Ognuno spiega il perché, non solo i passaggi, così puoi risolvere il problema sul tuo schermo.",
               also='Questa pagina è disponibile anche in', free="StradaOS è gratuito, open source (GPL-3.0) e non si vende. Scaricalo solo da stradaos.org o da GitHub. Fatto in Colombia 🇨🇴.",
               legal="Progetto indipendente, non affiliato a Google, Apple né ad alcun produttore di veicoli o schermi. Android Auto è un marchio di Google LLC e CarPlay di Apple Inc. Non usare lo schermo mentre guidi.",
               more='Altre guide'),
    'pt': dict(home='Início', download='Baixar', guides='Guias', faq='Perguntas', news='Novidades', about='Sobre',
               donate='Doar', install='Guia de instalação', privacy='Privacidade', terms='Termos de uso',
               contact='Contato', report='Relatar um problema', c_prod='Produto', c_proj='Projeto', c_legal='Legal',
               c_comm='Comunidade', langs='Idiomas', read='Ler o guia', updated='Atualizado',
               g_title='Guias do StradaOS', g_desc="Artigos práticos sobre centrais multimídia Android: como saber o que a sua roda de verdade, música, OBD-II, mapas, Android Auto e mais, escritos a partir do suporte real aos usuários.",
               g_lead="Artigos práticos escritos a partir do que mais nos perguntam no GitHub, Reddit e Facebook. Cada um explica o porquê, não só os passos, para você resolver na sua própria tela.",
               also='Esta página também está em', free="O StradaOS é gratuito, de código aberto (GPL-3.0) e não é vendido. Baixe-o só em stradaos.org ou no GitHub. Feito na Colômbia 🇨🇴.",
               legal="Projeto independente, sem vínculo com Google, Apple ou qualquer fabricante de veículos ou de telas. Android Auto é marca da Google LLC e CarPlay, da Apple Inc. Não mexa na tela enquanto dirige.",
               more='Mais guias'),
    'ar': dict(home='الرئيسية', download='تنزيل', guides='الأدلة', faq='الأسئلة الشائعة', news='الجديد', about='حول',
               donate='تبرّع', install='دليل التثبيت', privacy='الخصوصية', terms='شروط الاستخدام',
               contact='اتصل بنا', report='الإبلاغ عن مشكلة', c_prod='المنتج', c_proj='المشروع', c_legal='قانوني',
               c_comm='المجتمع', langs='اللغات', read='اقرأ الدليل', updated='آخر تحديث',
               g_title='أدلة StradaOS', g_desc='مقالات عملية عن شاشات أندرويد في السيارات: كيف تعرف ما الذي تعمل به شاشتك فعلاً، والموسيقى، وOBD-II، والخرائط، وAndroid Auto وغيرها، مكتوبة من الدعم الفعلي للمستخدمين.',
               g_lead='مقالات عملية كتبناها من أكثر ما يسألنا عنه الناس على GitHub وReddit وFacebook. كل مقال يشرح السبب، لا الخطوات فقط، لكي تحلّ المشكلة على شاشتك بنفسك.',
               also='هذه الصفحة متاحة أيضاً بـ', free='StradaOS مجاني ومفتوح المصدر (GPL-3.0) ولا يُباع. نزّله فقط من stradaos.org أو من GitHub. صُنع في كولومبيا 🇨🇴.',
               legal='مشروع مستقل، غير تابع لـ Google أو Apple أو أي مصنّع سيارات أو شاشات. Android Auto علامة تجارية لـ Google LLC وCarPlay لـ Apple Inc. لا تستخدم الشاشة أثناء القيادة.',
               more='أدلة أخرى'),
}

AD = '<div class="ad-slot" aria-hidden="true"></div>'


def url(lang, path):
    """Dirección pública de una página. path sin «/» inicial; guias/ = índice de guías."""
    p = '/' + path if lang == 'es' else '/%s/%s' % (lang, path)
    return p


def out_file(lang, path):
    rel = path + 'index.html' if path.endswith('/') else path
    return os.path.join(SITE, rel) if lang == 'es' else os.path.join(SITE, lang, rel)


def read_src(lang, path):
    f = os.path.join(SRC, lang, path)
    if not os.path.exists(f):
        return None
    s = open(f, encoding='utf-8').read()
    t = re.search(r'<!--title:\s*(.*?)-->', s).group(1).strip()
    d = re.search(r'<!--desc:\s*(.*?)-->', s).group(1).strip()
    date = re.search(r'<!--date:\s*(.*?)-->', s)
    body = re.sub(r'<!--(title|desc|date):.*?-->\n?', '', s).strip()
    return dict(title=t, desc=d, body=body, date=date.group(1).strip() if date else None)


def collect():
    """{path: {lang: page}} de todo lo que hay en docs/web/<idioma>/."""
    pages = {}
    for lang in LANGS:
        base = os.path.join(SRC, lang)
        if not os.path.isdir(base):
            continue
        for dp, _, fs in os.walk(base):
            for f in fs:
                if not f.endswith('.html'):
                    continue
                path = os.path.relpath(os.path.join(dp, f), base).replace(os.sep, '/')
                pages.setdefault(path, {})[lang] = read_src(lang, path)
    return pages


def resolve(lang, path, avail):
    """La misma página en el idioma pedido o en el de respaldo."""
    for l in [lang] + FALLBACK:
        if l in avail.get(path, ()):
            return url(l, path)
    return url('es', path)


def links(body, lang, avail):
    body = body.replace('href="@home#', 'href="%s#' % HOME[lang])
    body = body.replace('href="@home"', 'href="%s"' % HOME[lang])
    body = re.sub(r'(src|href)="@img/', r'\1="/img/', body)
    body = re.sub(r'href="@/([^"#]+)(#[^"]*)?"', lambda m: 'href="%s%s"' % (resolve(lang, m.group(1), avail), m.group(2) or ''), body)
    return body.replace('<!--ad-->', AD)


def chrome(lang, path, page, body, avail, extra_head=''):
    u = UI[lang]
    here = path
    nav_items = [('@home', u['home']), ('descargar.html', u['download']), ('guias/', u['guides']),
                 ('preguntas.html', u['faq']), ('novedades.html', u['news']), ('acerca.html', u['about']),
                 ('donar.html', u['donate'])]

    def href(p):
        return HOME[lang] if p == '@home' else resolve(lang, p, avail)

    section = 'guias/' if path.startswith('guias/') else path
    nav = ''.join('<a href="%s"%s>%s</a>' % (href(p), ' class="on"' if p == section else '', html.escape(t)) for p, t in nav_items)
    langs_here = [l for l in LANGS if l in avail.get(path, ())]
    alts = ''.join('<link rel="alternate" hreflang="%s" href="%s%s"/>\n' % (HTML_LANG[l].split('-')[0], BASE, url(l, path)) for l in langs_here)
    alts += '<link rel="alternate" hreflang="x-default" href="%s%s"/>\n' % (BASE, url('es' if 'es' in langs_here else langs_here[0], path))
    switch = ''.join('<a href="%s" hreflang="%s" lang="%s"%s>%s</a>' % (url(l, path), HTML_LANG[l].split('-')[0], HTML_LANG[l],
                     ' class="on"' if l == lang else '', NAME[l]) for l in langs_here)
    cols = [
        (u['c_prod'], [(href('descargar.html'), u['download']), (href('guias/'), u['guides']),
                       (href('guia.html'), u['install']), (href('novedades.html'), u['news'])]),
        (u['c_proj'], [(href('acerca.html'), u['about']), (href('donar.html'), u['donate']),
                       (href('contacto.html'), u['contact']), (href('preguntas.html'), u['faq'])]),
        (u['c_comm'], [('https://github.com/lordnordic-debug/StradaOS', 'GitHub'),
                       ('https://github.com/lordnordic-debug/StradaOS/issues', u['report']),
                       ('https://ko-fi.com/stradaos', 'Ko-fi')]),
        (u['c_legal'], [(href('privacidad.html'), u['privacy']), (href('terminos.html'), u['terms'])]),
    ]
    foot_cols = ''.join('<div><b>%s</b>%s</div>' % (html.escape(t), ''.join(
        '<a href="%s"%s>%s</a>' % (h, ' rel="noopener"' if h.startswith('http') else '', html.escape(x)) for h, x in ls)) for t, ls in cols)
    title = page['title'] + ' · StradaOS'
    canon = BASE + url(lang, path)
    other = json.dumps({l: url(l, path) for l in langs_here if l != lang})
    names = json.dumps({l: NAME[l] for l in LANGS})
    also = json.dumps({l: UI[l]['also'] for l in LANGS}, ensure_ascii=False)
    return f'''<!DOCTYPE html>
<html lang="{HTML_LANG[lang]}" dir="{'rtl' if lang in RTL else 'ltr'}">
<head>
<meta charset="utf-8"/>
<meta content="width=device-width, initial-scale=1, viewport-fit=cover" name="viewport"/>
<title>{html.escape(title)}</title>
<meta content="{html.escape(page['desc'])}" name="description"/>
<meta content="#0A0B0E" name="theme-color"/>
<meta content="StradaOS" property="og:site_name"/>
<meta content="{html.escape(title)}" property="og:title"/>
<meta content="{html.escape(page['desc'])}" property="og:description"/>
<meta content="{BASE}/img/og.png" property="og:image"/>
<meta content="{canon}" property="og:url"/>
<meta content="{OG_LOCALE[lang]}" property="og:locale"/>
<meta content="{'article' if path.startswith('guias/') and path != 'guias/' else 'website'}" property="og:type"/>
<link href="/img/favicon.png" rel="icon"/>
<link href="{canon}" rel="canonical"/>
{alts}<link href="/doc.css" rel="stylesheet"/>
<meta content="ca-pub-6147538339346917" name="google-adsense-account"/>
<script async crossorigin="anonymous" src="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=ca-pub-6147538339346917"></script>
{extra_head}</head>
<body>
<div class="wrap">
<div class="top">
<a class="home" href="{HOME[lang]}"><img alt="" src="/img/logo-192.png" width="44" height="44"/><b>StradaOS</b></a>
<nav class="lang" aria-label="{html.escape(u['langs'])}">{switch}</nav>
</div>
<nav class="nav">{nav}</nav>
<div class="also" id="also" hidden></div>
<main>
{body}
</main>
<footer class="foot">
<div class="cols">{foot_cols}</div>
<p>{html.escape(u['free'])}</p>
<p>{html.escape(u['legal'])}</p>
</footer>
</div>
<script>
(function(){{
  var O={other},N={names},A={also},cur='{lang}';
  var q=(location.search.match(/[?&]lang=([a-z]{{2}})/)||[])[1];
  if(q&&O[q]){{location.replace(O[q]+location.hash);return;}}
  var n=(navigator.language||'').slice(0,2).toLowerCase();
  if(n&&n!==cur&&O[n]){{var b=document.getElementById('also');b.innerHTML=A[n]+' <a href="'+O[n]+'">'+N[n]+'</a>';b.setAttribute('lang',n);b.hidden=false;}}
}})();
</script>
<script defer src="/ads.js"></script>
</body>
</html>
'''


def article_ld(lang, path, page):
    d = page.get('date') or datetime.date.today().isoformat()
    return '<script type="application/ld+json">%s</script>\n' % json.dumps({
        '@context': 'https://schema.org', '@type': 'Article', 'headline': page['title'], 'description': page['desc'],
        'inLanguage': HTML_LANG[lang], 'datePublished': d, 'dateModified': d,
        'author': {'@type': 'Organization', 'name': 'StradaOS', 'url': BASE + '/'},
        'publisher': {'@type': 'Organization', 'name': 'StradaOS', 'logo': {'@type': 'ImageObject', 'url': BASE + '/img/logo-192.png'}},
        'mainEntityOfPage': BASE + url(lang, path), 'image': BASE + '/img/og.png'}, ensure_ascii=False)


def guides_index(lang, pages, avail):
    u = UI[lang]
    cards = []
    for g in GUIDES:
        p = 'guias/%s.html' % g
        if p not in pages:
            continue
        l = lang if lang in pages[p] else next((x for x in FALLBACK if x in pages[p]), None)
        if not l:
            continue
        pg = pages[p][l]
        cards.append('<a class="card" href="%s"%s><b>%s</b><span>%s</span><em>%s %s</em></a>' % (
            url(l, p), '' if l == lang else ' lang="%s"' % HTML_LANG[l], html.escape(pg['title']), html.escape(pg['desc']), html.escape(UI[l]['read']), '←' if l in RTL else '→'))
    body = '<h1>%s</h1>\n<p class="muted">%s</p>\n<div class="cards">\n%s\n</div>' % (html.escape(u['g_title']), html.escape(u['g_lead']), '\n'.join(cards))
    return dict(title=u['g_title'], desc=u['g_desc'], body=body)


def more_guides(lang, path, avail):
    """Al final de cada guía, enlaces a las demás (en su idioma o el de respaldo)."""
    items = []
    for g in GUIDES:
        p = 'guias/%s.html' % g
        if p == path or p not in avail:
            continue
        items.append('<li><a href="%s">%s</a></li>' % (resolve(lang, p, avail), html.escape(TITLES.get((lang, p)) or TITLES.get(('en', p)) or TITLES.get(('es', p), g))))
    return '<nav class="more"><h2>%s</h2><ul>%s</ul></nav>' % (html.escape(UI[lang]['more']), ''.join(items))


TITLES = {}

# ───────────────────────── novedades desde changelogs/ ─────────────────────────


def vkey(v):
    return tuple(int(x) for x in re.findall(r'\d+', v))


def inline(t):
    t = html.escape(t, quote=False)
    t = re.sub(r'\*\*(.+?)\*\*', r'<b>\1</b>', t)
    t = re.sub(r'(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?![\w*])', r'<i>\1</i>', t)
    t = re.sub(r'`([^`]+)`', r'<code>\1</code>', t)
    t = re.sub(r'\[([^\]]+)\]\((https?://[^)\s]+)\)', r'<a href="\2" rel="noopener">\1</a>', t)
    return t


def md(text):
    out, ul = [], False
    for line in text.replace('\r', '').split('\n'):
        st = line.strip()
        if not st or st.startswith('# ') or st.startswith('[](#'):
            if ul and not st:
                out.append('</ul>')
                ul = False
            continue
        if st.startswith(('- ', '* ')):
            if not ul:
                out.append('<ul>')
                ul = True
            out.append('<li>' + inline(st[2:]) + '</li>')
        elif line.startswith('  ') and ul and out:
            out[-1] = out[-1][:-5] + ' ' + inline(st) + '</li>'
        elif st.startswith('## ') or st.startswith('### '):
            if ul:
                out.append('</ul>')
                ul = False
            out.append('<h3>' + inline(st.lstrip('#').strip()) + '</h3>')
        else:
            if ul:
                out.append('</ul>')
                ul = False
            out.append('<p>' + inline(st) + '</p>')
    if ul:
        out.append('</ul>')
    return '\n'.join(out)


def release_dates():
    """Fecha de cada versión desde la API de GitHub (si no hay internet, sin fechas)."""
    dates = {}
    tok = os.environ.get('GITHUB_TOKEN')
    for page in range(1, 4):
        try:
            rq = urllib.request.Request('https://api.github.com/repos/lordnordic-debug/StradaOS/releases?per_page=100&page=%d' % page,
                                        headers=dict({'Accept': 'application/vnd.github+json'}, **({'Authorization': 'Bearer ' + tok} if tok else {})))
            rel = json.load(urllib.request.urlopen(rq, timeout=20))
        except Exception as e:
            print('sin fechas de GitHub:', e, file=sys.stderr)
            break
        if not rel:
            break
        for r in rel:
            tag = (r.get('tag_name') or '').lstrip('v')
            if re.match(r'^\d+\.\d+\.\d+$', tag) and r.get('published_at'):
                dates[tag] = r['published_at'][:10]
    return dates


MES_ES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre']
MES_EN = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']


def novedades():
    d = os.path.join(ROOT, 'changelogs')
    vers = sorted([f[:-3] for f in os.listdir(d) if re.match(r'^\d+\.\d+\.\d+\.md$', f)], key=vkey, reverse=True)
    dates = release_dates()
    es, en = [], []
    es.append('<h1>Novedades de cada versión</h1>\n<p class="muted">StradaOS se actualiza solo: cuando sale una versión, la pantalla te avisa con un código QR. Aquí está todo lo que cambió, de la más nueva a la más antigua.</p>\n<a class="btn" href="@/descargar.html">Descargar la última versión</a>')
    en.append('<h1>What\'s new in each version</h1>\n<p class="muted">StradaOS updates itself: when a version comes out, the screen tells you with a QR code. Here is everything that changed, newest first.</p>\n<a class="btn" href="@/descargar.html">Download the latest version</a>')
    for k, v in enumerate(vers):
        s = open(os.path.join(d, v + '.md'), encoding='utf-8').read()
        parts = re.split(r'\n\[\]\(#lang-en\)\n', s, maxsplit=1)
        p_es, p_en = parts[0], parts[1] if len(parts) > 1 else parts[0]
        dt = dates.get(v)
        de = dn = ''
        if dt:
            y, m, dd = dt.split('-')
            de = ' <span class="muted">· %d de %s de %s</span>' % (int(dd), MES_ES[int(m) - 1], y)
            dn = ' <span class="muted">· %s %d, %s</span>' % (MES_EN[int(m) - 1], int(dd), y)
        es.append('<h2 id="v%s">StradaOS %s%s</h2>\n%s' % (v, v, de, md(p_es)))
        en.append('<h2 id="v%s">StradaOS %s%s</h2>\n%s' % (v, v, dn, md(p_en)))
        if k in (1, 5, 11, 19, 29):
            es.append('<!--ad-->')
            en.append('<!--ad-->')
    return {
        'es': dict(title='Novedades de cada versión', desc='Todo lo que cambió en cada versión de StradaOS, el launcher gratis y de código abierto para pantallas Android de carro.', body='\n\n'.join(es)),
        'en': dict(title='What\'s new in each version', desc='Everything that changed in each version of StradaOS, the free and open-source launcher for Android car screens.', body='\n\n'.join(en)),
    }


def main():
    pages = collect()
    pages['novedades.html'] = novedades()
    for p, by in pages.items():
        for l, pg in by.items():
            TITLES[(l, p)] = pg['title']
    pages['guias/'] = {l: None for l in LANGS}
    avail = {p: set(by) for p, by in pages.items()}
    for l in LANGS:
        pages['guias/'][l] = guides_index(l, pages, avail)

    sm = {}
    for p, by in sorted(pages.items()):
        for l, pg in by.items():
            body = links(pg['body'], l, avail)
            extra = ''
            if p.startswith('guias/') and p != 'guias/':
                body += '\n' + links(more_guides(l, p, avail), l, avail)
                extra = article_ld(l, p, pg)
            f = out_file(l, p)
            os.makedirs(os.path.dirname(f), exist_ok=True)
            open(f, 'w', encoding='utf-8').write(chrome(l, p, pg, body, avail, extra))
            sm.setdefault(p, []).append(l)
        print('ok', p, ' '.join(sorted(by)))

    today = datetime.date.today().isoformat()
    x = ['<?xml version="1.0" encoding="UTF-8"?>',
         '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">',
         '  <url><loc>%s/</loc><lastmod>%s</lastmod></url>' % (BASE, today)]
    for p, ls in sorted(sm.items()):
        alt = ''.join('<xhtml:link rel="alternate" hreflang="%s" href="%s%s"/>' % (HTML_LANG[a].split('-')[0], BASE, url(a, p)) for a in ls)
        for l in ls:
            x.append('  <url><loc>%s%s</loc><lastmod>%s</lastmod>%s</url>' % (BASE, url(l, p), today, alt if len(ls) > 1 else ''))
    x.append('</urlset>')
    open(os.path.join(SITE, 'sitemap.xml'), 'w', encoding='utf-8').write('\n'.join(x) + '\n')
    # probar/ no se bloquea (el rastreador de AdSense tiene que poder entrar); lleva «noindex» en su HTML
    open(os.path.join(SITE, 'robots.txt'), 'w', encoding='utf-8').write(
        'User-agent: *\nAllow: /\n\nUser-agent: Mediapartners-Google\nAllow: /\n\nSitemap: %s/sitemap.xml\n' % BASE)


if __name__ == '__main__':
    main()
