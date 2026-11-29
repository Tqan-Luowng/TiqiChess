package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Position;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class StockfishMultiPvAndPersonaTest {

    @Test
    void parsesMultiPvSixLinesDeduplicatesAndPreservesBackwardCompatFields() {
        List<String> uciOutput = List.of(
                "info depth 5 multipv 1 score cp 42 wdl 540 410 50 pv e2e4 e7e5 g1f3",
                "info depth 5 multipv 2 score cp 35 wdl 520 420 60 pv d2d4 d7d5 c2c4",
                "info depth 5 multipv 3 score cp 20 wdl 490 440 70 pv g1f3 d7d5",
                "info depth 5 multipv 4 score cp -15 wdl 420 450 130 pv b1c3 e7e5",
                "info depth 6 multipv 1 score cp 48 wdl 555 395 50 pv e2e4 c7c5",
                "info depth 6 multipv 2 score mate -2 pv f2f3 e7e5 g2g4 d8h4",
                "bestmove e2e4 ponder c7c5"
        );

        Evaluation eval = StockfishEngine.parseSearchOutputLines(uciOutput, Color.WHITE);
        assertEquals("e2e4", eval.bestMoveUci());
        assertEquals(48, eval.whiteScoreCp());
        assertEquals(Integer.valueOf(-2), eval.secondWhiteMateIn());
        assertEquals(4, eval.candidateLines().size());
        assertEquals("e2e4", eval.candidateLines().get(0).moveUci());
        assertEquals(48, eval.candidateLines().get(0).effectiveCpFor(Color.WHITE));
        assertTrue(eval.candidateLines().get(1).effectiveCpFor(Color.WHITE) < -9000);
    }

    @Test
    void handlesSingleForcedMoveAndBlackPerspectiveSignCorrectly() {
        List<String> blackOutput = List.of(
                "info depth 8 multipv 1 score cp 120 wdl 640 300 60 pv d8d5",
                "bestmove d8d5"
        );
        Evaluation eval = StockfishEngine.parseSearchOutputLines(blackOutput, Color.BLACK);
        assertEquals(1, eval.candidateLines().size());
        assertEquals(-120, eval.whiteScoreCp(), "+120 cp for Black side-to-move must store as -120 whiteCp");
        assertEquals(120, eval.candidateLines().getFirst().effectiveCpFor(Color.BLACK));
    }

    @Test
    void botLevelDefaultsContainBothClassicSixAndUpgradedSixPlusMaia() {
        List<BotLevel> defaults = BotLevel.defaults();
        assertEquals(14, defaults.size());
        assertEquals(6, defaults.stream().filter(BotLevel::isClassicStockfish).count());
        assertEquals(6, defaults.stream().filter(BotLevel::isUpgradedMultiPv).count());
        assertEquals(1, defaults.stream().filter(BotLevel::isMaiaLevel).count());

        BotLevel classicEasy = defaults.stream().filter(l -> l.levelId() == 2).findFirst().orElseThrow();
        assertEquals("Dễ", classicEasy.name());
        assertEquals("Skill Level=3", classicEasy.engineOptions());

        BotLevel upgradedEasy = defaults.stream().filter(l -> l.levelId() == 12).findFirst().orElseThrow();
        assertEquals("Dễ+", upgradedEasy.name());
        assertEquals(AdvancedBotProfile.ATTACKER, upgradedEasy.advancedProfile());
    }

    @Test
    void upgradedBotEngineEnforcesAntiGlitchAndOversightSamplingWithoutPersonality() {
        Position pos = Fen.parse("rnbqkbnr/ppp2ppp/4p3/3p4/3PP3/8/PPP2PPP/RNBQKBNR b KQkq - 0 3");
        List<Evaluation.CandidateLine> lines = List.of(
                new Evaluation.CandidateLine(1, "d5e4", -80, null, 0.42, List.of("d5e4")),
                new Evaluation.CandidateLine(2, "g8f6", 120, null, 0.62, List.of("g8f6")),
                new Evaluation.CandidateLine(3, "d8h4", 820, null, 0.96, List.of("d8h4")),
                new Evaluation.CandidateLine(4, "e8e7", 60, null, 0.56, List.of("e8e7"))
        );
        Engine stub = new Engine() {
            @Override public void newGame() {}
            @Override public void configure(BotLevel level) {}
            @Override public Move bestMove(Position p, SearchLimit limit) {
                return MoveGenerator.findLegalMoveByUci(p, "d5e4");
            }
            @Override public Evaluation analyse(Position p, SearchLimit limit) {
                return new Evaluation(-80, null, "d5e4", List.of("d5e4"), 120, null, 0.42, 0.62, lines);
            }
            @Override public boolean isAvailable() { return true; }
            @Override public String getEngineName() { return "Stub"; }
            @Override public void close() {}
        };

        Random rng = new Random(2026L);
        int oversightHits = 0;
        for (int i = 0; i < 120; i++) {
            Move m = UpgradedBotEngine.chooseMove(AdvancedBotProfile.NOVICE, pos, "custom", List.of(), stub, rng);
            assertNotEquals("d8h4", m.toUci(), "Không được tự thí Hậu vượt trần sai số");
            assertNotEquals("e8e7", m.toUci(), "Không được đi Vua mất nhập thành vô cớ");
            if ("g8f6".equals(m.toUci())) {
                oversightHits++;
            }
        }
        assertTrue(oversightHits >= 20, "Tập sự+ phải thực sự có lượt sơ sẩy theo Elo (actual=" + oversightHits + ")");
    }
}
