package com.prt.clipsync;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class ClipApi {

    public static class Ayar {
        public String host = "192.168.0.14";
        public String port = "8765";
        public String token = "ulas-pano";
    }

    public static Ayar ayariYukle(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences("ayarlar", Context.MODE_PRIVATE);
        Ayar a = new Ayar();
        a.host = p.getString("host", a.host);
        a.port = p.getString("port", a.port);
        a.token = p.getString("token", a.token);
        return a;
    }

    public static void ayariKaydet(Context ctx, Ayar a) {
        ctx.getSharedPreferences("ayarlar", Context.MODE_PRIVATE).edit()
                .putString("host", a.host)
                .putString("port", a.port)
                .putString("token", a.token)
                .apply();
    }

    public static SharedPreferences senkronPrefs(Context ctx) {
        return ctx.getSharedPreferences("senkron", Context.MODE_PRIVATE);
    }

    public static String sha(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }

    public static String panoOku(Context ctx) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return null;
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return null;
            CharSequence cs = clip.getItemAt(0).coerceToText(ctx);
            if (cs == null) return null;
            return cs.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean panoYaz(Context ctx, String text) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(ClipData.newPlainText("pano", text));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static String baseUrl(Ayar a) {
        return "http://" + a.host + ":" + a.port;
    }

    private static byte[] iste(Ayar a, String method, String path, byte[] body) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl(a) + path).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(15000);
        conn.setRequestMethod(method);
        conn.setRequestProperty("X-Clip-Token", a.token);
        conn.setRequestProperty("Connection", "close");
        if (body != null) {
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(body.length);
            conn.setRequestProperty("Content-Type", "application/octet-stream");
            OutputStream out = conn.getOutputStream();
            out.write(body);
            out.flush();
            out.close();
        }
        int code = conn.getResponseCode();
        InputStream in = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
        byte[] data = new byte[0];
        if (in != null) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            in.close();
            data = bos.toByteArray();
        }
        conn.disconnect();
        if (code >= 400) {
            String msg = new String(data, StandardCharsets.UTF_8).trim();
            throw new IOException("HTTP " + code + (msg.length() > 0 ? " " + msg : ""));
        }
        return data;
    }

    public static String ping(Ayar a) throws Exception {
        return new String(iste(a, "GET", "/ping", null), StandardCharsets.UTF_8).trim();
    }

    public static JSONObject panoGetir(Ayar a) throws Exception {
        String s = new String(iste(a, "GET", "/clipboard", null), StandardCharsets.UTF_8);
        return new JSONObject(s);
    }

    public static String panoGonder(Ayar a, String text) throws Exception {
        byte[] data = iste(a, "POST", "/clipboard", text.getBytes(StandardCharsets.UTF_8));
        return new String(data, StandardCharsets.UTF_8).trim();
    }

    public static long seqParse(String resp) {
        try {
            int i = resp.indexOf("seq=");
            if (i >= 0) return Long.parseLong(resp.substring(i + 4).trim());
        } catch (Exception ignored) {
        }
        return -1;
    }

    public static String dosyaListele(Ayar a) throws Exception {
        return new String(iste(a, "GET", "/files", null), StandardCharsets.UTF_8);
    }

    private static String dosyaYolu(String ad) throws Exception {
        String enc = URLEncoder.encode(ad, "UTF-8").replace("+", "%20");
        return "/files/" + enc;
    }

    public static byte[] dosyaIndir(Ayar a, String ad) throws Exception {
        return iste(a, "GET", dosyaYolu(ad), null);
    }

    public static String dosyaYukle(Ayar a, String ad, byte[] data) throws Exception {
        byte[] r = iste(a, "POST", dosyaYolu(ad), data);
        return new String(r, StandardCharsets.UTF_8).trim();
    }

    public interface Ilerleme {
        void ilerleme(long yapilan, long toplam);
    }

    public static void dosyaYukleDosyadan(Ayar a, String ad, java.io.File dosya) throws Exception {
        dosyaYukleDosyadan(a, ad, dosya, null);
    }

    public static void dosyaYukleDosyadan(Ayar a, String ad, java.io.File dosya, Ilerleme cb) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl(a) + dosyaYolu(ad)).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(0);
        conn.setRequestMethod("POST");
        conn.setRequestProperty("X-Clip-Token", a.token);
        conn.setRequestProperty("Content-Type", "application/octet-stream");
        conn.setRequestProperty("Connection", "close");
        conn.setDoOutput(true);
        conn.setFixedLengthStreamingMode(dosya.length());
        java.io.FileInputStream in = new java.io.FileInputStream(dosya);
        OutputStream out = conn.getOutputStream();
        byte[] buf = new byte[8192];
        int n;
        long yapilan = 0;
        long toplam = dosya.length();
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            yapilan += n;
            if (cb != null) cb.ilerleme(yapilan, toplam);
        }
        in.close();
        out.flush();
        out.close();
        int code = conn.getResponseCode();
        conn.disconnect();
        if (code >= 400) throw new IOException("HTTP " + code);
    }

    public static void dosyaIndirDosyaya(Ayar a, String ad, java.io.File hedef) throws Exception {
        dosyaIndirDosyaya(a, ad, hedef, null);
    }

    public static void dosyaIndirDosyaya(Ayar a, String ad, java.io.File hedef, Ilerleme cb) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl(a) + dosyaYolu(ad)).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(0);
        conn.setRequestMethod("GET");
        conn.setRequestProperty("X-Clip-Token", a.token);
        conn.setRequestProperty("Connection", "close");
        int code = conn.getResponseCode();
        if (code >= 400) {
            conn.disconnect();
            throw new IOException("HTTP " + code);
        }
        long toplam = conn.getContentLengthLong();
        InputStream in = conn.getInputStream();
        java.io.FileOutputStream out = new java.io.FileOutputStream(hedef);
        byte[] buf = new byte[8192];
        int n;
        long yapilan = 0;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
            yapilan += n;
            if (cb != null) cb.ilerleme(yapilan, toplam);
        }
        in.close();
        out.flush();
        out.close();
        conn.disconnect();
    }
}
