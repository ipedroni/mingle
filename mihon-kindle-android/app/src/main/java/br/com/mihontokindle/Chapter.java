package br.com.mihontokindle;

import android.net.Uri;
import java.util.ArrayList;
import java.util.List;

public final class Chapter {
    public final String title;
    public final String series;
    public final Uri uri;
    public final Uri treeUri;
    public final boolean archive;
    public final List<Page> pages = new ArrayList<>();
    public boolean selected = true;

    public Chapter(String title, String series, Uri uri, Uri treeUri, boolean archive) {
        this.title = title;
        this.series = series;
        this.uri = uri;
        this.treeUri = treeUri;
        this.archive = archive;
    }

    public static final class Page {
        public final String name;
        public final Uri uri;
        public final byte[] bytes;
        public final String mediaType;

        public Page(String name, Uri uri, byte[] bytes, String mediaType) {
            this.name = name;
            this.uri = uri;
            this.bytes = bytes;
            this.mediaType = mediaType;
        }
    }
}
