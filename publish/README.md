# 发布 kkAI 更新

更新源只需要两个静态文件：`latest.json` 和带版本号的 APK。先让新 APK 能下载，再切换清单。这样用户在应用里看到新版本时，安装包已经就位。

1. 把 `AndroidManifest.xml` 中的 `versionCode` 调高，用与旧版相同的应用签名构建 APK。给文件一个新名字，例如 `kkAI-2.6.6.apk`，方便服务器和客户端缓存。
2. 用本目录的 `New-UpdateManifest.ps1` 生成清单。把下面的版本号和更新说明换成要发布的内容。

   ```powershell
   ./New-UpdateManifest.ps1 -ApkPath ./kkAI-2.6.6.apk -VersionCode 9 -VersionName '2.6.6' -Notes '修复点击「AI 写人设」时闪退的问题。' -OutputDirectory ./staged
   ```

3. 在签名电脑上用 `python sign-feed.py` 签署清单。依次传入 `latest.json`、PKCS#12 签名文件和保存密码的文件。应用内置源会用 `Updates.java` 里的公钥验签。自建发行渠道时，内置源地址和公钥要与自己的发布配置对应。
4. 把 APK 上传到发布目录，通过 HTTP 验证可下载且 SHA-256 与清单一致。随后原子替换 `latest.json`，再请求一次清单确认已生效。清单适合设置 `Cache-Control: no-store`，带版本号的 APK 可以长期缓存。对外提供自建源时使用 HTTPS。

如果有多处更新镜像，向每处发布相同的清单和 APK。准备清理旧包时，先确认当前清单已切换，并给正在下载旧包的用户留出时间。发布目录只需要清单和 APK，签名密钥、密码文件和部署凭据应保护在发布机器上。

## 清单字段

| 字段 | 内容 |
| --- | --- |
| `versionCode` | APK 内的正整数版本，必须高于已安装版本才会提示更新 |
| `versionName` | 显示给用户的版本号 |
| `notes` | UTF-8 更新说明，可以换行 |
| `apkUrl` | APK 的相对地址或与清单同源的绝对地址 |
| `apkFileName` | APK 地址的最后一段，使用 ASCII 文件名并以 `.apk` 结尾 |
| `sha256` | 签名 APK 原始字节的 SHA-256 |
| `signed` 和 `signature` | 经 Base64 编码的清单正文和签名 |

清单最多 128 KiB，APK 最多 256 MiB。清单与 APK 使用同一协议、主机和端口。客户端在交给 Android 安装器前验证清单签名、APK 哈希、包名、版本和应用签名。

静态清单生成可用 `Test-PublishUpdate.ps1` 测试，下载与校验流程可用 `Test-Updates.ps1` 在本地 HTTP 服务上测试。
