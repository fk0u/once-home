/* Everything from the network: channels, guide, posters, weather, prayer times, city search, latest version. ES5. */
(function (root) {
  'use strict';
  var L = root.TahoeLib, E = root.TahoeEpg, U = root.TahoeUi, store = U.store;
  var DEFAULT_PLAYLIST = 'https://plsemar.pages.dev'; // same default as the other ONCE apps (OttEngine)
  var ID_SOURCES = [
    'https://iptv-org.github.io/iptv/countries/id.m3u',
    'https://raw.githubusercontent.com/dhasap/dhanytv/main/dhanytv.m3u',
    'https://raw.githubusercontent.com/dhasap/dhanytv/main/dhanytv-ott.m3u',
    'https://raw.githubusercontent.com/windozalmi/Playlist_IPTV_Pribadi/m3u-ipvt/IPTV%20Indonesia%20by%20WINDO%20ZALMI',
    'https://raw.githubusercontent.com/yositapjani/iptv-indonesia/main/indonesia.m3u'
  ];
  /** Phase I, one server: the hourly Sentinel's merged, live-only playlist. Tried in order; the old sources only
   *  if all fail. The third is the same file with a certificate from another authority: older TVs refuse the one the first two
   *  use, and the old sources hardly have a national channel that still plays. */
  var ONE_URLS = ['https://server-once.kousozo.tech/live.m3u', 'https://raw.githubusercontent.com/fk0u/once-home/main/data/once/live.m3u',
    'https://cdn.jsdelivr.net/gh/fk0u/once-home@main/data/once/live.m3u'];
  function isM3u(t) { return !!t && (/^\s*#EXTM3U/.test(t) || (/^\s*\{/.test(t) && t.indexOf('"channels"') >= 0)); } // M3U or the OTT JSON lib.js reads
  function getOne(done) {
    var i = 0;
    (function next() {
      if (i >= ONE_URLS.length) return getOld(done);
      get(ONE_URLS[i++], function (t) { if (isM3u(t) && L.parseM3u(t).length) done(t); else next(); }, i > 1 ? 20000 : 8000); // needs real channels
    })();
  }
  function getOld(done) { // fallback: every old Indonesian source, joined into one playlist
    var texts = [], left = ID_SOURCES.length;
    ID_SOURCES.forEach(function (u, k) { get(u, function (t) { texts[k] = isM3u(t) ? t : ''; if (--left === 0) done(texts.join('\n') || null); }); });
  }
  var ID_GUIDES = ['https://raw.githubusercontent.com/AqFad2811/epg/refs/heads/main/indonesia.xml', 'https://raw.githubusercontent.com/dhasap/dhanytv/main/epg.xml', 'https://epg.pw/xmltv/epg_ID.xml'];
  var COUNTRIES = { ID: 'Indonesia', MY: 'Malaysia', SG: 'Singapore', BN: 'Brunei', US: 'United States', GB: 'United Kingdom', AU: 'Australia', JP: 'Japan', KR: 'Korea', CN: 'China', TW: 'Taiwan', IN: 'India', SA: 'Saudi Arabia', AE: 'UAE', TR: 'Türkiye' };

  function get(url, done, timeout) {
    var x = new XMLHttpRequest(), over = false;
    function end(t) { if (!over) { over = true; done(t); } }
    x.open('GET', url, true); x.timeout = timeout || 20000;
    x.onload = function () { end(x.status === 0 || (x.status >= 200 && x.status < 300) ? x.responseText : null); };
    x.onerror = x.ontimeout = x.onabort = function () { end(null); };
    try { x.send(); } catch (e) { end(null); }
  }
  /** Does the internet answer? "Connected" isn't enough: the Wi-Fi may be up with a dead line behind it. Any answer counts,
   *  so it asks without reading one (no-cors); a TV too old for that is taken as online. */
  function online(done) {
    if (navigator.onLine === false) return done(false);
    if (!window.fetch) return done(true);
    var urls = ['http://connectivitycheck.gstatic.com/generate_204', 'https://server-once.kousozo.tech/live.m3u', 'https://raw.githubusercontent.com/fk0u/once-home/main/data/once/live.m3u'];
    var left = urls.length, over = false;
    function end(ok) { left--; if (!over && (ok || left === 0)) { over = true; done(ok); } }
    setTimeout(function () { left = 0; if (!over) { over = true; done(false); } }, 8000);
    urls.forEach(function (u) { fetch(u, { method: 'HEAD', mode: 'no-cors', cache: 'no-store' }).then(function () { end(true); }, function () { end(false); }); });
  }
  function json(url, done) { get(url, function (t) { var j = null; try { j = JSON.parse(t); } catch (e) { } done(j); }); }

  var generation = 0;
  /** The viewer's playlist first (shown as soon as it arrives), then the free sources of the chosen countries. */
  function channels(cfg, done) {
    // the viewer's own playlist leads; without one, ONCE's own list comes before the default feed (same as OttEngine)
    var mine = ++generation, primary = cfg.playlist || 'ONE', urls = cfg.playlist ? [cfg.playlist] : [];
    (cfg.countries.length ? cfg.countries : ['ID']).forEach(function (c) {
      if (c === 'ID') urls.push('ONE'); else urls.push('https://iptv-org.github.io/iptv/countries/' + (c === 'GB' ? 'uk' : c.toLowerCase()) + '.m3u');
    });
    if (!cfg.playlist) urls.push(DEFAULT_PLAYLIST);
    var got = [], left = urls.length;
    urls.forEach(function (url, i) {
      (url === 'ONE' ? getOne : function (cb) { get(url, cb); })(function (text) {
        if (mine !== generation) return;
        left--;
        if (text && !/^\s*<(!doctype|html)/i.test(text)) {
          var list = L.parseM3u(text);
          got[i] = url === cfg.playlist || url === DEFAULT_PLAYLIST ? list : list.filter(function (c) { return L.isFree(c) || (url === 'ONE' && L.isNationalDens(c)); });
          if (url === primary) got[i].forEach(function (c) { c.primary = true; });
        }
        if (i !== 0 && left !== 0) return;
        var all = [], seen = {};
        got.forEach(function (l) { (l || []).forEach(function (c) { if (!seen[c.url]) { seen[c.url] = 1; all.push(c); } }); });
        if (!all.length) { if (left === 0) done(null, null, true); return; }
        if (urls.indexOf('ONE') >= 0) all = all.concat(L.officialChannels());
        var live = L.arrange(all), films = L.library(all);
        if (left === 0) store.set('cache', { live: live, films: films });
        done(live, films, left === 0);
      });
    });
  }

  /** National first, then the categories the viewer likes, then the rest; or national first, then by name. */
  function sorted(live, cfg) {
    var l = live.slice();
    function name(a, b) { var x = a.name.toLowerCase(), y = b.name.toLowerCase(); return x < y ? -1 : x > y ? 1 : 0; }
    function nat(e) { return e.cat === 'national' ? 0 : 1; } // the national block leads every order
    if (cfg.sort === 'asc') return l.sort(function (a, b) { return nat(a) - nat(b) || name(a, b); });
    if (cfg.sort === 'desc') return l.sort(function (a, b) { return nat(a) - nat(b) || name(b, a); });
    function group(e) { if (e.cat === 'national') return 0; var f = cfg.cats.indexOf(e.cat); return f >= 0 ? 1 + f : 100 + L.CATS.indexOf(e.cat); }
    return l.sort(function (a, b) { return group(a) - group(b) || a.rank - b.rank || name(a, b); });
  }

  var guideRun = 0;
  /** Cached guide at once, then every source in turn, parsed in small steps. Fetched again after 6 hours. */
  function guide(cfg, live, done) {
    var mine = ++guideRun, cached = store.get('guide', null), now = new Date().getTime();
    if (cached && cached.data) { done(cached.data, false); if (now - cached.at < 6 * 3600000) { done(cached.data, true); return; } }
    var want = E.wanted(live), result = {}, urls = [];
    cfg.countries.forEach(function (c) { if (c === 'ID') urls = urls.concat(ID_GUIDES); else urls.push('https://epg.pw/xmltv/epg_' + c + '.xml'); });
    if (!urls.length) urls = ID_GUIDES.slice();
    function one(i) {
      if (mine !== guideRun) return;
      if (i >= urls.length) {
        if (Object.keys(result).length) store.set('guide', { at: new Date().getTime(), data: result });
        done(Object.keys(result).length ? result : (cached && cached.data) || {}, true);
        return;
      }
      get(urls[i], function (xml) {
        if (mine !== guideRun) return;
        if (!xml) return one(i + 1);
        var p = E.parser(xml, want, now - 3 * 3600000, now + 24 * 3600000);
        (function step() {
          if (mine !== guideRun) return;
          if (!p.step(300)) return setTimeout(step, 15);
          xml = null; E.merge(result, p.result()); done(result, false); one(i + 1);
        })();
      }, 60000);
    }
    one(0);
  }

  var posters = store.get('posters', {}), missed = {}, pending = {};
  /** A poster by title: TVMaze or iTunes, then IMDb's suggestions; only a title that really matches. One lookup per title at a
   *  time (pages redraw on every key press); a miss is only remembered until the app restarts, so a bad moment isn't kept. */
  function poster(x, done) {
    if (posters[x.key]) return done(posters[x.key]);
    if (missed[x.key]) return;
    if (pending[x.key]) return void pending[x.key].push(done);
    pending[x.key] = [done];
    var q = encodeURIComponent(x.title), key = x.title.toLowerCase().replace(/[^a-z0-9 ]/g, '').trim().replace(/ +/g, '_');
    function finish(url) {
      var waiting = pending[x.key]; delete pending[x.key];
      if (!url) { missed[x.key] = 1; return; }
      posters[x.key] = url; store.set('posters', posters);
      waiting.forEach(function (f) { f(url); });
    }
    function pick(url, choose, next) { json(url, function (j) { var r = null; try { r = choose(j); } catch (e) { } if (r) finish(r); else next(); }); }
    function imdb() {
      if (!key) return finish(null);
      pick('https://v2.sg.media-imdb.com/suggestion/' + key.charAt(0) + '/' + key + '.json', function (j) {
        var hit = (j.d || []).filter(function (r) { return r.i && L.titleMatches(x.title, r.l) && (String(r.qid).indexOf('tv') === 0) === x.series && (!x.year || !r.y || Math.abs(r.y - x.year) <= 1); })[0];
        return hit && hit.i.imageUrl.replace('._V1_.', '._V1_UX400_.');
      }, function () { finish(null); });
    }
    if (x.series) pick('https://api.tvmaze.com/search/shows?q=' + q, function (j) {
      var hit = j.filter(function (r) { return r.show.image && L.titleMatches(x.title, r.show.name); })[0];
      return hit && String(hit.show.image.medium).replace('http://', 'https://');
    }, imdb);
    else pick('https://itunes.apple.com/search?media=movie&entity=movie&limit=8&term=' + q, function (j) {
      var hit = j.results.filter(function (r) { return L.titleMatches(x.title, r.trackName) && (!x.year || Math.abs(+String(r.releaseDate).slice(0, 4) - x.year) <= 1); })[0];
      return hit && hit.artworkUrl100.replace(/\/\d+x\d+bb/, '/400x600bb');
    }, imdb);
  }

  function weather(cfg, done) {
    if (cfg.lat === null) return done(null);
    json('https://api.open-meteo.com/v1/forecast?latitude=' + cfg.lat + '&longitude=' + cfg.lon + '&current=temperature_2m,weather_code&timezone=auto', function (j) {
      done(j && j.current ? { temp: Math.round(j.current.temperature_2m), code: j.current.weather_code } : null);
    });
  }
  function prayer(cfg, done) {
    if (!cfg.prayer || cfg.lat === null) return done(null);
    var d = new Date(), day = U.pad(d.getDate()) + '-' + U.pad(d.getMonth() + 1) + '-' + d.getFullYear();
    var method = { ID: 20, MY: 17, BN: 17, SG: 11, SA: 4, AE: 16, TR: 13, IN: 1, US: 2, GB: 15 }[cfg.country] || 3;
    json('https://api.aladhan.com/v1/timings/' + day + '?latitude=' + cfg.lat + '&longitude=' + cfg.lon + '&method=' + method, function (j) {
      var t = j && j.data && j.data.timings;
      done(t ? ['Fajr', 'Dhuhr', 'Asr', 'Maghrib', 'Isha'].map(function (n) { return [n, String(t[n]).slice(0, 5)]; }) : null);
    });
  }
  function cities(q, lang, done) {
    json('https://geocoding-api.open-meteo.com/v1/search?count=8&language=' + lang + '&name=' + encodeURIComponent(q), function (j) {
      done(((j && j.results) || []).map(function (r) { return { name: r.name, region: [r.admin1, r.country].filter(Boolean).join(', '), country: r.country_code, lat: r.latitude, lon: r.longitude }; }));
    });
  }

  /** a > b for "3.8.10" style versions. */
  function newer(a, b) {
    var x = String(a).replace(/^v/, '').split(/[.-]/), y = String(b).replace(/^v/, '').split(/[.-]/);
    for (var i = 0; i < 3; i++) { var d = (+x[i] || 0) - (+y[i] || 0); if (d) return d > 0; }
    return false;
  }
  /** The running version: a downloaded update's (boot.js), else the package's. */
  function version(done) {
    if (root.TahoeBoot) return done(root.TahoeBoot.version);
    json('appinfo.json', function (j) { done(j && j.version ? j.version : '0.0.0'); });
  }
  /** The latest stable release: { version, notes } (notes as plain text), or null when offline. */
  function latest(done) {
    json('https://api.github.com/repos/fk0u/once-home/releases/latest', function (j) {
      if (!j || !j.tag_name) return done(null);
      var notes = String(j.body || '').replace(/\r/g, '').replace(/^#+\s*/gm, '').replace(/\*\*|`/g, '').replace(/^\s*[-*]\s+/gm, '• ').replace(/\n{3,}/g, '\n\n').trim();
      done({ version: String(j.tag_name).replace(/^v/, ''), notes: notes });
    });
  }
  /** Five days: [{ day (ms), code, max, min }]. */
  function forecast(cfg, done) {
    if (cfg.lat === null) return done(null);
    json('https://api.open-meteo.com/v1/forecast?latitude=' + cfg.lat + '&longitude=' + cfg.lon + '&daily=weather_code,temperature_2m_max,temperature_2m_min&current=temperature_2m,weather_code,relative_humidity_2m,wind_speed_10m&timezone=auto&forecast_days=5', function (j) {
      if (!j || !j.daily) return done(null);
      var d = j.daily, days = [];
      for (var i = 0; i < d.time.length; i++) days.push({ day: new Date(d.time[i] + 'T12:00:00').getTime(), code: d.weather_code[i], max: Math.round(d.temperature_2m_max[i]), min: Math.round(d.temperature_2m_min[i]) });
      done({ now: j.current ? { temp: Math.round(j.current.temperature_2m), code: j.current.weather_code, humidity: j.current.relative_humidity_2m, wind: Math.round(j.current.wind_speed_10m) } : null, days: days });
    });
  }
  /** Open-Meteo weather code → text key in i18n "wx". */
  function sky(code) {
    if (code === 0) return 'clear';
    if (code <= 2) return 'partly';
    if (code === 3) return 'cloudy';
    if (code === 45 || code === 48) return 'fog';
    if (code >= 51 && code <= 57) return 'drizzle';
    if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return code >= 80 ? 'showers' : 'rain';
    if ((code >= 71 && code <= 77) || code === 85 || code === 86) return 'snow';
    if (code >= 95) return 'storm';
    return 'cloudy';
  }

  // Channel 000, ONCE's own channel: programmed in the web admin or ONCE Studio, the same second on every TV
  var ONCE_API = 'https://once.kousozo.tech/api/public/channel000', ONCE_LOOP = 'https://once.kousozo.tech/channel/once-000.mp4';
  var once = { key: 'once.000', name: 'ONCE', tagline: '', cat: '', logos: ['largeIcon.png'], streams: [ONCE_LOOP], once: true, rank: 0, rows: [], guide: [] };
  /** Asks for the schedule; [done] always runs. Offline keeps the last one, and after it the loop. */
  function refreshOnce(done) {
    json(ONCE_API, function (j) {
      if (j && j.server_time) {
        once.name = j.name || 'ONCE'; once.tagline = j.tagline || '';
        once.logos = (j.logo_url ? [j.logo_url] : []).concat('largeIcon.png');
        var at = new Date().getTime();
        once.rows = L.onceRows(j, at); once.guide = L.onceGuide(j, at);
      }
      if (done) done();
    });
  }
  /** What 000 plays now: the programme, then the loop in case its file does not open. */
  function onceStreams() { var p = L.onceAt(once.rows, new Date().getTime()); return p ? [p[3], ONCE_LOOP] : [ONCE_LOOP]; }
  /** The second to start [url] at so every TV shows the same moment; 0 for the loop. */
  function onceOffset(url) { var t = new Date().getTime(), p = L.onceAt(once.rows, t); return p && p[3] === url && !p[5] ? (t - p[0]) / 1000 : 0; }

  /** A song: it plays in YouTube's own player, in our page that follows the schedule by itself. */
  function isSong(url) { return /^https:\/\/www\.youtube\.com\/watch/.test(url || ''); }
  var SONGS = 'https://once.kousozo.tech/channel/music.html';

  root.TahoeData = { isSong: isSong, SONGS: SONGS, once: once, refreshOnce: refreshOnce, onceStreams: onceStreams, onceOffset: onceOffset, ONCE_LOOP: ONCE_LOOP, DEFAULT_PLAYLIST: DEFAULT_PLAYLIST, COUNTRIES: COUNTRIES, get: get, online: online, channels: channels, sorted: sorted, guide: guide, poster: poster, weather: weather, forecast: forecast, sky: sky, prayer: prayer, cities: cities, newer: newer, version: version, latest: latest };
})(this);
