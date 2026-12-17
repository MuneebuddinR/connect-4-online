package connect4.server;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.List;

/** Window that runs the server and shows who is online and what is happening. */
public class GuiServer extends Application {
    private Server server;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        ListView<String> users = new ListView<>();
        ListView<String> log = new ListView<>();
        HBox.setHgrow(log, Priority.ALWAYS);

        int port = Integer.getInteger("connect4.port", Server.DEFAULT_PORT);
        server = new Server(port, new Server.Listener() {
            @Override
            public void log(String line) {
                Platform.runLater(() -> {
                    log.getItems().add(line);
                    log.scrollTo(log.getItems().size() - 1);
                });
            }

            @Override
            public void usersChanged(List<String> names) {
                Platform.runLater(() -> users.getItems().setAll(names));
            }
        });
        try {
            server.start();
        } catch (IOException e) {
            log.getItems().add("Server did not launch: " + e.getMessage());
        }

        VBox usersBox = new VBox(5, new Label("Online"), users);
        VBox logBox = new VBox(5, new Label("Activity"), log);
        HBox.setHgrow(logBox, Priority.ALWAYS);
        HBox root = new HBox(10, usersBox, logBox);
        root.setPadding(new Insets(15));
        root.setStyle("-fx-font-family: 'serif';");

        stage.setOnCloseRequest(e -> {
            server.stop();
            Platform.exit();
            System.exit(0);
        });
        stage.setScene(new Scene(root, 600, 400));
        stage.setTitle("Connect 4 Server (port " + port + ")");
        stage.show();
    }
}
