package br.com.mihontokindle;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.database.Cursor;
import android.provider.OpenableColumns;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.zip.ZipOutputStream;

public final class EpubBuilder {
    private EpubBuilder() {}

    private static final String[] IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".gif"};

    public static List<Chapter> scan(Context context, Uri treeUri) throws Exception {
        List<Chapter> found = new ArrayList<>();
        String rootId = DocumentsContract.getTreeDocumentId(treeUri);
        scanDirectory(context, treeUri, rootId, "", "", 0, found);
        Collections.sort(found, (a, b) -> compareNatural(a.series + " " + a.title, b.series + " " + b.title));
        return found;
    }

    private static void scanDirectory(Context context, Uri treeUri, String documentId,
                                      String parentName, String seriesName, int depth,
                                      List<Chapter> found) throws Exception {
        if (depth > 10) return;
        List<Node> children = listChildren(context, treeUri, documentId);
        List<Node> images = new ArrayList<>();
        List<Node> archives = new ArrayList<>();
        List<Node> directories = new ArrayList<>();
        for (Node node : children) {
            if (node.directory) directories.add(node);
            else if (isImage(node.name)) images.add(node);
            else if (node.name.toLowerCase(Locale.ROOT).endsWith(".cbz")) archives.add(node);
        }

        String thisSeries = seriesName;
        if (thisSeries.isEmpty() && !parentName.isEmpty() && !isGenericFolder(parentName)) thisSeries = parentName;
        for (Node archive : archives) {
            found.add(new Chapter(stripExtension(archive.name), thisSeries, archive.uri, treeUri, true));
        }
        if (!images.isEmpty()) {
            String series = seriesName;
            found.add(new Chapter(parentName.isEmpty() ? "Capítulo" : parentName, series,
                    DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId), treeUri, false));
            return;
        }
        for (Node directory : directories) {
            // If this child directly contains pages, its parent is the series
            // folder. This also handles an extra source/volume level above it.
            String nextSeries = seriesName;
            if (containsPages(context, treeUri, directory.id) && !isGenericFolder(parentName)) {
                nextSeries = parentName;
            }
            scanDirectory(context, treeUri, directory.id, directory.name, nextSeries, depth + 1, found);
        }
    }

    private static boolean containsPages(Context context, Uri treeUri, String documentId) {
        for (Node node : listChildren(context, treeUri, documentId)) {
            if (!node.directory && (isImage(node.name) || node.name.toLowerCase(Locale.ROOT).endsWith(".cbz"))) return true;
        }
        return false;
    }

    private static List<Node> listChildren(Context context, Uri treeUri, String documentId) {
        List<Node> rows = new ArrayList<>();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId);
        String[] projection = {DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
        try (Cursor cursor = context.getContentResolver().query(childrenUri, projection, null, null,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME + " ASC")) {
            if (cursor == null) return rows;
            int idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID);
            int nameCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
            int mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE);
            while (cursor.moveToNext()) {
                String id = cursor.getString(idCol);
                String name = cursor.getString(nameCol);
                boolean dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(cursor.getString(mimeCol));
                rows.add(new Node(id, name == null ? "Sem nome" : name, dir,
                        DocumentsContract.buildDocumentUriUsingTree(treeUri, id)));
            }
        }
        return rows;
    }

    public static long loadPages(Context context, Chapter chapter) throws Exception {
        chapter.pages.clear();
        long totalBytes = 0;
        if (chapter.archive) {
            File cachedArchive = File.createTempFile("chapter-", ".cbz", context.getCacheDir());
            try {
                try (InputStream raw = context.getContentResolver().openInputStream(chapter.uri)) {
                    if (raw == null) throw new IOException("Não consegui abrir o CBZ.");
                    Files.copy(raw, cachedArchive.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                try (ZipFile zip = new ZipFile(cachedArchive)) {
                    var entries = zip.entries();
                    while (entries.hasMoreElements()) {
                        ZipEntry entry = entries.nextElement();
                        if (entry.isDirectory() || !isImage(entry.getName())) continue;
                        ensureChapterSize(chapter.pages.size() + 1, totalBytes + entry.getSize());
                        try (InputStream image = zip.getInputStream(entry)) {
                            byte[] bytes = readAll(image);
                            if (bytes.length != entry.getSize()) {
                                throw new IOException("Página incompleta no CBZ: " + entry.getName());
                            }
                            totalBytes += bytes.length;
                            chapter.pages.add(makePage(lastSegment(entry.getName()), null, bytes));
                        }
                    }
                }
            } finally {
                cachedArchive.delete();
            }
        } else {
            String docId = DocumentsContract.getDocumentId(chapter.uri);
            Uri treeUri = chapter.treeUri;
            for (Node node : listChildren(context, treeUri, docId)) {
                if (node.directory || !isImage(node.name)) continue;
                try (InputStream in = context.getContentResolver().openInputStream(node.uri)) {
                    if (in != null) {
                        byte[] bytes = readAll(in);
                        totalBytes += bytes.length;
                        ensureChapterSize(chapter.pages.size() + 1, totalBytes);
                        chapter.pages.add(makePage(node.name, node.uri, bytes));
                    }
                }
            }
        }
        chapter.pages.sort((a, b) -> compareNatural(a.name, b.name));
        if (chapter.pages.isEmpty()) throw new IllegalArgumentException("Não encontrei páginas de imagem neste capítulo.");
        return totalBytes;
    }

    public static void writeEpub(OutputStream output, String series, String chapterTitle,
                                 List<Chapter.Page> pages) throws Exception {
        if (pages == null || pages.isEmpty()) {
            throw new IllegalArgumentException("O capítulo não tem páginas de imagem.");
        }
        int[] originalResolution = imageDimensions(pages.get(0).bytes);
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            ZipEntry mimetype = new ZipEntry("mimetype");
            mimetype.setMethod(ZipEntry.STORED);
            byte[] mimeBytes = "application/epub+zip".getBytes(StandardCharsets.US_ASCII);
            mimetype.setSize(mimeBytes.length);
            java.util.zip.CRC32 crc = new java.util.zip.CRC32(); crc.update(mimeBytes);
            mimetype.setCrc(crc.getValue());
            zip.putNextEntry(mimetype); zip.write(mimeBytes); zip.closeEntry();

            addText(zip, "META-INF/container.xml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                    "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles><rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>");
            String uid = UUID.randomUUID().toString();
            StringBuilder manifest = new StringBuilder();
            StringBuilder spine = new StringBuilder();
            StringBuilder nav = new StringBuilder("<ol>");
            for (int i = 0; i < pages.size(); i++) {
                Chapter.Page page = pages.get(i);
                String id = "p" + (i + 1);
                String ext = extension(page.name);
                String imagePath = "images/" + id + ext;
                String pagePath = "page" + (i + 1) + ".xhtml";
                int[] pageSize = imageDimensions(page.bytes);
                addBytes(zip, "OEBPS/" + imagePath, page.bytes);
                String pageDoc = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                        "<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\"><head><title>" + xml(page.name) +
                        "</title><meta name=\"viewport\" content=\"width=" + pageSize[0] + ",height=" + pageSize[1] + "\"/><style>html,body{margin:0;padding:0;width:100%;height:100%;text-align:center;background:#fff}img{display:block;width:100%;height:100%;object-fit:contain}</style></head><body><img src=\"" + imagePath + "\" alt=\"" + xml(page.name) + "\"/></body></html>";
                addText(zip, "OEBPS/" + pagePath, pageDoc);
                manifest.append("<item id=\"").append(id).append("\" href=\"").append(pagePath).append("\" media-type=\"application/xhtml+xml\"/><item id=\"img").append(i + 1).append("\" href=\"").append(imagePath).append("\" media-type=\"").append(page.mediaType).append("\"/>");
                spine.append("<itemref idref=\"").append(id).append("\"/>");
                nav.append("<li><a href=\"").append(pagePath).append("\">").append(i + 1).append("</a></li>");
            }
            nav.append("</ol>");
            addText(zip, "OEBPS/nav.xhtml", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\"><head><title>Conteúdo</title></head><body><nav epub:type=\"toc\"><h1>Conteúdo</h1>" + nav + "</nav></body></html>");
            String title = series == null || series.trim().isEmpty() ? chapterTitle : series + " — " + chapterTitle;
            String modified = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
            addText(zip, "OEBPS/content.opf", "<?xml version=\"1.0\" encoding=\"UTF-8\"?><package xmlns=\"http://www.idpf.org/2007/opf\" xmlns:rendition=\"http://www.idpf.org/vocab/rendition/#\" version=\"3.0\" unique-identifier=\"uid\" xml:lang=\"pt-BR\"><metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"uid\">urn:uuid:" + uid + "</dc:identifier><dc:title>" + xml(title) + "</dc:title><dc:language>pt-BR</dc:language><meta name=\"original-resolution\" content=\"" + originalResolution[0] + "x" + originalResolution[1] + "\"/><meta name=\"book-type\" content=\"comic\"/><meta name=\"primary-writing-mode\" content=\"horizontal-rl\"/><meta property=\"dcterms:modified\">" + modified + "</meta><meta property=\"rendition:layout\">pre-paginated</meta><meta property=\"rendition:spread\">none</meta><meta property=\"rendition:orientation\">auto</meta></metadata><manifest>" + manifest + "<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/></manifest><spine page-progression-direction=\"rtl\">" + spine + "</spine></package>");
        }
    }

    public static String safeFilename(String value) {
        String normalized = Normalizer.normalize(value == null ? "Manga" : value, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "").replaceAll("[\\\\/:*?\"<>|]+", "_").trim();
        return normalized.isEmpty() ? "Manga" : normalized;
    }

    private static boolean isImage(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (String ext : IMAGE_EXTENSIONS) if (n.endsWith(ext)) return true;
        return false;
    }
    private static void ensureChapterSize(int pages, long bytes) {
        if (pages > 1200) throw new IllegalArgumentException("O capítulo tem mais de 1.200 páginas.");
        if (bytes > 128L * 1024L * 1024L) throw new IllegalArgumentException("O capítulo ultrapassa 128 MB. Escolha menos capítulos por envio ou divida o capítulo.");
    }
    private static String mediaType(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".gif")) return "image/gif";
        return "image/jpeg";
    }
    private static Chapter.Page makePage(String name, Uri uri, byte[] bytes) throws Exception {
        try {
            imageDimensions(bytes);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("A página " + name + " está vazia ou ilegível. Baixe o capítulo novamente no Mihon.", e);
        }
        if (name.toLowerCase(Locale.ROOT).endsWith(".webp") || name.toLowerCase(Locale.ROOT).endsWith(".gif")) {
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bitmap == null) throw new IllegalArgumentException("Não consegui ler a imagem " + name);
            ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, jpeg);
            bitmap.recycle();
            return new Chapter.Page(stripExtension(name) + ".jpg", uri, jpeg.toByteArray(), "image/jpeg");
        }
        return new Chapter.Page(name, uri, bytes, mediaType(name));
    }
    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? ".jpg" : name.substring(dot).toLowerCase(Locale.ROOT);
        return ext.matches("\\.(jpg|jpeg|png|webp|gif)") ? ext : ".jpg";
    }
    private static int[] imageDimensions(byte[] bytes) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        if (bytes != null) BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            throw new IllegalArgumentException("Imagem vazia ou ilegível.");
        }
        return new int[]{options.outWidth, options.outHeight};
    }
    private static String stripExtension(String name) { return name.replaceFirst("(?i)\\.cbz$", ""); }
    private static String lastSegment(String value) { int i = value.lastIndexOf('/'); return i < 0 ? value : value.substring(i + 1); }
    private static int compareNatural(String left, String right) {
        int i = 0, j = 0;
        while (i < left.length() && j < right.length()) {
            char a = Character.toLowerCase(left.charAt(i));
            char b = Character.toLowerCase(right.charAt(j));
            if (Character.isDigit(a) && Character.isDigit(b)) {
                int startA = i, startB = j;
                while (i < left.length() && Character.isDigit(left.charAt(i))) i++;
                while (j < right.length() && Character.isDigit(right.charAt(j))) j++;
                int significantA = startA, significantB = startB;
                while (significantA < i - 1 && left.charAt(significantA) == '0') significantA++;
                while (significantB < j - 1 && right.charAt(significantB) == '0') significantB++;
                int lengthA = i - significantA, lengthB = j - significantB;
                if (lengthA != lengthB) return Integer.compare(lengthA, lengthB);
                int numberCompare = left.substring(significantA, i).compareTo(right.substring(significantB, j));
                if (numberCompare != 0) return numberCompare;
                continue;
            }
            if (a != b) return Character.compare(a, b);
            i++; j++;
        }
        return Integer.compare(left.length() - i, right.length() - j);
    }
    private static boolean isGenericFolder(String value) {
        return value.equalsIgnoreCase("downloads") || value.equalsIgnoreCase("download");
    }
    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[16 * 1024]; int count;
        while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
        return out.toByteArray();
    }
    private static void addText(ZipOutputStream zip, String name, String text) throws Exception {
        addBytes(zip, name, text.getBytes(StandardCharsets.UTF_8));
    }
    private static void addBytes(ZipOutputStream zip, String name, byte[] bytes) throws Exception {
        zip.putNextEntry(new ZipEntry(name)); zip.write(bytes); zip.closeEntry();
    }
    private static String xml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;");
    }
    private static final class Node {
        final String id, name; final boolean directory; final Uri uri;
        Node(String id, String name, boolean directory, Uri uri) {
            this.id = id; this.name = name; this.directory = directory; this.uri = uri;
        }
    }
}
