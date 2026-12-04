package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.analysis.LiveMoveEvaluator;
import com.tiqi.tiqichess.analysis.MoveClassification;
import com.tiqi.tiqichess.analysis.OpeningBook;
import com.tiqi.tiqichess.analysis.SandboxAnalyzer;
import com.tiqi.tiqichess.analysis.SandboxExplorer;
import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.app.MatchSeriesTracker;
import com.tiqi.tiqichess.coach.CoachAdvice;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.Fen;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Move;
import com.tiqi.tiqichess.core.MoveGenerator;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.Square;
import com.tiqi.tiqichess.engine.BotLevel;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Màn hình Trận đấu (In-Game Arena HUD V2):
 * <ul>
 *   <li>Kết nối âm thanh xúc giác {@code SoundEffects} vào {@link BoardView} cho thao tác chọn/kéo/đặt/ăn quân.</li>
 *   <li>Đánh giá nước đi tức thì ngay sau khi người chơi vừa đi chuẩn Chess.com (huy hiệu nảy trên bàn cờ + thanh nhận xét).</li>
 *   <li>Đọc Khai cuộc trực tiếp ({@code Tab Khai cuộc}): cho biết đang dùng khai cuộc nào, triển khai tiếp ra sao và cách đổi hướng khai cuộc.</li>
 *   <li>Gia sư Chiến lược AI ({@code Tab Gia sư AI}): vạch kế hoạch Tấn công/Phòng thủ/Giăng bẫy kèm nhánh đối phó nếu đối thủ chặn hoặc phản công.</li>
 * </ul>
 */
public final class MatchScreen extends BorderPane {

    public record MovePairRow(int moveNumber, String whiteSan, String blackSan) {
    }

    private enum RightTab {
        MOVES,
        OPENING,
        COACH
    }

    private final GameService gameService;
    private final AppSettings settings;
    private final Consumer<GameService.MatchSession> onOpenReview;
    private final Runnable onBackHome;
    private final Runnable onOpenOptions;
    private final Runnable onStatusRefresh;

    private final BoardView boardView;
    private PieceSpriteSet spriteSet;

    private final Label matchBannerLbl = new Label("Đấu trường TiqiChess");
    private final Label seriesScoreChip = new Label("Ván 1 · 0 – 0");
    private final Label liveOpeningChip = new Label();
    private final Button soundToggleBtn = new Button();
    private final MatchSeriesTracker seriesTracker = new MatchSeriesTracker();

    private final ImageView topAvatarView = new ImageView();
    private final Label topPlayerNameLbl = new Label("Đối thủ");
    private final Label topMaterialLbl = new Label("");
    private final HBox topCapturedBox = new HBox(2);
    private final Label topScoreBadgeLbl = new Label("0");

    private final ImageView bottomAvatarView = new ImageView();
    private final Label bottomPlayerNameLbl = new Label("Bạn");
    private final Label bottomMaterialLbl = new Label("");
    private final HBox bottomCapturedBox = new HBox(2);
    private final Label bottomScoreBadgeLbl = new Label("0");

    private final Label turnStatusLbl = new Label("Sẵn sàng xuất trận");
    private final ProgressIndicator thinkingSpinner = new ProgressIndicator();

    // Thanh đánh giá nước vừa đi kiểu Chess.com
    private final HBox liveVerdictStrip = new HBox(8);
    private final Label liveVerdictBadgeLbl = new Label();
    private final Label liveVerdictTextLbl = new Label();

    private final Button askCoachBtn = new Button("Bật Gia sư AI");
    private final Button sandboxToggleBtn = new Button("Thử biến");
    private final Button movesTabBtn = new Button("Biên bản");
    private final Button openingTabBtn = new Button("Khai cuộc");
    private final Button coachTabBtn = new Button("Gia sư AI");
    private RightTab activeTab = RightTab.MOVES;

    private StackPane framedBoard;
    private HBox tabTrack;
    private StackPane tabBodySlot;
    private HBox controlsRow;

    // ---- Chế độ Thử biến / Giả định (What-If Sandbox — 100% Stockfish 19) ----
    private boolean sandboxActive = false;
    private boolean sandboxAnchoredBeforeBotMove = false;
    private SandboxExplorer sandboxExplorer;
    private SandboxAnalyzer.SandboxAnalysis latestSandboxAnalysis;

    private final VBox sandboxPanel = new VBox(8);
    private final Label sandboxAnchorLbl = new Label("Mốc: Thế cờ hiện tại");
    private final Button sandboxBackBtn = new Button("Lùi");
    private final Button sandboxForwardBtn = new Button("Tiến");
    private final Button sandboxResetBtn = new Button("Về mốc");
    private final Button sandboxBeforeBotBtn = new Button("Thử nước Bot");
    private final Label sandboxBranchLbl = new Label();
    private final Label sandboxEvalPill = new Label("0.0");
    private final ProgressBar sandboxBalanceBar = new ProgressBar(0.5);
    private final ProgressIndicator sandboxThinkingSpinner = new ProgressIndicator();
    private final Button sandboxStopPlaybackBtn = new Button("Dừng chiếu");
    private final Label sandboxVerdictTitleLbl = new Label("Đang phân tích bằng Stockfish 19...");
    private final Label sandboxSummaryLbl = new Label();
    private final Label sandboxDetailLbl = new Label();
    private final VBox sandboxPvListBox = new VBox(6);

    // ---- Trình chiếu biến (Animated PV Playback trên BoardView) ----
    private record PvPlaybackStep(Position posAfter, Move move) {
    }

    private Timeline pvPlaybackTimeline;
    private boolean pvPlaybackRunning = false;
    private Position pvOriginPos;
    private Square pvOriginLastFrom;
    private Square pvOriginLastTo;
    private boolean pvOriginInteractive;
    private Color pvOriginAllowedColor;
    private CoachBoardOverlay pvOriginOverlay;

    private final ObservableList<MovePairRow> moveRows = FXCollections.observableArrayList();
    private final TableView<MovePairRow> moveTable = new TableView<>(moveRows);

    private final ScrollPane openingScrollPane = new ScrollPane();
    private final VBox openingContentBox = new VBox(UiMetrics.GAP_SM);

    private final ScrollPane coachScrollPane = new ScrollPane();
    private final VBox coachContentBox = new VBox(UiMetrics.GAP_SM);
    private final CoachRequestGate coachRequestGate = new CoachRequestGate();
    private CoachAdvice activeAdvice = null;
    private boolean overlayVisible = true;
    private boolean coachWasActiveBeforeGameOver = false;

    private boolean stillInOpeningTheory = true;
    private MoveClassification lastOpponentMoveClass = null;

    private final Button undoBtn = new Button("Lùi");
    private final Button redoBtn = new Button("Tiến");
    private final Button flipBtn = new Button("Xoay");
    private final Button offerDrawBtn = new Button("Xin hòa");
    private final Button resignBtn = new Button("Xin thua");

    private final VBox gameOverCard = new VBox(UiMetrics.GAP_SM);
    private final Label gameOverTitleLbl = new Label();
    private final Label gameOverDetailLbl = new Label();
    private final Button replayMovesBtn = new Button("Xem lại biên bản");
    private final Button rematchBtn = new Button("Đấu lại");
    private final Button returnHomeOverBtn = new Button("Về Home");

    private boolean botThinking = false;
    private BotLevel lastBotLevel = BotLevel.defaults().get(2);
    private Color lastPlayerColor = Color.WHITE;
    private boolean lastDevTwoPlayer = false;

    public MatchScreen(
            GameService gameService,
            AppSettings settings,
            Consumer<GameService.MatchSession> onOpenReview,
            Runnable onBackHome,
            Runnable onOpenOptions,
            Runnable onStatusRefresh
    ) {
        this.gameService = gameService;
        this.settings = settings;
        this.onOpenReview = onOpenReview;
        this.onBackHome = onBackHome;
        this.onOpenOptions = onOpenOptions;
        this.onStatusRefresh = onStatusRefresh;
        this.boardView = new BoardView(settings);
        this.boardView.setSoundEffects(gameService.getSoundEffects());
        this.spriteSet = new PieceSpriteSet(settings.getSpriteSetId());

        buildUi();
        applyVisualPreferences();
    }

    private void buildUi() {
        Button backHomeBtn = new Button("Về Home");
        backHomeBtn.getStyleClass().add("btn-secondary");
        backHomeBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 15, "#c8c0b2"));
        backHomeBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(backHomeBtn, settings);
        backHomeBtn.setOnAction(e -> {
            if (confirmAbandonActiveRankedGame() && onBackHome != null) {
                onBackHome.run();
            }
        });

        matchBannerLbl.getStyleClass().add("match-banner-title");

        seriesScoreChip.getStyleClass().add("series-score-chip");
        seriesScoreChip.setGraphic(GameIcons.of(GameIcons.Name.CROWN, 12, "#d49b38"));
        seriesScoreChip.setGraphicTextGap(5);
        seriesScoreChip.setMinWidth(Region.USE_PREF_SIZE);
        seriesScoreChip.setTooltip(new Tooltip("Tỉ số tích lũy của loạt đấu hiện tại (Bạn – Đối thủ). Mỗi lần bấm Đấu lại sẽ tự động đổi phe Trắng ↔ Đen."));

        liveOpeningChip.getStyleClass().add("elo-tag");
        liveOpeningChip.setGraphic(GameIcons.of(GameIcons.Name.BOOK, 13, "#d49b38"));
        liveOpeningChip.setGraphicTextGap(5);
        liveOpeningChip.setStyle("-fx-cursor: hand;");
        liveOpeningChip.setTooltip(new Tooltip("Bấm để mở hướng dẫn triển khai & đổi hướng Khai cuộc"));
        liveOpeningChip.setOnMouseClicked(e -> switchRightTab(RightTab.OPENING));
        liveOpeningChip.setVisible(false);
        liveOpeningChip.setManaged(false);

        soundToggleBtn.getStyleClass().add("btn-secondary");
        soundToggleBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(soundToggleBtn, settings);
        soundToggleBtn.setOnAction(e -> {
            settings.setSoundEnabled(!settings.isSoundEnabled());
            settings.save();
            updateSoundButtonLabel();
        });
        updateSoundButtonLabel();

        Button optionsQuickBtn = new Button("Options");
        optionsQuickBtn.getStyleClass().add("btn-secondary");
        optionsQuickBtn.setGraphic(GameIcons.of(GameIcons.Name.SETTINGS, 15, "#c8c0b2"));
        optionsQuickBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(optionsQuickBtn, settings);
        optionsQuickBtn.setOnAction(e -> {
            if (onOpenOptions != null) onOpenOptions.run();
        });

        Region topHudSpacer = new Region();
        HBox.setHgrow(topHudSpacer, Priority.ALWAYS);

        HBox topHud = new HBox(UiMetrics.GAP_MD, backHomeBtn, matchBannerLbl, seriesScoreChip, liveOpeningChip, topHudSpacer, soundToggleBtn, optionsQuickBtn);
        topHud.setAlignment(Pos.CENTER_LEFT);
        topHud.getStyleClass().add("hud-bar");
        setTop(topHud);

        // ---- Bàn cờ trung tâm & 2 dải thông tin đối thủ (kèm bảng điểm loạt đấu) ----
        topAvatarView.setFitWidth(26);
        topAvatarView.setFitHeight(26);
        topAvatarView.setPreserveRatio(true);
        topAvatarView.setSmooth(false);

        bottomAvatarView.setFitWidth(26);
        bottomAvatarView.setFitHeight(26);
        bottomAvatarView.setPreserveRatio(true);
        bottomAvatarView.setSmooth(false);

        topPlayerNameLbl.getStyleClass().add("player-name-lbl");
        topMaterialLbl.getStyleClass().add("material-adv-lbl");
        topCapturedBox.setAlignment(Pos.CENTER_LEFT);
        topScoreBadgeLbl.getStyleClass().add("strip-score-badge");
        topScoreBadgeLbl.setMinWidth(Region.USE_PREF_SIZE);

        thinkingSpinner.setPrefSize(17, 17);
        thinkingSpinner.setVisible(false);

        Region stripSpacer = new Region();
        HBox.setHgrow(stripSpacer, Priority.ALWAYS);
        HBox topStrip = new HBox(UiMetrics.GAP_SM, topAvatarView, topPlayerNameLbl, topCapturedBox, topMaterialLbl, stripSpacer, thinkingSpinner, topScoreBadgeLbl);
        topStrip.setAlignment(Pos.CENTER_LEFT);
        topStrip.setMaxWidth(BoardView.BOARD_PX + 20);
        topStrip.getStyleClass().add("surface-panel");
        topStrip.setPadding(new Insets(8, 12, 8, 12));

        bottomPlayerNameLbl.getStyleClass().add("player-name-lbl");
        bottomMaterialLbl.getStyleClass().add("material-adv-lbl");
        bottomCapturedBox.setAlignment(Pos.CENTER_LEFT);
        bottomScoreBadgeLbl.getStyleClass().add("strip-score-badge");
        bottomScoreBadgeLbl.setMinWidth(Region.USE_PREF_SIZE);

        Region bottomStripSpacer = new Region();
        HBox.setHgrow(bottomStripSpacer, Priority.ALWAYS);
        HBox bottomStrip = new HBox(UiMetrics.GAP_SM, bottomAvatarView, bottomPlayerNameLbl, bottomCapturedBox, bottomMaterialLbl, bottomStripSpacer, bottomScoreBadgeLbl);
        bottomStrip.setAlignment(Pos.CENTER_LEFT);
        bottomStrip.setMaxWidth(BoardView.BOARD_PX + 20);
        bottomStrip.getStyleClass().add("surface-panel");
        bottomStrip.setPadding(new Insets(8, 12, 8, 12));

        boardView.setOnMoveChosen(this::handleUserMoveChosen);
        framedBoard = new StackPane(boardView);
        framedBoard.getStyleClass().add("board-frame");
        framedBoard.setMaxSize(BoardView.BOARD_PX + 20, BoardView.BOARD_PX + 20);

        Label annotationHintLbl = new Label("Chuột phải kéo để vẽ mũi tên (Ctrl: xanh lá · Shift: đỏ · Alt: xanh lam) · Nhấp chuột trái để xóa");
        annotationHintLbl.setStyle("-fx-text-fill: #8d8578; -fx-font-size: 11px;");
        annotationHintLbl.setMaxWidth(BoardView.BOARD_PX + 20);
        annotationHintLbl.setAlignment(Pos.CENTER);

        VBox boardColumn = new VBox(UiMetrics.GAP_SM, topStrip, framedBoard, bottomStrip, annotationHintLbl);
        boardColumn.setAlignment(Pos.CENTER);

        // ---- Cột HUD phải (Thanh chấm nước trực tiếp + 3 Tab: Biên bản / Khai cuộc / Gia sư AI + Chế độ Thử biến) ----
        turnStatusLbl.setWrapText(true);
        turnStatusLbl.getStyleClass().add("turn-status-lbl");

        liveVerdictStrip.getStyleClass().add("live-verdict-strip");
        liveVerdictStrip.setAlignment(Pos.CENTER_LEFT);
        liveVerdictTextLbl.setWrapText(true);
        liveVerdictTextLbl.getStyleClass().add("coach-body");
        HBox.setHgrow(liveVerdictTextLbl, Priority.ALWAYS);
        liveVerdictStrip.getChildren().addAll(liveVerdictBadgeLbl, liveVerdictTextLbl);
        liveVerdictStrip.setVisible(false);
        liveVerdictStrip.setManaged(false);

        askCoachBtn.setGraphicTextGap(7);
        askCoachBtn.setMaxWidth(Double.MAX_VALUE);
        askCoachBtn.setPadding(new Insets(9, 12, 9, 12));
        HBox.setHgrow(askCoachBtn, Priority.ALWAYS);
        TactileMotion.installButtonPhysics(askCoachBtn, settings);
        askCoachBtn.setOnAction(e -> toggleContinuousCoach());
        syncCoachToggleButtonVisuals();

        sandboxToggleBtn.getStyleClass().add("btn-secondary");
        sandboxToggleBtn.setGraphic(GameIcons.of(GameIcons.Name.BRANCH, 14, "#8ec5eb"));
        sandboxToggleBtn.setGraphicTextGap(6);
        sandboxToggleBtn.setMinWidth(Region.USE_PREF_SIZE);
        sandboxToggleBtn.setPadding(new Insets(9, 12, 9, 12));
        sandboxToggleBtn.setTooltip(new Tooltip("Bật chế độ Thử biến / Giả định: tự do đi cả quân mình & Bot kèm phân tích thuần Stockfish 19"));
        TactileMotion.installButtonPhysics(sandboxToggleBtn, settings);
        sandboxToggleBtn.setOnAction(e -> toggleSandboxMode());

        HBox actionRow = new HBox(8, askCoachBtn, sandboxToggleBtn);
        actionRow.setAlignment(Pos.CENTER);

        setupTabButton(movesTabBtn, GameIcons.Name.HISTORY, "#c8c0b2", RightTab.MOVES);
        setupTabButton(openingTabBtn, GameIcons.Name.BOOK, "#c9b8fb", RightTab.OPENING);
        setupTabButton(coachTabBtn, GameIcons.Name.SPARKLES, "#d49b38", RightTab.COACH);

        tabTrack = new HBox(4, movesTabBtn, openingTabBtn, coachTabBtn);
        tabTrack.getStyleClass().add("segment-track");

        TableColumn<MovePairRow, String> numCol = new TableColumn<>("#");
        numCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().moveNumber())));
        numCol.setPrefWidth(48);
        numCol.setSortable(false);
        numCol.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<MovePairRow, String> whiteCol = new TableColumn<>("Trắng");
        whiteCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().whiteSan()));
        whiteCol.setPrefWidth(164);
        whiteCol.setSortable(false);

        TableColumn<MovePairRow, String> blackCol = new TableColumn<>("Đen");
        blackCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().blackSan()));
        blackCol.setPrefWidth(164);
        blackCol.setSortable(false);

        moveTable.getColumns().setAll(List.of(numCol, whiteCol, blackCol));
        moveTable.getStyleClass().add("notation-mono");
        moveTable.setPlaceholder(new Label("Chưa có nước đi nào"));
        VBox.setVgrow(moveTable, Priority.ALWAYS);

        openingContentBox.setPadding(new Insets(4, 6, 4, 2));
        openingScrollPane.setContent(openingContentBox);
        openingScrollPane.setFitToWidth(true);
        VBox.setVgrow(openingScrollPane, Priority.ALWAYS);

        coachContentBox.setPadding(new Insets(4, 6, 4, 2));
        coachScrollPane.setContent(coachContentBox);
        coachScrollPane.setFitToWidth(true);
        VBox.setVgrow(coachScrollPane, Priority.ALWAYS);

        tabBodySlot = new StackPane(moveTable, openingScrollPane, coachScrollPane);
        VBox.setVgrow(tabBodySlot, Priority.ALWAYS);
        renderCoachPanelIdle();
        refreshOpeningPanel();
        switchRightTab(RightTab.MOVES);

        buildSandboxPanel();

        undoBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        undoBtn.setGraphic(GameIcons.of(GameIcons.Name.UNDO, 14, "#e8be6c"));
        undoBtn.setGraphicTextGap(4);
        undoBtn.setMinWidth(Region.USE_PREF_SIZE);
        undoBtn.setTooltip(new Tooltip("Lùi về bước trước để đi lại (Phím tắt: Ctrl + Z)"));
        TactileMotion.installButtonPhysics(undoBtn, settings);
        undoBtn.setOnAction(e -> requestUndoStep());

        redoBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        redoBtn.setGraphic(GameIcons.of(GameIcons.Name.REDO, 14, "#8de4b5"));
        redoBtn.setGraphicTextGap(4);
        redoBtn.setMinWidth(Region.USE_PREF_SIZE);
        redoBtn.setTooltip(new Tooltip("Quay lại bước vừa lùi nhầm (Phím tắt: Ctrl + Y hoặc Ctrl + Shift + Z)"));
        TactileMotion.installButtonPhysics(redoBtn, settings);
        redoBtn.setOnAction(e -> requestRedoStep());

        flipBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        flipBtn.setGraphic(GameIcons.of(GameIcons.Name.FLIP, 14, "#c8c0b2"));
        flipBtn.setGraphicTextGap(4);
        flipBtn.setMinWidth(Region.USE_PREF_SIZE);
        TactileMotion.installButtonPhysics(flipBtn, settings);
        flipBtn.setOnAction(e -> {
            boardView.toggleFlipped();
            refreshPlayerStrips();
        });

        offerDrawBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        offerDrawBtn.setGraphic(GameIcons.of(GameIcons.Name.HANDSHAKE, 14, "#c8c0b2"));
        offerDrawBtn.setGraphicTextGap(4);
        offerDrawBtn.setMinWidth(Region.USE_PREF_SIZE);
        TactileMotion.installButtonPhysics(offerDrawBtn, settings);
        offerDrawBtn.setOnAction(e -> handleOfferDraw());

        resignBtn.getStyleClass().addAll("btn-danger", "btn-compact");
        resignBtn.setGraphic(GameIcons.of(GameIcons.Name.FLAG, 14, "#fca5a5"));
        resignBtn.setGraphicTextGap(4);
        resignBtn.setMinWidth(Region.USE_PREF_SIZE);
        TactileMotion.installButtonPhysics(resignBtn, settings);
        resignBtn.setOnAction(e -> handleResign());

        controlsRow = new HBox(6, undoBtn, redoBtn, flipBtn, offerDrawBtn, resignBtn);
        controlsRow.setAlignment(Pos.CENTER);

        gameOverTitleLbl.getStyleClass().add("gameover-title");
        gameOverDetailLbl.getStyleClass().add("muted-text");
        gameOverDetailLbl.setWrapText(true);

        replayMovesBtn.getStyleClass().add("btn-cta");
        replayMovesBtn.setGraphic(GameIcons.of(GameIcons.Name.SEARCH, 15, "#12110f"));
        replayMovesBtn.setGraphicTextGap(8);
        replayMovesBtn.setMaxWidth(Double.MAX_VALUE);
        replayMovesBtn.setTooltip(new Tooltip("Mở màn hình Xem lại ván vừa rồi kèm phân tích Stockfish 19 & Thử biến"));
        TactileMotion.installButtonPhysics(replayMovesBtn, settings);
        replayMovesBtn.setOnAction(e -> {
            stopPvPlayback(false);
            if (sandboxActive) {
                exitSandboxModeInternal(false);
            }
            GameService.MatchSession s = gameService.getCurrentSession();
            if (s != null && onOpenReview != null) {
                onOpenReview.accept(s);
            }
        });

        rematchBtn.getStyleClass().add("btn-primary");
        rematchBtn.setGraphic(GameIcons.of(GameIcons.Name.SWORDS, 14, "#f3efe6"));
        rematchBtn.setGraphicTextGap(6);
        rematchBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(rematchBtn, Priority.ALWAYS);
        TactileMotion.installButtonPhysics(rematchBtn, settings);
        rematchBtn.setOnAction(e -> startRematchWithColorSwap());

        returnHomeOverBtn.getStyleClass().add("btn-secondary");
        returnHomeOverBtn.setGraphic(GameIcons.of(GameIcons.Name.HOME, 14, "#e7e1d5"));
        returnHomeOverBtn.setGraphicTextGap(6);
        returnHomeOverBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(returnHomeOverBtn, Priority.ALWAYS);
        TactileMotion.installButtonPhysics(returnHomeOverBtn, settings);
        returnHomeOverBtn.setOnAction(e -> {
            if (onBackHome != null) onBackHome.run();
        });

        HBox postMatchActions = new HBox(UiMetrics.GAP_SM, rematchBtn, returnHomeOverBtn);

        gameOverCard.getStyleClass().add("gameover-card");
        gameOverCard.getChildren().addAll(gameOverTitleLbl, gameOverDetailLbl, replayMovesBtn, postMatchActions);
        gameOverCard.setVisible(false);
        gameOverCard.setManaged(false);

        VBox rightPanel = new VBox(UiMetrics.GAP_SM,
                turnStatusLbl,
                liveVerdictStrip,
                actionRow,
                tabTrack,
                tabBodySlot,
                sandboxPanel,
                controlsRow,
                gameOverCard
        );
        rightPanel.getStyleClass().add("surface-panel");
        rightPanel.setPrefWidth(464);
        rightPanel.setMinWidth(432);

        HBox arenaContent = new HBox(UiMetrics.GAP_XL, boardColumn, rightPanel);
        arenaContent.setAlignment(Pos.CENTER);
        arenaContent.setPadding(new Insets(14, 24, 16, 24));
        setCenter(arenaContent);
    }

    private void setupTabButton(Button btn, GameIcons.Name icon, String hexColor, RightTab target) {
        btn.getStyleClass().add("segment-btn");
        btn.setGraphic(GameIcons.of(icon, 13, hexColor));
        btn.setGraphicTextGap(5);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPadding(new Insets(6, 10, 6, 10));
        HBox.setHgrow(btn, Priority.ALWAYS);
        btn.setOnAction(e -> switchRightTab(target));
    }

    private void switchRightTab(RightTab tab) {
        this.activeTab = tab;
        boolean showMoves = tab == RightTab.MOVES;
        boolean showOpening = tab == RightTab.OPENING;
        boolean showCoach = tab == RightTab.COACH;

        moveTable.setVisible(showMoves);
        moveTable.setManaged(showMoves);
        openingScrollPane.setVisible(showOpening);
        openingScrollPane.setManaged(showOpening);
        coachScrollPane.setVisible(showCoach);
        coachScrollPane.setManaged(showCoach);

        movesTabBtn.getStyleClass().remove("segment-btn-active");
        openingTabBtn.getStyleClass().remove("segment-btn-active");
        coachTabBtn.getStyleClass().remove("segment-btn-active");
        if (showMoves) movesTabBtn.getStyleClass().add("segment-btn-active");
        else if (showOpening) openingTabBtn.getStyleClass().add("segment-btn-active");
        else coachTabBtn.getStyleClass().add("segment-btn-active");
    }

    public void startNewMatch(BotLevel botLevel, Color playerColor, boolean devTwoPlayer) {
        seriesTracker.resetSeries(playerColor);
        launchMatchSession(botLevel, playerColor, devTwoPlayer);
    }

    public void startRematchWithColorSwap() {
        GameService.MatchSession current = gameService.getCurrentSession();
        Game finishedGame = current != null ? current.game() : null;
        Color nextPlayerColor = seriesTracker.advanceToRematch(finishedGame);
        launchMatchSession(lastBotLevel, nextPlayerColor, lastDevTwoPlayer);
    }

    private void launchMatchSession(BotLevel botLevel, Color playerColor, boolean devTwoPlayer) {
        stopPvPlayback(false);
        if (sandboxActive) {
            exitSandboxModeInternal(false);
        }
        this.lastBotLevel = botLevel;
        this.lastPlayerColor = playerColor;
        this.lastDevTwoPlayer = devTwoPlayer;

        GameService.MatchSession session = gameService.startNewMatch(botLevel, playerColor, devTwoPlayer);
        this.botThinking = false;
        this.coachWasActiveBeforeGameOver = false;
        this.coachRequestGate.disableContinuousMode();
        this.activeAdvice = null;
        this.overlayVisible = true;
        this.stillInOpeningTheory = Fen.START_FEN.equals(session.game().getStartFen());
        this.lastOpponentMoveClass = null;

        if (devTwoPlayer) {
            matchBannerLbl.setText("2 người cùng máy (Dev – không lưu DB)");
        } else {
            matchBannerLbl.setText(session.player().displayName()
                    + "  vs  Bot " + session.botLevel().name()
                    + " (~" + session.botLevel().approxElo() + " Elo)");
        }

        boardView.clearCoachOverlay();
        boardView.clearUserAnnotations();
        boardView.clearMoveClassificationBadge();
        hideLiveVerdictStrip();
        syncCoachToggleButtonVisuals();
        renderCoachPanelIdle();
        refreshOpeningPanel();
        switchRightTab(RightTab.MOVES);
        boardView.setFlipped(playerColor == Color.BLACK);
        updateUiFromSession(false);
        if (onStatusRefresh != null) {
            onStatusRefresh.run();
        }

        if (!devTwoPlayer && session.game().getSideToMove() != playerColor) {
            triggerBotTurn();
        }
    }

    public void applyVisualPreferences() {
        this.spriteSet = new PieceSpriteSet(settings.getSpriteSetId());
        boardView.setSpriteSet(spriteSet);
        boardView.setBoardTheme(BoardTheme.fromId(settings.getBoardThemeId()));
        updateSoundButtonLabel();
        syncCoachToggleButtonVisuals();
        refreshPlayerStrips();
        if (activeAdvice == null && !coachRequestGate.isLoading() && !coachRequestGate.isContinuousMode()) {
            renderCoachPanelIdle();
        } else if (activeAdvice != null && !coachRequestGate.isLoading() && !botThinking) {
            renderCoachAdviceCard(activeAdvice);
        }
    }

    private void updateSoundButtonLabel() {
        boolean on = settings.isSoundEnabled();
        soundToggleBtn.setText(on ? "Âm thanh: Bật" : "Âm thanh: Tắt");
        soundToggleBtn.setGraphic(GameIcons.of(
                on ? GameIcons.Name.VOLUME_ON : GameIcons.Name.VOLUME_OFF,
                15,
                on ? "#8de4b5" : "#9b9384"
        ));
    }

    // ---- Đọc Khai cuộc trực tiếp & Gợi ý đổi khai cuộc ----

    private void refreshOpeningPanel() {
        openingContentBox.getChildren().clear();
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null) {
            liveOpeningChip.setVisible(false);
            liveOpeningChip.setManaged(false);
            return;
        }

        OpeningBook.OpeningContext ctx = OpeningBook.inspectGame(
                session.game().getStartFen(), session.game().getMoves()
        );
        this.stillInOpeningTheory = ctx.inTheoryNow();

        if (!session.game().getMoves().isEmpty() && !"Khai cuộc tự do".equals(ctx.currentOpeningName())) {
            liveOpeningChip.setText(ctx.currentOpeningName());
            liveOpeningChip.setVisible(true);
            liveOpeningChip.setManaged(true);
        } else {
            liveOpeningChip.setVisible(false);
            liveOpeningChip.setManaged(false);
        }

        Label statusTag = new Label(ctx.inTheoryNow() ? "ĐANG TRONG SÁCH LÝ THUYẾT" : "ĐÃ RẼ SANG TRUNG CUỘC TỰ DO");
        statusTag.getStyleClass().add("coach-plan-badge");

        Label nameLbl = new Label(ctx.currentOpeningName());
        nameLbl.setWrapText(true);
        nameLbl.getStyleClass().add("panel-heading");

        Label ideaLbl = new Label(ctx.strategicSummary());
        ideaLbl.setWrapText(true);
        ideaLbl.getStyleClass().add("coach-body");

        VBox headerCard = new VBox(6, statusTag, nameLbl, ideaLbl);
        headerCard.getStyleClass().add("coach-section-opening");
        openingContentBox.getChildren().add(headerCard);

        boolean canPreviewOnBoard = !botThinking && !session.game().isOver();

        if (!ctx.nextTheoryMoves().isEmpty()) {
            VBox nextBox = new VBox(6);
            nextBox.getStyleClass().add("coach-section-gained");
            Label h = new Label("Triển khai tiếp theo theo mạch chuẩn (Bấm để vẽ lên bàn cờ)");
            h.setStyle("-fx-text-fill: #8de4b5; -fx-font-weight: bold; -fx-font-size: 12px;");
            nextBox.getChildren().add(h);

            for (OpeningBook.OpeningContinuation cont : ctx.nextTheoryMoves()) {
                nextBox.getChildren().add(createOpeningMoveButton(cont, canPreviewOnBoard, true));
            }
            openingContentBox.getChildren().add(nextBox);
        }

        if (!ctx.switchOptions().isEmpty()) {
            VBox switchBox = new VBox(6);
            switchBox.getStyleClass().add("coach-section-vacated");
            Label h = new Label(ctx.inTheoryNow()
                    ? "Nếu muốn đổi hướng / rẽ nhánh sang khai cuộc khác"
                    : "Các nhánh khai cuộc khác ở ngã rẽ gần nhất để tham khảo");
            h.setStyle("-fx-text-fill: #e8be6c; -fx-font-weight: bold; -fx-font-size: 12px;");
            h.setWrapText(true);
            switchBox.getChildren().add(h);

            for (OpeningBook.OpeningContinuation alt : ctx.switchOptions()) {
                switchBox.getChildren().add(createOpeningMoveButton(alt, canPreviewOnBoard && ctx.inTheoryNow(), false));
            }
            openingContentBox.getChildren().add(switchBox);
        }
    }

    private Button createOpeningMoveButton(OpeningBook.OpeningContinuation cont, boolean allowBoardPreview, boolean isPrimary) {
        String text = cont.moveSan() + "  →  " + cont.resultingOpeningName()
                + (cont.sampleFollowUp().isBlank() ? "" : "  (" + cont.sampleFollowUp() + ")");
        Button btn = new Button(text);
        btn.getStyleClass().add("btn-secondary");
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setWrapText(true);
        btn.setMaxWidth(Double.MAX_VALUE);
        if (allowBoardPreview && cont.moveUci().length() >= 4) {
            btn.setOnAction(e -> {
                try {
                    Square from = Square.fromAlgebraic(cont.moveUci().substring(0, 2));
                    Square to = Square.fromAlgebraic(cont.moveUci().substring(2, 4));
                    boardView.setCoachOverlay(new CoachBoardOverlay(
                            isPrimary ? from : null,
                            isPrimary ? to : null,
                            isPrimary ? null : from,
                            isPrimary ? null : to,
                            null,
                            null,
                            List.of(to),
                            List.of(),
                            List.of()
                    ));
                } catch (IllegalArgumentException ignored) {
                }
            });
        }
        return btn;
    }

    // ---- Đánh giá nước đi trực tiếp ngay sau khi đi (Chess.com Live Feedback) ----

    private void evaluateHumanMoveLive(GameService.MatchSession expectedSession, PlayedMove humanMove, boolean bookCandidate) {
        MoveClassification opponentPrev = this.lastOpponentMoveClass;
        gameService.getLiveMoveEvaluator()
                .evaluateMoveAsync(humanMove, bookCandidate, opponentPrev)
                .whenComplete((verdictOpt, err) -> Platform.runLater(() -> {
                    if (err != null || verdictOpt == null || verdictOpt.isEmpty()) {
                        return;
                    }
                    GameService.MatchSession live = gameService.getCurrentSession();
                    if (sandboxActive || live != expectedSession || !live.game().getMoves().contains(humanMove)) {
                        return;
                    }
                    LiveMoveEvaluator.LiveMoveVerdict verdict = verdictOpt.get();
                    MoveClassification cls = verdict.classification();

                    boardView.showMoveClassificationBadge(humanMove.move().to(), cls);
                    gameService.getSoundEffects().playMoveRating(cls);
                    showLiveVerdictStrip(cls, verdict.feedbackLine());
                }));
    }

    private void showLiveVerdictStrip(MoveClassification cls, String message) {
        String accent = ChessComClassificationIcons.badgeFillHex(cls);
        liveVerdictBadgeLbl.setGraphic(ChessComClassificationIcons.createInlineBadge(cls, 18.0));
        liveVerdictBadgeLbl.setGraphicTextGap(6);
        liveVerdictBadgeLbl.setText(cls.getVietnameseLabel());
        liveVerdictBadgeLbl.setStyle("-fx-background-color: #1c1915; -fx-text-fill: " + accent
                + "; -fx-border-color: " + accent + "; -fx-border-width: 1; -fx-border-radius: 5;"
                + " -fx-font-weight: bold; -fx-font-size: 11.5px; -fx-padding: 3 8 3 5; -fx-background-radius: 5;");
        liveVerdictTextLbl.setText(message);
        liveVerdictStrip.setStyle("-fx-border-color: " + accent + "; -fx-border-width: 1;");
        liveVerdictStrip.setVisible(true);
        liveVerdictStrip.setManaged(true);
    }

    private void hideLiveVerdictStrip() {
        liveVerdictStrip.setVisible(false);
        liveVerdictStrip.setManaged(false);
    }

    // ---- Gia sư Chiến lược AI liên tục (Continuous Live Strategic Planner) ----

    private void toggleContinuousCoach() {
        if (coachRequestGate.isContinuousMode()) {
            disableContinuousCoach();
            return;
        }
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || session.game().isOver()) {
            return;
        }
        coachRequestGate.enableContinuousMode();
        syncCoachToggleButtonVisuals();
        switchRightTab(RightTab.COACH);

        boolean isHumanTurn = session.devTwoPlayer() || session.game().getSideToMove() == session.playerColor();
        if (isHumanTurn && !botThinking) {
            requestCoachHint(false);
        } else {
            showCoachStatusAboveAdvice(
                    "Đã bật Gia sư AI liên tục — đang đợi đối thủ đi xong để phân tích & giải thích bước tiếp theo...",
                    true
            );
        }
        updateActionAvailability(session);
    }

    private void disableContinuousCoach() {
        this.coachWasActiveBeforeGameOver = false;
        coachRequestGate.disableContinuousMode();
        this.activeAdvice = null;
        boardView.clearCoachOverlay();
        syncCoachToggleButtonVisuals();
        renderCoachPanelIdle();
        updateActionAvailability(gameService.getCurrentSession());
    }

    private void syncCoachToggleButtonVisuals() {
        boolean active = coachRequestGate.isContinuousMode();
        askCoachBtn.getStyleClass().removeAll("btn-cta", "btn-coach-active");
        if (active) {
            askCoachBtn.getStyleClass().add("btn-coach-active");
            askCoachBtn.setText("Tắt Gia sư AI");
            askCoachBtn.setGraphic(GameIcons.of(GameIcons.Name.POWER, 15, "#8de4b5"));
        } else {
            askCoachBtn.getStyleClass().add("btn-cta");
            askCoachBtn.setText("Bật Gia sư AI");
            askCoachBtn.setGraphic(GameIcons.of(GameIcons.Name.COMPASS, 15, "#12110f"));
        }
    }

    private void requestCoachHint(boolean forceRefresh) {
        GameService.MatchSession expectedSession = gameService.getCurrentSession();
        if (expectedSession == null || botThinking || coachRequestGate.isLoading() || expectedSession.game().isOver()) {
            return;
        }
        if (!expectedSession.devTwoPlayer()
                && expectedSession.game().getSideToMove() != expectedSession.playerColor()) {
            return;
        }

        if (!coachRequestGate.isContinuousMode()) {
            coachRequestGate.enableContinuousMode();
            syncCoachToggleButtonVisuals();
        }

        long reqSeq = coachRequestGate.beginRequest(expectedSession.game().getPosition().toFen());
        if (forceRefresh) {
            switchRightTab(RightTab.COACH);
        }
        renderCoachPanelLoading(expectedSession);
        updateActionAvailability(expectedSession);

        gameService.getCoachService()
                .requestHintAsync(expectedSession.game(), forceRefresh)
                .whenComplete((advice, err) -> Platform.runLater(() -> {
                    GameService.MatchSession liveSession = gameService.getCurrentSession();
                    boolean sessionInvalid = liveSession != expectedSession || liveSession.game().isOver();
                    String currentFen = sessionInvalid ? null : liveSession.game().getPosition().toFen();
                    boolean applicable = coachRequestGate.completeAndCheckApplicable(reqSeq, currentFen, sessionInvalid);

                    if (!applicable) {
                        if (liveSession == expectedSession
                                && !coachRequestGate.isLoading()
                                && activeAdvice == null
                                && !coachRequestGate.isContinuousMode()) {
                            renderCoachPanelIdle();
                        }
                        updateActionAvailability(liveSession);
                        return;
                    }
                    if (err != null) {
                        Throwable cause = err.getCause() != null ? err.getCause() : err;
                        renderCoachPanelError("Không thể lập kế hoạch: " + cause.getMessage());
                        updateActionAvailability(liveSession);
                        return;
                    }
                    if (advice == null || !advice.isApplicableToFen(currentFen)) {
                        if (activeAdvice == null && !coachRequestGate.isContinuousMode()) {
                            renderCoachPanelIdle();
                        }
                        updateActionAvailability(liveSession);
                        return;
                    }

                    this.activeAdvice = advice;
                    if (this.overlayVisible) {
                        boardView.setCoachOverlay(CoachBoardOverlay.fromAdvice(advice));
                    } else {
                        boardView.clearCoachOverlay();
                    }
                    renderCoachAdviceCard(advice);
                    updateActionAvailability(liveSession);
                }));
    }

    private void renderCoachPanelIdle() {
        coachContentBox.getChildren().clear();

        Label title = new Label("Chiến lược gia & Gia sư AI");
        title.getStyleClass().add("panel-heading");

        Label guide = new Label("Bấm \"Bật Gia sư AI (Hướng dẫn liên tục)\" để trợ lý đồng hành xuyên suốt ván cờ: tự động giải thích nước đi của đối thủ, vạch kế hoạch tác chiến đa bước và duy trì bảng phân tích qua từng lượt cho đến khi bạn tắt.");
        guide.getStyleClass().add("muted-text");
        guide.setWrapText(true);

        VBox box = new VBox(UiMetrics.GAP_SM, title, guide);
        box.getStyleClass().add("coach-card-section");

        if (!settings.hasGeminiApiKey()) {
            Label keyNote = new Label("Chưa gắn Gemini API Key — mở Options dán khóa để Gemini phân tích kế hoạch & bẫy chiến thuật chi tiết.");
            keyNote.setStyle("-fx-text-fill: #f0d08a; -fx-font-size: 12.5px;");
            keyNote.setWrapText(true);

            Button openOptBtn = new Button("Mở Options gắn API Key");
            openOptBtn.getStyleClass().add("btn-secondary");
            openOptBtn.setGraphic(GameIcons.of(GameIcons.Name.KEY, 13, "#d49b38"));
            openOptBtn.setGraphicTextGap(6);
            TactileMotion.installButtonPhysics(openOptBtn, settings);
            openOptBtn.setOnAction(e -> {
                if (onOpenOptions != null) onOpenOptions.run();
            });

            VBox warnBox = new VBox(6, keyNote, openOptBtn);
            warnBox.getStyleClass().add("coach-warn-box");
            coachContentBox.getChildren().addAll(box, warnBox);
        } else {
            coachContentBox.getChildren().add(box);
        }
    }

    private void renderCoachPanelLoading(GameService.MatchSession session) {
        PlayedMove lastMove = session != null ? session.game().getLastMove() : null;
        String lastMovePrefix = "";
        if (lastMove != null && session != null) {
            lastMovePrefix = session.devTwoPlayer()
                    ? (lastMove.side().getVietnameseName() + " vừa đi " + lastMove.san() + " — ")
                    : ("Đối thủ vừa đi " + lastMove.san() + " — ");
        }
        String loadingText = lastMovePrefix + (settings.hasGeminiApiKey()
                ? "Gia sư AI (" + settings.getGeminiModel() + ") đang giải thích & cập nhật kế hoạch bước tiếp theo..."
                : "Stockfish 19 đang tính kế hoạch đa bước & các nhánh đối phó tiếp theo...");

        if (activeAdvice != null) {
            showCoachStatusAboveAdvice(loadingText, true);
            return;
        }

        coachContentBox.getChildren().clear();
        ProgressIndicator pi = new ProgressIndicator();
        pi.setPrefSize(26, 26);

        Label msg = new Label(loadingText);
        msg.setWrapText(true);
        msg.getStyleClass().add("body-text");

        HBox row = new HBox(UiMetrics.GAP_MD, pi, msg);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("coach-card-section");
        coachContentBox.getChildren().add(row);
    }

    private void showCoachStatusAboveAdvice(String message, boolean showSpinner) {
        if (activeAdvice != null) {
            renderCoachAdviceCard(activeAdvice);
        } else {
            coachContentBox.getChildren().clear();
        }

        HBox banner = new HBox(8);
        banner.setAlignment(Pos.CENTER_LEFT);
        banner.getStyleClass().add("coach-updating-banner");

        if (showSpinner) {
            ProgressIndicator pi = new ProgressIndicator();
            pi.setPrefSize(17, 17);
            pi.setMinSize(17, 17);
            pi.setMaxSize(17, 17);
            banner.getChildren().add(pi);
        }

        Label lbl = new Label(message);
        lbl.setWrapText(true);
        lbl.setStyle("-fx-text-fill: #9fd0f2; -fx-font-size: 12.2px; -fx-font-weight: 600;");
        HBox.setHgrow(lbl, Priority.ALWAYS);
        banner.getChildren().add(lbl);

        coachContentBox.getChildren().add(0, banner);
    }

    private void renderCoachPanelError(String errMsg) {
        Label lbl = new Label(errMsg);
        lbl.setWrapText(true);
        lbl.setStyle("-fx-text-fill: #fca5a5; -fx-font-size: 12.5px;");

        Button retryBtn = new Button("Thử phân tích lại");
        retryBtn.getStyleClass().add("btn-secondary");
        retryBtn.setGraphic(GameIcons.of(GameIcons.Name.REFRESH, 12, "#c8c0b2"));
        retryBtn.setGraphicTextGap(5);
        retryBtn.setOnAction(e -> requestCoachHint(true));

        VBox box = new VBox(6, lbl, retryBtn);
        box.getStyleClass().add("coach-warn-box");

        if (activeAdvice != null) {
            renderCoachAdviceCard(activeAdvice);
            coachContentBox.getChildren().add(0, box);
        } else {
            coachContentBox.getChildren().clear();
            coachContentBox.getChildren().add(box);
        }
    }

    private void renderCoachAdviceCard(CoachAdvice advice) {
        coachContentBox.getChildren().clear();

        if (advice.warningBanner() != null && !advice.warningBanner().isBlank()) {
            Label warnLbl = new Label(advice.warningBanner());
            warnLbl.setWrapText(true);
            warnLbl.setStyle("-fx-text-fill: #f0d08a; -fx-font-size: 12px;");
            VBox warnBox = new VBox(6, warnLbl);
            warnBox.getStyleClass().add("coach-warn-box");

            if (!settings.hasGeminiApiKey()) {
                Button cfgBtn = new Button("Mở Options gắn API Key");
                cfgBtn.getStyleClass().add("btn-secondary");
                cfgBtn.setGraphic(GameIcons.of(GameIcons.Name.KEY, 13, "#d49b38"));
                cfgBtn.setGraphicTextGap(6);
                cfgBtn.setOnAction(e -> {
                    if (onOpenOptions != null) onOpenOptions.run();
                });
                warnBox.getChildren().add(cfgBtn);
            }
            coachContentBox.getChildren().add(warnBox);
        }

        // Hàng 1: Nước khởi phát + Đánh giá + Ẩn/Hiện vẽ + Làm mới
        Label movePill = new Label("Khởi phát: " + advice.recommendedMoveSan());
        movePill.getStyleClass().add("coach-move-pill");

        Label evalChip = new Label(advice.evalBadge());
        evalChip.getStyleClass().add("elo-tag");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button toggleOverlayBtn = new Button(overlayVisible ? "Ẩn vẽ" : "Hiện vẽ");
        toggleOverlayBtn.getStyleClass().add("btn-secondary");
        toggleOverlayBtn.setGraphic(GameIcons.of(
                overlayVisible ? GameIcons.Name.EYE_OFF : GameIcons.Name.EYE, 13, "#c8c0b2"
        ));
        toggleOverlayBtn.setGraphicTextGap(5);
        toggleOverlayBtn.setPadding(new Insets(4, 8, 4, 8));
        toggleOverlayBtn.setTooltip(new Tooltip("Bật/tắt mũi tên kế hoạch (xanh lá), phản công đối thủ (hồng) và bước kế tiếp (xanh lam)"));
        toggleOverlayBtn.setOnAction(e -> {
            overlayVisible = !overlayVisible;
            if (overlayVisible && activeAdvice != null) {
                boardView.setCoachOverlay(CoachBoardOverlay.fromAdvice(activeAdvice));
            } else {
                boardView.clearCoachOverlay();
            }
            renderCoachAdviceCard(advice);
        });

        List<String> previewUcis = advice.playbackUciMoves();
        Button previewPvBtn = new Button(pvPlaybackRunning ? "Dừng" : "Xem biến");
        previewPvBtn.getStyleClass().add("btn-secondary");
        previewPvBtn.setGraphic(GameIcons.of(
                pvPlaybackRunning ? GameIcons.Name.STOP : GameIcons.Name.PLAY,
                12,
                pvPlaybackRunning ? "#fca5a5" : "#8de4b5"
        ));
        previewPvBtn.setGraphicTextGap(4);
        previewPvBtn.setPadding(new Insets(4, 8, 4, 8));
        previewPvBtn.setDisable(previewUcis.isEmpty() || botThinking);
        previewPvBtn.setTooltip(new Tooltip("Chạy hoạt ảnh mô phỏng chuỗi nước đi gợi ý trực tiếp trên bàn cờ"));
        previewPvBtn.setOnAction(e -> {
            if (pvPlaybackRunning) {
                stopPvPlayback(true);
            } else {
                GameService.MatchSession live = gameService.getCurrentSession();
                if (live != null && !botThinking) {
                    Position origin = advice.requestFen() != null ? Fen.parse(advice.requestFen()) : live.game().getPosition();
                    startPvPlayback(origin, previewUcis);
                }
            }
        });

        Button refreshHintBtn = new Button();
        refreshHintBtn.getStyleClass().add("btn-secondary");
        refreshHintBtn.setGraphic(GameIcons.of(GameIcons.Name.REFRESH, 13, "#c8c0b2"));
        refreshHintBtn.setPadding(new Insets(5, 8, 5, 8));
        refreshHintBtn.setTooltip(new Tooltip("Phân tích lại kế hoạch tác chiến ở lượt này"));
        refreshHintBtn.setOnAction(e -> requestCoachHint(true));

        HBox topRow = new HBox(6, movePill, evalChip, spacer, previewPvBtn, toggleOverlayBtn, refreshHintBtn);
        topRow.setAlignment(Pos.CENTER_LEFT);

        // Hàng 2: Nhãn Loại kế hoạch & Mặt trận trọng tâm
        Label planBadge = new Label(advice.planType());
        planBadge.getStyleClass().add("coach-plan-badge");

        Label zoneLbl = new Label("Mặt trận: " + advice.targetZone());
        zoneLbl.getStyleClass().add("muted-text");
        zoneLbl.setWrapText(true);

        HBox metaRow = new HBox(8, planBadge, zoneLbl);
        metaRow.setAlignment(Pos.CENTER_LEFT);

        // Khối Chiến dịch tổng thể & Lộ trình nhiều bước
        Label headlineLbl = new Label(advice.headline());
        headlineLbl.setWrapText(true);
        headlineLbl.getStyleClass().add("coach-headline");

        Label whyLbl = new Label(advice.whyGood());
        whyLbl.setWrapText(true);
        whyLbl.getStyleClass().add("coach-body");

        VBox whyBox = new VBox(5, metaRow, headlineLbl, whyLbl);
        whyBox.getStyleClass().add("coach-card-section");

        VBox planBox = buildLessonSection(
                "Lộ trình triển khai & Ý đồ giăng bẫy / Tấn công (Mũi tên lam)",
                "#8ec5eb",
                advice.followUpPlan(),
                "coach-section-plan"
        );

        coachContentBox.getChildren().addAll(topRow, whyBox, planBox);

        // Khối Đối phó khi đối thủ chặn đường / phản công
        if (advice.opponentCounterResponses() != null && !advice.opponentCounterResponses().isBlank()) {
            coachContentBox.getChildren().add(buildLessonSection(
                    "Nếu đối thủ chặn đường hoặc phản công (Mũi tên hồng nét đứt)",
                    "#f598a4",
                    advice.opponentCounterResponses(),
                    "coach-section-counter"
            ));
        }

        // Khối Chiếm thêm & Bỏ lại
        coachContentBox.getChildren().addAll(
                buildLessonSection(
                        "Vị trí chiếm thêm & Mục tiêu uy hiếp (Ô xanh / đỏ)",
                        "#8de4b5",
                        advice.gainedPositions(),
                        "coach-section-gained"
                ),
                buildLessonSection(
                        "Vị trí bỏ lại & Điểm cần bọc lót (Ô vàng nét đứt)",
                        "#e8be6c",
                        advice.leftBehindPositions(),
                        "coach-section-vacated"
                )
        );

        // Khối Hướng dẫn Khai cuộc & Đổi khai cuộc
        if (advice.openingGuidance() != null && !advice.openingGuidance().isBlank()) {
            coachContentBox.getChildren().add(buildLessonSection(
                    "Đọc Khai cuộc & Cách đổi hướng khai cuộc",
                    "#c9b8fb",
                    advice.openingGuidance(),
                    "coach-section-opening"
            ));
        }
    }

    private static VBox buildLessonSection(String heading, String headingHex, String bodyText, String styleClass) {
        Label h = new Label(heading);
        h.setStyle("-fx-text-fill: " + headingHex + "; -fx-font-weight: bold; -fx-font-size: 12px;");
        h.setWrapText(true);

        Label b = new Label(bodyText);
        b.getStyleClass().add("coach-body");
        b.setWrapText(true);

        VBox box = new VBox(4, h, b);
        box.getStyleClass().add(styleClass);
        return box;
    }

    public boolean confirmAbandonActiveRankedGame() {
        stopPvPlayback(false);
        if (sandboxActive) {
            exitSandboxModeInternal(false);
        }
        GameService.MatchSession s = gameService.getCurrentSession();
        if (s == null || s.devTwoPlayer() || s.game().isOver() || s.game().getMoves().isEmpty()) {
            return true;
        }
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Xác nhận rời trận đấu");
        alert.setHeaderText("Trận đấu hiện tại vẫn chưa kết thúc");
        alert.setContentText("Rời trận ngay lúc này sẽ được ghi nhận là Xin thua (RESIGN). Bạn có chắc chắn muốn thoát?");
        Optional<ButtonType> res = alert.showAndWait();
        if (res.isPresent() && res.get() == ButtonType.OK) {
            disableContinuousCoach();
            gameService.resignCurrentMatch();
            boardView.clearMoveClassificationBadge();
            updateUiFromSession(false);
            return true;
        }
        return false;
    }

    private void handleUserMoveChosen(Move move) {
        if (pvPlaybackRunning) {
            stopPvPlayback(true);
            return;
        }
        if (sandboxActive) {
            handleSandboxMoveChosen(move);
            return;
        }
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || botThinking || session.game().isOver()) {
            return;
        }
        // Chỉ hủy request cũ đang bay nhưng GIỮ NGUYÊN continuousMode và bảng phân tích hiện tại
        coachRequestGate.onTurnAdvanced();
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        if (!coachRequestGate.isContinuousMode()) {
            this.activeAdvice = null;
            renderCoachPanelIdle();
        }

        boolean bookCandidate = this.stillInOpeningTheory;
        PlayedMove humanPlayed = gameService.applyHumanMove(move);
        updateUiFromSession(true);
        refreshOpeningPanel();

        // Chấm điểm nước đi vừa thực hiện ngay tức thì chuẩn Chess.com
        evaluateHumanMoveLive(session, humanPlayed, bookCandidate);

        if (session.game().isOver()) {
            return;
        }

        if (session.devTwoPlayer()) {
            if (coachRequestGate.shouldAutoTriggerOnTurn(true, false, false)) {
                requestCoachHint(false);
            }
        } else {
            if (coachRequestGate.isContinuousMode()) {
                showCoachStatusAboveAdvice(
                        "Bạn vừa đi " + humanPlayed.san() + " — đang đợi đối thủ đi xong để giải thích & phân tích nước tiếp theo...",
                        true
                );
            }
            triggerBotTurn();
        }
    }

    private void triggerBotTurn() {
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || session.devTwoPlayer() || session.game().isOver()) {
            return;
        }
        stopPvPlayback(false);
        botThinking = true;
        // Chỉ khóa tương tác và bật biểu tượng suy nghĩ, KHÔNG gọi lại setPositionState để giữ trọn hoạt ảnh lướt vừa đi của người chơi
        boardView.setInteractive(false, session.playerColor());
        thinkingSpinner.setVisible(true);
        turnStatusLbl.setText(session.botLevel().name() + " đang tính nước...");
        updateActionAvailability(session);

        gameService.computeAndApplyBotMoveAsync().whenComplete((played, error) -> Platform.runLater(() -> {
            if (gameService.getCurrentSession() != session) {
                return;
            }
            stopPvPlayback(false);
            botThinking = false;
            if (error != null || (played == null && !session.game().isOver())) {
                Throwable cause = (error != null && error.getCause() != null) ? error.getCause() : error;
                String detail = cause != null ? cause.getMessage() : "Engine không trả về nước đi";
                thinkingSpinner.setVisible(false);
                boardView.setInteractive(false, session.playerColor());
                updateActionAvailability(session);
                turnStatusLbl.setText("Lỗi Engine đối thủ: " + detail + " — hãy mở Options kiểm tra hoặc bấm Lùi 1 bước.");
                return;
            }
            updateUiFromSession(played != null);
            refreshOpeningPanel();
            if (played != null) {
                // Ghi nhận sơ bộ nước đối thủ để phát hiện nhãn Miss nếu Bot vừa đi lỗi ở lượt sau
                gameService.getLiveMoveEvaluator()
                        .evaluateMoveAsync(played, stillInOpeningTheory, null)
                        .whenComplete((vOpt, ex) -> Platform.runLater(() -> {
                            if (vOpt != null && vOpt.isPresent() && gameService.getCurrentSession() == session) {
                                lastOpponentMoveClass = vOpt.get().classification();
                            }
                        }));
            }
            boolean humanTurnNow = session.devTwoPlayer() || session.game().getSideToMove() == session.playerColor();
            if (coachRequestGate.shouldAutoTriggerOnTurn(humanTurnNow, botThinking, session.game().isOver())) {
                requestCoachHint(false);
            }
            if (onStatusRefresh != null) {
                onStatusRefresh.run();
            }
        }));
    }

    public void requestUndoStep() {
        if (sandboxActive) {
            handleSandboxStepBack();
            return;
        }
        stopPvPlayback(false);
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || botThinking || !gameService.canUndoCurrentMatch()) {
            return;
        }
        coachRequestGate.onTurnAdvanced();
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        hideLiveVerdictStrip();
        this.lastOpponentMoveClass = null;

        List<PlayedMove> undone = gameService.undoLastTurn();
        if (undone.isEmpty()) {
            return;
        }

        if (!session.game().isOver() && coachWasActiveBeforeGameOver) {
            this.coachWasActiveBeforeGameOver = false;
            coachRequestGate.enableContinuousMode();
            syncCoachToggleButtonVisuals();
        }

        if (!coachRequestGate.isContinuousMode()) {
            this.activeAdvice = null;
            renderCoachPanelIdle();
        }

        // Dựng danh sách đoạn lướt ngược chiều (ưu tiên quân của người chơi làm đoạn chính, quân của Bot đi lùi song song)
        List<TactileMotion.GlideSegment> reverseGlides = new ArrayList<>(2);
        for (int i = undone.size() - 1; i >= 0; i--) {
            PlayedMove pm = undone.get(i);
            reverseGlides.add(new TactileMotion.GlideSegment(pm.move().to(), pm.move().from()));
        }

        updateUiFromSessionInternal(false, reverseGlides);
        refreshOpeningPanel();

        boolean humanTurnNow = session.devTwoPlayer() || session.game().getSideToMove() == session.playerColor();
        if (coachRequestGate.shouldAutoTriggerOnTurn(humanTurnNow, botThinking, session.game().isOver())) {
            requestCoachHint(false);
        }
        if (onStatusRefresh != null) {
            onStatusRefresh.run();
        }
    }

    public void requestRedoStep() {
        if (sandboxActive) {
            handleSandboxStepForward();
            return;
        }
        stopPvPlayback(false);
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || botThinking || !gameService.canRedoCurrentMatch()) {
            return;
        }
        coachRequestGate.onTurnAdvanced();
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        hideLiveVerdictStrip();
        this.lastOpponentMoveClass = null;

        List<PlayedMove> redone = gameService.redoLastTurn();
        if (redone.isEmpty()) {
            return;
        }

        if (!coachRequestGate.isContinuousMode()) {
            this.activeAdvice = null;
            renderCoachPanelIdle();
        }

        // Lướt tiến mượt cho các quân vừa khôi phục (tránh trùng ô đích khi Bot ăn lại đúng ô người chơi vừa đi)
        List<TactileMotion.GlideSegment> forwardGlides = new ArrayList<>(2);
        PlayedMove lastRedone = redone.getLast();
        forwardGlides.add(new TactileMotion.GlideSegment(lastRedone.move().from(), lastRedone.move().to()));
        if (redone.size() >= 2) {
            PlayedMove firstRedone = redone.getFirst();
            if (!firstRedone.move().to().equals(lastRedone.move().to())) {
                forwardGlides.add(new TactileMotion.GlideSegment(firstRedone.move().from(), firstRedone.move().to()));
            }
        }

        updateUiFromSessionInternal(false, forwardGlides);
        refreshOpeningPanel();

        boolean humanTurnNow = session.devTwoPlayer() || session.game().getSideToMove() == session.playerColor();
        if (!session.game().isOver()
                && coachRequestGate.shouldAutoTriggerOnTurn(humanTurnNow, botThinking, false)) {
            requestCoachHint(false);
        }
        if (onStatusRefresh != null) {
            onStatusRefresh.run();
        }
    }

    private void handleOfferDraw() {
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || botThinking || sandboxActive || session.game().isOver()) {
            return;
        }
        stopPvPlayback(false);
        offerDrawBtn.setDisable(true);
        turnStatusLbl.setText("Đang gửi lời đề nghị hòa cho Bot...");
        gameService.offerDrawToBotAsync().whenComplete((accepted, err) -> Platform.runLater(() -> {
            if (Boolean.TRUE.equals(accepted)) {
                disableContinuousCoach();
                updateUiFromSession(false);
            } else {
                int moveNum = (session.game().getMoves().size() / 2) + 1;
                String reason = moveNum <= 30
                        ? "Bot từ chối hòa (chỉ xét hòa từ sau nước 30)."
                        : "Bot từ chối hòa (thế cờ hiện chưa cân bằng trong ±0.5 tốt).";
                turnStatusLbl.setText(reason);
                offerDrawBtn.setDisable(false);
            }
        }));
    }

    private void handleResign() {
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || botThinking || sandboxActive || session.game().isOver()) {
            return;
        }
        stopPvPlayback(false);
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Xin thua");
        confirm.setHeaderText("Bạn muốn xin thua ván này?");
        confirm.setContentText("Kết quả ván sẽ được ghi nhận là thua do Xin thua (RESIGN).");
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            disableContinuousCoach();
            gameService.resignCurrentMatch();
            updateUiFromSession(false);
        }
    }

    private void updateActionAvailability(GameService.MatchSession session) {
        if (session == null) {
            askCoachBtn.setDisable(true);
            sandboxToggleBtn.setDisable(true);
            undoBtn.setDisable(true);
            redoBtn.setDisable(true);
            resignBtn.setDisable(true);
            offerDrawBtn.setDisable(true);
            return;
        }
        Game game = session.game();
        // Trong chế độ Thử biến tạm khóa nút Gia sư AI để tránh xung đột hiển thị; nút Thử biến luôn bấm được để bật/tắt (trừ lúc Bot đang nghĩ)
        askCoachBtn.setDisable(game.isOver() || sandboxActive);
        sandboxToggleBtn.setDisable(botThinking);
        undoBtn.setDisable(botThinking || sandboxActive || !gameService.canUndoCurrentMatch());
        redoBtn.setDisable(botThinking || sandboxActive || !gameService.canRedoCurrentMatch());
        resignBtn.setDisable(botThinking || sandboxActive || game.isOver());
        offerDrawBtn.setDisable(botThinking || sandboxActive || game.isOver());
    }

    private void updateUiFromSession(boolean animateGlide) {
        updateUiFromSessionInternal(animateGlide, null);
    }

    private void updateUiFromSessionInternal(
            boolean animateGlide,
            List<TactileMotion.GlideSegment> reverseGlides
    ) {
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null) {
            return;
        }
        Game game = session.game();
        PlayedMove last = game.getLastMove();
        Square lastFrom = last != null ? last.move().from() : null;
        Square lastTo = last != null ? last.move().to() : null;

        boolean canInteract = !botThinking && !game.isOver();
        Color allowedColor = session.devTwoPlayer() ? null : session.playerColor();
        boardView.setInteractive(canInteract, allowedColor);
        if (reverseGlides != null && !reverseGlides.isEmpty()) {
            boardView.setPositionStateWithReverseGlides(game.getPosition(), lastFrom, lastTo, reverseGlides);
        } else {
            boardView.setPositionState(game.getPosition(), lastFrom, lastTo, animateGlide);
        }

        thinkingSpinner.setVisible(botThinking);
        updateActionAvailability(session);

        rebuildMoveTable(game.getMoves());
        refreshPlayerStrips();

        if (game.isOver()) {
            if (coachRequestGate.isContinuousMode()) {
                this.coachWasActiveBeforeGameOver = true;
                coachRequestGate.disableContinuousMode();
                syncCoachToggleButtonVisuals();
                if (activeAdvice != null) {
                    renderCoachAdviceCard(activeAdvice);
                }
            }
            boardView.clearCoachOverlay();
            String outcomeCode = session.devTwoPlayer()
                    ? ""
                    : game.getResult().toPlayerOutcome(session.playerColor(), game.getTermination());
            String outcomeHeadline = session.devTwoPlayer()
                    ? game.getResult().getDescription()
                    : switch (outcomeCode) {
                        case "WIN" -> "Chiến thắng";
                        case "LOSS" -> "Thất bại";
                        case "DRAW" -> "Hòa cờ";
                        default -> game.getResult().getDescription();
                    };
            String termDesc = game.getTermination() != null ? game.getTermination().getDescription() : "";
            MatchSeriesTracker.SeriesStanding standing = seriesTracker.getStanding(game);
            turnStatusLbl.setText(outcomeHeadline + " — " + termDesc);

            gameOverTitleLbl.setText(outcomeHeadline + " (" + game.getResult().getPgnToken() + ")");
            gameOverDetailLbl.setText(termDesc
                    + "  ·  " + game.getMoves().size() + " ply"
                    + "  ·  Tỉ số loạt đấu: " + standing.formattedScoreLine());

            Color nextSide = seriesTracker.peekNextRematchColor();
            rematchBtn.setText("Đấu tiếp Ván " + (standing.gameNumber() + 1)
                    + " (Đổi sang " + nextSide.getVietnameseName() + ")");

            replayMovesBtn.setDisable(game.getMoves().isEmpty());
            replayMovesBtn.setText("Phân tích & Xem lại ván vừa rồi (" + ((game.getMoves().size() + 1) / 2) + " nước)");
            gameOverCard.setVisible(true);
            gameOverCard.setManaged(true);
        } else {
            gameOverCard.setVisible(false);
            gameOverCard.setManaged(false);
            if (botThinking) {
                turnStatusLbl.setText(session.botLevel().name() + " đang tính nước...");
            } else if (session.devTwoPlayer()) {
                turnStatusLbl.setText("Lượt đi: " + game.getSideToMove().getVietnameseName() + " (Dev 2P)");
            } else {
                turnStatusLbl.setText("Đến lượt bạn (" + session.playerColor().getVietnameseName() + ")");
            }
        }
    }

    private void rebuildMoveTable(List<PlayedMove> moves) {
        List<MovePairRow> rows = new ArrayList<>();
        for (int i = 0; i < moves.size(); i += 2) {
            int num = (i / 2) + 1;
            String wSan = moves.get(i).san();
            String bSan = (i + 1 < moves.size()) ? moves.get(i + 1).san() : "";
            rows.add(new MovePairRow(num, wSan, bSan));
        }
        moveRows.setAll(rows);
        if (!rows.isEmpty()) {
            moveTable.scrollTo(rows.size() - 1);
        }
    }

    private void refreshPlayerStrips() {
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null) {
            return;
        }
        Color bottomSide = boardView.isFlipped() ? Color.BLACK : Color.WHITE;
        Color topSide = bottomSide.opposite();

        topAvatarView.setImage(spriteSet.getImage(topSide, PieceType.KING));
        bottomAvatarView.setImage(spriteSet.getImage(bottomSide, PieceType.KING));
        topPlayerNameLbl.setText(formatSideDisplayName(session, topSide));
        bottomPlayerNameLbl.setText(formatSideDisplayName(session, bottomSide));

        MatchSeriesTracker.SeriesStanding standing = seriesTracker.getStanding(session.game());
        seriesScoreChip.setText("Ván " + standing.gameNumber() + " · Tỉ số: " + standing.formattedScoreLine());

        double topPts = seriesTracker.pointsForBoardSide(topSide, session.game());
        double bottomPts = seriesTracker.pointsForBoardSide(bottomSide, session.game());
        topScoreBadgeLbl.setText(MatchSeriesTracker.formatPoints(topPts));
        bottomScoreBadgeLbl.setText(MatchSeriesTracker.formatPoints(bottomPts));
        syncScoreBadgeStyle(topScoreBadgeLbl, topPts > bottomPts);
        syncScoreBadgeStyle(bottomScoreBadgeLbl, bottomPts > topPts);

        List<Piece> whiteCaptured = new ArrayList<>();
        List<Piece> blackCaptured = new ArrayList<>();
        int whiteMat = 0;
        int blackMat = 0;

        for (int sq = 0; sq < 64; sq++) {
            Piece p = session.game().getPosition().getPiece(sq);
            if (p != null) {
                if (p.getColor() == Color.WHITE) whiteMat += p.getType().getMaterialValue();
                else blackMat += p.getType().getMaterialValue();
            }
        }
        for (PlayedMove pm : session.game().getMoves()) {
            if (pm.capturedPiece() != null) {
                if (pm.side() == Color.WHITE) whiteCaptured.add(pm.capturedPiece());
                else blackCaptured.add(pm.capturedPiece());
            }
        }
        Comparator<Piece> byValDesc = Comparator.comparingInt((Piece p) -> p.getType().getMaterialValue()).reversed();
        whiteCaptured.sort(byValDesc);
        blackCaptured.sort(byValDesc);

        populateCapturedBox(topCapturedBox, topSide == Color.WHITE ? whiteCaptured : blackCaptured);
        populateCapturedBox(bottomCapturedBox, bottomSide == Color.WHITE ? whiteCaptured : blackCaptured);

        int diffForWhite = whiteMat - blackMat;
        int topAdv = topSide == Color.WHITE ? diffForWhite : -diffForWhite;
        int botAdv = -topAdv;
        topMaterialLbl.setText(topAdv > 0 ? "+" + topAdv : "");
        bottomMaterialLbl.setText(botAdv > 0 ? "+" + botAdv : "");
    }

    private String formatSideDisplayName(GameService.MatchSession session, Color side) {
        if (session.devTwoPlayer()) {
            boolean isPlayerOne = side == seriesTracker.getCurrentPlayerColor();
            return (isPlayerOne ? "Người chơi 1" : "Người chơi 2") + " (" + side.getVietnameseName() + ")";
        }
        return side == Color.WHITE ? session.whiteDisplayName() : session.blackDisplayName();
    }

    private static void syncScoreBadgeStyle(Label lbl, boolean isLeading) {
        lbl.getStyleClass().removeAll("strip-score-badge", "strip-score-badge-lead");
        lbl.getStyleClass().add(isLeading ? "strip-score-badge-lead" : "strip-score-badge");
    }

    private void populateCapturedBox(HBox box, List<Piece> captured) {
        box.getChildren().clear();
        for (Piece p : captured) {
            ImageView iv = new ImageView(spriteSet.getImage(p));
            iv.setFitWidth(16);
            iv.setFitHeight(16);
            iv.setPreserveRatio(true);
            iv.setSmooth(false);
            box.getChildren().add(iv);
        }
    }

    // ---- Chế độ Thử biến / Giả định (What-If Sandbox Mode — 100% Stockfish 19) ----

    private void buildSandboxPanel() {
        Label bannerTitle = new Label("CHẾ ĐỘ THỬ BIẾN · STOCKFISH 19");
        bannerTitle.setStyle("-fx-text-fill: #8ec5eb; -fx-font-weight: bold; -fx-font-size: 11.5px;");

        sandboxAnchorLbl.getStyleClass().add("coach-headline");
        sandboxAnchorLbl.setWrapText(true);

        Label bannerHint = new Label("Tự do kéo cả quân Trắng & Đen để kiểm chứng — không ảnh hưởng ván đấu thật.");
        bannerHint.getStyleClass().add("muted-text");
        bannerHint.setWrapText(true);

        VBox bannerBox = new VBox(3, bannerTitle, sandboxAnchorLbl, bannerHint);
        bannerBox.getStyleClass().add("sandbox-banner");

        sandboxBackBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxBackBtn.setGraphic(GameIcons.of(GameIcons.Name.CHEVRON_LEFT, 13, "#c8c0b2"));
        sandboxBackBtn.setGraphicTextGap(4);
        sandboxBackBtn.setMinWidth(Region.USE_PREF_SIZE);
        sandboxBackBtn.setTooltip(new Tooltip("Lùi lại 1 nước thử (Ctrl + Z)"));
        TactileMotion.installButtonPhysics(sandboxBackBtn, settings);
        sandboxBackBtn.setOnAction(e -> handleSandboxStepBack());

        sandboxForwardBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxForwardBtn.setGraphic(GameIcons.of(GameIcons.Name.CHEVRON_RIGHT, 13, "#c8c0b2"));
        sandboxForwardBtn.setGraphicTextGap(4);
        sandboxForwardBtn.setMinWidth(Region.USE_PREF_SIZE);
        sandboxForwardBtn.setTooltip(new Tooltip("Tiến tới nước thử tiếp theo"));
        TactileMotion.installButtonPhysics(sandboxForwardBtn, settings);
        sandboxForwardBtn.setOnAction(e -> handleSandboxStepForward());

        sandboxResetBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxResetBtn.setGraphic(GameIcons.of(GameIcons.Name.SKIP_BACK, 13, "#c8c0b2"));
        sandboxResetBtn.setGraphicTextGap(4);
        sandboxResetBtn.setMinWidth(Region.USE_PREF_SIZE);
        sandboxResetBtn.setTooltip(new Tooltip("Đưa bàn cờ về mốc bắt đầu thử biến"));
        TactileMotion.installButtonPhysics(sandboxResetBtn, settings);
        sandboxResetBtn.setOnAction(e -> handleSandboxResetToAnchor());

        sandboxBeforeBotBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxBeforeBotBtn.setGraphic(GameIcons.of(GameIcons.Name.UNDO, 13, "#8ec5eb"));
        sandboxBeforeBotBtn.setGraphicTextGap(4);
        sandboxBeforeBotBtn.setMinWidth(Region.USE_PREF_SIZE);
        sandboxBeforeBotBtn.setTooltip(new Tooltip("Lùi mốc về ngay trước nước Bot vừa đi để tự tay cầm quân Bot kiểm chứng"));
        TactileMotion.installButtonPhysics(sandboxBeforeBotBtn, settings);
        sandboxBeforeBotBtn.setOnAction(e -> toggleSandboxBotAnchor());

        HBox navRow = new HBox(6, sandboxBackBtn, sandboxForwardBtn, sandboxResetBtn, sandboxBeforeBotBtn);
        navRow.setAlignment(Pos.CENTER_LEFT);

        sandboxBranchLbl.getStyleClass().add("sandbox-branch-strip");
        sandboxBranchLbl.setWrapText(true);
        sandboxBranchLbl.setMaxWidth(Double.MAX_VALUE);

        sandboxEvalPill.getStyleClass().add("sandbox-eval-pill");
        sandboxBalanceBar.getStyleClass().add("sandbox-balance-bar");
        sandboxBalanceBar.setPrefHeight(10);
        sandboxBalanceBar.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(sandboxBalanceBar, Priority.ALWAYS);

        sandboxThinkingSpinner.setPrefSize(15, 15);
        sandboxThinkingSpinner.setMinSize(15, 15);
        sandboxThinkingSpinner.setMaxSize(15, 15);
        sandboxThinkingSpinner.setVisible(false);

        sandboxStopPlaybackBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxStopPlaybackBtn.setGraphic(GameIcons.of(GameIcons.Name.STOP, 11, "#fca5a5"));
        sandboxStopPlaybackBtn.setGraphicTextGap(4);
        sandboxStopPlaybackBtn.setVisible(false);
        sandboxStopPlaybackBtn.setManaged(false);
        sandboxStopPlaybackBtn.setOnAction(e -> stopPvPlayback(true));

        HBox evalRow = new HBox(8, sandboxEvalPill, sandboxBalanceBar, sandboxThinkingSpinner, sandboxStopPlaybackBtn);
        evalRow.setAlignment(Pos.CENTER_LEFT);

        sandboxVerdictTitleLbl.getStyleClass().add("coach-headline");
        sandboxVerdictTitleLbl.setWrapText(true);

        sandboxSummaryLbl.getStyleClass().add("coach-body");
        sandboxSummaryLbl.setWrapText(true);

        sandboxDetailLbl.getStyleClass().add("muted-text");
        sandboxDetailLbl.setWrapText(true);

        VBox verdictCard = new VBox(5, evalRow, sandboxVerdictTitleLbl, sandboxSummaryLbl, sandboxDetailLbl);
        verdictCard.getStyleClass().add("coach-card-section");

        Label pvHeading = new Label("Top 3 biến Stockfish 19 (bấm Xem để chạy thử hoặc Đi thử)");
        pvHeading.setStyle("-fx-text-fill: #8ec5eb; -fx-font-weight: bold; -fx-font-size: 11.5px;");

        sandboxPvListBox.setPadding(new Insets(2, 4, 2, 0));
        ScrollPane pvScroll = new ScrollPane(sandboxPvListBox);
        pvScroll.setFitToWidth(true);
        VBox.setVgrow(pvScroll, Priority.ALWAYS);

        Button sandboxFlipBtn = new Button("Xoay bàn");
        sandboxFlipBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        sandboxFlipBtn.setGraphic(GameIcons.of(GameIcons.Name.FLIP, 13, "#c8c0b2"));
        sandboxFlipBtn.setGraphicTextGap(5);
        sandboxFlipBtn.setMinWidth(Region.USE_PREF_SIZE);
        TactileMotion.installButtonPhysics(sandboxFlipBtn, settings);
        sandboxFlipBtn.setOnAction(e -> {
            boardView.toggleFlipped();
            refreshPlayerStrips();
        });

        Button sandboxExitBtn = new Button("Quay lại ván đấu thật");
        sandboxExitBtn.getStyleClass().add("btn-primary");
        sandboxExitBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 14, "#f3efe6"));
        sandboxExitBtn.setGraphicTextGap(6);
        sandboxExitBtn.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(sandboxExitBtn, Priority.ALWAYS);
        TactileMotion.installButtonPhysics(sandboxExitBtn, settings);
        sandboxExitBtn.setOnAction(e -> exitSandboxMode());

        HBox bottomRow = new HBox(8, sandboxFlipBtn, sandboxExitBtn);
        bottomRow.setAlignment(Pos.CENTER);

        sandboxPanel.getChildren().addAll(bannerBox, navRow, sandboxBranchLbl, verdictCard, pvHeading, pvScroll, bottomRow);
        VBox.setVgrow(sandboxPanel, Priority.ALWAYS);
        sandboxPanel.setVisible(false);
        sandboxPanel.setManaged(false);
    }

    private void toggleSandboxMode() {
        if (sandboxActive) {
            exitSandboxMode();
        } else {
            enterSandboxMode(false);
        }
    }

    private void toggleSandboxBotAnchor() {
        if (!sandboxActive) {
            enterSandboxMode(true);
            return;
        }
        enterSandboxMode(!sandboxAnchoredBeforeBotMove);
    }

    private PlayedMove findLastBotOrOpponentMove(GameService.MatchSession session) {
        if (session == null) {
            return null;
        }
        List<PlayedMove> moves = session.game().getMoves();
        if (moves.isEmpty()) {
            return null;
        }
        if (session.devTwoPlayer()) {
            return moves.getLast();
        }
        for (int i = moves.size() - 1; i >= 0; i--) {
            PlayedMove pm = moves.get(i);
            if (pm.side() != session.playerColor()) {
                return pm;
            }
        }
        return null;
    }

    private void enterSandboxMode(boolean beforeLastBotMove) {
        GameService.MatchSession session = gameService.getCurrentSession();
        if (session == null || botThinking) {
            return;
        }
        stopPvPlayback(false);

        PlayedMove botMove = findLastBotOrOpponentMove(session);
        boolean useBeforeBot = beforeLastBotMove && botMove != null;

        Position anchorPos;
        String anchorLabel;
        Square anchorFrom = null;
        Square anchorTo = null;
        if (useBeforeBot) {
            anchorPos = Fen.parse(botMove.fenBefore());
            anchorLabel = "Mốc: Trước nước " + botMove.side().getVietnameseName()
                    + " vừa đi (" + botMove.san() + ") — kéo thử quân của đối thủ!";
        } else {
            anchorPos = session.game().getPosition().copy();
            PlayedMove last = session.game().getLastMove();
            if (last != null) {
                anchorFrom = last.move().from();
                anchorTo = last.move().to();
            }
            anchorLabel = "Mốc: Thế cờ hiện tại (nước " + ((session.game().getMoves().size() / 2) + 1) + ")";
        }

        this.sandboxActive = true;
        this.sandboxAnchoredBeforeBotMove = useBeforeBot;
        this.sandboxExplorer = new SandboxExplorer(anchorPos, anchorLabel);
        this.latestSandboxAnalysis = null;

        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        hideLiveVerdictStrip();

        framedBoard.getStyleClass().removeAll("board-frame", "board-frame-sandbox");
        framedBoard.getStyleClass().add("board-frame-sandbox");

        sandboxToggleBtn.getStyleClass().removeAll("btn-secondary", "btn-sandbox-active");
        sandboxToggleBtn.getStyleClass().add("btn-sandbox-active");
        sandboxToggleBtn.setText("Thoát Thử biến");
        sandboxToggleBtn.setGraphic(GameIcons.of(GameIcons.Name.STOP, 13, "#93cef8"));

        setRegularRightPanelVisible(false);
        sandboxPanel.setVisible(true);
        sandboxPanel.setManaged(true);

        boardView.setInteractive(true, null);
        boardView.setPositionState(anchorPos, anchorFrom, anchorTo, false);

        syncSandboxUiState(session);
        updateActionAvailability(session);
        requestSandboxAnalysis();
    }

    private void exitSandboxMode() {
        exitSandboxModeInternal(true);
    }

    private void exitSandboxModeInternal(boolean restoreLiveBoard) {
        stopPvPlayback(false);
        this.sandboxActive = false;
        this.sandboxAnchoredBeforeBotMove = false;
        this.sandboxExplorer = null;
        this.latestSandboxAnalysis = null;

        framedBoard.getStyleClass().removeAll("board-frame", "board-frame-sandbox");
        framedBoard.getStyleClass().add("board-frame");

        sandboxToggleBtn.getStyleClass().removeAll("btn-secondary", "btn-sandbox-active");
        sandboxToggleBtn.getStyleClass().add("btn-secondary");
        sandboxToggleBtn.setText("Thử biến");
        sandboxToggleBtn.setGraphic(GameIcons.of(GameIcons.Name.BRANCH, 14, "#8ec5eb"));

        sandboxPanel.setVisible(false);
        sandboxPanel.setManaged(false);
        setRegularRightPanelVisible(true);

        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();

        if (restoreLiveBoard) {
            updateUiFromSession(false);
            if (overlayVisible && activeAdvice != null) {
                GameService.MatchSession live = gameService.getCurrentSession();
                if (live != null && activeAdvice.isApplicableToFen(live.game().getPosition().toFen())) {
                    boardView.setCoachOverlay(CoachBoardOverlay.fromAdvice(activeAdvice));
                }
            }
        }
    }

    private void setRegularRightPanelVisible(boolean visible) {
        tabTrack.setVisible(visible);
        tabTrack.setManaged(visible);
        tabBodySlot.setVisible(visible);
        tabBodySlot.setManaged(visible);
        controlsRow.setVisible(visible);
        controlsRow.setManaged(visible);
    }

    private void handleSandboxMoveChosen(Move move) {
        if (!sandboxActive || sandboxExplorer == null) {
            return;
        }
        SandboxExplorer.SandboxStep step = sandboxExplorer.playMove(move);
        if (step == null) {
            return;
        }
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        gameService.getSoundEffects().playMoveSelf();
        boardView.setPositionState(sandboxExplorer.getCurrentPosition(), step.move().from(), step.move().to(), true);
        syncSandboxUiState(gameService.getCurrentSession());
        requestSandboxAnalysis();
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
        gameService.getSoundEffects().playMoveSelf();
        boardView.setPositionState(sandboxExplorer.getCurrentPosition(), step.move().from(), step.move().to(), true);
        syncSandboxUiState(gameService.getCurrentSession());
        requestSandboxAnalysis();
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
        syncSandboxUiState(gameService.getCurrentSession());
        requestSandboxAnalysis();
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
            gameService.getSoundEffects().playMoveSelf();
            boardView.setPositionState(
                    sandboxExplorer.getCurrentPosition(),
                    redone.move().from(),
                    redone.move().to(),
                    true
            );
        }
        syncSandboxUiState(gameService.getCurrentSession());
        requestSandboxAnalysis();
    }

    private void handleSandboxResetToAnchor() {
        if (!sandboxActive || sandboxExplorer == null) {
            return;
        }
        stopPvPlayback(false);
        sandboxExplorer.resetToAnchor();
        boardView.clearCoachOverlay();
        boardView.clearMoveClassificationBadge();
        boardView.setPositionState(sandboxExplorer.getCurrentPosition(), null, null, false);
        syncSandboxUiState(gameService.getCurrentSession());
        requestSandboxAnalysis();
    }

    private void syncSandboxUiState(GameService.MatchSession session) {
        if (sandboxExplorer == null) {
            return;
        }
        Position cur = sandboxExplorer.getCurrentPosition();
        turnStatusLbl.setText("Thử biến · Lượt " + cur.getSideToMove().getVietnameseName()
                + " (cầm tự do cả 2 bên)");
        sandboxAnchorLbl.setText(sandboxExplorer.getAnchorLabel());
        sandboxBranchLbl.setText(sandboxExplorer.formatBranchNotation());
        sandboxBackBtn.setDisable(!sandboxExplorer.canStepBack());
        sandboxForwardBtn.setDisable(!sandboxExplorer.canStepForward());
        sandboxResetBtn.setDisable(!sandboxExplorer.canStepBack());

        PlayedMove botMove = findLastBotOrOpponentMove(session);
        sandboxBeforeBotBtn.setDisable(botMove == null);
        if (sandboxAnchoredBeforeBotMove) {
            sandboxBeforeBotBtn.setText("Về hiện tại");
        } else {
            sandboxBeforeBotBtn.setText("Thử nước Bot");
        }
    }

    private void requestSandboxAnalysis() {
        if (!sandboxActive || sandboxExplorer == null) {
            return;
        }
        Position pos = sandboxExplorer.getCurrentPosition();
        SandboxExplorer.SandboxStep lastStep = sandboxExplorer.getLastPlayedStep();
        sandboxThinkingSpinner.setVisible(true);
        sandboxVerdictTitleLbl.setText("Stockfish 19 đang tính 3 biến mạnh nhất...");

        gameService.getSandboxAnalyzer()
                .analyzeAsync(pos, lastStep)
                .whenComplete((analysis, err) -> Platform.runLater(() -> {
                    if (!sandboxActive || sandboxExplorer == null) {
                        return;
                    }
                    if (err != null) {
                        sandboxThinkingSpinner.setVisible(false);
                        sandboxVerdictTitleLbl.setText("Không chạy được phân tích Stockfish");
                        Throwable cause = err.getCause() != null ? err.getCause() : err;
                        sandboxSummaryLbl.setText(cause != null ? cause.getMessage() : "Lỗi không xác định");
                        return;
                    }
                    if (analysis == null || analysis.requestId() != gameService.getSandboxAnalyzer().currentRequestId()) {
                        return;
                    }
                    renderSandboxAnalysis(analysis);
                }));
    }

    private void renderSandboxAnalysis(SandboxAnalyzer.SandboxAnalysis analysis) {
        this.latestSandboxAnalysis = analysis;
        sandboxThinkingSpinner.setVisible(false);
        sandboxEvalPill.setText(analysis.evalBadge());
        sandboxBalanceBar.setProgress(Math.clamp(analysis.whiteWinPct() / 100.0, 0.04, 0.96));

        sandboxVerdictTitleLbl.setText(analysis.verdictTitle());
        if (analysis.testedMoveClass() != null) {
            sandboxVerdictTitleLbl.setGraphic(ChessComClassificationIcons.createInlineBadge(analysis.testedMoveClass(), 18.0));
            sandboxVerdictTitleLbl.setGraphicTextGap(6);
        } else {
            sandboxVerdictTitleLbl.setGraphic(null);
        }
        sandboxSummaryLbl.setText(analysis.tacticalSummary());
        boolean hasDetail = analysis.detailNote() != null && !analysis.detailNote().isBlank();
        sandboxDetailLbl.setText(hasDetail ? analysis.detailNote() : "");
        sandboxDetailLbl.setVisible(hasDetail);
        sandboxDetailLbl.setManaged(hasDetail);

        // Hiển thị huy hiệu phân loại nước vừa đi thử nếu có
        SandboxExplorer.SandboxStep lastStep = sandboxExplorer != null ? sandboxExplorer.getLastPlayedStep() : null;
        if (!pvPlaybackRunning && analysis.testedMoveClass() != null && lastStep != null) {
            boardView.showMoveClassificationBadge(lastStep.move().to(), analysis.testedMoveClass());
        } else if (!pvPlaybackRunning) {
            boardView.clearMoveClassificationBadge();
        }

        // Vẽ mũi tên Stockfish top #1 (xanh lá) và #2 (xanh lam nét đứt) lên bàn cờ
        if (!pvPlaybackRunning) {
            CoachBoardOverlay overlay = buildSandboxOverlay(analysis.lines());
            if (overlay != null) {
                boardView.setCoachOverlay(overlay);
            } else {
                boardView.clearCoachOverlay();
            }
        }

        sandboxPvListBox.getChildren().clear();
        if (analysis.lines().isEmpty()) {
            Label empty = new Label("Không còn biến tiếp theo (thế cờ đã kết thúc hoặc thiếu Stockfish).");
            empty.getStyleClass().add("muted-text");
            empty.setWrapText(true);
            sandboxPvListBox.getChildren().add(empty);
            return;
        }

        for (SandboxAnalyzer.PvLine line : analysis.lines()) {
            sandboxPvListBox.getChildren().add(buildSandboxPvRow(line));
        }
    }

    private static CoachBoardOverlay buildSandboxOverlay(List<SandboxAnalyzer.PvLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return null;
        }
        SandboxAnalyzer.PvLine primary = lines.getFirst();
        SandboxAnalyzer.PvLine secondary = lines.size() > 1 ? lines.get(1) : null;
        return new CoachBoardOverlay(
                primary.firstFrom(),
                primary.firstTo(),
                secondary != null ? secondary.firstFrom() : null,
                secondary != null ? secondary.firstTo() : null,
                null,
                null,
                List.of(),
                List.of(),
                List.of()
        );
    }

    private VBox buildSandboxPvRow(SandboxAnalyzer.PvLine line) {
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
            if (sandboxExplorer != null) {
                startPvPlayback(sandboxExplorer.getCurrentPosition(), line.uciMoves());
            }
        });

        Button stepInBtn = new Button("Đi thử");
        stepInBtn.getStyleClass().addAll("btn-secondary", "btn-compact");
        stepInBtn.setGraphic(GameIcons.of(GameIcons.Name.CHEVRON_RIGHT, 11, "#8ec5eb"));
        stepInBtn.setGraphicTextGap(3);
        stepInBtn.setTooltip(new Tooltip("Áp dụng nước " + line.firstMoveSan() + " vào bàn cờ thử biến"));
        stepInBtn.setOnAction(e -> applySandboxUciMove(line.firstMoveUci()));

        HBox header = new HBox(6, rankLbl, evalLbl, spacer, playBtn, stepInBtn);
        header.setAlignment(Pos.CENTER_LEFT);

        Label lineLbl = new Label(line.formattedLine());
        lineLbl.getStyleClass().add("notation-mono");
        lineLbl.setStyle("-fx-text-fill: #e7e1d5; -fx-font-size: 12px;");
        lineLbl.setWrapText(true);

        VBox row = new VBox(5, header, lineLbl);
        row.getStyleClass().add("sandbox-pv-row");
        return row;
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

        // Lưu trạng thái bàn cờ hiện tại để trả về nguyên vẹn khi kết thúc hoặc bấm Dừng
        this.pvOriginPos = originPosition.copy();
        if (sandboxActive && sandboxExplorer != null) {
            SandboxExplorer.SandboxStep lastStep = sandboxExplorer.getLastPlayedStep();
            this.pvOriginLastFrom = lastStep != null ? lastStep.move().from() : null;
            this.pvOriginLastTo = lastStep != null ? lastStep.move().to() : null;
            this.pvOriginInteractive = true;
            this.pvOriginAllowedColor = null;
            this.pvOriginOverlay = latestSandboxAnalysis != null
                    ? buildSandboxOverlay(latestSandboxAnalysis.lines())
                    : null;
        } else {
            GameService.MatchSession live = gameService.getCurrentSession();
            PlayedMove last = live != null ? live.game().getLastMove() : null;
            this.pvOriginLastFrom = last != null ? last.move().from() : null;
            this.pvOriginLastTo = last != null ? last.move().to() : null;
            this.pvOriginInteractive = live != null && !botThinking && !live.game().isOver();
            this.pvOriginAllowedColor = (live != null && !live.devTwoPlayer()) ? live.playerColor() : null;
            this.pvOriginOverlay = (overlayVisible && activeAdvice != null)
                    ? CoachBoardOverlay.fromAdvice(activeAdvice)
                    : null;
        }

        this.pvPlaybackRunning = true;
        syncPlaybackControlsVisuals();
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
                gameService.getSoundEffects().playMoveSelf();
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
        syncPlaybackControlsVisuals();

        if (restoreOriginBoard && pvOriginPos != null) {
            boardView.setInteractive(pvOriginInteractive, pvOriginAllowedColor);
            boardView.setPositionState(pvOriginPos, pvOriginLastFrom, pvOriginLastTo, false);
            if (pvOriginOverlay != null) {
                boardView.setCoachOverlay(pvOriginOverlay);
            }
        }
        this.pvOriginPos = null;
        this.pvOriginOverlay = null;
    }

    private void syncPlaybackControlsVisuals() {
        sandboxStopPlaybackBtn.setVisible(pvPlaybackRunning);
        sandboxStopPlaybackBtn.setManaged(pvPlaybackRunning);
        if (!sandboxActive && activeAdvice != null && !coachRequestGate.isLoading()) {
            renderCoachAdviceCard(activeAdvice);
        }
    }
}
