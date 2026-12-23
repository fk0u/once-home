package tv.clean.home;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import tech.kousozo.tahoetv.core.DiagLog;
import tech.kousozo.tahoetv.core.PictureRules;

/** Pictures sent to the TV: checked by content, turned upright, scaled once, and saved as a fresh JPEG, so nothing that
 *  came with the file (GPS place, camera data, odd sizes) reaches the disk or the Home. */
final class Pictures {
    private Pictures() {}

    private static final Object LOCK = new Object(); // one at a time: two big decodes at once are what a 1 GB stick can't take

    /** [in] → [out]; false when it is not a picture this TV can open. [avatar]: a 512 px square from the middle. */
    static boolean store(File in, File out, boolean avatar) throws IOException {
        synchronized (LOCK) {
            byte[] head = new byte[16];
            try (InputStream i = new FileInputStream(in)) { if (i.read(head) < 12) return false; }
            if (PictureRules.sniff(head) == null) return false;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(in.getPath(), o);
            if (!PictureRules.acceptable(o.outWidth, o.outHeight)) return false;
            int v = avatar ? PictureRules.AVATAR : PictureRules.WALL;
            o.inSampleSize = PictureRules.sample(o.outWidth, o.outHeight, v, avatar ? v : 1080);
            o.inJustDecodeBounds = false;
            Bitmap bm = null;
            File part = new File(out.getPath() + ".part");
            try {
                bm = BitmapFactory.decodeFile(in.getPath(), o);
                if (bm == null) return false;
                bm = upright(bm, in);
                bm = avatar ? square(bm, PictureRules.AVATAR) : fit(bm);
                if (bm.hasAlpha()) { // a see-through PNG would turn black in a JPEG by chance; make it so on purpose, on the ONCE night colour
                    Bitmap flat = Bitmap.createBitmap(bm.getWidth(), bm.getHeight(), Bitmap.Config.ARGB_8888);
                    android.graphics.Canvas c = new android.graphics.Canvas(flat);
                    c.drawColor(tech.kousozo.tahoetv.core.Brand.NIGHT); c.drawBitmap(bm, 0, 0, null);
                    bm.recycle(); bm = flat;
                }
                try (FileOutputStream f = new FileOutputStream(part)) { if (!bm.compress(Bitmap.CompressFormat.JPEG, 90, f)) return false; }
                return part.renameTo(out);
            } catch (OutOfMemoryError e) {
                DiagLog.add("photo", "gambar " + o.outWidth + "x" + o.outHeight + " terlalu besar untuk memori TV");
                return false;
            } finally {
                part.delete();
                if (bm != null) bm.recycle();
            }
        }
    }

    /** The picture sized for a [w]×[h] view; null when it can't be read or doesn't fit in memory. */
    static Bitmap forView(String path, int w, int h) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            o.inSampleSize = PictureRules.sample(o.outWidth, o.outHeight, w, h);
            o.inJustDecodeBounds = false;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(path, o);
        } catch (OutOfMemoryError | RuntimeException e) {
            DiagLog.add("photo", "gambar tidak bisa ditampilkan (" + e.getClass().getSimpleName() + ")");
            return null;
        }
    }

    /** The middle square of [b] at [size] px, never stretched. Recycles [b] when it makes a new one. */
    static Bitmap square(Bitmap b, int size) {
        int s = Math.min(b.getWidth(), b.getHeight());
        Matrix m = new Matrix(); m.setScale(size / (float) s, size / (float) s);
        Bitmap r = Bitmap.createBitmap(b, (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s, m, true);
        if (r != b) b.recycle();
        return r;
    }

    /** Just big enough to fill a 1080p screen. Of a very long picture only the middle stays: the TV shows no more of it,
     *  and shrinking all of it would leave a few blurry pixels across. */
    private static Bitmap fit(Bitmap b) {
        int w = b.getWidth(), h = b.getHeight(), most = (int) (Math.min(w, h) * 2.4f);
        int cw = Math.min(w, most), ch = Math.min(h, most);
        float k = Math.min(1f, Math.max(PictureRules.WALL / (float) cw, 1080f / ch));
        if (k == 1f && cw == w && ch == h) return b;
        Matrix m = new Matrix(); m.setScale(k, k);
        Bitmap r = Bitmap.createBitmap(b, (w - cw) / 2, (h - ch) / 2, cw, ch, m, true);
        if (r != b) b.recycle();
        return r;
    }

    /** Phones store a portrait photo lying down plus a note which way is up. */
    private static Bitmap upright(Bitmap b, File f) {
        int o;
        try { o = new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL); }
        catch (IOException | RuntimeException e) { return b; }
        Matrix m = new Matrix();
        switch (o) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: m.setScale(-1, 1); break;
            case ExifInterface.ORIENTATION_ROTATE_180: m.setRotate(180); break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL: m.setScale(1, -1); break;
            case ExifInterface.ORIENTATION_TRANSPOSE: m.setRotate(90); m.postScale(-1, 1); break;
            case ExifInterface.ORIENTATION_ROTATE_90: m.setRotate(90); break;
            case ExifInterface.ORIENTATION_TRANSVERSE: m.setRotate(-90); m.postScale(-1, 1); break;
            case ExifInterface.ORIENTATION_ROTATE_270: m.setRotate(-90); break;
            default: return b;
        }
        Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        if (r != b) b.recycle();
        return r;
    }

    static void move(File from, File to) throws IOException {
        if (from.renameTo(to)) return; // replaces the old one
        File part = new File(to.getPath() + ".part"); // other volume: the old file stays until the copy is whole
        try {
            try (InputStream i = new FileInputStream(from); OutputStream o = new FileOutputStream(part)) { byte[] b = new byte[16384]; int n; while ((n = i.read(b)) > 0) o.write(b, 0, n); }
            if (!part.renameTo(to)) throw new IOException("rename failed");
        } finally { part.delete(); }
    }
}
