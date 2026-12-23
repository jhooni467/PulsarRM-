#!/usr/bin/env python3
"""Genera app/src/main/assets/i18n/*.json a partir de claves.json y tabla.txt (+ extra.txt).

Formato de tabla: n|inglés (británico)|portugués de Brasil|portugués de Portugal (vacío = igual que Brasil).
extra.txt usa español|inglés|pt-BR|pt-PT. «§» marca cada dato variable, en orden.
El inglés de EE. UU. sale del británico con los cambios ortográficos de US_SPELLING (revisados uno a uno)."""
import json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../app/src/main/assets/i18n')
INTERP = re.compile(r'\$\{(?:[^{}]|\{[^{}]*\})*\}|\$[A-Za-z_]\w*')
US_SPELLING = [('olour', 'olor'), ('avourite', 'avorite'), ('nalyse', 'nalyze'), ('nalysing', 'nalyzing'), ('qualiser', 'qualizer'),
               ('ersonalise', 'ersonalize'), ('ersonalisation', 'ersonalization'), ('rganise', 'rganize'), ('uthorise', 'uthorize'),
               ('ptimisation', 'ptimization'), ('Centre', 'Center'), ('centre', 'center')]

def unescape(s):
    return re.sub(r'\\(.)', lambda m: {'n': '\n', 't': '\t'}.get(m.group(1), m.group(1)), s)

def template(raw):
    count = [0]
    def repl(_):
        count[0] += 1
        return '{%d}' % (count[0] - 1)
    return unescape(INTERP.sub(repl, raw))

def place(spanish, translated):
    translated = unescape(translated.strip())
    count = [0]
    def repl(_):
        count[0] += 1
        return '{%d}' % (count[0] - 1)
    translated = re.sub('§', repl, translated)
    if sorted(re.findall(r'\{\d+\}', translated)) != sorted(re.findall(r'\{\d+\}', spanish)):
        sys.exit(f'Datos variables distintos: {spanish!r} -> {translated!r}')
    lead = spanish[:len(spanish) - len(spanish.lstrip())]
    tail = spanish[len(spanish.rstrip()):]
    return lead + translated + tail

def us(text):
    for a, b in US_SPELLING:
        text = text.replace(a, b)
    return text

def rows():
    keys = json.load(open(os.path.join(HERE, 'claves.json'), encoding='utf-8'))
    for line in open(os.path.join(HERE, 'tabla.txt'), encoding='utf-8').read().splitlines():
        n, *cols = line.split('|')
        yield template(keys[int(n)][0]), cols
    extra = os.path.join(HERE, 'extra.txt')
    if os.path.exists(extra):
        for line in open(extra, encoding='utf-8').read().splitlines():
            spanish, *cols = line.split('|')
            yield unescape(spanish), cols

def main():
    catalogs = {tag: {} for tag in ('en-US', 'en-GB', 'pt-BR', 'pt-PT')}
    for spanish, cols in rows():
        cols += [''] * (3 - len(cols))
        en, br, pt = cols[:3]
        catalogs['en-GB'][spanish] = place(spanish, en)
        catalogs['en-US'][spanish] = us(place(spanish, en))
        catalogs['pt-BR'][spanish] = place(spanish, br)
        catalogs['pt-PT'][spanish] = place(spanish, pt or br)
    os.makedirs(OUT, exist_ok=True)
    for tag, data in catalogs.items():
        with open(os.path.join(OUT, tag + '.json'), 'w', encoding='utf-8') as f:
            json.dump(data, f, ensure_ascii=False, indent=0, sort_keys=True)
        print(tag, len(data))

if __name__ == '__main__':
    main()
