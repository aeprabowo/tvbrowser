package com.browsertv.bebasiklan;

import android.app.Activity;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.ui.PlayerView;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Pemutar channel TV (HLS / DASH / video langsung) memakai ExoPlayer. */
public class PlayerActivity extends Activity {

    public static final String EXTRA_LIST = "list";
    public static final String EXTRA_INDEX = "index";

    private final List<IptvStore.Channel> channels = new ArrayList<>();
    private int index;

    private ExoPlayer player;
    private PlayerView view;
    private TextView info;

    private final Runnable hideInfo = new Runnable() {
        @Override
        public void run() {
            info.setVisibility(View.GONE);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        try {
            JSONArray arr = new JSONArray(getIntent().getStringExtra(EXTRA_LIST));
            for (int i = 0; i < arr.length(); i++) channels.add(IptvStore.Channel.fromJson(arr.getJSONObject(i)));
        } catch (Exception ignored) {
        }
        index = getIntent().getIntExtra(EXTRA_INDEX, 0);
        if (channels.isEmpty()) {
            finish();
            return;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        view = new PlayerView(this);
        view.setKeepScreenOn(true);
        view.setControllerShowTimeoutMs(3000);
        root.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        info = new TextView(this);
        info.setTextColor(0xFFFFFFFF);
        info.setTextSize(20);
        info.setTypeface(Typeface.DEFAULT_BOLD);
        info.setBackgroundColor(0xB3000000);
        int p = Ui.dp(this, 14);
        info.setPadding(p * 2, p, p * 2, p);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        ilp.topMargin = Ui.dp(this, 28);
        ilp.leftMargin = Ui.dp(this, 40);
        root.addView(info, ilp);

        setContentView(root);

        player = new ExoPlayer.Builder(this).build();
        player.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                showInfo("⚠ " + current().name + " tidak bisa diputar\n"
                        + (Ui.isTv(PlayerActivity.this) ? "Tekan ▲/▼ untuk ganti channel"
                        : "Geser ke channel lain dari daftar"), 6000);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_BUFFERING) {
                    showInfo(current().name + "  •  memuat…", 15000);
                } else if (state == Player.STATE_READY) {
                    showInfo(current().name, 2500);
                }
            }
        });
        view.setPlayer(player);
        playCurrent();
    }

    private IptvStore.Channel current() {
        return channels.get(index);
    }

    private void playCurrent() {
        IptvStore.Channel c = current();

        Map<String, String> headers = new HashMap<>();
        if (c.referrer != null && !c.referrer.isEmpty()) {
            headers.put("Referer", c.referrer);
            try {
                Uri r = Uri.parse(c.referrer);
                headers.put("Origin", r.getScheme() + "://" + r.getHost());
            } catch (Exception ignored) {
            }
        }
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(c.userAgent == null || c.userAgent.isEmpty() ? IptvStore.UA : c.userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(20000)
                .setDefaultRequestProperties(headers);

        MediaItem.Builder item = new MediaItem.Builder().setUri(Uri.parse(c.url));
        String lower = c.url.toLowerCase(Locale.ROOT);
        if ("hls".equals(c.kind) || lower.contains(".m3u8") || lower.contains("m3u8")) {
            item.setMimeType(MimeTypes.APPLICATION_M3U8);
        } else if ("dash".equals(c.kind) || lower.contains(".mpd")) {
            item.setMimeType(MimeTypes.APPLICATION_MPD);
        }

        MediaSource source = new DefaultMediaSourceFactory(http).createMediaSource(item.build());
        player.stop();
        player.setMediaSource(source);
        player.prepare();
        player.setPlayWhenReady(true);
        showInfo((index + 1) + ".  " + c.name, 3000);
    }

    private void showInfo(String text, long ms) {
        info.setText(text);
        info.setVisibility(View.VISIBLE);
        info.removeCallbacks(hideInfo);
        info.postDelayed(hideInfo, ms);
    }

    private void switchChannel(int delta) {
        if (channels.size() < 2) return;
        index = (index + delta + channels.size()) % channels.size();
        playCurrent();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        boolean controllerOpen = view.isControllerFullyVisible();

        if (code == KeyEvent.KEYCODE_CHANNEL_UP || code == KeyEvent.KEYCODE_PAGE_UP
                || (code == KeyEvent.KEYCODE_DPAD_UP && !controllerOpen)) {
            if (down) switchChannel(-1);
            return true;
        }
        if (code == KeyEvent.KEYCODE_CHANNEL_DOWN || code == KeyEvent.KEYCODE_PAGE_DOWN
                || (code == KeyEvent.KEYCODE_DPAD_DOWN && !controllerOpen)) {
            if (down) switchChannel(1);
            return true;
        }
        if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) && !controllerOpen) {
            if (down) {
                view.showController();
                showInfo((index + 1) + ".  " + current().name, 3000);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (player != null) player.setPlayWhenReady(true);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (player != null) player.setPlayWhenReady(false);
    }

    @Override
    protected void onDestroy() {
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}
