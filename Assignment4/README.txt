========================================================
  Messenger - Multi-Client Distributed File Sharing
  and Chat System
  CN Lab Assignment #4
========================================================

PREREQUISITES
-------------
- JDK 21+ installed and on PATH
- Maven 3.8+ installed and on PATH

No manual JavaFX installation is required - Maven downloads
JavaFX automatically as a dependency.


PROJECT STRUCTURE
-----------------
Assignment4/
  +-- Server/           Server-side Java sources + users.txt
  |     +-- Server.java
  |     +-- ClientHandler.java
  |     +-- FileManager.java
  |     +-- AuthManager.java
  |     +-- ServerLogger.java
  |     +-- users.txt
  |
  +-- Client/           Client-side Java sources + FXML layouts
  |     +-- Main.java
  |     +-- ChatClient.java
  |     +-- ChatController.java
  |     +-- LoginController.java
  |     +-- login.fxml
  |     +-- chat.fxml
  |
  +-- SharedFiles/      Uploaded files stored here
  +-- Logs/             server_log.txt written here
  +-- Report/           report.md / report.pdf
  +-- pom.xml           Maven build configuration
  +-- README.txt        This file


========================================================
  HOW TO RUN
========================================================

All commands must be run from the Assignment4/ directory
(the folder containing pom.xml).

------- 1. START THE SERVER -------

  cd Assignment4
  mvn compile exec:exec

  Expected output:
    [FileManager] Shared directory: ...\Assignment4\SharedFiles
    [Auth] Loaded 4 user(s) from users.txt
    [Server] Listening on port 9090

  The server runs until you press Ctrl+C.


------- 2. START THE CLIENT (NEW TERMINAL) -------

  cd Assignment4
  mvn javafx:run

  The login window appears. Open additional terminals and
  repeat this command to launch multiple clients at once.


NOTE: Always include "compile" in the server command:
      mvn compile exec:exec
The exec plugin does NOT recompile automatically; running
"mvn exec:exec" alone after a code change will run stale
classes (or fail if target/classes is missing).


========================================================
  DEFAULT ACCOUNTS
========================================================

Located in Server/users.txt (one entry per line).

  Username   Password
  ali        123
  sara       abc
  ahmed      pass
  saif       qwerty

You can also register a new account directly from the
login screen. New credentials are appended to users.txt
automatically.


========================================================
  FEATURES AND COMMANDS
========================================================

After logging in:

  Feature             How to use
  -------------------------------------------------------
  Global chat         Type a message and press Enter
  Private chat        Double-click a username in the left
                      panel (a banner appears showing the
                      private target)
  Back to global      Click the "Global Chat" button in
                      the private-chat banner
  Private command     /private <user> <message>
  List online users   /users  (or click refresh in panel)
  Help                /help
  Upload a file       Click Upload, pick a file (<= 5 MB)
  Download a file     Click Download, select from list
  Disconnect          Click Disconnect or close the window


========================================================
  LOGS
========================================================

All server events are written to Logs/server_log.txt:

  [10:45 PM] ali connected from 127.0.0.1
  [10:46 PM] sara connected from 127.0.0.1
  [10:50 PM] ali uploaded notes.pdf from 127.0.0.1
  [10:51 PM] sara downloaded notes.pdf from 127.0.0.1
  [10:55 PM] ahmed AUTH_FAIL from 127.0.0.1


========================================================
  CONSTRAINTS
========================================================

- Maximum upload file size: 5 MB
- Filenames containing /, \, or ".." are rejected
- Uploading a filename that already exists is rejected
- Server must be running before any client connects
- The server port is 9090 (hardcoded in Server.java)
