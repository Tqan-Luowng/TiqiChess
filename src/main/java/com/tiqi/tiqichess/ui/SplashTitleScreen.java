package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.core.Game;
import com.tiqi.tiqichess.core.Piece;
import com.tiqi.tiqichess.core.PlayedMove;
import com.tiqi.tiqichess.core.Position;
import com.tiqi.tiqichess.core.Square;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.Duration;

/**
 * Màn hình chờ / Title Screen áp dụng trực tiếp {@code design-taste-frontend} & {@code frontend-design}:
 * <ul>
 *   <li>Bố cục 2 cột bất đối xứng: cột trái giữ tên game, tuyên ngôn ngắn gọn và hành động chính duy nhất
 *       (Amber Gold CTA) cùng Options & Quit Game; không dùng emoji, không gradient.</li>
 *   <li><strong>Yếu tố nhận diện (Signature Element):</strong> cột phải là bàn cờ sống thu nhỏ
 *       tự động diễn lại ván đấu kinh điển <em>The Opera Game (Paul Morphy, Paris 1858)</em> bằng bộ quân pixel-art thật.</li>
 * </ul>
 */
public final class SplashTitleScreen extends BorderPane {
    private static final double DEMO_TILE = 48.0;

    // Toàn bộ 17 nước kinh điển của ván Opera Game (Paul Morphy vs Công tước Brunswick, 1858)
    private static final String[] OPERA_GAME_SAN = {
            "e4", "e5", "Nf3", "d6", "d4", "Bg4", "dxe5", "Bxf3", "Qxf3", "dxe5",
            "Bc4", "Nf6", "Qb3", "Qe7", "Nc3", "c6", "Bg5", "b5", "Nxb5", "cxb5",
            "Bxb5+", "Nbd7", "O-O-O", "Rd8", "Rxd7", "Rxd7", "Rd1", "Qe6",
            "Bxd7+", "Nxd7", "Qb8+", "Nxb8", "Rd8#"
    };

    private final GameService gameService;
    private final AppSettings settings;
    private final Runnable onEnterHome;
    private final Runnable onOpenOptions;
    private final Runnable onQuitGame;

    private final ProgressBar bootBar = new ProgressBar(0);
    private final Label bootStatusLbl = new Label("Đang khởi tạo lõi cờ vua và Stockfish UCI...");
    private final Button playBtn = new Button("Bắt đầu chơi");
    private final Button optionsBtn = new Button("Options");
    private final Button quitBtn = new Button("Quit Game");
    private final HBox actionRow = new HBox(UiMetrics.GAP_MD);
    private final Label keyHintLbl = new Label("Nhấn Enter hoặc Space để vào sảnh chọn Bot");
    private final HBox readinessRow = new HBox(UiMetrics.GAP_SM);

    private final GridPane demoGrid = new GridPane();
    private final StackPane[] demoCells = new StackPane[64];
    private final Label demoCaptionLbl = new Label("Paul Morphy – The Opera Game (Paris, 1858)");
    private final Label demoMoveBadge = new Label("Thế khởi đầu");

    private PieceSpriteSet spriteSet;
    private BoardTheme boardTheme;
    private Game demoGame = new Game();
    private int demoStep = 0;
    private Timeline demoTimeline;
    private boolean readyToEnter = false;

    public SplashTitleScreen(
            GameService gameService,
            AppSettings settings,
            Runnable onEnterHome,
            Runnable onOpenOptions,
            Runnable onQuitGame
    ) {
        this.gameService = gameService;
        this.settings = settings;
        this.onEnterHome = onEnterHome;
        this.onOpenOptions = onOpenOptions;
        this.onQuitGame = onQuitGame;
        this.spriteSet = new PieceSpriteSet(settings.getSpriteSetId());
        this.boardTheme = BoardTheme.fromId(settings.getBoardThemeId());

        setFocusTraversable(true);
        buildUi();
        renderDemoBoard(null, null);
        startIntroSequence();
        startOperaDemoLoop();
    }

    private void buildUi() {
        // ---- Cột trái: Thương hiệu, tuyên ngôn, CTA chính & trạng thái hệ thống (không dùng kicker trên tiêu đề) ----
        Label wordmark = new Label("TiqiChess");
        wordmark.getStyleClass().add("hero-wordmark");

        ImageView brandLogo = new ImageView(new Image(
                SplashTitleScreen.class.getResource("/com/tiqi/tiqichess/icons/app-logo.png").toExternalForm()
        ));
        brandLogo.setFitWidth(52);
        brandLogo.setFitHeight(52);
        brandLogo.setPreserveRatio(true);
        brandLogo.setSmooth(true);

        HBox titleHeader = new HBox(14, brandLogo, wordmark);
        titleHeader.setAlignment(Pos.CENTER_LEFT);

        Label lead = new Label("Đấu cờ vua với 2 chế độ Bot (Stockfish Cổ điển & Bot Nâng cấp MultiPV / Maia), rèn tư duy thế trận trực tiếp cùng Gia sư AI Gemini và lưu trữ biên bản qua SQL Server.");
        lead.getStyleClass().add("hero-lead");
        lead.setWrapText(true);
        lead.setMaxWidth(500);

        bootBar.setPrefWidth(360);
        bootBar.setPrefHeight(7);
        bootStatusLbl.getStyleClass().add("muted-text");
        VBox bootBox = new VBox(UiMetrics.GAP_XS, bootStatusLbl, bootBar);

        playBtn.getStyleClass().add("btn-cta");
        playBtn.setGraphic(GameIcons.of(GameIcons.Name.PLAY, 16, "#12110f"));
        playBtn.setGraphicTextGap(10);
        playBtn.setPrefWidth(195);
        TactileMotion.installButtonPhysics(playBtn, settings);
        playBtn.setOnAction(e -> enterHomeIfReady());

        optionsBtn.getStyleClass().add("btn-secondary");
        optionsBtn.setGraphic(GameIcons.of(GameIcons.Name.SETTINGS, 16, "#e7e1d5"));
        optionsBtn.setGraphicTextGap(8);
        optionsBtn.setPadding(new Insets(10, 16, 10, 16));
        TactileMotion.installButtonPhysics(optionsBtn, settings);
        optionsBtn.setOnAction(e -> {
            if (onOpenOptions != null) onOpenOptions.run();
        });

        quitBtn.getStyleClass().add("btn-danger");
        quitBtn.setGraphic(GameIcons.of(GameIcons.Name.POWER, 16, "#fca5a5"));
        quitBtn.setGraphicTextGap(8);
        quitBtn.setPadding(new Insets(10, 16, 10, 16));
        TactileMotion.installButtonPhysics(quitBtn, settings);
        quitBtn.setOnAction(e -> {
            if (onQuitGame != null) onQuitGame.run();
        });

        actionRow.getChildren().addAll(playBtn, optionsBtn, quitBtn);
        actionRow.setAlignment(Pos.CENTER_LEFT);
        actionRow.setVisible(false);
        actionRow.setManaged(false);

        keyHintLbl.getStyleClass().add("muted-text");
        keyHintLbl.setVisible(false);
        keyHintLbl.setManaged(false);

        readinessRow.setAlignment(Pos.CENTER_LEFT);

        VBox leftColumn = new VBox(UiMetrics.GAP_LG,
                titleHeader,
                lead,
                bootBox,
                actionRow,
                keyHintLbl,
                readinessRow
        );
        leftColumn.setAlignment(Pos.CENTER_LEFT);
        leftColumn.setMaxWidth(520);

        // ---- Cột phải: Bàn cờ sống thu nhỏ trình diễn Opera Game (Morphy 1858) ----
        for (int sq = 0; sq < 64; sq++) {
            StackPane cell = new StackPane();
            cell.setPrefSize(DEMO_TILE, DEMO_TILE);
            cell.setMinSize(DEMO_TILE, DEMO_TILE);
            cell.setMaxSize(DEMO_TILE, DEMO_TILE);
            demoCells[sq] = cell;
            Square s = Square.of(sq);
            demoGrid.add(cell, s.file(), 7 - s.rank());
        }

        StackPane demoFrame = new StackPane(demoGrid);
        demoFrame.getStyleClass().add("board-frame");
        demoFrame.setMaxSize(DEMO_TILE * 8 + 20, DEMO_TILE * 8 + 20);

        demoCaptionLbl.getStyleClass().add("body-text");
        demoMoveBadge.getStyleClass().add("elo-tag");

        Region capSpacer = new Region();
        HBox.setHgrow(capSpacer, Priority.ALWAYS);
        HBox demoFooter = new HBox(UiMetrics.GAP_SM, demoCaptionLbl, capSpacer, demoMoveBadge);
        demoFooter.setAlignment(Pos.CENTER_LEFT);
        demoFooter.setMaxWidth(DEMO_TILE * 8 + 16);

        VBox rightShowcase = new VBox(UiMetrics.GAP_SM, demoFrame, demoFooter);
        rightShowcase.setAlignment(Pos.CENTER);

        HBox heroSplit = new HBox(48, leftColumn, rightShowcase);
        heroSplit.setAlignment(Pos.CENTER);
        heroSplit.setPadding(new Insets(24, 48, 24, 48));
        setCenter(heroSplit);

        Label footerCredit = new Label("Lõi luật cờ Java thuần (Perft Verified)  ·  Pixel Art Chess bởi Devil's Work.shop (CC BY 4.0)");
        footerCredit.getStyleClass().add("muted-text");
        HBox footerBar = new HBox(footerCredit);
        footerBar.setAlignment(Pos.CENTER);
        footerBar.setPadding(new Insets(0, 24, 16, 24));
        setBottom(footerBar);

        setOnKeyPressed(e -> {
            if (readyToEnter && (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE)) {
                enterHomeIfReady();
                e.consume();
            }
        });
    }

    private void startIntroSequence() {
        if (settings.isReducedMotion()) {
            finishBoot();
            return;
        }
        Timeline tl = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(bootBar.progressProperty(), 0.12)),
                new KeyFrame(Duration.millis(340), e -> bootStatusLbl.setText("Kiểm tra kết nối Stockfish 19 & SQL Server..."),
                        new KeyValue(bootBar.progressProperty(), 0.65)),
                new KeyFrame(Duration.millis(720), e -> finishBoot(),
                        new KeyValue(bootBar.progressProperty(), 1.0))
        );
        tl.play();
    }

    private void finishBoot() {
        this.readyToEnter = true;
        bootBar.getParent().setVisible(false);
        bootBar.getParent().setManaged(false);
        actionRow.setVisible(true);
        actionRow.setManaged(true);
        keyHintLbl.setVisible(true);
        keyHintLbl.setManaged(true);
        refreshSystemStatus();
        playBtn.requestFocus();
    }

    private void startOperaDemoLoop() {
        demoTimeline = new Timeline(new KeyFrame(Duration.millis(1150), e -> stepOperaDemo()));
        demoTimeline.setCycleCount(Animation.INDEFINITE);
        if (!settings.isReducedMotion()) {
            demoTimeline.play();
        }
    }

    private void stepOperaDemo() {
        if (settings.isReducedMotion()) {
            return;
        }
        if (demoStep >= OPERA_GAME_SAN.length) {
            demoGame = new Game();
            demoStep = 0;
            demoMoveBadge.setText("Thế khởi đầu");
            renderDemoBoard(null, null);
            return;
        }
        PlayedMove pm = demoGame.playSan(OPERA_GAME_SAN[demoStep], 0);
        int moveNum = (demoStep / 2) + 1;
        String prefix = (demoStep % 2 == 0) ? (moveNum + ". ") : (moveNum + "... ");
        demoMoveBadge.setText(prefix + pm.san());
        demoStep++;
        renderDemoBoard(pm.move().from(), pm.move().to());
    }

    private void renderDemoBoard(Square lastFrom, Square lastTo) {
        Position pos = demoGame.getPosition();
        for (int idx = 0; idx < 64; idx++) {
            Square sq = Square.of(idx);
            StackPane cell = demoCells[idx];
            cell.getChildren().clear();

            Color base = sq.isLightSquare() ? boardTheme.getLightSquare() : boardTheme.getDarkSquare();
            if (sq.equals(lastFrom) || sq.equals(lastTo)) {
                base = base.interpolate(Color.web("#d49b38"), 0.36);
            }
            cell.setStyle(String.format("-fx-background-color: #%02X%02X%02X;",
                    (int) (base.getRed() * 255),
                    (int) (base.getGreen() * 255),
                    (int) (base.getBlue() * 255)));

            Piece piece = pos.getPiece(sq);
            if (piece != null) {
                Image img = spriteSet.getImage(piece);
                if (img != null) {
                    ImageView iv = new ImageView(img);
                    iv.setFitWidth(DEMO_TILE * 0.78);
                    iv.setFitHeight(DEMO_TILE * 0.78);
                    iv.setPreserveRatio(true);
                    iv.setSmooth(false);
                    cell.getChildren().add(iv);
                }
            }
        }
    }

    public void refreshVisuals() {
        this.spriteSet = new PieceSpriteSet(settings.getSpriteSetId());
        this.boardTheme = BoardTheme.fromId(settings.getBoardThemeId());
        PlayedMove last = demoGame.getLastMove();
        renderDemoBoard(last != null ? last.move().from() : null, last != null ? last.move().to() : null);

        if (demoTimeline != null) {
            if (settings.isReducedMotion()) {
                demoTimeline.pause();
            } else if (demoTimeline.getStatus() != Animation.Status.RUNNING) {
                demoTimeline.play();
            }
        }
    }

    public void refreshSystemStatus() {
        readinessRow.getChildren().clear();

        Label profileChip = new Label(gameService.getActivePlayer().displayName());
        profileChip.setGraphic(GameIcons.of(GameIcons.Name.USER, 14, "#c8c0b2"));
        profileChip.setGraphicTextGap(6);
        profileChip.getStyleClass().add("status-chip");

        boolean sfOk = gameService.isStockfishAvailable();
        Label sfChip = new Label(sfOk ? "Stockfish 19 sẵn sàng" : "Chế độ RandomEngine");
        sfChip.setGraphic(GameIcons.of(GameIcons.Name.CPU, 14, sfOk ? "#8de4b5" : "#fca5a5"));
        sfChip.setGraphicTextGap(6);
        sfChip.getStyleClass().add(sfOk ? "status-chip-ok" : "status-chip-warn");

        boolean dbOk = gameService.isDbAvailable();
        Label dbChip = new Label(dbOk ? "SQL Server trực tuyến" : "SQL Server offline");
        dbChip.setGraphic(GameIcons.of(GameIcons.Name.DATABASE, 14, dbOk ? "#8de4b5" : "#fca5a5"));
        dbChip.setGraphicTextGap(6);
        dbChip.getStyleClass().add(dbOk ? "status-chip-ok" : "status-chip-warn");

        readinessRow.getChildren().addAll(profileChip, sfChip, dbChip);
    }

    public void stopDemo() {
        if (demoTimeline != null) {
            demoTimeline.stop();
        }
    }

    private void enterHomeIfReady() {
        if (readyToEnter && onEnterHome != null) {
            onEnterHome.run();
        }
    }
}
