import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.*;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.File;
import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.*;

public class ChatController implements ChatClient.MessageListener {

    @FXML private Label            titleLabel;
    @FXML private Label            statusBar;
    @FXML private Region           onlineDot;
    @FXML private Label            onlineLabel;
    @FXML private ScrollPane       chatScrollPane;
    @FXML private VBox             messagesContainer;
    @FXML private TextField        messageField;
    @FXML private Button           sendButton;
    @FXML private ListView<String> usersListView;
    @FXML private HBox             privateBanner;
    @FXML private Label            privateBannerLabel;

    private ChatClient client;
    private String     username;
    private Stage      stage;
    private String     privateTarget = null;

    private static final DateTimeFormatter TIME_FMT       = DateTimeFormatter.ofPattern("HH:mm");
    private static final Pattern           CHAT_PATTERN    = Pattern.compile("^\\[(.+?)\\]: (.+)$");
    private static final Pattern           PRIVATE_PATTERN = Pattern.compile("^\\[Private from (.+?)\\]: (.+)$");

    private static final String PROMPT_GLOBAL  = "Type a message  —  /private <user> <msg>  —  /help";

    // ── Init ──────────────────────────────────────────────────────────────

    public void init(ChatClient chatClient, String username, Stage stage) {
        this.client   = chatClient;
        this.username = username;
        this.stage    = stage;

        client.setListener(this);
        titleLabel.setText("Messenger  ·  " + username);

        messageField.setOnKeyPressed(e -> { if (e.getCode() == KeyCode.ENTER) onSend(); });

        addHover(sendButton,
                "-fx-background-color: #6D28D9; -fx-background-radius: 21;" +
                "-fx-text-fill: white; -fx-font-size: 13; -fx-font-weight: bold;" +
                "-fx-pref-height: 42; -fx-pref-width: 76; -fx-cursor: hand;",
                "-fx-background-color: #7C3AED; -fx-background-radius: 21;" +
                "-fx-text-fill: white; -fx-font-size: 13; -fx-font-weight: bold;" +
                "-fx-pref-height: 42; -fx-pref-width: 76; -fx-cursor: hand;");
        sendButton.setOnMousePressed(e -> pulse(sendButton, 0.93));
        sendButton.setOnMouseReleased(e -> pulse(sendButton, 1.0));

        usersListView.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null); setGraphic(null);
                    setStyle("-fx-background-color: transparent;");
                    return;
                }
                boolean isPrivateTarget = item.equals(privateTarget);
                Circle dot = new Circle(4, Color.web(isPrivateTarget ? "#F59E0B" : "#7C3AED"));
                Label name = new Label(item);
                name.setStyle("-fx-text-fill: " + (isPrivateTarget ? "#F59E0B" : "#C4C9D4") + "; -fx-font-size: 13;");
                if (isPrivateTarget) name.setStyle(name.getStyle() + " -fx-font-weight: bold;");
                HBox cell = new HBox(8, dot, name);
                cell.setAlignment(Pos.CENTER_LEFT);
                setGraphic(cell);
                setText(null);

                String baseStyle = isPrivateTarget
                        ? "-fx-background-color: rgba(245,158,11,0.15); -fx-background-radius: 6; -fx-padding: 6 8; -fx-cursor: hand;"
                        : "-fx-background-color: transparent; -fx-padding: 6 8; -fx-cursor: hand;";
                setStyle(baseStyle);

                setOnMouseEntered(ev -> setStyle(
                        "-fx-background-color: #2D2D44; -fx-background-radius: 6;" +
                        "-fx-padding: 6 8; -fx-cursor: hand;"));
                setOnMouseExited(ev -> setStyle(baseStyle));

                setOnMouseClicked(ev -> {
                    if (ev.getButton() == MouseButton.PRIMARY && ev.getClickCount() == 2) {
                        if (!item.equals(username)) enterPrivateMode(item);
                    }
                });
            }
        });

        stage.setOnCloseRequest(e -> client.disconnect());
        appendSystemMessage("Connected as " + username);
    }

    // ── Private mode ──────────────────────────────────────────────────────

    private void enterPrivateMode(String target) {
        privateTarget = target;
        privateBanner.setVisible(true);
        privateBanner.setManaged(true);
        privateBannerLabel.setText("Private with:  " + target);
        messageField.setPromptText("Message " + target + " privately…");
        appendSystemMessage("Private chat with " + target + " enabled — your messages go only to them.");
        usersListView.refresh();
    }

    @FXML
    private void onExitPrivate() {
        privateTarget = null;
        privateBanner.setVisible(false);
        privateBanner.setManaged(false);
        messageField.setPromptText(PROMPT_GLOBAL);
        appendSystemMessage("Back to global chat.");
        usersListView.refresh();
    }

    // ── MessageListener callbacks ─────────────────────────────────────────

    @Override public void onMessage(String msg) { appendChat(msg); }

    @Override
    public void onUsersUpdate(List<String> users) {
        usersListView.getItems().setAll(users);
    }

    @Override
    public void onDisconnected(String reason) {
        statusBar.setText("Disconnected");
        statusBar.setStyle("-fx-font-size: 11; -fx-text-fill: #EF4444;");
        onlineDot.setStyle("-fx-background-color: #9CA3AF; -fx-background-radius: 4;");
        onlineLabel.setText("Offline");
        onlineLabel.setStyle("-fx-font-size: 12; -fx-text-fill: #9CA3AF;");
        appendSystemMessage(reason);
        messageField.setDisable(true);
        sendButton.setDisable(true);
    }

    // ── Send ──────────────────────────────────────────────────────────────

    @FXML
    private void onSend() {
        String text = messageField.getText().trim();
        if (text.isEmpty()) return;
        messageField.clear();

        if (privateTarget != null && !text.startsWith("/")) {
            // Private mode: show sent-private bubble, wrap as /private command
            addBubble(buildSentPrivateBubble(privateTarget, text));
            try { client.sendMessage("/private " + privateTarget + " " + text); }
            catch (IOException ex) { appendSystemMessage("[Error] " + ex.getMessage()); }
            return;
        }

        if (!text.startsWith("/")) appendSelfBubble(text);
        try { client.sendMessage(text); }
        catch (IOException ex) { appendSystemMessage("[Error] Could not send: " + ex.getMessage()); }
    }

    @FXML
    private void onRefreshUsers() {
        try { client.requestUsers(); } catch (IOException ex) { appendSystemMessage("[Error] " + ex.getMessage()); }
    }

    @FXML
    private void onUpload() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select File to Upload  (max 5 MB)");
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;

        appendSystemMessage("Uploading " + file.getName() + "…");
        try {
            client.uploadFile(file, result -> {
                switch (result) {
                    case "UPLOAD_OK"        -> appendSystemMessage("✓  " + file.getName() + " uploaded.");
                    case "FILE_EXISTS"      -> appendSystemMessage("✗  File already exists on server.");
                    case "SIZE_EXCEEDED"    -> appendSystemMessage("✗  File exceeds 5 MB limit.");
                    case "INVALID_FILENAME" -> appendSystemMessage("✗  Invalid filename.");
                    default                 -> appendSystemMessage("Server: " + result);
                }
            });
        } catch (IOException ex) { appendSystemMessage("[Upload Error] " + ex.getMessage()); }
    }

    @FXML
    private void onDownload() {
        appendSystemMessage("Fetching file list…");
        try {
            client.requestFileList(files -> {
                if (files.isEmpty()) { appendSystemMessage("No files on server yet."); return; }
                showFilePickerDialog(files);
            });
        } catch (IOException ex) { appendSystemMessage("[Error] " + ex.getMessage()); }
    }

    private void showFilePickerDialog(List<String> files) {
        ListView<String> listView = new ListView<>();
        listView.getItems().addAll(files);
        listView.setPrefHeight(210);
        listView.setPrefWidth(300);
        listView.getSelectionModel().selectFirst();
        listView.setStyle("-fx-font-size: 13;");

        Label hint = new Label("Select a file to download:");
        hint.setStyle("-fx-font-size: 12; -fx-text-fill: #6B7280;");
        VBox content = new VBox(8, hint, listView);

        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Download File");
        dialog.setHeaderText("Files available on server");
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Button okBtn = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okBtn.setText("Download");
        okBtn.setStyle("-fx-background-color: #7C3AED; -fx-text-fill: white;" +
                       "-fx-background-radius: 6; -fx-font-weight: bold;");
        okBtn.setDisable(listView.getSelectionModel().isEmpty());

        listView.getSelectionModel().selectedItemProperty()
                .addListener((obs, o, n) -> okBtn.setDisable(n == null));
        listView.setOnMouseClicked(e -> { if (e.getClickCount() == 2) okBtn.fire(); });

        dialog.setResultConverter(btn ->
                btn == ButtonType.OK ? listView.getSelectionModel().getSelectedItem() : null);

        dialog.showAndWait().ifPresent(selectedFile -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Save As");
            chooser.setInitialFileName(selectedFile);
            File saveTo = chooser.showSaveDialog(stage);
            if (saveTo == null) return;

            appendSystemMessage("Downloading " + selectedFile + "…");
            try {
                client.downloadFile(selectedFile, saveTo, result -> {
                    switch (result) {
                        case "DOWNLOAD_OK"      -> appendSystemMessage("✓  Saved: " + saveTo.getName());
                        case "FILE_NOT_FOUND"   -> appendSystemMessage("✗  File not found on server.");
                        case "INVALID_FILENAME" -> appendSystemMessage("✗  Invalid filename.");
                        default                 -> appendSystemMessage("Server: " + result);
                    }
                });
            } catch (IOException ex) { appendSystemMessage("[Download Error] " + ex.getMessage()); }
        });
    }

    @FXML
    private void onDisconnect() {
        client.disconnect();
        onDisconnected("You disconnected.");
    }

    // ── Message routing ───────────────────────────────────────────────────

    private void appendChat(String line) {
        Matcher privateMatcher = PRIVATE_PATTERN.matcher(line);
        Matcher chatMatcher    = CHAT_PATTERN.matcher(line);

        if (privateMatcher.matches()) {
            addBubble(buildPrivateBubble(privateMatcher.group(1), privateMatcher.group(2)));
        } else if (chatMatcher.matches()) {
            String sender = chatMatcher.group(1);
            String text   = chatMatcher.group(2);
            if (!sender.equals(username)) addBubble(buildOtherBubble(sender, text));
        } else {
            appendSystemMessage(line);
        }
    }

    private void appendSelfBubble(String text) { addBubble(buildSelfBubble(text)); }
    private void appendSystemMessage(String text) { addBubble(buildSystemBubble(text)); }

    // ── Bubble builders ───────────────────────────────────────────────────

    private HBox buildSelfBubble(String text) {
        Label msg = new Label(text);
        msg.setWrapText(true);
        msg.setMaxWidth(380);
        msg.setStyle("-fx-background-color: #7C3AED; -fx-background-radius: 16 4 16 16;" +
                     "-fx-text-fill: white; -fx-font-size: 13; -fx-padding: 10 14;");
        Label time = new Label(LocalTime.now().format(TIME_FMT));
        time.setStyle("-fx-font-size: 10; -fx-text-fill: #9CA3AF;");
        VBox wrapper = new VBox(3, msg, time);
        wrapper.setAlignment(Pos.CENTER_RIGHT);
        HBox row = new HBox(wrapper);
        row.setAlignment(Pos.CENTER_RIGHT);
        HBox.setMargin(wrapper, new Insets(0, 0, 0, 80));
        return row;
    }

    private HBox buildOtherBubble(String sender, String text) {
        Label avatar = new Label(String.valueOf(sender.charAt(0)).toUpperCase());
        avatar.setMinSize(32, 32); avatar.setMaxSize(32, 32);
        avatar.setAlignment(Pos.CENTER);
        avatar.setStyle("-fx-background-color: " + avatarColor(sender) + ";" +
                        "-fx-background-radius: 16; -fx-text-fill: white;" +
                        "-fx-font-size: 13; -fx-font-weight: bold;");
        Label senderLabel = new Label(sender);
        senderLabel.setStyle("-fx-font-size: 10; -fx-font-weight: bold; -fx-text-fill: " + avatarColor(sender) + ";");
        Label msg = new Label(text);
        msg.setWrapText(true); msg.setMaxWidth(360);
        msg.setStyle("-fx-background-color: #FFFFFF; -fx-background-radius: 4 16 16 16;" +
                     "-fx-text-fill: #1F2937; -fx-font-size: 13; -fx-padding: 10 14;" +
                     "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.06), 4, 0, 0, 2);");
        Label time = new Label(LocalTime.now().format(TIME_FMT));
        time.setStyle("-fx-font-size: 10; -fx-text-fill: #9CA3AF;");
        VBox bubble = new VBox(3, senderLabel, msg, time);
        bubble.setAlignment(Pos.TOP_LEFT);
        HBox row = new HBox(10, avatar, bubble);
        row.setAlignment(Pos.TOP_LEFT);
        HBox.setMargin(bubble, new Insets(0, 80, 0, 0));
        return row;
    }

    /** Received private message — left-aligned amber bubble with avatar. */
    private HBox buildPrivateBubble(String from, String text) {
        Label avatar = new Label(String.valueOf(from.charAt(0)).toUpperCase());
        avatar.setMinSize(32, 32); avatar.setMaxSize(32, 32);
        avatar.setAlignment(Pos.CENTER);
        avatar.setStyle("-fx-background-color: #D97706;" +
                        "-fx-background-radius: 16; -fx-text-fill: white;" +
                        "-fx-font-size: 13; -fx-font-weight: bold;");

        Label senderLabel = new Label("🔒  " + from + "  (private)");
        senderLabel.setStyle("-fx-font-size: 10; -fx-font-weight: bold; -fx-text-fill: #D97706;");

        Label msg = new Label(text);
        msg.setWrapText(true); msg.setMaxWidth(360);
        msg.setStyle("-fx-background-color: rgba(245,158,11,0.15);" +
                     "-fx-background-radius: 4 16 16 16;" +
                     "-fx-border-color: rgba(245,158,11,0.40);" +
                     "-fx-border-radius: 4 16 16 16; -fx-border-width: 1;" +
                     "-fx-text-fill: #78350F; -fx-font-size: 13; -fx-padding: 10 14;");

        Label time = new Label(LocalTime.now().format(TIME_FMT));
        time.setStyle("-fx-font-size: 10; -fx-text-fill: #9CA3AF;");

        VBox bubble = new VBox(3, senderLabel, msg, time);
        bubble.setAlignment(Pos.TOP_LEFT);

        HBox row = new HBox(10, avatar, bubble);
        row.setAlignment(Pos.TOP_LEFT);
        HBox.setMargin(bubble, new Insets(0, 80, 0, 0));
        return row;
    }

    /** Sent private message — right-aligned amber bubble. */
    private HBox buildSentPrivateBubble(String to, String text) {
        Label msg = new Label("🔒  " + text);
        msg.setWrapText(true); msg.setMaxWidth(360);
        msg.setStyle("-fx-background-color: rgba(245,158,11,0.20);" +
                     "-fx-background-radius: 16 4 16 16;" +
                     "-fx-border-color: rgba(245,158,11,0.45);" +
                     "-fx-border-radius: 16 4 16 16; -fx-border-width: 1;" +
                     "-fx-text-fill: #78350F; -fx-font-size: 13; -fx-padding: 10 14;");
        Label time = new Label(LocalTime.now().format(TIME_FMT) + "  → " + to);
        time.setStyle("-fx-font-size: 10; -fx-text-fill: #9CA3AF;");
        VBox wrapper = new VBox(3, msg, time);
        wrapper.setAlignment(Pos.CENTER_RIGHT);
        HBox row = new HBox(wrapper);
        row.setAlignment(Pos.CENTER_RIGHT);
        HBox.setMargin(wrapper, new Insets(0, 0, 0, 80));
        return row;
    }

    private HBox buildSystemBubble(String text) {
        Label msg = new Label(text);
        msg.setStyle("-fx-text-fill: #9CA3AF; -fx-font-size: 11; -fx-font-style: italic;");
        msg.setWrapText(true); msg.setMaxWidth(500);
        HBox row = new HBox(msg);
        row.setAlignment(Pos.CENTER);
        row.setPadding(new Insets(2, 0, 2, 0));
        return row;
    }

    // ── Animation ─────────────────────────────────────────────────────────

    private void addBubble(Node bubble) {
        bubble.setOpacity(0);
        bubble.setTranslateY(8);
        messagesContainer.getChildren().add(bubble);

        FadeTransition fade = new FadeTransition(Duration.millis(220), bubble);
        fade.setFromValue(0); fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(220), bubble);
        slide.setFromY(8); slide.setToY(0);
        slide.setInterpolator(Interpolator.EASE_OUT);
        new ParallelTransition(fade, slide).play();

        Platform.runLater(() -> {
            messagesContainer.layout();
            chatScrollPane.setVvalue(1.0);
        });
    }

    // ── Utilities ─────────────────────────────────────────────────────────

    private String avatarColor(String name) {
        String[] palette = {
            "#7C3AED", "#059669", "#2563EB", "#DC2626",
            "#D97706", "#0891B2", "#7C3AED", "#DB2777"
        };
        return palette[Math.abs(name.hashCode()) % palette.length];
    }

    private void addHover(Button btn, String hoverStyle, String normalStyle) {
        btn.setOnMouseEntered(e -> btn.setStyle(hoverStyle));
        btn.setOnMouseExited(e  -> btn.setStyle(normalStyle));
    }

    private void pulse(Node node, double scale) {
        ScaleTransition st = new ScaleTransition(Duration.millis(80), node);
        st.setToX(scale); st.setToY(scale); st.play();
    }
}
