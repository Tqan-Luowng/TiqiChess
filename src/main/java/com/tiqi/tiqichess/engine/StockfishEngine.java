package com.tiqi.tiqichess.engine;

import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Position;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * Triển khai {@link Engine} giao tiếp với Stockfish qua UCI, bật sẵn {@code UCI_ShowWDL}
 * để trích xuất trực tiếp xác suất Thắng/Hòa/Thua (Expected Points) của Stockfish 19
 * phục vụ mô hình chấm điểm chuẩn Chess.com Classification V2.
 */
public final class StockfishEngine implements Engine {
    private final Path executablePath;
    private Process process;
    private BufferedReader reader;
    private BufferedWriter writer;
    private String engineName = "Stockfish";
    private BotLevel configuredLevel;
    private boolean closed = false;

    public StockfishEngine(Path executablePath) throws IOException {
        this.executablePath = executablePath;
        startProcess();
    }

    private synchronized void startProcess() throws IOException {
        closeProcessQuietly();
        ProcessBuilder pb = new ProcessBuilder(executablePath.toString());
        if (executablePath.getParent() != null) {
            pb.directory(executablePath.getParent().toFile());
        }
        pb.redirectErrorStream(true);
        this.process = pb.start();
        this.reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));

        sendLine("uci");
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.startsWith("id name ")) {
                this.engineName = trimmed.substring("id name ".length()).trim();
            } else if ("uciok".equals(trimmed)) {
                break;
            }
        }
        sendLine("setoption name Threads value 2");
        sendLine("setoption name Hash value 64");
        sendLine("setoption name UCI_ShowWDL value true");
        waitReady();

        if (configuredLevel != null) {
            applyLevelOptions(configuredLevel);
        }
    }

    private void sendLine(String cmd) throws IOException {
        writer.write(cmd);
        writer.newLine();
        writer.flush();
    }

    private void waitReady() throws IOException {
        sendLine("isready");
        String line;
        while ((line = reader.readLine()) != null) {
            if ("readyok".equals(line.trim())) {
                return;
            }
        }
        throw new IOException("Tiến trình Stockfish đóng luồng trước khi trả về readyok");
    }

    private void applyLevelOptions(BotLevel level) throws IOException {
        sendLine("setoption name MultiPV value 1");
        sendLine("setoption name UCI_LimitStrength value false");
        sendLine("setoption name Skill Level value 20");
        if (level.engineOptions() != null && !level.engineOptions().isBlank()) {
            String[] pairs = level.engineOptions().split(";");
            for (String pair : pairs) {
                int eq = pair.indexOf('=');
                if (eq > 0) {
                    String optName = pair.substring(0, eq).trim();
                    String optVal = pair.substring(eq + 1).trim();
                    sendLine("setoption name " + optName + " value " + optVal);
                }
            }
        }
        waitReady();
    }

    @Override
    public synchronized void newGame() {
        if (closed) {
            return;
        }
        try {
            ensureAlive();
            sendLine("ucinewgame");
            waitReady();
        } catch (IOException e) {
            try {
                startProcess();
                sendLine("ucinewgame");
                waitReady();
            } catch (IOException ex) {
                throw new IllegalStateException("Không thể khởi tạo ván mới trên Stockfish", ex);
            }
        }
    }

    @Override
    public synchronized void configure(BotLevel level) {
        this.configuredLevel = level;
        if (closed || level == null) {
            return;
        }
        try {
            ensureAlive();
            applyLevelOptions(level);
        } catch (IOException e) {
            try {
                startProcess();
            } catch (IOException ex) {
                throw new IllegalStateException("Không thể cấu hình mức độ khó cho Stockfish", ex);
            }
        }
    }

    @Override
    public synchronized Move bestMove(Position pos, SearchLimit limit) {
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        if (legal.isEmpty()) {
            return null;
        }
        Evaluation eval = runSearchWithRetry(pos, new SearchLimit(limit.depth(), limit.moveTimeMs(), 1));
        if (eval.bestMoveUci() != null) {
            Move found = MoveGenerator.findLegalMoveByUci(pos, eval.bestMoveUci());
            if (found != null) {
                return found;
            }
        }
        return legal.getFirst();
    }

    @Override
    public synchronized Evaluation analyse(Position pos, SearchLimit limit) {
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        if (legal.isEmpty()) {
            if (pos.isInCheck(pos.getSideToMove())) {
                int whiteCp = pos.getSideToMove() == Color.WHITE
                        ? -Evaluation.MATE_EQUIVALENT_CP
                        : Evaluation.MATE_EQUIVALENT_CP;
                double whiteEp = pos.getSideToMove() == Color.WHITE ? 0.0 : 1.0;
                return new Evaluation(whiteCp, 0, null, List.of(), null, null, whiteEp, null);
            }
            return new Evaluation(0, null, null, List.of(), null, null, 0.5, null);
        }
        return runSearchWithRetry(pos, limit);
    }

    private Evaluation runSearchWithRetry(Position pos, SearchLimit limit) {
        try {
            ensureAlive();
            return executeSearch(pos, limit);
        } catch (IOException firstError) {
            try {
                startProcess();
                return executeSearch(pos, limit);
            } catch (IOException retryError) {
                throw new IllegalStateException("Stockfish gặp sự cố và không thể phục hồi sau khi thử lại", retryError);
            }
        }
    }

    private Evaluation executeSearch(Position pos, SearchLimit limit) throws IOException {
        int desiredMultiPv = Math.max(1, limit.multiPv());
        if (desiredMultiPv > 1) {
            sendLine("setoption name MultiPV value " + desiredMultiPv);
        }
        sendLine("position fen " + pos.toFen());

        StringBuilder goCmd = new StringBuilder("go");
        if (limit.depth() > 0) {
            goCmd.append(" depth ").append(limit.depth());
        }
        if (limit.moveTimeMs() > 0) {
            goCmd.append(" movetime ").append(limit.moveTimeMs());
        }
        if (limit.depth() <= 0 && limit.moveTimeMs() <= 0) {
            goCmd.append(" movetime 250");
        }
        sendLine(goCmd.toString());

        List<String> rawLines = new ArrayList<>(32);
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            rawLines.add(trimmed);
            if (trimmed.startsWith("bestmove ")) {
                break;
            }
        }

        if (desiredMultiPv > 1) {
            sendLine("setoption name MultiPV value 1");
        }

        return parseSearchOutputLines(rawLines, pos.getSideToMove());
    }

    /**
     * Phân tích luồng dòng văn bản UCI từ Stockfish (hỗ trợ {@code MultiPV 1..8}, khử trùng nước đi
     * và chuẩn hóa điểm số về góc nhìn Trắng).
     */
    static Evaluation parseSearchOutputLines(List<String> rawLines, Color stm) {
        int signForWhite = stm == Color.WHITE ? 1 : -1;

        int line1WhiteCp = 0;
        Integer line1WhiteMate = null;
        Double line1WhiteEp = null;
        List<String> line1Pv = List.of();

        Integer line2WhiteCp = null;
        Integer line2WhiteMate = null;
        Double line2WhiteEp = null;
        String bestMoveUci = null;

        Map<Integer, Evaluation.CandidateLine> byRank = new LinkedHashMap<>();

        for (String raw : rawLines) {
            if (raw == null) {
                continue;
            }
            String trimmed = raw.trim();
            if (trimmed.startsWith("info ") && trimmed.contains(" score ")) {
                ParsedInfo info = parseInfoLine(trimmed);
                if (info != null) {
                    Double whiteEp = info.whiteExpectedPoints(stm);
                    int whiteCp = 0;
                    Integer whiteMate = null;
                    if (info.mate != null) {
                        whiteMate = info.mate * signForWhite;
                        whiteCp = (whiteMate > 0 ? 1 : -1) * Evaluation.MATE_EQUIVALENT_CP;
                        whiteEp = whiteMate > 0 ? 1.0 : 0.0;
                    } else if (info.cp != null) {
                        whiteCp = info.cp * signForWhite;
                    }

                    if (info.multiPv == 1) {
                        if (info.mate != null || info.cp != null) {
                            line1WhiteCp = whiteCp;
                            line1WhiteMate = whiteMate;
                            if (whiteEp != null) {
                                line1WhiteEp = whiteEp;
                            }
                        }
                        if (!info.pv.isEmpty()) {
                            line1Pv = info.pv;
                        }
                    } else if (info.multiPv == 2) {
                        if (info.mate != null || info.cp != null) {
                            line2WhiteCp = whiteCp;
                            line2WhiteMate = whiteMate;
                            if (whiteEp != null) {
                                line2WhiteEp = whiteEp;
                            }
                        }
                    }

                    if (!info.pv.isEmpty() && (info.mate != null || info.cp != null)) {
                        byRank.put(info.multiPv, new Evaluation.CandidateLine(
                                info.multiPv,
                                info.pv.getFirst(),
                                whiteCp,
                                whiteMate,
                                whiteEp,
                                info.pv
                        ));
                    }
                }
            } else if (trimmed.startsWith("bestmove ")) {
                String[] tokens = trimmed.split("\\s+");
                if (tokens.length >= 2 && !"(none)".equals(tokens[1])) {
                    bestMoveUci = tokens[1];
                }
                break;
            }
        }

        if (bestMoveUci == null && !line1Pv.isEmpty()) {
            bestMoveUci = line1Pv.getFirst();
        }

        List<Evaluation.CandidateLine> sortedCandidates = new ArrayList<>(byRank.size());
        Set<String> seenMoves = new HashSet<>();
        byRank.values().stream()
                .sorted(Comparator.comparingInt(Evaluation.CandidateLine::multipvRank))
                .forEach(cand -> {
                    if (seenMoves.add(cand.moveUci())) {
                        sortedCandidates.add(cand);
                    }
                });

        return new Evaluation(
                line1WhiteCp, line1WhiteMate, bestMoveUci, line1Pv,
                line2WhiteCp, line2WhiteMate, line1WhiteEp, line2WhiteEp,
                sortedCandidates
        );
    }

    private record ParsedInfo(int multiPv, Integer cp, Integer mate, Integer wdlWin, Integer wdlDraw, Integer wdlLoss, List<String> pv) {
        Double whiteExpectedPoints(Color stm) {
            if (wdlWin == null || wdlDraw == null || wdlLoss == null) {
                return null;
            }
            double total = wdlWin + wdlDraw + wdlLoss;
            if (total <= 0) {
                return null;
            }
            double stmEp = (wdlWin + 0.5 * wdlDraw) / total;
            return stm == Color.WHITE ? stmEp : (1.0 - stmEp);
        }
    }

    private static ParsedInfo parseInfoLine(String line) {
        if (line.contains("upperbound") || line.contains("lowerbound")) {
            return null;
        }
        String[] tokens = line.split("\\s+");
        int multiPv = 1;
        Integer cp = null;
        Integer mate = null;
        Integer w = null, d = null, l = null;
        List<String> pv = List.of();

        for (int i = 0; i < tokens.length; i++) {
            switch (tokens[i]) {
                case "multipv" -> {
                    if (i + 1 < tokens.length) {
                        multiPv = parseIntSafe(tokens[++i], 1);
                    }
                }
                case "score" -> {
                    if (i + 2 < tokens.length) {
                        String kind = tokens[++i];
                        int val = parseIntSafe(tokens[++i], 0);
                        if ("cp".equals(kind)) {
                            cp = val;
                        } else if ("mate".equals(kind)) {
                            mate = val;
                        }
                    }
                }
                case "wdl" -> {
                    if (i + 3 < tokens.length) {
                        w = parseIntSafe(tokens[++i], 0);
                        d = parseIntSafe(tokens[++i], 0);
                        l = parseIntSafe(tokens[++i], 0);
                    }
                }
                case "pv" -> {
                    if (i + 1 < tokens.length) {
                        pv = new ArrayList<>(Arrays.asList(tokens).subList(i + 1, tokens.length));
                    }
                    i = tokens.length;
                }
                default -> {
                }
            }
        }
        return new ParsedInfo(multiPv, cp, mate, w, d, l, pv);
    }

    private static int parseIntSafe(String s, int fallback) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private void ensureAlive() throws IOException {
        if (closed) {
            throw new IOException("Engine đã được đóng");
        }
        if (process == null || !process.isAlive()) {
            startProcess();
        }
    }

    @Override
    public synchronized boolean isAvailable() {
        return !closed && process != null && process.isAlive();
    }

    @Override
    public String getEngineName() {
        return engineName;
    }

    public Path getExecutablePath() {
        return executablePath;
    }

    private void closeProcessQuietly() {
        if (process != null) {
            try {
                if (process.isAlive() && writer != null) {
                    sendLine("quit");
                    process.waitFor(500, TimeUnit.MILLISECONDS);
                }
            } catch (Exception ignored) {
            } finally {
                if (process.isAlive()) {
                    process.destroyForcibly();
                }
            }
        }
    }

    @Override
    public synchronized void close() {
        closed = true;
        closeProcessQuietly();
    }
}
