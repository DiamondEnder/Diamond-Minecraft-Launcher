# -*- coding: utf-8 -*-
"""把 jpackage app-image 打包为便携版 zip（含顶层文件夹结构），覆盖 html/downloads 分发件"""
import os, zipfile, time

SRC = r'D:\wdsj\Diamond_Minecraft_Launcher\build\install\Diamond Minecraft Launcher'
DST = r'D:\wdsj\Diamond_Minecraft_Launcher\html\downloads\Diamond-Minecraft-Launcher-1.0.0-便携版.zip'

if not os.path.isdir(SRC):
    raise SystemExit('源目录不存在: ' + SRC)

t0 = time.time()
n = 0
with zipfile.ZipFile(DST, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as z:
    for root, dirs, files in os.walk(SRC):
        for fn in files:
            full = os.path.join(root, fn)
            rel = os.path.join('Diamond Minecraft Launcher', os.path.relpath(full, SRC))
            z.write(full, rel)
            n += 1
mb = os.path.getsize(DST) / 1024 / 1024
print('files=%d size=%.1fMB elapsed=%.0fs' % (n, mb, time.time() - t0))
