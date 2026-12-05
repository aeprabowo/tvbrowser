package com.browsertv.bebasiklan;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Playlist TV (format M3U): daftar playlist, unduh + simpan, baca channel, dan cek channel aktif. */
public class IptvStore {

    public static final String UA =
            "Mozilla/5.0 (Linux; Android 10; TV) AppleWebKit/537.36 (KHTML, like Gecko) "
            + "Chrome/124.0.0.0 Safari/537.36";

    /** Hasil cek channel dianggap masih berlaku selama 6 jam. */
    private static final long STATUS_TTL = 6L * 60 * 60 * 1000;
    /** Playlist diunduh ulang setelah 12 jam. */
    private static final long PLAYLIST_TTL = 12L * 60 * 60 * 1000;

    public static class Playlist {
        public String name;
        public String url;

        Playlist(String name, String url) {
            this.name = name;
            this.url = url;
        }
    }

    public static class Channel {
        public String name = "";
        public String url = "";
        public String logo = "";
        public String group = "Lainnya";
        public String userAgent = "";
        public String referrer = "";
        /** 0 = belum dicek, 1 = aktif, -1 = mati */
        public int status = 0;
        /** "hls", "media" (video langsung), atau "web" (halaman web, dibuka di browser) */
        public String kind = "";

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("n", name);
                o.put("u", url);
                o.put("l", logo);
                o.put("g", group);
                o.put("ua", userAgent);
                o.put("r", referrer);
                o.put("k", kind);
            } catch (Exception ignored) {
            }
            return o;
        }

        public static Channel fromJson(JSONObject o) {
            Channel c = new Channel();
            c.name = o.optString("n");
            c.url = o.optString("u");
            c.logo = o.optString("l");
            c.group = o.optString("g");
            c.userAgent = o.optString("ua");
            c.referrer = o.optString("r");
            c.kind = o.optString("k");
            return c;
        }
    }

    private final Context ctx;
    private final SharedPreferences prefs;

    public IptvStore(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        prefs = ctx.getSharedPreferences("iptv", Context.MODE_PRIVATE);
    }

    // ---------------- Daftar playlist ----------------

    public List<Playlist> getPlaylists() {
        List<Playlist> list = new ArrayList<>();
        String raw = prefs.getString("playlists", null);
        if (raw == null) {
            list.add(new Playlist("Free-TV (channel gratis resmi)",
                    "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8"));
            savePlaylists(list);
            return list;
        }
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new Playlist(o.optString("name"), o.optString("url")));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void savePlaylists(List<Playlist> list) {
        JSONArray a = new JSONArray();
        try {
            for (Playlist p : list) {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                o.put("url", p.url);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString("playlists", a.toString()).apply();
    }

    public int getSelectedPlaylist() {
        return prefs.getInt("sel_playlist", 0);
    }

    public void setSelectedPlaylist(int i) {
        prefs.edit().putInt("sel_playlist", i).apply();
    }

    public String getSelectedGroup(String playlistUrl) {
        return prefs.getString("group_" + playlistUrl.hashCode(), null);
    }

    public void setSelectedGroup(String playlistUrl, String group) {
        prefs.edit().putString("group_" + playlistUrl.hashCode(), group).apply();
    }

    // ---------------- Unduh & baca playlist ----------------

    private File cacheFile(String url) {
        return new File(ctx.getFilesDir(), "playlist_" + Integer.toHexString(url.hashCode()) + ".m3u");
    }

    /** Ambil playlist (dari simpanan jika masih baru). Dijalankan di thread latar. */
    public List<Channel> load(String url, boolean forceDownload) throws Exception {
        File f = cacheFile(url);
        String text = null;
        boolean fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < PLAYLIST_TTL;
        if (!forceDownload && fresh) text = readFile(f);
        if (text == null) {
            try {
                text = download(url);
                FileOutputStream fo = new FileOutputStream(f);
                fo.write(text.getBytes("UTF-8"));
                fo.close();
            } catch (Exception e) {
                if (f.exists()) text = readFile(f); // pakai simpanan lama jika internet bermasalah
                else throw e;
            }
        }
        List<Channel> list = parse(text);
        applyCachedStatus(list);
        return list;
    }

    private static final Pattern ATTR = Pattern.compile("([a-zA-Z0-9-]+)=\"([^\"]*)\"");

    /** Membaca format M3U, termasuk baris yang kurang rapi (URL di baris yang sama, dsb.). */
    public static List<Channel> parse(String text) {
        List<Channel> out = new ArrayList<>();
        Channel cur = null;
        String[] lines = text.replace("\r", "").split("\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXTINF")) {
                // Entri sebelumnya yang URL-nya sudah ada di baris #EXTINF
                if (cur != null && !cur.url.isEmpty()) out.add(cur);
                cur = new Channel();
                Matcher m = ATTR.matcher(line);
                while (m.find()) {
                    String k = m.group(1).toLowerCase(Locale.ROOT);
                    String v = m.group(2).trim();
                    if (k.equals("tvg-logo")) cur.logo = v;
                    else if (k.equals("group-title") && !v.isEmpty()) cur.group = v;
                    else if (k.equals("tvg-name") && cur.name.isEmpty()) cur.name = v;
                    else if (k.equals("user-agent") || k.equals("http-user-agent")) cur.userAgent = v;
                    else if (k.equals("http-referrer") || k.equals("referrer")) cur.referrer = v;
                }
                // Nama = teks setelah koma terakhir di luar tanda kutip
                String afterAttrs = line.replaceAll("\"[^\"]*\"", "\"\"");
                // Nama ada setelah koma terakhir, atau setelah tanda kutip terakhir jika komanya hilang
                int lastQuote = afterAttrs.lastIndexOf('"');
                int comma = afterAttrs.indexOf(',', lastQuote + 1);
                if (comma < 0) comma = lastQuote;
                if (comma >= 0) {
                    int realComma = line.length() - (afterAttrs.length() - comma);
                    String title = line.substring(Math.max(0, realComma + 1)).trim();
                    // Kadang URL ikut tertulis di baris yang sama
                    int http = indexOfUrl(title);
                    if (http >= 0) {
                        String u = title.substring(http).trim().split("\\s+")[0];
                        title = title.substring(0, http).trim();
                        if (cur.url.isEmpty()) cur.url = u;
                    }
                    if (!title.isEmpty()) cur.name = title;
                }
                continue;
            }
            if (line.startsWith("#EXTVLCOPT")) {
                if (cur == null) continue;
                String l = line.toLowerCase(Locale.ROOT);
                int eq = line.indexOf('=');
                if (eq < 0) continue;
                String v = line.substring(eq + 1).trim();
                if (l.contains("http-user-agent")) cur.userAgent = v;
                else if (l.contains("http-referrer") || l.contains("http-referer")) cur.referrer = v;
                continue;
            }
            if (line.startsWith("#EXTGRP")) {
                if (cur != null) {
                    int c = line.indexOf(':');
                    if (c >= 0) cur.group = line.substring(c + 1).trim();
                }
                continue;
            }
            if (line.startsWith("#")) continue;
            // Baris URL
            if (cur == null) cur = new Channel();
            String u = line.split("\\s+")[0];
            // Format "url|User-Agent=...&Referer=..."
            int bar = u.indexOf('|');
            if (bar > 0) {
                String opts = u.substring(bar + 1);
                u = u.substring(0, bar);
                for (String kv : opts.split("&")) {
                    int eq = kv.indexOf('=');
                    if (eq <= 0) continue;
                    String k = kv.substring(0, eq).toLowerCase(Locale.ROOT);
                    String v = kv.substring(eq + 1);
                    if (k.equals("user-agent")) cur.userAgent = v;
                    else if (k.equals("referer") || k.equals("referrer")) cur.referrer = v;
                }
            }
            if (!u.startsWith("http")) {
                cur = null;
                continue;
            }
            cur.url = u;
            if (cur.name.isEmpty()) cur.name = SiteStore.hostOf(u);
            out.add(cur);
            cur = null;
        }
        // Channel terakhir yang URL-nya hanya ada di baris #EXTINF
        if (cur != null && !cur.url.isEmpty()) out.add(cur);
        return out;
    }

    private static int indexOfUrl(String s) {
        int a = s.indexOf("http://");
        int b = s.indexOf("https://");
        if (a < 0) return b;
        if (b < 0) return a;
        return Math.min(a, b);
    }

    /** Daftar grup beserta jumlah channel, urut sesuai kemunculan. */
    public static LinkedHashMap<String, Integer> groups(List<Channel> list) {
        LinkedHashMap<String, Integer> g = new LinkedHashMap<>();
        for (Channel c : list) {
            Integer n = g.get(c.group);
            g.put(c.group, n == null ? 1 : n + 1);
        }
        return g;
    }

    // ---------------- Cek channel aktif ----------------

    private Map<String, JSONObject> statusCache;

    private synchronized Map<String, JSONObject> statusMap() {
        if (statusCache != null) return statusCache;
        statusCache = new HashMap<>();
        try {
            File f = new File(ctx.getFilesDir(), "channel_status.json");
            if (f.exists()) {
                JSONObject o = new JSONObject(readFile(f));
                java.util.Iterator<String> it = o.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    statusCache.put(k, o.getJSONObject(k));
                }
            }
        } catch (Exception ignored) {
        }
        return statusCache;
    }

    public synchronized void saveStatus() {
        try {
            JSONObject o = new JSONObject();
            long now = System.currentTimeMillis();
            for (Map.Entry<String, JSONObject> e : statusMap().entrySet()) {
                if (now - e.getValue().optLong("t") < 3 * STATUS_TTL) o.put(e.getKey(), e.getValue());
            }
            FileOutputStream fo = new FileOutputStream(new File(ctx.getFilesDir(), "channel_status.json"));
            fo.write(o.toString().getBytes("UTF-8"));
            fo.close();
        } catch (Exception ignored) {
        }
    }

    private void applyCachedStatus(List<Channel> list) {
        Map<String, JSONObject> m = statusMap();
        long now = System.currentTimeMillis();
        for (Channel c : list) {
            JSONObject s;
            synchronized (this) {
                s = m.get(c.url);
            }
            if (s != null && now - s.optLong("t") < STATUS_TTL) {
                c.status = s.optInt("s");
                c.kind = s.optString("k");
            }
        }
    }

    /** Cek satu channel (dipanggil di thread latar). Mengisi status & jenisnya. */
    public void check(Channel c) {
        String lower = c.url.toLowerCase(Locale.ROOT);
        int st = -1;
        String kind = "";
        if (lower.contains("youtube.com") || lower.contains("youtu.be") || lower.contains("twitch.tv")) {
            st = 1;
            kind = "web";
        } else {
            HttpURLConnection conn = null;
            try {
                conn = open(c.url, c.userAgent, c.referrer, 7000);
                int code = conn.getResponseCode();
                if (code >= 200 && code < 400) {
                    String type = String.valueOf(conn.getContentType()).toLowerCase(Locale.ROOT);
                    InputStream in = conn.getInputStream();
                    byte[] buf = new byte[1024];
                    int n = in.read(buf);
                    in.close();
                    String head = n > 0 ? new String(buf, 0, n, "UTF-8") : "";
                    if (head.trim().startsWith("#EXTM3U") || type.contains("mpegurl")) {
                        st = head.contains("#EXT") ? 1 : -1;
                        kind = "hls";
                    } else if (type.contains("text/html")) {
                        st = 1;
                        kind = "web";
                    } else if (n > 0) {
                        st = 1;
                        kind = (lower.contains(".mpd") || type.contains("dash")) ? "dash" : "media";
                    }
                }
            } catch (Exception e) {
                st = -1;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        c.status = st;
        c.kind = kind;
        JSONObject o = new JSONObject();
        try {
            o.put("s", st);
            o.put("k", kind);
            o.put("t", System.currentTimeMillis());
        } catch (Exception ignored) {
        }
        synchronized (this) {
            statusMap().put(c.url, o);
        }
    }

    // ---------------- HTTP ----------------

    static HttpURLConnection open(String url, String ua, String ref, int timeout) throws Exception {
        for (int i = 0; i < 6; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(timeout);
            c.setReadTimeout(timeout);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", ua == null || ua.isEmpty() ? UA : ua);
            if (ref != null && !ref.isEmpty()) c.setRequestProperty("Referer", ref);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new Exception("redirect");
                url = new URL(new URL(url), loc).toString();
                continue;
            }
            return c;
        }
        throw new Exception("terlalu banyak pengalihan");
    }

    private static String download(String url) throws Exception {
        HttpURLConnection c = open(url, UA, null, 20000);
        if (c.getResponseCode() != 200) {
            int code = c.getResponseCode();
            c.disconnect();
            throw new Exception("HTTP " + code);
        }
        InputStream in = c.getInputStream();
        String s = readAll(in);
        c.disconnect();
        if (!s.contains("#EXTINF") && !s.contains("http")) throw new Exception("bukan playlist M3U");
        return s;
    }

    private static String readFile(File f) {
        try {
            return readAll(new FileInputStream(f));
        } catch (Exception e) {
            return null;
        }
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }
}
