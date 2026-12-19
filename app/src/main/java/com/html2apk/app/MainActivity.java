package com.html2apk.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity implements SensorEventListener {

    private static final int FILE_CHOOSER_REQ = 1001;
    private static final String START_URL = "file:///android_asset/index.html";

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private static final int PERM_REQ = 1002;
    private SensorManager sensorManager;
    private Sensor stepSensor;

    // Zachyti stahovanie suborov (a[download] s blob:/data: odkazom) a posle ich do Androidu
    private static final String DOWNLOAD_SHIM =
        "(function(){if(window.__h2a)return;window.__h2a=1;" +
        "function b64(h){" +
        " if(h.indexOf('data:')===0){var c=h.indexOf(',');var meta=h.substring(5,c);" +
        "  if(meta.indexOf(';base64')>=0)return h.substring(c+1);" +
        "  return btoa(unescape(encodeURIComponent(decodeURIComponent(h.substring(c+1)))));}" +
        " var x=new XMLHttpRequest();x.open('GET',h,false);" +
        " x.overrideMimeType('text/plain; charset=x-user-defined');x.send();" +
        " var s=x.responseText,out='',CH=8192;" +
        " for(var i=0;i<s.length;i+=CH){var part='';var end=Math.min(i+CH,s.length);" +
        "  for(var j=i;j<end;j++)part+=String.fromCharCode(s.charCodeAt(j)&255);out+=part;}" +
        " return btoa(out);}" +
        "function save(a){var h=a.href||'';" +
        " if(h.indexOf('blob:')!==0&&h.indexOf('data:')!==0)return false;" +
        " var n=a.getAttribute('download')||'subor';" +
        " try{Android.saveFile(b64(h),n);}catch(e){alert('Chyba pri ukladani: '+e);}return true;}" +
        "var oc=HTMLAnchorElement.prototype.click;" +
        "HTMLAnchorElement.prototype.click=function(){if(this.hasAttribute('download')&&save(this))return;return oc.apply(this,arguments);};" +
        "document.addEventListener('click',function(e){var a=e.target&&e.target.closest&&e.target.closest('a[download]');" +
        " if(a&&save(a)){e.preventDefault();e.stopPropagation();}},true);" +
        "})();";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);

        web.addJavascriptInterface(new Bridge(), "Android");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return handleUrl(req.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(Uri.parse(url));
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(DOWNLOAD_SHIM, null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent i = params.createIntent();
                i.addCategory(Intent.CATEGORY_OPENABLE);
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                // Niektore typy (napr. .rcvbp, .csv) Android nepozna – radsej povol vsetko
                boolean img = false;
                for (String t : params.getAcceptTypes()) if (t != null && t.startsWith("image")) img = true;
                i.setType(img ? "image/*" : "*/*");
                try {
                    startActivityForResult(i, FILE_CHOOSER_REQ);
                } catch (ActivityNotFoundException e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(START_URL);
        }
    }

    private boolean handleUrl(Uri uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme();
        if (scheme.equals("file") || scheme.equals("about") || scheme.equals("javascript")
                || scheme.equals("blob") || scheme.equals("data")) {
            return false;
        }
        // http(s), mailto:, tel: ... otvor v externej appke
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "Nemam cim otvorit: " + uri, Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    void js(final String code) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    @Override
    protected void onResume() {
        super.onResume();
        startSteps();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (sensorManager != null) sensorManager.unregisterListener(this);
        WidgetProvider.updateAll(this);
    }

    void startSteps() {
        if (!getSharedPreferences("steps", MODE_PRIVATE).getBoolean("on", false)) return;
        if (!StepStore.permitted(this)) return;
        if (sensorManager == null) sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager == null) return;
        if (stepSensor == null) stepSensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
        if (stepSensor != null) sensorManager.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_UI);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        int today = StepStore.update(this, e.values[0]);
        js("window.onSteps&&window.onSteps(" + today + ")");
    }

    @Override
    public void onAccuracyChanged(Sensor s, int a) { }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        for (int k = 0; k < perms.length; k++) {
            boolean ok = res.length > k && res[k] == PackageManager.PERMISSION_GRANTED;
            if (perms[k].endsWith("ACTIVITY_RECOGNITION") && ok) startSteps();
            js("window.onPerm&&window.onPerm(" + JSONObject.quote(perms[k]) + "," + ok + ")");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_REQ && fileCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int n = data.getClipData().getItemCount();
                    result = new Uri[n];
                    for (int k = 0; k < n; k++) result[k] = data.getClipData().getItemAt(k).getUri();
                } else if (data.getData() != null) {
                    result = new Uri[]{data.getData()};
                }
            }
            fileCallback.onReceiveValue(result);
            fileCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private class Bridge {
        @JavascriptInterface
        public String features() {
            SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE);
            boolean steps = sm != null && sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null;
            return "notify,scan,widget,share" + (steps ? ",steps" : "");
        }

        @JavascriptInterface
        public boolean hasPerm(String name) {
            if (Build.VERSION.SDK_INT < 23) return true;
            if (name.endsWith("POST_NOTIFICATIONS") && Build.VERSION.SDK_INT < 33) return true;
            if (name.endsWith("ACTIVITY_RECOGNITION") && Build.VERSION.SDK_INT < 29) return true;
            return checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestPerm(String name) {
            if (hasPerm(name)) { js("window.onPerm&&window.onPerm(" + JSONObject.quote(name) + ",true)"); return; }
            runOnUiThread(() -> requestPermissions(new String[]{name}, PERM_REQ));
        }

        @JavascriptInterface
        public void scheduleDaily(int id, int h, int m, String title, String text) {
            Alarms.daily(MainActivity.this, id, h, m, title, text);
        }

        @JavascriptInterface
        public void scheduleAt(int id, double when, String title, String text) {
            Alarms.at(MainActivity.this, id, (long) when, title, text);
        }

        @JavascriptInterface
        public void cancel(int id) { Alarms.cancel(MainActivity.this, id); }

        @JavascriptInterface
        public void cancelRange(int from, int to) { Alarms.cancelRange(MainActivity.this, from, to); }

        @JavascriptInterface
        public void testNotify(String title, String text) {
            ReminderReceiver.show(MainActivity.this, 999, title, text);
        }

        @JavascriptInterface
        public void setSteps(boolean on) {
            getSharedPreferences("steps", MODE_PRIVATE).edit().putBoolean("on", on).apply();
            Alarms.stepsSnapshot(MainActivity.this, on);
            runOnUiThread(() -> {
                if (on) startSteps();
                else if (sensorManager != null) sensorManager.unregisterListener(MainActivity.this);
            });
        }

        @JavascriptInterface
        public String getSteps() { return StepStore.json(MainActivity.this); }

        @JavascriptInterface
        public void updateWidget(String json) {
            try {
                JSONObject o = new JSONObject(json);
                getSharedPreferences("widget", MODE_PRIVATE).edit()
                    .putString("day", o.optString("day"))
                    .putInt("goal", o.optInt("goal")).putInt("eaten", o.optInt("eaten"))
                    .putInt("burn", o.optInt("burn")).putInt("water", o.optInt("water"))
                    .putInt("wgoal", o.optInt("wgoal", 8)).putInt("steps", o.optInt("steps"))
                    .apply();
                WidgetProvider.updateAll(MainActivity.this);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void scanBarcode() {
            runOnUiThread(() -> {
                try {
                    GmsBarcodeScannerOptions o = new GmsBarcodeScannerOptions.Builder()
                        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8,
                                Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                        .enableAutoZoom()
                        .build();
                    GmsBarcodeScanner sc = GmsBarcodeScanning.getClient(MainActivity.this, o);
                    sc.startScan()
                        .addOnSuccessListener(b -> js("window.onBarcode&&window.onBarcode(" +
                                JSONObject.quote(b.getRawValue() == null ? "" : b.getRawValue()) + ")"))
                        .addOnCanceledListener(() -> js("window.onBarcode&&window.onBarcode(null,'cancel')"))
                        .addOnFailureListener(e -> js("window.onBarcode&&window.onBarcode(null," +
                                JSONObject.quote(String.valueOf(e.getMessage())) + ")"));
                } catch (Throwable t) {
                    js("window.onBarcode&&window.onBarcode(null," + JSONObject.quote(String.valueOf(t.getMessage())) + ")");
                }
            });
        }

        @JavascriptInterface
        public void shareImage(String base64, String name, String text) {
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT < 29) { saveFile(base64, name); return; }
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "image/png");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Chudnutie");
                Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new Exception("MediaStore insert zlyhal");
                try (OutputStream os = getContentResolver().openOutputStream(uri)) { os.write(bytes); }
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("image/png");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                if (text != null && !text.isEmpty()) send.putExtra(Intent.EXTRA_TEXT, text);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> startActivity(Intent.createChooser(send, "Zdieľať report")));
            } catch (Exception e) {
                final String m = "Zdieľanie zlyhalo: " + e.getMessage();
                runOnUiThread(() -> Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show());
            }
        }

        @JavascriptInterface
        public void saveFile(String base64, String name) {
            String msg;
            try {
                byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
                String safe = name.replaceAll("[\\\\/:*?\"<>|]", "_");
                String ext = MimeTypeMap.getFileExtensionFromUrl(safe.replace(' ', '_'));
                String mime = ext == null ? null
                        : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase());
                if (mime == null) mime = "application/octet-stream";

                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, safe);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (uri == null) throw new Exception("MediaStore insert zlyhal");
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                        os.write(bytes);
                    }
                    msg = "Ulozene do Stiahnute: " + safe;
                } else {
                    File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    if (dir == null) dir = getFilesDir();
                    File f = new File(dir, safe);
                    try (FileOutputStream os = new FileOutputStream(f)) {
                        os.write(bytes);
                    }
                    msg = "Ulozene: " + f.getAbsolutePath();
                }
            } catch (Exception e) {
                msg = "Ulozenie zlyhalo: " + e.getMessage();
            }
            final String m = msg;
            runOnUiThread(() -> Toast.makeText(MainActivity.this, m, Toast.LENGTH_LONG).show());
        }
    }
}
