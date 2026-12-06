package com.prt.clipsync;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.View;
import android.webkit.MimeTypeMap;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int REQ_DOSYA_SEC = 1001;
    private EditText hostEt, portEt, tokenEt;
    private TextView logTv;
    private LinearLayout dosyalarLayout;
    private ProgressBar aktarimBar;
    private TextView aktarimTv;
    private TextView durumKartTv;
    private TextView durumNoktaTv;
    private Handler aktarimHandler;
    private Runnable aktarimGuncelleRunnable;
    private boolean paylasimIslendi = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= 33) {
            try {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42);
            } catch (Exception ignored) {
            }
        }

        ClipApi.Ayar a = ClipApi.ayariYukle(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 28, 28, 28);
        root.setBackgroundColor(Ui.zemin(this));

        TextView baslik = new TextView(this);
        baslik.setText("Pano Paylaş (PC <-> Cihaz)");
        baslik.setTextSize(22);
        baslik.setTextColor(Ui.metin(this));
        baslik.setTypeface(null, android.graphics.Typeface.BOLD);
        baslik.setLetterSpacing(0.02f);
        root.addView(baslik);

        TextView aciklama = new TextView(this);
        aciklama.setText("Senkron açıkken iki tarafta kopyalanan metin karşı tarafa gider. "
                + "Dosyalar PC'de C:\\Pano ile cihazda Pano klasörü arasındadır.");
        aciklama.setTextSize(14);
        aciklama.setTextColor(Ui.ikincilMetin(this));
        root.addView(aciklama);

        // Durum kartı
        LinearLayout durumKart = new LinearLayout(this);
        durumKart.setOrientation(LinearLayout.HORIZONTAL);
        durumKart.setGravity(android.view.Gravity.CENTER_VERTICAL);
        durumKart.setBackground(Ui.kartArkaPlan(this));
        durumKart.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        LinearLayout.LayoutParams dklp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dklp.setMargins(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        durumNoktaTv = new TextView(this);
        durumNoktaTv.setText("●");
        durumNoktaTv.setTextSize(15);
        durumKart.addView(durumNoktaTv);
        durumKartTv = new TextView(this);
        durumKartTv.setTextSize(15);
        durumKartTv.setTextColor(Ui.metin(this));
        LinearLayout.LayoutParams dtlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        dtlp.setMargins(Ui.dp(this, 8), 0, 0, 0);
        durumKart.addView(durumKartTv, dtlp);
        root.addView(durumKart, dklp);

        // Ayarlar ekranda gösterilmez; kayıtlı değerler arka planda kullanılır.
        hostEt = new EditText(this);
        hostEt.setText(a.host);
        portEt = new EditText(this);
        portEt.setText(a.port);
        tokenEt = new EditText(this);
        tokenEt.setText(a.token);

        LinearLayout satir = new LinearLayout(this);
        satir.setOrientation(LinearLayout.HORIZONTAL);
        satir.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        root.addView(satir);
        Button baslatBtn = new Button(this);
        baslatBtn.setText("Senkronu başlat");
        Ui.kucukDugmeStili(baslatBtn, this, true);
        baslatBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { senkronBaslat(); }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        blp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        satir.addView(baslatBtn, blp);

        Button durdurBtn = new Button(this);
        durdurBtn.setText("Senkronu durdur");
        Ui.kucukDugmeStili(durdurBtn, this, false);
        durdurBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopService(new Intent(MainActivity.this, SyncService.class));
                log("Senkron durduruldu.");
                durumKartiniGuncelle();
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        dlp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
        satir.addView(durdurBtn, dlp);

        aktarimTv = new TextView(this);
        aktarimTv.setTextSize(13);
        aktarimTv.setTextColor(Ui.metin(this));
        aktarimTv.setVisibility(View.GONE);
        root.addView(aktarimTv);
        aktarimBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        aktarimBar.setMax(1000);
        aktarimBar.setProgress(0);
        aktarimBar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.birincil(this)));
        aktarimBar.setVisibility(View.GONE);
        root.addView(aktarimBar);

        dosyalarLayout = new LinearLayout(this);
        dosyalarLayout.setOrientation(LinearLayout.VERTICAL);

        TextView gunlukBaslik = new TextView(this);
        gunlukBaslik.setText("Durum:");
        gunlukBaslik.setTextSize(15);
        gunlukBaslik.setTextColor(Ui.ikincilMetin(this));
        root.addView(gunlukBaslik);

        logTv = new TextView(this);
        logTv.setTextSize(13);
        logTv.setTextColor(Ui.ikincilMetin(this));
        logTv.setTextIsSelectable(true);
        root.addView(logTv);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.zemin(this));
        scroll.addView(root);
        TextView altBilgi = new TextView(this);
        altBilgi.setText("Yerel ağda doğrudan senkron • PC " + a.host + ":" + a.port);
        altBilgi.setTextSize(10);
        altBilgi.setTextColor(Ui.ikincilMetin(this));
        altBilgi.setGravity(android.view.Gravity.CENTER);
        altBilgi.setPadding(8, 6, 8, 10);
        LinearLayout sayfa = new LinearLayout(this);
        sayfa.setOrientation(LinearLayout.VERTICAL);
        sayfa.setBackgroundColor(Ui.zemin(this));
        sayfa.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        sayfa.addView(altBilgi);
        setContentView(sayfa);
        Ui.pencereyiBoy(this);

        log(senkronCalisiyorMu() ? "Senkron çalışıyor." : "Senkron kapalı.");
        durumKartiniGuncelle();
        aktarimHandler = new Handler(Looper.getMainLooper());
        aktarimGuncelleRunnable = new Runnable() {
            @Override
            public void run() {
                aktarimDurumunuGuncelle();
                aktarimHandler.postDelayed(this, 400);
            }
        };
        aktarimHandler.post(aktarimGuncelleRunnable);
        handleIntent(getIntent());
    }

    private EditText alan(LinearLayout root, String etiket, String deger) {
        TextView t = new TextView(this);
        t.setText(etiket);
        root.addView(t);
        EditText e = new EditText(this);
        e.setText(deger);
        e.setSingleLine(true);
        root.addView(e);
        return e;
    }

    private Button dugme(LinearLayout root, String yazi, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(yazi);
        Ui.kucukDugmeStili(b, this, true);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 4, 0, 4);
        root.addView(b, lp);
        return b;
    }

    private ClipApi.Ayar ayarAl() {
        ClipApi.Ayar a = new ClipApi.Ayar();
        String h = hostEt.getText().toString().trim();
        String p = portEt.getText().toString().trim();
        String t = tokenEt.getText().toString().trim();
        if (h.length() > 0) a.host = h;
        if (p.length() > 0) a.port = p;
        if (t.length() > 0) a.token = t;
        ClipApi.ayariKaydet(this, a);
        return a;
    }

    private void log(final String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (logTv.getText().length() > 0) logTv.append("\n");
                logTv.append(msg);
            }
        });
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void arkaPlanda(final Runnable r) {
        new Thread(r).start();
    }

    private void pingYap() {
        final ClipApi.Ayar a = ayarAl();
        arkaPlanda(new Runnable() {
            @Override public void run() {
                try {
                    String r = ClipApi.ping(a);
                    log("Bağlantı OK: " + r);
                } catch (Exception e) {
                    log("Bağlantı olmadı: " + e.getMessage());
                }
            }
        });
    }

    private void pcPanosunuAl() {
        final ClipApi.Ayar a = ayarAl();
        arkaPlanda(new Runnable() {
            @Override public void run() {
                try {
                    JSONObject o = ClipApi.panoGetir(a);
                    final long seq = o.optLong("seq", -1);
                    final String metin = o.optString("text", "");
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            boolean ok = ClipApi.panoYaz(MainActivity.this, metin);
                            String h = ClipApi.sha(metin);
                            ClipApi.senkronPrefs(MainActivity.this).edit()
                                    .putLong("seq", seq)
                                    .putString("sunucuHash", h)
                                    .putString("cihazHash", h)
                                    .apply();
                            log(ok ? ("PC panosu cihaza kopyalandı (seq " + seq + "): " + kisalt(metin))
                                    : "PC panosu alındı ama cihaz panosuna yazılamadı.");
                        }
                    });
                } catch (Exception e) {
                    log("PC panosu alınamadı: " + e.getMessage());
                }
            }
        });
    }

    private String kisalt(String s) {
        if (s == null) return "";
        s = s.replace("\n", " ");
        return s.length() > 80 ? s.substring(0, 80) + "..." : s;
    }

    private void cihazPanosunuGonder(final boolean bilgiVer) {
        final ClipApi.Ayar a = ayarAl();
        final String cur = ClipApi.panoOku(this);
        if (cur == null || cur.length() == 0) {
            if (bilgiVer) log("Cihaz panosu okunamadı/boş. Önce metin kopyalayın; "
                    + "Android bu uygulamayı ön planda değilken pano okumaya izin vermez.");
            return;
        }
        final String h = ClipApi.sha(cur);
        final SharedPreferences p = ClipApi.senkronPrefs(this);
        String cihazHash = p.getString("cihazHash", "");
        String sunucuHash = p.getString("sunucuHash", "");
        if (h.equals(cihazHash) || h.equals(sunucuHash)) {
            if (bilgiVer) log("Cihaz panosu zaten PC ile aynı, tekrar gönderilmedi.");
            return;
        }
        arkaPlanda(new Runnable() {
            @Override public void run() {
                try {
                    String resp = ClipApi.panoGonder(a, cur);
                    long seq = ClipApi.seqParse(resp);
                    SharedPreferences.Editor ed = p.edit()
                            .putString("cihazHash", h)
                            .putString("sunucuHash", h);
                    if (seq >= 0) ed.putLong("seq", seq);
                    ed.apply();
                    if (bilgiVer) log("Cihaz panosu PC'ye gönderildi: " + kisalt(cur));
                } catch (Exception e) {
                    if (bilgiVer) log("Cihaz panosu gönderilemedi: " + e.getMessage());
                }
            }
        });
    }

    private boolean senkronCalisiyorMu() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningServiceInfo> liste = am.getRunningServices(20);
            for (ActivityManager.RunningServiceInfo bilgi : liste) {
                if (bilgi.service.getClassName().equals(SyncService.class.getName())) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void durumKartiniGuncelle() {
        if (durumKartTv == null || durumNoktaTv == null) return;
        if (senkronCalisiyorMu()) {
            durumKartTv.setText("Senkron çalışıyor");
            durumNoktaTv.setTextColor(0xFF2E7D32);
        } else {
            durumKartTv.setText("Senkron kapalı");
            durumNoktaTv.setTextColor(0xFF9E9E9E);
        }
    }

    private void senkronBaslat() {
        ayarAl();
        try {
            Intent i = new Intent(this, SyncService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            log("Senkron başlatıldı.");
            durumKartiniGuncelle();
        } catch (Exception e) {
            log("Servis başlatılamadı: " + e.getMessage());
        }
    }

    private void dosyalariListele() {
        final ClipApi.Ayar a = ayarAl();
        arkaPlanda(new Runnable() {
            @Override public void run() {
                try {
                    String icerik = ClipApi.dosyaListele(a);
                    final ArrayList<String> adlar = new ArrayList<String>();
                    for (String s : icerik.split("\\r?\\n")) {
                        String t = s.trim();
                        if (t.length() > 0) adlar.add(t);
                    }
                    runOnUiThread(new Runnable() {
                        @Override public void run() {
                            dosyalarLayout.removeAllViews();
                            if (adlar.size() == 0) {
                                TextView t = new TextView(MainActivity.this);
                                t.setText("Paylaşım klasörü boş.");
                                dosyalarLayout.addView(t);
                                return;
                            }
                            for (final String ad : adlar) {
                                Button b = new Button(MainActivity.this);
                                b.setText("İndir: " + ad);
                                b.setOnClickListener(new View.OnClickListener() {
                                    @Override public void onClick(View v) { dosyaIndir(ad); }
                                });
                                dosyalarLayout.addView(b);
                            }
                        }
                    });
                    log("Dosya listesi alındı (" + adlar.size() + " dosya).");
                } catch (Exception e) {
                    log("Dosya listesi alınamadı: " + e.getMessage());
                }
            }
        });
    }

    private void dosyaIndir(final String ad) {
        final ClipApi.Ayar a = ayarAl();
        arkaPlanda(new Runnable() {
            @Override public void run() {
                try {
                    byte[] data = ClipApi.dosyaIndir(a, ad);
                    String nereye = kaydetIndirilen(ad, data);
                    log("İndirildi (" + data.length + " bayt): " + nereye);
                    toast("Dosya indi: " + ad);
                } catch (Exception e) {
                    log("Dosya indirilemedi: " + e.getMessage());
                }
            }
        });
    }

    private String kaydetIndirilen(String ad, byte[] data) throws Exception {
        if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
            java.io.File kok = Environment.getExternalStorageDirectory();
            java.io.File dir = new java.io.File(kok, "Pano");
            if (!dir.exists()) dir.mkdirs();
            java.io.File f = new java.io.File(dir, ad);
            OutputStream out = new java.io.FileOutputStream(f);
            out.write(data);
            out.close();
            return "Pano/" + ad;
        }
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                ContentValues deger = new ContentValues();
                deger.put(MediaStore.Downloads.DISPLAY_NAME, ad);
                String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(
                        MimeTypeMap.getFileExtensionFromUrl(ad));
                deger.put(MediaStore.Downloads.MIME_TYPE, mime != null ? mime : "application/octet-stream");
                deger.put(MediaStore.Downloads.RELATIVE_PATH, "Download/Pano");
                deger.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, deger);
                if (uri != null) {
                    OutputStream out = getContentResolver().openOutputStream(uri);
                    out.write(data);
                    out.close();
                    deger.clear();
                    deger.put(MediaStore.Downloads.IS_PENDING, 0);
                    getContentResolver().update(uri, deger, null, null);
                    return "Download/Pano/" + ad;
                }
            } catch (Exception ignored) {
            }
        }
        java.io.File dir = getExternalFilesDir(null);
        java.io.File f = new java.io.File(dir, ad);
        OutputStream out = new java.io.FileOutputStream(f);
        out.write(data);
        out.close();
        return f.getAbsolutePath();
    }

    private void tumDosyaErisimiAc() {
        if (Build.VERSION.SDK_INT >= 30 && Environment.isExternalStorageManager()) {
            log("Tüm dosya erişimi zaten açık; indirmeler /sdcard/Pano klasörüne gidecek.");
            return;
        }
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
            log("Açılan ekranda üstteki anahtarı açıp geri dönün.");
        } catch (Exception e) {
            try {
                Intent i2 = new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                startActivity(i2);
            } catch (Exception e2) {
                log("Erişim ayarı açılamadı: " + e2.getMessage());
            }
        }
    }

    private void dosyaSec() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "Dosya seç"), REQ_DOSYA_SEC);
        } catch (Exception e) {
            log("Dosya seçici açılamadı: " + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DOSYA_SEC && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            arkaPlanda(new Runnable() {
                @Override public void run() { uriYukle(uri); }
            });
        }
    }

    private void uriYukle(Uri uri) {
        java.io.File gecici = null;
        try {
            ClipApi.Ayar a = ClipApi.ayariYukle(this);
            String ad = temizDosyaAdi(uri);
            gecici = java.io.File.createTempFile("yukle-", ".tmp", getCacheDir());
            InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("dosya okunamadı");
            OutputStream out = new java.io.FileOutputStream(gecici);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            in.close();
            out.flush();
            out.close();
            ClipApi.dosyaYukleDosyadan(a, ad, gecici);
            log("Dosya PC'ye gönderildi: " + ad + " (" + gecici.length() + " bayt)");
            toast("Gönderildi: " + ad);
        } catch (Exception e) {
            log("Dosya gönderilemedi: " + e.getMessage());
        } finally {
            if (gecici != null) gecici.delete();
        }
    }

    private byte[] okuUri(Uri uri) throws Exception {
        InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("dosya okunamadı");
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        in.close();
        return bos.toByteArray();
    }

    private String temizDosyaAdi(Uri uri) {
        String ad = null;
        try {
            Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null && c.moveToFirst()) {
                int i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) ad = c.getString(i);
            }
            if (c != null) c.close();
        } catch (Exception ignored) {
        }
        if (ad == null || ad.length() == 0) {
            String path = uri.getLastPathSegment();
            ad = path != null ? path : "dosya";
        }
        ad = ad.replace('/', '_').replace('\\', '_').trim();
        ad = ad.replaceAll("[^A-Za-z0-9._\\- ]", "_");
        if (ad.length() == 0) ad = "dosya";
        return ad;
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_SEND.equals(action)) {
            paylasimIslendi = true;
            Uri stream = null;
            try {
                stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            } catch (Exception ignored) {
            }
            CharSequence text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if (stream != null) {
                final Uri u = stream;
                arkaPlanda(new Runnable() {
                    @Override public void run() { uriYukle(u); }
                });
                log("Paylaşılan dosya PC'ye gönderiliyor...");
            } else if (text != null && text.length() > 0) {
                final String metin = text.toString();
                final String h = ClipApi.sha(metin);
                // onResume otomatik gönderimi ile çift gönderimi engelle
                ClipApi.senkronPrefs(this).edit()
                        .putString("cihazHash", h)
                        .putString("sunucuHash", h)
                        .apply();
                final ClipApi.Ayar a = ClipApi.ayariYukle(this);
                arkaPlanda(new Runnable() {
                    @Override public void run() {
                        try {
                            String resp = ClipApi.panoGonder(a, metin);
                            long seq = ClipApi.seqParse(resp);
                            SharedPreferences.Editor ed = ClipApi.senkronPrefs(MainActivity.this).edit();
                            if (seq >= 0) ed.putLong("seq", seq);
                            ed.apply();
                            log("Paylaşılan metin PC panosuna gönderildi.");
                            toast("Metin PC panosuna gönderildi");
                        } catch (Exception e) {
                            log("Paylaşılan metin gönderilemedi: " + e.getMessage());
                        }
                    }
                });
            }
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            paylasimIslendi = true;
            try {
                final ArrayList<Uri> uris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
                if (uris != null && uris.size() > 0) {
                    arkaPlanda(new Runnable() {
                        @Override public void run() {
                            for (Uri u : uris) uriYukle(u);
                        }
                    });
                    log(uris.size() + " dosya PC'ye gönderiliyor...");
                }
            } catch (Exception e) {
                log("Paylaşım işlenemedi: " + e.getMessage());
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void aktarimDurumunuGuncelle() {
        if (aktarimBar == null || aktarimTv == null) return;
        durumKartiniGuncelle();
        if (SyncService.aktarimSuruyor) {
            long yapilan = SyncService.aktarimYapilan;
            long toplam = SyncService.aktarimToplam;
            String metin;
            if (toplam > 0) {
                int yuzde = (int) (yapilan * 100 / toplam);
                if (yuzde < 0) yuzde = 0;
                if (yuzde > 100) yuzde = 100;
                metin = SyncService.aktarimYon + ": " + SyncService.aktarimDosya + "  "
                        + String.format("%.1f / %.1f MB", yapilan / 1048576.0, toplam / 1048576.0)
                        + " (%" + yuzde + ")";
                aktarimBar.setIndeterminate(false);
                aktarimBar.setProgress(yuzde * 10);
            } else {
                metin = SyncService.aktarimYon + ": " + SyncService.aktarimDosya + "  "
                        + String.format("%.1f MB", yapilan / 1048576.0);
                aktarimBar.setIndeterminate(true);
            }
            aktarimTv.setText(metin);
            aktarimTv.setVisibility(View.VISIBLE);
            aktarimBar.setVisibility(View.VISIBLE);
        } else {
            aktarimTv.setVisibility(View.GONE);
            aktarimBar.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onDestroy() {
        if (aktarimHandler != null && aktarimGuncelleRunnable != null) {
            aktarimHandler.removeCallbacks(aktarimGuncelleRunnable);
        }
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        durumKartiniGuncelle();
        if (paylasimIslendi) {
            paylasimIslendi = false;
            return;
        }
        // Uygulama ön plandayken cihazda yeni kopyalama yapılmışsa PC'ye it.
        cihazPanosunuGonder(false);
    }
}
