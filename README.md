# 我的钢笔 · MyPens

[![Android 构建](https://github.com/CC2027MK2/mypens/actions/workflows/build-apk.yml/badge.svg)](https://github.com/CC2027MK2/mypens/actions/workflows/build-apk.yml)

一个本地优先的钢笔收藏管理 App。Android 端使用 Kotlin + Jetpack Compose；需要多端同步时，可以在自己的电脑运行 Python 同步服务。无需账号、不依赖云端。

当前 **Android 源码版本：v3.10.2**（`versionCode 71`）。包名 `com.zhangxi.mypens`，最低 Android 7.0（API 24）。[安装包与 Releases](https://github.com/CC2027MK2/mypens/releases) 按版本单独发布；本次源码更新不替换历史版本的安装包。

## v3.10.2 的变化

- **上墨与换墨更顺手**：「上墨 +1」同时刷新上墨时间并记一次上墨；清洗后选择「更换墨水」会直接弹出墨水选项，不再绕到钢笔编辑表单。记录上墨保存时还会把「已落灰」的钢笔转为「在用」。
- **「未更换墨水」可撤销**：清洗后选择「上墨」但保留原墨水时，上墨时间会更新为今天，并写入修改历史；一次撤销即可恢复原日期。日期本来已是今天时不会重复写入。
- **返回不再误推进**：清洗后的确认弹窗按系统返回键或点弹窗外区域只会关闭弹窗，不会自动进入下一步或打开选墨器；明确的按钮操作保持不变。
- **修改历史文案更准确**：副标题按实际记录数显示，只有列表确实截断时才提示显示最近 20 条。
- **更完整的设置入口**：同步、主题、Agent、钢笔分享、导出 CSV、导入备份均可从「设置」进入，也能查看版本与开源授权；另有四套墨色主题（冷灰、月夜、多闻天、短笛）。

[查看 v3.10.2 变更说明](04_变更说明/v3.10.2_更新说明.md)。历史版本的改动保存在 [变更说明目录](04_变更说明/)，例如 [v3.10.0 更新说明](04_变更说明/v3.10.0_更新说明.md)。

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
