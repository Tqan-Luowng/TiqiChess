package com.tiqi.tiqichess.coach;

import com.tiqi.tiqichess.analysis.OpeningBook;
import com.tiqi.tiqichess.analysis.SacrificeDetector;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveFlag;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.San;
import com.tiqi.tiqichess.core.Square;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Bộ trích xuất sự thật bàn cờ & định hướng tác chiến trên tầng {@code core}:
 * tính toán chênh lệch ô kiểm soát, phân vùng mặt trận (Cánh Vua / Trung tâm / Cánh Hậu),
 * phân loại tính chất kế hoạch (Tấn công / Phòng thủ / Giăng bẫy / Chiến lược) và nhúng thông tin cây khai cuộc.
 */
public final class PositionDeltaExtractor {

    private static final int[][] KNIGHT_DELTAS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
            {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };
    private static final int[][] KING_DELTAS = {
            {-1, -1}, {0, -1}, {1, -1},
            {-1, 0},           {1, 0},
            {-1, 1},  {0, 1},  {1, 1}
    };
    private static final int[][] ORTHOGONAL_DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] DIAGONAL_DIRS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private PositionDeltaExtractor() {
    }

    public static PositionDelta extract(
            Position posBefore,
            Move recommendedMove,
            List<String> pvUci,
            String evalSummary,
            String startFen,
            List<PlayedMove> gameMoves,
            boolean usedStockfish
    ) {
        return extractWithBranches(
                posBefore, recommendedMove, pvUci, List.of(),
                evalSummary, startFen, gameMoves, usedStockfish
        );
    }

    public static PositionDelta extractWithBranches(
            Position posBefore,
            Move recommendedMove,
            List<String> pvUci,
            List<String> extraOpponentBranches,
            String evalSummary,
            String startFen,
            List<PlayedMove> gameMoves,
            boolean usedStockfish
    ) {
        Color mover = posBefore.getSideToMove();
        Color enemy = mover.opposite();
        String fenBefore = posBefore.toFen();
        int fullmoveNumber = posBefore.getFullmoveNumber();
        String recommendedSan = San.toSan(posBefore, recommendedMove);

        int[] beforeFriendly = computeControlMap(posBefore, mover);
        Position posAfter = posBefore.copy();
        posAfter.makeMove(recommendedMove);
        int[] afterFriendly = computeControlMap(posAfter, mover);
        int[] afterEnemy = computeControlMap(posAfter, enemy);

        List<Square> directControlled = computePieceAttackedSquares(posAfter, recommendedMove.to().index());
        directControlled.sort(strategicSquareComparator(mover));

        List<Square> newlyControlled = new ArrayList<>();
        List<Square> newlyThreatenedSquares = new ArrayList<>();
        List<String> newlyThreatenedPieces = new ArrayList<>();
        List<Square> lostControl = new ArrayList<>();
        List<Square> weakenedFriendlySquares = new ArrayList<>();
        List<String> undefendedFriendlyPieces = new ArrayList<>();

        int destIdx = recommendedMove.to().index();

        for (int sqIdx = 0; sqIdx < 64; sqIdx++) {
            Square sq = Square.of(sqIdx);
            Piece afterPiece = posAfter.getPiece(sqIdx);

            if (beforeFriendly[sqIdx] == 0 && afterFriendly[sqIdx] > 0) {
                newlyControlled.add(sq);
            }
            if (afterPiece != null && afterPiece.getColor() == enemy && afterFriendly[sqIdx] > beforeFriendly[sqIdx]) {
                newlyThreatenedSquares.add(sq);
                newlyThreatenedPieces.add(describePieceAt(afterPiece, sq));
            }
            if (sqIdx != destIdx && beforeFriendly[sqIdx] > 0 && afterFriendly[sqIdx] == 0) {
                lostControl.add(sq);
            }
            boolean lostPriorDefenseOrUnderFire = sqIdx == destIdx
                    ? (afterEnemy[sqIdx] > 0)
                    : (beforeFriendly[sqIdx] > 0 || afterEnemy[sqIdx] > 0);
            if (afterPiece != null
                    && afterPiece.getColor() == mover
                    && afterPiece.getType() != PieceType.KING
                    && afterFriendly[sqIdx] == 0
                    && lostPriorDefenseOrUnderFire) {
                weakenedFriendlySquares.add(sq);
                String note = describePieceAt(afterPiece, sq)
                        + (afterEnemy[sqIdx] > 0 ? " [đang bị đối phương nhắm tới]" : " [không còn quân bảo vệ]");
                undefendedFriendlyPieces.add(note);
            }
        }

        newlyControlled.sort(strategicSquareComparator(mover));
        newlyThreatenedSquares.sort(Comparator.comparingInt(
                (Square s) -> pieceValueAt(posAfter, s)).reversed());
        lostControl.sort(strategicSquareComparator(mover));

        PvTrace pvTrace = tracePvMoves(posBefore, recommendedMove, pvUci, 6);
        OpeningBook.OpeningContext openingCtx = OpeningBook.inspectGame(startFen, gameMoves);
        String openingName = (openingCtx != null && !"Thế khởi đầu chuẩn".equals(openingCtx.currentOpeningName())
                && !"Khai cuộc tự do".equals(openingCtx.currentOpeningName()))
                ? openingCtx.currentOpeningName()
                : null;

        boolean wasInCheck = posBefore.isInCheck(mover);
        boolean givesCheck = posAfter.isInCheck(enemy);
        boolean isSacrifice = SacrificeDetector.isMaterialSacrifice(posBefore, recommendedMove, posAfter);
        String planType = classifyPlanType(wasInCheck, givesCheck, isSacrifice, recommendedMove, newlyThreatenedSquares, evalSummary);
        String targetZone = detectBoardSector(recommendedMove.to(), newlyControlled, newlyThreatenedSquares, mover);

        List<String> branches = new ArrayList<>();
        if (pvTrace.opponentReplySan != null) {
            String mainBranch = "Nhánh chính — Nếu đối thủ đỡ/đáp trả bằng " + pvTrace.opponentReplySan
                    + (pvTrace.playerFollowUpSan != null
                    ? (" → bạn tiếp tục đi " + pvTrace.playerFollowUpSan + " để giữ nhịp chủ động.")
                    : " → củng cố thêm lực lượng vào trung tâm.");
            branches.add(mainBranch);
        }
        if (extraOpponentBranches != null) {
            branches.addAll(extraOpponentBranches);
        }

        List<String> recentSan = extractRecentSan(gameMoves, 8);
        String lastOpponentSan = (gameMoves != null && !gameMoves.isEmpty())
                ? gameMoves.getLast().san()
                : null;

        return new PositionDelta(
                fenBefore,
                mover,
                fullmoveNumber,
                recommendedMove,
                recommendedSan,
                recommendedMove.toUci(),
                pvTrace.pvSan,
                evalSummary != null ? evalSummary : "Cân bằng",
                openingName,
                openingCtx,
                planType,
                targetZone,
                List.copyOf(branches),
                pvTrace.opponentReplyUci,
                pvTrace.playerFollowUpUci,
                lastOpponentSan,
                recentSan,
                List.copyOf(directControlled),
                List.copyOf(newlyControlled),
                List.copyOf(newlyThreatenedPieces),
                List.copyOf(newlyThreatenedSquares),
                recommendedMove.from(),
                List.copyOf(lostControl),
                List.copyOf(undefendedFriendlyPieces),
                List.copyOf(weakenedFriendlySquares),
                usedStockfish,
                pvUci != null ? List.copyOf(pvUci) : List.of()
        );
    }

    private static String classifyPlanType(
            boolean wasInCheck,
            boolean givesCheck,
            boolean isSacrifice,
            Move move,
            List<Square> newlyThreatened,
            String evalSummary
    ) {
        if (wasInCheck || (evalSummary != null && (evalSummary.contains("kém thế") || evalSummary.contains("lép vế")))) {
            return "PHÒNG THỦ & PHẢN KÍCH";
        }
        if (isSacrifice) {
            return "GIĂNG BẪY & ĐỘT PHÁ";
        }
        if (givesCheck || move.isCapture() || newlyThreatened.size() >= 2) {
            return "TẤN CÔNG DỒN DẬP";
        }
        return "CHIẾN LƯỢC CHIẾM VỊ TRÍ";
    }

    private static String detectBoardSector(
            Square dest,
            List<Square> newlyControlled,
            List<Square> newlyThreatened,
            Color mover
    ) {
        int kingSideWeight = 0;
        int centerWeight = 0;
        int queenSideWeight = 0;

        List<Square> sample = new ArrayList<>();
        sample.add(dest);
        sample.addAll(newlyThreatened);
        for (int i = 0; i < Math.min(4, newlyControlled.size()); i++) {
            sample.add(newlyControlled.get(i));
        }

        for (Square sq : sample) {
            int f = sq.file();
            int r = sq.rank();
            if (f >= 2 && f <= 5 && r >= 2 && r <= 5) {
                centerWeight += 2;
            }
            if (f >= 5) {
                kingSideWeight += 2;
            } else if (f <= 2) {
                queenSideWeight += 2;
            }
        }

        String campNote = (mover == Color.WHITE && dest.rank() >= 4) || (mover == Color.BLACK && dest.rank() <= 3)
                ? " (bên phần sân đối phương)"
                : "";
        if (kingSideWeight > centerWeight && kingSideWeight >= queenSideWeight) {
            return "Cánh Vua (cột f–g–h)" + campNote;
        }
        if (queenSideWeight > centerWeight && queenSideWeight > kingSideWeight) {
            return "Cánh Hậu (cột a–b–c)" + campNote;
        }
        return "Khu vực Trung tâm (cột d–e)" + campNote;
    }

    /**
     * Chọn nước đi hợp lệ theo heuristic an toàn khi máy người dùng không cài Stockfish.
     */
    public static Move pickHeuristicFallbackMove(Position pos) {
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        if (legal.isEmpty()) {
            return null;
        }
        Color mover = pos.getSideToMove();
        Color enemy = mover.opposite();
        Move best = legal.getFirst();
        int bestScore = Integer.MIN_VALUE;

        for (Move m : legal) {
            int score = 0;
            Piece moving = pos.getPiece(m.from());
            int moverVal = moving != null ? moving.getType().getMaterialValue() : 1;

            Piece captured = m.flag() == MoveFlag.EN_PASSANT
                    ? Piece.of(enemy, PieceType.PAWN)
                    : pos.getPiece(m.to());
            if (captured != null) {
                score += captured.getType().getMaterialValue() * 120;
            }
            if (m.isPromotion() && m.promotion() != null) {
                score += m.promotion().getMaterialValue() * 100;
            }
            if (m.flag() == MoveFlag.CASTLE_KING_SIDE || m.flag() == MoveFlag.CASTLE_QUEEN_SIDE) {
                score += 65;
            }

            Position copy = pos.copy();
            copy.makeMove(m);
            if (copy.isInCheck(enemy)) {
                score += 45;
            }
            if (copy.isSquareAttacked(m.to().index(), enemy)) {
                boolean defended = copy.isSquareAttacked(m.to().index(), mover);
                score -= moverVal * (defended ? 55 : 115);
            }
            score += centerProximityScore(m.to(), mover);

            if (score > bestScore) {
                bestScore = score;
                best = m;
            }
        }
        return best;
    }

    private static int[] computeControlMap(Position pos, Color controller) {
        int[] counts = new int[64];
        for (int sq = 0; sq < 64; sq++) {
            Piece p = pos.getPiece(sq);
            if (p == null || p.getColor() != controller) {
                continue;
            }
            for (Square target : computePieceAttackedSquares(pos, sq)) {
                counts[target.index()]++;
            }
        }
        return counts;
    }

    private static List<Square> computePieceAttackedSquares(Position pos, int sqIndex) {
        Piece p = pos.getPiece(sqIndex);
        if (p == null) {
            return List.of();
        }
        List<Square> targets = new ArrayList<>(14);
        int f = sqIndex & 7;
        int r = sqIndex >>> 3;

        switch (p.getType()) {
            case PAWN -> {
                int nr = p.getColor() == Color.WHITE ? r + 1 : r - 1;
                if (nr >= 0 && nr < 8) {
                    if (f > 0) targets.add(Square.of(f - 1, nr));
                    if (f < 7) targets.add(Square.of(f + 1, nr));
                }
            }
            case KNIGHT -> {
                for (int[] d : KNIGHT_DELTAS) {
                    int nf = f + d[0];
                    int nr = r + d[1];
                    if (Square.isValid(nf, nr)) {
                        targets.add(Square.of(nf, nr));
                    }
                }
            }
            case KING -> {
                for (int[] d : KING_DELTAS) {
                    int kf = f + d[0];
                    int kr = r + d[1];
                    if (Square.isValid(kf, kr)) {
                        targets.add(Square.of(kf, kr));
                    }
                }
            }
            case BISHOP -> traceSlidingRays(pos, f, r, DIAGONAL_DIRS, targets);
            case ROOK -> traceSlidingRays(pos, f, r, ORTHOGONAL_DIRS, targets);
            case QUEEN -> {
                traceSlidingRays(pos, f, r, ORTHOGONAL_DIRS, targets);
                traceSlidingRays(pos, f, r, DIAGONAL_DIRS, targets);
            }
        }
        return targets;
    }

    private static void traceSlidingRays(Position pos, int startF, int startR, int[][] dirs, List<Square> out) {
        for (int[] d : dirs) {
            int nf = startF + d[0];
            int nr = startR + d[1];
            while (Square.isValid(nf, nr)) {
                Square sq = Square.of(nf, nr);
                out.add(sq);
                if (pos.getPiece(sq) != null) {
                    break;
                }
                nf += d[0];
                nr += d[1];
            }
        }
    }

    private record PvTrace(
            List<String> pvSan,
            String opponentReplySan,
            String opponentReplyUci,
            String playerFollowUpSan,
            String playerFollowUpUci
    ) {
    }

    private static PvTrace tracePvMoves(Position posBefore, Move firstMove, List<String> pvUci, int maxPlies) {
        List<String> out = new ArrayList<>(maxPlies);
        Position cursor = posBefore.copy();
        out.add(San.toSan(cursor, firstMove));
        cursor.makeMove(firstMove);

        String oppSan = null;
        String oppUci = null;
        String followSan = null;
        String followUci = null;

        if (pvUci != null && !pvUci.isEmpty()) {
            int startIdx = pvUci.getFirst().equalsIgnoreCase(firstMove.toUci()) ? 1 : 0;
            for (int i = startIdx; i < pvUci.size() && out.size() < maxPlies; i++) {
                Move next = MoveGenerator.findLegalMoveByUci(cursor, pvUci.get(i));
                if (next == null) {
                    break;
                }
                String san = San.toSan(cursor, next);
                if (out.size() == 1) {
                    oppSan = san;
                    oppUci = next.toUci();
                } else if (out.size() == 2) {
                    followSan = san;
                    followUci = next.toUci();
                }
                out.add(san);
                cursor.makeMove(next);
            }
        }
        return new PvTrace(List.copyOf(out), oppSan, oppUci, followSan, followUci);
    }

    private static List<String> extractRecentSan(List<PlayedMove> moves, int maxCount) {
        if (moves == null || moves.isEmpty()) {
            return List.of();
        }
        int from = Math.max(0, moves.size() - maxCount);
        List<String> res = new ArrayList<>(moves.size() - from);
        for (int i = from; i < moves.size(); i++) {
            PlayedMove pm = moves.get(i);
            int moveNum = ((pm.ply() - 1) / 2) + 1;
            String prefix = pm.side() == Color.WHITE ? (moveNum + ".") : (moveNum + "...");
            res.add(prefix + pm.san());
        }
        return res;
    }

    private static Comparator<Square> strategicSquareComparator(Color mover) {
        return Comparator.comparingInt((Square sq) -> centerProximityScore(sq, mover)).reversed();
    }

    private static int centerProximityScore(Square sq, Color mover) {
        double fileDist = Math.abs(sq.file() - 3.5);
        double rankDist = Math.abs(sq.rank() - 3.5);
        int centerScore = (int) Math.round((7.0 - (fileDist + rankDist)) * 10);
        int forwardBonus = mover == Color.WHITE ? sq.rank() * 3 : (7 - sq.rank()) * 3;
        return centerScore + forwardBonus;
    }

    private static int pieceValueAt(Position pos, Square sq) {
        Piece p = pos.getPiece(sq);
        return p != null ? p.getType().getMaterialValue() : 0;
    }

    private static String describePieceAt(Piece p, Square sq) {
        return p.getType().getVietnameseName() + " " + p.getColor().getVietnameseName()
                + " (" + sq.toAlgebraic() + ")";
    }
}
