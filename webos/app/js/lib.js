/* ONCE for webOS: playlist parsing and channel rules, the same ones as :core (M3u, LocalTv, Sources.free, FilmLibrary).
 * Plain ES5 so older webOS browsers run it; also loadable from Node for the tests. */
(function (root) {
  'use strict';

  var CATS = ['national', 'sports', 'movies', 'entertainment', 'news', 'kids', 'documentary', 'music', 'lifestyle',
    'religious', 'tvri', 'local', 'other'];

  // ---------------------------------------------------------------- parsing

  function unquote(v) { return String(v).trim().replace(/^["']|["']$/g, '').trim(); }

  function headerKey(k) {
    k = String(k).trim().toLowerCase();
    if (/^(http-)?refer?rer$/.test(k)) return 'referer';
    if (/^(http-)?user-agent$/.test(k)) return 'ua';
    return null;
  }

  function utf8(binary) {
    try { return decodeURIComponent(escape(binary)); } catch (e) { return binary; }
  }

  /** OTT servers send base64 fields; anything that doesn't decode to readable text is taken as it is. */
  function b64(v) {
    if (!v) return '';
    var s = String(v).trim();
    if (!/^[A-Za-z0-9+\/_-]+={0,2}$/.test(s)) return s;
    try {
      var t = s.replace(/-/g, '+').replace(/_/g, '/');
      while (t.length % 4) t += '=';
      var out = utf8(root.atob ? root.atob(t) : Buffer.from(t, 'base64').toString('binary')).trim();
      return out && !/[\u0000-\u0008\u000e-\u001f�]/.test(out) ? out : s;
    } catch (e) { return s; }
  }

  function parseOttJson(text) {
    var out = [], j, cats = {}, k, i;
    try { j = JSON.parse(text); } catch (e) { return out; }
    for (k in (j.categories || {})) if (j.categories[k] && j.categories[k].name) cats[k] = b64(j.categories[k].name);
    var list = j.channels || [];
    for (i = 0; i < list.length; i++) {
      var c = list[i], name = b64(c.name), url = b64(c.url);
      if (!name || !/^https?:\/\//i.test(url)) continue;
      var cat = b64(c.category);
      out.push({ name: name.replace(/\s*\(\d+[pi]\)/g, ''), url: url, logo: b64(c.icon) || null,
        group: cats[cat] || cats[c.category] || cat || null, referer: b64(c.referrer || c.referer) || null,
        ua: b64(c.user_agent) || null, drm: false });
    }
    return out;
  }

  function parseM3u(text) {
    var t = String(text || '').replace(/^﻿/, '');
    if (/^\s*\{/.test(t) && t.indexOf('"channels"') >= 0) return parseOttJson(t);
    var lines = t.split(/\r?\n/), out = [], seen = {}, info = null, head = {}, drm = false, group = null;
    function reset() { info = null; head = {}; drm = false; group = null; }
    function keyValues(raw) {
      raw.split(/[&|]/).forEach(function (kv) {
        var at = kv.indexOf('=');
        if (at < 0) return;
        var k = kv.slice(0, at), v = unquote(kv.slice(at + 1)), h = headerKey(k);
        if (h && v) head[h] = v;
        else if (k.trim().toLowerCase() === 'license_key' && v) drm = true;
      });
    }
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i].trim();
      if (line.indexOf('#EXTINF') === 0) { if (info !== null) reset(); info = line; }
      else if (line.indexOf('#EXTVLCOPT:') === 0) {
        var o = line.slice(11), at = o.indexOf('=');
        if (at > 0 && headerKey(o.slice(0, at))) head[headerKey(o.slice(0, at))] = unquote(o.slice(at + 1));
      } else if (line.indexOf('#KODIPROP:') === 0) {
        if (/license_key=\s*\S/i.test(line)) drm = true;
        if (/stream_headers=/i.test(line)) keyValues(line.slice(line.indexOf('=') + 1));
      } else if (line.indexOf('#EXTGRP:') === 0) group = line.slice(8).trim() || null;
      else if (!line || line.charAt(0) === '#') continue;
      else if (info !== null) {
        var comma = info.lastIndexOf(','), meta = comma >= 0 ? info.slice(0, comma) : info, attrs = {}, m;
        var re = /([\w-]+)="([^"]*)"/g;
        while ((m = re.exec(meta))) attrs[m[1].toLowerCase()] = m[2];
        var url = line.split('|')[0].trim();
        if (line.indexOf('|') >= 0) keyValues(line.slice(line.indexOf('|') + 1));
        var name = (comma >= 0 ? info.slice(comma + 1).trim() : '') || attrs['tvg-name'] || url;
        var grp = attrs['group-title'] || group;
        if (/^https?:\/\//i.test(url) && !seen[url]) {
          seen[url] = 1;
          out.push({ name: name.replace(/\s*\(\d+[pi]\)/g, ''), url: url, logo: attrs['tvg-logo'] || null,
            group: grp ? grp.split(';')[0] : null,
            referer: head.referer || attrs['http-referrer'] || attrs['http-referer'] || null,
            ua: head.ua || attrs['http-user-agent'] || null, id: attrs['tvg-id'] || null, drm: drm });
        }
        reset();
      } else reset();
    }
    return out;
  }

  // ---------------------------------------------------------------- names

  var PRIORITY = ['trans tv', 'trans7', 'rcti', 'mnctv', 'gtv', 'sctv', 'antv', 'indosiar', 'tvone', 'btv', 'rtv',
    'cnn indonesia', 'cnbc indonesia'];
  var NATIONAL = PRIORITY.concat(['tvri', 'inews', 'metro tv', 'kompas tv', 'net', 'moji', 'mdtv', 'nusantara tv',
    'garuda tv', 'beritasatu', 'jak tv', 'tvri sport', 'tvri world']);
  var ALIAS = { 'tvri nasional': 'TVRI', 'tvri world': 'TVRI World', 'tvri sport': 'TVRI Sport', 'tv one': 'tvOne',
    'mdtv net': 'MDTV', 'rajawali tv': 'RTV', 'mnc tv': 'MNCTV', 'global tv': 'GTV', 'transtv': 'Trans TV', 'trans 7': 'Trans7',
    'trans 7 tv': 'Trans7', 'kompastv': 'Kompas TV', 'metrotv': 'Metro TV', 'moji tv': 'Moji', 'berita satu': 'BeritaSatu',
    'cnn indonesia': 'CNN Indonesia', 'tvone': 'tvOne', 'sctv': 'SCTV', 'rcti': 'RCTI', 'antv': 'ANTV', 'gtv': 'GTV',
    'inews': 'iNews', 'indosiar': 'Indosiar' };
  var TVRI_ID = { 'east java': 'Jawa Timur', 'central java': 'Jawa Tengah', 'west java': 'Jawa Barat',
    'east kalimantan': 'Kalimantan Timur', 'west kalimantan': 'Kalimantan Barat', 'south kalimantan': 'Kalimantan Selatan',
    'central kalimantan': 'Kalimantan Tengah', 'north sulawesi': 'Sulawesi Utara', 'south sulawesi': 'Sulawesi Selatan',
    'central sulawesi': 'Sulawesi Tengah', 'southeast sulawesi': 'Sulawesi Tenggara', 'west sulawesi': 'Sulawesi Barat',
    'north sumatra': 'Sumatera Utara', 'west sumatra': 'Sumatera Barat', 'south sumatra': 'Sumatera Selatan',
    'east nusa tenggara': 'Nusa Tenggara Timur', 'west nusa tenggara': 'Nusa Tenggara Barat', 'west papua': 'Papua Barat' };

  function own(map, key) { return Object.prototype.hasOwnProperty.call(map, key) ? map[key] : null; }

  function cleanName(raw) {
    var n = String(raw).replace(/\s*\[[^\]]*\]/g, '').replace(/\s*\([^)]*\)\)?/g, '').replace(/\s+(HD|FHD|SD)\b/gi, '')
      .replace(/\s+cad$/i, '').replace(/\s+R\+$/i, '').trim();
    if (/^tvri /i.test(n)) { var r = own(TVRI_ID, n.slice(5).toLowerCase()); if (r) n = 'TVRI ' + r; }
    return own(ALIAS, n.toLowerCase()) || n || String(raw).trim();
  }

  // ---------------------------------------------------------------- free TV rule (built-in sources only)

  var RESTREAM = /workers\.dev|dens\.tv|masterplayer|sedot|maling|\.top(:|\/|$)|\.pw(:|\/|$)|cloudns|ngebutz|pages\.dev|tunnel\.my\.id|inisemar|beetv\.my\.id|biz\.id|nextgenz|ottc\.pro|lancartech|indihometv\.com|mikrofast|verspective/i;
  var PAID = /\b(hbo|cinemax|bein|spotv|champions tv|galaxy|hits|celestial|axn|dreamworks|cartoon network|disney|nat ?geo|fox(?! weather)|warner|vision ?prime|mola|nickelodeon|animax|sportstars|motogp|f1 tv|love nature)\b|\((v\+|r\+|maxstream|vidio|biz)\)/i;
  var FILE = /\.(mp4|mkv|avi|mov|webm|mp3|m4a)(\?|$)/i;
  /** Free-to-air national stations on Dens.TV's own servers, which answer without a Referer. The other apps get them from
   *  the default list, whose server turns web apps away; ONCE's own list has them too. */
  function isNationalDens(c) {
    return /^https?:\/\/[a-z0-9-]+\.dens\.tv\//i.test(c.url) && !c.drm && !FILE.test(c.url) && NATIONAL.indexOf(cleanName(c.name).toLowerCase()) >= 0;
  }
  function isFree(c) { return !FILE.test(c.url) && !c.drm && !RESTREAM.test(c.url) && !PAID.test(c.name); }

  // ---------------------------------------------------------------- film & series

  var FILM_GROUP = /(^|[^a-z])(film|films|movie|movies|sinema|cinema|bioskop|series|serial|drama|vod|tv\s*show|anime)([^a-z]|$)/;
  var SERIES_GROUP = /(^|[^a-z])(series|serial|drama|tv\s*show|anime)([^a-z]|$)/;
  var EPISODE = /\bS(\d{1,2})\s*[ ._-]?\s*E(\d{1,3})\b|\b(\d{1,2})x(\d{2,3})\b|\b(?:eps?|episode|ep)\s*\.?\s*(\d{1,3})\b/i;
  var NOISE = /\b(2160p|1080p|720p|480p|360p|4k|uhd|hdr|web-?dl|web-?rip|blu-?ray|bdrip|brrip|dvdrip|hdrip|hdtv|x264|x265|h\.?264|h\.?265|hevc|aac|ac3|dts|10bit|sub(?:s|title)?\s*(?:indo|id|eng)?|indo|dubbed|dub|nf|amzn|extended|remastered|proper|repack)\b/gi;

  function parseTitle(raw) {
    var s = String(raw).trim().replace(/\.(mp4|mkv|avi|mov|webm|m4v|ts)$/i, '').replace(/\[[^\]]*\]|\{[^}]*\}/g, ' ').replace(/_/g, ' ');
    var season = null, episode = null, year = null, m = EPISODE.exec(s);
    if (m) {
      if (m[1]) { season = +m[1]; episode = +m[2]; } else if (m[3]) { season = +m[3]; episode = +m[4]; } else episode = +m[5];
      s = s.slice(0, m.index);
    }
    var re = /[\s.(\[_-]((?:19|20)\d{2})(?=[\s.)\]_-]|$)/g, padded = ' ' + s, last = null, y;
    while ((y = re.exec(padded))) last = y;
    if (last && padded.slice(0, last.index).trim()) { year = +last[1]; s = padded.slice(0, last.index); }
    s = s.replace(NOISE, ' ').replace(/\./g, ' ').replace(/[\s\-:(]+$/, '').replace(/\s+/g, ' ').trim();
    return { title: s || String(raw).trim(), year: year, season: season, episode: episode };
  }

  function isPixeldrain(url) { return /^https?:\/\/([^\/?#]*\.)?(pixeldrain\.(com|net)|pixeldra\.in)([:\/?#]|$)/i.test(url); }
  function isVodFile(c) {
    var u = c.url.split('?')[0].toLowerCase(), g = (c.group || '').toLowerCase();
    return g.indexOf('vod') >= 0 || /\.(mp4|mkv|avi|mov|webm)/.test(u) || /^vod /i.test(c.name) || g.indexOf('film on demand') >= 0;
  }
  function isLibrary(c) {
    if (isPixeldrain(c.url)) return true;
    var g = (c.group || '').toLowerCase();
    if (!g || !FILM_GROUP.test(g)) return false;
    var p = parseTitle(c.name);
    return isVodFile(c) || p.year !== null || p.episode !== null;
  }

  function library(channels) {
    var map = {}, order = [];
    channels.forEach(function (c) {
      if (c.drm || !isLibrary(c)) return;
      var p = parseTitle(c.name), series = SERIES_GROUP.test((c.group || '').toLowerCase()) || EPISODE.test(c.name);
      var key = (series ? 's:' : 'm:') + p.title.toLowerCase() + (series ? '' : '|' + (p.year || ''));
      if (!own(map, key)) { map[key] = { key: key, title: p.title, year: p.year, series: series, items: [] }; order.push(key); }
      map[key].items.push({ url: c.url, name: c.name, season: p.season, episode: p.episode });
    });
    return order.map(function (k) {
      var t = map[k];
      t.items.sort(function (a, b) { return (a.season || 0) - (b.season || 0) || (a.episode || 0) - (b.episode || 0); });
      return t;
    }).sort(function (a, b) { return a.title.toLowerCase() < b.title.toLowerCase() ? -1 : 1; });
  }

  // ---------------------------------------------------------------- live channels

  function has(s, words) { for (var i = 0; i < words.length; i++) if (s.indexOf(words[i]) >= 0) return true; return false; }

  function category(name, group) {
    var l = name.toLowerCase(), g = (group || '').toLowerCase();
    if (NATIONAL.indexOf(l) >= 0) return 'national';
    if (has(g, ['sport', 'worldcup', 'soccer', 'football', 'otomotif', 'motor']) || has(l, ['bein', 'spotv', 'sport', 'premier league', 'soccer', 'nba', 'golf', 'motogp'])) return 'sports';
    if (has(g, ['movie', 'cinema', 'hbo', 'film', 'bioskop']) || has(l, ['hbo', 'cinemax', 'bioskop', 'celestial', 'thrill', 'paramount'])) return 'movies';
    if (l.indexOf('tvri ') === 0) return 'tvri';
    if (has(g, ['kid', 'animation', 'anime', 'family']) || has(l, ['cartoon network', 'nickelodeon', 'nick jr', 'cbeebies', 'animax'])) return 'kids';
    if (has(g, ['news', 'business', 'berita']) || has(l, ['cnn', 'cnbc', 'bbc', 'al jazeera', 'bloomberg', 'cna'])) return 'news';
    if (has(g, ['documentary', 'knowledge', 'education']) || has(l, ['discovery', 'nat geo', 'national geographic', 'animal planet', 'history'])) return 'documentary';
    if (has(g, ['entertainment', 'series', 'comedy', 'hiburan']) || has(l, ['tvn', 'axn', 'warner', 'lifetime'])) return 'entertainment';
    if (has(g, ['music', 'radio']) || has(l, ['mtv', 'trace'])) return 'music';
    if (has(g, ['lifestyle', 'cooking', 'auto']) || has(l, ['food network', 'hgtv'])) return 'lifestyle';
    if (has(g, ['religi', 'christian', 'islam', 'dakwah']) || has(l, ['rodja', 'quran', 'madani', 'nabawi'])) return 'religious';
    if (!g || g === 'general' || g === 'undefined' || has(g, ['local', 'culture'])) return 'local';
    return 'other';
  }

  var BRANDS = ['sctv', 'indosiar', 'rcti', 'mnctv', 'antv', 'transtv', 'trans7', 'tvone', 'metrotv', 'kompastv', 'gtv'];
  /** A feed filed under one national brand whose address clearly belongs to another one. */
  function mismatched(name, url) {
    var own_ = name.toLowerCase().replace(/ /g, ''), u = url.split('?')[0].toLowerCase();
    if (own_ === 'garudatv' && /dens\.tv\/h\/h10\//.test(u)) return true; // that is RTV
    if (BRANDS.indexOf(own_) < 0 || u.indexOf(own_) >= 0) return false;
    return BRANDS.some(function (b) { return b !== own_ && new RegExp('(^|[^a-z0-9])' + b + '([^a-z0-9]|$)').test(u); });
  }

  /** The broadcaster's own web player as one more feed: the page it puts on its site for everyone, adverts included. The
   *  same list as OfficialPlayer.kt. On a browser too old for their scripts the page stays black without an error, so it is
   *  not offered there: Detik's need Chrome 63 (webOS 5), RCTI+'s Chrome 80 (webOS 22). */
  var OFFICIAL = {
    transtv: 'https://20.detik.com/watch/livestreaming-transtv?smartautoplay=true',
    trans7: 'https://20.detik.com/watch/livestreaming-trans7?smartautoplay=true',
    rcti: 'https://m.rctiplus.com/tv/rcti', mnctv: 'https://m.rctiplus.com/tv/mnctv', gtv: 'https://m.rctiplus.com/tv/gtv', inews: 'https://m.rctiplus.com/tv/inews'
  };
  function officialPage(name) {
    var ua = root.navigator && root.navigator.userAgent, v = /Chrome\/(\d+)/.exec(ua || '');
    var page = own(OFFICIAL, name.toLowerCase().replace(/[^a-z0-9]/g, ''));
    return !page || (v && +v[1] < (/rctiplus/.test(page) ? 80 : 63)) ? null : page;
  }
  /** Those channels, for a list whose servers left them out or could not be reached. */
  function officialChannels() {
    return ['Trans TV', 'Trans7', 'RCTI', 'MNCTV', 'GTV', 'iNews'].filter(officialPage).map(function (n) { return { name: n, url: officialPage(n), group: 'General' }; });
  }
  function isOfficial(url) { for (var k in OFFICIAL) if (OFFICIAL[k] === url) return true; return false; }
  /** How to show the page in a frame: its address, the frame's size, and the player's place and width in it, which are
   *  enlarged to the whole screen. RCTI+'s phone page can't be framed (browsers refuse the visitor's pass, a
   *  cookie, inside another site's); here it is the desktop page, which starts silent until its own button is clicked. */
  function officialFrame(url) {
    if (!/m\.rctiplus\.com/.test(url)) return { src: url, width: 1920, height: 1080, x: 0, y: 0, scale: 1 };
    return { src: url.replace('//m.', '//www.'), width: 1920, height: 800, x: 80, y: 81, scale: 1920 / 1203, silent: true };
  }

  /** Lower is better. A web app can't send a Referer or User-Agent with a stream, so feeds that need one go last. */
  function streamRank(c, primary) {
    var u = c.url.toLowerCase(), r = 100;
    if (/\.mpd/.test(u)) r += 40;
    if (c.referer && !/\/\/[a-z0-9-]+\.dens\.tv\//.test(u) && !(c.ua && root.TahoeTV)) r += 60; // Samsung's player can send the User-Agent, which is enough for these
    if (/tvri\.go\.id|kompas\.tv/.test(u)) r -= 50;
    if (/\/\/((live\.(cnn|cnbc)indonesia|video\.detik)\.com|(allcutv|linier-gtv)\.rctiplus\.id)\//.test(u)) r += 300; // they turn away anyone but their own page
    if (/\/\/dsgtq5sngxkde\.cloudfront\.net\/trans(tv|7)\//.test(u)) r += 300; // a 160x90 picture
    if (primary) r -= 10;
    if (/202\.150\.172\.59|dens\.tv.*\/h2(17|07)/.test(u)) r += 80;
    return r;
  }

  /** Live channels: one entry per channel (other feeds become backups), national ones first in the usual order. */
  function arrange(channels) {
    var map = {}, list = [];
    channels.forEach(function (c, i) {
      if (isLibrary(c)) return;
      var name = cleanName(c.name), page = officialPage(name);
      if (c.drm && !page) return; // no licence in a web app, but the channel's own player has one
      if (mismatched(name, c.url)) return;
      var cat = category(name, c.group);
      var squeezed = name.toLowerCase().replace(/\b(fhd|uhd|4k|hd|sd|backup|alt|server\s*\d+)\b/g, ' ').replace(/[^a-z0-9]/g, '') || name.toLowerCase();
      var key = squeezed + '|' + cat, e = own(map, key);
      if (!e) {
        var rank = NATIONAL.indexOf(name.toLowerCase());
        e = map[key] = { key: key, name: name, cat: cat, rank: rank < 0 ? 1000 : rank, logos: [], ids: [], streams: [] };
        list.push(e);
        if (page) e.streams.push({ url: page, order: 130 }); // after the feeds that may just play, before those that need a Referer
      }
      // several candidates: some image hosts don't load on every TV or network
      if (c.logo && /^https?:/i.test(c.logo) && e.logos.length < 4 && e.logos.indexOf(c.logo) < 0) e.logos.push(c.logo);
      if (c.id && e.ids.length < 4 && e.ids.indexOf(c.id) < 0) e.ids.push(c.id); // for the programme guide
      if (c.ua && root.TahoeTV) { if (!e.agents) e.agents = {}; e.agents[c.url] = c.ua; }
      if (!c.drm && c.url !== page) e.streams.push({ url: c.url, referer: c.referer, order: streamRank(c, c.primary) + i / 1e7 });
    });
    list.forEach(function (e) {
      e.streams.sort(function (a, b) { return a.order - b.order; });
      e.streams = e.streams.slice(0, 8).map(function (s) { return s.url; });
    });
    list.sort(function (a, b) {
      return CATS.indexOf(a.cat) - CATS.indexOf(b.cat) || a.rank - b.rank || (a.name.toLowerCase() < b.name.toLowerCase() ? -1 : a.name.toLowerCase() > b.name.toLowerCase() ? 1 : 0);
    });
    return list;
  }

  // ---------------------------------------------------------------- posters

  function tokens(s) {
    return String(s).toLowerCase().replace(/\(.*?\)/g, ' ').split(/[^a-z0-9À-ɏ]+/).filter(function (w) { return w && w !== 'the'; });
  }
  /** Titles share (nearly) all their words; a wrong poster is worse than none. */
  function titleMatches(query, title) {
    var q = tokens(query), t = tokens(title);
    if (!q.length || !t.length) return false;
    var common = q.filter(function (w) { return t.indexOf(w) >= 0; }).length;
    return common / Math.max(q.length, t.length) >= 0.6 || (common === q.length && t.length <= q.length + 2);
  }

  /** Seconds behind the newest segment per broadcast-latency choice (same as the Android apps). */
  var LATENCY = { low: 8, standard: 20, stable: 35 };
  /** Where a live stream should jump so it plays `target` s behind the newest segment of its window (seekable
   *  start..end), or null to stay. Never closer than 4 s to the window start (a window shorter than the target plays as
   *  far back as it can without falling off it). first: just started, line up now; later only a drift past the slack
   *  (stalls push playback back) is corrected. */
  function liveSeek(start, end, now, target, first) {
    if (!(end > start) || !(target > 0) || !(now >= 0)) return null;
    var want = Math.min(target, Math.max(0, end - start - 4)), off = end - now;
    if (first) return Math.abs(off - want) > 3 ? end - want : null;
    return off > want + Math.max(10, target / 2) ? end - want : null;
  }

  /** A feed that ran dry twice in 3 minutes: its `late` entry { url: [seconds, when] } grows by 10 s (up to 30), and it is
   *  played that much further behind live from then on, with more video in hand. Forgotten after 6 hours without a stall.
   *  st remembers the last stalls; true when the entry was written, so it must be saved. */
  function noteStall(st, late, url, t) {
    st.at = (st.at || []).filter(function (x) { return t - x < 180000; }); st.at.push(t); st.last = t;
    if (st.at.length < 2) return false;
    var was = lateBy(late, url, t); delete late[url]; late[url] = [Math.min(30, was + 10), t]; st.at = [];
    return true;
  }
  function lateBy(late, url, t) { var e = late[url]; return e && t - e[1] < 6 * 3600000 ? e[0] : 0; }
  /** Falling behind is how a slow line gets its reserve: jump ahead only if 10 s of loaded video ([ahead] = all of it) is
   *  left after it, and not within 10 minutes of a stall; or when it is 90 s too far behind. */
  function mayJump(st, behind, target, t, ahead) { return behind > target + 90 || ((!st.last || t - st.last > 600000) && ahead - (behind - target) >= 10); }

  /** A live feed whose server stops adding segments (its playlist freezes) shows as a buffered end that no longer
   *  moves. st remembers { end, since }; returns true when that end has been still for 12 s and playback is about to
   *  run into it, so the player can reload before the picture stops instead of after. */
  function feedFrozen(st, bufEnd, pos, t) {
    if (!(bufEnd > 0) || bufEnd > st.end + 0.5) { st.end = bufEnd > 0 ? bufEnd : 0; st.since = t; return false; }
    return t - st.since >= 12000 && bufEnd - pos < 6;
  }

  var FREEZE_WINDOW = 10 * 60000, SLOW_FOR = 30 * 60000;
  /** How far behind the live edge a feed that adds segments in batches is played: one five-minute batch plus slack. */
  var BATCH_LAG = 330;
  /** Keeps a stored { url: value } map to its last n keys (insertion order), so it can't grow without end. */
  function trimMap(m, n) { var k = Object.keys(m); for (var i = 0; i < k.length - n; i++) delete m[k[i]]; return m; }
  /** Notes a freeze of url in froze ({ url: [times] }, kept to the last 10 minutes); true when it is the second one,
   *  i.e. the feed should be set aside for the channel's next one. */
  function noteFreeze(froze, url, t) {
    var a = (froze[url] || []).filter(function (x) { return t - x < FREEZE_WINDOW; });
    a.push(t); froze[url] = a;
    return a.length >= 2;
  }

  /** The feed to start with: the one that worked last time, unless it was set aside for freezing in the last 30
   *  minutes; then the first one that wasn't; when all were, the usual one. */
  function startFeed(streams, good, slow, t) {
    var ok = function (u) { return !(slow[u] != null && t - slow[u] < SLOW_FOR); };
    var g = streams.indexOf(good);
    if (g >= 0 && ok(good)) return g;
    for (var i = 0; i < streams.length; i++) if (ok(streams[i])) return i;
    return Math.max(0, g);
  }

  /** Channel 000's schedule (GET /api/public/channel000) as guide rows [start, end, title, url, poster, live, source] on this TV's own
   *  clock, which may be wrong: [at] is when the answer arrived here. */
  function onceRows(snap, at) {
    var shift = at - Date.parse(snap && snap.server_time);
    if (isNaN(shift)) return [];
    return (snap.now ? [snap.now] : []).concat(snap.next || []).map(function (p) {
      return [Date.parse(p.start) + shift, Date.parse(p.end) + shift, p.title || '', p.url || '', p.poster || '', !!p.live, p.source || ''];
    }).filter(function (r) { return r[3] && r[1] > r[0]; });
  }
  /** The same for people: a block of songs is one row. A server without it: the programmes themselves. */
  function onceGuide(snap, at) {
    if (!snap || !snap.schedule) return onceRows(snap, at);
    return onceRows({ server_time: snap.server_time, next: snap.schedule.map(function (p) { return { start: p.start, end: p.end, title: p.title, poster: p.poster, url: '-' }; }) }, at);
  }
  /** The row on air at [t], or null: the ONCE loop fills the gap. */
  function onceAt(rows, t) {
    for (var i = 0; i < rows.length; i++) if (rows[i][0] <= t && t < rows[i][1]) return rows[i];
    return null;
  }

  var api = { isNationalDens: isNationalDens, officialPage: officialPage, officialChannels: officialChannels, isOfficial: isOfficial, officialFrame: officialFrame, onceRows: onceRows, onceGuide: onceGuide, onceAt: onceAt, CATS: CATS, LATENCY: LATENCY, liveSeek: liveSeek, feedFrozen: feedFrozen, noteStall: noteStall, lateBy: lateBy, mayJump: mayJump, noteFreeze: noteFreeze, startFeed: startFeed, BATCH_LAG: BATCH_LAG, trimMap: trimMap, parseM3u: parseM3u, cleanName: cleanName, isFree: isFree, isLibrary: isLibrary, parseTitle: parseTitle,
    library: library, arrange: arrange, category: category, titleMatches: titleMatches };
  if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.TahoeLib = api;
})(this);
