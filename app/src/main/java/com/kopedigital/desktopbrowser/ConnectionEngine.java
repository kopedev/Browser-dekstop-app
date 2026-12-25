package com.kopedigital.desktopbrowser;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import java.util.HashMap;
import java.util.List;

/** Mode koneksi, pemantau jaringan, dan metrik halaman (data nyata, tanpa server). */
final class ConnectionEngine {
    private final Context context;
    private final SharedPreferences prefs;
    private final HashMap<WebView, Long> starts = new HashMap<>();
    private ConnectivityManager.NetworkCallback callback;
    private long navigation = -1;
    private String dom = "N/A", load = "N/A", protocol = "N/A";
    private int failures, changes;

    ConnectionEngine(Context context) {
        this.context = context;
        prefs = context.getSharedPreferences("kopecache", Context.MODE_PRIVATE);
    }

    boolean turbo() { return prefs.getBoolean("turbo", false); }
    void setTurbo(boolean value) { prefs.edit().putBoolean("turbo", value).apply(); }

    void reset() {
        prefs.edit().remove("turbo").apply();
        navigation = -1;
        dom = load = protocol = "N/A";
        failures = changes = 0;
    }

    void apply(WebView web) {
        WebSettings s = web.getSettings();
        s.setDomStorageEnabled(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setOffscreenPreRaster(turbo());
        if (Build.VERSION.SDK_INT >= 26)
            web.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, !turbo());
    }

    // Standard menjeda tab tersembunyi; Turbo Max membiarkannya aktif.
    void tabs(List<WebView> tabs) {
        for (WebView web : tabs) {
            if (turbo() || web.getVisibility() == View.VISIBLE) web.onResume();
            else web.onPause();
        }
    }

    private ConnectivityManager manager() {
        return (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    void start(Runnable restored) {
        if (Build.VERSION.SDK_INT < 24) return;
        Handler main = new Handler(Looper.getMainLooper());
        callback = new ConnectivityManager.NetworkCallback() {
            private boolean first = true, lost;
            @Override public void onAvailable(Network network) {
                if (!first) changes++;
                first = false;
                if (lost) main.post(restored);
                lost = false;
            }
            @Override public void onLost(Network network) {
                lost = true;
                changes++;
            }
        };
        manager().registerDefaultNetworkCallback(callback);
    }

    void stop() {
        if (callback != null) manager().unregisterNetworkCallback(callback);
        callback = null;
    }

    void started(WebView web) { starts.put(web, SystemClock.elapsedRealtime()); }
    void failed() { failures++; }

    void finished(WebView web) {
        Long begin = starts.remove(web);
        if (begin == null) return;
        navigation = SystemClock.elapsedRealtime() - begin;
        dom = load = protocol = "N/A";
        web.evaluateJavascript("(function(){var n=performance.getEntriesByType('navigation')[0];"
            + "return n?Math.round(n.domContentLoadedEventEnd)+'|'+Math.round(n.loadEventEnd)+'|'+n.nextHopProtocol:''})()", result -> {
            String[] p = result == null ? new String[0] : result.replace("\"", "").split("\\|");
            // Nilai berasal dari halaman web, jadi disaring sebelum ditampilkan.
            if (p.length > 1) { dom = ms(p[0]); load = ms(p[1]); }
            if (p.length > 2 && p[2].matches("[a-z0-9./-]{1,16}")) protocol = p[2];
        });
    }

    private static String ms(String v) { return v.matches("[1-9][0-9]{0,7}") ? v + " ms" : "N/A"; }

    private String network() {
        NetworkCapabilities c = manager().getNetworkCapabilities(manager().getActiveNetwork());
        if (c == null) return "Terputus";
        String type = c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi"
            : c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ? "Seluler" : "Lainnya";
        return type + (c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) ? " · internet aktif" : " · tanpa internet");
    }

    private String memory() {
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        ((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(info);
        return info.availMem / 1048576 + " / " + info.totalMem / 1048576 + " MB bebas";
    }

    private static void row(StringBuilder h, String label, String value) {
        h.append("<div class='g r'><span>").append(label).append("</span><span>").append(value).append("</span></div>");
    }

    private void mode(StringBuilder h, int id, String name, String text) {
        boolean active = turbo() == (id == 1);
        h.append("<a class='g r' href=kope://mode/").append(id).append("><span><b>").append(name).append("</b><br><small>")
            .append(text).append("</small></span><span class='p").append(active ? " on'>AKTIF" : "'>PILIH").append("</span></a>");
    }

    String panel() {
        StringBuilder h = new StringBuilder("<h3>KOPE CONNECTION ENGINE</h3>");
        mode(h, 0, "STANDARD · Cepat &amp; Stabil", "Hemat memori dan baterai; tab tersembunyi dijeda.");
        mode(h, 1, "TURBO MAX · Maximum Performance", "Tab tersembunyi tetap aktif; lebih boros RAM dan baterai.");
        row(h, "Jaringan", network());
        row(h, "Perubahan jaringan", String.valueOf(changes));
        row(h, "Durasi navigasi", navigation < 0 ? "N/A" : navigation + " ms");
        row(h, "DOM Content Loaded", dom);
        row(h, "Page load", load);
        row(h, "Protokol", protocol);
        row(h, "Navigasi gagal", String.valueOf(failures));
        row(h, "RAM perangkat", memory());
        h.append("<a class='g r' href=kope://dns>DNS Pribadi (pengaturan Android) ›</a>"
            + "<a class='g r' href=kope://reset>Reset mesin koneksi ›</a>");
        return h.toString();
    }
}
