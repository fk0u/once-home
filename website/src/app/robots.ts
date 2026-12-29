import type { MetadataRoute } from "next";
import { SITE } from "@/lib/site";

export const dynamic = "force-static";

export default function robots(): MetadataRoute.Robots {
  // /admin is not disallowed: crawlers must fetch it to see its noindex
  return {
    rules: [
      { userAgent: "*", allow: "/" },
      // AI answer engines are welcome to read and cite this site.
      { userAgent: ["GPTBot", "ClaudeBot", "PerplexityBot", "Google-Extended"], allow: "/" },
    ],
    sitemap: `${SITE}/sitemap.xml`,
  };
}
