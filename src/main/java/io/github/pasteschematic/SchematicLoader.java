package io.github.pasteschematic;

import com.sk89q.worldedit.extent.clipboard.Clipboard;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormat;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardFormats;
import com.sk89q.worldedit.extent.clipboard.io.ClipboardReader;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.Optional;

/** Finds and reads local schematic files. Call off the main thread. */
public final class SchematicLoader {

    private final File folder;

    public SchematicLoader(File folder) {
        this.folder = folder;
    }

    /** The id is digits only, so it cannot escape the folder. */
    public Optional<File> find(String id) {
        for (String extension : new String[] {".schem", ".schematic"}) {
            File file = new File(folder, id + extension);
            if (file.isFile()) {
                return Optional.of(file);
            }
        }
        return Optional.empty();
    }

    public Clipboard load(File file, long maxBytes) throws IOException {
        if (file.length() == 0 || file.length() > maxBytes) {
            throw new IOException("File is empty or larger than the size limit");
        }
        ClipboardFormat format = ClipboardFormats.findByFile(file);
        if (format == null) {
            throw new IOException("Not a schematic format WorldEdit recognises");
        }
        try (InputStream in = Files.newInputStream(file.toPath());
             ClipboardReader reader = format.getReader(in)) {
            return reader.read();
        }
    }
}
