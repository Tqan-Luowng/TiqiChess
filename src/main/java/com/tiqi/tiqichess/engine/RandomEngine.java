package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.Position;

import java.util.List;
import java.util.Random;

/**
 * Engine dự phòng thuần Java (chọn nước ngẫu nhiên / ưu tiên bắt quân cơ bản)
 * dùng khi không tìm thấy file thực thi Stockfish hoặc khi người chơi chọn mức {@code LevelId = 0}.
 */
public final class RandomEngine implements Engine {
    private final Random random;
    private BotLevel currentLevel = BotLevel.defaults().getFirst();

    public RandomEngine() {
        this(new Random());
    }

    public RandomEngine(Random random) {
        this.random = random;
    }

    @Override
    public void newGame() {
        // Không giữ trạng thái giữa các ván
    }

    @Override
    public void configure(BotLevel level) {
        if (level != null) {
            this.currentLevel = level;
        }
    }

    @Override
    public Move bestMove(Position pos, SearchLimit limit) {
        List<Move> legalMoves = MoveGenerator.generateLegalMoves(pos);
        if (legalMoves.isEmpty()) {
            return null;
        }

        // Nếu không phải Level 0 thuần ngẫu nhiên, ưu tiên nước chiếu hết ngay lập tức
        if (currentLevel.levelId() > 0) {
            Position scratch = pos.copy();
            for (Move m : legalMoves) {
                scratch.makeMove(m);
                boolean mate = scratch.isInCheck(scratch.getSideToMove())
                        && MoveGenerator.generateLegalMoves(scratch).isEmpty();
                scratch.unmakeMove(m);
                if (mate) {
                    return m;
                }
            }
        }

        return legalMoves.get(random.nextInt(legalMoves.size()));
    }

    @Override
    public Evaluation analyse(Position pos, SearchLimit limit) {
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        if (legal.isEmpty()) {
            if (pos.isInCheck(pos.getSideToMove())) {
                int mateIn = pos.getSideToMove() == Color.WHITE ? -1 : 1;
                int cp = pos.getSideToMove() == Color.WHITE ? -Evaluation.MATE_EQUIVALENT_CP : Evaluation.MATE_EQUIVALENT_CP;
                return new Evaluation(cp, mateIn, null, List.of(), null, null);
            }
            return new Evaluation(0, null, null, List.of(), null, null);
        }

        int whiteMaterialCp = evaluateMaterialWhiteCp(pos);
        Move best = bestMove(pos, limit);
        String uci = best != null ? best.toUci() : null;
        return new Evaluation(whiteMaterialCp, null, uci, uci != null ? List.of(uci) : List.of(), null, null);
    }

    public static int evaluateMaterialWhiteCp(Position pos) {
        int cp = 0;
        for (int sq = 0; sq < 64; sq++) {
            Piece p = pos.getPiece(sq);
            if (p != null) {
                int val = p.getType().getMaterialValue() * 100;
                cp += (p.getColor() == Color.WHITE ? val : -val);
            }
        }
        return cp;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String getEngineName() {
        return "RandomEngine (Nội bộ)";
    }

    @Override
    public void close() {
        // Không có tài nguyên ngoài cần đóng
    }
}
