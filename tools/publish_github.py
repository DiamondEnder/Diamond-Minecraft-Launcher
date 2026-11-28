#!/usr/bin/env python3
"""把 DMCL 工程发布到 GitHub：建仓库 -> 单次提交全部源码 -> 发 v1.0.0 Release 并挂三个产物。

用法：
    $env:GITHUB_TOKEN = "..."     # 只放进程环境变量，不落盘
    python tools/publish_github.py --dry-run    # 只看将要提交哪些文件
    python tools/publish_github.py              # 真跑

设计要点：
- 用 Git Trees API 一次性建提交（约 4 次请求），而不是逐文件 PUT，避免几十条碎提交。
- 只收白名单目录，发布的 exe/jar/zip 不进仓库，只挂 Release 附件。
- 全程幂等：仓库已存在就复用；分支已有就更新；同名 Release 附件先删后传。
"""

import argparse
import base64
import hashlib
import json
import os
import sys
import urllib.error
import urllib.request

API = "https://api.github.com"
UPLOAD = "https://uploads.github.com"

REPO_NAME = "Diamond-Minecraft-Launcher"
DESCRIPTION = "用 Java Swing 手写的 Minecraft 启动器：单文件 exe 约 9.2 MB，跨平台 jar，Modrinth 下载中心，11 项工具箱。"
TAG = "v1.0.0"
RELEASE_NAME = "v1.0.0 — 首个公开版本"

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# 进仓库的白名单：(相对路径前缀规则)
INCLUDE_DIRS = ["src", "gradle", "docs"]
INCLUDE_FILES = [
    "README.md", ".gitignore", "build.gradle", "settings.gradle",
    "gradlew", "gradlew.bat",
]
# tools 下只收开发/打包相关的，跳过改官网页面用的那些一次性脚本
INCLUDE_TOOLS_JAVA = True
INCLUDE_TOOLS_PY = {
    "launcher/launcher.py", "launcher/test_install.py",
    "publish_github.py", "check_jar.py", "check_zip.py", "pack_portable.py",
}

ASSETS = [
    os.path.join(ROOT, "build", "single", "Diamond Minecraft Launcher.exe"),
    os.path.join(ROOT, "build", "libs", "Diamond-Minecraft-Launcher-1.0.0.jar"),
    os.path.join(ROOT, "Diamond Minecraft Launcher v1.0.0 (Windows x64).zip"),
]


def collect_files():
    out = []
    for name in INCLUDE_FILES:
        p = os.path.join(ROOT, name)
        if os.path.isfile(p):
            out.append((name.replace(os.sep, "/"), p))
        else:
            print("!! 缺文件: " + name)
    for d in INCLUDE_DIRS:
        base = os.path.join(ROOT, d)
        for cur, _, files in os.walk(base):
            for f in files:
                p = os.path.join(cur, f)
                rel = os.path.relpath(p, ROOT).replace(os.sep, "/")
                if d == "docs" and not f.endswith(".md"):
                    continue
                out.append((rel, p))
    base = os.path.join(ROOT, "tools")
    for cur, dirs, files in os.walk(base):
        if os.path.join(base, "out") in cur:
            continue
        for f in files:
            p = os.path.join(cur, f)
            rel = os.path.relpath(p, ROOT).replace(os.sep, "/")
            sub = os.path.relpath(p, base).replace(os.sep, "/")
            if f.endswith(".java") and INCLUDE_TOOLS_JAVA:
                out.append((rel, p))
            elif sub in INCLUDE_TOOLS_PY:
                out.append((rel, p))
    out.sort(key=lambda x: x[0])
    return out


def request(method, url, token, data=None, ctype="application/json", raw=False):
    body = None
    if data is not None:
        body = data if raw else json.dumps(data).encode("utf-8")
    req = urllib.request.Request(url, data=body, method=method)
    req.add_header("Authorization", "Bearer " + token)
    req.add_header("Accept", "application/vnd.github+json")
    req.add_header("X-GitHub-Api-Version", "2022-11-28")
    req.add_header("User-Agent", "dmcl-publish")
    if body is not None:
        req.add_header("Content-Type", ctype)
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            txt = r.read().decode("utf-8", "replace")
            return r.status, (json.loads(txt) if txt.strip().startswith(("{", "[")) else txt)
    except urllib.error.HTTPError as e:
        txt = e.read().decode("utf-8", "replace")
        return e.code, txt


def die(msg, code, detail):
    print("\n失败: " + msg)
    print("HTTP " + str(code))
    print(detail if isinstance(detail, str) else json.dumps(detail, ensure_ascii=False, indent=2))
    sys.exit(1)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    files = collect_files()
    total = sum(os.path.getsize(p) for _, p in files)
    print("待提交文件 %d 个，合计 %.2f MB" % (len(files), total / 1048576))
    for rel, p in files:
        print("  %-70s %8d" % (rel, os.path.getsize(p)))
    print("\nRelease 附件:")
    for a in ASSETS:
        ok = os.path.isfile(a)
        print("  %s  %s" % ("OK  " if ok else "缺  ", a))
        if ok:
            print("        %d 字节  sha256=%s" % (os.path.getsize(a), sha256(a)))

    if args.dry_run:
        return
    if any(not os.path.isfile(a) for a in ASSETS):
        sys.exit("附件缺失，先构建再发布")

    token = os.environ.get("GITHUB_TOKEN", "").strip()
    if not token:
        sys.exit("没找到 GITHUB_TOKEN 环境变量")

    # 1) 我是谁
    code, me = request("GET", API + "/user", token)
    if code != 200:
        die("取账号信息失败（token 是否有效？）", code, me)
    owner = me["login"]
    print("\n账号: " + owner)

    # 2) 建仓库（已存在则复用）
    code, repo = request("POST", API + "/user/repos", token, {
        "name": REPO_NAME,
        "description": DESCRIPTION,
        "private": False,
        "has_issues": True,
        "has_wiki": False,
        "has_projects": False,
        "auto_init": False,
    })
    if code == 201:
        print("仓库已创建: " + repo["html_url"])
    elif code == 422:
        code2, repo = request("GET", API + "/repos/%s/%s" % (owner, REPO_NAME), token)
        if code2 != 200:
            die("仓库已存在但读不到", code2, repo)
        print("仓库已存在，复用: " + repo["html_url"])
    else:
        die("建仓库失败", code, repo)

    # 3) 仓库如果是空的，先落一个初始提交（否则 Git blob API 会 409）
    code, ref0 = request("GET", API + "/repos/%s/%s/git/ref/heads/main" % (owner, REPO_NAME), token)
    base_tree = None
    parent = None
    if code != 200:
        print("仓库为空，先建初始提交...")
        readme = os.path.join(ROOT, "README.md")
        with open(readme, "rb") as fh:
            payload = {"message": "初始化仓库", "content": base64.b64encode(fh.read()).decode("ascii"),
                       "branch": "main"}
        code, res = request("PUT", API + "/repos/%s/%s/contents/README.md" % (owner, REPO_NAME), token, payload)
        if code not in (200, 201):
            payload.pop("branch")
            code, res = request("PUT", API + "/repos/%s/%s/contents/README.md" % (owner, REPO_NAME), token, payload)
        if code not in (200, 201):
            die("建初始提交失败", code, res)
        branch = res.get("commit", {})
        base_tree = branch.get("sha")
        code, ref0 = request("GET", API + "/repos/%s/%s/git/ref/heads/main" % (owner, REPO_NAME), token)
        if code != 200:
            die("初始提交后仍读不到 main", code, ref0)
    parent = ref0["object"]["sha"]
    code, pcommit = request("GET", API + "/repos/%s/%s/git/commits/%s" % (owner, REPO_NAME, parent), token)
    if code == 200:
        base_tree = pcommit["tree"]["sha"]
    print("base tree: " + str(base_tree))

    # 4) 上传 blob
    tree = []
    for rel, path in files:
        with open(path, "rb") as fh:
            content = base64.b64encode(fh.read()).decode("ascii")
        code, blob = request("POST", API + "/repos/%s/%s/git/blobs" % (owner, REPO_NAME), token,
                             {"content": content, "encoding": "base64"})
        if code not in (201, 200):
            die("上传 blob 失败: " + rel, code, blob)
        tree.append({"path": rel, "mode": "100644", "type": "blob", "sha": blob["sha"]})
        print("  blob %-70s %s" % (rel, blob["sha"][:10]))

    # 5) 建 tree / commit / 分支
    tree_payload = {"tree": tree}
    if base_tree:
        tree_payload["base_tree"] = base_tree
    code, tree_res = request("POST", API + "/repos/%s/%s/git/trees" % (owner, REPO_NAME), token, tree_payload)
    if code not in (201, 200):
        die("建 tree 失败", code, tree_res)
    print("tree: " + tree_res["sha"])

    code, commit = request("POST", API + "/repos/%s/%s/git/commits" % (owner, REPO_NAME), token, {
        "message": "DMCL 1.0.0 源码：启动器本体 + 文档 + 开发工具",
        "tree": tree_res["sha"],
        "parents": [parent],
    })
    if code not in (201, 200):
        die("建 commit 失败", code, commit)
    print("commit: " + commit["sha"])

    code, ref = request("PATCH", API + "/repos/%s/%s/git/refs/heads/main" % (owner, REPO_NAME), token,
                        {"sha": commit["sha"]})
    if code not in (201, 200):
        die("更新分支失败", code, ref)
    print("main -> " + commit["sha"][:10])

    request("PATCH", API + "/repos/%s/%s" % (owner, REPO_NAME), token, {"default_branch": "main"})

    # 5) Release
    notes = build_notes()
    code, rel = request("POST", API + "/repos/%s/%s/releases" % (owner, REPO_NAME), token, {
        "tag_name": TAG,
        "name": RELEASE_NAME,
        "body": notes,
        "draft": False,
        "prerelease": False,
        "make_latest": "true",
    })
    if code == 422:
        code2, existing = request("GET", API + "/repos/%s/%s/releases/tags/%s" % (owner, REPO_NAME, TAG), token)
        if code2 != 200:
            die("Release 已存在但读不到", code2, existing)
        rel = existing
        print("Release 已存在，复用: " + rel["html_url"])
    elif code not in (201, 200):
        die("发 Release 失败", code, rel)
    else:
        print("Release: " + rel["html_url"])

    # 6) 挂附件（同名先删）
    code, assets = request("GET", API + "/repos/%s/%s/releases/%d/assets" % (owner, REPO_NAME, rel["id"]), token)
    if code == 200:
        for a in assets:
            request("DELETE", API + "/repos/%s/%s/releases/assets/%d" % (owner, REPO_NAME, a["id"]), token)

    release_id = rel["id"]
    for path in ASSETS:
        name = os.path.basename(path)
        with open(path, "rb") as fh:
            blob = fh.read()
        code, asset = request("POST",
                              "%s/repos/%s/%s/releases/%d/assets?name=%s"
                              % (UPLOAD, owner, REPO_NAME, release_id,
                                 urllib.parse.quote(name)),
                              token, blob,
                              ctype="application/octet-stream", raw=True)
        if code not in (201, 200):
            die("上传附件失败: " + name, code, asset)
        print("  附件 %-55s %d 字节" % (name, asset["size"]))

    print("\n完成:")
    print("  仓库   " + repo["html_url"])
    print("  Release " + rel["html_url"])


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1048576), b""):
            h.update(chunk)
    return h.hexdigest()


def build_notes():
    lines = [
        "首个公开版本。三个文件按需挑一个，功能一样：",
        "",
        "| 文件 | 适用 | 说明 |",
        "|---|---|---|",
        "| `Diamond Minecraft Launcher.exe` | Windows x64 | 单文件，双击即用，不依赖已装 Java |",
        "| `Diamond-Minecraft-Launcher-1.0.0.jar` | Windows / Linux / macOS | 需本机 Java 17+，`java -jar` 启动 |",
        "| `Diamond Minecraft Launcher v1.0.0 (Windows x64).zip` | Windows x64 | 便携版，自带裁剪 JRE 21，解压即用 |",
        "",
        "**这一版有什么**",
        "",
        "- 浅色界面 + 绿主色，无边框窗口、侧栏毛玻璃、背景图居中铺满",
        "- 实例支持版本隔离，模组 / 存档 / 配置各走各的目录",
        "- 下载中心接 Modrinth 公开接口，游戏 / 模组 / 资源包 / 光影四类",
        "- 离线多账号；微软正版登录零配置，不用自己去申请 Azure 应用",
        "- 工具箱 11 项：Eind-DX 错误诊断、日志、诊断包、设置备份、存档备份、资源包、Mods 目录、图片压缩、哈希校验、编码转换",
        "- Java 运行时自动探测 / 手动指定 / 按版本匹配，缺失时下载 Adoptium 裁剪版",
        "",
        "**注意**",
        "",
        "- exe 没有代码签名，Windows 会提示「未知发布者」，点「仍要运行」即可",
        "- 单文件 exe 不含 JRE，首次启动需要下载运行时，快慢看网速",
        "",
        "**校验值（SHA-256）**",
        "",
    ]
    for path in ASSETS:
        if os.path.isfile(path):
            lines.append("- `%s` — `%s`" % (os.path.basename(path), sha256(path)))
    return "\n".join(lines)


if __name__ == "__main__":
    import urllib.parse  # noqa: F401  (供上面的 quote 使用)
    main()
