package ro.exerenrzsampmobile.game.ui.widgets;
/* @exrn:id-exeren-core */

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import ro.exerenrzsampmobile.game.SAMP;


@SuppressLint("SetJavaScriptEnabled")
public class CEFBrowser {
    private static final String TAG = "CEFBrowser";
    private static final String DEFAULT_ID = CefUrlPolicy.DEFAULT_ID;

    private static final String CEF_SHIM_JS =
            "(function(){if(window.cef&&window.cef.__exsamp)return;var h={};" +
            "function toArgs(a){var o=[];for(var i=0;i<a.length;i++){o.push(a[i]);}return o;}" +
            "function emit(n){var a=toArgs(Array.prototype.slice.call(arguments,1));" +
            "if(window.SampCEF&&SampCEF.triggerEvent)SampCEF.triggerEvent(String(n),JSON.stringify(a));}" +
            "window.cef={__exsamp:true,on:function(n,f){if(typeof f==='function'){(h[n]=h[n]||[]).push(f);}}," +
            "off:function(n,f){var l=h[n];if(!l)return;for(var i=l.length-1;i>=0;i--){if(l[i]===f)l.splice(i,1);}}," +
            "emit:emit,call:emit,send:emit," +
            "set_focus:function(f){if(window.SampCEF&&SampCEF.setInteractive)SampCEF.setInteractive(!!f);}," +
            "hide:function(){if(window.SampCEF&&SampCEF.close)SampCEF.close();}};" +
            "window.ompCef={emit:emit,on:window.cef.on,off:window.cef.off," +
            "set_focus:window.cef.set_focus,hide:window.cef.hide};" +
            "window.cefSendEvent=function(n,d){if(window.SampCEF&&SampCEF.triggerEvent){" +
            "SampCEF.triggerEvent(String(n),typeof d==='string'?d:JSON.stringify(d===undefined?[]:[d]));}};" +
            "window.__cefDispatch=function(n,j){var a=[];try{a=JSON.parse(j)||[];}catch(e){}" +
            "var l=h[n]||[];for(var i=0;i<l.length;i++){try{l[i].apply(null,a);}catch(e){}}};})();";

    public static class CEFWebView extends WebView {
        private boolean isInteractive = false;
        private boolean badgeTouch = false;

        public CEFWebView(Context context) {
            super(context);
        }

        public void setInteractive(boolean interactive) {
            this.isInteractive = interactive;
            setFocusable(interactive);
            setFocusableInTouchMode(interactive);
            setClickable(interactive);
            setLongClickable(interactive);
            if (interactive) {
                requestFocus();
            } else {
                clearFocus();
            }
        }

        public void setBadgeTouch(boolean badgeTouch) {
            this.badgeTouch = badgeTouch;
        }

        public boolean isInteractive() {
            return isInteractive;
        }

        private boolean isInBadgeZone(MotionEvent event) {
            if (!badgeTouch) return false;
            int w = getWidth();
            if (w <= 0 || event == null) return false;
            float x = event.getX();
            float y = event.getY();
            float density = getResources().getDisplayMetrics().density;
            float badgeWidth = 320.0f * density;
            float badgeHeight = 90.0f * density;
            return x >= (w - badgeWidth) && y <= badgeHeight;
        }

        private boolean shouldHandleTouch(MotionEvent event) {
            return isInteractive || isInBadgeZone(event);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            return shouldHandleTouch(event) && super.onTouchEvent(event);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            return shouldHandleTouch(event) && super.dispatchTouchEvent(event);
        }

        @Override
        public boolean onGenericMotionEvent(MotionEvent event) {
            return isInteractive && super.onGenericMotionEvent(event);
        }

        @Override
        public boolean onHoverEvent(MotionEvent event) {
            return isInteractive && super.onHoverEvent(event);
        }
    }

    private static class BrowserOptions {
        String id = DEFAULT_ID;
        CefOwner owner = CefOwner.FA;
        boolean interactive = false;
        boolean hidden = false;
        boolean badgeTouch = false;
        boolean hasBadgeTouch = false;
        int x = -1;
        int y = -1;
        int w = -1;
        int h = -1;
    }

    private static class BrowserInstance {
        final String id;
        final CefOwner owner;
        final CEFWebView webView;
        boolean visible = false;
        boolean interactive = false;
        volatile int generation = 0;
        volatile String lastData = "{}";

        BrowserInstance(String id, CefOwner owner, CEFWebView webView) {
            this.id = id;
            this.owner = owner;
            this.webView = webView;
        }
    }

    private final SAMP samp;
    private final Map<String, BrowserInstance> browsers = new ConcurrentHashMap<>();
    private volatile String activeId = null;
    private volatile int sessionGeneration = 0;

    public interface Listener {
        void onCEFEvent(String eventName, String eventData);

        default void onOmpCefEmit(String browserId, String eventName, String argsJson) {
        }

        default void onOmpCefBrowserCreateResult(String browserId, boolean success, int code, String reason) {
        }
    }

    private final Listener listener;
    private volatile OmpCefResourceCache ompCefResources;

    public CEFBrowser(SAMP samp, Listener listener) {
        this.samp = samp;
        this.listener = listener;
    }

    public void setOmpCefResources(OmpCefResourceCache resources) {
        this.ompCefResources = resources;
    }

    private static boolean optFlexibleBool(JSONObject obj, String key, boolean fallback) {
        if (obj == null || !obj.has(key)) return fallback;
        Object value = obj.opt(key);
        if (value instanceof Boolean) return (Boolean) value;
        if (value instanceof Number) return ((Number) value).intValue() != 0;
        if (value instanceof String) {
            String s = ((String) value).trim();
            return s.equalsIgnoreCase("true") || s.equals("1") || s.equalsIgnoreCase("yes");
        }
        return fallback;
    }

    private BrowserOptions parseOptions(String jsonData, String sourceHint, CefOwner owner) {
        BrowserOptions options = new BrowserOptions();
        options.owner = owner;
        boolean hasInteractive = false;
        if (jsonData != null && jsonData.trim().startsWith("{")) {
            try {
                JSONObject obj = new JSONObject(jsonData);
                String requestedId = obj.optString("browser_id", "");
                if (CefUrlPolicy.isSafeRemoteBrowserId(requestedId)) {
                    options.id = owner.namespace(requestedId);
                }
                if (obj.has("focused")) {
                    options.interactive = optFlexibleBool(obj, "focused", false);
                    hasInteractive = true;
                }
                if (obj.has("interactive")) {
                    options.interactive = optFlexibleBool(obj, "interactive", options.interactive);
                    hasInteractive = true;
                }
                options.hidden = optFlexibleBool(obj, "hidden", false);
                if (obj.has("badge_touch")) {
                    options.badgeTouch = optFlexibleBool(obj, "badge_touch", false);
                    options.hasBadgeTouch = true;
                }
                options.x = obj.optInt("x", -1);
                options.y = obj.optInt("y", -1);
                options.w = obj.optInt("w", -1);
                options.h = obj.optInt("h", -1);
            } catch (Exception ignored) {
            }
        }
        if (!hasInteractive) {
            options.interactive = jsonData != null && (
                    jsonData.contains("\"interactive\":true") ||
                    jsonData.contains("\"interactive\": true") ||
                    jsonData.contains("\"interactive\":1")
            );
        }
        if (!options.hasBadgeTouch) {
            options.badgeTouch = sourceHint != null && sourceHint.contains("bbmusic");
        }
        return options;
    }

    private String resolveAssetPath(String assetPath) {
        String[] assetNames = null;
        try {
            assetNames = samp.getAssets().list("cef");
        } catch (Exception ignored) {
        }
        return CefUrlPolicy.resolveAssetUrl(assetPath, assetNames);
    }

    private void configureSecurity(CEFWebView webView, boolean remote) {
        WebSettings ws = webView.getSettings();
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setAllowFileAccessFromFileURLs(false);
        ws.setAllowUniversalAccessFromFileURLs(false);
        if (remote) {
            ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private BrowserInstance ensureBrowser(String id, CefOwner owner, boolean remote) {
        BrowserInstance existing = browsers.get(id);
        if (existing != null) {
            configureSecurity(existing.webView, remote);
            return existing;
        }
        try {
            CEFWebView webView = new CEFWebView(samp);
            webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            webView.setBackgroundColor(Color.TRANSPARENT);
            webView.addJavascriptInterface(new SampCEFInterface(id), "SampCEF");

            WebSettings ws = webView.getSettings();
            ws.setJavaScriptEnabled(true);
            ws.setDomStorageEnabled(true);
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
            configureSecurity(webView, remote);

            webView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                    super.onPageStarted(view, url, favicon);
                    view.evaluateJavascript(CEF_SHIM_JS, null);
                }

                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    Log.d(TAG, "CEF page loaded: " + CefUrlPolicy.safeUrlForLog(url));
                }

                @Override
                public boolean shouldOverrideUrlLoading(WebView view, String url) {
                    if (url == null) return true;
                    if (CefUrlPolicy.isBlockedScheme(url)) return true;
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        view.loadUrl(url);
                        return true;
                    }
                    if (url.equals("about:blank")) {
                        return false;
                    }
                    return true;
                }

                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    try {
                        if (request != null && request.getUrl() != null) {
                            String url = request.getUrl().toString();
                            if (url.startsWith("http://cef/") || url.startsWith("cef://")) {
                                WebResourceResponse res = serveCefResource(url);
                                if (res != null) return res;
                            }
                        }
                    } catch (Throwable e) {
                        Log.w(TAG, "shouldInterceptRequest error: " + e.getMessage());
                    }
                    return super.shouldInterceptRequest(view, request);
                }
            });

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            );
            ViewGroup rootView = (ViewGroup) samp.findViewById(android.R.id.content);
            if (rootView == null) {
                Log.e(TAG, "Root view not found, CEFBrowser not attached.");
                webView.destroy();
                return null;
            }
            webView.setLayoutParams(lp);
            webView.setVisibility(View.GONE);
            rootView.addView(webView);

            BrowserInstance created = new BrowserInstance(id, owner, webView);
            created.generation = sessionGeneration;
            browsers.put(id, created);
            Log.i(TAG, "CEF browser created id=" + id + " owner=" + owner + " remote=" + remote);
            return created;
        } catch (Throwable e) {
            Log.e(TAG, "Error in ensureBrowser: " + e.getMessage());
            return null;
        }
    }

    private WebResourceResponse serveCefResource(String url) {
        String pathPart = url.startsWith("cef://") ? url.substring(6) : url.substring(11);
        int cut = pathPart.indexOf('?');
        if (cut >= 0) pathPart = pathPart.substring(0, cut);
        cut = pathPart.indexOf('#');
        if (cut >= 0) pathPart = pathPart.substring(0, cut);
        int slash = pathPart.indexOf('/');
        if (slash <= 0 || slash + 1 >= pathPart.length()) return null;
        String resource = pathPart.substring(0, slash);
        String internal = pathPart.substring(slash + 1);

        String decoded;
        try {
            decoded = URLDecoder.decode(internal.replace("+", "%2B"), "UTF-8");
        } catch (Exception e) {
            decoded = internal;
        }
        decoded = decoded.replace('\\', '/');
        if (decoded.contains("..") || decoded.contains("~")) {
            return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", null,
                    new ByteArrayInputStream(new byte[0]));
        }
        String mime = OmpCefResourceCache.mimeType(decoded);
        if (mime == null) {
            return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", null,
                    new ByteArrayInputStream(new byte[0]));
        }
        OmpCefResourceCache cache = ompCefResources;
        byte[] data = cache == null ? null : cache.getFile(resource, decoded);
        if (data == null) {
            Log.d(TAG, "Resource omp-cef tidak ditemukan: " + resource + "/" + decoded);
            return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null,
                    new ByteArrayInputStream(new byte[0]));
        }
        return new WebResourceResponse(mime, "UTF-8", 200, "OK", null, new ByteArrayInputStream(data));
    }

    private void applyRect(BrowserInstance instance, BrowserOptions options) {
        float density = samp.getResources().getDisplayMetrics().density;
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                options.w > 0 ? Math.round(options.w * density) : ViewGroup.LayoutParams.MATCH_PARENT,
                options.h > 0 ? Math.round(options.h * density) : ViewGroup.LayoutParams.MATCH_PARENT
        );
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.leftMargin = options.x >= 0 ? Math.round(options.x * density) : 0;
        lp.topMargin = options.y >= 0 ? Math.round(options.y * density) : 0;
        instance.webView.setLayoutParams(lp);
    }

    private void applyOptions(BrowserInstance instance, BrowserOptions options) {
        instance.interactive = options.interactive;
        instance.webView.setBadgeTouch(options.badgeTouch);
        instance.webView.setInteractive(options.interactive);
        applyRect(instance, options);
    }

    public void prewarm() {
        Log.d(TAG, "CEF prewarm: browser dibuat lazily saat showBrowser");
    }

    private BrowserInstance activeBrowser() {
        String id = activeId;
        if (id != null) {
            BrowserInstance active = browsers.get(id);
            if (active != null) return active;
        }
        if (browsers.size() == 1) {
            return browsers.values().iterator().next();
        }
        return null;
    }

    public void setInteractive(final boolean interactive) {
        setInteractive(null, interactive);
    }

    public void setInteractive(final String browserId, final boolean interactive) {
        samp.runOnUiThread(() -> {
            BrowserInstance target = browserId == null ? activeBrowser() : browsers.get(browserId);
            if (target == null) {
                for (BrowserInstance instance : browsers.values()) {
                    instance.interactive = interactive;
                    instance.webView.setInteractive(interactive);
                }
                return;
            }
            target.interactive = interactive;
            target.webView.setBadgeTouch(false);
            target.webView.setInteractive(interactive);
            Log.i(TAG, "CEF setInteractive id=" + target.id + " interactive=" + interactive);
        });
    }

    public boolean isInteractive() {
        BrowserInstance active = activeBrowser();
        return active != null && active.interactive;
    }

    public void showBrowser(final String assetPath, final String jsonData) {
        showBrowser(assetPath, jsonData, CefOwner.FA);
    }

    private void notifyOmpCefCreateResult(CefOwner owner, String jsonData, boolean success, int code, String reason) {
        if (owner != CefOwner.OMPCEF || listener == null) return;
        String requested = "";
        if (jsonData != null) {
            try {
                requested = new JSONObject(jsonData).optString("browser_id", "");
            } catch (Exception ignored) {
            }
        }
        String id = CefUrlPolicy.isSafeRemoteBrowserId(requested) ? owner.namespace(requested) : "omp." + requested;
        listener.onOmpCefBrowserCreateResult(id, success, code, reason);
    }

    private void listenerCreateResult(String id, boolean success, int code, String reason) {
        if (listener == null || id == null || !id.startsWith("omp.")) return;
        listener.onOmpCefBrowserCreateResult(id, success, code, reason);
    }

    public void showBrowser(final String assetPath, final String jsonData, final CefOwner owner) {
        samp.runOnUiThread(() -> {
            try {
                if (assetPath == null || assetPath.isEmpty()) return;
                if (CefUrlPolicy.isBlockedScheme(assetPath)) {
                    Log.e(TAG, "showBrowser: blocked scheme");
                    notifyOmpCefCreateResult(owner, jsonData, false, 1, "blocked_url");
                    return;
                }
                boolean remote = CefUrlPolicy.isRemoteUrl(assetPath);
                BrowserOptions options = parseOptions(jsonData, assetPath, owner);
                if (remote && assetPath.length() > CefUrlPolicy.MAX_URL_LENGTH) {
                    Log.e(TAG, "showBrowser: URL terlalu panjang");
                    listenerCreateResult(options.id, false, 2, "url_too_long");
                    return;
                }
                BrowserInstance instance = ensureBrowser(options.id, owner, remote);
                if (instance == null) return;

                String resolvedUrl;
                if (remote) {
                    resolvedUrl = assetPath;
                } else {
                    resolvedUrl = resolveAssetPath(assetPath);
                    if (resolvedUrl == null) {
                        Log.e(TAG, "showBrowser: path resource ditolak");
                        listenerCreateResult(options.id, false, 3, "resource_not_found");
                        return;
                    }
                }

                instance.lastData = (jsonData == null || jsonData.isEmpty()) ? "{}" : jsonData;
                applyOptions(instance, options);
                instance.webView.loadUrl(resolvedUrl);
                instance.webView.setVisibility(options.hidden ? View.GONE : View.VISIBLE);
                instance.visible = !options.hidden;
                if (!options.hidden) {
                    instance.webView.bringToFront();
                }
                activeId = options.id;
                listenerCreateResult(options.id, true, 0, "");
                Log.i(TAG, "CEF showBrowser id=" + options.id
                        + " owner=" + owner
                        + " remote=" + remote
                        + " interactive=" + options.interactive
                        + " hidden=" + options.hidden
                        + " url=" + CefUrlPolicy.safeUrlForLog(resolvedUrl));
            } catch (Throwable e) {
                Log.e(TAG, "showBrowser error: " + e.getMessage());
            }
        });
    }

    public void showBrowserHTML(final String html, final String jsonData) {
        showBrowserHTML(html, jsonData, CefOwner.FA);
    }

    public void showBrowserHTML(final String html, final String jsonData, final CefOwner owner) {
        samp.runOnUiThread(() -> {
            try {
                BrowserOptions options = parseOptions(jsonData, null, owner);
                BrowserInstance instance = ensureBrowser(options.id, owner, true);
                if (instance == null) return;

                String safeData = (jsonData == null || jsonData.isEmpty()) ? "{}" : jsonData;
                instance.lastData = safeData;
                applyOptions(instance, options);
                String injected = "<script>" + CEF_SHIM_JS + "</script><script>window.sampData=" + safeData + ";</script>" + html;
                instance.webView.loadDataWithBaseURL(
                        "https://cef.local/",
                        injected,
                        "text/html",
                        "UTF-8",
                        null
                );
                instance.webView.setVisibility(options.hidden ? View.GONE : View.VISIBLE);
                instance.visible = !options.hidden;
                if (!options.hidden) {
                    instance.webView.bringToFront();
                }
                activeId = options.id;
                Log.i(TAG, "CEF showBrowserHTML id=" + options.id
                        + " owner=" + owner
                        + " interactive=" + options.interactive
                        + " hidden=" + options.hidden);
            } catch (Throwable e) {
                Log.e(TAG, "showBrowserHTML error: " + e.getMessage());
            }
        });
    }

    public void executeJS(final String jsCode) {
        samp.runOnUiThread(() -> {
            BrowserInstance target = activeBrowser();
            if (target == null || target.webView == null) return;
            try {
                target.webView.evaluateJavascript(jsCode, null);
            } catch (Throwable e) {
                Log.e(TAG, "executeJS error: " + e.getMessage());
            }
        });
    }

    public void updateData(final String jsonData) {
        if (jsonData == null) return;
        String escaped = jsonData.replace("\\", "\\\\").replace("'", "\\'");
        executeJS("if(typeof window.onSampData==='function'){window.onSampData('" + escaped + "');}");
    }

    public void hideBrowser() {
        hideBrowser(null);
    }

    public void hideBrowser(final String browserId) {
        samp.runOnUiThread(() -> {
            if (browserId == null) {
                for (BrowserInstance instance : browsers.values()) {
                    hideInstance(instance);
                }
                activeId = null;
                Log.i(TAG, "CEF hideBrowser all");
                return;
            }
            BrowserInstance target = browsers.get(browserId);
            if (target == null) return;
            hideInstance(target);
            if (browserId.equals(activeId)) activeId = null;
            Log.i(TAG, "CEF hideBrowser id=" + browserId);
        });
    }

    private void hideInstance(BrowserInstance instance) {
        instance.webView.setVisibility(View.GONE);
        instance.webView.setInteractive(false);
        instance.webView.setBadgeTouch(false);
        instance.visible = false;
        instance.interactive = false;
    }

    private void destroyBrowserNow(String browserId) {
        BrowserInstance instance = browsers.remove(browserId);
        if (browserId.equals(activeId)) activeId = null;
        if (instance == null) return;
        try {
            ViewGroup parent = (ViewGroup) instance.webView.getParent();
            if (parent != null) parent.removeView(instance.webView);
            instance.webView.stopLoading();
            instance.webView.destroy();
            Log.i(TAG, "CEF destroyed id=" + browserId);
        } catch (Throwable e) {
            Log.e(TAG, "destroy error: " + e.getMessage());
        }
    }

    public void destroyBrowser(final String browserId) {
        if (!CefUrlPolicy.isSafeBrowserId(browserId)) return;
        samp.runOnUiThread(() -> destroyBrowserNow(browserId));
    }

    public void destroy() {
        samp.runOnUiThread(() -> {
            List<String> ids = new ArrayList<>(browsers.keySet());
            for (String id : ids) {
                destroyBrowserNow(id);
            }
            activeId = null;
            sessionGeneration++;
            Log.i(TAG, "CEF destroyed all (generation=" + sessionGeneration + ")");
        });
    }

    public void destroyByOwner(final CefOwner owner) {
        if (owner == null) return;
        samp.runOnUiThread(() -> {
            List<String> toRemove = new ArrayList<>();
            for (BrowserInstance instance : browsers.values()) {
                if (instance.owner == owner) {
                    toRemove.add(instance.id);
                }
            }
            for (String id : toRemove) {
                destroyBrowserNow(id);
            }
            Log.i(TAG, "CEF destroyed by owner=" + owner + " count=" + toRemove.size());
        });
    }

    public void newSession() {
        samp.runOnUiThread(() -> {
            sessionGeneration++;
            Log.i(TAG, "CEF session generation=" + sessionGeneration);
        });
    }

    public void onPause() {
        samp.runOnUiThread(() -> {
            for (BrowserInstance instance : browsers.values()) {
                try {
                    instance.webView.onPause();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public void onResume() {
        samp.runOnUiThread(() -> {
            for (BrowserInstance instance : browsers.values()) {
                try {
                    instance.webView.onResume();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public boolean handleBack() {
        BrowserInstance active = activeBrowser();
        if (active == null || !active.visible || !active.interactive) {
            for (BrowserInstance instance : browsers.values()) {
                if (instance.visible && instance.interactive) {
                    active = instance;
                    break;
                }
            }
        }
        if (active == null || !active.visible || !active.interactive) {
            return false;
        }
        if (active.webView.canGoBack()) {
            active.webView.goBack();
        } else {
            hideInstance(active);
            if (active.id.equals(activeId)) activeId = null;
        }
        return true;
    }

    public void dispatchEvent(final String name, final String argsJson) {
        dispatchEvent(null, name, argsJson);
    }

    public void dispatchEvent(final String browserId, final String name, final String argsJson) {
        if (name == null || !name.matches("[A-Za-z0-9_:.\\-]{1,64}")) return;
        String json = (argsJson == null || argsJson.isEmpty()) ? "[]" : argsJson;
        String code = "if(window.__cefDispatch)window.__cefDispatch("
                + JSONObject.quote(name) + "," + JSONObject.quote(json) + ");";
        samp.runOnUiThread(() -> {
            BrowserInstance target = browserId == null ? activeBrowser() : browsers.get(browserId);
            if (target != null) {
                try {
                    target.webView.evaluateJavascript(code, null);
                } catch (Throwable ignored) {
                }
                return;
            }
            for (BrowserInstance instance : browsers.values()) {
                if (!instance.visible) continue;
                try {
                    instance.webView.evaluateJavascript(code, null);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public boolean isVisible() {
        BrowserInstance active = activeBrowser();
        if (active != null && active.visible) return true;
        for (BrowserInstance instance : browsers.values()) {
            if (instance.visible) return true;
        }
        return false;
    }

    private class SampCEFInterface {
        private final String browserId;
        private final int createdGeneration;

        SampCEFInterface(String browserId) {
            this.browserId = browserId;
            this.createdGeneration = sessionGeneration;
        }

        private boolean isStale() {
            return createdGeneration != sessionGeneration
                    || browsers.get(browserId) == null;
        }

        @JavascriptInterface
        public void triggerEvent(String eventName, String eventData) {
            if (isStale()) return;
            BrowserInstance inst = browsers.get(browserId);
            if (inst != null && inst.owner == CefOwner.OMPCEF) {
                if (listener != null) {
                    samp.runOnUiThread(() -> {
                        if (isStale()) return;
                        listener.onOmpCefEmit(browserId, eventName, eventData);
                    });
                }
                return;
            }
            Log.i(TAG, "CEF triggerEvent: " + eventName
                    + " (" + (eventData == null ? 0 : eventData.length()) + " bytes)");
            if (listener != null) {
                samp.runOnUiThread(() -> {
                    if (isStale()) return;
                    listener.onCEFEvent(eventName, eventData);
                });
            }
        }

        @JavascriptInterface
        public void setInteractive(boolean interactive) {
            if (isStale()) return;
            CEFBrowser.this.setInteractive(browserId, interactive);
        }

        @JavascriptInterface
        public void close() {
            if (isStale()) return;
            CEFBrowser.this.hideBrowser(browserId);
        }

        @JavascriptInterface
        public String getClientVersion() {
            return "ExSAMP-1.0";
        }

        @JavascriptInterface
        public String getBrowserId() {
            return browserId;
        }

        @JavascriptInterface
        public String getInitialData() {
            BrowserInstance instance = browsers.get(browserId);
            if (instance == null) return "{}";
            String data = instance.lastData;
            return data == null ? "{}" : data;
        }
    }
}
