package hev.sockstun;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

public class MainActivity extends Activity {
    private WebView web;
    private Preferences prefs;
    private ValueCallback<Uri[]> filePathCallback;
    private static final int FILE_REQ = 1001;
    private static final int VPN_REQ = 0;

    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Preferences(this);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "Pilih file"), FILE_REQ);
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "ZYX");
        setContentView(web);
        web.loadUrl("https://nikozyxofficial.my.id/");
    }

    public class Bridge {
        @JavascriptInterface
        public void connect(String host, int port, String user, String pass, String proto) {
            runOnUiThread(() -> {
                String mode = (proto == null || proto.isEmpty()) ? "socks5" : proto.toLowerCase();
                if (!mode.equals("http") && !mode.equals("https") && !mode.equals("socks5"))
                    mode = "socks5";
                prefs.setSocksAddress(host);
                prefs.setSocksPort(port);
                prefs.setSocksUsername(user == null ? "" : user);
                prefs.setSocksPassword(pass == null ? "" : pass);
                prefs.setDnsIpv4("8.8.8.8");
                prefs.setDnsIpv6("2001:4860:4860::8888");
                prefs.setIpv4(true);
                prefs.setIpv6(false);
                prefs.setGlobal(true);
                prefs.setUdpInTcp(true);
                prefs.setRemoteDns(true);
                prefs.setEnable(true);
                getSharedPreferences("zyx", MODE_PRIVATE).edit()
                    .putString("proxy_proto", mode).apply();
                Intent i = VpnService.prepare(MainActivity.this);
                if (i != null) startActivityForResult(i, VPN_REQ);
                else startVpn();
            });
        }

        @JavascriptInterface
        public void connect(String host, int port, String user, String pass) {
            connect(host, port, user, pass, "socks5");
        }

        @JavascriptInterface
        public void disconnect() {
            runOnUiThread(() -> {
                prefs.setEnable(false);
                Intent i = new Intent(MainActivity.this, TProxyService.class);
                i.setAction(TProxyService.ACTION_DISCONNECT);
                startService(i);
                Toast.makeText(MainActivity.this, "ZYX Proxy mati", Toast.LENGTH_SHORT).show();
            });
        }

        @JavascriptInterface
        public boolean isEnabled() { return prefs.getEnable(); }

        @JavascriptInterface
        public void openWeb(String url) {
            runOnUiThread(() -> {
                Intent i = new Intent(MainActivity.this, WebActivity.class);
                i.putExtra("url", url);
                startActivity(i);
            });
        }
    }

    private void startVpn() {
        Intent i = new Intent(this, TProxyService.class);
        i.setAction(TProxyService.ACTION_CONNECT);
        startService(i);
        Toast.makeText(this, "ZYX Proxy nyala", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == FILE_REQ) {
            if (filePathCallback == null) return;
            Uri[] results = null;
            if (res == RESULT_OK && data != null && data.getData() != null)
                results = new Uri[]{ data.getData() };
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
            return;
        }
        if (req == VPN_REQ && res == RESULT_OK) startVpn();
    }

    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
