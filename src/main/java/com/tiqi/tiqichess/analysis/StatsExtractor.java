package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.PlayedMove;

import java.util.List;

/**
 * Trích xuất các chỉ số hành động của người chơi từ danh sách nước đi (mục 9.1 Spec):
 * chiếu / bị chiếu, nhập thành (cánh & nước thứ mấy), mất hậu vs đổi hậu (trong vòng 2 ply),
 * phong cấp, và số lượng Blunder/Mistake/Inaccuracy sau khi phân tích.
 */
public final class StatsExtractor {
    private StatsExtractor() {
    }

    public static GameStatsSummary extract(
            List<PlayedMove> moves,
            Color playerColor,
            List<AnalyzedMove> analyzedMoves
    ) {
        int checksGiven = 0;
        int checksReceived = 0;
        int capturesMade = 0;
        int piecesLost = 0;
        Character castleSide = null;
        Integer castlePly = null;
        int promotions = 0;

        Integer playerQueenCapturedPly = null;
        Integer opponentQueenCapturedPly = null;

        for (PlayedMove pm : moves) {
            boolean isPlayerMove = pm.side() == playerColor;
            if (isPlayerMove) {
                if (pm.check()) {
                    checksGiven++;
                }
                if (pm.capturedPiece() != null) {
                    capturesMade++;
                    if (pm.capturedPiece().getType() == PieceType.QUEEN && opponentQueenCapturedPly == null) {
                        opponentQueenCapturedPly = pm.ply();
                    }
                }
                if (pm.castleSide() != null && castleSide == null) {
                    castleSide = pm.castleSide();
                    castlePly = pm.ply();
                }
                if (pm.promotionChar() != null) {
                    promotions++;
                }
            } else {
                if (pm.check()) {
                    checksReceived++;
                }
                if (pm.capturedPiece() != null) {
                    piecesLost++;
                    if (pm.capturedPiece().getType() == PieceType.QUEEN && playerQueenCapturedPly == null) {
                        playerQueenCapturedPly = pm.ply();
                    }
                }
            }
        }

        boolean queenLost = false;
        Integer queenLostPly = null;
        boolean queenTraded = false;

        if (playerQueenCapturedPly != null) {
            if (opponentQueenCapturedPly != null && Math.abs(playerQueenCapturedPly - opponentQueenCapturedPly) <= 2) {
                queenTraded = true;
            } else {
                queenLost = true;
                queenLostPly = playerQueenCapturedPly;
            }
        } else if (opponentQueenCapturedPly != null) {
            // Hậu đối phương bị ăn còn Hậu người chơi vẫn an toàn
            queenTraded = false;
        }

        int blunders = 0;
        int mistakes = 0;
        int inaccuracies = 0;
        Integer firstBlunderPly = null;

        if (analyzedMoves != null) {
            for (AnalyzedMove am : analyzedMoves) {
                if (am.playedMove().side() != playerColor || am.classification() == null) {
                    continue;
                }
                switch (am.classification()) {
                    case BLUNDER -> {
                        blunders++;
                        if (firstBlunderPly == null) {
                            firstBlunderPly = am.playedMove().ply();
                        }
                    }
                    case MISTAKE -> mistakes++;
                    case INACCURACY -> inaccuracies++;
                    default -> {
                    }
                }
            }
        }

        return new GameStatsSummary(
                checksGiven,
                checksReceived,
                capturesMade,
                piecesLost,
                queenLost,
                queenLostPly,
                queenTraded,
                castleSide,
                castlePly,
                promotions,
                blunders,
                mistakes,
                inaccuracies,
                firstBlunderPly
        );
    }
}
