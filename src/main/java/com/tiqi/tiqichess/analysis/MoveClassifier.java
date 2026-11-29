package com.tiqi.tiqichess.analysis;

/**
 * Bộ phân loại chất lượng nước đi chuẩn **Chess.com Classification V2** dựa trên **Expected Points Lost (ΔEP ∈ [0, 1])**:
 * hỗ trợ đầy đủ 11 nhãn gồm {@code Book}, {@code Brilliant (!!)}, {@code Great (!)}, {@code Best (★)},
 * {@code Excellent}, {@code Good}, {@code Forced}, {@code Inaccuracy}, {@code Mistake}, {@code Miss}, {@code Blunder}.
 */
public final class MoveClassifier {
    public static final double GREAT_SECOND_LINE_GAP_EP = 0.10;
    public static final double BRILLIANT_MAX_EP_LOSS = 0.02;
    public static final double EXCELLENT_MAX_EP_LOSS = 0.02;
    public static final double GOOD_MAX_EP_LOSS = 0.05;
    public static final double INACCURACY_MAX_EP_LOSS = 0.10;
    public static final double MISTAKE_MAX_EP_LOSS = 0.20;
    public static final double MISS_MIN_EP_LOSS = 0.10;

    private MoveClassifier() {
    }

    /**
     * Phân loại đầy đủ theo chuẩn Chess.com Classification V2 (dùng trực tiếp Expected Points {@code 0.0..1.0}).
     */
    public static MoveClassification classifyV2(
            String playedUci,
            String bestMoveUci,
            int legalMovesCountBefore,
            double epBeforeForMover,
            double epAfterForMover,
            Double secondBestEpBeforeMover,
            Integer mateBeforeForMover,
            Integer mateAfterForMover,
            boolean isBookMove,
            boolean isMaterialSacrifice,
            MoveClassification opponentPrevClass
    ) {
        boolean isBestMove = playedUci != null
                && bestMoveUci != null
                && playedUci.trim().equalsIgnoreCase(bestMoveUci.trim());

        double epLoss = AccuracyCalculator.expectedPointsLoss(epBeforeForMover, epAfterForMover, isBestMove);

        // 1. Lý thuyết khai cuộc chuẩn (Book) nếu không mắc sai lầm lớn
        if (isBookMove && epLoss <= GOOD_MAX_EP_LOSS) {
            return MoveClassification.BOOK;
        }

        // 2. Nước bắt buộc (chỉ có duy nhất 1 nước hợp lệ)
        if (legalMovesCountBefore == 1) {
            return MoveClassification.FORCED;
        }

        // 3. Brilliant (!!): thí quân thật, độ chính xác top đầu, không phải đang thắng áp đảo từ trước và vẫn giữ thế tốt
        if (isMaterialSacrifice
                && (isBestMove || epLoss <= BRILLIANT_MAX_EP_LOSS)
                && epBeforeForMover <= 0.88
                && epAfterForMover >= 0.45) {
            boolean standsOut = secondBestEpBeforeMover == null
                    || (epBeforeForMover - secondBestEpBeforeMover) >= 0.05;
            if (standsOut) {
                return MoveClassification.BRILLIANT;
            }
        }

        // 4. Great (!): nước duy nhất cứu ván hoặc tạo đột phá (nước tốt thứ 2 kém hơn ít nhất 10% EP)
        if (isBestMove) {
            if (secondBestEpBeforeMover != null
                    && (epBeforeForMover - secondBestEpBeforeMover) >= GREAT_SECOND_LINE_GAP_EP
                    && epBeforeForMover >= 0.18
                    && secondBestEpBeforeMover <= 0.85) {
                return MoveClassification.GREAT;
            }
            return MoveClassification.BEST;
        }

        // 5. Miss (✕): bỏ lỡ chiếu hết bắt buộc hoặc bỏ lỡ cơ hội trừng phạt Mistake/Blunder ngay trước đó của đối phương
        boolean missedForcedMate = mateBeforeForMover != null && mateBeforeForMover > 0
                && (mateAfterForMover == null || mateAfterForMover <= 0)
                && epLoss >= GOOD_MAX_EP_LOSS;
        boolean opponentJustErred = opponentPrevClass == MoveClassification.BLUNDER
                || opponentPrevClass == MoveClassification.MISTAKE;
        if (missedForcedMate || (opponentJustErred && epLoss >= MISS_MIN_EP_LOSS && epBeforeForMover >= 0.55)) {
            return MoveClassification.MISS;
        }

        // 6. Tự đi vào thế bị chiếu hết bắt buộc từ thế cờ cân bằng/ưu thế -> luôn là Blunder
        boolean walkedIntoForcedMate = (mateBeforeForMover == null || mateBeforeForMover >= 0)
                && mateAfterForMover != null && mateAfterForMover < 0
                && epBeforeForMover >= 0.35;
        if (walkedIntoForcedMate || epLoss > MISTAKE_MAX_EP_LOSS) {
            return MoveClassification.BLUNDER;
        }

        if (epLoss > INACCURACY_MAX_EP_LOSS) {
            return MoveClassification.MISTAKE;
        }
        if (epLoss > GOOD_MAX_EP_LOSS) {
            return MoveClassification.INACCURACY;
        }
        if (epLoss > EXCELLENT_MAX_EP_LOSS) {
            return MoveClassification.GOOD;
        }
        return MoveClassification.EXCELLENT;
    }

    /**
     * Quá tải tiện ích quy đổi từ điểm centipawn (giữ tương thích với các unit test dựa trên cp).
     */
    public static MoveClassification classify(
            String playedUci,
            String bestMoveUci,
            int legalMovesCountBefore,
            int cpBeforeForMover,
            int cpAfterForMover,
            Integer secondBestCpBeforeMover,
            MoveClassification opponentPrevClass
    ) {
        double epBefore = AccuracyCalculator.expectedPointsFromCp(cpBeforeForMover);
        double epAfter = AccuracyCalculator.expectedPointsFromCp(cpAfterForMover);
        Double secondEp = secondBestCpBeforeMover != null
                ? AccuracyCalculator.expectedPointsFromCp(secondBestCpBeforeMover)
                : null;
        return classifyV2(
                playedUci, bestMoveUci, legalMovesCountBefore,
                epBefore, epAfter, secondEp,
                null, null, false, false, opponentPrevClass
        );
    }
}
