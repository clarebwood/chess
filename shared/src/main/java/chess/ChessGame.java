package chess;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;

import static java.lang.Math.abs;

/**
 * A class that can manage a chess game, making moves on a board
 * <p>
 * Note: You can add to this class, but you may not alter
 * signature of the existing methods.
 */
public class ChessGame {

    ChessBoard board;
    TeamColor teamTurn;

    boolean whiteKingMoved;
    boolean blackKingMoved;

    boolean kingRookMoved;
    boolean queenRookMoved;

    ChessMove lastMove;

    public ChessGame() {

        board = new ChessBoard();
        board.resetBoard();

        teamTurn = TeamColor.WHITE;

        whiteKingMoved = false;
        blackKingMoved = false;

        kingRookMoved = false;
        queenRookMoved = false;

        lastMove = null;

    }

    /**
     * @return Which team's turn it is
     */
    public TeamColor getTeamTurn() {
        return teamTurn;
    }

    /**
     * Sets which teams turn it is
     *
     * @param team the team whose turn it is
     */
    public void setTeamTurn(TeamColor team) {
        teamTurn = team;
    }

    /**
     * Enum identifying the 2 possible teams in a chess game
     */
    public enum TeamColor {
        WHITE,
        BLACK
    }

    /**
     * Gets all valid moves for a piece at the given location
     *
     * @param startPosition the piece to get valid moves for
     * @return Set of valid moves for requested piece, or null if no piece at
     * startPosition
     */
    public Collection<ChessMove> validMoves(ChessPosition startPosition) {
        ChessPiece piece = board.getPiece(startPosition);
        Collection<ChessMove> okMoves = new ArrayList<>();

        if (piece != null) {
            Collection<ChessMove> possibleMoves =
                    piece.pieceMoves(board, startPosition);

            for (ChessMove move : possibleMoves) {
                ChessPosition startPos = move.getStartPosition();
                ChessPosition endPos = move.getEndPosition();

                ChessBoard ogBoard = board;
                ChessBoard boardCopy = copyBoard(board);

                boardCopy.addPiece(endPos, piece);
                boardCopy.squares[startPos.getRow() - 1]
                        [startPos.getColumn() - 1] = null;

                board = boardCopy;

                if (!isInCheck(piece.getTeamColor())) {
                    okMoves.add(move);
                }

                board = ogBoard;
            }

            okMoves.addAll(enPassantMoves(startPosition));


        }
        return okMoves;
    }

    /**
     * Makes a move in the chess game
     *
     * @param move chess move to perform
     * @throws InvalidMoveException if move is invalid
     */
    public void makeMove(ChessMove move) throws InvalidMoveException {
        if (gameOver) {
            throw new InvalidMoveException("Game is over");
        }

        if (move == null) {
            throw new InvalidMoveException();
        }

        ChessPosition startPos = move.getStartPosition();
        ChessPosition endPos = move.getEndPosition();

        ChessPiece piece = board.getPiece(startPos);

        if (piece == null) {
            throw new InvalidMoveException("No piece exists at the starting position");
        }

        if (piece.getTeamColor() != teamTurn) {
            throw new InvalidMoveException("Not your piece");
        }

        ChessPiece destinationPiece = board.getPiece(endPos);

        if (destinationPiece != null && destinationPiece.getTeamColor() == teamTurn) {
            throw new InvalidMoveException("The destination contains your own piece");
        }

        Collection<ChessMove> okayMoves = validMoves(startPos);

        if (!okayMoves.contains(move)) {
            if (isInCheck(teamTurn)) {throw new InvalidMoveException("Your king is in check");
            }

            throw new InvalidMoveException("The piece cannot legally move to that position");
        }

        boolean enPassant = isEnPassant(move);

        if (move.getPromotionPiece() != null) {
            piece = new ChessPiece(piece.getTeamColor(),
                    move.getPromotionPiece());
        }

        if (piece.getPieceType() == ChessPiece.PieceType.KING
                && abs(endPos.getColumn() - startPos.getColumn()) == 2) {
            int startRow = startPos.getRow();

            if (endPos.getColumn() > startPos.getColumn()) {
                ChessPosition rookStart = new ChessPosition(startRow, 8);
                ChessPosition rookEnd = new ChessPosition(startRow, 6);

                ChessPiece rook = board.getPiece(rookStart);

                board.addPiece(rookEnd, rook);
                board.squares[startRow - 1][7] = null;
            } else {
                ChessPosition rookStart = new ChessPosition(startRow, 1);
                ChessPosition rookEnd = new ChessPosition(startRow, 4);

                ChessPiece rook = board.getPiece(rookStart);

                board.addPiece(rookEnd, rook);
                board.squares[startRow - 1][0] = null;
            }
        }

        if (enPassant) {
            ChessPosition targetPawn = lastMove.getEndPosition();
            board.squares[targetPawn.getRow() - 1]
                    [targetPawn.getColumn() - 1] = null;
        }

        board.addPiece(endPos, piece);
        board.squares[startPos.getRow() - 1]
                [startPos.getColumn() - 1] = null;

        if (piece.getPieceType() == ChessPiece.PieceType.KING) {
            if (piece.getTeamColor() == TeamColor.WHITE) {
                whiteKingMoved = true;
            } else {
                blackKingMoved = true;
            }
        }

        if (piece.getPieceType() == ChessPiece.PieceType.ROOK) {
            if (startPos.getRow() == 1 && startPos.getColumn() == 1) {
                queenRookMoved = true;
            }

            if (startPos.getRow() == 1 && startPos.getColumn() == 8) {
                kingRookMoved = true;
            }
        }

        lastMove = move;

        if (teamTurn == TeamColor.WHITE) {
            teamTurn = TeamColor.BLACK;
        } else {
            teamTurn = TeamColor.WHITE;
        }

    }

    /**
     * Determines if the given team is in check
     *
     * @param teamColor which team to check for check
     * @return True if the specified team is in check
     */
    public boolean isInCheck(TeamColor teamColor) {
        ChessPosition kingPos = findKing(teamColor);

        if (kingPos == null) {
            return false;
        }

        return isKingUnderAttack(kingPos, teamColor);
    }

    private ChessPosition findKing(TeamColor teamColor) {
        for (int r = 1; r <= 8; r++) {
            for (int c = 1; c <= 8; c++) {
                ChessPosition position = new ChessPosition(r, c);
                ChessPiece piece = board.getPiece(position);

                if (piece != null && piece.getTeamColor() == teamColor
                        && piece.getPieceType() == ChessPiece.PieceType.KING) {
                    return position;
                }
            }
        }

        return null;
    }

    private boolean isKingUnderAttack(
            ChessPosition kingPos, TeamColor teamColor) {

        for (int r = 1; r <= 8; r++) {
            for (int c = 1; c <= 8; c++) {
                ChessPosition position = new ChessPosition(r, c);
                ChessPiece piece = board.getPiece(position);

                if (opponentAttackingKing(
                        piece, position, kingPos, teamColor)) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean opponentAttackingKing(ChessPiece piece, ChessPosition position,
                                          ChessPosition kingPos, TeamColor teamColor) {

        if (piece == null || piece.getTeamColor() == teamColor) {
            return false;
        }

        Collection<ChessMove> moves = piece.pieceMoves(board, position);

        for (ChessMove move : moves) {
            if (move.getEndPosition().equals(kingPos)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Determines if the given team is in checkmate
     *
     * @param teamColor which team to check for checkmate
     * @return True if the specified team is in checkmate
     */
    public boolean isInCheckmate(TeamColor teamColor) {
        if (!isInCheck(teamColor)) {
            return false;
        }

        return !hasLegalMoves(teamColor);
    }

    /**
     * Determines if the given team is in stalemate, which here is defined as having
     * no valid moves while not in check.
     *
     * @param teamColor which team to check for stalemate
     * @return True if the specified team is in stalemate, otherwise false
     */
    public boolean isInStalemate(TeamColor teamColor) {
        if (isInCheck(teamColor)) {
            return false;
        }

        return !hasLegalMoves(teamColor);
    }

    private boolean hasLegalMoves(TeamColor teamColor) {
        for (int r = 1; r <= 8; r++) {
            for (int c = 1; c <= 8; c++) {
                ChessPosition position = new ChessPosition(r, c);
                ChessPiece piece = board.getPiece(position);

                if (piece == null || piece.getTeamColor() != teamColor) {
                    continue;
                }

                if (!validMoves(position).isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Sets this game's chessboard to a given board
     *
     * @param board the new board to use
     */
    public void setBoard(ChessBoard board) {
        this.board = board;
    }

    /**
     * Gets the current chessboard
     *
     * @return the chessboard
     */
    public ChessBoard getBoard() {
        return board;
    }

    public ChessBoard copyBoard(ChessBoard board) {
        ChessBoard copy = new ChessBoard();

        for (int r = 1; r <= 8; r++) {
            for (int c = 1; c <= 8; c++) {
                ChessPosition position = new ChessPosition(r, c);

                ChessPiece piece = board.getPiece(position);

                if (piece != null) {
                    copy.addPiece(position, piece);
                }
            }
        }
        return copy;
    }


    Collection<ChessMove> enPassantMoves(ChessPosition startPos) {
        Collection<ChessMove> moves = new ArrayList<>();
        ChessPiece piece = board.getPiece(startPos);

        if (piece != null
                && piece.getPieceType() == ChessPiece.PieceType.PAWN
                && lastMove != null) {
            ChessPosition lastStart = lastMove.getStartPosition();
            ChessPosition lastEnd = lastMove.getEndPosition();
            ChessPiece lastPiece = board.getPiece(lastEnd);

            if (lastPiece != null
                    && lastPiece.getPieceType() == ChessPiece.PieceType.PAWN
                    && lastPiece.getTeamColor() != piece.getTeamColor()
                    && abs(lastEnd.getRow() - lastStart.getRow()) == 2) {

                int direction;

                if (piece.getTeamColor() == TeamColor.WHITE) {
                    direction = 1;
                } else {
                    direction = -1;
                }

                ChessPosition endPos = new ChessPosition(
                        startPos.getRow() + direction,
                        lastEnd.getColumn());

                if (board.getPiece(endPos) == null) {
                    ChessMove move = new ChessMove(startPos, endPos, null);

                    ChessBoard ogBoard = board;
                    ChessBoard boardCopy = copyBoard(board);

                    boardCopy.addPiece(endPos, piece);
                    boardCopy.squares[startPos.getRow() - 1]
                            [startPos.getColumn() - 1] = null;

                    board = boardCopy;

                    if (!isInCheck(piece.getTeamColor())) {
                        moves.add(move);
                    }

                    board = ogBoard;
                }
            }
        }

        return moves;
    }

    public boolean isEnPassant(ChessMove move) {
        if (lastMove == null) {
            return false;
        }

        ChessPosition startPos = move.getStartPosition();
        ChessPosition endPos = move.getEndPosition();
        ChessPiece piece = board.getPiece(startPos);

        if (startPos.getColumn() == endPos.getColumn()
                || board.getPiece(endPos) != null) {
            return false;
        }

        ChessPosition lastStart = lastMove.getStartPosition();
        ChessPosition lastEnd = lastMove.getEndPosition();
        ChessPiece lastPiece = board.getPiece(lastEnd);

        return (lastPiece != null
                && lastPiece.getPieceType() == ChessPiece.PieceType.PAWN
                && lastPiece.getTeamColor() != piece.getTeamColor())
                && abs(lastEnd.getRow() - lastStart.getRow()) == 2;
    }

    private boolean gameOver;

    public boolean isGameOver() {
        return gameOver;
    }

    public void endGame() {
        gameOver = true;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        ChessGame chessGame = (ChessGame) o;
        return Objects.equals(board, chessGame.board)
                && teamTurn == chessGame.teamTurn;
    }

    @Override
    public int hashCode() {
        return Objects.hash(board, teamTurn);
    }
}
