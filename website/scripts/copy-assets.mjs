// Copies the screenshots, hero art and logo from docs/ into public/assets (git-ignored), so the README and the site
// share one copy of every image.
import { cpSync, mkdirSync, existsSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const site = join(dirname(fileURLToPath(import.meta.url)), "..");
const docs = join(site, "..", "docs");
const out = join(site, "public", "assets");
mkdirSync(join(out, "shots"), { recursive: true });
for (const dir of ["tv", "phone", "desktop", "web", "v2", "mobile-v4", "v3"]) {
  const src = join(docs, "screenshots", dir);
  if (existsSync(src)) cpSync(src, join(out, "shots", dir), { recursive: true });
}
for (const f of ["readme/hero.svg", "brand/logo-mark.svg", "brand/app-icon-1024.png"]) {
  cpSync(join(docs, f), join(out, f.split("/").pop()));
}
console.log("public/assets ready");
