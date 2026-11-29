package com.tiqi.tiqichess.analysis;

/**
 * Bản ghi tóm tắt hành động trong một ván của phía người chơi, ánh xạ 1-1 với bảng {@code GameStats}.
 */
public record GameStatsSummary(
        int checksGiven,
        int checksReceived,
        int capturesMade,
        int piecesLost,
        boolean queenLost,
        Integer queenLostPly,
        boolean queenTraded,
        Character castleSide,
        Integer castlePly,
        int promotions,
        int blunders,
        int mistakes,
        int inaccuracies,
        Integer firstBlunderPly
) {
}
