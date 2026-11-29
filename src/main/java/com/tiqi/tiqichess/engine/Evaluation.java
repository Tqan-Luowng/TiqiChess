package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.analysis.AccuracyCalculator;
import com.tiqi.tiqichess.core.Color;

import java.util.List;
import java.util.Locale;

/**
 * Kết quả đánh giá một thế cờ từ {@link Engine}, chuẩn hóa về **góc nhìn bên Trắng**.
 * Hỗ trợ đầy đủ danh sách {@code MultiPV 1..N} ({@link CandidateLine}), dòng tốt thứ 2,
 * và **Expected Points ({@code 0.0..1.0})** đọc trực tiếp từ {@code UCI_ShowWDL} của Stockfish 19.
 */
public record Evaluation(
        int whiteScoreCp,
        Integer whiteMateIn,
        String bestMoveUci,
        List<String> pvUci,
        Integer secondWhiteScoreCp,
        Integer secondWhiteMateIn,
        Double whiteExpectedPoints,
        Double secondWhiteExpectedPoints,
        List<CandidateLine> candidateLines
) {
    public static final int MATE_EQUIVALENT_CP = 10_000;

    /**
     * Một dòng ứng viên {@code MultiPV} đã chuẩn hóa điểm về góc nhìn Trắng.
     */
    public record CandidateLine(
            int multipvRank,
            String moveUci,
            int whiteCp,
            Integer whiteMate,
            Double whiteExpectedPoints,
            List<String> pv
    ) {
        public CandidateLine {
            pv = pv != null ? List.copyOf(pv) : List.of();
        }

        public Integer mateInFor(Color perspective) {
            if (whiteMate == null) {
                return null;
            }
            return perspective == Color.WHITE ? whiteMate : -whiteMate;
        }

        public int effectiveCpFor(Color perspective) {
            Integer mate = mateInFor(perspective);
            if (mate != null) {
                if (mate > 0) {
                    return MATE_EQUIVALENT_CP - Math.min(99, mate) * 10;
                } else if (mate < 0) {
                    return -MATE_EQUIVALENT_CP + Math.min(99, -mate) * 10;
                }
            }
            return perspective == Color.WHITE ? whiteCp : -whiteCp;
        }
    }

    public Evaluation {
        pvUci = pvUci != null ? List.copyOf(pvUci) : List.of();
        candidateLines = candidateLines != null ? List.copyOf(candidateLines) : List.of();
    }

    public Evaluation(
            int whiteScoreCp,
            Integer whiteMateIn,
            String bestMoveUci,
            List<String> pvUci,
            Integer secondWhiteScoreCp,
            Integer secondWhiteMateIn,
            Double whiteExpectedPoints,
            Double secondWhiteExpectedPoints
    ) {
        this(
                whiteScoreCp, whiteMateIn, bestMoveUci, pvUci,
                secondWhiteScoreCp, secondWhiteMateIn,
                whiteExpectedPoints, secondWhiteExpectedPoints,
                List.of()
        );
    }

    public Evaluation(
            int whiteScoreCp,
            Integer whiteMateIn,
            String bestMoveUci,
            List<String> pvUci,
            Integer secondWhiteScoreCp,
            Integer secondWhiteMateIn
    ) {
        this(whiteScoreCp, whiteMateIn, bestMoveUci, pvUci, secondWhiteScoreCp, secondWhiteMateIn, null, null, List.of());
    }

    public int scoreCpFor(Color perspective) {
        return perspective == Color.WHITE ? whiteScoreCp : -whiteScoreCp;
    }

    public Integer mateInFor(Color perspective) {
        if (whiteMateIn == null) {
            return null;
        }
        return perspective == Color.WHITE ? whiteMateIn : -whiteMateIn;
    }

    /**
     * Điểm centipawn hiệu dụng từ góc nhìn {@code perspective} (quy đổi mate thành ±10000 cp).
     */
    public int effectiveCpFor(Color perspective) {
        Integer mate = mateInFor(perspective);
        if (mate != null) {
            if (mate > 0) {
                return MATE_EQUIVALENT_CP - Math.min(99, mate) * 10;
            } else if (mate < 0) {
                return -MATE_EQUIVALENT_CP + Math.min(99, -mate) * 10;
            }
        }
        return scoreCpFor(perspective);
    }

    public Integer secondEffectiveCpFor(Color perspective) {
        if (secondWhiteScoreCp == null && secondWhiteMateIn == null) {
            return null;
        }
        if (secondWhiteMateIn != null) {
            int mate = perspective == Color.WHITE ? secondWhiteMateIn : -secondWhiteMateIn;
            if (mate > 0) {
                return MATE_EQUIVALENT_CP - Math.min(99, mate) * 10;
            } else if (mate < 0) {
                return -MATE_EQUIVALENT_CP + Math.min(99, -mate) * 10;
            }
        }
        int cp = secondWhiteScoreCp != null ? secondWhiteScoreCp : 0;
        return perspective == Color.WHITE ? cp : -cp;
    }

    /**
     * Expected Points ({@code 0.0..1.0}) theo góc nhìn {@code perspective}:
     * ưu tiên WDL thực tế từ Stockfish {@code UCI_ShowWDL}, fallback sang hàm sigmoid khi là mate hoặc engine không trả WDL.
     */
    public double expectedPointsFor(Color perspective) {
        Integer mate = mateInFor(perspective);
        if (mate != null) {
            if (mate > 0) return 1.0;
            if (mate < 0) return 0.0;
            return scoreCpFor(perspective) > 0 ? 1.0 : (scoreCpFor(perspective) < 0 ? 0.0 : 0.5);
        }
        if (whiteExpectedPoints != null) {
            double ep = perspective == Color.WHITE ? whiteExpectedPoints : (1.0 - whiteExpectedPoints);
            return Math.clamp(ep, 0.0, 1.0);
        }
        return AccuracyCalculator.expectedPointsFromCp(effectiveCpFor(perspective));
    }

    public Double secondExpectedPointsFor(Color perspective) {
        if (secondWhiteMateIn != null) {
            int mate = perspective == Color.WHITE ? secondWhiteMateIn : -secondWhiteMateIn;
            if (mate > 0) return 1.0;
            if (mate < 0) return 0.0;
        }
        if (secondWhiteExpectedPoints != null) {
            double ep = perspective == Color.WHITE ? secondWhiteExpectedPoints : (1.0 - secondWhiteExpectedPoints);
            return Math.clamp(ep, 0.0, 1.0);
        }
        Integer secondCp = secondEffectiveCpFor(perspective);
        return secondCp != null ? AccuracyCalculator.expectedPointsFromCp(secondCp) : null;
    }

    public String formatScore() {
        if (whiteMateIn != null) {
            return (whiteMateIn > 0 ? "+M" : "-M") + Math.abs(whiteMateIn);
        }
        double pawns = whiteScoreCp / 100.0;
        return String.format(Locale.US, "%+.1f", pawns);
    }
}
