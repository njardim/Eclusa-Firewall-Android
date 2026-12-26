package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.PendingIntent;
import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPendingIntent;
import org.robolectric.shadows.ShadowTileService;
import org.robolectric.shadows.ShadowVpnService;
import org.robolectric.util.ReflectionHelpers;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/** The tile in the quick settings must not say that the firewall is on when it is not. */
public class TileTest extends FirewallTestCase {

    private MyQSTileService tile;
    private ServiceFW service;

    @Before
    public void openPanel() {
        service = service();
        drainStartedServices();
        tile = Robolectric.buildService(MyQSTileService.class).create().get();
        tile.onStartListening();
    }

    private ShadowTileService shadow() {
        return Shadow.extract(tile);
    }

    /** Do what the app asked the service to do. */
    private void runCommand() {
        send(service, nextCommand());
        ShadowLooper.idleMainLooper();
    }

    @Test
    public void tileFollowsTheFirewall() {
        assertEquals(Tile.STATE_INACTIVE, tile.getQsTile().getState());

        tile.onClick();
        assertEquals(Tile.STATE_INACTIVE, tile.getQsTile().getState()); // not yet
        runCommand();
        assertEquals(Tile.STATE_ACTIVE, tile.getQsTile().getState());

        tile.onClick();
        runCommand();
        assertEquals(Tile.STATE_INACTIVE, tile.getQsTile().getState());
    }

    @Test
    public void tileStaysOffIfTheFirewallCannotStart() {
        ShadowVpnBuilder.failure = new IllegalStateException("Cannot create interface");

        tile.onClick();
        runCommand();

        assertEquals(Tile.STATE_INACTIVE, tile.getQsTile().getState());
    }

    @Test
    public void tileStaysOnWhenThePanelCloses() {
        tile.onClick();
        runCommand();

        tile.onStopListening();

        assertEquals(Tile.STATE_ACTIVE, tile.getQsTile().getState());
    }

    @Test
    public void lockedPhoneHasToBeUnlockedToTurnTheFirewallOff() {
        tile.onClick();
        runCommand();

        shadow().setLocked(true);
        tile.onClick();

        assertFalse(tile.isLocked()); // we asked for it, and Robolectric is quick to unlock
        assertEquals(Global.FIREWALL_STOP, nextCommand());
    }

    @Test
    public void lockedPhoneCanTurnTheFirewallOn() {
        shadow().setLocked(true);
        tile.onClick();

        assertTrue(tile.isLocked());
        assertEquals(Global.FIREWALL_QS, nextCommand());
    }

    /** Or nothing would seem to happen if the user does not want notifications. */
    @Test
    public void tileOpensTheAppIfTheUserHasToAgreeFirst() throws Exception {
        ShadowVpnService.setPrepareResult(new Intent("consent"));
        List<PendingIntent> opened = new ArrayList<>();
        Class<?> panel = Class.forName("android.service.quicksettings.IQSService"); // Robolectric has none
        ReflectionHelpers.setField(TileService.class, tile, "mService", Proxy.newProxyInstance(
                panel.getClassLoader(), new Class<?>[]{panel}, (proxy, method, args) -> {
                    if (method.getName().equals("startActivity")) {
                        opened.add((PendingIntent) args[1]);
                    }
                    return null;
                }));

        tile.onClick();

        assertNull(nextCommand());
        Intent intent = ((ShadowPendingIntent) Shadow.extract(opened.get(0))).getSavedIntent();
        assertEquals(ActivityMain.class.getName(), intent.getComponent().getClassName());
        assertTrue(Global.isAskFirst());
    }
}
