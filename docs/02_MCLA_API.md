# 02 — 下载引擎理论 MCLA

> **状态：待补充（占位）**
> 本文档由总指挥/架构师提供下载引擎理论后补全。当前仅给出章节骨架，避免猜测细节。

## 概述

MCLA（Diamond Launcher Assembler）是 Diamond Minecraft Launcher 内置的自研下载引擎，核心组件为 `MCLemInstallAPI`，负责版本/依赖/资源的下载与安装。

## 三源容灾自动切换

| 源类型 | 说明 | 优先级 |
|---|---|---|
| 官方源 | Mojang 官方 manifest/API | 默认首选 |
| 自建 API 源 | 团队自建下载服务 | 备用 |
| 公共镜像源 | 如 BMCLAPI 等第三方镜像 | 兜底 |

- 切换策略、超时/失败判定标准、健康检查机制：**待补充**。
- 各源 URL 映射规则：**待补充**。

## 多线程下载

- 线程池规模、分片策略、并发上限：**待补充**。
- 断点续传与 sha1 校验：**待补充**。
- 进度回调到 UI 日志面板的接口约定：**待补充**。

## 接口约定（建议骨架，待定稿）

```
MCLemInstallAPI
├── 源管理：addSource / removeSource / setFailoverPolicy
├── 下载：downloadFile / downloadVersion / downloadLibraries
├── 校验：verifySha1
└── 回调：ProgressListener -> UI 日志面板
```

> 以上接口名仅为占位建议，具体以架构师理论稿为准。
