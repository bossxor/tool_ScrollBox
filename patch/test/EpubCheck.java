package com.bossxor.scrollbox;

import java.io.File;
import java.io.FileOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Desktop self-check for Epub.toText; also writes the sample book to args[0] for device testing. */
public final class EpubCheck {
    private static void add(ZipOutputStream z, String name, String body) throws Exception {
        z.putNextEntry(new ZipEntry(name));
        z.write(body.getBytes("UTF-8"));
        z.closeEntry();
    }

    public static void main(String[] args) throws Exception {
        File f = new File(args[0]);
        ZipOutputStream z = new ZipOutputStream(new FileOutputStream(f));
        add(z, "META-INF/container.xml", "<container><rootfiles><rootfile full-path='OEBPS/content.opf'/></rootfiles></container>");
        add(z, "OEBPS/content.opf", "<package><manifest><item href=\"t/two%20b.xhtml\" id=\"b\"/><item id=\"a\" href=\"t/one.xhtml\"/><item id=\"c\" href=\"s/a.css\"/><item id=\"n\" href=\"nav.xhtml\" properties=\"nav\"/></manifest>"
                + "<spine><itemref idref=\"a\"/><itemref idref=\"b\"/></spine></package>");
        StringBuilder many = new StringBuilder();
        for (int i = 1; i <= 200; i++) many.append("<p>").append(i).append("번째 문단입니다.</p>\n");
        add(z, "OEBPS/t/one.xhtml", "<html><head><title>숨김</title></head><body><h1>첫째 장</h1><p>A &amp; B &#44032;</p>" + many + "</body></html>");
        add(z, "OEBPS/nav.xhtml", "<html><body><nav epub:type=\"toc\"><ol><li><a href=\"t/one.xhtml\">처음</a></li>"
                + "<li><a href=\"t/two%20b.xhtml#s2\"><span>둘째</span> 장</a></li></ol></nav></body></html>");
        byte[] png = java.util.Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhWpRPwAAAABJRU5ErkJggg==");
        z.putNextEntry(new ZipEntry("OEBPS/img/p.png"));
        z.write(png);
        z.closeEntry();
        add(z, "OEBPS/t/two b.xhtml", "<html><head/><body><style>p{}</style><img src='../img/p.png'/><p id='s2'>둘째<br/>장</p></body></html>");
        add(z, "OEBPS/s/a.css", "@font-face { font-family: \"Batang\"; src: url(../f/x.ttf); }\n/* c */ h1, body { font-family: \"Batang\" !important; }");
        add(z, "OEBPS/f/x.ttf", "not really a font");
        z.close();

        Epub.Book book = Epub.toBook(f);
        String text = book.text;
        check(text.startsWith("첫째 장\nA & B 가\n1번째 문단입니다."), text);
        check(text.trim().endsWith("둘째\n장"), text);
        check(!text.contains("숨김") && !text.contains("p{}") && !text.contains("<"), text);
        check(book.images.toString().equals(text.indexOf("[삽화 1]") + "\tOEBPS/img/p.png\n"), book.images.toString());
        check(book.toc.toString().equals("0\t처음\n" + text.lastIndexOf("둘째\n장") + "\t둘째 장\n"), book.toc.toString());
        check("OEBPS/f/x.ttf".equals(book.font), String.valueOf(book.font));
        float[] widths = new float[0x10000];
        widths[0xD55C] = 40f;
        Epub.pairWidths(widths);
        check(widths[0xD800] == 40f && widths[0xDBFF] == 40f && widths[0xDC00] == 0f && widths[0xDFFF] == 0f && widths[0xE000] == 0f, "pairs");
        check(Epub.is("/a/b.EPUB") && !Epub.is("a.txt") && !Epub.is("pub"), "extension");
        System.out.println("OK");
    }

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }
}
