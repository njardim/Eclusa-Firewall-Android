package com.cristallumnis.eclusa;

import android.app.Dialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.ProgressBar;
import android.widget.TextView;

//
// Shows how far Global.getAppList() is. It looks for itself: a broadcast for every app is
// expensive, and nobody needs it when the app list is refreshed in the background.
//
class AppListDialog extends Dialog implements Runnable {

    private static final int REFRESH = 200; // ms

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ProgressBar progress;

    AppListDialog(Context context) {
        super(context);

        setContentView(R.layout.dialog_progress);
        setTitle(R.string.LoadingApps);
        ((TextView) findViewById(R.id.infoMessage)).setText(R.string.BuildingApps);
        ((TextView) findViewById(R.id.infoMessage2)).setText(R.string.InfoLoadingApps);
        progress = (ProgressBar) findViewById(R.id.progBar);
    }

    @Override
    protected void onStart() {
        super.onStart();
        run();
    }

    @Override
    protected void onStop() {
        handler.removeCallbacks(this);
        super.onStop();
    }

    @Override
    public void run() {
        progress.setProgress(100 * Global.packageCurrent / Math.max(1, Global.packageMax));
        handler.postDelayed(this, REFRESH);
    }
}
