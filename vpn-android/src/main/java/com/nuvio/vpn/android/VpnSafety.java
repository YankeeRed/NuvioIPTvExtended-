package com.nuvio.vpn.android;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import com.nuvio.vpn.core.ProtectionMode;
import java.io.IOException;
import java.util.function.BooleanSupplier;

/**
 * Per-device safety choices on top of the protection mode: covering torrents, the kill switch and
 * refusing torrents no VPN covers.
 *
 * <p>"Streams + torrents" is HTTP + HTTPS with {@link #coversTorrents} on. A torrent engine can't use
 * the stream proxy, so while one is in use the mode in effect is Full app ({@link #inEffect}); the
 * saved mode never changes. Downloads of files that aren't videos borrow Full app the same way.
 */
public final class VpnSafety {
    private static final String PREFS = "nuvio_vpn_safety";
    private static final String TORRENTS = "cover_torrents", KILL_SWITCH = "kill_switch", BLOCK_TORRENTS = "block_torrents";
    /** Who needs Full app for now. */
    private static volatile boolean torrents, files;
    private static volatile boolean replacedOther;

    private VpnSafety() { }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
    private static boolean get(Context context, String key) {
        try { return prefs(context).getBoolean(key, false); } catch (RuntimeException unavailable) { return false; }
    }
    private static boolean set(Context context, String key, boolean value) {
        return get(context, key) == value || prefs(context).edit().putBoolean(key, value).commit();
    }

    static boolean coversTorrents(Context context) { return get(context, TORRENTS); }
    static boolean setCoversTorrents(Context context, boolean value) { return set(context, TORRENTS, value); }
    static boolean killSwitch(Context context) { return get(context, KILL_SWITCH); }
    static boolean setKillSwitch(Context context, boolean value) { return set(context, KILL_SWITCH, value); }
    static boolean blocksTorrents(Context context) { return get(context, BLOCK_TORRENTS); }
    static boolean setBlocksTorrents(Context context, boolean value) { return set(context, BLOCK_TORRENTS, value); }

    /** The mode that applies right now for a saved one. */
    static ProtectionMode inEffect(ProtectionMode saved) {
        return held() && saved.isPlaybackScoped() ? ProtectionMode.APP_WIDE : saved;
    }

    /** Whether a Full app connection that fails must leave nothing but a dead end behind. */
    static boolean holdsTraffic(Context context) {
        return held() || killSwitch(context) || blocksTorrents(context);
    }

    private static boolean held() { return torrents || files; }
    public static boolean torrentsHeld() { return torrents; }

    /**
     * Worker thread, before the torrent engine may open a socket. Waits for the VPN that has to cover it;
     * throws with a message for people when there isn't one.
     */
    public static void beforeTorrent(BooleanSupplier cancelled) throws IOException {
        Context app = VpnPlaybackProtection.application();
        ProtectionMode saved = new AndroidVpnSettings(app).saved().getMode();
        boolean covers = coversTorrents(app) && saved == ProtectionMode.HTTP_HTTPS;
        if (!covers && !blocksTorrents(app)) return;
        // Covered only until the file downloads end: the torrent then has to keep the VPN itself.
        if (VpnPlaybackProtection.peerCover() == VpnPlaybackProtection.PeerCover.COVERED && !(covers && files)) return;
        if (!covers && saved != ProtectionMode.APP_WIDE)
            throw new IOException(app.getString(R.string.vpn_torrent_blocked));
        boolean started = covers && !torrents;
        if (started) hold(app, true, files);
        try {
            VpnPlaybackProtection.beforeRequest("https://1.1.1.1/", cancelled);
            if (VpnPlaybackProtection.peerCover() != VpnPlaybackProtection.PeerCover.COVERED)
                throw new IOException(app.getString(R.string.vpn_torrent_blocked));
        } catch (IOException | RuntimeException failure) {
            if (started) torrentsStopped();
            throw failure;
        }
    }

    /** Only once the torrent engine is closed: the VPN goes back to covering streams. */
    public static void torrentsStopped() { if (torrents) release(false, files); }

    /** What covers a file download about to start; it takes Full app for itself in the streams modes. */
    public static VpnPlaybackProtection.PeerCover beforeFileCover() {
        VpnPlaybackProtection.PeerCover cover = VpnPlaybackProtection.peerCover();
        if (cover != VpnPlaybackProtection.PeerCover.STREAMS_ONLY) return cover;
        try {
            return otherVpnRunning(VpnPlaybackProtection.application())
                    ? VpnPlaybackProtection.PeerCover.REPLACES_OTHER_VPN : VpnPlaybackProtection.PeerCover.COVERED;
        } catch (IOException unavailable) { return cover; }
    }

    /**
     * Worker thread, before a file that isn't a video downloads: puts the whole app on the VPN and waits for
     * it. Does nothing while VPN protection is off. Throws rather than let the download go uncovered.
     */
    public static void beforeFile(BooleanSupplier cancelled) throws IOException {
        Context app = VpnPlaybackProtection.application();
        ProtectionMode saved = new AndroidVpnSettings(app).saved().getMode();
        if (saved == ProtectionMode.OFF) return;
        boolean covered = VpnPlaybackProtection.peerCover() == VpnPlaybackProtection.PeerCover.COVERED;
        if (covered && !torrents) return;
        if (saved.isPlaybackScoped() && !files) hold(app, torrents, true);
        VpnPlaybackProtection.beforeRequest("https://1.1.1.1/", cancelled);
        if (VpnPlaybackProtection.peerCover() != VpnPlaybackProtection.PeerCover.COVERED)
            throw new IOException(app.getString(R.string.vpn_file_not_covered));
    }

    /** Only once no file download is going or waiting to go on. */
    public static void filesStopped() { if (files) release(torrents, false); }

    private static void release(boolean keepTorrents, boolean keepFiles) {
        Context app;
        try { app = VpnPlaybackProtection.application(); }
        catch (IOException unavailable) { torrents = keepTorrents; files = keepFiles; return; }
        hold(app, keepTorrents, keepFiles);
        if (replacedOther && !held()) {
            replacedOther = false;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> android.widget.Toast.makeText(app,
                    R.string.vpn_other_was_replaced, android.widget.Toast.LENGTH_LONG).show());
        }
    }

    /** True when a running torrent engine has to be closed because its traffic could leave uncovered. */
    public static boolean torrentsMustStop() {
        Context app;
        try { app = VpnPlaybackProtection.application(); } catch (IOException unavailable) { return false; }
        if (!torrents && !blocksTorrents(app)) return false;
        // A failed Full app connection keeps its traffic, so the torrent just waits for it.
        return !VpnConnectionService.keepsTraffic()
                && VpnPlaybackProtection.peerCover() != VpnPlaybackProtection.PeerCover.COVERED;
    }

    private static synchronized void hold(Context app, boolean forTorrents, boolean forFiles) {
        boolean before = held();
        if (!before && (forTorrents || forFiles)) replacedOther = otherVpnRunning(app);
        torrents = forTorrents;
        files = forFiles;
        if (before == held()) return;
        try { VpnPlaybackProtection.settings(); } catch (IOException unreadable) { /* the next read reports it */ }
        VpnConnectionService.userProfileChanged(app);
    }

    /** Another app's VPN is on for the device, including when Nuvio is excluded from it. */
    static boolean otherVpnRunning(Context context) {
        if (VpnConnectionService.isRunning() && VpnConnectionService.snapshot().mode == ProtectionMode.APP_WIDE) return false;
        try {
            ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
            if (manager == null) return false;
            for (Network network : manager.getAllNetworks()) {
                NetworkCapabilities caps = manager.getNetworkCapabilities(network);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
        } catch (RuntimeException unavailable) { /* counts as none */ }
        return false;
    }
}
