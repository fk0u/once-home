// webos/app/js/lib.js, copied to tv-lineup.js by scripts/copy-assets.mjs.
type Raw = { name: string; url: string; group?: string };
type Entry = { key: string; name: string; cat: string; logos: string[]; streams: string[] };
declare const lineup: {
  CATS: string[];
  parseM3u(text: string): Raw[];
  isFree(c: Raw): boolean;
  isOfficial(url: string): boolean;
  officialChannels(): Raw[];
  cleanName(name: string): string;
  arrange(channels: Raw[]): Entry[];
};
export default lineup;
