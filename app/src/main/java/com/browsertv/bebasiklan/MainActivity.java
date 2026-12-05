package com.browsertv.bebasiklan;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Layar beranda: kotak-kotak website pilihan pengguna. */
public class MainActivity extends Activity {

    private SiteStore store;
    private boolean tv;
    private GridLayout grid;
    private int focusIndex = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new SiteStore(this);
        tv = Ui.isTv(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(tv ? 40 : 14);
        root.setPadding(pad, dp(tv ? 28 : 16), pad, pad);

        TextView title = new TextView(this);
        title.setText("TV Browser");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, tv ? 30 : 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText(tv
                ? "Tekan OK untuk membuka situs • Tahan OK di kotak situs untuk ubah/hapus\n"
                + "Di dalam situs: arahkan kursor ke tombol \u2630 Menu (kanan atas) lalu OK, atau tahan OK"
                : "Ketuk untuk membuka • Tekan lama untuk ubah/hapus • Di dalam situs ketuk tombol \u2630");
        hint.setTextColor(0xFF9AA3B5);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, tv ? 14 : 13);
        hint.setPadding(0, dp(4), 0, dp(20));
        root.addView(hint);

        grid = new GridLayout(this);
        grid.setColumnCount(Ui.columns(this, tv ? 200 : 150));
        grid.setUseDefaultMargins(false);
        root.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll.addView(root);
        setContentView(scroll);

        // Periksa versi baru di GitHub setiap kali aplikasi dibuka (diam-diam).
        if (savedInstanceState == null) Updater.check(this, true);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        grid.setColumnCount(Ui.columns(this, tv ? 200 : 150));
        buildGrid();
    }

    @Override
    protected void onResume() {
        super.onResume();
        buildGrid();
    }

    private void buildGrid() {
        grid.removeAllViews();
        final List<SiteStore.Site> sites = store.getSites();

        for (int i = 0; i < sites.size(); i++) {
            final int index = i;
            final SiteStore.Site site = sites.get(i);
            TextView tile = makeTile(site.name, SiteStore.hostOf(site.url));
            tile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openUrl(site.url);
                }
            });
            tile.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    showSiteOptions(index);
                    return true;
                }
            });
            tile.setOnKeyListener(new View.OnKeyListener() {
                @Override
                public boolean onKey(View v, int keyCode, KeyEvent e) {
                    if (keyCode == KeyEvent.KEYCODE_MENU && e.getAction() == KeyEvent.ACTION_UP) {
                        showSiteOptions(index);
                        return true;
                    }
                    return false;
                }
            });
            grid.addView(tile, tileParams());
        }

        TextView live = makeTile("\uD83D\uDCFA TV Live", "Channel TV dari playlist");
        live.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, TvActivity.class));
            }
        });
        grid.addView(live, tileParams());

        TextView add = makeTile("+ Tambah situs", "Simpan website favorit");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditDialog(-1);
            }
        });
        grid.addView(add, tileParams());

        TextView go = makeTile("Buka alamat…", "Ketik URL atau kata kunci");
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showOpenDialog();
            }
        });
        grid.addView(go, tileParams());

        TextView upd = makeTile("Periksa pembaruan", "Versi " + Updater.currentVersionName(this));
        upd.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Updater.check(MainActivity.this, false);
            }
        });
        grid.addView(upd, tileParams());

        int target = Math.max(0, Math.min(focusIndex, grid.getChildCount() - 1));
        grid.getChildAt(target).requestFocus();
    }

    private TextView makeTile(String name, String sub) {
        TextView t = new TextView(this);
        String text = name + "\n" + sub;
        SpannableString sp = new SpannableString(text);
        int start = name.length() + 1;
        sp.setSpan(new RelativeSizeSpan(0.65f), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sp.setSpan(new ForegroundColorSpan(0xFFC9D1E0), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setText(sp);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, tv ? 20 : 16);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(3);
        t.setBackgroundResource(R.drawable.tile_bg);
        t.setFocusable(true);
        t.setFocusableInTouchMode(true);
        t.setClickable(true);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        t.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                float s = hasFocus ? 1.06f : 1f;
                v.animate().scaleX(s).scaleY(s).setDuration(120).start();
                if (hasFocus) focusIndex = grid.indexOfChild(v);
            }
        });
        return t;
    }

    private GridLayout.LayoutParams tileParams() {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.height = dp(tv ? 120 : 92);
        int m = dp(tv ? 10 : 6);
        lp.setMargins(m, m, m, m);
        return lp;
    }

    private void openUrl(String url) {
        Intent i = new Intent(this, BrowserActivity.class);
        i.putExtra(BrowserActivity.EXTRA_URL, url);
        startActivity(i);
    }

    private void showSiteOptions(final int index) {
        final List<SiteStore.Site> sites = store.getSites();
        if (index < 0 || index >= sites.size()) return;
        String[] items = {"Buka", "Ubah", "Pindah ke kiri", "Pindah ke kanan", "Hapus"};
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(sites.get(index).name)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        switch (which) {
                            case 0:
                                openUrl(sites.get(index).url);
                                break;
                            case 1:
                                showEditDialog(index);
                                break;
                            case 2:
                                move(index, -1);
                                break;
                            case 3:
                                move(index, 1);
                                break;
                            case 4:
                                confirmDelete(index);
                                break;
                        }
                    }
                })
                .show();
    }

    private void move(int index, int delta) {
        List<SiteStore.Site> sites = store.getSites();
        int to = index + delta;
        if (to < 0 || to >= sites.size()) return;
        SiteStore.Site s = sites.remove(index);
        sites.add(to, s);
        store.saveSites(sites);
        focusIndex = to;
        buildGrid();
    }

    private void confirmDelete(final int index) {
        final List<SiteStore.Site> sites = store.getSites();
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("Hapus " + sites.get(index).name + "?")
                .setPositiveButton("Hapus", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        sites.remove(index);
                        store.saveSites(sites);
                        buildGrid();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    /** index = -1 untuk menambah situs baru. */
    private void showEditDialog(final int index) {
        final List<SiteStore.Site> sites = store.getSites();
        final boolean isNew = index < 0;

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), 0);

        final EditText name = new EditText(this);
        name.setHint("Nama (mis. Berita)");
        name.setSingleLine(true);
        name.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        box.addView(name);

        final EditText url = new EditText(this);
        url.setHint("Alamat (mis. detik.com)");
        url.setSingleLine(true);
        url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        url.setImeOptions(EditorInfo.IME_ACTION_DONE);
        box.addView(url);

        if (!isNew) {
            name.setText(sites.get(index).name);
            url.setText(sites.get(index).url);
        }

        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(isNew ? "Tambah situs" : "Ubah situs")
                .setView(box)
                .setPositiveButton("Simpan", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        String u = url.getText().toString().trim();
                        if (u.isEmpty()) return;
                        String fullUrl = SiteStore.toUrl(u);
                        String n = name.getText().toString().trim();
                        if (n.isEmpty()) n = SiteStore.hostOf(fullUrl);
                        if (isNew) {
                            sites.add(new SiteStore.Site(n, fullUrl));
                            focusIndex = sites.size() - 1;
                        } else {
                            sites.get(index).name = n;
                            sites.get(index).url = fullUrl;
                        }
                        store.saveSites(sites);
                        buildGrid();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showOpenDialog() {
        final EditText input = new EditText(this);
        input.setHint("contoh: kompas.com atau resep rendang");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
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
                        if (!t.isEmpty()) openUrl(SiteStore.toUrl(t));
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
