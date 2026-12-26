package tv.clean.home;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.I18n;

/** The videos, music and photos on this TV and on a USB drive, as Android's own media index lists them. Nothing is copied or sent
 *  anywhere; the permission is asked for only here. Small pictures are read as their row comes into view, and a few dozen are kept. */
final class MyMedia extends FrameLayout implements Sheet {
    static final int VIDEO = 0, MUSIC = 1, PHOTO = 2;
    private static final int COLS = 4;
    private static final String[] NAMES = {"media.video", "media.music", "media.photo"};

    static final class Entry { final Uri uri; final String name, by; final long ms; final int turn;
        Entry(Uri uri, String name, String by, long ms, int turn) { this.uri = uri; this.name = name; this.by = by; this.ms = ms; this.turn = turn; } }

    private final Home home; private final float S; private final String lang; private final int look;
    private final ExecutorService io = Pools.single("media");
    private final TextView[] tabs = new TextView[3]; private final Look.Face[] faces = new Look.Face[3];
    private final List<List<Entry>> all = new ArrayList<>(); private final int[] at = new int[3];
    private final GridView grid; private final Rows rows = new Rows(); private final TextView note, allow; private final Look.Face allowFace;
    private final LruCache<String, Bitmap> pictures = new LruCache<String, Bitmap>(8 << 20) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } };
    private int kind; private boolean inside, asked, closed; private Viewer viewer;

    MyMedia(Home h) {
        super(h);
        home = h; S = h.W / 1920f; lang = TvViewer.get(h).getLanguage(); look = Look.of(h);
        setBackground(Look.page(h)); setClickable(true); setFocusable(true); setFocusableInTouchMode(true);
        TextView title = tv(I18n.get(lang, "media.title"), 46, 600, Ui.TEXT); title.setLetterSpacing(-0.02f); put(title, 112, 60 - 55 * (Ui.textScale(h) - 1), -2, -2);
        put(tv(I18n.get(lang, "media.sub"), 21, 500, Ui.a(0xB3, Ui.TEXT)), 112, 126, -2, -2);
        LinearLayout bar = new LinearLayout(h); put(bar, 112, 176, -2, 72); bar.setClipChildren(false);
        for (int i = 0; i < 3; i++) {
            final int me = i; TextView t = tv(I18n.get(lang, NAMES[i]), 24, 600, Ui.TEXT); t.setGravity(Gravity.CENTER); t.setPadding(px(34), 0, px(34), 0);
            faces[i] = Look.face(h, px(36)); t.setBackground(faces[i]); tabs[i] = t; all.add(null);
            t.setOnClickListener(v -> { inside = false; open(me); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, px(64)); lp.rightMargin = px(16); bar.addView(t, lp);
        }
        grid = new GridView(h); grid.setSelector(new android.graphics.drawable.ColorDrawable(0)); grid.setVerticalScrollBarEnabled(false); grid.setClipToPadding(false);
        grid.setFocusable(false); grid.setPadding(px(12), px(12), px(12), px(60)); grid.setHorizontalSpacing(px(28)); grid.setAdapter(rows); grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setOnItemClickListener((p, v, i, id) -> { inside = true; pick(i); play(); });
        put(grid, 100, 270, 1720, 810);
        note = tv("", 28, 600, Ui.a(0xCC, Ui.TEXT)); note.setSingleLine(false); note.setMaxLines(4); put(note, 112, 340, 1200, -2);
        allow = tv(I18n.get(lang, "media.allow"), 26, 600, Ui.TEXT); allow.setGravity(Gravity.CENTER); allow.setPadding(px(48), 0, px(48), 0);
        allowFace = Look.face(h, px(38)); allow.setBackground(allowFace.set(true, false)); allow.setTextColor(Look.ink(h, true, false)); allow.setOnClickListener(v -> ask()); put(allow, 112, 480, -2, 76);
        open(VIDEO);
    }

    /** Shown to the owner only: family photos stay out of the kids and guest profiles. */
    static boolean offered(Home h) { return !h.kids() && !h.guest(); }

    // ------------------------------------------------------------------ permission

    private static String[] needs() {
        return Build.VERSION.SDK_INT >= 33 ? new String[]{Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_IMAGES} : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    private boolean may() { for (String p : needs()) if (home.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED) return true; return false; }

    private void ask() {
        if (asked && !home.shouldShowRequestPermissionRationale(needs()[0])) { // Android no longer asks: the app's own page has the switch
            home.start(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", home.getPackageName(), null)));
            return;
        }
        asked = true; home.requestPermissions(needs(), 903);
    }

    /** Android's question, or an app opened from here, is gone. */
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has && all.get(kind) == null && !closed) open(kind); }

    // ------------------------------------------------------------------ lists

    private void open(int k) {
        kind = k; paintTabs(); boolean may = may(); List<Entry> l = all.get(k);
        allow.setVisibility(may ? GONE : VISIBLE); grid.setVisibility(may ? VISIBLE : GONE);
        note.setText(!may ? I18n.get(lang, "media.ask") : l != null && l.isEmpty() ? I18n.get(lang, "media.none") : "");
        grid.setNumColumns(k == MUSIC ? 1 : COLS); grid.setVerticalSpacing(px(k == MUSIC ? 10 : 20)); rows.notifyDataSetChanged();
        if (!may) return;
        if (l != null) { pick(Math.min(at[k], Math.max(0, l.size() - 1))); return; }
        Net.local.execute(() -> {
            List<Entry> got = read(k);
            home.ui.post(() -> { if (closed) return; all.set(k, got); if (kind == k) open(k); });
        });
    }

    private List<Entry> read(int k) {
        List<Entry> l = new ArrayList<>();
        Uri from = k == VIDEO ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : k == MUSIC ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        String[] cols = k == MUSIC ? new String[]{"_id", "title", "artist", "duration"} : k == VIDEO ? new String[]{"_id", "_display_name", "duration"} : new String[]{"_id", "_display_name", "orientation"};
        try (Cursor c = home.getContentResolver().query(from, cols, k == MUSIC ? "is_music != 0" : null, null, k == MUSIC ? "title COLLATE NOCASE" : "date_added DESC")) {
            while (c != null && c.moveToNext()) {
                String name = String.valueOf(c.getString(1)); int dot = name.lastIndexOf('.'); if (k != MUSIC && dot > 0) name = name.substring(0, dot);
                String by = k == MUSIC ? c.getString(2) : null; if (by == null || by.equals("<unknown>")) by = "";
                l.add(new Entry(ContentUris.withAppendedId(from, c.getLong(0)), name, by, k == PHOTO ? 0 : c.getLong(k == MUSIC ? 3 : 2), k == PHOTO ? c.getInt(2) : 0));
            }
        } catch (RuntimeException e) { DiagLog.error("media", "daftar media tidak terbaca", e); }
        return l;
    }

    private void paintTabs() {
        for (int i = 0; i < 3; i++) {
            boolean f = !inside && i == kind, on = inside && i == kind; int n = all.get(i) == null ? 0 : all.get(i).size();
            tabs[i].setText(I18n.get(lang, NAMES[i]) + (n > 0 ? "  " + n : "")); faces[i].set(f, on); tabs[i].setTextColor(Look.ink(home, f, on));
        }
    }

    private void pick(int i) {
        at[kind] = i; List<Entry> l = all.get(kind); if (l == null || l.isEmpty()) return;
        View seen = cell(i);
        for (int c = 0; c < grid.getChildCount(); c++) rows.paint(grid.getChildAt(c), inside && grid.getChildAt(c) == seen);
        if (seen == null || seen.getTop() < 0 || seen.getBottom() > grid.getHeight()) {
            if (Ui.motion(home) > 0 && seen != null) grid.smoothScrollBy(seen.getTop() < 0 ? seen.getTop() - px(12) : seen.getBottom() - grid.getHeight() + px(40), 160);
            else grid.setSelection(i);
        }
    }

    private View cell(int i) { int first = grid.getFirstVisiblePosition(); return i < first ? null : grid.getChildAt(i - first); }

    private void play() {
        List<Entry> l = all.get(kind); if (l == null || l.isEmpty()) return;
        if (kind == PHOTO) { viewer = new Viewer(l); addView(viewer, new LayoutParams(-1, -1)); viewer.show(at[kind]); return; }
        RecordingPlayer.queue = l; home.start(new Intent(home, RecordingPlayer.class).putExtra("at", at[kind]).putExtra("music", kind == MUSIC));
    }

    private static String time(long ms) { long s = ms / 1000; return s >= 3600 ? String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60); }

    /** The rows of the open list. */
    private final class Rows extends BaseAdapter {
        @Override public int getCount() { List<Entry> l = all.isEmpty() ? null : all.get(kind); return l == null ? 0 : l.size(); }
        @Override public Object getItem(int i) { return null; }
        @Override public long getItemId(int i) { return i; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int i) { return kind == MUSIC ? 1 : 0; }

        @Override public View getView(int i, View v, ViewGroup p) {
            Entry e = all.get(kind).get(i); boolean song = kind == MUSIC;
            if (v == null) v = make(song);
            Object[] parts = (Object[]) v.getTag(); ((TextView) parts[1]).setText(e.name); TextView second = (TextView) parts[2]; String time = e.ms > 0 ? time(e.ms) : "";
            second.setText(song && !e.by.isEmpty() ? time.isEmpty() ? e.by : e.by + "  ·  " + time : time); second.setVisibility(kind == PHOTO ? GONE : VISIBLE);
            ImageView img = (ImageView) parts[0];
            if (!song) picture(e, img);
            v.setContentDescription(e.name + " " + second.getText()); paint(v, inside && i == at[kind]);
            return v;
        }

        private View make(boolean song) {
            LinearLayout row = new LinearLayout(home); Look.Face face = Look.face(home, px(look == Look.FLOW ? 28 : 24)); row.setBackground(face); ImageView img = new ImageView(home);
            LinearLayout words = new LinearLayout(home); words.setOrientation(LinearLayout.VERTICAL);
            TextView name = tv("", song ? 25 : 22, 600, Ui.TEXT), more = tv("", 19, 500, Ui.a(0xB3, Ui.TEXT)); words.addView(name); LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2); ml.topMargin = px(4); words.addView(more, ml);
            if (song) {
                row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(px(28), 0, px(28), 0); img.setImageResource(R.drawable.ic_music); row.addView(img, new LinearLayout.LayoutParams(px(34), px(34)));
                LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1); wl.leftMargin = px(28); row.addView(words, wl); row.setLayoutParams(new AbsListView.LayoutParams(-1, px(96)));
            } else {
                row.setOrientation(LinearLayout.VERTICAL); row.setPadding(px(10), px(10), px(10), px(14)); img.setScaleType(ImageView.ScaleType.CENTER_CROP); img.setBackgroundColor(Ui.a(0x1F, Ui.TEXT)); Ui.clip(img, px(16));
                row.addView(img, new LinearLayout.LayoutParams(-1, px(214))); LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, -2); wl.topMargin = px(12); wl.leftMargin = px(8); wl.rightMargin = px(8); row.addView(words, wl);
                row.setLayoutParams(new AbsListView.LayoutParams(-1, px(308 + 54 * (Ui.textScale(home) - 1))));
            }
            row.setTag(new Object[]{img, name, more, face, song});
            return row;
        }

        void paint(View v, boolean f) {
            Object[] p = (Object[]) v.getTag(); ((Look.Face) p[3]).set(f, false); ((TextView) p[1]).setTextColor(Look.ink(home, f, false)); ((TextView) p[2]).setTextColor(Look.ink2(home, f, false));
            if ((Boolean) p[4]) ((ImageView) p[0]).setImageTintList(Ui.tint(Look.ink(home, f, false)));
        }
    }

    // ------------------------------------------------------------------ pictures

    private void picture(Entry e, ImageView into) {
        String key = e.uri.toString(); into.setTag(key); Bitmap b = pictures.get(key); into.setImageBitmap(b);
        if (b != null || closed) return;
        io.execute(() -> {
            if (closed || !key.equals(into.getTag())) return; // scrolled past meanwhile
            Bitmap got = small(e);
            if (got != null) home.ui.post(() -> { pictures.put(key, got); if (key.equals(into.getTag())) into.setImageBitmap(got); });
        });
    }

    @SuppressWarnings("deprecation")
    private Bitmap small(Entry e) {
        try {
            if (Build.VERSION.SDK_INT >= 29) return home.getContentResolver().loadThumbnail(e.uri, new android.util.Size(384, 216), null);
            long id = ContentUris.parseId(e.uri);
            Bitmap b = kind == VIDEO ? MediaStore.Video.Thumbnails.getThumbnail(home.getContentResolver(), id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                    : MediaStore.Images.Thumbnails.getThumbnail(home.getContentResolver(), id, MediaStore.Images.Thumbnails.MINI_KIND, null);
            return turn(b, e.turn);
        } catch (Exception | OutOfMemoryError x) { return null; }
    }

    private static Bitmap turn(Bitmap b, int degrees) {
        if (b == null || degrees == 0) return b;
        android.graphics.Matrix m = new android.graphics.Matrix(); m.postRotate(degrees); return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    /** The photo no larger than the screen, the right way up. */
    private Bitmap large(Entry e) {
        try {
            int max = Math.min(home.W, 1920);
            if (Build.VERSION.SDK_INT >= 28) return ImageDecoder.decodeBitmap(ImageDecoder.createSource(home.getContentResolver(), e.uri), (d, info, src) -> {
                int w = info.getSize().getWidth(), hgt = info.getSize().getHeight(); float k = Math.min(1f, Math.min(max / (float) w, max / (float) hgt)); d.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(hgt * k)));
                d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE); d.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_LOW_RAM);
            });
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            try (InputStream in = home.getContentResolver().openInputStream(e.uri)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = 1; while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > max * 1.4f) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false; o.inPreferredConfig = Bitmap.Config.RGB_565;
            try (InputStream in = home.getContentResolver().openInputStream(e.uri)) { return turn(BitmapFactory.decodeStream(in, null, o), e.turn); }
        } catch (Exception | OutOfMemoryError x) { return null; }
    }

    /** One photo over the whole screen: ◀ ▶ the next, OK starts and stops a slide show. */
    private final class Viewer extends FrameLayout {
        private final List<Entry> l; private final ImageView img; private final TextView count; private int i; private boolean show;
        private final Runnable next = () -> { if (viewer == this) show((i + 1) % getTotal()); };
        Viewer(List<Entry> l) {
            super(home); this.l = l; setBackgroundColor(Color.BLACK); setClickable(true); setOnClickListener(v -> toggle());
            img = new ImageView(home); addView(img, new LayoutParams(-1, -1));
            count = tv("", 22, 600, 0xFFFFFFFF); count.setPadding(px(24), px(10), px(24), px(10)); count.setBackground(new GlassDrawable(px(26), 0x99000000, px(1)));
            LayoutParams lp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); lp.bottomMargin = px(54); addView(count, lp);
        }
        private int getTotal() { return l.size(); }
        void toggle() { show = !show; img.setKeepScreenOn(show); label(); home.ui.removeCallbacks(next); if (show) home.ui.postDelayed(next, 5000); }
        private void label() { count.setText((show ? "▶  " : "") + (i + 1) + " / " + l.size()); count.animate().cancel(); count.setAlpha(1); count.animate().alpha(0).setStartDelay(2500).setDuration(300).start(); }
        void show(int n) {
            if (n < 0 || n >= l.size()) return;
            i = n; at[PHOTO] = n; label(); home.ui.removeCallbacks(next); Entry e = l.get(n);
            io.execute(() -> {
                if (closed || viewer != this || i != n) return;
                Bitmap b = large(e);
                home.ui.post(() -> { if (viewer != this || i != n) return; img.setImageBitmap(b); if (b == null) { count.animate().cancel(); count.setAlpha(1); count.setText(I18n.get(lang, "media.bad")); } if (show) home.ui.postDelayed(next, 5000); });
            });
        }
        void end() { home.ui.removeCallbacks(next); viewer = null; removeView(img); MyMedia.this.removeView(this); inside = true; pick(at[PHOTO]); paintTabs(); }
        boolean key(int code) {
            if (code == KeyEvent.KEYCODE_BACK) end();
            else if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_MEDIA_PREVIOUS) show(i - 1);
            else if (code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_MEDIA_NEXT) show(i + 1);
            else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) toggle();
            return true;
        }
    }

    // ------------------------------------------------------------------ keys

    @Override public boolean key(KeyEvent e) {
        int code = e.getKeyCode(); boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        if (viewer != null) return !down || (e.getRepeatCount() > 0 && code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) || viewer.key(code);
        List<Entry> l = all.get(kind); int n = l == null ? 0 : l.size(), cols = kind == MUSIC ? 1 : COLS, i = at[kind]; boolean ready = may() && n > 0;
        if (code == KeyEvent.KEYCODE_BACK) { // from the files to the tabs, then out
            if (!inside) return false;
            if (down && e.getRepeatCount() == 0) { inside = false; pick(i); paintTabs(); }
            return true;
        }
        if (code == KeyEvent.KEYCODE_MENU) return false;
        if (!down) return true;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: if (!inside) { if (kind > 0) open(kind - 1); } else if (i % cols > 0) pick(i - 1); break;
            case KeyEvent.KEYCODE_DPAD_RIGHT: if (!inside) { if (kind < 2) open(kind + 1); } else if (i % cols < cols - 1 && i + 1 < n) pick(i + 1); break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (!ready) break; if (!inside) { inside = true; pick(i); paintTabs(); } else if (i / cols < (n - 1) / cols) pick(Math.min(n - 1, i + cols)); break;
            case KeyEvent.KEYCODE_DPAD_UP: if (!inside) break; if (i >= cols) pick(i - cols); else { inside = false; pick(i); paintTabs(); } break;
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (e.getRepeatCount() > 0) break;
                if (!may()) ask(); else if (inside) play(); else if (ready) { inside = true; pick(i); paintTabs(); }
                break;
        }
        return true;
    }

    @Override public void onBack() { if (closed) { closed = false; open(kind); } }
    @Override public void onClose() { closed = true; if (viewer != null) viewer.end(); pictures.evictAll(); }

    private void put(View v, float x, float y, float w, float h) { LayoutParams lp = new LayoutParams(w < 0 ? -2 : px(w), h < 0 ? -2 : px(h)); lp.leftMargin = px(x); lp.topMargin = px(y); addView(v, lp); }
    private int px(float v) { return Math.round(v * S); }
    private TextView tv(String s, float size, int wght, int color) {
        TextView t = new TextView(home); t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * S * Ui.textScale(home)); t.setTypeface(Ui.face(home, size, wght)); t.setTextColor(color); t.setText(s); t.setIncludeFontPadding(false); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
}
