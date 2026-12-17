package connect4.server;

import connect4.common.GameBoard;
import connect4.common.Message;
import connect4.common.MessageType;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Chat lobby, matchmaking and the authoritative game rules. Clients only ask to move;
 * the server decides whether the move is legal and tells both players what happened.
 */
public class Server {
    public static final int DEFAULT_PORT = 5555;
    private static final int MAX_NAME = 20;
    private static final int MAX_CHAT = 500;

    /** Receives log lines and the current list of logged-in names (called from server threads). */
    public interface Listener {
        void log(String line);

        void usersChanged(List<String> names);
    }

    private final int requestedPort;
    private final Listener listener;
    private final Object lock = new Object();          // guards everything below
    private final Map<Integer, ClientHandler> clients = new LinkedHashMap<>();
    private final Deque<ClientHandler> queue = new ArrayDeque<>();
    private ServerSocket serverSocket;
    private volatile boolean running;
    private int nextId = 1;

    public Server(int port, Listener listener) {
        this.requestedPort = port;
        this.listener = listener;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(requestedPort);
        running = true;
        Thread acceptor = new Thread(this::acceptLoop, "connect4-accept");
        acceptor.setDaemon(true);
        acceptor.start();
        listener.log("Server is waiting for players on port " + getPort());
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    public void stop() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
        }
        List<ClientHandler> all;
        synchronized (lock) {
            all = new ArrayList<>(clients.values());
        }
        for (ClientHandler h : all) {
            h.close();
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                int id;
                synchronized (lock) {
                    id = nextId++;
                }
                ClientHandler handler = new ClientHandler(socket, id);
                handler.setDaemon(true);
                handler.start();
            } catch (IOException e) {
                if (running) {
                    listener.log("Accept failed: " + e.getMessage());
                }
            }
        }
    }

    // ------------------------------------------------------------------ one game

    private static class Game {
        final ClientHandler[] players = new ClientHandler[3];   // index = disc colour (1 or 2)
        final boolean[] wantsRematch = new boolean[3];
        GameBoard board = new GameBoard();
        int turn = 1;
        boolean over;

        int colorOf(ClientHandler h) {
            return players[1] == h ? 1 : players[2] == h ? 2 : 0;
        }

        ClientHandler opponentOf(ClientHandler h) {
            int c = colorOf(h);
            return c == 0 ? null : players[3 - c];
        }
    }

    // ------------------------------------------------------------------ message handling

    private void handle(ClientHandler h, Message m) {
        synchronized (lock) {
            if (m.type == MessageType.CHECKUSER) {
                login(h, m.text);
                return;
            }
            if (h.name == null) {
                h.send(Message.error("Pick a username first."));
                return;
            }
            switch (m.type) {
                case TEXT:
                    chat(h, m);
                    break;
                case QUEUE:
                    enqueue(h);
                    break;
                case CANCEL_QUEUE:
                    queue.remove(h);
                    break;
                case MOVE:
                    move(h, m.column);
                    break;
                case LEAVE_GAME:
                    leaveGame(h);
                    break;
                case REMATCH:
                    rematch(h);
                    break;
                default:
                    h.send(Message.error("Unexpected message: " + m.type));
            }
        }
    }

    private void login(ClientHandler h, String requested) {
        if (h.name != null) {
            return;
        }
        String name = requested == null ? "" : requested.trim();
        if (name.isEmpty()) {
            h.send(Message.checkResult(false, null, "Username cannot be empty."));
            return;
        }
        if (name.length() > MAX_NAME) {
            h.send(Message.checkResult(false, null, "Username must be " + MAX_NAME + " characters or fewer."));
            return;
        }
        for (ClientHandler other : clients.values()) {
            if (other.name != null && other.name.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) {
                h.send(Message.checkResult(false, null, "Username taken."));
                return;
            }
        }
        h.name = name;
        h.send(Message.checkResult(true, name, null));
        for (ClientHandler other : clients.values()) {
            if (other != h && other.name != null) {
                h.send(Message.userJoined(other.id, other.name));
                other.send(Message.userJoined(h.id, h.name));
            }
        }
        listener.log(name + " joined (id " + h.id + ")");
        publishUsers();
    }

    private void chat(ClientHandler h, Message m) {
        String text = m.text == null ? "" : m.text.trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.length() > MAX_CHAT) {
            text = text.substring(0, MAX_CHAT);
        }
        if (m.recipient == -1) {
            Message out = Message.chatFrom(h.id, h.name, -1, text);
            for (ClientHandler c : clients.values()) {
                if (c.name != null) {
                    c.send(out);
                }
            }
            listener.log(h.name + ": " + text);
            return;
        }
        ClientHandler target = clients.get(m.recipient);
        if (target == null || target.name == null) {
            h.send(Message.error("That user is not online."));
            return;
        }
        Message out = Message.chatFrom(h.id, h.name, target.id, text);
        target.send(out);
        if (target != h) {
            h.send(out);
        }
    }

    private void enqueue(ClientHandler h) {
        if (h.game != null) {
            h.send(Message.error("You are already in a game."));
            return;
        }
        if (queue.contains(h)) {
            return;
        }
        queue.add(h);
        listener.log(h.name + " is looking for a game");
        while (queue.size() >= 2) {
            ClientHandler a = queue.poll();
            ClientHandler b = queue.poll();
            Game g = new Game();
            g.players[1] = a;
            g.players[2] = b;
            a.game = g;
            b.game = g;
            sendGameStart(g);
            listener.log("Game started: " + a.name + " (red) vs " + b.name + " (yellow)");
        }
    }

    private void sendGameStart(Game g) {
        g.players[1].send(Message.gameStart(g.players[2].id, g.players[2].name, 1, g.turn));
        g.players[2].send(Message.gameStart(g.players[1].id, g.players[1].name, 2, g.turn));
    }

    private void move(ClientHandler h, int column) {
        Game g = h.game;
        if (g == null || g.over || g.players[1] == null || g.players[2] == null) {
            h.send(Message.error("There is no game in progress."));
            return;
        }
        int color = g.colorOf(h);
        if (color != g.turn) {
            h.send(Message.error("It is not your turn."));
            return;
        }
        if (column < 0 || column >= GameBoard.COLS) {
            h.send(Message.error("Invalid column."));
            return;
        }
        int row = g.board.drop(column, color);
        if (row < 0) {
            h.send(Message.error("That column is full."));
            return;
        }
        int[] winning = g.board.winningCells(row, column);
        boolean draw = winning == null && g.board.isFull();
        g.turn = (winning != null || draw) ? 0 : 3 - color;

        Message applied = Message.moveApplied(column, row, color, g.turn);
        g.players[1].send(applied);
        g.players[2].send(applied);

        if (winning != null || draw) {
            g.over = true;
            Message over = Message.gameOver(winning != null ? color : 0, winning, winning != null ? "connect-four" : "draw");
            g.players[1].send(over);
            g.players[2].send(over);
            listener.log(winning != null ? h.name + " won against " + g.opponentOf(h).name : "Game drawn");
        }
    }

    /** Resign, or go back to the lobby after a finished game. */
    private void leaveGame(ClientHandler h) {
        Game g = h.game;
        if (g == null) {
            return;
        }
        h.game = null;
        int color = g.colorOf(h);
        ClientHandler opponent = g.opponentOf(h);
        g.players[color] = null;
        if (opponent == null) {
            return;
        }
        if (!g.over) {
            g.over = true;
            opponent.send(Message.gameOver(3 - color, null, "forfeit"));
            listener.log(h.name + " left the game; " + opponent.name + " wins by forfeit");
        }
        opponent.send(Message.info(MessageType.OPPONENT_LEFT, h.name + " left the game."));
    }

    private void rematch(ClientHandler h) {
        Game g = h.game;
        if (g == null || !g.over) {
            h.send(Message.error("The game is not finished yet."));
            return;
        }
        ClientHandler opponent = g.opponentOf(h);
        if (opponent == null) {
            h.send(Message.info(MessageType.OPPONENT_LEFT, "Your opponent already left."));
            return;
        }
        g.wantsRematch[g.colorOf(h)] = true;
        if (!(g.wantsRematch[1] && g.wantsRematch[2])) {
            opponent.send(Message.info(MessageType.REMATCH, h.name + " wants a rematch."));
            return;
        }
        // both agreed: swap who goes first and start over
        ClientHandler first = g.players[2];
        ClientHandler second = g.players[1];
        g.players[1] = first;
        g.players[2] = second;
        g.wantsRematch[1] = false;
        g.wantsRematch[2] = false;
        g.board = new GameBoard();
        g.turn = 1;
        g.over = false;
        sendGameStart(g);
        listener.log("Rematch: " + first.name + " (red) vs " + second.name + " (yellow)");
    }

    private void disconnect(ClientHandler h) {
        synchronized (lock) {
            if (clients.remove(h.id) == null) {
                return;
            }
            queue.remove(h);
            leaveGame(h);
            if (h.name != null) {
                Message left = Message.userLeft(h.id, h.name);
                for (ClientHandler c : clients.values()) {
                    if (c.name != null) {
                        c.send(left);
                    }
                }
                listener.log(h.name + " disconnected");
                publishUsers();
            }
        }
    }

    private void publishUsers() {
        List<String> names = new ArrayList<>();
        for (ClientHandler c : clients.values()) {
            if (c.name != null) {
                names.add(c.name);
            }
        }
        listener.usersChanged(names);
    }

    // ------------------------------------------------------------------ one connection

    private class ClientHandler extends Thread {
        final Socket socket;
        final int id;
        String name;     // null until logged in (guarded by lock)
        Game game;       // guarded by lock
        private ObjectOutputStream out;
        private ObjectInputStream in;

        ClientHandler(Socket socket, int id) {
            super("connect4-client-" + id);
            this.socket = socket;
            this.id = id;
        }

        void send(Message m) {
            try {
                synchronized (this) {
                    if (out != null) {
                        out.writeObject(m);
                        out.flush();
                        out.reset();
                    }
                }
            } catch (IOException e) {
                close();
            }
        }

        void close() {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }

        @Override
        public void run() {
            try {
                out = new ObjectOutputStream(socket.getOutputStream());
                out.flush();
                in = new ObjectInputStream(socket.getInputStream());
                // Only our own message classes may be deserialized from the network.
                in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                        "connect4.common.*;java.lang.Enum;java.lang.Number;java.lang.String;maxdepth=5;maxarray=1000;!*"));
                socket.setTcpNoDelay(true);
                synchronized (lock) {
                    clients.put(id, this);
                }
                send(Message.clientId(id));
                while (true) {
                    Object o = in.readObject();
                    if (o instanceof Message) {
                        handle(this, (Message) o);
                    }
                }
            } catch (EOFException | SocketException e) {
                // normal: the client closed the window
            } catch (Exception e) {
                listener.log("Connection " + id + " closed: " + e);
            } finally {
                disconnect(this);
                close();
            }
        }
    }
}
