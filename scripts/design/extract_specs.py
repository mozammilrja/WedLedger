#!/usr/bin/env python3
"""Reads the frozen Stitch designs and writes what the app is built from: a screen index, a bilingual outline per screen,
the links between screens, the texts in both languages and the icon names. The designs are only parsed, never executed.

Usage: python3 -I scripts/design/extract_specs.py <design dir> <output dir>
"""
import csv
import html
import json
import os
import re
import sys
from html.parser import HTMLParser

VOID = {"br", "img", "input", "meta", "link", "hr", "path", "rect", "line", "circle", "source"}
SKIP = {"script", "style", "head"}
SIZE = re.compile(r"\btext-(display-lg-mobile|display-lg|headline-lg|headline-md|title-lg|title-md|body-lg|body-md|label-lg|label-md|label-sm|mono-md)\b")
SHORT = {"display-lg-mobile": "display-m", "display-lg": "display", "headline-lg": "headline-l", "headline-md": "headline"}
SCREEN = re.compile(r"(?:^|/)(\d{3}|[agcs]\d{2}|sy\d{2}|co\d{2}|sup-t01)-", re.I)


class Node:
    def __init__(self, tag, attrs, parent=None):
        self.tag, self.attrs, self.parent, self.children = tag, attrs, parent, []

    @property
    def cls(self):
        return self.attrs.get("class") or ""

    def text(self):
        return " ".join("".join(c if isinstance(c, str) else (" " + c.text() + " " if not is_icon(c) else " ") for c in self.children).split())


def is_icon(n):
    return isinstance(n, Node) and "material-symbols" in n.cls


class Tree(HTMLParser):
    def __init__(self):
        super().__init__()
        self.root = self.at = Node("root", {})

    def handle_starttag(self, tag, attrs):
        n = Node(tag, {k: v if v is not None else "" for k, v in attrs}, self.at)
        self.at.children.append(n)
        if tag not in VOID:
            self.at = n

    def handle_startendtag(self, tag, attrs):
        self.at.children.append(Node(tag, {k: v or "" for k, v in attrs}, self.at))

    def handle_endtag(self, tag):
        n = self.at
        while n.parent and n.tag != tag:
            n = n.parent
        if n.parent:
            self.at = n.parent

    def handle_data(self, data):
        if data.strip():
            self.at.children.append(data)


def js_string(s, i):
    q, out, i = s[i], [], i + 1
    while i < len(s) and s[i] != q:
        if s[i] == "\\":
            e = s[i + 1]
            if e == "u":
                out.append(chr(int(s[i + 2:i + 6], 16))); i += 6; continue
            out.append({"n": "\n", "t": "\t"}.get(e, e)); i += 2
        else:
            out.append(s[i]); i += 1
    return "".join(out), i + 1


def js_value(s, i):
    """Parses the literal at s[i] (object, array or string); anything else is skipped and returned as None."""
    while i < len(s) and s[i] in " \t\r\n":
        i += 1
    if s[i] in "'\"`":
        return js_string(s, i)
    if s[i] in "{[":
        close, i = ("}", i + 1) if s[i] == "{" else ("]", i + 1)
        obj, arr = {}, []
        while i < len(s):
            while s[i] in " \t\r\n,":
                i += 1
            if s[i] == close:
                return (obj if close == "}" else arr), i + 1
            if close == "]":
                v, i = js_value(s, i); arr.append(v); continue
            if s[i] in "'\"":
                key, i = js_string(s, i)
            else:
                m = re.compile(r"[\w$]+").match(s, i)
                if not m:
                    raise ValueError("not a plain object")
                key, i = m.group(0), m.end()
            while s[i] in " \t\r\n":
                i += 1
            if s[i] != ":":
                raise ValueError("not a plain object")
            obj[key], i = js_value(s, i + 1)
        raise ValueError("unterminated")
    depth, start = 0, i
    while i < len(s) and not (depth == 0 and s[i] in ",}]"):
        if s[i] in "'\"`":
            _, i = js_string(s, i); continue
        depth += s[i] in "([{"; depth -= s[i] in ")]}"; i += 1
    return None, max(i, start + 1)


def dictionaries(src):
    en, hi = {}, {}
    def flat(d):
        return {k: v for k, v in d.items() if isinstance(v, str)}
    for m in re.finditer(r"(\w+)\s*=\s*(?=\{)", src):
        try:
            v, _ = js_value(src, m.end())
        except (ValueError, IndexError):
            continue
        if not isinstance(v, dict) or not v:
            continue
        if isinstance(v.get("hi"), dict):
            en.update(flat(v.get("en") or {})); hi.update(flat(v["hi"]))
        elif all(isinstance(x, dict) and "hi" in x for x in v.values()):
            for k, x in v.items():
                en[k], hi[k] = x.get("en") or "", x["hi"] or ""
        elif all(isinstance(x, list) and len(x) == 2 for x in v.values()):
            for k, x in v.items():
                en[k], hi[k] = x[0] or "", x[1] or ""
        elif m.group(1).lower() in ("hi", "hindi", "hidict"):
            hi.update(flat(v))
    return en, hi


def plain(s):
    return " ".join(html.unescape(re.sub(r"<[^>]+>", " ", s)).split())


def target(href):
    m = SCREEN.search(href or "")
    return m.group(1).upper() if m else ""


def look(n):
    """Short words for how an element looks: type size, colour, container."""
    c, out = n.cls, []
    m = SIZE.search(c)
    if m: out.append(SHORT.get(m.group(1), m.group(1)))
    if "font-mono" in c and "mono" not in "".join(out): out.append("mono")
    if re.search(r"(^| )uppercase", c): out.append("caps")
    for pat, word in ((r"(?<!:)\btext-success\b", "green"), (r"(?<![:\w-])text-light-(primary|error)\b", "red"), (r"(?<!:)\btext-accent\b", "accent"),
                      (r"(?<![:\w-])text-light-tertiary\b", "blue"), (r"(?<!:)\btext-(on-)?warning(-container)?\b", "amber"),
                      (r"(?<![:\w-])text-light-(on-surface-variant|outline)\b", "grey"), (r"line-through", "struck")):
        if re.search(pat, c): out.append(word)
    for pat, word in ((r"(?<![:\w-])bg-light-primary(?![\w-])", "bg:primary"), (r"(?<![:\w-])bg-accent\b", "bg:accent"), (r"(?<![:\w-])bg-light-(on-surface|inverse-surface)(?![\w-])", "bg:dark"),
                      (r"(?<![:\w-])bg-success-container", "bg:green"), (r"(?<![:\w-])bg-warning-container", "bg:amber"), (r"(?<![:\w-])bg-light-(error|primary)-container", "bg:red"),
                      (r"(?<![:\w-])bg-light-tertiary-container", "bg:blue"), (r"(?<![:\w-])bg-light-surface-container(-low|-high|-highest)?(?![\w-])", "bg:tone")):
        if re.search(pat, c): out.append(word)
    return out


def container(n):
    c, out = n.cls, []
    if re.search(r"rounded-(xl|lg)", c) and ("border" in c or "bg-" in c): out.append("card")
    if "divide-y" in c: out.append("list")
    m = re.search(r"grid-cols-(\d+)", c)
    if m: out.append("grid%s" % m.group(1))
    if re.search(r"(^| )(fixed|sticky)( |$)", c): out.append("pinned")
    if "overflow-x-auto" in c: out.append("scroll-x")
    if "border-dashed" in c: out.append("dashed")
    return out


def outline(n, hi, depth, out, icons):
    if isinstance(n, str):
        out.append("  " * depth + plain(n)); return
    if n.tag in SKIP or n.tag == "nav" and "Primary" in n.attrs.get("aria-label", ""): return
    if is_icon(n):
        icons.append(n.text() or "".join(c for c in n.children if isinstance(c, str)).strip()); out.append("  " * depth + "(%s)" % icons[-1]); return
    pad = "  " * depth
    key = n.attrs.get("data-i18n")
    if n.tag == "img": out.append(pad + "[img %s]" % n.attrs.get("alt", "")); return
    if n.tag in ("input", "textarea"):
        a = n.attrs
        out.append(pad + "[%s %s%s%s%s]" % (n.tag, a.get("type", ""), " value=%r" % a["value"] if a.get("value") else "", " placeholder=%r" % a["placeholder"] if a.get("placeholder") else "", " checked" if "checked" in a else "")); return
    if n.tag == "select":
        out.append(pad + "[select: %s]" % " | ".join(c.text() for c in n.children if isinstance(c, Node))); return
    if n.tag == "svg": out.append(pad + "[svg drawing]"); return
    w = re.search(r"width:\s*([\d.]+)%", n.attrs.get("style", ""))
    if w and not n.text(): out.append(pad + "[bar %s%% %s]" % (w.group(1), " ".join(look(n)))); return
    kind = []
    if n.tag == "a": kind.append("link>" + (target(n.attrs.get("href")) or n.attrs.get("href", "?")))
    if n.tag == "button": kind.append("button")
    if n.tag in ("h1", "h2", "h3"): kind.append(n.tag)
    box = container(n)
    label = " ".join(kind + box + look(n))
    kids = [c for c in n.children if isinstance(c, Node) and c.tag != "br"]
    if key or not kids:
        t = n.text()
        if not t: return
        h = plain(hi.get(key, "")) if key else ""
        for i in (c for c in kids if is_icon(c)):
            icons.append(i.text() or "".join(x for x in i.children if isinstance(x, str)).strip()); label += " (%s)" % icons[-1]
        out.append(pad + ("%s: " % label if label else "") + t + (" ⟂ " + h if h and h != t else "")); return
    shown = bool(kind or box or any(x.startswith("bg:") for x in label.split()))
    if shown: out.append(pad + "<%s>" % (label or n.tag) + (" aria=%r" % n.attrs["aria-label"] if n.attrs.get("aria-label") else ""))
    for c in n.children:
        outline(c, hi, depth + shown, out, icons)


def find(n, test):
    if isinstance(n, str): return None
    if test(n): return n
    for c in n.children:
        r = find(c, test)
        if r: return r
    return None


def main(src, dst):
    os.makedirs(os.path.join(dst, "specs"), exist_ok=True)
    index, edges, strings, all_icons, no_hindi = [], [], {}, set(), []
    for d in sorted(x for x in os.listdir(src) if os.path.isdir(os.path.join(src, x))):
        raw = open(os.path.join(src, d, "code.html"), encoding="utf-8").read()
        tree = Tree(); tree.feed(raw)
        body = find(tree.root, lambda n: n.tag == "body")
        script = " ".join(re.findall(r"<script(?![^>]*tailwind-config)[^>]*>(.*?)</script>", raw, re.S))
        en, hi = dictionaries(script)
        sid = re.match(r"(\d{3}|[agcs]\d{2}|sy\d{2}|co\d{2}|sup_t01)", d).group(1).upper().replace("SUP_T01", "SUP-T01")
        title = plain(re.search(r"<title>(.*?)</title>", raw, re.S).group(1))
        name = re.sub(r"\s*\|\s*WedLedger.*$", "", re.sub(r"^\s*(SCR-)?(SUP-T01|\w{3})\s*[—–:·-]+\s*", "", title))
        nav = find(body, lambda n: n.tag == "nav" and "Primary" in n.attrs.get("aria-label", ""))
        tab = ""
        if nav:
            on = find(nav, lambda n: n.tag == "a" and re.search(r"(?<![:\w-])text-light-primary\b", n.cls))
            tab = on.text() if on else "?"
        lines, icons = [], []
        for c in body.children: outline(c, hi, 0, lines, icons)
        keys = set(re.findall(r'data-i18n="([\w.-]+)"', raw))
        missing = sorted(k for k in keys if k not in hi)
        if missing: no_hindi.append((sid, len(missing), len(keys)))
        strings[sid] = {k: [en.get(k, ""), hi.get(k, "")] for k in sorted(keys | set(hi))}
        links = sorted({target(h) for h in re.findall(r'href="([^"]+)"', raw)} - {"", sid})
        edges += [(sid, t) for t in links]
        all_icons |= set(icons)
        index.append({"id": sid, "folder": d, "title": name, "tab": tab, "png": os.path.exists(os.path.join(src, d, "screen.png")), "links": links})
        with open(os.path.join(dst, "specs", d + ".md"), "w", encoding="utf-8") as f:
            f.write("# %s %s\ntab: %s\n\n%s\n" % (sid, name, tab or "none", "\n".join(lines)))
    json.dump(index, open(os.path.join(dst, "screen_index.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    json.dump(strings, open(os.path.join(dst, "strings.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    with open(os.path.join(dst, "nav_edges.csv"), "w", newline="", encoding="utf-8") as f:
        csv.writer(f).writerows([("from", "to")] + edges)
    open(os.path.join(dst, "icons.txt"), "w").write("\n".join(sorted(i for i in all_icons if i)) + "\n")
    print("screens %d, links %d, icons %d, strings %d" % (len(index), len(edges), len(all_icons), sum(map(len, strings.values()))))
    print("screens with texts that have no Hindi in the design: %d %s" % (len(no_hindi), no_hindi[:60]))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
