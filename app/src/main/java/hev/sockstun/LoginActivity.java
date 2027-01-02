package hev.sockstun;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.content.Intent;

public class LoginActivity extends Activity {
    public static final String LOGIN_URL = "https://nikozyxofficial.my.id/login.php";
    public static final String DASHBOARD_URL = "https://nikozyxofficial.my.id/dashboard.php";

    private WebView web;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CookieManager.getInstance().setAcceptCookie(true);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                if (url != null && url.contains("dashboard.php")) {
                    gotoIntro();
                    return true;
                }
                return false;
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                if (url != null && url.contains("dashboard.php")) gotoIntro();
            }
        });
        setContentView(web);
        web.loadUrl(LOGIN_URL);
    }

    private void gotoIntro() {
        CookieManager.getInstance().flush();
        startActivity(new Intent(this, IntroActivity.class));
        finish();
    }
}
