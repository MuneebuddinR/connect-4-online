# Connect 4 Online

A two-player, networked Connect 4 game in Java and JavaFX, with a lobby chat and automatic matchmaking. Started as a CS342 (Software Design) course project and completed afterwards.

## Features

- Login with a unique username (case-insensitive), with the server address configurable
- Lobby chat: message everyone or send a private message to one player
- Matchmaking: click **Find A Game** and you are paired with the next player searching (cancel any time)
- Full game: the server validates every move (turn order, full columns), detects four in a row in any direction and draws, and highlights the winning discs
- Resign, return to the lobby, or **Play Again** (a rematch swaps who goes first)
- Closing the window mid-game counts as a forfeit; the opponent is told and wins

## How it works

Each player runs the client. One machine runs the server, which keeps the lobby, queue and game state and is the only place the rules are applied. Clients send small serialized `Message` objects over a TCP socket (port 5555) and draw what the server tells them. The server only accepts its own message classes, so arbitrary objects sent to the port are rejected.

```
src/main/java/connect4/
  common/   Message, MessageType, GameBoard (the rules, no networking)
  server/   Server (lobby, matchmaking, games) and GuiServer (activity window)
  client/   Client (socket) and GuiClient (login, chat and board)
```

## Run it

Requires JDK 17+ and Maven.

```bash
# 1. start the server (one machine)
mvn javafx:run@server

# 2. start a client (once per player)
mvn javafx:run@client
```

Open two clients, log in with different names, and click **Find A Game** in both. To play across machines, run the server on one computer and enter its address (for example `192.168.1.20`) in the client's login screen. The server listens on port 5555 (make sure your firewall allows it).

## Tests

```bash
mvn test
```

26 tests: the board rules (horizontal, vertical, both diagonals, full column, draw) and the server over real sockets (unique names, chat, matchmaking, turn order, wins, forfeits, rematches and refused moves).

## History

The original team version, which had the login screen, chat and matchmaking but a board that was only drawn, is in the course repository `New-Connect-4` (with a contribution from Sahil-380). This version adds the game itself, the server-side rules, rematches and tests, and tidies the project into one Maven module.
