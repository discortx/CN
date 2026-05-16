import java.io.*;
import java.util.HashMap;
import java.util.Map;

public class AuthManager {

    private final Map<String, String> credentials = new HashMap<>();
    private final String usersFilePath;

    public AuthManager(String usersFilePath) throws IOException {
        this.usersFilePath = usersFilePath;
        try (BufferedReader br = new BufferedReader(new FileReader(usersFilePath))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split("\\s+", 2);
                if (parts.length == 2) {
                    credentials.put(parts[0], parts[1]);
                }
            }
        }
        System.out.println("[Auth] Loaded " + credentials.size() + " user(s) from " + usersFilePath);
    }

    public boolean authenticate(String username, String password) {
        if (username == null || password == null) return false;
        String stored = credentials.get(username);
        return stored != null && stored.equals(password);
    }

    public boolean usernameExists(String username) {
        return credentials.containsKey(username);
    }

    /**
     * Registers a new user. Thread-safe: synchronized so concurrent registrations
     * cannot both pass the exists-check and both write the same username.
     * Returns true on success, false if username is already taken.
     */
    public synchronized boolean register(String username, String password) throws IOException {
        if (credentials.containsKey(username)) return false;
        credentials.put(username, password);
        try (FileWriter fw = new FileWriter(usersFilePath, true)) {
            fw.write(username + " " + password + "\n");
        }
        System.out.println("[Auth] Registered new user: " + username);
        return true;
    }
}
