package hev.sockstun;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.pm.PackageManager.NameNotFoundException;
import android.content.pm.ServiceInfo;
import android.util.Base64;
import androidx.core.app.NotificationCompat;

public class TProxyService extends VpnService {
    private static native boolean TProxyStartService(String config_path, int fd);
    private static native boolean TProxyStopService();
    private static native boolean TProxyIsRunning();
    private static native long[] TProxyGetStats();

    public static final String ACTION_CONNECT = "hev.sockstun.CONNECT";
    public static final String ACTION_DISCONNECT = "hev.sockstun.DISCONNECT";

    static { System.loadLibrary("hev-socks5-tunnel"); }

    private ParcelFileDescriptor tunFd = null;
    private ServerSocket relayServer = null;
    private Thread relayThread = null;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_DISCONNECT.equals(intent.getAction())) {
            stopService();
            return START_NOT_STICKY;
        }
        startService();
        return START_STICKY;
    }

    @Override public void onDestroy() { super.onDestroy(); }
    @Override public void onRevoke() { stopService(); super.onRevoke(); }

    public void startService() {
        // kalau sesi lama masih nyala, stop dulu biar sesi baru beneran kepake
        if (tunFd != null) {
            try { TProxyStopService(); } catch (Exception ignored) {}
            try { tunFd.close(); } catch (Exception ignored) {}
            tunFd = null;
            new Preferences(this).setEnable(false);
            stopForeground(true);
            stopRelay();
        }

        Preferences prefs = new Preferences(this);
        SharedPreferences zx = getSharedPreferences("zyx", MODE_PRIVATE);
        String proto = zx.getString("proxy_proto", "socks5");

        String upstreamHost = prefs.getSocksAddress();
        int upstreamPort = prefs.getSocksPort();
        String upstreamUser = prefs.getSocksUsername();
        String upstreamPass = prefs.getSocksPassword();

        int nativePort = upstreamPort;
        String nativeHost = upstreamHost;
        String nativeUser = upstreamUser;
        String nativePass = upstreamPass;

        if ("http".equals(proto) || "https".equals(proto)) {
            try {
                relayServer = new ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"));
                nativeHost = "127.0.0.1";
                nativePort = relayServer.getLocalPort();
                nativeUser = "";
                nativePass = "";
                final String fUpHost = upstreamHost;
                final int fUpPort = upstreamPort;
                final String fUser = upstreamUser;
                final String fPass = upstreamPass;
                relayThread = new Thread(() -> relayLoop(relayServer, fUpHost, fUpPort, fUser, fPass));
                relayThread.start();
            } catch (IOException e) {
                nativeHost = upstreamHost;
                nativePort = upstreamPort;
                nativeUser = upstreamUser;
                nativePass = upstreamPass;
                relayServer = null;
            }
        }

        String session = new String();
        VpnService.Builder builder = new VpnService.Builder();
        builder.setBlocking(false);
        builder.setMtu(prefs.getTunnelMtu());
        if (prefs.getIpv4()) {
            String addr = prefs.getTunnelIpv4Address();
            int prefix = prefs.getTunnelIpv4Prefix();
            String dns = prefs.getDnsIpv4();
            builder.addAddress(addr, prefix);
            builder.addRoute("0.0.0.0", 0);
            if (!prefs.getRemoteDns() && !dns.isEmpty()) builder.addDnsServer(dns);
            session += "IPv4";
        }
        if (prefs.getIpv6()) {
            String addr = prefs.getTunnelIpv6Address();
            int prefix = prefs.getTunnelIpv6Prefix();
            String dns = prefs.getDnsIpv6();
            builder.addAddress(addr, prefix);
            builder.addRoute("::", 0);
            if (!prefs.getRemoteDns() && !dns.isEmpty()) builder.addDnsServer(dns);
            if (!session.isEmpty()) session += " + ";
            session += "IPv6";
        }
        if (prefs.getRemoteDns()) builder.addDnsServer(prefs.getMappedDns());
        boolean disallowSelf = true;
        if (prefs.getGlobal()) {
            session += "/Global";
        } else {
            for (String appName : prefs.getApps()) {
                try { builder.addAllowedApplication(appName); disallowSelf = false; }
                catch (NameNotFoundException e) {}
            }
            session += "/per-App";
        }
        if (disallowSelf) {
            String selfName = getApplicationContext().getPackageName();
            try { builder.addDisallowedApplication(selfName); }
            catch (NameNotFoundException e) {}
        }
        builder.setSession(session);
        tunFd = builder.establish();
        if (tunFd == null) {
            stopRelay();
            stopSelf();
            return;
        }

        File tproxy_file = new File(getCacheDir(), "tproxy.conf");
        try {
            tproxy_file.createNewFile();
            FileOutputStream fos = new FileOutputStream(tproxy_file, false);
            String tproxy_conf = "misc:\n" +
                "  task-stack-size: " + prefs.getTaskStackSize() + "\n" +
                "tunnel:\n" +
                "  mtu: " + prefs.getTunnelMtu() + "\n" +
                "  icmp: 'reply'\n";
            tproxy_conf += "socks5:\n" +
                "  port: " + nativePort + "\n" +
                "  address: '" + nativeHost + "'\n" +
                "  domain-address-type: '" + prefs.getSocksAddressType() + "'\n" +
                "  udp: '" + (prefs.getUdpInTcp() ? "tcp" : "udp") + "'\n";
            if (!prefs.getSocksUdpAddress().isEmpty())
                tproxy_conf += "  udp-address: '" + prefs.getSocksUdpAddress() + "'\n";
            if (!nativeUser.isEmpty() && !nativePass.isEmpty()) {
                tproxy_conf += "  username: '" + nativeUser + "'\n";
                tproxy_conf += "  password: '" + nativePass + "'\n";
            }
            if (prefs.getRemoteDns()) {
                tproxy_conf += "mapdns:\n" +
                    "  address: " + prefs.getMappedDns() + "\n" +
                    "  port: 53\n" +
                    "  network: 100.64.0.0\n" +
                    "  netmask: 255.192.0.0\n" +
                    "  cache-size: 10000\n";
            }
            fos.write(tproxy_conf.getBytes());
            fos.close();
        } catch (IOException e) { stopRelay(); return; }

        TProxyStartService(tproxy_file.getAbsolutePath(), tunFd.getFd());
        prefs.setEnable(true);
        QSTileService.requestUpdate(this);
        String channelName = "socks5";
        initNotificationChannel(channelName);
        createNotification(channelName);
    }

    private void relayLoop(ServerSocket server, String host, int port, String user, String pass) {
        while (!server.isClosed()) {
            try {
                Socket client = server.accept();
                new Thread(() -> relayOne(client, host, port, user, pass)).start();
            } catch (IOException e) {
                if (server.isClosed()) return;
            }
        }
    }

    private void relayOne(Socket client, String host, int port, String user, String pass) {
        try (Socket upstream = new Socket(host, port)) {
            InputStream cin = client.getInputStream();
            OutputStream cout = client.getOutputStream();
            InputStream uin = upstream.getInputStream();
            OutputStream uout = upstream.getOutputStream();

            int ver = cin.read();
            int nmethods = cin.read();
            byte[] methods = new byte[nmethods];
            readFully(cin, methods);
            cout.write(new byte[]{0x05, 0x00});
            cout.flush();

            byte[] hdr = new byte[4];
            readFully(cin, hdr);
            int atyp = hdr[3];
            String dstHost;
            if (atyp == 0x01) {
                byte[] a = new byte[4]; readFully(cin, a);
                dstHost = InetAddress.getByAddress(a).getHostAddress();
            } else if (atyp == 0x03) {
                int len = cin.read();
                byte[] d = new byte[len]; readFully(cin, d);
                dstHost = new String(d);
            } else {
                byte[] a = new byte[16]; readFully(cin, a);
                dstHost = InetAddress.getByAddress(a).getHostAddress();
            }
            int dstPort = ((cin.read() & 0xff) << 8) | (cin.read() & 0xff);

            StringBuilder req = new StringBuilder();
            req.append("CONNECT ").append(dstHost).append(":").append(dstPort).append(" HTTP/1.1\r\n");
            req.append("Host: ").append(dstHost).append(":").append(dstPort).append("\r\n");
            if (user != null && !user.isEmpty()) {
                String cred = Base64.encodeToString((user + ":" + pass).getBytes(), Base64.NO_WRAP);
                req.append("Proxy-Authorization: Basic ").append(cred).append("\r\n");
            }
            req.append("\r\n");
            uout.write(req.toString().getBytes());
            uout.flush();

            BufferedReader br = new BufferedReader(new InputStreamReader(uin));
            String status = br.readLine();
            if (status == null || !status.contains("200")) {
                cout.write(new byte[]{0x05, 0x01, 0x00, 0x01, 0, 0, 0, 0, 0, 0});
                cout.flush();
                return;
            }
            String line;
            while ((line = br.readLine()) != null && !line.isEmpty()) {}

            cout.write(new byte[]{0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0});
            cout.flush();

            Thread t1 = new Thread(() -> pump(cin, uout));
            Thread t2 = new Thread(() -> pump(uin, cout));
            t1.start(); t2.start();
            t1.join(); t2.join();
        } catch (Exception e) {
            try { client.close(); } catch (Exception ignored) {}
        }
    }

    private void pump(InputStream in, OutputStream out) {
        byte[] buf = new byte[16384];
        try {
            int n;
            while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); out.flush(); }
        } catch (Exception ignored) {}
    }

    private void readFully(InputStream in, byte[] b) throws IOException {
        int off = 0;
        while (off < b.length) {
            int n = in.read(b, off, b.length - off);
            if (n < 0) throw new IOException("eof");
            off += n;
        }
    }

    private void stopRelay() {
        if (relayServer != null) {
            try { relayServer.close(); } catch (IOException ignored) {}
            relayServer = null;
        }
        if (relayThread != null) {
            relayThread.interrupt();
            relayThread = null;
        }
    }

    public void stopService() {
        if (tunFd == null) return;
        new Preferences(this).setEnable(false);
        QSTileService.requestUpdate(this);
        stopForeground(true);
        TProxyStopService();
        stopRelay();
        try { tunFd.close(); } catch (IOException e) {}
        tunFd = null;
        stopSelf();
    }

    private void createNotification(String channelName) {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder notification = new NotificationCompat.Builder(this, channelName);
        Notification notify = notification
            .setContentTitle(getString(R.string.app_name))
            .setSmallIcon(android.R.drawable.sym_def_app_icon)
            .setContentIntent(pi)
            .build();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            startForeground(1, notify);
        else
            startForeground(1, notify, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
    }

    private void initNotificationChannel(String channelName) {
        NotificationManager notificationManager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence name = getString(R.string.app_name);
            NotificationChannel channel = new NotificationChannel(channelName, name, NotificationManager.IMPORTANCE_DEFAULT);
            notificationManager.createNotificationChannel(channel);
        }
    }
}
