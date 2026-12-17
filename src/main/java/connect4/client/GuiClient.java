package connect4.client;

import connect4.common.GameBoard;
import connect4.common.Message;
import connect4.common.MessageType;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;

import java.util.LinkedHashMap;
import java.util.Map;

public class GuiClient extends Application {
    private static final double CELL = 70;
    private static final Color[] DISC = {Color.WHITE, Color.CRIMSON, Color.GOLD};
    private static final String[] COLOR_NAME = {"", "red", "yellow"};

    /** An entry in the "send to" box. */
    private static class UserOption {
        final int id;
        final String name;

        UserOption(int id, String name) {
            this.id = id;
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private Stage stage;
    private Scene loginScene;
    private Scene lobbyScene;
    private Client client;
    private String pendingName;
    private int myId = -1;
    private String myName;

    // login widgets
    private TextField usernameField;
    private TextField serverField;
    private Button loginButton;
    private Label loginFeedback;

    // lobby widgets
    private final Map<Integer, String> users = new LinkedHashMap<>();
    private ComboBox<UserOption> recipientBox;
    private ListView<String> chatLog;
    private TextField chatInput;
    private Label status;
    private Button[] dropButtons;
    private Circle[][] discs;
    private Button findGameButton;
    private Button leaveButton;
    private Button playAgainButton;

    // game state
    private boolean searching;
    private boolean inGame;
    private boolean gameOver;
    private boolean opponentGone;
    private boolean rematchSent;
    private int myColor;
    private int turn;
    private String opponentName = "";

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        buildLoginScene();
        buildLobbyScene();
        stage.setOnCloseRequest(e -> {
            if (client != null) {
                client.close();
            }
            Platform.exit();
            System.exit(0);
        });
        stage.setScene(loginScene);
        stage.setTitle("Connect-4 Login");
        stage.show();
    }

    // ------------------------------------------------------------------ login

    private void buildLoginScene() {
        usernameField = new TextField();
        usernameField.setPromptText("Username");
        serverField = new TextField(System.getProperty("connect4.host", "localhost"));
        serverField.setPromptText("Server address (host or host:port)");
        loginButton = new Button("Login");
        loginFeedback = new Label();

        ImageView picture = new ImageView(new Image(getClass().getResourceAsStream("/default-profile.png")));
        picture.setFitWidth(150);
        picture.setFitHeight(150);
        picture.setPreserveRatio(true);

        loginButton.setOnAction(e -> login());
        usernameField.setOnAction(e -> login());

        VBox box = new VBox(15, picture, usernameField, serverField, loginButton, loginFeedback);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(20));
        box.setStyle("-fx-font-family: 'serif';");
        loginScene = new Scene(box, 400, 420);
    }

    private void login() {
        String name = usernameField.getText().trim();
        if (name.isEmpty()) {
            loginFeedback.setText("Username cannot be empty.");
            return;
        }
        pendingName = name;
        loginFeedback.setText("Connecting...");
        loginButton.setDisable(true);
        if (client != null) {
            // already connected: just try another name
            client.send(Message.checkUser(name));
            return;
        }
        String host = serverField.getText().trim();
        int port = Integer.getInteger("connect4.port", 5555);
        int colon = host.lastIndexOf(':');
        if (colon > 0) {
            try {
                port = Integer.parseInt(host.substring(colon + 1));
                host = host.substring(0, colon);
            } catch (NumberFormatException ignored) {
            }
        }
        if (host.isEmpty()) {
            host = "localhost";
        }
        client = new Client(host, port, m -> Platform.runLater(() -> onMessage(m)));
        client.start();
    }

    // ------------------------------------------------------------------ lobby and board

    private void buildLobbyScene() {
        chatLog = new ListView<>();
        VBox.setVgrow(chatLog, Priority.ALWAYS);
        chatInput = new TextField();
        chatInput.setPromptText("Type a message");
        HBox.setHgrow(chatInput, Priority.ALWAYS);
        recipientBox = new ComboBox<>();
        Button send = new Button("Send");
        Runnable sendChat = () -> {
            String text = chatInput.getText().trim();
            UserOption to = recipientBox.getValue();
            if (!text.isEmpty() && to != null) {
                client.send(Message.chat(to.id, text));
                chatInput.clear();
            }
        };
        send.setOnAction(e -> sendChat.run());
        chatInput.setOnAction(e -> sendChat.run());

        findGameButton = new Button("Find A Game");
        findGameButton.setOnAction(e -> {
            if (searching) {
                searching = false;
                client.send(Message.simple(MessageType.CANCEL_QUEUE));
                status.setText("Search cancelled.");
            } else {
                searching = true;
                client.send(Message.simple(MessageType.QUEUE));
                status.setText("Searching for an opponent...");
            }
            refreshControls();
        });

        VBox chatBox = new VBox(10, new Label("Lobby chat"), chatLog, new HBox(10, recipientBox, chatInput, send), findGameButton);
        chatBox.setPadding(new Insets(10));
        chatBox.setPrefWidth(340);

        status = new Label("Find a game to start playing.");
        status.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        HBox buttonRow = new HBox(5);
        buttonRow.setAlignment(Pos.CENTER);
        dropButtons = new Button[GameBoard.COLS];
        for (int c = 0; c < GameBoard.COLS; c++) {
            final int col = c;
            Button b = new Button(String.valueOf(c + 1));
            b.setPrefSize(CELL - 5, 20);
            b.setOnAction(e -> client.send(Message.move(col)));
            dropButtons[c] = b;
            buttonRow.getChildren().add(b);
        }

        GridPane grid = new GridPane();
        discs = new Circle[GameBoard.ROWS][GameBoard.COLS];
        for (int r = 0; r < GameBoard.ROWS; r++) {
            for (int c = 0; c < GameBoard.COLS; c++) {
                Rectangle cell = new Rectangle(CELL, CELL, Color.BLUE);
                Circle disc = new Circle(CELL * 0.5 - 5, Color.WHITE);
                discs[r][c] = disc;
                grid.add(new StackPane(cell, disc), c, r);
            }
        }

        leaveButton = new Button("Resign");
        leaveButton.setOnAction(e -> {
            client.send(Message.simple(MessageType.LEAVE_GAME));
            endGameLocally();
        });
        playAgainButton = new Button("Play Again");
        playAgainButton.setOnAction(e -> {
            rematchSent = true;
            client.send(Message.simple(MessageType.REMATCH));
            status.setText("Waiting for " + opponentName + " to accept a rematch...");
            refreshControls();
        });

        VBox boardBox = new VBox(10, status, buttonRow, grid, new HBox(10, playAgainButton, leaveButton));
        boardBox.setAlignment(Pos.TOP_CENTER);
        boardBox.setPadding(new Insets(10));

        HBox root = new HBox(20, chatBox, boardBox);
        root.setPadding(new Insets(10));
        root.setStyle("-fx-font-family: 'serif';");
        lobbyScene = new Scene(root, 900, 640);
        refreshControls();
    }

    private void refreshControls() {
        boolean myTurn = inGame && !gameOver && turn == myColor;
        for (Button b : dropButtons) {
            b.setDisable(!myTurn);
        }
        findGameButton.setDisable(inGame);
        findGameButton.setText(searching ? "Cancel Search" : "Find A Game");
        leaveButton.setVisible(inGame);
        leaveButton.setText(gameOver ? "Back To Lobby" : "Resign");
        playAgainButton.setVisible(inGame && gameOver);
        playAgainButton.setDisable(opponentGone || rematchSent);
    }

    private void clearBoard() {
        for (Circle[] row : discs) {
            for (Circle disc : row) {
                disc.setFill(Color.WHITE);
                disc.setStroke(null);
            }
        }
    }

    private void endGameLocally() {
        inGame = false;
        gameOver = false;
        opponentGone = false;
        rematchSent = false;
        turn = 0;
        clearBoard();
        status.setText("Find a game to start playing.");
        refreshControls();
    }

    private void showTurnStatus() {
        status.setText(turn == myColor
                ? "Your turn (" + COLOR_NAME[myColor] + ")"
                : opponentName + "'s turn (" + COLOR_NAME[3 - myColor] + ")");
    }

    // ------------------------------------------------------------------ messages from the server

    private void onMessage(Message m) {
        switch (m.type) {
            case CLIENT_ID:
                myId = m.sender;
                if (pendingName != null) {
                    client.send(Message.checkUser(pendingName));
                }
                break;
            case CHECKUSER:
                if (m.ok) {
                    myName = m.text;
                    stage.setTitle("Connect-4 - " + myName);
                    stage.setScene(lobbyScene);
                    users.put(myId, myName);
                    updateRecipients();
                } else {
                    loginFeedback.setText(m.text);
                    loginButton.setDisable(false);
                }
                break;
            case NEWUSER:
                users.put(m.sender, m.senderName);
                updateRecipients();
                chatLog.getItems().add(m.senderName + " has joined!");
                break;
            case DISCONNECT:
                users.remove(m.sender);
                updateRecipients();
                chatLog.getItems().add(m.senderName + " has disconnected!");
                break;
            case TEXT:
                showChat(m);
                break;
            case GAME_START:
                searching = false;
                inGame = true;
                gameOver = false;
                opponentGone = false;
                rematchSent = false;
                myColor = m.player;
                turn = m.turn;
                opponentName = m.text;
                clearBoard();
                showTurnStatus();
                refreshControls();
                break;
            case MOVE_APPLIED:
                discs[m.row][m.column].setFill(DISC[m.player]);
                turn = m.turn;
                if (turn != 0) {
                    showTurnStatus();
                }
                refreshControls();
                break;
            case GAME_OVER:
                gameOver = true;
                turn = 0;
                if (m.cells != null) {
                    for (int i = 0; i + 1 < m.cells.length; i += 2) {
                        discs[m.cells[i]][m.cells[i + 1]].setStroke(Color.BLACK);
                        discs[m.cells[i]][m.cells[i + 1]].setStrokeWidth(5);
                    }
                }
                if (m.winner == 0) {
                    status.setText("It's a draw!");
                } else if (m.winner == myColor) {
                    status.setText("forfeit".equals(m.text) ? opponentName + " left. You win!" : "You win!");
                } else {
                    status.setText(opponentName + " wins.");
                }
                refreshControls();
                break;
            case REMATCH:
                chatLog.getItems().add(m.text);
                if (gameOver && !rematchSent) {
                    status.setText(m.text + " Click Play Again to accept.");
                }
                break;
            case OPPONENT_LEFT:
                opponentGone = true;
                chatLog.getItems().add(m.text);
                if (gameOver) {
                    status.setText(status.getText() + "  (" + m.text + ")");
                }
                refreshControls();
                break;
            case ERROR:
                onError(m.text);
                break;
            default:
                break;
        }
    }

    private void onError(String text) {
        if (stage.getScene() == loginScene) {
            loginFeedback.setText(text);
            loginButton.setDisable(false);
            if (client != null) {
                client.close();
                client = null;
            }
        } else {
            chatLog.getItems().add("! " + text);
            if (text.startsWith("Lost connection")) {
                status.setText(text);
                searching = false;
                for (Button b : dropButtons) {
                    b.setDisable(true);
                }
                findGameButton.setDisable(true);
            }
        }
    }

    private void showChat(Message m) {
        boolean isPrivate = m.recipient != -1;
        if (!isPrivate) {
            chatLog.getItems().add(m.senderName + ": " + m.text);
        } else if (m.sender == myId) {
            chatLog.getItems().add("(private) you -> " + users.getOrDefault(m.recipient, "?") + ": " + m.text);
        } else {
            chatLog.getItems().add("(private) " + m.senderName + ": " + m.text);
        }
    }

    private void updateRecipients() {
        UserOption selected = recipientBox.getValue();
        recipientBox.getItems().clear();
        recipientBox.getItems().add(new UserOption(-1, "Everyone"));
        for (Map.Entry<Integer, String> e : users.entrySet()) {
            if (e.getKey() != myId) {
                recipientBox.getItems().add(new UserOption(e.getKey(), e.getValue()));
            }
        }
        UserOption keep = null;
        if (selected != null) {
            for (UserOption o : recipientBox.getItems()) {
                if (o.id == selected.id) {
                    keep = o;
                }
            }
        }
        recipientBox.setValue(keep != null ? keep : recipientBox.getItems().get(0));
    }
}
