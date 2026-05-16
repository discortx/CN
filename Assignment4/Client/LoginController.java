import javafx.animation.*;
import javafx.concurrent.Task;
import javafx.fxml.*;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

public class LoginController {

    // ── Shared ────────────────────────────────────────────────────────────
    @FXML private VBox  loginCard;
    @FXML private Button loginTabBtn;
    @FXML private Button registerTabBtn;
    @FXML private TextField hostField;       // hidden, value always "localhost"

    // ── Login form ────────────────────────────────────────────────────────
    @FXML private VBox          loginForm;
    @FXML private TextField     usernameField;
    @FXML private PasswordField passwordField;
    @FXML private Button        connectButton;
    @FXML private Label         statusLabel;

    // ── Register form ─────────────────────────────────────────────────────
    @FXML private VBox          registerForm;
    @FXML private TextField     regUsernameField;
    @FXML private PasswordField regPasswordField;
    @FXML private PasswordField regConfirmField;
    @FXML private Button        registerButton;
    @FXML private Label         regStatusLabel;

    private Stage primaryStage;

    public void setPrimaryStage(Stage stage) { this.primaryStage = stage; }

    // ── Init ──────────────────────────────────────────────────────────────

    @FXML
    private void initialize() {
        // Entrance animation
        loginCard.setOpacity(0);
        loginCard.setTranslateY(28);
        FadeTransition fade = new FadeTransition(Duration.millis(500), loginCard);
        fade.setFromValue(0); fade.setToValue(1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(500), loginCard);
        slide.setFromY(28); slide.setToY(0);
        slide.setInterpolator(Interpolator.SPLINE(0.25, 0.1, 0.25, 1));
        new ParallelTransition(fade, slide).play();

        // Button effects
        styleActionButton(connectButton, "purple");
        styleActionButton(registerButton, "green");

        connectButton.setOnMousePressed(e  -> pulse(connectButton, 0.96));
        connectButton.setOnMouseReleased(e -> pulse(connectButton, 1.0));
        registerButton.setOnMousePressed(e  -> pulse(registerButton, 0.96));
        registerButton.setOnMouseReleased(e -> pulse(registerButton, 1.0));

        // Enter key shortcuts
        passwordField.setOnAction(e  -> onConnect());
        regConfirmField.setOnAction(e -> onRegister());
    }

    // ── Tab switching ─────────────────────────────────────────────────────

    @FXML
    private void switchToLogin() {
        loginForm.setVisible(true);
        loginForm.setManaged(true);
        registerForm.setVisible(false);
        registerForm.setManaged(false);
        clearStatus();

        loginTabBtn.setStyle(tabActiveStyle());
        registerTabBtn.setStyle(tabInactiveStyle());

        primaryStage.sizeToScene();
    }

    @FXML
    private void switchToRegister() {
        registerForm.setVisible(true);
        registerForm.setManaged(true);
        loginForm.setVisible(false);
        loginForm.setManaged(false);
        clearStatus();

        registerTabBtn.setStyle(tabActiveStyle());
        loginTabBtn.setStyle(tabInactiveStyle());

        primaryStage.sizeToScene();
    }

    // ── Login ─────────────────────────────────────────────────────────────

    @FXML
    private void onConnect() {
        String username = usernameField.getText().trim();
        String password = passwordField.getText();
        if (username.isEmpty()) { showStatus(statusLabel, "Enter username.", true); return; }
        if (password.isEmpty()) { showStatus(statusLabel, "Enter password.", true); return; }

        showStatus(statusLabel, "Connecting…", false);
        connectButton.setDisable(true);

        ChatClient client = new ChatClient();
        runTask(
            () -> client.connect("localhost", 9090, username, password),
            error -> {
                if (error == null) {
                    openChatWindow(client, username);
                } else {
                    shakeCard();
                    showStatus(statusLabel, error, true);
                    connectButton.setDisable(false);
                }
            },
            ex -> {
                shakeCard();
                showStatus(statusLabel, "Connection error: " + ex.getMessage(), true);
                connectButton.setDisable(false);
            }
        );
    }

    // ── Register ──────────────────────────────────────────────────────────

    @FXML
    private void onRegister() {
        String username = regUsernameField.getText().trim();
        String password = regPasswordField.getText();
        String confirm  = regConfirmField.getText();

        if (username.isEmpty())           { showStatus(regStatusLabel, "Enter a username.", true);         return; }
        if (username.length() < 2)        { showStatus(regStatusLabel, "Username must be 2+ characters.", true); return; }
        if (username.contains(" "))       { showStatus(regStatusLabel, "Username cannot contain spaces.", true);  return; }
        if (password.isEmpty())           { showStatus(regStatusLabel, "Enter a password.", true);         return; }
        if (password.length() < 3)        { showStatus(regStatusLabel, "Password must be 3+ characters.", true);  return; }
        if (!password.equals(confirm))    { showStatus(regStatusLabel, "Passwords do not match.", true);   return; }

        showStatus(regStatusLabel, "Creating account…", false);
        registerButton.setDisable(true);

        ChatClient client = new ChatClient();
        runTask(
            () -> client.register("localhost", 9090, username, password),
            error -> {
                if (error == null) {
                    openChatWindow(client, username);
                } else {
                    shakeCard();
                    // Strip server token prefix for a cleaner message
                    String msg = error.replaceFirst("^REGISTER_FAIL_\\w+ ?", "");
                    showStatus(regStatusLabel, msg.isEmpty() ? error : msg, true);
                    registerButton.setDisable(false);
                }
            },
            ex -> {
                shakeCard();
                showStatus(regStatusLabel, "Connection error: " + ex.getMessage(), true);
                registerButton.setDisable(false);
            }
        );
    }

    // ── Open chat window ──────────────────────────────────────────────────

    private void openChatWindow(ChatClient client, String username) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("chat.fxml"));
            Parent root = loader.load();
            ChatController ctrl = loader.getController();
            ctrl.init(client, username, primaryStage);

            FadeTransition fadeOut = new FadeTransition(Duration.millis(250), loginCard);
            fadeOut.setFromValue(1); fadeOut.setToValue(0);
            fadeOut.setOnFinished(ev -> {
                primaryStage.setTitle("Chat — " + username);
                primaryStage.setScene(new Scene(root, 900, 640));
                primaryStage.setResizable(true);
                root.setOpacity(0);
                FadeTransition fadeIn = new FadeTransition(Duration.millis(300), root);
                fadeIn.setFromValue(0); fadeIn.setToValue(1); fadeIn.play();
            });
            fadeOut.play();

        } catch (Exception ex) {
            showStatus(statusLabel, "UI error: " + ex.getMessage(), true);
            connectButton.setDisable(false);
            registerButton.setDisable(false);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private void runTask(java.util.concurrent.Callable<String> work,
                         java.util.function.Consumer<String> onSuccess,
                         java.util.function.Consumer<Throwable> onError) {
        Task<String> task = new Task<>() {
            @Override protected String call() throws Exception { return work.call(); }
        };
        task.setOnSucceeded(e -> onSuccess.accept(task.getValue()));
        task.setOnFailed(e    -> onError.accept(task.getException()));
        Thread t = new Thread(task);
        t.setDaemon(true);
        t.start();
    }

    private void shakeCard() {
        TranslateTransition shake = new TranslateTransition(Duration.millis(55), loginCard);
        shake.setByX(9); shake.setCycleCount(6); shake.setAutoReverse(true);
        shake.setOnFinished(e -> loginCard.setTranslateX(0));
        shake.play();
    }

    private void pulse(javafx.scene.Node node, double scale) {
        ScaleTransition st = new ScaleTransition(Duration.millis(80), node);
        st.setToX(scale); st.setToY(scale); st.play();
    }

    private void showStatus(Label label, String msg, boolean isError) {
        label.setText(msg);
        label.setStyle(isError
                ? "-fx-font-size: 12; -fx-text-fill: #FF6B6B; -fx-text-alignment: center;"
                : "-fx-font-size: 12; -fx-text-fill: #7C3AED; -fx-text-alignment: center;");
        FadeTransition ft = new FadeTransition(Duration.millis(180), label);
        ft.setFromValue(0); ft.setToValue(1); ft.play();
    }

    private void clearStatus() {
        statusLabel.setText("");
        regStatusLabel.setText("");
    }

    private void styleActionButton(Button btn, String color) {
        String normal, hover;
        if (color.equals("purple")) {
            normal = "-fx-background-color: linear-gradient(to right,#7C3AED,#4F46E5);" +
                     "-fx-background-radius:10;-fx-text-fill:white;-fx-font-size:14;" +
                     "-fx-font-weight:bold;-fx-pref-height:46;-fx-cursor:hand;" +
                     "-fx-effect:dropshadow(gaussian,rgba(124,58,237,0.45),14,0,0,5);";
            hover  = "-fx-background-color: linear-gradient(to right,#8B4CF7,#5B51F0);" +
                     "-fx-background-radius:10;-fx-text-fill:white;-fx-font-size:14;" +
                     "-fx-font-weight:bold;-fx-pref-height:46;-fx-cursor:hand;" +
                     "-fx-effect:dropshadow(gaussian,rgba(124,58,237,0.65),18,0,0,7);";
        } else {
            normal = "-fx-background-color: linear-gradient(to right,#059669,#0D9488);" +
                     "-fx-background-radius:10;-fx-text-fill:white;-fx-font-size:14;" +
                     "-fx-font-weight:bold;-fx-pref-height:46;-fx-cursor:hand;" +
                     "-fx-effect:dropshadow(gaussian,rgba(5,150,105,0.45),14,0,0,5);";
            hover  = "-fx-background-color: linear-gradient(to right,#10B981,#14B8A6);" +
                     "-fx-background-radius:10;-fx-text-fill:white;-fx-font-size:14;" +
                     "-fx-font-weight:bold;-fx-pref-height:46;-fx-cursor:hand;" +
                     "-fx-effect:dropshadow(gaussian,rgba(5,150,105,0.65),18,0,0,7);";
        }
        btn.setOnMouseEntered(e -> btn.setStyle(hover));
        btn.setOnMouseExited(e  -> btn.setStyle(normal));
    }

    private String tabActiveStyle() {
        return "-fx-background-color:#7C3AED;-fx-background-radius:8;" +
               "-fx-text-fill:white;-fx-font-size:13;-fx-font-weight:bold;" +
               "-fx-pref-height:34;-fx-cursor:hand;";
    }

    private String tabInactiveStyle() {
        return "-fx-background-color:transparent;-fx-background-radius:8;" +
               "-fx-text-fill:#6B7280;-fx-font-size:13;-fx-font-weight:bold;" +
               "-fx-pref-height:34;-fx-cursor:hand;";
    }
}
