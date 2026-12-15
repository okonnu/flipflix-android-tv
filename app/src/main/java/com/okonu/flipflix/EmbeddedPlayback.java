package com.okonu.flipflix;

import android.webkit.WebView;
import android.net.Uri;
import androidx.webkit.JavaScriptReplyProxy;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import androidx.webkit.ScriptHandler;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** A message-only bridge. Pages cannot call Android APIs, load URLs, or open files. */
final class EmbeddedPlayback implements PlaybackBackend {
    private final WebView webView;
    private State latest = new State();
    private JavaScriptReplyProxy frame;
    private String script = "";
    private String session = java.util.UUID.randomUUID().toString();
    private Set<String> origins;
    private ScriptHandler documentScript;
    private Uri sourceDocument;
    Runnable onStateChanged;
    final boolean documentStart;
    private final boolean messaging;

    EmbeddedPlayback(WebView view) {
        this(view, true);
    }
    EmbeddedPlayback(WebView view, boolean includeRift) {
        webView = view;
        messaging = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER);
        documentStart = messaging && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT);
        if (!messaging) return;
        try (InputStream input = view.getContext().getAssets().open("playback-bridge.js");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) out.write(buffer, 0, count);
            script = out.toString("UTF-8");
        } catch (Exception ignored) { return; }
        origins = new HashSet<>(Arrays.asList("https://vidbolt.xyz", "https://*.vidbolt.xyz",
            "https://bingr.one", "https://*.bingr.one", "https://embed.vidrift.in", "https://embed.st"));
        if (!includeRift) origins.remove("https://embed.vidrift.in");
        WebViewCompat.addWebMessageListener(view, "FlipflixPlayback", origins, (v, message, origin, mainFrame, reply) -> {
            String data = message.getData();
            if (data == null || data.length() > 65536) return;
            try {
                JSONObject json = new JSONObject(data);
                if (!session.equals(json.optString("session"))) return;
                if (sourceDocument != null && !sameProviderHost(sourceDocument.getHost(), origin.getHost())) return;
                if (json.optInt("error") == 1001) {
                    Uri document = Uri.parse(json.optString("documentUrl"));
                    if (sourceDocument == null || !java.util.Objects.equals(sourceDocument.getHost(), document.getHost())
                            || !java.util.Objects.equals(sourceDocument.getPath(), document.getPath())) return;
                }
                State next = new State();
                next.available = json.optBoolean("available");
                // Ignore loading / advertising frames while a full-length movie is playing.
                if (frame != null && frame != reply && latest.available && next.available
                    && latest.duration > 60000 && json.optLong("duration") < 60000) return;
                next.seekable = json.optBoolean("seekable"); next.paused = json.optBoolean("paused", true);
                next.muted = json.optBoolean("muted"); next.position = Math.max(0, json.optLong("position"));
                next.canResize = json.optBoolean("canResize"); next.fillScreen = json.optBoolean("fillScreen");
                next.duration = Math.max(0, json.optLong("duration"));
                next.error = json.optInt("error");
                next.playbackStarted = json.optBoolean("playbackStarted");
                readOptions(json.optJSONArray("subtitles"), next.subtitles);
                readOptions(json.optJSONArray("qualities"), next.qualities);
                latest = next; frame = reply;
                if (onStateChanged != null) onStateChanged.run();
            } catch (Exception ignored) { }
        });
        installDocumentScript();
    }

    private static void readOptions(JSONArray options, java.util.List<Option> into) {
        for (int i = 0; options != null && i < Math.min(100, options.length()); i++) {
            JSONObject o = options.optJSONObject(i);
            if (o != null) into.add(new Option(o.optString("id"), o.optString("label"), o.optBoolean("selected")));
        }
    }
    static boolean sameProviderHost(String selected, String candidate) {
        if (selected == null || candidate == null) return false;
        return selected.equals(candidate) || ((selected.equals("vidbolt.xyz") || selected.equals("bingr.one"))
            && candidate.endsWith("." + selected));
    }
    private String sessionScript() { return script.replace("__FLIPFLIX_SESSION__", JSONObject.quote(session)); }
    private void installDocumentScript() {
        if (documentScript != null) { documentScript.remove(); documentScript = null; }
        if (documentStart && origins != null) documentScript = WebViewCompat.addDocumentStartJavaScript(webView, sessionScript(), origins);
    }
    void reset() {
        latest = new State(); frame = null;
        session = java.util.UUID.randomUUID().toString();
        installDocumentScript();
    }
    void sourceDocument(String url) { sourceDocument = Uri.parse(url); }
    void pageFinished() {
        if (messaging && !documentStart && !script.isEmpty()) webView.evaluateJavascript(sessionScript(), null);
    }
    private boolean sportsPage() {
        String url = webView.getUrl();
        return url != null && SportsEmbedCompat.isSportsPage(Uri.parse(url));
    }
    @Override public State state() {
        latest.canStart = sportsPage();
        return latest;
    }
    @Override public void refresh() { command("state", ""); }
    @Override public void command(String name, String value) {
        if (sportsPage()) {
            if (name.equals("pause")) {
                webView.evaluateJavascript("window.__flipflixSportsStart && window.__flipflixSportsStart.cancel()", null);
            } else if (!latest.available && (name.equals("play") || name.equals("toggle"))) {
                // This path also works on old Fire OS without a message bridge,
                // and before a video/frame exists to report its ready state.
                webView.evaluateJavascript("window.__flipflixSportsStart && window.__flipflixSportsStart.play()", null);
                return;
            }
        }
        if (frame == null) return;
        try { frame.postMessage(new JSONObject().put("name", name).put("value", value).toString()); }
        catch (Exception ignored) { latest = new State(); frame = null; }
    }
}
