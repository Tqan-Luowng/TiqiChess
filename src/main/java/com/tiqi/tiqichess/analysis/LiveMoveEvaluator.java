package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.San;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Bộ chấm điểm nước đi tức thì ngay sau khi người chơi vừa đi quân trên bàn cờ (giống Live Coach của Chess.com):
 * sử dụng {@link MoveClassifier#classifyV2}, {@link SacrificeDetector} và {@link OpeningBook}
 * trên luồng nền độc lập để gắn huy hiệu {@code !!, !, ★, ✓, ?!, ?, ??} lên ô đích mà không gây khựng UI.
 */
public final class LiveMoveEvaluator implements AutoCloseable {
    private static final SearchLimit BEFORE_LIMIT = SearchLimit.forAnalysis(12, 210, 2);
    private static final SearchLimit AFTER_LIMIT = SearchLimit.forAnalysis(12, 150, 1);

    public record LiveMoveVerdict(
            PlayedMove playedMove,
            MoveClassification classification,
            String bestMoveUci,
            String bestMoveSan,
            String openingName,
            String feedbackLine
    ) {
    }

    private final Supplier<Optional<Engine>> analysisEngineSupplier;
    private final ExecutorService evalExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tiqichess-live-move-eval");
        t.setDaemon(true);
        return t;
    });

    public LiveMoveEvaluator(Supplier<Optional<Engine>> analysisEngineSupplier) {
        this.analysisEngineSupplier = analysisEngineSupplier;
    }

    public CompletableFuture<Optional<LiveMoveVerdict>> evaluateMoveAsync(
            PlayedMove playedMove,
            boolean stillInOpeningTheory,
            MoveClassification prevOpponentClassification
    ) {
        return CompletableFuture.supplyAsync(
                () -> Optional.ofNullable(evaluateMoveSync(playedMove, stillInOpeningTheory, prevOpponentClassification)),
                evalExecutor
        );
    }

    public LiveMoveVerdict evaluateMoveSync(
            PlayedMove pm,
            boolean stillInOpeningTheory,
            MoveClassification prevOpponentClassification
    ) {
        if (pm == null) {
            return null;
        }

        Optional<String> bookOpt = stillInOpeningTheory
                ? OpeningBook.lookupOpening(pm.fenAfter(), pm.ply())
                : Optional.empty();
        boolean isBookMove = bookOpt.isPresent();
        String openingName = bookOpt.orElse(null);

        // Nếu đang đi đúng sách khai cuộc chuẩn thì trả về ngay nhãn BOOK tức thì không cần đợi Engine
        if (isBookMove) {
            return new LiveMoveVerdict(
                    pm,
                    MoveClassification.BOOK,
                    pm.uci(),
                    pm.san(),
                    openingName,
                    pm.san() + " — Nước lý thuyết chuẩn (" + openingName + ")"
            );
        }

        Optional<Engine> engineOpt = analysisEngineSupplier.get();
        if (engineOpt.isEmpty()) {
            return null;
        }
        Engine engine = engineOpt.get();

        Position posBefore = Fen.parse(pm.fenBefore());
        Position posAfter = Fen.parse(pm.fenAfter());
        Color mover = pm.side();

        Evaluation evalBefore = engine.analyse(posBefore, BEFORE_LIMIT);
        Evaluation evalAfter = pm.mate()
                ? new Evaluation(
                mover == Color.WHITE ? Evaluation.MATE_EQUIVALENT_CP : -Evaluation.MATE_EQUIVALENT_CP,
                0, null, java.util.List.of(), null, null,
                mover == Color.WHITE ? 1.0 : 0.0, null)
                : engine.analyse(posAfter, AFTER_LIMIT);

        double epBefore = evalBefore.expectedPointsFor(mover);
        double epAfter = evalAfter.expectedPointsFor(mover);
        Double secondEp = evalBefore.secondExpectedPointsFor(mover);
        Integer mateBefore = evalBefore.mateInFor(mover);
        Integer mateAfter = evalAfter.mateInFor(mover);

        boolean isSacrifice = SacrificeDetector.isMaterialSacrifice(posBefore, pm.move(), posAfter);

        MoveClassification cls = MoveClassifier.classifyV2(
                pm.uci(),
                evalBefore.bestMoveUci(),
                pm.legalMovesCountBefore(),
                epBefore,
                epAfter,
                secondEp,
                mateBefore,
                mateAfter,
                false,
                isSacrifice,
                prevOpponentClassification
        );

        String bestUci = evalBefore.bestMoveUci();
        String bestSan = pm.san();
        if (bestUci != null && !bestUci.isBlank()) {
            Move bestMove = MoveGenerator.findLegalMoveByUci(posBefore, bestUci);
            if (bestMove != null) {
                bestSan = San.toSan(posBefore, bestMove);
            }
        }

        String feedback = buildFeedbackLine(pm.san(), cls, bestSan);
        return new LiveMoveVerdict(pm, cls, bestUci, bestSan, null, feedback);
    }

    private static String buildFeedbackLine(String playedSan, MoveClassification cls, String bestSan) {
        boolean sameAsBest = playedSan.equals(bestSan);
        return switch (cls) {
            case BRILLIANT -> playedSan + " (!!) — Nước thí quân thiên tài! Mở toang thế trận đối phương.";
            case GREAT -> playedSan + " (!) — Nước đi sắc sảo duy nhất giữ ưu thế then chốt.";
            case BEST -> playedSan + " (★) — Nước đi tối ưu nhất của thế cờ!";
            case EXCELLENT -> playedSan + " (✓) — Nước đi rất chuẩn xác, duy trì tốt thế trận.";
            case GOOD -> playedSan + " — Nước đi ổn định" + (sameAsBest ? "." : (" (" + bestSan + " nhỉnh hơn nhẹ)."));
            case BOOK -> playedSan + " — Nước lý thuyết khai cuộc chuẩn.";
            case FORCED -> playedSan + " — Nước đi bắt buộc duy nhất.";
            case INACCURACY -> playedSan + " (?!) — Hơi thiếu chính xác; nước " + bestSan + " chủ động hơn.";
            case MISTAKE -> playedSan + " (?) — Nước đi sai lầm chiến thuật; nên đi " + bestSan + ".";
            case MISS -> playedSan + " (✕) — Bỏ lỡ thời cơ quan trọng! Đáng ra nên đi " + bestSan + ".";
            case BLUNDER -> playedSan + " (??) — Sai lầm nghiêm trọng làm tụt thế cờ! Nên đi " + bestSan + ".";
        };
    }

    @Override
    public void close() {
        evalExecutor.shutdownNow();
    }
}
