package uz.shukur.twrp;

import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;

import java.nio.charset.StandardCharsets;

/**
 * 1-versiya: FAQAT O'QISH. Telefonga hech narsa yozilmaydi.
 * Faqat Odin "salomlashuv"i: "ODIN" yuboriladi, javobda "LOKE" kutiladi.
 * Salomlashuvdan keyin sessiya ochilmaydi va hech qanday bo'limga tegilmaydi.
 */
final class OdinProbe {
    static final int SAMSUNG_VID = 0x04E8;

    private OdinProbe() {}

    /** USB qurilma Samsung ekanini va bulk endpointlari borligini tekshiradi. */
    static String describe(UsbDevice d) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("VID:PID = %04X:%04X\n", d.getVendorId(), d.getProductId()));
        sb.append("Interfeyslar: ").append(d.getInterfaceCount()).append('\n');
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface in = d.getInterface(i);
            sb.append("  #").append(i).append(" sinf=0x")
                    .append(Integer.toHexString(in.getInterfaceClass()))
                    .append(" endpointlar=").append(in.getEndpointCount()).append('\n');
        }
        return sb.toString();
    }

    /** Bulk IN va OUT endpointi bor interfeysni topadi (CDC-data sinfi 0x0A afzal). */
    static UsbInterface findDataInterface(UsbDevice d) {
        UsbInterface fallback = null;
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            UsbInterface in = d.getInterface(i);
            if (bulkIn(in) != null && bulkOut(in) != null) {
                if (in.getInterfaceClass() == UsbConstants.USB_CLASS_CDC_DATA) return in;
                if (fallback == null) fallback = in;
            }
        }
        return fallback;
    }

    static UsbEndpoint bulkIn(UsbInterface in) {
        for (int i = 0; i < in.getEndpointCount(); i++) {
            UsbEndpoint e = in.getEndpoint(i);
            if (e.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK
                    && e.getDirection() == UsbConstants.USB_DIR_IN) return e;
        }
        return null;
    }

    static UsbEndpoint bulkOut(UsbInterface in) {
        for (int i = 0; i < in.getEndpointCount(); i++) {
            UsbEndpoint e = in.getEndpoint(i);
            if (e.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK
                    && e.getDirection() == UsbConstants.USB_DIR_OUT) return e;
        }
        return null;
    }

    /** Natija matni; xato bo'lsa ham istisno tashlamaydi. */
    static String handshake(UsbManager mgr, UsbDevice d) {
        if (d.getVendorId() != SAMSUNG_VID) {
            return "XATO: bu Samsung qurilma emas (VID 04E8 kutilgan). Hech narsa yuborilmadi.";
        }
        UsbInterface in = findDataInterface(d);
        if (in == null) {
            return "XATO: ma'lumot interfeysi (bulk IN/OUT) topilmadi. Hech narsa yuborilmadi.\n"
                    + "S10 Download rejimida ekanini tekshiring (ogohlantirishdan keyin Ovoz oshirish bosilgan bo'lishi kerak).";
        }
        UsbEndpoint outEp = bulkOut(in);
        UsbEndpoint inEp = bulkIn(in);
        UsbDeviceConnection c = mgr.openDevice(d);
        if (c == null) return "XATO: qurilma ochilmadi (ruxsat berilmagan bo'lishi mumkin).";
        try {
            if (!c.claimInterface(in, true)) return "XATO: interfeysni egallab bo'lmadi.";
            byte[] hello = "ODIN".getBytes(StandardCharsets.US_ASCII);
            int w = c.bulkTransfer(outEp, hello, hello.length, 2000);
            if (w != hello.length) return "XATO: 'ODIN' yuborilmadi (yozildi=" + w + ").";
            byte[] buf = new byte[64];
            int r = c.bulkTransfer(inEp, buf, buf.length, 3000);
            if (r <= 0) return "XATO: javob kelmadi (r=" + r + "). Download rejimida ekanini tekshiring.";
            String resp = new String(buf, 0, r, StandardCharsets.US_ASCII);
            if (resp.startsWith("LOKE")) {
                return "MUVAFFAQIYATLI: S10 Odin protokoliga javob berdi (LOKE).\n"
                        + "Kabel, LG USB-host va S10 Download rejimi ishlayapti.\n"
                        + "Hech narsa yozilmadi. Sessiya ochilmadi.";
            }
            return "OGOHLANTIRISH: kutilmagan javob: \"" + resp.replaceAll("[^\\x20-\\x7E]", "?") + "\"";
        } finally {
            try { c.releaseInterface(in); } catch (Exception ignored) { }
            c.close();
        }
    }
}
