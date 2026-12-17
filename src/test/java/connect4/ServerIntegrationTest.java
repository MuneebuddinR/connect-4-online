package connect4;

import connect4.client.Client;
import connect4.common.Message;
import connect4.common.MessageType;
import connect4.server.Server;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Real sockets, real server, real Client class: only the JavaFX windows are left out. */
class ServerIntegrationTest {

    private Server server;
    private final List<Client> opened = new ArrayList<>();

    @BeforeEach
    void startServer() throws Exception {
        server = new Server(0, new Server.Listener() {
            @Override
            public void log(String line) {
            }

            @Override
            public void usersChanged(List<String> names) {
            }
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        for (Client c : opened) {
            c.close();
        }
        server.stop();
    }

    /** A connected client with a queue of everything the server sends it. */
    private class Player {
        final Client client;
        final BlockingQueue<Message> inbox = new LinkedBlockingQueue<>();
        int id;
        int color;

        Player(String name) throws Exception {
            client = new Client("127.0.0.1", server.getPort(), inbox::add);
            opened.add(client);
            client.start();
            id = next(MessageType.CLIENT_ID).sender;
            if (name != null) {
                client.send(Message.checkUser(name));
            }
        }

        /** Skips messages until one of the wanted type arrives. */
        Message next(MessageType type) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (true) {
                long left = deadline - System.nanoTime();
                Message m = left <= 0 ? null : inbox.poll(left, TimeUnit.NANOSECONDS);
                assertNotNull(m, "timed out waiting for " + type);
                if (m.type == type) {
                    return m;
                }
            }
        }

        void send(Message m) {
            client.send(m);
        }
    }

    private Player login(String name) throws Exception {
        Player p = new Player(name);
        Message reply = p.next(MessageType.CHECKUSER);
        assertTrue(reply.ok, "login failed: " + reply.text);
        return p;
    }

    /** Two logged-in players matched into a game; returns {redPlayer, yellowPlayer}. */
    private Player[] startGame() throws Exception {
        Player a = login("alice");
        Player b = login("bob");
        a.send(Message.simple(MessageType.QUEUE));
        b.send(Message.simple(MessageType.QUEUE));
        Message sa = a.next(MessageType.GAME_START);
        Message sb = b.next(MessageType.GAME_START);
        a.color = sa.player;
        b.color = sb.player;
        assertEquals(3, a.color + b.color);
        assertEquals(1, sa.turn);
        assertEquals("bob", sa.text);
        assertEquals("alice", sb.text);
        return a.color == 1 ? new Player[]{a, b} : new Player[]{b, a};
    }

    /** Plays a move and consumes the MOVE_APPLIED that both players receive. */
    private Message play(Player mover, Player other, int column) throws Exception {
        mover.send(Message.move(column));
        Message m = mover.next(MessageType.MOVE_APPLIED);
        other.next(MessageType.MOVE_APPLIED);
        return m;
    }

    @Test
    void usernamesAreUniqueIgnoringCase() throws Exception {
        login("Sam");
        Player second = new Player("sam");
        Message reply = second.next(MessageType.CHECKUSER);
        assertFalse(reply.ok);
        second.send(Message.checkUser("Sam2"));
        assertTrue(second.next(MessageType.CHECKUSER).ok);
    }

    @Test
    void emptyUsernameIsRefused() throws Exception {
        Player p = new Player("   ");
        assertFalse(p.next(MessageType.CHECKUSER).ok);
    }

    @Test
    void usernameCanBeReusedAfterDisconnect() throws Exception {
        Player first = login("temp");
        Player watcher = login("watcher");
        first.client.close();
        assertEquals("temp", watcher.next(MessageType.DISCONNECT).senderName);
        Player again = new Player("temp");
        assertTrue(again.next(MessageType.CHECKUSER).ok);
    }

    @Test
    void newcomerSeesWhoIsAlreadyOnline() throws Exception {
        Player a = login("first");
        Player b = login("second");
        assertEquals("second", a.next(MessageType.NEWUSER).senderName);
        assertEquals("first", b.next(MessageType.NEWUSER).senderName);
    }

    @Test
    void publicAndPrivateChat() throws Exception {
        Player a = login("a1");
        Player b = login("b1");
        Player c = login("c1");

        a.send(Message.chat(-1, "hello all"));
        for (Player p : new Player[]{a, b, c}) {
            Message m = p.next(MessageType.TEXT);
            assertEquals("hello all", m.text);
            assertEquals("a1", m.senderName);
            assertEquals(-1, m.recipient);
        }

        a.send(Message.chat(b.id, "psst"));
        assertEquals("psst", b.next(MessageType.TEXT).text);
        assertEquals("psst", a.next(MessageType.TEXT).text);   // echo to the sender
        c.send(Message.chat(-1, "marker"));
        assertEquals("marker", c.next(MessageType.TEXT).text); // c's first text is the marker, not the whisper
    }

    @Test
    void cannotChatBeforeLoggingIn() throws Exception {
        Player p = new Player(null);
        p.send(Message.chat(-1, "hi"));
        assertEquals("Pick a username first.", p.next(MessageType.ERROR).text);
    }

    @Test
    void playersAreMatchedAndRedMovesFirst() throws Exception {
        Player[] g = startGame();
        assertEquals(1, g[0].color);
        assertEquals(2, g[1].color);
    }

    @Test
    void outOfTurnMoveIsRefusedAndTurnsAlternate() throws Exception {
        Player[] g = startGame();
        Player red = g[0], yellow = g[1];

        yellow.send(Message.move(0));
        assertEquals("It is not your turn.", yellow.next(MessageType.ERROR).text);

        red.send(Message.move(3));
        Message m = red.next(MessageType.MOVE_APPLIED);
        assertEquals(3, m.column);
        assertEquals(5, m.row);
        assertEquals(1, m.player);
        assertEquals(2, m.turn);
        assertEquals(5, yellow.next(MessageType.MOVE_APPLIED).row);

        red.send(Message.move(3));
        assertEquals("It is not your turn.", red.next(MessageType.ERROR).text);
        yellow.send(Message.move(3));
        assertEquals(4, red.next(MessageType.MOVE_APPLIED).row);
    }

    @Test
    void fullColumnAndBadColumnAreRefused() throws Exception {
        Player[] g = startGame();
        Player red = g[0], yellow = g[1];
        for (int i = 0; i < 6; i++) {
            Player mover = i % 2 == 0 ? red : yellow;
            mover.send(Message.move(0));
            mover.next(MessageType.MOVE_APPLIED);
        }
        red.send(Message.move(0));
        assertEquals("That column is full.", red.next(MessageType.ERROR).text);
        red.send(Message.move(99));
        assertEquals("Invalid column.", red.next(MessageType.ERROR).text);
    }

    @Test
    void playingToAWinEndsTheGame() throws Exception {
        Player[] g = startGame();
        Player red = g[0], yellow = g[1];
        // red: columns 0,1,2,3 on the bottom row; yellow stacks on top of red's discs
        for (int c = 0; c < 3; c++) {
            play(red, yellow, c);
            play(yellow, red, c);
        }
        Message last = play(red, yellow, 3);
        assertEquals(0, last.turn);
        Message over = red.next(MessageType.GAME_OVER);
        assertEquals(1, over.winner);
        assertEquals("connect-four", over.text);
        assertEquals(8, over.cells.length);
        assertEquals(1, yellow.next(MessageType.GAME_OVER).winner);

        red.send(Message.move(4));
        assertEquals("There is no game in progress.", red.next(MessageType.ERROR).text);
    }

    @Test
    void leavingMidGameIsAForfeit() throws Exception {
        Player[] g = startGame();
        g[0].send(Message.simple(MessageType.LEAVE_GAME));
        Message over = g[1].next(MessageType.GAME_OVER);
        assertEquals(2, over.winner);
        assertEquals("forfeit", over.text);
        g[1].next(MessageType.OPPONENT_LEFT);
    }

    @Test
    void closingTheWindowMidGameIsAForfeit() throws Exception {
        Player[] g = startGame();
        g[1].client.close();
        Message over = g[0].next(MessageType.GAME_OVER);
        assertEquals(1, over.winner);
        assertEquals("forfeit", over.text);
    }

    @Test
    void rematchSwapsWhoGoesFirst() throws Exception {
        Player[] g = startGame();
        Player red = g[0], yellow = g[1];
        for (int c = 0; c < 3; c++) {
            play(red, yellow, c);
            play(yellow, red, c);
        }
        play(red, yellow, 3);
        red.next(MessageType.GAME_OVER);
        yellow.next(MessageType.GAME_OVER);

        red.send(Message.simple(MessageType.REMATCH));
        yellow.next(MessageType.REMATCH);                       // told that red wants one
        yellow.send(Message.simple(MessageType.REMATCH));
        Message again = yellow.next(MessageType.GAME_START);    // both agreed
        assertEquals(1, again.player);                          // yellow now plays red and goes first
        assertEquals(2, red.next(MessageType.GAME_START).player);

        // fresh board: the bottom row is empty again
        yellow.send(Message.move(0));
        assertEquals(5, yellow.next(MessageType.MOVE_APPLIED).row);
    }

    @Test
    void rematchIsRefusedWhileGameIsStillRunning() throws Exception {
        Player[] g = startGame();
        g[0].send(Message.simple(MessageType.REMATCH));
        assertEquals("The game is not finished yet.", g[0].next(MessageType.ERROR).text);
    }

    @Test
    void leftOverPlayerCannotRematch() throws Exception {
        Player[] g = startGame();
        Player red = g[0], yellow = g[1];
        for (int c = 0; c < 3; c++) {
            play(red, yellow, c);
            play(yellow, red, c);
        }
        play(red, yellow, 3);
        red.next(MessageType.GAME_OVER);
        yellow.next(MessageType.GAME_OVER);

        yellow.send(Message.simple(MessageType.LEAVE_GAME));
        red.next(MessageType.OPPONENT_LEFT);
        red.send(Message.simple(MessageType.REMATCH));
        red.next(MessageType.OPPONENT_LEFT);
    }

    @Test
    void cancelledSearchIsNotMatched() throws Exception {
        Player a = login("lonely");
        a.send(Message.simple(MessageType.QUEUE));
        a.send(Message.simple(MessageType.CANCEL_QUEUE));
        Player b = login("other");
        b.send(Message.simple(MessageType.QUEUE));
        a.send(Message.chat(-1, "ping"));
        // a gets the ping back but never a GAME_START before it
        while (true) {
            Message m = a.inbox.poll(5, TimeUnit.SECONDS);
            assertNotNull(m);
            assertNotEquals(MessageType.GAME_START, m.type);
            if (m.type == MessageType.TEXT) {
                break;
            }
        }
    }

    @Test
    void cannotQueueWhileInAGame() throws Exception {
        Player[] g = startGame();
        g[0].send(Message.simple(MessageType.QUEUE));
        assertEquals("You are already in a game.", g[0].next(MessageType.ERROR).text);
    }

    @Test
    void connectionFailureIsReportedNotSwallowed() throws Exception {
        BlockingQueue<Message> inbox = new LinkedBlockingQueue<>();
        Client c = new Client("127.0.0.1", 1, inbox::add);   // nothing listens on port 1
        c.start();
        Message m = inbox.poll(10, TimeUnit.SECONDS);
        assertNotNull(m);
        assertEquals(MessageType.ERROR, m.type);
        assertTrue(m.text.startsWith("Could not connect"));
    }
}
