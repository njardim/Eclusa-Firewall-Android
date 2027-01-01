// Modified for Eclusa Firewall: see LICENSE
package com.cristallumnis.eclusa;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Filter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** The lines of the log in a list. */
class LogAdapter extends ArrayAdapter<String> {

    // Android runs this on another thread: a log can have 5 MB, and the screen and the firewall must
    // not wait for it. If the user types faster than that, it skips the searches in between
    private final Filter filter = new Filter() {
        @Override
        protected FilterResults performFiltering(CharSequence search) {
            List<String> found = find(Logs.read(), search.toString());
            FilterResults results = new FilterResults();
            results.values = found;
            results.count = found.size();
            return results;
        }

        @Override
        protected void publishResults(CharSequence search, FilterResults results) {
            setNotifyOnChange(false); // until all are there
            clear();
            if (results.values != null) { // or it failed
                ((List<?>) results.values).forEach(line -> add((String) line));
            }
            notifyDataSetChanged();
        }
    };

    LogAdapter(Context context) {
        super(context, 0);
    }

    // Shows the lines that the log has now, and that match the search
    @Override
    public Filter getFilter() {
        return filter;
    }

    static List<String> find(List<String> lines, String search) {
        String text = BaseActivity.simplify(search);
        if (text.isEmpty()) {
            return lines;
        }
        List<String> found = new ArrayList<>();
        for (String line : lines) {
            if (BaseActivity.simplify(line).contains(text)) {
                found.add(line);
            }
        }
        return found;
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
