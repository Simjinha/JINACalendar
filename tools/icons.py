#!/usr/bin/env python3
"""Lucide SVG(ISC) 아이콘을 안드로이드 VectorDrawable로 바꾼다.  사용: icons.py <lucide icons 폴더> <res/drawable>"""
import sys, re, pathlib, xml.etree.ElementTree as ET
SRC, OUT = map(pathlib.Path, sys.argv[1:3])
ICONS = dict(home='house', calendar='calendar-days', plus='plus', stats='chart-column', settings='settings',
  left='chevron-left', right='chevron-right', down='chevron-down', check='check', close='x',
  play='play', pause='pause', prev='skip-back', next='skip-forward', music='music', pin='map-pin', palette='palette',
  bell='bell', repeat='repeat', share='share-2', trash='trash-2', clock='clock', search='search', user='user', users='users',
  wallet='wallet', briefcase='briefcase', heart='heart', pencil='pencil', download='download', upload='upload', sun='sun', moon='moon',
  phone='smartphone', list='list-checks', refresh='refresh-cw', sliders='sliders-horizontal', memo='sticky-note', info='info',
  widgets='layout-grid', auto='sun-moon', locate='locate-fixed', drop='droplet', wind='wind', volume='volume-2', quiet='volume-1', mute='volume-x', queue='list-music')
FILLED = {'play', 'pause', 'prev', 'next'}
f = lambda e, k, d=0.0: float(e.get(k, d))
def path(e):
    t = e.tag.split('}')[-1]
    if t == 'path': return e.get('d')
    if t == 'line': return f"M{e.get('x1')},{e.get('y1')}L{e.get('x2')},{e.get('y2')}"
    if t in ('polyline', 'polygon'):
        n = re.findall(r'-?[\d.]+', e.get('points')); p = [f'{a},{b}' for a, b in zip(n[::2], n[1::2])]
        return 'M' + 'L'.join(p) + ('Z' if t == 'polygon' else '')
    if t in ('circle', 'ellipse'):
        x, y = f(e, 'cx'), f(e, 'cy'); rx = f(e, 'r') or f(e, 'rx'); ry = f(e, 'r') or f(e, 'ry')
        return f'M{x-rx:g},{y:g}a{rx:g},{ry:g} 0 1,0 {2*rx:g},0a{rx:g},{ry:g} 0 1,0 {-2*rx:g},0'
    if t == 'rect':
        x, y, w, h = (f(e, k) for k in ('x', 'y', 'width', 'height')); r = f(e, 'rx') or f(e, 'ry')
        return f'M{x+r:g},{y:g}h{w-2*r:g}a{r:g},{r:g} 0 0 1 {r:g},{r:g}v{h-2*r:g}a{r:g},{r:g} 0 0 1 {-r:g},{r:g}h{-(w-2*r):g}a{r:g},{r:g} 0 0 1 {-r:g},{-r:g}v{-(h-2*r):g}a{r:g},{r:g} 0 0 1 {r:g},{-r:g}z'
    raise SystemExit(f'unknown {t}')
for name, src in ICONS.items():
    root = ET.parse(SRC / f'{src}.svg').getroot()
    out = ['<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">']
    for e in root:
        fill = ' android:fillColor="#FF000000"' if name in FILLED else ''
        out.append(f'  <path android:pathData="{path(e)}"{fill} android:strokeColor="#FF000000" android:strokeWidth="2" android:strokeLineCap="round" android:strokeLineJoin="round"/>')
    out.append('</vector>\n')
    (OUT / f'ic_{name}.xml').write_text('\n'.join(out))
print(len(ICONS), 'icons')
