export const SITE = "https://once.kousozo.tech";
export const REPO = "fk0u/once-home";
export const RELEASES = `https://github.com/${REPO}/releases`;

/** Release assets, by what they are. From v4.0.1 they are named ONCE-*; older releases used other names, still
 *  matched so the buttons work whichever release is the latest. */
export const ASSETS = {
  tv: { name: "ONCE-Android-TV.apk", legacy: ["TahoeTV-Android-TV.apk", "TahoeTV-App-for-TV-and-Phone.apk", "tahoe-launcher.apk"], role: "Android TV Only · ONCE Home (Smart TV / TV Stick)" },
  phone: { name: "ONCE-Phone-and-Tablet.apk", legacy: ["TahoeTV-Phone-and-Tablet.apk", "TahoeTV-Phone-Remote-and-Setup.apk", "tahoe-tv.apk"], role: "Android Phone & Tablet · ONCE (Watch + Remote + TV Setup)" },
  tvLive: { name: "ONCE-Live-Android-TV.apk", legacy: ["TahoeTV-Android-TV-Standalone.apk"], role: "Android TV · live TV app only (standalone)" },
  tvCast: { name: "ONCE-Cast-Android-TV.apk", legacy: [], role: "Android TV · cast receiver only" },
  macArm: { name: "ONCE-macos-arm64.dmg", legacy: ["TahoeTV-macos-arm64.dmg"], role: "macOS Apple Silicon" },
  macIntel: { name: "ONCE-macos-intel.dmg", legacy: ["TahoeTV-macos-intel.dmg"], role: "macOS Intel" },
  windows: { name: "ONCE-windows.msi", legacy: ["TahoeTV-windows.msi"], role: "Windows 10 / 11 (64-bit)" },
  linux: { name: "ONCE-linux-amd64.deb", legacy: ["TahoeTV-linux-amd64.deb"], role: "Debian / Ubuntu Linux (amd64)" },
  webos: { name: "ONCE-webOS.ipk", legacy: ["TahoeTV-webOS.ipk"], role: "LG webOS TV" },
} as const;
export type AssetKey = keyof typeof ASSETS;

/** Which product a release file is, by name (current or legacy), or undefined. */
export function assetKind(fileName: string): AssetKey | undefined {
  for (const [k, a] of Object.entries(ASSETS) as [AssetKey, (typeof ASSETS)[AssetKey]][]) {
    if (a.name === fileName || (a.legacy as readonly string[]).includes(fileName)) return k;
  }
  return undefined;
}

export const latestDownload = (k: AssetKey) => `${RELEASES}/latest/download/${ASSETS[k].name}`;

export const jsonLd = {
  "@context": "https://schema.org",
  "@graph": [
    { "@type": "Organization", "@id": `${SITE}/#org`, name: "ONCE", alternateName: ["One Calm Experience"], url: `${SITE}/`, logo: `${SITE}/assets/app-icon-1024.png`, sameAs: [`https://github.com/${REPO}`, "https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n"] },
    { "@type": "SoftwareApplication", name: "ONCE", alternateName: ["ONCE Home", "One Calm Experience"], description: "Free, open-source home screen launcher and live TV player for Android TV, Android phones, macOS, Windows and Linux. No ads, no account required, runs on 1 GB RAM TV sticks.", applicationCategory: "MultimediaApplication", applicationSubCategory: "TV launcher", operatingSystem: "Android TV 6.0+, Android, macOS, Windows, Linux", url: `${SITE}/`, downloadUrl: `${RELEASES}/latest`, license: "https://www.gnu.org/licenses/gpl-3.0.html", isAccessibleForFree: true, inLanguage: ["en", "id", "zh-Hans", "ar"], offers: { "@type": "Offer", price: "0", priceCurrency: "USD" }, publisher: { "@id": `${SITE}/#org` } },
    { "@type": "FAQPage", mainEntity: [
      { "@type": "Question", name: "What is ONCE?", acceptedAnswer: { "@type": "Answer", text: "ONCE (One Calm Experience) is a free, open-source Android TV home screen launcher and live TV app, with companion apps for Android phones, macOS, Windows and Linux. It has no ads and needs no account." } },
      { "@type": "Question", name: "Which TVs work with ONCE?", acceptedAnswer: { "@type": "Answer", text: "Android TV and Google TV 8.0 or newer, including low-cost sticks such as the Xiaomi Mi TV Stick with 1 GB RAM." } },
      { "@type": "Question", name: "Do I need root to install ONCE?", acceptedAnswer: { "@type": "Answer", text: "No. The phone app installs ONCE on the TV over Wi-Fi using Android TV's debugging option, or you can install the APK via USB or a downloader app." } },
      { "@type": "Question", name: "Is ONCE private?", acceptedAnswer: { "@type": "Answer", text: "Yes. It counts devices with an anonymous random ID only; no personal data, email or login is needed to watch TV. The code is GPL-3.0 licensed on GitHub." } },
    ] },
  ],
};
