"use client";
import type { ReactNode } from "react";
import "./editorial.css";
import { LangProvider, useT } from "./lang";
import { Page, SectionHead, Hero } from "./parts";
import { latestDownload, RELEASES, REPO } from "@/lib/site";

type L = { id: ReactNode; en: ReactNode };
type QA = { q: L; a: L };

const DEVICES: QA[] = [
  { q: { id: "Perangkat apa saja yang bisa?", en: "Which devices work?" },
    a: { id: <>Semua TV, TV box, TV stick dan proyektor yang memakai <b>Android TV</b> atau <b>Google TV</b>: Xiaomi Mi Box / Mi TV Stick, TCL, Changhong, Coocaa Android, STB Mola, STB IndiHome yang sudah Android, proyektor Android, dan stick merek Cina. Juga ada versi HP/tablet Android, macOS, Windows, Linux dan LG webOS.{" "}<a href={`https://github.com/${REPO}/blob/main/docs/DEVICES.md`}>Daftar lengkapnya ada di sini</a>.</>,
         en: <>Any TV, box, stick or projector running <b>Android TV</b> or <b>Google TV</b>: Xiaomi Mi Box / Mi TV Stick, TCL, Changhong, Coocaa Android, Mola, Android-based IndiHome boxes, Android projectors and no-name sticks. There are also Android phone/tablet, macOS, Windows, Linux and LG webOS builds.{" "}<a href={`https://github.com/${REPO}/blob/main/docs/DEVICES.md`}>See the full list</a>.</> } },
  { q: { id: "Minimal Android berapa? RAM berapa?", en: "Minimum Android version and RAM?" },
    a: { id: <><b>Android 9 ke atas dengan RAM 1–2 GB</b> disarankan supaya stabil. Pemasangan lewat HP butuh TV <b>Android 8+</b>. TV/STB <b>Android 6–7</b> (mis. HG680P) tetap bisa, tapi APK-nya dipasang langsung di TV (flashdisk atau adb), bukan lewat HP. RAM 512 MB otomatis memakai Mode Ringan.</>,
         en: <><b>Android 9+ with 1–2 GB RAM</b> is recommended. Installing from the phone needs <b>Android 8+</b> on the TV. <b>Android 6–7</b> boxes (e.g. HG680P) still work, but install the APK on the TV directly (USB stick or adb). 512 MB boxes switch to Lite mode automatically.</> } },
  { q: { id: "Yang belum didukung?", en: "What isn't supported yet?" },
    a: { id: <>TV yang <b>bukan Android</b>: Hisense VIDAA, Coocaa Coolita/Cocoalite, dan STB yang dikunci dari pemasangan aplikasi luar (mis. Luby). Versi <b>Samsung Tizen sedang dalam pengembangan</b>. Untuk LG, pakai versi webOS.</>,
         en: <>TVs that <b>aren’t Android</b>: Hisense VIDAA, Coocaa Coolita, and boxes locked against outside apps (e.g. Luby). <b>Samsung Tizen is under development</b>. For LG, use the webOS build.</> } },
  { q: { id: "Bisa nonton TV tanpa antena?", en: "Can I watch TV without an antenna?" },
    a: { id: "Bisa. Saluran TV Indonesia diputar lewat internet, jadi cukup Wi-Fi. Tidak perlu antena atau parabola.", en: "Yes. Channels stream over the internet, so Wi-Fi is enough. No antenna or dish needed." } },
  { q: { id: "Remote Google TV di HP masih bisa dipakai?", en: "Does the Google TV phone remote still work?" },
    a: { id: "Bisa. Aplikasi ONCE di HP juga bisa jadi remote setelah dipasangkan.", en: "Yes. The ONCE phone app also works as a remote once paired." } },
];

const GET: QA[] = [
  { q: { id: "Di mana link unduhnya?", en: "Where do I download it?" },
    a: { id: <>Di halaman <a href="/install#unduh">Pasang</a>, atau langsung di <a href={RELEASES + "/latest"}>GitHub Releases</a>. Tidak perlu paham GitHub: cukup klik nama file <code>.apk</code>. Unduh hanya dari dua tempat ini.</>,
         en: <>On the <a href="/install#unduh">Install</a> page, or straight from <a href={RELEASES + "/latest"}>GitHub Releases</a>. No GitHub knowledge needed: just click the <code>.apk</code>. Only download from these two places.</> } },
  { q: { id: "ONCE Home atau ONCE Live, bedanya apa?", en: "ONCE Home or ONCE Live?" },
    a: { id: <><b>ONCE Home</b> mengganti layar utama TV (launcher) dan sudah termasuk Live TV. <b>ONCE Live</b> hanya aplikasi Live TV biasa, layar utama TV tidak diubah. Ragu? Mulai dari <a href={latestDownload("tvLive")}>ONCE Live</a>, karena paling aman.</>,
         en: <><b>ONCE Home</b> replaces the TV’s home screen and includes Live TV. <b>ONCE Live</b> is just a Live TV app, your home screen stays. Unsure? Start with <a href={latestDownload("tvLive")}>ONCE Live</a>, it’s the safest.</> } },
  { q: { id: "Ada tutorial pasangnya?", en: "Is there an install tutorial?" },
    a: { id: <>Ada, video dan langkah demi langkah di halaman <a href="/install">Pasang</a>.</>, en: <>Yes, a video and step-by-step guide on the <a href="/install">Install</a> page.</> } },
  { q: { id: "Gratis? Ada iklan atau akun?", en: "Is it free? Ads or accounts?" },
    a: { id: "Gratis, open source, tanpa iklan dan tanpa akun.", en: "Free, open source, no ads, no account." } },
  { q: { id: "Bedanya dengan CleanTV?", en: "How is it different from CleanTV?" },
    a: { id: "ONCE bukan hanya launcher: sudah ada Live TV Indonesia, jadwal acara, remote di HP, dan bisa dipulihkan ke bawaan kapan saja.", en: "ONCE is more than a launcher: Indonesian Live TV, a programme guide, a phone remote, and you can restore stock any time." } },
];

const FIX: QA[] = [
  { q: { id: "Play Protect: “App blocked to protect your device”", en: "Play Protect: “App blocked to protect your device”" },
    a: { id: <>Wajar untuk aplikasi di luar Play Store. Pilih <b>Detail lainnya → Tetap instal</b>. Kalau tombolnya tidak ada: Play Store → foto profil → Play Protect → ⚙️ → matikan pemindaian, pasang ONCE, lalu <b>nyalakan lagi</b>. <a href="/install#play-protect">Detail</a>.</>,
         en: <>Normal for apps outside the Play Store. Choose <b>More details → Install anyway</b>. No button? Play Store → profile photo → Play Protect → ⚙️ → turn scanning off, install ONCE, then <b>turn it back on</b>. <a href="/install#play-protect">Details</a>.</> } },
  { q: { id: "Layar hitam setelah pasang lewat HP (Google TV, mis. Xiaomi TV Box S Gen 3, TCL)", en: "Black screen after installing from the phone (Google TV, e.g. Xiaomi TV Box S Gen 3, TCL)" },
    a: { id: <>Launcher bawaan TV dimatikan, tetapi ONCE tidak bisa tampil. Diperbaiki di <b>v4.1</b>: launcher bawaan langsung dinyalakan lagi, juga kalau HP terputus di tengah pemasangan. Kalau layar sudah hitam, ikuti langkah di bawah, dan <b>jangan hapus ONCE dulu</b> sebelum launcher bawaan menyala lagi.</>,
         en: <>The TV’s own launcher was switched off, but ONCE could not show. Fixed in <b>v4.1</b>: the TV’s launcher is switched back on at once, also when the phone loses the connection halfway. If the screen is black already, follow the steps below, and <b>don’t uninstall ONCE</b> before the TV’s own launcher is back on.</> } },
  { q: { id: "Tombol Home macet / launcher bawaan tidak muncul lagi", en: "Home button hangs / stock launcher won’t come back" },
    a: { id: <ol>
        <li><b>Lewat HP:</b> buka aplikasi ONCE → tab Pasang → pilih TV → <b>Pulihkan TV ke bawaan</b>.</li>
        <li><b>Lewat TV:</b> buka Setelan (tekan mic dan ucapkan “open settings”) → Aplikasi → <b>Aplikasi yang dinonaktifkan</b> (Disabled apps) → aktifkan semuanya, terutama <i>Google TV Home</i> / <i>Android TV Home</i>. Tekan Home.</li>
        <li><b>Lewat komputer:</b> <code>adb shell pm enable com.google.android.apps.tv.launcherx</code> dan <code>adb shell pm enable com.google.android.tvlauncher</code>.</li>
        <li>Factory reset hanya jika semua di atas gagal.</li>
      </ol>,
         en: <ol>
        <li><b>From the phone:</b> ONCE app → Install tab → pick the TV → <b>Restore the TV to stock</b>.</li>
        <li><b>On the TV:</b> open Settings (press the mic, say “open settings”) → Apps → <b>Disabled apps</b> → enable them all, especially <i>Google TV Home</i> / <i>Android TV Home</i>. Press Home.</li>
        <li><b>From a computer:</b> <code>adb shell pm enable com.google.android.apps.tv.launcherx</code> and <code>adb shell pm enable com.google.android.tvlauncher</code>.</li>
        <li>Factory reset only if all of the above fail.</li>
      </ol> } },
  { q: { id: "Menghapus ONCE tidak mengembalikan tampilan lama", en: "Uninstalling ONCE doesn’t bring the old home back" },
    a: { id: "Saat dipasang lewat HP, launcher bawaan dinonaktifkan (bukan dihapus), jadi perlu diaktifkan lagi. Gunakan Pulihkan TV ke bawaan atau aktifkan dari Aplikasi yang dinonaktifkan seperti di atas. Sejak v4.0.6 tombol Pulihkan selalu tersedia.", en: "Installing from the phone disables (doesn’t delete) the stock launcher, so it has to be enabled again. Use Restore or Disabled apps as above. Since v4.0.6 Restore is always available." } },
  { q: { id: "Tampilan ONCE tidak muncul setelah dipasang langsung di TV", en: "ONCE doesn’t show after installing directly on the TV" },
    a: { id: <>Google TV tidak mengizinkan launcher lain jadi bawaan tanpa bantuan. Pasang lewat HP (<a href="/install">panduan</a>) supaya ONCE dijadikan layar utama, atau pakai ONCE Live saja.</>, en: <>Google TV won’t let another launcher become default on its own. Install from the phone (<a href="/install">guide</a>) so ONCE is set as home, or just use ONCE Live.</> } },
  { q: { id: "HP tidak menemukan TV", en: "The phone can’t find the TV" },
    a: { id: "HP dan TV harus di Wi-Fi yang sama, dan USB debugging di TV menyala. Bisa juga ketik alamat IP TV (Setelan → Jaringan) di tab Pasang.", en: "Phone and TV must share the Wi-Fi with USB debugging on. You can also type the TV’s IP (Settings → Network) in the Install tab." } },
  { q: { id: "Saluran error atau tidak bisa diputar", en: "A channel errors or won’t play" },
    a: { id: <>Sumber siaran kadang mati sementara. Pilih sumber lain di saluran itu, atau cek status di <a href="/stats">Statistik</a>.</>, en: <>Stream sources sometimes go down. Try another source for that channel, or check <a href="/stats">Stats</a>.</> } },
];

const MORE: QA[] = [
  { q: { id: "Orang tua bingung harus pilih profil dulu", en: "Parents get confused by the profile picker" },
    a: { id: <>Masukan diterima: langsung masuk ke mode TV tanpa memilih profil masuk <a href="/roadmap">rencana</a> update berikutnya.</>, en: <>Noted: going straight to TV mode without a profile picker is on the <a href="/roadmap">roadmap</a> for the next update.</> } },
  { q: { id: "Masih ada masalah?", en: "Still stuck?" },
    a: { id: <>Di aplikasi HP, tab Pasang → <b>Kirim log TV ke tim ONCE</b> (v4.0.6+). Atau <a href={`https://github.com/${REPO}/issues/new/choose`}>buka issue di GitHub</a> dengan merek, model dan versi Android TV-mu.</>,
         en: <>In the phone app, Install tab → <b>Send TV log to the ONCE team</b> (v4.0.6+). Or <a href={`https://github.com/${REPO}/issues/new/choose`}>open a GitHub issue</a> with your TV’s brand, model and Android version.</> } },
];

function List({ items }: { items: QA[] }) {
  const t = useT();
  return <div className="ed-faq reveal">{items.map((x, i) => <details key={i}><summary>{t(x.q)}</summary><div>{t(x.a)}</div></details>)}</div>;
}

function Body() {
  const t = useT();
  return (
    <>
      <Hero issue={<><span>{t({ id: "Bantuan", en: "Help" })}</span><span>FAQ</span></>} title={t({ id: <>Pertanyaan yang <em>paling sering</em>.</>, en: <>The questions people <em>ask most</em>.</> })}>{t({ id: <>Dikumpulkan dari ratusan komentar pengguna. Layar hitam di Google TV? Langsung ke <a href="#masalah">Kalau ada yang macet</a>.</>, en: <>Collected from hundreds of user comments. Black screen on Google TV? Jump to <a href="#masalah">When something gets stuck</a>.</> })}</Hero>
      <section className="ed-section ed-wrap"><SectionHead n="01" kicker={t({ id: "Perangkat", en: "Devices" })} title={t({ id: <>Bisa di TV-ku <em>nggak</em>?</>, en: <>Will it run on <em>my TV</em>?</> })} /><List items={DEVICES} /></section>
      <section className="ed-section ed-wrap"><SectionHead n="02" kicker={t({ id: "Unduh", en: "Download" })} title={t({ id: <>Cara <em>dapetinnya</em>.</>, en: <>How to <em>get it</em>.</> })} /><List items={GET} /></section>
      <section className="ed-section ed-wrap" id="masalah"><SectionHead n="03" kicker={t({ id: "Masalah umum", en: "Troubleshooting" })} title={t({ id: <>Kalau ada yang <em>macet</em>.</>, en: <>When something <em>gets stuck</em>.</> })} /><List items={FIX} /></section>
      <section className="ed-section ed-wrap"><SectionHead n="04" kicker={t({ id: "Lainnya", en: "More" })} title={t({ id: <>Masukan &amp; <em>bantuan</em>.</>, en: <>Feedback &amp; <em>help</em>.</> })} /><List items={MORE} /></section>
    </>
  );
}

export default function Help() {
  return <LangProvider><Page current="/help"><Body /></Page></LangProvider>;
}
