package connect4.common;

public enum MessageType {
    // connection and lobby
    CLIENT_ID,      // server -> client: your id
    CHECKUSER,      // client -> server: pick a username; server -> client: accepted or not
    NEWUSER,        // server -> clients: someone logged in
    DISCONNECT,     // server -> clients: someone left
    TEXT,           // chat, to everyone (recipient -1) or one user

    // matchmaking
    QUEUE,          // client -> server: look for a game
    CANCEL_QUEUE,   // client -> server: stop looking

    // game
    GAME_START,     // server -> client: a game begins
    MOVE,           // client -> server: drop a disc in a column
    MOVE_APPLIED,   // server -> clients: a disc landed
    GAME_OVER,      // server -> clients: win, draw or forfeit
    LEAVE_GAME,     // client -> server: resign or go back to the lobby
    REMATCH,        // client -> server: play again; server -> client: opponent wants to
    OPPONENT_LEFT,  // server -> client: opponent is gone, no rematch possible

    ERROR           // server -> client: something was refused (also used locally for connection problems)
}
