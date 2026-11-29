package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Pgn;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.data.DatabaseInitializer;
import com.tiqi.tiqichess.data.DbConnection;
import com.tiqi.tiqichess.data.GameRepository;
import com.tiqi.tiqichess.data.GameSummaryRecord;
import com.tiqi.tiqichess.data.PlayerProfile;
import com.tiqi.tiqichess.data.PlayerRepository;
import com.tiqi.tiqichess.data.StatsDashboardData;
import com.tiqi.tiqichess.data.StatsRepository;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;
import com.tiqi.tiqichess.engine.StockfishEngine;
import com.tiqi.tiqichess.engine.StockfishLocator;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử trọn vẹn hệ thống chấm điểm chuẩn Chess.com V2 (Expected Points, UCI_ShowWDL, CAPS2,
 * OpeningBook, SacrificeDetector cho Brilliant !!, 11 nhãn nước đi), trích xuất thống kê và kết nối thực tế.
 */
class AnalysisAndIntegrationTest {

    @Test
    void expectedPointsAndCaps2AccuracyBehaveCorrectly() {
        assertEquals(0.50, AccuracyCalculator.expectedPointsFromCp(0), 0.001);
        assertTrue(AccuracyCalculator.expectedPointsFromCp(300) > 0.70);
        assertTrue(AccuracyCalculator.expectedPointsFromCp(-300) < 0.30);

        // Trùng Best Move luôn có ΔEP = 0 và Accuracy = 100% bất kể nhiễu chiều sâu
        assertEquals(0.0, AccuracyCalculator.expectedPointsLoss(0.65, 0.61, true), 0.0001);
        assertEquals(100.0, AccuracyCalculator.moveAccuracyFromEpLoss(0.0), 0.01);

        // CAPS2 Harmonic + Volatility blend: một Blunder nặng kéo điểm xuống rõ rệt hơn trung bình cộng đơn thuần
        List<Double> cleanGame = List.of(100.0, 96.0, 94.0, 100.0, 92.0);
        List<Double> withBlunder = List.of(100.0, 96.0, 18.0, 100.0, 92.0);
        List<Double> epWave = List.of(0.52, 0.54, 0.56, 0.18, 0.16);
        double cleanAcc = AccuracyCalculator.gameAccuracyCaps2(cleanGame, epWave);
        double blunderAcc = AccuracyCalculator.gameAccuracyCaps2(withBlunder, epWave);
        assertTrue(cleanAcc > 94.0);
        assertTrue(blunderAcc < 72.0, "CAPS2 phải kéo điểm xuống thực tế khi có Blunder nặng, nhận được: " + blunderAcc);
    }

    @Test
    void openingBookDetectsClassicEcoOpenings() {
        Game italian = new Game();
        italian.playSan("e4", 0);
        italian.playSan("e5", 0);
        italian.playSan("Nf3", 0);
        italian.playSan("Nc6", 0);
        italian.playSan("Bc4", 0);
        PlayedMove bc5 = italian.playSan("Bc5", 0);

        Optional<String> opening = OpeningBook.lookupOpening(bc5.fenAfter(), bc5.ply());
        assertTrue(opening.isPresent());
        assertEquals("Italian Game: Giuoco Piano", opening.get());

        Game najdorf = new Game();
        for (String san : List.of("e4", "c5", "Nf3", "d6", "d4", "cxd4", "Nxd4", "Nf6", "Nc3", "a6")) {
            najdorf.playSan(san, 0);
        }
        Optional<String> sicilian = OpeningBook.lookupOpening(najdorf.getLastMove().fenAfter(), najdorf.getLastMove().ply());
        assertTrue(sicilian.isPresent());
        assertEquals("Sicilian Defense: Najdorf", sicilian.get());
    }

    @Test
    void sacrificeDetectorIdentifiesBrilliantOperaGameQueenSacrifice() {
        // Thế cờ Opera Game (Paul Morphy 1858) ngay trước nước thí Hậu huyền thoại 16. Qb8+!! (Nxb8 17. Rd8#)
        Game opera = new Game();
        String[] prefix = {
                "e4", "e5", "Nf3", "d6", "d4", "Bg4", "dxe5", "Bxf3", "Qxf3", "dxe5",
                "Bc4", "Nf6", "Qb3", "Qe7", "Nc3", "c6", "Bg5", "b5", "Nxb5", "cxb5",
                "Bxb5+", "Nbd7", "O-O-O", "Rd8", "Rxd7", "Rxd7", "Rd1", "Qe6",
                "Bxd7+", "Nxd7"
        };
        for (String san : prefix) {
            opera.playSan(san, 0);
        }

        Position posBefore = opera.getPosition().copy();
        Move qb8 = MoveGenerator.findLegalMoveByUci(posBefore, "b3b8");
        assertNotNull(qb8);
        Position posAfter = posBefore.copy();
        posAfter.makeMove(qb8);

        assertTrue(SacrificeDetector.isMaterialSacrifice(posBefore, qb8, posAfter),
                "Nước thí Hậu Qb8+ (Mã d7 ăn được Hậu không cần mất quân) phải được nhận diện là thí vật chất");

        // Khi thế cờ chưa thắng áp đảo trước nước đi (epBefore = 0.80) và giữ thắng (epAfter = 1.00) -> BRILLIANT (!!)
        MoveClassification cls = MoveClassifier.classifyV2(
                "b3b8", "b3b8", 25,
                0.80, 1.00, 0.55,
                null, 1, false, true, null
        );
        assertEquals(MoveClassification.BRILLIANT, cls);
    }

    @Test
    void moveClassifierV2CoversAllElevenClassifications() {
        // 1. Book
        assertEquals(MoveClassification.BOOK,
                MoveClassifier.classifyV2("e2e4", "d2d4", 20, 0.52, 0.51, 0.51, null, null, true, false, null));

        // 2. Forced
        assertEquals(MoveClassification.FORCED,
                MoveClassifier.classifyV2("g1h1", "g1h1", 1, 0.25, 0.24, null, null, null, false, false, null));

        // 3. Brilliant (!!)
        assertEquals(MoveClassification.BRILLIANT,
                MoveClassifier.classifyV2("c4h7", "c4h7", 24, 0.72, 0.78, 0.52, null, null, false, true, null));

        // 4. Great (!)
        assertEquals(MoveClassification.GREAT,
                MoveClassifier.classifyV2("d1h5", "d1h5", 25, 0.76, 0.76, 0.48, null, null, false, false, null));

        // 5. Best (★)
        assertEquals(MoveClassification.BEST,
                MoveClassifier.classifyV2("e2e4", "e2e4", 20, 0.54, 0.54, 0.52, null, null, false, false, null));

        // 6. Excellent (0 < ΔEP <= 0.02)
        assertEquals(MoveClassification.EXCELLENT,
                MoveClassifier.classifyV2("g1f3", "e2e4", 20, 0.54, 0.525, 0.525, null, null, false, false, null));

        // 7. Good (0.02 < ΔEP <= 0.05)
        assertEquals(MoveClassification.GOOD,
                MoveClassifier.classifyV2("d2d3", "e2e4", 20, 0.55, 0.51, 0.51, null, null, false, false, null));

        // 8. Inaccuracy (0.05 < ΔEP <= 0.10)
        assertEquals(MoveClassification.INACCURACY,
                MoveClassifier.classifyV2("a2a3", "e2e4", 20, 0.55, 0.47, 0.47, null, null, false, false, null));

        // 9. Mistake (0.10 < ΔEP <= 0.20)
        assertEquals(MoveClassification.MISTAKE,
                MoveClassifier.classifyV2("h2h4", "e2e4", 20, 0.55, 0.40, 0.40, null, null, false, false, null));

        // 10. Miss (bỏ lỡ chiếu hết bắt buộc hoặc không phạt Blunder của đối phương)
        assertEquals(MoveClassification.MISS,
                MoveClassifier.classifyV2("a2a3", "d1h5", 20, 1.00, 0.65, 0.65, 2, null, false, false, null));
        assertEquals(MoveClassification.MISS,
                MoveClassifier.classifyV2("a2a3", "d1h5", 20, 0.82, 0.55, 0.55, null, null, false, false, MoveClassification.BLUNDER));

        // 11. Blunder (ΔEP > 0.20 hoặc tự đi vào bị chiếu hết)
        assertEquals(MoveClassification.BLUNDER,
                MoveClassifier.classifyV2("f2f3", "e2e4", 20, 0.55, 0.20, 0.20, null, null, false, false, null));
        assertEquals(MoveClassification.BLUNDER,
                MoveClassifier.classifyV2("g2g4", "e2e4", 20, 0.45, 0.00, 0.45, null, -1, false, false, null));
    }

    @Test
    void statsExtractorDistinguishesQueenTradeFromQueenLoss() {
        Game tradeGame = new Game("3qk3/8/8/8/8/8/8/3QK2R w K - 0 1");
        tradeGame.playUci("e1g1", 50);
        tradeGame.playUci("d8d1", 50);
        tradeGame.playUci("f1d1", 50);

        GameStatsSummary tradeStats = StatsExtractor.extract(tradeGame.getMoves(), Color.WHITE, null);
        assertEquals('K', tradeStats.castleSide());
        assertEquals(1, tradeStats.castlePly());
        assertTrue(tradeStats.queenTraded());
        assertFalse(tradeStats.queenLost());

        Game lostQueenGame = new Game("3qk3/8/8/8/8/8/8/3QK3 w - - 0 1");
        lostQueenGame.playUci("e1f2", 50);
        lostQueenGame.playUci("d8d1", 50);

        GameStatsSummary lostStats = StatsExtractor.extract(lostQueenGame.getMoves(), Color.WHITE, null);
        assertTrue(lostStats.queenLost());
        assertEquals(2, lostStats.queenLostPly());
        assertFalse(lostStats.queenTraded());
    }

    @Test
    void insightGeneratorEnforcesMinimumFiveGamesThreshold() {
        InsightGenerator.AggregateSnapshot tooFew = new InsightGenerator.AggregateSnapshot(
                3, 2, 0, 1, 2, 1, 1, 1,
                50.0, 8.0, 1.0, 1.0, 0.0, 0.0, 0.0, 0, 0.0, 0.0, 0.0, null
        );
        List<String> shortMsg = InsightGenerator.generateInsights(tooFew);
        assertEquals(1, shortMsg.size());
        assertTrue(shortMsg.getFirst().contains("tối thiểu 5 ván"));

        InsightGenerator.AggregateSnapshot rich = new InsightGenerator.AggregateSnapshot(
                10, 4, 1, 5, 5, 3, 5, 1,
                30.0, 11.0, 1.2, 3.5, 30.0, 40.0, 10.0,
                8, 72.4, 2.1, 3.0, 35.0
        );
        List<String> insights = InsightGenerator.generateInsights(rich);
        assertTrue(insights.size() >= 2);
        for (String line : insights) {
            String lower = line.toLowerCase();
            assertFalse(lower.contains("accuracy") || lower.contains("độ chính xác") || lower.contains("blunder"),
                    "Insights must not emit legacy Accuracy/Blunder text, got: " + line);
        }
    }

    @Test
    void stockfishWdlAndDatabaseSmokeIntegration() throws Exception {
        Optional<Path> sf = StockfishLocator.resolve("");
        if (sf.isPresent()) {
            try (StockfishEngine engine = new StockfishEngine(sf.get())) {
                assertTrue(engine.isAvailable());
                Evaluation eval = engine.analyse(Position.initial(), SearchLimit.forAnalysis(8, 0, 2));
                assertNotNull(eval.bestMoveUci());
                assertEquals(4, eval.bestMoveUci().length());
                assertNotNull(eval.whiteExpectedPoints(), "Stockfish 19 phải trả về WDL (Expected Points) khi bật UCI_ShowWDL");
                assertTrue(eval.whiteExpectedPoints() > 0.45 && eval.whiteExpectedPoints() < 0.65,
                        "Expected Points thế cờ khởi đầu phải quanh 0.50–0.58, nhận được: " + eval.whiteExpectedPoints());
            }
        }

        DatabaseInitializer.InitStatus dbStatus = DatabaseInitializer.initialize();
        assertNotNull(dbStatus.message());

        if (dbStatus.connected()) {
            PlayerRepository playerRepo = new PlayerRepository();
            GameRepository gameRepo = new GameRepository();
            StatsRepository statsRepo = new StatsRepository();

            List<PlayerProfile> profiles = playerRepo.findAll();
            assertFalse(profiles.isEmpty());
            PlayerProfile player = profiles.getFirst();

            Game g = new Game();
            long gameId = gameRepo.createGame(player.playerId(), 2, Color.WHITE, g.getStartFen());
            try {
                for (String san : List.of("e4", "e5", "Bc4", "Nc6", "Qh5", "Nf6", "Qxf7#")) {
                    PlayedMove pm = g.playSan(san, 100);
                    gameRepo.insertPlayedMove(gameId, pm);
                }

                GameStatsSummary initialStats = StatsExtractor.extract(g.getMoves(), Color.WHITE, null);
                gameRepo.finishGame(
                        gameId, Color.WHITE, g.getResult(), g.getTermination(),
                        g.getMoves().size(), Pgn.export(g, player.displayName(), "Bot Dễ", "Test"), initialStats
                );

                List<AnalyzedMove> analyzed = new ArrayList<>();
                Map<MoveClassification, Integer> wc = GameAnalysisResult.emptyCounts();
                Map<MoveClassification, Integer> bc = GameAnalysisResult.emptyCounts();
                for (PlayedMove pm : g.getMoves()) {
                    MoveClassification cls = pm.ply() <= 2 ? MoveClassification.BOOK
                            : (pm.ply() == 6 ? MoveClassification.BLUNDER : MoveClassification.BEST);
                    analyzed.add(new AnalyzedMove(pm, 20, pm.mate() ? 10000 : 30, pm.mate() ? 0 : null, pm.uci(), 0.0, 99.5, cls));
                    if (pm.side() == Color.WHITE) wc.merge(cls, 1, Integer::sum);
                    else bc.merge(cls, 1, Integer::sum);
                }
                GameAnalysisResult analysisResult = new GameAnalysisResult(analyzed, 98.6, 62.4, wc, bc);
                GameStatsSummary updatedStats = StatsExtractor.extract(g.getMoves(), Color.WHITE, analyzed);
                gameRepo.saveAnalysis(gameId, Color.WHITE, analysisResult, updatedStats);

                Optional<GameSummaryRecord> loadedSummary = gameRepo.findGameById(gameId);
                assertTrue(loadedSummary.isPresent());
                assertEquals("WIN", loadedSummary.get().playerOutcome());
                assertTrue(loadedSummary.get().isAnalyzed());

                StatsDashboardData dashboard = statsRepo.loadDashboard(player.playerId(), -1, null);
                assertTrue(dashboard.totalGames() >= 1);
            } finally {
                try (Connection conn = DbConnection.getConnection();
                     PreparedStatement del = conn.prepareStatement("DELETE FROM dbo.Games WHERE GameId = ?")) {
                    del.setLong(1, gameId);
                    del.executeUpdate();
                }
            }
        }
    }
}
