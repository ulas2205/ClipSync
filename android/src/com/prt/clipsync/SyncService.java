package com.prt.clipsync;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import org.json.JSONObject;

public class SyncService extends Service {

    private static final Object KILIT = new Object();
    public static volatile boolean aktarimSuruyor = false;
    public static volatile String aktarimYon = "";
    public static volatile String aktarimDosya = "";
    public static volatile long aktarimYapilan = 0;
    public static volatile long aktarimToplam = -1;
    private static SyncService ornek;
    private Notification.Builder bildirimBuilder;
    private int sonBildirimYuzde = -1;
    private volatile boolean calisiyor = false;
    private Thread donguThread;
    private ClipboardManager clipboardManager;
    private ClipboardManager.OnPrimaryClipChangedListener panoDinleyici;

    @Override
    public void onCreate() {
        super.onCreate();
        ornek = this;
        baslatBildirim();
        calisiyor = true;
        donguThread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (calisiyor) {
                    try {
                        senkronEt(SyncService.this);
                    } catch (Exception ignored) {
                    }
                    try {
                        Thread.sleep(3000);
                    } catch (InterruptedException e) {
                        break;
                    }
                }
            }
        });
        donguThread.start();

        try {
            clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            panoDinleyici = new ClipboardManager.OnPrimaryClipChangedListener() {
                @Override
                public void onPrimaryClipChanged() {
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                senkronEt(SyncService.this);
                            } catch (Exception ignored) {
                            }
                        }
                    }).start();
                }
            };
            if (clipboardManager != null) clipboardManager.addPrimaryClipChangedListener(panoDinleyici);
        } catch (Exception ignored) {
        }
    }

    private void baslatBildirim() {
        Intent ac = new Intent(this, MainActivity.class);
        ac.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int bayrak = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) bayrak |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 1, ac, bayrak);

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel("senkron") == null) {
                NotificationChannel ch = new NotificationChannel("senkron", "Pano senkronu", NotificationManager.IMPORTANCE_LOW);
                nm.createNotificationChannel(ch);
            }
            b = new Notification.Builder(this, "senkron");
        } else {
            b = new Notification.Builder(this);
        }
        bildirimBuilder = b;
        b.setSmallIcon(android.R.drawable.ic_menu_share);
        b.setContentTitle("ClipSync is running");
        b.setContentText("Clipboard and file sync with PC is on");
        b.setContentIntent(pi);
        b.setOngoing(true);
        Notification n = b.build();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            } else {
                startForeground(1, n);
            }
        } catch (Exception e) {
            try {
                startForeground(1, n);
            } catch (Exception ignored) {
            }
        }
    }

    private void bildirimIlerleme(String yon, String dosya, long yapilan, long toplam) {
        if (bildirimBuilder == null) return;
        int yuzde = toplam > 0 ? (int) (yapilan * 100 / toplam) : -1;
        if (yuzde == sonBildirimYuzde) return;
        sonBildirimYuzde = yuzde;
        try {
            bildirimBuilder.setContentTitle("File transfer");
            if (toplam > 0) {
                bildirimBuilder.setContentText(yon + ": " + dosya + " "
                        + String.format("%.1f / %.1f MB (%%%d)", yapilan / 1048576.0, toplam / 1048576.0, yuzde));
                bildirimBuilder.setProgress(100, yuzde, false);
            } else {
                bildirimBuilder.setContentText(yon + ": " + dosya);
                bildirimBuilder.setProgress(0, 0, true);
            }
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(1, bildirimBuilder.build());
        } catch (Exception ignored) {
        }
    }

    private void bildirimSifirla() {
        sonBildirimYuzde = -1;
        if (bildirimBuilder == null) return;
        try {
            bildirimBuilder.setContentTitle("ClipSync is running");
            bildirimBuilder.setContentText("Clipboard and file sync with PC is on");
            bildirimBuilder.setProgress(0, 0, false);
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(1, bildirimBuilder.build());
        } catch (Exception ignored) {
        }
    }

    private static void dosyalarSenkronla(Context ctx, ClipApi.Ayar a) {
        try {
            java.io.File panoDir = new java.io.File(android.os.Environment.getExternalStorageDirectory(), "Pano");
            if (!panoDir.exists() || !panoDir.isDirectory()) return;
            java.util.Map<String, Long> pc = new java.util.HashMap<String, Long>();
            try {
                String liste = ClipApi.dosyaListele(a);
                for (String satir : liste.split("\\r?\\n")) {
                    String s = satir.trim();
                    if (s.length() == 0) continue;
                    String ad = s;
                    long boyut = -1;
                    int t = s.indexOf('\t');
                    if (t > 0) {
                        ad = s.substring(0, t).trim();
                        try {
                            boyut = Long.parseLong(s.substring(t + 1).trim());
                        } catch (Exception ignored) {
                        }
                    }
                    pc.put(ad, boyut);
                }
            } catch (Exception e) {
                return;
            }
            java.io.File[] dosyalar = panoDir.listFiles();
            if (dosyalar == null) return;
            // Cihaz -> PC
            for (java.io.File f : dosyalar) {
                if (!f.isFile()) continue;
                String ad = f.getName();
                if (ad.startsWith(".")) continue;
                Long pboyut = pc.get(ad);
                if (pboyut == null || pboyut.longValue() != f.length()) {
                    aktarimSuruyor = true;
                    aktarimYon = "Uploading to PC";
                    aktarimDosya = ad;
                    aktarimYapilan = 0;
                    aktarimToplam = f.length();
                    try {
                        ClipApi.dosyaYukleDosyadan(a, ad, f, new ClipApi.Ilerleme() {
                            @Override
                            public void ilerleme(long yapilan, long toplam) {
                                aktarimYapilan = yapilan;
                                aktarimToplam = toplam;
                                if (ornek != null) ornek.bildirimIlerleme(aktarimYon, aktarimDosya, yapilan, toplam);
                            }
                        });
                        pc.put(ad, f.length());
                    } catch (Exception ignored) {
                    } finally {
                        aktarimSuruyor = false;
                        aktarimYapilan = 0;
                        if (ornek != null) ornek.bildirimSifirla();
                    }
                }
            }
            // PC -> Cihaz
            for (java.util.Map.Entry<String, Long> e : pc.entrySet()) {
                String ad = e.getKey();
                java.io.File hedef = new java.io.File(panoDir, ad);
                boolean varMi = hedef.isFile();
                long cboyut = varMi ? hedef.length() : -1;
                boolean boyutFarki = e.getValue() != null && e.getValue().longValue() >= 0
                        && e.getValue().longValue() != cboyut;
                if (!varMi || boyutFarki) {
                    java.io.File gecici = new java.io.File(panoDir, ".sync-tmp-" + ad);
                    aktarimSuruyor = true;
                    aktarimYon = "Downloading to phone";
                    aktarimDosya = ad;
                    aktarimYapilan = 0;
                    aktarimToplam = e.getValue() != null ? e.getValue().longValue() : -1;
                    try {
                        ClipApi.dosyaIndirDosyaya(a, ad, gecici, new ClipApi.Ilerleme() {
                            @Override
                            public void ilerleme(long yapilan, long toplam) {
                                aktarimYapilan = yapilan;
                                aktarimToplam = toplam;
                                if (ornek != null) ornek.bildirimIlerleme(aktarimYon, aktarimDosya, yapilan, toplam);
                            }
                        });
                        if (hedef.exists()) hedef.delete();
                        gecici.renameTo(hedef);
                    } catch (Exception ignored) {
                        try {
                            gecici.delete();
                        } catch (Exception ignored2) {
                        }
                    } finally {
                        aktarimSuruyor = false;
                        aktarimYapilan = 0;
                        if (ornek != null) ornek.bildirimSifirla();
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static void senkronEt(Context ctx) {
        synchronized (KILIT) {
            try {
                ClipApi.Ayar a = ClipApi.ayariYukle(ctx);
                SharedPreferences p = ClipApi.senkronPrefs(ctx);
                JSONObject obj = ClipApi.panoGetir(a);
                long seq = obj.optLong("seq", -1);
                String metin = obj.optString("text", "");
                long sonSeq = p.getLong("seq", -1);
                String sunucuHash = p.getString("sunucuHash", "");
                String cihazHash = p.getString("cihazHash", "");

                if (seq != sonSeq) {
                    if (metin != null && metin.length() > 0) {
                        ClipApi.panoYaz(ctx, metin);
                    }
                    String h = ClipApi.sha(metin == null ? "" : metin);
                    p.edit().putLong("seq", seq).putString("sunucuHash", h).putString("cihazHash", h).apply();
                } else {
                    String cur = ClipApi.panoOku(ctx);
                    if (cur != null && cur.length() > 0) {
                        String h = ClipApi.sha(cur);
                        if (!h.equals(cihazHash) && !h.equals(sunucuHash)) {
                            String resp = ClipApi.panoGonder(a, cur);
                            long yeniSeq = ClipApi.seqParse(resp);
                            SharedPreferences.Editor ed = p.edit()
                                    .putString("cihazHash", h)
                                    .putString("sunucuHash", h);
                            if (yeniSeq >= 0) ed.putLong("seq", yeniSeq);
                            ed.apply();
                        }
                    }
                }
                dosyalarSenkronla(ctx, a);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        calisiyor = false;
        ornek = null;
        try {
            if (clipboardManager != null && panoDinleyici != null) {
                clipboardManager.removePrimaryClipChangedListener(panoDinleyici);
            }
        } catch (Exception ignored) {
        }
        if (donguThread != null) donguThread.interrupt();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
