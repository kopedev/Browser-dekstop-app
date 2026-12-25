package com.kopedigital.desktopbrowser;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.io.FileNotFoundException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Scanner;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.json.JSONObject;

final class AppFiles {
    // assets.dat = ZIP yang diacak. Ini penyamaran, bukan enkripsi kuat.
    static InputStream asset(Context context, String name) throws IOException {
        ZipInputStream zip = new ZipInputStream(new FilterInputStream(context.getAssets().open("assets.dat")) {
            private int pos;
            @Override public int read() throws IOException {
                int b = super.read();
                return b < 0 ? b : b ^ ((0x5A + pos++ * 31) & 255);
            }
            @Override public int read(byte[] buf, int off, int len) throws IOException {
                int n = super.read(buf, off, len);
                for (int i = 0; i < n; i++) buf[off + i] ^= (byte) (0x5A + pos++ * 31);
                return n;
            }
        });
        for (ZipEntry entry; (entry = zip.getNextEntry()) != null; )
            if (entry.getName().equals(name)) return zip;
        zip.close();
        throw new FileNotFoundException(name);
    }

    static void checkUpdate(Activity activity) {
        if (BuildConfig.REPO.isEmpty()) return;
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(
                    "https://api.github.com/repos/" + BuildConfig.REPO + "/releases/latest").openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                try (InputStream in = c.getInputStream()) {
                    String body = new Scanner(in, "UTF-8").useDelimiter("\\A").next();
                    int latest = Integer.parseInt(new JSONObject(body).getString("tag_name").substring(1));
                    if (latest > BuildConfig.VERSION_CODE) activity.runOnUiThread(() -> {
                        if (activity.isFinishing()) return;
                        new AlertDialog.Builder(activity).setTitle("Pembaruan tersedia")
                            .setMessage("Versi baru Kope Browser sudah dirilis.")
                            .setPositiveButton("Unduh", (d, w) -> {
                                try {
                                    activity.startActivity(new Intent(Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/" + BuildConfig.REPO + "/releases/latest")));
                                } catch (Exception ignored) {}
                            })
                            .setNegativeButton("Nanti", null).show();
                    });
                }
            } catch (Exception ignored) {
                // Offline atau belum ada rilis: coba lagi saat aplikasi dibuka berikutnya.
            }
        }).start();
    }
}
