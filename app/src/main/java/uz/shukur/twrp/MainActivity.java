package uz.shukur.twrp;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;

public class MainActivity extends Activity {
    private static final String ACTION_USB_PERMISSION = "uz.shukur.twrp.USB_PERMISSION";
    private static final int REQ_TWRP = 1, REQ_ROM = 2, REQ_MULTI = 3;

    private UsbManager usb;
    private UsbDevice s10;
    private TextView log;
    private ScrollView scroll;
    private Button btnHello;
    private boolean receiverOn;

    private final BroadcastReceiver permReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context ctx, Intent intent) {
            if (!ACTION_USB_PERMISSION.equals(intent.getAction())) return;
            boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
            if (granted) {
                println("USB ruxsati berildi.");
                btnHello.setEnabled(s10 != null);
            } else {
                println("USB ruxsati RAD etildi. Qaytadan qidiring va ruxsat bering.");
            }
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        usb = (UsbManager) getSystemService(Context.USB_SERVICE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(18, 18, 22));
        int p = dp(16);
        root.setPadding(p, dp(32), p, p);

        TextView title = new TextView(this);
        title.setText("TWRP o'rnatuvchi (1-versiya: faqat o'qish)");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        root.addView(title);

        TextView note = new TextView(this);
        note.setText("Bu versiya S10 ga HECH NARSA YOZMAYDI. U faqat kabel va aloqani tekshiradi hamda fayllarni tekshiradi.");
        note.setTextColor(Color.rgb(160, 200, 160));
        note.setTextSize(13);
        note.setPadding(0, dp(6), 0, dp(10));
        root.addView(note);

        Button btnScan = button("1) S10 ni qidirish");
        btnHello = button("2) Salomlashish (ODIN → LOKE)");
        btnHello.setEnabled(false);
        Button btnTwrp = button("3) TWRP faylini tanlash (.img)");
        Button btnMulti = button("4) Multi-Disabler zip tanlash");
        Button btnRom = button("5) ROM zip tanlash");
        Button btnWrite = button("Yozish: 2-versiyada (hozircha yopiq)");
        btnWrite.setEnabled(false);
        root.addView(btnScan);
        root.addView(btnHello);
        root.addView(btnTwrp);
        root.addView(btnMulti);
        root.addView(btnRom);
        root.addView(btnWrite);

        log = new TextView(this);
        log.setTextColor(Color.rgb(220, 220, 220));
        log.setTextSize(12);
        log.setTypeface(android.graphics.Typeface.MONOSPACE);
        log.setTextIsSelectable(true);
        scroll = new ScrollView(this);
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        btnScan.setOnClickListener(v -> scan());
        btnHello.setOnClickListener(v -> hello());
        btnTwrp.setOnClickListener(v -> pick(REQ_TWRP));
        btnMulti.setOnClickListener(v -> pick(REQ_MULTI));
        btnRom.setOnClickListener(v -> pick(REQ_ROM));

        IntentFilter f = new IntentFilter(ACTION_USB_PERMISSION);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(permReceiver, f, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(permReceiver, f);
        }
        receiverOn = true;

        if (!getPackageManager().hasSystemFeature("android.hardware.usb.host")) {
            println("DIQQAT: bu telefon USB-host (OTG) ni qo'llamaydi. Ilova ishlamaydi.");
        } else {
            println("Tayyor. S10 ni Download rejimiga kiriting, kabelni ulang, so'ng 1-tugmani bosing.");
            println("Eslatma: ogohlantirish ekranida Ovoz OSHIRISH tugmasini QISQA bosing (davom etish).");
            println("Uzoq bosmang: uzoq bosish bootloader qulfini ochadi va ma'lumotlarni o'chiradi.");
        }
    }

    @Override protected void onDestroy() {
        if (receiverOn) {
            try { unregisterReceiver(permReceiver); } catch (Exception ignored) { }
            receiverOn = false;
        }
        super.onDestroy();
    }

    private void scan() {
        s10 = null;
        btnHello.setEnabled(false);
        HashMap<String, UsbDevice> list = usb.getDeviceList();
        if (list.isEmpty()) {
            println("USB qurilma topilmadi. Kabelni (ma'lumot uzatadigan USB-C) tekshiring.");
            return;
        }
        for (UsbDevice d : list.values()) {
            println("Topildi: " + d.getDeviceName());
            println(OdinProbe.describe(d));
            if (d.getVendorId() == OdinProbe.SAMSUNG_VID) s10 = d;
        }
        if (s10 == null) {
            println("Samsung (VID 04E8) qurilma yo'q.");
            return;
        }
        if (usb.hasPermission(s10)) {
            println("Samsung qurilma topildi, ruxsat bor.");
            btnHello.setEnabled(true);
        } else {
            println("Samsung qurilma topildi. Ruxsat so'ralmoqda...");
            Intent i = new Intent(ACTION_USB_PERMISSION).setPackage(getPackageName());
            int flags = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
            usb.requestPermission(s10, PendingIntent.getBroadcast(this, 0, i, flags));
        }
    }

    private void hello() {
        final UsbDevice d = s10;
        if (d == null) { println("Avval 1-tugma bilan S10 ni toping."); return; }
        btnHello.setEnabled(false);
        println("Salomlashish boshlandi (faqat 'ODIN' yuboriladi)...");
        new Thread(() -> {
            String res;
            try {
                res = OdinProbe.handshake(usb, d);
            } catch (Throwable t) {
                res = "XATO: " + t;
            }
            final String out = res;
            runOnUiThread(() -> {
                println(out);
                btnHello.setEnabled(true);
            });
        }).start();
    }

    private void pick(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        startActivityForResult(i, req);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        final boolean img = req == REQ_TWRP;
        println("Fayl tekshirilmoqda...");
        new Thread(() -> {
            FileCheck.Result r = FileCheck.check(getContentResolver(), uri, img);
            runOnUiThread(() -> println(r.report));
        }).start();
    }

    private void println(String s) {
        log.append(s + "\n\n");
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private Button button(String t) {
        Button b = new Button(this);
        b.setText(t);
        b.setAllCaps(false);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
