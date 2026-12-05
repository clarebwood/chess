package ui;

public class HelpMenu {

    public static void preloginHelp() {
        System.out.println("""
                help        - Show available commands
                login       - Log in to existing account
                register    - Create new account
                quit        - Exit
                """);
    }

    public static void postloginHelp() {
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

    public static void gameplayHelp() {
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
}