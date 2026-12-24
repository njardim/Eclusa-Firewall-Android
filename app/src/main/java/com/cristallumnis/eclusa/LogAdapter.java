// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The lines of the log in a list. */
class LogAdapter extends ArrayAdapter<String> {

    private List<String> all = Collections.emptyList(); // also the ones that do not match the search
    private String search = "";

    LogAdapter(Context context) {
        super(context, 0);
    }

    void setLines(List<String> lines) {
        all = lines;
        show();
    }

    void search(String text) {
        search = text.toLowerCase(Locale.getDefault());
        show();
    }

    private void show() {
        setNotifyOnChange(false); // until all are there
        clear();
        for (String line : all) {
            if (search.isEmpty() || line.toLowerCase(Locale.getDefault()).contains(search)) {
                add(line);
            }
        }
        notifyDataSetChanged();
    }

    @Override
    public View getView(int position, View row, ViewGroup parent) {
        if (row == null) {
            row = LayoutInflater.from(getContext()).inflate(R.layout.activity_logs_row, parent, false);
        }
        String[] parts = getItem(position).split(Logs.SEPARATOR, 2);
        TextView date = row.findViewById(R.id.activity_logs_row_date);
        date.setText(parts.length > 1 ? parts[0] : "");
        TextView text = row.findViewById(R.id.activity_logs_row_text);
        text.setText(parts[parts.length - 1]);
        return row;
    }
}
