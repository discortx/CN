import java.io.*;
import java.nio.file.*;

public class FileManager {

    public static final long MAX_FILE_SIZE = 5L * 1024 * 1024; // 5 MB

    private final String sharedDir;

    public FileManager(String sharedDir) throws IOException {
        this.sharedDir = sharedDir;
        Files.createDirectories(Paths.get(sharedDir));
        System.out.println("[FileManager] Shared directory: " + Paths.get(sharedDir).toAbsolutePath());
    }

    /**
     * FLAW 3 — strip path separators, reject ".." and empty names.
     * Returns null if the filename is unsafe.
     */
    public String sanitize(String filename) {
        if (filename == null) return null;
        filename = filename.trim();
        if (filename.isEmpty()) return null;

        // Strip all path separators — prevents /upload ../users.txt
        filename = filename.replace("/", "").replace("\\", "");

        // Reject any remaining ".." sequence
        if (filename.contains("..") || filename.isEmpty()) return null;

        return filename;
    }

    public boolean exists(String filename) {
        return Files.exists(Paths.get(sharedDir, filename));
    }

    /**
     * Save file bytes. Uses CREATE_NEW to prevent silent overwrites —
     * callers must check exists() first and send FILE_EXISTS.
     */
    public void saveFile(String filename, byte[] data) throws IOException {
        Path target = Paths.get(sharedDir, filename);
        Files.write(target, data, StandardOpenOption.CREATE_NEW);
    }

    public byte[] loadFile(String filename) throws IOException {
        return Files.readAllBytes(Paths.get(sharedDir, filename));
    }
}
