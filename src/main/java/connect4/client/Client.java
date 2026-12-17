package connect4.client;

import connect4.common.Message;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.function.Consumer;

/**
 * Network side of the client. Messages from the server go to the callback (on this thread, so the
 * GUI must hop to the JavaFX thread). Connection problems arrive as ERROR messages.
 */
public class Client extends Thread {
    private final String host;
    private final int port;
    private final Consumer<Message> callback;
    private Socket socket;
    private ObjectOutputStream out;
    private volatile boolean closing;

    public Client(String host, int port, Consumer<Message> callback) {
        super("connect4-client");
        this.host = host;
        this.port = port;
        this.callback = callback;
        setDaemon(true);
    }

    @Override
    public void run() {
        ObjectInputStream in;
        try {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), 5000);
            socket.setTcpNoDelay(true);
            ObjectOutputStream stream = new ObjectOutputStream(socket.getOutputStream());
            stream.flush();
            in = new ObjectInputStream(socket.getInputStream());
            in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "connect4.common.*;java.lang.Enum;java.lang.Number;java.lang.String;maxdepth=5;maxarray=1000;!*"));
            synchronized (this) {
                out = stream;
            }
        } catch (IOException e) {
            callback.accept(Message.error("Could not connect to " + host + ":" + port + " (" + e.getMessage() + ")"));
            return;
        }

        try {
            while (true) {
                callback.accept((Message) in.readObject());
            }
        } catch (EOFException e) {
            // server closed the connection
        } catch (Exception e) {
            // socket closed or unreadable data
        }
        if (!closing) {
            callback.accept(Message.error("Lost connection to the server."));
        }
    }

    public synchronized void send(Message m) {
        if (out == null) {
            return;
        }
        try {
            out.writeObject(m);
            out.flush();
            out.reset();
        } catch (IOException e) {
            callback.accept(Message.error("Could not send to the server."));
        }
    }

    public void close() {
        closing = true;
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
    }
}
