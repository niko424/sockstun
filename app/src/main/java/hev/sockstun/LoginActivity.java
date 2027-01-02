package hev.sockstun;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class LoginActivity extends Activity {
    public static final String LOGIN_URL = "https://nikozyxofficial.my.id/login.php";
    public static final String DASHBOARD_URL = "https://nikozyxofficial.my.id/dashboard.php";

    private WebView web;
    private boolean redirected = false;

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
                if (!redirected && url != null && url.contains("dashboard.php")) {
                    redirected = true;
                    gotoIntro();
                    return true;
                }
                return false;
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                if (!redirected && url != null && url.contains("dashboard.php")) {
                    redirected = true;
                    gotoIntro();
                }
            }
        });
        setContentView(web);
        web.loadUrl(LOGIN_URL);
    }

    @Override
    protected void onResume() {
        super.onResume();
        redirected = false;
    }

    private void gotoIntro() {
        CookieManager.getInstance().flush();
        startActivity(new Intent(this, IntroActivity.class));
        finish();
    }
}
