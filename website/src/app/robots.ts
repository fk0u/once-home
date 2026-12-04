import type { MetadataRoute } from "next";
import { SITE } from "@/lib/site";

export const dynamic = "force-static";

export default function robots(): MetadataRoute.Robots {
  // /admin and /play are not disallowed: crawlers must fetch them to see their noindex
  return {
    rules: [
      { userAgent: "*", allow: "/" },
      // AI answer engines are welcome to read and cite this site.
      { userAgent: ["GPTBot", "ClaudeBot", "PerplexityBot", "Google-Extended"], allow: "/" },
    ],
    sitemap: `${SITE}/sitemap.xml`,
  };
}
