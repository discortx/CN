import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/**
 * Centralized server — accepts connections and hands each off to a
 * ClientHandler running on its own daemon thread.
 *
 * Shared client registry uses ConcurrentHashMap so iteration in broadcast()
 * and lookups in getClient() are safe without extra locking.
 */
public class Server {

    private static final int    PORT        = 9090;
    private static final String SHARED_DIR  = "../SharedFiles";
    private static final String LOG_FILE    = "../Logs/server_log.txt";
    private static final String USERS_FILE  = "users.txt";

    private final ConcurrentHashMap<String, ClientHandler> clients =
            new ConcurrentHashMap<>();

    private final FileManager  fileManager;
    private final AuthManager  authManager;
    private final ServerLogger logger;

    public Server() throws IOException {
        this.fileManager = new FileManager(SHARED_DIR);
        this.authManager = new AuthManager(USERS_FILE);
        new File("../Logs").mkdirs();
        this.logger      = new ServerLogger(LOG_FILE);
    }

    public void start() throws IOException {
        try (ServerSocket ss = new ServerSocket(PORT)) {
            System.out.println("[Server] Listening on port " + PORT);
            while (true) {
                Socket client = ss.accept();
                System.out.println("[Server] New connection: "
                        + client.getInetAddress().getHostAddress());
                ClientHandler handler = new ClientHandler(
                        client, this, fileManager, authManager, logger);
                Thread t = new Thread(handler, "client-" + client.getPort());
                t.setDaemon(true);
                t.start();
            }
        }
    }

    // ── Client registry ───────────────────────────────────────────────────────

    public void addClient(String username, ClientHandler handler) {
        clients.put(username, handler);
    }

    public void removeClient(String username) {
        clients.remove(username);
    }

    public ClientHandler getClient(String username) {
        return clients.get(username);
    }

    public Set<String> getOnlineUsers() {
        return Collections.unmodifiableSet(clients.keySet());
    }

    /**
     * Broadcast to every client except the optional excluded username.
     * Called from ClientHandler threads; each sendLine() is synchronized on
     * its own handler, so concurrent broadcasts don't interleave bytes.
     */
    public void broadcast(String message, String exclude) {
        for (Map.Entry<String, ClientHandler> e : clients.entrySet()) {
            if (!e.getKey().equals(exclude)) {
                try {
                    e.getValue().sendLine(message);
                } catch (IOException ignored) {
                    // handler's cleanup() will remove it from the map shortly
                }
            }
        }
    }

    public static void main(String[] args) throws IOException {
        new Server().start();
    }
}
