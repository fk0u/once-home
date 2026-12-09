package tv.clean.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One screen per guest feature, all from the room bundle: "info" (promos + hotel info), "facilities", "menu"
 * (room service with a cart, billed to the room), "help" (call staff, emergency) and "vod" (video on demand).
 * Plain Views, one column of focusable cards, so it stays light on a 1 GB stick and works with a D-pad.
 */
public class HospScreen extends Activity {
    private int dp, accent;
    private String mode;
    private JSONObject bundle;
    private LinearLayout list;
    private TextView status;
    private final Map<String, Integer> cart = new LinkedHashMap<>();
    private final Map<String, Long> prices = new LinkedHashMap<>();
    private TextView cartLine;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = Math.max(1, Math.round(getResources().getDisplayMetrics().density));
        mode = String.valueOf(getIntent().getStringExtra("mode"));
        bundle = Hosp.cached(this);
        accent = Hosp.accent(bundle);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(48), dp(32), dp(48), dp(24));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF231710, 0xFF0D0F14, 0xFF07080D}));
        TextView kicker = text(title().toUpperCase(), 13, accent, true);
        root.addView(kicker);
        TextView h = text(headline(), 30, 0xFFFFFFFF, true);
        h.setPadding(0, dp(4), 0, dp(16));
        root.addView(h);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        status = text("", 15, 0xCCF7F8FA, false);
        status.setPadding(0, dp(10), 0, 0);
        root.addView(status);
        setContentView(root);
        build();
    }

    private String title() {
        switch (mode) {
            case "info": return "Info & promo";
            case "facilities": return "Fasilitas";
            case "menu": return "Menu & pesan";
            case "help": return "Bantuan";
            case "vod": return "Video";
            default: return "ONCE+";
        }
    }

    private String headline() {
        switch (mode) {
            case "menu": return "Room service, diantar ke kamar";
            case "help": return "Ada yang bisa kami bantu?";
            case "facilities": return "Nikmati selama menginap";
            case "vod": return "Tonton kapan saja";
            default: return bundle.optJSONObject("branding") != null ? bundle.optJSONObject("branding").optString("name", "") : "";
        }
    }

    private void build() {
        list.removeAllViews();
        switch (mode) {
            case "info": buildInfo(); break;
            case "facilities": buildFacilities(); break;
            case "menu": buildMenu(); break;
            case "help": buildHelp(); break;
            case "vod": buildVod(); break;
            default: break;
        }
        if (list.getChildCount() == 0) list.addView(text("Belum ada isi. Hotel dapat mengaturnya dari dashboard ONCE+.", 18, 0xCCF7F8FA, false));
        View first = list.findFocus() != null ? null : firstFocusable(list);
        if (first != null) first.requestFocus();
    }

    // ---- info & promo ----
    private void buildInfo() {
        JSONArray promos = Hosp.list(bundle, "promos");
        for (int i = 0; i < promos.length(); i++) {
            JSONObject p = promos.optJSONObject(i);
            list.addView(card(p.optString("title"), p.optString("body"), p.optString("image"), "PROMO", null));
        }
        JSONArray info = Hosp.list(bundle, "info");
        for (int i = 0; i < info.length(); i++) {
            JSONObject p = info.optJSONObject(i);
            list.addView(card(p.optString("title"), p.optString("body"), "", null, null));
        }
        String wifi = bundle.optString("wifi");
        if (!wifi.isEmpty()) list.addView(card("Wi-Fi", wifi, "", null, null));
    }

    // ---- facilities ----
    private void buildFacilities() {
        JSONArray f = Hosp.list(bundle, "facilities");
        for (int i = 0; i < f.length(); i++) {
            JSONObject p = f.optJSONObject(i);
            String st = p.optString("status");
            String badge = "closed".equals(st) ? "TUTUP" : "booking".equals(st) ? "RESERVASI" : "BUKA";
            String body = (p.optString("hours").isEmpty() ? "" : p.optString("hours") + "\n") + p.optString("body");
            Runnable book = "booking".equals(st) ? () -> sendHelp("booking", "Reservasi " + p.optString("title")) : null;
            list.addView(card(p.optString("title"), body, p.optString("image"), badge, book));
        }
    }

    // ---- menu & order ----
    private void buildMenu() {
        JSONArray m = Hosp.list(bundle, "menu");
        String lastCat = null;
        for (int i = 0; i < m.length(); i++) {
            JSONObject it = m.optJSONObject(i);
            if (!it.optBoolean("available", true)) continue;
            String cat = it.optString("category");
            if (!cat.equals(lastCat)) {
                TextView c = text(cat, 20, accent, true);
                c.setPadding(0, dp(lastCat == null ? 0 : 14), 0, dp(8));
                list.addView(c);
                lastCat = cat;
            }
            String name = it.optString("name");
            long price = it.optLong("price");
            prices.put(name, price);
            View row = card(name, it.optString("desc") + "\n" + Hosp.rupiah(price), it.optString("image"), "+ TAMBAH", () -> {
                cart.put(name, Math.min(20, (cart.containsKey(name) ? cart.get(name) : 0) + 1));
                updateCart();
            });
            list.addView(row);
        }
        if (prices.isEmpty()) return;
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(0, dp(12), 0, 0);
        cartLine = text("Keranjang kosong · tekan OK pada menu untuk menambah", 17, 0xFFFFFFFF, true);
        bar.addView(cartLine, new LinearLayout.LayoutParams(0, -2, 1));
        TextView clear = button("Kosongkan", false, () -> { cart.clear(); updateCart(); });
        TextView order = button("Pesan sekarang", true, this::sendOrder);
        bar.addView(clear); bar.addView(order);
        list.addView(bar);
    }

    private void updateCart() {
        if (cartLine == null) return;
        if (cart.isEmpty()) { cartLine.setText("Keranjang kosong"); return; }
        StringBuilder sb = new StringBuilder();
        long total = 0;
        for (Map.Entry<String, Integer> e : cart.entrySet()) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.getValue()).append("× ").append(e.getKey());
            total += prices.get(e.getKey()) * e.getValue();
        }
        cartLine.setText(sb + "  ·  " + Hosp.rupiah(total) + " (ditagih ke kamar)");
    }

    private void sendOrder() {
        if (cart.isEmpty()) { status.setText("Pilih menu dulu"); return; }
        try {
            JSONArray items = new JSONArray();
            for (Map.Entry<String, Integer> e : cart.entrySet()) items.put(new JSONObject().put("name", e.getKey()).put("qty", e.getValue()));
            status.setText("Mengirim pesanan…");
            Hosp.post(this, new JSONObject().put("kind", "order").put("items", items), o -> {
                cart.clear(); updateCart();
                status.setText("Pesanan terkirim ke dapur. Kami kabari saat diantar.");
            }, err -> status.setText("Gagal mengirim: " + err));
        } catch (Exception e) { status.setText("Gagal: " + e.getMessage()); }
    }

    // ---- help ----
    private void buildHelp() {
        JSONArray h = Hosp.list(bundle, "help");
        for (int i = 0; i < h.length(); i++) {
            JSONObject o = h.optJSONObject(i);
            String id = o.optString("id"), t = o.optString("title");
            list.addView(card(t, o.optString("desc"), "", "PANGGIL", () -> sendHelp(id, t)));
        }
        View sos = card("Darurat", "Keamanan & medis. Tekan OK untuk memanggil sekarang.", "", "SOS", () -> sendHelp("emergency", "Darurat"));
        ((GradientDrawable) sos.getBackground()).setStroke(Math.max(2, dp * 2), 0xFFFF453A);
        list.addView(sos);
        TextView recent = text("", 15, 0xCCF7F8FA, false);
        recent.setPadding(0, dp(12), 0, 0);
        recent.setTag("recent");
        list.addView(recent);
        loadRecent(recent);
    }

    private void loadRecent(TextView into) {
        Hosp.requests(this, o -> {
            JSONArray r = o.optJSONArray("requests");
            if (r == null || r.length() == 0) { into.setText(""); return; }
            StringBuilder sb = new StringBuilder("Permintaan Anda hari ini:\n");
            for (int i = 0; i < Math.min(5, r.length()); i++) {
                JSONObject q = r.optJSONObject(i);
                JSONObject p = q.optJSONObject("payload");
                String what = "order".equals(q.optString("kind")) ? "Pesanan " + Hosp.rupiah(p == null ? 0 : p.optLong("total")) : (p == null ? "" : p.optString("title"));
                sb.append("•  ").append(what).append(" — ").append(statusLabel(q.optString("status")));
                if (!q.optString("staff").isEmpty()) sb.append(" · ").append(q.optString("staff"));
                sb.append('\n');
            }
            into.setText(sb.toString().trim());
        });
    }

    private static String statusLabel(String s) {
        switch (s) {
            case "in_progress": return "sedang ditangani";
            case "done": return "selesai";
            case "cancelled": return "dibatalkan";
            default: return "terkirim";
        }
    }

    private void sendHelp(String id, String title) {
        try {
            status.setText("Memanggil " + title + "…");
            Hosp.post(this, new JSONObject().put("kind", "help").put("id", id).put("note", "booking".equals(id) ? title : ""), o -> {
                status.setText(title + ": permintaan terkirim. Staf kami segera datang.");
                View r = list.findViewWithTag("recent");
                if (r instanceof TextView) loadRecent((TextView) r);
            }, err -> status.setText("Gagal memanggil: " + err + ". Hubungi resepsionis lewat telepon kamar."));
        } catch (Exception e) { status.setText("Gagal: " + e.getMessage()); }
    }

    // ---- video on demand ----
    private void buildVod() {
        JSONArray v = Hosp.list(bundle, "vod");
        for (int i = 0; i < v.length(); i++) {
            JSONObject o = v.optJSONObject(i);
            list.addView(card(o.optString("title"), o.optString("category"), o.optString("poster"), "PUTAR", () -> {
                JSONArray one = new JSONArray();
                try { one.put(new JSONObject().put("title", o.optString("title")).put("url", o.optString("url")).put("kind", "video")); } catch (Exception ignored) { return; }
                startActivity(new Intent(this, HospPlayer.class).putExtra("items", one.toString()).putExtra("loop", false));
            }));
        }
    }

    // ---- views ----
    private View card(String title, String body, String image, String badge, Runnable onClick) {
        LinearLayout c = new LinearLayout(this);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable bg = round(0x17FFFFFF, 0x1FFFFFFF, dp(18));
        c.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        c.setLayoutParams(lp);
        if (!image.isEmpty()) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(round(0x22FFFFFF, 0, dp(12)));
            iv.setClipToOutline(true);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(150), dp(84));
            il.rightMargin = dp(18);
            c.addView(iv, il);
            Logos.fetchAsync(image, iv::setImageBitmap);
        }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title, 20, 0xFFFFFFFF, true));
        if (!body.isEmpty()) { TextView t = text(body.trim(), 15, 0xCCF7F8FA, false); t.setPadding(0, dp(4), 0, 0); col.addView(t); }
        c.addView(col, new LinearLayout.LayoutParams(0, -2, 1));
        if (badge != null) {
            TextView bdg = text(badge, 13, onClick != null ? 0xFF2A0E03 : 0xFFFFFFFF, true);
            bdg.setPadding(dp(12), dp(6), dp(12), dp(6));
            bdg.setBackground(round(onClick != null ? accent : 0x22FFFFFF, 0, dp(99)));
            c.addView(bdg);
        }
        c.setFocusable(true);
        c.setOnFocusChangeListener((v, has) -> {
            bg.setStroke(has ? dp * 2 : Math.max(1, dp), has ? accent : 0x1FFFFFFF);
            bg.setColor(has ? (accent & 0x00FFFFFF) | 0x2E000000 : 0x17FFFFFF);
        });
        if (onClick != null) c.setOnClickListener(v -> onClick.run());
        return c;
    }

    private TextView button(String label, boolean primary, Runnable r) {
        TextView b = text(label, 16, primary ? 0xFF2A0E03 : 0xFFFFFFFF, true);
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable bg = round(primary ? accent : 0x22FFFFFF, 0, dp(99));
        b.setBackground(bg);
        b.setFocusable(true);
        b.setOnFocusChangeListener((v, has) -> bg.setStroke(has ? dp * 2 : 0, 0xFFFFFFFF));
        b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private static View firstFocusable(android.view.ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) {
            View v = g.getChildAt(i);
            if (v.isFocusable()) return v;
            if (v instanceof android.view.ViewGroup) { View f = firstFocusable((android.view.ViewGroup) v); if (f != null) return f; }
        }
        return null;
    }

    @Override public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_MENU && "menu".equals(mode)) { sendOrder(); return true; }
        return super.onKeyDown(k, e);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable round(int fill, int stroke, int r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(r);
        if (stroke != 0) g.setStroke(Math.max(1, dp), stroke);
        return g;
    }

    private int dp(int v) { return v * dp; }

}
