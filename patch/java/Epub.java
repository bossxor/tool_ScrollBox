package com.bossxor.scrollbox;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** EPUB support: the legacy text viewer reads a UTF-8 text copy; history stays keyed on the .epub path. */
public final class Epub {
    private Epub() {}

    // shortcut: text only (no styling except the body font; images open in a separate viewer), 8 MB per chapter and 12M chars per book; needs a real renderer beyond that
    private static final int MAX_ENTRY = 8 * 1024 * 1024;
    private static final int MAX_TEXT = 12 * 1024 * 1024;
    private static final long MAX_FONT = 64L * 1024 * 1024;

    /** The epub the viewer is showing, or null. */
    static volatile String current;

    /** Converted book: toc and images are "character offset TAB value" lines. */
    static final class Book {
        String text;
        /** Zip entry of the font the book's CSS sets for body text, or null. */
        String font;
        final StringBuilder toc = new StringBuilder();
        final StringBuilder images = new StringBuilder();
    }

    static File cacheFile(Context c, String path, String ext) {
        File src = new File(path);
        // bump "v3" whenever the converted text or sidecar format changes
        return new File(new File(c.getCacheDir(), "epub"),
                Integer.toHexString(path.hashCode()) + "-" + src.lastModified() + "-" + src.length() + "-v3" + ext);
    }

    public static boolean is(String path) {
        return path != null && path.regionMatches(true, path.length() - 5, ".epub", 0, 5);
    }

    /** Path the viewer should actually open. Non-epub paths are returned unchanged. */
    public static String real(String path) {
        if (!is(path)) return path;
        Context c = SbUx.appCtx();
        if (c == null) return path;
        File src = new File(path);
        File out = cacheFile(c, path, ".txt");
        File dir = out.getParentFile();
        if (out.isFile()) return out.getPath();
        File tmp = new File(out.getPath() + ".tmp");
        try {
            dir.mkdirs();
            String text;
            boolean ok = true;
            try {
                Book book = toBook(src);
                text = book.text;
                save(cacheFile(c, path, ".toc"), book.toc);
                save(cacheFile(c, path, ".img"), book.images);
                if (book.font != null) copy(src, book.font, cacheFile(c, path, ".font"));
            } catch (Exception e) {
                text = "EPUB 파일을 열 수 없습니다.\n" + e.getMessage();
                ok = false;
                // the legacy viewer renders very short files as a blank page, so also say it in a toast
                final Context app = c;
                final String message = text;
                new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
                    public void run() {
                        android.widget.Toast.makeText(app, message, android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            }
            // errors are not cached under the real name, so a fixed file is retried
            File target = ok ? out : new File(dir, "error.txt");
            Writer w = new OutputStreamWriter(new FileOutputStream(tmp), "UTF-8");
            try {
                w.write('\uFEFF');
                w.write(text);
            } finally {
                w.close();
            }
            target.delete();
            return tmp.renameTo(target) ? target.getPath() : path;
        } catch (IOException e) {
            tmp.delete();
            return path;
        }
    }

    private static void copy(File epub, String entry, File to) throws IOException {
        ZipFile zip = new ZipFile(epub);
        try {
            InputStream in = zip.getInputStream(zip.getEntry(entry));
            FileOutputStream out = new FileOutputStream(to);
            try {
                byte[] buf = new byte[65536];
                long total = 0;
                for (int n; (n = in.read(buf)) > 0; ) {
                    total += n;
                    if (total > MAX_FONT) throw new IOException("글꼴이 너무 큽니다.");
                    out.write(buf, 0, n);
                }
            } finally {
                out.close();
                in.close();
            }
        } finally {
            zip.close();
        }
    }

    private static String fontFile = "";
    private static android.graphics.Typeface typeface;

    /** Called before the viewer measures glyphs. Some books only read correctly in their own font. */
    public static void applyFont(android.graphics.Paint paint) {
        String path = current;
        Context c = SbUx.appCtx();
        if (path == null || c == null) return;
        File f = cacheFile(c, path, ".font");
        if (!f.isFile()) return;
        try {
            if (!f.getPath().equals(fontFile)) {
                typeface = android.graphics.Typeface.createFromFile(f);
                fontFile = f.getPath();
            }
            paint.setTypeface(typeface);
        } catch (RuntimeException e) {
            android.util.Log.e("ScrollBox", "epub font", e);
        }
    }

    /**
     * The viewer measures and wraps one UTF-16 unit at a time. Giving a surrogate pair's whole width to
     * its first half and none to the second keeps a line break from ever landing inside a character.
     */
    public static void pairWidths(float[] widths) {
        float full = widths[0xD55C];
        java.util.Arrays.fill(widths, 0xD800, 0xDC00, full);
        java.util.Arrays.fill(widths, 0xDC00, 0xE000, 0f);
    }

    private static void save(File f, CharSequence s) throws IOException {
        Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
        try {
            w.append(s);
        } finally {
            w.close();
        }
    }

    /** Replaces new FileInputStream(path) in the viewer's text loader. */
    public static java.io.FileInputStream stream(String path) throws java.io.FileNotFoundException {
        current = is(path) ? path : null;
        return new java.io.FileInputStream(real(path));
    }

    /** The legacy editor saves over the file it opened, which would destroy an epub. */
    public static boolean blockEdit(android.app.Activity activity, String path) {
        if (!is(path)) return false;
        android.widget.Toast.makeText(activity, "EPUB는 편집할 수 없습니다", android.widget.Toast.LENGTH_SHORT).show();
        activity.finish();
        return true;
    }

    static String toText(File file) throws IOException {
        return toBook(file).text;
    }

    static Book toBook(File file) throws IOException {
        ZipFile zip = new ZipFile(file);
        try {
            String encryption = read(zip, "META-INF/encryption.xml");
            if (encryption != null && encryption.toLowerCase().contains("html\"")) {
                throw new IOException("DRM으로 보호된 파일입니다.");
            }
            String container = read(zip, "META-INF/container.xml");
            String opfPath = container == null ? null : attr(container, "full-path");
            String opf = opfPath == null ? null : read(zip, opfPath);
            if (opf == null) throw new IOException("EPUB 형식이 아닙니다.");
            String base = opfPath.substring(0, opfPath.lastIndexOf('/') + 1);

            Map<String, String> items = new HashMap<String, String>();
            String nav = null, ncx = null;
            Matcher item = Pattern.compile("<(?:[\\w-]+:)?item\\s[^>]*>").matcher(opf);
            while (item.find()) {
                String href = attr(item.group(), "href");
                if (href == null) continue;
                items.put(attr(item.group(), "id"), href);
                String properties = attr(item.group(), "properties");
                if (properties != null && (" " + properties + " ").contains(" nav ")) nav = resolve(base, href);
                if ("application/x-dtbncx+xml".equals(attr(item.group(), "media-type"))) ncx = resolve(base, href);
            }
            List<String[]> toc = nav == null ? new ArrayList<String[]>() : links(zip, nav,
                    "(?is)<a\\b[^>]*?\\shref\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", 1, 2);
            if (toc.isEmpty() && ncx != null) toc = links(zip, ncx,
                    "(?is)<navLabel>\\s*<text>(.*?)</text>\\s*</navLabel>\\s*<content\\b[^>]*?\\ssrc\\s*=\\s*[\"']([^\"']+)[\"']", 2, 1);
            List<String> pictures = new ArrayList<String>();

            StringBuilder book = new StringBuilder();
            Matcher ref = Pattern.compile("<(?:[\\w-]+:)?itemref\\s[^>]*>").matcher(opf);
            while (ref.find() && book.length() < MAX_TEXT) {
                String href = items.get(attr(ref.group(), "idref"));
                if (href == null) continue;
                String name = resolve(base, href);
                String html = read(zip, name);
                if (html == null) continue;
                String chapter = strip(mark(html, name, toc, pictures));
                if (chapter.length() > 0) book.append(chapter).append("\n\n");
            }
            if (book.length() == 0) throw new IOException("본문 텍스트가 없습니다.");

            // turn the markers into "[삽화 N]" lines and record where everything ended up
            Book result = new Book();
            result.font = bodyFont(zip, base, items.values());
            Matcher m = Pattern.compile("([\uE000\uE001])(\\d+)\\1").matcher(book);
            StringBuilder text = new StringBuilder();
            int from = 0, picture = 0;
            while (m.find()) {
                text.append(book, from, m.start());
                from = m.end();
                int n = Integer.parseInt(m.group(2));
                if (m.group(1).charAt(0) == '\uE000') {
                    result.images.append(text.length()).append('\t').append(pictures.get(n)).append('\n');
                    text.append("[삽화 ").append(++picture).append(']');
                } else {
                    result.toc.append(text.length()).append('\t').append(toc.get(n)[2]).append('\n');
                }
            }
            text.append(book, from, book.length());
            result.text = text.toString();
            return result;
        } finally {
            zip.close();
        }
    }

    /** The embedded font that the CSS assigns to html, body or p. */
    private static String bodyFont(ZipFile zip, String base, java.util.Collection<String> hrefs) throws IOException {
        Map<String, String> faces = new HashMap<String, String>();
        List<String> wanted = new ArrayList<String>();
        for (String href : hrefs) {
            if (!href.toLowerCase().endsWith(".css")) continue;
            String name = resolve(base, href);
            String css = read(zip, name);
            if (css == null) continue;
            Matcher rule = Pattern.compile("([^{}]+)\\{([^{}]*)\\}").matcher(css.replaceAll("(?s)/\\*.*?\\*/", ""));
            while (rule.find()) {
                Matcher family = Pattern.compile("(?i)font-family\\s*:\\s*[\"']?([^\"';,!}]+)").matcher(rule.group(2));
                if (!family.find()) continue;
                String f = family.group(1).trim();
                String selector = rule.group(1).trim();
                if (selector.endsWith("@font-face")) {
                    Matcher url = Pattern.compile("url\\(\\s*[\"']?([^\"')]+)").matcher(rule.group(2));
                    if (url.find()) faces.put(f, resolve(name.substring(0, name.lastIndexOf('/') + 1), url.group(1).trim()));
                } else if (selector.matches("(?is)(.*[,\\s])?(html|body|p)(\\s*,.*)?")) {
                    wanted.add(f);
                }
            }
        }
        for (String f : wanted) {
            String entry = faces.get(f);
            if (entry != null && zip.getEntry(entry) != null) return entry;
        }
        return null;
    }

    /** Table-of-contents links as {file, fragment, title}. */
    private static List<String[]> links(ZipFile zip, String name, String pattern, int hrefGroup, int titleGroup) throws IOException {
        List<String[]> out = new ArrayList<String[]>();
        String xml = read(zip, name);
        if (xml == null) return out;
        Matcher toc = Pattern.compile("(?is)<nav\\b[^>]*[\"' ]toc[\"' ][^>]*>.*?</nav>").matcher(xml);
        if (toc.find()) xml = toc.group();
        Matcher m = Pattern.compile(pattern).matcher(xml);
        String base = name.substring(0, name.lastIndexOf('/') + 1);
        while (m.find()) {
            String href = entities(m.group(hrefGroup));
            int hash = href.indexOf('#');
            String title = strip(m.group(titleGroup)).replaceAll("\\s+", " ");
            if (title.length() == 0) continue;
            String file = hash == 0 ? name : resolve(base, href);
            out.add(new String[] { file, hash < 0 ? null : href.substring(hash + 1), title });
        }
        return out;
    }

    /** Puts markers where images and this chapter's toc targets are, so strip() keeps their place. */
    private static String mark(String html, String name, List<String[]> toc, List<String> pictures) throws IOException {
        html = html.replaceAll("[\uE000\uE001]", "");
        String dir = name.substring(0, name.lastIndexOf('/') + 1);
        Matcher m = Pattern.compile("(?is)<(?:img|(?:[\\w-]+:)?image)\\b[^>]*>").matcher(html);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String src = attr(m.group(), "src");
            if (src == null) src = attr(m.group(), "xlink:href");
            if (src == null) src = attr(m.group(), "href");
            String marker = "";
            if (src != null && src.toLowerCase().matches(".*\\.(jpe?g|png|gif|webp|bmp)")) {
                marker = "<br/>\uE000" + pictures.size() + "\uE000<br/>";
                pictures.add(resolve(dir, src));
            }
            m.appendReplacement(b, Matcher.quoteReplacement(marker));
        }
        m.appendTail(b);
        for (int i = toc.size() - 1; i >= 0; i--) {
            if (!toc.get(i)[0].equals(name)) continue;
            int at = -1;
            if (toc.get(i)[1] != null) {
                Matcher id = Pattern.compile("<[^>]*?\\sid\\s*=\\s*[\"']" + Pattern.quote(toc.get(i)[1]) + "[\"']").matcher(b);
                if (id.find()) at = id.start();
            }
            if (at < 0) {
                Matcher body = Pattern.compile("(?i)<body\\b[^>]*>").matcher(b);
                at = body.find() ? body.end() : 0;
            }
            b.insert(at, "\uE001" + i + "\uE001");
        }
        return b.toString();
    }

    private static String resolve(String base, String href) throws IOException {
        int hash = href.indexOf('#');
        if (hash >= 0) href = href.substring(0, hash);
        String full = base + URLDecoder.decode(href.replace("+", "%2B"), "UTF-8");
        java.util.LinkedList<String> parts = new java.util.LinkedList<String>();
        for (String p : full.split("/")) {
            if (p.equals("..")) { if (!parts.isEmpty()) parts.removeLast(); }
            else if (!p.equals(".") && p.length() > 0) parts.add(p);
        }
        StringBuilder b = new StringBuilder();
        for (String p : parts) { if (b.length() > 0) b.append('/'); b.append(p); }
        return b.toString();
    }

    private static String read(ZipFile zip, String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) return null;
        InputStream in = zip.getInputStream(entry);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > MAX_ENTRY) throw new IOException("파일이 너무 큽니다.");
            }
            byte[] bytes = out.toByteArray();
            if (bytes.length > 1 && ((bytes[0] == -1 && bytes[1] == -2) || (bytes[0] == -2 && bytes[1] == -1))) {
                return new String(bytes, "UTF-16");
            }
            String head = new String(bytes, 0, Math.min(bytes.length, 200), "ISO-8859-1");
            Matcher m = Pattern.compile("encoding=[\"']([\\w-]+)[\"']").matcher(head);
            String charset = m.find() && java.nio.charset.Charset.isSupported(m.group(1)) ? m.group(1) : "UTF-8";
            String s = new String(bytes, charset);
            return s.startsWith("\uFEFF") ? s.substring(1) : s;
        } finally {
            in.close();
        }
    }

    private static String attr(String tag, String name) {
        Matcher m = Pattern.compile("(?:^|\\s)" + name + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')").matcher(tag);
        if (!m.find()) return null;
        return entities(m.group(1) != null ? m.group(1) : m.group(2));
    }

    static String strip(String html) {
        String s = html.replaceAll("(?s)<!--.*?-->", "")
                .replaceAll("(?is)<(head|script|style)\\b[^>]*?(?<!/)>.*?</\\1\\s*>", "")
                .replaceAll("[\\r\\n\\t ]+", " ")
                .replaceAll("(?i)<(br|/p|/div|/h[1-6]|/li|/tr|/blockquote|hr)\\b[^>]*>", "\n")
                .replaceAll("<[^>]*>", "");
        return entities(s).replaceAll("[ \u00a0]*\n[ ]*", "\n").replaceAll("\n{3,}", "\n\n").trim();
    }

    private static String entities(String s) {
        if (s.indexOf('&') < 0) return s;
        Matcher m = Pattern.compile("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").matcher(s);
        StringBuffer b = new StringBuffer();
        while (m.find()) {
            String e = m.group(1), r = m.group();
            if (e.charAt(0) == '#') {
                try {
                    int cp = e.charAt(1) == 'x' ? Integer.parseInt(e.substring(2), 16) : Integer.parseInt(e.substring(1));
                    r = new String(Character.toChars(cp));
                } catch (IllegalArgumentException ignored) { /* keep as written */ }
            } else {
                int i = java.util.Arrays.asList("amp", "lt", "gt", "quot", "apos", "nbsp", "hellip", "mdash", "ndash",
                        "lsquo", "rsquo", "ldquo", "rdquo", "middot").indexOf(e);
                if (i >= 0) r = String.valueOf("&<>\"'\u00a0\u2026\u2014\u2013\u2018\u2019\u201c\u201d\u00b7".charAt(i));
            }
            m.appendReplacement(b, Matcher.quoteReplacement(r));
        }
        m.appendTail(b);
        return b.toString();
    }
}
