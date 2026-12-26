"""Packs the logos of shipping companies into app/src/main/assets/logos: one small WebP per company, a list of their ships, and credits.

Usage: python tools/build-logos.py <cache folder>
Which ship belongs to whom comes from Wikidata (CC0), the pictures from Wikimedia Commons. Only the files named in logos-checked.txt are used:
each was looked at, because Commons also has photos, military emblems and flags of companies that no longer exist.
The logos are trademarks of their companies and are only used to tell ships apart. See NOTICE.md.
"""
import collections, hashlib, html, json, re, sys, time, urllib.error, urllib.parse, urllib.request
from pathlib import Path
import numpy as np
from PIL import Image

cache = Path(sys.argv[1]); (cache / 'img').mkdir(parents=True, exist_ok=True)
here = Path(__file__).parent; out = here.parent / 'app/src/main/assets/logos'
UA = {'User-Agent': 'SeaMate/1.1 (https://github.com/LawrenceAI8/seamate)'}
SIZE = (216, 66)

def get(url, body=None, **more):
    for wait in (2, 5, 15, 0):
        try: return urllib.request.urlopen(urllib.request.Request(url, body, {**UA, **more}), timeout=90).read()
        except urllib.error.HTTPError as e:
            if not wait: raise
            time.sleep(float(e.headers.get('Retry-After') or wait))

def companies():
    """IMO number, whether operator or owner, company and logo file. Statements with an end date and companies that closed are left out."""
    if (cache / 'rows.json').exists(): return json.loads((cache / 'rows.json').read_text('utf8'))
    rows = []
    for p in ('P137', 'P127'):
        q = f'SELECT ?i ?c ?cLabel ?logo WHERE {{ ?s wdt:P458 ?i ; p:{p} ?st . ?st ps:{p} ?c ; a wikibase:BestRank . FILTER NOT EXISTS {{ ?st pq:P582 ?e }} ?c wdt:P154 ?logo . FILTER NOT EXISTS {{ ?c wdt:P576 ?gone }} SERVICE wikibase:label {{ bd:serviceParam wikibase:language "en,mul,de,fr,no,nl" }} }}'
        for x in json.loads(get('https://query.wikidata.org/sparql?query=' + urllib.parse.quote(q), Accept='application/sparql-results+json'))['results']['bindings']:
            if x['i']['value'].isdigit(): rows.append([int(x['i']['value']), p, x['c']['value'].split('/')[-1], x['cLabel']['value'], urllib.parse.unquote(x['logo']['value']).split('Special:FilePath/')[-1]])
    (cache / 'rows.json').write_text(json.dumps(rows), 'utf8'); return rows

def about(files):
    if (cache / 'info.json').exists(): return json.loads((cache / 'info.json').read_text('utf8'))
    info = {}
    for k in range(0, len(files), 25):
        d = json.loads(get('https://commons.wikimedia.org/w/api.php', urllib.parse.urlencode({'action': 'query', 'format': 'json', 'prop': 'imageinfo', 'iiprop': 'url|extmetadata', 'iiextmetadatafilter': 'Artist|LicenseShortName', 'iiurlwidth': '500', 'titles': '|'.join('File:' + f for f in files[k:k + 25])}).encode()))
        back = {x['to']: x['from'] for x in d['query'].get('normalized', [])}
        for p in d['query']['pages'].values():
            if 'imageinfo' in p: info[back.get(p['title'], p['title'])[5:]] = p['imageinfo'][0]
        time.sleep(.4)
    (cache / 'info.json').write_text(json.dumps(info), 'utf8'); return info

def picture(f, info):
    p = cache / 'img' / hashlib.md5(f.encode()).hexdigest()
    if not p.exists(): p.write_bytes(get(info[f].get('thumburl') or info[f]['url'])); time.sleep(.3)
    return cut(np.asarray(Image.open(p).convert('RGBA')).astype(float))

def cut(a):
    """The logo without its margins. A plain white backdrop is made transparent."""
    edge = np.concatenate([a[0], a[-1], a[:, 0], a[:, -1]])
    if (edge[:, 3] > 250).mean() > .9:
        back = np.median(edge[:, :3], axis=0); same = (np.abs(edge[:, :3] - back).max(axis=1) < 14).mean()
        if same > .9 and back.min() > 225:
            # Un-mixes the backdrop, so soft edges stay soft.
            d = np.where(a[..., :3] < back, (back - a[..., :3]) / back, (a[..., :3] - back) / np.maximum(255 - back, 1)); al = d.max(axis=2)
            al = np.where(al < .03, 0, np.clip(al * 1.35, 0, 1)); s = np.maximum(al, .01)[..., None]
            a = np.dstack([np.clip((a[..., :3] - back * (1 - s)) / s, 0, 255), al * 255])
    ys, xs = np.where(a[..., 3] > 40)
    return a[ys.min():ys.max() + 1, xs.min():xs.max() + 1]

def pack(a):
    # Shrinks colour and transparency together, so no dark or light rims appear.
    al = a[..., 3:] / 255; pre = np.dstack([a[..., :3] * al, a[..., 3:]])
    h, w = a.shape[:2]; k = min(SIZE[0] / w, SIZE[1] / h); to = (max(1, round(w * k)), max(1, round(h * k)))
    ch = [np.asarray(Image.fromarray(pre[..., i].astype('float32')).resize(to, Image.LANCZOS)) for i in range(4)]
    al = np.clip(ch[3], 0, 255); rgb = np.dstack(ch[:3]) / np.maximum(al / 255, .004)[..., None]
    return Image.fromarray(np.dstack([np.clip(rgb, 0, 255), al]).round().astype('uint8'), 'RGBA')

rows = companies(); info = about(sorted({r[4] for r in rows})); good = set((here / 'logos-checked.txt').read_text('utf8').splitlines())
label = {r[2]: r[3] for r in rows}; file = {}
for r in sorted(rows, key=lambda r: r[4]):
    if r[4] in good: file.setdefault(r[2], r[4])
by = collections.defaultdict(lambda: {'P137': set(), 'P127': set()})
for i, p, c, _, _ in rows: by[i][p].add(c)
fleet = collections.defaultdict(list)
for i, who in by.items():
    # Whoever runs the ship counts, else its owner. Two of them would be a guess.
    who = who['P137'] or who['P127']
    if len(who) == 1 and (c := next(iter(who))) in file and 1_000_000 <= i <= 9_999_999: fleet[c].append(i)

out.mkdir(parents=True, exist_ok=True)
for f in out.glob('*'): f.unlink()
for c in fleet: pack(picture(file[c], info)).save(out / f'{c}.webp', 'WEBP', quality=80, alpha_quality=80, method=6)
(out / 'fleet.txt').write_text(''.join(f'{c}\t{label[c]}\t{" ".join(map(str, sorted(fleet[c])))}\n' for c in sorted(fleet, key=lambda c: -len(fleet[c]))), 'utf8', newline='\n')
plain = lambda s: re.sub(r'\s+', ' ', html.unescape(re.sub(r'<[^>]+>', ' ', s or ''))).strip()
credits = []
for c in sorted(fleet, key=lambda c: label[c].lower()):
    m = info[file[c]].get('extmetadata', {}); licence = m.get('LicenseShortName', {}).get('value', '')
    if licence not in ('Public domain', 'CC0'): credits.append(f'{label[c]}: {plain(m.get("Artist", {}).get("value"))[:80] or "author not named"}, {licence}')
(out / 'credits.txt').write_text('\n'.join(credits) + '\n', 'utf8', newline='\n')
print(len(fleet), 'companies,', sum(map(len, fleet.values())), 'ships,', sum(f.stat().st_size for f in out.glob('*')) // 1024, 'KB,', len(credits), 'credits')
