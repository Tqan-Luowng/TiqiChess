package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.app.ReviewService;
import com.tiqi.tiqichess.app.SoundEffects;
import com.tiqi.tiqichess.app.StatsService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Khung ứng dụng Game JavaFX chính của TiqiChess:
 * sử dụng chuyển cảnh không gian {@link TactileMotion#playScreenReveal},
 * phím tắt {@code Esc} để quay về màn trước, tôn trọng {@code reducedMotion}
 * và đóng an toàn tiến trình Stockfish khi bấm Quit Game.
 */
public class TiqiChessApp extends Application {

    private Stage primaryStage;
    private AppSettings settings;
    private GameService gameService;
    private ReviewService reviewService;
    private StatsService statsService;

    private GameBackdropPane backdropPane;
    private final BorderPane foregroundFrame = new BorderPane();
    private final StackPane screenSlot = new StackPane();

    private final HBox warningBanner = new HBox(UiMetrics.GAP_MD);
    private final Label warningBannerLbl = new Label();

    private SplashTitleScreen splashScreen;
    private HomeScreen homeScreen;
    private MatchScreen matchScreen;
    private ReviewScreen reviewScreen;
    private HistoryScreen historyScreen;
    private StatsScreen statsScreen;
    private SettingsScreen settingsScreen;

    private Node currentScreen;
    private Node screenBeforeOptions;

    @Override
    public void start(Stage stage) {
        this.primaryStage = stage;
        AppTypography.loadBundledFonts();
        this.settings = AppSettings.load();
        SoundEffects soundEffects = new SoundEffects(settings);
        this.gameService = new GameService(settings, soundEffects);
        this.gameService.initialize();
        this.reviewService = new ReviewService(gameService);
        this.statsService = new StatsService();
        this.backdropPane = new GameBackdropPane(settings);

        initScreens();
        buildRootLayout();
        refreshGlobalStatus();

        showScreen(splashScreen, false);

        Scene scene = new Scene(new StackPane(backdropPane, foregroundFrame), 1260, 770);
        URL cssUrl = TiqiChessApp.class.getResource("/com/tiqi/tiqichess/styles/app.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        // Phím tắt Esc điều hướng lùi & Ctrl+Z hoàn tác nước đi trong trận đấu / màn Xem lại
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                if (currentScreen == settingsScreen) {
                    returnFromOptions();
                    e.consume();
                } else if (currentScreen == reviewScreen) {
                    if (reviewScreen.handleEscapeKey()) {
                        e.consume();
                        return;
                    }
                    homeScreen.refreshAll(false);
                    showScreen(homeScreen, true);
                    e.consume();
                } else if (currentScreen == historyScreen || currentScreen == statsScreen) {
                    homeScreen.refreshAll(false);
                    showScreen(homeScreen, true);
                    e.consume();
                }
            } else if (currentScreen == matchScreen && e.isControlDown()
                    && (e.getCode() == KeyCode.Y || (e.isShiftDown() && e.getCode() == KeyCode.Z))) {
                matchScreen.requestRedoStep();
                e.consume();
            } else if (currentScreen == matchScreen && e.isControlDown() && e.getCode() == KeyCode.Z) {
                matchScreen.requestUndoStep();
                e.consume();
            } else if (currentScreen == reviewScreen && e.isControlDown()
                    && (e.getCode() == KeyCode.Y || (e.isShiftDown() && e.getCode() == KeyCode.Z))) {
                reviewScreen.requestRedoStep();
                e.consume();
            } else if (currentScreen == reviewScreen && e.isControlDown() && e.getCode() == KeyCode.Z) {
                reviewScreen.requestUndoStep();
                e.consume();
            }
        });

        stage.setTitle("TiqiChess – Tactical Pixel Chess");
        URL logoUrl = TiqiChessApp.class.getResource("/com/tiqi/tiqichess/icons/app-logo.png");
        if (logoUrl != null) {
            stage.getIcons().add(new Image(logoUrl.toExternalForm()));
        }
        stage.setMinWidth(1120);
        stage.setMinHeight(700);
        stage.setScene(scene);

        stage.setOnCloseRequest(ev -> {
            if (!canExitGracefully()) {
                ev.consume();
            }
        });

        stage.show();
    }

    private void initScreens() {
        this.splashScreen = new SplashTitleScreen(
                gameService,
                settings,
                () -> {
                    homeScreen.refreshAll(true);
                    showScreen(homeScreen, true);
                },
                () -> openOptionsFrom(splashScreen),
                this::requestQuitGame
        );

        this.homeScreen = new HomeScreen(
                gameService,
                settings,
                (botLevel, playerColor, dev2p) -> {
                    showScreen(matchScreen, true);
                    matchScreen.startNewMatch(botLevel, playerColor, dev2p);
                },
                this::openReviewShortcut,
                () -> {
                    historyScreen.refreshHistory();
                    showScreen(historyScreen, true);
                },
                () -> {
                    statsScreen.refreshStats();
                    showScreen(statsScreen, true);
                },
                () -> openOptionsFrom(homeScreen),
                () -> {
                    splashScreen.refreshVisuals();
                    splashScreen.refreshSystemStatus();
                    showScreen(splashScreen, true);
                },
                this::requestQuitGame
        );

        this.matchScreen = new MatchScreen(
                gameService,
                settings,
                session -> {
                    showScreen(reviewScreen, true);
                    reviewScreen.openMatchSessionReplay(session);
                },
                () -> {
                    homeScreen.refreshAll(false);
                    showScreen(homeScreen, true);
                },
                () -> openOptionsFrom(matchScreen),
                this::refreshGlobalStatus
        );

        this.reviewScreen = new ReviewScreen(
                gameService,
                reviewService,
                settings,
                () -> {
                    homeScreen.refreshAll(false);
                    showScreen(homeScreen, true);
                },
                () -> {
                    historyScreen.refreshHistory();
                    showScreen(historyScreen, true);
                },
                () -> {
                    showScreen(matchScreen, true);
                    matchScreen.startRematchWithColorSwap();
                }
        );

        this.historyScreen = new HistoryScreen(
                gameService,
                reviewService,
                settings,
                loaded -> {
                    showScreen(reviewScreen, true);
                    reviewScreen.loadReviewData(loaded);
                },
                () -> {
                    homeScreen.refreshAll(false);
                    showScreen(homeScreen, true);
                }
        );

        this.statsScreen = new StatsScreen(
                gameService,
                statsService,
                settings,
                () -> {
                    homeScreen.refreshAll(false);
                    showScreen(homeScreen, true);
                }
        );

        this.settingsScreen = new SettingsScreen(
                gameService,
                settings,
                () -> {
                    backdropPane.syncMotionPreference();
                    splashScreen.refreshVisuals();
                    splashScreen.refreshSystemStatus();
                    homeScreen.refreshAll(false);
                    matchScreen.applyVisualPreferences();
                    reviewScreen.applyVisualPreferences();
                    refreshGlobalStatus();
                },
                this::returnFromOptions
        );
    }

    private void buildRootLayout() {
        warningBanner.getStyleClass().add("banner-warn");
        warningBanner.setAlignment(Pos.CENTER_LEFT);
        warningBannerLbl.getStyleClass().add("banner-warn-text");
        warningBannerLbl.setGraphic(GameIcons.of(GameIcons.Name.ALERT, 16, "#d49b38"));
        warningBannerLbl.setGraphicTextGap(8);

        Button gotoOptBtn = new Button("Mở Options");
        gotoOptBtn.getStyleClass().add("btn-secondary");
        gotoOptBtn.setGraphic(GameIcons.of(GameIcons.Name.SETTINGS, 14, "#c8c0b2"));
        gotoOptBtn.setGraphicTextGap(6);
        gotoOptBtn.setOnAction(e -> openOptionsFrom(currentScreen != null ? currentScreen : homeScreen));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        warningBanner.getChildren().addAll(warningBannerLbl, spacer, gotoOptBtn);

        foregroundFrame.setTop(warningBanner);
        foregroundFrame.setCenter(screenSlot);
    }

    private void openOptionsFrom(Node returnTarget) {
        this.screenBeforeOptions = returnTarget;
        settingsScreen.refreshState();
        showScreen(settingsScreen, true);
    }

    private void returnFromOptions() {
        if (settingsScreen != null) {
            settingsScreen.flushPendingEdits();
        }
        Node backTarget = screenBeforeOptions != null ? screenBeforeOptions : homeScreen;
        if (backTarget == homeScreen) {
            homeScreen.refreshAll(false);
        }
        showScreen(backTarget, true);
    }

    private void openReviewShortcut() {
        GameService.MatchSession recent = gameService.getCurrentSession();
        if (recent != null && !recent.game().getMoves().isEmpty()) {
            showScreen(reviewScreen, true);
            if (!reviewScreen.isShowingMatchSession(recent)) {
                reviewScreen.openMatchSessionReplay(recent, true);
            }
        } else if (reviewScreen.hasLoadedData()) {
            showScreen(reviewScreen, true);
        } else {
            historyScreen.refreshHistory();
            showScreen(historyScreen, true);
        }
    }

    private void showScreen(Node target, boolean animate) {
        this.currentScreen = target;
        screenSlot.getChildren().setAll(target);
        if (animate) {
            TactileMotion.playScreenReveal(target, settings);
        } else {
            target.setOpacity(1.0);
            target.setTranslateY(0);
            target.setScaleX(1.0);
            target.setScaleY(1.0);
        }
        Platform.runLater(target::requestFocus);
    }

    private void refreshGlobalStatus() {
        List<String> warnings = new ArrayList<>();
        if (!gameService.isDbAvailable()) {
            warnings.add("SQL Server chưa kết nối — tạm tắt lưu lịch sử & thống kê.");
        }
        if (!gameService.isStockfishAvailable()) {
            warnings.add("Không tìm thấy Stockfish — đang dùng RandomEngine và gợi ý nội bộ dự phòng.");
        }

        if (warnings.isEmpty()) {
            warningBanner.setVisible(false);
            warningBanner.setManaged(false);
        } else {
            warningBannerLbl.setText(String.join("   |   ", warnings));
            warningBanner.setVisible(true);
            warningBanner.setManaged(true);
        }
    }

    private void requestQuitGame() {
        if (!canExitGracefully()) {
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(primaryStage);
        confirm.setTitle("Quit Game");
        confirm.setHeaderText("Thoát khỏi TiqiChess?");
        confirm.setContentText("Mọi tiến trình Stockfish và kết nối SQL Server sẽ được đóng gọn gàng.");
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            Platform.exit();
        }
    }

    private boolean canExitGracefully() {
        return matchScreen == null || matchScreen.confirmAbandonActiveRankedGame();
    }

    @Override
    public void stop() {
        if (splashScreen != null) {
            splashScreen.stopDemo();
        }
        if (backdropPane != null) {
            backdropPane.stopAnimation();
        }
        if (gameService != null) {
            gameService.close();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
