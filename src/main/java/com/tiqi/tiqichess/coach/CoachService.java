package com.tiqi.tiqichess.coach;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.San;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Dịch vụ điều phối Gia sư Chiến lược AI (V2):
 * <ul>
 *   <li>Chạy Stockfish ở thế cờ hiện tại để lấy nước chủ đạo và biến chính 6-ply.</li>
 *   <li>Giả lập sau nước chủ đạo để dò thêm phương án phản công / chặn đường khác của đối thủ cùng nước đáp trả của ta,
 *       cung cấp dữ liệu kịch bản đa nhánh chính xác 100% cho Gemini.</li>
 * </ul>
 */
public final class CoachService implements AutoCloseable {
    private static final SearchLimit HINT_SEARCH_LIMIT = SearchLimit.forAnalysis(15, 460, 2);
    private static final SearchLimit COUNTER_BRANCH_LIMIT = SearchLimit.forAnalysis(11, 180, 1);

    private final AppSettings settings;
    private final Supplier<Optional<Engine>> analysisEngineSupplier;
    private final GeminiCoachClient geminiClient;
    private final Map<String, CoachAdvice> adviceCache = new ConcurrentHashMap<>();

    private final ExecutorService coachExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tiqichess-ai-coach");
        t.setDaemon(true);
        return t;
    });

    public CoachService(
            AppSettings settings,
            Supplier<Optional<Engine>> analysisEngineSupplier,
            GeminiCoachClient geminiClient
    ) {
        this.settings = settings;
        this.analysisEngineSupplier = analysisEngineSupplier;
        this.geminiClient = geminiClient;
    }

    public CompletableFuture<CoachAdvice> requestHintAsync(Game game, boolean forceRefresh) {
        Position posSnapshot = game.getPosition().copy();
        String startFen = game.getStartFen();
        List<PlayedMove> movesSnapshot = List.copyOf(game.getMoves());
        String modelId = settings.getGeminiModel();
        String apiKey = settings.getGeminiApiKey();
        String cacheKey = posSnapshot.toFen() + "|" + modelId;

        if (!forceRefresh && apiKey != null && !apiKey.isBlank()) {
            CoachAdvice cached = adviceCache.get(cacheKey);
            if (cached != null && !cached.fromFallback()) {
                return CompletableFuture.completedFuture(cached);
            }
        }

        return CompletableFuture.supplyAsync(() -> {
            PositionDelta delta = computeVerifiedPositionDelta(posSnapshot, startFen, movesSnapshot);
            if (delta == null) {
                throw new IllegalStateException("Thế cờ hiện tại không còn nước đi hợp lệ nào.");
            }

            if (apiKey == null || apiKey.isBlank()) {
                return CoachAdvice.fallbackFromDelta(
                        delta,
                        "Chưa gắn Gemini API Key — đang hiển thị kế hoạch tác chiến từ Stockfish & Cây Khai cuộc. Mở Options dán API Key để Gemini phân tích chuyên sâu."
                );
            }

            try {
                CoachAdvice advice = geminiClient.generateAdvice(apiKey, modelId, delta);
                adviceCache.put(cacheKey, advice);
                return advice;
            } catch (Exception ex) {
                return CoachAdvice.fallbackFromDelta(
                        delta,
                        "Không gọi được Gemini (" + ex.getMessage() + ") — đang hiển thị kế hoạch dự phòng từ Stockfish & Cây Khai cuộc."
                );
            }
        }, coachExecutor);
    }

    public CompletableFuture<String> testApiKeyAsync(String apiKey, String modelId) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return geminiClient.testConnection(apiKey, modelId);
            } catch (Exception ex) {
                throw new RuntimeException(ex.getMessage(), ex);
            }
        }, coachExecutor);
    }

    public void clearCache() {
        adviceCache.clear();
    }

    private PositionDelta computeVerifiedPositionDelta(
            Position posBefore,
            String startFen,
            List<PlayedMove> gameMoves
    ) {
        List<Move> legal = MoveGenerator.generateLegalMoves(posBefore);
        if (legal.isEmpty()) {
            return null;
        }

        Optional<Engine> engineOpt = analysisEngineSupplier.get();
        if (engineOpt.isPresent()) {
            try {
                Engine engine = engineOpt.get();
                Evaluation eval = engine.analyse(posBefore.copy(), HINT_SEARCH_LIMIT);
                Move best = eval.bestMoveUci() != null
                        ? MoveGenerator.findLegalMoveByUci(posBefore, eval.bestMoveUci())
                        : null;
                if (best != null) {
                    String evalSummary = formatHumanEval(eval, posBefore.getSideToMove());
                    List<String> altBranches = computeAlternativeCounterBranch(engine, posBefore, best, eval.pvUci());
                    return PositionDeltaExtractor.extractWithBranches(
                            posBefore, best, eval.pvUci(), altBranches, evalSummary, startFen, gameMoves, true
                    );
                }
            } catch (Exception ignored) {
            }
        }

        Move fallbackMove = PositionDeltaExtractor.pickHeuristicFallbackMove(posBefore);
        if (fallbackMove == null) {
            return null;
        }
        return PositionDeltaExtractor.extract(
                posBefore, fallbackMove, List.of(fallbackMove.toUci()), "Ước lượng cục bộ", startFen, gameMoves, false
        );
    }

    /**
     * Khảo sát thêm 1 phương án phản công / bắt quân tích cực khác của đối thủ (ngoài nước đỡ chính trong PV)
     * và tìm nước trừng phạt / hóa giải tối ưu của Stockfish để kế hoạch luôn có nhánh dự phòng thực tế.
     */
    private static List<String> computeAlternativeCounterBranch(
            Engine engine,
            Position posBefore,
            Move ourBestMove,
            List<String> mainPvUci
    ) {
        Position afterOurMove = posBefore.copy();
        afterOurMove.makeMove(ourBestMove);
        List<Move> oppLegal = MoveGenerator.generateLegalMoves(afterOurMove);
        if (oppLegal.size() <= 1) {
            return List.of();
        }

        String mainOppUci = null;
        if (mainPvUci != null && !mainPvUci.isEmpty()) {
            int idx = mainPvUci.getFirst().equalsIgnoreCase(ourBestMove.toUci()) ? 1 : 0;
            if (idx < mainPvUci.size()) {
                mainOppUci = mainPvUci.get(idx);
            }
        }

        // Chọn nước phản công / bắt quân / chiếu đáng chú ý nhất của đối thủ khác với mainOppUci
        Move altOppMove = null;
        int bestAggroScore = Integer.MIN_VALUE;
        for (Move cand : oppLegal) {
            if (mainOppUci != null && cand.toUci().equalsIgnoreCase(mainOppUci)) {
                continue;
            }
            int score = 0;
            if (cand.isCapture()) {
                var victim = afterOurMove.getPiece(cand.to());
                score += (victim != null ? victim.getType().getMaterialValue() : 1) * 100;
            }
            Position afterOpp = afterOurMove.copy();
            afterOpp.makeMove(cand);
            if (afterOpp.isInCheck(posBefore.getSideToMove())) {
                score += 90;
            }
            if (cand.to().equals(ourBestMove.to())) {
                score += 60;
            }
            if (score > bestAggroScore) {
                bestAggroScore = score;
                altOppMove = cand;
            }
        }

        if (altOppMove == null) {
            return List.of();
        }

        String altOppSan = San.toSan(afterOurMove, altOppMove);
        Position afterAltOpp = afterOurMove.copy();
        afterAltOpp.makeMove(altOppMove);
        if (MoveGenerator.generateLegalMoves(afterAltOpp).isEmpty()) {
            return List.of();
        }

        Evaluation punishEval = engine.analyse(afterAltOpp, COUNTER_BRANCH_LIMIT);
        if (punishEval.bestMoveUci() == null) {
            return List.of();
        }
        Move ourReply = MoveGenerator.findLegalMoveByUci(afterAltOpp, punishEval.bestMoveUci());
        if (ourReply == null) {
            return List.of();
        }
        String ourReplySan = San.toSan(afterAltOpp, ourReply);
        String evalAfterReply = formatHumanEval(punishEval, posBefore.getSideToMove());

        List<String> out = new ArrayList<>(1);
        out.add("Nhánh phụ — Nếu đối thủ phản công / đổi hướng bằng " + altOppSan
                + " → bạn đáp trả bằng " + ourReplySan + " (" + evalAfterReply + ").");
        return out;
    }

    private static String formatHumanEval(Evaluation eval, Color mover) {
        Integer mate = eval.mateInFor(mover);
        if (mate != null) {
            if (mate > 0) {
                return "Đòn chiếu hết trong " + mate + " nước";
            } else if (mate < 0) {
                return "Đối phương dọa chiếu hết trong " + Math.abs(mate) + " nước";
            }
        }
        int cp = eval.scoreCpFor(mover);
        double pawns = cp / 100.0;
        String sign = String.format(Locale.US, "%+.1f", pawns);
        if (cp >= 200) return "Ưu thế lớn (" + sign + ")";
        if (cp >= 65) return "Ưu thế nhẹ (" + sign + ")";
        if (cp > -65) return "Cân bằng (" + sign + ")";
        if (cp > -200) return "Hơi lép vế (" + sign + ")";
        return "Đang kém thế (" + sign + ")";
    }

    @Override
    public void close() {
        coachExecutor.shutdownNow();
    }
}
