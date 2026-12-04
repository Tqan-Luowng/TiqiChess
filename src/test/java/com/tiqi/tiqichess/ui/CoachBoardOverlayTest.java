package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.coach.CoachAdvice;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.Square;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class CoachBoardOverlayTest {

    @Test
    void mapsCoachAdviceIntoImmutableBoardOverlay() {
        CoachAdvice advice = new CoachAdvice(
                "startfen",
                "g1f3",
                "Nf3",
                Square.fromAlgebraic("g1"),
                Square.fromAlgebraic("f3"),
                Square.fromAlgebraic("f1"),
                Square.fromAlgebraic("c4"),
                "Cân bằng",
                "Phát triển Mã cánh Vua",
                "Kiểm soát e5, d4",
                "Chiếm e5, d4",
                "Rời g1",
                "Lên Tượng c4",
                List.of(Square.fromAlgebraic("e5"), Square.fromAlgebraic("d4")),
                List.of(Square.fromAlgebraic("h3")),
                List.of(Square.fromAlgebraic("e5")),
                false,
                null
        );

        CoachBoardOverlay overlay = CoachBoardOverlay.fromAdvice(advice);
        assertNotNull(overlay);
        assertEquals(Square.fromAlgebraic("g1"), overlay.primaryFrom());
        assertEquals(Square.fromAlgebraic("f3"), overlay.primaryTo());
        assertEquals(Square.fromAlgebraic("f1"), overlay.followUpFrom());
        assertEquals(Square.fromAlgebraic("c4"), overlay.followUpTo());
        assertEquals(2, overlay.gainedSquares().size());
        assertEquals(1, overlay.vacatedSquares().size());
        assertEquals(1, overlay.threatenedSquares().size());
        assertNull(CoachBoardOverlay.fromAdvice(null));
    }

    @Test
    void coachRequestGateRejectsStaleRequestWithoutClearingNewerLoadingState() {
        CoachRequestGate gate = new CoachRequestGate();
        assertFalse(gate.isLoading());

        long req1 = gate.beginRequest("fen-1");
        assertTrue(gate.isLoading());

        // User starts rematch or makes move -> invalidates req1 and starts req2 on fen-2
        gate.invalidateActive();
        assertFalse(gate.isLoading(), "Invalidating active request on move/resign/rematch must clear loading immediately");

        long req2 = gate.beginRequest("fen-2");
        assertTrue(gate.isLoading());

        // Now slow req1 finishes late -> must NOT clear loading for req2 and must NOT apply
        assertFalse(gate.completeAndCheckApplicable(req1, "fen-2", false));
        assertTrue(gate.isLoading(), "Stale completion from req1 must not clear loading flag of active req2");

        // Now req2 finishes while board is still at fen-2 -> applies and clears loading
        assertTrue(gate.completeAndCheckApplicable(req2, "fen-2", false));
        assertFalse(gate.isLoading());
    }

    @Test
    void unsavedGeminiDraftSyncPersistsModifiedKeyOnlyWhenChanged() {
        com.tiqi.tiqichess.app.AppSettings settings = new com.tiqi.tiqichess.app.AppSettings();
        settings.setGeminiApiKey("");
        settings.setGeminiModel("gemini-4-hydrogen");

        assertTrue(settings.applyGeminiDraftIfChanged("  pasted-key-abc  ", "gemini-3.5-flash-lite"));
        assertEquals("pasted-key-abc", settings.getGeminiApiKey());
        assertEquals("gemini-3.5-flash-lite", settings.getGeminiModel());

        // Second call with identical values returns false (no redundant cache clear)
        assertFalse(settings.applyGeminiDraftIfChanged("pasted-key-abc", "gemini-3.5-flash-lite"));
    }

    @Test
    void continuousModePersistsAcrossTurnAdvancesUntilExplicitlyDisabled() {
        CoachRequestGate gate = new CoachRequestGate();
        assertFalse(gate.isContinuousMode());
        assertFalse(gate.shouldAutoTriggerOnTurn(true, false, false));

        gate.enableContinuousMode();
        assertTrue(gate.isContinuousMode());
        assertTrue(gate.shouldAutoTriggerOnTurn(true, false, false));

        long req1 = gate.beginRequest("fen-turn-1");
        assertFalse(gate.shouldAutoTriggerOnTurn(true, false, false), "Must not double-trigger while already loading");

        // Player plays a move -> turn advances, cancelling stale req1 WITHOUT turning off continuousMode
        gate.onTurnAdvanced();
        assertTrue(gate.isContinuousMode(), "Continuous mode must remain ON after player plays a move");
        assertFalse(gate.isLoading());
        assertFalse(gate.completeAndCheckApplicable(req1, "fen-turn-2", false));

        // While Bot is thinking, do not auto-trigger yet
        assertFalse(gate.shouldAutoTriggerOnTurn(false, true, false));

        // Bot finishes move -> human turn again -> auto-triggers!
        assertTrue(gate.shouldAutoTriggerOnTurn(true, false, false));

        // Player clicks Turn Off -> disables continuous mode and cancels any active request
        long req2 = gate.beginRequest("fen-turn-2");
        gate.disableContinuousMode();
        assertFalse(gate.isContinuousMode());
        assertFalse(gate.isLoading());
        assertFalse(gate.completeAndCheckApplicable(req2, "fen-turn-2", false));
        assertFalse(gate.shouldAutoTriggerOnTurn(true, false, false));
    }

    @Test
    void pieceGlideDurationScalesSmoothlyAndCastlingRookVectorsWorkForwardAndReverse() {
        long shortStepMs = TactileMotion.computePieceGlideDurationMs(
                Square.fromAlgebraic("e2"), Square.fromAlgebraic("e3")
        );
        long knightJumpMs = TactileMotion.computePieceGlideDurationMs(
                Square.fromAlgebraic("g1"), Square.fromAlgebraic("f3")
        );
        long longSweepMs = TactileMotion.computePieceGlideDurationMs(
                Square.fromAlgebraic("a1"), Square.fromAlgebraic("h8")
        );

        assertTrue(shortStepMs >= 380 && shortStepMs <= 450,
                "1-square glide must be deliberate (>=380ms) so the player sees which piece moved, got " + shortStepMs);
        assertTrue(knightJumpMs > shortStepMs);
        assertTrue(longSweepMs > knightJumpMs && longSweepMs <= 660);

        // Forward Kingside & Queenside castling Rook glide
        Optional<TactileMotion.GlideSegment> wk = TactileMotion.castlingRookGlide(
                PieceType.KING, Square.E1, Square.fromAlgebraic("g1")
        );
        assertTrue(wk.isPresent());
        assertEquals(Square.H1, wk.get().from());
        assertEquals(Square.fromAlgebraic("f1"), wk.get().to());

        Optional<TactileMotion.GlideSegment> bq = TactileMotion.castlingRookGlide(
                PieceType.KING, Square.E8, Square.fromAlgebraic("c8")
        );
        assertTrue(bq.isPresent());
        assertEquals(Square.A8, bq.get().from());
        assertEquals(Square.fromAlgebraic("d8"), bq.get().to());

        // Reverse (Undo) Kingside castling Rook glide
        Optional<TactileMotion.GlideSegment> undoWk = TactileMotion.castlingRookGlide(
                PieceType.KING, Square.fromAlgebraic("g1"), Square.E1
        );
        assertTrue(undoWk.isPresent());
        assertEquals(Square.fromAlgebraic("f1"), undoWk.get().from());
        assertEquals(Square.H1, undoWk.get().to());

        // Normal 1-square king move must not produce a rook glide
        assertTrue(TactileMotion.castlingRookGlide(PieceType.KING, Square.E1, Square.fromAlgebraic("e2")).isEmpty());
    }

    @Test
    void boardViewKeepsAllChildLayersMouseTransparentForOneStrokeDrag() {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }

        BoardView board = new BoardView(new com.tiqi.tiqichess.app.AppSettings());
        board.render();

        assertTrue(board.isPickOnBounds(),
                "BoardView must pick on bounds so press-drag-release targets BoardView directly");
        for (javafx.scene.Node child : board.getChildren()) {
            assertTrue(child.isMouseTransparent(),
                    "Child layer " + child.getClass().getSimpleName()
                            + " must be mouseTransparent so render() never orphans the active drag target");
        }
    }

    @Test
    void boardViewUserArrowsAndHighlightsToggleAndClearCleanly() {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }

        BoardView board = new BoardView(new com.tiqi.tiqichess.app.AppSettings());
        assertEquals(0, board.getUserArrowCount());
        assertEquals(0, board.getUserHighlightCount());

        // Straight arrow + L-shaped Knight arrow
        board.toggleUserArrow(Square.fromAlgebraic("e2"), Square.fromAlgebraic("e4"), javafx.scene.paint.Color.web("#e8a838"));
        board.toggleUserArrow(Square.fromAlgebraic("g1"), Square.fromAlgebraic("f3"), javafx.scene.paint.Color.web("#27c278"));
        assertEquals(2, board.getUserArrowCount());

        // Drawing same arrow again toggles it off
        board.toggleUserArrow(Square.fromAlgebraic("e2"), Square.fromAlgebraic("e4"), javafx.scene.paint.Color.web("#e8a838"));
        assertEquals(1, board.getUserArrowCount());

        // Square highlight toggle + color overwrite
        board.toggleUserHighlight(Square.fromAlgebraic("d4"), javafx.scene.paint.Color.web("#e54d4d"));
        assertEquals(1, board.getUserHighlightCount());
        board.toggleUserHighlight(Square.fromAlgebraic("d4"), javafx.scene.paint.Color.web("#e54d4d"));
        assertEquals(0, board.getUserHighlightCount());
        board.toggleUserHighlight(Square.fromAlgebraic("f7"), javafx.scene.paint.Color.web("#4da6e8"));
        assertEquals(1, board.getUserHighlightCount());

        // Flipping board keeps user annotations intact and renders cleanly
        board.setFlipped(true);
        assertEquals(1, board.getUserArrowCount());
        assertEquals(1, board.getUserHighlightCount());

        // Clear all annotations (mirrors left-click behavior)
        board.clearUserAnnotations();
        assertEquals(0, board.getUserArrowCount());
        assertEquals(0, board.getUserHighlightCount());
    }

    @Test
    void reviewScreenLoadsFinishedMatchSessionAndSupportsNavigation() {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }

        com.tiqi.tiqichess.app.AppSettings settings = new com.tiqi.tiqichess.app.AppSettings();
        settings.setSoundEnabled(false);
        com.tiqi.tiqichess.core.Game game = new com.tiqi.tiqichess.core.Game();
        game.playUci("f2f3", 100);
        game.playUci("e7e5", 100);
        game.playUci("g2g4", 100);
        game.playUci("d8h4", 100);
        assertTrue(game.isOver(), "Fool's mate must finish the game");

        com.tiqi.tiqichess.app.GameService.MatchSession finishedSession = new com.tiqi.tiqichess.app.GameService.MatchSession(
                42L,
                new com.tiqi.tiqichess.data.PlayerProfile(1, "Tester", java.time.LocalDateTime.now()),
                com.tiqi.tiqichess.engine.BotLevel.defaults().getFirst(),
                com.tiqi.tiqichess.core.Color.WHITE,
                false,
                game
        );

        ReviewScreen review = new ReviewScreen(null, null, settings, null, null);
        assertFalse(review.hasLoadedData());

        review.openMatchSessionReplay(finishedSession, false);
        assertTrue(review.hasLoadedData());
        assertTrue(review.isShowingMatchSession(finishedSession));

        review.jumpToPly(0);
        review.jumpToPly(4);
        assertFalse(review.isSandboxActive());
        assertFalse(review.handleEscapeKey());
    }

    @Test
    void chessComClassificationIconsBuildAllElevenBadgesCleanlyAndMouseTransparent() {
        try {
            javafx.application.Platform.startup(() -> {
            });
        } catch (IllegalStateException ignored) {
            // Toolkit already initialized
        }

        BoardView board = new BoardView(new com.tiqi.tiqichess.app.AppSettings());
        for (com.tiqi.tiqichess.analysis.MoveClassification cls : com.tiqi.tiqichess.analysis.MoveClassification.values()) {
            javafx.scene.layout.StackPane boardBadge = ChessComClassificationIcons.createBoardBadge(cls, 26.0);
            javafx.scene.layout.StackPane inlineBadge = ChessComClassificationIcons.createInlineBadge(cls, 16.0);
            assertNotNull(boardBadge);
            assertNotNull(inlineBadge);
            assertTrue(boardBadge.isMouseTransparent(), "Board badge must be mouseTransparent for " + cls);
            assertTrue(inlineBadge.isMouseTransparent(), "Inline badge must be mouseTransparent for " + cls);
            assertEquals(2, boardBadge.getChildren().size(), "Badge must contain disc + vector glyph for " + cls);
            board.showMoveClassificationBadge(Square.fromAlgebraic("e4"), cls);
        }
        board.clearMoveClassificationBadge();
    }
}
