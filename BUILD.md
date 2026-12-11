# kkAI Android 构建

应用使用原生 Android SDK 和 Java，构建不依赖 Gradle 或 Maven。Windows x64 上需要 JDK 21、Android SDK Platform 35 和 Build Tools 35.0.0。

在项目目录运行以下命令。工具会放在项目旁的 `android-toolchain`，脚本会核对下载档案的大小和发布方提供的校验值。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\setup-toolchain.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1
```

生成的已签名 APK 位于 `build\kkai.apk`。如已安装符合版本要求的 JDK 和 SDK，可跳过上一步，用 `-JavaHome` 和 `-AndroidSdk` 指定目录（或设置 `JAVA_HOME` 和 `ANDROID_HOME`）；通过 `-OutputApk` 可指定输出路径。

## 签名与更新

首次构建会在项目旁的 `kkai-signing` 目录生成 `kkai-local.p12` 和 `kkai-local.password`。以后默认复用这对文件。发布第一版后请私下备份两份文件；继续沿用同一个包名和签名证书，并在后续版本提升 `AndroidManifest.xml` 的 `versionCode`，才能覆盖安装。不要把这两份文件放进源码、APK 或公开压缩包。

已有签名证书时，先在当前 PowerShell 进程设置 `KKAI_STORE_PASSWORD`；如果私钥与密钥库密码不同，再设置 `KKAI_KEY_PASSWORD`。运行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -KeyStore 'D:\keys\kkai.p12' -KeyAlias 'kkai'
```

也可用 `KKAI_KEYSTORE` 和 `KKAI_KEY_ALIAS` 指定路径和别名。密码由进程环境传给 Android 签名工具，不作为命令行参数打印。APK 交付前，脚本自动校验对齐和签名；签名工具会输出公开的证书指纹。

## 模拟器冒烟测试

使用以下命令下载可选组件，并在工作区内独立启动 API 35 模拟器。脚本仅向该模拟器安装 APK，检查启动器 Activity 是否保持在前台，然后清理本次启动的模拟器及其独立 adb 服务。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\setup-toolchain.ps1 -WithEmulator
powershell -NoProfile -ExecutionPolicy Bypass -File .\test-emulator.ps1
```

普通模式使用已配置的 Android Emulator 硬件加速。如果此主机没有硬件加速，可用 `-SoftwareOnly -BootTimeoutSeconds 600` 尝试软件模拟；速度取决于主机，且 Android Emulator 不保证此模式可用。要显示窗口，加上 `-Visible`。
