package com.cristallumnis.eclusa;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.service.quicksettings.Tile;

import org.junit.Before;
import org.junit.Test;
import org.robolectric.Robolectric;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowTileService;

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

    private void assertTile(int state, String label) {
        assertEquals(label, tile.getQsTile().getLabel());
        assertEquals(state, tile.getQsTile().getState());
    }

    @Test
    public void tileFollowsTheFirewall() {
        assertTile(Tile.STATE_INACTIVE, "FW OFF");

        tile.onClick();
        assertTile(Tile.STATE_INACTIVE, "FW OFF"); // not yet
        runCommand();
        assertTile(Tile.STATE_ACTIVE, "FW ON");

        tile.onClick();
        runCommand();
        assertTile(Tile.STATE_INACTIVE, "FW OFF");
    }

    @Test
    public void tileStaysOffIfTheFirewallCannotStart() {
        ShadowVpnBuilder.failure = new IllegalStateException("Cannot create interface");

        tile.onClick();
        runCommand();

        assertTile(Tile.STATE_INACTIVE, "FW OFF");
    }

    @Test
    public void tileStaysOnWhenThePanelCloses() {
        tile.onClick();
        runCommand();

        tile.onStopListening();

        assertTile(Tile.STATE_ACTIVE, "FW ON");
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
}
