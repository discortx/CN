========================================================
  Multi-Client Distributed File Sharing and Chat System
  CN Lab Assignment #4
========================================================

PREREQUISITES
-------------
- Java 17+ (JDK)
- JavaFX SDK 17+ (download from https://openjfx.io)
  Extract to a known path, e.g. D:\P\Program Files\javafx-sdk-26.0.1\
- No third-party networking libraries required.

PROJECT STRUCTURE
-----------------
Assignment4/
├── Server/           ← Java server source files + users.txt
├── Client/           ← JavaFX client source + FXML layouts
├── SharedFiles/      ← uploaded files stored here (created automatically)
├── Logs/             ← server_log.txt written here
├── Report/           ← report.md
└── README.txt        ← this file

========================================================
  PART 1 — COMPILE AND RUN THE SERVER
========================================================

Step 1: Open a terminal and navigate to the Server directory.

  cd Assignment4\Server

Step 2: Compile all server Java files.

  javac *.java

Step 3: Run the server (must run from the Server/ directory so that
        relative paths ../SharedFiles and ../Logs resolve correctly).

  java Server

  Expected output:
    [FileManager] Shared directory: ...\Assignment4\SharedFiles
    [Auth] Loaded 4 user(s) from users.txt
    [Server] Listening on port 9090

The server runs until you press Ctrl+C.

========================================================
  PART 2 — COMPILE AND RUN THE JavaFX CLIENT (GUI)
========================================================

Step 1: Open a NEW terminal and navigate to the Client directory.

  cd Assignment4\Client

Step 2: Compile — replace <PATH_TO_JAVAFX> with your JavaFX lib path.

  javac --module-path "D:\P\Program Files\javafx-sdk-26.0.1\lib" ^
        --add-modules javafx.controls,javafx.fxml ^
        *.java

Step 3: Run the GUI client.

  java --module-path "D:\P\Program Files\javafx-sdk-26.0.1\lib" ^
       --add-modules javafx.controls,javafx.fxml ^
       Main

  The login window appears.
  - Host: localhost (or server IP)
  - Username / Password: any entry from users.txt

You can open multiple client windows at the same time to test
concurrent connections.

========================================================
  USERS.TXT — CREDENTIALS
========================================================

Located at Assignment4/Server/users.txt
Format: one entry per line as "username password"

  ali   123
  sara  abc
  ahmed pass
  saif  qwerty

To add users, append lines in the same format and restart the server.

========================================================
  SAMPLE COMMANDS TO TEST EACH FEATURE
========================================================

After logging in, type into the message box and press Enter or Send.

  Feature              Command / Action
  ─────────────────────────────────────────────────────
  Group chat           Hello everyone!
  Private message      /private sara Hey Sara, this is private
  List online users    /users           (updates the left panel)
  Help                 /help
  Upload a file        Click "Upload File" → pick any file ≤ 5 MB
  Download a file      Click "Download File" → type filename
  Disconnect           Click "Disconnect" or close the window

========================================================
  TESTING MULTIPLE CLIENTS CONCURRENTLY
========================================================

1. Start the server (Step 1 above).
2. Open 3 terminals, each running the JavaFX client.
3. Log in as ali, sara, and ahmed respectively.
4. Send group messages — all clients receive them.
5. Send /private from ali to sara — only sara sees it.
6. Have ali upload a file — ahmed can download it.
7. Check Assignment4/Logs/server_log.txt for all events.

========================================================
  VIEWING LOGS
========================================================

  notepad Assignment4\Logs\server_log.txt

  Example entries:
    [10:45 PM] ali connected from 127.0.0.1
    [10:46 PM] sara connected from 127.0.0.1
    [10:50 PM] ali uploaded notes.pdf from 127.0.0.1
    [10:51 PM] sara downloaded notes.pdf from 127.0.0.1
    [10:55 PM] ahmed AUTH_FAIL from 127.0.0.1

========================================================
  KNOWN CONSTRAINTS
========================================================

- Maximum upload file size: 5 MB (enforced client-side and server-side)
- Filenames with path separators (/ \) or ".." are rejected.
- Uploading a filename that already exists on the server is rejected.
- Server must be running before any client connects.
- Run the server from the Server/ directory (relative path dependency).
