package hev.sockstun;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private Preferences prefs;
    private ApiClient api;
    private LinearLayout loginBox, dashBox, resultCard;
    private EditText etUser, etPass, etIp;
    private Button btnLogin, btnLogout, btnGod, btnAkun, btnMode, btnSearch;
    private Button btnProtoHttp, btnProtoHttps, btnProtoSocks;
    private Button btnConnect, btnDisconnect;
    private TextView tvOktek, tvExitIp, tvExitCity, tvExitIsp, tvTimer;

    private String mode = "ultimate";
    private String proto = "socks5";
    private String currentProxyUrl = null;
    private int currentPortOk = 0;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private long sesiMulai = 0;
    private final Runnable timerTick = new Runnable() {
        @Override public void run() {
            if (sesiMulai == 0) return;
            long d = (System.currentTimeMillis() - sesiMulai) / 1000;
            tvTimer.setText(String.format("%02d:%02d:%02d", d/3600, (d%3600)/60, d%60));
            ui.postDelayed(this, 1000);
        }
    };

    private static final int VPN_REQ = 0;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        prefs = new Preferences(this);
        api = new ApiClient(this);

        loginBox = findViewById(R.id.loginBox);
        dashBox = findViewById(R.id.dashBox);
        resultCard = findViewById(R.id.resultCard);
        etUser = findViewById(R.id.etUser);
        etPass = findViewById(R.id.etPass);
        etIp = findViewById(R.id.etIp);
        btnLogin = findViewById(R.id.btnLogin);
        btnLogout = findViewById(R.id.btnLogout);
        btnGod = findViewById(R.id.btnGod);
        btnAkun = findViewById(R.id.btnAkun);
        btnMode = findViewById(R.id.btnMode);
        btnSearch = findViewById(R.id.btnSearch);
        btnProtoHttp = findViewById(R.id.btnProtoHttp);
        btnProtoHttps = findViewById(R.id.btnProtoHttps);
        btnProtoSocks = findViewById(R.id.btnProtoSocks);
        btnConnect = findViewById(R.id.btnConnect);
        btnDisconnect = findViewById(R.id.btnDisconnect);
        tvOktek = findViewById(R.id.tvOktek);
        tvExitIp = findViewById(R.id.tvExitIp);
        tvExitCity = findViewById(R.id.tvExitCity);
        tvExitIsp = findViewById(R.id.tvExitIsp);
        tvTimer = findViewById(R.id.tvTimer);

        btnLogin.setOnClickListener(v -> doLogin());
        btnLogout.setOnClickListener(v -> { api.setLoggedIn(false); api.setUsername(""); showLogin(); });
        btnGod.setOnClickListener(v -> openWeb(ApiClient.BASE + "/admin_panel.php"));
        btnAkun.setOnClickListener(v -> openWeb(ApiClient.BASE + "/register.php"));
        btnMode.setOnClickListener(v -> {
            switch (mode) {
                case "ultimate": mode = "full"; btnMode.setText("Mode: FULL"); break;
                case "full": mode = "city"; btnMode.setText("Mode: CITY"); break;
                case "city": mode = "isp"; btnMode.setText("Mode: ISP"); break;
                default: mode = "ultimate"; btnMode.setText("Mode: ULTIMATE");
            }
        });
        btnSearch.setOnClickListener(v -> doSearch());
        btnProtoHttp.setOnClickListener(v -> setProto("http"));
        btnProtoHttps.setOnClickListener(v -> setProto("https"));
        btnProtoSocks.setOnClickListener(v -> setProto("socks5"));
        btnConnect.setOnClickListener(v -> doConnect());
        btnDisconnect.setOnClickListener(v -> doDisconnect());
        setProto("socks5");
        if (api.isLoggedIn()) showDash(); else showLogin();
    }

    private void showLogin() { loginBox.setVisibility(View.VISIBLE); dashBox.setVisibility(View.GONE); }
    private void showDash() {
        loginBox.setVisibility(View.GONE);
        dashBox.setVisibility(View.VISIBLE);
        btnGod.setVisibility("NIKO".equalsIgnoreCase(api.getUsername()) ? View.VISIBLE : View.GONE);
    }

    private void doLogin() {
        String u = etUser.getText().toString().trim();
        String p = etPass.getText().toString().trim();
        if (u.isEmpty() || p.isEmpty()) { toast("Isi username & password"); return; }
        io.execute(() -> {
            try {
                String err = api.login(u, p);
                ui.post(() -> { if (err == null) showDash(); else toast(err); });
            } catch (Exception e) {
                ui.post(() -> toast("Gagal login: " + e.getMessage()));
            }
        });
    }

    private void setProto(String p) {
        proto = p;
        btnProtoHttp.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                "http".equals(p) ? 0xff22c55e : 0xff334155));
        btnProtoHttps.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                "https".equals(p) ? 0xff22c55e : 0xff334155));
        btnProtoSocks.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                "socks5".equals(p) ? 0xff22c55e : 0xff334155));
        if (currentProxyUrl != null) doSearch();
    }

    private void doSearch() {
        String ip = etIp.getText().toString().trim();
        if (ip.isEmpty()) { toast("Masukkan IP target"); return; }
        btnSearch.setEnabled(false);
        btnSearch.setText("MENCARI...");
        io.execute(() -> {
            try {
                JSONObject data = api.findProxy(ip, mode, proto);
                ui.post(() -> {
                    btnSearch.setEnabled(true);
                    btnSearch.setText("MULAI PENCARIAN");
                    if ("success".equals(data.optString("status"))) {
                        tvExitIp.setText(data.optString("exit_ip", ip));
                        tvExitCity.setText(data.optString("exit_city", "-") + ", " + data.optString("exit_country", "-"));
                        tvExitIsp.setText(data.optString("exit_isp", "-"));
                        tvOktek.setText(data.optString("match_oktet", data.optString("match", "0/4")));
                        currentProxyUrl = data.optString("proxy_url", null);
                        currentPortOk = data.optInt("port_ok", 0);
                        resultCard.setVisibility(View.VISIBLE);
                    } else {
                        toast(data.optString("msg", "Gagal cari proxy"));
                    }
                });
            } catch (Exception e) {
                ui.post(() -> {
                    btnSearch.setEnabled(true);
                    btnSearch.setText("MULAI PENCARIAN");
                    toast("Gagal konek: " + e.getMessage());
                });
            }
        });
    }

    private void doConnect() {
        if (currentProxyUrl == null) { toast("Cari IP dulu"); return; }
        Pattern pat = Pattern.compile("^http://(.*?):(.*?)@(.*?):(\\d+)$");
        Matcher m = pat.matcher(currentProxyUrl);
        if (!m.find()) { toast("Format proxy tidak dikenali"); return; }
        String user = m.group(1);
        String pass = m.group(2);
        String host = m.group(3);
        int port = currentPortOk > 0 ? currentPortOk : Integer.parseInt(m.group(4));
        prefs.setSocksAddress(host);
        prefs.setSocksPort(port);
        prefs.setSocksUsername(user);
        prefs.setSocksPassword(pass);
        prefs.setDnsIpv4("8.8.8.8");
        prefs.setDnsIpv6("2001:4860:4860::8888");
        prefs.setIpv4(true);
        prefs.setIpv6(false);
        prefs.setGlobal(true);
        prefs.setUdpInTcp(true);
        prefs.setRemoteDns(true);
        prefs.setEnable(true);
        getSharedPreferences("zyx", MODE_PRIVATE).edit().putString("proxy_proto", proto).apply();
        Intent i = VpnService.prepare(this);
        if (i != null) startActivityForResult(i, VPN_REQ);
        else startVpn();
    }

    private void startVpn() {
        Intent i = new Intent(this, TProxyService.class);
        i.setAction(TProxyService.ACTION_CONNECT);
        startService(i);
        sesiMulai = System.currentTimeMillis();
        ui.post(timerTick);
        btnConnect.setVisibility(View.GONE);
        btnDisconnect.setVisibility(View.VISIBLE);
        toast("VPN nyala");
    }

    private void doDisconnect() {
        prefs.setEnable(false);
        Intent i = new Intent(this, TProxyService.class);
        i.setAction(TProxyService.ACTION_DISCONNECT);
        startService(i);
        sesiMulai = 0;
        ui.removeCallbacks(timerTick);
        tvTimer.setText("00:00:00");
        btnConnect.setVisibility(View.VISIBLE);
        btnDisconnect.setVisibility(View.GONE);
        toast("VPN mati");
    }

    private void openWeb(String url) {
        WebView wv = new WebView(this);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.getSettings().setDomStorageEnabled(true);
        wv.setWebViewClient(new WebViewClient());
        wv.setWebChromeClient(new WebChromeClient());
        wv.loadUrl(url);
        new AlertDialog.Builder(this)
                .setView(wv)
                .setNegativeButton("Tutup", (d, w) -> d.dismiss())
                .show();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == VPN_REQ && res == RESULT_OK) startVpn();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
