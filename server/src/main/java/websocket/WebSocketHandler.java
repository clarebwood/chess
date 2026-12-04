package websocket;

import com.google.gson.Gson;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.WsContext;
import io.javalin.websocket.WsMessageContext;
import model.AuthData;
import model.GameData;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class WebSocketHandler {

    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final Gson gson = new Gson();

    private record ConnectionInfo (int gameID, String username, String role) {}

    private final Map<WsContext, ConnectionInfo> connections = new ConcurrentHashMap<>();

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
    }

    public void onMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);

            if (command == null || command.getCommandType() == null) {
                sendError(ctx, "Invalid command");
                return;
            }

            switch (command.getCommandType()) {
                case CONNECT -> connect(ctx, command);
            }
        } catch (Exception e) {
            sendError(ctx, e.getMessage());
        }
    }

    private void connect(WsContext ctx, UserGameCommand command) throws DataAccessException {
        AuthData auth = authDAO.getAuth(command.getAuthToken());

        if (auth == null) {
            sendError(ctx, "Invalid auth token");
            return;
        }

        GameData game = gameDAO.getGame(command.getGameID());

        if (game == null) {
            sendError(ctx, "Game does not exist");
            return;
        }

        String username = auth.username();
        String role;

        if (username.equals(game.whiteUsername())) {
            role = "WHITE";
        } else if (username.equals(game.blackUsername())) {
            role = "BLACK";
        } else {
            role = "OBSERVER";
        }

        connections.put(ctx, new ConnectionInfo(command.getGameID(), username, role));

        ServerMessage loadMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, game.game());

        ctx.send(gson.toJson((loadMessage)));

        notifyOtherConnections(ctx, command.getGameID(), username);
    }

    private void notifyOtherConnections(WsContext newConnection, int gameID, String username) {
        ServerMessage notification = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, null,
                username + "joined the game");
        String json = gson.toJson(notification);

        for (Map.Entry<WsContext, ConnectionInfo> entry : connections.entrySet()) {
            WsContext existingConnection = entry.getKey();
            ConnectionInfo info = entry.getValue();

            if (info.gameID() == gameID && !existingConnection.equals(newConnection)) {
                existingConnection.send(json);
            }
        }
    }

    private void sendError(WsContext ctx, String errorMessage) {
        ServerMessage message = new ServerMessage(ServerMessage.ServerMessageType.ERROR, errorMessage);
        ctx.send(gson.toJson(message));
    }

    public void onClose(WsContext ctx) {
        connections.remove(ctx);
    }

}