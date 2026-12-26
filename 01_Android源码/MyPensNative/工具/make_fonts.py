# -*- coding: utf-8 -*-
r"""从思源宋体 / 思源黑体可变字体中切出静态字重并做子集化，产出 App 内置字体。

用法:
    python make_fonts.py <输出目录> [源码目录(用于收集界面用字)]
        [--serif-font PATH] [--sans-font PATH] [--fonts-dir DIR]

字体默认从系统字体目录查找（Windows 为 %WINDIR%\Fonts，macOS 为
~/Library/Fonts，其他系统为 $XDG_DATA_HOME/fonts 或 ~/.local/share/fonts）；
也可用 --fonts-dir 或环境变量 MYPENS_FONTS_DIR 指定目录，或用
--serif-font / --sans-font 直接指定字体文件。需要 Python 3 与 fontTools。
"""
import argparse
import os
import sys

from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from fontTools import subset

SERIF_NAME = "NotoSerifSC-VF.ttf"
SANS_NAME = "NotoSansSC-VF.ttf"


def parse_args():
    parser = argparse.ArgumentParser(description="切出并子集化 MyPens 内置的思源宋体/黑体字重。")
    parser.add_argument("out_dir", help="输出目录")
    parser.add_argument("src_dir", nargs="?", default=None, help="源码目录（收集 .kt/.xml 中出现的用字，可选）")
    parser.add_argument("--serif-font", help=f"思源宋体可变字体文件（默认 <字体目录>/{SERIF_NAME}）")
    parser.add_argument("--sans-font", help=f"思源黑体可变字体文件（默认 <字体目录>/{SANS_NAME}）")
    parser.add_argument("--fonts-dir", help="字体目录；也可用环境变量 MYPENS_FONTS_DIR（默认取系统字体目录）")
    return parser.parse_args()


def default_fonts_dir():
    if os.name == "nt":
        return os.path.join(os.environ.get("WINDIR", r"C:\Windows"), "Fonts")
    if sys.platform == "darwin":
        return os.path.join(os.path.expanduser("~"), "Library", "Fonts")
    data_home = os.environ.get("XDG_DATA_HOME") or os.path.join(os.path.expanduser("~"), ".local", "share")
    return os.path.join(data_home, "fonts")


args = parse_args()
OUT = os.path.expanduser(args.out_dir)
SRC = os.path.expanduser(args.src_dir) if args.src_dir else None
os.makedirs(OUT, exist_ok=True)

FONTS_DIR = os.path.abspath(os.path.expanduser(args.fonts_dir or os.environ.get("MYPENS_FONTS_DIR") or default_fonts_dir()))
SERIF_VF = os.path.abspath(os.path.expanduser(args.serif_font)) if args.serif_font else os.path.join(FONTS_DIR, SERIF_NAME)
SANS_VF = os.path.abspath(os.path.expanduser(args.sans_font)) if args.sans_font else os.path.join(FONTS_DIR, SANS_NAME)
for _path in (SERIF_VF, SANS_VF):
    if not os.path.isfile(_path):
        sys.exit(f"找不到可变字体 {_path}；请用 --serif-font / --sans-font 或 --fonts-dir 指定。")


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
