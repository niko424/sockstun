package hev.sockstun;

import android.app.Activity;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

public class MainActivity extends Activity {
    private WebView web;
    private Preferences prefs;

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
        web.setWebViewClient(new WebViewClient());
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
                if (i != null) startActivityForResult(i, 0);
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
    }

    private void startVpn() {
        Intent i = new Intent(this, TProxyService.class);
        i.setAction(TProxyService.ACTION_CONNECT);
        startService(i);
        Toast.makeText(this, "ZYX Proxy nyala", Toast.LENGTH_SHORT).show();
    }

    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == 0 && res == RESULT_OK) startVpn();
    }

    public void onBackPressed() {
        if (web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
