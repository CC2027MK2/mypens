# -*- coding: utf-8 -*-
"""从系统自带的思源宋体 / 思源黑体可变字体中切出静态字重并做子集化，产出 App 内置字体。

用法: python make_fonts.py <输出目录> <源码目录(用于收集界面用字)>
"""
import os
import sys
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools import subset

OUT = sys.argv[1]
SRC = sys.argv[2] if len(sys.argv) > 2 else None
os.makedirs(OUT, exist_ok=True)

SERIF_VF = r"C:\Windows\Fonts\NotoSerifSC-VF.ttf"
SANS_VF = r"C:\Windows\Fonts\NotoSansSC-VF.ttf"


def build_charset():
    chars = set()
    # ASCII + Latin-1
    for c in range(0x20, 0x7F):
        chars.add(chr(c))
    for c in range(0xA0, 0x100):
        chars.add(chr(c))
    # CJK 标点 / 全角
    for c in range(0x3000, 0x3040):
        chars.add(chr(c))
    for c in range(0xFF00, 0xFFF0):
        chars.add(chr(c))
    # 通用标点
    for c in range(0x2010, 0x2060):
        chars.add(chr(c))
    # 常用符号
    symbols = "♥♡★☆✦✧✓✔✕✖→←↑↓↔↻↺⚙⚠●○◆◇■□▲▼◀▶♪♫☀☁☂❀❁✿⊕⊗∑√∞≈≠≤≥‰′″‹›«»¤§¶†‡•‥‧∙⋯"
    chars.update(symbols)
    # GB2312 全部汉字（6763）
    for hi in range(0xA1, 0xF8):
        for lo in range(0xA1, 0xFF):
            try:
                chars.add(bytes([hi, lo]).decode("gb2312"))
            except Exception:
                pass
    # 界面源码里出现过的字（保险）
    if SRC and os.path.isdir(SRC):
        for root, _, files in os.walk(SRC):
            for f in files:
                if f.endswith((".kt", ".xml")):
                    try:
                        with open(os.path.join(root, f), encoding="utf-8", errors="ignore") as fh:
                            for ch in fh.read():
                                if ord(ch) > 0x7F:
                                    chars.add(ch)
                    except Exception:
                        pass
    chars.discard("\n")
    chars.discard("\r")
    chars.discard("\t")
    return chars


def make(vf_path, weight, out_name, chars, family):
    print(f"[{family}] instancing wght={weight} ...")
    font = TTFont(vf_path)
    inst = instantiateVariableFont(font, {"wght": weight}, inplace=False, updateFontNames=False)
    opts = subset.Options()
    opts.layout_features = ["*"]
    opts.name_IDs = ["*"]
    opts.notdef_outline = True
    opts.glyph_names = False
    opts.hinting = False
    opts.desubroutinize = True
    sub = subset.Subsetter(options=opts)
    sub.populate(unicodes=[ord(c) for c in chars])
    sub.subset(inst)
    out = os.path.join(OUT, out_name)
    inst.save(out)
    size = os.path.getsize(out) / 1024 / 1024
    print(f"  -> {out_name}  {size:.2f} MB  glyphs={len(inst.getGlyphOrder())}")


chars = build_charset()
print("charset size:", len(chars))

JOBS = [
    (SERIF_VF, 400, "serif_regular.ttf", "serif"),
    (SERIF_VF, 500, "serif_medium.ttf", "serif"),
    (SERIF_VF, 600, "serif_semibold.ttf", "serif"),
    (SERIF_VF, 700, "serif_bold.ttf", "serif"),
    (SANS_VF, 400, "sans_regular.ttf", "sans"),
    (SANS_VF, 500, "sans_medium.ttf", "sans"),
    (SANS_VF, 600, "sans_semibold.ttf", "sans"),
    (SANS_VF, 700, "sans_bold.ttf", "sans"),
]

for vf, w, name, fam in JOBS:
    make(vf, w, name, chars, fam)

total = sum(os.path.getsize(os.path.join(OUT, n)) for _, _, n, _ in JOBS) / 1024 / 1024
print(f"TOTAL {total:.2f} MB")
