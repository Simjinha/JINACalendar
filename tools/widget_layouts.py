#!/usr/bin/env python3
"""위젯 레이아웃을 만든다. 사용: widget_layouts.py <res>
위젯은 구역(시계, 달력, 할일, 음악)마다 그림 한 장(ImageView)과 그 위의 누르는 칸으로 되어 있다.
칸 크기는 Widgets.kt의 상수와 맞아야 한다."""
import sys, pathlib
RES = pathlib.Path(sys.argv[1]); L = RES / 'layout'
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- tools/widget_layouts.py 가 만든 파일 -->\n'
def tag(name, body='', **a):
    s = ' '.join(f'android:{k}="{v}"' for k, v in a.items())
    return f'<{name} {s}>{body}</{name}>' if body else f'<{name} {s}/>'
def size(w='match_parent', h='match_parent', **k): return dict(layout_width=w, layout_height=h, **k)
def img(id, **k): return tag('ImageView', id='@+id/' + id, **{'scaleType': 'fitXY', 'importantForAccessibility': 'no', **size(), **k})
def tap(id, **k): return tag('TextView', id='@+id/' + id, background='@drawable/tap', **k)
def write(n, s): (L / n).write_text(HEAD + s.replace(' ', f' {NS} ', 1) + '\n')

hand = lambda c: dict(dial='@drawable/w_dial', hand_hour=f'@drawable/w_hour_{c}', hand_minute=f'@drawable/w_min_{c}')
clock = tag('TextClock', id='@+id/clock_date', format12Hour='M월 d일 EEEE', format24Hour='M월 d일 EEEE', textSize='13dp', maxLines='1', ellipsize='end', includeFontPadding='false', **size('wrap_content', 'wrap_content'))
time = tag('LinearLayout',
    tag('TextClock', id='@+id/clock_time', format12Hour='h:mm', format24Hour='H:mm', textSize='42dp', maxLines='1', includeFontPadding='false', fontFamily='sans-serif-medium', letterSpacing='-0.03', **size('wrap_content', 'wrap_content')) +
    tag('TextClock', id='@+id/clock_half', format12Hour='a', format24Hour=' ', textSize='13dp', maxLines='1', includeFontPadding='false', layout_marginStart='5dp', **size('wrap_content', 'wrap_content')),
    orientation='horizontal', baselineAligned='true', layout_marginTop='3dp', **size('wrap_content', 'wrap_content'))
write('s_clock.xml', tag('FrameLayout', img('clock_img') + tag('LinearLayout',
    tag('LinearLayout',
        tag('LinearLayout',
            tag('AnalogClock', id='@+id/clock_an_l', visibility='gone', **hand('l'), **size('68dp', '68dp', layout_marginEnd='12dp')) +
            tag('AnalogClock', id='@+id/clock_an_d', visibility='gone', **hand('d'), **size('68dp', '68dp', layout_marginEnd='12dp')) +
            tag('LinearLayout', clock + time, orientation='vertical', **size('0dp', 'wrap_content', layout_weight='1')),
            id='@+id/clock_tap', orientation='horizontal', gravity='center_vertical', paddingStart='14dp', background='@drawable/tap', **size('0dp', layout_weight='1.12')) +
        tap('weather_tap', **size('0dp', layout_weight='1')),
        orientation='horizontal', baselineAligned='false', **size(h='0dp', layout_weight='1')) +
    tap('clock_strip', visibility='gone', **size(h='82dp')),
    orientation='vertical', **size()), id='@+id/s_clock', **size()))

rows = ''.join(tag('LinearLayout', ''.join(tap(f'c{r*7+c}', **size('0dp', layout_weight='1')) for c in range(7)),
    id=f'@+id/r{r}', orientation='horizontal', baselineAligned='false', **size(h='0dp', layout_weight='1')) for r in range(6))
write('s_cal.xml', tag('FrameLayout', img('cal_img') + tag('LinearLayout',
    tag('LinearLayout', tap('cal_title', **size('0dp', layout_weight='1')) + ''.join(tag('ImageView', id='@+id/' + i, contentDescription=d, scaleType='fitXY', **size('38dp', '38dp')) for i, d in (('cal_prev', '이전 달'), ('cal_next', '다음 달'))),
        orientation='horizontal', gravity='center_vertical', paddingEnd='2dp', **size(h='40dp')) +
    tag('LinearLayout', rows, orientation='vertical', layout_marginTop='18dp', **size(h='0dp', layout_weight='1')),
    orientation='vertical', padding='6dp', **size()), id='@+id/s_cal', **size()))

write('s_todo.xml', tag('FrameLayout', img('todo_img') + tag('LinearLayout',
    tag('LinearLayout', tap('todo_head', **size('0dp', layout_weight='1')) + tag('ImageView', id='@+id/todo_add', contentDescription='할일 추가', scaleType='fitXY', **size('44dp', '44dp')),
        orientation='horizontal', gravity='center_vertical', paddingEnd='4dp', **size(h='44dp')) +
    tag('FrameLayout', tag('ListView', id='@+id/todo_list', divider='@null', dividerHeight='0dp', scrollbars='none', listSelector='@android:color/transparent', **size()) + img('todo_empty', scaleType='center'), **size(h='0dp', layout_weight='1')),
    orientation='vertical', padding='6dp', **size()), id='@+id/s_todo', **size()))

# 뮤직은 크기마다 모양이 달라서 누르는 칸의 자리를 실행 중에 여백으로 정한다(MusicArt.kt의 Spot)
SPOTS = ('open', 'down', 'up', 'mute', 'prev', 'play', 'hub', 'next', 'list')
spot = lambda n: tag('FrameLayout', tag('TextView', id=f'@+id/m_{n}', background='@drawable/' + ('tap' if n in ('open', 'down', 'up') else 'tap_round'), **size()), id=f'@+id/sm_{n}', visibility='gone', **size())
write('s_music.xml', tag('FrameLayout', img('music_img') +
    tag('FrameLayout', tag('Chronometer', id='@+id/m_time', textSize='11dp', maxLines='1', includeFontPadding='false', fontFamily='sans-serif-medium', gravity='center_vertical', importantForAccessibility='no', **size()), id='@+id/sm_time', visibility='gone', **size()) +
    ''.join(map(spot, SPOTS)), id='@+id/s_music', **size()))

def inc(n, h, w=None, top=True):
    a = dict(layout_width='match_parent', layout_height=h); s = f'<include layout="@layout/{n}" '
    if w: a['layout_weight'] = w
    if top: a['layout_marginTop'] = '8dp'
    return s + ' '.join(f'android:{k}="{v}"' for k, v in a.items()) + '/>'
def root(body): return tag('FrameLayout', tag('LinearLayout', body, orientation='vertical', **size()), id='@android:id/background', **size())
write('w_all.xml', root(inc('s_clock', '88dp', top=False) + inc('s_cal', '0dp', '1.3') + inc('s_todo', '0dp', '1') + inc('s_music', '64dp')))
write('w_solo.xml', root(''.join(inc(n, '0dp', '1', False) for n in ('s_clock', 's_cal', 's_todo', 's_music'))))
write('w_row.xml', tag('FrameLayout', img('row_img', layout_height='48dp') + tap('row_tap', **size(h='48dp')), id='@+id/row', **size(h='48dp')))
write('w_rowhead.xml', tag('FrameLayout', img('row_img', layout_height='28dp'), id='@+id/row', **size(h='28dp')))
write('w_loading.xml', tag('FrameLayout', tag('TextView', text='나고캘린더', textColor='#FFFFFFFF', gravity='center', **size()), background='@drawable/w_loading', **size()))

D = RES / 'drawable'
def d(n, s): (D / n).write_text(HEAD + s.replace(' ', f' {NS} ', 1) + '\n')
d('tap.xml', '<ripple android:color="#33808A9A"><item android:id="@android:id/mask"><shape android:shape="rectangle"><solid android:color="#FF000000"/><corners android:radius="12dp"/></shape></item></ripple>')
d('tap_round.xml', '<ripple android:color="#33808A9A"><item android:id="@android:id/mask"><shape android:shape="rectangle"><solid android:color="#FF000000"/><corners android:radius="100dp"/></shape></item></ripple>')
d('w_loading.xml', '<shape android:shape="rectangle"><solid android:color="#80707478"/><corners android:radius="24dp"/></shape>')
V = 'android:width="200dp" android:height="200dp" android:viewportWidth="200" android:viewportHeight="200"'
d('w_dial.xml', f'<vector {V}><path android:pathData="M0,0h200v200h-200z" android:fillColor="#00000000"/></vector>')
for c, col in (('l', '#FF1B2433'), ('d', '#FFFFFFFF')):
    line = lambda y, w: f'<vector {V}><path android:pathData="M100,106L100,{y}" android:strokeColor="{col}" android:strokeWidth="{w}" android:strokeLineCap="round"/><path android:pathData="M94,100a6,6 0 1,0 12,0a6,6 0 1,0 -12,0" android:fillColor="{col}"/></vector>'
    d(f'w_hour_{c}.xml', line(58, 10)); d(f'w_min_{c}.xml', line(36, 7))
KINDS = dict(all=(4, 5, 250, 320, 'w_all', '시계, 날씨, 달력, 할일, 뮤직을 한 번에'), clock=(4, 2, 250, 84, 'w_solo', '시계와 날씨, 이번 주 예보'), month=(4, 4, 250, 220, 'w_solo', '한 달 달력. 날짜를 누르면 그날 할일'), todo=(4, 3, 200, 120, 'w_solo', '오늘과 앞으로의 할일. 눌러서 체크'), music=(4, 1, 220, 56, 'w_solo', '턴테이블. 재생, 이전, 다음, 소리 크기'), wheel=(2, 3, 120, 180, 'w_solo', '클릭휠 플레이어. 커버와 휠로 조작'), tape=(4, 2, 220, 110, 'w_solo', '카세트테이프 모양 플레이어. 재생, 이전, 다음, 소리 크기'))
for k, (cx, cy, mw, mh, lay, desc) in KINDS.items():
    (RES / 'xml' / f'widget_{k}.xml').write_text(HEAD + f'''<appwidget-provider {NS}
    android:minWidth="{mw}dp" android:minHeight="{mh}dp" android:targetCellWidth="{cx}" android:targetCellHeight="{cy}"
    android:minResizeWidth="{dict(all=220, wheel=120, tape=120).get(k, 180)}dp" android:minResizeHeight="{dict(all=240, clock=56, month=160, todo=100, music=50, wheel=110, tape=50)[k]}dp"
    android:resizeMode="horizontal|vertical" android:updatePeriodMillis="1800000" android:initialLayout="@layout/w_loading"
    android:previewImage="@drawable/preview_{k}" android:description="@string/widget_{k}_desc"
    android:configure="kr.nago.calendar.ui.WidgetConfigActivity" android:widgetFeatures="reconfigurable|configuration_optional" android:widgetCategory="home_screen"/>
''')
names = dict(all='나고 올인원', clock='나고 시계·날씨', month='나고 달력', todo='나고 할일', music='나고 턴테이블', wheel='나고 클릭휠', tape='나고 카세트')
(RES / 'values' / 'strings.xml').write_text(HEAD + '<resources>\n  <string name="app">나고캘린더</string>\n  <string name="music_service">나고캘린더 뮤직 컨트롤</string>\n' + ''.join(f'  <string name="widget_{k}">{names[k]}</string>\n  <string name="widget_{k}_desc">{v[5]}</string>\n' for k, v in KINDS.items()) + '</resources>\n')
