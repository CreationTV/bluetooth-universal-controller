# 安装包

`dist/` 下的 APK 用于本地交付，**不提交进 Git 仓库**（`.gitignore` 已忽略 `*.apk`），
以免仓库被二进制文件撑大。公开发布的安装包请从 GitHub Releases 下载：

- 仓库 Releases 页面会附带每个里程碑的 `buc-<版本>-debug.apk` 与对应 `TEST_REPORT.md`。

构建本地 APK：

```bash
export JAVA_HOME="/d/WorkSpace/Android development toolchain/jdk21"
export ANDROID_HOME="/d/WorkSpace/Android development toolchain/android-sdk"
"/d/WorkSpace/Android development toolchain/gradle-9.9.3/bin/gradle.bat" :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```
