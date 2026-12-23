package com.cristallumnis.eclusa;

import android.app.Dialog;
import android.content.Context;
import android.widget.TextView;

/** Android gives the title of a dialog one line and cuts the rest, but in many languages it needs two. */
class MessageDialog extends Dialog {

    MessageDialog(Context context) {
        super(context);
    }

    @Override
    public void setTitle(CharSequence title) {
        super.setTitle(title);
        TextView view = (TextView) findViewById(android.R.id.title);
        if (view != null) {
            view.setSingleLine(false);
            view.setMaxLines(3);
        }
    }
}
