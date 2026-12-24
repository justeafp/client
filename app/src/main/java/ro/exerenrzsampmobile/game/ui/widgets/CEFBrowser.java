package ro.exerenrzsampmobile.game.ui.widgets;
/* @exrn:id-exeren-core */

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.os.Build;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONObject;

import ro.exerenrzsampmobile.game.SAMP;


@SuppressLint("SetJavaScriptEnabled")
public class CEFBrowser {
    private static final String TAG = "CEFBrowser";

    /* Shim bergaya nova-cef: window.cef.on(nama, fn) dan window.cef.emit(nama, ...args).
     * Event dari native masuk lewat window.__cefDispatch(nama, jsonArgs). */
    private static final String CEF_SHIM_JS =
            "(function(){if(window.cef)return;var h={};" +
            "window.cef={on:function(n,f){(h[n]=h[n]||[]).push(f);}," +
            "emit:function(n){var a=Array.prototype.slice.call(arguments,1);" +
            "if(window.SampCEF&&SampCEF.triggerEvent)SampCEF.triggerEvent(String(n),JSON.stringify(a));}};" +
            "window.__cefDispatch=function(n,j){var a=[];try{a=JSON.parse(j)||[];}catch(e){}" +
            "var l=h[n]||[];for(var i=0;i<l.length;i++){try{l[i].apply(null,a);}catch(e){}}};})();";

    
    public static class CEFWebView extends WebView {
        private boolean isInteractive = false;

        public CEFWebView(Context context) {
            super(context);
        }

        public void setInteractive(boolean interactive) {
            this.isInteractive = interactive;
            setFocusable(interactive);
            setFocusableInTouchMode(interactive);
            setClickable(interactive);
            setLongClickable(interactive);
            if (!interactive) {
                clearFocus();
            }
        }

        public boolean isInteractive() {
            return isInteractive;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (!isInteractive) {
                // Jika sedang non-interactive (misal BBMusic minimize floating badge di pojok kanan atas):
                // Cek apakah sentuhan mengenai badge di pojok kanan atas:
                // Posisi badge: right: 20px, top: 20px, width: ~280dp, height: ~60dp
                int w = getWidth();
                if (w > 0 && event != null) {
                    float x = event.getX();
                    float y = event.getY();
                    float density = getResources().getDisplayMetrics().density;
                    float badgeWidth = 320.0f * density;
                    float badgeHeight = 90.0f * density;
                    if (x >= (w - badgeWidth) && y <= badgeHeight) {
                        return super.onTouchEvent(event);
                    }
                }
                return false; // Tembus ke game / textdraw
            }
            return super.onTouchEvent(event);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (!isInteractive) {
                int w = getWidth();
                if (w > 0 && event != null) {
                    float x = event.getX();
                    float y = event.getY();
                    float density = getResources().getDisplayMetrics().density;
                    float badgeWidth = 320.0f * density;
                    float badgeHeight = 90.0f * density;
                    if (x >= (w - badgeWidth) && y <= badgeHeight) {
                        return super.dispatchTouchEvent(event);
                    }
                }
                return false; // Tembus ke game / textdraw / tombol chat
            }
            return super.dispatchTouchEvent(event);
        }

        @Override
        public boolean onGenericMotionEvent(MotionEvent event) {
            if (!isInteractive) {
                return false;
            }
            return super.onGenericMotionEvent(event);
        }

        @Override
        public boolean onHoverEvent(MotionEvent event) {
            if (!isInteractive) {
                return false;
            }
            return super.onHoverEvent(event);
        }
    }

    private final SAMP samp;
    private CEFWebView webView = null;
    private boolean isVisible = false;
    private boolean isInteractive = false;

    /** Listener ke UI.java agar bisa forward event ke native */
    public interface Listener {
        void onCEFEvent(String eventName, String eventData);
    }

    private final Listener listener;

    public CEFBrowser(SAMP samp, Listener listener) {
        this.samp = samp;
        this.listener = listener;
    }

    /**
     * Memastikan WebView sudah ter-inisialisasi (hanya dipanggil di UI thread)
     */
    @SuppressLint("ClickableViewAccessibility")
    private void ensureWebView() {
        if (webView != null) return;
        try {
            webView = new CEFWebView(samp);
            webView.setInteractive(isInteractive);

                        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

            WebSettings ws = webView.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
            ws.setAllowFileAccess(true);
            ws.setAllowFileAccessFromFileURLs(true);
            ws.setAllowUniversalAccessFromFileURLs(true);
            ws.setMediaPlaybackRequiresUserGesture(false);
            ws.setCacheMode(WebSettings.LOAD_DEFAULT);
            ws.setRenderPriority(WebSettings.RenderPriority.HIGH);
            ws.setSaveFormData(false);
            ws.setSavePassword(false);
            ws.setGeolocationEnabled(false);
            ws.setDatabaseEnabled(false);
            ws.setSupportZoom(false);
            ws.setBuiltInZoomControls(false);
            ws.setDisplayZoomControls(false);

                        webView.setBackgroundColor(Color.TRANSPARENT);

                        webView.addJavascriptInterface(new SampCEFInterface(), "SampCEF");

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                    super.onPageStarted(view, url, favicon);
                    view.evaluateJavascript(CEF_SHIM_JS, null);
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    Log.d(TAG, "CEF page loaded: " + url);
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    // Paksa semua navigasi http(s) tetap di dalam WebView ini
                    // (mode web-to-apk). Tanpa ini, tautan bisa mencoba membuka
                    // aplikasi eksternal / browser.
                    if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                        view.loadUrl(url);
                        return true;
                    }
                    return false;
                }
            });

                        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            );

            ViewGroup rootView = (ViewGroup) samp.findViewById(android.R.id.content);
            if (rootView != null) {
                webView.setLayoutParams(lp);
                webView.setVisibility(View.GONE);
                rootView.addView(webView);
                Log.i(TAG, "CEFBrowser CEFWebView attached (interactive=" + isInteractive + ")");
            } else {
                Log.e(TAG, "Root view not found, CEFBrowser not attached.");
            }
        } catch (Throwable e) {
            Log.e(TAG, "Error in ensureWebView: " + e.getMessage());
            webView = null;
        }
    }

    /**
     * Pre-warm WebView saat UI dibuat (selama loading screen),
     * agar saat CEF HUD muncul pertama kali tidak ada frame hitch / lag drop sama sekali.
     */
    public void prewarm() {
        samp.runOnUiThread(() -> {
            try {
                ensureWebView();
                if (webView != null) {
                    webView.loadUrl("file:///android_asset/cef/hud.html");
                }
            } catch (Throwable e) {
                Log.w(TAG, "CEF prewarm error: " + e.getMessage());
            }
        });
    }

    /**
     * Set mode interaktif (true = bisa diklik, false = tembus sentuhan / HUD mode)
     */
    public void setInteractive(final boolean interactive) {
        this.isInteractive = interactive;
        samp.runOnUiThread(() -> {
            if (webView != null) {
                webView.setInteractive(interactive);
                Log.i(TAG, "CEF setInteractive: " + interactive);
            }
        });
    }

    public boolean isInteractive() {
        return isInteractive;
    }

    /**
     * Tampilkan browser dengan HTML dari file assets (misal: "cef/hud.html")
     */
    public void showBrowser(final String assetPath, final String jsonData) {
        samp.runOnUiThread(() -> {
            try {
                // Cek apakah data meminta mode interaktif (default: false untuk HUD)
                boolean interactive = jsonData != null && (
                        jsonData.contains("\"interactive\":true") ||
                        jsonData.contains("\"interactive\": true") ||
                        jsonData.contains("\"interactive\":1")
                );
                this.isInteractive = interactive;

                ensureWebView();
                if (webView == null) return;

                webView.setInteractive(interactive);

                String resolvedPath = assetPath;
                if (resolvedPath != null && resolvedPath.startsWith("http://cef/")) {
                    String rest = resolvedPath.substring("http://cef/".length());
                    if (!isSafeCefPath(rest)) {
                        Log.e(TAG, "showBrowser: path resource ditolak");
                        return;
                    }
                    resolvedPath = "cef/" + rest;
                }
                if (!resolvedPath.startsWith("cef/") && !resolvedPath.contains("/")) {
                    try {
                        String[] cefList = samp.getAssets().list("cef");
                        if (cefList != null) {
                            for (String item : cefList) {
                                if (item.equalsIgnoreCase(resolvedPath)) {
                                    resolvedPath = "cef/" + item;
                                    break;
                                }
                            }
                        }
                    } catch (Exception ignored) {}
                }

                String url = "file:///android_asset/" + resolvedPath;
                webView.setTag(jsonData);
                webView.loadUrl(url);
                webView.setVisibility(View.VISIBLE);
                isVisible = true;
                Log.i(TAG, "CEF showBrowser: " + assetPath + " (interactive=" + interactive + ")");
            } catch (Throwable e) {
                Log.e(TAG, "showBrowser error: " + e.getMessage());
            }
        });
    }

    /**
     * Tampilkan browser dari HTML string langsung (inline)
     */
    public void showBrowserHTML(final String html, final String jsonData) {
        samp.runOnUiThread(() -> {
            try {
                boolean interactive = jsonData != null && (
                        jsonData.contains("\"interactive\":true") ||
                        jsonData.contains("\"interactive\": true") ||
                        jsonData.contains("\"interactive\":1")
                );
                this.isInteractive = interactive;

                ensureWebView();
                if (webView == null) return;

                webView.setInteractive(interactive);

                String injected = "<script>" + CEF_SHIM_JS + "</script><script>window.sampData=" + jsonData + ";</script>" + html;
                webView.loadDataWithBaseURL(
                        "file:///android_asset/cef/",
                        injected,
                        "text/html",
                        "UTF-8",
                        null
                );
                webView.setVisibility(View.VISIBLE);
                isVisible = true;
                Log.i(TAG, "CEF showBrowserHTML (inline, interactive=" + interactive + ")");
            } catch (Throwable e) {
                Log.e(TAG, "showBrowserHTML error: " + e.getMessage());
            }
        });
    }

    /**
     * Eksekusi JavaScript di halaman yang sedang tampil
     */
    public void executeJS(final String jsCode) {
        samp.runOnUiThread(() -> {
            if (webView == null || !isVisible) return;
            try {
                webView.evaluateJavascript(jsCode, null);
            } catch (Throwable e) {
                Log.e(TAG, "executeJS error: " + e.getMessage());
            }
        });
    }

    /**
     * Update data HUD tanpa reload halaman
     */
    public void updateData(final String jsonData) {
        if (!isVisible || webView == null) return;
        String escaped = jsonData.replace("\\", "\\\\").replace("'", "\\'");
        executeJS("if(typeof window.onSampData==='function'){window.onSampData('" + escaped + "');}");
    }

    /**
     * Sembunyikan browser
     */
    public void hideBrowser() {
        samp.runOnUiThread(() -> {
            if (webView == null) return;
            webView.setVisibility(View.GONE);
            isVisible = false;
            setInteractive(false);
            Log.i(TAG, "CEF hideBrowser");
        });
    }

    /**
     * Destroy WebView sepenuhnya saat game ditutup
     */
    public void destroy() {
        samp.runOnUiThread(() -> {
            if (webView != null) {
                try {
                    ViewGroup parent = (ViewGroup) webView.getParent();
                    if (parent != null) {
                        parent.removeView(webView);
                    }
                    webView.stopLoading();
                    webView.destroy();
                } catch (Throwable e) {
                    Log.e(TAG, "destroy error: " + e.getMessage());
                }
                webView = null;
                isVisible = false;
                Log.i(TAG, "CEF destroyed");
            }
        });
    }

    /** Kirim event ke window.cef.on(nama, ...) pada halaman yang sedang tampil. */
    public void dispatchEvent(final String name, final String argsJson) {
        if (name == null || !name.matches("[A-Za-z0-9_:.\\-]{1,64}")) return;
        String json = (argsJson == null || argsJson.isEmpty()) ? "[]" : argsJson;
        executeJS("if(window.__cefDispatch)window.__cefDispatch(" + JSONObject.quote(name) + "," + JSONObject.quote(json) + ");");
    }

    /** Path resource hanya boleh huruf, angka, '_', '-', '.', '/' dan tanpa '..'. */
    private static boolean isSafeCefPath(String p) {
        return p != null && p.matches("[A-Za-z0-9_\\-./]{1,256}") && !p.contains("..") && !p.startsWith("/");
    }

    public boolean isVisible() {
        return isVisible;
    }

    

    private class SampCEFInterface {

        @JavascriptInterface
        public void triggerEvent(String eventName, String eventData) {
            Log.i(TAG, "CEF triggerEvent: " + eventName + " -> " + eventData);
            if (listener != null) {
                samp.runOnUiThread(() -> listener.onCEFEvent(eventName, eventData));
            }
        }

        /**
         * Mengatur mode interaktif dari JavaScript
         * Contoh di HTML: window.SampCEF.setInteractive(true);
         */
        @JavascriptInterface
        public void setInteractive(boolean interactive) {
            Log.i(TAG, "CEF setInteractive from JS: " + interactive);
            CEFBrowser.this.setInteractive(interactive);
        }

        @JavascriptInterface
        public void close() {
            Log.i(TAG, "CEF close() called from JS");
            hideBrowser();
        }

        @JavascriptInterface
        public String getClientVersion() {
            return "ExSAMP-1.0";
        }

        @JavascriptInterface
        public String getInitialData() {
            if (webView != null && webView.getTag() instanceof String) {
                return (String) webView.getTag();
            }
            return "{}";
        }
    }
}
