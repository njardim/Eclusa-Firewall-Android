package com.cristallumnis.eclusa;

import android.app.AlertDialog;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ProgressBar;

//
// Shows how far Global.getAppList() is. It looks for itself: a broadcast for every app is
// expensive, and nobody needs it when the app list is refreshed in the background.
//
class AppListDialog extends AlertDialog implements Runnable {

    private static final int REFRESH = 200; // ms

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ProgressBar progress;

    AppListDialog(Context context) {
        super(context);

        setTitle(R.string.LoadingApps);
        setMessage(context.getString(R.string.InfoLoadingApps));
        View view = View.inflate(getContext(), R.layout.dialog_progress, null);
        progress = view.findViewById(R.id.progBar);
        setView(view);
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
