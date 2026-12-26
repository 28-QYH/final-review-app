package com.finalreview.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.JsResult;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

public class MainActivity extends Activity {

    private static final String HOST = "appassets.local";
    private static final String START_URL = "https://" + HOST + "/index.html";
    private static final String PREFS = "webstore";

    // 应用内更新：GitHub Release 的 latest 资产
    private static final String UPDATE_MANIFEST_URL =
            "https://github.com/28-QYH/final-review-app/releases/latest/download/latest.json";
    private static final String UPDATE_APK_BASE =
            "https://github.com/28-QYH/final-review-app/releases/latest/download/";

    // 学习存档键：WebView 的 localStorage 之外，再镜像一份到 SharedPreferences 兜底
    private static final String STORE_KEYS_JS = "['xs-bk-v2','en-rev-v1','finalreview.last']";
    private static final String STORE_JS =
            "(function(){try{"
            + "var A=window.AndroidApp;if(!A||!A.getPref)return;"
            + "var K=" + STORE_KEYS_JS + ";"
            + "for(var i=0;i<K.length;i++){var k=K[i],n=null,l=null;"
            + "try{n=A.getPref(k);}catch(e){}try{l=localStorage.getItem(k);}catch(e){}"
            + "if(n&&!l){try{localStorage.setItem(k,n);}catch(e){}}"
            + "else if(l&&l!==n){try{A.setPref(k,l);}catch(e){}}}"
            + "var o=Storage.prototype.setItem;"
            + "Storage.prototype.setItem=function(kk,vv){o.call(this,kk,vv);"
            + "try{if(K.indexOf(kk)>=0)A.setPref(kk,String(vv));}catch(e){}};"
            + "}catch(e){}})();";

    private WebView webView;
    private boolean autoUpdateChecked = false;
    private boolean downloading = false;
    private File pendingInstallApk = null;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        applyBar("#f4eee1");

        webView = new WebView(this);
        webView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webView.setBackgroundColor(Color.parseColor("#f4eee1"));
        setContentView(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                boolean pdfPage = url != null && url.contains("/pdf/") && url.endsWith(".html");
                configureZoom(pdfPage);
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (url == null || !HOST.equals(url.getHost())) {
                    return null;
                }
                String path = url.getPath();
                if ("/__store.js".equals(path)) {
                    return noStore(new WebResourceResponse("application/javascript", "UTF-8",
                            stream(STORE_JS)));
                }
                String asset = (path == null || path.isEmpty() || "/".equals(path))
                        ? "www/index.html"
                        : "www" + path;
                try {
                    if (asset.endsWith(".html")) {
                        String html = new String(readAll(getAssets().open(asset)), StandardCharsets.UTF_8);
                        String tag = "<script src=\"/__store.js\"></script>";
                        int at = html.indexOf("<head>");
                        html = at >= 0
                                ? html.substring(0, at + 6) + tag + html.substring(at + 6)
                                : tag + html;
                        return noStore(new WebResourceResponse("text/html", "UTF-8", stream(html)));
                    }
                    InputStream in = getAssets().open(asset);
                    return noStore(new WebResourceResponse(mimeOf(asset), "UTF-8", in));
                } catch (IOException e) {
                    return null;
                }
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if (url != null && HOST.equals(url.getHost())) {
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, url));
                } catch (Exception ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(BRIDGE_JS, null);
                if (!autoUpdateChecked && url != null
                        && (url.equals(START_URL) || url.equals("https://" + HOST + "/"))) {
                    autoUpdateChecked = true;
                    view.postDelayed(() -> checkForUpdate(false), 1200);
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("好的", (d, w) -> result.confirm())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setMessage(message)
                        .setPositiveButton("确定", (d, w) -> result.confirm())
                        .setNegativeButton("取消", (d, w) -> result.cancel())
                        .setOnCancelListener(d -> result.cancel())
                        .show();
                return true;
            }
        });

        webView.addJavascriptInterface(new Bridge(), "AndroidApp");
        webView.loadUrl(START_URL);
    }

    private static WebResourceResponse noStore(WebResourceResponse response) {
        response.setResponseHeaders(Collections.singletonMap("Cache-Control", "no-store"));
        return response;
    }

    private static ByteArrayInputStream stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return bos.toByteArray();
        } finally {
            in.close();
        }
    }

    private static String mimeOf(String asset) {
        String a = asset.toLowerCase();
        if (a.endsWith(".html")) return "text/html";
        if (a.endsWith(".js")) return "application/javascript";
        if (a.endsWith(".css")) return "text/css";
        if (a.endsWith(".webp")) return "image/webp";
        if (a.endsWith(".png")) return "image/png";
        if (a.endsWith(".jpg") || a.endsWith(".jpeg")) return "image/jpeg";
        if (a.endsWith(".svg")) return "image/svg+xml";
        if (a.endsWith(".json")) return "application/json";
        if (a.endsWith(".woff2")) return "font/woff2";
        return "application/octet-stream";
    }

    private void configureZoom(boolean on) {
        WebSettings s = webView.getSettings();
        s.setSupportZoom(on);
        s.setBuiltInZoomControls(on);
        s.setDisplayZoomControls(false);
    }

    // 注入所有页面：按页面路径 / meta theme-color 设置状态栏与导航栏
    private static final String BRIDGE_JS =
            "(function(){try{"
            + "var p=location.pathname,c=null;"
            + "if(/\\/c\\.html$/.test(p)){c='#123f36';}"
            + "else if(/(\\/|\\/index\\.html|\\/xis\\.html|\\/eng\\.html)$/.test(p)){c='#f4eee1';}"
            + "else{var m=document.querySelector('meta[name=\"theme-color\"]');if(m)c=m.getAttribute('content');}"
            + "if(c)AndroidApp.setBar(c);"
            + "}catch(e){}})();";

    private class Bridge {
        @JavascriptInterface
        public void setBar(final String hex) {
            runOnUiThread(() -> applyBar(hex));
        }

        @JavascriptInterface
        public void toast(final String message) {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show());
        }

        @JavascriptInterface
        public String getPref(String key) {
            SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
            return sp.getString(key, null);
        }

        @JavascriptInterface
        public void setPref(String key, String value) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(key, value).commit();
        }

        @JavascriptInterface
        public void checkUpdate() {
            checkForUpdate(true);
        }

        @JavascriptInterface
        public String getAppVersion() {
            return versionName();
        }
    }

    /* ---------- 应用内更新：检查 → 下载 → 调起系统安装 ---------- */

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private long versionCode() {
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    private void toastShort(final String msg) {
        runOnUiThread(() -> Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show());
    }

    private void checkForUpdate(final boolean manual) {
        if (manual && downloading) {
            toastShort("正在下载更新，请稍候");
            return;
        }
        new Thread(() -> {
            try {
                JSONObject o = new JSONObject(fetchText(UPDATE_MANIFEST_URL));
                int newCode = o.optInt("versionCode", 0);
                final String newName = o.optString("versionName", "");
                final String apkName = o.optString("apk", "");
                final String notes = o.optString("notes", "");
                if (newCode > versionCode() && apkName.length() > 0) {
                    runOnUiThread(() -> showUpdateDialog(newName, notes, apkName));
                } else if (manual) {
                    toastShort("已是最新版本 v" + versionName());
                }
            } catch (Exception e) {
                if (manual) toastShort("检查更新失败，请检查网络后重试");
            }
        }, "update-check").start();
    }

    private void showUpdateDialog(final String name, final String notes, final String apkName) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("发现新版本 v" + name)
                .setMessage((notes.isEmpty() ? "有新的版本可用。" : notes) + "\n\n是否现在下载并安装？")
                .setPositiveButton("立即更新", (d, w) -> downloadAndInstall(apkName))
                .setNegativeButton("稍后", null)
                .show();
    }

    private void downloadAndInstall(final String apkName) {
        if (downloading) return;
        downloading = true;
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(pad, pad, pad, pad);
        box.addView(bar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("正在下载更新…")
                .setView(box)
                .setCancelable(false)
                .create();
        dlg.show();
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = openFollowing(UPDATE_APK_BASE + apkName, 15000);
                long total = conn.getContentLengthLong();
                File tmp = new File(getCacheDir(), "update.apk.part");
                File out = new File(getCacheDir(), "update.apk");
                try (InputStream in = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    long done = 0;
                    int lastPct = -1;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            int pct = (int) (done * 100 / total);
                            if (pct != lastPct) {
                                lastPct = pct;
                                final int p = pct;
                                runOnUiThread(() -> {
                                    if (bar.isIndeterminate()) {
                                        bar.setIndeterminate(false);
                                        bar.setMax(100);
                                    }
                                    bar.setProgress(p);
                                });
                            }
                        }
                    }
                }
                if (tmp.length() < 100000) throw new IOException("bad apk size");
                if (out.exists()) out.delete();
                if (!tmp.renameTo(out)) throw new IOException("rename failed");
                runOnUiThread(() -> {
                    try { dlg.dismiss(); } catch (Exception ignored) {}
                    downloading = false;
                    installApk(out);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    try { dlg.dismiss(); } catch (Exception ignored) {}
                    downloading = false;
                    toastShort("下载更新失败，请稍后重试");
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "update-download").start();
    }

    private void installApk(final File apk) {
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            pendingInstallApk = apk;
            new AlertDialog.Builder(this)
                    .setTitle("需要开启安装权限")
                    .setMessage("系统需要允许「期末复习」安装未知应用（一次性设置），开启后返回即可继续更新。")
                    .setPositiveButton("去开启", (d, w) -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                    Uri.parse("package:" + getPackageName())));
                        } catch (Exception e) {
                            toastShort("无法打开设置，请手动允许本应用「安装未知应用」");
                        }
                    })
                    .setNegativeButton("取消", null)
                    .show();
            return;
        }
        startInstallSession(apk);
    }

    private void startInstallSession(final File apk) {
        if (apk == null || !apk.exists()) {
            toastShort("安装包不存在，请重新检查更新");
            return;
        }
        try {
            PackageInstaller pi = getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(getPackageName());
            params.setSize(apk.length());
            int id = pi.createSession(params);
            PackageInstaller.Session session = pi.openSession(id);
            try {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream os = session.openWrite("base.apk", 0, apk.length())) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        os.write(buf, 0, n);
                    }
                    session.fsync(os);
                }
                Intent intent = new Intent(this, InstallResultReceiver.class);
                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 31) {
                    flags |= PendingIntent.FLAG_MUTABLE;
                }
                PendingIntent result = PendingIntent.getBroadcast(this, id, intent, flags);
                session.commit(result.getIntentSender());
            } finally {
                session.close();
            }
            apk.delete();
            toastShort("请在系统弹窗中确认安装");
        } catch (Exception e) {
            toastShort("启动安装失败，请稍后重试");
        }
    }

    private static HttpURLConnection openFollowing(String url, int timeoutMs) throws IOException {
        String cur = url;
        for (int hop = 0; hop < 8; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setRequestProperty("User-Agent", "FinalReviewApp");
            c.setRequestProperty("Accept", "application/json, */*");
            int code = c.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("redirect without location");
                cur = new URL(new URL(cur), loc).toString();
                continue;
            }
            if (code >= 200 && code < 300) return c;
            c.disconnect();
            throw new IOException("HTTP " + code);
        }
        throw new IOException("too many redirects");
    }

    private static String fetchText(String url) throws IOException {
        HttpURLConnection c = openFollowing(url, 10000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bos.write(buf, 0, n);
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }

    private void applyBar(String hex) {
        int color;
        try {
            color = Color.parseColor(hex);
        } catch (Exception e) {
            return;
        }
        boolean dark = isDark(color);
        Window window = getWindow();
        window.setStatusBarColor(color);
        window.setNavigationBarColor(color);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (!dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        window.getDecorView().setSystemUiVisibility(flags);
    }

    private static boolean isDark(int color) {
        double r = Color.red(color) / 255.0;
        double g = Color.green(color) / 255.0;
        double b = Color.blue(color) / 255.0;
        return (0.299 * r + 0.587 * g + 0.114 * b) < 0.55;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) {
            webView.onPause();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) {
            webView.onResume();
        }
        if (pendingInstallApk != null
                && (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls())) {
            File apk = pendingInstallApk;
            pendingInstallApk = null;
            startInstallSession(apk);
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
