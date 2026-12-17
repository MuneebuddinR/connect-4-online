package connect4.common;

import java.io.Serializable;

/**
 * The one object sent over the socket in both directions. Only the fields that
 * matter for a given {@link MessageType} are filled in; use the factory methods.
 */
public class Message implements Serializable {
    private static final long serialVersionUID = 1L;

    public final MessageType type;
    public int sender = -1;       // client id of whoever the message is about / from
    public int recipient = -1;    // chat target (-1 = everyone) or opponent id in GAME_START
    public String senderName;
    public String text;
    public boolean ok;            // CHECKUSER reply
    public int column = -1;
    public int row = -1;
    public int player;            // disc colour (1 or 2): yours in GAME_START, the mover's in MOVE_APPLIED
    public int turn;              // colour that moves next (0 when the game is over)
    public int winner;            // GAME_OVER: colour of the winner, 0 for a draw
    public int[] cells;           // GAME_OVER: winning cells as row,col,row,col,...

    public Message(MessageType type) {
        this.type = type;
    }

    // ---- built by clients ----

    public static Message checkUser(String name) {
        Message m = new Message(MessageType.CHECKUSER);
        m.text = name;
        return m;
    }

    public static Message chat(int recipient, String text) {
        Message m = new Message(MessageType.TEXT);
        m.recipient = recipient;
        m.text = text;
        return m;
    }

    public static Message move(int column) {
        Message m = new Message(MessageType.MOVE);
        m.column = column;
        return m;
    }

    public static Message simple(MessageType type) {
        return new Message(type);
    }

    // ---- built by the server ----

    public static Message clientId(int id) {
        Message m = new Message(MessageType.CLIENT_ID);
        m.sender = id;
        return m;
    }

    public static Message checkResult(boolean ok, String name, String reason) {
        Message m = new Message(MessageType.CHECKUSER);
        m.ok = ok;
        m.text = ok ? name : reason;
        return m;
    }

    public static Message userJoined(int id, String name) {
        Message m = new Message(MessageType.NEWUSER);
        m.sender = id;
        m.senderName = name;
        return m;
    }

    public static Message userLeft(int id, String name) {
        Message m = new Message(MessageType.DISCONNECT);
        m.sender = id;
        m.senderName = name;
        return m;
    }

    public static Message chatFrom(int sender, String senderName, int recipient, String text) {
        Message m = new Message(MessageType.TEXT);
        m.sender = sender;
        m.senderName = senderName;
        m.recipient = recipient;
        m.text = text;
        return m;
    }

    public static Message gameStart(int opponentId, String opponentName, int yourColor, int turn) {
        Message m = new Message(MessageType.GAME_START);
        m.recipient = opponentId;
        m.text = opponentName;
        m.player = yourColor;
        m.turn = turn;
        return m;
    }

    public static Message moveApplied(int column, int row, int player, int nextTurn) {
        Message m = new Message(MessageType.MOVE_APPLIED);
        m.column = column;
        m.row = row;
        m.player = player;
        m.turn = nextTurn;
        return m;
    }

    public static Message gameOver(int winner, int[] cells, String reason) {
        Message m = new Message(MessageType.GAME_OVER);
        m.winner = winner;
        m.cells = cells;
        m.text = reason;
        return m;
    }

    public static Message error(String text) {
        Message m = new Message(MessageType.ERROR);
        m.text = text;
        return m;
    }

    public static Message info(MessageType type, String text) {
        Message m = new Message(type);
        m.text = text;
        return m;
    }
}
