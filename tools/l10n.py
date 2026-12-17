#!/usr/bin/env python3
"""Moves Hebrew string literals of Kotlin files into strings.xml.

  l10n.py pending OUT.json FILE...   -> writes {hebrew_format: ""} for strings without a translation
  l10n.py apply TRANS.json FILE...   -> rewrites FILEs to tr(R.string.key, args) and adds XML entries
Run from the repo root. TRANS.json maps hebrew_format -> english_format (same %N$s placeholders).
"""
import json, os, re, sys, html

RES = 'app/src/main/res'
EN_XML = RES + '/values/strings.xml'
HE_XML = RES + '/values-iw/strings.xml'
HEB = re.compile('[\u0590-\u05FF]')
IDENT = re.compile(r'[A-Za-z_][A-Za-z0-9_]*')


def read_xml(path):
    out = {}
    if not os.path.exists(path):
        return out
    s = open(path, encoding='utf8').read()
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>', s, re.S):
        out[m.group(1)] = xml_unescape(m.group(2))
    return out


def xml_unescape(v):
    v = html.unescape(v)
    if len(v) >= 2 and v[0] == '"' and v[-1] == '"':
        v = v[1:-1]
    o = []
    i = 0
    while i < len(v):
        c = v[i]
        if c == '\\' and i + 1 < len(v):
            n = v[i + 1]
            if n == 'n': o.append('\n')
            elif n == 't': o.append('\t')
            elif n == 'u': o.append(chr(int(v[i + 2:i + 6], 16))); i += 4
            else: o.append(n)
            i += 2
        else:
            o.append(c); i += 1
    return ''.join(o)


def xml_escape(v):
    v = v.replace('\\', '\\\\').replace('"', '\\"').replace('\n', '\\n').replace('\t', '\\t')
    v = v.replace('&', '&amp;').replace('<', '&lt;').replace('>', '&gt;')
    return '"' + v + '"'


def write_xml(path, entries, order):
    lines = ['<?xml version="1.0" encoding="utf-8"?>', '<resources>']
    for k in order:
        v = entries[k]
        attr = ''
        if '%' in v and not re.search(r'%\d+\$', v):
            attr = ' formatted="false"'
        lines.append('    <string name="%s"%s>%s</string>' % (k, attr, xml_escape(v)))
    lines.append('</resources>')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, 'w', encoding='utf8').write('\n'.join(lines) + '\n')


# ---------------- Kotlin scanning ----------------

class Lit:
    def __init__(self, start, end, parts):
        self.start, self.end, self.parts = start, end, parts  # parts: ('lit', text) | ('expr', src)


def parse_string(src, i):
    """src[i] == '"' (not raw). Returns (Lit, end_index_exclusive)."""
    assert src[i] == '"'
    j = i + 1
    parts = []
    buf = []
    while True:
        c = src[j]
        if c == '\\':
            n = src[j + 1]
            if n == 'n': buf.append('\n')
            elif n == 't': buf.append('\t')
            elif n == 'r': buf.append('\r')
            elif n == 'b': buf.append('\b')
            elif n == 'u': buf.append(chr(int(src[j + 2:j + 6], 16))); j += 4
            else: buf.append(n)
            j += 2
        elif c == '"':
            j += 1
            break
        elif c == '$' and src[j + 1] == '{':
            if buf: parts.append(('lit', ''.join(buf))); buf = []
            k = skip_block(src, j + 2)
            parts.append(('expr', src[j + 2:k - 1]))
            j = k
        elif c == '$' and IDENT.match(src, j + 1):
            if buf: parts.append(('lit', ''.join(buf))); buf = []
            m = IDENT.match(src, j + 1)
            parts.append(('expr', m.group(0)))
            j = m.end()
        else:
            buf.append(c); j += 1
    if buf: parts.append(('lit', ''.join(buf)))
    return Lit(i, j, parts), j


def skip_block(src, j):
    """From inside '${', returns index just after the matching '}'."""
    depth = 1
    while depth:
        c = src[j]
        if c == '"':
            if src.startswith('"""', j):
                j = src.index('"""', j + 3) + 3
            else:
                _, j = parse_string(src, j)
            continue
        if c == "'":
            j = skip_char(src, j); continue
        if c == '{': depth += 1
        elif c == '}': depth -= 1
        j += 1
    return j


def skip_char(src, j):
    if src[j + 1] == '\\':
        k = src.index("'", j + 3 if src[j + 2] != 'u' else j + 7)
        return k + 1
    return j + 3


def scan(src):
    """Yields top-level string literals (Lit) outside comments."""
    i = 0
    out = []
    n = len(src)
    while i < n:
        c = src[i]
        if src.startswith('//', i):
            i = src.index('\n', i) if '\n' in src[i:] else n
        elif src.startswith('/*', i):
            i = src.index('*/', i + 2) + 2
        elif src.startswith('"""', i):
            k = src.index('"""', i + 3) + 3
            while k < n and src[k] == '"': k += 1
            if HEB.search(src[i:k]):
                raise SystemExit('raw string with Hebrew at offset %d: %r' % (i, src[i:i + 60]))
            i = k
        elif c == '"':
            lit, i = parse_string(src, i)
            out.append(lit)
        elif c == "'":
            i = skip_char(src, i)
        else:
            i += 1
    return out


def is_hebrew(lit):
    return any(t == 'lit' and HEB.search(v) for t, v in lit.parts)


def fmt_of(lit):
    exprs = [v for t, v in lit.parts if t == 'expr']
    s = []
    k = 0
    for t, v in lit.parts:
        if t == 'lit':
            s.append(v.replace('%', '%%') if exprs else v)
        else:
            k += 1
            s.append('%%%d$s' % k)
    return ''.join(s), exprs


def placeholders(s):
    return sorted(re.findall(r'%\d+\$s', s))


def collect(src):
    """All Hebrew formats in src, including those nested in template expressions."""
    res = []
    for lit in scan(src):
        for t, v in lit.parts:
            if t == 'expr':
                res += collect(v)
        if is_hebrew(lit):
            res.append(fmt_of(lit)[0])
    return res


def transform(src, key_of):
    lits = scan(src)
    out = []
    pos = 0
    for lit in lits:
        new_parts = [(t, transform(v, key_of) if t == 'expr' else v) for t, v in lit.parts]
        if is_hebrew(lit):
            f, _ = fmt_of(lit)
            exprs = [v for t, v in new_parts if t == 'expr']
            key = key_of(f)
            call = 'tr(R.string.%s%s)' % (key, ''.join(', ' + e.strip() for e in exprs))
            out.append(src[pos:lit.start]); out.append(call)
            pos = lit.end
        elif any(t == 'expr' for t, _ in lit.parts) and new_parts != lit.parts:
            # Rebuild a non-Hebrew template whose expressions changed.
            rebuilt = src[lit.start:lit.end]
            for (t, v), (_, nv) in zip(lit.parts, new_parts):
                if t == 'expr' and v != nv:
                    rebuilt = rebuilt.replace('${' + v + '}', '${' + nv + '}', 1)
            out.append(src[pos:lit.start]); out.append(rebuilt)
            pos = lit.end
    out.append(src[pos:])
    return ''.join(out)


def slug(s):
    s = re.sub(r'%\d+\$s', ' x ', s)
    w = re.findall(r'[a-z0-9]+', s.lower())
    return '_'.join(w)[:36].strip('_') or 'text'


def stem_of(path):
    return re.sub(r'[^a-z0-9]', '', os.path.splitext(os.path.basename(path))[0].lower())


def main():
    cmd = sys.argv[1]
    en = read_xml(EN_XML)
    he = read_xml(HE_XML)
    he_to_key = {v: k for k, v in he.items() if k != 'app_name'}
    if cmd == 'pending':
        out_path, files = sys.argv[2], sys.argv[3:]
        pend = {}
        for f in files:
            for fm in collect(open(f, encoding='utf8').read()):
                if fm not in he_to_key: pend[fm] = ''
        json.dump(pend, open(out_path, 'w', encoding='utf8'), ensure_ascii=False, indent=1)
        print(len(pend), 'pending')
        return
    if cmd == 'apply':
        trans = json.load(open(sys.argv[2], encoding='utf8'))
        files = sys.argv[3:]
        order = list(en.keys())
        missing = []
        for f in files:
            src = open(f, encoding='utf8').read()
            stem = stem_of(f)

            def key_of(fm):
                if fm in he_to_key: return he_to_key[fm]
                e = trans.get(fm)
                if not e:
                    missing.append(fm); return 'MISSING'
                if placeholders(e) != placeholders(fm):
                    raise SystemExit('placeholders differ: %r -> %r' % (fm, e))
                base = stem + '_' + slug(e)
                k = base; i = 2
                while k in en: k = '%s_%d' % (base, i); i += 1
                en[k] = e; he[k] = fm; he_to_key[fm] = k; order.append(k)
                return k
            new = transform(src, key_of)
            if missing:
                raise SystemExit('missing translations in %s: %r' % (f, missing[:5]))
            if new != src:
                new = re.sub(r'\bconst val (\w+)(\s*(?::\s*String)?\s*=\s*tr\()', r'val \1\2', new)
                new = add_imports(new)
                open(f, 'w', encoding='utf8').write(new)
        if 'app_name' not in en: en['app_name'] = 'Spellcast'; order.insert(0, 'app_name')
        he.setdefault('app_name', 'Spellcast')
        write_xml(EN_XML, en, order)
        write_xml(HE_XML, he, order)
        print('ok', len(order), 'strings')
        return
    if cmd == 'check':
        files = sys.argv[2:]
        for f in files:
            left = collect(open(f, encoding='utf8').read())
            if left: print(f, len(left), left[:3])


def add_imports(src):
    pkg = re.search(r'^package ([\w.]+)', src, re.M).group(1)
    need = []
    if pkg != 'com.spellcast.duel':
        if not re.search(r'^import com\.spellcast\.duel\.R$', src, re.M): need.append('import com.spellcast.duel.R')
        if not re.search(r'^import com\.spellcast\.duel\.tr$', src, re.M): need.append('import com.spellcast.duel.tr')
    if not need: return src
    m = re.search(r'^package [\w.]+\s*\n', src, re.M)
    return src[:m.end()] + '\n' + '\n'.join(need) + '\n' + src[m.end():].lstrip('\n') if not re.search(r'^import ', src, re.M) else \
        re.sub(r'^(import [^\n]+\n)', lambda mm: '\n'.join(need) + '\n' + mm.group(1), src, count=1, flags=re.M)


if __name__ == '__main__':
    main()
