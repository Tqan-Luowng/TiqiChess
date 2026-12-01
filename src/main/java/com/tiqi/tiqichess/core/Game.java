package com.tiqi.tiqichess.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Quản lý trọn vẹn một ván đấu: thế cờ hiện tại, lịch sử các nước đã đi,
 * bảng đếm khóa Zobrist (lặp 3 lần) và tự động xác định điều kiện kết thúc ván.
 */
public final class Game {
    private final String startFen;
    private final Position position;
    private final List<PlayedMove> moves = new ArrayList<>();
    private final Deque<List<PlayedMove>> redoTurnStack = new ArrayDeque<>();
    private final Map<Long, Integer> repetitionCounts = new HashMap<>();

    private GameResult result = GameResult.IN_PROGRESS;
    private Termination termination = null;

    public Game() {
        this(Fen.START_FEN);
    }

    public Game(String startFen) {
        this.startFen = startFen;
        this.position = Fen.parse(startFen);
        recordPositionHash(this.position.getZobristKey());
        evaluateAutomaticEndState();
    }

    private void recordPositionHash(long hash) {
        repetitionCounts.merge(hash, 1, Integer::sum);
    }

    public String getStartFen() {
        return startFen;
    }

    public Position getPosition() {
        return position;
    }

    public Color getSideToMove() {
        return position.getSideToMove();
    }

    public List<PlayedMove> getMoves() {
        return Collections.unmodifiableList(moves);
    }

    public PlayedMove getLastMove() {
        return moves.isEmpty() ? null : moves.getLast();
    }

    public GameResult getResult() {
        return result;
    }

    public Termination getTermination() {
        return termination;
    }

    public boolean isOver() {
        return result.isOver();
    }

    public List<Move> getLegalMoves() {
        if (isOver()) {
            return List.of();
        }
        return MoveGenerator.generateLegalMoves(position);
    }

    public List<Move> getLegalMovesFrom(Square square) {
        if (isOver()) {
            return List.of();
        }
        return MoveGenerator.generateLegalMovesFrom(position, square);
    }

    /**
     * Thực hiện một nước đi hợp lệ và cập nhật trạng thái kết thúc ván (chiếu hết, hết nước,
     * lặp 3 lần, luật 50 nước, không đủ lực lượng chiếu hết).
     */
    public PlayedMove playMove(Move move, int thinkTimeMs) {
        return playMoveInternal(move, thinkTimeMs, true);
    }

    private PlayedMove playMoveInternal(Move move, int thinkTimeMs, boolean clearRedoHistory) {
        if (isOver()) {
            throw new IllegalStateException("Ván đấu đã kết thúc: " + result + " (" + termination + ")");
        }
        List<Move> legalMoves = MoveGenerator.generateLegalMoves(position);
        if (!legalMoves.contains(move)) {
            throw new IllegalArgumentException("Nước đi không hợp lệ: " + move);
        }
        if (clearRedoHistory) {
            redoTurnStack.clear();
        }

        Color mover = position.getSideToMove();
        Piece movingPiece = position.getPiece(move.from());
        Piece capturedPiece;
        if (move.flag() == MoveFlag.EN_PASSANT) {
            int capSq = move.from().rank() * 8 + move.to().file();
            capturedPiece = position.getPiece(capSq);
        } else {
            capturedPiece = position.getPiece(move.to());
        }

        String fenBefore = position.toFen();
        String san = San.toSan(position, move, legalMoves);

        position.makeMove(move);
        String fenAfter = position.toFen();
        recordPositionHash(position.getZobristKey());

        boolean inCheck = position.isInCheck(position.getSideToMove());
        evaluateAutomaticEndState();
        boolean isMate = termination == Termination.CHECKMATE;

        Character promoChar = move.isPromotion()
                ? Character.toUpperCase(move.promotion().getSymbol())
                : null;

        PlayedMove record = new PlayedMove(
                moves.size() + 1,
                mover,
                move,
                movingPiece,
                move.toUci(),
                san,
                fenBefore,
                fenAfter,
                legalMoves.size(),
                capturedPiece,
                inCheck,
                isMate,
                move.castleSide(),
                move.isEnPassant(),
                promoChar,
                Math.max(0, thinkTimeMs)
        );
        moves.add(record);
        return record;
    }

    public PlayedMove playUci(String uci, int thinkTimeMs) {
        Move legal = MoveGenerator.findLegalMoveByUci(position, uci);
        if (legal == null) {
            throw new IllegalArgumentException("Nước UCI không hợp lệ ở thế cờ hiện tại: " + uci);
        }
        return playMove(legal, thinkTimeMs);
    }

    public PlayedMove playSan(String san, int thinkTimeMs) {
        Move legal = San.parseSan(position, san);
        return playMove(legal, thinkTimeMs);
    }

    public boolean canUndoPly() {
        return !moves.isEmpty()
                && termination != Termination.RESIGN
                && termination != Termination.AGREED;
    }

    /**
     * Hoàn tác 1 nửa nước đi (ply) gần nhất: giảm bộ đếm lặp thế cờ Zobrist,
     * khôi phục nguyên vẹn {@link Position} và đánh giá lại trạng thái kết thúc ván.
     */
    public PlayedMove undoLastPly() {
        if (!canUndoPly()) {
            return null;
        }
        long currentHash = position.getZobristKey();
        repetitionCounts.computeIfPresent(currentHash, (k, count) -> count <= 1 ? null : count - 1);

        PlayedMove undone = moves.removeLast();
        position.unmakeMove(undone.move());

        this.result = GameResult.IN_PROGRESS;
        this.termination = null;
        evaluateAutomaticEndState();
        return undone;
    }

    /**
     * Kiểm tra người chơi có thể bấm "Lùi 1 bước" hay không:
     * <ul>
     *   <li>Ở chế độ {@code Dev 2P}: cần ít nhất 1 ply và chưa Xin thua / Đồng ý hòa.</li>
     *   <li>Ở chế độ đấu với Bot: phải có ít nhất 1 nước đi thuộc về {@code playerColor}.</li>
     * </ul>
     */
    public boolean canUndoForPlayer(Color playerColor, boolean devTwoPlayer) {
        if (!canUndoPly()) {
            return false;
        }
        if (devTwoPlayer) {
            return true;
        }
        return moves.stream().anyMatch(pm -> pm.side() == playerColor);
    }

    /**
     * Thực hiện "Lùi 1 bước":
     * <ul>
     *   <li>{@code Dev 2P}: lùi 1 nửa nước (1 ply) gần nhất.</li>
     *   <li>Đấu với Bot: lùi từ cuối biên bản cho tới khi thu hồi xong nước đi gần nhất của {@code playerColor}
     *       (2 ply nếu Bot đã đáp trả, hoặc 1 ply nếu Bot chưa đáp trả), trả lượt về tay người chơi.</li>
     * </ul>
     */
    public List<PlayedMove> undoTurnForPlayer(Color playerColor, boolean devTwoPlayer) {
        if (!canUndoForPlayer(playerColor, devTwoPlayer)) {
            return List.of();
        }
        List<PlayedMove> undone = new ArrayList<>();
        if (devTwoPlayer) {
            PlayedMove pm = undoLastPly();
            if (pm != null) {
                undone.add(pm);
            }
            if (!undone.isEmpty()) {
                redoTurnStack.push(List.copyOf(undone));
            }
            return undone;
        }
        while (canUndoPly()) {
            PlayedMove popped = undoLastPly();
            if (popped == null) {
                break;
            }
            undone.add(popped);
            if (popped.side() == playerColor) {
                break;
            }
        }
        if (!undone.isEmpty()) {
            List<PlayedMove> chronological = new ArrayList<>(undone);
            Collections.reverse(chronological);
            redoTurnStack.push(List.copyOf(chronological));
        }
        return undone;
    }

    /**
     * Kiểm tra có thể "Tiến lại" (Redo) bước vừa lùi nhầm hay không.
     */
    public boolean canRedoTurn() {
        return !redoTurnStack.isEmpty() && !isOver();
    }

    /**
     * Khôi phục lại lượt vừa lùi gần nhất (1 ply ở Dev 2P, hoặc 1–2 ply ở đấu với Bot).
     * Trả về danh sách các nước vừa được đi lại theo đúng thứ tự thời gian.
     */
    public List<PlayedMove> redoLastTurn() {
        if (!canRedoTurn()) {
            return List.of();
        }
        List<PlayedMove> turnToReplay = redoTurnStack.pop();
        List<PlayedMove> replayed = new ArrayList<>(turnToReplay.size());
        for (PlayedMove pm : turnToReplay) {
            if (isOver()) {
                break;
            }
            replayed.add(playMoveInternal(pm.move(), pm.thinkTimeMs(), false));
        }
        return replayed;
    }

    public void resign(Color resigningSide) {
        if (isOver()) {
            return;
        }
        redoTurnStack.clear();
        this.result = resigningSide == Color.WHITE ? GameResult.BLACK_WIN : GameResult.WHITE_WIN;
        this.termination = Termination.RESIGN;
    }

    public void agreeDraw() {
        if (isOver()) {
            return;
        }
        redoTurnStack.clear();
        this.result = GameResult.DRAW;
        this.termination = Termination.AGREED;
    }

    private void evaluateAutomaticEndState() {
        List<Move> legalReplies = MoveGenerator.generateLegalMoves(position);
        if (legalReplies.isEmpty()) {
            if (position.isInCheck(position.getSideToMove())) {
                this.result = position.getSideToMove() == Color.WHITE
                        ? GameResult.BLACK_WIN
                        : GameResult.WHITE_WIN;
                this.termination = Termination.CHECKMATE;
            } else {
                this.result = GameResult.DRAW;
                this.termination = Termination.STALEMATE;
            }
            return;
        }

        if (repetitionCounts.getOrDefault(position.getZobristKey(), 0) >= 3) {
            this.result = GameResult.DRAW;
            this.termination = Termination.THREEFOLD;
            return;
        }

        if (position.getHalfmoveClock() >= 100) {
            this.result = GameResult.DRAW;
            this.termination = Termination.FIFTY_MOVE;
            return;
        }

        if (position.hasInsufficientMaterial()) {
            this.result = GameResult.DRAW;
            this.termination = Termination.INSUFFICIENT;
        }
    }
}
