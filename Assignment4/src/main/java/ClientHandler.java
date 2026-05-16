import java.io.*;
import java.net.*;
import java.util.Set;

/**
 * Handles one connected client on its own thread.
 *
 * FLAW 1 — Single stream pair: raw InputStream (byte-by-byte readline, no
 * BufferedReader) + DataOutputStream for all writes.  BufferedReader must never
 * wrap this socket's InputStream because it reads ahead and silently consumes
 * bytes that belong to binary file transfers.
 *
 * FLAW 2 — authAttempts is an INSTANCE variable, not static, so it resets per
 * connection and never bleeds across clients.
 */
public class ClientHandler implements Runnable {

    private static final int MAX_AUTH_ATTEMPTS = 3;

    private final Socket       socket;
    private final Server       server;
    private final FileManager  fileManager;
    private final AuthManager  authManager;
    private final ServerLogger logger;

    // FLAW 1: one raw InputStream, one DataOutputStream — never mix with Buffered* wrappers
    private InputStream      rawIn;
    private DataOutputStream out;

    private String username;
    private final String clientIp;

    // FLAW 2: instance variable — not static
    private int authAttempts = 0;

    public ClientHandler(Socket socket, Server server,
                         FileManager fileManager, AuthManager authManager,
                         ServerLogger logger) {
        this.socket      = socket;
        this.server      = server;
        this.fileManager = fileManager;
        this.authManager = authManager;
        this.logger      = logger;
        this.clientIp    = socket.getInetAddress().getHostAddress();
    }

    // ── Thread entry ──────────────────────────────────────────────────────────

    @Override
    public void run() {
        try {
            rawIn = socket.getInputStream();
            out   = new DataOutputStream(socket.getOutputStream());

            if (!authenticate()) {
                close();
                return;
            }

            server.addClient(username, this);
            server.broadcast(username + " joined the server", null);
            logger.log(username, "connected", clientIp);

            String line;
            while ((line = readLine()) != null) {
                process(line.trim());
            }

        } catch (IOException ignored) {
            // socket closed or client dropped
        } finally {
            cleanup();
        }
    }

    // ── Authentication ────────────────────────────────────────────────────────

    private boolean authenticate() throws IOException {
        sendLine("LOGIN username password");

        while (authAttempts < MAX_AUTH_ATTEMPTS) {
            String line = readLine();
            if (line == null) return false;
            line = line.trim();

            // Registration request: "REGISTER username password"
            String[] parts3 = line.split("\\s+", 3);
            if (parts3.length == 3 && parts3[0].equals("REGISTER")) {
                String regUser = parts3[1];
                String regPass = parts3[2];

                if (regUser.equalsIgnoreCase("REGISTER") || regUser.length() < 2) {
                    sendLine("REGISTER_FAIL_INVALID Username must be at least 2 characters.");
                    continue;
                }
                try {
                    if (authManager.register(regUser, regPass)) {
                        username = regUser;
                        sendLine("AUTH_OK Welcome " + username + "! Account created.");
                        logger.log(username, "registered", clientIp);
                        return true;
                    } else {
                        sendLine("REGISTER_FAIL_EXISTS Username already taken.");
                    }
                } catch (IOException e) {
                    sendLine("REGISTER_FAIL_ERROR Could not save credentials.");
                }
                continue;
            }

            // Normal login: "username password"
            String[] parts = line.split("\\s+", 2);
            if (parts.length == 2 && authManager.authenticate(parts[0], parts[1])) {
                username = parts[0];
                sendLine("AUTH_OK Welcome " + username + "!");
                return true;
            }

            authAttempts++;
            int left = MAX_AUTH_ATTEMPTS - authAttempts;
            if (left > 0) {
                sendLine("AUTH_FAIL " + left + " attempt(s) remaining");
            } else {
                sendLine("AUTH_FAIL Too many failures. Disconnecting.");
                logger.log("unknown", "AUTH_FAIL", clientIp);
            }
        }
        return false;
    }

    // ── Command dispatch ──────────────────────────────────────────────────────

    private void process(String line) throws IOException {
        if (line.startsWith("/private "))   { handlePrivate(line.substring(9).trim());  return; }
        if (line.equals("/users"))          { handleUsers();                             return; }
        if (line.equals("/list"))           { handleList();                              return; }
        if (line.equals("/help"))           { handleHelp();                              return; }
        if (line.equals("/exit"))           { cleanup();                                 return; }
        if (line.startsWith("/upload "))    { handleUpload(line.substring(8).trim());   return; }
        if (line.startsWith("/download "))  { handleDownload(line.substring(10).trim());return; }
        if (!line.isEmpty()) {
            server.broadcast("[" + username + "]: " + line, null);
        }
    }

    // ── Private messaging ─────────────────────────────────────────────────────

    private void handlePrivate(String args) throws IOException {
        int sp = args.indexOf(' ');
        if (sp == -1) { sendLine("Usage: /private <username> <message>"); return; }

        String target = args.substring(0, sp);
        String msg    = args.substring(sp + 1);

        ClientHandler targetHandler = server.getClient(target);
        if (targetHandler == null) {
            sendLine("User not found");
        } else {
            targetHandler.sendLine("[Private from " + username + "]: " + msg);
        }
    }

    // ── Online users — FLAW 5: strict USERS_BEGIN / USERS_END framing ─────────

    private void handleUsers() throws IOException {
        sendLine("USERS_BEGIN");
        for (String name : server.getOnlineUsers()) {
            sendLine(name);
        }
        sendLine("USERS_END");
    }

    // ── Shared file list (FILES_BEGIN / FILES_END framing) ────────────────────

    private void handleList() throws IOException {
        File dir = new File("../SharedFiles");
        File[] files = dir.listFiles(File::isFile);
        sendLine("FILES_BEGIN");
        if (files != null) {
            for (File f : files) {
                sendLine(f.getName());
            }
        }
        sendLine("FILES_END");
    }

    // ── Help ──────────────────────────────────────────────────────────────────

    private void handleHelp() throws IOException {
        sendLine("=== Available Commands ===");
        sendLine("  /private <user> <msg>  Send a private message");
        sendLine("  /users                 List online users");
        sendLine("  /upload <filename>     Upload a file (max 5 MB)");
        sendLine("  /download <filename>   Download a file");
        sendLine("  /help                  Show this list");
        sendLine("  /exit                  Disconnect");
        sendLine("==========================");
    }

    // ── File upload ───────────────────────────────────────────────────────────

    private void handleUpload(String filename) throws IOException {
        filename = fileManager.sanitize(filename);
        if (filename == null) { sendLine("INVALID_FILENAME"); return; }
        if (fileManager.exists(filename)) { sendLine("FILE_EXISTS"); return; }

        sendLine("READY_TO_RECEIVE");
        long size = readLong();
        if (size > FileManager.MAX_FILE_SIZE) {
            sendLine("SIZE_EXCEEDED");
            return;
        }
        byte[] data = readBytes((int) size);
        fileManager.saveFile(filename, data);
        sendLine("UPLOAD_OK");
    }

    // ── File download ────────────────────────────────────────────────────────

    private void handleDownload(String filename) throws IOException {
        filename = fileManager.sanitize(filename);
        if (filename == null) { sendLine("INVALID_FILENAME"); return; }
        if (!fileManager.exists(filename)) { sendLine("FILE_NOT_FOUND"); return; }

        sendLine("READY_TO_SEND");
        byte[] data = fileManager.loadFile(filename);
        synchronized (this) {
            out.writeLong(data.length);
            out.write(data);
            out.flush();
        }
        // Client sends DOWNLOAD_OK, but we don't need to read it
    }

    // ── Cleanup ──────────────────────────────────────────────────────────────

    private void cleanup() {
        try {
            if (username != null) {
                server.removeClient(username);
                server.broadcast(username + " left the server", null);
                logger.log(username, "disconnected", clientIp);
            }
            close();
        } catch (Exception ignored) {}
    }

    private void close() {
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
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

    // ── Output ───────────────────────────────────────────────────────────────

    public synchronized void sendLine(String line) throws IOException {
        out.write((line + "\n").getBytes("UTF-8"));
        out.flush();
    }
}
