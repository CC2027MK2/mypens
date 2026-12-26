# 我的钢笔 · MyPens

[![Android 构建](https://github.com/CC2027MK2/mypens/actions/workflows/build-apk.yml/badge.svg)](https://github.com/CC2027MK2/mypens/actions/workflows/build-apk.yml)

一个本地优先的钢笔收藏管理 App。Android 端使用 Kotlin + Jetpack Compose；需要多端同步时，可以在自己的电脑运行 Python 同步服务。无需账号、不依赖云端。

当前 **Android 源码版本：v3.10.0**（`versionCode 69`）。包名 `com.zhangxi.mypens`，最低 Android 7.0（API 24）。[历史安装包与 Releases](https://github.com/CC2027MK2/mypens/releases) 单独维护；本次源码更新不替换历史安装包。

## v3.10.0 的变化

- **选墨即启用**：从墨水收藏选择墨水后，原先「已落灰」的钢笔会转为「在用」，保存时记录本次上墨。仅手动输入墨水文字不会触发；取消编辑不保存。
- **「更多」改为「设置」**：同步、主题、Agent、钢笔分享、导出 CSV、导入备份都可以从设置进入，也能查看版本与开源授权。
- **四套墨色主题**：新增冷灰、月夜、多闻天、短笛。

[查看 v3.10.0 变更说明](04_变更说明/v3.10.0_更新说明.md)。

## 功能

- 管理钢笔、收藏、照片、笔尖档案及墨水收藏；支持搜索、排序、分组和多种列表视图。
- 记录使用状态、上墨、清洗和购入信息，查看收藏与使用统计。
- 导出 CSV，或使用 JSON 全量备份与导入。
- 可选的局域网同步，支持 BLE、NFC、UDP 发现；Agent 接口使用 `X-Pen-Token` 鉴权。请仅在可信网络使用，不要把服务端口暴露到互联网。

## 目录与构建

- [Android 工程](01_Android源码/MyPensNative/)：当前 Android 源码、界面资源、字体和构建配置。
- [电脑端同步服务](03_电脑端同步服务/)：[使用说明](03_电脑端同步服务/使用说明.md)。
- [历史安装包](02_安装包/)、[变更说明](04_变更说明/)、[需求文档](05_需求文档/)。

使用 **JDK 21、Gradle 9.9.2、Android SDK 37**。设置 `ANDROID_HOME` 指向本机 SDK，或按 [Android 构建说明](01_Android源码/MyPensNative/README.md) 建立自己的 `local.properties`。

```sh
cd "01_Android源码/MyPensNative"
gradle assembleRelease
```

产物为 `app/build/outputs/apk/release/app-release.apk`。本地自建使用本机调试证书，与官方包签名不同，不能直接覆盖官方包。想并行装测试版可用 `gradle assembleQa`，包名后缀为 `.featureqa`。

GitHub Actions 会在 Android 源码变更后自动构建，结果见 [Actions](https://github.com/CC2027MK2/mypens/actions/workflows/build-apk.yml)。发布由 `v*` 标签单独触发；仓库不包含签名私钥。

## 同步和隐私

在 [电脑端同步服务目录](03_电脑端同步服务/) 运行 `python pen_sync_server.py`，按启动提示把自己的电脑地址填入手机。电脑端数据保存到服务目录的 `data/`；手机端记录留在应用私有目录。仓库中的旧版电脑端不支持独立金尖档案（`nibs`）同步，手机仍可管理本地档案。建议在卸载或更换设备前先导出备份。

此次提交不包含真实收藏、照片、备份、真机测试记录、本机 SDK 路径或签名材料。

## 许可证

项目源码采用 [MIT](LICENSE)。内置 Noto Sans SC / Noto Serif SC 字体子集采用 [SIL Open Font License 1.1](01_Android源码/MyPensNative/app/src/main/res/raw/)，不适用项目的 MIT 许可证。
