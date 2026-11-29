package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.engine.BotLevel;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class OpeningAndLiveEvalTest {

    @Test
    void openingInspectorProvidesNextContinuationsAndSwitchBranches() {
        Game g = new Game();
        g.playSan("e4", 10);
        g.playSan("e5", 10);
        g.playSan("Nf3", 10);
        g.playSan("Nc6", 10);

        OpeningBook.OpeningContext ctx = OpeningBook.inspectGame(Fen.START_FEN, g.getMoves());
        assertTrue(ctx.inTheoryNow());
        assertFalse(ctx.nextTheoryMoves().isEmpty(), "Must suggest primary continuation after 1.e4 e5 2.Nf3 Nc6");
        assertFalse(ctx.switchOptions().isEmpty(),
                "Must offer alternative opening branches (e.g. Ruy Lopez Bb5 / Scotch d4 / Four Knights Nc3)");

        // Play 3.Bc4 Bc5 -> should show c3 (Giuoco Pianissimo/Center) AND b4 (Evans Gambit) switch!
        g.playSan("Bc4", 10);
        g.playSan("Bc5", 10);
        OpeningBook.OpeningContext italian = OpeningBook.inspectGame(Fen.START_FEN, g.getMoves());
        assertEquals("Italian Game: Giuoco Piano", italian.currentOpeningName());
        assertTrue(italian.nextTheoryMoves().size() + italian.switchOptions().size() >= 2,
                "Must expose both quiet c3 plan and Evans Gambit b4 switch");
    }

    @Test
    void liveMoveEvaluatorGradesBookBestAndBlunderMovesImmediately() {
        Game g = new Game();
        PlayedMove e4 = g.playSan("e4", 20);

        LiveMoveEvaluator evaluator = new LiveMoveEvaluator(() -> Optional.of(new Engine() {
            @Override public void newGame() {}
            @Override public void configure(BotLevel level) {}
            @Override public Move bestMove(Position pos, SearchLimit limit) {
                return MoveGenerator.generateLegalMoves(pos).getFirst();
            }
            @Override public Evaluation analyse(Position pos, SearchLimit limit) {
                // If position is before blunder, White is equal (+20cp, EP=0.52), best is g1f3; after blunder White is losing (-450cp, EP=0.10)
                boolean whiteToMove = pos.getSideToMove() == com.tiqi.tiqichess.core.Color.WHITE;
                if (whiteToMove) {
                    return new Evaluation(20, null, "g1f3", List.of("g1f3"), 10, null, 0.52, 0.50);
                }
                return new Evaluation(-450, null, "d8h4", List.of("d8h4"), -400, null, 0.10, 0.12);
            }
            @Override public boolean isAvailable() { return true; }
            @Override public String getEngineName() { return "Stub"; }
            @Override public void close() {}
        }));

        try {
            // 1. Book move returns immediately as BOOK
            LiveMoveEvaluator.LiveMoveVerdict bookVerdict = evaluator.evaluateMoveSync(e4, true, null);
            assertNotNull(bookVerdict);
            assertEquals(MoveClassification.BOOK, bookVerdict.classification());

            // 2. Non-book blunder (when out of theory) returns BLUNDER with bestMoveSan suggestion
            g.playSan("e5", 20);
            PlayedMove weirdMove = g.playSan("f3", 20);
            LiveMoveEvaluator.LiveMoveVerdict blunderVerdict = evaluator.evaluateMoveSync(weirdMove, false, null);
            assertNotNull(blunderVerdict);
            assertEquals(MoveClassification.BLUNDER, blunderVerdict.classification());
            assertEquals("Nf3", blunderVerdict.bestMoveSan());
            assertTrue(blunderVerdict.feedbackLine().contains("Nf3"));
        } finally {
            evaluator.close();
        }
    }
}
