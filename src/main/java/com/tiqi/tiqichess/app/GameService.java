package com.tiqi.tiqichess.app;

import com.tiqi.tiqichess.analysis.GameStatsSummary;
import com.tiqi.tiqichess.analysis.LiveMoveEvaluator;
import com.tiqi.tiqichess.analysis.SandboxAnalyzer;
import com.tiqi.tiqichess.analysis.StatsExtractor;
import com.tiqi.tiqichess.coach.CoachService;
import com.tiqi.tiqichess.coach.GeminiCoachClient;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.GameResult;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.Pgn;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Termination;
import com.tiqi.tiqichess.data.BotLevelRepository;
import com.tiqi.tiqichess.data.DatabaseInitializer;
import com.tiqi.tiqichess.data.GameRepository;
import com.tiqi.tiqichess.data.PlayerProfile;
import com.tiqi.tiqichess.data.PlayerRepository;
import com.tiqi.tiqichess.engine.AdvancedBotProfile;
import com.tiqi.tiqichess.engine.BotLevel;
import com.tiqi.tiqichess.engine.Engine;
import com.tiqi.tiqichess.engine.Evaluation;
import com.tiqi.tiqichess.engine.MaiaLocator;
import com.tiqi.tiqichess.engine.MaiaUciEngine;
import com.tiqi.tiqichess.engine.RandomEngine;
import com.tiqi.tiqichess.engine.SearchLimit;
import com.tiqi.tiqichess.engine.StockfishEngine;
import com.tiqi.tiqichess.engine.StockfishLocator;
import com.tiqi.tiqichess.engine.UpgradedBotEngine;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Tầng điều phối trung tâm của ván đấu (MVCS Service):
 * <ul>
 *   <li>Quản lý 2 tiến trình Stockfish độc lập: {@code botEngine} (giới hạn sức theo Level)
 *       và {@code analysisEngine} (full sức cho chấm nước đi & xét lời mời hòa), theo mục 7.1 Spec.</li>
 *   <li>Chạy suy nghĩ của Bot và ghi DB trên luồng nền để giao diện JavaFX luôn mượt.</li>
 * </ul>
 */
public final class GameService implements AutoCloseable {

    public record MatchSession(
            Long dbGameId,
            PlayerProfile player,
            BotLevel botLevel,
            Color playerColor,
            boolean devTwoPlayer,
            Game game
    ) {
        public String whiteDisplayName() {
            if (devTwoPlayer) return "Người chơi Trắng (Dev)";
            return playerColor == Color.WHITE ? player.displayName() : "Bot " + botLevel.name();
        }

        public String blackDisplayName() {
            if (devTwoPlayer) return "Người chơi Đen (Dev)";
            return playerColor == Color.BLACK ? player.displayName() : "Bot " + botLevel.name();
        }
    }

    private final AppSettings settings;
    private final SoundEffects soundEffects;
    private final CoachService coachService;
    private final LiveMoveEvaluator liveMoveEvaluator;
    private final SandboxAnalyzer sandboxAnalyzer;
    private final PlayerRepository playerRepository = new PlayerRepository();
    private final BotLevelRepository botLevelRepository = new BotLevelRepository();
    private final GameRepository gameRepository = new GameRepository();

    private final ExecutorService workerPool = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "tiqichess-worker");
        t.setDaemon(true);
        return t;
    });

    /** Luồng ghi DB tuần tự (FIFO) để đảm bảo INSERT và DELETE khi Lùi bước không bao giờ đụng khóa (GameId, Ply). */
    private final ExecutorService dbExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "tiqichess-db-writer");
        t.setDaemon(true);
        return t;
    });

    private boolean dbAvailable = false;
    private String dbStatusMessage = "Chưa kiểm tra";

    private volatile Engine botStockfishEngine;
    private volatile Engine analysisStockfishEngine;
    private volatile MaiaUciEngine maiaEngine;
    private volatile int maiaDetectedElo = 1500;
    private volatile String maiaStatusMessage = "Chưa gắn Lc0 / Trọng số Maia";
    private final RandomEngine randomEngine = new RandomEngine();
    private final Random botRng = new Random();
    private String stockfishStatusMessage = "Chưa kiểm tra";

    private PlayerProfile activePlayer = new PlayerProfile(1, "Người chơi 1", java.time.LocalDateTime.now());
    private MatchSession currentSession;
    private long turnStartNanos = System.nanoTime();

    public GameService(AppSettings settings, SoundEffects soundEffects) {
        this.settings = settings;
        this.soundEffects = soundEffects;
        this.coachService = new CoachService(settings, this::getAnalysisEngine, new GeminiCoachClient());
        this.liveMoveEvaluator = new LiveMoveEvaluator(this::getAnalysisEngine);
        this.sandboxAnalyzer = new SandboxAnalyzer(this::getAnalysisEngine);
    }

    public CoachService getCoachService() {
        return coachService;
    }

    public LiveMoveEvaluator getLiveMoveEvaluator() {
        return liveMoveEvaluator;
    }

    public SandboxAnalyzer getSandboxAnalyzer() {
        return sandboxAnalyzer;
    }

    public SoundEffects getSoundEffects() {
        return soundEffects;
    }

    public void initialize() {
        DatabaseInitializer.InitStatus dbInit = DatabaseInitializer.initialize();
        this.dbAvailable = dbInit.connected();
        this.dbStatusMessage = dbInit.message();

        if (dbAvailable) {
            try {
                List<PlayerProfile> profiles = playerRepository.findAll();
                if (!profiles.isEmpty()) {
                    activePlayer = profiles.stream()
                            .filter(p -> p.playerId() == settings.getLastPlayerId())
                            .findFirst()
                            .orElse(profiles.getFirst());
                }
            } catch (SQLException e) {
                dbAvailable = false;
                dbStatusMessage = "Lỗi tải hồ sơ: " + e.getMessage();
            }
        }

        reloadStockfishEngines();
        reloadMaiaEngine();
    }

    public synchronized void reloadMaiaEngine() {
        closeMaiaQuietly();
        String lc0Cfg = settings.getMaiaLc0Path();
        String weightsCfg = settings.getMaiaWeightsPath();
        Optional<Path> lc0Opt = MaiaLocator.resolveLc0Executable(lc0Cfg);
        Optional<Path> weightsOpt = MaiaLocator.resolveWeightsFile(weightsCfg, lc0Opt.orElse(null));

        if (lc0Opt.isEmpty() && weightsOpt.isEmpty()) {
            this.maiaDetectedElo = 1500;
            this.maiaStatusMessage = "Chưa cấu hình — chọn file lc0.exe và trọng số maia-*.pb.gz để bật Maia (Lc0)";
            return;
        }
        if (lc0Opt.isEmpty()) {
            this.maiaStatusMessage = "Chưa tìm thấy file thực thi lc0.exe hợp lệ";
            return;
        }
        if (weightsOpt.isEmpty()) {
            this.maiaStatusMessage = "Đã thấy lc0.exe nhưng chưa tìm thấy file trọng số Maia (.pb.gz / .onnx)";
            return;
        }

        Path lc0 = lc0Opt.get();
        Path weights = weightsOpt.get();
        try {
            this.maiaEngine = new MaiaUciEngine(lc0, weights);
            this.maiaDetectedElo = MaiaLocator.detectEloFromWeightsName(weights.getFileName().toString());
            this.maiaStatusMessage = "Sẵn sàng: " + maiaEngine.getEngineName()
                    + " · " + weights.getFileName() + " (~" + maiaDetectedElo + " Elo)";
        } catch (Exception e) {
            closeMaiaQuietly();
            this.maiaStatusMessage = "Không khởi chạy được Maia / Lc0: " + e.getMessage();
        }
    }

    public CompletableFuture<Void> reloadMaiaEngineAsync() {
        return CompletableFuture.runAsync(this::reloadMaiaEngine, workerPool);
    }

    private synchronized MaiaUciEngine snapshotMaiaEngine() {
        return (maiaEngine != null && maiaEngine.isAvailable()) ? maiaEngine : null;
    }

    public boolean isMaiaAvailable() {
        return maiaEngine != null && maiaEngine.isAvailable();
    }

    public String getMaiaStatusMessage() {
        return maiaStatusMessage;
    }

    public int getMaiaDetectedElo() {
        return maiaDetectedElo;
    }

    public synchronized void reloadStockfishEngines() {
        closeStockfishQuietly();
        Optional<Path> resolved = StockfishLocator.resolve(settings.getStockfishPath());
        if (resolved.isEmpty()) {
            this.stockfishStatusMessage = "Không tìm thấy Stockfish — đang dùng RandomEngine dự phòng";
            return;
        }

        Path path = resolved.get();
        try {
            this.botStockfishEngine = new StockfishEngine(path);
            this.analysisStockfishEngine = new StockfishEngine(path);
            this.stockfishStatusMessage = "Sẵn sàng: " + botStockfishEngine.getEngineName() + " (" + path.getFileName() + ")";
        } catch (Exception e) {
            closeStockfishQuietly();
            this.stockfishStatusMessage = "Không khởi chạy được Stockfish (" + e.getMessage() + ") — dùng RandomEngine";
        }
    }

    private synchronized Engine snapshotBotStockfishEngine() {
        return (botStockfishEngine != null && botStockfishEngine.isAvailable()) ? botStockfishEngine : null;
    }

    public boolean isDbAvailable() {
        return dbAvailable;
    }

    public String getDbStatusMessage() {
        return dbStatusMessage;
    }

    public boolean isStockfishAvailable() {
        return botStockfishEngine != null && botStockfishEngine.isAvailable()
                && analysisStockfishEngine != null && analysisStockfishEngine.isAvailable();
    }

    public String getStockfishStatusMessage() {
        return stockfishStatusMessage;
    }

    public Optional<Engine> getAnalysisEngine() {
        return isStockfishAvailable() ? Optional.of(analysisStockfishEngine) : Optional.empty();
    }

    public PlayerProfile getActivePlayer() {
        return activePlayer;
    }

    public void setActivePlayer(PlayerProfile profile) {
        if (profile != null) {
            this.activePlayer = profile;
            settings.setLastPlayerId(profile.playerId());
            settings.save();
        }
    }

    public List<PlayerProfile> loadProfiles() {
        if (!dbAvailable) {
            return List.of(activePlayer);
        }
        try {
            return playerRepository.findAll();
        } catch (SQLException e) {
            dbAvailable = false;
            dbStatusMessage = "Mất kết nối DB: " + e.getMessage();
            return List.of(activePlayer);
        }
    }

    public PlayerProfile createProfile(String name) throws SQLException {
        PlayerProfile created = playerRepository.createOrGet(name);
        setActivePlayer(created);
        return created;
    }

    public List<BotLevel> getAvailableBotLevels() {
        Map<Integer, BotLevel> merged = new LinkedHashMap<>();
        for (BotLevel def : BotLevel.defaults()) {
            merged.put(def.levelId(), def);
        }
        for (BotLevel dbLvl : botLevelRepository.findAll()) {
            if (merged.containsKey(dbLvl.levelId())) {
                merged.put(dbLvl.levelId(), dbLvl);
            }
        }
        List<BotLevel> normalized = new ArrayList<>();
        for (BotLevel lvl : merged.values()) {
            normalized.add(lvl.isMaiaLevel() ? lvl.withApproxElo(maiaDetectedElo) : lvl);
        }

        if (!isStockfishAvailable()) {
            return normalized.stream()
                    .filter(l -> l.isRandomFallback() || l.isMaiaLevel())
                    .toList();
        }
        return normalized.stream()
                .filter(l -> !l.isRandomFallback())
                .toList();
    }

    public MatchSession startNewMatch(BotLevel requestedLevel, Color playerColor, boolean devTwoPlayer) {
        Game game = new Game();
        BotLevel effectiveLevel = requestedLevel;
        if (!devTwoPlayer) {
            if (requestedLevel != null && requestedLevel.isMaiaLevel() && isMaiaAvailable()) {
                effectiveLevel = requestedLevel.withApproxElo(maiaDetectedElo);
                maiaEngine.configure(effectiveLevel);
                maiaEngine.newGame();
            } else if (!isStockfishAvailable() || requestedLevel == null || requestedLevel.isRandomFallback() || requestedLevel.isMaiaLevel()) {
                effectiveLevel = BotLevel.defaults().getFirst(); // Level 0 - RandomEngine
                randomEngine.configure(effectiveLevel);
                randomEngine.newGame();
            } else {
                botStockfishEngine.configure(effectiveLevel);
                botStockfishEngine.newGame();
            }
        }

        Long dbGameId = null;
        if (!devTwoPlayer && dbAvailable) {
            try {
                dbGameId = gameRepository.createGame(
                        activePlayer.playerId(),
                        effectiveLevel.levelId(),
                        playerColor,
                        game.getStartFen()
                );
            } catch (SQLException e) {
                dbAvailable = false;
                dbStatusMessage = "Không lưu được lịch sử (" + e.getMessage() + ")";
            }
        }

        this.currentSession = new MatchSession(dbGameId, activePlayer, effectiveLevel, playerColor, devTwoPlayer, game);
        this.turnStartNanos = System.nanoTime();
        soundEffects.playGameStart();
        return currentSession;
    }

    public MatchSession getCurrentSession() {
        return currentSession;
    }

    public PlayedMove applyHumanMove(Move move) {
        if (currentSession == null) {
            throw new IllegalStateException("Chưa có ván đấu nào đang mở");
        }
        int thinkMs = (int) ((System.nanoTime() - turnStartNanos) / 1_000_000L);
        PlayedMove pm = currentSession.game().playMove(move, thinkMs);
        this.turnStartNanos = System.nanoTime();
        boolean isSelfSound = !currentSession.devTwoPlayer() || pm.side() == Color.WHITE;
        triggerMoveAudio(pm, isSelfSound, currentSession.game().isOver());
        persistMoveAndCheckEndAsync(currentSession, pm);
        return pm;
    }

    /** Nhịp nghỉ tối thiểu (ms) trước khi Bot xuất quân để người chơi xem trọn hoạt ảnh nước đi của chính mình. */
    private static final long MIN_BOT_TURN_PACE_MS = 920L;

    public CompletableFuture<PlayedMove> computeAndApplyBotMoveAsync() {
        MatchSession session = this.currentSession;
        if (session == null || session.devTwoPlayer() || session.game().isOver()) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.supplyAsync(() -> {
            long start = System.nanoTime();
            com.tiqi.tiqichess.core.Position posCopy = session.game().getPosition().copy();
            String startFen = session.game().getStartFen();
            List<PlayedMove> movesSnap = List.copyOf(session.game().getMoves());

            Move chosen;
            MaiaUciEngine activeMaia = session.botLevel().isMaiaLevel() ? snapshotMaiaEngine() : null;
            Engine activeBotSf = (!session.botLevel().isRandomFallback() && !session.botLevel().isMaiaLevel())
                    ? snapshotBotStockfishEngine()
                    : null;

            if (session.botLevel().isMaiaLevel() && activeMaia != null) {
                chosen = activeMaia.bestMove(posCopy, SearchLimit.byDepth(1));
            } else if (session.botLevel().isUpgradedMultiPv() && activeBotSf != null) {
                AdvancedBotProfile profile = session.botLevel().advancedProfile();
                chosen = UpgradedBotEngine.chooseMove(profile, posCopy, startFen, movesSnap, activeBotSf, botRng);
            } else if (activeBotSf != null) {
                chosen = activeBotSf.bestMove(posCopy, SearchLimit.fromBotLevel(session.botLevel()));
            } else {
                chosen = randomEngine.bestMove(posCopy, SearchLimit.fromBotLevel(session.botLevel()));
            }
            if (chosen == null) {
                return null;
            }
            long engineMs = (System.nanoTime() - start) / 1_000_000L;
            if (!settings.isReducedMotion() && engineMs < MIN_BOT_TURN_PACE_MS) {
                try {
                    Thread.sleep(MIN_BOT_TURN_PACE_MS - engineMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return null;
                }
            }
            if (this.currentSession != session || session.game().isOver()) {
                return null;
            }
            PlayedMove pm = session.game().playMove(chosen, (int) engineMs);
            this.turnStartNanos = System.nanoTime();
            triggerMoveAudio(pm, false, session.game().isOver());
            persistMoveAndCheckEndAsync(session, pm);
            return pm;
        }, workerPool);
    }

    public boolean canUndoCurrentMatch() {
        MatchSession session = this.currentSession;
        if (session == null) {
            return false;
        }
        return session.game().canUndoForPlayer(session.playerColor(), session.devTwoPlayer());
    }

    /**
     * Lùi 1 bước ở ván hiện tại, phát âm thanh đặt quân và đồng bộ thu hồi nước đi trong DB theo thứ tự FIFO.
     */
    public List<PlayedMove> undoLastTurn() {
        MatchSession session = this.currentSession;
        if (session == null) {
            return List.of();
        }
        List<PlayedMove> undone = session.game().undoTurnForPlayer(
                session.playerColor(),
                session.devTwoPlayer()
        );
        if (undone.isEmpty()) {
            return List.of();
        }
        this.turnStartNanos = System.nanoTime();
        soundEffects.playMove();
        int remainingPlies = session.game().getMoves().size();
        rollbackMovesInDbAsync(session, remainingPlies);
        return undone;
    }

    public boolean canRedoCurrentMatch() {
        MatchSession session = this.currentSession;
        if (session == null) {
            return false;
        }
        return session.game().canRedoTurn();
    }

    /**
     * Quay lại bước vừa lùi nhầm (Redo), phát âm thanh đặt quân và đồng bộ ghi lại các nước đi vào DB theo thứ tự FIFO.
     */
    public List<PlayedMove> redoLastTurn() {
        MatchSession session = this.currentSession;
        if (session == null) {
            return List.of();
        }
        List<PlayedMove> redone = session.game().redoLastTurn();
        if (redone.isEmpty()) {
            return List.of();
        }
        this.turnStartNanos = System.nanoTime();
        PlayedMove last = redone.getLast();
        boolean isSelfSound = !session.devTwoPlayer()
                ? last.side() == session.playerColor()
                : last.side() == Color.WHITE;
        triggerMoveAudio(last, isSelfSound, session.game().isOver());
        persistRedoneMovesAsync(session, redone);
        return redone;
    }

    private void persistRedoneMovesAsync(MatchSession session, List<PlayedMove> redone) {
        if (session.devTwoPlayer() || session.dbGameId() == null || !dbAvailable || redone.isEmpty()) {
            return;
        }
        List<PlayedMove> batchSnap = List.copyOf(redone);
        boolean gameOverSnap = session.game().isOver();
        GameResult resultSnap = session.game().getResult();
        Termination termSnap = session.game().getTermination();
        List<PlayedMove> allMovesSnap = gameOverSnap ? List.copyOf(session.game().getMoves()) : List.of();
        String pgnSnap = gameOverSnap ? exportSessionPgn(session) : null;

        dbExecutor.submit(() -> {
            if (!dbAvailable) {
                return;
            }
            try {
                for (PlayedMove pm : batchSnap) {
                    gameRepository.insertPlayedMove(session.dbGameId(), pm);
                }
                if (gameOverSnap) {
                    GameStatsSummary stats = StatsExtractor.extract(allMovesSnap, session.playerColor(), null);
                    gameRepository.finishGame(
                            session.dbGameId(),
                            session.playerColor(),
                            resultSnap,
                            termSnap,
                            allMovesSnap.size(),
                            pgnSnap,
                            stats
                    );
                }
            } catch (SQLException ignored) {
            }
        });
    }

    public void resignCurrentMatch() {
        if (currentSession == null || currentSession.game().isOver()) {
            return;
        }
        Color loser = currentSession.devTwoPlayer()
                ? currentSession.game().getSideToMove()
                : currentSession.playerColor();
        currentSession.game().resign(loser);
        soundEffects.playGameEnd();
        finalizeMatchInDbAsync(currentSession);
    }

    /**
     * Xét đề nghị hòa của người chơi theo đúng mục 6.2 Spec:
     * Bot đồng ý hòa khi đã qua nước thứ 30 (tức ≥ 60 ply) và đánh giá Stockfish nằm trong khoảng ±50 cp (±0.5 tốt).
     */
    public CompletableFuture<Boolean> offerDrawToBotAsync() {
        MatchSession session = this.currentSession;
        if (session == null || session.game().isOver()) {
            return CompletableFuture.completedFuture(false);
        }
        if (session.devTwoPlayer()) {
            session.game().agreeDraw();
            soundEffects.playGameEnd();
            return CompletableFuture.completedFuture(true);
        }

        return CompletableFuture.supplyAsync(() -> {
            int plies = session.game().getMoves().size();
            if (plies < 60) {
                return false;
            }
            Engine evalEngine = isStockfishAvailable() ? analysisStockfishEngine : randomEngine;
            Evaluation eval = evalEngine.analyse(session.game().getPosition().copy(), SearchLimit.byDepth(10));
            int cp = eval.effectiveCpFor(Color.WHITE);
            if (Math.abs(cp) <= 50) {
                session.game().agreeDraw();
                soundEffects.playGameEnd();
                finalizeMatchInDbAsync(session);
                return true;
            }
            return false;
        }, workerPool);
    }

    private void triggerMoveAudio(PlayedMove pm, boolean isSelfMove, boolean gameOver) {
        soundEffects.playPlayedMove(pm, isSelfMove, gameOver);
    }

    private void persistMoveAndCheckEndAsync(MatchSession session, PlayedMove pm) {
        if (session.devTwoPlayer() || session.dbGameId() == null || !dbAvailable) {
            return;
        }
        boolean gameOverSnap = session.game().isOver();
        GameResult resultSnap = session.game().getResult();
        Termination termSnap = session.game().getTermination();
        List<PlayedMove> movesSnap = gameOverSnap ? List.copyOf(session.game().getMoves()) : List.of();
        String pgnSnap = gameOverSnap ? exportSessionPgn(session) : null;

        dbExecutor.submit(() -> {
            if (!dbAvailable) {
                return;
            }
            try {
                gameRepository.insertPlayedMove(session.dbGameId(), pm);
                if (gameOverSnap) {
                    GameStatsSummary stats = StatsExtractor.extract(movesSnap, session.playerColor(), null);
                    gameRepository.finishGame(
                            session.dbGameId(),
                            session.playerColor(),
                            resultSnap,
                            termSnap,
                            movesSnap.size(),
                            pgnSnap,
                            stats
                    );
                }
            } catch (SQLException e) {
                dbAvailable = false;
                dbStatusMessage = "Lỗi ghi DB: " + e.getMessage();
            }
        });
    }

    private void rollbackMovesInDbAsync(MatchSession session, int remainingPlies) {
        if (session.devTwoPlayer() || session.dbGameId() == null || !dbAvailable) {
            return;
        }
        dbExecutor.submit(() -> {
            if (!dbAvailable) {
                return;
            }
            try {
                gameRepository.rollbackMovesAfterPly(session.dbGameId(), remainingPlies);
            } catch (SQLException e) {
                dbAvailable = false;
                dbStatusMessage = "Lỗi hoàn tác DB: " + e.getMessage();
            }
        });
    }

    private void finalizeMatchInDbAsync(MatchSession session) {
        if (session.devTwoPlayer() || session.dbGameId() == null || !dbAvailable) {
            return;
        }
        GameResult resultSnap = session.game().getResult();
        Termination termSnap = session.game().getTermination();
        List<PlayedMove> movesSnap = List.copyOf(session.game().getMoves());
        String pgnSnap = exportSessionPgn(session);

        dbExecutor.submit(() -> {
            if (!dbAvailable) {
                return;
            }
            try {
                GameStatsSummary stats = StatsExtractor.extract(movesSnap, session.playerColor(), null);
                gameRepository.finishGame(
                        session.dbGameId(),
                        session.playerColor(),
                        resultSnap,
                        termSnap,
                        movesSnap.size(),
                        pgnSnap,
                        stats
                );
            } catch (SQLException e) {
                dbAvailable = false;
                dbStatusMessage = "Lỗi lưu kết quả ván: " + e.getMessage();
            }
        });
    }

    public String exportSessionPgn(MatchSession session) {
        return Pgn.export(session.game(), session.whiteDisplayName(), session.blackDisplayName(), "TiqiChess vs Bot");
    }

    public GameRepository getGameRepository() {
        return gameRepository;
    }

    private void closeStockfishQuietly() {
        if (botStockfishEngine != null) {
            botStockfishEngine.close();
            botStockfishEngine = null;
        }
        if (analysisStockfishEngine != null) {
            analysisStockfishEngine.close();
            analysisStockfishEngine = null;
        }
    }

    private void closeMaiaQuietly() {
        if (maiaEngine != null) {
            maiaEngine.close();
            maiaEngine = null;
        }
    }

    @Override
    public void close() {
        sandboxAnalyzer.close();
        liveMoveEvaluator.close();
        coachService.close();
        workerPool.shutdownNow();
        dbExecutor.shutdown();
        closeMaiaQuietly();
        closeStockfishQuietly();
    }
}
