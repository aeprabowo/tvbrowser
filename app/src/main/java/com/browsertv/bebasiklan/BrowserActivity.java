package com.browsertv.bebasiklan;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Message;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Layar browser dengan kursor remote dan pemblokir iklan. */
public class BrowserActivity extends Activity {

    public static final String EXTRA_URL = "url";

    private static final String PREF_CURSOR = "cursor_mode";
    private static final String PREF_DESKTOP = "desktop_mode";
    private static final String DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";

    private SiteStore store;
    private WebView web;
    private CursorView cursor;
    private FrameLayout fullscreenBox;
    private ProgressBar progress;
    private TextView toast;

    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    private boolean cursorMode;
    private boolean desktopMode;
    private String defaultUa;
    private Set<String> adblockOff;
    private volatile String pageHost = "";
    private volatile boolean pageAdblockOn = true;
    private final AtomicInteger blocked = new AtomicInteger();

    // Untuk mendeteksi tombol OK yang ditahan (membuka menu)
    private boolean okLongHandled = false;

    // Tombol menu di layar
    private TextView menuBtn;
    private boolean tv;
    private static boolean menuHintShown = false;

    // Pencegah pengalihan ke situs lain (iklan saat klik play, dll.)
    private volatile String lastLinkHref = "";
    private volatile long lastLinkTime = 0;
    private boolean leaveDialogOpen = false;
    private Set<String> trustedNav;

    // Mode "Tunjuk & Blokir"
    private boolean pickMode = false;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        AdBlocker.init(this);
        store = new SiteStore(this);
        tv = Ui.isTv(this);
        // Di HP layar sentuh dipakai langsung, jadi kursor default mati.
        cursorMode = store.getBool(PREF_CURSOR, tv);
        desktopMode = store.getBool(PREF_DESKTOP, false);
        adblockOff = store.getAdblockOffHosts();
        trustedNav = store.getTrustedNav();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        web = new WebView(this);
        root.addView(web, match());

        cursor = new CursorView(this);
        root.addView(cursor, match());

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(4), Gravity.TOP);
        root.addView(progress, plp);

        toast = new TextView(this);
        toast.setTextColor(0xFFFFFFFF);
        toast.setTextSize(16);
        toast.setBackgroundColor(0xCC000000);
        toast.setPadding(dp(16), dp(10), dp(16), dp(10));
        toast.setVisibility(View.GONE);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tlp.bottomMargin = dp(30);
        root.addView(toast, tlp);

        menuBtn = new TextView(this);
        android.graphics.drawable.GradientDrawable mb = new android.graphics.drawable.GradientDrawable();
        menuBtn.setTextColor(0xFFFFFFFF);
        if (tv) {
            // TV: tab ramping di tepi kiri layar (bagian tengah), jarang menutupi menu situs.
            menuBtn.setText("\u2630");
            menuBtn.setTextSize(20);
            menuBtn.setGravity(Gravity.CENTER);
            mb.setColor(0xCC3A7BFF);
            mb.setCornerRadii(new float[]{0, 0, dp(14), dp(14), dp(14), dp(14), 0, 0});
            mb.setStroke(dp(1), 0x99FFFFFF);
            menuBtn.setAlpha(0.55f);
        } else {
            // HP: tombol bulat kecil, agak transparan, tidak menutupi tombol situs.
            menuBtn.setText("\u2630");
            menuBtn.setTextSize(18);
            menuBtn.setGravity(Gravity.CENTER);
            menuBtn.setMinWidth(dp(42));
            menuBtn.setMinHeight(dp(42));
            mb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            mb.setColor(0x993A7BFF);
            mb.setStroke(dp(1), 0x99FFFFFF);
            menuBtn.setAlpha(0.85f);
        }
        menuBtn.setBackground(mb);
        menuBtn.setFocusable(false);
        menuBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu();
            }
        });
        FrameLayout.LayoutParams mlp;
        if (tv) {
            mlp = new FrameLayout.LayoutParams(dp(34), dp(70), Gravity.CENTER_VERTICAL | Gravity.START);
            // Sedikit masuk dari tepi, karena banyak TV memotong pinggiran gambar (overscan).
            mlp.leftMargin = dp(18);
        } else {
            mlp = new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.BOTTOM | Gravity.END);
            mlp.bottomMargin = dp(110); // di atas menu bawah milik situs
            mlp.rightMargin = dp(10);
        }
        root.addView(menuBtn, mlp);

        fullscreenBox = new FrameLayout(this);
        fullscreenBox.setBackgroundColor(0xFF000000);
        fullscreenBox.setVisibility(View.GONE);
        root.addView(fullscreenBox, match());

        setContentView(root);

        setupWebView();
        if (tv && !menuHintShown) {
            menuHintShown = true;
            showToast("Menu: arahkan kursor ke tab \u2630 di tepi kiri layar, atau tahan OK");
        }
        applyCursorMode(false);

        String url = getIntent().getStringExtra(EXTRA_URL);
        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(url != null ? url : "https://www.google.com");
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false); // blokir pop-up otomatis
        s.setSupportMultipleWindows(true);                  // agar link "tab baru" bisa ditangani
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        defaultUa = s.getUserAgentString();
        applyUserAgent();

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new Chrome());
    }

    /** UA desktop dengan versi Chrome yang sama seperti WebView ini (versi yang tidak cocok bisa
     *  membuat verifikasi Cloudflare gagal). */
    private String desktopUa() {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("Chrome/([0-9.]+)").matcher(
                defaultUa == null ? "" : defaultUa);
        String ver = m.find() ? m.group(1) : "124.0.0.0";
        String major = ver.contains(".") ? ver.substring(0, ver.indexOf('.')) + ".0.0.0" : ver;
        return DESKTOP_UA.replace("Chrome/124.0.0.0", "Chrome/" + major);
    }

    private void applyUserAgent() {
        web.getSettings().setUserAgentString(desktopMode ? desktopUa() : null);
    }

    // ------------------------------------------------------------------
    //  Pemblokiran iklan & navigasi
    // ------------------------------------------------------------------

    private class Client extends WebViewClient {

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
            if (pageAdblockOn && !req.isForMainFrame() && AdBlocker.isAd(req.getUrl())) {
                blocked.incrementAndGet();
                return AdBlocker.emptyResponse();
            }
            return super.shouldInterceptRequest(view, req);
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
            Uri u = req.getUrl();
            if (handleNavigation(u)) return true;
            boolean redirect = Build.VERSION.SDK_INT >= 24 && req.isRedirect();
            if (req.isForMainFrame() && !redirect && shouldConfirm(u)) {
                askLeave(u);
                return true;
            }
            return false;
        }

        @SuppressWarnings("deprecation")
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleNavigation(Uri.parse(url));
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            updatePageHost(url);
            progress.setVisibility(View.VISIBLE);
        }

        @Override
        public void onPageCommitVisible(WebView view, String url) {
            inject();
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            progress.setVisibility(View.GONE);
            inject();
        }
    }

    /** True = navigasi dibatalkan. */
    private boolean handleNavigation(Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (scheme.equals("http") || scheme.equals("https")) {
            if (pageAdblockOn && AdBlocker.isAd(uri)) {
                blocked.incrementAndGet();
                showToast("Iklan diblokir");
                return true;
            }
            return false;
        }
        if (scheme.equals("intent")) {
            // Banyak situs mengalihkan ke aplikasi/Play Store; ambil alamat web cadangannya saja.
            try {
                Intent i = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
                String fallback = i.getStringExtra("browser_fallback_url");
                if (fallback != null) {
                    web.loadUrl(fallback);
                    return true;
                }
            } catch (Exception ignored) {
            }
        }
        if (scheme.equals("about") || scheme.equals("data") || scheme.equals("blob")
                || scheme.equals("javascript")) {
            return false;
        }
        // market://, tel:, dsb. diabaikan supaya tidak keluar dari browser.
        return true;
    }

    /** Pindah ke situs lain yang BUKAN dari link yang baru saja diklik -> minta konfirmasi. */
    private boolean shouldConfirm(Uri u) {
        if (!pageAdblockOn || pageHost.isEmpty()) return false;
        String s = u.getScheme();
        if (s == null || !(s.equals("http") || s.equals("https"))) return false;
        String targetBase = SiteStore.baseDomain(u.getHost());
        if (targetBase.isEmpty() || targetBase.equals(SiteStore.baseDomain(pageHost))) return false;
        if (trustedNav.contains(targetBase)) return false;
        // Pengguna benar-benar mengklik link ke alamat ini -> izinkan.
        boolean recent = SystemClock.uptimeMillis() - lastLinkTime < 4000;
        if (recent && !lastLinkHref.isEmpty() && sameTarget(lastLinkHref, u.toString())) return false;
        return true;
    }

    private static boolean sameTarget(String a, String b) {
        String x = a.replaceFirst("#.*$", "").replaceFirst("/$", "");
        String y = b.replaceFirst("#.*$", "").replaceFirst("/$", "");
        return x.equals(y);
    }

    private void askLeave(final Uri u) {
        blocked.incrementAndGet();
        final String host = SiteStore.hostOf(u.toString());
        final String base = SiteStore.baseDomain(u.getHost());
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (leaveDialogOpen) return;
                leaveDialogOpen = true;
                String[] items = {
                        "Tetap di halaman ini (disarankan)",
                        "Buka " + host,
                        "Selalu izinkan " + base,
                        "Blokir " + base,
                };
                AlertDialog d = new AlertDialog.Builder(BrowserActivity.this,
                        android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("Situs mencoba membuka " + host)
                        .setItems(items, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface di, int which) {
                                switch (which) {
                                    case 0:
                                        showToast("Dicegah. Klik play sekali lagi");
                                        break;
                                    case 1:
                                        web.loadUrl(u.toString());
                                        break;
                                    case 2:
                                        store.addTrustedNav(base);
                                        trustedNav = store.getTrustedNav();
                                        web.loadUrl(u.toString());
                                        break;
                                    case 3:
                                        store.setCustomHost(base, true);
                                        AdBlocker.setCustom(base, true);
                                        showToast(base + " diblokir. Klik play sekali lagi");
                                        break;
                                }
                            }
                        })
                        .create();
                d.setOnDismissListener(new DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(DialogInterface di) {
                        leaveDialogOpen = false;
                    }
                });
                d.show();
            }
        });
    }

    private static final String LINK_LISTENER =
            "(function(){if(window.__tvlk)return;window.__tvlk=1;"
            + "document.addEventListener('click',function(e){try{"
            + "var a=e.target&&e.target.closest?e.target.closest('a[href]'):null;"
            + "var h=a?a.href:'';if(h&&!/^https?:/i.test(h))h='';"
            + "console.debug('__tvlink:'+h);}catch(x){}},true);})();";

    private void updatePageHost(String url) {
        pageHost = SiteStore.hostOf(url);
        pageAdblockOn = !adblockOff.contains(pageHost);
    }

    private void inject() {
        web.evaluateJavascript(LINK_LISTENER, null);
        if (!pageAdblockOn) return;
        web.evaluateJavascript(AdBlocker.injectScript(), null);
        java.util.List<String> mine = store.selectorsFor(pageHost);
        if (!mine.isEmpty()) web.evaluateJavascript(ElementPicker.customCss(mine), null);
    }

    private class Chrome extends WebChromeClient {

        /** Menerima info link yang diklik dari halaman (lewat console, tanpa objek Java di halaman). */
        @Override
        public boolean onConsoleMessage(android.webkit.ConsoleMessage m) {
            String msg = m.message();
            if (msg != null && msg.startsWith("__tvlink:")) {
                lastLinkHref = msg.substring(9);
                lastLinkTime = SystemClock.uptimeMillis();
                return true;
            }
            return super.onConsoleMessage(m);
        }

        @Override
        public void onProgressChanged(WebView view, int p) {
            progress.setProgress(p);
            if (p >= 100) progress.setVisibility(View.GONE);
        }

        /** Pop-up dari skrip diblokir; link "tab baru" yang diklik pengguna dibuka di sini. */
        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                                      Message resultMsg) {
            if (!isUserGesture) {
                blocked.incrementAndGet();
                showToast("Pop-up diblokir");
                return false;
            }
            final WebView temp = new WebView(BrowserActivity.this);
            temp.setWebViewClient(new WebViewClient() {
                private boolean done = false;

                private void take(Uri uri) {
                    if (done) return;
                    done = true;
                    if (handleNavigation(uri)) {
                        // diblokir
                    } else if (shouldConfirm(uri)) {
                        askLeave(uri);
                    } else {
                        web.loadUrl(uri.toString());
                    }
                    temp.post(new Runnable() {
                        @Override
                        public void run() {
                            temp.destroy();
                        }
                    });
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                    take(req.getUrl());
                    return true;
                }

                @SuppressWarnings("deprecation")
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, String url) {
                    take(Uri.parse(url));
                    return true;
                }

                @Override
                public void onPageStarted(WebView v, String url, Bitmap f) {
                    if (url != null && !url.equals("about:blank")) {
                        v.stopLoading();
                        take(Uri.parse(url));
                    }
                }
            });
            WebView.WebViewTransport t = (WebView.WebViewTransport) resultMsg.obj;
            t.setWebView(temp);
            resultMsg.sendToTarget();
            return true;
        }

        // Video layar penuh (YouTube, dll.)
        @Override
        public void onShowCustomView(View view, CustomViewCallback callback) {
            if (customView != null) {
                callback.onCustomViewHidden();
                return;
            }
            customView = view;
            customCallback = callback;
            fullscreenBox.addView(view, match());
            fullscreenBox.setVisibility(View.VISIBLE);
            cursor.hideNow();
            menuBtn.setVisibility(View.GONE);
            web.setVisibility(View.INVISIBLE);
        }

        @Override
        public void onHideCustomView() {
            exitFullscreen();
        }
    }

    private void exitFullscreen() {
        if (customView == null) return;
        fullscreenBox.removeView(customView);
        fullscreenBox.setVisibility(View.GONE);
        customView = null;
        web.setVisibility(View.VISIBLE);
        menuBtn.setVisibility(View.VISIBLE);
        if (customCallback != null) customCallback.onCustomViewHidden();
        customCallback = null;
        web.requestFocus();
    }

    // ------------------------------------------------------------------
    //  Remote TV: kursor, klik, scroll, menu
    // ------------------------------------------------------------------

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;

        // Tombol yang dikirim keyboard layar (mis. Enter saat mengetik) diteruskan apa adanya.
        boolean fromIme = (e.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) != 0
                || (e.getDeviceId() == KeyCharacterMap.VIRTUAL_KEYBOARD
                    && (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER));
        if (fromIme) return super.dispatchKeyEvent(e);

        if (code == KeyEvent.KEYCODE_MENU) {
            if (!down && customView == null) showMenu();
            return true;
        }

        // Saat video layar penuh, tombol diteruskan ke pemutar video.
        if (customView != null) return super.dispatchKeyEvent(e);

        if (pickMode) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down) moveCursor(code, e.getRepeatCount());
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                case KeyEvent.KEYCODE_BUTTON_A:
                    if (!down && e.getRepeatCount() == 0) pickChoose();
                    return true;
            }
            return super.dispatchKeyEvent(e);
        }

        if (code == KeyEvent.KEYCODE_PAGE_DOWN || code == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            if (down) scrollAtCursor(0, web.getHeight() * 0.8f);
            return true;
        }
        if (code == KeyEvent.KEYCODE_PAGE_UP || code == KeyEvent.KEYCODE_CHANNEL_UP) {
            if (down) scrollAtCursor(0, -web.getHeight() * 0.8f);
            return true;
        }

        boolean isOk = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER || code == KeyEvent.KEYCODE_BUTTON_A;

        if (!cursorMode) {
            // Mode tanpa kursor: tombol arah memindah fokus antar-link. Tahan OK = menu.
            if (isOk) {
                if (!down && !okLongHandled && e.getEventTime() - e.getDownTime() >= 700) {
                    showMenu();
                    return true;
                }
                if (down && e.getRepeatCount() == 0) okLongHandled = false;
                if (down && e.getRepeatCount() >= 3 && !okLongHandled) {
                    okLongHandled = true;
                    showMenu();
                    return true;
                }
                if (okLongHandled) return true;
            }
            return super.dispatchKeyEvent(e);
        }

        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) moveCursor(code, e.getRepeatCount());
                return true;
        }

        if (isOk) {
            if (down) {
                if (e.getRepeatCount() == 0) {
                    okLongHandled = false;
                } else if (e.getRepeatCount() >= 3 && !okLongHandled) {
                    okLongHandled = true;
                    showMenu();
                }
            } else if (!okLongHandled && e.getEventTime() - e.getDownTime() >= 700) {
                showMenu();
            } else if (!okLongHandled) {
                clickAtCursor();
            }
            return true;
        }

        return super.dispatchKeyEvent(e);
    }

    private void moveCursor(int code, int repeat) {
        float d = getResources().getDisplayMetrics().density;
        // Makin lama ditahan, makin cepat.
        float step = d * Math.min(8 + repeat * 3, 48);
        float dx = 0, dy = 0;
        if (code == KeyEvent.KEYCODE_DPAD_UP) dy = -step;
        if (code == KeyEvent.KEYCODE_DPAD_DOWN) dy = step;
        if (code == KeyEvent.KEYCODE_DPAD_LEFT) dx = -step;
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT) dx = step;

        float[] over = cursor.moveBy(dx, dy);
        // Kursor di tepi layar -> halaman di-scroll.
        if (over[0] != 0 || over[1] != 0) {
            float sx = over[0] != 0 ? Math.signum(over[0]) * step * 3 : 0;
            float sy = over[1] != 0 ? Math.signum(over[1]) * step * 3 : 0;
            scrollAtCursor(sx, sy);
        }
        if (tv && menuBtn != null) {
            android.graphics.Rect r = new android.graphics.Rect();
            menuBtn.getHitRect(r);
            r.inset(-dp(6), -dp(6));
            boolean onMenu = r.contains((int) cursor.getCursorX(), (int) cursor.getCursorY());
            menuBtn.setAlpha(onMenu ? 1f : 0.55f);
        }
        if (pickMode) {
            pickHighlight(true);
        } else {
            sendHover();
        }
    }

    private void scrollAtCursor(float dxPx, float dyPx) {
        cursor.poke();
        float w = Math.max(1, web.getWidth()), h = Math.max(1, web.getHeight());
        float fx = cursor.getCursorX() / w, fy = cursor.getCursorY() / h;
        float fdx = dxPx / w, fdy = dyPx / h;
        // Cari elemen yang bisa di-scroll di bawah kursor; jika tidak ada, scroll halaman.
        String js = "(function(fx,fy,fdx,fdy){var v=window.visualViewport;"
                + "var vw=v?v.width:innerWidth,vh=v?v.height:innerHeight;"
                + "var x=(v?v.offsetLeft:0)+fx*vw,y=(v?v.offsetTop:0)+fy*vh;"
                + "var dx=Math.round(fdx*vw),dy=Math.round(fdy*vh);"
                + "var e=document.elementFromPoint(x,y);"
                + "while(e&&e!==document.body&&e!==document.documentElement){"
                + "var s=getComputedStyle(e);"
                + "if((dy&&e.scrollHeight>e.clientHeight+2&&/(auto|scroll)/.test(s.overflowY))||"
                + "(dx&&e.scrollWidth>e.clientWidth+2&&/(auto|scroll)/.test(s.overflowX))){"
                + "var t=e.scrollTop,l=e.scrollLeft;e.scrollBy(dx,dy);"
                + "if(e.scrollTop!==t||e.scrollLeft!==l)return;}"
                + "e=e.parentElement;}"
                + "window.scrollBy(dx,dy);})(" + fx + "," + fy + "," + fdx + "," + fdy + ");";
        web.evaluateJavascript(js, null);
        if (pickMode) {
            web.postDelayed(new Runnable() {
                @Override
                public void run() {
                    pickHighlight(false);
                }
            }, 200);
        }
    }

    private void clickAtCursor() {
        cursor.poke();
        android.graphics.Rect r = new android.graphics.Rect();
        menuBtn.getHitRect(r);
        r.inset(-dp(6), -dp(6));
        if (menuBtn.getVisibility() == View.VISIBLE
                && r.contains((int) cursor.getCursorX(), (int) cursor.getCursorY())) {
            showMenu();
            return;
        }
        if (!web.hasFocus()) web.requestFocus();
        float x = cursor.getCursorX();
        float y = cursor.getCursorY();
        long t = SystemClock.uptimeMillis();
        MotionEvent downEv = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0);
        downEv.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        MotionEvent upEv = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0);
        upEv.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(downEv);
        web.dispatchTouchEvent(upEv);
        downEv.recycle();
        upEv.recycle();
    }

    private void sendHover() {
        long t = SystemClock.uptimeMillis();
        MotionEvent ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_MOVE,
                cursor.getCursorX(), cursor.getCursorY(), 0);
        ev.setSource(InputDevice.SOURCE_MOUSE);
        web.dispatchGenericMotionEvent(ev);
        ev.recycle();
    }

    private void applyCursorMode(boolean announce) {
        if (cursorMode) {
            cursor.setVisibility(View.VISIBLE);
            cursor.poke();
        } else {
            cursor.setVisibility(View.GONE);
        }
        web.requestFocus();
        if (announce) showToast(cursorMode ? "Kursor aktif" : "Kursor nonaktif (tombol arah pindah antar-link)");
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (customView != null) {
            exitFullscreen();
        } else if (pickMode) {
            stopPick();
        } else if (web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private static final int M_HOME = 0, M_RELOAD = 1, M_PICK = 2, M_MYBLOCKS = 3, M_ADDHOME = 4,
            M_OPEN = 5, M_CURSOR = 6, M_DESKTOP = 7, M_ZOOMIN = 8, M_ZOOMOUT = 9, M_SITEBLOCK = 10,
            M_FORWARD = 11;

    private void showMenu() {
        if (pickMode) stopPick();
        final boolean siteBlockOn = pageAdblockOn;
        final int[] ids = {M_PICK, M_HOME, M_RELOAD, M_MYBLOCKS, M_ADDHOME, M_OPEN, M_CURSOR,
                M_DESKTOP, M_ZOOMIN, M_ZOOMOUT, M_SITEBLOCK, M_FORWARD};
        String[] items = {
                "Tunjuk & blokir iklan di layar",
                "Beranda",
                "Muat ulang",
                "Daftar blokir saya",
                "Tambahkan halaman ini ke beranda",
                "Buka alamat lain…",
                cursorMode ? "Matikan kursor" : "Nyalakan kursor",
                desktopMode ? "Tampilan HP/TV (matikan mode desktop)" : "Mode desktop",
                "Perbesar",
                "Perkecil",
                siteBlockOn ? "Matikan pemblokir iklan di situs ini" : "Nyalakan pemblokir iklan di situs ini",
                "Maju (forward)",
        };
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Menu • " + blocked.get() + " iklan diblokir")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        switch (ids[which]) {
                            case M_HOME:
                                finish();
                                break;
                            case M_RELOAD:
                                web.reload();
                                break;
                            case M_PICK:
                                startPick();
                                break;
                            case M_MYBLOCKS:
                                showMyBlocks();
                                break;
                            case M_ADDHOME:
                                addCurrentToHome();
                                break;
                            case M_OPEN:
                                showOpenDialog();
                                break;
                            case M_CURSOR:
                                cursorMode = !cursorMode;
                                store.setBool(PREF_CURSOR, cursorMode);
                                applyCursorMode(true);
                                break;
                            case M_DESKTOP:
                                desktopMode = !desktopMode;
                                store.setBool(PREF_DESKTOP, desktopMode);
                                applyUserAgent();
                                web.reload();
                                break;
                            case M_ZOOMIN:
                                web.zoomIn();
                                break;
                            case M_ZOOMOUT:
                                web.zoomOut();
                                break;
                            case M_SITEBLOCK:
                                if (pageHost.isEmpty()) break;
                                store.setAdblockOff(pageHost, siteBlockOn);
                                adblockOff = store.getAdblockOffHosts();
                                pageAdblockOn = !siteBlockOn;
                                showToast(siteBlockOn ? "Pemblokir dimatikan untuk " + pageHost
                                        : "Pemblokir dinyalakan untuk " + pageHost);
                                web.reload();
                                break;
                            case M_FORWARD:
                                if (web.canGoForward()) web.goForward();
                                break;
                        }
                    }
                })
                .show();
    }

    // ------------------------------------------------------------------
    //  Mode "Tunjuk & Blokir": pengguna memilih sendiri iklan yang diblokir
    // ------------------------------------------------------------------

    private void startPick() {
        pickMode = true;
        cursor.setVisibility(View.VISIBLE);
        cursor.poke();
        web.requestFocus();
        showToast(tv ? "Arahkan kursor ke iklan, tekan OK. Back = selesai"
                : "Ketuk iklan yang ingin diblokir. Back = selesai");
        pickHighlight(true);
    }

    /** Di HP: mode Tunjuk & Blokir memakai sentuhan, bukan kursor. */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (pickMode && customView == null) {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                int[] loc = new int[2];
                cursor.getLocationOnScreen(loc);
                cursor.setPosition(ev.getRawX() - loc[0], ev.getRawY() - loc[1]);
                pickHighlight(true);
                pickChoose();
            }
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    private void stopPick() {
        pickMode = false;
        web.evaluateJavascript(ElementPicker.stop(), null);
        applyCursorMode(false);
    }

    private void pickHighlight(boolean resetLevel) {
        float w = Math.max(1, web.getWidth()), h = Math.max(1, web.getHeight());
        web.evaluateJavascript(ElementPicker.show(cursor.getCursorX() / w,
                cursor.getCursorY() / h, resetLevel), null);
    }

    private void pickChoose() {
        cursor.poke();
        web.evaluateJavascript(ElementPicker.info(), new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String result) {
                JSONObject info = null;
                try {
                    if (result != null && !result.equals("null")) info = new JSONObject(result);
                } catch (Exception ignored) {
                }
                if (info == null) {
                    showToast("Tidak ada elemen di posisi kursor");
                    return;
                }
                showPickDialog(info);
            }
        });
    }

    private void showPickDialog(JSONObject info) {
        final String selector = info.optString("selector");
        final String host = pageHost;
        final java.util.List<String> labels = new java.util.ArrayList<>();
        final java.util.List<String> domains = new java.util.ArrayList<>();

        labels.add("Sembunyikan kotak ini (di " + host + ")");
        JSONArray hosts = info.optJSONArray("hosts");
        if (hosts != null) {
            for (int i = 0; i < hosts.length(); i++) {
                String dom = hosts.optString(i);
                if (dom.isEmpty()) continue;
                domains.add(dom);
                labels.add("Blokir domain " + dom + " (semua situs)");
            }
        }
        final int idxBigger = labels.size();
        labels.add("Kotak terlalu kecil → pilih area lebih besar");
        final int idxSmaller = labels.size();
        labels.add("Kotak terlalu besar → pilih area lebih kecil");

        String title = "Blokir <" + info.optString("tag") + "> "
                + info.optInt("w") + "×" + info.optInt("h");

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == idxBigger || which == idxSmaller) {
                            web.evaluateJavascript(ElementPicker.changeLevel(which == idxBigger ? 1 : -1),
                                    new android.webkit.ValueCallback<String>() {
                                        @Override
                                        public void onReceiveValue(String v) {
                                            pickChoose();
                                        }
                                    });
                            return;
                        }
                        if (which >= 1 && which <= domains.size()) {
                            String dom = domains.get(which - 1);
                            store.setCustomHost(dom, true);
                            AdBlocker.setCustom(dom, true);
                            showToast("Domain " + dom + " diblokir. Back = selesai");
                        } else {
                            showToast("Disembunyikan. Pilih iklan lain atau tekan Back");
                        }
                        if (!host.isEmpty() && !selector.isEmpty()) {
                            store.addHideRule(host, selector);
                        }
                        web.evaluateJavascript(ElementPicker.hideNow(selector), null);
                        pickHighlight(true);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showMyBlocks() {
        final java.util.List<String> hosts = new java.util.ArrayList<>(store.getCustomHosts());
        java.util.Collections.sort(hosts);
        final java.util.List<SiteStore.HideRule> rules = store.getHideRules();
        if (hosts.isEmpty() && rules.isEmpty()) {
            showToast("Belum ada. Pakai Menu → Tunjuk & blokir iklan di layar");
            return;
        }
        java.util.List<String> labels = new java.util.ArrayList<>();
        for (String h : hosts) labels.add("Domain: " + h);
        for (SiteStore.HideRule r : rules) {
            String sel = r.selector.length() > 50 ? "…" + r.selector.substring(r.selector.length() - 50) : r.selector;
            labels.add(r.host + " — " + sel);
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Daftar blokir saya (pilih untuk menghapus)")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, final int which) {
                        String name = which < hosts.size() ? hosts.get(which)
                                : rules.get(which - hosts.size()).host;
                        new AlertDialog.Builder(BrowserActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                                .setTitle("Hapus aturan untuk " + name + "?")
                                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d2, int w) {
                                        if (which < hosts.size()) {
                                            store.setCustomHost(hosts.get(which), false);
                                            AdBlocker.setCustom(hosts.get(which), false);
                                        } else {
                                            rules.remove(which - hosts.size());
                                            store.saveHideRules(rules);
                                        }
                                        showToast("Dihapus. Muat ulang halaman untuk melihat hasilnya");
                                    }
                                })
                                .setNegativeButton("Batal", null)
                                .show();
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void addCurrentToHome() {
        String url = web.getUrl();
        if (url == null) return;
        String title = web.getTitle();
        if (title == null || title.trim().isEmpty()) title = SiteStore.hostOf(url);
        if (title.length() > 30) title = title.substring(0, 30) + "…";
        store.addSite(title, url);
        showToast("Ditambahkan ke beranda");
    }

    private void showOpenDialog() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        input.setText(web.getUrl());
        input.selectAll();
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        box.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Buka alamat")
                .setView(box)
                .setPositiveButton("Buka", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String t = input.getText().toString().trim();
                        if (!t.isEmpty()) web.loadUrl(SiteStore.toUrl(t));
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private final Runnable hideToast = new Runnable() {
        @Override
        public void run() {
            toast.setVisibility(View.GONE);
        }
    };

    private void showToast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                toast.setText(msg);
                toast.setVisibility(View.VISIBLE);
                toast.removeCallbacks(hideToast);
                toast.postDelayed(hideToast, 2000);
            }
        });
    }

    // ------------------------------------------------------------------

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
