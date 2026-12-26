#!/usr/bin/env python3
"""Fuente única de los iconos: genera PulsarIcons.kt y una lámina PNG (PIL) para revisarlos. Cuadrícula de 24."""
import math, os, re
from PIL import Image, ImageDraw
def C(cx, cy, r):
    k = r * 0.5523
    return (f"M{cx-r} {cy}C{cx-r} {cy-k:.2f} {cx-k:.2f} {cy-r} {cx} {cy-r}C{cx+k:.2f} {cy-r} {cx+r} {cy-k:.2f} {cx+r} {cy}"
            f"C{cx+r} {cy+k:.2f} {cx+k:.2f} {cy+r} {cx} {cy+r}C{cx-k:.2f} {cy+r} {cx-r} {cy+k:.2f} {cx-r} {cy}Z")
def R(x, y, w, h, r):
    return (f"M{x+r} {y}H{x+w-r}Q{x+w} {y} {x+w} {y+r}V{y+h-r}Q{x+w} {y+h} {x+w-r} {y+h}H{x+r}Q{x} {y+h} {x} {y+h-r}V{y+r}Q{x} {y} {x+r} {y}Z")
teeth = ''.join(f"M{12+6.8*math.cos(a):.2f} {12+6.8*math.sin(a):.2f}L{12+9*math.cos(a):.2f} {12+9*math.sin(a):.2f}" for a in [i*math.pi/4 for i in range(8)])
HEART = "M12 19.5C7 15.8 3.8 12.8 3.8 9.2C3.8 6.8 5.7 5 8 5C9.7 5 11.2 6 12 7.4C12.8 6 14.3 5 16 5C18.3 5 20.2 6.8 20.2 9.2C20.2 12.8 17 15.8 12 19.5Z"
REPEAT = "M4.8 11V10.5C4.8 8.3 6.4 6.6 8.6 6.6H18M15.6 3.8L18.4 6.6L15.6 9.4M19.2 13V13.5C19.2 15.7 17.6 17.4 15.4 17.4H6M8.4 14.6L5.6 17.4L8.4 20.2"
CORNERS = "M4 8.5V6Q4 4 6 4H8.5M15.5 4H18Q20 4 20 6V8.5M20 15.5V18Q20 20 18 20H15.5M8.5 20H6Q4 20 4 18V15.5"
CIRCLE = C(12, 12, 8.7)
# nombre: (trazo, relleno[, grosor])
ICONS = {
 'PlayArrow': ('', "M8 5.5L18.5 12L8 18.5Z"), 'Pause': ("M8.3 6V18M15.7 6V18", '', 3.8),
 'SkipNext': ("M18.3 6V18", "M5.5 6.5L14.2 12L5.5 17.5Z"), 'SkipPrevious': ("M5.7 6V18", "M18.5 6.5L9.8 12L18.5 17.5Z"),
 'Shuffle': ("M3.5 7H6.5C11 7 12.5 17 17 17H19.8M3.5 17H6.5C8.3 17 9.5 15.6 10.4 14.1M13.4 9.9C14.3 8.4 15.4 7 17 7H19.8M17.8 4.6L20.4 7L17.8 9.4M17.8 14.6L20.4 17L17.8 19.4", ''),
 'Repeat': (REPEAT, ''), 'RepeatOne': (REPEAT + "M11 10.8L12.5 9.9V14.3", ''),
 'Favorite': ('', HEART), 'FavoriteBorder': (HEART, ''),
 'ArrowBack': ("M14.8 5L8 12L14.8 19", '', 2.9), 'ChevronRight': ("M9.2 5L16 12L9.2 19", '', 2.9), 'KeyboardArrowDown': ("M5 9L12 15.8L19 9", '', 2.9),
 'Tune': ("M4 7H10M16.5 7H20M4 17H7.5M14 17H20" + C(13.2, 7, 2.6) + C(10.8, 17, 2.6), ''),
 'QueueMusic': ("M4 6.5H14.5M4 11.5H14.5M4 16.5H9M18.6 16.5V8L21 9.6", C(16.4, 17, 2)),
 'PlaylistPlay': ("M4 6.5H18M4 11.5H18M4 16.5H9.5", "M14.5 14.3L19.8 17.4L14.5 20.5Z"),
 'GraphicEq': ("M4 10.2V13.8M8 6.5V17.5M12 3.8V20.2M16 7.5V16.5M20 10.2V13.8", ''),
 'TextFields': ("M6 4.5H18Q21 4.5 21 7.5V14Q21 17 18 17H11L6.5 20.5V17H6Q3 17 3 14V7.5Q3 4.5 6 4.5ZM8 9.2H16M8 12.8H13", ''),
 'Person': (C(12, 8, 3.7) + "M4.8 20C4.8 16.2 8 14.4 12 14.4C16 14.4 19.2 16.2 19.2 20", ''),
 'MoreVert': ('', C(12, 5.2, 1.5) + C(12, 12, 1.5) + C(12, 18.8, 1.5)), 'MoreHoriz': ('', C(5.2, 12, 1.5) + C(12, 12, 1.5) + C(18.8, 12, 1.5)),
 'LibraryMusic': (R(6.8, 3.3, 14, 14, 3) + "M3.4 7.5V17.6Q3.4 20.8 6.6 20.8H16.5M15.8 12.2V7L18 8", C(13.8, 12.4, 1.8)),
 'Edit': ("M4.5 19.5L5.6 15L15.4 5.2Q17 3.6 18.6 5.2L18.8 5.4Q20.4 7 18.8 8.6L9 18.4ZM13.6 7.2L16.8 10.4", ''),
 'Close': ("M6.5 6.5L17.5 17.5M17.5 6.5L6.5 17.5", ''), 'Add': ("M12 5V19M5 12H19", '', 2.9), 'Remove': ("M5 12H19", '', 2.9),
 'RemoveCircle': (CIRCLE + "M8 12H16", ''), 'RemoveCircleOutline': (CIRCLE + "M8 12H16", ''),
 'Check': ("M4.5 12.5L9.5 17.5L19.5 7", '', 2.9), 'CheckCircle': (CIRCLE + "M7.8 12.3L10.8 15.3L16.3 9.5", ''), 'RadioButtonUnchecked': (CIRCLE, ''),
 'Settings': (C(12, 12, 6.8) + teeth + C(12, 12, 2.4), '', 2.4), 'Search': (C(10.5, 10.5, 6.2) + "M15.2 15.2L20 20", '', 2.9),
 'Image': (R(3.8, 3.8, 16.4, 16.4, 3.5) + "M5 17L9.5 12.5L13 16L15.5 13.5L19.5 17.5", C(15, 8.8, 1.3)),
 'AddPhotoAlternate': ("M13 4H7Q4 4 4 7V17Q4 20 7 20H17Q20 20 20 17V11M5 17L9.5 12.5L13 16L15.5 13.5L19.5 17.5M18 2.8V8.2M15.3 5.5H20.7", ''),
 'Videocam': (R(3, 6, 12.5, 12, 3) + "M15.5 10.8L20.8 7.5V16.5L15.5 13.2", ''),
 'Palette': ("M12 3.5C7 3.5 3.5 7.3 3.5 12C3.5 16.7 7.3 20.5 12 20.5C13.6 20.5 14.3 19.5 14 18.2C13.6 16.5 14.6 15.3 16.2 15.3H17.6C19.6 15.3 20.5 14 20.5 12C20.5 7.3 17 3.5 12 3.5Z", C(8, 11, 1.1) + C(11, 7.8, 1.1) + C(15.5, 8.8, 1.1)),
 'Home': ("M3.8 11L12 4.2L20.2 11M6 10V17.5Q6 20 8.5 20H15.5Q18 20 18 17.5V10M10 20V14.8H14V20", ''),
 'Refresh': ("M19 12C19 15.9 15.9 19 12 19C8.1 19 5 15.9 5 12C5 8.1 8.1 5 12 5C14.5 5 16.6 6.2 17.9 8.2M18.6 4V8.6H14", ''),
 'RestartAlt': ("M5 12C5 15.9 8.1 19 12 19C15.9 19 19 15.9 19 12C19 8.1 15.9 5 12 5C9.5 5 7.4 6.2 6.1 8.2M5.4 4V8.6H10", ''),
 'History': ("M5 12C5 15.9 8.1 19 12 19C15.9 19 19 15.9 19 12C19 8.1 15.9 5 12 5C9.5 5 7.4 6.2 6.1 8.2M5.4 4V8.6H10M12 8.8V12.2L14.6 13.8", ''),
 'Schedule': (CIRCLE + "M12 7.3V12L15.2 14", ''), 'DragHandle': ("M5 9H19M5 15H19", '', 2.9),
 'Delete': ("M4.5 7H19.5M9 7V5Q9 3.8 10.2 3.8H13.8Q15 3.8 15 5V7M6.3 7L7.2 18Q7.4 20.2 9.5 20.2H14.5Q16.6 20.2 16.8 18L17.7 7M10 11V16M14 11V16", ''),
 'TrendingUp': ("M3.5 17L9.5 11L13.5 15L20 8.5M15 7.5H20.5V13", ''), 'SortByAlpha': ("M3.5 18L7.5 6L11.5 18M5 14H10M14.5 6.5H20L14.5 17.5H20", ''),
 'ScreenRotation': ("M11 4L20 13Q21.2 14.2 20 15.4L15.4 20Q14.2 21.2 13 20L4 11Q2.8 9.8 4 8.6L8.6 4Q9.8 2.8 11 4ZM16.5 3.5Q20 4.5 20.8 8M7.5 20.5Q4 19.5 3.2 16", '', 2.2),
 'MusicNote': ("M10.5 17V5L18 7", C(7.8, 17, 2.4)), 'LockOpen': (R(4.8, 11, 14.4, 9.5, 2.5) + "M8 11V8C8 5.6 9.8 3.8 12 3.8C14 3.8 15.6 5 16 6.8", ''),
 'Info': (CIRCLE + "M12 11V16.5", C(12, 7.6, 0.8)), 'FileOpen': ("M13 3.5H7Q4.8 3.5 4.8 5.7V18.3Q4.8 20.5 7 20.5H17Q19.2 20.5 19.2 18.3V9.7ZM13 3.5V9.7H19.2M9 15H15M12 12V18", ''),
 'Fullscreen': (CORNERS, ''), 'CenterFocusStrong': (CORNERS, C(12, 12, 2.6)),
 'AutoAwesome': ('', "M10 4C11 9 12 10 17 11C12 12 11 13 10 18C9 13 8 12 3 11C8 10 9 9 10 4ZM18 14C18.4 16.2 18.8 16.6 21 17C18.8 17.4 18.4 17.8 18 20C17.6 17.8 17.2 17.4 15 17C17.2 16.6 17.6 16.2 18 14Z"),
 'Album': (CIRCLE + C(12, 12, 2.6), ''),
}

def points(d):
    """Aplana la ruta (M L H V C Q Z) en listas de puntos."""
    tok = re.findall(r'[MLHVCQZ]|-?\d+(?:\.\d+)?', d); i = 0; paths = []; cur = []; p = (0, 0); start = p; cmd = ''
    num = lambda: float(tok[i])
    while i < len(tok):
        if tok[i].isalpha(): cmd = tok[i]; i += 1
        if cmd == 'Z': cur.append(start); p = start; cmd = ''; continue
        def take(n):
            nonlocal i
            v = [float(x) for x in tok[i:i+n]]; i += n; return v
        if cmd == 'M':
            x, y = take(2); p = start = (x, y); cur = [p]; paths.append(cur); cmd = 'L'
        elif cmd == 'L': x, y = take(2); p = (x, y); cur.append(p)
        elif cmd == 'H': x, = take(1); p = (x, p[1]); cur.append(p)
        elif cmd == 'V': y, = take(1); p = (p[0], y); cur.append(p)
        else:
            n = 6 if cmd == 'C' else 4; v = take(n); pts = [p] + [(v[k], v[k+1]) for k in range(0, n, 2)]
            for s in range(1, 13):
                t = s / 12; q = pts[:]
                while len(q) > 1: q = [((1-t)*a[0]+t*b[0], (1-t)*a[1]+t*b[1]) for a, b in zip(q, q[1:])]
                cur.append(q[0])
            p = pts[-1]
    return paths

def draw(d, path, width, fill, S, ox, oy):
    for line in points(path):
        xy = [(ox + x*S, oy + y*S) for x, y in line]
        if fill and len(xy) > 2: d.polygon(xy, fill=255)
        for a, b in zip(xy, xy[1:]): d.line([a, b], fill=255, width=max(1, int(width*S)))
        r = width*S/2
        for x, y in xy: d.ellipse([x-r, y-r, x+r, y+r], fill=255)

def sheet(out):
    S, cell, cols = 4, 132, 9
    names = list(ICONS); img = Image.new('L', (cols*cell, ((len(names)+cols-1)//cols)*cell), 24); d = ImageDraw.Draw(img)
    for i, n in enumerate(names):
        s, f, *w = ICONS[n]; x, y = (i % cols)*cell + 18, (i//cols)*cell + 8
        if f: draw(d, f, 1.8, True, S, x, y)
        if s: draw(d, s, w[0] if w else 2.6, False, S, x, y)
        d.text((x - 8, y + 104), n, fill=170)
    img.save(out)

def kotlin(out):
    lines = ['package com.pulsarrm.nativeplayer.ui', '', '// Generado por tools/icons/generar.py: no editar a mano.', '',
             'import androidx.compose.ui.graphics.Color', 'import androidx.compose.ui.graphics.SolidColor', 'import androidx.compose.ui.graphics.StrokeCap',
             'import androidx.compose.ui.graphics.StrokeJoin', 'import androidx.compose.ui.graphics.vector.ImageVector', 'import androidx.compose.ui.graphics.vector.addPathNodes',
             'import androidx.compose.ui.unit.dp', '', '/** Familia de iconos de Pulsar RM: trazo grueso, puntas y uniones redondeadas, cuadrícula de 24. */', 'object PulsarIcons {',
             '    private fun icon(name: String, stroke: String, fill: String, width: Float = 2.6f): ImageVector =',
             '        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {', '            val ink = SolidColor(Color.Black)',
             '            if (fill.isNotEmpty()) addPath(addPathNodes(fill), fill = ink, stroke = ink, strokeLineWidth = 1.8f,',
             '                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)',
             '            if (stroke.isNotEmpty()) addPath(addPathNodes(stroke), stroke = ink, strokeLineWidth = width,',
             '                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)', '        }.build()', '']
    for n, (s, f, *w) in ICONS.items():
        extra = f', {w[0]}f' if w else ''
        lines.append(f'    val {n}: ImageVector by lazy {{ icon("{n}", "{s}", "{f}"{extra}) }}')
    open(out, 'w').write('\n'.join(lines) + '\n}\n')

here = os.path.dirname(os.path.abspath(__file__))
kotlin(os.path.join(here, '../../app/src/main/java/com/pulsarrm/nativeplayer/ui/PulsarIcons.kt'))
sheet(os.path.join(here, 'lamina.png'))
print(len(ICONS), 'iconos')
