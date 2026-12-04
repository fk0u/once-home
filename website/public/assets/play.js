(() => {
  'use strict';
  const $ = (s) => document.querySelector(s);
  const store = { get(k) { try { return localStorage.getItem(k); } catch { return null; } }, set(k, v) { try { localStorage.setItem(k, v); } catch {} } };
  const qs = new URLSearchParams(location.search);
  let pid = store.get('arcade.pid');
  if (!pid) { pid = 'p' + Array.from(crypto.getRandomValues(new Uint8Array(12)), (b) => b.toString(16).padStart(2, '0')).join(''); store.set('arcade.pid', pid); }
  $('#code').value = (qs.get('c') || store.get('arcade.code') || '').toUpperCase().slice(0, 6);
  $('#name').value = store.get('arcade.name') || '';
  if ($('#code').value.length === 6) $('#name').focus();

  let code = '', es = null, retry = 0, last = null;
  const view = $('#view');
  const buzz = (ms) => { try { navigator.vibrate && navigator.vibrate(ms); } catch {} };

  // ---- sending: sticks are throttled to ~20/s and only the newest value is sent
  let inflight = false, queued = null;
  function send(o) {
    if (!code) return;
    if (o.t === 'stick' || o.t === 'tilt') { queued = o; if (inflight) return; o = queued; queued = null; }
    inflight = true;
    fetch(`/api/arcade/play/send?code=${code}&pid=${pid}`, { method: 'POST', body: JSON.stringify(o), keepalive: true })
      .catch(() => {}).finally(() => { inflight = false; if (queued) setTimeout(() => queued && send(queued), 45); });
  }

  function join() {
    const c = $('#code').value.trim().toUpperCase(), n = $('#name').value.trim();
    if (!/^[A-Z2-9]{6}$/.test(c)) { $('#err').textContent = 'Kode room terdiri dari 6 huruf/angka.'; return; }
    if (!n) { $('#err').textContent = 'Isi nama dulu.'; return; }
    store.set('arcade.code', c); store.set('arcade.name', n);
    code = c; $('#err').textContent = '';
    $('#me').textContent = n;
    try { screen.orientation && screen.orientation.lock && screen.orientation.lock('landscape').catch(() => {}); } catch {}
    connect(n);
  }
  $('#go').onclick = join;
  $('#name').onkeydown = $('#code').onkeydown = (e) => { if (e.key === 'Enter') join(); };
  $('#code').oninput = (e) => { e.target.value = e.target.value.toUpperCase().replace(/[^A-Z0-9]/g, ''); };

  function connect(name) {
    if (es) es.close();
    es = new EventSource(`/api/arcade/play?code=${code}&pid=${pid}&name=${encodeURIComponent(name)}`);
    let opened = false;
    es.addEventListener('hello', (e) => {
      opened = true; retry = 0;
      document.body.classList.add('joined');
      $('#join').classList.remove('on'); $('#bar').classList.add('on'); view.classList.add('on');
      net(true);
      if (!JSON.parse(e.data).host) show({ v: 'wait', text: 'Menunggu TV...' });
      else if (!last) show({ v: 'wait', text: 'Tersambung. Lihat layar TV.' });
    });
    es.addEventListener('msg', (e) => { try { show(JSON.parse(e.data)); } catch {} });
    es.addEventListener('host', (e) => { if (!JSON.parse(e.data).online) show({ v: 'wait', text: 'TV terputus, menunggu...' }); });
    es.addEventListener('closed', () => { es.close(); back('Room sudah ditutup.'); });
    es.onerror = () => {
      net(false);
      if (!opened) {
        es.close();
        fetch(`/api/arcade/play?code=${code}&pid=${pid}`, { method: 'HEAD' }).catch(() => null).then((r) => {
          if (r && r.status === 404) back('Room tidak ditemukan. Cek kode di TV.');
          else if (r && r.status === 409) back('Room penuh (maks. 8 pemain).');
          else setTimeout(() => connect(name), Math.min(8000, 800 * ++retry));
        });
      }
    };
  }
  function back(msg) { code = ''; document.body.classList.remove('joined'); view.classList.remove('on'); $('#bar').classList.remove('on'); $('#join').classList.add('on'); $('#err').textContent = msg; }
  function net(ok) { const n = $('#net'); n.textContent = ok ? 'Terhubung' : 'Menyambung ulang...'; n.classList.toggle('off', !ok); }


  // ---- tilt steering. Ported from GTA Times Square's phone/tilt.js (MIT, Copyright (c) 2026 Patrick Sun,
  // https://github.com/pattssun/GTA-Times-Square): gravity in the phone's frame from beta/gamma (no compass, so no
  // drift), which end is the right hand's, a dead zone for tremor, a slowly re-learned resting angle, full lock at 25 deg.
  const DEG = Math.PI / 180;
  const clampN = (v, a, b) => (v < a ? a : v > b ? b : v);
  const TILT = { DEAD: 2.5, FULL: 25, SIDE_ON: 0.2, SIDE_SWAP: 0.45, HEAL_BAND: 4.5, HEAL_TAU: 6, SETTLE_S: 2, SETTLE_TAU: 0.6, STALE_MS: 450 };
  const tilt = { side: 0, steer: 0, bias: 0, age: 0, at: -Infinity, n: 0, raw: 0, on: false,
    sample(beta, gamma, now) {
      const b = beta * DEG, g0 = gamma * DEG;
      const g = { x: Math.cos(b) * Math.sin(g0), y: -Math.sin(b), z: -Math.cos(b) * Math.cos(g0) };
      if (!Number.isFinite(g.x) || !Number.isFinite(g.y)) return;
      const dt = this.n ? clampN((now - this.at) / 1000, 0, 0.1) : 0;
      this.at = now; this.n++;
      if (Math.abs(g.x) > (this.side ? TILT.SIDE_SWAP : TILT.SIDE_ON)) { const sd = g.x > 0 ? 1 : -1; if (sd !== this.side) { this.side = sd; this.bias = 0; this.age = 0; } }
      if (!this.side) { this.steer = 0; return; }
      const raw = this.raw = Math.asin(clampN(this.side * g.y, -1, 1)) / DEG;
      this.age += dt;
      const corrected = raw - this.bias;
      if (Math.abs(corrected) < TILT.HEAL_BAND) this.bias += Math.min(1, dt / (this.age < TILT.SETTLE_S ? TILT.SETTLE_TAU : TILT.HEAL_TAU)) * (raw - this.bias);
      const a = Math.abs(corrected);
      this.steer = a <= TILT.DEAD ? 0 : Math.sign(corrected) * Math.min(1, (a - TILT.DEAD) / (TILT.FULL - TILT.DEAD));
    },
    live(now) { return this.side !== 0 && now - this.at < TILT.STALE_MS; },
    recentre() { this.bias = this.raw || 0; this.age = 0; },
  };
  let tiltListening = false, tiltTimer = null;
  function startTilt(done) {
    const go = () => {
      if (!tiltListening) {
        tiltListening = true;
        window.addEventListener('deviceorientation', (e) => { if (e.beta != null && e.gamma != null) tilt.sample(e.beta, e.gamma, performance.now()); });
      }
      tilt.on = true; done && done(true);
    };
    const D = window.DeviceOrientationEvent;
    if (D && typeof D.requestPermission === 'function') D.requestPermission().then((r) => (r === 'granted' ? go() : done && done(false))).catch(() => done && done(false));
    else if (D) go(); else done && done(false);
  }

  // ---- layouts sent by the TV
  const el = (tag, cls, text) => { const e = document.createElement(tag); if (cls) e.className = cls; if (text != null) e.textContent = text; return e; };
  function show(m) {
    if (m.buzz) buzz(m.buzz);
    if (m.color) { document.documentElement.style.setProperty('--me', m.color); }
    if (m.name) $('#me').textContent = m.name;
    if (m.profile) {
      prof = m.profile;
      // first time this seat hears from the TV: bring back the look saved on this phone
      if (!synced) { synced = true; try { const saved = JSON.parse(store.get('arcade.look') || 'null'); if (saved && (saved.hat !== prof.hat || saved.eyes !== prof.eyes || saved.color !== prof.color)) send({ t: 'profile', hat: saved.hat, eyes: saved.eyes, color: saved.color }); } catch {} } if ($('#chr').classList.contains('on')) drawChr(); }
    if (!m.v) return;
    last = m;
    view.replaceChildren();
    const f = L[m.v] || L.wait;
    f(m);
  }
  const CARD_COLORS = ['#ef4444', '#3b82f6', '#22c55e', '#eab308', '#1f2937'];
  const CARD_LABEL = { skip: '\u2298', rev: '\u21c4', wild: '\u2726', '+2': '+2', '+4': '+4' };
  const PIECE = { K: '\u265a', Q: '\u265b', R: '\u265c', B: '\u265d', N: '\u265e', P: '\u265f' };
  const GAME_COLORS = { city: '#ca8a04', bounce: '#0891b2', paint: '#db2777', kitchen: '#ea580c', shooter: '#e11d48', arcade: '#7c3aed', cards: '#dc2626', chess: '#a16207', tycoon: '#16a34a', quiz: '#f59e0b', reflex: '#16a34a', sumo: '#e11d48', race: '#9333ea', football: '#15803d', tank: '#65a30d', rally: '#ea580c', brawl: '#ca8a04' };
  const L = {
    wait(m) { const w = el('div', 'center'); w.style.cssText = 'display:flex;width:100%;'; w.append(el('h1', '', m.text || 'Lihat layar TV')); if (m.sub) w.append(el('div', 'dim', m.sub)); view.append(w); },
    lobby(m) {
      const box = el('div', 'lobby'), games = el('div', 'games'), side = el('div', 'side');
      (m.games || []).forEach((g) => {
        const b = el('button', 'g' + (m.pick === g.id ? ' sel' : ''));
        b.style.background = GAME_COLORS[g.id] || '#334155';
        b.append(el('b', '', g.name), el('span', '', g.desc || ''));
        if (g.votes) b.append(el('div', 'votes', g.votes + ' suara'));
        b.onclick = () => { send({ t: 'pick', game: g.id }); buzz(15); };
        games.append(b);
      });
      side.append(el('div', 'dim', m.lead ? 'Kamu pemandu room. Pilih game lalu mulai.' : 'Pilih game untuk memberi suara.'));
      if (m.lead) { const s = el('button', 'btn', 'Mulai'); s.disabled = !m.pick; s.style.opacity = m.pick ? 1 : .5; s.onclick = () => { send({ t: 'start' }); buzz(30); }; side.append(s); }
      side.append(el('div', 'dim', (m.players || 0) + ' pemain' + (m.bots ? ' (' + m.bots + ' AI)' : '')));
      if (m.lead) {
        const r = el('div', 'botrow'), minus = el('button', 'chip', '- AI'), plus = el('button', 'chip', '+ AI');
        minus.onclick = () => { send({ t: 'bot', d: -1 }); buzz(10); };
        plus.onclick = () => { send({ t: 'bot', d: 1 }); buzz(10); };
        r.append(minus, plus); side.append(r);
      }
      box.append(games, side); view.append(box);
    },
    choices(m) {
      const n = (m.options || []).length, g = el('div', 'grid');
      g.style.gridTemplateColumns = n > 2 ? '1fr 1fr' : '1fr ' .repeat(n);
      if (m.q) { const q = el('div', 'dim', m.q); q.style.gridColumn = '1/-1'; q.style.textAlign = 'center'; g.style.gridTemplateRows = 'auto'; g.append(q); }
      (m.options || []).forEach((o, i) => {
        const b = el('button', 'opt c' + (i % 4) + (m.sel === i ? ' sel' : ''), o);
        b.disabled = m.locked;
        b.onclick = () => { send({ t: 'choice', i }); buzz(20); g.querySelectorAll('.opt').forEach((x) => { x.disabled = true; }); b.classList.add('sel'); };
        g.append(b);
      });
      view.append(g);
    },
    tap(m) {
      const b = el('div', 'big', m.label || 'TAP');
      const down = (e) => { e.preventDefault(); b.classList.add('down'); send({ t: 'tap' }); buzz(8); };
      const up = () => b.classList.remove('down');
      b.addEventListener('pointerdown', down); b.addEventListener('pointerup', up); b.addEventListener('pointercancel', up); b.addEventListener('pointerleave', up);
      view.append(b);
    },
    drive(m) {
      // left: the wheel (tilt) or a stick when there is no motion sensor; right: pedals and buttons
      const box = el('div', 'drivev'), left = el('div', 'wheelbox'), right = el('div', 'pedals');
      const wheel = el('div', 'wheel'); wheel.append(el('div', 'spoke'));
      const note = el('div', 'dim', 'Pegang HP mendatar, miringkan seperti setir.');
      const enable = el('button', 'btn', 'Aktifkan setir miring');
      const recentre = el('button', 'chip', 'Lurus');
      recentre.onclick = () => { tilt.recentre(); buzz(10); };
      let stickHost = null;
      const fallback = () => {
        if (stickHost) return;
        wheel.style.display = 'none'; note.textContent = 'Sensor gerak tidak ada: pakai stik.'; enable.remove(); recentre.remove();
        stickHost = el('div', 'stick'); const k = el('div', 'knob'); stickHost.append(k);
        let id = null;
        const move = (e) => { const r = stickHost.getBoundingClientRect(), R = r.width / 2; let x = (e.clientX - r.left - R) / R, y = (e.clientY - r.top - R) / R; const d = Math.hypot(x, y); if (d > 1) { x /= d; y /= d; } k.style.transform = `translate(calc(-50% + ${x * R * .62}px), calc(-50% + ${y * R * .62}px))`; send({ t: 'stick', x: +x.toFixed(2), y: +y.toFixed(2) }); };
        stickHost.addEventListener('pointerdown', (e) => { id = e.pointerId; stickHost.setPointerCapture(id); move(e); });
        stickHost.addEventListener('pointermove', (e) => { if (e.pointerId === id) move(e); });
        const end = (e) => { if (e.pointerId !== id) return; id = null; k.style.transform = 'translate(-50%,-50%)'; send({ t: 'stick', x: 0, y: 0 }); };
        stickHost.addEventListener('pointerup', end); stickHost.addEventListener('pointercancel', end);
        left.append(stickHost);
      };
      enable.onclick = () => startTilt((ok) => { if (ok) { enable.remove(); } else fallback(); });
      left.append(wheel, note);
      if (tilt.on) left.append(recentre); else left.append(enable);
      if (!window.DeviceOrientationEvent) fallback();
      (m.buttons || []).forEach((b) => {
        const e = el('button', 'pb pedal-' + b.id, b.label);
        const on = (d) => (ev) => { ev.preventDefault(); e.classList.toggle('down', d); send({ t: 'btn', id: b.id, down: d }); if (d) buzz(10); };
        e.addEventListener('pointerdown', on(true)); e.addEventListener('pointerup', on(false)); e.addEventListener('pointercancel', on(false)); e.addEventListener('pointerleave', on(false));
        right.append(e);
      });
      box.append(left, right); view.append(box);
      // 20 tilt readings a second while this layout is up; the wheel turns with the hands
      clearInterval(tiltTimer);
      let quietSince = performance.now();
      tiltTimer = setInterval(() => {
        if (!document.body.contains(box)) { clearInterval(tiltTimer); return; }
        const now = performance.now();
        if (tilt.on && tilt.live(now)) {
          quietSince = now;
          wheel.style.transform = `rotate(${(tilt.steer * 90).toFixed(1)}deg)`;
          send({ t: 'tilt', s: +tilt.steer.toFixed(3) });
        } else if (tilt.on && now - quietSince > 2500) fallback();   // permission given but no readings: no sensor
      }, 50);
    },
    stick(m) { L.pad(Object.assign({}, m, { buttons: m.buttons || [] })); },
    pad(m) {
      const p = el('div', 'pad'), s = el('div', 'stick'), k = el('div', 'knob'); s.append(k);
      let id = null;
      const move = (e) => {
        const r = s.getBoundingClientRect(), R = r.width / 2;
        let x = (e.clientX - r.left - R) / R, y = (e.clientY - r.top - R) / R;
        const d = Math.hypot(x, y); if (d > 1) { x /= d; y /= d; }
        k.style.transform = `translate(calc(-50% + ${x * R * .62}px), calc(-50% + ${y * R * .62}px))`;
        send({ t: 'stick', x: +x.toFixed(2), y: +y.toFixed(2) });
      };
      s.addEventListener('pointerdown', (e) => { id = e.pointerId; s.setPointerCapture(id); move(e); });
      s.addEventListener('pointermove', (e) => { if (e.pointerId === id) move(e); });
      const end = (e) => { if (e.pointerId !== id) return; id = null; k.style.transform = 'translate(-50%,-50%)'; send({ t: 'stick', x: 0, y: 0 }); };
      s.addEventListener('pointerup', end); s.addEventListener('pointercancel', end);
      const bs = el('div', 'btns');
      (m.buttons || []).forEach((b) => {
        const e = el('button', 'pb' + (b.wide ? ' wide' : ''), b.label);
        const on = (d) => (ev) => { ev.preventDefault(); e.classList.toggle('down', d); send({ t: 'btn', id: b.id, down: d }); if (d) buzz(10); };
        e.addEventListener('pointerdown', on(true)); e.addEventListener('pointerup', on(false)); e.addEventListener('pointercancel', on(false));
        bs.append(e);
      });
      p.append(s, bs); view.append(p);
    },
    hand(m) {
      const box = el('div', 'handv');
      const head = el('div', 'handhead');
      const top = el('div', 'mini'); top.style.background = CARD_COLORS[m.top ? m.top.c : 4];
      top.textContent = m.top ? (CARD_LABEL[m.top.k] || m.top.k) : '';
      head.append(top, el('h1', '', m.turn ? 'Giliranmu!' : 'Giliran ' + (m.who || '-')));
      const draw = el('button', 'btn', 'Ambil kartu'); draw.disabled = !m.turn;
      draw.onclick = () => { send({ t: 'draw' }); buzz(15); };
      head.append(draw);
      const row = el('div', 'cards');
      (m.cards || []).forEach((c, i) => {
        const b = el('button', 'kcard' + (c.ok ? ' ok' : ''), CARD_LABEL[c.k] || c.k);
        b.style.background = CARD_COLORS[c.c];
        b.disabled = !c.ok;
        b.onclick = () => {
          if (c.c === 4) return pickColor((col) => { send({ t: 'play', i, color: col }); buzz(25); });
          send({ t: 'play', i }); buzz(25);
        };
        row.append(b);
      });
      box.append(head, row); view.append(box);
    },
    chess(m) {
      const box = el('div', 'chessv'), grid = el('div', 'board');
      const flip = m.me === 'b';
      const moves = new Set(m.moves || []), last = new Set(m.last || []);
      for (let k = 0; k < 64; k++) {
        const i = flip ? 63 - k : k;
        const dark = ((i >> 3) + (i & 7)) % 2 === 1;
        const sq = el('button', 'sq' + (dark ? ' dark' : '') + (i === m.sel ? ' sel' : '') + (moves.has(i) ? ' mv' : '') + (last.has(i) ? ' last' : ''));
        const pc = (m.board || [])[i];
        if (pc) { const g = el('span', 'pc ' + pc[0], PIECE[pc[1]]); sq.append(g); }
        sq.onclick = () => { send({ t: 'sq', i }); buzz(8); };
        grid.append(sq);
      }
      const side = el('div', 'side');
      side.append(el('h1', '', m.turn ? 'Giliranmu' : 'Menunggu lawan'), el('div', 'dim', 'Kamu: ' + (m.me === 'w' ? 'Putih' : 'Hitam')), el('div', 'dim', 'Ketuk bidak, lalu kotak tujuan.'));
      box.append(grid, side); view.append(box);
    },
    result(m) {
      const w = el('div', 'center result'); w.style.cssText = 'display:flex;width:100%;';
      if (m.rank) w.append(el('div', 'rank', '#' + m.rank));
      w.append(el('h1', '', m.text || ''));
      if (m.sub) w.append(el('div', 'dim', m.sub));
      view.append(w);
    },
  };
  // colour picker for wild cards
  function pickColor(done) {
    const sh = el('div', 'sheet on'), card = el('div', 'card');
    card.append(el('div', 'lab', 'Pilih warna'));
    const row = el('div', 'row picks');
    ['Merah', 'Biru', 'Hijau', 'Kuning'].forEach((n, i) => {
      const b = el('button', 'chip', n); b.style.background = CARD_COLORS[i]; b.style.color = '#fff';
      b.onclick = () => { sh.remove(); done(i); };
      row.append(b);
    });
    card.append(row); sh.append(card); document.body.append(sh);
  }

  // ---- character and emotes (the TV keeps colours unique: taken ones come greyed out)
  const COLORS = ['#38bdf8', '#f43f5e', '#22c55e', '#eab308', '#a855f7', '#f97316', '#14b8a6', '#ec4899'];
  const HATS = ['Tanpa topi', 'Peci', 'Mahkota', 'Pita', 'Topi pesta', 'Ikat kepala', 'Topi koki', 'Helm'];
  const EYES = ['Bulat', 'Ngantuk', 'Berbinar', 'Kacamata hitam', 'Kacamata bulat'];
  const EMOTES = [['wave', 'Halo!'], ['dance', 'Joget!'], ['laugh', 'Haha!'], ['angry', 'Grr!'], ['cry', 'Huhu...'], ['gg', 'GG!']];
  let prof = { color: 0, hat: 0, eyes: 0, taken: [] }, draft = null, synced = false;
  const sheet = (id, on) => $(id).classList.toggle('on', on);
  document.querySelectorAll('[data-close]').forEach((b) => { b.onclick = () => { sheet('#emo', false); sheet('#chr', false); sheet('#rem', false); }; });
  EMOTES.forEach(([id, label]) => { const b = el('button', 'chip', label); b.onclick = () => { send({ t: 'emote', e: id }); buzz(15); sheet('#emo', false); }; $('#emos').append(b); });
  $('#emoBtn').onclick = () => sheet('#emo', true);
  // remote: the room's lead steers the whole TV app (menus, games, back) from the phone
  $('#remBtn').onclick = () => sheet('#rem', true);
  document.querySelectorAll('[data-k]').forEach((b) => { b.onclick = () => { send({ t: 'nav', k: b.dataset.k }); buzz(12); }; });
  $('#chrBtn').onclick = () => { draft = { color: prof.color, hat: prof.hat, eyes: prof.eyes }; $('#pname').value = $('#me').textContent; drawChr(); sheet('#chr', true); };
  function chips(box, names, key) {
    box.replaceChildren();
    names.forEach((n, i) => { const b = el('button', 'chip' + (draft[key] === i ? ' sel' : ''), n); b.onclick = () => { draft[key] = i; drawChr(); }; box.append(b); });
  }
  function drawChr() {
    if (!draft) return;
    const box = $('#pcol'); box.replaceChildren();
    if ((prof.taken || []).includes(draft.color)) draft.color = prof.color;
    COLORS.forEach((c, i) => {
      const b = el('button', 'sw' + (draft.color === i ? ' sel' : '')); b.style.background = c;
      b.disabled = (prof.taken || []).includes(i); b.title = b.disabled ? 'Dipakai pemain lain' : '';
      b.onclick = () => { draft.color = i; drawChr(); }; box.append(b);
    });
    chips($('#phat'), HATS, 'hat'); chips($('#peye'), EYES, 'eyes');
  }
  $('#psave').onclick = () => {
    const name = $('#pname').value.trim().slice(0, 16);
    if (name) store.set('arcade.name', name);
    store.set('arcade.look', JSON.stringify(draft));
    send({ t: 'profile', name, color: draft.color, hat: draft.hat, eyes: draft.eyes }); buzz(20); sheet('#chr', false);
  };
  $('#join').classList.add('on');
  // a reload (or the browser killing a background tab) rejoins the same seat
  if ($('#code').value && $('#code').value === store.get('arcade.code') && $('#name').value) join();
  document.addEventListener('contextmenu', (e) => e.preventDefault());
})();
