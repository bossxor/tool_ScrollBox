package com.bossxor.scrollbox;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

/** Additions to the legacy text viewer: keeps text below the status bar; contents and images for epub. */
public final class ViewerUi {
    private ViewerUi() {}

    private static final int STRIP = 44;

    public static void attach(final Activity a) {
        final FrameLayout content = (FrameLayout) a.findViewById(android.R.id.content);
        if (content == null || content.getTag() != null) return;
        final TextView toc = chip(a, content, "목차", Gravity.BOTTOM | Gravity.LEFT);
        final TextView images = chip(a, content, "삽화", Gravity.BOTTOM | Gravity.RIGHT);
        content.setTag(toc);
        // the buttons sit in the bottom padding (their own strip), so they never cover text
        content.setClipToPadding(false);
        toc.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showToc(a); }
        });
        images.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { showImages(a); }
        });
        content.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            public boolean onPreDraw() {
                boolean hasToc = !lines(a, ".toc").isEmpty();
                boolean hasImages = !lines(a, ".img").isEmpty();
                show(toc, hasToc);
                show(images, hasImages);
                pad(a, content, hasToc || hasImages);
                return true;
            }
        });
    }

    private static void pad(Activity a, View content, boolean buttons) {
        int top = 0;
        boolean hidden = (a.getWindow().getAttributes().flags & 0x400) != 0
                || (a.getWindow().getDecorView().getSystemUiVisibility() & View.SYSTEM_UI_FLAG_FULLSCREEN) != 0;
        int id = a.getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (!hidden && id > 0) {
            int[] at = new int[2];
            content.getLocationOnScreen(at);
            top = Math.max(0, a.getResources().getDimensionPixelSize(id) - at[1]);
        }
        int bottom = buttons ? (int) (STRIP * a.getResources().getDisplayMetrics().density) : 0;
        if (content.getPaddingTop() != top || content.getPaddingBottom() != bottom) content.setPadding(0, top, 0, bottom);
    }

    private static TextView chip(Activity a, FrameLayout content, String label, int gravity) {
        float dp = a.getResources().getDisplayMetrics().density;
        TextView t = new TextView(a);
        t.setText(label);
        t.setTextColor(0xffffffff);
        t.setBackgroundColor(0xff222222);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth((int) (56 * dp));
        t.setHeight((int) (STRIP * dp));
        t.setVisibility(View.GONE);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, gravity);
        p.setMargins((int) (8 * dp), 0, (int) (8 * dp), -(int) (STRIP * dp));
        content.addView(t, p);
        return t;
    }

    private static void show(View v, boolean visible) {
        int value = visible ? View.VISIBLE : View.GONE;
        if (v.getVisibility() != value) v.setVisibility(value);
    }

    private static String cachedName = "";
    private static List<String[]> cached = new ArrayList<String[]>();
    private static String cachedName2 = "";
    private static List<String[]> cached2 = new ArrayList<String[]>();

    /** {offset, value} rows of the current book's sidecar; read once per book because this runs every frame. */
    private static List<String[]> lines(Activity a, String ext) {
        String path = Epub.current;
        if (path == null) return new ArrayList<String[]>();
        File f = Epub.cacheFile(a, path, ext);
        boolean toc = ext.equals(".toc");
        if (f.getPath().equals(toc ? cachedName : cachedName2)) return toc ? cached : cached2;
        List<String[]> rows = new ArrayList<String[]>();
        if (!f.isFile()) return rows;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
            try {
                for (String line; (line = r.readLine()) != null; ) rows.add(line.split("\t", 2));
            } finally {
                r.close();
            }
        } catch (IOException e) {
            return rows;
        }
        if (toc) { cachedName = f.getPath(); cached = rows; } else { cachedName2 = f.getPath(); cached2 = rows; }
        return rows;
    }

    private static void showToc(final Activity a) {
        final List<String[]> rows = lines(a, ".toc");
        String[] titles = new String[rows.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = rows.get(i)[1];
        new AlertDialog.Builder(a).setTitle("목차").setItems(titles, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) { jump(a, Integer.parseInt(rows.get(which)[0])); }
        }).show();
    }

    /** Uses the viewer's own "go to bookmark" path: request 1 with JUMP and a character position. */
    private static void jump(Activity a, int position) {
        try {
            Method m = a.getClass().getDeclaredMethod("onActivityResult", int.class, int.class, Intent.class);
            m.setAccessible(true);
            m.invoke(a, 1, Activity.RESULT_OK, new Intent().putExtra("JUMP", true).putExtra("POSITION", position));
        } catch (Exception e) {
            android.util.Log.e("ScrollBox", "toc jump", e);
        }
    }

    private static Object field(Object o, String name) throws Exception {
        Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(o);
    }

    /** Character offset of the first line on screen. */
    private static int position(Activity a) {
        try {
            Object text = field(a, "D");
            return (Integer) ((java.util.Vector<?>) field(text, "j")).get((Integer) field(text, "s"));
        } catch (Exception e) {
            return 0;
        }
    }

    private static void showImages(final Activity a) {
        final List<String[]> rows = lines(a, ".img");
        final String book = Epub.current;
        if (rows.isEmpty() || book == null) return;
        int from = position(a);
        final int[] index = { rows.size() - 1 };
        for (int i = 0; i < rows.size(); i++) {
            if (Integer.parseInt(rows.get(i)[0]) >= from) { index[0] = i; break; }
        }
        final Dialog dialog = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        FrameLayout frame = new FrameLayout(a);
        final ImageView image = new ImageView(a);
        final TextView caption = new TextView(a);
        caption.setTextColor(0xffffffff);
        caption.setBackgroundColor(0x99000000);
        caption.setPadding(24, 16, 24, 16);
        frame.addView(image, new FrameLayout.LayoutParams(-1, -1));
        frame.addView(caption, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        final Runnable draw = new Runnable() {
            public void run() {
                Bitmap b = decode(book, rows.get(index[0])[1]);
                image.setImageBitmap(b);
                caption.setText("삽화 " + (index[0] + 1) + " / " + rows.size()
                        + (b == null ? " (열 수 없음)" : "") + "   ◀ 왼쪽 · 오른쪽 ▶");
            }
        };
        image.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_UP) {
                    int next = index[0] + (e.getX() < v.getWidth() / 2 ? -1 : 1);
                    if (next >= 0 && next < rows.size()) {
                        index[0] = next;
                        draw.run();
                    }
                }
                return true;
            }
        });
        draw.run();
        dialog.setContentView(frame);
        dialog.show();
    }

    private static Bitmap decode(String book, String entry) {
        try {
            ZipFile zip = new ZipFile(book);
            try {
                if (zip.getEntry(entry) == null) return null;
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                InputStream in = zip.getInputStream(zip.getEntry(entry));
                BitmapFactory.decodeStream(in, null, o);
                in.close();
                o.inSampleSize = 1;
                while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 2048) o.inSampleSize *= 2;
                o.inJustDecodeBounds = false;
                in = zip.getInputStream(zip.getEntry(entry));
                try {
                    return BitmapFactory.decodeStream(in, null, o);
                } finally {
                    in.close();
                }
            } finally {
                zip.close();
            }
        } catch (IOException e) {
            return null;
        } catch (OutOfMemoryError e) {
            return null;
        }
    }
}
