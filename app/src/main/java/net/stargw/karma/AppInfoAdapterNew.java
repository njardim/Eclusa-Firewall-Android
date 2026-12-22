package net.stargw.karma;

import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;

public class AppInfoAdapterNew extends AppInfoAdapter

{

    public AppInfoAdapterNew(Context context, ArrayList<AppInfo> apps) {
        super(context, apps);

        // listener = we overide the action

    }

    @Override
    public void action(int position) {

        AppInfo app = getItem(position);

        AppInfo thisApp = Global.appListFW.get(app.UID2);

        // If we want to use 40 for new blocked then 40 becomes 20 here...
        if (thisApp != null) {
            if (thisApp.fw >= 30) {
                thisApp.fw = 10;
            } else {
                thisApp.fw = 30;
            }

            Rules.set(thisApp.UID2, thisApp.fw);

            Global.updateMyWidgets();

            // adapter.notifyDataSetChanged(); // maybe need this
            notifyDataSetChanged();

            if (Global.getFirewallState() == true) {

                Intent serviceIntent = new Intent(Global.getContext(), ServiceFW.class);
                serviceIntent.putExtra("command", Global.FIREWALL_RESTART); // can we pass app
                Global.getContext().startService(serviceIntent);
            }

        }
    }
}
