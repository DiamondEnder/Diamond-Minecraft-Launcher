"""Diamond Minecraft Launcher 单文件启动器。

职责：
  1. 把内嵌的 jar 释放到稳定目录（每次只做一次）
  2. 在用户机器上寻找可用的 Java（>=17），优先复用已装好的 JDK/JRE 或其他启动器带的 Java
  3. 实在找不到时，联网下载一个精简 JRE 并解压安装
  4. 用 javaw 启动 jar，并把数据目录锚定在 exe 所在目录

打包方式：pyinstaller --onefile --windowed --add-data "<jar>;."
"""

import os
import re
import sys
import zipfile
import shutil
import tempfile
import subprocess
import threading
import urllib.request

APP_NAME = "Diamond Minecraft Launcher"
MAIN_CLASS = "com.mcnewx.MainWindow"
JAR_NAME = "Diamond-Minecraft-Launcher-1.0.0.jar"
MIN_JAVA = 17

JRE_SOURCES = [
    # 清华大学 Adoptium 镜像，约 45MB
    {"kind": "adoptium", "index": "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/21/jre/x64/windows/"},
    {"kind": "adoptium", "index": "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/21/jdk/x64/windows/"},
    # 微软 OpenJDK 直链，约 201MB
    {"kind": "direct", "url": "https://aka.ms/download-jdk/microsoft-jdk-21-windows-x64.zip"},
]


# --------------------------------------------------------------------------- 路径

def app_dir():
    """数据目录的锚点：exe 所在目录（打包后）；源码运行时用工程根。"""
    if getattr(sys, "frozen", False):
        return os.path.dirname(os.path.abspath(sys.executable))
    return os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))


def local_store():
    """自己装的东西放本地应用数据里，不污染 exe 目录。"""
    base = os.environ.get("LOCALAPPDATA") or tempfile.gettempdir()
    path = os.path.join(base, "DiamondMinecraftLauncher")
    os.makedirs(path, exist_ok=True)
    return path


def bundle_dir():
    """打包后内嵌资源所在目录。"""
    if getattr(sys, "frozen", False):
        return getattr(sys, "_MEIPASS", os.path.dirname(sys.executable))
    return os.path.dirname(os.path.abspath(__file__))


def say(title, text):
    try:
        import ctypes
        ctypes.windll.user32.MessageBoxW(None, text, title, 0x40)
    except Exception:
        pass


def fail(text):
    try:
        import ctypes
        ctypes.windll.user32.MessageBoxW(None, text, APP_NAME, 0x10)
    except Exception:
        pass
    sys.exit(1)


# --------------------------------------------------------------------------- jar

def release_jar():
    """把内嵌 jar 拷到稳定目录，返回路径。"""
    target_dir = os.path.join(local_store(), "app")
    os.makedirs(target_dir, exist_ok=True)
    target = os.path.join(target_dir, JAR_NAME)

    source = os.path.join(bundle_dir(), JAR_NAME)
    if not os.path.exists(source):
        source = os.path.join(app_dir(), "build", "libs", JAR_NAME)
    if not os.path.exists(source):
        fail("找不到程序本体（%s）。请重新下载完整的 %s.exe。" % (JAR_NAME, APP_NAME))

    need_copy = True
    if os.path.exists(target) and os.path.getsize(target) == os.path.getsize(source):
        need_copy = False
    if need_copy:
        tmp = target + ".tmp"
        shutil.copyfile(source, tmp)
        os.replace(tmp, target)
    return target


# --------------------------------------------------------------------------- Java

def java_major(home):
    """读 JDK/JRE 目录下 release 文件里的版本号。"""
    if not home or not os.path.isdir(home):
        return 0
    for rel in ("release", os.path.join("conf", "release")):
        path = os.path.join(home, rel)
        if not os.path.isfile(path):
            continue
        try:
            with open(path, "r", encoding="utf-8", errors="ignore") as f:
                content = f.read()
        except OSError:
            continue
        m = re.search(r'JAVA_VERSION="([0-9]+)(?:\.([0-9]+))?', content)
        if not m:
            continue
        major = int(m.group(1))
        if major == 1 and m.group(2):
            major = int(m.group(2))
        return major
    return 0


def java_home_of(exe):
    """从 java.exe / javaw.exe 路径反推 JAVA_HOME。"""
    exe = os.path.abspath(exe)
    if os.path.basename(exe).lower() not in ("java.exe", "javaw.exe"):
        return None
    bin_dir = os.path.dirname(exe)
    if os.path.basename(bin_dir).lower() != "bin":
        return None
    return os.path.dirname(bin_dir)


def glob_homes(pattern):
    import glob
    return [p for p in glob.glob(pattern) if os.path.isdir(p)]


def candidate_homes():
    homes = []

    homes.append(os.path.join(local_store(), "jre"))          # 我们自己下的
    homes.append(os.path.join(app_dir(), "jre"))              # 用户手动放在 exe 旁边

    env = os.environ.get("JAVA_HOME")
    if env:
        homes.append(env)

    pf = os.environ.get("ProgramFiles", r"C:\Program Files")
    pf86 = os.environ.get("ProgramFiles(x86)", r"C:\Program Files (x86)")
    local = os.environ.get("LOCALAPPDATA", "")
    user = os.environ.get("USERPROFILE", "")

    for pat in (
        os.path.join(pf, "Eclipse Adoptium", "jdk-*"),
        os.path.join(pf, "Eclipse Adoptium", "jre-*"),
        os.path.join(pf, "Java", "*"),
        os.path.join(pf, "Microsoft", "jdk-*"),
        os.path.join(pf, "Amazon Corretto", "*"),
        os.path.join(pf, "Zulu", "*"),
        os.path.join(pf, "BellSoft", "*"),
        os.path.join(pf86, "Java", "*"),
        os.path.join(local, "Programs", "Microsoft", "jdk-*"),
        os.path.join(local, "Programs", "Eclipse Adoptium", "jdk-*"),
        os.path.join(local, "Programs", "Java", "*"),
        os.path.join(user, ".jdks", "*"),
        # 其他启动器自带的 Java
        os.path.join(user, "AppData", "Roaming", "HMCL", "java", "*"),
        os.path.join(user, "AppData", "Roaming", "HMCL", "jre", "*"),
        os.path.join(user, "AppData", "Local", "Programs", "HMCL", "jre", "*"),
        os.path.join(app_dir(), "runtime", "*"),   # 旧版便携包遗留
    ):
        homes.extend(glob_homes(pat))

    return homes


def find_java():
    """返回可用的 java 目录（>= MIN_JAVA），没有则 None。"""
    seen = set()
    for home in candidate_homes():
        if not home:
            continue
        key = os.path.normcase(os.path.abspath(home))
        if key in seen:
            continue
        seen.add(key)
        if not os.path.isfile(os.path.join(home, "bin", "javaw.exe")):
            continue
        major = java_major(home)
        if major >= MIN_JAVA:
            return home
    return None


# --------------------------------------------------------------------------- 下载 Java

def pick_adoptium(index_url):
    """在 Adoptium 镜像目录里挑最新的 jre zip。"""
    with urllib.request.urlopen(index_url, timeout=20) as resp:
        html = resp.read().decode("utf-8", "ignore")
    names = re.findall(r'href="([^"]+\.zip)"', html)
    wanted = [n for n in names if re.search(r"(jre|jdk)_x64_windows_hotspot", n, re.I)]
    if not wanted:
        return None
    return urllib.request.urljoin(index_url, sorted(wanted)[-1])


def download(url, dest, progress=None):
    req = urllib.request.Request(url, headers={"User-Agent": "DMCL/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp, open(dest, "wb") as out:
        total = int(resp.headers.get("Content-Length") or 0)
        got = 0
        while True:
            chunk = resp.read(262144)
            if not chunk:
                break
            out.write(chunk)
            got += len(chunk)
            if progress and total:
                progress(got, total)


def install_jre(progress=None, status=None):
    """下载一个 JRE 并解压到本地存储，返回 JAVA_HOME。"""
    target = os.path.join(local_store(), "jre")
    if os.path.isfile(os.path.join(target, "bin", "javaw.exe")) and java_major(target) >= MIN_JAVA:
        return target

    work = tempfile.mkdtemp(prefix="dmcl-jre-")
    zip_path = os.path.join(work, "jre.zip")
    url = None
    try:
        for src in JRE_SOURCES:
            try:
                if src["kind"] == "adoptium":
                    url = pick_adoptium(src["index"])
                else:
                    url = src["url"]
                if url:
                    if status:
                        status("正在下载运行环境…")
                    download(url, zip_path, progress)
                    break
            except Exception:
                url = None
                continue
        if not url:
            return None

        if status:
            status("正在解压运行环境…")
        with zipfile.ZipFile(zip_path) as zf:
            zf.extractall(work)

        roots = [d for d in os.listdir(work) if os.path.isdir(os.path.join(work, d))]
        if not roots:
            return None
        root = os.path.join(work, sorted(roots)[-1])
        if not os.path.isfile(os.path.join(root, "bin", "javaw.exe")):
            return None

        if os.path.isdir(target):
            shutil.rmtree(target, ignore_errors=True)
        shutil.move(root, target)
        return target
    finally:
        shutil.rmtree(work, ignore_errors=True)


def install_jre_with_window():
    """带进度窗口的安装流程，返回 JAVA_HOME 或 None。"""
    try:
        import tkinter as tk
        from tkinter import ttk
    except Exception:
        return install_jre()

    result = {}

    root = tk.Tk()
    root.title(APP_NAME)
    root.resizable(False, False)
    root.configure(bg="#ffffff")
    root.geometry("420x140")
    try:
        root.eval('tk::PlaceWindow . center')
    except Exception:
        pass

    tk.Label(root, text="首次运行需要准备 Java 运行环境", bg="#ffffff", fg="#1a1d24",
             font=("Microsoft YaHei UI", 12, "bold")).pack(pady=(18, 4))
    status_var = tk.StringVar(value="正在准备…")
    tk.Label(root, textvariable=status_var, bg="#ffffff", fg="#787d87",
             font=("Microsoft YaHei UI", 9)).pack()
    bar = ttk.Progressbar(root, length=340, mode="determinate", maximum=100)
    bar.pack(pady=(10, 0))

    def progress(got, total):
        pct = int(got * 100 / total) if total else 0
        bar["value"] = pct
        status_var.set("正在下载运行环境… %d%%（%d MB / %d MB）"
                       % (pct, got // 1048576, total // 1048576))

    def status(text):
        status_var.set(text)

    def work():
        try:
            result["home"] = install_jre(progress=progress, status=status)
        except Exception:
            result["home"] = None
        finally:
            try:
                root.after(0, root.destroy)
            except Exception:
                pass

    threading.Thread(target=work, daemon=True).start()
    root.mainloop()
    return result.get("home")


# --------------------------------------------------------------------------- 启动

def launch(java_home, jar_path):
    java = os.path.join(java_home, "bin", "javaw.exe")
    home = app_dir()
    args = [
        java,
        "-Dfile.encoding=UTF-8",
        "-Ddmcl.home=" + home,
        "-cp", jar_path,
        MAIN_CLASS,
    ]
    flags = 0
    if hasattr(subprocess, "DETACHED_PROCESS"):
        flags = subprocess.DETACHED_PROCESS | subprocess.CREATE_NEW_PROCESS_GROUP
    subprocess.Popen(args, cwd=home, creationflags=flags,
                     stdin=subprocess.DEVNULL, stdout=subprocess.DEVNULL,
                     stderr=subprocess.DEVNULL, close_fds=True)


def main():
    jar_path = release_jar()

    java_home = find_java()
    if not java_home:
        java_home = install_jre_with_window()
    if not java_home:
        fail("没有找到可用的 Java，自动安装也没能完成。\n\n"
             "可以手动安装任意 Java 17 或更高版本后重新打开本程序。")
        return

    try:
        launch(java_home, jar_path)
    except OSError as exc:
        fail("启动失败：%s" % exc)


if __name__ == "__main__":
    main()
