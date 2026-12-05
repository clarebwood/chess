package ui;

import chess.ChessPiece;
import chess.ChessPosition;

import java.util.Scanner;

public class ChessInput {

    public static ChessPosition getPosition(String input) {
        input = input.trim().toLowerCase();

        if (!input.matches("[a-h][1-8]")) {
            return null;
        }

        int col = input.charAt(0) - 'a' + 1;
        int row = input.charAt(1) - '0';

        return new ChessPosition(row, col);
    }

    public static ChessPiece.PieceType getPromotionPiece(Scanner scanner) {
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
}