package client;

import com.google.gson.Gson;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.CompletionStage;
import java.util.function.Consumer;

public class WebSocketCommunicator implements WebSocket.Listener {
    private final String serverURL;
    private final Gson gson;
    private final Consumer<ServerMessage> messageHandler;
    private final StringBuilder messageBuffer = new StringBuilder();

    private WebSocket webSocket;

    public WebSocketCommunicator(int port, Consumer<ServerMessage> messageHandler) {
        this.serverURL = "ws://localhost:" + port + "/ws";
        this.gson = new Gson();
        this.messageHandler = messageHandler;
    }

    public void connect() {
        HttpClient client = HttpClient.newHttpClient();

        webSocket = client.newWebSocketBuilder()
                .buildAsync(URI.create(serverURL), this)
                .join();
    }

    public void send(UserGameCommand command) {
        String json = gson.toJson(command);
        webSocket.sendText(json, true).join();
    }

    public void close() {
        if (webSocket != null) {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "Leaving game").join();
        }
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        WebSocket.Listener.super.onOpen(webSocket);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last
    ) {
        messageBuffer.append(data);

        if (last) {
            ServerMessage message = gson.fromJson(messageBuffer.toString(), ServerMessage.class
            );

            messageBuffer.setLength(0);
            messageHandler.accept(message);
        }

        return WebSocket.Listener.super.onText(webSocket, data, last);
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        System.out.println("WebSocket error: " + error.getMessage());
    }
}
