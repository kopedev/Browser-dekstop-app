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
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import android.app.Dialog;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.Window;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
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
    private static final String HOME = "https://home.kope.invalid/";
    private LinearLayout chrome, strip;
    private TextView fab;
    private ConnectionEngine engine;
    private int[] cut = new int[4];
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
        engine = new ConnectionEngine(this);
        buildUi();
        addTab(HOME);
        AppFiles.checkUpdate(this);
        engine.start(() -> {
            if (!tabs.isEmpty() && failed.containsKey(current())) {
                WebView web = current();
                failed.remove(web);
                web.reload();
            }
        });
        String need = Build.VERSION.SDK_INT >= 33 ? android.Manifest.permission.POST_NOTIFICATIONS
            : Build.VERSION.SDK_INT < 29 ? android.Manifest.permission.WRITE_EXTERNAL_STORAGE : null;
        if (need != null && checkSelfPermission(need) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{need}, 3);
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
        FrameLayout frame = new FrameLayout(this);
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
        frame.setFilterTouchesWhenObscured(true);
        if (Build.VERSION.SDK_INT >= 31) getWindow().setHideOverlayWindows(true);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(lp);
        }
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = insets.getInsets(WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                cut = new int[]{i.left, i.top, i.right, i.bottom};
                layoutNotch();
                return WindowInsets.CONSUMED;
            }
            cut = new int[]{0, 0, 0, insets.getSystemWindowInsetBottom()};
            if (Build.VERSION.SDK_INT >= 28 && insets.getDisplayCutout() != null) {
                cut[0] = insets.getDisplayCutout().getSafeInsetLeft();
                cut[2] = insets.getDisplayCutout().getSafeInsetRight();
            }
            layoutNotch();
            return insets.consumeSystemWindowInsets();
        });
        immersive();
        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        strip = new LinearLayout(this);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.addView(strip);
        LinearLayout head = new LinearLayout(this);
        head.addView(scroll, new LinearLayout.LayoutParams(0, dp(36), 1));
        flat(head, "—", () -> moveTaskToBack(true));
        flat(head, "□", this::toggleBar);
        flat(head, "✕", this::finish);
        chrome.addView(head);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        flat(bar, "⌂", () -> current().loadUrl(HOME));
        flat(bar, "←", () -> current().goBack());
        flat(bar, "→", () -> current().goForward());
        status = text("", 13, Color.WHITE);
        status.setGravity(Gravity.CENTER);
        address = field("Cari atau ketik alamat web");
        address.setBackground(null);
        address.setImeOptions(EditorInfo.IME_ACTION_GO | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        address.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            navigateFromAddress();
            return true;
        });
        LinearLayout pill = new LinearLayout(this);
        pill.setBackground(round(Color.rgb(12, 26, 58), 20));
        pill.addView(status, new LinearLayout.LayoutParams(dp(32), dp(38)));
        pill.addView(address, new LinearLayout.LayoutParams(0, dp(38), 1));
        bar.addView(pill, new LinearLayout.LayoutParams(0, dp(38), 1));
        flat(bar, "☆", () -> menuAction(2));
        flat(bar, "⭳", () -> menuAction(5));
        chrome.addView(bar);
        root.addView(chrome);
        addFab(frame);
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

    private boolean isHome(String link) { return link != null && link.startsWith(HOME); }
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
        
        s.setGeolocationEnabled(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);

        web.setBackgroundColor(Color.WHITE);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView w, String t) { renderTabs(); }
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
                fab.setVisibility(View.GONE);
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
                if (!isHome(url)) engine.started(view);
                if (!url.equals(failed.get(view))) failed.remove(view);
                if (view == current()) {
                    address.setText(shown(url));
                    status.setText("…");
                    layoutNotch();
                }
            }
            @Override public void onPageCommitVisible(WebView view, String url) {
                if (on("desktop") && !isHome(url)) view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null);
            }
            @Override public void onPageFinished(WebView view, String url) {
                engine.finished(view);
                if (on("desktop") && !isHome(url)) view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null);
                if (view == current()) {
                    address.setText(shown(url));
                    updateStatus(view, url);
                    if (!isHome(url) && !url.equals(failed.get(view))) saveHistory(url);
                }
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) { engine.failed(); failed.put(view, request.getUrl().toString()); }
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if ("home.kope.invalid".equals(request.getUrl().getHost())) return local(request.getUrl().getPath());
                if (on("ads") && !request.isForMainFrame() && isAdHost(request.getUrl().getHost()))
                    return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
                return null;
            }
            @android.annotation.TargetApi(27)
            @Override public void onSafeBrowsingHit(WebView view, WebResourceRequest request, int threatType, SafeBrowsingResponse callback) {
                if (request.isForMainFrame()) { engine.failed(); failed.put(view, request.getUrl().toString()); }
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
            if (on("risky") && isRiskyFile(name, mime)) {
                Toast.makeText(this, "Diblokir, jenis file berisiko: " + name, Toast.LENGTH_LONG).show();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Unduh file ini?")
                .setMessage(name + "\n\nDari: " + Uri.parse(fileUrl).getHost())
                .setPositiveButton("Unduh", (d, w) -> startDownload(fileUrl, ua, name, mime))
                .setNegativeButton("Batal", null).show();
        });

        apply(web);
        tabs.add(web);
        activeTab = tabs.size() - 1;
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        renderTabs();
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
        if (url.startsWith("kope://")) return kope(url);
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
        else if (value.contains(" ") || !value.contains(".")) url = "https://www.google.com/search?" + (on("safe") ? "safe=active&" : "") + "q=" + Uri.encode(value);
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
        updateStatus(current(), current().getUrl()); renderTabs(); layoutNotch();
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
        updateStatus(current(), current().getUrl()); renderTabs(); layoutNotch();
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

    @Override protected void onResume() {
        super.onResume();
        for (WebView web : tabs) engine.apply(web);
    }

    // Saat memori menipis, lepas cadangan render; cache dan sesi tetap disimpan.
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW)
            for (WebView web : tabs) web.getSettings().setOffscreenPreRaster(false);
    }

    // Anti-tapjacking: tolak sentuhan saat jendela lain menimpa titik yang disentuh.
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if ((event.getFlags() & MotionEvent.FLAG_WINDOW_IS_OBSCURED) != 0) {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
                Toast.makeText(this, "Overlay terdeteksi. Tutup aplikasi mengambang dulu.", Toast.LENGTH_LONG).show();
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private SharedPreferences prefs() { return getSharedPreferences("kopecache", MODE_PRIVATE); }
    private boolean on(String k) { return prefs().getBoolean(k, !(k.equals("cookie3") || k.equals("dark"))); }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private void flat(LinearLayout parent, String label, Runnable action) {
        TextView t = text(label, 18, Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> action.run());
        parent.addView(t, new LinearLayout.LayoutParams(dp(40), dp(36)));
    }

    private void toggleBar() { chrome.setVisibility(chrome.getVisibility() == View.GONE ? View.VISIBLE : View.GONE); }

    private void layoutNotch() {
        if (chrome == null || findRow == null) return;
        boolean pad = !on("edge") && !tabs.isEmpty() && !isHome(current().getUrl());
        root.setPadding(pad ? cut[0] : 0, cut[1], pad ? cut[2] : 0, cut[3]);
        chrome.setPadding(pad ? 0 : cut[0], 0, pad ? 0 : cut[2], 0);
        findRow.setPadding(pad ? 0 : cut[0], 0, pad ? 0 : cut[2], 0);
    }

    private void renderTabs() {
        if (strip == null) return;
        strip.removeAllViews();
        for (int i = 0; i < tabs.size(); i++) {
            final int n = i;
            WebView w = tabs.get(i);
            String title = w.getTitle() == null || w.getTitle().isEmpty() ? "Tab baru" : w.getTitle();
            LinearLayout chip = new LinearLayout(this);
            chip.setBackground(round(w == current() ? Color.rgb(22, 60, 130) : Color.rgb(12, 20, 40), 10));
            TextView name = text(title.length() > 18 ? title.substring(0, 18) + "…" : title, 12, Color.WHITE);
            name.setGravity(Gravity.CENTER_VERTICAL);
            name.setPadding(dp(12), 0, 0, 0);
            name.setOnClickListener(v -> switchTab(n));
            chip.addView(name, new LinearLayout.LayoutParams(-2, dp(36)));
            flat(chip, "×", () -> { switchTab(n); closeCurrentTab(); });
            strip.addView(chip);
        }
        flat(strip, "+", () -> addTab(HOME));
        engine.tabs(tabs);
    }

    private void addFab(FrameLayout frame) {
        fab = text("⋮", 26, Color.WHITE);
        fab.setGravity(Gravity.CENTER);
        frame.addView(fab, new FrameLayout.LayoutParams(dp(46), dp(46)));
        styleFab();
        float[] from = new float[4];
        fab.setOnTouchListener((v, e) -> {
            float x = e.getRawX(), y = e.getRawY();
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                from[0] = x; from[1] = y; from[2] = v.getX(); from[3] = v.getY();
                v.setTag(null);
            } else if (act == MotionEvent.ACTION_MOVE && (v.getTag() != null || Math.hypot(x - from[0], y - from[1]) > dp(10))) {
                v.setTag(true);
                v.setX(Math.max(0, Math.min(frame.getWidth() - v.getWidth(), from[2] + x - from[0])));
                v.setY(Math.max(0, Math.min(frame.getHeight() - v.getHeight(), from[3] + y - from[1])));
            } else if (act == MotionEvent.ACTION_UP) {
                if (v.getTag() == null) showMenu();
                else prefs().edit().putFloat("fx", v.getX()).putFloat("fy", v.getY()).apply();
            }
            return true;
        });
        frame.post(() -> {
            fab.setX(Math.min(prefs().getFloat("fx", frame.getWidth() - dp(64)), frame.getWidth() - dp(46)));
            fab.setY(Math.min(prefs().getFloat("fy", dp(92)), frame.getHeight() - dp(46)));
        });
    }

    private void styleFab() {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        int a = prefs().getInt("alpha", 60) * 255 / 100;
        g.setColor(Color.argb(a, 10, 40, 110));
        g.setStroke(dp(1), Color.argb(a, 80, 170, 255));
        fab.setBackground(g);
    }

    private void showMenu() {
        String[] items = {"＋  Tab baru", "▣  Tab terbuka (" + tabs.size() + ")", "☆  Simpan bookmark", "★  Bookmark",
            "🕘  Riwayat", "⭳  Unduhan", "文  Terjemahkan", "🔍  Cari di halaman", "↗  Bagikan", "🖨  Cetak / PDF",
            "↻  Muat ulang", "⛶  Sembunyikan / tampilkan bar", "⚙  Pengaturan"};
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(round(Color.rgb(11, 22, 48), 18));
        for (int i = 0; i < items.length; i++) {
            final int id = i;
            TextView t = text(items[i], 15, Color.WHITE);
            t.setPadding(dp(18), dp(11), dp(18), dp(11));
            t.setOnClickListener(v -> { d.dismiss(); menuAction(id); });
            list.addView(t, new LinearLayout.LayoutParams(dp(270), -2));
        }
        ScrollView sv = new ScrollView(this);
        sv.addView(list);
        d.setContentView(sv);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        d.getWindow().setGravity(Gravity.END);
        d.show();
    }

    private void menuAction(int id) {
        WebView web = current();
        String link = web.getUrl();
        if ((id == 2 || id == 6 || id == 8) && (link == null || isHome(link) || !link.startsWith("https://"))) {
            Toast.makeText(this, "Buka halaman web dulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        switch (id) {
            case 0: addTab(HOME); break;
            case 1: showTabs(); break;
            case 2: saveBookmark(); break;
            case 3: showSaved("bookmarks", "Bookmark"); break;
            case 4: showSaved("history", "Riwayat"); break;
            case 5:
                try { startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); }
                catch (Exception e) { Toast.makeText(this, "Buka aplikasi Unduhan di HP.", Toast.LENGTH_SHORT).show(); }
                break;
            case 6: web.loadUrl("https://translate.google.com/translate?sl=auto&tl=id&u=" + Uri.encode(link)); break;
            case 7: findRow.setVisibility(View.VISIBLE); break;
            case 8:
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, link), "Bagikan"));
                break;
            case 9:
                ((PrintManager) getSystemService(PRINT_SERVICE)).print("Kope", web.createPrintDocumentAdapter("Kope"), null);
                break;
            case 10: failed.remove(web); web.reload(); break;
            case 11: toggleBar(); break;
            case 12: web.loadUrl(HOME + "settings"); break;
        }
    }

    @SuppressWarnings("deprecation")
    private void apply(WebView w) {
        engine.apply(w);
        WebSettings s = w.getSettings();
        s.setUserAgentString(on("desktop") ? DESKTOP_UA : null);
        s.setJavaScriptEnabled(on("js"));
        s.setTextZoom(prefs().getInt("zoom", 100));
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        if (Build.VERSION.SDK_INT >= 33) s.setAlgorithmicDarkeningAllowed(on("dark"));
        else if (Build.VERSION.SDK_INT >= 29) s.setForceDark(on("dark") ? WebSettings.FORCE_DARK_ON : WebSettings.FORCE_DARK_OFF);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, on("cookie3"));
    }

    // Perintah kope:// hanya berlaku bila diklik dari halaman bawaan aplikasi.
    private boolean kope(String link) {
        if (!isHome(current().getUrl())) return true;
        String c = link.substring(7);
        if (c.startsWith("t/")) {
            prefs().edit().putBoolean(c.substring(2), !on(c.substring(2))).apply();
        } else if (c.startsWith("alpha/") || c.startsWith("zoom/")) {
            String[] p = c.split("/");
            prefs().edit().putInt(p[0], Integer.parseInt(p[1])).apply();
            styleFab();
        } else if (c.startsWith("mode/")) {
            engine.setTurbo(c.endsWith("1"));
        } else if (c.equals("reset")) {
            engine.reset();
        } else {
            if (c.equals("clear")) clearData();
            else if (c.equals("dns")) startActivity(new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS));
            else if (c.equals("bar")) toggleBar();
            else if (c.equals("settings")) current().loadUrl(HOME + "settings");
            else if (c.equals("perm")) startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
            return true;
        }
        for (WebView w : tabs) apply(w);
        engine.tabs(tabs);
        layoutNotch();
        current().reload();
        return true;
    }

    private WebResourceResponse local(String path) {
        try {
            if (path.endsWith(".jpg") || path.endsWith(".png"))
                return new WebResourceResponse(path.endsWith("jpg") ? "image/jpeg" : "image/png", null, AppFiles.asset(this, path.substring(1)));
            return new WebResourceResponse("text/html", "utf-8",
                new ByteArrayInputStream(page(path.startsWith("/settings")).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }

    private String badge(String k) { return "<span class='p" + (on(k) ? " on'>AKTIF" : "'>MATI") + "</span>"; }

    private void choices(StringBuilder h, String label, String key, int def, int... values) {
        h.append("<div class='g r'><span>").append(label).append("</span><span>");
        for (int v : values) h.append("<a class='p").append(prefs().getInt(key, def) == v ? " on" : "")
            .append("' href=kope://").append(key).append('/').append(v).append('>').append(v).append("%</a>");
        h.append("</span></div>");
    }

    private String page(boolean settings) {
        StringBuilder h = new StringBuilder("<!doctype html><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>")
            .append(settings ? "Pengaturan" : "Kope Browser")
            .append("</title><style>body{margin:0;min-height:100vh;background:#020414 url(/home_bg.jpg) center bottom/cover fixed;color:#fff;font-family:sans-serif;text-align:center}"
                + "a{color:#fff;text-decoration:none}.g{background:#0a1636cc;border:1px solid #2f6fd6;border-radius:14px}"
                + "input{width:78%;max-width:560px;padding:10px 20px;border-radius:30px;border:1px solid #4aa3ff;background:#050b1ecc;color:#fff;font-size:15px;box-shadow:0 0 14px #1e6bff99}"
                + ".t{display:inline-block;width:62px;margin:8px 3px;font-size:11px}.t b{display:block;width:40px;height:40px;margin:0 auto 4px}.t img{width:24px;height:24px;margin-top:8px}"
                + ".r{display:flex;justify-content:space-between;align-items:center;max-width:560px;margin:6px auto;padding:11px 16px;text-align:left}"
                + ".p{padding:4px 10px;margin-left:4px;border-radius:20px;background:#ffffff22;font-size:12px}.on{background:#1677ff}</style>");
        if (settings) {
            h.append("<h2>⚙ Pengaturan</h2>").append(engine.panel());
            String[][] rows = {{"ads", "Blokir iklan pihak ketiga"}, {"safe", "SafeSearch Google"},
                {"risky", "Blokir unduhan berbahaya"}, {"cookie3", "Cookie pihak ketiga (bantu verifikasi captcha)"},
                {"js", "JavaScript"}, {"desktop", "Mode desktop"}, {"dark", "Mode gelap situs"}, {"edge", "Isi situs sampai area notch"}};
            for (String[] row : rows) h.append("<a class='g r' href=kope://t/").append(row[0]).append("><span>")
                .append(row[1]).append("</span>").append(badge(row[0])).append("</a>");
            choices(h, "Latar tombol ⋮", "alpha", 60, 0, 30, 60, 100);
            choices(h, "Ukuran teks", "zoom", 100, 80, 100, 125, 150);
            h.append("<a class='g r' href=kope://clear>Hapus data penjelajahan ›</a><a class='g r' href=kope://perm>Izin aplikasi Android ›</a>"
                + "<p style=font-size:12px>Lokasi, kamera, dan mikrofon situs selalu diblokir.</p>");
        } else {
            if (engine.turbo()) h.append("<link rel=preconnect href=https://www.google.com>");
            h.append("<img src=/logo.png width=58 height=58 style=margin-top:6px><h2 style=margin:2px>Kope Browser</h2>"
                + "<small>Jelajahi Dunia, Lebih Cepat &amp; Aman</small><form action=https://www.google.com/search style='margin:10px 0 0'>")
                .append(on("safe") ? "<input type=hidden name=safe value=active>" : "")
                .append("<input name=q type=search placeholder='🔍  Telusuri dengan Google' required></form>");
            String[][] sites = {{"Google", "www.google.com"}, {"YouTube", "youtube.com"}, {"Gmail", "mail.google.com"},
                {"Maps", "maps.google.com"}, {"Play Store", "play.google.com"}, {"Drive", "drive.google.com"}, {"Translate", "translate.google.com"}};
            for (String[] site : sites) h.append("<a class=t href=https://").append(site[1])
                .append("><b class=g><img src='https://www.google.com/s2/favicons?sz=64&domain=").append(site[1])
                .append("'></b>").append(site[0]).append("</a>");
            h.append("<div class=g style='position:fixed;left:14px;bottom:8px;padding:9px 12px;font-size:12px'><a href=kope://t/desktop>⚡ Mode Desktop ")
                .append(badge("desktop"))
                .append("</a></div><div class=g style='position:fixed;right:14px;bottom:8px;padding:8px'>"
                + "<a href=kope://t/dark style=padding:10px>☾</a><a href=kope://settings style=padding:10px>⚙</a><a href=kope://bar style=padding:10px>⛶</a></div>");
        }
        return h.toString();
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
        fab.setVisibility(View.VISIBLE);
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
        engine.stop();
        for (WebView web : tabs) web.destroy();
        tabs.clear();
        super.onDestroy();
    }
}
