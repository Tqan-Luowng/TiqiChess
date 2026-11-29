package com.tiqi.tiqichess.analysis;

import com.tiqi.tiqichess.coach.PositionDelta;
import com.tiqi.tiqichess.coach.PositionDeltaExtractor;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.San;
import com.tiqi.tiqichess.core.Square;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.SearchLimit;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Bộ phân tích "Thử biến / Giả định" thuần **Stockfish 19** (không gọi Gemini API):
 * <ul>
 *   <li>Chạy {@code MultiPV = 3} để trả về 3 biến phản hồi mạnh nhất cùng chuỗi 6 nước (PV).</li>
 *   <li>So sánh thế cờ trước/sau nước vừa đi thử bằng {@link MoveClassifier#classifyV2} và {@link PositionDeltaExtractor}
 *       để giải thích tức thì bằng tiếng Việt: vì sao nước đó tốt, để hở quân nào, hay đối phương trừng phạt bằng đòn gì.</li>
 *   <li>Cache kết quả theo FEN giúp lùi/tiến nhánh giả định tức thì (0ms).</li>
 * </ul>
 */
public final class SandboxAnalyzer implements AutoCloseable {
    private static final SearchLimit MULTI_PV_LIMIT = SearchLimit.forAnalysis(14, 340, 3);
    private static final int MAX_PV_PLIES = 6;
    private static final int MAX_CACHE_ENTRIES = 180;

    public record PvLine(
            int rank,
            int whiteCp,
            Integer whiteMateIn,
            String evalBadge,
            String firstMoveUci,
            String firstMoveSan,
            Square firstFrom,
            Square firstTo,
            List<String> uciMoves,
            List<String> sanMoves,
            String formattedLine
    ) {
    }

    public record SandboxAnalysis(
            long requestId,
            String targetFen,
            Color sideToMove,
            int whiteCp,
            Integer whiteMateIn,
            String evalBadge,
            double whiteWinPct,
            MoveClassification testedMoveClass,
            String verdictTitle,
            String tacticalSummary,
            String detailNote,
            List<PvLine> lines,
            boolean engineAvailable
    ) {
    }

    private final Supplier<Optional<Engine>> analysisEngineSupplier;
    private final AtomicLong latestRequestSeq = new AtomicLong(0);
    private final Map<String, Evaluation> evalCache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Evaluation> eldest) {
            return size() > MAX_CACHE_ENTRIES;
        }
    };

    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tiqichess-sandbox-sf");
        t.setDaemon(true);
        return t;
    });

    public SandboxAnalyzer(Supplier<Optional<Engine>> analysisEngineSupplier) {
        this.analysisEngineSupplier = analysisEngineSupplier;
    }

    public long currentRequestId() {
        return latestRequestSeq.get();
    }

    public CompletableFuture<SandboxAnalysis> analyzeAsync(
            Position currentPos,
            SandboxExplorer.SandboxStep lastHypotheticalStep
    ) {
        long seq = latestRequestSeq.incrementAndGet();
        String fenSnap = currentPos.toFen();
        return CompletableFuture.supplyAsync(() -> {
            if (seq != latestRequestSeq.get()) {
                return null;
            }
            return analyzeSync(seq, fenSnap, lastHypotheticalStep);
        }, executor);
    }

    public SandboxAnalysis analyzeSync(
            long seq,
            String targetFen,
            SandboxExplorer.SandboxStep lastStep
    ) {
        Position pos = Fen.parse(targetFen);
        Color stm = pos.getSideToMove();
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);

        if (legal.isEmpty()) {
            boolean inCheck = pos.isInCheck(stm);
            int whiteCp = inCheck
                    ? (stm == Color.WHITE ? -Evaluation.MATE_EQUIVALENT_CP : Evaluation.MATE_EQUIVALENT_CP)
                    : 0;
            Integer mate = inCheck ? 0 : null;
            String badge = inCheck ? (stm == Color.WHITE ? "-#" : "+#") : "0.0";
            String title = inCheck
                    ? ("Chiếu hết! " + stm.opposite().getVietnameseName() + " giành chiến thắng.")
                    : "Hòa cờ (Hết nước đi hợp lệ).";
            return new SandboxAnalysis(
                    seq, targetFen, stm, whiteCp, mate, badge,
                    inCheck ? (stm == Color.WHITE ? 0.0 : 100.0) : 50.0,
                    null, title,
                    "Thế cờ giả định đã kết thúc. Bạn có thể bấm Lùi thử để kiểm tra phương án khác.",
                    "", List.of(), true
            );
        }

        Optional<Engine> engOpt = analysisEngineSupplier.get();
        if (engOpt.isEmpty()) {
            return new SandboxAnalysis(
                    seq, targetFen, stm, 0, null, "—", 50.0,
                    null,
                    "Chưa có Stockfish để tính toán biến giả định",
                    "Hãy kiểm tra đường dẫn stockfish.exe trong Options.",
                    "", List.of(), false
            );
        }

        Engine engine = engOpt.get();
        Evaluation currentEval = evaluateCached(engine, targetFen, pos);
        List<PvLine> pvLines = buildPvLines(pos, currentEval);

        int whiteCp = currentEval.whiteScoreCp();
        Integer whiteMate = currentEval.whiteMateIn();
        String evalBadge = formatWhiteEvalBadge(whiteCp, whiteMate);
        double whiteWinPct = whiteMate != null
                ? (whiteMate > 0 ? 100.0 : (whiteMate < 0 ? 0.0 : 50.0))
                : AccuracyCalculator.winPercentFromCp(whiteCp);

        if (lastStep == null) {
            PvLine top = pvLines.isEmpty() ? null : pvLines.getFirst();
            String title = "Đang đứng ở mốc phân tích (" + stm.getVietnameseName() + " đi)";
            String summary = top != null
                    ? ("Stockfish 19 đề xuất mạnh nhất: " + top.firstMoveSan()
                    + " (" + top.evalBadge() + "). Bấm ▶ Xem trên từng biến bên dưới hoặc kéo thử bất kỳ quân nào!")
                    : "Kéo thử bất kỳ quân nào trên bàn cờ để xem Stockfish phản hồi.";
            String detail = top != null && !top.formattedLine().isBlank()
                    ? ("Biến chính: " + top.formattedLine())
                    : "";
            return new SandboxAnalysis(
                    seq, targetFen, stm, whiteCp, whiteMate, evalBadge, whiteWinPct,
                    null, title, summary, detail, pvLines, true
            );
        }

        // Phân tích chi tiết nước giả định vừa đi (so sánh trước và sau bằng Stockfish + PositionDelta)
        Position posBefore = Fen.parse(lastStep.fenBefore());
        Evaluation evalBefore = evaluateCached(engine, lastStep.fenBefore(), posBefore);
        Color mover = lastStep.mover();

        double epBefore = evalBefore.expectedPointsFor(mover);
        double epAfter = currentEval.expectedPointsFor(mover);
        Double secondEp = evalBefore.secondExpectedPointsFor(mover);
        Integer mateBefore = evalBefore.mateInFor(mover);
        Integer mateAfter = currentEval.mateInFor(mover);
        boolean isSacrifice = SacrificeDetector.isMaterialSacrifice(posBefore, lastStep.move(), pos);

        MoveClassification cls = MoveClassifier.classifyV2(
                lastStep.move().toUci(),
                evalBefore.bestMoveUci(),
                lastStep.legalMovesBefore(),
                epBefore,
                epAfter,
                secondEp,
                mateBefore,
                mateAfter,
                false,
                isSacrifice,
                null
        );

        String bestBeforeSan = lastStep.san();
        if (evalBefore.bestMoveUci() != null) {
            Move bm = MoveGenerator.findLegalMoveByUci(posBefore, evalBefore.bestMoveUci());
            if (bm != null) {
                bestBeforeSan = San.toSan(posBefore, bm);
            }
        }

        int moverCpBefore = mover == Color.WHITE ? evalBefore.whiteScoreCp() : -evalBefore.whiteScoreCp();
        int moverCpAfter = mover == Color.WHITE ? whiteCp : -whiteCp;
        int cpLoss = Math.max(0, moverCpBefore - moverCpAfter);

        PvLine replyLine = pvLines.isEmpty() ? null : pvLines.getFirst();
        List<String> pvForDelta = new ArrayList<>();
        pvForDelta.add(lastStep.move().toUci());
        if (replyLine != null) {
            pvForDelta.addAll(replyLine.uciMoves());
        }
        PositionDelta delta = PositionDeltaExtractor.extract(
                posBefore,
                lastStep.move(),
                pvForDelta,
                evalBadge,
                null,
                List.of(),
                true
        );

        String verdictTitle = mover.getVietnameseName() + " đi thử " + lastStep.san()
                + "  —  " + cls.getSymbol() + " " + cls.getVietnameseLabel();
        String summary = buildTacticalSummary(lastStep, cls, bestBeforeSan, cpLoss, mateBefore, mateAfter, replyLine, delta);
        String detail = buildDetailNote(delta, replyLine, bestBeforeSan, lastStep.san());

        return new SandboxAnalysis(
                seq, targetFen, stm, whiteCp, whiteMate, evalBadge, whiteWinPct,
                cls, verdictTitle, summary, detail, pvLines, true
        );
    }

    private Evaluation evaluateCached(Engine engine, String fen, Position pos) {
        synchronized (evalCache) {
            Evaluation cached = evalCache.get(fen);
            if (cached != null) {
                return cached;
            }
        }
        Evaluation computed = engine.analyse(pos.copy(), MULTI_PV_LIMIT);
        synchronized (evalCache) {
            evalCache.put(fen, computed);
        }
        return computed;
    }

    static List<PvLine> buildPvLines(Position pos, Evaluation eval) {
        List<PvLine> out = new ArrayList<>();
        if (eval == null) {
            return out;
        }
        List<Evaluation.CandidateLine> source = eval.candidateLines();
        if (source.isEmpty() && eval.bestMoveUci() != null) {
            source = List.of(new Evaluation.CandidateLine(
                    1, eval.bestMoveUci(), eval.whiteScoreCp(), eval.whiteMateIn(),
                    eval.whiteExpectedPoints(), eval.pvUci()
            ));
        }

        for (Evaluation.CandidateLine cand : source) {
            if (out.size() >= 3) {
                break;
            }
            List<String> rawPv = cand.pv() != null && !cand.pv().isEmpty()
                    ? cand.pv()
                    : List.of(cand.moveUci());
            Position sim = pos.copy();
            List<String> ucis = new ArrayList<>(MAX_PV_PLIES);
            List<String> sans = new ArrayList<>(MAX_PV_PLIES);
            Square firstFrom = null;
            Square firstTo = null;

            for (String uci : rawPv) {
                if (ucis.size() >= MAX_PV_PLIES) {
                    break;
                }
                Move m = MoveGenerator.findLegalMoveByUci(sim, uci);
                if (m == null) {
                    break;
                }
                if (firstFrom == null) {
                    firstFrom = m.from();
                    firstTo = m.to();
                }
                ucis.add(m.toUci());
                sans.add(San.toSan(sim, m));
                sim.makeMove(m);
            }
            if (ucis.isEmpty()) {
                continue;
            }
            String formatted = formatPvNotation(pos, sans);
            out.add(new PvLine(
                    out.size() + 1,
                    cand.whiteCp(),
                    cand.whiteMate(),
                    formatWhiteEvalBadge(cand.whiteCp(), cand.whiteMate()),
                    ucis.getFirst(),
                    sans.getFirst(),
                    firstFrom,
                    firstTo,
                    List.copyOf(ucis),
                    List.copyOf(sans),
                    formatted
            ));
        }
        return out;
    }

    private static String buildTacticalSummary(
            SandboxExplorer.SandboxStep step,
            MoveClassification cls,
            String bestBeforeSan,
            int cpLoss,
            Integer mateBefore,
            Integer mateAfter,
            PvLine replyLine,
            PositionDelta delta
    ) {
        Color opp = step.mover().opposite();
        String refutation = replyLine != null ? replyLine.firstMoveSan() : "";

        if (mateAfter != null && mateAfter < 0) {
            return "Nguy hiểm! Nước " + step.san() + " để " + opp.getVietnameseName()
                    + " ép chiếu hết trong " + Math.abs(mateAfter) + " nước"
                    + (refutation.isBlank() ? "." : (" bắt đầu bằng " + refutation + " (bấm ▶ Xem để thấy rõ)."));
        }
        if (mateBefore != null && mateBefore > 0 && (mateAfter == null || mateAfter <= 0)) {
            return "Bỏ lỡ đòn chiếu hết trong " + mateBefore + " nước! Đáng ra nên đi " + bestBeforeSan + ".";
        }

        boolean bad = cls == MoveClassification.BLUNDER || cls == MoveClassification.MISTAKE || cls == MoveClassification.MISS;
        if (bad) {
            String lossStr = String.format(Locale.US, "%.1f", cpLoss / 100.0);
            StringBuilder sb = new StringBuilder();
            sb.append("Thế cờ tụt khoảng -").append(lossStr).append(" tốt");
            if (!refutation.isBlank()) {
                sb.append(" vì ").append(opp.getVietnameseName()).append(" phản đòn ngay bằng ").append(refutation);
            }
            if (delta != null && !delta.undefendedFriendlyPieces().isEmpty()) {
                sb.append(" (lộ điểm yếu ở ").append(delta.undefendedFriendlyPieces().getFirst()).append(")");
            }
            sb.append(". Phương án tốt nhất trước đó là ").append(bestBeforeSan).append(".");
            return sb.toString();
        }
        if (cls == MoveClassification.INACCURACY) {
            return "Hơi kém sắc hơn " + bestBeforeSan + " (~-" + String.format(Locale.US, "%.1f", cpLoss / 100.0)
                    + " tốt). Đối phương đáp trả tốt nhất bằng " + (refutation.isBlank() ? "nước phòng thủ" : refutation) + ".";
        }
        if (cls == MoveClassification.BRILLIANT || cls == MoveClassification.GREAT || cls == MoveClassification.BEST) {
            StringBuilder sb = new StringBuilder("Chuẩn xác! ");
            if (delta != null && !delta.newlyThreatenedEnemyPieces().isEmpty()) {
                sb.append("Tạo sức ép trực tiếp lên ")
                        .append(String.join(", ", delta.newlyThreatenedEnemyPieces())).append(". ");
            }
            if (!refutation.isBlank()) {
                sb.append(opp.getVietnameseName()).append(" buộc phải đối phó bằng ").append(refutation).append(".");
            }
            return sb.toString().trim();
        }
        return "Nước đi ổn định" + (bestBeforeSan.equals(step.san()) ? "" : (" (" + bestBeforeSan + " nhỉnh hơn nhẹ)"))
                + (refutation.isBlank() ? "." : (". Đối phương đáp trả tốt nhất bằng " + refutation + "."));
    }

    private static String buildDetailNote(
            PositionDelta delta,
            PvLine replyLine,
            String bestBeforeSan,
            String playedSan
    ) {
        List<String> parts = new ArrayList<>();
        if (delta != null && !delta.newlyControlledSquares().isEmpty()) {
            String gained = delta.newlyControlledSquares().stream()
                    .limit(5)
                    .map(Square::toAlgebraic)
                    .collect(Collectors.joining(", "));
            parts.add("Chiếm thêm ô: " + gained);
        }
        if (delta != null && !delta.undefendedFriendlyPieces().isEmpty()) {
            parts.add("Quân bị mỏng bảo vệ: " + String.join(", ", delta.undefendedFriendlyPieces()));
        }
        if (replyLine != null && !replyLine.formattedLine().isBlank()) {
            parts.add("Phản đòn dự kiến: " + replyLine.formattedLine());
        } else if (!bestBeforeSan.equals(playedSan)) {
            parts.add("Gợi ý thay thế: " + bestBeforeSan);
        }
        return String.join("  ·  ", parts);
    }

    static String formatPvNotation(Position startPos, List<String> sans) {
        if (sans == null || sans.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int moveNo = Math.max(1, startPos.getFullmoveNumber());
        Color side = startPos.getSideToMove();
        for (int i = 0; i < sans.size(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            if (side == Color.WHITE) {
                sb.append(moveNo).append(". ").append(sans.get(i));
            } else {
                if (i == 0) {
                    sb.append(moveNo).append("... ").append(sans.get(i));
                } else {
                    sb.append(sans.get(i));
                }
                moveNo++;
            }
            side = side.opposite();
        }
        return sb.toString();
    }

    public static String formatWhiteEvalBadge(int whiteCp, Integer whiteMateIn) {
        if (whiteMateIn != null) {
            if (whiteMateIn == 0) {
                return whiteCp >= 0 ? "+#" : "-#";
            }
            return (whiteMateIn > 0 ? "+M" : "-M") + Math.abs(whiteMateIn);
        }
        double pawns = whiteCp / 100.0;
        if (Math.abs(pawns) < 0.05) {
            return "0.0";
        }
        return String.format(Locale.US, "%+.1f", pawns);
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
