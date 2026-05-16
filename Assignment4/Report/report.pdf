# Lab Assignment #4 — Report
## Multi-Client Distributed File Sharing and Chat System
**Course:** Computer Networks Lab  
**Deadline:** May 17, 2026

---

## 1. Problem Statement

The goal of this assignment is to build a centralized server application that supports
multiple simultaneous clients communicating over TCP sockets.  The system must provide:

- Secure user authentication validated against a flat-file credential store.
- Real-time group broadcast chat with username-tagged messages.
- Private unicast messaging between any two authenticated users.
- Binary file transfer (upload and download) capped at 5 MB per file.
- A command interface (`/users`, `/help`, `/exit`) for session management.
- Server-side logging of every significant event (connection, disconnect, file transfer,
  auth failure) to a persistent log file.
- An optional JavaFX graphical client (bonus) that replaces the terminal client.

The implementation must use only standard Java socket APIs — no third-party networking
frameworks or databases.

---

## 2. System Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                         SERVER                              │
│                                                             │
│  Server.java                                                │
│  ┌──────────────────────────────────────────────────────┐   │
│  │  ServerSocket (port 9090)                            │   │
│  │  ConcurrentHashMap<username, ClientHandler>          │   │
│  └──────────────────────────────────────────────────────┘   │
│        │ accept()  (one thread per connection)               │
│        ▼                                                     │
│  ┌────────────────┐  ┌────────────────┐  ┌──────────────┐   │
│  │ ClientHandler  │  │ ClientHandler  │  │ ClientHandler│   │
│  │ Thread (ali)   │  │ Thread (sara)  │  │ Thread (…)   │   │
│  └───────┬────────┘  └───────┬────────┘  └──────┬───────┘   │
│          │                   │                   │           │
│  ┌───────▼───────────────────▼───────────────────▼───────┐  │
│  │  AuthManager   FileManager   ServerLogger             │  │
│  │  (users.txt)   (SharedFiles) (server_log.txt)         │  │
│  └───────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────┘
           ▲ TCP Socket (port 9090)
           │
┌──────────┴──────────────────────────────┐
│              CLIENT (JavaFX)            │
│                                         │
│  Main.java  →  login.fxml               │
│                └─ LoginController.java  │
│                      │ AUTH_OK          │
│                      ▼                  │
│              chat.fxml                  │
│              └─ ChatController.java     │
│                    │                    │
│              ChatClient.java            │
│              (single reader thread)     │
└─────────────────────────────────────────┘
```

### Component responsibilities

| Component | Role |
|---|---|
| `Server.java` | Binds port 9090, accepts connections, maintains client registry, broadcasts messages |
| `ClientHandler.java` | One instance per connected client; owns the socket's I/O, dispatches all commands |
| `AuthManager.java` | Loads `users.txt` at startup; exposes `authenticate(user, pass)` |
| `FileManager.java` | Stores/retrieves files in `SharedFiles/`; sanitizes filenames |
| `ServerLogger.java` | Thread-safe append-only log writer |
| `ChatClient.java` | JavaFX client — wraps the socket, drives a single reader thread |
| `LoginController.java` | Login form; calls `connect()` on a background Task |
| `ChatController.java` | Chat window; implements `MessageListener` for incoming events |

---

## 3. Communication Protocol

All text lines are UTF-8, terminated with `\n`.  Binary data uses big-endian byte order
consistent with `DataOutputStream.writeLong()`.

### Text commands (client → server)

| Input | Server action |
|---|---|
| `username password` | Authentication (sent before any command) |
| Any plain text | Broadcast as `[username]: text` |
| `/private <user> <msg>` | Unicast to `<user>` only |
| `/users` | Returns online user list (see below) |
| `/help` | Returns command reference |
| `/upload <filename>` | Initiates upload handshake |
| `/download <filename>` | Initiates download handshake |
| `/exit` | Disconnect cleanly |

### Server responses

| Token | Meaning |
|---|---|
| `AUTH_OK …` | Authentication accepted |
| `AUTH_FAIL …` | Authentication rejected (up to 3 attempts) |
| `[Private from X]: msg` | Private message delivery |
| `X joined the server` | Join notification (broadcast) |
| `X disconnected` | Disconnect notification (broadcast) |
| `USERS_BEGIN … USERS_END` | Online user list (see FLAW 5) |
| `READY_TO_RECEIVE` | Server ready to accept binary upload |
| `UPLOAD_OK` | Upload stored successfully |
| `FILE_EXISTS` | Upload rejected — name collision |
| `INVALID_FILENAME` | Filename failed sanitization |
| `SIZE_EXCEEDED` | File larger than 5 MB |
| `READY_TO_SEND` | Server about to stream binary download |
| `FILE_NOT_FOUND` | Download rejected — file absent |

### Upload protocol

```
CLIENT → SERVER:  /upload notes.pdf\n
SERVER → CLIENT:  READY_TO_RECEIVE\n       (or FILE_EXISTS / INVALID_FILENAME)
CLIENT → SERVER:  [8 bytes big-endian file size][raw file bytes]
SERVER → CLIENT:  UPLOAD_OK\n              (or SIZE_EXCEEDED)
```

### Download protocol (FLAW 4 — fully symmetric)

```
CLIENT → SERVER:  /download notes.pdf\n
SERVER → CLIENT:  FILE_NOT_FOUND\n         (if absent — stop here)
SERVER → CLIENT:  READY_TO_SEND\n          (if found)
SERVER → CLIENT:  [8 bytes big-endian file size][raw file bytes]
CLIENT → SERVER:  DOWNLOAD_OK\n            (client confirms receipt)
```

### /users list format (FLAW 5 — parseable framing)

```
SERVER → CLIENT:  USERS_BEGIN\n
SERVER → CLIENT:  ali\n
SERVER → CLIENT:  sara\n
SERVER → CLIENT:  USERS_END\n
```

The JavaFX `ChatClient` detects `USERS_BEGIN`, accumulates names until `USERS_END`, and
calls `Platform.runLater()` to update the `ListView`.  Any line outside this block is
treated as a normal chat message.

---

## 4. Thread Management

| Thread | Created by | Reads from | Writes to | Shared state accessed |
|---|---|---|---|---|
| Main thread | JVM | — | stdout | — |
| `client-<port>` (one per client) | `Server.accept()` loop | Client's `rawIn` | Client's `out` | `Server.clients` (ConcurrentHashMap), `ServerLogger` |
| `client-reader` (JavaFX) | `ChatClient.startReaderThread()` | Server's `rawIn` | Server's `out` (DOWNLOAD_OK, upload bytes) | `pendingUploadFile`, `pendingDownloadTarget`, `transferCallback` |
| JavaFX Application Thread | JVM | — | JavaFX nodes | `ChatClient` write methods (synchronized) |

### Synchronization

- **`Server.clients`** — `ConcurrentHashMap` gives safe concurrent reads/writes without
  extra locking.
- **`ClientHandler.sendLine()`** — `synchronized` on the handler instance.  `broadcast()`
  is called from any handler thread, so without this synchronization two threads could
  interleave bytes in one client's output stream.
- **`ServerLogger`** — a `ReentrantLock` serializes all file-append operations.
- **`ChatClient` writes** — a private `writeLock` object serializes all `out.write()` calls
  from both the reader thread (upload bytes, DOWNLOAD_OK) and the JavaFX thread (commands).
- **`rawIn` on the client** — accessed exclusively by the single `client-reader` thread;
  no locking needed.

---

## 5. File Transfer Mechanism

### Upload

1. UI thread calls `ChatClient.uploadFile(file, callback)`.
   - Client-side 5 MB guard: if `file.length() > 5 MB`, callback fires with `SIZE_EXCEEDED`
     immediately and no network traffic is generated.
   - Otherwise: stores `pendingUploadFile` and sends `/upload <name>\n` to the server.

2. Server's `ClientHandler.handleUpload()`:
   - Sanitizes the filename (FLAW 3).
   - Returns `FILE_EXISTS` or `INVALID_FILENAME` if applicable.
   - Sends `READY_TO_RECEIVE\n`.

3. `ChatClient`'s reader thread sees `READY_TO_RECEIVE` → calls `doUpload()`:
   - Reads all file bytes into memory.
   - Writes `[8-byte long size][bytes]` to the server under `writeLock`.

4. Server reads the 8-byte header, validates size, reads exactly that many bytes, saves
   the file with `CREATE_NEW` (preventing overwrites), sends `UPLOAD_OK\n`.

5. Reader thread sees `UPLOAD_OK` → `notifyTransfer("UPLOAD_OK")` → `Platform.runLater()`
   fires the callback on the JavaFX thread.

### Download

1. UI thread calls `ChatClient.downloadFile(name, saveTo, callback)` — sets state, sends
   `/download <name>\n`.

2. Server's `ClientHandler.handleDownload()`:
   - Sanitizes filename.
   - If not found: sends `FILE_NOT_FOUND\n` and returns.
   - Otherwise: sends `READY_TO_SEND\n`, then `[8-byte long][bytes]`.

3. Reader thread sees `READY_TO_SEND` → calls `doDownload()`:
   - Reads 8-byte size header.
   - Reads exactly that many bytes.
   - Writes bytes to `saveTo` on disk.
   - Sends `DOWNLOAD_OK\n` (synchronized write).
   - Calls `notifyTransfer("DOWNLOAD_OK")`.

4. Server reads `DOWNLOAD_OK`, logs the event.

### Why the reader thread owns all reads (FLAW 1)

`BufferedReader` maintains an internal byte buffer.  When wrapping a socket's
`InputStream`, it reads ahead up to 8 KB on each native `read()` call.  If a text
command response is followed immediately by binary file data on the wire, the
`BufferedReader` silently consumes binary bytes into its buffer.  A subsequent
`DataInputStream.readLong()` then reads from the socket (which has already been drained)
rather than from the buffer, returning wrong bytes and corrupting the file.

The fix is to never wrap `rawIn` in any buffering layer.  Text lines are read
byte-by-byte via a manual `readLine()` method.  Binary reads use plain `rawIn.read()`
calls assembled into a full-read loop.  A single reader thread holds exclusive ownership
of `rawIn`, so no concurrent read is ever possible.

---

## 6. Screenshots

*Add screenshots after running the application.*

1. `[Screenshot: Login Screen — entering credentials]`
2. `[Screenshot: Server console — showing AUTH_OK and connection log]`
3. `[Screenshot: Chat window — two clients exchanging group messages]`
4. `[Screenshot: Private message — only recipient sees /private text]`
5. `[Screenshot: /users command — ListView updated with online users]`
6. `[Screenshot: File upload — FileChooser dialog + UPLOAD_OK confirmation]`
7. `[Screenshot: File download — file saved to disk]`
8. `[Screenshot: server_log.txt — timestamped entries]`

---

## 7. Challenges and Solutions

### Challenge 1 — Mixed stream bug (FLAW 1)

**Problem:** Using `BufferedReader` for text commands and `DataInputStream` for binary file
data on the same socket corrupts transfers.  `BufferedReader` reads ahead and hides bytes
that `DataInputStream` later needs.

**Solution:** Use a single raw `InputStream` throughout.  Text lines are read
byte-by-byte by a manual `readLine()` that stops at `'\n'` without buffering forward.
Binary reads are manual full-read loops over the same `InputStream`.  On the client,
one dedicated reader thread owns all reads exclusively.

### Challenge 2 — Auth retry counter scope (FLAW 2)

**Problem:** A `static` retry counter would be shared across all connections.  One failed
client could lock out all subsequent clients.

**Solution:** `authAttempts` is an instance variable of `ClientHandler`, initialised to 0
on construction.  Each connection gets its own independent counter.

### Challenge 3 — Filename sanitization / path traversal (FLAW 3)

**Problem:** A client sending `/upload ../users.txt` could overwrite the credential file or
escape the `SharedFiles/` directory.

**Solution:** `FileManager.sanitize()` strips all `/` and `\` characters, then rejects any
remaining `..` sequence or empty result.  The server sends `INVALID_FILENAME` and aborts
the transfer if sanitization fails.

### Challenge 4 — JavaFX threading (Platform.runLater)

**Problem:** JavaFX nodes must only be modified from the JavaFX Application Thread.  The
network reader thread cannot directly update `TextArea` or `ListView`.

**Solution:** `ChatClient` calls `Platform.runLater(lambda)` to post all UI updates to the
JavaFX event queue.  `onMessage()`, `onUsersUpdate()`, and `onDisconnected()` always
execute on the correct thread.

### Challenge 5 — Concurrent writes to client output streams

**Problem:** `Server.broadcast()` is called from handler threads, and the calling thread
writes to every other client's `out` stream.  Simultaneously, the recipient's own handler
thread may also write to its stream, interleaving bytes.

**Solution:** `ClientHandler.sendLine()` is `synchronized` on the handler instance, so only
one writer holds the output stream at a time.  On the client side, a `writeLock` object
serializes writes from both the reader thread and the JavaFX thread.

---

## 8. Conclusion

This assignment demonstrates the key challenges of multi-client socket programming:
stream discipline (mixing text and binary protocols on one socket), concurrency control
(one thread per client, shared mutable registries), and session lifecycle management
(authentication, broadcast, clean disconnect).

The JavaFX GUI bonus required an additional threading discipline — all network I/O must
stay off the Application Thread, and all UI mutations must return to it via
`Platform.runLater()`.  The single-reader-thread model in `ChatClient` resolved both the
mixed-stream problem and the concurrent-read problem simultaneously.

The system successfully supports multiple simultaneous authenticated clients, real-time
group and private messaging, file upload/download with security controls, and persistent
structured logging.
