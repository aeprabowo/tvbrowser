package com.browsertv.bebasiklan;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Daftar channel TV dari playlist M3U. Hanya channel yang aktif (bisa dihubungi) yang ditampilkan.
 */
public class TvActivity extends Activity {

    private IptvStore store;
    private boolean tv;

    private TextView btnPlaylist, btnGroup, status;
    private GridLayout grid;

    private List<IptvStore.Channel> all = new ArrayList<>();
    private List<IptvStore.Channel> shown = new ArrayList<>();
    private String group;
    private String playlistUrl = "";

    private ExecutorService checker;
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    /** Dinaikkan setiap ganti grup/playlist, supaya hasil cek lama diabaikan. */
    private final AtomicInteger generation = new AtomicInteger();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new IptvStore(this);
        tv = Ui.isTv(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(tv ? 40 : 14);
        root.setPadding(pad, dp(tv ? 24 : 14), pad, 0);

        TextView title = new TextView(this);
        title.setText("\uD83D\uDCFA TV Live");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, tv ? 28 : 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextColor(0xFF9AA3B5);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, tv ? 15 : 13);
        status.setPadding(0, dp(4), 0, dp(10));
        root.addView(status);

        // Baris tombol
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        btnPlaylist = makeButton("Playlist");
        btnGroup = makeButton("Grup");
        TextView btnRecheck = makeButton("\u27F3 Cek ulang");
        TextView btnManage = makeButton("\u2699 Kelola playlist");
        bar.addView(btnPlaylist);
        bar.addView(btnGroup);
        bar.addView(btnRecheck);
        bar.addView(btnManage);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(bar);
        root.addView(hs);

        btnPlaylist.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                choosePlaylist();
            }
        });
        btnGroup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseGroup();
            }
        });
        btnRecheck.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                for (IptvStore.Channel c : all) if (inGroup(c)) c.status = 0;
                showGroup();
            }
        });
        btnManage.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                managePlaylists();
            }
        });

        grid = new GridLayout(this);
        grid.setColumnCount(Ui.columns(this, tv ? 170 : 110));
        ScrollView sv = new ScrollView(this);
        sv.addView(grid, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.setPadding(0, dp(8), 0, dp(24));
        sv.setClipToPadding(false);
        root.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        loadPlaylist(false);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        grid.setColumnCount(Ui.columns(this, tv ? 170 : 110));
        rebuildGrid();
    }

    @Override
    protected void onDestroy() {
        generation.incrementAndGet();
        if (checker != null) checker.shutdownNow();
        loader.shutdownNow();
        store.saveStatus();
        super.onDestroy();
    }

    // ---------------- Playlist ----------------

    private void loadPlaylist(final boolean force) {
        final List<IptvStore.Playlist> pls = store.getPlaylists();
        if (pls.isEmpty()) {
            all = new ArrayList<>();
            btnPlaylist.setText("Playlist: (kosong)");
            status.setText("Belum ada playlist. Pilih \u2699 Kelola playlist untuk menambah.");
            rebuildGrid();
            return;
        }
        int sel = Math.min(store.getSelectedPlaylist(), pls.size() - 1);
        final IptvStore.Playlist p = pls.get(sel);
        playlistUrl = p.url;
        btnPlaylist.setText("Playlist: " + ellipsize(p.name, 24));
        status.setText("Memuat playlist…");
        final int gen = generation.incrementAndGet();
        loader.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<IptvStore.Channel> list = store.load(p.url, force);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != generation.get() || isFinishing()) return;
                            all = list;
                            pickDefaultGroup();
                            showGroup();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != generation.get()) return;
                            status.setText("Gagal memuat playlist: " + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private void pickDefaultGroup() {
        LinkedHashMap<String, Integer> gs = IptvStore.groups(all);
        String saved = store.getSelectedGroup(playlistUrl);
        if (saved != null && (gs.containsKey(saved) || saved.equals(ALL))) {
            group = saved;
        } else if (gs.containsKey("Indonesia")) {
            group = "Indonesia";
        } else if (all.size() <= 300) {
            group = ALL;
        } else {
            group = gs.isEmpty() ? ALL : gs.keySet().iterator().next();
        }
    }

    private static final String ALL = "\u2022 Semua";

    private boolean inGroup(IptvStore.Channel c) {
        return ALL.equals(group) || c.group.equals(group);
    }

    // ---------------- Tampilkan grup & cek channel ----------------

    private void showGroup() {
        final int gen = generation.incrementAndGet();
        if (checker != null) checker.shutdownNow();
        checker = Executors.newFixedThreadPool(12);

        int count = 0;
        final List<IptvStore.Channel> toCheck = new ArrayList<>();
        for (IptvStore.Channel c : all) {
            if (!inGroup(c)) continue;
            count++;
            if (c.status == 0) toCheck.add(c);
        }
        btnGroup.setText("Grup: " + ellipsize(group, 22) + " (" + count + ")");
        rebuildGrid();

        final int total = count;
        if (toCheck.isEmpty()) {
            updateStatus(total, total);
            return;
        }
        final AtomicInteger done = new AtomicInteger(total - toCheck.size());
        updateStatus(done.get(), total);
        for (final IptvStore.Channel c : toCheck) {
            checker.execute(new Runnable() {
                @Override
                public void run() {
                    if (gen != generation.get()) return;
                    store.check(c);
                    final int d = done.incrementAndGet();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != generation.get() || isFinishing()) return;
                            if (c.status == 1) addTile(c);
                            updateStatus(d, total);
                            if (d >= total) {
                                store.saveStatus();
                                rebuildGrid(); // urutkan sesuai playlist
                                updateStatus(d, total);
                            }
                        }
                    });
                }
            });
        }
    }

    private void updateStatus(int done, int total) {
        int alive = shown.size();
        if (done < total) {
            status.setText("Memeriksa channel " + done + "/" + total + " • " + alive + " aktif…");
        } else if (alive == 0) {
            status.setText("Tidak ada channel aktif di grup ini. Coba grup lain atau \u27F3 Cek ulang.");
        } else {
            status.setText(alive + " channel aktif dari " + total
                    + (tv ? " • OK = tonton, \u25B2\u25BC di pemutar = ganti channel" : " • ketuk untuk menonton"));
        }
    }

    private void rebuildGrid() {
        grid.removeAllViews();
        shown.clear();
        for (IptvStore.Channel c : all) {
            if (inGroup(c) && c.status == 1) addTile(c);
        }
    }

    private void addTile(final IptvStore.Channel c) {
        if (shown.contains(c)) return;
        shown.add(c);

        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackgroundResource(R.drawable.tile_bg);
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(!isTouch());
        tile.setClickable(true);
        tile.setPadding(dp(8), dp(8), dp(8), dp(8));

        ImageView logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        tile.addView(logo, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(tv ? 64 : 44)));
        ImageLoader.load(logo, c.logo, dp(160));

        TextView name = new TextView(this);
        name.setText(c.name.replaceAll("\\s*[\u24C8\u24C9\u24CE\u24B6-\u24E9]\\s*$", ""));
        name.setTextColor(0xFFFFFFFF);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, tv ? 16 : 13);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setPadding(0, dp(6), 0, 0);
        tile.addView(name);

        tile.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean has) {
                float s = has ? 1.06f : 1f;
                v.animate().scaleX(s).scaleY(s).setDuration(120).start();
            }
        });
        tile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                play(c);
            }
        });

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.height = dp(tv ? 130 : 100);
        int m = dp(tv ? 8 : 5);
        lp.setMargins(m, m, m, m);
        grid.addView(tile, lp);
        if (shown.size() == 1 && tv) tile.requestFocus();
    }

    private boolean isTouch() {
        return !tv;
    }

    private void play(IptvStore.Channel c) {
        if ("web".equals(c.kind)) {
            Intent i = new Intent(this, BrowserActivity.class);
            i.putExtra(BrowserActivity.EXTRA_URL, c.url);
            startActivity(i);
            return;
        }
        // Kirim daftar channel yang bisa diputar, supaya bisa ganti channel dengan tombol atas/bawah.
        JSONArray arr = new JSONArray();
        int index = 0;
        for (IptvStore.Channel x : shown) {
            if ("web".equals(x.kind)) continue;
            if (x == c) index = arr.length();
            arr.put(x.toJson());
        }
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra(PlayerActivity.EXTRA_LIST, arr.toString());
        i.putExtra(PlayerActivity.EXTRA_INDEX, index);
        startActivity(i);
    }

    // ---------------- Dialog ----------------

    private void chooseGroup() {
        if (all.isEmpty()) return;
        final LinkedHashMap<String, Integer> gs = IptvStore.groups(all);
        final List<String> keys = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        if (all.size() <= 600) {
            keys.add(ALL);
            labels.add("Semua (" + all.size() + ")");
        }
        // Indonesia di paling atas jika ada
        if (gs.containsKey("Indonesia")) {
            keys.add("Indonesia");
            labels.add("Indonesia (" + gs.get("Indonesia") + ")");
        }
        for (Map.Entry<String, Integer> e : gs.entrySet()) {
            if (e.getKey().equals("Indonesia")) continue;
            keys.add(e.getKey());
            labels.add(e.getKey() + " (" + e.getValue() + ")");
        }
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Pilih grup")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        group = keys.get(which);
                        store.setSelectedGroup(playlistUrl, group);
                        showGroup();
                    }
                })
                .show();
    }

    private void choosePlaylist() {
        final List<IptvStore.Playlist> pls = store.getPlaylists();
        if (pls.isEmpty()) {
            managePlaylists();
            return;
        }
        String[] names = new String[pls.size()];
        for (int i = 0; i < pls.size(); i++) names[i] = pls.get(i).name;
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Pilih playlist")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        store.setSelectedPlaylist(which);
                        loadPlaylist(false);
                    }
                })
                .show();
    }

    private void managePlaylists() {
        final List<IptvStore.Playlist> pls = store.getPlaylists();
        List<String> items = new ArrayList<>();
        items.add("+ Tambah playlist (URL .m3u / .m3u8)");
        items.add("\u21BB Unduh ulang playlist ini");
        for (IptvStore.Playlist p : pls) items.add("Hapus: " + p.name);
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Kelola playlist")
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        if (which == 0) {
                            addPlaylistDialog();
                        } else if (which == 1) {
                            loadPlaylist(true);
                        } else {
                            final int idx = which - 2;
                            new AlertDialog.Builder(TvActivity.this, android.R.style.Theme_Material_Dialog_Alert)
                                    .setTitle("Hapus " + pls.get(idx).name + "?")
                                    .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d2, int w) {
                                            pls.remove(idx);
                                            store.savePlaylists(pls);
                                            store.setSelectedPlaylist(0);
                                            loadPlaylist(false);
                                        }
                                    })
                                    .setNegativeButton("Batal", null)
                                    .show();
                        }
                    }
                })
                .show();
    }

    private void addPlaylistDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);
        final EditText name = new EditText(this);
        name.setHint("Nama (mis. TV Lokal)");
        name.setSingleLine(true);
        box.addView(name);
        final EditText url = new EditText(this);
        url.setHint("Alamat playlist (https://…/playlist.m3u)");
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        box.addView(url);

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Tambah playlist")
                .setView(box)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String u = url.getText().toString().trim();
                        if (u.isEmpty()) return;
                        if (!u.startsWith("http")) u = "https://" + u;
                        // Link halaman gist diubah ke versi mentah (raw)
                        if (u.matches("^https://gist\\.github\\.com/[^/]+/[0-9a-f]+/?$")) {
                            u = u.replaceAll("/$", "") + "/raw";
                        }
                        String n = name.getText().toString().trim();
                        if (n.isEmpty()) n = SiteStore.hostOf(u);
                        List<IptvStore.Playlist> pls = store.getPlaylists();
                        pls.add(new IptvStore.Playlist(n, u));
                        store.savePlaylists(pls);
                        store.setSelectedPlaylist(pls.size() - 1);
                        Toast.makeText(TvActivity.this, "Playlist ditambahkan", Toast.LENGTH_SHORT).show();
                        loadPlaylist(true);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ---------------- Utilitas ----------------

    private TextView makeButton(String text) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, tv ? 16 : 13);
        b.setBackgroundResource(R.drawable.tile_bg);
        b.setFocusable(true);
        b.setClickable(true);
        b.setSingleLine(true);
        b.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(10), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private static String ellipsize(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }

    private int dp(int v) {
        return Ui.dp(this, v);
    }
}
