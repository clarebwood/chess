package websocket;

import chess.ChessGame;
import chess.ChessPosition;
import chess.InvalidMoveException;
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
                case MAKE_MOVE -> makeMove(ctx, command);
                case RESIGN -> resign(ctx, command);
                case LEAVE -> leave(ctx, command);
            }
        } catch (Exception e) {
            sendError(ctx, e.getMessage());
        }
    }

    private void connect(WsContext ctx, UserGameCommand command) throws DataAccessException {
        if (command.getGameID() == null) {
            sendError(ctx, "Invalid gameID");
            return;
        }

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

        ctx.send(gson.toJson(loadMessage));

        String notification;

        if (role.equals("WHITE") || role.equals("BLACK")) {
            notification = username + " joined the game as " + role;
        } else {
            notification = username + " joined as an observer";
        }

        notifyOtherConnections(ctx, command.getGameID(), notification);
    }

    private void makeMove(WsContext ctx, UserGameCommand command) throws DataAccessException {
        if (command.getGameID() == null || command.getMove() == null) {
            sendError(ctx, "Invalid move command");
            return;
        }

        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            sendError(ctx, "Invalid auth token");
            return;
        }

        ConnectionInfo info = connections.get(ctx);
        if (info == null || info.gameID() !=command.getGameID()) {
            sendError(ctx, "Not connected to this game");
            return;
        }

        if (!info.username().equals(auth.username())) {
            sendError(ctx, "Invalid connection");
            return;
        }

        if (info.role().equals("OBSERVER")) {
            sendError(ctx, "Observers cannot make moves");
            return;
        }

        GameData game = gameDAO.getGame(command.getGameID());
        if (game == null) {
            sendError(ctx, "Game does not exist");
            return;
        }

        if (game.game().isGameOver()) {
            sendError(ctx, "Game is already over");
            return;
        }

        ChessGame.TeamColor currentTurn = game.game().getTeamTurn();
        if (info.role().equals("WHITE") && currentTurn != ChessGame.TeamColor.WHITE) {
            sendError(ctx, "Not your turn");
            return;
        }
        if (info.role().equals("BLACK") && currentTurn != ChessGame.TeamColor.BLACK) {
            sendError(ctx, "Not your turn");
            return;
        }

        try {
            game.game().makeMove(command.getMove());

            gameDAO.updateGame(game);
        } catch (InvalidMoveException e) {
            sendError(ctx, "Invalid move");
            return;
        }

        ChessGame.TeamColor nextTurn = game.game().getTeamTurn();
        String specialNotification = null;

        if (game.game().isInCheckmate(nextTurn)) {
            String losingPlayer = nextTurn == ChessGame.TeamColor.WHITE
                    ? game.whiteUsername() : game.blackUsername();

            specialNotification = losingPlayer + " is in checkmate";
            game.game().endGame();
        } else if (game.game().isInStalemate(nextTurn)) {
            specialNotification = "The game is in a stalemate";
            game.game().endGame();
        } else if (game.game().isInCheck(nextTurn)) {
            String checkedPlayer = nextTurn == ChessGame.TeamColor.WHITE
                    ? game.whiteUsername() : game.blackUsername();

            specialNotification = checkedPlayer + " is in check";
        }

        gameDAO.updateGame(game);

        ServerMessage loadMessage = new ServerMessage(ServerMessage.ServerMessageType.LOAD_GAME, game.game());

        String loadJson = gson.toJson(loadMessage);

        String moveDescription = positionToString(command.getMove().getStartPosition())
                + " to "
                + positionToString(command.getMove().getEndPosition());

        ServerMessage moveNotification = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, null,
                info.username() + " moved " + moveDescription);

        String moveNotificationJson = gson.toJson(moveNotification);

        String specialNotificationJson = null;

        if (specialNotification != null) {
            ServerMessage specialMessage = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, null, specialNotification);

            specialNotificationJson = gson.toJson(specialMessage);
        }

        for (Map.Entry<WsContext, ConnectionInfo> entry : connections.entrySet()) {
            WsContext otherConnection = entry.getKey();
            ConnectionInfo otherInfo = entry.getValue();

            if (otherInfo.gameID() == command.getGameID()) {
                otherConnection.send(loadJson);

                if (!otherConnection.equals(ctx)) {
                    otherConnection.send(moveNotificationJson);
                }

                if (specialNotificationJson != null) {
                    otherConnection.send(specialNotificationJson);
                }
            }
        }
    }

   private void resign(WsContext ctx, UserGameCommand command) throws DataAccessException {
        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            sendError(ctx, "Invalid auth token");
            return;
        }

        if (command.getGameID() == null) {
            sendError(ctx, "Missing game ID");
            return;
        }

        ConnectionInfo info = connections.get(ctx);
        if (info == null || info.gameID() != command.getGameID()) {
            sendError(ctx, "Not connected to this game");
            return;
       }

       if (!info.username().equals(auth.username())) {
           sendError(ctx, "Invalid connection");
           return;
       }

       if (info.role().equals("OBSERVER")) {
           sendError(ctx, "Observers cannot resign");
           return;
       }

       GameData game = gameDAO.getGame(command.getGameID());
       if (game == null) {
           sendError(ctx, "Game does not exist");
           return;
       }

       if (game.game().isGameOver()) {
           sendError(ctx, "Game already over");
           return;
       }

       game.game().endGame();
       gameDAO.updateGame(game);

       ServerMessage notification = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, null,
               info.username() + " resigned");

       String notificationJson = gson.toJson(notification);

       for (Map.Entry<WsContext, ConnectionInfo> entry : connections.entrySet()) {
           WsContext otherConnection = entry.getKey();
           ConnectionInfo otherInfo = entry.getValue();

           if (otherInfo.gameID() == command.getGameID()) {
               otherConnection.send(notificationJson);
           }
       }
   }

   private void leave(WsContext ctx, UserGameCommand command) throws DataAccessException {
       AuthData auth = authDAO.getAuth(command.getAuthToken());
       if (auth == null) {
           sendError(ctx, "Invalid auth token");
           return;
       }

       if (command.getGameID() == null) {
           sendError(ctx, "Missing game ID");
           return;
       }

       ConnectionInfo info = connections.get(ctx);
       if (info == null || info.gameID() != command.getGameID()) {
           sendError(ctx, "Not connected to this game");
           return;
       }

       if (!info.username().equals(auth.username())) {
           sendError(ctx, "Invalid connection");
           return;
       }

       GameData game = gameDAO.getGame(command.getGameID());
       if (game == null) {
           sendError(ctx, "Game does not exist");
           return;
       }

       GameData updatedGame = game;

       if (info.role().equals("WHITE")) {
           updatedGame = new GameData(game.gameID(), null, game.blackUsername(), game.gameName(), game.game());
       } else if (info.role().equals("BLACK")) {
           updatedGame = new GameData(game.gameID(), game.whiteUsername(), null, game.gameName(), game.game());
       }

       gameDAO.updateGame(updatedGame);

       connections.remove(ctx);

       ServerMessage notification = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, null,
               info.username() + " left the game");

       String notificationJson = gson.toJson(notification);

       for (Map.Entry<WsContext, ConnectionInfo> entry : connections.entrySet()) {
           WsContext otherConnection = entry.getKey();
           ConnectionInfo otherInfo = entry.getValue();

           if (otherInfo.gameID() == command.getGameID()) {
               otherConnection.send(notificationJson);
           }
       }
   }

    private void notifyOtherConnections(WsContext newConnection, int gameID, String notificationText) {
        ServerMessage notification = new ServerMessage(ServerMessage.ServerMessageType.NOTIFICATION, null, notificationText);

        String json = gson.toJson(notification);

        for (Map.Entry<WsContext, ConnectionInfo> entry : connections.entrySet()) {
            WsContext existingConnection = entry.getKey();
            ConnectionInfo info = entry.getValue();

            if (info.gameID() == gameID && !existingConnection.equals(newConnection)) {
                existingConnection.send(json);
            }
        }
    }

    private String positionToString(ChessPosition position) {
        char column = (char) ('a' + position.getColumn() - 1);
        int row = position.getRow();

        return "" + column + row;
    }

    private void sendError(WsContext ctx, String errorMessage) {
        ServerMessage message = new ServerMessage(ServerMessage.ServerMessageType.ERROR, errorMessage);
        ctx.send(gson.toJson(message));
    }

    public void onClose(WsContext ctx) {
        connections.remove(ctx);
    }

}