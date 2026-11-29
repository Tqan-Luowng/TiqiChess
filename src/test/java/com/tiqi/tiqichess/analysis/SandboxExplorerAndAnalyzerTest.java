package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SandboxExplorerAndAnalyzerTest {

    @Test
    void sandboxExplorerPlaysBothColorsNonDestructivelyAndSupportsBranching() {
        Position livePosition = Position.initial();
        String originalFen = livePosition.toFen();

        SandboxExplorer explorer = new SandboxExplorer(livePosition, "Mốc hiện tại");
        assertEquals(originalFen, explorer.getCurrentFen());
        assertFalse(explorer.canStepBack());
        assertFalse(explorer.canStepForward());

        // Người chơi tự đi thử cả quân Trắng (e4) lẫn quân Đen (e5, rồi Nf3)
        SandboxExplorer.SandboxStep s1 = explorer.playUci("e2e4");
        assertNotNull(s1);
        assertEquals("e4", s1.san());
        assertEquals(Color.WHITE, s1.mover());

        SandboxExplorer.SandboxStep s2 = explorer.playUci("e7e5");
        assertNotNull(s2);
        assertEquals("e5", s2.san());
        assertEquals(Color.BLACK, s2.mover());

        SandboxExplorer.SandboxStep s3 = explorer.playUci("g1f3");
        assertNotNull(s3);
        assertEquals("Nf3", s3.san());
        assertEquals(3, explorer.getCursor());
        assertTrue(explorer.canStepBack());
        assertFalse(explorer.canStepForward());

        // Vị trí ván thật không hề bị thay đổi
        assertEquals(originalFen, livePosition.toFen());

        // Lùi 1 nước rồi rẽ nhánh khác (d4 thay vì Nf3) -> cắt phần redo cũ
        SandboxExplorer.SandboxStep undone = explorer.stepBack();
        assertEquals("Nf3", undone.san());
        assertTrue(explorer.canStepForward());

        SandboxExplorer.SandboxStep alt = explorer.playUci("d2d4");
        assertNotNull(alt);
        assertEquals("d4", alt.san());
        assertEquals(3, explorer.getSteps().size());
        assertFalse(explorer.canStepForward());
        assertTrue(explorer.formatBranchNotation().contains("[d4]"));

        // Quay về mốc gốc
        explorer.resetToAnchor();
        assertEquals(0, explorer.getCursor());
        assertEquals(originalFen, explorer.getCurrentFen());
        assertTrue(explorer.canStepForward());
    }

    @Test
    void sandboxAnalyzerReturnsMultiPvLinesVietnameseBlunderRefutationAndUsesFenCache() {
        Position start = Position.initial();
        SandboxExplorer explorer = new SandboxExplorer(start, "Thử biến khai cuộc");
        // Giả lập nước đi thử cực yếu 1. f3 (mất lợi thế nặng cho Trắng)
        SandboxExplorer.SandboxStep weakStep = explorer.playUci("f2f3");
        assertNotNull(weakStep);

        String fenBefore = weakStep.fenBefore();
        String fenAfter = weakStep.fenAfter();

        Evaluation evalBefore = new Evaluation(
                35, null, "e2e4", List.of("e2e4", "e7e5", "g1f3"),
                25, null, 0.54, 0.52,
                List.of(
                        new Evaluation.CandidateLine(1, "e2e4", 35, null, 0.54, List.of("e2e4", "e7e5", "g1f3")),
                        new Evaluation.CandidateLine(2, "d2d4", 25, null, 0.52, List.of("d2d4", "d7d5")),
                        new Evaluation.CandidateLine(3, "g1f3", 20, null, 0.51, List.of("g1f3", "g8f6"))
                )
        );
        Evaluation evalAfter = new Evaluation(
                -260, null, "e7e5", List.of("e7e5", "g2g4", "d8h4"),
                -140, null, 0.22, 0.34,
                List.of(
                        new Evaluation.CandidateLine(1, "e7e5", -260, null, 0.22, List.of("e7e5", "g2g4", "d8h4")),
                        new Evaluation.CandidateLine(2, "d7d5", -140, null, 0.34, List.of("d7d5", "d2d4")),
                        new Evaluation.CandidateLine(3, "c7c5", -110, null, 0.37, List.of("c7c5", "e2e4"))
                )
        );

        Map<String, Evaluation> canned = Map.of(fenBefore, evalBefore, fenAfter, evalAfter);
        AtomicInteger engineCalls = new AtomicInteger(0);

        Engine stubEngine = stubEngine(pos -> {
            engineCalls.incrementAndGet();
            Evaluation e = canned.get(pos.toFen());
            assertNotNull(e, "Unexpected FEN queried: " + pos.toFen());
            return e;
        });

        try (SandboxAnalyzer analyzer = new SandboxAnalyzer(() -> Optional.of(stubEngine))) {
            SandboxAnalyzer.SandboxAnalysis result = analyzer.analyzeSync(1L, fenAfter, weakStep);
            assertTrue(result.engineAvailable());
            assertEquals(3, result.lines().size(), "Must return all 3 MultiPV lines from Stockfish");
            assertEquals("e5", result.lines().get(0).firstMoveSan());
            assertEquals("1... e5 2. g4 Qh4#", result.lines().get(0).formattedLine());
            assertEquals("-2.6", result.evalBadge());
            assertEquals(MoveClassification.BLUNDER, result.testedMoveClass());
            assertTrue(result.verdictTitle().contains("f3"));
            assertTrue(result.tacticalSummary().contains("e5"), "Refutation summary must name Stockfish's counter move");
            assertTrue(result.tacticalSummary().contains("e4"), "Refutation summary must name best prior move");
            assertEquals(2, engineCalls.get(), "First call analyses targetFen and fenBefore");

            // Chạy lại đúng thế cờ đó phải lấy từ FEN cache (0 lần gọi engine thêm!)
            SandboxAnalyzer.SandboxAnalysis cachedResult = analyzer.analyzeSync(2L, fenAfter, weakStep);
            assertEquals(2, engineCalls.get(), "Repeated analysis on same FEN must hit cache");
            assertEquals(result.evalBadge(), cachedResult.evalBadge());
        }
    }

    @Test
    void sandboxAnalyzerDetectsCheckmatePositionWithoutCallingEngine() {
        // Fool's mate: 1. f3 e5 2. g4 Qh4#
        Position checkmated = Fen.parse("rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3");
        AtomicInteger calls = new AtomicInteger(0);
        Engine neverCalled = stubEngine(pos -> {
            calls.incrementAndGet();
            return null;
        });

        try (SandboxAnalyzer analyzer = new SandboxAnalyzer(() -> Optional.of(neverCalled))) {
            SandboxAnalyzer.SandboxAnalysis res = analyzer.analyzeSync(1L, checkmated.toFen(), null);
            assertEquals(0, calls.get());
            assertEquals("-#", res.evalBadge());
            assertTrue(res.verdictTitle().contains("Chiếu hết"));
            assertTrue(res.lines().isEmpty());
        }
    }

    private static Engine stubEngine(java.util.function.Function<Position, Evaluation> analyser) {
        return new Engine() {
            @Override
            public void newGame() {
            }

            @Override
            public void configure(com.tiqi.tiqichess.engine.BotLevel level) {
            }

            @Override
            public com.tiqi.tiqichess.core.Move bestMove(Position pos, SearchLimit limit) {
                return null;
            }

            @Override
            public Evaluation analyse(Position position, SearchLimit limit) {
                return analyser.apply(position);
            }

            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public String getEngineName() {
                return "Stub-Stockfish-19";
            }

            @Override
            public void close() {
            }
        };
    }
}
