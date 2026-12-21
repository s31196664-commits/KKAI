# kkAI 接口测试

测试通过随机端口连接本机模拟服务，不需要真实 API Key，也不会调用远程 AI 服务。覆盖模型列表、聊天请求、附件格式、HTTP 地址限制、错误脱敏、响应大小上限和模型辅助输出解析。

准备 JDK 21 和 [AOSP JSON 测试依赖](https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar)（SHA-256：`dfb7bae2f404cfe0b72b4d23944698cb716b7665171812a0a4d0f5926c0fac79`）。Android 应用使用系统的 `org.json`，不打包这个 JAR。

```powershell
.\tests\run-ai-api-tests.ps1 `
  -JavaHome 'C:\path\to\jdk-21' `
  -JsonJar 'C:\path\to\android-json-0.0.20131108.vaadin1.jar' `
  -OutputDir 'C:\path\to\scratch\kkai-api-classes'
```

## Android 界面回归

`tests/android/PersonaEntryRegression.java` 是单独运行的 JUnit 4 测试，使用 Robolectric 4.16.1、Android API 35 和原生图形模式。测试中的 AI、媒体和更新请求均指向本机模拟服务，其他启动检查使用空结果。运行前先构建应用，把构建暂存目录的 `classes.jar` 加入测试类路径。

测试资源 `com/android/tools/test_config.properties` 中，`android_merged_manifest` 指向应用的 AndroidManifest.xml，`android_resource_apk` 指向同一暂存目录的 unsigned.apk，`android_custom_package` 填 `com.kkai.mobile`。用 JUnitCore 运行 `com.kkai.mobile.PersonaEntryRegression`，可选 JVM 参数 `-Dkkai.screenshots=true` 在工作目录输出测试场景截图。
