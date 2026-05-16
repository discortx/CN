import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import javafx.application.Platform;

/**
 * Manages the TCP connection to the server.
 *
 * FLAW 1 — Single stream pair: one raw InputStream (never wrapped in
 * BufferedInputStream or BufferedReader) + one DataOutputStream for all
 * writes.  This guarantees that binary file data is never silently consumed
 * by a text-line reader.
 *
 * The single background reader thread is the ONLY entity that calls
 * rawIn.read().  All writes go through sendRaw() which is synchronized on
 * writeLock so the reader thread (DOWNLOAD_OK) and the UI thread (commands)
 * never interleave bytes on the output stream.
 *
 * File transfers (upload / download) are dispatched entirely within the
 * reader thread: the UI thread queues the intent via uploadFile() /
 * downloadFile(), and the reader thread finishes the binary I/O when it
 * sees the server's READY_TO_RECEIVE / READY_TO_SEND response.
 */
public class ChatClient {

    // ── Listener interface ────────────────────────────────────────────────────

    public interface MessageListener {
        void onMessage(String msg);
        void onUsersUpdate(List<String> users);
        void onDisconnected(String reason);
    }

    // ── Stream state (only reader thread touches rawIn after connect) ──────────

    private Socket           socket;
    private InputStream      rawIn;
    private DataOutputStream out;

    /** All writes serialized through this lock. */
    private final Object writeLock = new Object();

    private volatile boolean running = false;
    private MessageListener  listener;

    // ── Pending file-transfer state (set by UI thread, read by reader thread) ─

    private volatile File             pendingUploadFile;
    private volatile File             pendingDownloadTarget;
    private volatile Consumer<String> transferCallback;
    private volatile Consumer<List<String>> fileListCallback;

    // ── Public API ────────────────────────────────────────────────────────────

    public void setListener(MessageListener l) { this.listener = l; }

    /**
     * Synchronous connect + auth.  Must be called from a background thread
     * (not the JavaFX Application thread) because it blocks on network I/O.
     *
     * @return null on success, or the AUTH_FAIL message string on failure.
     */
    public String connect(String host, int port, String username, String password)
            throws IOException {
        socket = new Socket(host, port);
        rawIn  = socket.getInputStream();
        out    = new DataOutputStream(socket.getOutputStream());

        readLine(); // consume "LOGIN username password" prompt

        sendRaw(username + " " + password + "\n");

        String response = readLine();
        if (response != null && response.startsWith("AUTH_OK")) {
            startReaderThread();
            return null; // success
        }
        socket.close();
        return response != null ? response : "No response from server";
    }

    /**
     * Register a new account then auto-login on success.
     * Must be called from a background thread.
     * @return null on success, or the server error message on failure.
     */
    public String register(String host, int port, String username, String password)
            throws IOException {
        socket = new Socket(host, port);
        rawIn  = socket.getInputStream();
        out    = new DataOutputStream(socket.getOutputStream());

        readLine(); // consume "LOGIN username password" prompt

        sendRaw("REGISTER " + username + " " + password + "\n");

        String response = readLine();
        if (response != null && response.startsWith("AUTH_OK")) {
            startReaderThread();
            return null; // success — logged in automatically
        }
        socket.close();
        return response != null ? response : "No response from server";
    }

    public void disconnect() {
        running = false;
        try { sendRaw("/exit\n"); } catch (IOException ignored) {}
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }

    /** Send a text command / message from the UI thread. */
    public void sendMessage(String text) throws IOException { sendRaw(text + "\n"); }

    public void requestUsers() throws IOException { sendRaw("/users\n"); }

    /**
     * Begin a file upload.  The actual binary transfer happens inside the
     * reader thread when READY_TO_RECEIVE arrives from the server.
     */
    public void uploadFile(File file, Consumer<String> callback) throws IOException {
        if (file.length() > 5L * 1024 * 1024) {
            Platform.runLater(() -> callback.accept("SIZE_EXCEEDED"));
            return;
        }
        pendingUploadFile = file;
        transferCallback  = callback;
        sendRaw("/upload " + file.getName() + "\n");
    }

    /**
     * Begin a file download.  The binary read + save happens in the reader
     * thread when READY_TO_SEND arrives from the server.
     */
    public void downloadFile(String filename, File saveTo, Consumer<String> callback)
            throws IOException {
        pendingDownloadTarget = saveTo;
        transferCallback      = callback;
        sendRaw("/download " + filename + "\n");
    }

    // ── Background reader thread ──────────────────────────────────────────────

    private void startReaderThread() {
        running = true;
        Thread t = new Thread(this::readerLoop, "client-reader");
        t.setDaemon(true);
        t.start();
    }

    private void readerLoop() {
        try {
            while (running) {
                String line = readLine();
                if (line == null) break;
                dispatch(line);
            }
        } catch (IOException ignored) {
        } finally {
            running = false;
            if (listener != null)
                Platform.runLater(() -> listener.onDisconnected("Disconnected from server"));
        }
    }

    /**
     * Central dispatcher — every line read from the server passes through here.
     * Binary paths (doUpload, doDownload) are also driven from here so rawIn
     * is never touched concurrently.
     */
    private void dispatch(String line) throws IOException {
        switch (line) {
            case "USERS_BEGIN":      collectUsers();                  break;
            case "FILES_BEGIN":      collectFileList();               break;
            case "READY_TO_RECEIVE": doUpload();                      break;
            case "READY_TO_SEND":    doDownload();                    break;

            // Transfer result tokens — relay to the pending callback
            case "UPLOAD_OK":
            case "FILE_EXISTS":
            case "FILE_NOT_FOUND":
            case "INVALID_FILENAME":
            case "SIZE_EXCEEDED":
                notifyTransfer(line);
                break;

            default:
                if (listener != null) {
                    final String msg = line;
                    Platform.runLater(() -> listener.onMessage(msg));
                }
        }
    }

    // ── FLAW 5: collect USERS_BEGIN … USERS_END block ─────────────────────────

    private void collectUsers() throws IOException {
        List<String> users = new ArrayList<>();
        String line;
        while ((line = readLine()) != null && !"USERS_END".equals(line)) {
            users.add(line);
        }
        final List<String> copy = Collections.unmodifiableList(new ArrayList<>(users));
        if (listener != null) Platform.runLater(() -> listener.onUsersUpdate(copy));
    }

    // ── File list: collect FILES_BEGIN … FILES_END block ─────────────────────

    private void collectFileList() throws IOException {
        List<String> files = new ArrayList<>();
        String line;
        while ((line = readLine()) != null && !"FILES_END".equals(line)) {
            files.add(line);
        }
        Consumer<List<String>> cb = fileListCallback;
        fileListCallback = null;
        final List<String> copy = Collections.unmodifiableList(new ArrayList<>(files));
        if (cb != null) Platform.runLater(() -> cb.accept(copy));
    }

    public void requestFileList(Consumer<List<String>> callback) throws IOException {
        fileListCallback = callback;
        sendRaw("/list\n");
    }

    // ── Upload: called from reader thread after READY_TO_RECEIVE ─────────────

    private void doUpload() throws IOException {
        File file = pendingUploadFile;
        if (file == null) { notifyTransfer("UPLOAD_ERROR"); return; }

        byte[] data = Files.readAllBytes(file.toPath());
        synchronized (writeLock) {
            out.writeLong(data.length);
            out.write(data);
            out.flush();
        }
        // UPLOAD_OK / SIZE_EXCEEDED will arrive as the next text line → dispatch
    }

    // ── Download: called from reader thread after READY_TO_SEND ──────────────

    private void doDownload() throws IOException {
        File saveTo = pendingDownloadTarget;
        if (saveTo == null) { notifyTransfer("DOWNLOAD_ERROR"); return; }

        // FLAW 4: read 8-byte size header then exactly that many bytes
        long size  = readLong();
        byte[] data = readBytes((int) size);
        Files.write(saveTo.toPath(), data);

        // Send confirmation — synchronized write
        sendRaw("DOWNLOAD_OK\n");

        notifyTransfer("DOWNLOAD_OK");
    }

    private void notifyTransfer(String result) {
        Consumer<String> cb = transferCallback;
        pendingUploadFile     = null;
        pendingDownloadTarget = null;
        transferCallback      = null;
        if (cb != null) Platform.runLater(() -> cb.accept(result));
    }

    // ── Stream helpers — FLAW 1: byte-by-byte, zero look-ahead ──────────────

    /** Read one '\n'-terminated line without buffering ahead into rawIn. */
    private String readLine() throws IOException {
        StringBuilder sb = new StringBuilder();
        int b;
        while ((b = rawIn.read()) != -1) {
            if (b == '\n') return sb.toString();
            if (b != '\r') sb.append((char) b);
        }
        return sb.length() > 0 ? sb.toString() : null;
    }

    private long readLong() throws IOException {
        byte[] buf = new byte[8];
        readFully(buf);
        long v = 0;
        for (byte x : buf) v = (v << 8) | (x & 0xFF);
        return v;
    }

    private byte[] readBytes(int count) throws IOException {
        byte[] buf = new byte[count];
        readFully(buf);
        return buf;
    }

    private void readFully(byte[] buf) throws IOException {
        int off = 0;
        while (off < buf.length) {
            int r = rawIn.read(buf, off, buf.length - off);
            if (r == -1) throw new EOFException("Stream closed mid-transfer");
            off += r;
        }
    }

    /** Synchronized write — called by both reader thread and UI thread. */
    private void sendRaw(String text) throws IOException {
        synchronized (writeLock) {
            out.write(text.getBytes("UTF-8"));
            out.flush();
        }
    }
}
