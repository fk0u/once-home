/* The immersive background: the focused channel plays silently behind the pages (after a short pause, so moving through a
 * list doesn't start every channel), or the focused film's poster. Only one video decoder is used at a time: the preview is
 * let go before the player starts. ES5. */
(function (root) {
  'use strict';
  var U = root.TahoeUi, $ = U.$;
  var app, video, wanted = null, current = null, timer = 0, poster = '';

  function body(name, on) { var c = document.body.classList; if (on) c.add(name); else c.remove(name); }

  function show(entry) {
    if (root.TahoeTV || !app.cfg.preview || !entry || !entry.streams || entry.vod || document.hidden) return stop();
    setPoster('');
    if (current && current.key === entry.key) return;
    clearTimeout(timer); wanted = entry;
    timer = setTimeout(function () {
      if (wanted !== entry || root.TahoePlayer.isOpen()) return;
      var good = U.store.get('good', {})[entry.key], feeds = entry.streams.filter(function (u) { return !root.TahoeLib.isOfficial(u); });
      if (!feeds.length) return; // a broadcaster's own player is for watching, not for behind a list
      current = entry;
      if (entry.once) return once(true);
      video.loop = false;
      video.src = good && feeds.indexOf(good) >= 0 ? good : feeds[0];
      video.load();
      var p = video.play(); if (p && p['catch']) p['catch'](function () { });
    }, 1300);
  }

  /** Channel 000 behind the pages: what is on now, followed when the programme changes; the loop if its file won't open. */
  var broken = '';
  function once(again) {
    if (!current || !current.once) return;
    var D = root.TahoeData, url = D.onceStreams()[0];
    if (url === broken || D.isSong(url)) url = D.ONCE_LOOP;
    if (!again && video.getAttribute('src') === url) return;
    video.loop = url === D.ONCE_LOOP;
    video.src = url; video.load();
    var p = video.play(); if (p && p['catch']) p['catch'](function () { });
  }

  function stop() {
    clearTimeout(timer); wanted = null;
    if (current) { current = null; video.removeAttribute('src'); video.load(); }
    body('previewing', false);
  }

  /** A film's poster as the backdrop instead of a channel ('' = none). */
  function setPoster(url) {
    if (url) stop();
    if (url === poster) return;
    poster = url;
    var b = $('backdrop');
    if (url) { b.style.backgroundImage = 'url("' + url.replace(/"/g, '%22') + '")'; body('backdropped', true); }
    else body('backdropped', false);
  }

  function init(a) {
    app = a; video = $('preview'); video.muted = true; video.volume = 0;
    video.addEventListener('playing', function () { if (current) body('previewing', true); });
    video.addEventListener('loadedmetadata', function () { // channel 000: the same second as every other TV
      var at = current && current.once ? root.TahoeData.onceOffset(video.getAttribute('src')) : 0;
      if (at > 1 && at < video.duration - 1 && isFinite(video.duration)) video.currentTime = at;
    });
    video.addEventListener('ended', function () { once(true); });
    video.addEventListener('error', function () {
      var src = video.getAttribute('src');
      if (current && current.once && src && src !== root.TahoeData.ONCE_LOOP) { broken = src; return once(true); }
      if (current) { current = null; body('previewing', false); }
    });
    document.addEventListener('visibilitychange', function () { if (document.hidden) stop(); });
  }

  root.TahoePreview = { init: init, show: show, stop: stop, once: function () { once(false); }, poster: setPoster, clear: function () { stop(); setPoster(''); } };
})(this);
