# 我的钢笔 · MyPens

<p>
  <a href="https://github.com/CC2027MK2/mypens/actions/workflows/build-apk.yml"><img alt="build" src="https://github.com/CC2027MK2/mypens/actions/workflows/build-apk.yml/badge.svg"></a>
  <a href="https://github.com/CC2027MK2/mypens/releases/latest"><img alt="download" src="https://img.shields.io/github/v/release/CC2027MK2/mypens?label=Download&color=2ea44f"></a>
</p>

> 一个只在你自己设备上跑的钢笔收藏管理 App：手机端 Kotlin + Jetpack Compose，电脑端一个 Python 同步服务，全程局域网直连，没有账号、没有云端、没有遥测。

当前版本 **v3.1.14**（`versionName 3.1.14` / `versionCode 54`），包名 `com.zhangxi.mypens`，最低 Android 7.0（API 24），目标 API 34。

## 它能做什么

- **收藏管理**：增删改、模糊搜索、九种排序与分组、照片、收藏、使用感受与备注。
- **四档首页视图**：大图标（2 列）/ 小图标（3 列）/ 详细信息（纯文字）/ 列表，卡片大小 80%~140% 可调。
- **搜索容错**：缺字、错字、多关键词（空格分隔、全部命中），中文按子序列与编辑距离匹配，纯数字/字母只做包含匹配。
- **墨水收藏**：品牌 / 型号 / 颜色三字段，照片、购入时间、价格、容量，同型号支持多瓶购入记录；钢笔可直接从墨水收藏选墨。
- **清洗流程**：先问「是否上墨」，不选上墨则自动转为已落灰。
- **统计页**：总数、总价、均价、中位数，品牌 / 笔尖 / 状态 / 墨水 / 价格分布。
- **多端同步**：电脑端 Python 服务 + BLE / NFC / UDP 发现，按记录级 `updatedAt` 合并，带诊断与重试。
- **Agent 本地接口**：`127.0.0.1:18766`，`X-Pen-Token` 鉴权，支持小爱 AppFunction。
- **导入导出**：CSV（UTF-8 BOM，遵循当前筛选）与 JSON 全量备份 / 导入。
- **碰一碰同步**：独立 NFC 标签 `penapp://sync?d=<设备ID>`。

## 目录

```
01_Android源码/MyPensNative     Kotlin + Jetpack Compose 原生工程（可直接用 Gradle 构建）
02_安装包/MyPens-v3.1.14.apk     当前发布包（debug 签名，可直接覆盖安装）
03_电脑端同步服务/                Python 同步服务：主服务、BLE 广播、托盘图标、开机自启脚本、使用说明
04_变更说明/                      v3.3 至 v3.10 的历史文档 + v3.11–3.1.14 合并说明
05_需求文档/钢笔App-Agent接口需求.md
归档说明.md                      归档范围、构建方式、已验证项
```

## 构建

需要 JDK 17 与 Android SDK。仓库里**不含** `local.properties`（那是本机 SDK 路径，不该进仓库），构建前自己在 `01_Android源码/MyPensNative/` 下建一个：

```properties
sdk.dir=D\:\\Android\\Sdk
```

```powershell
cd 01_Android源码\MyPensNative
gradle assembleRelease --console=plain
```

产物：`app/build/outputs/apk/release/app-release.apk`。

## 电脑端同步服务

```powershell
cd 03_电脑端同步服务
python pen_sync_server.py
```

窗口里会打印手机该填的地址（形如 `http://192.168.1.10:18765`）与电脑本机查看地址 `http://127.0.0.1:18765`。数据保存在服务目录下的 `data/`（`library.json` + `photos/`），**本次归档不含任何真实记录与照片**。

详细步骤见 `03_电脑端同步服务/使用说明.md`。

## 数据说明

- 手机：应用私有目录的 `pens.json`、`inks.json`、`history.json`、`photos/`，卸载即清除，建议定期导出 JSON 备份。
- 电脑：服务目录下 `data/library.json` 与 `data/photos/`，是权威副本。
- 本仓库只包含程序与文档，不包含任何真实钢笔记录、照片或设备数据。

## 已验证 / 未验证

- 已验证（真机 A）：v3.1.13 四档视图与分组标题；v3.1.14 模糊搜索（「616」得 616S / 616nova / 616 三条，「英字」结果全为英雄品牌）；v3.1.12 多瓶墨水表单与清洗分支。
- 未验证：真机 B（仍停留 3.1.13）、窄屏与大字号布局、真实导入导出、物理 NFC 标签写入、跨网段同步。

## 自动构建与发布

`.github/workflows/build-apk.yml`：改到 `01_Android源码/**`（或改到该 workflow 本身）、提 PR、手动 `workflow_dispatch` 时构建 APK；推到 `v*` 标签时把 APK 挂到同名 Release。

- 环境：ubuntu-latest + JDK 21 + Gradle 9.9.2 + Android SDK `platforms;android-37.0`、`build-tools;36.1.0`。
- 签名：用仓库 secret `ANDROID_DEBUG_KEYSTORE_BASE64`（与本地 `~/.android/debug.keystore` 同一把，证书指纹 `AD:E9:DA:26:1B:0B:4D:4C:4F:82:5C:16:73:70:60:4B:55:3D:C8:AC:E6:A8:41:A8:13:70:76:17:4C:D1:3D:E0`），构建完用 `apksigner` 断言指纹，对不上直接判失败 —— 这样 CI 出的包才能覆盖安装旧版本。
- 发版：建一个 `v*` 标签（如 `v3.1.15`）并推送，Release 与附件由 workflow 自动生成；带连字符的标签（如 `v3.1.16-rc1`）会被标成预发布，不抢 Latest。
- 临时产物：对应 run 的 artifact `mypens-apk`（保留 30 天）。
- 已知限制：runner 上会先删掉 `settings.gradle` 里的阿里云镜像（其在 GitHub 出口返回 502，会让 KSP 插件解析失败），走 Google / Maven Central。

## 许可证

MIT，见 [LICENSE](LICENSE)。
