package tv.clean.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.util.*;
import tech.kousozo.tahoetv.core.I18n;
import tech.kousozo.tahoetv.core.M3u;
import tech.kousozo.tahoetv.core.WallpaperProvider;

/** Full-bleed backdrop with an editorial text block (eyebrow, title, meta) on the left.
 *  The backdrop is the rotating wallpaper/photo (personal uploads or free API photos), or a contextual image. */
final class Hero extends FrameLayout {
    final ImageView back, front;
    final android.view.TextureView previewView; // below the art. Not a SurfaceView: Amlogic sticks never show the hardware video layer behind Home
    final FrameLayout artCover;     // the art above it; fades out to reveal the preview
    final TextView previewBadge;
    final LivePreview livePreview;
    final TextView eyebrow, title, meta, attribution;
    final LinearLayout block;
    final List<View> scrims = new ArrayList<>();
    final Handler ui = new Handler(Looper.getMainLooper());
    final List<String> walls = new ArrayList<>();
    final Map<String, String> attributions = new HashMap<>();
    int wallIndex, rotateMinutes;
    Bitmap wallBitmap;
    String showing; // path of what is on screen, to skip redundant crossfades
    String currentAttr = "";
    int W;
    private long lastApiFetchMs = 0L;

    Hero(Context c, int width, int rotateMinutes) {
        super(c);
        W = Math.max(1, width); // 0 would never end the sampling loop in decode()
        int customMin = c.getSharedPreferences("home", Context.MODE_PRIVATE).getInt("hero_rotate_min", 0);
        this.rotateMinutes = Math.max(1, customMin > 0 ? customMin : rotateMinutes);
        setBackgroundColor(Color.BLACK);
        previewView = new android.view.TextureView(c);
        previewView.setVisibility(GONE);
        addView(previewView, new LayoutParams(-1, -1));
        artCover = new FrameLayout(c);
        artCover.setBackgroundColor(tech.kousozo.tahoetv.core.Brand.NIGHT);
        back = img(c); front = img(c); front.setAlpha(0f);
        artCover.addView(back, new LayoutParams(-1, -1)); artCover.addView(front, new LayoutParams(-1, -1));
        addView(artCover, new LayoutParams(-1, -1));
        View left = new View(c);
        left.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xE6000000, 0x99000000, 0x00000000}));
        addView(left, new LayoutParams((int) (width * 0.62f), -1)); scrims.add(left);
        View bottom = new View(c);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xE6000000, 0x40000000, 0x00000000}));
        addView(bottom, new LayoutParams(-1, (int) Ui.dp(c, 300), Gravity.BOTTOM)); scrims.add(bottom);
        View top = new View(c);
        top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x8C000000, 0x00000000}));
        addView(top, new LayoutParams(-1, (int) Ui.dp(c, 120))); scrims.add(top);

        previewBadge = Ui.text(c, 11, 700, Ui.TEXT);
        previewBadge.setText("● " + I18n.get(TvViewer.get(c).getLanguage(), "tv.live_preview"));
        previewBadge.setPadding((int) Ui.dp(c, 10), (int) Ui.dp(c, 5), (int) Ui.dp(c, 10), (int) Ui.dp(c, 5));
        previewBadge.setBackground(new GlassDrawable(Ui.dp(c, 14), 0xB307080D, Ui.dp(c, 1)));
        previewBadge.setAlpha(0f); previewBadge.setVisibility(GONE); // the "Live preview" label is gone for good
        LayoutParams pbl = new LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        pbl.rightMargin = (int) Ui.dp(c, Ui.SAFE_SIDE);
        pbl.topMargin = (int) Ui.dp(c, Ui.SAFE_TOP + 54);
        addView(previewBadge, pbl);
        livePreview = new LivePreview(c, previewView, previewBadge, artCover);

        block = new LinearLayout(c); block.setOrientation(LinearLayout.VERTICAL);
        eyebrow = Ui.eyebrow(c, Ui.TEXT_2);
        title = Ui.text(c, Ui.TITLE, 600, Ui.TEXT);
        title.setSingleLine(false); title.setMaxLines(2); title.setLineSpacing(0, 1.05f);
        meta = Ui.text(c, Ui.BODY, 400, Ui.TEXT_2);
        for (TextView t : new TextView[]{eyebrow, title, meta}) t.setShadowLayer(Ui.dp(c, 6), 0, Ui.dp(c, 1), 0xAA000000); // readable over a bright picture
        block.addView(eyebrow);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2); tl.topMargin = (int) Ui.dp(c, 8);
        block.addView(title, tl);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-1, -2); ml.topMargin = (int) Ui.dp(c, 10);
        block.addView(meta, ml);
        LayoutParams bl = new LayoutParams((int) (width * 0.5f), -2, Gravity.TOP); bl.leftMargin = (int) Ui.dp(c, 56); bl.topMargin = (int) Ui.dp(c, 118);
        addView(block, bl);

        attribution = Ui.text(c, 11, 500, Ui.TEXT_3);
        attribution.setPadding((int) Ui.dp(c, 10), (int) Ui.dp(c, 4), (int) Ui.dp(c, 10), (int) Ui.dp(c, 4));
        attribution.setBackground(new GlassDrawable(Ui.dp(c, 12), 0x44000000, Ui.dp(c, 1)));
        attribution.setVisibility(GONE);
        LayoutParams al = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        al.rightMargin = (int) Ui.dp(c, 56);
        al.bottomMargin = (int) Ui.dp(c, 18);
        addView(attribution, al);

        loadWalls();
        maybeRefreshApiWallpaper(false);
    }

    /** At rest over a look's own background there is nothing to shade: let its colours show. */
    void calm(boolean on) {
        float to = on && "theme".equals(wallPick(getContext())) ? Skin.on(getContext()) != null ? 0.15f : 0.45f : 1f;
        for (View v : scrims) if (v.getAlpha() != to) v.animate().alpha(to).setDuration(Ui.dur(getContext(), Ui.MED)).start();
    }

    /** The Figma Home draws its own scrim, so the built-in ones step aside. */
    void setScrims(boolean on) { boolean show = on && !Cfg.plain(getContext()); for (View v : scrims) v.setVisibility(show ? VISIBLE : GONE); } // Classic: the TV picture as it is, no vignette

    static ImageView img(Context c) { ImageView v = new ImageView(c); v.setScaleType(ImageView.ScaleType.CENTER_CROP); return v; }

    /** "personal" = wallpapers + phone photos + free photo API; "default" = the built-in gradient (unless API source is chosen). */
    /** Where Home's wallpaper comes from: "theme" (the look's own background, the default), "mine" (photos sent from
     *  the phone, else the theme's) or "daily" (the free daily photo plus the phone's photos, the old behaviour). */
    static String wallPick(Context c) {
        if (Look.dot(c)) return "theme"; // nothing behind that Home: no photo is read, or kept in memory
        SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        String prof = p.getString("profile", "main"), v = p.getString("wall_pick", "theme");
        if ("guest".equals(prof)) return "theme";
        if (Kids.PROFILE.equals(prof) && !"daily".equals(v)) return "theme"; // family photos stay out of the kids Home
        if ("one".equals(v) && chosen(c) == null) return "theme";
        return "one".equals(v) || "mine".equals(v) || "daily".equals(v) ? v : "theme";
    }

    /** The one picture chosen on a phone; it stays until another is chosen ("mine" and "daily" take turns). */
    static File chosen(Context c) {
        String f = c.getSharedPreferences("home", Context.MODE_PRIVATE).getString("wall_file", "");
        if (f.isEmpty()) return null;
        File x = new File(f);
        return x.exists() ? x : null;
    }

    static void choose(Context c, File f) {
        c.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString("wall_file", f.getPath()).putString("wall_pick", "one").commit();
    }

    /** [f] is gone: when it was the background, the theme's own comes back. */
    static void unchoose(Context c, File f) {
        SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        if (!f.getPath().equals(p.getString("wall_file", ""))) return;
        SharedPreferences.Editor e = p.edit().remove("wall_file");
        if ("one".equals(p.getString("wall_pick", "theme"))) e.putString("wall_pick", "theme");
        e.commit();
    }

    /** Photos sent from the phone (Settings → Wallpaper → My photos). */
    private static volatile Boolean mine; // cached: Home's signature asks often; loadWalls() (new uploads, settings) clears it

    static boolean hasMine(Context c) {
        Boolean m = mine;
        if (m == null) mine = m = scanMine(c);
        return m;
    }

    private static boolean scanMine(Context c) {
        for (String sub : new String[]{"wallpapers", "photos"}) {
            File dir = c.getExternalFilesDir(sub);
            String[] names = dir == null ? null : dir.list();
            if (names != null) for (String n : names) if (n.matches("(?i).*\\.(jpe?g|png|webp)")) return true;
        }
        return false;
    }

    static String wallMode(Context c) {
        SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        return "guest".equals(p.getString("profile", "main")) ? "default" : p.getString("wall_mode", "personal");
    }

    static Bitmap defaultWall;
    private static int defaultWallDay = -1; // the day the cached photo was picked for
    private static int defaultWallRes; // the drawable the cached photo came from

    /** The wallpaper of the chosen theme variation (Figma drafts), or 0 when the variation has none. */
    static int variantWall(Context c) {
        String t = Cfg.p(c).getString("home_style", "tvos");
        if (Skin.on(c) != null) return -9; // drawn: the viewer's own theme
        return variantWall(t, tv.clean.home.theme.Variant.of(c, t), Cfg.cleanWall(c));
    }

    private static int variantWall(String t, String variant, boolean cleanWall) {
        switch (t + "/" + variant) {
            case "tvos/day": return R.drawable.theme_tvos_day;
            case "tvos/night": return R.drawable.theme_tvos_night;
            case "tvos/kids": return R.drawable.theme_tvos_kids;
            case "mac/hills": return R.drawable.theme_mac_hills;
            case "mac/forest": return R.drawable.theme_mac_forest;
            case "mac/night": return R.drawable.theme_mac_night;
            case "compact/light": return R.drawable.theme_compact_light;
            case "compact/dark": return R.drawable.theme_compact_dark;
            case "compact/colourful": return -1; // drawn: pastel blobs on cream
            case "compact/default": return R.drawable.theme_compact_light; // Ringkas is light by default
            case "mac/default": return R.drawable.theme_mac_hills; // Sonoma
            case "tvos/default": return -2; // drawn: the navy and amber aurora
            case "material/default": return -3; // drawn: Material Flow's plum with blobs
            case "minimal/light": return -8; // paper white
            default: return t.equals("minimal") && !cleanWall || t.equals("nothing") ? -7 : 0; // Clean: today's ONCE photo; with its glow background near black
        }
    }

    /** The ONCE default wallpapers (coast, lake, Bromo), one per day. */
    private static final int[] WALLS = {R.drawable.once_wall_1, R.drawable.once_wall_2, R.drawable.once_wall_3};

    /** The background a look would have, small, for the picker's preview; nothing here touches Home's own copy. Off the main thread. */
    static Bitmap preview(Context ctx, String style, String variant, boolean cleanWall, String pick, int w, int h) {
        try {
            List<File> mine = "one".equals(pick) && chosen(ctx) != null ? java.util.Collections.singletonList(chosen(ctx)) : "mine".equals(pick) ? photos(ctx.getExternalFilesDir("wallpapers"), ctx.getExternalFilesDir("photos"))
                    : "daily".equals(pick) ? photos(new File(ctx.getFilesDir(), "api_wallpapers")) : java.util.Collections.emptyList();
            if (!"minimal".equals(style) || cleanWall) for (File f : mine) { // the first one that can be read
                BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o);
                if (o.outWidth <= 0) continue;
                o.inSampleSize = Integer.highestOneBit(Math.max(1, o.outWidth / w)); o.inJustDecodeBounds = false; o.inPreferredConfig = Bitmap.Config.RGB_565; o.inMutable = "material".equals(style);
                Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
                if (b == null) continue;
                if (b.isMutable()) new Canvas(b).drawColor(0x8C15101C); // as on Home: Material Flow writes straight on it
                return b;
            }
            int vw = variantWall(style, variant, cleanWall), res = vw != 0 ? vw : WALLS[(int) (System.currentTimeMillis() / 86_400_000L) % WALLS.length];
            if (res < 0) return drawn(res, w, h);
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.RGB_565; o.inSampleSize = 2;
            return BitmapFactory.decodeResource(ctx.getResources(), res, o);
        } catch (OutOfMemoryError | RuntimeException e) { return null; }
    }

    /** The pictures in these folders, in the order Home shows them. */
    private static List<File> photos(File... dirs) {
        List<File> out = new java.util.ArrayList<>();
        for (File d : dirs) {
            File[] l = d == null ? null : d.listFiles((x, n) -> n.matches("(?i).*\\.(jpe?g|png|webp)"));
            if (l != null) { Arrays.sort(l); out.addAll(Arrays.asList(l)); }
        }
        return out;
    }

    /** Built-in wallpaper at half resolution (960×540 RGB_565, about 1 MB on a 1080p TV): today's ONCE photo, or the warm
     *  glow gradient if it cannot be decoded. Decoded once and shared by Home and the profile screen. */
    static Bitmap defaultWall(Context ctx, int w, int h) {
        int day = (int) (System.currentTimeMillis() / 86_400_000L);
        int vw = variantWall(ctx), res = vw != 0 ? vw : WALLS[day % WALLS.length]; // a theme variation brings its own photo
        if (defaultWall != null && defaultWallDay == day && defaultWallRes == res) return defaultWall; // a new day picks the next photo
        defaultWallDay = day; defaultWallRes = res; defaultWall = null; // the old one stays alive in its views until they swap it
        w = Math.max(2, w / 2); h = Math.max(2, h / 2);
        if (res == -9) return defaultWall = Skin.wall(Skin.on(ctx), w, h);
        if (res < 0) return defaultWall = drawn(res, w, h); // a look's own drawn background
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap src = BitmapFactory.decodeResource(ctx.getResources(), res, o);
            if (src != null) {
                Bitmap out = Bitmap.createScaledBitmap(src, w, Math.round(w * src.getHeight() / (float) src.getWidth()), true); // keep the aspect: the views CENTER_CROP it
                if (out != src) src.recycle();
                return defaultWall = out;
            }
        } catch (OutOfMemoryError | RuntimeException ignored) { } // fall back to the drawn gradient
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bm);
        c.drawColor(tech.kousozo.tahoetv.core.Brand.NIGHT); // the ONCE evening room: ember, lake and amber glows on cocoa
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        float[][] blobs = {{0.12f, 0.15f, 0.7f, tech.kousozo.tahoetv.core.Brand.LAKE_DEEP & 0xFFFFFF}, {0.9f, 0.2f, 0.6f, tech.kousozo.tahoetv.core.Brand.LAKE & 0xFFFFFF}, {0.65f, 1.05f, 0.65f, tech.kousozo.tahoetv.core.Brand.WARM & 0xFFFFFF}, {0.35f, 0.65f, 0.35f, tech.kousozo.tahoetv.core.Brand.CYAN & 0xFFFFFF}};
        for (float[] b : blobs) {
            float r = b[2] * w;
            p.setShader(new RadialGradient(b[0] * w, b[1] * h, r, 0x8C000000 | (int) b[3], 0x00000000 | (int) b[3], Shader.TileMode.CLAMP));
            c.drawCircle(b[0] * w, b[1] * h, r, p);
        }
        return defaultWall = bm;
    }

    /** The drawn backgrounds of the Figma drafts: a base colour with soft colour blobs {x, y, radius, rgb, alpha}. */
    private static Bitmap drawn(int res, int w, int h) {
        if (res == -3) return Flow.wall(w, h); // Material Flow: plum with soft pink, violet and peach blobs
        int base; float[][] blobs;
        switch (res) {
            case -1: base = 0xFFFFF4E8; blobs = new float[][]{{0.08f, 0.1f, 0.55f, 0xFFC9A8, 0.9f}, {0.92f, 0.15f, 0.55f, 0xC8B6FF, 0.9f}, {0.55f, 1.0f, 0.6f, 0xA8E6CF, 0.9f}}; break; // Ringkas Colourful
            case -2: base = 0xFF0B1026; blobs = new float[][]{{0.12f, 0.25f, 0.6f, 0x1E3A8A, 0.8f}, {0.88f, 0.05f, 0.5f, 0xF59E0B, 0.75f}, {0.95f, 0.6f, 0.55f, 0x7C3AED, 0.7f}, {0.5f, 1.05f, 0.5f, 0xBE185D, 0.45f}}; break; // tvOS aurora
            case -8: base = 0xFFF4F1EA; blobs = new float[][]{{0.3f, 0.85f, 0.4f, 0xFFD9C8, 0.6f}}; break; // Clean: paper white
            default: base = 0xFF0A0A0B; blobs = new float[][]{{0.32f, 0.82f, 0.34f, 0xFF3B3B, 0.22f}}; break; // Clean: near black, red glow
        }
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bm); c.drawColor(base);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        for (float[] b : blobs) {
            float r = b[2] * w; int rgb = (int) b[3];
            p.setShader(new RadialGradient(b[0] * w, b[1] * h, r, (Math.round(b[4] * 255) << 24) | rgb, rgb, Shader.TileMode.CLAMP));
            c.drawCircle(b[0] * w, b[1] * h, r, p);
        }
        return bm;
    }

    private File apiWallpaperDir() {
        return new File(getContext().getFilesDir(), "api_wallpapers");
    }

    /** Wallpapers + phone uploads + free photo API cache (#39), rotated every N minutes. */
    void loadWalls() {
        mine = null;
        walls.clear();
        attributions.clear();
        Context ctx = getContext();
        SharedPreferences p = ctx.getSharedPreferences("home", Context.MODE_PRIVATE);
        WallpaperProvider.Source src = WallpaperProvider.Source.fromKey(p.getString("wall_source", "auto"));
        String pick = wallPick(ctx);
        // Material Flow writes straight on the background: a viewer's photo can be any brightness, the theme's own ones are made for it
        android.graphics.ColorFilter veil = Flow.on(ctx) && ("one".equals(pick) || "mine".equals(pick)) ? new android.graphics.PorterDuffColorFilter(0x8C15101C, android.graphics.PorterDuff.Mode.SRC_ATOP) : null;
        ui.post(() -> { back.setColorFilter(veil); front.setColorFilter(veil); });
        if ("theme".equals(pick)) return; // the look's own background
        if ("one".equals(pick)) { File f = chosen(ctx); if (f != null) walls.add(f.getPath()); wallIndex = 0; return; }
        String mode = wallMode(ctx);
        if ("daily".equals(pick) && "default".equals(mode) && src == WallpaperProvider.Source.GRADIENT) return;
        if ("mine".equals(pick) || "daily".equals(pick)) { // the phone's photos join the daily one
            for (String sub : new String[]{"wallpapers", "photos"}) {
                File dir = ctx.getExternalFilesDir(sub);
                String[] names = dir == null ? null : dir.list();
                if (names == null) continue;
                Arrays.sort(names);
                for (String n : names) if (n.matches("(?i).*\\.(jpe?g|png|webp)")) walls.add(new File(dir, n).getPath());
            }
        }
        if ("daily".equals(pick) && src != WallpaperProvider.Source.GRADIENT) {
            File apiDir = apiWallpaperDir();
            Map<String, String> metaMap = WallpaperProvider.loadAttributionMap(apiDir);
            String[] names = apiDir.list();
            if (names != null) {
                Arrays.sort(names);
                for (String n : names) {
                    if (n.matches("(?i).*\\.(jpe?g|png|webp)")) {
                        String full = new File(apiDir, n).getPath();
                        walls.add(full);
                        String attr = metaMap.get(n);
                        if (attr != null && !attr.isEmpty()) attributions.put(full, attr);
                    }
                }
            }
        }
        wallIndex = p.getInt("wp", 0);
    }

    void maybeRefreshApiWallpaper(boolean force) {
        if (Cfg.plain(getContext())) return;
        Context ctx = getContext();
        SharedPreferences p = ctx.getSharedPreferences("home", Context.MODE_PRIVATE);
        WallpaperProvider.Source src = WallpaperProvider.Source.fromKey(p.getString("wall_source", "auto"));
        if (src == WallpaperProvider.Source.GRADIENT || !"daily".equals(wallPick(ctx))) return;
        long now = System.currentTimeMillis();
        if (!force && now - lastApiFetchMs < 6 * 3600_000L) return;
        lastApiFetchMs = now;
        WallpaperProvider.Theme theme = WallpaperProvider.Theme.fromKey(p.getString("wall_theme", "nature"));
        boolean kidsProfile = Kids.PROFILE.equals(p.getString("profile", "main"));
        String lang = TvViewer.get(ctx).getLanguage();
        String unsplashKey = Cfg.key("unsplash_key", "");
        String pexelsKey = Cfg.key("pexels_key", "");
        tech.kousozo.tahoetv.core.DeviceProfile.Tier tier = DeviceProfiler.current(ctx).getActiveTier();
        File apiDir = apiWallpaperDir();
        Net.bg.execute(() -> {
            WallpaperProvider.PhotoMeta meta = WallpaperProvider.fetchDailyPhoto(
                    src, theme, unsplashKey, pexelsKey, tier, lang, kidsProfile);
            if (meta == null) return;
            File saved = WallpaperProvider.cachePhoto(apiDir, meta);
            if (saved != null) {
                ui.post(() -> {
                    loadWalls();
                    if (contextual == null && (showing == null || "default".equals(showing) || force)) {
                        showWall(true);
                    }
                });
            }
        });
    }

    void refreshWallpaperSettings() {
        if (Cfg.plain(getContext())) { // Classic: one solid colour, no wallpaper bitmaps decoded or kept
            ui.removeCallbacks(rotate);
            back.setImageDrawable(null); front.setImageDrawable(null); back.animate().cancel(); front.animate().cancel();
            back.setScaleX(1f); back.setScaleY(1f); wallBitmap = null; artCache.evictAll();
            setBackgroundColor(0xFF101012); attribution.setVisibility(GONE); setScrims(false);
            return;
        }
        setBackgroundColor(0);
        int customMin = getContext().getSharedPreferences("home", Context.MODE_PRIVATE).getInt("hero_rotate_min", 0);
        if (customMin > 0) rotateMinutes = Math.max(1, customMin);
        loadWalls();
        showWall(false);
        maybeRefreshApiWallpaper(true);
    }

    /** A wallpaper just chosen on a phone (see [choose]): show it now. */
    void showNewest() {
        if (Cfg.plain(getContext())) return;
        loadWalls();
        showWall(true);
    }

    final Runnable rotate = () -> nextWall();

    /** Shows the next photo; false when there is none to switch to (no photos, or a variation keeps its own picture). */
    boolean nextWall() {
        ui.removeCallbacks(rotate);
        if (walls.size() < 2) return false;
        wallIndex = (wallIndex + 1) % walls.size();
        getContext().getSharedPreferences("home", Context.MODE_PRIVATE).edit().putInt("wp", wallIndex).apply();
        showWall(true);
        return true;
    }

    private void updateAttributionView() {
        boolean show = contextual == null && currentAttr != null && !currentAttr.isEmpty();
        if (show) {
            attribution.setText(currentAttr);
            attribution.setVisibility(VISIBLE);
        } else {
            attribution.setVisibility(GONE);
        }
    }

    void showWall(boolean fade) {
        if (Cfg.plain(getContext())) return;
        ui.removeCallbacks(rotate);
        if (walls.isEmpty()) { // the look's own background (or nothing sent yet)
            currentAttr = "";
            wallBitmap = defaultWall(getContext(), W, getResources().getDisplayMetrics().heightPixels);
            if (contextual == null) {
                crossfade(wallBitmap, "default", fade);
                updateAttributionView();
            }
            return;
        }
        if (!Cfg.lite(getContext()) && walls.size() > 1) ui.postDelayed(rotate, rotateMinutes * 60_000L); // Lite: one wallpaper, no crossfades
        String path = walls.get(wallIndex % walls.size());
        String attr = attributions.getOrDefault(path, "");
        decode(path, bm -> {
            wallBitmap = bm;
            currentAttr = attr;
            if (contextual == null) {
                crossfade(bm, path, fade);
                updateAttributionView();
            }
        });
    }

    volatile String contextual; // read on the decoder thread to drop stale work

    /** Show a contextual image (null = back to the wallpaper). */
    void context(File f) {
        if (Cfg.plain(getContext())) return;
        contextual = f == null ? null : f.getPath();
        updateAttributionView();
        if (f == null) { if (wallBitmap != null) crossfade(wallBitmap, "wall", true); return; }
        String path = f.getPath();
        decode(path, bm -> { if (path.equals(contextual)) crossfade(bm, path, true); });
    }

    /** The focused app's artwork as the background: its banner, scaled down then up for a soft blur, darkened a little. */
    void context(android.graphics.drawable.Drawable art, String key) {
        if (Cfg.plain(getContext())) return;
        if (art == null) { context(null); return; }
        String k = artKey(key);
        contextual = k;
        prefetching = null; // focus landed: any queued prefetch is now stale
        updateAttributionView();
        if (LiveTv.PKG.equals(key)) { sharpTahoeLive(k); return; } // its own artwork is meant to be seen, not blurred
        Bitmap hit = artCache.get(k);
        if (hit != null) { crossfade(hit, k, DeviceProfiler.current(getContext()).getHeroAnimMs() > 0); return; } // been here before: no decode
        render(art, k, true);
    }

    /** The same app looks different once its icons and banners are changed. */
    private String artKey(String pkg) { return "app:" + pkg + ' ' + Pack.choice(getContext(), pkg); }

    private volatile String prefetching; // only the newest prefetch is worth doing

    /** Predictive focus (Lean Engine B3): prepare the next tile's background in the direction the viewer is moving,
     *  so the crossfade starts the moment focus lands there. Only fills the cache; never shows anything. */
    void prefetch(android.graphics.drawable.Drawable art, String key) {
        if (art == null || key == null || LiveTv.PKG.equals(key) || Cfg.plain(getContext())) return;
        String k = artKey(key);
        if (artCache.get(k) == null) { prefetching = k; render(art, k, false); }
    }

    /** Finished backgrounds per app, sized for the device: a few full-quality blurs, or many small flat ones. */
    final android.util.LruCache<String, Bitmap> artCache = new android.util.LruCache<String, Bitmap>(artBudget(getContext())) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };

    /** 3 MB on low-RAM or ≤ 1.5 GB devices (the Mi TV Stick), 10 MB otherwise. */
    static int artBudget(Context c) {
        android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return 3 * 1024 * 1024;
        if (Cfg.tiny(c)) return 1536 * 1024; // 512 MB boxes: about one poster
        android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo(); am.getMemoryInfo(mi);
        return am.isLowRamDevice() || mi.totalMem <= 1536L * 1024 * 1024 ? 3 * 1024 * 1024 : 10 * 1024 * 1024;
    }

    private void render(android.graphics.drawable.Drawable source, String k, boolean show) {
        // A private, mutated copy: drawing the dock tile's own banner on this thread while the UI thread draws it races.
        android.graphics.drawable.Drawable.ConstantState cs = source.getConstantState(); final boolean drawn = source instanceof Pack.Stage; // made for this, and only here
        if (cs == null && !drawn) return; // cannot copy it safely off the UI thread: keep the current backdrop
        final android.graphics.drawable.Drawable art = drawn ? source : cs.newDrawable(getResources()).mutate();
        decoder.execute(() -> {
            if (show && !k.equals(contextual)) return;    // focus moved on while this waited: skip stale work
            if (!show && !k.equals(prefetching)) return;  // a newer prefetch replaced this one
            Bitmap ready = artCache.get(k);
            if (ready != null) { // a prefetch finished it first
                if (show) ui.post(() -> { if (k.equals(contextual)) crossfade(ready, k, DeviceProfiler.current(getContext()).getHeroAnimMs() > 0); });
                return;
            }
            tech.kousozo.tahoetv.core.DeviceProfile.Profile prof = DeviceProfiler.current(getContext());
            if (drawn) { // sharp, and light: 0.9 MB, or 0.25 MB on small devices
                boolean full = prof.getEnableHeroBlur(); Bitmap bm = Bitmap.createBitmap(full ? 640 : 480, full ? 360 : 270, full ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
                art.setBounds(0, 0, bm.getWidth(), bm.getHeight()); art.draw(new android.graphics.Canvas(bm));
                artCache.put(k, bm);
                if (show) ui.post(() -> { if (k.equals(contextual)) crossfade(bm, k, prof.getHeroAnimMs() > 0); });
                return;
            }
            int sw = prof.getEnableHeroBlur() ? 160 : 240;
            int sh = prof.getEnableHeroBlur() ? 90 : 135;
            Bitmap b = Bitmap.createBitmap(sw, sh, prof.getEnableHeroBlur() ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
            android.graphics.Canvas c = new android.graphics.Canvas(b);
            art.mutate(); android.graphics.Rect old = art.copyBounds();
            art.setBounds(0, 0, sw, sh); art.draw(c); art.setBounds(old);
            if (!prof.getEnableHeroBlur()) {
                c.drawColor(0x40000000);
                final Bitmap flat = b;
                artCache.put(k, flat);
                if (show) ui.post(() -> { if (k.equals(contextual)) crossfade(flat, k, prof.getHeroAnimMs() > 0); });
                return;
            }
            for (int w = sw / 2; w >= 20; w /= 2) b = Bitmap.createScaledBitmap(b, w, w * 9 / 16, true);
            int H = getResources().getDisplayMetrics().heightPixels, target = Math.min(W / 2, 1280);
            for (int w = b.getWidth() * 2; w <= target; w *= 2) b = Bitmap.createScaledBitmap(b, w, w * 9 / 16, true);
            Bitmap out = Bitmap.createScaledBitmap(b, target, target * H / Math.max(1, W), true);
            new android.graphics.Canvas(out).drawColor(0x40000000);
            artCache.put(k, out);
            if (show) ui.post(() -> { if (k.equals(contextual)) crossfade(out, k, true); });
        });
    }

    /** ONCE Live's picture, sharp: the artwork (mountains and glass screens) on the right, fading into the launcher's dark on the left
     *  where the hero text sits. Drawn once at 1280x720 in RGB_565, so it costs under 2 MB. */
    private void sharpTahoeLive(String k) {
        decoder.execute(() -> {
            Bitmap art = BitmapFactory.decodeResource(getResources(), R.drawable.tahoe_live_hero);
            if (art == null) return;
            int ow = 1280, oh = 720;
            Bitmap out = Bitmap.createBitmap(ow, oh, Bitmap.Config.RGB_565);
            android.graphics.Canvas c = new android.graphics.Canvas(out);
            c.drawColor(Ui.SCRIM);
            int aw = art.getWidth() * oh / art.getHeight();
            android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(art, null, new android.graphics.Rect(ow - aw, 0, ow, oh), p);
            android.graphics.Paint fade = new android.graphics.Paint();
            fade.setShader(new android.graphics.LinearGradient(ow - aw, 0, ow - aw + aw * 0.55f, 0, Ui.SCRIM, Ui.a(0, Ui.SCRIM), android.graphics.Shader.TileMode.CLAMP));
            c.drawRect(ow - aw, 0, ow, oh, fade);
            c.drawColor(0x26000000);
            art.recycle();
            ui.post(() -> { if (k.equals(contextual)) crossfade(out, k, true); });
        });
    }

    static final java.util.concurrent.ExecutorService decoder = Pools.single("decoder"); // never queued behind network I/O

    void decode(String path, Cb<Bitmap> done) {
        decoder.execute(() -> {
            Bitmap bm = Pictures.forView(path, W, getResources().getDisplayMetrics().heightPixels);
            ui.post(() -> {
                if (bm != null) done.accept(bm);
                else if (wallBitmap == null && contextual == null && walls.remove(path)) { wallIndex = walls.isEmpty() ? 0 : wallIndex % walls.size(); showWall(false); } // unreadable: the next one, or the theme's own background; never a black screen
            });
        });
    }

    void crossfade(Bitmap bm, String key, boolean fade) {
        if (key.equals(showing)) return;
        showing = key;
        tech.kousozo.tahoetv.core.DeviceProfile.Profile prof = DeviceProfiler.current(getContext());
        long animMs = prof.getHeroAnimMs();
        boolean motion = animMs > 0 && Ui.motion(getContext()) > 0; // contextual art pushes in fast, wallpapers drift slowly
        boolean slow = contextual == null;
        if (!fade || animMs <= 0 || back.getDrawable() == null) { back.setImageBitmap(bm); kenBurns(back, motion, slow); return; }
        front.animate().cancel();
        front.setImageBitmap(bm); front.setAlpha(0f);
        kenBurns(front, motion, slow);
        front.animate().alpha(1).setDuration(animMs + 240).withEndAction(() -> {
            back.animate().cancel();
            back.setImageBitmap(bm); back.setScaleX(front.getScaleX()); back.setScaleY(front.getScaleY());
            kenBurns(back, motion, slow);
            front.setAlpha(0f); front.setImageDrawable(null); front.setScaleX(1); front.setScaleY(1);
        }).start();
    }

    /** Slow push-in: 16 s on contextual images (the "motion" stand-in for trailers), 40 s ambient drift on wallpapers. */
    static void kenBurns(ImageView v, boolean on, boolean slow) {
        v.animate().cancel();
        if (!on) { v.setScaleX(1); v.setScaleY(1); return; }
        float to = slow ? 1.05f : 1.08f;
        v.animate().scaleX(to).scaleY(to).setDuration(slow ? 40_000 : 16_000).setInterpolator(new android.view.animation.LinearInterpolator()).start();
    }

    /** Live preview in the Home TV hero (#181): plays quietly after dwell, disabled on LIGHT tier / DRM / DASH. */
    void previewChannel(M3u.Channel ch) {
        if (livePreview != null) {
            previewBadge.setText("● " + I18n.get(TvViewer.get(getContext()).getLanguage(), "tv.live_preview"));
            livePreview.focus(ch);
        }
    }

    /** Preview the first of [sources] that plays: the channel's own and backups, then the next channels'. */
    void previewChannels(java.util.List<M3u.Channel> sources) {
        Home h = Home.live;
        if (h != null && !h.previewAllowed()) { stopPreview(); return; } // not while onboarding, the profile picker, or another screen is in front
        if (livePreview != null) {
            previewBadge.setText("● " + I18n.get(TvViewer.get(getContext()).getLanguage(), "tv.live_preview"));
            livePreview.focus(sources);
        }
    }

    void stopPreview() {
        if (livePreview != null) livePreview.stop();
    }

    void releasePreview() {
        if (livePreview != null) livePreview.release();
    }

    /** Swap the editorial text with a short fade-rise. */
    void text(String e, String t, String m) {
        if (t.equals(title.getText().toString()) && e.equals(eyebrow.getText().toString())) { meta.setText(m); return; }
        block.animate().cancel();
        long dOut = Ui.dur(getContext(), Ui.FAST / 2);
        long dIn = Ui.dur(getContext(), Ui.MED);
        if (dIn <= 0) {
            eyebrow.setText(e); title.setText(t); meta.setText(m);
            block.setAlpha(1f); block.setTranslationY(0f);
            return;
        }
        block.animate().alpha(0).translationY(Ui.dp(getContext(), 6)).setDuration(dOut).setInterpolator(Ui.out()).withEndAction(() -> {
            eyebrow.setText(e); title.setText(t); meta.setText(m);
            block.animate().alpha(1).translationY(0).setDuration(dIn).setInterpolator(Ui.out()).start();
        }).start();
    }
}
