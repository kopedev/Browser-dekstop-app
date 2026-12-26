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
import android.os.PowerManager;
import java.net.HttpURLConnection;
import java.net.URL;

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

    int mode() { return prefs.getInt("mode", 0); }
    void setMode(int mode) { prefs.edit().putInt("mode", mode).apply(); }

    // Adaptif: saat panas, hemat daya, atau RAM rendah, mode tinggi turun sementara.
    private String limit() {
        PowerManager power = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
        if (Build.VERSION.SDK_INT >= 29 && power.getCurrentThermalStatus() >= PowerManager.THERMAL_STATUS_SEVERE) return "perangkat panas";
        if (power.isPowerSaveMode()) return "hemat daya";
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo();
        ((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(info);
        return info.lowMemory ? "RAM rendah" : null;
    }

    boolean turbo() { return mode() > 0 && limit() == null; }

    private String rtt = "N/A", detail = "N/A", paint = "N/A";

    void ping(Runnable done) {
        new Thread(() -> {
            try {
                long begin = SystemClock.elapsedRealtime();
                HttpURLConnection c = (HttpURLConnection) new URL("https://www.google.com/generate_204").openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                c.setUseCaches(false);
                c.getResponseCode();
                rtt = (SystemClock.elapsedRealtime() - begin) + " ms";
                c.disconnect();
            } catch (Exception e) {
                rtt = "Gagal";
            }
            new Handler(Looper.getMainLooper()).post(done);
        }).start();
    }

    void reset() {
        prefs.edit().remove("mode").apply();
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
            + "return n?Math.round(n.domContentLoadedEventEnd)+'|'+Math.round(n.loadEventEnd)+'|'+n.nextHopProtocol+'|'+Math.round(n.domainLookupEnd-n.domainLookupStart)+'|'+Math.round(n.connectEnd-n.connectStart)+'|'+Math.round(n.responseStart-n.requestStart)+'|'+Math.round((performance.getEntriesByName('first-contentful-paint')[0]||{startTime:0}).startTime):''})()", result -> {
            String[] p = result == null ? new String[0] : result.replace("\"", "").split("\\|");
            // Nilai berasal dari halaman web, jadi disaring sebelum ditampilkan.
            if (p.length > 1) { dom = ms(p[0]); load = ms(p[1]); }
            if (p.length > 2 && p[2].matches("[a-z0-9./-]{1,16}")) protocol = p[2];
            if (p.length > 6 && (p[3] + p[4] + p[5]).matches("[0-9]{3,24}")) {
                detail = "DNS " + p[3] + " / koneksi " + p[4] + " / respons " + p[5] + " ms";
                paint = ms(p[6]);
            }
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

    String[][] stats() {
        String why = limit();
        return new String[][]{{"Status adaptif", why == null ? "Normal" : why}, {"Jaringan", network()},
            {"Perubahan jaringan", String.valueOf(changes)}, {"Durasi navigasi", navigation < 0 ? "N/A" : navigation + " ms"},
            {"DOM Content Loaded", dom}, {"Page load", load}, {"First Contentful Paint", paint}, {"Rincian", detail},
            {"Protokol", protocol}, {"Permintaan HTTPS", rtt}, {"Navigasi gagal", String.valueOf(failures)}, {"RAM", memory()}};
    }
}
