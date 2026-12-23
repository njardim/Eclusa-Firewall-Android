// Changed from the original version: see README.md
package com.cristallumnis.eclusa;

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

        Global.toggleApp(mContext, app, this::notifyDataSetChanged);
    }
}
