package uz.shukur.twrp;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Locale;

/** Tanlangan faylni yozishdan OLDIN tekshiradi. Faylni o'zgartirmaydi. */
final class FileCheck {
    static final class Result {
        boolean ok;
        String name = "?";
        long size = -1;
        String md5 = "";
        String sha256 = "";
        String report = "";
    }

    private FileCheck() {}

    static Result check(ContentResolver cr, Uri uri, boolean isImage) {
        Result r = new Result();
        StringBuilder sb = new StringBuilder();
        try (Cursor cur = cr.query(uri, null, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                int n = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int s = cur.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0) r.name = cur.getString(n);
                if (s >= 0) r.size = cur.getLong(s);
            }
        } catch (Exception e) {
            sb.append("Fayl nomini o'qib bo'lmadi\n");
        }
        String lower = r.name.toLowerCase(Locale.ROOT);
        boolean good = true;

        if (isImage) {
            if (!lower.endsWith(".img")) { good = false; sb.append("XATO: fayl .img emas\n"); }
            if (lower.contains("beyond0lte") || lower.contains("beyond2lte") || lower.contains("beyondx")) {
                good = false;
                sb.append("XATO: bu boshqa model uchun (S10 uchun nomida beyond1lte bo'lishi kerak)\n");
            } else if (!lower.contains("beyond1lte")) {
                good = false;
                sb.append("XATO: nomida 'beyond1lte' yo'q, S10 (SM-G973F) uchun ekani tasdiqlanmadi\n");
            }
            if (r.size < 4L * 1024 * 1024 || r.size > 128L * 1024 * 1024) {
                good = false;
                sb.append("XATO: hajm g'alati (").append(r.size).append(" bayt)\n");
            }
        } else {
            if (!lower.endsWith(".zip")) { good = false; sb.append("XATO: fayl .zip emas\n"); }
            if (r.size < 1024) { good = false; sb.append("XATO: hajm juda kichik\n"); }
        }

        try (InputStream in = cr.openInputStream(uri)) {
            if (in == null) throw new IllegalStateException("oqim ochilmadi");
            MessageDigest md5 = MessageDigest.getInstance("MD5");
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] head = new byte[8];
            int hn = 0;
            byte[] buf = new byte[1 << 16];
            long total = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                if (hn < 8) {
                    int c = Math.min(8 - hn, n);
                    System.arraycopy(buf, 0, head, hn, c);
                    hn += c;
                }
                md5.update(buf, 0, n);
                sha.update(buf, 0, n);
                total += n;
            }
            if (r.size >= 0 && total != r.size) {
                good = false;
                sb.append("XATO: o'qilgan hajm e'lon qilinganiga teng emas\n");
            }
            r.size = total;
            if (isImage) {
                String magic = new String(head, 0, Math.min(hn, 8), java.nio.charset.StandardCharsets.ISO_8859_1);
                if (!"ANDROID!".equals(magic)) {
                    good = false;
                    sb.append("XATO: Android boot/recovery tasviri emas (sarlavha noto'g'ri)\n");
                }
            } else {
                if (hn < 4 || head[0] != 'P' || head[1] != 'K' || head[2] != 3 || head[3] != 4) {
                    good = false;
                    sb.append("XATO: zip sarlavhasi noto'g'ri, fayl buzilgan bo'lishi mumkin\n");
                }
            }
            r.md5 = hex(md5.digest());
            r.sha256 = hex(sha.digest());
        } catch (Exception e) {
            good = false;
            sb.append("XATO: faylni o'qib bo'lmadi: ").append(e.getMessage()).append('\n');
        }

        r.ok = good;
        sb.insert(0, (good ? "TO'G'RI" : "YARAMAYDI") + ": " + r.name + "\n"
                + "Hajm: " + r.size + " bayt\n"
                + "MD5: " + r.md5 + "\n"
                + "SHA-256: " + r.sha256 + "\n");
        r.report = sb.toString();
        return r;
    }

    private static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02x", x));
        return sb.toString();
    }
}
