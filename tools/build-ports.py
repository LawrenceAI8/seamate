"""Packs the port codes that crews enter as a destination into app/src/main/assets/ports.txt, one "NLRTMRotterdam" per line.

Usage: python tools/build-ports.py <code-list.csv from https://github.com/datasets/un-locode>
"""
import csv, re, sys
from pathlib import Path

rows = [r for r in csv.DictReader(open(sys.argv[1], encoding='utf8')) if r['Location'] and r['Change'] != 'X']
# A code that is also the name of a place, such as MALTA, can't be told from the name.
words = {w for r in rows for n in (r['Name'], r['NameWoDiacritics']) for w in [n.upper(), n.upper().split(' ')[0]]}
# Common codes whose entry names an airport or carries an odd ending.
NAMES = {'CNSHA': 'Shanghai', 'CNNGB': 'Ningbo'}
tidy = lambda n: re.sub(r'( International)?( Apt| Pt)$', '', n.split('=')[0].strip())
best = {}
for r in rows:
    # Seaports, and airports because some crews use the airport's code for the same city. A port's own entry wins, then the newest.
    f = r['Function']
    if f[:1] != '1' and f[3:4] != '4': continue
    code = r['Country'] + r['Location']; rank = (f[:1] == '1', r['Change'] != '#', r['Date'][:2] < '50', r['Date'])
    if code not in best or rank > best[code][0]: best[code] = (rank, NAMES.get(code) or tidy(r['Name']))
lost = sorted(c for c in best if c in words)
out = Path(__file__).parent.parent / 'app/src/main/assets/ports.txt'
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(''.join(f'{c}{n}\n' for c, (_, n) in sorted(best.items()) if c not in words), 'utf8', newline='\n')
print(len(best) - len(lost), 'codes,', out.stat().st_size // 1024, 'KB. Left out:', ' '.join(f'{c}={best[c][1]}' for c in lost))
