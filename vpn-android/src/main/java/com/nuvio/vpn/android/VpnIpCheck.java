package com.nuvio.vpn.android;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.VpnService;
import com.nuvio.vpn.core.ProtectionMode;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import javax.net.SocketFactory;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * The "Test VPN" button: asks an outside service which address it sees, once on the device's normal
 * connection and once the way a protected stream goes out, and compares the two.
 */
final class VpnIpCheck {
    private VpnIpCheck() { }

    enum Verdict { OFF, OTHER_VPN, PROTECTED, SAME_ADDRESS, NO_CONNECTION, NOT_COMPARED }

    /** An address as a website sees it, with its two-letter country when the service gave one. */
    static final class Seen {
        final InetAddress ip;
        final String country;
        Seen(InetAddress ip, String country) { this.ip = ip; this.country = country; }
        String countryName() { return country == null ? null : new Locale("", country).getDisplayCountry(); }
    }

    static final class Result {
        final ProtectionMode mode;
        final Verdict verdict;
        final Seen normal, vpn;
        /** The normal connection is itself another VPN app's, so its address isn't the provider's. */
        final boolean otherVpn;
        final String reason;
        Result(ProtectionMode mode, Seen normal, Seen vpn, boolean connected, boolean otherVpn, String reason) {
            this.mode = mode; this.normal = normal; this.vpn = vpn; this.otherVpn = otherVpn; this.reason = reason;
            Verdict own = verdict(mode, normal, vpn, connected);
            verdict = own == Verdict.OFF && otherVpn ? Verdict.OTHER_VPN : own;
        }
    }

    interface Lookup {
        Seen normal(ProtectionMode mode) throws IOException;
        /** Null when the VPN works but the address couldn't be read; throws when there is no working VPN. */
        Seen protectedStream(ProtectionMode mode) throws IOException;
    }

    /** Numeric hosts: finding the normal address needs no name lookup, and both sides use IPv4. */
    private static final String[] SECURE = {
            "https://1.1.1.1/cdn-cgi/trace", "https://1.0.0.1/cdn-cgi/trace",
    };
    /** HTTP-only protection covers http:// alone, so that is what has to be tried. */
    private static final String[] PLAIN = {
            "http://1.1.1.1/cdn-cgi/trace", "http://www.cloudflare.com/cdn-cgi/trace", "http://api.ipify.org",
    };
    private static final int TIMEOUT_MS = 6000;

    static Verdict verdict(ProtectionMode mode, Seen normal, Seen vpn, boolean connected) {
        if (mode == ProtectionMode.OFF) return Verdict.OFF;
        if (!connected) return Verdict.NO_CONNECTION;
        // An IPv4 and an IPv6 address always differ, which would prove nothing.
        if (normal == null || vpn == null || normal.ip.getAddress().length != vpn.ip.getAddress().length) return Verdict.NOT_COMPARED;
        return normal.ip.equals(vpn.ip) ? Verdict.SAME_ADDRESS : Verdict.PROTECTED;
    }

    /** Off the main thread. Connects the VPN first when it is waiting for a stream. */
    static Result run(Context context, ProtectionMode mode, Lookup lookup) {
        Seen normal = null, vpn = null;
        String reason = null;
        boolean connected = false;
        if (mode != ProtectionMode.OFF) {
            try { vpn = lookup.protectedStream(mode); connected = true; }
            catch (IOException | RuntimeException failure) { reason = failure instanceof IOException ? failure.getMessage() : null; }
        }
        try { normal = lookup.normal(mode); } catch (IOException | RuntimeException unavailable) { /* shown as unknown */ }
        return new Result(mode, normal, vpn, connected, mode != ProtectionMode.APP_WIDE && onVpn(context), reason);
    }

    static final Lookup NETWORK = new Lookup() {
        @Override public Seen normal(ProtectionMode mode) throws IOException {
            OkHttpClient.Builder builder = new OkHttpClient.Builder().proxy(Proxy.NO_PROXY).followRedirects(false)
                    .connectTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS).readTimeout(TIMEOUT_MS, TimeUnit.MILLISECONDS);
            // Full app sends everything through the VPN: only a socket taken out of it shows the normal address.
            if (mode == ProtectionMode.APP_WIDE) builder.socketFactory(new OutsideVpn());
            OkHttpClient client = builder.build();
            try {
                for (String address : SECURE) {
                    try (Response response = client.newCall(new Request.Builder().url(address).build()).execute()) {
                        if (response.code() != 200 || response.body() == null) continue;
                        Seen seen = parse(read(response.body().byteStream()));
                        if (seen != null) return seen;
                    } catch (IOException next) { /* try the other address */ }
                }
            } finally { client.connectionPool().evictAll(); }
            return null;
        }

        @Override public Seen protectedStream(ProtectionMode mode) throws IOException {
            VpnPlaybackProtection.beforeRequest(mode == ProtectionMode.HTTP_ONLY ? PLAIN[0] : SECURE[0]);
            for (String address : mode == ProtectionMode.HTTP_ONLY ? PLAIN : SECURE) {
                HttpURLConnection connection = null;
                try {
                    connection = VpnHttpClient.openConnection(new URL(address));
                    connection.setConnectTimeout(TIMEOUT_MS);
                    connection.setReadTimeout(TIMEOUT_MS);
                    // A redirect to https:// would leave what HTTP-only protection covers.
                    connection.setInstanceFollowRedirects(false);
                    connection.setUseCaches(false);
                    if (connection.getResponseCode() != 200) continue;
                    Seen seen = parse(read(connection.getInputStream()));
                    if (seen != null) return seen;
                } catch (IOException next) { /* try the next address */ }
                finally { if (connection != null) connection.disconnect(); }
            }
            return null;
        }
    };

    private static String read(InputStream source) throws IOException {
        try (InputStream input = source) {
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            int n;
            while (bytes.size() < 4096 && (n = input.read(buffer)) != -1) bytes.write(buffer, 0, n);
            return new String(bytes.toByteArray(), StandardCharsets.US_ASCII);
        }
    }

    /** Reads either "ip=…" and "loc=…" lines or an answer that is just the address. */
    static Seen parse(String body) {
        String ip = null, country = null;
        for (String line : body.split("\n")) {
            if (line.startsWith("ip=")) ip = line.substring(3).trim();
            else if (line.startsWith("loc=")) country = line.substring(4).trim();
        }
        if (ip == null) ip = body.trim();
        // XX and T1 stand for an unknown country and Tor.
        if (country != null && (!country.matches("[A-Z]{2}") || country.equals("XX"))) country = null;
        try { return new Seen(com.wireguard.config.InetAddresses.parse(ip), country); }
        catch (com.wireguard.config.ParseException | IllegalArgumentException notAnAddress) { return null; }
    }

    static boolean onVpn(Context context) {
        try {
            ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
            Network active = manager == null ? null : manager.getActiveNetwork();
            NetworkCapabilities caps = active == null ? null : manager.getNetworkCapabilities(active);
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        } catch (RuntimeException unavailable) { return false; }
    }

    private static final class OutsideVpn extends SocketFactory {
        private final VpnService vpn = new VpnService();
        @Override public Socket createSocket() throws IOException {
            Socket socket = new Socket();
            // Binding creates the descriptor that protect() marks.
            socket.bind(new InetSocketAddress(0));
            if (!vpn.protect(socket)) {
                socket.close();
                throw new IOException("The normal connection is unavailable.");
            }
            return socket;
        }
        @Override public Socket createSocket(String host, int port) { throw new UnsupportedOperationException(); }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) { throw new UnsupportedOperationException(); }
        @Override public Socket createSocket(InetAddress host, int port) { throw new UnsupportedOperationException(); }
        @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) { throw new UnsupportedOperationException(); }
    }
}
