// Changed since version 66 of Karma Firewall: see README.md
package net.stargw.karma;

import android.content.Context;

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

        Global.toggleApp(app.UID2);

        notifyDataSetChanged();
    }
}
