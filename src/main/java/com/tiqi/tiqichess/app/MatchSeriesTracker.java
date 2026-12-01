package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.GameResult;

import java.util.Locale;

/**
 * Quản lý tỉ số loạt đấu nhiều ván liên tiếp (Match Series Scoreboard) và tự động luân phiên màu quân:
 * <ul>
 *   <li>Bắt đầu ván mới từ Sảnh chính ({@code HomeScreen}) sẽ đặt lại về Ván 1, tỉ số {@code 0 – 0}.</li>
 *   <li>Mỗi lần kết thúc ván và bấm <strong>Đấu lại</strong>: ghi nhận điểm ván vừa xong
 *       (Thắng {@code +1}, Hòa {@code +0.5}, Thua {@code +0}), tăng số thứ tự ván và tự động đổi phe Trắng ↔ Đen.</li>
 *   <li>Điểm của ván hiện tại được tính động từ {@link Game#getResult()}, nên nếu người chơi bấm {@code Lùi} (Undo)
 *       sau khi bị chiếu hết thì tỉ số tự lùi về trước đó mà không bao giờ bị cộng trùng.</li>
 * </ul>
 */
public final class MatchSeriesTracker {

    public record SeriesStanding(
            int gameNumber,
            Color currentPlayerColor,
            double playerPoints,
            double opponentPoints
    ) {
        public String formattedPlayerPoints() {
            return formatPoints(playerPoints);
        }

        public String formattedOpponentPoints() {
            return formatPoints(opponentPoints);
        }

        public String formattedScoreLine() {
            return formattedPlayerPoints() + " – " + formattedOpponentPoints();
        }
    }

    private int gameNumber = 1;
    private Color currentPlayerColor = Color.WHITE;
    private double completedPlayerPoints = 0.0;
    private double completedOpponentPoints = 0.0;

    public void resetSeries(Color initialPlayerColor) {
        this.gameNumber = 1;
        this.currentPlayerColor = initialPlayerColor != null ? initialPlayerColor : Color.WHITE;
        this.completedPlayerPoints = 0.0;
        this.completedOpponentPoints = 0.0;
    }

    public int getGameNumber() {
        return gameNumber;
    }

    public Color getCurrentPlayerColor() {
        return currentPlayerColor;
    }

    public Color peekNextRematchColor() {
        return currentPlayerColor.opposite();
    }

    public SeriesStanding getStanding(Game currentGame) {
        double pDelta = 0.0;
        double oDelta = 0.0;
        if (currentGame != null && currentGame.isOver()) {
            GameResult res = currentGame.getResult();
            if (res == GameResult.WHITE_WIN) {
                if (currentPlayerColor == Color.WHITE) pDelta = 1.0;
                else oDelta = 1.0;
            } else if (res == GameResult.BLACK_WIN) {
                if (currentPlayerColor == Color.BLACK) pDelta = 1.0;
                else oDelta = 1.0;
            } else if (res == GameResult.DRAW) {
                pDelta = 0.5;
                oDelta = 0.5;
            }
        }
        return new SeriesStanding(
                gameNumber,
                currentPlayerColor,
                completedPlayerPoints + pDelta,
                completedOpponentPoints + oDelta
        );
    }

    public double pointsForBoardSide(Color boardSide, Game currentGame) {
        SeriesStanding standing = getStanding(currentGame);
        return boardSide == currentPlayerColor ? standing.playerPoints() : standing.opponentPoints();
    }

    /**
     * Chốt điểm của ván vừa kết thúc, tăng số ván lên +1 và đảo màu quân {@code WHITE <-> BLACK} cho ván Đấu lại.
     */
    public Color advanceToRematch(Game finishedGame) {
        SeriesStanding afterGame = getStanding(finishedGame);
        this.completedPlayerPoints = afterGame.playerPoints();
        this.completedOpponentPoints = afterGame.opponentPoints();
        this.gameNumber++;
        this.currentPlayerColor = this.currentPlayerColor.opposite();
        return this.currentPlayerColor;
    }

    public static String formatPoints(double points) {
        if (Math.abs(points - Math.rint(points)) < 1e-6) {
            return String.valueOf(Math.round(points));
        }
        return String.format(Locale.US, "%.1f", points);
    }
}
