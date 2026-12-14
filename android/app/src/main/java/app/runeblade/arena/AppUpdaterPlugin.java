package app.runeblade.arena;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * In-app updates for test builds (DECISIONS D-025): reports the installed version, downloads a
 * newer APK from the project's GitHub releases into the app cache, and hands it to Android's
 * installer, which asks the player to confirm. Only https URLs on github.com are accepted.
 */
@CapacitorPlugin(name = "AppUpdater")
public class AppUpdaterPlugin extends Plugin {

    private static final String ALLOWED_PREFIX = "https://github.com/magnivyair758-alt/runeblade-arena/releases/download/";
    private volatile boolean busy = false;

    @PluginMethod
    public void info(PluginCall call) {
        try {
            PackageManager pm = getContext().getPackageManager();
            PackageInfo info = pm.getPackageInfo(getContext().getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? info.getLongVersionCode() : info.versionCode;
            JSObject result = new JSObject();
            result.put("versionCode", code);
            result.put("versionName", info.versionName);
            result.put("canInstall", canInstall());
            call.resolve(result);
        } catch (PackageManager.NameNotFoundException e) {
            call.reject("package info unavailable", "INFO");
        }
    }

    @PluginMethod
    public void install(PluginCall call) {
        String url = call.getString("url");
        if (url == null || !url.startsWith(ALLOWED_PREFIX) || !url.endsWith(".apk")) {
            call.reject("refused url", "URL");
            return;
        }
        if (!canInstall()) {
            // Android 8+ asks once per app: open the "install unknown apps" switch for this app.
            Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getContext().getPackageName()));
            settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(settings);
            call.reject("install permission needed", "PERMISSION");
            return;
        }
        if (busy) {
            call.reject("already downloading", "BUSY");
            return;
        }
        busy = true;
        new Thread(() -> {
            try {
                File apk = download(url);
                Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", apk);
                Intent intent = new Intent(Intent.ACTION_VIEW);
                intent.setDataAndType(uri, "application/vnd.android.package-archive");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(intent);
                call.resolve();
            } catch (Exception e) {
                call.reject("download failed: " + e.getMessage(), "DOWNLOAD");
            } finally {
                busy = false;
            }
        }).start();
    }

    private boolean canInstall() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getContext().getPackageManager().canRequestPackageInstalls();
    }

    private File download(String address) throws Exception {
        File dir = new File(getContext().getCacheDir(), "updates");
        if (!dir.exists() && !dir.mkdirs()) throw new Exception("no cache dir");
        File out = new File(dir, "update.apk");
        HttpURLConnection connection = null;
        URL url = new URL(address);
        // GitHub answers release downloads with a redirect to its file host; follow up to 5.
        for (int hop = 0; hop < 5; hop++) {
            connection = (HttpURLConnection) url.openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400) {
                String next = connection.getHeaderField("Location");
                connection.disconnect();
                if (next == null) throw new Exception("redirect without location");
                url = new URL(url, next);
                if (!"https".equals(url.getProtocol())) throw new Exception("insecure redirect");
                continue;
            }
            if (status != 200) throw new Exception("HTTP " + status);
            break;
        }
        if (connection == null) throw new Exception("no connection");
        long total = connection.getContentLengthLong();
        long done = 0;
        int lastPercent = -1;
        try (InputStream in = connection.getInputStream(); OutputStream os = new FileOutputStream(out)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) > 0) {
                os.write(buffer, 0, n);
                done += n;
                int percent = total > 0 ? (int) (done * 100 / total) : -1;
                if (percent != lastPercent) {
                    lastPercent = percent;
                    JSObject progress = new JSObject();
                    progress.put("percent", percent);
                    notifyListeners("progress", progress);
                }
            }
        } finally {
            connection.disconnect();
        }
        return out;
    }
}
