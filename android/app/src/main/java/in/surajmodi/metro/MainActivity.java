package in.surajmodi.metro;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.WindowManager;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Offline-first WebView host for Metro Finding by Suraj (@cyberexpert).
 * Loads assets/index.html on a secure local origin, restricts external navigation,
 * coordinates FLAG_KEEP_SCREEN_ON, handles hybrid native GPS + runtime permissions,
 * and exposes MetroNative alerts + in-app OTA APK updater.
 */
public class MainActivity extends Activity {
    static final String APP_ORIGIN = "https://appassets.androidplatform.net/";
    private static final String CHANNEL_ID = "metro_alerts";
    private static final int REQ_STARTUP = 4;

    private WebView web;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private LocationListener nativeLocListener;
    private LocationListener liveLocListener;
    private boolean liveTrackingRequested = false;
    private android.os.Handler mainHandler;
    private volatile boolean otaDownloading = false;
    private File pendingInstallApk = null;
    GeolocationPermissions.Callback pendingCb;
    String pendingOrigin;
    PermissionRequest pendingCamReq;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        mainHandler = new android.os.Handler(Looper.getMainLooper());
        createAlertChannel();
        requestStartupPermissions();

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    int res = tts.setLanguage(new Locale("en", "IN"));
                    ttsReady = (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED);
                }
            }
        });

        boolean isDebuggable = (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        WebView.setWebContentsDebuggingEnabled(isDebuggable);

        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && uri.toString().startsWith(APP_ORIGIN)) {
                    return false;
                }
                if (uri != null && "tel".equalsIgnoreCase(uri.getScheme())) {
                    try {
                        startActivity(new Intent(Intent.ACTION_DIAL, uri));
                    } catch (Exception ignored) {}
                    return true;
                }
                // Block external URLs from replacing the offline app shell
                return true;
            }
        });
        web.setWebChromeClient(new GeoClient(this));
        web.addJavascriptInterface(new MetroBridge(), "MetroNative");

        try {
            InputStream in = getAssets().open("index.html");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            web.loadDataWithBaseURL(APP_ORIGIN, out.toString("UTF-8"), "text/html", "UTF-8", null);
        } catch (Exception e) {
            web.loadData("<h3>Error loading offline app</h3>", "text/html", "UTF-8");
        }
    }

    private void requestStartupPermissions() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        boolean hasLoc = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!hasLoc) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
            needed.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!needed.isEmpty()) {
            requestPermissions(needed.toArray(new String[0]), REQ_STARTUP);
        }
    }

    @SuppressLint("MissingPermission")
    private Location getBestLastLocation() {
        boolean hasFine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (!hasFine && !hasCoarse) return null;
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (lm == null) return null;
        Location best = null;
        List<String> providers = lm.getProviders(true);
        long now = System.currentTimeMillis();
        for (String p : providers) {
            try {
                Location l = lm.getLastKnownLocation(p);
                if (l == null) continue;
                if (now - l.getTime() > 600000L && best != null && (now - best.getTime() <= 600000L)) continue;
                if (best == null || (l.getTime() - best.getTime() > 30000L) ||
                        (Math.abs(l.getTime() - best.getTime()) <= 30000L && l.getAccuracy() < best.getAccuracy())) {
                    best = l;
                }
            } catch (Exception ignored) {}
        }
        return best;
    }

    private void stopNativeLocListener() {
        if (nativeLocListener != null) {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) lm.removeUpdates(nativeLocListener);
            } catch (Exception ignored) {}
            nativeLocListener = null;
        }
    }

    private void stopLiveLocListener() {
        if (liveLocListener != null) {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                if (lm != null) lm.removeUpdates(liveLocListener);
            } catch (Exception ignored) {}
            liveLocListener = null;
        }
    }

    @SuppressLint("MissingPermission")
    private void registerAllLocationProviders(LocationManager lm, LocationListener listener, long minTimeMs, float minDistM) {
        if (lm == null || listener == null) return;
        List<String> candidates = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) candidates.add(LocationManager.FUSED_PROVIDER);
        candidates.add(LocationManager.GPS_PROVIDER);
        candidates.add(LocationManager.NETWORK_PROVIDER);
        for (String ep : lm.getProviders(true)) {
            if (!LocationManager.PASSIVE_PROVIDER.equals(ep) && !candidates.contains(ep)) {
                candidates.add(ep);
            }
        }
        for (String p : candidates) {
            try {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(p, minTimeMs, minDistM, listener, Looper.getMainLooper());
                }
            } catch (Exception ignored) {}
        }
    }

    private void pushNativeLocationToJs(final Location loc) {
        if (loc == null || web == null) return;
        final float acc = loc.hasAccuracy() ? loc.getAccuracy() : 50f;
        final float spd = loc.hasSpeed() ? loc.getSpeed() : -1f;
        final String prov = loc.getProvider() != null ? loc.getProvider().replace("\"", "") : "fused";
        final String js = String.format(Locale.US,
                "if(window.__metroOnNativeLocation)window.__metroOnNativeLocation(%.7f,%.7f,%.1f,%.2f,%d,\"%s\");",
                loc.getLatitude(), loc.getLongitude(), acc, spd, loc.getTime(), prov);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web != null) web.evaluateJavascript(js, null);
            }
        });
    }

    private void createAlertChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Metro Journey Alerts", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("Next station, interchange, and arrival alerts");
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(ch);
        }
    }

    private class MetroBridge {
        @JavascriptInterface
        public void notifyAlert(final String title, final String body) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    showNotification(title, body);
                    if (ttsReady && tts != null && body != null && !body.isEmpty()) {
                        tts.speak(body, TextToSpeech.QUEUE_FLUSH, null, "metro_alert");
                    }
                }
            });
        }

        @JavascriptInterface
        public void vibrate(long ms) {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return;
            long dur = Math.max(40L, Math.min(ms, 1000L));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(dur, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(dur);
            }
        }

        @JavascriptInterface
        public void setKeepScreenOn(final boolean keepOn) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (keepOn) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
            });
        }

        @JavascriptInterface
        public void openExternalUrl(final String url) {
            if (url == null || !url.startsWith("https://")) return;
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        startActivity(intent);
                    } catch (Exception ignored) {}
                }
            });
        }

        @JavascriptInterface
        public String getAppVersion() {
            try {
                PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                if (pi.versionName != null) return pi.versionName;
            } catch (Exception ignored) {}
            return "3.2.0";
        }

        @JavascriptInterface
        public int getVersionCode() {
            try {
                PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
                return Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
            } catch (Exception ignored) {}
            return 7;
        }

        @JavascriptInterface
        public void installOtaApk(final String apkUrl) {
            if (apkUrl == null || !apkUrl.startsWith("https://")) {
                pushOtaProgress(0, "error", "Only HTTPS APK URLs allowed.");
                return;
            }
            if (otaDownloading) {
                pushOtaProgress(0, "downloading", "Update download already in progress...");
                return;
            }
            otaDownloading = true;
            pushOtaProgress(0, "downloading", "Connecting to OTA server...");
            new Thread(new Runnable() {
                @Override
                public void run() {
                    HttpURLConnection conn = null;
                    File dir = new File(getCacheDir(), "ota");
                    File part = new File(dir, "update.apk.part");
                    File dest = new File(dir, "update.apk");
                    try {
                        if (!dir.exists()) dir.mkdirs();
                        if (part.exists()) part.delete();
                        String currentUrl = apkUrl;
                        for (int hops = 0; hops < 4; hops++) {
                            conn = (HttpURLConnection) new URL(currentUrl).openConnection();
                            conn.setConnectTimeout(10000);
                            conn.setReadTimeout(45000);
                            conn.setInstanceFollowRedirects(false);
                            conn.connect();
                            int code = conn.getResponseCode();
                            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                                String loc = conn.getHeaderField("Location");
                                conn.disconnect();
                                if (loc == null || !loc.startsWith("https://")) {
                                    throw new Exception("Blocked non-HTTPS redirect");
                                }
                                currentUrl = loc;
                                continue;
                            }
                            if (code != 200) throw new Exception("HTTP " + code);
                            break;
                        }
                        if (conn == null || conn.getResponseCode() != 200) throw new Exception("Download failed");
                        int total = conn.getContentLength();
                        InputStream in = conn.getInputStream();
                        FileOutputStream fos = new FileOutputStream(part);
                        byte[] buf = new byte[16384];
                        long got = 0;
                        int lastPct = -1;
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                            got += n;
                            int pct = total > 0 ? (int) Math.min(99L, (got * 100L) / total) : 50;
                            if (pct != lastPct && (pct % 5 == 0 || pct == 99)) {
                                lastPct = pct;
                                pushOtaProgress(pct, "downloading", total > 0 ? ("Downloading update " + pct + "%...") : ("Downloading " + (got / 1024) + " KB..."));
                            }
                        }
                        fos.flush();
                        fos.close();
                        in.close();
                        conn.disconnect();
                        conn = null;

                        if (got < 10240L) throw new Exception("Invalid APK file size");
                        byte[] magic = new byte[2];
                        FileInputStream fis = new FileInputStream(part);
                        int mr = fis.read(magic);
                        fis.close();
                        if (mr < 2 || magic[0] != 'P' || magic[1] != 'K') {
                            throw new Exception("Invalid APK archive header");
                        }
                        if (dest.exists()) dest.delete();
                        if (!part.renameTo(dest)) throw new Exception("Could not save APK");

                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                launchApkInstaller(dest);
                            }
                        });
                    } catch (final Exception e) {
                        if (part.exists()) part.delete();
                        pushOtaProgress(0, "error", "Update failed: " + (e.getMessage() != null ? e.getMessage() : "network error"));
                    } finally {
                        if (conn != null) conn.disconnect();
                        otaDownloading = false;
                    }
                }
            }).start();
        }

        @JavascriptInterface
        public boolean hasLocationPermission() {
            return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestLocationPermission() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    requestPermissions(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                    }, GeoClient.REQ_LOCATION);
                }
            });
        }

        @JavascriptInterface
        public boolean isDeviceLocationEnabled() {
            try {
                LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                if (lm == null) return false;
                boolean fused = Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER);
                return fused || lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                        lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public String getLastNativeLocation() {
            Location l = getBestLastLocation();
            if (l == null) return "";
            String prov = l.getProvider() != null ? l.getProvider().replace("\"", "") : "fused";
            return String.format(Locale.US, "{\"lat\":%.7f,\"lng\":%.7f,\"acc\":%.1f,\"at\":%d,\"provider\":\"%s\"}",
                    l.getLatitude(), l.getLongitude(), l.hasAccuracy() ? l.getAccuracy() : 50f, l.getTime(), prov);
        }

        @JavascriptInterface
        @SuppressLint("MissingPermission")
        public void requestNativeLocationFix() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    if (!hasLocationPermission()) {
                        requestLocationPermission();
                        return;
                    }
                    Location cached = getBestLastLocation();
                    if (cached != null && (System.currentTimeMillis() - cached.getTime()) <= 120000L && cached.getAccuracy() <= 1500f) {
                        pushNativeLocationToJs(cached);
                    }

                    final LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                    if (lm == null) return;
                    stopNativeLocListener();
                    nativeLocListener = new LocationListener() {
                        @Override
                        public void onLocationChanged(Location location) {
                            pushNativeLocationToJs(location);
                            if (location.hasAccuracy() && location.getAccuracy() <= 60f) {
                                stopNativeLocListener();
                            }
                        }
                        @Override public void onStatusChanged(String p, int s, Bundle e) {}
                        @Override public void onProviderEnabled(String p) {}
                        @Override public void onProviderDisabled(String p) {}
                    };
                    registerAllLocationProviders(lm, nativeLocListener, 1000L, 0f);
                    if (mainHandler != null) {
                        mainHandler.postDelayed(new Runnable() {
                            @Override
                            public void run() { stopNativeLocListener(); }
                        }, 10000L);
                    }
                }
            });
        }

        @JavascriptInterface
        @SuppressLint("MissingPermission")
        public void startLiveNativeTracking() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    liveTrackingRequested = true;
                    if (!hasLocationPermission()) {
                        requestLocationPermission();
                        return;
                    }
                    Location cached = getBestLastLocation();
                    if (cached != null && (System.currentTimeMillis() - cached.getTime()) <= 120000L) {
                        pushNativeLocationToJs(cached);
                    }
                    LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
                    if (lm == null) return;
                    stopLiveLocListener();
                    liveLocListener = new LocationListener() {
                        @Override
                        public void onLocationChanged(Location location) {
                            pushNativeLocationToJs(location);
                        }
                        @Override public void onStatusChanged(String p, int s, Bundle e) {}
                        @Override public void onProviderEnabled(String p) {}
                        @Override public void onProviderDisabled(String p) {}
                    };
                    registerAllLocationProviders(lm, liveLocListener, 2500L, 5f);
                }
            });
        }

        @JavascriptInterface
        public void stopLiveNativeTracking() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    liveTrackingRequested = false;
                    stopLiveLocListener();
                }
            });
        }

        @JavascriptInterface
        public void openLocationSettings() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                    } catch (Exception ignored) {}
                }
            });
        }
    }

    private void pushOtaProgress(final int pct, final String state, final String message) {
        if (web == null) return;
        final String safeMsg = message == null ? "" : message
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", " ");
        final String js = String.format(Locale.US,
                "if(window.__metroOnOtaProgress)window.__metroOnOtaProgress(%d,\"%s\",\"%s\");",
                pct, state, safeMsg);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web != null) web.evaluateJavascript(js, null);
            }
        });
    }

    private void launchApkInstaller(File apkFile) {
        if (apkFile == null || !apkFile.exists()) {
            pushOtaProgress(0, "error", "Downloaded APK file missing.");
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
                pendingInstallApk = apkFile;
                pushOtaProgress(100, "permission", "Allow 'Install unknown apps' for Metro Finding, then return.");
                Intent permIntent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()));
                permIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(permIntent);
                return;
            }
            pendingInstallApk = null;
            Uri contentUri = Uri.parse("content://" + getPackageName() + ".apkprovider/ota-update.apk");
            Intent installIntent = new Intent(Intent.ACTION_VIEW);
            installIntent.setDataAndType(contentUri, "application/vnd.android.package-archive");
            installIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(installIntent);
            pushOtaProgress(100, "installing", "Update installer opened — tap Update!");
        } catch (Exception e) {
            pushOtaProgress(0, "error", "Could not open installer: " + (e.getMessage() != null ? e.getMessage() : "unknown"));
        }
    }

    private void showNotification(String title, String body) {
        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder nb = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        nb.setContentTitle(title != null ? title : "Metro Finding")
                .setContentText(body != null ? body : "")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setAutoCancel(true);
        nm.notify(101, nb.build());
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        boolean locGranted = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (code == GeoClient.REQ_LOCATION && pendingCb != null) {
            pendingCb.invoke(pendingOrigin, locGranted, false);
            pendingCb = null;
        } else if (code == GeoClient.REQ_CAMERA && pendingCamReq != null) {
            boolean granted = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) pendingCamReq.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
            else pendingCamReq.deny();
            pendingCamReq = null;
        }
        if ((code == GeoClient.REQ_LOCATION || code == REQ_STARTUP) && web != null) {
            final String js = "if(window.__metroOnPermissionResult)window.__metroOnPermissionResult(" + (locGranted ? "true" : "false") + ");";
            web.post(new Runnable() {
                @Override
                public void run() {
                    if (web != null) web.evaluateJavascript(js, null);
                }
            });
        }
    }

    @Override
    protected void onPause() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        stopNativeLocListener();
        stopLiveLocListener();
        if (web != null) {
            web.evaluateJavascript("if(window.__metroOnPause)window.__metroOnPause();", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
            web.evaluateJavascript("if(window.__metroOnResume)window.__metroOnResume();", null);
        }
        if (liveTrackingRequested && new MetroBridge().hasLocationPermission()) {
            new MetroBridge().startLiveNativeTracking();
        }
        if (pendingInstallApk != null && pendingInstallApk.exists()) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getPackageManager().canRequestPackageInstalls()) {
                launchApkInstaller(pendingInstallApk);
            }
        }
    }

    @Override
    public void onBackPressed() {
        if (web != null) {
            web.evaluateJavascript("(window.__metroHandleBack ? window.__metroHandleBack() : false)",
                    new ValueCallback<String>() {
                        @Override
                        public void onReceiveValue(String value) {
                            if ("true".equals(value)) return;
                            if (web.canGoBack()) web.goBack();
                            else MainActivity.super.onBackPressed();
                        }
                    });
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        stopNativeLocListener();
        stopLiveLocListener();
        if (mainHandler != null) mainHandler.removeCallbacksAndMessages(null);
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (web != null) {
            web.destroy();
        }
        super.onDestroy();
    }
}
