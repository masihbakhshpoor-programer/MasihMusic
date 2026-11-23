package com.masihbakhshpoor.masihmusic;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;

public class MainActivity extends Activity {
    private WebView webView;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private static final int PERM_REQUEST = 2002;
    private LocalAudioServer audioServer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);

        webView.addJavascriptInterface(new LibraryBridge(), "AndroidLibrary");
        webView.addJavascriptInterface(new MediaBridge(), "AndroidMedia");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && "api.deezer.com".equals(uri.getHost())) {
                    // Native fetch for Deezer: its API sends no CORS header, so a
                    // direct fetch from the page is blocked and trends fail.
                    try {
                        java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                                new java.net.URL(uri.toString()).openConnection();
                        conn.setConnectTimeout(15000);
                        conn.setReadTimeout(15000);
                        conn.setRequestProperty("User-Agent", "MasihMusic/1.4 Android");
                        java.io.InputStream in = conn.getInputStream();
                        java.util.Map<String, String> h = new java.util.HashMap<>();
                        h.put("Access-Control-Allow-Origin", "*");
                        h.put("Access-Control-Allow-Headers", "*");
                        return new WebResourceResponse("application/json", "utf-8", 200, "OK", h, in);
                    } catch (Exception e) {
                        return super.shouldInterceptRequest(view, request);
                    }
                }
                if (uri != null && "masih.local".equals(uri.getHost())) {
                    // https://masih.local/audio/<mediastore-id>
                    String path = uri.getPath();
                    if (path != null && path.startsWith("/audio/")) {
                        try {
                            long id = Long.parseLong(path.substring("/audio/".length()));
                            Uri contentUri = ContentUris.withAppendedId(
                                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                            InputStream in = getContentResolver().openInputStream(contentUri);
                            String mime = getContentResolver().getType(contentUri);
                            if (mime == null) mime = "audio/mpeg";
                            return new WebResourceResponse(mime, null, in);
                        } catch (Exception e) {
                            return new WebResourceResponse("text/plain", "utf-8", null);
                        }
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("audio/*");
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(Intent.createChooser(intent, "Choose audio"), FILE_CHOOSER_REQUEST);
                return true;
            }
        });

        audioServer = new LocalAudioServer(getContentResolver());
        audioServer.start();
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(controlReceiver,
                    new android.content.IntentFilter(ControlRelay.INTERNAL_ACTION),
                    RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(controlReceiver,
                    new android.content.IntentFilter(ControlRelay.INTERNAL_ACTION));
        }
        requestAudioPermissionIfNeeded();
        requestNotificationPermissionIfNeeded();
        handleControlIntent(getIntent());
        webView.loadUrl("file:///android_asset/index.html");
    }

    private String audioPermission() {
        return Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERM_REQUEST);
        }
    }

    private void requestAudioPermissionIfNeeded() {
        if (checkSelfPermission(audioPermission()) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{audioPermission()}, PERM_REQUEST);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERM_REQUEST && webView != null) {
            webView.evaluateJavascript(
                    "if(window.onAudioPermissionResult)window.onAudioPermissionResult();", null);
        }
    }

    public class LibraryBridge {
        @JavascriptInterface
        public boolean hasPermission() {
            return checkSelfPermission(audioPermission()) == PackageManager.PERMISSION_GRANTED;
        }

        @JavascriptInterface
        public void requestPermission() {
            runOnUiThread(() -> requestAudioPermissionIfNeeded());
        }

        // Returns JSON array: [{id,title,artist,album,duration,url}]
        @JavascriptInterface
        public String getLocalSongs() {
            JSONArray arr = new JSONArray();
            if (!hasPermission()) return arr.toString();
            String[] proj = {
                    MediaStore.Audio.Media._ID,
                    MediaStore.Audio.Media.TITLE,
                    MediaStore.Audio.Media.ARTIST,
                    MediaStore.Audio.Media.ALBUM,
                    MediaStore.Audio.Media.DURATION
            };
            String sel = MediaStore.Audio.Media.IS_MUSIC + " != 0";
            try (Cursor c = getContentResolver().query(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, sel, null,
                    MediaStore.Audio.Media.TITLE + " ASC")) {
                if (c != null) {
                    while (c.moveToNext()) {
                        long id = c.getLong(0);
                        JSONObject o = new JSONObject();
                        o.put("id", id);
                        o.put("title", c.getString(1) == null ? "" : c.getString(1));
                        o.put("artist", c.getString(2) == null ? "" : c.getString(2));
                        o.put("album", c.getString(3) == null ? "" : c.getString(3));
                        o.put("duration", c.getLong(4) / 1000);
                        String base = audioServer != null ? audioServer.baseUrl() : null;
                        o.put("url", base != null ? base + "/audio/" + id : "https://masih.local/audio/" + id);
                        arr.put(o);
                    }
                }
            } catch (Exception ignored) {
            }
            return arr.toString();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleControlIntent(intent);
    }

    private void handleControlIntent(Intent intent) {
        // Controls now arrive via the ControlRelay internal broadcast below.
    }

    private final android.content.BroadcastReceiver controlReceiver =
            new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context context, Intent intent) {
                    String control = intent.getStringExtra(MediaService.EXTRA_CONTROL);
                    if (control != null && webView != null) {
                        webView.evaluateJavascript(
                                "if(window.onMediaControl)window.onMediaControl('"
                                        + control + "');", null);
                    }
                }
            };

    public class MediaBridge {
        @JavascriptInterface
        public void update(String title, String artist, boolean playing) {
            Intent i = new Intent(MainActivity.this, MediaService.class);
            i.setAction(MediaService.ACTION_UPDATE);
            i.putExtra("title", title);
            i.putExtra("artist", artist);
            i.putExtra("playing", playing);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        }

        @JavascriptInterface
        public void clear() {
            Intent i = new Intent(MainActivity.this, MediaService.class);
            i.setAction(MediaService.ACTION_STOP);
            startService(i);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && filePathCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null) {
                if (data.getClipData() != null) {
                    int count = data.getClipData().getItemCount();
                    results = new Uri[count];
                    for (int i = 0; i < count; i++) results[i] = data.getClipData().getItemAt(i).getUri();
                } else if (data.getData() != null) {
                    results = new Uri[]{ data.getData() };
                }
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}
