package com.kopedigital.desktopbrowser;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.webkit.CookieManager;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/** Mesin unduh: multi-koneksi, jeda/lanjutkan, coba ulang, dan layanan latar depan. */
public class DownloadService extends Service {
    static final String CHANGED = "File di server berubah, Lanjutkan mengulang dari awal";
    static final int RUNNING = 0, PAUSED = 1, FAILED = 2, DONE = 3;

    static final class Task {
        long id, total = -1, speed, last;
        String url, name, mime, agent, tag = "", uri = "", error = "", referer = "";
        boolean ranges;
        long[] done;
        volatile int state, run;
        long got() {
            long sum = 0;
            long[] parts = done;
            if (parts != null) for (long d : parts) sum += d;
            return sum;
        }
    }

    static final List<Task> TASKS = new CopyOnWriteArrayList<>();
    static int connections = 4;
    private static Context app;

    static synchronized void load(Context context) {
        if (app != null) return;
        app = context.getApplicationContext();
        try (DataInputStream in = new DataInputStream(new FileInputStream(new File(app.getFilesDir(), "downloads.json")))) {
            byte[] data = new byte[in.available()];
            in.readFully(data);
            JSONArray all = new JSONArray(new String(data, "UTF-8"));
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.getJSONObject(i);
                Task t = new Task();
                t.id = o.getLong("id");
                t.total = o.getLong("total");
                t.url = o.getString("url");
                t.name = o.getString("name");
                t.mime = o.getString("mime");
                t.agent = o.getString("agent");
                t.referer = o.optString("referer");
                t.tag = o.getString("tag");
                t.uri = o.getString("uri");
                t.ranges = o.getBoolean("ranges");
                t.state = o.getInt("state") == RUNNING ? PAUSED : o.getInt("state");
                String parts = o.getString("done");
                if (!parts.isEmpty()) {
                    String[] p = parts.split(",");
                    t.done = new long[p.length];
                    for (int n = 0; n < p.length; n++) t.done[n] = Long.parseLong(p[n]);
                }
                TASKS.add(t);
            }
        } catch (Exception ignored) {}
    }

    // Cookie tidak disimpan di sini; diambil dari CookieManager saat meminta.
    static synchronized void save() {
        try (FileOutputStream out = new FileOutputStream(new File(app.getFilesDir(), "downloads.json"))) {
            JSONArray all = new JSONArray();
            for (Task t : TASKS) {
                StringBuilder parts = new StringBuilder();
                if (t.done != null) for (long d : t.done) parts.append(parts.length() > 0 ? "," : "").append(d);
                all.put(new JSONObject().put("id", t.id).put("total", t.total).put("url", t.url).put("name", t.name)
                    .put("mime", t.mime).put("agent", t.agent).put("referer", t.referer).put("tag", t.tag).put("uri", t.uri)
                    .put("ranges", t.ranges).put("state", t.state).put("done", parts.toString()));
            }
            out.write(all.toString().getBytes("UTF-8"));
        } catch (Exception ignored) {}
    }

    static void add(Context context, String url, String name, String mime, String agent, String referer) {
        load(context);
        Task t = new Task();
        t.id = System.currentTimeMillis();
        t.url = url;
        t.name = name;
        t.mime = mime;
        t.agent = agent;
        t.referer = referer;
        TASKS.add(0, t);
        resume(context, t);
    }

    static void addFile(Context context, File file, String name, String mime) throws IOException {
        load(context);
        Task t = new Task();
        t.id = System.currentTimeMillis();
        t.url = "";
        t.name = name;
        t.mime = mime;
        t.agent = "";
        t.total = file.length();
        t.done = new long[]{t.total};
        if (!file.renameTo(part(t))) throw new IOException("Gagal memindahkan file");
        publish(t);
        t.state = DONE;
        TASKS.add(0, t);
        save();
    }

    static void resume(Context context, Task t) {
        final int run;
        synchronized (t) {
            run = ++t.run;
            t.state = RUNNING;
            if (CHANGED.equals(t.error)) t.done = null;
            t.error = "";
            t.last = t.got();
        }
        save();
        new Thread(() -> execute(t, run)).start();
        Intent service = new Intent(context, DownloadService.class);
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service);
        else context.startService(service);
    }

    static void pause(Task t) {
        synchronized (t) {
            t.run++;
            t.state = PAUSED;
            t.speed = 0;
        }
        save();
    }

    static void remove(Task t) {
        pause(t);
        part(t).delete();
        if (!t.uri.isEmpty()) try { app.getContentResolver().delete(Uri.parse(t.uri), null, null); } catch (Exception ignored) {}
        TASKS.remove(t);
        save();
    }

    private static File part(Task t) { return new File(app.getExternalFilesDir(null), t.id + ".part"); }

    private static void fail(Task t, int run, String why) {
        synchronized (t) {
            if (t.run != run) return;
            t.run++;
            t.state = FAILED;
            t.error = why;
        }
        save();
    }

    private static HttpURLConnection open(Task t, String range) throws IOException {
        String address = t.url;
        for (int hop = 0; hop < 6; hop++) {
            if (!address.startsWith("https://")) throw new IOException("Hanya HTTPS");
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent", t.agent);
            c.setRequestProperty("Accept-Encoding", "identity");
            // Banyak server menolak unduhan tanpa Referer; ke domain lain hanya dikirim alamat situsnya.
            String host = t.referer.isEmpty() ? null : Uri.parse(t.referer).getHost();
            if (host != null) c.setRequestProperty("Referer",
                host.equals(new URL(address).getHost()) ? t.referer : "https://" + host + "/");
            String cookie = CookieManager.getInstance().getCookie(address);
            if (cookie != null) c.setRequestProperty("Cookie", cookie);
            if (range != null) {
                c.setRequestProperty("Range", range);
                if (!t.tag.isEmpty()) c.setRequestProperty("If-Range", t.tag);
            }
            int code = c.getResponseCode();
            if (code < 300 || code >= 400) return c;
            address = new URL(new URL(address), c.getHeaderField("Location")).toString();
            c.disconnect();
        }
        throw new IOException("Terlalu banyak pengalihan");
    }

    // Periksa dukungan Range, ukuran, dan penanda versi file.
    private static void plan(Task t) throws IOException {
        t.tag = "";
        HttpURLConnection c = open(t, "bytes=0-0");
        int code = c.getResponseCode();
        String range = c.getHeaderField("Content-Range");
        String length = c.getHeaderField("Content-Length");
        t.ranges = code == 206 && range != null && range.matches("bytes 0-0/\\d+");
        if (!t.ranges && code != 200) {
            // Server menolak pengecekan bertahap: minta file biasa.
            c.disconnect();
            c = open(t, null);
            code = c.getResponseCode();
            length = c.getHeaderField("Content-Length");
        }
        if (t.ranges) t.total = Long.parseLong(range.substring(range.indexOf('/') + 1));
        else if (code == 200) t.total = length == null ? -1 : Long.parseLong(length);
        else throw new IOException("HTTP " + code);
        String etag = c.getHeaderField("ETag");
        String modified = c.getHeaderField("Last-Modified");
        t.tag = etag != null && !etag.startsWith("W/") ? etag : modified != null ? modified : "";
        c.disconnect();
        t.done = new long[t.ranges && t.total > 4 << 20 ? connections : 1];
    }

    private static void execute(Task t, int run) {
        try {
            if (t.done == null) plan(t);
            if (t.run != run) return;
            try (RandomAccessFile file = new RandomAccessFile(part(t), "rw")) {
                if (t.total > 0) file.setLength(t.total);
                Thread[] workers = new Thread[t.done.length];
                for (int i = 0; i < workers.length; i++) {
                    final int n = i;
                    workers[i] = new Thread(() -> segment(t, run, n, file));
                    workers[i].start();
                }
                for (Thread worker : workers) worker.join();
            }
            if (t.run != run) return;
            publish(t);
            t.state = DONE;
            save();
            ((NotificationManager) app.getSystemService(NOTIFICATION_SERVICE))
                .notify((int) t.id, note(app, "Selesai: " + t.name));
        } catch (Exception e) {
            fail(t, run, String.valueOf(e.getMessage()));
        }
    }

    private static void segment(Task t, int run, int n, RandomAccessFile file) {
        long[] done = t.done; // salinan lokal agar aman saat diulang
        long size = t.total / done.length;
        long begin = n * size;
        long end = n == done.length - 1 ? t.total - 1 : begin + size - 1;
        byte[] buffer = new byte[65536];
        int failures = 0;
        while (t.run == run) {
            if (t.ranges && begin + done[n] > end) return;
            HttpURLConnection c = null;
            long before = done[n];
            try {
                if (!t.ranges) synchronized (t) { done[n] = 0; }
                c = open(t, t.ranges ? "bytes=" + (begin + done[n]) + "-" + end : null);
                int code = c.getResponseCode();
                if (t.ranges && code == 200) {
                    fail(t, run, CHANGED);
                    return;
                }
                if (code != (t.ranges ? 206 : 200)) throw new IOException("HTTP " + code);
                try (InputStream in = c.getInputStream()) {
                    for (int read; (read = in.read(buffer)) != -1; ) {
                        synchronized (t) {
                            if (t.run != run) return;
                            if (t.ranges) read = (int) Math.min(read, end + 1 - begin - done[n]);
                            file.seek((t.ranges ? begin : 0) + done[n]);
                            file.write(buffer, 0, read);
                            done[n] += read;
                        }
                    }
                }
                if (t.ranges) {
                    if (begin + done[n] <= end) throw new IOException("Koneksi terputus");
                } else {
                    if (t.total > 0 && done[0] != t.total) throw new IOException("Unduhan terpotong");
                    t.total = done[0];
                    file.setLength(t.total);
                    return;
                }
            } catch (IOException e) {
                if (t.ranges && done[n] > before) failures = 0;
                if (++failures > 6) {
                    fail(t, run, String.valueOf(e.getMessage()));
                    return;
                }
                try { Thread.sleep(1000L << Math.min(failures, 4)); } catch (InterruptedException x) { return; }
            } finally {
                if (c != null) c.disconnect();
            }
        }
    }

    private static void copy(File from, OutputStream out) throws IOException {
        try (InputStream in = new FileInputStream(from); OutputStream to = out) {
            byte[] buffer = new byte[65536];
            for (int n; (n = in.read(buffer)) != -1; ) to.write(buffer, 0, n);
        }
    }

    @SuppressWarnings("deprecation")
    private static void publish(Task t) throws IOException {
        File part = part(t);
        if (part.length() != t.total) throw new IOException("Ukuran file tidak cocok");
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, t.name);
            values.put(MediaStore.Downloads.MIME_TYPE, t.mime);
            values.put(MediaStore.Downloads.IS_PENDING, 1);
            Uri uri = app.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            copy(part, app.getContentResolver().openOutputStream(uri));
            values.clear();
            values.put(MediaStore.Downloads.IS_PENDING, 0);
            app.getContentResolver().update(uri, values, null, null);
            t.uri = uri.toString();
        } else {
            File folder = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            folder.mkdirs();
            File target = new File(folder, t.name);
            if (target.exists()) target = new File(folder, t.id + "-" + t.name);
            copy(part, new FileOutputStream(target));
            DownloadManager manager = (DownloadManager) app.getSystemService(DOWNLOAD_SERVICE);
            long id = manager.addCompletedDownload(t.name, t.name, true, t.mime, target.getAbsolutePath(), t.total, false);
            t.uri = manager.getUriForDownloadedFile(id).toString();
        }
        part.delete();
    }

    private static Notification note(Context context, String text) {
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            ((NotificationManager) context.getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(
                new NotificationChannel("unduh", "Unduhan", NotificationManager.IMPORTANCE_LOW));
            builder = new Notification.Builder(context, "unduh");
        } else builder = new Notification.Builder(context);
        return builder.setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Kope Browser")
            .setContentText(text).setOnlyAlertOnce(true)
            .setContentIntent(PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE))
            .build();
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock lock;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            int active = 0;
            long speed = 0;
            for (Task t : TASKS) {
                if (t.state != RUNNING) continue;
                long now = t.got();
                t.speed = Math.max(0, now - t.last);
                t.last = now;
                speed += t.speed;
                active++;
            }
            save();
            if (active == 0) {
                stopForeground(true);
                stopSelf();
                return;
            }
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(1,
                note(DownloadService.this, active + " unduhan, " + speed / 1024 + " KB/s"));
            handler.postDelayed(this, 1000);
        }
    };

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        load(this);
        Notification first = note(this, "Mengunduh");
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(1, first);
        if (lock == null) {
            lock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kope:unduh");
            lock.acquire(6 * 60 * 60 * 1000L);
        }
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 1000);
        return START_NOT_STICKY;
    }

    // Android 15 membatasi durasi layanan data; jeda dengan aman.
    @Override public void onTimeout(int startId, int type) {
        for (Task t : TASKS) if (t.state == RUNNING) pause(t);
        stopSelf();
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(tick);
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
