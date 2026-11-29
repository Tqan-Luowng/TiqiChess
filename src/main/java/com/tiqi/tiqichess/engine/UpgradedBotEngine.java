package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.analysis.OpeningBook;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Bộ chọn nước cho nhóm Bot Nâng cấp (MultiPV + Tủ Khai cuộc ECO + Chống lỗi máy hỏng +
 * lấy mẫu Softmax / vùng sơ sẩy theo Elo — thuần kỹ thuật, không kèm nhân cách hay lời thoại).
 */
public final class UpgradedBotEngine {

    private record ResolvedCandidate(Move move, Evaluation.CandidateLine line) {
    }

    private UpgradedBotEngine() {
    }

    public static Move chooseMove(
            AdvancedBotProfile profile,
            Position currentPos,
            String startFen,
            List<PlayedMove> gameMoves,
            Engine stockfishEngine,
            Random rng
    ) {
        List<Move> legalMoves = MoveGenerator.generateLegalMoves(currentPos);
        if (legalMoves.isEmpty()) {
            return null;
        }
        if (legalMoves.size() == 1) {
            return legalMoves.getFirst();
        }

        Random effectiveRng = rng != null ? rng : new Random();
        int plyCount = gameMoves != null ? gameMoves.size() : 0;

        // 1. Khai cuộc chuẩn từ OpeningBook trong phạm vi maxBookPly
        if (profile != null && profile.maxBookPly() > 0 && plyCount < profile.maxBookPly() && Fen.START_FEN.equals(startFen)) {
            List<OpeningBook.OpeningContinuation> bookMoves = OpeningBook.continuationsAt(startFen, gameMoves);
            List<Move> legalBookMoves = new ArrayList<>();
            for (OpeningBook.OpeningContinuation cont : bookMoves) {
                Move m = MoveGenerator.findLegalMoveByUci(currentPos, cont.moveUci());
                if (m != null) {
                    legalBookMoves.add(m);
                }
            }
            if (!legalBookMoves.isEmpty()) {
                return legalBookMoves.get(effectiveRng.nextInt(legalBookMoves.size()));
            }
        }

        // 2. Nếu là bậc tối đa -> lấy thẳng bestMove của Stockfish 19
        if (profile == null || profile.multiPvCount() <= 1 || profile.temperatureCp() <= 0.0) {
            SearchLimit limit = profile != null && profile.moveTimeMs() > 0
                    ? SearchLimit.byMoveTime(profile.moveTimeMs())
                    : SearchLimit.byDepth(profile != null && profile.searchDepth() > 0 ? profile.searchDepth() : 14);
            Move best = stockfishEngine.bestMove(currentPos.copy(), limit);
            return best != null ? best : legalMoves.getFirst();
        }

        // 3. Phân tích MultiPV sạch trên Stockfish
        SearchLimit multiPvLimit = SearchLimit.forAnalysis(
                profile.searchDepth(),
                profile.moveTimeMs(),
                profile.multiPvCount()
        );
        Evaluation eval = stockfishEngine.analyse(currentPos.copy(), multiPvLimit);

        List<ResolvedCandidate> resolved = new ArrayList<>();
        for (Evaluation.CandidateLine line : eval.candidateLines()) {
            Move found = MoveGenerator.findLegalMoveByUci(currentPos, line.moveUci());
            if (found != null) {
                resolved.add(new ResolvedCandidate(found, line));
            }
        }
        if (resolved.isEmpty()) {
            Move fallback = eval.bestMoveUci() != null
                    ? MoveGenerator.findLegalMoveByUci(currentPos, eval.bestMoveUci())
                    : null;
            return fallback != null ? fallback : legalMoves.getFirst();
        }

        Color botColor = currentPos.getSideToMove();
        ResolvedCandidate topCandidate = resolved.getFirst();
        int bestBotCp = topCandidate.line().effectiveCpFor(botColor);
        Integer bestBotMate = topCandidate.line().mateInFor(botColor);

        if (bestBotMate != null && bestBotMate == 1) {
            double takeMateProb = switch (profile) {
                case NOVICE -> 0.65;
                case ATTACKER -> 0.90;
                default -> 1.0;
            };
            if (effectiveRng.nextDouble() <= takeMateProb) {
                return topCandidate.move();
            }
        }

        // 4. Bộ lọc Trần sai số, Rổ sơ sẩy theo Elo & Chống lỗi máy hỏng
        boolean oversightTurn = effectiveRng.nextDouble() < profile.oversightProbability();
        int capCp = oversightTurn ? profile.oversightCapCp() : profile.normalCapCp();

        List<ResolvedCandidate> survivors = new ArrayList<>();
        survivors.add(topCandidate);

        List<ResolvedCandidate> oversightBucket = new ArrayList<>();

        for (int i = 1; i < resolved.size(); i++) {
            ResolvedCandidate cand = resolved.get(i);
            int candBotCp = cand.line().effectiveCpFor(botColor);
            Integer candBotMate = cand.line().mateInFor(botColor);

            int cpDrop = bestBotCp - candBotCp;
            if (cpDrop > capCp) {
                continue;
            }
            if (candBotMate != null && candBotMate < 0 && candBotMate >= -2
                    && (bestBotMate == null || bestBotMate > -2)) {
                continue;
            }
            if (isUnprovokedEarlyKingWalk(currentPos, cand.move(), plyCount)) {
                continue;
            }
            survivors.add(cand);
            if (oversightTurn && cpDrop >= profile.oversightMinDropCp()) {
                oversightBucket.add(cand);
            }
        }

        List<ResolvedCandidate> pool = (oversightTurn && !oversightBucket.isEmpty()) ? oversightBucket : survivors;
        if (pool.size() == 1) {
            return pool.getFirst().move();
        }

        double effectiveTemp = (oversightTurn && !oversightBucket.isEmpty())
                ? Math.max(90.0, profile.temperatureCp() * 1.45)
                : Math.max(5.0, profile.temperatureCp());

        // 5. Lấy mẫu Softmax thuần theo điểm Stockfish (không cộng bonus nhân cách)
        double[] scores = new double[pool.size()];
        double maxScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < pool.size(); i++) {
            double sc = pool.get(i).line().effectiveCpFor(botColor) - bestBotCp;
            scores[i] = sc;
            if (sc > maxScore) {
                maxScore = sc;
            }
        }

        double[] weights = new double[pool.size()];
        double totalWeight = 0.0;
        for (int i = 0; i < pool.size(); i++) {
            double w = Math.exp((scores[i] - maxScore) / effectiveTemp);
            weights[i] = w;
            totalWeight += w;
        }

        double roll = effectiveRng.nextDouble() * totalWeight;
        double acc = 0.0;
        for (int i = 0; i < pool.size(); i++) {
            acc += weights[i];
            if (roll <= acc) {
                return pool.get(i).move();
            }
        }
        return pool.getFirst().move();
    }

    static boolean isUnprovokedEarlyKingWalk(Position posBefore, Move move, int plyCount) {
        if (posBefore == null || move == null || move.castleSide() != null || plyCount >= 24) {
            return false;
        }
        Piece moving = posBefore.getPiece(move.from());
        if (moving == null || moving.getType() != PieceType.KING) {
            return false;
        }
        Color mover = posBefore.getSideToMove();
        if (posBefore.isInCheck(mover)) {
            return false;
        }
        boolean stillHasCastlingRight = mover == Color.WHITE
                ? (posBefore.canCastle(Position.CASTLE_WHITE_KING) || posBefore.canCastle(Position.CASTLE_WHITE_QUEEN))
                : (posBefore.canCastle(Position.CASTLE_BLACK_KING) || posBefore.canCastle(Position.CASTLE_BLACK_QUEEN));
        if (stillHasCastlingRight) {
            return true;
        }
        for (int sq = 0; sq < 64; sq++) {
            Piece p = posBefore.getPiece(sq);
            if (p != null && p.getType() == PieceType.QUEEN) {
                return true;
            }
        }
        return false;
    }
}
