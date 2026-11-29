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
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Engine UCI chuyên biệt cho **Maia Chess** chạy trên nền {@code Lc0 (Leela Chess Zero)}:
 * nạp trực tiếp file trọng số {@code WeightsFile}, có bảo vệ timeout chống treo tiến trình không chuẩn UCI
 * và phát hiện ngay trường hợp {@code Lc0} thoát sớm (EOF) trước khi trả về {@code bestmove}.
 */
public final class MaiaUciEngine implements Engine {

    private static final long STARTUP_TIMEOUT_MS = 8_000L;
    private static final long MOVE_QUERY_TIMEOUT_MS = 10_000L;

    @FunctionalInterface
    interface IoSupplier<T> {
        T get() throws Exception;
    }

    private final Path lc0ExecutablePath;
    private final Path weightsFilePath;
    private Process process;
    private BufferedReader reader;
    private BufferedWriter writer;
    private String engineName = "Lc0 (Maia)";
    private boolean closed = false;

    public MaiaUciEngine(Path lc0ExecutablePath, Path weightsFilePath) throws IOException {
        this.lc0ExecutablePath = lc0ExecutablePath;
        this.weightsFilePath = weightsFilePath;
        startProcess();
    }

    static <T> T runWithTimeout(IoSupplier<T> action, long timeoutMs, String timeoutMessage) throws IOException {
        CompletableFuture<T> future = new CompletableFuture<>();
        Thread worker = new Thread(() -> {
            try {
                future.complete(action.get());
            } catch (Throwable t) {
                future.completeExceptionally(t);
            }
        }, "maia-uci-io-guard");
        worker.setDaemon(true);
        worker.start();

        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException te) {
            worker.interrupt();
            throw new IOException(timeoutMessage, te);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IOException("Đã hủy chờ phản hồi từ Lc0", ie);
        } catch (ExecutionException ee) {
            Throwable cause = ee.getCause() != null ? ee.getCause() : ee;
            if (cause instanceof IOException ioe) {
                throw ioe;
            }
            throw new IOException(cause.getMessage(), cause);
        }
    }

    private synchronized void startProcess() throws IOException {
        closeProcessQuietly();
        ProcessBuilder pb = new ProcessBuilder(lc0ExecutablePath.toString());
        if (lc0ExecutablePath.getParent() != null) {
            pb.directory(lc0ExecutablePath.getParent().toFile());
        }
        pb.redirectErrorStream(true);
        this.process = pb.start();
        this.reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));

        try {
            BufferedReader r = this.reader;
            BufferedWriter w = this.writer;
            this.engineName = runWithTimeout(
                    () -> performHandshakeOverStreams(r, w, this.weightsFilePath),
                    STARTUP_TIMEOUT_MS,
                    "Tiến trình Lc0 quá hạn 8 giây không phản hồi UCI (hãy kiểm tra lại file lc0.exe và trọng số Maia)"
            );
        } catch (IOException ex) {
            closeProcessQuietly();
            throw ex;
        }
    }

    static String performHandshakeOverStreams(
            BufferedReader reader,
            BufferedWriter writer,
            Path weightsFilePath
    ) throws IOException {
        String detectedName = "Lc0 (Maia)";
        writeLine(writer, "uci");
        String line;
        boolean gotUciOk = false;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.startsWith("id name ")) {
                detectedName = trimmed.substring("id name ".length()).trim();
            } else if ("uciok".equals(trimmed)) {
                gotUciOk = true;
                break;
            }
        }
        if (!gotUciOk) {
            throw new IOException("Tiến trình Lc0 kết thúc trước khi phản hồi uciok");
        }

        writeLine(writer, "setoption name WeightsFile value " + weightsFilePath.toString());
        writeLine(writer, "setoption name Threads value 1");
        waitReadyOverStreams(reader, writer);
        return detectedName;
    }

    static String queryNodesOneOverStreams(
            BufferedReader reader,
            BufferedWriter writer,
            Position pos
    ) throws IOException {
        writeLine(writer, "position fen " + pos.toFen());
        writeLine(writer, "go nodes 1");

        String fallbackPvMove = null;
        boolean sawBestMove = false;
        String line;
        while ((line = reader.readLine()) != null) {
            String trimmed = line.trim();
            if (trimmed.startsWith("info ") && trimmed.contains(" pv ")) {
                int pvIdx = trimmed.indexOf(" pv ");
                String rest = trimmed.substring(pvIdx + 4).trim();
                if (!rest.isEmpty()) {
                    fallbackPvMove = rest.split("\\s+")[0];
                }
            } else if (trimmed.startsWith("bestmove ")) {
                sawBestMove = true;
                String[] tokens = trimmed.split("\\s+");
                if (tokens.length >= 2 && !"(none)".equals(tokens[1])) {
                    return tokens[1];
                }
                break;
            }
        }
        if (!sawBestMove) {
            throw new IOException("Tiến trình Lc0 kết thúc đột ngột trước khi trả về bestmove (hãy kiểm tra tính tương thích của file trọng số Maia)");
        }
        return fallbackPvMove;
    }

    private static void waitReadyOverStreams(BufferedReader reader, BufferedWriter writer) throws IOException {
        writeLine(writer, "isready");
        String line;
        while ((line = reader.readLine()) != null) {
            if ("readyok".equals(line.trim())) {
                return;
            }
        }
        throw new IOException("Lc0 không phản hồi readyok (kiểm tra lại đường dẫn file trọng số Maia)");
    }

    private static void writeLine(BufferedWriter writer, String cmd) throws IOException {
        writer.write(cmd);
        writer.newLine();
        writer.flush();
    }

    @Override
    public synchronized void newGame() {
        if (closed) {
            return;
        }
        try {
            ensureAlive();
            BufferedReader r = this.reader;
            BufferedWriter w = this.writer;
            runWithTimeout(() -> {
                writeLine(w, "ucinewgame");
                waitReadyOverStreams(r, w);
                return Boolean.TRUE;
            }, STARTUP_TIMEOUT_MS, "Lc0 quá hạn khi khởi tạo ván mới");
        } catch (IOException e) {
            try {
                startProcess();
            } catch (IOException ex) {
                throw new IllegalStateException("Không thể khởi tạo ván mới trên Lc0 / Maia: " + ex.getMessage(), ex);
            }
        }
    }

    @Override
    public synchronized void configure(BotLevel level) {
        // Trọng số Maia được cố định qua WeightsFile khi khởi tạo tiến trình
    }

    @Override
    public synchronized Move bestMove(Position pos, SearchLimit limit) {
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        if (legal.isEmpty()) {
            return null;
        }
        try {
            ensureAlive();
            BufferedReader r = this.reader;
            BufferedWriter w = this.writer;
            String uci = runWithTimeout(
                    () -> queryNodesOneOverStreams(r, w, pos),
                    MOVE_QUERY_TIMEOUT_MS,
                    "Lc0 / Maia quá hạn 10 giây khi tính nước đi"
            );
            Move found = uci != null ? MoveGenerator.findLegalMoveByUci(pos, uci) : null;
            if (found != null) {
                return found;
            }
            throw new IOException("Lc0 trả về nước UCI không hợp lệ: " + uci);
        } catch (IOException firstErr) {
            closeProcessQuietly();
            try {
                startProcess();
                BufferedReader r = this.reader;
                BufferedWriter w = this.writer;
                String uci = runWithTimeout(
                        () -> queryNodesOneOverStreams(r, w, pos),
                        MOVE_QUERY_TIMEOUT_MS,
                        "Lc0 / Maia quá hạn khi thử lại"
                );
                Move found = uci != null ? MoveGenerator.findLegalMoveByUci(pos, uci) : null;
                if (found != null) {
                    return found;
                }
                throw new IOException("Lc0 trả về nước UCI không hợp lệ sau khi thử lại: " + uci);
            } catch (IOException retryErr) {
                closeProcessQuietly();
                throw new IllegalStateException("Lc0 / Maia gặp lỗi khi tìm nước đi: " + retryErr.getMessage(), retryErr);
            }
        }
    }

    @Override
    public synchronized Evaluation analyse(Position pos, SearchLimit limit) {
        List<Move> legal = MoveGenerator.generateLegalMoves(pos);
        if (legal.isEmpty()) {
            if (pos.isInCheck(pos.getSideToMove())) {
                int whiteCp = pos.getSideToMove() == Color.WHITE
                        ? -Evaluation.MATE_EQUIVALENT_CP
                        : Evaluation.MATE_EQUIVALENT_CP;
                return new Evaluation(whiteCp, 0, null, List.of(), null, null);
            }
            return new Evaluation(0, null, null, List.of(), null, null);
        }
        try {
            ensureAlive();
            BufferedReader r = this.reader;
            BufferedWriter w = this.writer;
            List<String> lines = runWithTimeout(() -> {
                writeLine(w, "position fen " + pos.toFen());
                writeLine(w, "go nodes 1");
                List<String> out = new ArrayList<>(8);
                String line;
                boolean sawBest = false;
                while ((line = r.readLine()) != null) {
                    String t = line.trim();
                    out.add(t);
                    if (t.startsWith("bestmove ")) {
                        sawBest = true;
                        break;
                    }
                }
                if (!sawBest) {
                    throw new IOException("Lc0 đóng luồng trước khi trả về bestmove");
                }
                return out;
            }, MOVE_QUERY_TIMEOUT_MS, "Lc0 quá hạn khi phân tích");
            return StockfishEngine.parseSearchOutputLines(lines, pos.getSideToMove());
        } catch (IOException e) {
            closeProcessQuietly();
            throw new IllegalStateException("Không thể phân tích trên Lc0 / Maia: " + e.getMessage(), e);
        }
    }

    private void ensureAlive() throws IOException {
        if (closed) {
            throw new IOException("MaiaUciEngine đã đóng");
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

    private void closeProcessQuietly() {
        if (process != null) {
            try {
                if (process.isAlive() && writer != null) {
                    writeLine(writer, "quit");
                    process.waitFor(300, TimeUnit.MILLISECONDS);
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
