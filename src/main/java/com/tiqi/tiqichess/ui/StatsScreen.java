package com.tiqi.tiqichess.ui;

import com.tiqi.tiqichess.app.AppSettings;
import com.tiqi.tiqichess.app.GameService;
import com.tiqi.tiqichess.app.StatsService;
import com.tiqi.tiqichess.data.StatsDashboardData;
import com.tiqi.tiqichess.engine.BotLevel;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Màn hình Thống kê & Báo cáo lối chơi thực tế (gỡ bỏ chỉ số % Accuracy có sai số,
 * giữ nguyên các số liệu khách quan chính xác 100%: Thắng/Hòa/Thua, Nhập thành, Mất Hậu, Chiếu/Bị chiếu và Kiểu kết thúc).
 */
public final class StatsScreen extends BorderPane {

    private record TimeFilterOption(Integer days, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private record LevelFilterOption(Integer levelId, String label) {
        @Override
        public String toString() {
            return label;
        }
    }

    private final GameService gameService;
    private final StatsService statsService;
    private final AppSettings settings;
    private final Runnable onBackHome;

    private final ComboBox<TimeFilterOption> timeCombo = new ComboBox<>();
    private final ComboBox<LevelFilterOption> levelCombo = new ComboBox<>();
    private final Label headerStatusLbl = new Label();

    private final Label kpiRecordVal = new Label("0 ván");
    private final Label kpiRecordSub = new Label("0 thắng · 0 hòa · 0 thua");

    private final Label kpiCastleVal = new Label("0%");
    private final Label kpiCastleSub = new Label("O-O: 0 · O-O-O: 0");

    private final Label kpiQueenVal = new Label("0%");
    private final Label kpiQueenSub = new Label("Đổi Hậu: 0%");

    private final Label kpiChecksVal = new Label("0.0 / 0.0");
    private final Label kpiChecksSub = new Label("Chiếu / Bị chiếu mỗi ván");

    private final VBox insightsListBox = new VBox(6);

    private final BarChart<String, Number> levelBarChart = new BarChart<>(new CategoryAxis(), new NumberAxis());
    private final PieChart terminationPieChart = new PieChart();

    public StatsScreen(GameService gameService, StatsService statsService, AppSettings settings, Runnable onBackHome) {
        this.gameService = gameService;
        this.statsService = statsService;
        this.settings = settings;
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

        HBox titleBox = new HBox(8, GameIcons.of(GameIcons.Name.CHART, 20, "#d49b38"), new Label("Thống kê & Lối chơi"));
        titleBox.setAlignment(Pos.CENTER_LEFT);
        titleBox.getChildren().get(1).getStyleClass().add("section-heading");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        headerStatusLbl.getStyleClass().add("status-chip");

        HBox topHud = new HBox(UiMetrics.GAP_MD, backBtn, titleBox, spacer, headerStatusLbl);
        topHud.setAlignment(Pos.CENTER_LEFT);
        topHud.getStyleClass().add("hud-bar");
        setTop(topHud);

        timeCombo.setItems(FXCollections.observableArrayList(
                new TimeFilterOption(null, "Tất cả thời gian"),
                new TimeFilterOption(7, "7 ngày gần đây"),
                new TimeFilterOption(30, "30 ngày gần đây"),
                new TimeFilterOption(90, "90 ngày gần đây")
        ));
        timeCombo.getSelectionModel().selectFirst();
        timeCombo.setOnAction(e -> refreshStats());

        List<LevelFilterOption> lvlOpts = new ArrayList<>();
        lvlOpts.add(new LevelFilterOption(-1, "Tất cả mức Bot"));
        for (BotLevel b : BotLevel.defaults()) {
            lvlOpts.add(new LevelFilterOption(b.levelId(), b.toString()));
        }
        levelCombo.setItems(FXCollections.observableArrayList(lvlOpts));
        levelCombo.getSelectionModel().selectFirst();
        levelCombo.setOnAction(e -> refreshStats());

        Button refreshBtn = new Button("Cập nhật");
        refreshBtn.getStyleClass().add("btn-secondary");
        refreshBtn.setGraphic(GameIcons.of(GameIcons.Name.REFRESH, 14, "#c8c0b2"));
        refreshBtn.setGraphicTextGap(6);
        TactileMotion.installButtonPhysics(refreshBtn, settings);
        refreshBtn.setOnAction(e -> refreshStats());

        HBox filterBar = new HBox(UiMetrics.GAP_MD,
                new Label("Thời gian:"), timeCombo,
                new Label("Mức Bot:"), levelCombo,
                refreshBtn
        );
        filterBar.setAlignment(Pos.CENTER_LEFT);
        filterBar.getStyleClass().add("surface-panel");
        filterBar.setPadding(new Insets(10, 14, 10, 14));

        kpiRecordVal.getStyleClass().add("kpi-lead-value");
        kpiCastleVal.getStyleClass().add("kpi-value");
        kpiQueenVal.getStyleClass().add("kpi-value");
        kpiChecksVal.getStyleClass().add("kpi-value");

        HBox kpiStrip = new HBox(0,
                createKpiCell("Thành tích chung", kpiRecordVal, kpiRecordSub, false),
                createKpiCell("Tỉ lệ Nhập thành", kpiCastleVal, kpiCastleSub, false),
                createKpiCell("Tỉ lệ Mất Hậu", kpiQueenVal, kpiQueenSub, false),
                createKpiCell("Chiếu / Bị chiếu", kpiChecksVal, kpiChecksSub, true)
        );
        kpiStrip.getStyleClass().add("kpi-strip");

        Label insightTitle = new Label("Nhận xét thói quen lối chơi");
        insightTitle.getStyleClass().add("panel-heading");
        VBox insightCard = new VBox(UiMetrics.GAP_SM, insightTitle, insightsListBox);
        insightCard.getStyleClass().add("insight-panel");

        levelBarChart.setTitle("Thắng / Hòa / Thua theo Level Bot & Màu quân");
        levelBarChart.setAnimated(false);
        levelBarChart.setPrefHeight(275);
        levelBarChart.getStyleClass().add("surface-panel");

        terminationPieChart.setTitle("Phân bố kiểu kết thúc ván");
        terminationPieChart.setLabelsVisible(true);
        terminationPieChart.setPrefHeight(275);
        terminationPieChart.getStyleClass().add("surface-panel");

        GridPane chartsGrid = new GridPane();
        chartsGrid.setHgap(UiMetrics.GAP_MD);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(62);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(38);
        chartsGrid.getColumnConstraints().addAll(c1, c2);
        chartsGrid.add(levelBarChart, 0, 0);
        chartsGrid.add(terminationPieChart, 1, 0);
        GridPane.setHgrow(levelBarChart, Priority.ALWAYS);
        GridPane.setHgrow(terminationPieChart, Priority.ALWAYS);

        VBox scrollContent = new VBox(UiMetrics.GAP_MD, filterBar, kpiStrip, insightCard, chartsGrid);
        scrollContent.setPadding(UiMetrics.PAD_PAGE);

        ScrollPane scrollPane = new ScrollPane(scrollContent);
        scrollPane.setFitToWidth(true);
        setCenter(scrollPane);
    }

    private VBox createKpiCell(String titleText, Label mainVal, Label subVal, boolean last) {
        Label t = new Label(titleText);
        t.getStyleClass().add("muted-text");
        subVal.getStyleClass().add("muted-text");
        VBox cell = new VBox(4, t, mainVal, subVal);
        cell.getStyleClass().add(last ? "kpi-cell-last" : "kpi-cell");
        HBox.setHgrow(cell, Priority.ALWAYS);
        return cell;
    }

    public void refreshStats() {
        if (!gameService.isDbAvailable()) {
            headerStatusLbl.setText("SQL Server chưa kết nối");
            return;
        }
        int playerId = gameService.getActivePlayer().playerId();
        Integer days = timeCombo.getValue() != null ? timeCombo.getValue().days() : null;
        Integer lvl = levelCombo.getValue() != null ? levelCombo.getValue().levelId() : -1;

        new Thread(() -> {
            try {
                StatsDashboardData data = statsService.loadDashboard(playerId, lvl, days);
                Platform.runLater(() -> populateDashboard(data));
            } catch (Exception ex) {
                Platform.runLater(() -> headerStatusLbl.setText("Lỗi tải thống kê: " + ex.getMessage()));
            }
        }, "tiqichess-stats-load").start();
    }

    private void populateDashboard(StatsDashboardData d) {
        headerStatusLbl.setText(gameService.getActivePlayer().displayName());

        double winPct = d.totalGames() > 0 ? (d.wins() * 100.0 / d.totalGames()) : 0.0;
        kpiRecordVal.setText(String.format(Locale.US, "%d ván (%.0f%%)", d.totalGames(), winPct));
        kpiRecordSub.setText(d.wins() + " thắng · " + d.draws() + " hòa · " + d.losses() + " thua");

        kpiCastleVal.setText(String.format(Locale.US, "%.0f%%", d.castledRatePct()));
        kpiCastleSub.setText(String.format(Locale.US, "O-O: %d · O-O-O: %d · Nước TB: %.1f",
                d.kingSideCastles(), d.queenSideCastles(), d.avgCastleMoveNumber()));

        kpiQueenVal.setText(String.format(Locale.US, "%.0f%%", d.queenLostRatePct()));
        kpiQueenSub.setText(String.format(Locale.US, "Đổi Hậu chủ động: %.0f%%", d.queenTradedRatePct()));

        double ratio = d.avgChecksReceived() > 0 ? (d.avgChecksGiven() / d.avgChecksReceived()) : d.avgChecksGiven();
        kpiChecksVal.setText(String.format(Locale.US, "%.1f / %.1f", d.avgChecksGiven(), d.avgChecksReceived()));
        kpiChecksSub.setText(String.format(Locale.US, "Tỉ lệ Chiếu/Bị chiếu: %.2f", ratio));

        insightsListBox.getChildren().clear();
        for (String line : d.insights()) {
            Label item = new Label("•  " + line);
            item.setWrapText(true);
            item.getStyleClass().add("insight-item");
            insightsListBox.getChildren().add(item);
        }

        XYChart.Series<String, Number> winSeries = new XYChart.Series<>();
        winSeries.setName("Thắng");
        XYChart.Series<String, Number> drawSeries = new XYChart.Series<>();
        drawSeries.setName("Hòa");
        XYChart.Series<String, Number> lossSeries = new XYChart.Series<>();
        lossSeries.setName("Thua");

        for (StatsDashboardData.LevelWinRateRow row : d.byLevel()) {
            String cat = "L" + row.levelId() + " " + row.levelName();
            winSeries.getData().add(new XYChart.Data<>(cat, row.wins()));
            drawSeries.getData().add(new XYChart.Data<>(cat, row.draws()));
            lossSeries.getData().add(new XYChart.Data<>(cat, row.losses()));
        }
        if (d.whiteGames() > 0 || d.blackGames() > 0) {
            winSeries.getData().add(new XYChart.Data<>("Cầm Trắng", d.whiteWins()));
            drawSeries.getData().add(new XYChart.Data<>("Cầm Trắng", d.whiteDraws()));
            lossSeries.getData().add(new XYChart.Data<>("Cầm Trắng", d.whiteLosses()));

            winSeries.getData().add(new XYChart.Data<>("Cầm Đen", d.blackWins()));
            drawSeries.getData().add(new XYChart.Data<>("Cầm Đen", d.blackDraws()));
            lossSeries.getData().add(new XYChart.Data<>("Cầm Đen", d.blackLosses()));
        }
        levelBarChart.getData().setAll(List.of(winSeries, drawSeries, lossSeries));

        List<PieChart.Data> pieSlices = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : d.terminationDistribution().entrySet()) {
            pieSlices.add(new PieChart.Data(entry.getKey() + " (" + entry.getValue() + ")", entry.getValue()));
        }
        terminationPieChart.setData(FXCollections.observableArrayList(pieSlices));
    }
}
