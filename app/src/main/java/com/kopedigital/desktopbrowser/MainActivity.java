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
import android.speech.RecognizerIntent;
import android.util.TypedValue;
import android.util.Base64;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import org.json.JSONObject;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.webkit.RenderProcessGoneDetail;
import java.util.HashSet;
import java.util.Set;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.util.Collections;
import android.app.role.RoleManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Icon;
import android.speech.tts.TextToSpeech;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import java.text.SimpleDateFormat;
import org.json.JSONArray;

import java.net.InetAddress;
import java.net.URL;
import android.graphics.Typeface;
import android.widget.Switch;
import java.io.InputStream;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import android.widget.ProgressBar;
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
    private static final String HOME = "about:blank";
    private LinearLayout chrome, strip;
    private TextView fab;
    private static final String SECRET = "samaran";
    private final Set<WebView> secret = new HashSet<>();
    private final Set<WebView> offline = new HashSet<>();
    private FrameLayout game;
    private boolean nextSecret, deferred, restoring, covered;
    private final HashMap<WebView, Long> seen = new HashMap<>();
    private final HashMap<WebView, String[]> sleeping = new HashMap<>();
    private View home;
    private static final String[][] SITES = {{"Google", "www.google.com"}, {"YouTube", "youtube.com"},
        {"Gmail", "mail.google.com", "https://ssl.gstatic.com/ui/v1/icons/mail/rfr/gmail.ico"}, {"Maps", "maps.google.com"},
        {"Play Store", "play.google.com"}, {"Drive", "drive.google.com", "https://ssl.gstatic.com/images/branding/product/2x/drive_2020q4_48dp.png"},
        {"Translate", "translate.google.com"}};
    private ProgressBar spinner;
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
        // Hapus sisa data samaran dari sesi sebelumnya.
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) ProfileStore.getInstance().deleteProfile(SECRET);
        } catch (Exception ignored) {}
        buildUi();
        // Pengguna baru: belum pernah menekan Lanjutkan dan belum punya data.
        boolean fresh = !prefs().getBoolean("welcomed", false) && (prefs().getBoolean("newuser", false)
            || prefs().getString("tabs", "").isEmpty() && prefs().getString("history", "").isEmpty());
        if (fresh) prefs().edit().putBoolean("newuser", true).apply();
        restoreTabs();
        openIntent(getIntent());
        AppFiles.checkUpdate(this);
        engine.start(() -> {
            if (!tabs.isEmpty() && failed.containsKey(current())) {
                WebView web = current();
                failed.remove(web);
                web.reload();
            }
        });
        if (fresh) welcome(); else askStartPermissions();
    }

    private int dp(float v) {
        return (int)(v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(12);
        b.setAllCaps(false);
        return b;
    }

    // Tata letak ada di res/layout/activity_main.xml
    private void buildUi() {
        setContentView(R.layout.activity_main);
        FrameLayout frame = findViewById(R.id.main_frame);
        root = findViewById(R.id.main_root);
        chrome = findViewById(R.id.chrome);
        strip = findViewById(R.id.tab_strip);
        status = findViewById(R.id.status);
        address = findViewById(R.id.address);
        spinner = findViewById(R.id.spinner);
        findRow = findViewById(R.id.find_row);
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
        bind(R.id.btn_minimize, () -> moveTaskToBack(true));
        bind(R.id.btn_full, this::toggleBar);
        bind(R.id.btn_close, this::finish);
        bind(R.id.btn_home, () -> current().loadUrl(HOME));
        bind(R.id.btn_back, () -> current().goBack());
        bind(R.id.btn_forward, () -> current().goForward());
        bind(R.id.btn_reload, () -> menuAction(10));
        bind(R.id.btn_bookmark, () -> menuAction(2));
        bind(R.id.btn_download, () -> menuAction(5));
        status.setOnClickListener(v -> siteControls());
        address.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_GO) return false;
            navigateFromAddress();
            return true;
        });
        addFab(frame);
        EditText query = findViewById(R.id.find_query);
        bind(R.id.find_next, () -> {
            String wanted = query.getText().toString();
            if (wanted.equals(query.getTag())) current().findNext(true);
            else { query.setTag(wanted); current().findAllAsync(wanted); }
        });
        bind(R.id.find_close, () -> {
            current().clearMatches();
            query.setTag(null);
            findRow.setVisibility(View.GONE);
        });
        home = buildHome();
        root.addView(home, new LinearLayout.LayoutParams(-1, 0, 1));
        game = new FrameLayout(this);
        game.addView(new GameView(this), new FrameLayout.LayoutParams(-1, -1));
        TextView retry = text("Coba lagi", 15, Color.WHITE);
        retry.setBackground(round(Color.rgb(30, 90, 200), 22));
        retry.setPadding(dp(20), dp(10), dp(20), dp(10));
        retry.setOnClickListener(v -> { failed.remove(current()); current().reload(); });
        game.addView(retry, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));
        game.setVisibility(View.GONE);
        root.addView(game, new LinearLayout.LayoutParams(-1, 0, 1));
    }

    private void bind(int id, Runnable action) {
        View view = findViewById(id);
        view.setOnClickListener(v -> {
            if (id == R.id.btn_reload) v.animate().rotationBy(360f).setDuration(500).start();
            action.run();
        });
        press(view);
    }

    @SuppressWarnings("deprecation")
    private void immersive() { immersive(getWindow()); }

    @SuppressWarnings("deprecation")
    private void immersive(Window window) {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(lp);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController bars = window.getInsetsController();
            if (bars != null) {
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            }
        } else {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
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
        if (!tabs.isEmpty()) thumbs.put(current(), shot(current()));
        WebView web = new WebView(this);
        web.setBackgroundColor(Color.rgb(15, 23, 42)); // cegah kedip putih
        if (nextSecret) {
            nextSecret = false;
            WebViewCompat.setProfile(web, SECRET);
            secret.add(web);
        }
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
        
        s.setGeolocationEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);

        web.setBackgroundColor(Color.WHITE);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(PermissionRequest request) {
                ArrayList<String> wanted = new ArrayList<>();
                ArrayList<String> perms = new ArrayList<>();
                for (String res : request.getResources()) {
                    if (res.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) { wanted.add(res); perms.add(android.Manifest.permission.CAMERA); }
                    if (res.equals(PermissionRequest.RESOURCE_AUDIO_CAPTURE)) { wanted.add(res); perms.add(android.Manifest.permission.RECORD_AUDIO); }
                }
                if (wanted.isEmpty()) { request.deny(); return; }
                ask(request.getOrigin().getHost(), "kamera atau mikrofon", perms.toArray(new String[0]), ok -> {
                    if (ok) request.grant(wanted.toArray(new String[0])); else request.deny();
                });
            }
            @Override public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                ask(Uri.parse(origin).getHost(), "lokasi", new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION,
                    android.Manifest.permission.ACCESS_FINE_LOCATION}, ok -> callback.invoke(origin, ok, false));
            }
            @Override public void onProgressChanged(WebView w, int p) {
                if (w == current()) spinner.setVisibility(p < 100 ? View.VISIBLE : View.GONE);
            }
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
                offline.remove(view);
                if (!isHome(url)) engine.started(view);
                if (!url.equals(failed.get(view))) failed.remove(view);
                if (view == current()) {
                    address.setText(shown(url));
                    status.setText("…");
                    layoutNotch();
                    syncHome();
                }
            }
            @Override public void onPageCommitVisible(WebView view, String url) {
                view.setBackgroundColor(isHome(url) ? Color.rgb(15, 23, 42) : Color.WHITE);
                if (on("desktop") && !isHome(url)) view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null);
            }
            @Override public void onPageFinished(WebView view, String url) {
                engine.finished(view);
                if (on("desktop") && !isHome(url)) view.evaluateJavascript(DESKTOP_VIEWPORT_JS, null);
                if (view == current()) {
                    address.setText(shown(url));
                    updateStatus(view, url);
                    syncHome();
                    if (!isHome(url) && !secret.contains(view) && !url.equals(failed.get(view))) saveHistory(url);
                }
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                int code = error.getErrorCode();
                if (request.isForMainFrame() && (code == ERROR_HOST_LOOKUP || code == ERROR_CONNECT
                        || code == ERROR_TIMEOUT || code == ERROR_IO)) {
                    offline.add(view);
                    syncHome();
                }
                if (request.isForMainFrame()) { engine.failed(); failed.put(view, request.getUrl().toString()); }
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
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
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // Mesin halaman mati: muat ulang layar tanpa menutup aplikasi.
                String bad = address.getText().toString();
                if (detail.didCrash() && !bad.isEmpty())
                    prefs().edit().putString("tabs", prefs().getString("tabs", "").replace(bad + "\t", HOME + "\t")).apply();
                restoring = true;
                recreate();
                return true;
            }
            @Override public void onReceivedSslError(WebView view, SslErrorHandler handler, SslError error) {
                handler.cancel(); // Never bypass certificate errors.
                failed.put(view, error.getUrl());
                Toast.makeText(MainActivity.this, "Sertifikat HTTPS tidak valid. Koneksi dibatalkan.", Toast.LENGTH_LONG).show();
            }
        });
        web.setDownloadListener((fileUrl, ua, disposition, mime, length) -> {
            if (secret.contains(web)) {
                Toast.makeText(this, "Unduhan tidak tersedia di tab samaran.", Toast.LENGTH_LONG).show();
                return;
            }
            if (fileUrl.startsWith("blob:") || fileUrl.startsWith("data:")) {
                String inline = URLUtil.guessFileName("https://kope.invalid/unduhan", disposition, mime);
                new AlertDialog.Builder(this).setTitle("Unduh file ini?").setMessage(inline)
                    .setPositiveButton("Unduh", (d, w) -> saveInline(web, fileUrl, inline, mime))
                    .setNegativeButton("Batal", null).show();
                return;
            }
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
                .setMessage(name + "\n\nDari: " + Uri.parse(fileUrl).getHost() + (name.toLowerCase(Locale.ROOT).endsWith(".apk") ? "\nAPK: pasang hanya dari sumber tepercaya." : ""))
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
        if (!deferred) web.loadUrl(url);
        if (!restoring) {
            seen.put(web, System.currentTimeMillis());
            appear();
            trim();
        }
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
        return n.matches(".*\\.(apks|apkm|xapk|aab|dex|jar|exe|msi|bat|cmd|com|scr|pif|vbs|vbe|js|jse|wsf|hta|ps1|sh|reg|lnk)");
    }

    private void startDownload(String url, String ua, String name, String mime) {
        if (!prefs().getBoolean("store", false) || Build.VERSION.SDK_INT < 29
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            allowStorage(() -> startDownload(url, ua, name, mime));
            return;
        }
        String type = name.toLowerCase(Locale.ROOT).endsWith(".apk") ? "application/vnd.android.package-archive"
            : mime == null || mime.isEmpty() ? "application/octet-stream" : mime;
        DownloadService.connections = engine.mode() == 0 ? 2 : 4;
        DownloadService.add(this, url, name.replaceAll("[\\\\/:*?\"<>|]", "_"), type, ua, current().getUrl() == null || isHome(current().getUrl()) ? "" : current().getUrl());
        Toast.makeText(this, "Unduhan dimulai. Lihat di menu Download.", Toast.LENGTH_SHORT).show();
    }

    private void allowStorage(Runnable go) {
        String[] perms = Build.VERSION.SDK_INT < 29 ? new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE} : new String[0];
        if (prefs().getBoolean("store", false) && granted(perms)) { go.run(); return; }
        ask("Kope Browser", "penyimpanan (folder Download)", perms, ok -> {
            if (ok) {
                prefs().edit().putBoolean("store", true).apply();
                go.run();
            }
        });
    }

    // File buatan halaman (blob:/data:) dibaca oleh halaman itu sendiri, sepotong demi sepotong.
    private void saveInline(WebView web, String link, String name, String mime) {
        if (on("risky") && isRiskyFile(name, mime)) {
            Toast.makeText(this, "Diblokir, jenis file berisiko: " + name, Toast.LENGTH_LONG).show();
            return;
        }
        allowStorage(() -> {
            Toast.makeText(this, "Menyiapkan file...", Toast.LENGTH_SHORT).show();
            web.evaluateJavascript("window.__at=-1;window.__kope=null;fetch(" + JSONObject.quote(link)
                + ").then(r=>r.blob()).then(b=>{window.__kope=b}).catch(e=>{window.__kope=0})", null);
            String type = name.endsWith(".apk") ? "application/vnd.android.package-archive"
                : mime == null || mime.isEmpty() ? "application/octet-stream" : mime;
            readPart(web, new File(getExternalFilesDir(null), "halaman-" + System.currentTimeMillis()), name, type, 0, 0);
        });
    }

    private void readPart(WebView web, File file, String name, String type, int offset, int waits) {
        String script = "(function(i){var b=window.__kope;if(b===null)return 'wait';if(!b)return 'fail';if(i>=b.size)return 'end';"
            + "if(window.__at!==i){window.__at=i;window.__part=null;var f=new FileReader();"
            + "f.onload=function(){window.__part=f.result};f.readAsDataURL(b.slice(i,i+524288));}"
            + "return window.__part||'wait'})(" + offset + ")";
        web.evaluateJavascript(script, value -> {
            String data = value.replace("\"", "");
            if (data.equals("wait") && waits < 500) {
                web.postDelayed(() -> readPart(web, file, name, type, offset, waits + 1), 60);
                return;
            }
            try {
                if (data.equals("end")) {
                    new Thread(() -> {
                        String result = "Tersimpan di folder Download.";
                        try { DownloadService.addFile(this, file, name, type); }
                        catch (Exception e) { result = "Gagal menyimpan: " + e.getMessage(); }
                        String message = result;
                        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
                    }).start();
                    return;
                }
                if (!data.startsWith("data:")) throw new IOException("ditolak halaman");
                try (FileOutputStream out = new FileOutputStream(file, true)) {
                    out.write(Base64.decode(data.substring(data.indexOf(',') + 1), Base64.DEFAULT));
                }
                readPart(web, file, name, type, offset + 524288, 0);
            } catch (Exception e) {
                file.delete();
                Toast.makeText(this, "Unduhan gagal: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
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
        else if (value.contains(" ") || !value.contains(".")) url = search()[0] + "?" + (on("safe") ? search()[1] + "=" + search()[2] + "&" : "") + "q=" + Uri.encode(value);
        else url = "https://" + value;
        if (!url.startsWith("https://")) {
            Toast.makeText(this, "Kope hanya membuka alamat HTTPS.", Toast.LENGTH_LONG).show();
            return;
        }
        failed.remove(current());
        current().loadUrl(url);
    }

    private final HashMap<WebView, Bitmap> thumbs = new HashMap<>();
    private final HashMap<WebView, String> groups = new HashMap<>();
    private final ArrayList<String> recent = new ArrayList<>();
    private TextToSpeech voice;
    private ValueCallback<Boolean> pending;

    private Dialog page(String title, LinearLayout body) {
        Dialog d = new Dialog(this, android.R.style.Theme_Material_NoActionBar);
        LinearLayout all = column(0);
        all.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{0xFF0C1A44, 0xFF11131C, 0xFF24104A}));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(10), dp(6), dp(10), dp(6));
        flat(bar, "11", d::dismiss);
        TextView name = text(title, 20, Color.WHITE);
        name.setPadding(dp(14), 0, 0, 0);
        bar.addView(name);
        all.addView(bar);
        body.setPadding(dp(18), 0, dp(18), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        all.addView(scroll);
        d.setContentView(all);
        d.show();
        Window window = d.getWindow();
        window.setLayout(-1, -1);
        window.setBackgroundDrawable(new ColorDrawable(Color.rgb(17, 19, 27)));
        immersive(window);
        all.setPadding(cut[0], 0, cut[2], 0);
        slideIn(all, 48, 0);
        return d;
    }

    private EditText searchBox(LinearLayout body, String hint, Runnable[] draw) {
        EditText find = field(hint);
        find.setBackground(round(Color.rgb(44, 48, 62), 24));
        find.setPadding(dp(20), 0, dp(20), 0);
        find.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        find.setOnEditorActionListener((v, a, e) -> { draw[0].run(); return true; });
        body.addView(find, -1, dp(44));
        return find;
    }

    private Bitmap shot(WebView web) {
        if (web.getWidth() < 4 || web.getHeight() < 4 || isHome(web.getUrl())) return null;
        Bitmap image = Bitmap.createBitmap(web.getWidth() / 4, web.getHeight() / 4, Bitmap.Config.RGB_565);
        Canvas canvas = new Canvas(image);
        canvas.scale(0.25f, 0.25f);
        canvas.translate(-web.getScrollX(), -web.getScrollY());
        web.draw(canvas);
        return image;
    }

    private void showTabs() {
        thumbs.put(current(), shot(current()));
        LinearLayout body = column(0);
        Dialog d = page(tabs.size() + " tab terbuka", body);
        Runnable[] draw = new Runnable[1];
        EditText find = searchBox(body, "Telusuri tab Anda", draw);
        card(body, "01", "Tab baru", null, () -> { d.dismiss(); addTab(HOME); });
        String resting = prefs().getString("idle", "");
        if (!resting.isEmpty()) card(body, "04", "(" + resting.split("\n").length + ") tab tidak aktif\nTab yang jarang digunakan",
            null, () -> { d.dismiss(); showList("idle", "Tab tidak aktif"); });
        LinearLayout grid = column(0);
        body.addView(grid);
        draw[0] = () -> {
            grid.removeAllViews();
            String query = find.getText().toString().toLowerCase(Locale.ROOT);
            ArrayList<WebView> order = new ArrayList<>(tabs);
            Collections.sort(order, (a, b) -> String.valueOf(groups.get(a)).compareTo(String.valueOf(groups.get(b))));
            LinearLayout line = null;
            int n = 0;
            for (WebView web : order) {
                String title = titleOf(web);
                if (groups.containsKey(web)) title = "[" + groups.get(web) + "] " + title;
                if (!title.toLowerCase(Locale.ROOT).contains(query)) continue;
                if (n++ % 3 == 0) { line = new LinearLayout(this); grid.addView(line); }
                LinearLayout cell = column(dp(6));
                boolean active = web == current();
                cell.setBackground(round(active ? Color.rgb(170, 195, 255) : Color.rgb(48, 52, 64), 20));
                LinearLayout top = new LinearLayout(this);
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView name = text(title, 13, active ? Color.rgb(10, 30, 80) : Color.WHITE);
                name.setSingleLine(true);
                name.setPadding(dp(8), 0, 0, 0);
                top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
                action(top, "×", () -> {
                    switchTab(tabs.indexOf(web));
                    closeCurrentTab();
                    draw[0].run();
                });
                cell.addView(top);
                ImageView preview = thumbs.get(web) == null ? icon("home_bg.jpg", 0) : new ImageView(this);
                if (thumbs.get(web) != null) preview.setImageBitmap(thumbs.get(web));
                preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                cell.addView(preview, -1, dp(130));
                cell.setOnClickListener(v -> { d.dismiss(); switchTab(tabs.indexOf(web)); });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
                p.setMargins(dp(6), dp(6), dp(6), dp(6));
                line.addView(cell, p);
                press(cell);
                slideIn(cell, 0, 24);
            }
            while (n++ % 3 != 0) line.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        };
        draw[0].run();
    }

    private void showList(String key, String heading) {
        LinearLayout body = column(0);
        Dialog d = page(heading, body);
        Runnable[] draw = new Runnable[1];
        EditText find = searchBox(body, "Cari", draw);
        if (key.equals("history")) card(body, "17", "Hapus data penjelajahan...", null, () -> { d.dismiss(); clearData(); });
        LinearLayout list = column(0);
        body.addView(list);
        draw[0] = () -> {
            list.removeAllViews();
            String query = find.getText().toString().toLowerCase(Locale.ROOT);
            String day = "";
            int shown = 0;
            for (String line : prefs().getString(key, "").split("\n")) {
                String[] p = line.split("\t", 3);
                String url = p.length > 1 ? p[1] : p[0];
                String title = p.length > 2 && !p[2].isEmpty() ? p[2] : url;
                String host = Uri.parse(url).getHost();
                if (host == null || !(title + url).toLowerCase(Locale.ROOT).contains(query)) continue;
                String date = p.length > 1 ? new SimpleDateFormat("EEEE, d MMM yyyy", new Locale("id")).format(Long.parseLong(p[0])) : "Sebelumnya";
                if (!date.equals(day)) head(list, day = date);
                LinearLayout row = card(list, "04", title + "\n" + host, null, () -> {
                    d.dismiss();
                    if (key.equals("idle")) {
                        prefs().edit().putString(key, prefs().getString(key, "").replace(line + "\n", "")).apply();
                        addTab(url);
                    } else current().loadUrl(url);
                });
                row.removeViewAt(0);
                TextView letter = text(host.replaceFirst("^www\\.", "").substring(0, 1).toUpperCase(Locale.ROOT), 16, Color.WHITE);
                letter.setGravity(Gravity.CENTER);
                letter.setBackground(round(Color.rgb(80, 86, 104), 18));
                row.addView(letter, 0, new LinearLayout.LayoutParams(dp(36), dp(36)));
                row.removeViewAt(row.getChildCount() - 1);
                action(row, "×", () -> {
                    prefs().edit().putString(key, prefs().getString(key, "").replace(line + "\n", "")).apply();
                    draw[0].run();
                });
                if (++shown == 200) break;
            }
            if (shown == 0) list.addView(text("Belum ada data.", 14, Color.GRAY));
        };
        draw[0].run();
    }

    private void showRecent() {
        LinearLayout body = column(0);
        Dialog d = page("Tab terbaru", body);
        if (recent.isEmpty()) body.addView(text("Belum ada tab yang ditutup.", 14, Color.GRAY));
        for (String url : recent) card(body, "04", url, null, () -> { d.dismiss(); addTab(url); });
    }

    private void groupTab() {
        WebView web = current();
        EditText name = field("Nama grup");
        new AlertDialog.Builder(this).setTitle("Tambahkan tab ke grup").setView(name)
            .setPositiveButton("Simpan", (x, w) -> {
                String value = name.getText().toString().trim();
                if (value.isEmpty()) groups.remove(web); else groups.put(web, value);
                showTabs();
            }).setNegativeButton("Batal", null).show();
    }

    private void siteControls() {
        String link = current().getUrl();
        if (link == null || isHome(link)) return;
        String host = Uri.parse(link).getHost();
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout list = column(dp(12));
        list.setBackground(round(Color.rgb(17, 19, 27), 22));
        TextView title = text(host, 17, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        list.addView(title, -1, -2);
        boolean safe = link.startsWith("https://") && !link.equals(failed.get(current()));
        card(list, "18", safe ? "Koneksi aman" : "Koneksi tidak aman", null, null);
        card(list, "17", "Cookie dan data situs", "Hapus", () -> {
            String cookies = CookieManager.getInstance().getCookie(link);
            if (cookies != null) for (String c : cookies.split(";")) {
                String gone = c.split("=")[0].trim() + "=; Max-Age=0; Path=/";
                CookieManager.getInstance().setCookie(link, gone);
                CookieManager.getInstance().setCookie(link, gone + "; Domain=." + host.replaceFirst("^www\\.", ""));
            }
            WebStorage.getInstance().deleteOrigin("https://" + host);
            d.dismiss();
            current().reload();
        });
        card(list, "03", "Izin\nKamera, mikrofon, lokasi: selalu ditanyakan", null, null);
        card(list, "04", "Buka histori", null, () -> { d.dismiss(); showList("history", "Histori"); });
        card(list, "13", "Tentang halaman ini", null, () -> {
            d.dismiss();
            current().loadUrl(search()[0] + "?q=" + Uri.encode("tentang " + host));
        });
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        d.setContentView(scroll);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        d.getWindow().setGravity(Gravity.TOP);
        d.show();
        immersive(d.getWindow());
        slideIn(scroll, 0, -60);
        d.getWindow().setLayout(dp(480), -2);
    }

    private void secretTab() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            Toast.makeText(this, "Perbarui Android System WebView untuk memakai tab samaran.", Toast.LENGTH_LONG).show();
            return;
        }
        curtain("Tab samaran", () -> {
            nextSecret = true;
            addTab(HOME);
        });
    }

    // Saat tab samaran terakhir ditutup, hapus cookie, data situs, dan cache-nya.
    private void dropSecret(WebView old) {
        if (!secret.remove(old) || !secret.isEmpty()) return;
        old.clearCache(true);
        Profile profile = ProfileStore.getInstance().getProfile(SECRET);
        if (profile == null) return;
        profile.getCookieManager().removeAllCookies(null);
        profile.getWebStorage().deleteAllData();
        profile.getGeolocationPermissions().clearAll();
    }

    private void makeDefault() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager roles = (RoleManager) getSystemService(ROLE_SERVICE);
                if (roles.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                    Toast.makeText(this, "Sudah menjadi browser default.", Toast.LENGTH_SHORT).show();
                    return;
                }
                startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_BROWSER), 9);
            } else startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        } catch (Exception e) {
            Toast.makeText(this, "Atur lewat Setelan Android, Aplikasi default.", Toast.LENGTH_LONG).show();
        }
    }

    private void openIntent(Intent intent) {
        Uri data = intent == null ? null : intent.getData();
        if (data != null && data.getScheme() != null && data.getScheme().toLowerCase(Locale.ROOT).startsWith("http"))
            addTab(data.toString().replaceFirst("(?i)^http:", "https:"));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        openIntent(intent);
    }

    private void shortcut() {
        WebView web = current();
        String link = web.getUrl();
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(this, "Butuh Android 8 ke atas.", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText name = field("Nama pintasan");
        name.setText(web.getTitle());
        new AlertDialog.Builder(this).setTitle("Instal pintasan ke layar depan").setView(name)
            .setPositiveButton("Tambahkan", (x, w) -> {
                Bitmap logo = web.getFavicon();
                Icon image = logo != null ? Icon.createWithBitmap(Bitmap.createScaledBitmap(logo, 192, 192, true))
                    : Icon.createWithResource(this, R.mipmap.ic_launcher);
                String label = name.getText().toString().trim();
                ((ShortcutManager) getSystemService(SHORTCUT_SERVICE)).requestPinShortcut(
                    new ShortcutInfo.Builder(this, link).setShortLabel(label.isEmpty() ? "Situs" : label).setIcon(image)
                        .setIntent(new Intent(Intent.ACTION_VIEW, Uri.parse(link), this, MainActivity.class)).build(), null);
            }).setNegativeButton("Batal", null).show();
    }

    private boolean granted(String[] perms) {
        for (String p : perms)
            if (!p.endsWith("FINE_LOCATION") && checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    private void ask(String host, String what, String[] perms, ValueCallback<Boolean> done) {
        new AlertDialog.Builder(this).setTitle("Izinkan " + host + " memakai " + what + "?")
            .setPositiveButton("Izinkan", (x, w) -> {
                if (granted(perms)) done.onReceiveValue(true);
                else {
                    if (pending != null) pending.onReceiveValue(false);
                    pending = done;
                    requestPermissions(perms, 7);
                }
            })
            .setNegativeButton("Blokir", (x, w) -> done.onReceiveValue(false))
            .setOnCancelListener(x -> done.onReceiveValue(false)).show();
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == 7 && pending != null) {
            pending.onReceiveValue(perms.length > 0 && granted(perms));
            pending = null;
        }
    }

    private void pageText(ValueCallback<String> done) {
        current().evaluateJavascript("(document.querySelector('article')||document.querySelector('main')||document.body).innerText", value -> {
            try { done.onReceiveValue(new JSONArray("[" + value + "]").getString(0)); } catch (Exception ignored) {}
        });
    }

    private void reader() {
        String title = current().getTitle();
        pageText(content -> {
            LinearLayout body = column(0);
            page("Mode Baca", body);
            body.addView(text(title, 24, Color.WHITE));
            TextView article = text(content, 18, Color.rgb(225, 230, 240));
            article.setLineSpacing(0, 1.35f);
            article.setTextIsSelectable(true);
            body.addView(article);
        });
    }

    private void listen() {
        if (voice != null) {
            voice.shutdown();
            voice = null;
            Toast.makeText(this, "Pembacaan dihentikan.", Toast.LENGTH_SHORT).show();
            return;
        }
        pageText(content -> voice = new TextToSpeech(this, state -> {
            if (state != TextToSpeech.SUCCESS || voice == null) return;
            voice.setLanguage(new Locale("id", "ID"));
            for (int i = 0; i < content.length() && i < 40000; i += 3000)
                voice.speak(content.substring(i, Math.min(content.length(), i + 3000)), TextToSpeech.QUEUE_ADD, null, "k" + i);
        }));
    }

    private void switchTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        thumbs.put(current(), shot(current()));
        current().setVisibility(View.GONE);
        activeTab = index;
        wake();
        seen.put(current(), System.currentTimeMillis());
        current().setVisibility(View.VISIBLE);
        if (!restoring) trim();
        if (!restoring) appear();
        address.setText(shown(current().getUrl()));
        updateStatus(current(), current().getUrl()); renderTabs(); layoutNotch();
    }

    private void closeCurrentTab() {
        if (tabs.size() == 1 && secret.contains(current())) {
            addTab(HOME);
            switchTab(0);
        }
        if (tabs.size() <= 1) {
            current().loadUrl(HOME);
            return;
        }
        WebView old = current();
        if (old.getUrl() != null && !isHome(old.getUrl()) && !secret.contains(old)) recent.add(0, old.getUrl());
        thumbs.remove(old);
        groups.remove(old);
        root.removeView(old);
        failed.remove(old);
        offline.remove(old);
        sleeping.remove(old);
        seen.remove(old);
        dropSecret(old);
        old.destroy();
        tabs.remove(activeTab);
        activeTab = Math.max(0, activeTab - 1);
        wake();
        seen.put(current(), System.currentTimeMillis());
        current().setVisibility(View.VISIBLE);
        if (!restoring) trim();
        address.setText(shown(current().getUrl()));
        updateStatus(current(), current().getUrl()); renderTabs(); layoutNotch();
    }

    private String entry(String url) {
        String title = current().getTitle();
        return System.currentTimeMillis() + "\t" + url + "\t" + (title == null ? "" : title.replaceAll("\\s+", " ")) + "\n";
    }

    private void saveBookmark() {
        String url = current().getUrl();
        if (url == null || !url.startsWith("https://")) return;
        String old = prefs().getString("bookmarks", "");
        if (!Arrays.asList(old.split("[\t\n]")).contains(url)) prefs().edit().putString("bookmarks", entry(url) + old).apply();
        Toast.makeText(this, "Bookmark disimpan.", Toast.LENGTH_SHORT).show();
    }

    private void saveHistory(String url) {
        if (url == null || !url.startsWith("https://")) return;
        String all = entry(url) + prefs().getString("history", "");
        if (all.length() > 120000) all = all.substring(0, all.lastIndexOf('\n', 120000) + 1);
        prefs().edit().putString("history", all).apply();
    }

    @Override protected void onResume() {
        super.onResume();
        warm();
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
    private boolean on(String k) { return k.equals("desktop") || prefs().getBoolean(k, !(k.equals("cookie3") || k.equals("dark"))); }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private void flat(LinearLayout parent, String label, Runnable action) {
        View t;
        if (label.matches("\\d\\d")) t = icon(label, 7);
        else { TextView tv = text(label, 18, Color.WHITE); tv.setGravity(Gravity.CENTER); t = tv; }
        t.setOnClickListener(v -> {
            if (label.equals("09")) v.animate().rotationBy(360f).setDuration(500).start();
            action.run();
        });
        press(t);
        parent.addView(t, new LinearLayout.LayoutParams(dp(40), dp(36)));
    }

    private void toggleBar() {
        if (chrome.getVisibility() == View.GONE) {
            chrome.setVisibility(View.VISIBLE);
            slideIn(chrome, 0, -40);
        } else chrome.animate().alpha(0f).translationY(-chrome.getHeight()).setDuration(200)
            .withEndAction(() -> chrome.setVisibility(View.GONE)).start();
    }

    private void slideIn(View view, int x, int y) {
        view.setAlpha(0f);
        view.setTranslationX(dp(x));
        view.setTranslationY(dp(y));
        view.animate().alpha(1f).translationX(0f).translationY(0f).setDuration(260)
            .setInterpolator(new DecelerateInterpolator()).start();
    }

    // Efek tombol mengecil saat ditekan.
    private void press(View view) {
        view.setOnTouchListener((v, e) -> {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN)
                v.animate().scaleX(0.88f).scaleY(0.88f).alpha(0.7f).setDuration(90)
                    .setInterpolator(new DecelerateInterpolator()).start();
            else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL)
                v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(240)
                    .setInterpolator(new OvershootInterpolator(3f)).start();
            return false;
        });
    }

    private void layoutNotch() {
        if (chrome == null || findRow == null) return;
        boolean pad = !on("edge") && !tabs.isEmpty() && !isHome(current().getUrl());
        root.setPadding(pad ? cut[0] : 0, cut[1], pad ? cut[2] : 0, cut[3]);
        chrome.setPadding(pad ? 0 : cut[0], 0, pad ? 0 : cut[2], 0);
        findRow.setPadding(pad ? 0 : cut[0], 0, pad ? 0 : cut[2], 0);
    }

    private void renderTabs() {
        if (strip == null || restoring) return;
        strip.removeAllViews();
        TextView first = text("Beranda", 12, Color.WHITE);
        first.setBackground(round(Color.rgb(30, 90, 200), 10));
        first.setPadding(dp(14), 0, dp(14), 0);
        first.setOnClickListener(v -> {
            for (int i = 0; i < tabs.size(); i++) {
                WebView w = tabs.get(i);
                String link = sleeping.containsKey(w) ? sleeping.get(w)[0] : w.getUrl();
                if (!secret.contains(w) && isHome(link)) { switchTab(i); return; }
            }
            addTab(HOME);
        });
        press(first);
        strip.addView(first, new LinearLayout.LayoutParams(-2, dp(36)));
        for (int i = 0; i < tabs.size(); i++) {
            final int n = i;
            WebView w = tabs.get(i);
            String title = titleOf(w);
            LinearLayout chip = new LinearLayout(this);
            chip.setBackground(round(w == current() ? Color.rgb(22, 60, 130) : Color.rgb(12, 20, 40), 10));
            TextView name = text(secret.contains(w) ? "Samaran" : title.length() > 18 ? title.substring(0, 18) + "…" : title, 12, Color.WHITE);
            name.setGravity(Gravity.CENTER_VERTICAL);
            name.setPadding(dp(12), 0, 0, 0);
            name.setOnClickListener(v -> switchTab(n));
            chip.addView(name, new LinearLayout.LayoutParams(-2, dp(36)));
            flat(chip, "×", () -> { switchTab(n); closeCurrentTab(); });
            strip.addView(chip);
        }
        flat(strip, "01", () -> addTab(HOME));
        engine.tabs(tabs);
        syncHome();
        saveTabs();
        if (!tabs.isEmpty()) spinner.setVisibility(current().getProgress() > 0 && current().getProgress() < 100 ? View.VISIBLE : View.GONE);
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
                else prefs().edit().putFloat("gx", v.getX()).putFloat("gy", v.getY()).apply();
            }
            return true;
        });
        frame.post(() -> {
            fab.setX(Math.min(prefs().getFloat("gx", frame.getWidth() - dp(64)), frame.getWidth() - dp(46)));
            fab.setY(Math.min(prefs().getFloat("gy", frame.getHeight() / 2f), frame.getHeight() - dp(46)));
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

    private ImageView icon(String name, int pad) {
        ImageView view = new ImageView(this);
        try (InputStream in = AppFiles.asset(this, name.contains(".") ? name : name + ".png")) {
            view.setImageBitmap(BitmapFactory.decodeStream(in));
        } catch (Exception ignored) {}
        view.setPadding(dp(pad), dp(pad), dp(pad), dp(pad));
        return view;
    }

    private void showMenu() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(round(Color.rgb(43, 47, 58), 24));
        list.setPadding(dp(8), dp(10), dp(8), dp(10));
        LinearLayout quick = new LinearLayout(this);
        String[] icons = {"11", "12", "06", "05", "09"};
        int[] ids = {14, 15, 2, 5, 10};
        for (int i = 0; i < icons.length; i++) {
            final int id = ids[i];
            ImageView button = icon(icons[i], 11);
            button.setBackground(round(Color.rgb(26, 30, 40), 24));
            button.setOnClickListener(v -> { d.dismiss(); menuAction(id); });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(46), dp(46));
            p.setMargins(dp(5), 0, dp(5), dp(6));
            quick.addView(button, p);
        }
        list.addView(quick);
        String[] items = {"01|Tab baru|0", "02|Tab samaran baru|23", "15|Tambahkan tab ke grup|16", "20|Tab terbuka|1", "",
            "04|Histori|4", "17|Hapus data penjelajahan|13", "18|Kontrol situs|18", "",
            "05|Download|5", "07|Bookmark|3", "04|Tab terbaru|17", "", "13|Zoom|19", "",
            "08|Bagikan|8", "13|Cari di halaman|7", "20|Terjemahkan|6", "20|Dengarkan halaman ini|20", "20|Tampilkan Mode Baca|21",
            "10|Instal dan buat pintasan|22", "20|Cetak / PDF|9", "16|Sembunyikan / tampilkan bar|11", "", "03|Pengaturan|12"};
        for (String item : items) {
            if (item.isEmpty()) {
                View line = new View(this);
                line.setBackgroundColor(Color.rgb(75, 80, 94));
                list.addView(line, new LinearLayout.LayoutParams(-1, dp(1)));
                continue;
            }
            String[] part = item.split("\\|");
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(icon(part[0], 0), new LinearLayout.LayoutParams(dp(24), dp(24)));
            TextView label = text(part[1], 15, Color.WHITE);
            label.setPadding(dp(16), dp(10), 0, dp(10));
            row.addView(label);
            row.setPadding(dp(12), 0, dp(12), 0);
            row.setOnClickListener(v -> { d.dismiss(); menuAction(Integer.parseInt(part[2])); });
            press(row);
            list.addView(row, new LinearLayout.LayoutParams(dp(280), -2));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        d.setContentView(scroll);
        d.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        d.getWindow().setGravity(Gravity.END | Gravity.TOP);
        d.show();
        immersive(d.getWindow());
        slideIn(scroll, 0, -28);
    }

    private static String mb(long bytes) { return String.format(Locale.US, "%.1f MB", bytes / 1048576.0); }

    private String describe(DownloadService.Task t) {
        long got = t.got();
        if (t.state == DownloadService.DONE) return "Selesai, " + mb(t.total) + ". Ketuk untuk buka atau pasang";
        if (t.state == DownloadService.PAUSED) return "Dijeda, " + mb(got);
        if (t.state == DownloadService.FAILED) return "Gagal: " + t.error;
        if (t.done == null) return "Menghubungkan...";
        return mb(got) + (t.total > 0 ? " / " + mb(t.total) : "") + ", " + mb(t.speed) + "/s, " + t.done.length + " koneksi"
            + (t.speed > 0 && t.total > 0 ? ", " + (t.total - got) / t.speed + " dtk lagi" : "")
            + (t.ranges ? "" : " (server tidak mendukung lanjutkan)");
    }

    private void action(LinearLayout row, String label, Runnable run) {
        TextView button = text(label, 14, Color.rgb(122, 184, 255));
        button.setPadding(dp(12), dp(10), dp(12), dp(10));
        button.setOnClickListener(v -> run.run());
        press(button);
        row.addView(button);
    }

    private void showDownloads() {
        DownloadService.load(this);
        LinearLayout list = column(0);
        Dialog d = page("Download", list);
        HashMap<Long, TextView> labels = new HashMap<>();
        HashMap<Long, ProgressBar> bars = new HashMap<>();
        String[] drawn = {null};
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (!d.isShowing()) return;
            handler.removeCallbacks(tick[0]);
            StringBuilder key = new StringBuilder();
            for (DownloadService.Task t : DownloadService.TASKS) key.append(t.id).append(':').append(t.state).append(' ');
            // Susun ulang hanya saat status berubah agar tombol tidak meleset.
            if (!key.toString().equals(drawn[0])) {
                drawn[0] = key.toString();
                list.removeAllViews();
                                if (DownloadService.TASKS.isEmpty()) list.addView(text("Belum ada unduhan.", 14, Color.GRAY));
                for (DownloadService.Task t : DownloadService.TASKS) {
                    Runnable open = null;
                    if (t.state == DownloadService.DONE) open = () -> openDownload(t);
                    LinearLayout row = card(list, "05", t.name, null, open);
                    labels.put(t.id, (TextView) row.getChildAt(1));
                    if (t.state != DownloadService.DONE) control(row, t.state == DownloadService.RUNNING ? R.drawable.ic_pause : R.drawable.ic_play,
                        t.state == DownloadService.RUNNING ? "Jeda" : "Lanjutkan", () -> {
                        if (t.state == DownloadService.RUNNING) DownloadService.pause(t);
                        else DownloadService.resume(this, t);
                        tick[0].run();
                    });
                    control(row, t.state == DownloadService.DONE ? R.drawable.ic_trash : R.drawable.ic_close,
                        t.state == DownloadService.DONE ? "Hapus" : "Batalkan", () ->
                        new AlertDialog.Builder(this).setTitle("Hapus unduhan ini?").setMessage(t.name)
                            .setPositiveButton("Ya", (x, w) -> { DownloadService.remove(t); tick[0].run(); })
                            .setNegativeButton("Tidak", null).show());
                    ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                    bar.setMax(1000);
                    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Color.rgb(0, 190, 240)));
                    list.addView(bar);
                    bars.put(t.id, bar);
                }
            }
            for (DownloadService.Task t : DownloadService.TASKS) {
                TextView label = labels.get(t.id);
                if (label == null) continue;
                label.setText(t.name + "\n" + describe(t));
                bars.get(t.id).setProgress(t.state == DownloadService.DONE ? 1000 : t.total > 0 ? (int) (t.got() * 1000 / t.total) : 0);
            }
            handler.postDelayed(tick[0], 1000);
        };
        tick[0].run();
    }

    private void openDownload(DownloadService.Task t) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(t.uri), t.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (Exception e) {
            Toast.makeText(this, "File tidak bisa dibuka.", Toast.LENGTH_SHORT).show();
        }
    }

    private void menuAction(int id) {
        WebView web = current();
        String link = web.getUrl();
        if ((id == 2 || id == 6 || id == 8 || id >= 18 && id < 23 && id != 19 && !(id == 20 && voice != null)) && (link == null || isHome(link) || !link.startsWith("https://"))) {
            Toast.makeText(this, "Buka halaman web dulu.", Toast.LENGTH_SHORT).show();
            return;
        }
        switch (id) {
            case 0: addTab(HOME); break;
            case 1: showTabs(); break;
            case 2: saveBookmark(); break;
            case 3: showList("bookmarks", "Bookmark"); break;
            case 4: showList("history", "Histori"); break;
            case 5: showDownloads(); break;
            case 16: groupTab(); break;
            case 17: showRecent(); break;
            case 18: siteControls(); break;
            case 19: command("zoom/" + (prefs().getInt("zoom", 100) >= 150 ? 80 : prefs().getInt("zoom", 100) >= 125 ? 150 : prefs().getInt("zoom", 100) >= 100 ? 125 : 100)); break;
            case 20: listen(); break;
            case 21: reader(); break;
            case 22: shortcut(); break;
            case 23: secretTab(); break;
            case 13: clearData(); break;
            case 14: web.goBack(); break;
            case 15: web.goForward(); break;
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
            case 12: showSettings(); break;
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

    private void command(String c) {
        if (c.startsWith("t/")) prefs().edit().putBoolean(c.substring(2), !on(c.substring(2))).apply();
        else if (c.startsWith("mode/")) engine.setMode(Integer.parseInt(c.substring(5)));
        else if (c.equals("reset")) engine.reset();
        else {
            String[] p = c.split("/");
            prefs().edit().putInt(p[0], Integer.parseInt(p[1])).apply();
            styleFab();
        }
        for (WebView w : tabs) apply(w);
        engine.tabs(tabs);
        syncHome();
        layoutNotch();
        if (!isHome(current().getUrl())) current().reload();
        warm();
    }

    // Ultra Turbo Max: cari alamat IP pintasan lebih awal agar tersimpan di cache DNS Android.
    private void warm() {
        if (engine.mode() != 2) return;
        new Thread(() -> {
            for (String[] site : SITES) try { InetAddress.getByName(site[1]); } catch (Exception ignored) {}
        }).start();
    }

    private String[] search() {
        String[][] all = {{"https://www.google.com/search", "safe", "active"}, {"https://www.bing.com/search", "adlt", "strict"},
            {"https://duckduckgo.com/", "kp", "1"}};
        return all[prefs().getInt("search", 0) % 3];
    }

    private void syncHome() {
        if (home == null || tabs.isEmpty()) return;
        WebView web = current();
        boolean lost = offline.contains(web);
        boolean show = !lost && (web.getUrl() == null || isHome(web.getUrl()));
        game.setVisibility(lost ? View.VISIBLE : View.GONE);
        address.setHint(secret.contains(web) ? "Tab samaran: riwayat tidak disimpan" : "Cari atau ketik alamat web");
        home.setVisibility(show ? View.VISIBLE : View.GONE);
        web.setVisibility(show || lost ? View.GONE : View.VISIBLE);
        web.onResume();
    }

    private LinearLayout column(int pad) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        return box;
    }

    // Beranda animasi (HomeSceneView) dengan kolom ketik tepat di atas kolom cari pada gambar.
    private View buildHome() {
        FrameLayout box = new FrameLayout(this);
        HomeSceneView scene = new HomeSceneView(this, new HomeSceneView.Actions() {
            @Override public void buka(String url) { current().loadUrl(url); }
            @Override public void suara() {
                try {
                    startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), 21);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Pencarian suara tidak tersedia di HP ini.", Toast.LENGTH_SHORT).show();
                }
            }
        });
        box.addView(scene, new FrameLayout.LayoutParams(-1, -1));
        EditText query = field("Telusuri web...");
        query.setBackground(null);
        query.setPadding(0, 0, 0, 0);
        query.setHintTextColor(Color.rgb(210, 225, 255));
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        query.setOnEditorActionListener((v, action, event) -> {
            address.setText(query.getText().toString());
            navigateFromAddress();
            query.setText("");
            return true;
        });
        box.addView(query, new FrameLayout.LayoutParams(1, 1));
        scene.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            float s = Math.min((r - l) / HomeSceneView.W, (b - t) / HomeSceneView.H);
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) query.getLayoutParams();
            p.width = (int) (590 * s);
            p.height = (int) (60 * s);
            p.leftMargin = (int) ((r - l - HomeSceneView.W * s) / 2 + 588 * s);
            p.topMargin = (int) ((b - t - HomeSceneView.H * s) / 2 + 417 * s);
            query.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24 * s);
            query.post(() -> query.setLayoutParams(p));
        });
        return box;
    }

    private LinearLayout card(LinearLayout list, String icon, String title, String value, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(9), dp(14), dp(9));
        row.setBackground(round(Color.rgb(29, 34, 50), 14));
        int[] tints = {0xFFFFF3C4, 0xFFDDE1FF, 0xFFD3F5E4, 0xFFFFE0E6, 0xFFD6EEFF};
        ImageView image = icon(icon, 5);
        image.setBackground(round(tints[Integer.parseInt(icon) % 5], 9));
        row.addView(image, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView name = text(title, 15, Color.WHITE);
        name.setPadding(dp(14), 0, dp(8), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (value != null) row.addView(text(value, 13, Color.rgb(122, 170, 255)));
        if (action != null) {
            row.setOnClickListener(v -> action.run());
            press(row);
            row.addView(text("  ›", 22, Color.rgb(150, 175, 255)));
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(3), 0, dp(3));
        list.addView(row, p);
        return row;
    }

    private void head(LinearLayout list, String title) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPadding(0, dp(14), 0, dp(6));
        View mark = new View(this);
        mark.setBackground(round(Color.rgb(90, 140, 255), 2));
        line.addView(mark, dp(3), dp(16));
        TextView label = text(title, 14, Color.rgb(122, 160, 255));
        label.setPadding(dp(8), 0, 0, 0);
        line.addView(label);
        list.addView(line);
    }

    private void cycle(LinearLayout list, String icon, String title, String key, int def, int[] values, Runnable[] draw) {
        int now = prefs().getInt(key, def);
        int at = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == now) at = i;
        int next = values[(at + 1) % values.length];
        card(list, icon, title, now + "%", () -> { command(key + "/" + next); draw[0].run(); });
    }

    private void showSettings() {
        LinearLayout list = column(0);
        Dialog d = page("Pengaturan", list);
        Runnable[] draw = new Runnable[1];
        draw[0] = () -> {
            list.removeAllViews();
                        head(list, "Akun");
            card(list, "07", "Akun Google", "Masuk lewat web", () -> { d.dismiss(); current().loadUrl("https://myaccount.google.com"); });
            card(list, "10", "Jadikan browser default", "Pilih", this::makeDefault);
            head(list, "Mesin telusur");
            String[] names = {"Google", "Bing", "DuckDuckGo"};
            for (int i = 0; i < 3; i++) {
                final int n = i;
                card(list, "13", names[i], prefs().getInt("search", 0) == i ? "Dipakai" : "", () -> { command("search/" + n); draw[0].run(); });
            }
            head(list, "Privasi, keamanan, dan situs");
            String[][] switches = {{"18", "Blokir iklan pihak ketiga", "ads"}, {"13", "SafeSearch", "safe"}, {"18", "Blokir file berbahaya", "risky"},
                {"18", "Cookie pihak ketiga", "cookie3"}, {"03", "JavaScript", "js"}, {"19", "Mode gelap situs", "dark"},
                {"16", "Isi situs sampai area notch", "edge"}};
            for (String[] item : switches) {
                Switch toggle = new Switch(this);
                toggle.setChecked(on(item[2]));
                toggle.setClickable(false);
                LinearLayout row = card(list, item[0], item[1], null, () -> { command("t/" + item[2]); draw[0].run(); });
                row.removeViewAt(row.getChildCount() - 1);
                row.addView(toggle);
            }
            card(list, "17", "Hapus data penjelajahan", null, this::clearData);
            card(list, "18", "DNS aman (DNS Pribadi: dns.google)", null,
                () -> startActivity(new Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)));
            head(list, "Tampilan dan aksesibilitas");
            cycle(list, "20", "Latar tombol menu", "alpha", 60, new int[]{0, 30, 60, 100}, draw);
            cycle(list, "13", "Ukuran teks", "zoom", 100, new int[]{80, 100, 125, 150}, draw);
            head(list, "Download, notifikasi, bahasa");
            card(list, "05", "Download", null, this::showDownloads);
            card(list, "03", "Notifikasi dan izin", null, () -> startActivity(new Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
            card(list, "20", "Bahasa perangkat", null, () -> startActivity(new Intent(android.provider.Settings.ACTION_LOCALE_SETTINGS)));
            head(list, "Mesin koneksi");
            String[] modes = {"Standard\nCepat dan stabil; tab tersembunyi dijeda", "Turbo Max\nTab tersembunyi tetap aktif",
                "Ultra Turbo Max\nTurbo Max, DNS pintasan disiapkan lebih awal"};
            for (int i = 0; i < 3; i++) {
                final int n = i;
                card(list, "09", modes[i], engine.mode() == i ? "Aktif" : "", () -> { command("mode/" + n); draw[0].run(); });
            }
            for (String[] stat : engine.stats()) card(list, "04", stat[0], stat[1], null);
            card(list, "09", "Ukur latensi sekarang", null, () -> engine.ping(() -> draw[0].run()));
            card(list, "17", "Reset mesin koneksi", null, () -> { command("reset"); draw[0].run(); });
            head(list, "Tentang");
            card(list, "10", "Kope Browser", null, null);
            card(list, "03", "Versi aplikasi", BuildConfig.VERSION_NAME, null);
            card(list, "07", "Developer", "Kope Digital Technology", null);
            card(list, "04", "Android di HP ini", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")", null);
        };
        draw[0].run();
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
        if (request == 21) {
            ArrayList<String> heard = result == RESULT_OK && data != null
                ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            if (heard != null && !heard.isEmpty()) {
                address.setText(heard.get(0));
                navigateFromAddress();
            }
            return;
        }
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

    private String titleOf(WebView web) {
        String[] saved = sleeping.get(web);
        if (saved != null) return saved[1].isEmpty() ? "Tab baru" : saved[1];
        return web.getTitle() == null || web.getTitle().isEmpty() || isHome(web.getUrl()) ? "Tab baru" : web.getTitle();
    }

    // Tab pulihan baru dimuat saat dibuka, agar aplikasi cepat tampil.
    private void wake() {
        String[] saved = sleeping.remove(current());
        if (saved != null) current().loadUrl(saved[0]);
    }

    private void saveTabs() {
        if (restoring || tabs.isEmpty()) return;
        StringBuilder all = new StringBuilder();
        int index = 0, at = 0;
        for (WebView web : tabs) {
            if (secret.contains(web)) continue;
            String[] saved = sleeping.get(web);
            String url = saved != null ? saved[0] : web.getUrl() == null ? HOME : web.getUrl();
            if (web == current()) at = index;
            all.append(url).append('\t').append(titleOf(web).replaceAll("\\s+", " ")).append('\t')
                .append(groups.containsKey(web) ? groups.get(web).replaceAll("\\s+", " ") : "").append('\n');
            index++;
        }
        prefs().edit().putString("tabs", all.toString()).putInt("at", at).apply();
    }

    private void restoreTabs() {
        String all = prefs().getString("tabs", "");
        int at = prefs().getInt("at", 0);
        restoring = true;
        for (String line : all.split("\n")) {
            String[] p = line.split("\t", -1);
            if (p.length < 3 || !(p[0].startsWith("https://") || isHome(p[0]))) continue;
            deferred = true;
            addTab(p[0]);
            deferred = false;
            WebView web = tabs.get(tabs.size() - 1);
            sleeping.put(web, new String[]{p[0], p[1]});
            if (!p[2].isEmpty()) groups.put(web, p[2]);
        }
        restoring = false;
        if (tabs.isEmpty()) addTab(HOME);
        else switchTab(Math.max(0, Math.min(at, tabs.size() - 1)));
    }

    // Tirai gelap yang memudar menutupi bingkai pertama WebView (penyebab kedip putih).
    private void control(LinearLayout row, int image, String label, Runnable run) {
        ImageView button = new ImageView(this);
        button.setImageResource(image);
        button.setContentDescription(label);
        button.setPadding(dp(9), dp(9), dp(9), dp(9));
        button.setBackground(round(Color.rgb(48, 66, 124), 20));
        button.setOnClickListener(v -> run.run());
        press(button);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(40), dp(40));
        p.setMargins(dp(8), 0, 0, 0);
        row.addView(button, p);
    }

    // Tirai memudar: WebView baru dibuat di baliknya sehingga tidak terlihat patah.
    private void curtain(String label, Runnable work) {
        FrameLayout frame = (FrameLayout) root.getParent();
        TextView cover = text(label, 20, Color.WHITE);
        cover.setGravity(Gravity.CENTER);
        cover.setBackgroundColor(Color.rgb(26, 16, 56));
        cover.setClickable(true);
        cover.setAlpha(0f);
        frame.addView(cover, frame.indexOfChild(fab), new FrameLayout.LayoutParams(-1, -1));
        cover.animate().alpha(1f).setDuration(200).withEndAction(() -> {
            covered = true;
            work.run();
            covered = false;
            cover.animate().alpha(0f).setStartDelay(300).setDuration(360)
                .withEndAction(() -> frame.removeView(cover)).start();
        }).start();
    }

    private void askStartPermissions() {
        String need = Build.VERSION.SDK_INT >= 33 ? android.Manifest.permission.POST_NOTIFICATIONS
            : Build.VERSION.SDK_INT < 29 ? android.Manifest.permission.WRITE_EXTERNAL_STORAGE : null;
        if (need != null && checkSelfPermission(need) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{need}, 3);
    }

    // Tata letak ada di res/layout/screen_welcome.xml
    private void welcome() {
        FrameLayout frame = (FrameLayout) root.getParent();
        View screen = getLayoutInflater().inflate(R.layout.screen_welcome, frame, false);
        frame.addView(screen);
        ((ImageView) screen.findViewById(R.id.welcome_bg)).setImageDrawable(icon("home_bg.jpg", 0).getDrawable());
        ((ImageView) screen.findViewById(R.id.welcome_logo)).setImageDrawable(icon("logo.png", 0).getDrawable());
        View next = screen.findViewById(R.id.welcome_next);
        View[] order = {screen.findViewById(R.id.welcome_logo), screen.findViewById(R.id.welcome_title),
            screen.findViewById(R.id.welcome_maker), screen.findViewById(R.id.welcome_info), next};

        // Animasi masuk berurutan.
        for (int i = 0; i < order.length; i++) {
            View view = order[i];
            view.setAlpha(0f);
            view.setTranslationY(dp(32));
            view.setScaleX(0.9f);
            view.setScaleY(0.9f);
            view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(200 + i * 140L).setDuration(560)
                .setInterpolator(new OvershootInterpolator(1.4f)).start();
        }
        press(next);
        next.setOnClickListener(v -> {
            next.setEnabled(false);
            prefs().edit().putBoolean("welcomed", true).remove("newuser").apply();
            screen.animate().alpha(0f).scaleX(1.1f).scaleY(1.1f).setDuration(450)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> { frame.removeView(screen); askStartPermissions(); }).start();
        });
    }

    private void appear() {
        if (covered) return;
        FrameLayout frame = (FrameLayout) root.getParent();
        View cover = new View(this);
        cover.setBackgroundColor(Color.rgb(15, 23, 42));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -1);
        p.topMargin = chrome.getVisibility() == View.VISIBLE ? root.getPaddingTop() + chrome.getHeight() : 0;
        frame.addView(cover, frame.indexOfChild(fab), p);
        cover.animate().alpha(0f).setStartDelay(90).setDuration(320).withEndAction(() -> frame.removeView(cover)).start();
    }

    // Di atas 90 tab, yang paling lama tak dipakai jadi tidak aktif. Maksimal 8 halaman tetap dimuat.
    private void trim() {
        boolean moved = false;
        while (tabs.size() > 90) {
            WebView old = oldest(false);
            if (old == null) break;
            archive(old);
            moved = true;
        }
        int loaded = 0;
        for (WebView w : tabs) if (!sleeping.containsKey(w) && w.getUrl() != null && !isHome(w.getUrl())) loaded++;
        WebView idle = loaded > 8 ? oldest(true) : null;
        if (idle != null) {
            sleeping.put(idle, new String[]{idle.getUrl(), titleOf(idle)});
            idle.loadUrl(HOME);
        }
        if (moved) renderTabs();
    }

    private WebView oldest(boolean loadedOnly) {
        WebView found = null;
        long best = Long.MAX_VALUE;
        for (WebView w : tabs) {
            if (w == current() || secret.contains(w)) continue;
            if (loadedOnly && (sleeping.containsKey(w) || w.getUrl() == null || isHome(w.getUrl()))) continue;
            long time = seen.containsKey(w) ? seen.get(w) : 0;
            if (time < best) { best = time; found = w; }
        }
        return found;
    }

    private void archive(WebView web) {
        String[] saved = sleeping.get(web);
        String url = saved != null ? saved[0] : web.getUrl();
        if (url != null && url.startsWith("https://")) {
            String all = System.currentTimeMillis() + "\t" + url + "\t" + titleOf(web).replaceAll("\\s+", " ") + "\n"
                + prefs().getString("idle", "");
            prefs().edit().putString("idle", all).apply();
        }
        if (tabs.indexOf(web) < activeTab) activeTab--;
        tabs.remove(web);
        sleeping.remove(web);
        seen.remove(web);
        thumbs.remove(web);
        groups.remove(web);
        offline.remove(web);
        failed.remove(web);
        root.removeView(web);
        web.destroy();
    }

    @Override protected void onPause() {
        saveTabs();
        super.onPause();
    }

    @Override protected void onDestroy() {
        engine.stop();
        if (voice != null) voice.shutdown();
        for (WebView web : tabs) web.destroy();
        tabs.clear();
        super.onDestroy();
    }
}
