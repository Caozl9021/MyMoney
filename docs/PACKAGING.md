# 打包文件存放规则

<!-- release-162-20261114 -->
> **当前版本 1.10.3/162**（2026-11-14 本机构建，用户验收通过并已发 GitHub Release `v1.10.3`）。`dist/app/1.10.3-162/20261114-210520-_fz1no14/`，release SHA-256 `a3042783…fbc81`，签名 `05212beb…66c0`，`SHA256SUMS` 5/5；`dist/latest-app.json` → 162，`status=accepted`。上传快照 `dist/releases/v1.10.3/upload/`（APK + `app-update.json`）。验收详见[ACCEPTANCE](ACCEPTANCE.md)。
<!-- /release-162-20261114 -->

<!-- release-161-20261111 -->
> **发布线1.10.2/161**（2026-11-11）。候选 `dist/app/1.10.2-161/20261111-160823-jjsjbc9_/`，release SHA-256 `dfadae27…d7320d`，签名 `05212beb…66c0`；GitHub Release `v1.10.2`；上传快照 `dist/releases/v1.10.2/upload/`。验收详见[ACCEPTANCE](ACCEPTANCE.md)。
<!-- /release-161-20261111 -->

<!-- acceptance-158-20261107 -->
> **历史整版1.10.0/158，用户验收通过（2026-11-07）**。产物曾指向 `dist/app/1.10.0-158/…`。淘宝后续见[实时验证交接](SHANGOU_LIVE_VALIDATION_HANDOFF.md)。
<!-- /acceptance-158-20261107 -->

## 历史155进度复核（2026-11-06，仅文档）

> 历史版本快照（原日期口径） 当前候选 **1.9.0/155，Room11/JSON10，pending_acceptance**。删除历史、更多下移右对齐、context请求精简和Go HTTP复用主体已实现；155尚无用户验收。154返回修复/原“更多正常显示”分项通过保留。

本轮复核候选SHA五项通过，现存JVM XML为1180/0/0/0；服务端76 pytest、部署镜像155和Mi10显式直连实测引用原记录，未重跑/操作在线环境。已有实机证据是单选删除，批删能力不等于真实多选已测；内嵌通道和分段耗时未闭环，HTTP请求减少不等于连接慢已解决。

静态待收尾：R1删除重试未保留operationId；R2删后分页仍用旧offset；R3文件已不在时回收状态不能收尾；R4新备份未失效context缓存。详见[实现复核与后续](../runs/20261106-181513-155-progress-review/outputs/implementation-review.md)。本轮只同步文档，不改源码/APK/旧证据，不操作手机或服务。

`dist/` 是本机打包工作区，产物不提交 Git。App 候选、规则候选和发布快照分别保存。`runs/` 保存测试及复现记录，`deliverables/` 保存稳定交付与验收记录；用户明确验收前保持待验收。

```text
dist/
  README.md                       本机导航
  latest-app.json                 最近成功收集的 App 位置
  app/<versionName>-<versionCode>/<run-id>/
    MyMoney-<versionName>-<versionCode>-release.apk
    MyMoney-<versionName>-<versionCode>-debug.apk
    MyMoney-<versionName>-<versionCode>-androidTest.apk  可选
    app-update.json
    manifest.json
    SHA256SUMS
    RELEASE_NOTES.md               可选
  rules/<packageVersion>/<run-id>/
    MyMoney-rules-<packageVersion>.mymoney-rules.zip
    MyMoney-rules-<packageVersion>.mymoney-rules.zip.sha256
  releases/v<versionName>/         App 发布快照
  releases/rules-v<packageVersion>/ 规则发布快照
  notes/v<versionName>/            发布说明草稿
  archive/                        历史重复清单、迁移映射
```

> 历史版本快照（原日期口径） 当前latest指向1.9.0/154候选`dist/app/1.9.0-154/20261106-064211-hkmfj9cp`，pending_acceptance；小米14已安装Success，但不是返回修复/JSON入口/备份验收。153原Mi10备份恢复证据不扩为154。

## App 打包

运行 `./build-all.sh`，先完成测试及 Debug/签名 Release 构建，再调用 `tools/release/collect-app-build.py` 收集。默认创建含本地时间和随机后缀的唯一 run-id；同版本再次打包不会覆盖旧目录。正式 APK、Debug APK 均从包内核对版本和包名；更新清单从最终签名 APK 生成，记录大小、摘要及证书。

已有 APK 需要重新收集时，无需重新构建：

```bash
python3 tools/release/collect-app-build.py \
  --release app/build/outputs/apk/release/app-release.apk \
  --debug app/build/outputs/apk/debug/app-debug.apk
```

可加 `--android-test <APK>` 和 `--notes <说明文件>`。可用 `--dist <目录>` 指定独立收集根目录。`build-all.sh` 会读取 `dist/notes/v<versionName>/RELEASE_NOTES-v<versionName>.md`（若存在）。

成功完成核对、清单和摘要生成后才原子更新 `latest-app.json`；它只是导航，不表示用户验收或已发布。失败目录保留作诊断，不进入最新指针。收集 manifest 的提交和 dirty 状态描述收集时工作区，不能单独证明旧 APK 的源码来源；构建来源和测试证据仍记录在原 run 中。

## 独立规则包

日常打包使用默认目录：

```bash
python3 billkit/rules/package.py
```

默认写入 `dist/rules/<packageVersion>/<时间-随机后缀>/`。`--output-dir <目录>` 用于隔离验证或显式准备发布；若同名 ZIP 或摘要已存在，立即失败，不覆盖。纯规则包不构建 APK、不递增 App 版本。

## 发布与历史

- 日常构建不自动写 `releases/`，不上传 GitHub。明确发布时从已核对候选复制附件，记录来源 run、构建号及摘要。
- 发布附件中的 `app-update.json` 必须与同目录 APK 配套，不能复用旧清单；上传目录仅包含本次附件。
- 原有发布快照保持既有路径与内部文件名，不用新候选覆盖旧快照。不同构建号需新建候选目录；同标签快照冲突应停止并核对，不静默替换。
- 旧文件整理使用 `legacy-root`、`legacy-rules`、`legacy-tailscale-129` 标识来源。保留旧文件名及清单内容，按 `archive/migrations/` 的映射定位旧路径；原始 run 和历史证据不批量改写。
- `archive/legacy-root/app-update.json` 是原根目录重复清单，仅供追溯，不用于新发布。
- `.stfolder/` 为 Syncthing 标记，保持原位。根目录不再散放 APK、ZIP、版本清单或发布草稿。
- 不自动清理旧包或按数量删除。清理前先列候选、确认备份和复用依赖，再按用户授权执行。

## 历史候选收集记录（仅按当时解释）

2026-11-05同步：当前最近成功候选为1.9.0/143，路径以latest-app.json为准；143为pending_acceptance。当前用户验收见ACCEPTANCE.md，本次文档更新不修改候选APK、清单或历史发布快照。

2026-11-05 I阶段：最近成功候选更新为1.9.0/144（pending_acceptance），目录dist/app/1.9.0-144/20261105-191359-zfq8ntqp；稳定快照deliverables/1.9.0/build-144。143及历史发布快照保持，144未发布。

2026-11-05 J阶段：最近候选1.9.0/145（pending_acceptance），dist/app/1.9.0-145/20261105-194517-raocg8et；稳定快照deliverables/1.9.0/build-145，旧候选/发布快照保持，145未发布。

## GitHub Release 发布规范（含 App 内更新清单）

1. **Tag 与标题**：Tag 为 `v<versionName>`，GitHub Release 标题固定为 `My Money v<versionName>`。
2. **Release 正文**：使用 `## 麦米 My Money <versionName>（Build <versionCode>）`，包含 `### 主要更新` 与 `### 升级说明`（说明使用同签名 `MyMoney-<versionName>-<versionCode>-release.apk` 覆盖安装保留本地数据）。
3. **必传附件（仅传两项，缺一不可）**：
   - `MyMoney-<versionName>-<versionCode>-release.apk`
   - `app-update.json`：必须通过 `tools/release/collect-app-build.py`（传入 `--notes`）或 `tools/release/generate-app-update.py`（传入 `--notes-file`）生成，确保 `notes` 非空以供 App 内更新弹窗展示。
4. **本地工具链**：归档脚本需 `JAVA_HOME=/Users/caozl/opt/jdk-17.0.2.jdk/Contents/Home` 与 `ANDROID_HOME=/Users/caozl/Android/Sdk`；GitHub CLI 为 `/Users/caozl/bin/gh`。
