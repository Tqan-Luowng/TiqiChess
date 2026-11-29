package com.tiqi.tiqichess.coach;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.Square;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PositionDeltaExtractorTest {

    @Test
    void normalizesDeprecatedOrBlankGeminiModelIdsToHydrogen() {
        assertEquals("gemini-4-hydrogen", GeminiModelOption.normalizeId(null));
        assertEquals("gemini-4-hydrogen", GeminiModelOption.normalizeId(""));
        assertEquals("gemini-4-hydrogen", GeminiModelOption.normalizeId("gemini-2.5-flash"));
        assertEquals("gemini-4-hydrogen", GeminiModelOption.normalizeId("gemini-1.5-pro"));
        assertEquals("gemini-3.5-flash-lite", GeminiModelOption.normalizeId("gemini-3.5-flash-lite"));
        assertEquals("gemini-4-argon", GeminiModelOption.normalizeId("gemini-4-argon"));

        AppSettings s = new AppSettings();
        s.setGeminiModel("gemini-2.0-flash");
        assertEquals("gemini-4-hydrogen", s.getGeminiModel());
        assertFalse(s.hasGeminiApiKey());
        s.setGeminiApiKey("  test-key-123  ");
        assertTrue(s.hasGeminiApiKey());
        assertEquals("test-key-123", s.getGeminiApiKey());
    }

    @Test
    void extractsDiscoveredRayControlThreatenedEnemiesAndVacatedDefenses() {
        // White Rook on e1 behind White Knight on e4, White Pawn on c3 defended only by Knight e4, Black Queen on e7
        Position pos = Fen.parse("4k3/4q3/5p2/8/4N3/2P5/8/4R1K1 w - - 0 10");
        Move nf6Check = MoveGenerator.findLegalMoveByUci(pos, "e4f6");
        assertNotNull(nf6Check);

        PositionDelta delta = PositionDeltaExtractor.extract(
                pos, nf6Check, List.of("e4f6", "e8f7"), "+4.2", Fen.START_FEN, List.of(), true
        );

        assertEquals("Nxf6+", delta.recommendedMoveSan());
        assertEquals(Square.fromAlgebraic("e4"), delta.vacatedOrigin());
        // Discovered Rook ray along e-file hits e7 (Black Queen) and controls e5/e6; Knight from f6 attacks e8/d7/g8
        assertTrue(delta.newlyControlledSquares().contains(Square.fromAlgebraic("e7"))
                        || delta.newlyThreatenedSquares().contains(Square.fromAlgebraic("e7")),
                "Opening the e-file must detect newly attacked e7 square");
        assertTrue(delta.newlyThreatenedEnemyPieces().stream().anyMatch(s -> s.contains("e7")),
                "Black Queen on e7 must be listed as newly threatened");
        // Knight leaving e4 removes the sole defender of White Pawn on c3 and loses control of d2/c3/g3
        assertTrue(delta.lostControlSquares().contains(Square.fromAlgebraic("c3")));
        assertTrue(delta.undefendedFriendlyPieces().stream().anyMatch(s -> s.contains("c3")),
                "Pawn on c3 losing its sole defender must be reported");
    }

    @Test
    void heuristicFallbackPicksCaptureOrCenterDevelopmentWhenStockfishAbsent() {
        Position pos = Fen.parse("4k3/8/8/2q5/4N3/8/8/4K3 w - - 0 1");
        Move picked = PositionDeltaExtractor.pickHeuristicFallbackMove(pos);
        assertNotNull(picked);
        assertEquals("e4c5", picked.toUci(), "Fallback heuristic should prefer winning undefended Queen");
    }

    @Test
    void developingMoveDoesNotMarkDestinationAsVacatedOrWeakened() {
        // 1. e4 e5 2. Nf3 Nc6 — White plays 3. Bc4 (f1 -> c4, unattacked & undefended by other White pieces)
        Position pos = Fen.parse("r1bqkbnr/pppp1ppp/2n5/4p3/4P3/5N2/PPPP1PPP/RNBQKB1R w KQkq - 2 3");
        Move bc4 = MoveGenerator.findLegalMoveByUci(pos, "f1c4");
        assertNotNull(bc4);

        PositionDelta delta = PositionDeltaExtractor.extract(
                pos, bc4, List.of("f1c4", "g8f6"), "+0.3", Fen.START_FEN, List.of(), true
        );

        Square c4 = Square.fromAlgebraic("c4");
        assertFalse(delta.lostControlSquares().contains(c4),
                "Destination square c4 occupied by the moved Bishop must not be reported as lost control");
        assertFalse(delta.weakenedFriendlySquares().contains(c4),
                "Unattacked developed Bishop on c4 must not be flagged as weakened");
        assertTrue(delta.undefendedFriendlyPieces().stream().noneMatch(s -> s.contains("c4")),
                "Unattacked developed Bishop on c4 must not be reported as lost defense");
    }
}
