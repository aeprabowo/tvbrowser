package com.browsertv.bebasiklan;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Pembaruan otomatis: memeriksa rilis terbaru di GitHub, mengunduh APK-nya,
 * lalu membuka layar pemasangan Android.
 */
public class Updater {

    /** Repository GitHub tempat rilis APK dipublikasikan. */
    public static final String REPO = "aeprabowo/tvbrowser";

    private static final String API = "https://api.github.com/repos/" + REPO + "/releases/latest";

    public static int currentVersion(Activity a) {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String currentVersionName(Activity a) {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /**
     * Periksa versi baru. {@code silent}: jika true, tidak menampilkan apa pun
     * kecuali ada versi baru (dipakai saat aplikasi dibuka).
     */
    public static void check(final Activity a, final boolean silent) {
        if (!silent) Toast.makeText(a, "Memeriksa pembaruan…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject rel = new JSONObject(readText(API));
                    String tag = rel.optString("tag_name", "");       // contoh: v1.12
                    int latest = parseBuild(tag);
                    String apkUrl = null;
                    JSONArray assets = rel.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject as = assets.getJSONObject(i);
                            if (as.optString("name").toLowerCase().endsWith(".apk")) {
                                apkUrl = as.optString("browser_download_url");
                                break;
                            }
                        }
                    }
                    final int cur = currentVersion(a);
                    final String url = apkUrl;
                    final String name = tag;
                    final boolean newer = latest > cur && url != null;
                    a.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (a.isFinishing()) return;
                            if (newer) {
                                askInstall(a, name, url);
                            } else if (!silent) {
                                Toast.makeText(a, "Sudah versi terbaru (" + currentVersionName(a) + ")",
                                        Toast.LENGTH_LONG).show();
                            }
                        }
                    });
                } catch (final Exception e) {
                    if (!silent) {
                        a.runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(a, "Gagal memeriksa pembaruan: " + e.getMessage(),
                                        Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }
            }
        }).start();
    }

    /** "v1.12" -> 12 */
    static int parseBuild(String tag) {
        try {
            String t = tag.replaceAll("[^0-9.]", "");
            int dot = t.lastIndexOf('.');
            return Integer.parseInt(dot >= 0 ? t.substring(dot + 1) : t);
        } catch (Exception e) {
            return 0;
        }
    }

    private static void askInstall(final Activity a, String name, final String url) {
        new AlertDialog.Builder(a, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Versi baru tersedia")
                .setMessage("TV Browser " + name + " siap dipasang.\nVersi Anda sekarang: "
                        + currentVersionName(a))
                .setPositiveButton("Perbarui", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        download(a, url);
                    }
                })
                .setNegativeButton("Nanti", null)
                .show();
    }

    @SuppressWarnings("deprecation")
    private static void download(final Activity a, final String url) {
        final ProgressDialog pd = new ProgressDialog(a, android.R.style.Theme_Material_Dialog_Alert);
        pd.setTitle("Mengunduh pembaruan…");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File dir = a.getExternalFilesDir(null);
                    if (dir == null) dir = a.getFilesDir();
                    final File out = new File(dir, "update.apk");
                    HttpURLConnection c = open(url);
                    int total = c.getContentLength();
                    InputStream in = c.getInputStream();
                    FileOutputStream fo = new FileOutputStream(out);
                    byte[] buf = new byte[32 * 1024];
                    int n;
                    long done = 0;
                    while ((n = in.read(buf)) > 0) {
                        fo.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            final int p = (int) (done * 100 / total);
                            a.runOnUiThread(new Runnable() {
                                @Override
                                public void run() {
                                    pd.setProgress(p);
                                }
                            });
                        }
                    }
                    fo.close();
                    in.close();
                    c.disconnect();
                    a.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            pd.dismiss();
                            install(a, out);
                        }
                    });
                } catch (final Exception e) {
                    a.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            pd.dismiss();
                            Toast.makeText(a, "Unduhan gagal: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private static void install(Activity a, File apk) {
        // Android 8+: aplikasi harus diizinkan memasang aplikasi lain (sekali saja).
        if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Izinkan TV Browser memasang aplikasi, lalu tekan Back dan pilih Perbarui lagi",
                    Toast.LENGTH_LONG).show();
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
            } catch (Exception ignored) {
            }
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW);
        Uri uri;
        if (Build.VERSION.SDK_INT >= 24) {
            uri = ApkProvider.uriFor(a, apk);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            uri = Uri.fromFile(apk);
        }
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            a.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(a, "Tidak bisa membuka pemasang: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ---- HTTP ----

    private static HttpURLConnection open(String url) throws Exception {
        // Ikuti pengalihan secara manual (GitHub mengalihkan unduhan ke server lain).
        for (int i = 0; i < 6; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false);
            c.setRequestProperty("User-Agent", "TVBrowser-Updater");
            c.setRequestProperty("Accept", "application/vnd.github+json, */*");
            int code = c.getResponseCode();
            if (code >= 300 && code < 400) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new Exception("redirect tanpa alamat");
                url = new URL(new URL(url), loc).toString();
                continue;
            }
            if (code != 200) {
                c.disconnect();
                throw new Exception("HTTP " + code);
            }
            return c;
        }
        throw new Exception("terlalu banyak pengalihan");
    }

    private static String readText(String url) throws Exception {
        HttpURLConnection c = open(url);
        InputStream in = c.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        c.disconnect();
        return bo.toString("UTF-8");
    }
}
