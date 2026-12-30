/* The full-screen player: backup feeds, the no-signal slate with its tone, channel list and options panels,
 * previous channel, film resume. ES5. */
(function (root) {
  'use strict';
  var U = root.TahoeUi, E = root.TahoeEpg, Slate = root.TahoeSlate, Text = root.TahoeText;
  var L = root.TahoeLib, D = root.TahoeData, KEY = U.KEY, $ = U.$, el = U.el, add = U.add, clear = U.clear;

  var app, video, playing = null, list = [], at = 0, source = 0, previous = null, open = false;
  var timer = 0, osdTimer = 0, watchdog = 0, slateTimer = 0, recentTimer = 0, lastTime = -1, stuck = 0;
  var failed = false, tries = 0, seconds = 0, panel = null, resumeAt = 0, position = 0, savedAt = 0, sound = null, audio = null, toneAt = {};
  var synced = false, timeshift = false, driftAt = 0; // broadcast latency: lined up after tuning; viewer paused on purpose
  var feed = { end: 0, since: 0 }; // the buffered end of the feed playing, to spot a server whose playlist froze

  var dry = {}, playingAt = 0, seekAt = 0, loaded = 0, slow = 0; // the feed's recent stalls; when it last started or was moved

  function S() { return app.S; }

  function start(entry, entries, index) {
    saveResume(true); // leaving one episode for another keeps its place
    if (playing && !playing.vod && entry.key !== playing.key) previous = { entry: playing, list: list, at: at };
    list = entries; at = index; playing = entry; open = true; closePanel();
    document.body.className = 'playing';
    var good = U.store.get('good', {});
    source = entry.once ? 0 : L.startFeed(entry.streams, good[entry.key], U.store.get('slow', {}), Date.now()); // the feed that worked last time first, unless it kept freezing
    tries = 0; position = 0; resumeAt = entry.vod ? app.resumeAt(entry) : 0;
    delete entry.fromStart;
    clearTimeout(recentTimer);
    if (!entry.vod) { U.store.set('last', entry.key); recentTimer = setTimeout(function () { if (open && playing === entry) app.watched(entry.key); }, 6000); }
    tune();
    if (!failed) D.online(function (ok) { if (!ok && open && playing === entry && !failed && !moving()) offline(); });
    if (entry.once) onceCheck();
  }

  var attempts = 0;
  function tune() {
    failed = false; stuck = 0; lastTime = -1; synced = false; timeshift = false; clearTimeout(timer); clearInterval(slateTimer); silence();
    feed.end = 0; feed.since = Date.now(); dry = {}; playingAt = 0; loaded = 0; slow = 0;
    if (playing.once) { onceRow = L.onceAt(playing.rows, Date.now()); playing.streams = D.onceStreams(); source = Math.min(source, playing.streams.length - 1); }
    if (playing.vod && position > resumeAt) resumeAt = position; // a reconnected film goes on where it was
    $('slate').hidden = true; off = false;
    if (navigator.onLine === false) return offline();
    if (playing.once && D.isSong(playing.streams[source])) return songs();
    if (L.isOfficial(playing.streams[source])) return official(playing.streams[source]);
    noSongs();
    var tv = root.TahoeTV && !playing.vod && root.TahoeTV.plays(playing.streams[source]) ? root.TahoeTV : null;
    status(attempts && !playing.once ? Text.fill(S().backup, attempts + 1, playing.streams.length) : S().tune);
    showOsd();
    if (tv) return native(tv, playing.streams[source]);
    video.loop = playing.streams[source] === D.ONCE_LOOP;
    video.src = playing.streams[source];
    video.load(); play(); third(7000);
    timer = setTimeout(next, playing.vod || playing.once ? 40000 : 15000);
  }

  /** A live channel in the TV's own player (Samsung). */
  function native(tv, url) {
    release(); $('songs').hidden = false;
    timer = setTimeout(next, 20000);
    tv.open(url, playing.agents && playing.agents[url], $('songs'), {
      up: up, fail: function () { noSongs(); next(); }, end: function () { noSongs(); next(); }
    });
  }
  /** The picture is there. */
  function up() {
    clearTimeout(timer); clearInterval(slateTimer); silence(); status(''); $('slate').hidden = true; failed = false; attempts = 0; tries = 0;
    if (playing && !playing.once) { var good = U.store.get('good', {}); good[playing.key] = playing.streams[source]; U.store.set('good', good); }
  }

  /** Channel 000's songs: YouTube's player stays up from song to song. When it can't play: the ONCE loop until the next
   *  programme, and for good on a TV whose browser is too old for it (two failures, never a song). */
  var songsUp = false, songsHere = false, songsBad = 0, songsSkip = ''; // songsHere: this very player has played
  function songs() {
    if ($('songs').firstChild && String($('songs').firstChild.src).indexOf(D.SONGS)) noSongs(); // that was a channel's own player
    var box = $('songs'), had = !!box.firstChild;
    if ((!songsUp && songsBad > 1) || playing.streams[source] === songsSkip) return next();
    release(); status(''); box.hidden = false;
    if (!songsHere || !had) timer = setTimeout(function () { songsFail(true); }, 60000); // the page never came: the network, not the TV
    if (had) return;
    songsHere = false;
    showOsd();
    var f = document.createElement('iframe');
    f.setAttribute('allow', 'autoplay; encrypted-media'); f.tabIndex = -1;
    f.src = D.SONGS + '?lang=' + app.cfg.lang;
    box.appendChild(f);
  }
  /** The channel in its broadcaster's own web player, enlarged to the whole screen. A page of another site can't be asked
   *  whether its picture moves: one that never loads gives way to the next feed, any other the viewer can change under
   *  Options. Watched for two minutes, it is what this channel starts with next time. */
  function official(url) {
    var box = $('songs'), f = box.firstChild, at = L.officialFrame(url), key = playing.key;
    showOsd();
    if (f && f.src === at.src) return;
    noSongs(); release(); status(S().tune); box.hidden = false;
    f = document.createElement('iframe');
    f.setAttribute('allow', 'autoplay; encrypted-media'); f.tabIndex = -1;
    f.style.width = at.width + 'px'; f.style.height = at.height + 'px'; f.style.transformOrigin = '0 0';
    f.style.transform = 'scale(' + at.scale + ') translate(' + -at.x + 'px,' + -at.y + 'px)';
    f.onload = function () {
      if ($('songs').firstChild !== f) return;
      clearTimeout(timer); clearInterval(slateTimer); status(''); attempts = 0; tries = 0;
      if (at.silent) app.toast(S().unmuteHint, 12000);
      timer = setTimeout(function () { var good = U.store.get('good', {}); good[key] = url; U.store.set('good', good); }, 120000);
    };
    f.src = at.src;
    box.appendChild(f);
    timer = setTimeout(next, 30000);
  }
  function songsFail(one) { if (one) songsSkip = playing.streams[source]; else songsBad++; next(); }
  function noSongs() { if (root.TahoeTV) root.TahoeTV.close(); var box = $('songs'); clear(box); box.hidden = true; }
  function tellSongs(what) { var f = $('songs').firstChild; if (f && f.contentWindow) f.contentWindow.postMessage('once:' + what, '*'); return !!f; }

  // Channel 000 changes programme by the schedule: asked for again every minute, and the moment the one on air ends.
  var onceTimer = 0, onceRow = null;
  function onceCheck() {
    clearTimeout(onceTimer);
    D.refreshOnce(function () {
      if (!open || !playing || !playing.once) return;
      app.onceChanged();
      var t = Date.now(), row = L.onceAt(playing.rows, t), was = onceRow;
      if ((row && row[3]) !== (was && was[3]) || (row && was && Math.abs(row[0] - was[0]) > 30000)) { attempts = 0; source = 0; tune(); }
      var soon = playing.rows.reduce(function (m, r) { return Math.min(m, r[0] > t ? r[0] - t : m, r[1] > t ? r[1] - t : m); }, 60000);
      clearTimeout(onceTimer); onceTimer = setTimeout(onceCheck, soon + 400);
    });
  }
  /** Channel 000's lower third: what is on and who it is courtesy of, once the banner is gone and then every 10 minutes. */
  var thirdTimer = 0;
  function third(wait) {
    clearTimeout(thirdTimer); $('third').className = '';
    thirdTimer = setTimeout(function () {
      var row = playing && playing.once ? L.onceAt(playing.rows, Date.now()) : null;
      if (!open || !row || video.getAttribute('src') !== row[3] || /\/channel000\/live\.m3u8$/.test(row[3])) return; // that stream has it in the picture
      if (failed || panel || $('osd').className || !(video.currentTime > 0)) return third(3000);
      $('thirdNow').textContent = (row[5] ? 'LIVE  ·  ' : '') + S().thirdNow;
      $('thirdTitle').textContent = row[2];
      $('thirdSource').textContent = row[6] ? Text.fill(S().thirdSource, row[6]) : '';
      $('third').className = 'show';
      thirdTimer = setTimeout(function () { third(600000); }, 12000);
    }, wait);
  }
  /** ONCE's logo and the clock in the corner of channel 000's films, whenever the banner isn't up. Never over YouTube's
   *  player, whose page has its own bar. */
  function bug() {
    var on = open && playing && playing.once && !failed && !video.loop && String(video.src).indexOf('/channel000/live.m3u8') < 0 && $('songs').hidden && !$('osd').className && !$('osdTop').className && video.currentTime > 0;
    if (on) { $('bugClock').textContent = U.clock(new Date().getTime()); if ($('bugLogo').getAttribute('src') !== playing.logos[0]) $('bugLogo').src = playing.logos[0]; }
    $('bug').className = on ? 'show' : '';
  }
  $('bugLogo').onerror = function () { if (playing && playing.logos && playing.logos[1] && this.getAttribute('src') === playing.logos[0]) { playing.logos.shift(); } };
  setInterval(bug, 1000);
  function onceSeek() {
    var to = D.onceOffset(video.getAttribute('src'));
    if (to > 1 && isFinite(video.duration) && to < video.duration - 1) video.currentTime = to;
  }
  /** The number on the remote: 000 is ONCE's own channel, the others count from 1. */
  function numberOf(i) { return list[i].once ? '000' : String(list[0].once ? i : i + 1); }
  function play() { var p = video.play(); if (p && p['catch']) p['catch'](function () { }); }

  function next() {
    if (!open || failed) return;
    if (attempts + 1 < playing.streams.length) { attempts++; source = (source + 1) % playing.streams.length; return tune(); }
    fail();
  }

  function moving() { return !video.paused && video.currentTime > 0; }

  /** No internet: says so instead of blaming the channel, asks every few seconds and opens the channel once it is back. */
  var off = false, netTimer = 0;
  function offline() {
    failed = true; off = true; clearTimeout(timer); clearInterval(slateTimer); clearTimeout(netTimer); silence(); noSongs(); release(); status(''); closePanel();
    $('slate').hidden = false; drawSlate(); $('osd').className = ''; $('osdTop').className = '';
    netTimer = setTimeout(askNet, 5000);
  }
  function askNet() {
    clearTimeout(netTimer);
    if (!open || !off || document.hidden) return; // back on screen it tunes anyway
    D.online(function (ok) {
      if (!open || !off) return;
      if (!ok) { clearTimeout(netTimer); netTimer = setTimeout(askNet, 5000); return; }
      tries = 0; attempts = 0; tune();
    });
  }

  function fail() {
    failed = true; clearTimeout(timer); noSongs(); release(); status(''); closePanel();
    seconds = Slate.RETRY_SECONDS;
    $('slate').hidden = false;
    var entry = playing;
    D.online(function (ok) { if (!ok && open && failed && !off && playing === entry) offline(); }); // the channel, or this TV's own line?
    drawSlate(); $('osd').className = ''; $('osdTop').className = ''; chime(); // the slate names the channel itself
    clearInterval(slateTimer);
    slateTimer = setInterval(function () {
      if (!open || !failed || tries >= Slate.MAX_RETRIES) return clearInterval(slateTimer);
      if (--seconds <= 0) { tries++; if (tries >= Slate.MAX_RETRIES) { drawSlate(); return; } attempts = 0; return tune(); }
      drawSlate();
    }, 1000);
  }
  function drawSlate() {
    var lang = app.cfg.lang;
    if (off) {
      $('slateTitle').textContent = Slate.off(lang); $('slateText').textContent = Slate.offNote(lang);
      $('slateOthers').textContent = $('slateRetry').textContent = $('slateFollow').textContent = '';
      $('slateKeys').textContent = S().offKeys;
      return;
    }
    $('slateTitle').textContent = Slate.down(lang, playing.name);
    $('slateText').textContent = Slate.headline(lang, tries) + ' ' + Slate.tip(lang);
    $('slateOthers').textContent = Slate.others(app.cfg.lang).join('   ·   ');
    $('slateRetry').textContent = tries >= Slate.MAX_RETRIES ? S().waiting : Text.fill(S().retryIn, seconds);
    $('slateFollow').textContent = Slate.follow(app.cfg.lang) + ' · ' + Slate.CHANNEL;
    $('slateKeys').textContent = S().slateKeys;
  }

  /** The test tone: once per channel per 10 minutes, a few cycles, silent as soon as the picture is back. */
  function chime() {
    var now = new Date().getTime(), Ctx = window.AudioContext || window.webkitAudioContext;
    if (!Ctx || (toneAt[playing.key] && now - toneAt[playing.key] < 600000)) return;
    toneAt[playing.key] = now;
    try {
      if (!audio) audio = new Ctx();
      var pcm = Slate.tone(), buffer = audio.createBuffer(1, pcm.length, Slate.RATE);
      buffer.getChannelData(0).set(pcm);
      sound = audio.createBufferSource(); sound.buffer = buffer; sound.loop = true; sound.connect(audio.destination);
      sound.start(0); sound.stop(audio.currentTime + 11 * Slate.REPEATS);
    } catch (e) { sound = null; }
  }
  function silence() { if (sound) { try { sound.stop(0); } catch (e) { } sound = null; } }

  function release() { video.removeAttribute('src'); video.load(); }
  function status(t) { $('status').textContent = t; }

  var osdFor = null;
  function showOsd() {
    if (!playing) return;
    $('osd').className = 'show'; $('osdTop').className = 'show';
    if ($('third').className) third(600000); // the banner says the same
    $('osdBadge').textContent = playing.vod ? S().film : 'LIVE';
    $('osdBadge').className = playing.vod ? 'film' : 'live';
    $('osdClock').textContent = U.clock(new Date().getTime());
    if (osdFor !== playing.key) { // the channel's logo, or its initials
      osdFor = playing.key;
      var box = clear($('osdLogo')), mono = el('span', 'mono', U.monogram(playing.name));
      box.appendChild(mono); U.picture(playing.logos || (playing.poster ? [playing.poster] : []), box, mono);
    }
    $('osdNum').textContent = playing.vod ? '' : numberOf(at);
    $('osdName').textContent = playing.name;
    var nn = playing.vod ? [null, null] : E.nowNext(app.guide[playing.key], new Date().getTime());
    $('osdNow').textContent = nn[0] ? U.clock(nn[0][0]) + '  ' + nn[0][2] : (playing.once ? playing.tagline : playing.cat ? S().cats[playing.cat] : S().film);
    $('osdNext').textContent = nn[1] ? S().next + ' ' + U.clock(nn[1][0]) + '  ' + nn[1][2] : '';
    var part = 0;
    if (nn[0]) part = (new Date().getTime() - nn[0][0]) / (nn[0][1] - nn[0][0]);
    if (playing.vod && video.duration) { part = video.currentTime / video.duration; $('osdNext').textContent = U.span(video.currentTime) + ' / ' + U.span(video.duration); }
    $('osdBar').hidden = !part;
    $('osdFill').style.width = Math.round(Math.max(0, Math.min(1, part)) * 100) + '%';
    $('osdHint').textContent = playing.vod ? '' : (list[0] && list[0].once ? S().playerHint : S().playerHint.replace(' · 000 ONCE', ''));
    clearTimeout(osdTimer); osdTimer = setTimeout(function () { if (!failed) $('osd').className = ''; $('osdTop').className = ''; }, 5500);
  }

  function zap(d) { if (list.length < 2) return showOsd(); var i = (at + d + list.length) % list.length; attempts = 0; start(list[i], list, i); }
  function recall() { if (previous) { var p = previous; attempts = 0; start(p.entry, p.list, p.at); } }

  function saveResume(force) {
    if (!open || !playing || !playing.vod || !video.duration || !isFinite(video.duration)) return;
    var now = new Date().getTime();
    if (video.currentTime > 0) position = video.currentTime;
    if (!(video.currentTime > 0) || (!force && now - savedAt < 5000)) return;
    savedAt = now; app.progress(playing, video.currentTime, video.duration);
  }

  function stop() {
    saveResume(true);
    clearTimeout(timer); clearTimeout(recentTimer); clearTimeout(onceTimer); clearTimeout(thirdTimer); $('third').className = ''; clearInterval(slateTimer); silence(); closePanel();
    var last = playing; open = false; failed = false; playing = null; noSongs(); release();
    document.body.className = ''; $('osdTop').className = ''; osdFor = null;
    app.stopped(last);
  }

  // ---------------------------------------------------------------- panels

  function closePanel() { panel = null; if ($('panel')) $('panel').hidden = true; }
  function openPanel(title, rows, index, side) {
    panel = { rows: rows, at: index, side: side }; $('panel').hidden = false; $('panel').className = side; $('panelTitle').textContent = title; drawPanel();
  }
  function drawPanel() {
    var box = clear($('panelList')), from = Math.max(0, Math.min(panel.at - 5, panel.rows.length - 11));
    panel.rows.slice(from, from + 11).forEach(function (r, k) {
      var i = from + k, d = el('div', 'item' + (i === panel.at ? ' focus' : ''));
      add(d, el('span', 'title', r.label), r.sub ? el('span', 'sub', r.sub) : null);
      d.onclick = function () { panel.at = i; r.ok(); };
      box.appendChild(d);
    });
  }
  function channelPanel() {
    var now = new Date().getTime();
    openPanel(S().channels, list.map(function (e, i) {
      var nn = E.nowNext(app.guide[e.key], now);
      return { label: numberOf(i) + '  ' + e.name, sub: nn[0] ? nn[0][2] : '', ok: function () { attempts = 0; start(list[i], list, i); } };
    }), at, 'left');
  }
  function optionPanel(index) {
    var rows = [];
    if (playing.streams.length > 1) rows.push({ label: Text.fill(S().source, source + 1, playing.streams.length), ok: function () { source = (source + 1) % playing.streams.length; attempts = 0; var keep = panel.at; tune(); optionPanel(keep); } });
    if (!playing.vod) rows.push({ label: app.isFav(playing.key) ? S().favDel : S().favAdd, ok: function () { app.toggleFav(playing.key); optionPanel(panel.at); } });
    rows.push({ label: Text.fill(S().aspect, S()['aspect_' + (app.cfg.aspect || 'fit')]), ok: function () { cycleAspect(); optionPanel(panel.at); } });
    var audioTracks = video.audioTracks, texts = video.textTracks;
    if (audioTracks && audioTracks.length > 1) rows.push({ label: Text.fill(S().audio, trackName(audioTracks, enabledAudio(audioTracks))), ok: function () { nextAudio(audioTracks); optionPanel(panel.at); } });
    if (texts && texts.length) rows.push({ label: Text.fill(S().subtitles, shownText(texts) < 0 ? S().off : trackName(texts, shownText(texts))), ok: function () { nextText(texts); optionPanel(panel.at); } });
    rows.push({ label: Text.fill(S().sleep, app.sleepLabel()), ok: function () { app.cycleSleep(); optionPanel(panel.at); } });
    if (!playing.vod && app.guide[playing.key]) rows.push({ label: S().schedule, ok: function () { schedulePanel(); } });
    rows.push({ label: S().exitPlayer, ok: stop });
    openPanel(S().options, rows, Math.min(index || 0, rows.length - 1), 'right');
  }
  function schedulePanel() {
    var now = new Date().getTime();
    var rows = (app.guide[playing.key] || []).filter(function (p) { return p[1] > now; }).map(function (p) {
      return { label: U.clock(p[0]) + '  ' + p[2], sub: app.isReminded(playing.key, p[0]) ? '⏰ ' + S().reminded : '', ok: function () { if (p[0] > now) { app.toggleReminder(playing, p); var keep = panel.at; schedulePanel(); panel.at = keep; drawPanel(); } } };
    });
    openPanel(S().schedule, rows, 0, 'right');
  }

  // ---------------------------------------------------------------- picture shape, audio and subtitles

  var FIT = { fit: 'contain', fill: 'fill', zoom: 'cover' };
  function applyAspect() { if (root.TahoeTV) root.TahoeTV.aspect(app.cfg.aspect); video.style.objectFit = FIT[app.cfg.aspect] || 'contain'; }
  function cycleAspect() {
    var order = ['fit', 'fill', 'zoom'];
    app.cfg.aspect = order[(order.indexOf(app.cfg.aspect) + 1) % order.length];
    app.saveCfg(); applyAspect();
  }
  function trackName(tracks, i) { var t = tracks[i]; return t ? (t.label || t.language || Text.fill(S().track, i + 1)) : '-'; }
  function enabledAudio(tracks) { for (var i = 0; i < tracks.length; i++) if (tracks[i].enabled) return i; return 0; }
  function nextAudio(tracks) { var n = (enabledAudio(tracks) + 1) % tracks.length; for (var i = 0; i < tracks.length; i++) tracks[i].enabled = i === n; }
  function shownText(tracks) { for (var i = 0; i < tracks.length; i++) if (tracks[i].mode === 'showing') return i; return -1; }
  function nextText(tracks) { var n = shownText(tracks) + 1; for (var i = 0; i < tracks.length; i++) tracks[i].mode = i === n ? 'showing' : 'disabled'; } // past the last one: off

  var digits = '', digitTimer = 0;
  function number(d) {
    digits = (digits + d).slice(-4); app.toast(digits); clearTimeout(digitTimer);
    digitTimer = setTimeout(function () {
      var typed = digits, n = +digits - (list[0].once ? 0 : 1); digits = '';
      if (!open) return;
      if (typed === '0') return recall();
      if (+typed === 0) { if (app.live[0] && app.live[0].once) { attempts = 0; start(app.live[0], app.live, 0); } return; }
      if (n >= 0 && n < list.length) { attempts = 0; start(list[n], list, n); }
    }, digits === '0' ? 900 : 1400);
  }

  function key(k) {
    if (panel) {
      if (k === KEY.BACK || (panel.side === 'left' && k === KEY.RIGHT) || (panel.side === 'right' && k === KEY.LEFT)) return closePanel();
      if (k === KEY.UP || k === KEY.DOWN) { panel.at = (panel.at + (k === KEY.UP ? -1 : 1) + panel.rows.length) % panel.rows.length; return drawPanel(); }
      if (k === KEY.CH_UP || k === KEY.CH_DOWN) { panel.at = Math.max(0, Math.min(panel.rows.length - 1, panel.at + (k === KEY.CH_UP ? -11 : 11))); return drawPanel(); }
      if (k === KEY.OK && panel.rows[panel.at]) return panel.rows[panel.at].ok();
      return;
    }
    if (k === KEY.BACK || k === KEY.STOP) return stop();
    if (off) return k === KEY.OK ? askNet() : undefined; // no way in without internet
    if (k === KEY.CH_UP || k === KEY.UP) return zap(playing.vod ? -1 : 1);
    if (k === KEY.CH_DOWN || k === KEY.DOWN) return zap(playing.vod ? 1 : -1);
    if (k === KEY.OK) {
      if (failed) { tries = 0; attempts = 0; delete toneAt[playing.key]; return tune(); }
      if (playing.vod) { if (video.paused) play(); else video.pause(); }
      return showOsd();
    }
    if (playing.vod && (k === KEY.LEFT || k === KEY.RIGHT)) { video.currentTime = Math.max(0, video.currentTime + (k === KEY.LEFT ? -10 : 10)); return showOsd(); }
    if (k === KEY.LEFT) return channelPanel();
    if (k === KEY.RIGHT || k === KEY.GREEN) return optionPanel(0);
    if (k === KEY.YELLOW) return recall();
    if (k === KEY.RED && !playing.vod) return app.toggleFav(playing.key);
    if ((k === KEY.PLAY || k === KEY.PAUSE) && root.TahoeTV && root.TahoeTV.playing()) return root.TahoeTV.pause(k === KEY.PAUSE);
    if ((k === KEY.PLAY || k === KEY.PAUSE) && tellSongs(k === KEY.PLAY ? 'play' : 'pause')) return;
    if (k === KEY.PLAY) { if (playing.once && video.paused) onceSeek(); if (timeshift) { timeshift = false; synced = false; play(); return; } return play(); } // back to the chosen distance from live
    if (k === KEY.PAUSE) { if (!playing.vod) timeshift = true; return video.pause(); }
    if (k >= 48 && k <= 57) return number(k - 48);
    showOsd();
  }

  /** Keeps a live channel at the chosen distance from live (Realtime / Standard / Stable): lined up once it plays, and
   *  brought back when stalls have pushed it well past that distance. Never after the viewer paused. Streams whose
   *  window the TV does not expose (no seekable range) are left as they are. */
  function keepLatency(first) {
    if (!playing || playing.vod || playing.once || timeshift || video.paused || !video.seekable || !video.seekable.length) return false;
    var now = Date.now();
    if (!first && now - driftAt < 30000) return true;
    var s = video.seekable, last = s.length - 1, end = s.end(last); // one range: a gap between ranges is not seekable
    var url = playing.streams[source], batch = U.store.get('lag', {})[url] || 0;
    var target = Math.max((L.LATENCY[app.cfg.latency] || L.LATENCY.standard) + L.lateBy(U.store.get('late', {}), url, now), batch); // a feed that stalls, or sends in batches, plays further back
    var b = video.buffered, ahead = b.length ? b.end(b.length - 1) - video.currentTime : 0;
    if (!first && !L.mayJump(dry, end - video.currentTime, target, now, ahead)) return true;
    var to = L.liveSeek(s.start(last), end, video.currentTime, target, first);
    if (to !== null && isFinite(to)) { driftAt = seekAt = now; try { video.currentTime = to; } catch (e) { } }
    return true;
  }

  /** The feed's server stopped adding segments. Some add them in batches (e.g. five minutes at once): a player near
   *  the live edge runs dry until the next batch. The first time, such a feed is played that far behind (the distance
   *  is remembered for it), so the next batch lands before the buffer ends. A feed that still runs dry, twice in ten
   *  minutes, gives way to the channel's next one, which is then tried first for half an hour. */
  function frozen() {
    var b = video.buffered, t = Date.now();
    if (!L.feedFrozen(feed, b.length ? b.end(b.length - 1) : 0, video.currentTime, t)) return false;
    var url = playing.streams[source], lag = U.store.get('lag', {});
    if (!lag[url] && video.seekable && video.seekable.length) {
      lag[url] = L.BATCH_LAG; U.store.set('lag', L.trimMap(lag, 60));
      feed.end = 0; feed.since = t; synced = keepLatency(true); // step back inside the window now; the rebuilt buffer starts a fresh watch
      return true;
    }
    var froze = U.store.get('froze', {});
    if (L.noteFreeze(froze, url, t) && playing.streams.length > 1) {
      var slow = U.store.get('slow', {}); slow[url] = t; U.store.set('slow', L.trimMap(slow, 60));
      froze[url] = []; source = (source + 1) % playing.streams.length;
    }
    U.store.set('froze', L.trimMap(froze, 60));
    tune();
    return true;
  }

  function init(a) {
    app = a; video = $('video'); applyAspect();
    window.addEventListener('message', function (e) { var f = $('songs').firstChild; if (!open || !f || e.source !== f.contentWindow) return; if (e.data === 'once:up') { clearTimeout(timer); attempts = 0; songsUp = songsHere = true; } else if (e.data === 'once:fail' || e.data === 'once:skip') { clearTimeout(timer); songsFail(e.data === 'once:skip'); } });
    video.addEventListener('playing', function () {
      up();
      if (!playingAt) playingAt = Date.now();
      if (!synced) synced = keepLatency(true); // no window yet: the watchdog tries again
    });
    video.addEventListener('loadedmetadata', function () { if (playing && playing.once) return onceSeek(); if (resumeAt > 0 && resumeAt < video.duration - 5) video.currentTime = resumeAt; resumeAt = 0; });
    video.addEventListener('timeupdate', function () { saveResume(false); });
    video.addEventListener('waiting', function () {
      if (!open || failed) return;
      status('…');
      var t = Date.now();
      if (!playing || playing.vod || playing.once || timeshift || !playingAt || t - playingAt < 10000 || t - seekAt < 10000) return; // a start or a jump, not a slow connection
      var late = U.store.get('late', {});
      if (L.noteStall(dry, late, playing.streams[source], t)) U.store.set('late', L.trimMap(late, 60));
    });
    video.addEventListener('error', function () { if (video.getAttribute('src')) next(); });
    video.addEventListener('ended', function () {
      if (!open) return;
      if (playing.once) { attempts = 1; source = 1; return tune(); } // shorter than its slot: the loop until the next one
      if (!playing.vod) return next();
      saveResume(true);
      if (at + 1 < list.length) zap(1); else stop();
    });
    watchdog = setInterval(function () { // a live picture that stops moving for 20 s is reconnected on the next feed
      if (!open || failed || video.paused || !video.currentTime) return;
      var b = video.buffered, got = b.length ? b.end(b.length - 1) : 0; // still loading, only slowly: a reconnect would throw that away
      if (video.currentTime === lastTime && got > loaded + 0.2 && ++slow < 12) { // at most a minute
        loaded = got; return; }
      loaded = got; if (video.currentTime !== lastTime) slow = 0;
      if (video.currentTime === lastTime) { if (++stuck >= 4) { stuck = 0; if (!playing.vod && playing.streams.length > 1) source = (source + 1) % playing.streams.length; tune(); } }
      else stuck = 0;
      lastTime = video.currentTime;
      if (playing.once) return;
      if (!playing.vod && frozen()) return;
      if (synced) keepLatency(false); else synced = keepLatency(true);
    }, 5000);
    document.addEventListener('visibilitychange', function () { // another app on top: let go of the stream
      if (!open) return;
      if (document.hidden) { saveResume(true); clearTimeout(timer); clearInterval(slateTimer); silence(); if (playing.vod) video.pause(); else { noSongs(); release(); } }
      else if (playing.vod) play(); else { attempts = 0; tune(); }
    });
    video.onclick = function () { if (open) showOsd(); };
    window.addEventListener('blur', function () { // a click into the web player takes the remote's keys with it: take them back
      setTimeout(function () { var f = $('songs').firstChild; if (open && f && document.activeElement === f) { f.blur(); window.focus(); showOsd(); } }, 600);
    });
  }

  root.TahoePlayer = { init: init, start: function (e, l, i) { attempts = 0; start(e, l, i); }, stop: stop, key: key, isOpen: function () { return open; }, current: function () { return playing; }, playingPicture: function () { return open && !failed && (!video.paused || !$('songs').hidden); } };
})(this);
