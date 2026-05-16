import java.io.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.locks.ReentrantLock;

public class ServerLogger {

    private final String logFilePath;
    // ReentrantLock ensures only one thread writes to the log file at a time
    private final ReentrantLock lock = new ReentrantLock();
    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("hh:mm a").withZone(ZoneId.systemDefault());

    public ServerLogger(String logFilePath) {
        this.logFilePath = logFilePath;
        File f = new File(logFilePath);
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        try { f.createNewFile(); } catch (IOException ignored) {}
    }

    public void log(String username, String action, String ip) {
        String entry = String.format("[%s] %s %s from %s%n",
                FMT.format(Instant.now()), username, action, ip);
        System.out.print("[LOG] " + entry.trim());
        lock.lock();
        try (FileWriter fw = new FileWriter(logFilePath, true)) {
            fw.write(entry);
        } catch (IOException e) {
            System.err.println("[Logger] Write error: " + e.getMessage());
        } finally {
            lock.unlock();
        }
    }
}
