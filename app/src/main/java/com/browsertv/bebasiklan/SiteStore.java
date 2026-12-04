package com.browsertv.bebasiklan;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Menyimpan daftar website pilihan pengguna dan pengaturan sederhana. */
public class SiteStore {

    public static class Site {
        public String name;
        public String url;

        public Site(String name, String url) {
            this.name = name;
            this.url = url;
        }
    }

    private static final String PREFS = "browser_tv";
    private static final String KEY_SITES = "sites";
    private static final String KEY_ALLOW = "adblock_off_hosts";

    private final SharedPreferences prefs;

    public SiteStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public List<Site> getSites() {
        List<Site> list = new ArrayList<>();
        String raw = prefs.getString(KEY_SITES, null);
        if (raw == null) {
            // Contoh awal — bisa diubah/dihapus dari aplikasi.
            list.add(new Site("Google", "https://www.google.com"));
            list.add(new Site("YouTube", "https://www.youtube.com"));
            list.add(new Site("Wikipedia", "https://id.wikipedia.org"));
            saveSites(list);
            return list;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new Site(o.optString("name"), o.optString("url")));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void saveSites(List<Site> sites) {
        JSONArray arr = new JSONArray();
        try {
            for (Site s : sites) {
                JSONObject o = new JSONObject();
                o.put("name", s.name);
                o.put("url", s.url);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString(KEY_SITES, arr.toString()).apply();
    }

    public void addSite(String name, String url) {
        List<Site> list = getSites();
        list.add(new Site(name, url));
        saveSites(list);
    }

    // ---- Pengaturan ----

    public boolean getBool(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    public void setBool(String key, boolean value) {
        prefs.edit().putBoolean(key, value).apply();
    }

    /** Situs yang pemblokir iklannya dimatikan oleh pengguna (jika situs jadi rusak). */
    public Set<String> getAdblockOffHosts() {
        return new HashSet<>(prefs.getStringSet(KEY_ALLOW, new HashSet<String>()));
    }

    public void setAdblockOff(String host, boolean off) {
        Set<String> set = getAdblockOffHosts();
        if (off) set.add(host); else set.remove(host);
        prefs.edit().putStringSet(KEY_ALLOW, set).apply();
    }

    // ---- Blokir custom buatan pengguna ----

    private static final String KEY_CUSTOM_HOSTS = "custom_block_hosts";
    private static final String KEY_CUSTOM_RULES = "custom_hide_rules";

    /** Satu aturan sembunyikan elemen: berlaku di situs {@code host}. */
    public static class HideRule {
        public String host;
        public String selector;

        public HideRule(String host, String selector) {
            this.host = host;
            this.selector = selector;
        }
    }

    public Set<String> getCustomHosts() {
        return new HashSet<>(prefs.getStringSet(KEY_CUSTOM_HOSTS, new HashSet<String>()));
    }

    public void setCustomHost(String host, boolean blocked) {
        Set<String> set = getCustomHosts();
        if (blocked) set.add(host); else set.remove(host);
        prefs.edit().putStringSet(KEY_CUSTOM_HOSTS, set).apply();
    }

    public List<HideRule> getHideRules() {
        List<HideRule> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_RULES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                list.add(new HideRule(o.optString("host"), o.optString("selector")));
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public void saveHideRules(List<HideRule> rules) {
        JSONArray arr = new JSONArray();
        try {
            for (HideRule r : rules) {
                JSONObject o = new JSONObject();
                o.put("host", r.host);
                o.put("selector", r.selector);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs.edit().putString(KEY_CUSTOM_RULES, arr.toString()).apply();
    }

    public void addHideRule(String host, String selector) {
        List<HideRule> list = getHideRules();
        for (HideRule r : list) {
            if (r.host.equals(host) && r.selector.equals(selector)) return;
        }
        list.add(new HideRule(host, selector));
        saveHideRules(list);
    }

    /** Semua selector yang berlaku untuk situs ini. */
    public List<String> selectorsFor(String host) {
        List<String> out = new ArrayList<>();
        for (HideRule r : getHideRules()) {
            if (r.host.equals(host)) out.add(r.selector);
        }
        return out;
    }

    // ---- Situs tujuan yang selalu diizinkan (tanpa konfirmasi) ----

    private static final String KEY_TRUSTED_NAV = "trusted_nav";

    public Set<String> getTrustedNav() {
        return new HashSet<>(prefs.getStringSet(KEY_TRUSTED_NAV, new HashSet<String>()));
    }

    public void addTrustedNav(String base) {
        Set<String> set = getTrustedNav();
        set.add(base);
        prefs.edit().putStringSet(KEY_TRUSTED_NAV, set).apply();
    }

    /** "m.video.example.co.id" -> "example.co.id" (perkiraan domain utama). */
    public static String baseDomain(String host) {
        if (host == null) return "";
        host = host.toLowerCase(Locale.ROOT);
        String[] p = host.split("\\.");
        if (p.length <= 2) return host;
        String sld = p[p.length - 2];
        boolean twoPartTld = p[p.length - 1].length() == 2 && (sld.length() <= 3
                || sld.equals("gov") || sld.equals("web") || sld.equals("sch"));
        int keep = twoPartTld ? 3 : 2;
        if (p.length <= keep) return host;
        StringBuilder sb = new StringBuilder();
        for (int i = p.length - keep; i < p.length; i++) {
            if (sb.length() > 0) sb.append('.');
            sb.append(p[i]);
        }
        return sb.toString();
    }

    // ---- Utilitas URL ----

    /** Mengubah teks yang diketik menjadi URL. Jika bukan alamat, dicari di Google. */
    public static String toUrl(String input) {
        String s = input == null ? "" : input.trim();
        if (s.isEmpty()) return "https://www.google.com";
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return s;
        if (!s.contains(" ") && s.contains(".")) return "https://" + s;
        return "https://www.google.com/search?q=" + Uri.encode(s);
    }

    public static String hostOf(String url) {
        try {
            String h = Uri.parse(url).getHost();
            if (h == null) return "";
            h = h.toLowerCase(Locale.ROOT);
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (Exception e) {
            return "";
        }
    }
}
