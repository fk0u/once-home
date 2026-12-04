export default function Play() {
  return (
    <>
      <div id="rot"><svg className="i" viewBox="0 0 24 24"><rect x="7" y="2" width="10" height="20" rx="2"/><path d="M11 18h2"/></svg><h1>Putar ponsel</h1><div className="dim">Kontroler ONCE Arcade dipakai mendatar.</div></div>
      
      <section id="join" className="scr center">
        <div className="buddy" aria-hidden="true"><i></i><i></i><b></b></div>
        <h1 className="brand">ONCE <span>ARCADE</span></h1>
        <input id="code" aria-label="Kode room" className="code" maxLength={6} placeholder="KODE" autoComplete="off" autoCapitalize="characters" spellCheck="false" />
        <input id="name" aria-label="Nama kamu" maxLength={16} placeholder="Nama kamu" autoComplete="nickname" />
        <button id="go" className="btn">Masuk</button>
        <div id="err" className="err"></div>
        <div className="dim">Kode room tampil di layar TV.</div>
      </section>
      
      <div id="bar"><span id="dot"></span><span id="me"></span><span id="net">Terhubung</span></div>
      <section id="view" className="scr"></section>
      <div id="tools"><button className="tb" id="remBtn">Remote</button><button className="tb" id="emoBtn">Emote</button><button className="tb" id="chrBtn">Karakter</button></div>
      <div id="rem" className="sheet"><div className="card remote">
        <div className="lab">Remote TV <span className="dim" id="remNote"></span></div>
        <div className="dpad"><button data-k="up" className="k up">▲</button><button data-k="left" className="k left">◀</button><button data-k="ok" className="k ok">OK</button><button data-k="right" className="k right">▶</button><button data-k="down" className="k down">▼</button></div>
        <div className="row end"><button data-k="back" className="btn ghost">Kembali</button><button className="btn" data-close="">Tutup</button></div>
      </div></div>
      <div id="emo" className="sheet"><div className="card"><div className="lab">Emote</div><div className="emos" id="emos"></div><button className="btn ghost" data-close="">Tutup</button></div></div>
      <div id="chr" className="sheet"><div className="card">
        <div className="lab">Nama</div><input id="pname" aria-label="Nama" maxLength={16} />
        <div className="lab">Warna</div><div className="row" id="pcol"></div>
        <div className="lab">Topi</div><div className="row" id="phat"></div>
        <div className="lab">Mata</div><div className="row" id="peye"></div>
        <div className="row end"><button className="btn ghost" data-close="">Batal</button><button className="btn" id="psave">Simpan</button></div>
      </div></div>
      
      
    </>
  );
}
