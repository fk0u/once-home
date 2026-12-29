/* Errors to the ONCE team, like the Android apps do: an uncaught script error is sent once to /api/devices/report (the Admin
 * "Issues & logs" page) with the last lines of this run's log. Before this, webOS problems never reached anyone.
 * Only the error, its stack, recent warnings, the app version and the TV model go out: no names, places or playlists.
 * Off in Settings. Calls carry the device's signed token, like the Android apps (/api/devices/register). ES5. */
(function (root) {
  'use strict';
  var API = 'https://once.kousozo.tech/api/devices/';
  var lines = [], sent = {}, count = 0;

  function now() { var d = new Date(); return d.toISOString().replace('T', ' ').slice(0, 19); }
  function log(level, text) { lines.push(now() + ' [' + level + '] ' + String(text).slice(0, 400)); if (lines.length > 120) lines.shift(); }
  function enabled() { try { var c = JSON.parse(localStorage.getItem('tahoe.cfg') || 'null'); return !c || c.crashReports !== false; } catch (e) { return true; } }
  function deviceId() {
    var id = localStorage.getItem('once.device_id');
    if (!id || id.length < 8) {
      id = 'webos-' + Date.now().toString(36) + '-' + Math.random().toString(36).slice(2, 10);
      try { localStorage.setItem('once.device_id', id); } catch (e) { }
    }
    return id;
  }
  function version() { try { return JSON.parse(localStorage.getItem('tahoe.seenVersion')) || ''; } catch (e) { return ''; } }
  /** The TV's model name from webOS's own device info (e.g. "OLED55C1PVB"); the user agent only says "Web0S". */
  function model() {
    if (root.TahoeTV && root.TahoeTV.model()) return root.TahoeTV.model().slice(0, 80);
    var info = null;
    try { info = JSON.parse((root.webOSSystem && root.webOSSystem.deviceInfo) || (root.PalmSystem && root.PalmSystem.deviceInfo) || 'null'); } catch (e) { }
    var name = info && (info.modelName || info.modelNameAscii);
    return String(name || (navigator.userAgent.match(/Web0S[^)]*|webOS[^)]*/i) || [navigator.userAgent])[0]).slice(0, 80);
  }
  function os() {
    try { var i = JSON.parse((root.webOSSystem && root.webOSSystem.deviceInfo) || (root.PalmSystem && root.PalmSystem.deviceInfo) || 'null'); return i && i.platformVersion ? 'webOS ' + i.platformVersion : ''; } catch (e) { return ''; }
  }
  function post(path, body, headers, done) {
    try {
      var x = new XMLHttpRequest();
      x.open('POST', API + path, true); x.timeout = 15000;
      x.setRequestHeader('Content-Type', 'application/json');
      for (var k in headers) if (headers.hasOwnProperty(k)) x.setRequestHeader(k, headers[k]);
      x.onload = function () { var j = null; try { j = JSON.parse(x.responseText); } catch (e) { } if (done) done(x.status, j); };
      x.onerror = x.ontimeout = function () { if (done) done(0, null); };
      x.send(JSON.stringify(body));
    } catch (e) { if (done) done(0, null); }
  }
  /** The server's signed token for this TV ("<id> <token>" in storage), registering once when there is none. */
  function token(id, done) {
    var saved = (localStorage.getItem('once.device_token') || '').split(' ');
    if (saved.length === 2 && saved[0] === id && saved[1]) return done(saved[1]);
    post('register', { device_id: id, app_version: version() }, {}, function (status, j) {
      var t = j && j.device_token;
      if (t) { try { localStorage.setItem('once.device_token', id + ' ' + t); } catch (e) { } }
      done(t || '');
    });
  }

  /** Sends [message] once per run (and at most 5 different ones), with this run's log. */
  function send(kind, message, stack) {
    var key = String(message).slice(0, 120);
    if (!enabled() || sent[key] || count >= 5) return;
    sent[key] = 1; count++;
    var body = {
      device_id: deviceId(), kind: kind, app_role: 'tv_home', platform: root.TahoeTV ? root.TahoeTV.platform : 'webos',
      app_version: version(),
      device_model: model(), os_version: os(), message: String(message).slice(0, 500),
      log: lines.join('\n') + (stack ? '\n' + String(stack).slice(0, 4000) : '')
    };
    var send1 = function (retry) {
      token(body.device_id, function (t) {
        var h = { 'X-Once-Device': body.device_id, 'X-Once-App': 'tv_home/' + body.app_version };
        if (t) h['X-Once-Token'] = t;
        post('report', body, h, function (status) {
          if (status === 401 && retry) { try { localStorage.removeItem('once.device_token'); } catch (e) { } send1(false); } // the server's secret changed
        });
      });
    };
    send1(true);
  }

  // the app's own warnings and errors go into the report's log (they are what explains a crash)
  ['warn', 'error'].forEach(function (level) {
    var c = root.console, orig = c && c[level];
    if (!orig) return;
    c[level] = function () {
      try { log(level, Array.prototype.slice.call(arguments).map(function (a) { return a && a.message ? a.message : String(a); }).join(' ')); } catch (e) { }
      return orig.apply(c, arguments);
    };
  });

  root.addEventListener('error', function (ev) {
    if (!ev || !ev.message) return; // a broken <img>/<video> source: not a script error
    var where = (ev.filename || '').replace(/^.*\//, '') + ':' + (ev.lineno || 0);
    log('error', ev.message + ' @ ' + where);
    send('crash', ev.message + ' @ ' + where, ev.error && ev.error.stack);
  });
  root.addEventListener('unhandledrejection', function (ev) {
    var r = ev && ev.reason, msg = r && r.message ? r.message : String(r);
    log('error', 'promise: ' + msg);
    send('crash', 'promise: ' + msg, r && r.stack);
  });

  root.TahoeReport = { log: log, send: send };
})(this);
