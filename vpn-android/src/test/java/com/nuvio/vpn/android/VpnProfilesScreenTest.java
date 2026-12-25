package com.nuvio.vpn.android;

import static org.junit.Assert.*;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Looper;
import android.widget.RadioButton;
import com.nuvio.vpn.core.ProtectionMode;
import com.nuvio.vpn.core.VpnPreferences;
import com.wireguard.crypto.KeyPair;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.LooperMode;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.shadows.ShadowVpnService;

/** Importing a file and choosing what is protected, as a person does on Settings › VPN profiles. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {28, 35})
@LooperMode(LooperMode.Mode.PAUSED)
public final class VpnProfilesScreenTest {
    private static final int IMPORT_WIREGUARD = 202;
    private static final Uri FILE = Uri.parse("content://fixture.documents/wg.conf");
    private Context context;
    private TestAndroidKeyStore keys;
    private ActivityController<VpnProfilesActivity> screen;

    @Before public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        for (String name : new String[] {"vpn-scope-v1", "vpn-settings-v2"}) {
            for (String suffix : new String[] {"", ".bak", ".new"}) {
                File file = new File(context.getNoBackupFilesDir(), name + suffix);
                if (file.exists()) assertTrue(file.delete());
            }
        }
        keys = new TestAndroidKeyStore();
        VpnPlaybackProtection.initialize(context);
        VpnPlaybackProtection.setActiveUserProfile(1);
        for (AndroidProfileStore.Entry entry : new AndroidProfileStore(context).list()) new AndroidProfileStore(context).delete(entry.id);
        ShadowVpnService.setPrepareResult(null);
        ShadowAlertDialog.reset();
        // Android's own file picker, which the import buttons look for.
        ResolveInfo picker = new ResolveInfo();
        picker.activityInfo = new ActivityInfo();
        picker.activityInfo.packageName = "com.android.documentsui";
        picker.activityInfo.name = "com.android.documentsui.PickActivity";
        Shadows.shadowOf(context.getPackageManager()).addResolveInfoForIntent(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), picker);
    }

    @After public void tearDown() throws Exception {
        if (screen != null) screen.pause().stop().destroy();
        drain(null);
        if (keys != null) keys.close();
    }

    @Test public void choosingAProtectionFirstLeadsToTheImportAndThenTurnsItOn() throws Exception {
        VpnProfilesActivity page = open(null);
        click(page, "httpsId");
        assertEquals(ProtectionMode.OFF, saved().getMode());
        assertTrue(option(page, "offId").isChecked());
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("Says that a profile is needed", dialog);
        assertTrue(dialog.isShowing());
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        drain(page);

        pick(page, configuration(new KeyPair().getPrivateKey().toBase64()));
        drain(page);
        assertEquals(1, new AndroidProfileStore(context).list().size());
        assertEquals(ProtectionMode.HTTP_HTTPS, saved().getMode());
        assertNotNull(saved().getSelectedProfileId());
        assertTrue(option(page, "httpsId").isChecked());
    }

    @Test public void anImportedFileIsSelectedButStaysOffAndEveryModeCanThenBeChosen() throws Exception {
        VpnProfilesActivity page = open(null);
        pick(page, configuration(new KeyPair().getPrivateKey().toBase64()));
        drain(page);
        assertNotNull(saved().getSelectedProfileId());
        assertEquals(ProtectionMode.OFF, saved().getMode());
        click(page, "httpId");
        assertEquals(ProtectionMode.HTTP_ONLY, saved().getMode());
        click(page, "httpsId");
        assertEquals(ProtectionMode.HTTP_HTTPS, saved().getMode());
        click(page, "appId");
        assertEquals(ProtectionMode.APP_WIDE, saved().getMode());
        click(page, "offId");
        assertEquals(ProtectionMode.OFF, saved().getMode());
    }

    @Test public void aFilePickedWhileThePageWasRebuiltIsStillImported() throws Exception {
        Bundle state = new Bundle();
        state.putInt("vpn_user", 1);
        screen = Robolectric.buildActivity(VpnProfilesActivity.class).create(state).start();
        // Android hands the result over before the saved profiles have been read.
        pick(screen.get(), configuration(new KeyPair().getPrivateKey().toBase64()));
        screen.resume().visible();
        drain(screen.get());
        assertEquals(1, new AndroidProfileStore(context).list().size());
    }

    @Test public void aFileWithoutItsPrivateKeyAsksForIt() throws Exception {
        VpnProfilesActivity page = open(null);
        pick(page, configuration("<insert_your_private_key_here>"));
        drain(page);
        assertEquals(0, new AndroidProfileStore(context).list().size());
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertTrue(dialog.isShowing());
    }

    @Test public void aRefusedFileSaysWhyInADialog() throws Exception {
        VpnProfilesActivity page = open(null);
        pick(page, "hello");
        drain(page);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull(dialog);
        assertTrue(Shadows.shadowOf(dialog).getMessage().toString().contains("Interface"));
    }

    @Test public void coveringTorrentsUsesFullAppOnlyWhileATorrentNeedsIt() throws Exception {
        VpnProfilesActivity page = open(null);
        pick(page, configuration(new KeyPair().getPrivateKey().toBase64()));
        drain(page);
        click(page, "torrentsId");
        assertTrue(VpnSafety.coversTorrents(context));
        assertEquals(ProtectionMode.HTTP_HTTPS, saved().getMode());
        Field held = VpnSafety.class.getDeclaredField("torrents");
        held.setAccessible(true);
        held.setBoolean(null, true);
        try {
            AndroidVpnSettings settings = new AndroidVpnSettings(context);
            assertEquals(ProtectionMode.APP_WIDE, settings.read().getMode());
            assertEquals(ProtectionMode.HTTP_HTTPS, settings.saved().getMode());
            settings.selectProfile(settings.read().getSelectedProfileId());
            assertEquals("Choosing a profile keeps the person's mode", ProtectionMode.HTTP_HTTPS, settings.saved().getMode());
        } finally { held.setBoolean(null, false); }
        page = open(null);
        assertTrue(option(page, "torrentsId").isChecked());
        click(page, "httpsId");
        assertFalse(VpnSafety.coversTorrents(context));
    }

    @Test public void fileDownloadsBorrowFullAppAndGiveItBack() throws Exception {
        VpnSafety.beforeFile(() -> false); // VPN off: nothing to wait for
        VpnProfilesActivity page = open(null);
        pick(page, configuration(new KeyPair().getPrivateKey().toBase64()));
        drain(page);
        click(page, "httpsId");
        Field files = VpnSafety.class.getDeclaredField("files");
        files.setAccessible(true);
        files.setBoolean(null, true);
        try {
            assertEquals(ProtectionMode.APP_WIDE, new AndroidVpnSettings(context).read().getMode());
            assertFalse("A file download is no torrent", VpnSafety.torrentsHeld());
            VpnSafety.torrentsStopped();
            assertEquals("Torrents ending leaves it", ProtectionMode.APP_WIDE, new AndroidVpnSettings(context).read().getMode());
            VpnSafety.filesStopped();
            drain(page);
            assertEquals(ProtectionMode.HTTP_HTTPS, new AndroidVpnSettings(context).read().getMode());
        } finally { files.setBoolean(null, false); }
    }

    @Test public void torrentsWithoutAVpnAreRefusedOnlyWhenChosen() throws Exception {
        VpnSafety.beforeTorrent(() -> false);
        VpnProfilesActivity page = open(null);
        ((android.widget.Switch) field(page, "blockTorrents")).performClick();
        drain(page);
        assertTrue(VpnSafety.blocksTorrents(context));
        assertThrows(java.io.IOException.class, () -> VpnSafety.beforeTorrent(() -> false));
        assertTrue(VpnSafety.torrentsMustStop());
        assertEquals(VpnPlaybackProtection.PeerCover.BLOCKED, VpnPlaybackProtection.beforeTorrentCover());
        ((android.widget.Switch) field(page, "blockTorrents")).performClick();
        drain(page);
        assertFalse(VpnSafety.torrentsMustStop());
    }

    @Test public void theTestButtonSaysWhetherTheAddressChanged() throws Exception {
        VpnIpCheck.Seen home = VpnIpCheck.parse("ip=203.0.113.7\nloc=US\n");
        VpnIpCheck.Seen[] tunnel = {VpnIpCheck.parse("ip=198.51.100.9\nloc=NL\n")};
        VpnProfilesActivity.lookup = new VpnIpCheck.Lookup() {
            @Override public VpnIpCheck.Seen normal(ProtectionMode mode) { return home; }
            @Override public VpnIpCheck.Seen protectedStream(ProtectionMode mode) throws java.io.IOException {
                if (tunnel[0] == null) throw new java.io.IOException("The VPN server rejected the login.");
                return tunnel[0];
            }
        };
        try {
            VpnProfilesActivity page = open(null);
            assertEquals(page.getString(R.string.vpn_test_unprotected), test(page));
            pick(page, configuration(new KeyPair().getPrivateKey().toBase64()));
            drain(page);
            click(page, "httpsId");
            assertEquals(page.getString(R.string.vpn_test_protected), test(page));
            String detail = text(page, "testDetail");
            assertTrue(detail, detail.contains("203.0.113.7") && detail.contains("198.51.100.9") && detail.contains("Netherlands"));
            tunnel[0] = home;
            assertEquals(page.getString(R.string.vpn_test_unprotected), test(page));
            tunnel[0] = null;
            assertEquals(page.getString(R.string.vpn_test_no_connection), test(page));
            assertTrue(text(page, "testDetail").contains("rejected the login"));
        } finally { VpnProfilesActivity.lookup = VpnIpCheck.NETWORK; }
    }

    private String test(VpnProfilesActivity page) throws Exception {
        ((android.view.View) field(page, "testAction")).performClick();
        ((ExecutorService) field(page, "testWorker")).submit(() -> {}).get(5, TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        return text(page, "testTitle");
    }

    private static String text(VpnProfilesActivity page, String name) throws Exception {
        return ((android.widget.TextView) field(page, name)).getText().toString();
    }

    private static Object field(VpnProfilesActivity page, String name) throws Exception {
        Field field = VpnProfilesActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(page);
    }

    private VpnProfilesActivity open(Bundle state) throws Exception {
        screen = Robolectric.buildActivity(VpnProfilesActivity.class).create(state).start().resume().visible();
        drain(screen.get());
        return screen.get();
    }

    private void pick(VpnProfilesActivity page, String text) {
        Shadows.shadowOf(context.getContentResolver()).registerInputStream(FILE,
                new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
        page.onActivityResult(IMPORT_WIREGUARD, Activity.RESULT_OK, new Intent().setData(FILE));
    }

    private void click(VpnProfilesActivity page, String field) throws Exception {
        RadioButton button = option(page, field);
        assertTrue(button.isEnabled());
        button.performClick();
        drain(page);
    }

    private static RadioButton option(VpnProfilesActivity page, String field) throws Exception {
        Field id = VpnProfilesActivity.class.getDeclaredField(field);
        id.setAccessible(true);
        return page.findViewById(id.getInt(page));
    }

    private VpnPreferences saved() throws Exception { return new AndroidVpnSettings(context).read(); }

    private static String configuration(String privateKey) throws Exception {
        return "[Interface]\nPrivateKey = " + privateKey + "\nAddress = 192.0.2.2/32\nDNS = 192.0.2.53\n[Peer]\nPublicKey = "
                + new KeyPair().getPublicKey().toBase64() + "\nAllowedIPs = 0.0.0.0/0\nEndpoint = 192.0.2.1:51820\n";
    }

    private static void drain(VpnProfilesActivity page) throws Exception {
        Field shared = VpnPlaybackProtection.class.getDeclaredField("worker");
        shared.setAccessible(true);
        Field own = VpnProfilesActivity.class.getDeclaredField("worker");
        own.setAccessible(true);
        for (int i = 0; i < 6; i++) {
            if (page != null) ((ExecutorService) own.get(page)).submit(() -> {}).get(5, TimeUnit.SECONDS);
            ((ExecutorService) shared.get(null)).submit(() -> {}).get(5, TimeUnit.SECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }
}
