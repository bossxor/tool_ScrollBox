package com.bossxor.scrollbox;

import android.content.Context;
import android.preference.PreferenceManager;
import android.util.Log;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class FileOrder {
    private FileOrder() {}

    static void apply(String directory, List<bw> rows) {
        Context context = SbUx.appCtx();
        if (context == null || directory == null || rows == null) return;
        String mode = PreferenceManager.getDefaultSharedPreferences(context)
                .getString("scrollbox_file_order", "name");

        int firstFile = 0;
        while (firstFile < rows.size()) {
            bw row = rows.get(firstFile);
            if (row.c && !".".equals(row.a) && !"..".equals(row.a)) break;
            firstFile++;
        }
        if (rows.size() - firstFile < 2) return;
        List<bw> files = rows.subList(firstFile, rows.size());
        final bx names = new bx(0);
        final Map<String, String> times = "recent".equals(mode)
                ? readTimes(directory) : Collections.<String, String>emptyMap();
        Collections.sort(files, new Comparator<bw>() {
            @Override public int compare(bw left, bw right) {
                String a = times.get(left.a);
                String b = times.get(right.a);
                if (a == null && b != null) return 1;
                if (a != null && b == null) return -1;
                if (a != null) {
                    int order = b.compareTo(a);
                    if (order != 0) return order;
                }
                return names.compare(left, right);
            }
        });
    }

    private static Map<String, String> readTimes(String directory) {
        Map<String, String> times = new HashMap<String, String>();
        String prefix = directory.endsWith("/") ? directory : directory + "/";
        try {
            Field records = ij.class.getDeclaredField("p");
            Field count = ij.class.getDeclaredField("q");
            records.setAccessible(true);
            count.setAccessible(true);
            dt[] recent = (dt[]) records.get(null);
            if (recent == null) return times;
            int limit = Math.min(count.getInt(null), recent.length);
            for (int i = 0; i < limit; i++) {
                dt item = recent[i];
                if (item == null || item.c == null || !item.c.startsWith(prefix)) continue;
                String name = item.c.substring(prefix.length());
                String time = item.e;
                if (name.indexOf('/') >= 0 || time == null || time.length() < 16
                        || time.startsWith("1970")) continue;
                String previous = times.get(name);
                if (previous == null || time.compareTo(previous) > 0) times.put(name, time);
            }
        } catch (Exception error) {
            Log.w("ScrollBox", "Unable to read file-order timestamps", error);
        }
        return times;
    }
}
