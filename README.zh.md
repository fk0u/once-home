<p align="right"><a href="README.md">English</a> · <a href="README.id.md">Bahasa Indonesia</a> · <b>中文</b></p>

<p align="center"><img src="docs/readme/hero.svg" alt="ONCE 在电视和手机上" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>为全家打造的安静电视主屏幕与免费直播电视。</b><br>
  开源。无广告、无需账号、无需 root。1 GB 内存的 Android TV 电视棒也能流畅运行。
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="最新版本" src="https://img.shields.io/github/v/release/fk0u/once-home?label=release&color=00B8D9"></a>
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-blue"></a>
  <img alt="9 种语言" src="https://img.shields.io/badge/languages-9-9B5DE5">
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>下载</b></a> ·
  <a href="https://once.kousozo.tech/?lang=zh">网站</a> ·
  <a href="https://once.kousozo.tech/watch?lang=zh">在浏览器中观看</a> ·
  <a href="docs/README.md">文档（英文）</a>
</p>

---

## 功能

| | |
|---|---|
| 🏠 **电视主屏幕** | 玻璃风格磁贴、Dock、启动台和控制中心。三种外观：Modern、Compact、Classic。 |
| 📺 **免费直播** | 多国公开频道、节目单，以及会测试每个服务器并优先播放最佳线路的选源器。支持 HLS、DASH 和 DRM。 |
| 👨‍👩‍👧 **家庭档案** | 本人、访客，以及用 PIN 锁定的儿童档案。 |
| 🕌 **礼拜提醒** | 伊斯兰教每日礼拜时间；基督教与天主教的每日祷告及主日礼拜/弥撒；佛教与印度教的每日礼拜提醒；也可关闭。 |
| 📱 **手机当遥控器** | 完整遥控、在电视上打字、手机看直播，并可通过 Wi-Fi 无需电脑为电视安装 ONCE。 |
| 🖥️ **桌面应用** | 直播、录制（DVR）、家庭 IPTV 服务器，以及电视遥控与投屏。 |
| 🌍 **9 种语言** | English、Bahasa Indonesia、中文、العربية、हिन्दी、한국어、日本語、Русский、Español。 |

## 截图

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/tv/01-home.jpg" alt="Mi TV Stick 上的 ONCE Home"></td>
    <td width="50%"><img src="docs/screenshots/web/watch.jpg" alt="浏览器播放器"></td>
  </tr>
</table>

## 安装

所有文件均在[最新版本](https://github.com/fk0u/once-home/releases/latest)中。

| 设备 | 文件 |
|---|---|
| Android TV / 电视盒（推荐通过手机安装） | `ONCE-Phone-and-Tablet.apk` → 打开 **ONCE** → **安装** → 选择电视 |
| Android TV（电脑 ADB） | `ONCE-Android-TV.apk` |
| Android 手机 / 平板 | `ONCE-Phone-and-Tablet.apk` |
| Mac | `ONCE-macos-arm64.dmg` · `ONCE-macos-intel.dmg` |
| Windows 10/11 | `ONCE-windows.msi` |
| Debian / Ubuntu | `ONCE-linux-amd64.deb`（`sudo apt install ./ONCE-linux-amd64.deb`） |
| LG webOS | `ONCE-webOS.ipk` |
| 浏览器 | [once.kousozo.tech/watch](https://once.kousozo.tech/watch) |

## 从源码构建

需要 JDK 17 与 Android SDK（platform 36）：

```bash
git clone https://github.com/fk0u/once-home.git
cd once-home
./gradlew -PpublicBuild :core:test
./gradlew -PpublicBuild :launcher:assembleDebug
```

## 文档与参与

- 文档索引：[docs/README.md](docs/README.md)（英文）
- 频道来源与下架政策：[docs/SOURCES.md](docs/SOURCES.md#中文)
- 参与贡献：[CONTRIBUTING.md](CONTRIBUTING.md)，欢迎使用中文提交 issue 和 PR。
- 安全问题：[SECURITY.md](SECURITY.md)

## 许可证

代码以 [GNU GPL-3.0](LICENSE) 授权 © Al-Ghani（[@fk0u](https://github.com/fk0u)）及贡献者。致谢见[英文 README](README.md#license-and-credits)。
