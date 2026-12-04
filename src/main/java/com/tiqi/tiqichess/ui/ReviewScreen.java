package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.analysis.AnalyzedMove;
import com.tiqi.tiqichess.analysis.GameAnalysisResult;
import com.tiqi.tiqichess.analysis.MoveClassification;
import com.tiqi.tiqichess.analysis.SandboxAnalyzer;
import com.tiqi.tiqichess.analysis.SandboxExplorer;
import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.app.ReviewService;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Pgn;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.San;
import com.tiqi.tiqichess.core.Square;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Màn hình Xem lại & Phân tích ván đấu (Post-Match Review & What-If Sandbox — 100% thuần Stockfish 19):
 * <ul>
 *   <li>Chấm điểm toàn ván chuẩn Chess.com V2 ({@link ReviewService}) kèm % Accuracy, huy hiệu từng nước và lưu SQL Server.</li>
 *   <li>Phân tích trực tiếp từng nước đi bằng Stockfish 19 ({@link SandboxAnalyzer} MultiPV 3 + FEN cache):
 *       hiển thị thanh lợi thế, giải thích tiếng Việt, mũi tên #1/#2 và nút {@code ▶ Xem} trình chiếu hoạt ảnh.</li>
 *   <li>Hỗ trợ chế độ <strong>Thử biến / Giả định</strong> ngay tại bất kỳ nước nào (hoặc lùi về trước nước đang xem để thử đi lại),
 *       cho phép tự do cầm cả quân Trắng lẫn Đen và vẽ mũi tên chuột phải kiểu Chess.com.</li>
 * </ul>
 */
public final class ReviewScreen extends BorderPane {

    private record PvPlaybackStep(Position posAfter, Move move) {
    }

    private final GameService gameService;
    private final ReviewService reviewService;
    private final AppSettings settings;
    private final Runnable onBackHome;
    private final Runnable onOpenHistory;
    private final Runnable onContinueSeriesRematch;

    private final BoardView boardView;
    private StackPane framedBoard;

    private final Label headerTitleLbl = new Label("Xem lại & Phân tích ván đấu");
    private final Label openingBadgeLbl = new Label();
    private final Button continueRematchBtn = new Button("Đấu tiếp ván sau");
    private final Button analyzeGameBtn = new Button("Phân tích toàn ván");

    private final Label matchPlayersLbl = new Label("—");
    private final Label matchMetaLbl = new Label("—");

    // Khối tiến trình phân tích toàn ván
    private final VBox analysisProgressBox = new VBox(5);
    private final Label analysisProgressLbl = new Label();
    private final ProgressBar analysisProgressBar = new ProgressBar(0);

    // Khối tổng kết Accuracy % & bảng đếm phân loại
    private final VBox accuracySummaryBox = new VBox(6);
    private final Label whiteAccLbl = new Label();
    private final Label blackAccLbl = new Label();
    private final FlowPane countsFlow = new FlowPane(6, 5);

    // Khối phân tích Stockfish 19 trực tiếp tại nước đang đứng (hoặc nước thử biến)
    private final Label evalPillLbl = new Label("0.0");
    private final ProgressBar balanceBar = new ProgressBar(0.5);
    private final ProgressIndicator plySpinner = new ProgressIndicator();
    private final Button toggleArrowsBtn = new Button("Ẩn vẽ");
    private final Button stopPlaybackBtn = new Button("Dừng chiếu");
    private final Label verdictTitleLbl = new Label("Chọn một ván đấu để duyệt và phân tích bằng Stockfish 19.");
    private final Label tacticalSummaryLbl = new Label();
    private final Label detailNoteLbl = new Label();
    private final VBox pvListBox = new VBox(5);
    private ScrollPane pvScrollPane;

    // Điều khiển Thử biến / Giả định trong màn Review
    private final Button sandboxToggleBtn = new Button("Thử biến");
    private final Button tryBeforeMoveBtn = new Button("Thử lại nước này");
    private final VBox sandboxControlsBox = new VBox(6);
    private final Label sandboxAnchorLbl = new Label();
    private final Button sandboxBackBtn = new Button("Lùi");
    private final Button sandboxForwardBtn = new Button("Tiến");
    private final Button sandboxResetBtn = new Button("Về mốc");
    private final Label sandboxBranchLbl = new Label();

    private final ListView<Integer> plyListView = new ListView<>();

    private ReviewService.ReviewSessionData currentData;
    private int currentPlyIndex = 0;
    private boolean suppressStepAudio = false;
    private boolean arrowsVisible = true;

    private Task<ReviewService.ReviewSessionData> activeAnalysisTask;
    private SandboxAnalyzer.SandboxAnalysis latestPlyAnalysis;

    // Trạng thái Thử biến (What-If Sandbox)
    private boolean sandboxActive = false;
    private SandboxExplorer sandboxExplorer;

    // Trạng thái Trình chiếu biến (Animated PV Playback)
    private Timeline pvPlaybackTimeline;
    private boolean pvPlaybackRunning = false;
    private Position pvOriginPos;
    private Square pvOriginLastFrom;
    private Square pvOriginLastTo;
    private boolean pvOriginInteractive;
    private CoachBoardOverlay pvOriginOverlay;

    public ReviewScreen(
            GameService gameService,
            ReviewService reviewService,
            AppSettings settings,
            Runnable onBackHome,
            Runnable onOpenHistory
    ) {
        this(gameService, reviewService, settings, onBackHome, onOpenHistory, null);
    }

    public ReviewScreen(
            GameService gameService,
            ReviewService reviewService,
            AppSettings settings,
            Runnable onBackHome,
            Runnable onOpenHistory,
            Runnable onContinueSeriesRematch
    ) {
        this.gameService = gameService;
        this.reviewService = reviewService;
        this.settings = settings;
        this.onBackHome = onBackHome;
        this.onOpenHistory = onOpenHistory;
        this.onContinueSeriesRematch = onContinueSeriesRematch;
        this.boardView = new BoardView(settings);
        if (gameService != null) {
            this.boardView.setSoundEffects(gameService.getSoundEffects());
        }

        boardView.setInteractive(false, null);
        boardView.setOnMoveChosen(this::handleSandboxMoveChosen);
        buildUi();
        applyVisualPreferences();
    }

    private void buildUi() {
        Button backBtn = new Button("Về Home");
        backBtn.getStyleClass().add("btn-secondary");
        backBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 15, "#c8c0b2"));
        backBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(backBtn, settings);
        backBtn.setOnAction(e -> {
            cleanupActiveWork();
            if (onBackHome != null) onBackHome.run();
        });

        continueRematchBtn.getStyleClass().add("btn-primary");
        continueRematchBtn.setGraphic(GameIcons.of(GameIcons.Name.SWORDS, 13, "#f3efe6"));
        continueRematchBtn.setGraphicTextGap(5);
        continueRematchBtn.setTooltip(new Tooltip("Đổi màu quân Trắng ↔ Đen và đấu tiếp ván kế tiếp trong loạt đấu hiện tại"));
        TactileMotion.installButtonPhysics(continueRematchBtn, settings);
        continueRematchBtn.setVisible(false);
        continueRematchBtn.setManaged(false);
        continueRematchBtn.setOnAction(e -> {
            cleanupActiveWork();
            if (onContinueSeriesRematch != null) onContinueSeriesRematch.run();
        });

        analyzeGameBtn.getStyleClass().add("btn-cta");
        analyzeGameBtn.setGraphic(GameIcons.of(GameIcons.Name.SPARKLES, 14, "#12110f"));
        analyzeGameBtn.setGraphicTextGap(6);
        analyzeGameBtn.setTooltip(new Tooltip("Chấm điểm toàn bộ các nước đi bằng Stockfish 19 (WDL + MultiPV)"));
        TactileMotion.installButtonPhysics(analyzeGameBtn, settings);
        analyzeGameBtn.setOnAction(e -> startFullGameAnalysis());

        Button copyPgnBtn = new Button("PGN");
        copyPgnBtn.getStyleClass().add("btn-secondary");
        copyPgnBtn.setGraphic(GameIcons.of(GameIcons.Name.COPY, 14, "#c8c0b2"));
        copyPgnBtn.setGraphicTextGap(5);
        copyPgnBtn.setTooltip(new Tooltip("Sao chép biên bản PGN vào bộ nhớ tạm"));
        TactileMotion.installButtonPhysics(copyPgnBtn, settings);
        copyPgnBtn.setOnAction(e -> copyCurrentPgn());

        Button historyBtn = new Button("Lịch sử");
        historyBtn.getStyleClass().add("btn-secondary");
        historyBtn.setGraphic(GameIcons.of(GameIcons.Name.HISTORY, 15, "#c8c0b2"));
        historyBtn.setGraphicTextGap(5);
        TactileMotion.installButtonPhysics(historyBtn, settings);
        historyBtn.setOnAction(e -> {
            cleanupActiveWork();
            if (onOpenHistory != null) onOpenHistory.run();
        });

        headerTitleLbl.getStyleClass().add("match-banner-title");
        openingBadgeLbl.getStyleClass().add("elo-tag");
        openingBadgeLbl.setVisible(false);
        openingBadgeLbl.setManaged(false);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        HBox topHud = new HBox(UiMetrics.GAP_SM,
                backBtn, headerTitleLbl, openingBadgeLbl, spacer, continueRematchBtn, analyzeGameBtn, copyPgnBtn, historyBtn);
        topHud.setAlignment(Pos.CENTER_LEFT);
        topHud.getStyleClass().add("hud-bar");
        setTop(topHud);

        // ---- Cột trái: Bàn cờ + Thanh điều hướng & nút Thử biến ----
        framedBoard = new StackPane(boardView);
        framedBoard.getStyleClass().add("board-frame");
        framedBoard.setMaxSize(BoardView.BOARD_PX + 20, BoardView.BOARD_PX + 20);

        Button firstBtn = iconNavButton(GameIcons.Name.SKIP_BACK, "Thế khởi đầu (Home)", () -> navigateReplayPly(0));
        Button prevBtn = iconNavButton(GameIcons.Name.CHEVRON_LEFT, "Nước trước (Mũi tên Trái)", () -> navigateReplayPly(currentPlyIndex - 1));
        Button nextBtn = iconNavButton(GameIcons.Name.CHEVRON_RIGHT, "Nước sau (Mũi tên Phải)", () -> navigateReplayPly(currentPlyIndex + 1));
        Button lastBtn = iconNavButton(GameIcons.Name.SKIP_FORWARD, "Nước cuối (End)", () -> navigateReplayPly(currentData != null ? currentData.moves().size() : 0));

        Button flipBtn = new Button("Xoay");
        flipBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        flipBtn.setGraphic(GameIcons.of(GameIcons.Name.FLIP, 14, "#c8c0b2"));
        flipBtn.setGraphicTextGap(5);
        flipBtn.setMinWidth(Region.USE_PREF_SIZE);
        TactileMotion.installButtonPhysics(flipBtn, settings);
        flipBtn.setOnAction(e -> boardView.toggleFlipped());

        sandboxToggleBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxToggleBtn.setGraphic(GameIcons.of(GameIcons.Name.BRANCH, 14, "#8ec5eb"));
        sandboxToggleBtn.setGraphicTextGap(5);
        sandboxToggleBtn.setMinWidth(Region.USE_PREF_SIZE);
        sandboxToggleBtn.setTooltip(new Tooltip("Bật chế độ Thử biến tại thế cờ này: cầm tự do cả quân Trắng & Đen kèm phân tích Stockfish 19"));
        TactileMotion.installButtonPhysics(sandboxToggleBtn, settings);
        sandboxToggleBtn.setOnAction(e -> toggleSandboxAtCurrentPosition());

        tryBeforeMoveBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        tryBeforeMoveBtn.setGraphic(GameIcons.of(GameIcons.Name.UNDO, 13, "#e8be6c"));
        tryBeforeMoveBtn.setGraphicTextGap(5);
        tryBeforeMoveBtn.setMinWidth(Region.USE_PREF_SIZE);
        tryBeforeMoveBtn.setTooltip(new Tooltip("Lùi lại ngay trước nước đang xem để tự tay đi thử phương án khác"));
        TactileMotion.installButtonPhysics(tryBeforeMoveBtn, settings);
        tryBeforeMoveBtn.setOnAction(e -> enterSandboxBeforeCurrentPly());

        HBox navBar = new HBox(6, firstBtn, prevBtn, nextBtn, lastBtn, flipBtn, sandboxToggleBtn, tryBeforeMoveBtn);
        navBar.setAlignment(Pos.CENTER);

        Label hintLbl = new Label("Mũi tên Trái/Phải duyệt nước · Chuột phải kéo vẽ mũi tên (Ctrl/Shift/Alt đổi màu) · Nhấp chuột trái để xóa");
        hintLbl.setStyle("-fx-text-fill: #8d8578; -fx-font-size: 11px;");
        hintLbl.setMaxWidth(BoardView.BOARD_PX + 20);
        hintLbl.setAlignment(Pos.CENTER);

        VBox leftCol = new VBox(UiMetrics.GAP_SM, framedBoard, navBar, hintLbl);
        leftCol.setAlignment(Pos.CENTER);

        // ---- Cột phải: Tổng kết + Phân tích Stockfish 19 trực tiếp + Top 3 biến + Biên bản ----
        matchPlayersLbl.getStyleClass().add("panel-heading");
        matchMetaLbl.getStyleClass().add("muted-text");
        matchMetaLbl.setWrapText(true);

        // Thanh tiến trình phân tích toàn ván
        analysisProgressLbl.getStyleClass().add("muted-text");
        analysisProgressLbl.setWrapText(true);
        analysisProgressBar.setMaxWidth(Double.MAX_VALUE);
        analysisProgressBar.setPrefHeight(8);
        Button cancelAnalysisBtn = new Button("Hủy");
        cancelAnalysisBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        cancelAnalysisBtn.setOnAction(e -> cancelActiveAnalysisTask());
        HBox progRow = new HBox(8, analysisProgressBar, cancelAnalysisBtn);
        progRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(analysisProgressBar, Priority.ALWAYS);
        analysisProgressBox.getChildren().addAll(analysisProgressLbl, progRow);
        analysisProgressBox.setVisible(false);
        analysisProgressBox.setManaged(false);

        // Tổng kết Accuracy %
        whiteAccLbl.getStyleClass().add("elo-tag");
        blackAccLbl.getStyleClass().add("elo-tag");
        HBox accRow = new HBox(8, whiteAccLbl, blackAccLbl);
        accRow.setAlignment(Pos.CENTER_LEFT);
        accuracySummaryBox.getChildren().addAll(accRow, countsFlow);
        accuracySummaryBox.setVisible(false);
        accuracySummaryBox.setManaged(false);

        VBox infoCard = new VBox(5, matchPlayersLbl, matchMetaLbl, analysisProgressBox, accuracySummaryBox);
        infoCard.getStyleClass().add("coach-card-section");

        // Thanh phân tích Stockfish 19 tại thế cờ đang đứng
        evalPillLbl.getStyleClass().add("sandbox-eval-pill");
        balanceBar.getStyleClass().add("sandbox-balance-bar");
        balanceBar.setPrefHeight(10);
        balanceBar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(balanceBar, Priority.ALWAYS);

        plySpinner.setPrefSize(15, 15);
        plySpinner.setMinSize(15, 15);
        plySpinner.setMaxSize(15, 15);
        plySpinner.setVisible(false);

        toggleArrowsBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        toggleArrowsBtn.setGraphic(GameIcons.of(GameIcons.Name.EYE_OFF, 12, "#c8c0b2"));
        toggleArrowsBtn.setGraphicTextGap(4);
        toggleArrowsBtn.setMinWidth(Region.USE_PREF_SIZE);
        toggleArrowsBtn.setTooltip(new Tooltip("Bật/tắt mũi tên phân tích Stockfish trên bàn cờ"));
        toggleArrowsBtn.setOnAction(e -> toggleArrowsVisible());

        stopPlaybackBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        stopPlaybackBtn.setGraphic(GameIcons.of(GameIcons.Name.STOP, 11, "#fca5a5"));
        stopPlaybackBtn.setGraphicTextGap(4);
        stopPlaybackBtn.setVisible(false);
        stopPlaybackBtn.setManaged(false);
        stopPlaybackBtn.setOnAction(e -> stopPvPlayback(true));

        HBox evalRow = new HBox(7, evalPillLbl, balanceBar, plySpinner, stopPlaybackBtn, toggleArrowsBtn);
        evalRow.setAlignment(Pos.CENTER_LEFT);

        verdictTitleLbl.getStyleClass().add("coach-headline");
        verdictTitleLbl.setWrapText(true);

        tacticalSummaryLbl.getStyleClass().add("coach-body");
        tacticalSummaryLbl.setWrapText(true);

        detailNoteLbl.getStyleClass().add("muted-text");
        detailNoteLbl.setWrapText(true);

        VBox analysisCard = new VBox(5, evalRow, verdictTitleLbl, tacticalSummaryLbl, detailNoteLbl);
        analysisCard.getStyleClass().add("coach-card-section");

        // Thanh điều khiển Sandbox trong Review (chỉ hiện khi đang Thử biến)
        buildReviewSandboxBar();

        // Danh sách Top 3 biến Stockfish 19
        Label pvHeading = new Label("Top 3 biến Stockfish 19 (bấm Xem để chạy thử hoặc Đi thử)");
        pvHeading.setStyle("-fx-text-fill: #8ec5eb; -fx-font-weight: bold; -fx-font-size: 11.5px;");

        pvListBox.setPadding(new Insets(2, 4, 2, 0));
        pvScrollPane = new ScrollPane(pvListBox);
        pvScrollPane.setFitToWidth(true);
        pvScrollPane.setPrefHeight(162);
        pvScrollPane.setMaxHeight(190);
        pvScrollPane.setMinHeight(110);

        setupMoveListView();
        plyListView.setMinHeight(140);
        VBox.setVgrow(plyListView, Priority.ALWAYS);

        VBox rightCol = new VBox(8,
                infoCard,
                sandboxControlsBox,
                analysisCard,
                pvHeading,
                pvScrollPane,
                plyListView
        );
        rightCol.getStyleClass().add("surface-panel");
        rightCol.setPrefWidth(482);
        rightCol.setMinWidth(438);

        HBox splitBody = new HBox(UiMetrics.GAP_XL, leftCol, rightCol);
        splitBody.setAlignment(Pos.CENTER);
        splitBody.setPadding(new Insets(12, 24, 14, 24));
        setCenter(splitBody);

        setFocusTraversable(true);
        addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, ev -> {
            if (ev.isControlDown() || ev.isAltDown() || ev.isMetaDown()) {
                return;
            }
            if (ev.getCode() == KeyCode.LEFT) {
                if (sandboxActive) {
                    handleSandboxStepBack();
                } else {
                    navigateReplayPly(currentPlyIndex - 1);
                }
                ev.consume();
            } else if (ev.getCode() == KeyCode.RIGHT) {
                if (sandboxActive) {
                    handleSandboxStepForward();
                } else {
                    navigateReplayPly(currentPlyIndex + 1);
                }
                ev.consume();
            } else if (ev.getCode() == KeyCode.HOME) {
                if (sandboxActive) {
                    handleSandboxReset();
                } else {
                    navigateReplayPly(0);
                }
                ev.consume();
            } else if (ev.getCode() == KeyCode.END && currentData != null) {
                if (!sandboxActive) {
                    navigateReplayPly(currentData.moves().size());
                }
                ev.consume();
            }
        });
    }

    private void buildReviewSandboxBar() {
        Label tag = new Label("CHẾ ĐỘ THỬ BIẾN · CẦM TỰ DO CẢ 2 BÊN");
        tag.setStyle("-fx-text-fill: #8ec5eb; -fx-font-weight: bold; -fx-font-size: 11px;");
        sandboxAnchorLbl.getStyleClass().add("muted-text");
        sandboxAnchorLbl.setWrapText(true);

        sandboxBackBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxBackBtn.setGraphic(GameIcons.of(GameIcons.Name.CHEVRON_LEFT, 12, "#c8c0b2"));
        sandboxBackBtn.setGraphicTextGap(3);
        sandboxBackBtn.setOnAction(e -> handleSandboxStepBack());

        sandboxForwardBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxForwardBtn.setGraphic(GameIcons.of(GameIcons.Name.CHEVRON_RIGHT, 12, "#c8c0b2"));
        sandboxForwardBtn.setGraphicTextGap(3);
        sandboxForwardBtn.setOnAction(e -> handleSandboxStepForward());

        sandboxResetBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxResetBtn.setGraphic(GameIcons.of(GameIcons.Name.SKIP_BACK, 12, "#c8c0b2"));
        sandboxResetBtn.setGraphicTextGap(3);
        sandboxResetBtn.setOnAction(e -> handleSandboxReset());

        Button exitBtn = new Button("Về biên bản");
        exitBtn.getStyleClass().addAll("btn-primary", "btn-compact");
        exitBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 12, "#f3efe6"));
        exitBtn.setGraphicTextGap(4);
        exitBtn.setOnAction(e -> exitSandboxMode(true));

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox btnRow = new HBox(5, sandboxBackBtn, sandboxForwardBtn, sandboxResetBtn, sp, exitBtn);
        btnRow.setAlignment(Pos.CENTER_LEFT);

        sandboxBranchLbl.getStyleClass().add("sandbox-branch-strip");
        sandboxBranchLbl.setWrapText(true);
        sandboxBranchLbl.setMaxWidth(Double.MAX_VALUE);

        sandboxControlsBox.getStyleClass().add("sandbox-banner");
        sandboxControlsBox.getChildren().addAll(tag, sandboxAnchorLbl, btnRow, sandboxBranchLbl);
        sandboxControlsBox.setVisible(false);
        sandboxControlsBox.setManaged(false);
    }

    private Button iconNavButton(GameIcons.Name icon, String tip, Runnable action) {
        Button b = new Button();
        b.getStyleClass().add("btn-secondary");
        b.setGraphic(GameIcons.of(icon, 15, "#e7e1d5"));
        b.setTooltip(new Tooltip(tip));
        b.setPrefWidth(42);
        TactileMotion.installButtonPhysics(b, settings);
        b.setOnAction(e -> action.run());
        return b;
    }

    private void setupMoveListView() {
        plyListView.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Integer plyIdx, boolean empty) {
                super.updateItem(plyIdx, empty);
                if (empty || plyIdx == null || currentData == null || plyIdx < 1 || plyIdx > currentData.moves().size()) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                PlayedMove pm = currentData.moves().get(plyIdx - 1);
                int moveNo = ((plyIdx - 1) / 2) + 1;
                String prefix = pm.side() == Color.WHITE ? (moveNo + ". ") : (moveNo + "... ");

                Label moveLbl = new Label(prefix + pm.san());
                moveLbl.getStyleClass().add("move-san-lbl");
                moveLbl.setPrefWidth(104);

                AnalyzedMove am = getAnalyzedMoveAt(plyIdx);
                HBox row = new HBox(7);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getChildren().add(moveLbl);

                if (am != null && am.classification() != null) {
                    MoveClassification cls = am.classification();
                    String accent = ChessComClassificationIcons.badgeFillHex(cls);
                    Label clsBadge = new Label(cls.getVietnameseLabel());
                    clsBadge.setGraphic(ChessComClassificationIcons.createInlineBadge(cls, 16.0));
                    clsBadge.setGraphicTextGap(5);
                    clsBadge.setStyle("-fx-background-color: #1c1915; -fx-text-fill: " + accent
                            + "; -fx-border-color: " + accent + "; -fx-border-width: 1; -fx-border-radius: 5;"
                            + " -fx-font-weight: bold; -fx-font-size: 10.5px; -fx-padding: 1 7 1 4; -fx-background-radius: 5;");
                    row.getChildren().add(clsBadge);
                } else {
                    List<String> tags = new ArrayList<>(2);
                    if (pm.mate()) tags.add("Chiếu hết");
                    else if (pm.check()) tags.add("Chiếu");
                    if (pm.castleSide() != null) tags.add("Nhập thành");
                    else if (pm.capturedPiece() != null) tags.add("Ăn " + pm.capturedPiece().getType().getVietnameseName());
                    if (pm.move().promotion() != null) tags.add("Phong " + pm.move().promotion().getVietnameseName());
                    if (!tags.isEmpty()) {
                        Label detailLbl = new Label(String.join(" · ", tags));
                        detailLbl.getStyleClass().add("muted-text");
                        row.getChildren().add(detailLbl);
                    }
                }

                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                row.getChildren().add(sp);

                if (am != null) {
                    String evalStr = SandboxAnalyzer.formatWhiteEvalBadge(am.evalAfterWhiteCp(), am.whiteMateInAfter());
                    Label evalLbl = new Label(evalStr);
                    evalLbl.getStyleClass().addAll("muted-text", "notation-mono");
                    row.getChildren().add(evalLbl);
                } else if (pm.thinkTimeMs() > 0) {
                    Label timeLbl = new Label(String.format(Locale.US, "%.1fs", pm.thinkTimeMs() / 1000.0));
                    timeLbl.getStyleClass().addAll("muted-text", "notation-mono");
                    row.getChildren().add(timeLbl);
                }

                setGraphic(row);
            }
        });

        plyListView.getSelectionModel().selectedItemProperty().addListener((obs, oldV, newV) -> {
            if (newV != null && (sandboxActive || newV != currentPlyIndex)) {
                navigateReplayPly(newV);
            }
        });
    }

    public boolean hasLoadedData() {
        return currentData != null;
    }

    public boolean isSandboxActive() {
        return sandboxActive;
    }

    public boolean isShowingMatchSession(GameService.MatchSession session) {
        if (session == null || currentData == null) {
            return false;
        }
        if (session.dbGameId() != null && currentData.gameId() != null) {
            return session.dbGameId().equals(currentData.gameId())
                    && currentData.moves().size() == session.game().getMoves().size();
        }
        return currentData.whiteName().equals(session.whiteDisplayName())
                && currentData.blackName().equals(session.blackDisplayName())
                && currentData.moves().size() == session.game().getMoves().size();
    }

    public void requestUndoStep() {
        if (sandboxActive) {
            handleSandboxStepBack();
        } else {
            navigateReplayPly(currentPlyIndex - 1);
        }
    }

    public void requestRedoStep() {
        if (sandboxActive) {
            handleSandboxStepForward();
        } else {
            navigateReplayPly(currentPlyIndex + 1);
        }
    }

    public boolean handleEscapeKey() {
        if (pvPlaybackRunning) {
            stopPvPlayback(true);
            return true;
        }
        if (sandboxActive) {
            exitSandboxMode(true);
            return true;
        }
        cleanupActiveWork();
        return false;
    }

    public void applyVisualPreferences() {
        boardView.setSpriteSet(new PieceSpriteSet(settings.getSpriteSetId()));
        boardView.setBoardTheme(BoardTheme.fromId(settings.getBoardThemeId()));
    }

    public void openMatchSessionReplay(GameService.MatchSession session) {
        openMatchSessionReplay(session, true);
    }

    public void openMatchSessionReplay(GameService.MatchSession session, boolean autoAnalyze) {
        String resText = session.game().getResult().getPgnToken()
                + (session.game().getTermination() != null ? " (" + session.game().getTermination().name() + ")" : "");
        String opening = ReviewService.detectOpeningName(session.game().getStartFen(), session.game().getMoves());
        loadReviewData(new ReviewService.ReviewSessionData(
                session.dbGameId(),
                session.whiteDisplayName(),
                session.blackDisplayName(),
                session.playerColor(),
                session.game().getStartFen(),
                resText,
                opening,
                List.copyOf(session.game().getMoves()),
                null
        ), autoAnalyze);
    }

    public void loadReviewData(ReviewService.ReviewSessionData data) {
        loadReviewData(data, false);
    }

    public void loadReviewData(ReviewService.ReviewSessionData data, boolean autoAnalyze) {
        cleanupActiveWork();
        if (sandboxActive) {
            exitSandboxMode(false);
        }

        this.currentData = data;
        this.latestPlyAnalysis = null;
        boardView.clearCoachOverlay();
        boardView.clearUserAnnotations();
        boardView.clearMoveClassificationBadge();
        boardView.setInteractive(false, null);
        boardView.setFlipped(data.playerColor() == Color.BLACK);

        headerTitleLbl.setText(data.whiteName() + " vs " + data.blackName() + "  [" + data.resultText() + "]");
        if (data.openingName() != null && !data.openingName().isBlank()) {
            openingBadgeLbl.setText(data.openingName());
            openingBadgeLbl.setVisible(true);
            openingBadgeLbl.setManaged(true);
        } else {
            openingBadgeLbl.setVisible(false);
            openingBadgeLbl.setManaged(false);
        }

        matchPlayersLbl.setText(data.whiteName() + " (Trắng)  vs  " + data.blackName() + " (Đen)");
        int fullMoves = (data.moves().size() + 1) / 2;
        matchMetaLbl.setText("Kết quả: " + data.resultText() + "  ·  Tổng cộng " + fullMoves + " nước (" + data.moves().size() + " ply)");

        List<Integer> plies = new ArrayList<>(data.moves().size());
        for (int i = 1; i <= data.moves().size(); i++) {
            plies.add(i);
        }
        plyListView.getItems().setAll(plies);

        refreshAccuracySummary();
        syncAnalyzeButtonState();

        boolean canRematchCurrentSeries = onContinueSeriesRematch != null
                && gameService != null
                && gameService.getCurrentSession() != null
                && gameService.getCurrentSession().game().isOver()
                && isShowingMatchSession(gameService.getCurrentSession());
        continueRematchBtn.setVisible(canRematchCurrentSeries);
        continueRematchBtn.setManaged(canRematchCurrentSeries);

        this.currentPlyIndex = 0;
        this.suppressStepAudio = true;
        try {
            jumpToPly(data.moves().isEmpty() ? 0 : 1);
        } finally {
            this.suppressStepAudio = false;
        }

        if (autoAnalyze
                && data.analysis() == null
                && !data.moves().isEmpty()
                && gameService != null
                && gameService.isStockfishAvailable()) {
            startFullGameAnalysis();
        }
    }

    private void navigateReplayPly(int targetPly) {
        if (sandboxActive) {
            exitSandboxMode(false);
        }
        jumpToPly(targetPly);
    }

    public void jumpToPly(int plyIndex) {
        if (currentData == null) {
            return;
        }
        stopPvPlayback(false);

        int previousPly = this.currentPlyIndex;
        int clamped = Math.clamp(plyIndex, 0, currentData.moves().size());
        this.currentPlyIndex = clamped;

        if (clamped == 0) {
            Position startPos = Fen.parse(currentData.startFen());
            if (previousPly == 1 && !currentData.moves().isEmpty()) {
                PlayedMove undoneFirst = currentData.moves().getFirst();
                boardView.setPositionStateWithReverseGlides(
                        startPos,
                        null,
                        null,
                        List.of(new TactileMotion.GlideSegment(undoneFirst.move().to(), undoneFirst.move().from()))
                );
                if (!suppressStepAudio && gameService != null) {
                    gameService.getSoundEffects().playMoveSelf();
                }
            } else {
                boardView.setPositionState(startPos, null, null, false);
            }
            boardView.clearCoachOverlay();
            boardView.clearMoveClassificationBadge();
            plyListView.getSelectionModel().clearSelection();
            tryBeforeMoveBtn.setDisable(true);
            sandboxToggleBtn.setDisable(false);
            updateHeadlineForReplayPly(0);
            requestPlyAnalysisIfIdle(startPos, null);
            return;
        }

        PlayedMove pm = currentData.moves().get(clamped - 1);
        Position posAfter = Fen.parse(pm.fenAfter());
        if (clamped == previousPly + 1) {
            boardView.setPositionState(posAfter, pm.move().from(), pm.move().to(), true);
            if (!suppressStepAudio && gameService != null) {
                boolean isSelf = pm.side() == currentData.playerColor();
                boolean isFinalMate = clamped == currentData.moves().size() && pm.mate();
                gameService.getSoundEffects().playPlayedMove(pm, isSelf, isFinalMate);
            }
        } else if (clamped == previousPly - 1 && previousPly <= currentData.moves().size()) {
            PlayedMove undonePm = currentData.moves().get(previousPly - 1);
            boardView.setPositionStateWithReverseGlides(
                    posAfter,
                    pm.move().from(),
                    pm.move().to(),
                    List.of(new TactileMotion.GlideSegment(undonePm.move().to(), undonePm.move().from()))
            );
            if (!suppressStepAudio && gameService != null) {
                gameService.getSoundEffects().playMoveSelf();
            }
        } else {
            boardView.setPositionState(posAfter, pm.move().from(), pm.move().to(), false);
        }

        plyListView.getSelectionModel().select(Integer.valueOf(clamped));
        plyListView.scrollTo(Math.max(0, clamped - 3));
        tryBeforeMoveBtn.setDisable(false);
        sandboxToggleBtn.setDisable(false);

        AnalyzedMove am = getAnalyzedMoveAt(clamped);
        if (am != null && am.classification() != null) {
            boardView.showMoveClassificationBadge(pm.move().to(), am.classification());
        } else {
            boardView.clearMoveClassificationBadge();
        }

        updateHeadlineForReplayPly(clamped);

        SandboxExplorer.SandboxStep stepForAnalysis = new SandboxExplorer.SandboxStep(
                pm.move(),
                pm.san(),
                pm.side(),
                pm.fenBefore(),
                pm.fenAfter(),
                pm.legalMovesCountBefore()
        );
        requestPlyAnalysisIfIdle(posAfter, stepForAnalysis);
    }

    private void updateHeadlineForReplayPly(int plyIdx) {
        if (plyIdx == 0) {
            verdictTitleLbl.setGraphic(null);
            verdictTitleLbl.setText("Thế cờ khởi đầu — bấm mũi tên Phải hoặc chọn nước bên dưới");
            tacticalSummaryLbl.setText("Stockfish 19 sẽ tự động phân tích từng nước đi khi bạn duyệt.");
            detailNoteLbl.setText("");
            detailNoteLbl.setVisible(false);
            detailNoteLbl.setManaged(false);
            return;
        }
        PlayedMove pm = currentData.moves().get(plyIdx - 1);
        int moveNo = ((pm.ply() - 1) / 2) + 1;
        String prefix = pm.side() == Color.WHITE ? (moveNo + ". ") : (moveNo + "... ");
        AnalyzedMove am = getAnalyzedMoveAt(plyIdx);
        if (am != null && am.classification() != null) {
            MoveClassification cls = am.classification();
            verdictTitleLbl.setGraphic(ChessComClassificationIcons.createInlineBadge(cls, 18.0));
            verdictTitleLbl.setGraphicTextGap(6);
            verdictTitleLbl.setText("Nước " + prefix + pm.san() + "  —  " + cls.getVietnameseLabel());
            evalPillLbl.setText(SandboxAnalyzer.formatWhiteEvalBadge(am.evalAfterWhiteCp(), am.whiteMateInAfter()));
            double winPct = am.whiteMateInAfter() != null
                    ? (am.whiteMateInAfter() > 0 ? 100.0 : 0.0)
                    : com.tiqi.tiqichess.analysis.AccuracyCalculator.winPercentFromCp(am.evalAfterWhiteCp());
            balanceBar.setProgress(Math.clamp(winPct / 100.0, 0.04, 0.96));
            String bestHint = buildBestMoveComparisonText(pm, am);
            tacticalSummaryLbl.setText(bestHint);
        } else {
            verdictTitleLbl.setGraphic(null);
            verdictTitleLbl.setText("Nước " + prefix + pm.san() + " (" + pm.side().getVietnameseName() + ")");
            tacticalSummaryLbl.setText("Đang phân tích thế cờ bằng Stockfish 19...");
        }
    }

    private String buildBestMoveComparisonText(PlayedMove pm, AnalyzedMove am) {
        if (am.bestMoveUci() != null && !am.bestMoveUci().equalsIgnoreCase(pm.uci())) {
            Position before = Fen.parse(pm.fenBefore());
            Move bestMove = MoveGenerator.findLegalMoveByUci(before, am.bestMoveUci());
            String bestSan = bestMove != null ? San.toSan(before, bestMove) : am.bestMoveUci();
            return "Độ chính xác nước này: " + String.format(Locale.US, "%.0f%%", am.moveAccuracy())
                    + " · Phương án tối ưu trước đó là " + bestSan
                    + ". Bấm \"Thử lại nước này\" để kiểm chứng!";
        }
        return "Độ chính xác nước này: " + String.format(Locale.US, "%.0f%%", am.moveAccuracy())
                + " · Trùng khớp phương án chuẩn của Stockfish 19.";
    }

    // ---- Phân tích toàn ván bằng Stockfish 19 (ReviewService) ----

    private void startFullGameAnalysis() {
        if (currentData == null || currentData.moves().isEmpty() || reviewService == null) {
            return;
        }
        if (gameService == null || !gameService.isStockfishAvailable()) {
            verdictTitleLbl.setText("Chưa có Stockfish 19 để phân tích toàn ván");
            tacticalSummaryLbl.setText("Hãy kiểm tra đường dẫn stockfish.exe trong Options.");
            return;
        }
        cancelActiveAnalysisTask();

        ReviewService.ReviewSessionData targetData = currentData;
        Task<ReviewService.ReviewSessionData> task = reviewService.createAnalysisTask(
                targetData.gameId(),
                targetData.whiteName(),
                targetData.blackName(),
                targetData.playerColor(),
                targetData.startFen(),
                targetData.resultText(),
                targetData.moves()
        );
        this.activeAnalysisTask = task;

        analysisProgressBox.setVisible(true);
        analysisProgressBox.setManaged(true);
        analysisProgressLbl.textProperty().bind(task.messageProperty());
        analysisProgressBar.progressProperty().bind(task.progressProperty());
        syncAnalyzeButtonState();

        task.setOnSucceeded(ev -> {
            unbindProgressBox();
            this.activeAnalysisTask = null;
            ReviewService.ReviewSessionData analyzed = task.getValue();
            if (analyzed != null && currentData == targetData) {
                this.currentData = analyzed;
                if (analyzed.openingName() != null && !analyzed.openingName().isBlank()) {
                    openingBadgeLbl.setText(analyzed.openingName());
                    openingBadgeLbl.setVisible(true);
                    openingBadgeLbl.setManaged(true);
                }
                refreshAccuracySummary();
                plyListView.refresh();
                if (!sandboxActive) {
                    int keepPly = currentPlyIndex;
                    this.suppressStepAudio = true;
                    try {
                        jumpToPly(keepPly);
                    } finally {
                        this.suppressStepAudio = false;
                    }
                } else if (sandboxExplorer != null) {
                    requestPlyAnalysisIfIdle(sandboxExplorer.getCurrentPosition(), sandboxExplorer.getLastPlayedStep());
                }
            }
            syncAnalyzeButtonState();
        });

        task.setOnFailed(ev -> {
            unbindProgressBox();
            this.activeAnalysisTask = null;
            syncAnalyzeButtonState();
            Throwable ex = task.getException();
            verdictTitleLbl.setText("Không thể hoàn tất phân tích toàn ván");
            tacticalSummaryLbl.setText(ex != null ? ex.getMessage() : "Lỗi Stockfish không xác định.");
        });

        task.setOnCancelled(ev -> {
            unbindProgressBox();
            this.activeAnalysisTask = null;
            syncAnalyzeButtonState();
        });

        Thread worker = new Thread(task, "tiqichess-full-review");
        worker.setDaemon(true);
        worker.start();
    }

    private void cancelActiveAnalysisTask() {
        if (activeAnalysisTask != null) {
            activeAnalysisTask.cancel();
            activeAnalysisTask = null;
        }
        unbindProgressBox();
        syncAnalyzeButtonState();
    }

    private void unbindProgressBox() {
        analysisProgressLbl.textProperty().unbind();
        analysisProgressBar.progressProperty().unbind();
        analysisProgressBox.setVisible(false);
        analysisProgressBox.setManaged(false);
    }

    private void syncAnalyzeButtonState() {
        boolean hasMoves = currentData != null && !currentData.moves().isEmpty();
        boolean running = activeAnalysisTask != null && activeAnalysisTask.isRunning();
        boolean alreadyAnalyzed = currentData != null && currentData.analysis() != null;

        analyzeGameBtn.setDisable(!hasMoves || running);
        analyzeGameBtn.getStyleClass().removeAll("btn-cta", "btn-secondary");
        if (running) {
            analyzeGameBtn.getStyleClass().add("btn-secondary");
            analyzeGameBtn.setText("Đang phân tích...");
            analyzeGameBtn.setGraphic(GameIcons.of(GameIcons.Name.SPARKLES, 14, "#d49b38"));
        } else if (alreadyAnalyzed) {
            analyzeGameBtn.getStyleClass().add("btn-secondary");
            analyzeGameBtn.setText("Phân tích lại");
            analyzeGameBtn.setGraphic(GameIcons.of(GameIcons.Name.REFRESH, 13, "#c8c0b2"));
        } else {
            analyzeGameBtn.getStyleClass().add("btn-cta");
            analyzeGameBtn.setText("Phân tích toàn ván");
            analyzeGameBtn.setGraphic(GameIcons.of(GameIcons.Name.SPARKLES, 14, "#12110f"));
        }
    }

    private void refreshAccuracySummary() {
        if (currentData == null || currentData.analysis() == null) {
            accuracySummaryBox.setVisible(false);
            accuracySummaryBox.setManaged(false);
            return;
        }
        GameAnalysisResult res = currentData.analysis();
        whiteAccLbl.setText(String.format(Locale.US, "Trắng: %.1f%%", res.whiteAccuracy()));
        blackAccLbl.setText(String.format(Locale.US, "Đen: %.1f%%", res.blackAccuracy()));

        countsFlow.getChildren().clear();
        var playerCounts = res.countsFor(currentData.playerColor());
        MoveClassification[] highlights = {
                MoveClassification.BRILLIANT,
                MoveClassification.GREAT,
                MoveClassification.BEST,
                MoveClassification.INACCURACY,
                MoveClassification.MISTAKE,
                MoveClassification.MISS,
                MoveClassification.BLUNDER
        };
        for (MoveClassification cls : highlights) {
            int count = playerCounts.getOrDefault(cls, 0);
            if (count > 0) {
                String accent = ChessComClassificationIcons.badgeFillHex(cls);
                Label chip = new Label(cls.getVietnameseLabel() + ": " + count);
                chip.setGraphic(ChessComClassificationIcons.createInlineBadge(cls, 16.0));
                chip.setGraphicTextGap(5);
                chip.setStyle("-fx-background-color: #1c1916; -fx-text-fill: " + accent
                        + "; -fx-border-color: " + accent
                        + "; -fx-border-width: 1; -fx-border-radius: 5; -fx-background-radius: 5;"
                        + " -fx-font-size: 10.5px; -fx-font-weight: bold; -fx-padding: 2 7 2 4;");
                countsFlow.getChildren().add(chip);
            }
        }
        accuracySummaryBox.setVisible(true);
        accuracySummaryBox.setManaged(true);
    }

    private AnalyzedMove getAnalyzedMoveAt(int plyIdx) {
        if (currentData == null || currentData.analysis() == null) {
            return null;
        }
        List<AnalyzedMove> list = currentData.analysis().analyzedMoves();
        if (plyIdx < 1 || plyIdx > list.size()) {
            return null;
        }
        return list.get(plyIdx - 1);
    }

    // ---- Phân tích Stockfish 19 từng nước / từng thế cờ (MultiPV 3 + FEN cache) ----

    private void requestPlyAnalysisIfIdle(Position pos, SandboxExplorer.SandboxStep step) {
        if (gameService == null || pos == null) {
            return;
        }
        if (activeAnalysisTask != null && activeAnalysisTask.isRunning()) {
            // Chờ phân tích toàn ván xong rồi tự chạy lại cho ply hiện tại để tránh tranh chấp Stockfish
            plySpinner.setVisible(false);
            return;
        }
        plySpinner.setVisible(true);
        gameService.getSandboxAnalyzer()
                .analyzeAsync(pos, step)
                .whenComplete((analysis, err) -> Platform.runLater(() -> {
                    if (currentData == null) {
                        return;
                    }
                    if (err != null) {
                        plySpinner.setVisible(false);
                        return;
                    }
                    if (analysis == null || analysis.requestId() != gameService.getSandboxAnalyzer().currentRequestId()) {
                        return;
                    }
                    renderStockfishAnalysis(analysis);
                }));
    }

    private void renderStockfishAnalysis(SandboxAnalyzer.SandboxAnalysis analysis) {
        this.latestPlyAnalysis = analysis;
        plySpinner.setVisible(false);

        evalPillLbl.setText(analysis.evalBadge());
        balanceBar.setProgress(Math.clamp(analysis.whiteWinPct() / 100.0, 0.04, 0.96));
        verdictTitleLbl.setText(analysis.verdictTitle());
        MoveClassification headlineCls = analysis.testedMoveClass();
        if (!sandboxActive && currentPlyIndex > 0) {
            AnalyzedMove am = getAnalyzedMoveAt(currentPlyIndex);
            if (am != null && am.classification() != null) {
                headlineCls = am.classification();
            }
        }
        if (headlineCls != null) {
            verdictTitleLbl.setGraphic(ChessComClassificationIcons.createInlineBadge(headlineCls, 18.0));
            verdictTitleLbl.setGraphicTextGap(6);
        } else {
            verdictTitleLbl.setGraphic(null);
        }
        tacticalSummaryLbl.setText(analysis.tacticalSummary());

        boolean hasDetail = analysis.detailNote() != null && !analysis.detailNote().isBlank();
        detailNoteLbl.setText(hasDetail ? analysis.detailNote() : "");
        detailNoteLbl.setVisible(hasDetail);
        detailNoteLbl.setManaged(hasDetail);

        if (!pvPlaybackRunning) {
            if (sandboxActive) {
                SandboxExplorer.SandboxStep lastStep = sandboxExplorer != null ? sandboxExplorer.getLastPlayedStep() : null;
                if (analysis.testedMoveClass() != null && lastStep != null) {
                    boardView.showMoveClassificationBadge(lastStep.move().to(), analysis.testedMoveClass());
                } else {
                    boardView.clearMoveClassificationBadge();
                }
            } else if (currentPlyIndex > 0 && currentData != null) {
                PlayedMove pm = currentData.moves().get(currentPlyIndex - 1);
                AnalyzedMove am = getAnalyzedMoveAt(currentPlyIndex);
                MoveClassification cls = (am != null && am.classification() != null)
                        ? am.classification()
                        : analysis.testedMoveClass();
                if (cls != null) {
                    boardView.showMoveClassificationBadge(pm.move().to(), cls);
                }
            }
            applyCurrentOverlay();
        }

        pvListBox.getChildren().clear();
        if (analysis.lines().isEmpty()) {
            Label empty = new Label("Không còn biến tiếp theo (thế cờ đã kết thúc hoặc thiếu Stockfish).");
            empty.getStyleClass().add("muted-text");
            empty.setWrapText(true);
            pvListBox.getChildren().add(empty);
            return;
        }
        for (SandboxAnalyzer.PvLine line : analysis.lines()) {
            pvListBox.getChildren().add(buildPvLineRow(line));
        }
    }

    private void applyCurrentOverlay() {
        if (!arrowsVisible || pvPlaybackRunning) {
            boardView.clearCoachOverlay();
            return;
        }
        CoachBoardOverlay overlay = buildOverlayForCurrentState();
        if (overlay != null) {
            boardView.setCoachOverlay(overlay);
        } else {
            boardView.clearCoachOverlay();
        }
    }

    private CoachBoardOverlay buildOverlayForCurrentState() {
        if (latestPlyAnalysis != null && !latestPlyAnalysis.lines().isEmpty()) {
            SandboxAnalyzer.PvLine p1 = latestPlyAnalysis.lines().getFirst();
            SandboxAnalyzer.PvLine p2 = latestPlyAnalysis.lines().size() > 1 ? latestPlyAnalysis.lines().get(1) : null;
            return new CoachBoardOverlay(
                    p1.firstFrom(), p1.firstTo(),
                    p2 != null ? p2.firstFrom() : null,
                    p2 != null ? p2.firstTo() : null,
                    null, null,
                    List.of(), List.of(), List.of()
            );
        }
        return null;
    }

    private void toggleArrowsVisible() {
        this.arrowsVisible = !this.arrowsVisible;
        toggleArrowsBtn.setText(arrowsVisible ? "Ẩn vẽ" : "Hiện vẽ");
        toggleArrowsBtn.setGraphic(GameIcons.of(
                arrowsVisible ? GameIcons.Name.EYE_OFF : GameIcons.Name.EYE, 12, "#c8c0b2"
        ));
        applyCurrentOverlay();
    }

    private VBox buildPvLineRow(SandboxAnalyzer.PvLine line) {
        Label rankLbl = new Label("#" + line.rank());
        rankLbl.getStyleClass().add("sandbox-rank-badge");

        Label evalLbl = new Label(line.evalBadge());
        evalLbl.getStyleClass().add("elo-tag");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button playBtn = new Button("Xem");
        playBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        playBtn.setGraphic(GameIcons.of(GameIcons.Name.PLAY, 11, "#8de4b5"));
        playBtn.setGraphicTextGap(4);
        playBtn.setTooltip(new Tooltip("Chạy hoạt ảnh mô phỏng từng nước của biến này trên bàn cờ"));
        playBtn.setOnAction(e -> {
            Position origin = getActiveBoardPosition();
            if (origin != null) {
                startPvPlayback(origin, line.uciMoves());
            }
        });

        Button stepInBtn = new Button("Đi thử");
        stepInBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        stepInBtn.setGraphic(GameIcons.of(GameIcons.Name.CHEVRON_RIGHT, 11, "#8ec5eb"));
        stepInBtn.setGraphicTextGap(3);
        stepInBtn.setTooltip(new Tooltip("Bật Thử biến và đi thử nước " + line.firstMoveSan()));
        stepInBtn.setOnAction(e -> {
            if (!sandboxActive) {
                enterSandboxMode(getActiveBoardPosition(), buildCurrentPlyAnchorLabel(false), null, null);
            }
            applySandboxUciMove(line.firstMoveUci());
        });

        HBox header = new HBox(6, rankLbl, evalLbl, spacer, playBtn, stepInBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        Label lineLbl = new Label(line.formattedLine());
        lineLbl.getStyleClass().add("notation-mono");
        lineLbl.setStyle("-fx-text-fill: #e7e1d5; -fx-font-size: 11.8px;");
        lineLbl.setWrapText(true);

        VBox row = new VBox(4, header, lineLbl);
        row.getStyleClass().add("sandbox-pv-row");
        return row;
    }

    // ---- Chế độ Thử biến / Giả định ngay trong màn Xem lại ----

    private Position getActiveBoardPosition() {
        if (sandboxActive && sandboxExplorer != null) {
            return sandboxExplorer.getCurrentPosition();
        }
        if (currentData == null) {
            return null;
        }
        if (currentPlyIndex <= 0 || currentData.moves().isEmpty()) {
            return Fen.parse(currentData.startFen());
        }
        return Fen.parse(currentData.moves().get(currentPlyIndex - 1).fenAfter());
    }

    private String buildCurrentPlyAnchorLabel(boolean beforeCurrentPly) {
        if (currentData == null || currentPlyIndex <= 0) {
            return "Mốc: Thế cờ khởi đầu";
        }
        PlayedMove pm = currentData.moves().get(currentPlyIndex - 1);
        int moveNo = ((pm.ply() - 1) / 2) + 1;
        String prefix = pm.side() == Color.WHITE ? (moveNo + ". ") : (moveNo + "... ");
        return beforeCurrentPly
                ? ("Mốc: Trước nước " + prefix + pm.san() + " — kéo thử phương án thay thế!")
                : ("Mốc: Sau nước " + prefix + pm.san());
    }

    private void toggleSandboxAtCurrentPosition() {
        if (sandboxActive) {
            exitSandboxMode(true);
            return;
        }
        Position pos = getActiveBoardPosition();
        if (pos == null) {
            return;
        }
        PlayedMove pm = (currentData != null && currentPlyIndex > 0) ? currentData.moves().get(currentPlyIndex - 1) : null;
        enterSandboxMode(
                pos,
                buildCurrentPlyAnchorLabel(false),
                pm != null ? pm.move().from() : null,
                pm != null ? pm.move().to() : null
        );
    }

    private void enterSandboxBeforeCurrentPly() {
        if (currentData == null || currentPlyIndex <= 0) {
            return;
        }
        PlayedMove pm = currentData.moves().get(currentPlyIndex - 1);
        Position posBefore = Fen.parse(pm.fenBefore());
        PlayedMove prev = currentPlyIndex > 1 ? currentData.moves().get(currentPlyIndex - 2) : null;
        enterSandboxMode(
                posBefore,
                buildCurrentPlyAnchorLabel(true),
                prev != null ? prev.move().from() : null,
                prev != null ? prev.move().to() : null
        );
    }

    private void enterSandboxMode(Position anchorPos, String anchorLabel, Square highlightFrom, Square highlightTo) {
        stopPvPlayback(false);
        this.sandboxActive = true;
        this.sandboxExplorer = new SandboxExplorer(anchorPos, anchorLabel);

        framedBoard.getStyleClass().removeAll("board-frame", "board-frame-sandbox");
        framedBoard.getStyleClass().add("board-frame-sandbox");

        sandboxToggleBtn.getStyleClass().removeAll("btn-secondary", "btn-sandbox-active");
        sandboxToggleBtn.getStyleClass().add("btn-sandbox-active");
        sandboxToggleBtn.setText("Thoát Thử");
        sandboxToggleBtn.setGraphic(GameIcons.of(GameIcons.Name.STOP, 12, "#93cef8"));

        sandboxControlsBox.setVisible(true);
        sandboxControlsBox.setManaged(true);
        plyListView.setVisible(false);
        plyListView.setManaged(false);
        pvScrollPane.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(pvScrollPane, Priority.ALWAYS);

        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        boardView.setInteractive(true, null);
        boardView.setPositionState(anchorPos, highlightFrom, highlightTo, false);

        syncSandboxControls();
        requestPlyAnalysisIfIdle(anchorPos, null);
    }

    private void exitSandboxMode(boolean restoreCurrentPly) {
        stopPvPlayback(false);
        this.sandboxActive = false;
        this.sandboxExplorer = null;

        framedBoard.getStyleClass().removeAll("board-frame", "board-frame-sandbox");
        framedBoard.getStyleClass().add("board-frame");

        sandboxToggleBtn.getStyleClass().removeAll("btn-secondary", "btn-sandbox-active");
        sandboxToggleBtn.getStyleClass().add("btn-secondary");
        sandboxToggleBtn.setText("Thử biến");
        sandboxToggleBtn.setGraphic(GameIcons.of(GameIcons.Name.BRANCH, 14, "#8ec5eb"));

        sandboxControlsBox.setVisible(false);
        sandboxControlsBox.setManaged(false);
        plyListView.setVisible(true);
        plyListView.setManaged(true);
        VBox.setVgrow(pvScrollPane, Priority.NEVER);
        pvScrollPane.setMaxHeight(190);

        boardView.setInteractive(false, null);
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();

        if (restoreCurrentPly && currentData != null) {
            this.suppressStepAudio = true;
            try {
                jumpToPly(currentPlyIndex);
            } finally {
                this.suppressStepAudio = false;
            }
        }
    }

    private void handleSandboxMoveChosen(Move move) {
        if (pvPlaybackRunning) {
            stopPvPlayback(true);
            return;
        }
        if (!sandboxActive || sandboxExplorer == null) {
            return;
        }
        SandboxExplorer.SandboxStep step = sandboxExplorer.playMove(move);
        if (step == null) {
            return;
        }
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        if (gameService != null) {
            gameService.getSoundEffects().playMoveSelf();
        }
        boardView.setPositionState(sandboxExplorer.getCurrentPosition(), step.move().from(), step.move().to(), true);
        syncSandboxControls();
        requestPlyAnalysisIfIdle(sandboxExplorer.getCurrentPosition(), step);
    }

    private void applySandboxUciMove(String uci) {
        if (!sandboxActive || sandboxExplorer == null || uci == null || uci.isBlank()) {
            return;
        }
        stopPvPlayback(false);
        SandboxExplorer.SandboxStep step = sandboxExplorer.playUci(uci);
        if (step == null) {
            return;
        }
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        if (gameService != null) {
            gameService.getSoundEffects().playMoveSelf();
        }
        boardView.setPositionState(sandboxExplorer.getCurrentPosition(), step.move().from(), step.move().to(), true);
        syncSandboxControls();
        requestPlyAnalysisIfIdle(sandboxExplorer.getCurrentPosition(), step);
    }

    private void handleSandboxStepBack() {
        if (!sandboxActive || sandboxExplorer == null || !sandboxExplorer.canStepBack()) {
            return;
        }
        stopPvPlayback(false);
        SandboxExplorer.SandboxStep undone = sandboxExplorer.stepBack();
        SandboxExplorer.SandboxStep prev = sandboxExplorer.getLastPlayedStep();
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        List<TactileMotion.GlideSegment> reverse = undone != null
                ? List.of(new TactileMotion.GlideSegment(undone.move().to(), undone.move().from()))
                : List.of();
        boardView.setPositionStateWithReverseGlides(
                sandboxExplorer.getCurrentPosition(),
                prev != null ? prev.move().from() : null,
                prev != null ? prev.move().to() : null,
                reverse
        );
        syncSandboxControls();
        requestPlyAnalysisIfIdle(sandboxExplorer.getCurrentPosition(), prev);
    }

    private void handleSandboxStepForward() {
        if (!sandboxActive || sandboxExplorer == null || !sandboxExplorer.canStepForward()) {
            return;
        }
        stopPvPlayback(false);
        SandboxExplorer.SandboxStep redone = sandboxExplorer.stepForward();
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        if (redone != null) {
            if (gameService != null) {
                gameService.getSoundEffects().playMoveSelf();
            }
            boardView.setPositionState(
                    sandboxExplorer.getCurrentPosition(),
                    redone.move().from(),
                    redone.move().to(),
                    true
            );
        }
        syncSandboxControls();
        requestPlyAnalysisIfIdle(sandboxExplorer.getCurrentPosition(), redone);
    }

    private void handleSandboxReset() {
        if (!sandboxActive || sandboxExplorer == null) {
            return;
        }
        stopPvPlayback(false);
        sandboxExplorer.resetToAnchor();
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        boardView.setPositionState(sandboxExplorer.getCurrentPosition(), null, null, false);
        syncSandboxControls();
        requestPlyAnalysisIfIdle(sandboxExplorer.getCurrentPosition(), null);
    }

    private void syncSandboxControls() {
        if (sandboxExplorer == null) {
            return;
        }
        sandboxAnchorLbl.setText(sandboxExplorer.getAnchorLabel());
        sandboxBranchLbl.setText(sandboxExplorer.formatBranchNotation());
        sandboxBackBtn.setDisable(!sandboxExplorer.canStepBack());
        sandboxForwardBtn.setDisable(!sandboxExplorer.canStepForward());
        sandboxResetBtn.setDisable(!sandboxExplorer.canStepBack());
    }

    // ---- Trình chiếu hoạt ảnh biến (Animated PV Playback trên BoardView) ----

    private void startPvPlayback(Position originPosition, List<String> uciMoves) {
        if (originPosition == null || uciMoves == null || uciMoves.isEmpty()) {
            return;
        }
        stopPvPlayback(true);

        List<PvPlaybackStep> steps = new ArrayList<>();
        Position sim = originPosition.copy();
        for (String uci : uciMoves) {
            if (steps.size() >= 6) {
                break;
            }
            Move m = MoveGenerator.findLegalMoveByUci(sim, uci);
            if (m == null) {
                break;
            }
            sim.makeMove(m);
            steps.add(new PvPlaybackStep(sim.copy(), m));
        }
        if (steps.isEmpty()) {
            return;
        }

        this.pvOriginPos = originPosition.copy();
        if (sandboxActive && sandboxExplorer != null) {
            SandboxExplorer.SandboxStep last = sandboxExplorer.getLastPlayedStep();
            this.pvOriginLastFrom = last != null ? last.move().from() : null;
            this.pvOriginLastTo = last != null ? last.move().to() : null;
            this.pvOriginInteractive = true;
        } else {
            PlayedMove pm = (currentData != null && currentPlyIndex > 0)
                    ? currentData.moves().get(currentPlyIndex - 1)
                    : null;
            this.pvOriginLastFrom = pm != null ? pm.move().from() : null;
            this.pvOriginLastTo = pm != null ? pm.move().to() : null;
            this.pvOriginInteractive = false;
        }
        this.pvOriginOverlay = arrowsVisible ? buildOverlayForCurrentState() : null;

        this.pvPlaybackRunning = true;
        stopPlaybackBtn.setVisible(true);
        stopPlaybackBtn.setManaged(true);
        boardView.setInteractive(false, null);
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        boardView.setPositionState(pvOriginPos, pvOriginLastFrom, pvOriginLastTo, false);

        double stepMs = settings.isReducedMotion() ? 520.0 : 800.0;
        Timeline timeline = new Timeline();
        for (int i = 0; i < steps.size(); i++) {
            PvPlaybackStep step = steps.get(i);
            timeline.getKeyFrames().add(new KeyFrame(Duration.millis(180.0 + i * stepMs), e -> {
                if (!pvPlaybackRunning) {
                    return;
                }
                if (gameService != null) {
                    gameService.getSoundEffects().playMoveSelf();
                }
                boardView.setPositionState(
                        step.posAfter(),
                        step.move().from(),
                        step.move().to(),
                        !settings.isReducedMotion()
                );
            }));
        }
        timeline.getKeyFrames().add(new KeyFrame(
                Duration.millis(180.0 + steps.size() * stepMs + 950.0),
                e -> stopPvPlayback(true)
        ));
        this.pvPlaybackTimeline = timeline;
        timeline.play();
    }

    private void stopPvPlayback(boolean restoreOriginBoard) {
        if (pvPlaybackTimeline != null) {
            pvPlaybackTimeline.stop();
            pvPlaybackTimeline = null;
        }
        if (!pvPlaybackRunning) {
            return;
        }
        this.pvPlaybackRunning = false;
        stopPlaybackBtn.setVisible(false);
        stopPlaybackBtn.setManaged(false);

        if (restoreOriginBoard && pvOriginPos != null) {
            boardView.setInteractive(pvOriginInteractive, null);
            boardView.setPositionState(pvOriginPos, pvOriginLastFrom, pvOriginLastTo, false);
            if (pvOriginOverlay != null && arrowsVisible) {
                boardView.setCoachOverlay(pvOriginOverlay);
            }
        }
        this.pvOriginPos = null;
        this.pvOriginOverlay = null;
    }

    private void cleanupActiveWork() {
        stopPvPlayback(false);
        cancelActiveAnalysisTask();
    }

    private void copyCurrentPgn() {
        if (currentData == null || currentData.moves().isEmpty()) {
            return;
        }
        Game g = new Game(currentData.startFen());
        for (PlayedMove pm : currentData.moves()) {
            g.playUci(pm.uci(), pm.thinkTimeMs());
        }
        String pgn = Pgn.export(g, currentData.whiteName(), currentData.blackName(), "TiqiChess Replay");
        ClipboardContent content = new ClipboardContent();
        content.putString(pgn);
        Clipboard.getSystemClipboard().setContent(content);
        tacticalSummaryLbl.setText("Đã sao chép biên bản PGN vào bộ nhớ tạm.");
    }
}
