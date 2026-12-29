// Copies the screenshots, hero art and logo from docs/ into public/assets (git-ignored), so the README and the site
// share one copy of every image.
import { cpSync, mkdirSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const site = join(dirname(fileURLToPath(import.meta.url)), "..");
const docs = join(site, "..", "docs");
const out = join(site, "public", "assets");
mkdirSync(join(out, "shots"), { recursive: true });
// a missing folder fails the build instead of shipping broken images
for (const dir of ["tv", "web", "mobile-v4", "v3", "v4"]) {
  cpSync(join(docs, "screenshots", dir), join(out, "shots", dir), { recursive: true });
}
for (const f of ["readme/hero.svg", "readme/install-tutorial.mp4", "readme/tutorial-tv.mp4", "readme/tutorial-stb.mp4", "readme/tutorial-phone.mp4", "readme/tutorial-desktop.mp4", "brand/logo-mark.svg", "brand/app-icon-1024.png"]) {
  cpSync(join(docs, f), join(out, f.split("/").pop()));
}
// /watch lists the channels by the apps' own rules: the LG app's library, copied so there is one set of rules
cpSync(join(site, "..", "webos", "app", "js", "lib.js"), join(site, "src", "lib", "tv-lineup.js"));
console.log("public/assets ready");
