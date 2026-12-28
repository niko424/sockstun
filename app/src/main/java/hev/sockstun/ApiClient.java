package hev.sockstun;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import org.json.JSONObject;

public class ApiClient {
    public static final String BASE = "https://nikozyxofficial.my.id";
    private final SharedPreferences prefs;

    public ApiClient(Context ctx) {
        this.prefs = ctx.getSharedPreferences("zyx_api", Context.MODE_PRIVATE);
        CookieManager cm = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        CookieHandler.setDefault(cm);
    }

    public boolean isLoggedIn() { return prefs.getBoolean("logged_in", false); }
    public void setLoggedIn(boolean v) { prefs.edit().putBoolean("logged_in", v).apply(); }
    public String getUsername() { return prefs.getString("username", ""); }
    public void setUsername(String u) { prefs.edit().putString("username", u).apply(); }

    public String login(String user, String pass) throws Exception {
        String body = "username=" + URLEncoder.encode(user, "UTF-8")
                    + "&password=" + URLEncoder.encode(pass, "UTF-8")
                    + "&login=1";
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + "/login.php").openConnection();
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setInstanceFollowRedirects(true);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        try (OutputStream os = c.getOutputStream()) { os.write(body.getBytes("UTF-8")); }
        String html = readAll(c);
        int code = c.getResponseCode();
        c.disconnect();

        if (code == 200 && html != null && html.contains("dashboard.php")) {
            setLoggedIn(true); setUsername(user); return null;
        }
        if (html != null && html.contains("AKUN BELUM AKTIF")) return "Akun belum aktif.";
        if (html != null && html.contains("SALAH TOLOL")) return "Username/password salah.";
        return "Login gagal.";
    }

    public JSONObject findProxy(String ip, String mode, String proto) throws Exception {
        String url = BASE + "/api.php?ip=" + URLEncoder.encode(ip, "UTF-8")
                + "&mode=" + URLEncoder.encode(mode, "UTF-8")
                + "&proto=" + URLEncoder.encode(proto, "UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("GET");
        String body = readAll(c);
        c.disconnect();
        return new JSONObject(body == null || body.isEmpty() ? "{}" : body);
    }

    private String readAll(HttpURLConnection c) {
        try {
            java.io.InputStream is = (c.getResponseCode() < 400) ? c.getInputStream() : c.getErrorStream();
            if (is == null) return "";
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append("\n");
            }
            return sb.toString();
        } catch (Exception e) { return ""; }
    }
}
