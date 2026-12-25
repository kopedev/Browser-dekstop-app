package com.kopedigital.desktopbrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.net.http.SslError;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import android.widget.PopupMenu;
import android.print.PrintManager;
import android.webkit.WebStorage;
import java.io.ByteArrayInputStream;
import android.webkit.WebResourceResponse;
import android.webkit.SafeBrowsingResponse;
import android.content.ClipData;
import android.content.pm.PackageManager;
import android.os.Build;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.widget.FrameLayout;

public class MainActivity extends Activity {
    private LinearLayout root, toolbar, controls;
    private EditText address;
    private TextView status;
    private final ArrayList<WebView> tabs = new ArrayList<>();
    private int activeTab = 0;
    private static final String HOME = "file:///android_asset/home.html";
    private boolean desktop = true;
    private LinearLayout findRow;
    private static final String DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static final int REQ_FILE = 1, REQ_STORAGE = 2;
    private static final String DESKTOP_VIEWPORT_JS =
        "(function(){var l=document.querySelectorAll('meta[name=viewport]');" +
        "if(!l.length&&document.head){var m=document.createElement('meta');m.name='viewport';" +
        "document.head.appendChild(m);l=[m];}" +
        "for(var i=0;i<l.length;i++)l[i].setAttribute('content','width=1280');})()";
    private final HashMap<WebView, String> failed = new HashMap<>();
    private ValueCallback<Uri[]> fileCallback;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(15, 23, 42));
        getWindow().setNavigationBarColor(Color.rgb(15, 23, 42));
        buildUi();
        addTab(HOME);
    }

    private int dp(float v) {
        return (int)(v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(12);
        b.setAllCaps(false);
        return b;
    }

    private void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(15, 23, 42));
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        // Layar penuh sampai area notch; isi diberi jarak agar tidak tertutup kamera/keyboard.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(
                    WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return WindowInsets.CONSUMED;
            }
            int left = 0, up = 0, right = 0;
            if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                left = insets.getDisplayCutout().getSafeInsetLeft();
                up = insets.getDisplayCutout().getSafeInsetTop();
                right = insets.getDisplayCutout().getSafeInsetRight();
            }
            v.setPadding(left, up, right, insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        immersive();
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button home = button("⌂"), menu = button("⋮");
        home.setTextSize(20); menu.setTextSize(20);
        status = text("", 13, Color.WHITE);
        address = field("Cari atau ketik alamat web");
        address.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        top.addView(home, new LinearLayout.LayoutParams(dp(48), dp(48)));
        top.addView(status, new LinearLayout.LayoutParams(dp(24), dp(48)));
        top.addView(address, new LinearLayout.LayoutParams(0, dp(48), 1));
        top.addView(menu, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(top);
        home.setOnClickListener(v -> current().loadUrl(HOME));
        menu.setOnClickListener(v -> showMenu(v));
        address.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            navigateFromAddress();
            return true;
        });
        findRow = new LinearLayout(this);
        EditText query = field("Cari di halaman");
        Button next = button("▼"), close = button("✕");
        findRow.addView(query, new LinearLayout.LayoutParams(0, dp(46), 1));
        findRow.addView(next, new LinearLayout.LayoutParams(dp(56), dp(46)));
        findRow.addView(close, new LinearLayout.LayoutParams(dp(56), dp(46)));
        findRow.setVisibility(View.GONE);
        root.addView(findRow);
        next.setOnClickListener(v -> {
            String wanted = query.getText().toString();
            if (wanted.equals(query.getTag())) current().findNext(true);
            else { query.setTag(wanted); current().findAllAsync(wanted); }
        });
        close.setOnClickListener(v -> {
            current().clearMatches();
            query.setTag(null);
            findRow.setVisibility(View.GONE);
        });
    }

    @SuppressWarnings("deprecation")
    private void immersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController bars = getWindow().getInsetsController();
            if (bars != null) {
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) immersive();
    }

    private EditText field(String hint) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setTextSize(14);
        e.setHint(hint);
        e.setHintTextColor(Color.GRAY);
        e.setTextColor(Color.WHITE);
        return e;
    }

    private boolean isHome(String link) { return link != null && link.startsWith("file:///android_asset/"); }
    private String shown(String link) { return link == null || isHome(link) ? "" : link; }

    private WebView current() {
        if (tabs.isEmpty()) addTab(HOME);
        return tabs.get(activeTab);
    }

    private void addTab(String url) {
        WebView web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        s.setAllowFileAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            s.setSafeBrowsingEnabled(true);
        }
        s.setUserAgentString(desktop ? DESKTOP_UA : null);
        s.setGeolocationEnabled(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);

        web.setBackgroundColor(Color.WHITE);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                try {
                    Intent i = params.createIntent();
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE)
                        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, REQ_FILE);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
            @Override public void onShowCustomView(View v, CustomViewCallback cb) {
                if (fullscreenView != null) { cb.onCustomViewHidden(); return; }
                fullscreenView = v;
                fullscreenCallback = cb;
                v.setBackgroundColor(Color.BLACK);
                ((ViewGroup) getWindow().getDecorView()).addView(v, new FrameLayout.LayoutParams(-1, -1));
                root.setVisibility(View.GONE);
                immersive();
            }
            @Override public void onHideCustomView() { exitFullscreen(); }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleNavigation(request.getUrl().toString());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleNavigation(url);
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                if (!url.equals(failed.get(view))) failed.remove(view);
                if (view == current()) {
                    address.setText(shown(url));
                    status.setText("…");
                }
            }
            @Override public void onPageCommitVisible(WebView view, String url) {
                if (desktop && !isHome(url)) view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null);
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (desktop && !isHome(url)) view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null);
                if (view == current()) {
                    address.setText(shown(url));
                    updateStatus(view, url);
                    if (!url.equals(failed.get(view))) saveHistory(url);
                }
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) failed.put(view, request.getUrl().toString());
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (!request.isForMainFrame() && isAdHost(request.getUrl().getHost()))
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @android.annotation.TargetApi(27)
            @Override public void onSafeBrowsingHit(WebView view, WebResourceRequest request, int threatType, SafeBrowsingResponse callback) {
                if (request.isForMainFrame()) failed.put(view, request.getUrl().toString());
                callback.backToSafety(false);
                Toast.makeText(MainActivity.this, "Situs berbahaya diblokir.", Toast.LENGTH_LONG).show();
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel(); // Never bypass certificate errors.
                failed.put(view, error.getUrl());
                Toast.makeText(MainActivity.this, "Sertifikat HTTPS tidak valid. Koneksi dibatalkan.", Toast.LENGTH_LONG).show();
            }
        });
        web.setDownloadListener((fileUrl, ua, disposition, mime, length) -> {
            if (!fileUrl.startsWith("https://")) {
                Toast.makeText(this, "Download hanya diizinkan melalui HTTPS.", Toast.LENGTH_LONG).show();
                return;
            }
            String name = URLUtil.guessFileName(fileUrl, disposition, mime);
            if (isRiskyFile(name, mime)) {
                Toast.makeText(this, "Diblokir, jenis file berisiko: " + name, Toast.LENGTH_LONG).show();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Unduh file ini?")
                .setMessage(name + "\n\nDari: " + Uri.parse(fileUrl).getHost())
                .setPositiveButton("Unduh", (d, w) -> startDownload(fileUrl, ua, name, mime))
                .setNegativeButton("Batal", null).show();
        });

        tabs.add(web);
        activeTab = tabs.size() - 1;
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int i = 0; i < tabs.size() - 1; i++) tabs.get(i).setVisibility(View.GONE);
        web.setVisibility(View.VISIBLE);
        web.loadUrl(url);
    }

    // Jaringan iklan pihak ketiga. Domain iklan Google (AdSense) sengaja TIDAK dimasukkan.
    private static final String[] AD_DOMAINS = {
        "taboola.com", "outbrain.com", "criteo.com", "criteo.net",
        "amazon-adsystem.com", "adnxs.com", "rubiconproject.com", "pubmatic.com",
        "openx.net", "casalemedia.com", "indexww.com", "adsrvr.org",
        "media.net", "mgid.com", "revcontent.com", "propellerads.com",
        "popads.net", "popcash.net", "onclickads.net", "adsterra.com",
        "hilltopads.net", "clickadu.com", "exoclick.com", "exosrv.com",
        "juicyads.com", "trafficjunky.net", "smartadserver.com", "adform.net",
        "teads.tv", "sharethrough.com", "3lift.com", "contextweb.com",
        "yieldmo.com", "gumgum.com", "33across.com", "bidswitch.net",
        "lijit.com", "spotxchange.com", "adroll.com", "ads-twitter.com",
        "an.yandex.ru", "inmobi.com", "adcolony.com", "zemanta.com",
        "moatads.com"
    };

    private static boolean isAdHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        for (String d : AD_DOMAINS)
            if (h.equals(d) || h.endsWith("." + d)) return true;
        return false;
    }

    private boolean isRiskyFile(String name, String mime) {
        String n = name.toLowerCase(Locale.ROOT).replaceAll("[. ]+$", "");
        return "application/vnd.android.package-archive".equalsIgnoreCase(mime)
            || n.matches(".*\\.(apk|apks|apkm|xapk|aab|dex|jar|exe|msi|bat|cmd|com|scr|pif|vbs|vbe|js|jse|wsf|hta|ps1|sh|reg|lnk)");
    }

    private void startDownload(String url, String ua, String name, String mime) {
            if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
                Toast.makeText(this, "Izinkan penyimpanan, lalu ketuk unduh lagi.", Toast.LENGTH_LONG).show();
                return;
            }
            try {
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.setTitle(name);
                req.setMimeType(mime == null || mime.isEmpty() ? "application/octet-stream" : mime);
                req.setDescription("Kope Desktop Browser");
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                    name);
                String cookie = CookieManager.getInstance().getCookie(url);
                if (cookie != null) req.addRequestHeader("Cookie", cookie);
                req.addRequestHeader("User-Agent", ua);
                DownloadManager dm = (DownloadManager)getSystemService(DOWNLOAD_SERVICE);
                dm.enqueue(req);
                Toast.makeText(this, "Download dimulai.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Tidak dapat memulai download.", Toast.LENGTH_SHORT).show();
            }
    }

    private boolean handleNavigation(String url) {
        if (url.startsWith("https://")) return false;
        if (url.startsWith("http://")) {
            Toast.makeText(this, "Koneksi HTTP tidak aman diblokir. Gunakan HTTPS.", Toast.LENGTH_LONG).show();
            return true;
        }
        if (url.matches("(?i)^(about|data|blob|javascript|file|content):.*")) return true;
        new AlertDialog.Builder(this).setTitle("Buka aplikasi lain?")
            .setMessage(url.length() > 200 ? url.substring(0, 200) + "…" : url)
            .setPositiveButton("Buka", (d, w) -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception e) {
                    Toast.makeText(this, "Tidak ada aplikasi yang bisa membukanya.", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Batal", null).show();
        return true;
    }

    private void navigateFromAddress() {
        String value = address.getText().toString().trim();
        if (value.isEmpty()) return;
        String url;
        if (value.matches("(?i)^https?://.*")) url = value;
        else if (value.contains(" ") || !value.contains(".")) url = "https://www.google.com/search?q=" + Uri.encode(value);
        else url = "https://" + value;
        if (!url.startsWith("https://")) {
            Toast.makeText(this, "Kope hanya membuka alamat HTTPS.", Toast.LENGTH_LONG).show();
            return;
        }
        failed.remove(current());
        current().loadUrl(url);
    }

    private void showTabs() {
        if (tabs.isEmpty()) return;
        String[] labels = new String[tabs.size() + 1];
        for (int i = 0; i < tabs.size(); i++) {
            String title = tabs.get(i).getTitle();
            labels[i] = (i == activeTab ? "● " : "") + (title == null ? "Tab " + (i+1) : title);
        }
        labels[tabs.size()] = "+ Tab baru";
        new AlertDialog.Builder(this).setTitle("Tab terbuka")
            .setItems(labels, (d, which) -> {
                if (which == tabs.size()) addTab(HOME);
                else switchTab(which);
            }).setNegativeButton("Tutup tab aktif", (d,w) -> closeCurrentTab()).show();
    }

    private void switchTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        current().setVisibility(View.GONE);
        activeTab = index;
        current().setVisibility(View.VISIBLE);
        address.setText(shown(current().getUrl()));
        updateStatus(current(), current().getUrl());
    }

    private void closeCurrentTab() {
        if (tabs.size() <= 1) {
            current().loadUrl(HOME);
            return;
        }
        WebView old = current();
        root.removeView(old);
        failed.remove(old);
        old.destroy();
        tabs.remove(activeTab);
        activeTab = Math.max(0, activeTab - 1);
        current().setVisibility(View.VISIBLE);
        address.setText(shown(current().getUrl()));
        updateStatus(current(), current().getUrl());
    }

    private void saveBookmark() {
        String url = current().getUrl();
        if (url == null || !url.startsWith("https://")) return;
        android.content.SharedPreferences p = getSharedPreferences("kopecache", MODE_PRIVATE);
        String old = p.getString("bookmarks", "");
        if (!Arrays.asList(old.split("\n")).contains(url)) p.edit().putString("bookmarks", old + url + "\n").apply();
        Toast.makeText(this, "Bookmark disimpan.", Toast.LENGTH_SHORT).show();
    }

    private void saveHistory(String url) {
        if (url == null || !url.startsWith("https://")) return;
        android.content.SharedPreferences p = getSharedPreferences("kopecache", MODE_PRIVATE);
        String old = p.getString("history", "");
        p.edit().putString("history", url + "\n" + old).apply();
    }

    private void showMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        String[] items = {"Tab baru", "Tab terbuka (" + tabs.size() + ")", "Maju", "Muat ulang",
            "Bookmark halaman ini", "Bookmark", "Riwayat", "Unduhan", "Terjemahkan", "Cari di halaman",
            "Bagikan", "Cetak / Simpan PDF", "Situs desktop", "Hapus data penjelajahan"};
        for (int i = 0; i < items.length; i++) menu.getMenu().add(0, i, i, items[i]);
        menu.getMenu().findItem(12).setCheckable(true).setChecked(desktop);
        menu.setOnMenuItemClickListener(item -> { menuAction(item.getItemId()); return true; });
        menu.show();
    }

    private void menuAction(int id) {
        WebView web = current();
        String link = web.getUrl();
        if ((id == 4 || id == 8 || id == 10) && (link == null || !link.startsWith("https://"))) {
            Toast.makeText(this, "Buka halaman web dulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        switch (id) {
            case 0: addTab(HOME); break;
            case 1: showTabs(); break;
            case 2: web.goForward(); break;
            case 3: failed.remove(web); web.reload(); break;
            case 4: saveBookmark(); break;
            case 5: showSaved("bookmarks", "Bookmark"); break;
            case 6: showSaved("history", "Riwayat"); break;
            case 7:
                try { startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); }
                catch (Exception e) { Toast.makeText(this, "Buka aplikasi Unduhan di HP.", Toast.LENGTH_SHORT).show(); }
                break;
            case 8: web.loadUrl("https://translate.google.com/translate?sl=auto&tl=id&u=" + Uri.encode(link)); break;
            case 9: findRow.setVisibility(View.VISIBLE); break;
            case 10:
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, link), "Bagikan"));
                break;
            case 11:
                ((PrintManager) getSystemService(PRINT_SERVICE)).print("Kope", web.createPrintDocumentAdapter("Kope"), null);
                break;
            case 12:
                desktop = !desktop;
                for (WebView tab : tabs) tab.getSettings().setUserAgentString(desktop ? DESKTOP_UA : null);
                web.reload();
                break;
            case 13: clearData(); break;
        }
    }

    private void clearData() {
        new AlertDialog.Builder(this).setTitle("Hapus data penjelajahan?")
            .setMessage("Riwayat, cookie, cache, dan data situs dihapus. Bookmark tetap ada.")
            .setPositiveButton("Hapus", (d, w) -> {
                CookieManager.getInstance().removeAllCookies(null);
                CookieManager.getInstance().flush();
                WebStorage.getInstance().deleteAllData();
                for (WebView tab : tabs) { tab.clearCache(true); tab.clearHistory(); tab.clearFormData(); }
                getSharedPreferences("kopecache", MODE_PRIVATE).edit().remove("history").apply();
                Toast.makeText(this, "Data dihapus.", Toast.LENGTH_SHORT).show();
            }).setNegativeButton("Batal", null).show();
    }

    private void showSaved(String key, String title) {
        String data = getSharedPreferences("kopecache", MODE_PRIVATE).getString(key, "");
        String[] rows = data.split("\\n");
        if (data.trim().isEmpty()) {
            Toast.makeText(this, title + " masih kosong.", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle(title).setItems(rows, (d, which) -> {
            if (which < rows.length && rows[which].startsWith("https://")) current().loadUrl(rows[which]);
        }).setPositiveButton("Hapus daftar", (d,w) ->
            getSharedPreferences("kopecache", MODE_PRIVATE).edit().remove(key).apply()
        ).show();
    }

    private void updateStatus(WebView web, String url) {
        boolean ok = url != null && url.startsWith("https://") && !url.equals(failed.get(web));
        status.setText(isHome(url) ? "" : ok ? "🔒" : "⚠");
    }

    private void exitFullscreen() {
        if (fullscreenView == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(fullscreenView);
        fullscreenView = null;
        root.setVisibility(View.VISIBLE);
        immersive();
        fullscreenCallback.onCustomViewHidden();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != REQ_FILE || fileCallback == null) return;
        Uri[] uris = WebChromeClient.FileChooserParams.parseResult(result, data);
        if (result == RESULT_OK && data != null && data.getClipData() != null) {
            ClipData clip = data.getClipData();
            uris = new Uri[clip.getItemCount()];
            for (int i = 0; i < uris.length; i++) uris[i] = clip.getItemAt(i).getUri();
        }
        fileCallback.onReceiveValue(uris);
        fileCallback = null;
    }

    @Override public void onBackPressed() {
        if (fullscreenView != null) exitFullscreen();
        else if (current().canGoBack()) current().goBack();
        else if (tabs.size() > 1) closeCurrentTab();
        else super.onBackPressed();
    }

    @Override protected void onDestroy() {
        for (WebView web : tabs) web.destroy();
        tabs.clear();
        super.onDestroy();
    }
}
