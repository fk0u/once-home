<p align="right"><a href="README.md">Bahasa Indonesia</a> · <a href="README.en.md">English</a> · <a href="README.zh.md">中文</a> · <a href="README.ar.md">العربية</a> · <a href="README.hi.md">हिन्दी</a> · <a href="README.ko.md">한국어</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a> · <b>Español</b></p>

<p align="center"><img src="docs/readme/once-hero.gif" alt="ONCE: la cortinilla ensō y capturas reales en TV, móvil y navegador" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>Una pantalla de inicio tranquila para la TV y televisión gratis para toda la familia.</b><br>
  Código abierto. Sin anuncios, sin cuenta, sin root. Funciona bien en un TV stick Android de 1 GB.
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="Última versión" src="https://img.shields.io/github/v/release/fk0u/once-home?label=release&color=00B8D9"></a>
  <a href="https://github.com/fk0u/once-home/stargazers"><img alt="Estrellas" src="https://img.shields.io/github/stars/fk0u/once-home?style=flat&color=F5B301"></a>
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-blue"></a>
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>⬇️ Descargar</b></a> ·
  <a href="https://once.kousozo.tech">🌐 Sitio web</a> ·
  <a href="https://once.kousozo.tech/watch">▶️ Ver en el navegador</a> ·
  <a href="docs/README.md">📚 Documentación</a>
</p>

<p align="center"><sub>⭐ Si ONCE ayuda a tu familia, una estrella ayuda a que más gente lo encuentre.</sub></p>

---

## Por qué ONCE

Los launchers de fábrica están llenos de anuncios y confunden a los mayores de la casa. ONCE los sustituye por una
pantalla de inicio tranquila y ordenada, y hace que la TV por internet se sienta como la TV de siempre: ▲ ▼ cambia de
canal, la pantalla muestra lo que se emite ahora y no hay nada que aprender. Se desarrolla y prueba a diario en un
**Xiaomi Mi TV Stick (Android 9, 1 GB de RAM)**.

## Funciones

| | |
|---|---|
| 🏠 **Pantalla de inicio** | Tres estilos: **Modern** (mosaicos de cristal, dock, Launchpad, Centro de control), **Compact** (reloj grande, pósteres "Para ti", dock redondo), **Classic** (la TV arranca directamente en directo, banner de canal, barra de tareas). |
| 📺 **TV gratis en directo** | Canales públicos de muchos países, guía de programación (EPG) y un selector que prueba todas las fuentes y reproduce la mejor. HLS, DASH y DRM (ClearKey, Widevine, PlayReady). |
| 0️⃣ **Canal 000** | La emisión propia de ONCE: programas con horario y todas las TV ven el mismo segundo. |
| 🎵 **Music y Karkade** | Módulos integrados que aparecen atenuados en el dock hasta instalarlos; pulsa OK y ONCE los descarga e instala. |
| 👨‍👩‍👧 **Perfiles familiares** | Yo, Invitado y un perfil Infantil con PIN y apps y canales permitidos. |
| 🕌 **Recordatorios de culto** | Horarios de oración para el islam; oración diaria y misa/culto dominical para cristianos y católicos; recordatorios budistas e hindúes; o ninguno. |
| 📱 **El móvil como mando** | Mando completo, escribir en la TV, ver la TV en el móvil e instalar ONCE en la TV por Wi-Fi sin ordenador. |
| 🖥️ **Apps de escritorio** | TV en directo, grabación (DVR), servidor IPTV doméstico para VLC/Kodi/TiviMate y mando con duplicación de pantalla. |
| 🌐 **En el navegador** | [once.kousozo.tech/watch](https://once.kousozo.tech/watch) reproduce canales HLS abiertos sin instalar nada. |
| 🪶 **Modo ligero** | Menos animaciones y efectos para TV y boxes lentos. |
| 🌍 **16 idiomas** | Bahasa Indonesia, English, 中文, العربية, हिन्दी, 한국어, 日本語, Русский, Español, Bahasa Melayu, ไทย, Tiếng Việt, Français, Português, Deutsch, Türkçe. |
| 🛡️ **Actualizaciones seguras** | Los APK publicados incluyen sumas SHA-256. El administrador puede bloquear versiones antiguas. |

## Capturas

Todas son capturas reales de dispositivos y sitios en funcionamiento, no maquetas.

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/tv/01-home.jpg" alt="ONCE en un Mi TV Stick"><br><sub>📺 Inicio en la TV · Mi TV Stick</sub></td>
    <td width="50%"><img src="docs/screenshots/web/watch.jpg" alt="TV en el navegador"><br><sub>🌐 Reproductor web · /watch</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/mobile-v4/04-tv-live.jpg" alt="TV en el móvil"><br><sub>📱 TV en directo en el móvil</sub></td>
    <td><img src="docs/screenshots/v3/mitv-live-guide-v34.png" alt="Guía en la TV"><br><sub>📺 Guía de programación en la TV</sub></td>
  </tr>
</table>

## Instalación en 3 minutos

> **Elige tu dispositivo** y abre sus pasos. Todo viene de la [última versión](https://github.com/fk0u/once-home/releases/latest).

<details open>
<summary><b>① Android TV o TV box, desde el móvil (recomendado) · ~3 min</b></summary>

<br>

**Necesitas:** un móvil Android en la misma Wi-Fi que la TV.

| Paso | En la TV 📺 | En el móvil 📱 |
|---|---|---|
| 1 | Abre **Settings → Device Preferences → About** y pulsa **Build** 7 veces hasta ver "You are now a developer". | |
| 2 | En **Developer options**, activa **USB debugging** (y **Network debugging** si existe). | |
| 3 | | Descarga e instala [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk). Permite "instalar apps desconocidas". |
| 4 | | Abre **ONCE → Install** y elige tu TV. |
| 5 | Aparece **"Allow USB debugging?"** → marca **Always allow** → **OK**. | |
| 6 | | Espera a que termine. ONCE Home queda instalado como pantalla de inicio. |
| 7 | Pulsa **Home** en el mando. ¡Bienvenido a ONCE! 🎉 | |
</details>

<details>
<summary><b>② Android TV, desde un ordenador (ADB) · ~5 min</b></summary>

<br>

Activa **USB debugging** en la TV, instala [platform-tools](https://developer.android.com/tools/releases/platform-tools) y ejecuta:

```bash
adb connect 192.168.1.20:5555        # la IP de tu TV; acepta el aviso en la TV
adb install -r ONCE-Android-TV.apk
```

Luego pulsa **Home** y elige **ONCE** → **Always**.
</details>

<details>
<summary><b>③ Móvil o tablet Android · ~1 min</b></summary>

<br>

Descarga [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk), permite apps desconocidas e instala. Pestaña **Live** para ver TV, **Remote** para controlar la TV.
</details>

<details>
<summary><b>④ Mac, Windows o Linux · ~2 min</b></summary>

<br>

| Sistema | Archivo | Cómo |
|---|---|---|
| Mac Apple Silicon | [`ONCE-macos-arm64.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg) | Arrastra ONCE a Aplicaciones. Primera vez: clic derecho → **Abrir**. |
| Mac Intel | [`ONCE-macos-intel.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg) | Igual. |
| Windows 10/11 | [`ONCE-windows.msi`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi) | Ejecuta el instalador. SmartScreen: **Más información → Ejecutar de todas formas**. |
| Debian/Ubuntu | [`ONCE-linux-amd64.deb`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb) | `sudo apt install ./ONCE-linux-amd64.deb` |
</details>

<details>
<summary><b>⑤ LG webOS · ⑥ Solo navegador</b></summary>

<br>

- **webOS:** activa el modo desarrollador de LG e instala [`ONCE-webOS.ipk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-webOS.ipk) con `ares-install` ([guía](webos/README.md)).
- **Navegador:** abre [once.kousozo.tech/watch](https://once.kousozo.tech/watch). ▲ ▼ cambia de canal, **F** pantalla completa, **M** silencio.
</details>

## Tu primer día con ONCE

1. **Configuración inicial:** idioma, país, ciudad y religión para los recordatorios (o ninguna).
2. **Estilo de inicio:** Ajustes → Apariencia → Modern, Compact o Classic.
3. **Ver la TV:** pulsa **OK** en **Live TV**. ▲ ▼ cambia de canal; ◀ ▶ abre la lista y la guía.
4. **Centro de control:** pulsa **Menu** para Wi-Fi, volumen, temporizador, horarios de culto y ajustes.
5. **Vincular el móvil:** Centro de control → **Phone** y escanea el QR con la app ONCE.

## Canal 000

El canal 000 es la emisión propia de ONCE: cada TV (4.0.3+) se une en el mismo segundo. Sin programa, emite la intro de ONCE.

```bash
curl -s https://once.kousozo.tech/api/public/channel000
```

## Problemas frecuentes

- **El móvil no encuentra la TV:** misma Wi-Fi y **USB debugging** activado; o escribe la IP a mano.
- **Un canal no se reproduce:** espera; ONCE pasa solo a una fuente de respaldo.
- **Home abre el launcher antiguo:** Ajustes de la TV → Apps → Default apps → Home app → **ONCE**.
- **La TV va lenta:** activa el **Modo ligero** en Ajustes → Apariencia.

## Compilar desde el código

```bash
git clone https://github.com/fk0u/once-home.git && cd once-home
./gradlew -PpublicBuild :launcher:assembleDebug    # app de TV (JDK 17 + Android SDK 36)
./gradlew -PpublicBuild :companion:assembleDebug   # app móvil
./gradlew :desktop:run                             # app de escritorio
```

Arquitectura: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) · Contribuir: [CONTRIBUTING.md](CONTRIBUTING.md).

## Privacidad y licencia

Las apps solo envían un ID aleatorio, versión, plataforma, versión del sistema, modelo, arquitectura de CPU y el país e
idioma elegidos; nunca nombres, correos, ubicación, historial ni IP. Código bajo [GNU GPL-3.0](LICENSE) © Al-Ghani
([@fk0u](https://github.com/fk0u)) y colaboradores. ONCE no aloja streams. Créditos completos en el [README en inglés](README.en.md#license-and-credits).
