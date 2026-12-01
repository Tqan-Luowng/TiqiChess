package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Game;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MatchSeriesTrackerTest {

    @Test
    void accumulatesSeriesScoreSwapsColorsAcrossRematchesAndHandlesUndoSafely() {
        MatchSeriesTracker tracker = new MatchSeriesTracker();
        tracker.resetSeries(Color.WHITE);

        // Ván 1: Người chơi cầm Trắng, thắng bằng Scholar's Mate -> 1 - 0
        Game g1 = new Game();
        assertEquals("0 – 0", tracker.getStanding(g1).formattedScoreLine());
        assertEquals(1, tracker.getStanding(g1).gameNumber());
        assertEquals(Color.WHITE, tracker.getCurrentPlayerColor());

        g1.playSan("e4", 10);
        g1.playSan("e5", 10);
        g1.playSan("Bc4", 10);
        g1.playSan("Nc6", 10);
        g1.playSan("Qh5", 10);
        g1.playSan("Nf6", 10);
        g1.playSan("Qxf7#", 10);
        assertTrue(g1.isOver());
        assertEquals("1 – 0", tracker.getStanding(g1).formattedScoreLine());
        assertEquals(1.0, tracker.pointsForBoardSide(Color.WHITE, g1), 1e-6);
        assertEquals(0.0, tracker.pointsForBoardSide(Color.BLACK, g1), 1e-6);

        // Nếu lùi bước (Undo) rồi tiến lại (Redo) trước khi sang ván mới -> không bị cộng trùng điểm
        g1.undoLastPly();
        assertFalse(g1.isOver());
        assertEquals("0 – 0", tracker.getStanding(g1).formattedScoreLine());
        g1.playSan("Qxf7#", 10);
        assertEquals("1 – 0", tracker.getStanding(g1).formattedScoreLine());

        // Bấm Đấu lại -> sang Ván 2, tự động đổi sang cầm Đen, giữ nguyên 1 - 0
        Color g2Color = tracker.advanceToRematch(g1);
        assertEquals(Color.BLACK, g2Color);
        assertEquals(2, tracker.getGameNumber());

        Game g2 = new Game();
        assertEquals("1 – 0", tracker.getStanding(g2).formattedScoreLine());
        // Giờ người chơi cầm Đen nên dải BLACK có 1 điểm, dải WHITE (Bot) có 0 điểm
        assertEquals(1.0, tracker.pointsForBoardSide(Color.BLACK, g2), 1e-6);
        assertEquals(0.0, tracker.pointsForBoardSide(Color.WHITE, g2), 1e-6);

        // Ván 2: Hòa cờ -> tỉ số lên 1.5 – 0.5
        g2.agreeDraw();
        assertEquals("1.5 – 0.5", tracker.getStanding(g2).formattedScoreLine());

        // Bấm Đấu lại -> sang Ván 3, tự động đổi về cầm Trắng, giữ 1.5 – 0.5
        Color g3Color = tracker.advanceToRematch(g2);
        assertEquals(Color.WHITE, g3Color);
        assertEquals(3, tracker.getGameNumber());

        Game g3 = new Game();
        assertEquals("1.5 – 0.5", tracker.getStanding(g3).formattedScoreLine());

        // Ván 3: Người chơi (Trắng) xin thua -> tỉ số thành 1.5 – 1.5
        g3.resign(Color.WHITE);
        assertEquals("1.5 – 1.5", tracker.getStanding(g3).formattedScoreLine());

        // Bắt đầu trận mới từ Home -> reset về Ván 1, tỉ số 0 – 0
        tracker.resetSeries(Color.BLACK);
        assertEquals(1, tracker.getGameNumber());
        assertEquals(Color.BLACK, tracker.getCurrentPlayerColor());
        assertEquals("0 – 0", tracker.getStanding(new Game()).formattedScoreLine());
    }
}
