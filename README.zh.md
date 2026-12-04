<p align="right"><a href="README.md">English</a> · <a href="README.id.md">Bahasa Indonesia</a> · <b>中文</b></p>

<p align="center"><img src="docs/readme/hero.svg" alt="ONCE 在电视和手机上运行" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>安静、简单，全家都会用的电视。</b><br>
  免费开源的 Android TV 主屏幕与直播电视应用，并提供 Android 手机、macOS、Windows、Debian/Ubuntu 与 LG webOS 配套应用。
  在 <b>小米电视棒（Android 9，1 GB 内存）</b>上开发和测试。
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="最新版本" src="https://img.shields.io/github/v/release/fk0u/once-home?label=release&color=00B8D9"></a>
  <a href="https://github.com/fk0u/once-home/releases"><img alt="下载量" src="https://img.shields.io/github/downloads/fk0u/once-home/total?label=downloads&color=3DDC84"></a>
  <a href="LICENSE"><img alt="GPL-3.0 许可" src="https://img.shields.io/badge/license-GPL--3.0-blue"></a>
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>下载</b></a> ·
  <a href="https://once.kousozo.tech/?lang=zh">官网</a> ·
  <a href="https://once.kousozo.tech/watch?lang=zh">在浏览器中观看</a> ·
  <a href="docs/INSTALL.md">安装指南</a> ·
  <a href="CONTRIBUTING.md">参与贡献</a>
</p>

## ONCE 是什么

- **电视主屏幕：** 玻璃质感磁贴、程序坞、启动台、控制中心、礼拜时间、天气、家庭档案（本人、访客、PIN 锁定的儿童档案）。无需 Root、无广告、无需账号。
- **电视直播：** 来自多个国家的免费公开频道、节目指南，以及会测试每个频道服务器并优先播放最佳线路的选源器。应用内支持 HLS、DASH 与 DRM（ClearKey、Widevine、PlayReady）。
- **手机即遥控器：** 完整遥控、向电视输入文字、手机看直播，并可通过 Wi-Fi 无需电脑把 ONCE 安装到电视。
- **电脑版：** 直播、录制（DVR）、家庭 IPTV 服务器（VLC/Kodi/TiviMate），以及电视遥控与投屏。
- **网页：** [once.kousozo.tech](https://once.kousozo.tech/?lang=zh)，内置可播放开放 HLS 频道的浏览器播放器。

## 截图

| 电视桌面（小米电视棒，v4.0.1） | 官网 |
|---|---|
| ![小米电视棒上的 ONCE Home](docs/screenshots/tv/01-home.jpg) | ![once.kousozo.tech](docs/screenshots/web/home.jpg) |
| **浏览器播放器** | **手机应用** |
| ![浏览器中的直播](docs/screenshots/web/watch.jpg) | ![手机上的 ONCE](docs/screenshots/mobile-v4/01-beranda.jpg) |

## 下载

| 设备 | 文件 |
|---|---|
| Android TV（通过手机安装，最简单） | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) → 打开 **ONCE** → **Setup** |
| Android TV（USB / ADB） | [`ONCE-Android-TV.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Android-TV.apk) |
| Android 手机 / 平板 | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) |
| Mac | [`ONCE-macos-arm64.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg) · [`ONCE-macos-intel.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg)（尚未公证：首次打开请右键 → **打开**） |
| Windows 10/11 | [`ONCE-windows.msi`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi) |
| Debian / Ubuntu | [`ONCE-linux-amd64.deb`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb) |
| LG webOS | [`ONCE-webOS.ipk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-webOS.ipk)（需要电脑与 LG 开发者模式，见 [webos/](webos/README.md)） |

自 v4.0.1 起，发布文件统一命名为 `ONCE-*`，并附带 SHA-256 校验（`SHA256SUMS`）。

## 隐私

应用只上报随机设备 ID、版本、平台、系统版本、设备型号、CPU 架构，以及应用内选择的国家和语言；不保存姓名、邮箱、定位或原始 IP 地址（仅保存最后一个 IP 的截断、未加盐 SHA-256；IPv4 地址仍可通过穷举还原）。管理后台的审计日志会保存管理员登录尝试的原始 IP 地址。
使用时长按天和平台汇总，不保留单台设备的历史。详见 [docs/ADMIN.md](docs/ADMIN.md)。

## 文档与贡献

[安装](docs/INSTALL.md) · [架构](docs/ARCHITECTURE.md) · [官网与管理后台](docs/ADMIN.md) · [翻译](docs/TRANSLATING.md) ·
[频道来源](docs/SOURCES.md) · [贡献指南](CONTRIBUTING.md) · [安全](SECURITY.md) · [更新日志](CHANGELOG.md)

欢迎任何人用中文、英文或印尼语提交 Issue 与 PR。

## 许可

[GPL-3.0](LICENSE) © Al-Ghani（[@fk0u](https://github.com/fk0u)）及贡献者。完整致谢见[英文 README](README.md#credits--license)。
