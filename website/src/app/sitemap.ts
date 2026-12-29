import type { MetadataRoute } from "next";
import { SITE } from "@/lib/site";

export const dynamic = "force-static";

const LANGS = { en: "en", id: "id", "zh-Hans": "zh", ar: "ar" } as const;

export default function sitemap(): MetadataRoute.Sitemap {
  const languages = Object.fromEntries(Object.entries(LANGS).map(([hreflang, l]) => [hreflang, `${SITE}/?lang=${l}`]));
  const home = { changeFrequency: "weekly" as const, alternates: { languages: { ...languages, "x-default": `${SITE}/` } } };
  return [
    { url: `${SITE}/`, priority: 1, ...home },
    { url: `${SITE}/try`, changeFrequency: "monthly" },
    { url: `${SITE}/engine`, changeFrequency: "monthly" },
    { url: `${SITE}/watch`, changeFrequency: "daily" },
    { url: `${SITE}/install`, changeFrequency: "monthly" },
    { url: `${SITE}/stats`, changeFrequency: "daily" },
    { url: `${SITE}/help`, changeFrequency: "weekly" },
    { url: `${SITE}/roadmap`, changeFrequency: "monthly" },
    { url: `${SITE}/about`, changeFrequency: "yearly" },
    { url: `${SITE}/privacy`, changeFrequency: "yearly" },
    { url: `${SITE}/terms`, changeFrequency: "yearly" },
  ];
}
