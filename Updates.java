package app.price.bell;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Button;
import java.io.*;
import java.net.*;
import java.util.Arrays;
import java.util.concurrent.*;

final class Updates {
    private static final String RELEASES = "https://github.com/yuanfanggo/PriceBell/releases/";
    private static final String TAG = RELEASES + "tag/v1.";
    private final Main page;
    private final Button button;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final PackageInfo installed;
    private boolean active, busy, waiting;
    private Runnable deferred;
    private long last;
    private int available;

    Updates(Main page, Button button) {
        this.page = page;
        this.button = button;
        try {
            installed = page.getPackageManager().getPackageInfo(page.getPackageName(),PackageManager.GET_SIGNATURES);
        } catch (PackageManager.NameNotFoundException e) { throw new IllegalStateException(e); }
        button.setOnClickListener(v -> check(true));
        ready();
    }

    void resume() {
        active = true;
        if (deferred != null) {
            Runnable task = deferred;
            deferred = null;
            task.run();
        } else if (waiting) {
            waiting = false;
            if (page.getPackageManager().canRequestPackageInstalls()) install();
            else page.warn("未允许安装，点击检查更新可重试");
        } else if (last == 0 || SystemClock.elapsedRealtime() - last > 60000) check(false);
    }
    void pause() { active = false; }
    void close() { worker.shutdownNow(); deferred = null; }
    private void finish(Runnable task) {
        page.runOnUiThread(() -> {
            if (page.isDestroyed() || page.isFinishing()) return;
            ready();
            if (active) task.run(); else deferred = task;
        });
    }
    private void ready() {
        busy = false;
        button.setEnabled(true);
        button.setText("当前 v" + installed.versionName + "   ·   检查更新");
    }
    private static HttpURLConnection connection(String url) throws IOException {
        HttpURLConnection h = (HttpURLConnection)new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(15000);
        h.setUseCaches(false);
        h.setRequestProperty("User-Agent","PriceBell-Android");
        return h;
    }
    private static int latest() throws IOException {
        HttpURLConnection h = connection(RELEASES + "latest");
        h.setInstanceFollowRedirects(false);
        try {
            int status = h.getResponseCode();
            String url = h.getHeaderField("Location");
            if (status < 300 || status >= 400 || url == null || !url.startsWith(TAG))
                throw new IOException();
            String minor = url.substring(TAG.length());
            if (!minor.matches("[0-9]{1,9}")) throw new IOException();
            return Integer.parseInt(minor);
        } finally { h.disconnect(); }
    }
    private void check(boolean manual) {
        if (busy) return;
        last = SystemClock.elapsedRealtime();
        busy = true;
        button.setEnabled(false);
        button.setText("正在检查更新…");
        worker.execute(() -> {
            try {
                int n = latest();
                finish(() -> {
                    if (n + 1 <= installed.versionCode) {
                        if (manual) page.warn("已是最新版本");
                        return;
                    }
                    available = n;
                    new AlertDialog.Builder(page).setTitle("发现新版本 v1." + n)
                        .setMessage("当前版本 v" + installed.versionName + "。从 GitHub 下载并覆盖安装，保留提醒设置。")
                        .setPositiveButton("下载安装",(d,i) -> download())
                        .setNegativeButton("稍后再说",null).show();
                });
            } catch (IOException e) {
                finish(() -> { if (manual) page.warn("无法连接 GitHub，请稍后重试"); });
            }
        });
    }
    private void download() {
        busy = true;
        button.setEnabled(false);
        button.setText("正在下载并验证安装包…");
        page.warn("正在下载 v1." + available);
        int n = available;
        worker.execute(() -> {
            File tmp = null;
            try {
                tmp = File.createTempFile("update-", ".apk", page.getCacheDir());
                HttpURLConnection h = connection(RELEASES + "download/v1." + n + "/PriceBell.apk");
                try (InputStream in = h.getInputStream(); OutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int size = 0, len;
                    while ((len = in.read(buf)) != -1) {
                        size += len;
                        if (size > 32*1024*1024 || Thread.currentThread().isInterrupted()) throw new IOException();
                        out.write(buf,0,len);
                    }
                } finally { h.disconnect(); }
                PackageInfo info = page.getPackageManager().getPackageArchiveInfo(tmp.getPath(),PackageManager.GET_SIGNATURES);
                if (info == null || !installed.packageName.equals(info.packageName) ||
                    info.versionCode != n+1 || info.versionCode <= installed.versionCode ||
                    !("1."+n).equals(info.versionName) || info.signatures == null ||
                    info.signatures.length != 1 || !Arrays.equals(installed.signatures,info.signatures))
                    throw new SecurityException();
                if (!tmp.renameTo(ApkProvider.file(page))) throw new IOException();
                finish(this::install);
            } catch (SecurityException e) {
                finish(() -> page.warn("安装包版本或签名不符，已停止安装"));
            } catch (Exception e) {
                finish(() -> page.warn("下载失败，请检查网络后重试"));
            } finally { if (tmp != null) tmp.delete(); }
        });
    }
    private void install() {
        try {
            if (!page.getPackageManager().canRequestPackageInstalls()) {
                waiting = true;
                page.warn("请允许到价铃安装应用，然后返回继续");
                page.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + installed.packageName)));
            } else {
                page.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(ApkProvider.URI,ApkProvider.TYPE)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            }
        } catch (RuntimeException e) {
            waiting = false;
            page.warn("无法打开安装器，请检查系统安装权限");
        }
    }
}
