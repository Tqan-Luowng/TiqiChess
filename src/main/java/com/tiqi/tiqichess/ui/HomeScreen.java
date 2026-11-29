package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.core.Color;
import com.tiqi.tiqichess.core.PieceType;
import com.tiqi.tiqichess.engine.AdvancedBotProfile;
import com.tiqi.tiqichess.engine.BotLevel;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Sảnh chính (Home Screen) áp dụng chuẩn {@code ui-ux-pro-max} + {@code design-taste-frontend} + {@code motion-design}:
 * <ul>
 *   <li>Chọn chế độ Bot trực tiếp qua 6 thẻ đối thủ có avatar pixel-art, Elo và thanh bậc sức mạnh hình học (không emoji).</li>
 *   <li>Biên đạo xuất hiện theo sóng stagger dưới 380ms cùng phản hồi xúc giác khi trỏ/bấm.</li>
 *   <li>Cột menu bên phải dùng vector {@link GameIcons} sắc nét gồm Review, Lịch sử, Thống kê, Options và Quit Game.</li>
 * </ul>
 */
public final class HomeScreen extends BorderPane {

    @FunctionalInterface
    public interface StartMatchHandler {
        void startMatch(BotLevel botLevel, Color playerColor, boolean devTwoPlayer);
    }

    private enum SidePick {
        WHITE("Cầm Trắng"),
        RANDOM("Ngẫu nhiên"),
        BLACK("Cầm Đen");

        final String label;

        SidePick(String label) {
            this.label = label;
        }
    }

    private enum BotGroup {
        CLASSIC,
        UPGRADED
    }

    private final GameService gameService;
    private final AppSettings settings;
    private final StartMatchHandler onStartMatch;
    private final Runnable onOpenReview;
    private final Runnable onOpenHistory;
    private final Runnable onOpenStats;
    private final Runnable onOpenOptions;
    private final Runnable onBackToSplash;
    private final Runnable onQuitGame;

    private final Button profileSwitchBtn = new Button();
    private final Button aiStatusChip = new Button();
    private final Label sfStatusChip = new Label();
    private final Label dbStatusChip = new Label();

    private BotGroup selectedBotGroup = BotGroup.CLASSIC;
    private final Button classicGroupBtn = new Button("Stockfish Cổ điển");
    private final Button upgradedGroupBtn = new Button("Bot Nâng cấp");
    private final Label chooseSubLbl = new Label();

    private final GridPane botCardsGrid = new GridPane();
    private final List<VBox> botCardNodes = new ArrayList<>();
    private final List<BotLevel> displayedLevels = new ArrayList<>();
    private BotLevel selectedLevel;

    private SidePick selectedSide = SidePick.WHITE;
    private final Button whiteSegBtn = new Button();
    private final Button randomSegBtn = new Button();
    private final Button blackSegBtn = new Button();
    private Button reviewMenuBtn;

    private final Button startMatchBtn = new Button("Bắt đầu trận đấu");
    private final Button dev2pBtn = new Button("Thử luật 2 người (Dev)");
    private final Label matchBriefLbl = new Label();

    private PieceSpriteSet spriteSet;

    public HomeScreen(
            GameService gameService,
            AppSettings settings,
            StartMatchHandler onStartMatch,
            Runnable onOpenReview,
            Runnable onOpenHistory,
            Runnable onOpenStats,
            Runnable onOpenOptions,
            Runnable onBackToSplash,
            Runnable onQuitGame
    ) {
        this.gameService = gameService;
        this.settings = settings;
        this.onStartMatch = onStartMatch;
        this.onOpenReview = onOpenReview;
        this.onOpenHistory = onOpenHistory;
        this.onOpenStats = onOpenStats;
        this.onOpenOptions = onOpenOptions;
        this.onBackToSplash = onBackToSplash;
        this.onQuitGame = onQuitGame;
        this.spriteSet = new PieceSpriteSet(settings.getSpriteSetId());

        buildUi();
        refreshAll(false);
    }

    private void buildUi() {
        // ---- 1. Thanh HUD trên cùng (tối giản, không emoji) ----
        ImageView brandLogo = new ImageView(new javafx.scene.image.Image(
                HomeScreen.class.getResource("/com/tiqi/tiqichess/icons/app-logo.png").toExternalForm()
        ));
        brandLogo.setFitWidth(28);
        brandLogo.setFitHeight(28);
        brandLogo.setPreserveRatio(true);
        brandLogo.setSmooth(true);

        HBox brandBox = new HBox(9, brandLogo, new Label("TiqiChess"));
        brandBox.setAlignment(Pos.CENTER_LEFT);
        brandBox.getChildren().get(1).getStyleClass().add("brand-mark-text");

        Button backSplashBtn = new Button("Màn hình chờ");
        backSplashBtn.getStyleClass().add("btn-secondary");
        backSplashBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 15, "#c8c0b2"));
        backSplashBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(backSplashBtn, settings);
        backSplashBtn.setOnAction(e -> {
            if (onBackToSplash != null) onBackToSplash.run();
        });

        profileSwitchBtn.getStyleClass().add("status-chip");
        profileSwitchBtn.setTooltip(new Tooltip("Bấm để đổi hoặc tạo hồ sơ người chơi trong Options"));
        profileSwitchBtn.setOnAction(e -> {
            if (onOpenOptions != null) onOpenOptions.run();
        });

        aiStatusChip.setTooltip(new Tooltip("Bấm để mở cấu hình Gia sư AI (Gemini API Key) trong Options"));
        aiStatusChip.setStyle("-fx-cursor: hand;");
        aiStatusChip.setOnAction(e -> {
            if (onOpenOptions != null) onOpenOptions.run();
        });

        Region topSpacer = new Region();
        HBox.setHgrow(topSpacer, Priority.ALWAYS);

        HBox topBar = new HBox(UiMetrics.GAP_MD, brandBox, backSplashBtn, topSpacer, profileSwitchBtn, aiStatusChip, sfStatusChip, dbStatusChip);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.getStyleClass().add("hud-bar");
        setTop(topBar);

        // ---- 2. Cột trái: Khu vực chọn cấp độ Bot (Cổ điển & Nâng cấp) & Xuất trận ----
        Label chooseHeading = new Label("Chọn đối thủ trong Đấu trường");
        chooseHeading.getStyleClass().add("section-heading");
        chooseSubLbl.getStyleClass().add("muted-text");

        classicGroupBtn.getStyleClass().add("segment-btn");
        classicGroupBtn.setOnAction(e -> {
            if (selectedBotGroup != BotGroup.CLASSIC) {
                selectedBotGroup = BotGroup.CLASSIC;
                updateBotGroupSegmentVisuals();
                rebuildBotCards(true);
                updateMatchBrief();
            }
        });
        upgradedGroupBtn.getStyleClass().add("segment-btn");
        upgradedGroupBtn.setOnAction(e -> {
            if (selectedBotGroup != BotGroup.UPGRADED) {
                selectedBotGroup = BotGroup.UPGRADED;
                updateBotGroupSegmentVisuals();
                rebuildBotCards(true);
                updateMatchBrief();
            }
        });
        HBox groupTrack = new HBox(4, classicGroupBtn, upgradedGroupBtn);
        groupTrack.getStyleClass().add("segment-track");
        groupTrack.setAlignment(Pos.CENTER_LEFT);

        Region headSpacer = new Region();
        HBox.setHgrow(headSpacer, Priority.ALWAYS);
        HBox headerRow = new HBox(UiMetrics.GAP_MD, chooseHeading, headSpacer, groupTrack);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        botCardsGrid.setHgap(UiMetrics.GAP_MD);
        botCardsGrid.setVgap(UiMetrics.GAP_MD);
        botCardsGrid.setPadding(new Insets(2, 6, 4, 2));
        for (int c = 0; c < 3; c++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(33.33);
            botCardsGrid.getColumnConstraints().add(cc);
        }

        // Bộ chọn màu quân dạng Segmented Control phẳng
        setupSegmentBtn(whiteSegBtn, SidePick.WHITE);
        setupSegmentBtn(randomSegBtn, SidePick.RANDOM);
        setupSegmentBtn(blackSegBtn, SidePick.BLACK);
        HBox sideSegmentTrack = new HBox(4, whiteSegBtn, randomSegBtn, blackSegBtn);
        sideSegmentTrack.getStyleClass().add("segment-track");
        sideSegmentTrack.setAlignment(Pos.CENTER_LEFT);

        Label sideLabel = new Label("Quân bạn cầm");
        sideLabel.getStyleClass().add("field-label");

        HBox sidePickerRow = new HBox(UiMetrics.GAP_MD, sideLabel, sideSegmentTrack);
        sidePickerRow.setAlignment(Pos.CENTER_LEFT);

        startMatchBtn.getStyleClass().add("btn-cta");
        startMatchBtn.setGraphic(GameIcons.of(GameIcons.Name.SWORDS, 17, "#12110f"));
        startMatchBtn.setGraphicTextGap(10);
        startMatchBtn.setPrefWidth(250);
        TactileMotion.installButtonPhysics(startMatchBtn, settings);
        startMatchBtn.setOnAction(e -> launchSelectedMatch(false));

        dev2pBtn.getStyleClass().add("btn-secondary");
        dev2pBtn.setGraphic(GameIcons.of(GameIcons.Name.USERS, 16, "#e7e1d5"));
        dev2pBtn.setGraphicTextGap(8);
        dev2pBtn.setPadding(new Insets(10, 14, 10, 14));
        TactileMotion.installButtonPhysics(dev2pBtn, settings);
        dev2pBtn.setOnAction(e -> launchSelectedMatch(true));

        matchBriefLbl.getStyleClass().add("muted-text");
        matchBriefLbl.setWrapText(true);

        ScrollPane cardsScroll = new ScrollPane(botCardsGrid);
        cardsScroll.setFitToWidth(true);
        VBox.setVgrow(cardsScroll, Priority.ALWAYS);

        HBox launchRow = new HBox(UiMetrics.GAP_MD, startMatchBtn, dev2pBtn);
        launchRow.setAlignment(Pos.CENTER_LEFT);

        VBox arenaPanel = new VBox(UiMetrics.GAP_MD,
                new VBox(5, headerRow, chooseSubLbl),
                cardsScroll,
                sidePickerRow,
                matchBriefLbl,
                launchRow
        );
        arenaPanel.getStyleClass().add("surface-panel");
        HBox.setHgrow(arenaPanel, Priority.ALWAYS);

        // ---- 3. Cột phải: Menu điều hướng & Quit Game (cùng chiều cao, không ragged row) ----
        Label menuHeading = new Label("Menu chính");
        menuHeading.getStyleClass().add("panel-heading");

        reviewMenuBtn = createMenuButton("Xem lại ván gần nhất", GameIcons.Name.SEARCH, onOpenReview);
        Button historyMenuBtn = createMenuButton("Lịch sử trận đấu", GameIcons.Name.HISTORY, onOpenHistory);
        Button statsMenuBtn = createMenuButton("Thống kê & Lối chơi", GameIcons.Name.CHART, onOpenStats);
        Button optionsMenuBtn = createMenuButton("Options", GameIcons.Name.SETTINGS, onOpenOptions);

        Region menuSpacer = new Region();
        VBox.setVgrow(menuSpacer, Priority.ALWAYS);

        VBox tipBox = new VBox(5);
        tipBox.getStyleClass().add("surface-inset");
        Label tipHead = new Label("Gia sư AI trong trận");
        tipHead.getStyleClass().add("panel-heading");
        Label tipBody = new Label("Gắn Gemini API Key trong Options để bật Gia sư AI liên tục: Stockfish tìm biến chuẩn, Gemini giảng giải nước đối thủ và vẽ lộ trình ngay trên bàn cờ.");
        tipBody.getStyleClass().add("muted-text");
        tipBody.setWrapText(true);
        tipBox.getChildren().addAll(tipHead, tipBody);

        Button quitBtn = new Button("Quit Game");
        quitBtn.getStyleClass().add("btn-danger");
        quitBtn.setGraphic(GameIcons.of(GameIcons.Name.POWER, 16, "#fca5a5"));
        quitBtn.setGraphicTextGap(10);
        quitBtn.setMaxWidth(Double.MAX_VALUE);
        TactileMotion.installButtonPhysics(quitBtn, settings);
        quitBtn.setOnAction(e -> {
            if (onQuitGame != null) onQuitGame.run();
        });

        VBox rightMenuPanel = new VBox(UiMetrics.GAP_MD,
                menuHeading,
                reviewMenuBtn,
                historyMenuBtn,
                statsMenuBtn,
                optionsMenuBtn,
                menuSpacer,
                tipBox,
                quitBtn
        );
        rightMenuPanel.getStyleClass().add("surface-panel");
        rightMenuPanel.setPrefWidth(292);
        rightMenuPanel.setMinWidth(275);

        HBox mainLayout = new HBox(UiMetrics.GAP_LG, arenaPanel, rightMenuPanel);
        mainLayout.setPadding(UiMetrics.PAD_PAGE);
        setCenter(mainLayout);
    }

    private Button createMenuButton(String text, GameIcons.Name icon, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add("btn-menu");
        b.setGraphic(GameIcons.of(icon, 17, "#a79e8f"));
        b.setGraphicTextGap(12);
        b.setMaxWidth(Double.MAX_VALUE);
        TactileMotion.installButtonPhysics(b, settings);
        b.setOnAction(e -> {
            if (action != null) action.run();
        });
        return b;
    }

    private void setupSegmentBtn(Button btn, SidePick pick) {
        btn.getStyleClass().add("segment-btn");
        btn.setOnAction(e -> {
            selectedSide = pick;
            updateSideSegmentVisuals();
            updateMatchBrief();
        });
    }

    public void refreshAll(boolean animateCards) {
        this.spriteSet = new PieceSpriteSet(settings.getSpriteSetId());

        profileSwitchBtn.setText(gameService.getActivePlayer().displayName());
        profileSwitchBtn.setGraphic(GameIcons.of(GameIcons.Name.USER, 14, "#d49b38"));
        profileSwitchBtn.setGraphicTextGap(6);

        boolean aiOk = settings.hasGeminiApiKey();
        aiStatusChip.setText(aiOk ? "Gia sư AI: Sẵn sàng" : "Gia sư AI: Chưa gắn Key");
        aiStatusChip.setGraphic(GameIcons.of(GameIcons.Name.SPARKLES, 14, aiOk ? "#8de4b5" : "#d49b38"));
        aiStatusChip.setGraphicTextGap(6);
        aiStatusChip.getStyleClass().setAll(aiOk ? "status-chip-ok" : "status-chip");

        boolean sfOk = gameService.isStockfishAvailable();
        boolean maiaOk = gameService.isMaiaAvailable();
        sfStatusChip.setText(sfOk
                ? (maiaOk ? "Stockfish 19 + Maia" : "Stockfish 19")
                : (maiaOk ? "Maia (Lc0)" : "RandomEngine"));
        sfStatusChip.setGraphic(GameIcons.of(GameIcons.Name.CPU, 14, (sfOk || maiaOk) ? "#8de4b5" : "#fca5a5"));
        sfStatusChip.setGraphicTextGap(6);
        sfStatusChip.getStyleClass().setAll((sfOk || maiaOk) ? "status-chip-ok" : "status-chip-warn");

        boolean dbOk = gameService.isDbAvailable();
        dbStatusChip.setText(dbOk ? "SQL Server" : "DB Offline");
        dbStatusChip.setGraphic(GameIcons.of(GameIcons.Name.DATABASE, 14, dbOk ? "#8de4b5" : "#fca5a5"));
        dbStatusChip.setGraphicTextGap(6);
        dbStatusChip.getStyleClass().setAll(dbOk ? "status-chip-ok" : "status-chip-warn");

        dev2pBtn.setVisible(settings.isDevTwoPlayerEnabled());
        dev2pBtn.setManaged(settings.isDevTwoPlayerEnabled());

        if (reviewMenuBtn != null) {
            GameService.MatchSession recent = gameService.getCurrentSession();
            boolean hasRecentMatch = recent != null && !recent.game().getMoves().isEmpty();
            reviewMenuBtn.setText(hasRecentMatch ? "Xem lại ván vừa đấu" : "Xem lại ván gần nhất");
            reviewMenuBtn.setGraphic(GameIcons.of(GameIcons.Name.SEARCH, 17, hasRecentMatch ? "#d49b38" : "#a79e8f"));
        }

        updateBotGroupSegmentVisuals();
        rebuildSideGraphics();
        rebuildBotCards(animateCards);
        updateSideSegmentVisuals();
        updateMatchBrief();
    }

    private void updateBotGroupSegmentVisuals() {
        setSegmentActive(classicGroupBtn, selectedBotGroup == BotGroup.CLASSIC);
        setSegmentActive(upgradedGroupBtn, selectedBotGroup == BotGroup.UPGRADED);
        chooseSubLbl.setText(selectedBotGroup == BotGroup.CLASSIC
                ? "6 cấp độ Stockfish 19 gốc theo Skill Level & UCI Elo — nhấp đúp thẻ để xuất trận ngay."
                : "6 cấp độ Bot Nâng cấp (MultiPV + Khai cuộc ECO + chống lỗi máy hỏng) và tùy chọn Maia Neural Lc0.");
    }

    private void rebuildSideGraphics() {
        whiteSegBtn.setText("Trắng");
        whiteSegBtn.setGraphic(makePieceIcon(Color.WHITE, PieceType.KING, 20));
        whiteSegBtn.setGraphicTextGap(7);

        randomSegBtn.setText("Ngẫu nhiên");
        randomSegBtn.setGraphic(GameIcons.of(GameIcons.Name.SHUFFLE, 15, "#c8c0b2"));
        randomSegBtn.setGraphicTextGap(7);

        blackSegBtn.setText("Đen");
        blackSegBtn.setGraphic(makePieceIcon(Color.BLACK, PieceType.KING, 20));
        blackSegBtn.setGraphicTextGap(7);
    }

    private void rebuildBotCards(boolean animateWave) {
        botCardsGrid.getChildren().clear();
        botCardNodes.clear();
        displayedLevels.clear();

        List<BotLevel> available = gameService.getAvailableBotLevels();
        List<BotLevel> toShow;
        if (gameService.isStockfishAvailable()) {
            toShow = selectedBotGroup == BotGroup.CLASSIC
                    ? available.stream().filter(BotLevel::isClassicStockfish).toList()
                    : available.stream().filter(l -> l.isUpgradedMultiPv() || l.isMaiaLevel()).toList();
        } else {
            toShow = available;
        }
        if (toShow.isEmpty()) {
            toShow = available;
        }
        displayedLevels.addAll(toShow);

        int prevSelectedId = selectedLevel != null ? selectedLevel.levelId() : -1;
        selectedLevel = displayedLevels.stream()
                .filter(l -> l.levelId() == prevSelectedId)
                .findFirst()
                .orElseGet(() -> displayedLevels.size() > 1 ? displayedLevels.get(1) : displayedLevels.getFirst());

        int standardIdx = 0;
        for (BotLevel lvl : displayedLevels) {
            boolean fullSpanMaia = lvl.isMaiaLevel() && displayedLevels.size() == 7;
            VBox card = buildBotCard(lvl, fullSpanMaia);
            botCardNodes.add(card);
            if (fullSpanMaia) {
                botCardsGrid.add(card, 0, 2, 3, 1);
            } else {
                botCardsGrid.add(card, standardIdx % 3, standardIdx / 3);
                standardIdx++;
            }
        }
        highlightSelectedBotCard();

        if (animateWave) {
            TactileMotion.playStaggeredWave(botCardNodes, settings);
        }
    }

    private VBox buildBotCard(BotLevel level, boolean fullSpanBanner) {
        boolean isMaia = level.isMaiaLevel();
        boolean maiaReady = isMaia && gameService.isMaiaAvailable();
        AdvancedBotProfile adv = level.advancedProfile();

        PieceType avatarType;
        if (isMaia) {
            avatarType = PieceType.QUEEN;
        } else if (adv != null) {
            avatarType = adv.iconPiece();
        } else {
            avatarType = switch (level.levelId()) {
                case 1 -> PieceType.PAWN;
                case 2 -> PieceType.KNIGHT;
                case 3 -> PieceType.BISHOP;
                case 4 -> PieceType.ROOK;
                case 5 -> PieceType.QUEEN;
                case 6 -> PieceType.KING;
                default -> PieceType.PAWN;
            };
        }
        ImageView avatar = makePieceIcon(isMaia ? Color.WHITE : Color.BLACK, avatarType, fullSpanBanner ? 40 : 36);

        Label nameLbl = new Label(level.name());
        nameLbl.getStyleClass().add("bot-card-name");

        String eloText = isMaia
                ? (maiaReady ? ("~" + level.approxElo() + " ELO · SẴN SÀNG") : "CHƯA GẮN LC0 (OPTIONS)")
                : ("~" + level.approxElo() + " ELO");
        Label eloBadge = new Label(eloText);
        eloBadge.getStyleClass().add("elo-tag");

        // Thanh bậc sức mạnh 6 nấc hình học
        HBox strengthMeter = new HBox(3);
        strengthMeter.setAlignment(Pos.CENTER_LEFT);
        int tierNum = isMaia
                ? Math.clamp(level.approxElo() / 420, 2, 5)
                : (level.isUpgradedMultiPv() ? Math.clamp(level.levelId() - 10, 1, 6) : Math.clamp(level.levelId(), 1, 6));
        String activeBarHex = isMaia ? "#c9b8fb" : (tierNum >= 5 ? "#d49b38" : "#2c9b68");
        for (int b = 1; b <= 6; b++) {
            Rectangle seg = new Rectangle(13, 3.5);
            seg.setArcWidth(2);
            seg.setArcHeight(2);
            seg.setFill(b <= tierNum
                    ? javafx.scene.paint.Color.web(activeBarHex)
                    : javafx.scene.paint.Color.web("#2f2a23"));
            strengthMeter.getChildren().add(seg);
        }

        String descText = isMaia
                ? "Mạng thần kinh Maia học từ hàng triệu ván cờ người thật (chạy qua Lc0 — cấu hình trong Options)."
                : (adv != null ? adv.description() : describeBotLevel(level.levelId()));
        Label descLbl = new Label(descText);
        descLbl.getStyleClass().add("bot-card-desc");
        descLbl.setWrapText(true);

        VBox card;
        if (fullSpanBanner) {
            HBox metaLine = new HBox(8, nameLbl, eloBadge, strengthMeter);
            metaLine.setAlignment(Pos.CENTER_LEFT);
            VBox bannerText = new VBox(4, metaLine, descLbl);
            HBox.setHgrow(bannerText, Priority.ALWAYS);
            HBox bannerRow = new HBox(14, avatar, bannerText);
            bannerRow.setAlignment(Pos.CENTER_LEFT);
            card = new VBox(bannerRow);
            card.getStyleClass().add("bot-card-maia");
            card.setMinHeight(74);
        } else {
            HBox badgeRow = new HBox(6, eloBadge, strengthMeter);
            badgeRow.setAlignment(Pos.CENTER_LEFT);
            VBox titleCol = new VBox(4, nameLbl, badgeRow);
            HBox topRow = new HBox(10, avatar, titleCol);
            topRow.setAlignment(Pos.CENTER_LEFT);
            card = new VBox(8, topRow, descLbl);
            card.getStyleClass().add("bot-card");
            card.setMinHeight(110);
        }

        card.setFocusTraversable(true);
        TactileMotion.installCardPhysics(card, settings);
        card.setOnMouseClicked(e -> {
            selectedLevel = level;
            highlightSelectedBotCard();
            updateMatchBrief();
            if (e.getClickCount() == 2) {
                launchSelectedMatch(false);
            }
        });
        card.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER || e.getCode() == javafx.scene.input.KeyCode.SPACE) {
                selectedLevel = level;
                highlightSelectedBotCard();
                updateMatchBrief();
                e.consume();
            }
        });
        return card;
    }

    private static String describeBotLevel(int levelId) {
        return switch (levelId) {
            case 1 -> "Skill Level 0 (depth 1) — đi nước ngắn, dễ mắc sai sót, phù hợp làm quen.";
            case 2 -> "Skill Level 3 (100ms) — biết phát triển cơ bản nhưng vẫn hở chiến thuật.";
            case 3 -> "UCI Elo 1400 (300ms) — chơi cân bằng, biết trừng phạt nước bỏ quân.";
            case 4 -> "UCI Elo 1800 (500ms) — phối hợp trung cuộc sắc nét, áp lực liên tục.";
            case 5 -> "UCI Elo 2200 (800ms) — trình độ kiện tướng, tính toán chặt chẽ.";
            case 6 -> "Stockfish 19 tối đa (1500ms) — sức mạnh cao nhất không giới hạn.";
            default -> "Chế độ ngẫu nhiên dự phòng khi máy chưa có Stockfish.";
        };
    }

    private void highlightSelectedBotCard() {
        for (int i = 0; i < botCardNodes.size(); i++) {
            VBox node = botCardNodes.get(i);
            BotLevel lvl = displayedLevels.get(i);
            node.getStyleClass().remove("bot-card-selected");
            if (selectedLevel != null && lvl.levelId() == selectedLevel.levelId()) {
                node.getStyleClass().add("bot-card-selected");
            }
        }
    }

    private void updateSideSegmentVisuals() {
        setSegmentActive(whiteSegBtn, selectedSide == SidePick.WHITE);
        setSegmentActive(randomSegBtn, selectedSide == SidePick.RANDOM);
        setSegmentActive(blackSegBtn, selectedSide == SidePick.BLACK);
    }

    private static void setSegmentActive(Button btn, boolean active) {
        btn.getStyleClass().remove("segment-btn-active");
        if (active) {
            btn.getStyleClass().add("segment-btn-active");
        }
    }

    private void updateMatchBrief() {
        if (selectedLevel == null) return;
        if (selectedLevel.isMaiaLevel() && !gameService.isMaiaAvailable()) {
            matchBriefLbl.setText("Maia (Lc0 Neural) cần gắn file lc0.exe và trọng số maia-*.pb.gz trong Options. Bấm nút bên dưới để mở nhanh Options.");
            startMatchBtn.setText("Mở Options gắn Maia");
        } else {
            String modeTag = selectedLevel.isUpgradedMultiPv()
                    ? "Bot Nâng cấp"
                    : (selectedLevel.isMaiaLevel() ? "Maia Neural" : "Stockfish Cổ điển");
            matchBriefLbl.setText("Đối thủ đã chọn: Bot " + selectedLevel.name()
                    + " (~" + selectedLevel.approxElo() + " Elo · " + modeTag + ")  ·  " + selectedSide.label);
            startMatchBtn.setText("Bắt đầu trận đấu");
        }
    }

    private void launchSelectedMatch(boolean devTwoPlayer) {
        if (!devTwoPlayer && selectedLevel != null && selectedLevel.isMaiaLevel() && !gameService.isMaiaAvailable()) {
            if (onOpenOptions != null) {
                onOpenOptions.run();
            }
            return;
        }
        Color chosenColor = switch (selectedSide) {
            case WHITE -> Color.WHITE;
            case BLACK -> Color.BLACK;
            case RANDOM -> new Random().nextBoolean() ? Color.WHITE : Color.BLACK;
        };
        if (onStartMatch != null) {
            onStartMatch.startMatch(selectedLevel, chosenColor, devTwoPlayer);
        }
    }

    private ImageView makePieceIcon(Color color, PieceType type, double size) {
        ImageView iv = new ImageView(spriteSet.getImage(color, type));
        iv.setFitWidth(size);
        iv.setFitHeight(size);
        iv.setPreserveRatio(true);
        iv.setSmooth(false);
        return iv;
    }
}
