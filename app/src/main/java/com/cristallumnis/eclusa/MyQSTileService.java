// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** The tile in the quick settings of Android, which shows by itself if it is on or off. */
public class MyQSTileService extends TileService {

    private final BroadcastReceiver firewallState = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            showState();
        }
    };

    // The user can see the tile
    @Override
    public void onStartListening() {
        super.onStartListening();
        Global.registerInternal(this, firewallState, new IntentFilter(Global.FIREWALL_STATE_CHANGE));
        showState();
    }

    @Override
    public void onStopListening() {
        unregisterReceiver(firewallState);
        super.onStopListening();
    }

    // Only ever what the firewall really does: it can take a while to start, or fail
    private void showState() {
        boolean on = Global.getFirewallState();
        Tile tile = getQsTile();
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();

        if (!Global.getFirewallState()) {
            if (!ServiceFW.start(this, Global.FIREWALL_QS)) {
                Global.setAskFirst(true);
                startActivityAndCollapse(Global.openGUI());
            }
        } else if (isLocked()) {
            // Not everybody who holds the phone can let the blocked apps out
            unlockAndRun(this::stopFirewall);
        } else {
            stopFirewall();
        }
    }

    private void stopFirewall() {
        if (Global.getFirewallState()) {
            Global.sendCommand(Global.FIREWALL_STOP);
        }
    }
}
