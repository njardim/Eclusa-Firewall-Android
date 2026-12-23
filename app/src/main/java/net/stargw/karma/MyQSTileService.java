// Changed since version 66 of Karma Firewall: see README.md
package net.stargw.karma;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import androidx.annotation.RequiresApi;

@RequiresApi(api = Build.VERSION_CODES.N)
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
        tile.setLabel(on ? "FW ON" : "FW OFF");
        tile.setIcon(Icon.createWithResource(this, R.drawable.vpn_connected2));
        tile.updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();

        if (!Global.getFirewallState()) {
            ServiceFW.start(this, Global.FIREWALL_QS);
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
