# kkAI 接口测试

测试通过随机端口连接本机模拟服务，不需要真实 API Key，也不会调用远程 AI 服务。覆盖模型列表、聊天请求、附件格式、HTTP 地址限制、错误脱敏、响应大小上限和模型辅助输出解析。

准备 JDK 21 和 [AOSP JSON 测试依赖](https://repo.maven.apache.org/maven2/com/vaadin/external/google/android-json/0.0.20131108.vaadin1/android-json-0.0.20131108.vaadin1.jar)（SHA-256：`dfb7bae2f404cfe0b72b4d23944698cb716b7665171812a0a4d0f5926c0fac79`）。Android 应用使用系统的 `org.json`，不打包这个 JAR。

```powershell
.\tests\run-ai-api-tests.ps1 `
  -JavaHome 'C:\path\to\jdk-21' `
  -JsonJar 'C:\path\to\android-json-0.0.20131108.vaadin1.jar' `
  -OutputDir 'C:\path\to\scratch\kkai-api-classes'
```
