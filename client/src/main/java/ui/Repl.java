package ui;

import chess.ChessGame;
import chess.ChessMove;
import chess.ChessPiece;
import chess.ChessPosition;
import client.ServerException;
import client.ServerFacade;
import client.WebSocketCommunicator;
import model.GameData;
import model.AuthData;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Scanner;

public class Repl {
    private enum State{
        PRELOGIN,
        POSTLOGIN,
        GAMEPLAY
    }

    private final ServerFacade server;
    private final Scanner scanner;

    private State state = State.PRELOGIN;
    private boolean running;

    private String authToken;
    private String username;
    private List<GameData> gameList = new ArrayList<>();

    private WebSocketCommunicator webSocket;
    private ChessGame currentGame;
    private ChessGame.TeamColor perspective;
    private int currentGameID;
    private boolean observer;

    public Repl () {
        this.server = new ServerFacade(8080);
        this.scanner = new Scanner(System.in);
        this.running = true;
    }

    public void run() {
        while (running) {
            System.out.print("\n>>> ");

            String command = scanner.nextLine().trim().toLowerCase();

            if (command.isEmpty()) {
                continue;
            }

            try {
                if (state == State.PRELOGIN) {
                    switch (command) {
                        case "help" -> preloginHelp();
                        case "login" -> login();
                        case "register" -> register();
                        case "quit" -> running = false;
                        default -> System.out.println("Invalid. Type \"help\" for available commands!");
                    }
                } else if (state == State.POSTLOGIN) {
                    switch (command) {
                        case "help" -> postloginHelp();
                        case "logout" -> logout();
                        case "create" -> create();
                        case "list" -> list();
                        case "play" -> play();
                        case "observe" -> observe();
                        case "quit" -> running = false;
                        default -> System.out.println("Invalid. Type \"help\" for available commands!");
                    }
                } else if (state == State.GAMEPLAY) {
                    switch (command) {
                        case "help" -> gameplayHelp();
                        case "move" -> makeMove();
                        case "highlight" -> highlight();
                        case "redraw" -> redraw();
                        case "leave" -> leave();
                        case "resign" -> resign();
                        case "quit" -> {
                            leave();
                            running = false;
                        }
                        default -> System.out.println("Invalid. Type \"help\" for available commands!");
                    }
                }
            } catch (Exception e) {
                System.out.println("Something went wrong :(");
            }
        }

        if (webSocket != null) {
            webSocket.close();
        }

        System.out.println("Goodbye!");
    }

    private void preloginHelp() {
        System.out.println("""
                help        - Show available commands
                login       - Log in to existing account
                register    - Create new account
                quit        - Exit
                """);
    }

    private void login() {
        try {
            System.out.println("Username: ");
            String user = scanner.nextLine();

            System.out.println("Password: ");
            String password = scanner.nextLine();

            AuthData auth = server.login(user, password);
            authToken = auth.authToken();
            username = auth.username();

            state = State.POSTLOGIN;
            System.out.println("Logged in as " + username + "!");
        } catch (Exception e) {
            System.out.println("Invalid username and password");
        }
    }

    private void register() {
        try {
            System.out.println("Username: ");
            String user = scanner.nextLine();

            System.out.println("Password: ");
            String password = scanner.nextLine();

            System.out.println("Email: ");
            String email = scanner.nextLine();

            AuthData auth = server.register(user, password, email);
            authToken = auth.authToken();
            username = auth.username();

            state = State.POSTLOGIN;
            System.out.println("Registered as " + username + "!");
        } catch (ServerException e) {
            if (e.getMessage().contains("Username taken")) {
                System.out.println("Username already exists");
            } else {
                System.out.println("Registration failed");
            }
        }
    }

    private void postloginHelp() {
        System.out.println("""
                help        - Show available commands
                logout      - Log out
                create      - Create new game
                list        - List existing games
                play        - Join a game
                observe     - Observe a game
                quit        - Exit
                """);
    }

    private void logout() {
        try {
            server.logout(authToken);

            authToken = null;
            username = null;
            gameList.clear();

            state = State.PRELOGIN;
            System.out.println("Logged out");
        } catch (Exception e) {
            System.out.println("Logout failed");
        }
    }

    private void create() {
        System.out.println("Game Name: ");
        String gameName = scanner.nextLine().trim();

        if (gameName .isEmpty()) {
            System.out.println("Game name cannot be blank");
            return;
        }

        try {
            server.createGame(authToken, gameName);
            System.out.println("Game created");

        } catch (Exception e) {
            System.out.println("Unable to create game");
        }
    }

    private void list() {
        gameList.clear();

        try {
            Collection<GameData> games = server.listGames(authToken);
            gameList = new ArrayList<>(games);

            if (gameList.isEmpty()) {
                System.out.println("No games currently");
                return;
            }

            StringBuilder output = new StringBuilder("Games: \n");

            for (int i = 0; i < gameList.size(); i++) {
                GameData game = gameList.get(i);

                String white = game.whiteUsername() == null ? "None" : game.whiteUsername();
                String black = game.blackUsername() == null ? "None" : game.blackUsername();

                output.append(String.format(
                        "%d. %s | White: %s | Black: %s%n", i + 1, game.gameName(), white, black ));
            }
            System.out.println(output.toString().stripTrailing());

        } catch (Exception e) {
            System.out.println("Unable to retrieve games");
        }
    }

    private void play() {
        list();
        if (gameList.isEmpty()) {
            return;
        }

        try {
            System.out.println("Game Number: ");
            int number = Integer.parseInt(scanner.nextLine());

            if (number < 1 || number > gameList.size()) {
                System.out.println("Invalid game number");
                return;
            }

            System.out.println("WHITE or BLACK?: ");
            String color = scanner.nextLine().trim().toUpperCase();

            while (!color.equals("WHITE") && !color.equals("BLACK")) {
                System.out.println("Invalid color. WHITE or BLACK?: ");
                color = scanner.nextLine().trim().toUpperCase();
            }

            GameData game = gameList.get(number -1 );

            if (color.equals("WHITE") && game.whiteUsername() != null) {
                System.out.println("White already taken");
                return;
            } else if (color.equals("BLACK") && game.blackUsername() != null) {
                System.out.println("Black already taken");
                return;
            }

            server.joinGame(authToken, color, game.gameID());
            System.out.println("Game joined");
            ChessGame.TeamColor teamColor = ChessGame.TeamColor.valueOf(color);
            startGame(game.gameID(), teamColor, false);

        } catch (NumberFormatException e) {
            System.out.println("Invalid game number");
        } catch (Exception e) {
            System.out.println("Unable to join game");
        }
    }

    private void observe() {
        list();
        if (gameList.isEmpty()) {
            return;
        }

        try {
            System.out.println("Game Number: ");
            int number = Integer.parseInt(scanner.nextLine());

            if (number < 1 || number > gameList.size()) {
                System.out.println("Invalid game number");
                return;
            }

            GameData game = gameList.get(number -1 );

            server.observeGame(authToken, game.gameID());
            System.out.println("Game joined as an observer");
            startGame(game.gameID(), ChessGame.TeamColor.WHITE, true);

        } catch (NumberFormatException e) {
            System.out.println("Invalid game number");
        } catch (Exception e) {
            System.out.println("Unable to observe game");
        }
    }

    private void gameplayHelp() {
        System.out.println("""
                help        - Show available commands
                move        - Make a move
                highlight   - Highlight legal moves
                redraw      - Redraw the board
                leave       - Leave the game
                resign      - Resign from the game
                quit        - Exit
                """);
    }

    private void redraw() {
        if (currentGame == null) {
            System.out.println("No board found");
            return;
        }

        BoardDisplay.draw(currentGame, perspective);
    }

    private void leave() {
        if (webSocket == null) {
            resetGameState();
            state = State.POSTLOGIN;
            return;
        }

        UserGameCommand command = new UserGameCommand(UserGameCommand.CommandType.LEAVE, authToken, currentGameID, null);

        try {
            webSocket.send(command);
            System.out.println("Game left");
        } catch (Exception e) {
            System.out.println("Unable to leave game: " + e.getMessage());
        } finally {
            try {
                webSocket.close();
            } catch (Exception e) {
                System.out.println("Unable to close game connection");
            }

            resetGameState();
            state = State.POSTLOGIN;
        }
    }

    private void resetGameState() {
        webSocket = null;
        currentGame = null;
        perspective = null;
        currentGameID = 0;
        observer = false;
    }

    private void resign() {
        if (observer) {
            System.out.println("Observers cannot resign");
            return;
        }

        if (webSocket == null) {
            System.out.println("Not connected to a game");
            return;
        }

        System.out.println("Are you sure you want to resign? (yes/no)");
        String answer = scanner.nextLine().trim().toLowerCase();

        if (!answer.equals("yes")) {
            System.out.println("Resign canceled");
            return;
        }

        UserGameCommand command = new UserGameCommand(UserGameCommand.CommandType.RESIGN, authToken, currentGameID, null);
        webSocket.send(command);

        System.out.println("Resign requested");
    }

    private void handleServerMessage(ServerMessage message) {
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                currentGame = message.getGame();
                redraw();
            }
            case NOTIFICATION ->
                    System.out.println("\n" + message.getMessage());
            case ERROR ->
                    System.out.println("\nServer error: " + message.getErrorMessage());
        }
    }

    private void startGame(int gameID, ChessGame.TeamColor teamColor, boolean isObserver) {
        currentGameID = gameID;
        perspective = teamColor;
        observer = isObserver;
        currentGame = null;

        try {
            webSocket = new WebSocketCommunicator(8080, this::handleServerMessage);

            webSocket.connect();

            UserGameCommand command = new UserGameCommand(UserGameCommand.CommandType.CONNECT, authToken, currentGameID, null);

            webSocket.send(command);

            state = State.GAMEPLAY;

            System.out.println("Connected to game");

        } catch (Exception e) {
            System.out.println("Unable to connect to game: " + e.getMessage());

            if (webSocket != null) {
                webSocket.close();
                webSocket = null;
            }

            resetGameState();
            state = State.POSTLOGIN;
        }
    }

    private void makeMove() {
        if (observer) {
            System.out.println("Observers cannot make moves");
            return;
        }

        if (currentGame == null) {
            System.out.println("Game has not loaded yet");
            return;
        }

        if (webSocket == null) {
            System.out.println("Not connected to a game");
            return;
        }

        try {
            System.out.println("Starting position: ");
            ChessPosition start = getPosition(scanner.nextLine());

            if (start == null) {
                System.out.println("Invalid starting position");
                return;
            }

            System.out.println("Ending position: ");
            ChessPosition end = getPosition(scanner.nextLine());

            if ((end == null || start.equals(end))) {
                System.out.println("Invalid ending position");
                return;
            }

            ChessPiece.PieceType promotionPiece = null;

            ChessPiece piece = currentGame.getBoard().getPiece(start);

            if (piece != null
                && piece.getTeamColor() == perspective && piece.getPieceType() == ChessPiece.PieceType.PAWN
                && ((piece.getTeamColor() == ChessGame.TeamColor.WHITE && end.getRow() == 8)
                || (piece.getTeamColor() == ChessGame.TeamColor.BLACK && end.getRow() == 1))) {
                promotionPiece = getPromotionPiece();

                if (promotionPiece == null) {
                    return;
                }
            }

            ChessMove move = new ChessMove(start, end, promotionPiece);

            UserGameCommand command = new UserGameCommand(UserGameCommand.CommandType.MAKE_MOVE, authToken, currentGameID, move);

            webSocket.send(command);
        } catch (Exception e) {
            System.out.println("Unable to make move: " + e.getMessage());
        }
    }

    private ChessPosition getPosition(String input) {
        input = input.trim().toLowerCase();

        if (!input.matches("[a-h][1-8]")) {
            return null;
        }

        int col = input.charAt(0) - 'a' + 1;
        int row = input.charAt(1) - '0';

        return new ChessPosition(row, col);
    }

    private ChessPiece.PieceType getPromotionPiece() {
        while (true) {
            System.out.println("Promote to QUEEN, ROOK, BISHOP, or KNIGHT?: ");
            String input = scanner.nextLine().trim().toUpperCase();

            try {
                ChessPiece.PieceType piece = ChessPiece.PieceType.valueOf(input);

                if (piece == ChessPiece.PieceType.ROOK || piece == ChessPiece.PieceType.BISHOP ||
                        piece == ChessPiece.PieceType.KNIGHT || piece == ChessPiece.PieceType.QUEEN) {
                    return piece;
                }
            } catch (IllegalArgumentException ignored) {}
            System.out.println("Invalid promotion piece");
        }
    }

    private void highlight() {
        if (currentGame == null) {
            System.out.println("Game has not loaded yet");
            return;
        }

        System.out.println("Enter position to highlight: ");
        ChessPosition position = getPosition(scanner.nextLine());

        if (position == null) {
            System.out.println("Invalid position");
            return;
        }

        ChessPiece piece = currentGame.getBoard().getPiece(position);

        if (piece == null) {
            System.out.println("No piece at that position");
            return;
        }

        Collection<ChessMove> moves = currentGame.validMoves(position);

        BoardDisplay.draw(currentGame, perspective, position, moves);
    }

}
