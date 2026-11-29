package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.app.ReviewService;
import com.tiqi.tiqichess.data.GameSummaryRecord;
import com.tiqi.tiqichess.engine.BotLevel;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Màn hình Lịch sử trận đấu (thiết kế sạch chuẩn {@code app-screens.md}: không emoji, căn số đều cột, giá trị thiếu in {@code —}).
 */
public final class HistoryScreen extends BorderPane {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private record LevelFilterItem(Integer levelId, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private record OutcomeFilterItem(String code, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private final GameService gameService;
    private final ReviewService reviewService;
    private final AppSettings settings;
    private final Consumer<ReviewService.ReviewSessionData> onOpenLoadedReview;
    private final Runnable onBackHome;

    private final ComboBox<LevelFilterItem> levelFilterCombo = new ComboBox<>();
    private final ComboBox<OutcomeFilterItem> outcomeFilterCombo = new ComboBox<>();
    private final ObservableList<GameSummaryRecord> rows = FXCollections.observableArrayList();
    private final TableView<GameSummaryRecord> table = new TableView<>(rows);
    private final Label statusInfoLbl = new Label();

    public HistoryScreen(
            GameService gameService,
            ReviewService reviewService,
            AppSettings settings,
            Consumer<ReviewService.ReviewSessionData> onOpenLoadedReview,
            Runnable onBackHome
    ) {
        this.gameService = gameService;
        this.reviewService = reviewService;
        this.settings = settings;
        this.onOpenLoadedReview = onOpenLoadedReview;
        this.onBackHome = onBackHome;

        buildUi();
    }

    private void buildUi() {
        Button backBtn = new Button("Về Home");
        backBtn.getStyleClass().add("btn-secondary");
        backBtn.setGraphic(GameIcons.of(GameIcons.Name.ARROW_LEFT, 15, "#c8c0b2"));
        backBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(backBtn, settings);
        backBtn.setOnAction(e -> {
            if (onBackHome != null) onBackHome.run();
        });

        HBox titleBox = new HBox(8, GameIcons.of(GameIcons.Name.HISTORY, 20, "#d49b38"), new Label("Lịch sử trận đấu"));
        titleBox.setAlignment(Pos.CENTER_LEFT);
        titleBox.getChildren().get(1).getStyleClass().add("section-heading");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        statusInfoLbl.getStyleClass().add("status-chip");

        HBox topHud = new HBox(UiMetrics.GAP_MD, backBtn, titleBox, spacer, statusInfoLbl);
        topHud.setAlignment(Pos.CENTER_LEFT);
        topHud.getStyleClass().add("hud-bar");
        setTop(topHud);

        List<LevelFilterItem> levelItems = new ArrayList<>();
        levelItems.add(new LevelFilterItem(-1, "Tất cả mức Bot"));
        for (BotLevel lvl : BotLevel.defaults()) {
            levelItems.add(new LevelFilterItem(lvl.levelId(), lvl.name()));
        }
        levelFilterCombo.setItems(FXCollections.observableArrayList(levelItems));
        levelFilterCombo.getSelectionModel().selectFirst();
        levelFilterCombo.setOnAction(e -> refreshHistory());

        outcomeFilterCombo.setItems(FXCollections.observableArrayList(
                new OutcomeFilterItem("ALL", "Tất cả kết quả"),
                new OutcomeFilterItem("WIN", "Thắng"),
                new OutcomeFilterItem("DRAW", "Hòa"),
                new OutcomeFilterItem("LOSS", "Thua"),
                new OutcomeFilterItem("ABANDONED", "Bỏ dở")
        ));
        outcomeFilterCombo.getSelectionModel().selectFirst();
        outcomeFilterCombo.setOnAction(e -> refreshHistory());

        Button reloadBtn = new Button("Làm mới");
        reloadBtn.getStyleClass().add("btn-secondary");
        reloadBtn.setGraphic(GameIcons.of(GameIcons.Name.REFRESH, 14, "#c8c0b2"));
        reloadBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(reloadBtn, settings);
        reloadBtn.setOnAction(e -> refreshHistory());

        HBox filterBar = new HBox(UiMetrics.GAP_MD,
                new Label("Mức Bot:"), levelFilterCombo,
                new Label("Kết quả:"), outcomeFilterCombo,
                reloadBtn
        );
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.getStyleClass().add("surface-panel");
        filterBar.setPadding(new Insets(10, 14, 10, 14));

        TableColumn<GameSummaryRecord, String> idCol = new TableColumn<>("#");
        idCol.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().gameId())));
        idCol.setPrefWidth(62);
        idCol.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<GameSummaryRecord, String> dateCol = new TableColumn<>("Thời gian");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().startedAt() != null ? c.getValue().startedAt().format(TIME_FMT) : "—"));
        dateCol.setPrefWidth(155);

        TableColumn<GameSummaryRecord, String> botCol = new TableColumn<>("Đối thủ");
        botCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().levelName()));
        botCol.setPrefWidth(175);

        TableColumn<GameSummaryRecord, String> colorCol = new TableColumn<>("Quân cầm");
        colorCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().playerColor().getVietnameseName()));
        colorCol.setPrefWidth(95);

        TableColumn<GameSummaryRecord, String> outcomeCol = new TableColumn<>("Kết quả");
        outcomeCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().playerOutcome()));
        outcomeCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("outcome-win", "outcome-loss", "outcome-draw", "outcome-abandoned");
                if (empty || item == null) {
                    setText(null);
                    return;
                }
                switch (item) {
                    case "WIN" -> {
                        setText("Thắng");
                        getStyleClass().add("outcome-win");
                    }
                    case "LOSS" -> {
                        setText("Thua");
                        getStyleClass().add("outcome-loss");
                    }
                    case "DRAW" -> {
                        setText("Hòa");
                        getStyleClass().add("outcome-draw");
                    }
                    default -> {
                        setText("Bỏ dở");
                        getStyleClass().add("outcome-abandoned");
                    }
                }
            }
        });
        outcomeCol.setPrefWidth(100);

        TableColumn<GameSummaryRecord, String> termCol = new TableColumn<>("Lý do kết thúc");
        termCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().termination() != null ? c.getValue().termination() : "—"));
        termCol.setPrefWidth(145);

        TableColumn<GameSummaryRecord, String> pliesCol = new TableColumn<>("Số nước");
        pliesCol.setCellValueFactory(c -> new SimpleStringProperty(((c.getValue().totalPlies() + 1) / 2) + " nước"));
        pliesCol.setPrefWidth(115);
        pliesCol.setStyle("-fx-alignment: CENTER-RIGHT;");

        table.getColumns().setAll(List.of(idCol, dateCol, botCol, colorCol, outcomeCol, termCol, pliesCol));
        table.setPlaceholder(new Label("Chưa có ván đấu nào — hãy xuất trận từ Sảnh chính để lưu lịch sử."));
        table.setRowFactory(tv -> {
            TableRow<GameSummaryRecord> r = new TableRow<>();
            r.setOnMouseClicked(ev -> {
                if (ev.getClickCount() == 2 && !r.isEmpty()) {
                    openSelectedInReview();
                }
            });
            return r;
        });
        VBox.setVgrow(table, Priority.ALWAYS);

        Button copyPgnBtn = new Button("Sao chép PGN");
        copyPgnBtn.getStyleClass().add("btn-secondary");
        copyPgnBtn.setGraphic(GameIcons.of(GameIcons.Name.COPY, 14, "#c8c0b2"));
        copyPgnBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(copyPgnBtn, settings);
        copyPgnBtn.setOnAction(e -> copySelectedPgn());

        Button openReviewBtn = new Button("Xem lại biên bản");
        openReviewBtn.getStyleClass().add("btn-cta");
        openReviewBtn.setGraphic(GameIcons.of(GameIcons.Name.SEARCH, 15, "#12110f"));
        openReviewBtn.setGraphicTextGap(8);
        TactileMotion.installButtonPhysics(openReviewBtn, settings);
        openReviewBtn.setOnAction(e -> openSelectedInReview());

        HBox actionRow = new HBox(UiMetrics.GAP_MD, copyPgnBtn, openReviewBtn);
        actionRow.setAlignment(Pos.CENTER_RIGHT);

        VBox content = new VBox(UiMetrics.GAP_MD, filterBar, table, actionRow);
        content.setPadding(UiMetrics.PAD_PAGE);
        setCenter(content);
    }

    public void refreshHistory() {
        if (!gameService.isDbAvailable()) {
            rows.clear();
            statusInfoLbl.setText("SQL Server chưa kết nối");
            return;
        }
        int playerId = gameService.getActivePlayer().playerId();
        Integer lvl = levelFilterCombo.getValue() != null ? levelFilterCombo.getValue().levelId() : -1;
        String out = outcomeFilterCombo.getValue() != null ? outcomeFilterCombo.getValue().code() : "ALL";

        new Thread(() -> {
            try {
                List<GameSummaryRecord> fetched = gameService.getGameRepository().findGames(playerId, lvl, out);
                Platform.runLater(() -> {
                    rows.setAll(fetched);
                    statusInfoLbl.setText(gameService.getActivePlayer().displayName()
                            + "  ·  " + fetched.size() + " ván");
                });
            } catch (Exception ex) {
                Platform.runLater(() -> statusInfoLbl.setText("Lỗi truy vấn: " + ex.getMessage()));
            }
        }, "tiqichess-history-load").start();
    }

    private void openSelectedInReview() {
        GameSummaryRecord sel = table.getSelectionModel().getSelectedItem();
        if (sel == null) {
            return;
        }
        new Thread(() -> {
            try {
                Optional<ReviewService.ReviewSessionData> opt = reviewService.loadSavedReview(sel.gameId());
                Platform.runLater(() -> opt.ifPresent(onOpenLoadedReview));
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    Alert a = new Alert(Alert.AlertType.ERROR, "Không tải được ván #" + sel.gameId() + ": " + ex.getMessage());
                    a.showAndWait();
                });
            }
        }, "tiqichess-open-review").start();
    }

    private void copySelectedPgn() {
        GameSummaryRecord sel = table.getSelectionModel().getSelectedItem();
        if (sel == null || sel.pgn() == null || sel.pgn().isBlank()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(sel.pgn());
        Clipboard.getSystemClipboard().setContent(content);
        statusInfoLbl.setText("Đã sao chép PGN ván #" + sel.gameId());
    }
}
