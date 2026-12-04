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

    private final Map<WsContext, Integer> connections = new ConcurrentHashMap<>();

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
    }

    public void onMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command = gson.fromJson(ctx.message(), UserGameCommand.class);

            if (command == null) {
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

        if (auth == null) {
            sendError(ctx, "Game does not exist");
            return;
        }

        connections.put(ctx, command.getGameID());

        ServerMessage message = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, game.game());

        ctx.send(gson.toJson((message)));
    }

    private void sendError(WsContext ctx, String errorMessage) {
        ServerMessage message = new ServerMessage(ServerMessage.ServerMessageType.ERROR, errorMessage);
        ctx.send(gson.toJson(message));
    }

    public void onClose(WsContext ctx) {
        connections.remove(ctx);
    }

}