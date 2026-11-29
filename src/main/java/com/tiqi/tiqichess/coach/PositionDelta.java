package com.tiqi.tiqichess.coach;

import com.tiqi.tiqichess.analysis.OpeningBook;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.Square;

import java.util.List;

/**
 * Hồ sơ dữ liệu bàn cờ & kịch bản đa nhánh do {@link PositionDeltaExtractor} và Stockfish trích xuất:
 * bao gồm nước chủ đạo, khu vực tác chiến gợi ý, 2 nhánh đối phó của đối thủ (chặn chính / phản công),
 * trạng thái cây khai cuộc (kèm nhánh đổi khai cuộc) và chênh lệch ô kiểm soát.
 */
public record PositionDelta(
        String fenBefore,
        Color mover,
        int fullmoveNumber,
        Move recommendedMove,
        String recommendedMoveSan,
        String recommendedMoveUci,
        List<String> pvSan,
        String evalSummary,
        String openingName,
        OpeningBook.OpeningContext openingContext,
        String suggestedPlanType,
        String suggestedTargetZone,
        List<String> opponentCounterBranches,
        String opponentBestReplyUci,
        String playerFollowUpUci,
        String lastOpponentMoveSan,
        List<String> recentSanHistory,
        List<Square> directControlledSquares,
        List<Square> newlyControlledSquares,
        List<String> newlyThreatenedEnemyPieces,
        List<Square> newlyThreatenedSquares,
        Square vacatedOrigin,
        List<Square> lostControlSquares,
        List<String> undefendedFriendlyPieces,
        List<Square> weakenedFriendlySquares,
        boolean usedStockfish,
        List<String> pvUci
) {
    public PositionDelta {
        pvUci = pvUci != null ? List.copyOf(pvUci) : List.of();
    }

    /**
     * Constructor 26 tham số giữ tương thích ngược.
     */
    public PositionDelta(
            String fenBefore,
            Color mover,
            int fullmoveNumber,
            Move recommendedMove,
            String recommendedMoveSan,
            String recommendedMoveUci,
            List<String> pvSan,
            String evalSummary,
            String openingName,
            OpeningBook.OpeningContext openingContext,
            String suggestedPlanType,
            String suggestedTargetZone,
            List<String> opponentCounterBranches,
            String opponentBestReplyUci,
            String playerFollowUpUci,
            String lastOpponentMoveSan,
            List<String> recentSanHistory,
            List<Square> directControlledSquares,
            List<Square> newlyControlledSquares,
            List<String> newlyThreatenedEnemyPieces,
            List<Square> newlyThreatenedSquares,
            Square vacatedOrigin,
            List<Square> lostControlSquares,
            List<String> undefendedFriendlyPieces,
            List<Square> weakenedFriendlySquares,
            boolean usedStockfish
    ) {
        this(
                fenBefore, mover, fullmoveNumber, recommendedMove, recommendedMoveSan, recommendedMoveUci,
                pvSan, evalSummary, openingName, openingContext, suggestedPlanType, suggestedTargetZone,
                opponentCounterBranches, opponentBestReplyUci, playerFollowUpUci, lastOpponentMoveSan,
                recentSanHistory, directControlledSquares, newlyControlledSquares,
                newlyThreatenedEnemyPieces, newlyThreatenedSquares, vacatedOrigin, lostControlSquares,
                undefendedFriendlyPieces, weakenedFriendlySquares, usedStockfish, List.of()
        );
    }

    /**
     * Constructor tương thích ngược phục vụ unit test gọn nhẹ.
     */
    public PositionDelta(
            String fenBefore,
            Color mover,
            int fullmoveNumber,
            Move recommendedMove,
            String recommendedMoveSan,
            String recommendedMoveUci,
            List<String> pvSan,
            String evalSummary,
            String openingName,
            List<String> recentSanHistory,
            List<Square> directControlledSquares,
            List<Square> newlyControlledSquares,
            List<String> newlyThreatenedEnemyPieces,
            List<Square> newlyThreatenedSquares,
            Square vacatedOrigin,
            List<Square> lostControlSquares,
            List<String> undefendedFriendlyPieces,
            List<Square> weakenedFriendlySquares,
            boolean usedStockfish
    ) {
        this(
                fenBefore, mover, fullmoveNumber, recommendedMove, recommendedMoveSan, recommendedMoveUci,
                pvSan, evalSummary, openingName, null, "CHIẾN LƯỢC VỊ TRÍ", "Khu vực trung tâm",
                List.of(), null, null, null, recentSanHistory,
                directControlledSquares, newlyControlledSquares, newlyThreatenedEnemyPieces,
                newlyThreatenedSquares, vacatedOrigin, lostControlSquares,
                undefendedFriendlyPieces, weakenedFriendlySquares, usedStockfish, List.of()
        );
    }
}
