package br.com.mihontokindle;

import android.content.Context;
import com.chaquo.python.Python;
import com.chaquo.python.android.AndroidPlatform;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.stream.Stream;

public final class KccPreview {
    public static void write(Context context, Chapter chapter, OutputStream output) throws IOException {
        Path workspace = Files.createTempDirectory(context.getCacheDir().toPath(), "kcc-");
        try {
            Path images = Files.createDirectory(workspace.resolve("pages"));
            Path destination = Files.createDirectory(workspace.resolve("output"));
            for (int i = 0; i < chapter.pages.size(); i++) {
                Chapter.Page page = chapter.pages.get(i);
                String extension = "image/png".equals(page.mediaType) ? ".png" : ".jpg";
                Files.write(images.resolve(String.format(Locale.ROOT, "%06d%s", i + 1, extension)), page.bytes);
            }
            String title = chapter.series.isBlank() ? chapter.title : chapter.series + " - " + chapter.title;
            if (!Python.isStarted()) Python.start(new AndroidPlatform(context.getApplicationContext()));
            String epub = Python.getInstance().getModule("mingle_kcc")
                    .callAttr("convert", images.toString(), destination.toString(), title).toJava(String.class);
            Files.copy(Path.of(epub), output);
        } finally {
            try (Stream<Path> paths = Files.walk(workspace)) {
                paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                    File file = path.toFile();
                    if (!file.delete()) android.util.Log.w("MingleKcc", "Unable to clean " + file.getName());
                });
            }
        }
    }

    private KccPreview() {}
}
