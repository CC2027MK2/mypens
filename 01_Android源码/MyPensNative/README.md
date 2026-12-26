# 我的钢笔（MyPens）Android 源码 · v3.10.0

《我的钢笔》是一款本地优先的钢笔与墨水收藏管理 Android 应用（Kotlin + Jetpack Compose，`versionName 3.10.0` / `versionCode 69`）。本目录是 v3.10.0 的源码工程，不含构建产物、签名密钥或用户数据。

## 构建环境

- **JDK 21**（设置 `JAVA_HOME`；Gradle 与 AGP 在此 JDK 上运行）
- **Gradle 9.9.2**：工程不附带 wrapper，请用同版本 `gradle` 执行命令
- **Android SDK Platform 37**（`compileSdk 37`；`targetSdk 34`、`minSdk 24`）

SDK 路径二选一，**不要提交本机配置**：

1. 设置环境变量 `ANDROID_HOME` 指向 Android SDK；
2. 或在工程根自建 `local.properties`（已被 `.gitignore` 忽略），例如：
   `sdk.dir=/path/to/Android/Sdk`（Windows 可写 `sdk.dir=C:/Android/Sdk`）。

```bash
gradle :app:assembleDebug     # applicationId 后缀 .refactor，与正式版并存
gradle :app:assembleRelease   # applicationId 为 com.zhangxi.mypens
```

依赖从 Google Maven / Maven Central 及 `settings.gradle` 中列出的镜像解析，首次构建需要联网。

## 签名与可选 QA 构建

- 工程**不包含任何签名密钥**。现有 `release` 构建沿用 `signingConfigs.debug`（`app/build.gradle`）；你本机生成的调试签名与正式发布签名不同，**用它打出的包不能覆盖正式版**，也不能作为正式版升级包分发。正式发布仍须由持有人用正式签名流程构建；请勿为装测试包而卸载正式版，否则本机数据会丢失。
- `qa` 是**可选的隔离测试** buildType（`initWith debug`，`applicationIdSuffix .featureqa`），由 `app/src/qa` 的静态 manifest overlay 在测试构建中移除 `INTERNET` 权限并关闭备份。按需执行 `gradle :app:assembleQa`；它不是正式发布渠道，仅用于离线手动测试。

## 字体与许可

- 项目代码以 **MIT** 许可发布，见根目录 `LICENSE`；应用内同一文本在 `app/src/main/res/raw/mypens_license.txt`。
- 内置字体为思源黑体 / 思源宋体（Noto Sans SC / Noto Serif SC）的静态子集，位于 `app/src/main/res/font/`（`sans_regular.ttf`、`sans_medium.ttf`、`sans_semibold.ttf`、`serif_medium.ttf`、`serif_semibold.ttf`），以 **SIL Open Font License 1.1** 授权；OFL 文本在 `app/src/main/res/raw/ofl_noto_sans_sc.txt` 与 `app/src/main/res/raw/ofl_noto_serif_sc.txt`。
- 自带字体已可直接构建，无需下载字体。若要重新生成子集，使用 `工具/make_fonts.py`（需要 Python 3 与 `fontTools`）。旧调用 `python make_fonts.py <输出目录> <源码目录>` 仍可用；脚本默认从系统字体目录查找 `NotoSerifSC-VF.ttf` 与 `NotoSansSC-VF.ttf`，也可显式指定 OFL 可变字体路径：

```bash
python 工具/make_fonts.py <输出目录> app/src/main \
  --serif-font /path/to/NotoSerifSC-VF.ttf \
  --sans-font /path/to/NotoSansSC-VF.ttf
# 或：--fonts-dir /path/to/fonts-dir（同时包含两个 VF 文件），也可用环境变量 MYPENS_FONTS_DIR
```
