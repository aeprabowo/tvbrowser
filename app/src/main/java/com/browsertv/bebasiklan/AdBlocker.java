package com.browsertv.bebasiklan;

import android.content.Context;
import android.net.Uri;
import android.webkit.WebResourceResponse;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Pemblokir iklan berbasis daftar domain (assets/adhosts.txt).
 * Setiap permintaan ke domain iklan/pelacak dibalas kosong sehingga iklan tidak dimuat.
 */
public class AdBlocker {

    private static final Set<String> HOSTS = new HashSet<>();
    /** Domain yang diblokir sendiri oleh pengguna lewat mode "Tunjuk & Blokir". */
    private static final Set<String> CUSTOM = Collections.synchronizedSet(new HashSet<String>());
    private static boolean loaded = false;
    private static String smartJs = "";

    /** Nama domain khas situs judi online (dipakai untuk banner iklan judi). */
    private static final java.util.regex.Pattern GAMBLING_HOST = java.util.regex.Pattern.compile(
            "(^|[.-])(qq\\d{2,}[a-z0-9-]*|[a-z0-9-]*(slot|gacor|togel|maxwin|sbobet)[a-z0-9-]*|casino[a-z0-9-]*)\\.");

    public static void setCustom(String host, boolean blocked) {
        if (blocked) CUSTOM.add(host); else CUSTOM.remove(host);
    }

    public static synchronized void init(Context ctx) {
        if (loaded) return;
        CUSTOM.addAll(new SiteStore(ctx).getCustomHosts());
        try {
            java.io.InputStream in = ctx.getAssets().open("smart.js");
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            in.close();
            smartJs = bo.toString("UTF-8");
        } catch (Exception ignored) {
        }
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open("adhosts.txt"), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim().toLowerCase(Locale.ROOT);
                if (line.isEmpty() || line.startsWith("#")) continue;
                // Mendukung format "0.0.0.0 domain.com" maupun "domain.com"
                int sp = line.lastIndexOf(' ');
                if (sp >= 0) line = line.substring(sp + 1);
                HOSTS.add(line);
            }
            r.close();
        } catch (Exception ignored) {
        }
        loaded = true;
    }

    /** True jika host (atau salah satu induk domainnya) ada di daftar iklan. */
    public static boolean isAdHost(String host) {
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        if (GAMBLING_HOST.matcher(host).find()) return true;
        while (true) {
            if (HOSTS.contains(host) || CUSTOM.contains(host)) return true;
            int dot = host.indexOf('.');
            if (dot < 0 || dot == host.length() - 1) return false;
            host = host.substring(dot + 1);
            if (host.indexOf('.') < 0) return false; // berhenti di TLD
        }
    }

    public static boolean isAd(Uri uri) {
        return uri != null && isAdHost(uri.getHost());
    }

    public static WebResourceResponse emptyResponse() {
        return new WebResourceResponse("text/plain", "utf-8",
                new ByteArrayInputStream(new byte[0]));
    }

    /** CSS untuk menyembunyikan kotak iklan yang tersisa di halaman. */
    public static final String HIDE_CSS =
            "ins.adsbygoogle,.adsbygoogle,[data-ad-client],[data-ad-slot],"
            + "iframe[src*='doubleclick.net'],iframe[src*='googlesyndication'],"
            + "iframe[id^='google_ads'],div[id^='google_ads'],div[id^='div-gpt-ad'],"
            + "[id^='taboola-'],.trc_related_container,[id^='outbrain'],.OUTBRAIN,"
            + "amp-ad,amp-embed,.ad-container,.ad-wrapper,.ad-banner,.ad-slot,.adslot,"
            + ".advertisement,.ads-banner,.banner-ads,.sticky-ads,.floating-ads,"
            + "[class*='popunder'],ytd-ad-slot-renderer,ytd-promoted-sparkles-web-renderer,"
            + "ytd-display-ad-renderer,ytd-banner-promo-renderer,#masthead-ad,"
            + ".ytp-ad-overlay-container,ytm-promoted-sparkles-web-renderer"
            + "{display:none!important;visibility:hidden!important;height:0!important;}";

    /** Script yang disuntikkan setelah halaman dimuat. */
    public static String injectScript() {
        return "(function(){try{"
                + "if(!document.getElementById('__tvab')){"
                + "var s=document.createElement('style');s.id='__tvab';"
                + "s.textContent=\"" + HIDE_CSS.replace("\"", "\\\"") + "\";"
                + "(document.head||document.documentElement).appendChild(s);}"
                // Usaha terbaik untuk iklan video YouTube: lewati / percepat iklan.
                + "if(location.hostname.indexOf('youtube.com')>=0&&!window.__tvyt){window.__tvyt=1;"
                + "setInterval(function(){try{"
                + "var b=document.querySelector('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button');"
                + "if(b)b.click();"
                + "var p=document.querySelector('.ad-showing video');"
                + "if(p&&isFinite(p.duration)){p.muted=true;p.currentTime=p.duration;}"
                + "}catch(e){}},500);}"
                + "}catch(e){}})();" + smartJs;
    }
}
