"""验证自动下载 JRE 的链路（不动真实安装位置，跑到临时目录）。"""

import sys
import os
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import launcher as L

target_root = r"D:\wdsj\DMCL-JreTest"
os.makedirs(target_root, exist_ok=True)
L.local_store = lambda: target_root

print("可用下载源:", L.JRE_SOURCES)
start = time.time()
home = L.install_jre(status=lambda s: print("[状态]", s),
                     progress=lambda got, total: print("[进度] %d%% (%d/%d MB)" % (
                         int(got * 100 / total) if total else 0, got // 1048576, total // 1048576)))
elapsed = time.time() - start
print("耗时 %.1f 秒" % elapsed)
print("结果:", home)
if home:
    print("javaw 存在:", os.path.isfile(os.path.join(home, "bin", "javaw.exe")))
    print("版本主号:", L.java_major(home))
    print("目录条目数:", len(os.listdir(home)))
else:
    print("下载安装失败")
