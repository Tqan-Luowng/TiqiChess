package com.tiqi.tiqichess.analysis;

import java.util.List;

/**
 * Mô hình **Expected Points (EP ∈ [0, 1])** và tính độ chính xác kiểu **Chess.com CAPS2**:
 * <ul>
 *   <li>Quy đổi centipawn sang Expected Points (fallback khi không có WDL của Stockfish).</li>
 *   <li>Tính độ sụt giảm Expected Points {@code ΔEP} (ép về {@code 0.0} khi trùng nước tốt nhất của Engine để tránh nhiễu chân trời).</li>
 *   <li>Tổng hợp độ chính xác cả ván bằng tổ hợp **Trung bình có trọng số biến động (Volatility-Weighted Mean)**
 *       và **Trung bình điều hòa (Harmonic Mean)** giống CAPS2 / Lichess V2.</li>
 * </ul>
 */
public final class AccuracyCalculator {
    private static final double WIN_PCT_MULTIPLIER = -0.00368208;

    private AccuracyCalculator() {
    }

    /**
     * Expected Points ({@code 0.0..1.0}) tính từ centipawn theo góc nhìn bên đi.
     */
    public static double expectedPointsFromCp(int cpFromMoverPerspective) {
        return winPercentFromCp(cpFromMoverPerspective) / 100.0;
    }

    /**
     * {@code Win% = 50 + 50 * (2 / (1 + e^(-0.00368208 * cp)) - 1)} ∈ [0, 100].
     */
    public static double winPercentFromCp(int cpFromMoverPerspective) {
        int clampedCp = Math.clamp(cpFromMoverPerspective, -10_000, 10_000);
        double pct = 50.0 + 50.0 * (2.0 / (1.0 + Math.exp(WIN_PCT_MULTIPLIER * clampedCp)) - 1.0);
        return Math.clamp(pct, 0.0, 100.0);
    }

    /**
     * Độ sụt giảm Expected Points {@code ΔEP ∈ [0.0, 1.0]} theo góc nhìn bên đi.
     * Nếu nước đi trùng nước tốt nhất của Engine ({@code isBestMove = true}), luôn trả về {@code 0.0}.
     */
    public static double expectedPointsLoss(double epBeforeForMover, double epAfterForMover, boolean isBestMove) {
        if (isBestMove) {
            return 0.0;
        }
        return Math.clamp(epBeforeForMover - epAfterForMover, 0.0, 1.0);
    }

    public static double winPercentLoss(int cpBeforeForMover, int cpAfterForMover) {
        double before = winPercentFromCp(cpBeforeForMover);
        double after = winPercentFromCp(cpAfterForMover);
        return Math.max(0.0, before - after);
    }

    /**
     * Độ chính xác từng nước từ {@code ΔEP ∈ [0, 1]} (hàm mũ CAPS2 / Lichess hiệu chỉnh):
     * {@code ΔEP = 0 → 100%}, {@code 0.02 → 91.4%}, {@code 0.05 → 79.8%}, {@code 0.10 → 63.6%}, {@code 0.20 → 40.0%}.
     */
    public static double moveAccuracyFromEpLoss(double epLoss) {
        return moveAccuracy(Math.max(0.0, epLoss) * 100.0);
    }

    public static double moveAccuracy(double winPctLoss) {
        if (winPctLoss <= 0.0001) {
            return 100.0;
        }
        double raw = 103.1668 * Math.exp(-0.04354 * Math.max(0.0, winPctLoss)) - 3.1669;
        return Math.clamp(raw, 0.0, 100.0);
    }

    /**
     * Tổng hợp Accuracy cả ván theo mô hình **CAPS2 Hybrid** (50% Volatility-Weighted Mean + 50% Harmonic Mean):
     * những nước đi ở giai đoạn căng thẳng có trọng số lớn hơn và Blunder kéo điểm thực tế hơn.
     *
     * @param moveAccuracies   Danh sách điểm chính xác (0..100) của các nước thuộc một bên
     * @param whiteEpSeries    Chuỗi Expected Points (0..1) của cả ván tại từng ply tương ứng (hoặc cùng cỡ với {@code moveAccuracies})
     */
    public static double gameAccuracyCaps2(List<Double> moveAccuracies, List<Double> whiteEpSeries) {
        if (moveAccuracies == null || moveAccuracies.isEmpty()) {
            return 100.0;
        }
        int n = moveAccuracies.size();
        if (n == 1) {
            return round1(moveAccuracies.getFirst());
        }

        // 1. Volatility-Weighted Mean (cửa sổ trượt bán kính 2 nước)
        double weightedSum = 0.0;
        double totalWeight = 0.0;
        for (int i = 0; i < n; i++) {
            double weight = 1.0;
            if (whiteEpSeries != null && whiteEpSeries.size() == n) {
                weight = computeWindowVolatility(whiteEpSeries, i);
            }
            weightedSum += moveAccuracies.get(i) * weight;
            totalWeight += weight;
        }
        double weightedMean = totalWeight > 0 ? (weightedSum / totalWeight) : 100.0;

        // 2. Harmonic Mean (có sàn 2.0 để tránh chia 0 khi 1 nước đạt 0%)
        double invSum = 0.0;
        for (double acc : moveAccuracies) {
            invSum += 1.0 / Math.max(2.0, acc);
        }
        double harmonicMean = n / invSum;

        // 3. Tổ hợp CAPS2 (55% Weighted + 45% Harmonic) khớp thang điểm phổ biến 60%–95% của Chess.com
        double combined = 0.55 * weightedMean + 0.45 * harmonicMean;
        return round1(Math.clamp(combined, 0.0, 100.0));
    }

    /** Giữ phương thức cũ để tương thích ngược. */
    public static double gameAccuracy(List<Double> moveAccuracies) {
        return gameAccuracyCaps2(moveAccuracies, null);
    }

    private static double computeWindowVolatility(List<Double> epSeries, int center) {
        int start = Math.max(0, center - 2);
        int end = Math.min(epSeries.size() - 1, center + 2);
        int count = end - start + 1;
        if (count <= 1) {
            return 1.0;
        }
        double mean = 0.0;
        for (int i = start; i <= end; i++) {
            mean += epSeries.get(i) * 100.0;
        }
        mean /= count;

        double var = 0.0;
        for (int i = start; i <= end; i++) {
            double diff = epSeries.get(i) * 100.0 - mean;
            var += diff * diff;
        }
        double stdDev = Math.sqrt(var / count);
        return Math.clamp(stdDev, 0.5, 12.0);
    }

    private static double round1(double val) {
        return Math.round(val * 10.0) / 10.0;
    }
}
