/* What ONCE does differently on a Samsung TV (Tizen): the remote's keys, leaving the app, and Samsung's own player
 * (AVPlay) for live channels. Everything else is the webOS app, whose scripts look for window.TahoeTV. ES5. */
(function (root) {
  'use strict';
  var KEYS = ['0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'ChannelUp', 'ChannelDown', 'MediaPlay', 'MediaPause', 'MediaPlayPause',
    'MediaStop', 'ColorF0Red', 'ColorF1Green', 'ColorF2Yellow', 'ColorF3Blue'];
  var SAME = { 10009: 461, 427: 33, 428: 34 }; // Back, ChannelUp and ChannelDown under the codes the app knows
  var MODES = { fit: 'PLAYER_DISPLAY_MODE_LETTER_BOX', fill: 'PLAYER_DISPLAY_MODE_FULL_SCREEN', zoom: 'PLAYER_DISPLAY_MODE_AUTO_ASPECT_RATIO' };
  var run = 0, on = null, screen_ = null, watch = 0, time = -1, moved = 0, started = false, paused = false, mode = 'fit';

  function av() { return root.webapis && root.webapis.avplay; }
  function quiet(f) { try { return f(); } catch (e) { return undefined; } } // AVPlay throws when it is in another state
  function bare(is) { var c = document.documentElement.classList; if (is) c.add('avplay'); else c.remove('avplay'); }

  quiet(function () { root.tizen.tvinputdevice.registerKeyBatch(KEYS); });
  /* AVPlay draws underneath the page: nothing with a background may lie over it. */
  var css = document.createElement('style');
  css.textContent = 'html.avplay, html.avplay body, html.avplay #player, html.avplay #songs { background: transparent !important; } html.avplay #app, html.avplay #video, html.avplay #preview { visibility: hidden; }';
  document.documentElement.appendChild(css);

  function close() {
    run++; clearInterval(watch); on = null; time = -1; started = paused = false; bare(false);
    if (screen_ && screen_.parentNode) screen_.parentNode.removeChild(screen_);
    screen_ = null;
    if (av()) { quiet(function () { av().stop(); }); quiet(function () { av().close(); }); }
  }

  root.TahoeTV = {
    platform: 'tizen', title: 'Samsung Tizen (alpha)', file: 'ONCE-Tizen-alpha.wgt',
    /** The key as the app knows it. */
    key: function (k) {
      if (k === 10252) { var v = document.getElementById('video'); return paused || (!on && v && v.paused) ? 415 : 19; } // one key for both
      return SAME[k] || k;
    },
    exit: function () { quiet(function () { root.tizen.application.getCurrentApplication().exit(); }); },
    model: function () { return quiet(function () { return root.webapis.productinfo.getModel(); }) || ''; },
    /** Live streams go to AVPlay: it plays HLS and DASH on every model and can say which app is asking, which some
     *  channels want. Films and channel 000's files stay in the page's own player. */
    plays: function (url) { return !!av() && !/\.(mp4|m4v|webm|mkv|mov|mp3|m4a)(\?|$)/i.test(url); },
    /** Plays [url] inside [box]; [agent] is the User-Agent the playlist asks for, if any. events: up(), fail(), end(). */
    open: function (url, agent, box, events) {
      close();
      var mine = ++run, a = av();
      function live(f) { return function (x) { if (mine === run) f(x); }; }
      var fail = live(function () { var e = events; close(); e.fail(); });
      on = events; moved = Date.now();
      screen_ = document.createElement('object');
      screen_.type = 'application/avplayer';
      screen_.style.cssText = 'position:absolute;left:0;top:0;width:1920px;height:1080px';
      box.appendChild(screen_); bare(true);
      try {
        a.open(url);
        if (agent) quiet(function () { a.setStreamingProperty('USER_AGENT', agent); });
        a.setListener({
          oncurrentplaytime: live(function (ms) {
            if (ms === time) return;
            time = ms; moved = Date.now();
            if (!started) { started = true; events.up(); }
          }),
          onstreamcompleted: live(function () { close(); events.end(); }),
          onerror: fail
        });
        a.setDisplayRect(0, 0, 1920, 1080);
        quiet(function () { a.setDisplayMethod(MODES[mode]); });
        a.prepareAsync(live(function () { quiet(function () { a.play(); }); }), fail);
      } catch (e) { setTimeout(fail, 0); return; }
      watch = setInterval(live(function () { // a picture that stands still for 20 s has stopped
        if (paused) moved = Date.now(); else if (started && Date.now() - moved > 20000) fail();
      }), 5000);
    },
    close: close,
    playing: function () { return !!on; },
    pause: function (yes) { paused = yes; quiet(function () { if (yes) av().pause(); else av().play(); }); },
    aspect: function (m) { mode = MODES[m] ? m : 'fit'; if (on) quiet(function () { av().setDisplayMethod(MODES[mode]); }); }
  };
})(window);
