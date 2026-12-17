/* Errors to the ONCE team, like the Android apps do: an uncaught script error is sent once to /api/devices/report (the Admin
 * "Issues & logs" page) with the last lines of this run's log. Before this, webOS problems never reached anyone.
 * Only the error, its stack, the app version and the TV model go out: no names, places or playlists. Off in Settings. ES5. */
(function (root) {
  'use strict';
  var URL = 'https://once.kousozo.tech/api/devices/report';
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
  function model() { var m = navigator.userAgent.match(/Web0S[^)]*|webOS[^)]*/i); return (m ? m[0] : navigator.userAgent).slice(0, 80); }

  /** Sends [message] once per run (and at most 5 different ones), with this run's log. */
  function send(kind, message, stack) {
    var key = String(message).slice(0, 120);
    if (!enabled() || sent[key] || count >= 5) return;
    sent[key] = 1; count++;
    var body = {
      device_id: deviceId(), kind: kind, app_role: 'tv_home', platform: 'webos',
      app_version: version(),
      device_model: model(), os_version: '', message: String(message).slice(0, 500),
      log: lines.join('\n') + (stack ? '\n' + String(stack).slice(0, 4000) : '')
    };
    try {
      var x = new XMLHttpRequest();
      x.open('POST', URL, true); x.timeout = 15000;
      x.setRequestHeader('Content-Type', 'application/json');
      x.send(JSON.stringify(body));
    } catch (e) { }
  }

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
