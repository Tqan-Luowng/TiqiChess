package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.analysis.AccuracyCalculator;
import com.tiqi.tiqichess.analysis.AnalyzedMove;
import com.tiqi.tiqichess.analysis.GameAnalysisResult;
import com.tiqi.tiqichess.analysis.GameStatsSummary;
import com.tiqi.tiqichess.analysis.MoveClassification;
import com.tiqi.tiqichess.analysis.MoveClassifier;
import com.tiqi.tiqichess.analysis.OpeningBook;
import com.tiqi.tiqichess.analysis.SacrificeDetector;
import com.tiqi.tiqichess.analysis.StatsExtractor;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.data.GameRepository;
import com.tiqi.tiqichess.data.GameSummaryRecord;
import com.tiqi.tiqichess.data.StoredMoveRow;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;
import javafx.concurrent.Task;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Điều phối quy trình Phân tích ván đấu chuẩn **Chess.com Classification V2 + CAPS2** trên luồng nền ({@link Task}):
 * dùng trực tiếp {@code UCI_ShowWDL} (Expected Points) của Stockfish 19, nhận diện khai cuộc ({@link OpeningBook}),
 * phát hiện thí quân ({@link SacrificeDetector}) và lưu kết quả xuống MS SQL Server.
 */
public final class ReviewService {
    private static final SearchLimit REVIEW_SEARCH_LIMIT = SearchLimit.forAnalysis(14, 220, 2);

    private final GameService gameService;
    private final GameRepository gameRepository;

    public ReviewService(GameService gameService) {
        this.gameService = gameService;
        this.gameRepository = gameService.getGameRepository();
    }

    public record ReviewSessionData(
            Long gameId,
            String whiteName,
            String blackName,
            Color playerColor,
            String startFen,
            String resultText,
            String openingName,
            List<PlayedMove> moves,
            GameAnalysisResult analysis
    ) {
    }

    public Task<ReviewSessionData> createAnalysisTask(
            Long dbGameId,
            String whiteName,
            String blackName,
            Color playerColor,
            String startFen,
            String resultText,
            List<PlayedMove> moves
    ) {
        return new Task<>() {
            @Override
            protected ReviewSessionData call() {
                Engine engine = gameService.getAnalysisEngine()
                        .orElseThrow(() -> new IllegalStateException("Cần có Stockfish để chạy Phân tích ván đấu"));

                int total = moves.size();
                updateProgress(0, Math.max(1, total));
                updateMessage("Đang khởi tạo Stockfish 19 (WDL + MultiPV 2)...");
                engine.newGame();

                List<Evaluation> positionEvals = new ArrayList<>(total + 1);
                List<Position> positionsBefore = new ArrayList<>(total + 1);

                for (int i = 0; i < total; i++) {
                    if (isCancelled()) {
                        return null;
                    }
                    PlayedMove pm = moves.get(i);
                    updateMessage("Đang phân tích nước " + (i + 1) + " / " + total + " (" + pm.san() + ")...");
                    Position posBefore = Fen.parse(pm.fenBefore());
                    positionsBefore.add(posBefore);
                    positionEvals.add(engine.analyse(posBefore, REVIEW_SEARCH_LIMIT));
                    updateProgress(i + 1, total + 1);
                }

                if (!moves.isEmpty()) {
                    Position finalPos = Fen.parse(moves.getLast().fenAfter());
                    positionsBefore.add(finalPos);
                    positionEvals.add(engine.analyse(finalPos, SearchLimit.forAnalysis(14, 160, 1)));
                }
                updateProgress(total + 1, total + 1);

                List<AnalyzedMove> analyzedMoves = new ArrayList<>(total);
                List<Double> whiteAccList = new ArrayList<>();
                List<Double> whiteEpList = new ArrayList<>();
                List<Double> blackAccList = new ArrayList<>();
                List<Double> blackEpList = new ArrayList<>();

                Map<MoveClassification, Integer> whiteCounts = GameAnalysisResult.emptyCounts();
                Map<MoveClassification, Integer> blackCounts = GameAnalysisResult.emptyCounts();

                String detectedOpening = null;
                boolean stillInOpeningBook = Fen.START_FEN.equals(startFen);
                MoveClassification prevClassification = null;

                for (int i = 0; i < total; i++) {
                    PlayedMove pm = moves.get(i);
                    Color mover = pm.side();
                    Position posBefore = positionsBefore.get(i);
                    Position posAfter = positionsBefore.get(i + 1);
                    Evaluation evalBefore = positionEvals.get(i);
                    Evaluation evalAfter = positionEvals.get(i + 1);

                    double epBeforeForMover = evalBefore.expectedPointsFor(mover);
                    double epAfterForMover = evalAfter.expectedPointsFor(mover);
                    Double secondEpBeforeMover = evalBefore.secondExpectedPointsFor(mover);

                    Integer mateBeforeForMover = evalBefore.mateInFor(mover);
                    Integer mateAfterForMover = evalAfter.mateInFor(mover);

                    boolean isBookMove = false;
                    if (stillInOpeningBook) {
                        Optional<String> bookOpt = OpeningBook.lookupOpening(pm.fenAfter(), pm.ply());
                        if (bookOpt.isPresent()) {
                            isBookMove = true;
                            detectedOpening = bookOpt.get();
                        } else {
                            stillInOpeningBook = false;
                        }
                    }

                    boolean isBestMove = pm.uci() != null
                            && evalBefore.bestMoveUci() != null
                            && pm.uci().equalsIgnoreCase(evalBefore.bestMoveUci());

                    boolean isSacrifice = !isBookMove
                            && SacrificeDetector.isMaterialSacrifice(posBefore, pm.move(), posAfter);

                    MoveClassification cls = MoveClassifier.classifyV2(
                            pm.uci(),
                            evalBefore.bestMoveUci(),
                            pm.legalMovesCountBefore(),
                            epBeforeForMover,
                            epAfterForMover,
                            secondEpBeforeMover,
                            mateBeforeForMover,
                            mateAfterForMover,
                            isBookMove,
                            isSacrifice,
                            prevClassification
                    );
                    prevClassification = cls;

                    // Nước Book / Best / Great / Brilliant (top) không bị phạt nhiễu chiều sâu
                    boolean zeroLossCredit = isBestMove || cls == MoveClassification.BOOK || cls == MoveClassification.FORCED;
                    double epLoss = AccuracyCalculator.expectedPointsLoss(epBeforeForMover, epAfterForMover, zeroLossCredit);
                    double moveAcc = AccuracyCalculator.moveAccuracyFromEpLoss(epLoss);

                    AnalyzedMove am = new AnalyzedMove(
                            pm,
                            evalBefore.effectiveCpFor(Color.WHITE),
                            evalAfter.effectiveCpFor(Color.WHITE),
                            evalAfter.whiteMateIn(),
                            evalBefore.bestMoveUci(),
                            epLoss * 100.0,
                            moveAcc,
                            cls
                    );
                    analyzedMoves.add(am);

                    if (mover == Color.WHITE) {
                        whiteAccList.add(moveAcc);
                        whiteEpList.add(evalBefore.expectedPointsFor(Color.WHITE));
                        whiteCounts.merge(cls, 1, Integer::sum);
                    } else {
                        blackAccList.add(moveAcc);
                        blackEpList.add(evalBefore.expectedPointsFor(Color.WHITE));
                        blackCounts.merge(cls, 1, Integer::sum);
                    }
                }

                GameAnalysisResult result = new GameAnalysisResult(
                        analyzedMoves,
                        AccuracyCalculator.gameAccuracyCaps2(whiteAccList, whiteEpList),
                        AccuracyCalculator.gameAccuracyCaps2(blackAccList, blackEpList),
                        whiteCounts,
                        blackCounts
                );

                if (dbGameId != null && gameService.isDbAvailable()) {
                    updateMessage("Đang lưu kết quả phân tích chuẩn Chess.com vào SQL Server...");
                    try {
                        GameStatsSummary updatedStats = StatsExtractor.extract(moves, playerColor, analyzedMoves);
                        gameRepository.saveAnalysis(dbGameId, playerColor, result, updatedStats);
                    } catch (SQLException ignored) {
                    }
                }

                updateMessage("Hoàn tất phân tích!");
                return new ReviewSessionData(
                        dbGameId, whiteName, blackName, playerColor, startFen, resultText,
                        detectedOpening, moves, result
                );
            }
        };
    }

    public static String detectOpeningName(String startFen, List<PlayedMove> moves) {
        if (!Fen.START_FEN.equals(startFen) || moves == null || moves.isEmpty()) {
            return null;
        }
        String opening = null;
        for (PlayedMove pm : moves) {
            Optional<String> opt = OpeningBook.lookupOpening(pm.fenAfter(), pm.ply());
            if (opt.isPresent()) {
                opening = opt.get();
            } else {
                break;
            }
        }
        return opening;
    }

    public Optional<ReviewSessionData> loadSavedReview(long gameId) throws SQLException {
        Optional<GameSummaryRecord> summaryOpt = gameRepository.findGameById(gameId);
        if (summaryOpt.isEmpty()) {
            return Optional.empty();
        }
        GameSummaryRecord summary = summaryOpt.get();
        List<StoredMoveRow> rows = gameRepository.findMovesByGameId(gameId);

        Game replay = new Game(summary.startFen());
        List<PlayedMove> playedMoves = new ArrayList<>(rows.size());
        for (StoredMoveRow row : rows) {
            PlayedMove pm = replay.playUci(row.uci(), row.thinkTimeMs());
            playedMoves.add(pm);
        }

        String whiteName = summary.playerColor() == Color.WHITE
                ? summary.playerName()
                : "Bot " + summary.levelName();
        String blackName = summary.playerColor() == Color.BLACK
                ? summary.playerName()
                : "Bot " + summary.levelName();
        String resultText = summary.result() + (summary.termination() != null ? " (" + summary.termination() + ")" : "");
        String openingName = detectOpeningName(summary.startFen(), playedMoves);

        GameAnalysisResult analysis = null;
        boolean hasStoredAnalysis = summary.isAnalyzed()
                && rows.stream().allMatch(r -> r.classification() != null && r.evalAfterCp() != null);

        if (hasStoredAnalysis) {
            List<AnalyzedMove> analyzedMoves = new ArrayList<>(rows.size());
            Map<MoveClassification, Integer> whiteCounts = GameAnalysisResult.emptyCounts();
            Map<MoveClassification, Integer> blackCounts = GameAnalysisResult.emptyCounts();

            for (int i = 0; i < rows.size(); i++) {
                StoredMoveRow row = rows.get(i);
                PlayedMove pm = playedMoves.get(i);
                MoveClassification cls = MoveClassification.fromCode(row.classification());
                double lossPct = row.winPctLoss() != null ? row.winPctLoss() : 0.0;
                double moveAcc = AccuracyCalculator.moveAccuracy(lossPct);

                analyzedMoves.add(new AnalyzedMove(
                        pm,
                        row.evalBeforeCp() != null ? row.evalBeforeCp() : 0,
                        row.evalAfterCp() != null ? row.evalAfterCp() : 0,
                        row.mateIn(),
                        row.bestMoveUci(),
                        lossPct,
                        moveAcc,
                        cls
                ));
                if (cls != null) {
                    if (pm.side() == Color.WHITE) {
                        whiteCounts.merge(cls, 1, Integer::sum);
                    } else {
                        blackCounts.merge(cls, 1, Integer::sum);
                    }
                }
            }

            double whiteAcc = summary.playerColor() == Color.WHITE
                    ? (summary.playerAccuracy() != null ? summary.playerAccuracy() : 0.0)
                    : (summary.botAccuracy() != null ? summary.botAccuracy() : 0.0);
            double blackAcc = summary.playerColor() == Color.BLACK
                    ? (summary.playerAccuracy() != null ? summary.playerAccuracy() : 0.0)
                    : (summary.botAccuracy() != null ? summary.botAccuracy() : 0.0);

            analysis = new GameAnalysisResult(analyzedMoves, whiteAcc, blackAcc, whiteCounts, blackCounts);
        }

        return Optional.of(new ReviewSessionData(
                summary.gameId(),
                whiteName,
                blackName,
                summary.playerColor(),
                summary.startFen(),
                resultText,
                openingName,
                playedMoves,
                analysis
        ));
    }
}
