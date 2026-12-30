package com.loadtest.gui;

import com.loadtest.model.TestCase;
import com.loadtest.util.TestRunStorage;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.*;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

/**
 * Per-Case & Global Report History View with [ Functional | Load testing ] tabs (EchoAPI Screenshots 6 & 7 in Dark Theme).
 */
public class CaseReportPane extends VBox {

    private final TestCase filterCase; // null = Global Test Report across all cases
    private final BiConsumer<TestRunStorage.Entry, Boolean> onOpenReportEntry;

    private boolean showLoadTesting = false; // false = Functional, true = Load testing
    private Button btnTabFunctional;
    private Button btnTabLoadTesting;
    private TextField txtSearch;
    private Label lblStatus;

    private final List<TestRunStorage.Entry> allLoadedEntries = new ArrayList<>();
    private final List<TestRunStorage.Entry> filteredEntries = new ArrayList<>();
    private final ObservableList<TestRunStorage.Entry> pageItems = FXCollections.observableArrayList();

    private TableView<TestRunStorage.Entry> tblFunctional;
    private TableView<TestRunStorage.Entry> tblLoadTesting;
    private StackPane tableStack;

    // Pagination controls
    private Label lblTotalEntries;
    private HBox pageButtonsBox;
    private Button btnPrevPage;
    private Button btnNextPage;
    private ComboBox<String> cmbPageSize;
    private int currentPage = 0;
    private int pageSize = 10;
    private long loadGen = 0;

    public CaseReportPane(TestCase filterCase, BiConsumer<TestRunStorage.Entry, Boolean> onOpenReportEntry) {
        super(10);
        this.filterCase = filterCase;
        this.onOpenReportEntry = onOpenReportEntry;
        this.setPadding(new Insets(12, 20, 14, 20));
        buildUI();
    }

    public void selectModeTab(boolean loadTesting) {
        this.showLoadTesting = loadTesting;
        updateTabStyles();
        currentPage = 0;
        applyFilterAndPaginate();
    }

    public void reloadReportsAsync() {
        long gen = ++loadGen;
        if (lblStatus != null) lblStatus.setText("Loading...");
        Task<List<TestRunStorage.Entry>> task = new Task<>() {
            @Override
            protected List<TestRunStorage.Entry> call() {
                return TestRunStorage.listAllAvailableEntries(500);
            }
        };
        task.setOnSucceeded(e -> {
            if (gen != loadGen) return;
            allLoadedEntries.clear();
            List<TestRunStorage.Entry> fetched = task.getValue();
            if (fetched != null) {
                for (TestRunStorage.Entry entry : fetched) {
                    if (matchesCaseFilter(entry)) {
                        allLoadedEntries.add(entry);
                    }
                }
            }
            if (lblStatus != null) lblStatus.setText("");
            applyFilterAndPaginate();
        });
        task.setOnFailed(e -> {
            if (gen != loadGen) return;
            if (lblStatus != null) lblStatus.setText("Load failed");
        });
        Thread t = new Thread(task, "echoload-case-report-loader");
        t.setDaemon(true);
        t.start();
    }

    private boolean matchesCaseFilter(TestRunStorage.Entry entry) {
        if (entry == null || "UNREADABLE".equals(entry.status)) return false;
        if (filterCase == null) return true;
        if (entry.caseId != null && !entry.caseId.isBlank()) {
            return entry.caseId.equals(filterCase.getId());
        }
        if (entry.caseName != null && !entry.caseName.isBlank()) {
            return entry.caseName.equalsIgnoreCase(filterCase.getName());
        }
        return false;
    }

    private void buildUI() {
        // Top Sub-tab Row: [ Functional ] [ Load testing ] ... Search + Refresh
        HBox tabRow = new HBox(8);
        tabRow.setAlignment(Pos.CENTER_LEFT);
        tabRow.setStyle("-fx-border-color: transparent transparent #252c3f transparent; -fx-border-width: 0 0 1 0;");

        btnTabFunctional = new Button("Functional");
        btnTabFunctional.getStyleClass().add("run-mode-tab");
        btnTabFunctional.setOnAction(e -> selectModeTab(false));

        btnTabLoadTesting = new Button("Load testing");
        btnTabLoadTesting.getStyleClass().add("run-mode-tab");
        btnTabLoadTesting.setOnAction(e -> selectModeTab(true));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        lblStatus = new Label("");
        lblStatus.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");

        txtSearch = new TextField();
        txtSearch.setPromptText("🔍 Filter report / env...");
        txtSearch.getStyleClass().add("sidebar-search-input");
        txtSearch.setPrefWidth(190);
        txtSearch.textProperty().addListener((obs, o, n) -> {
            currentPage = 0;
            applyFilterAndPaginate();
        });

        Button btnRefresh = new Button("🔄 Refresh");
        btnRefresh.getStyleClass().add("btn-secondary");
        btnRefresh.setOnAction(e -> reloadReportsAsync());

        tabRow.getChildren().addAll(btnTabFunctional, btnTabLoadTesting, spacer, lblStatus, txtSearch, btnRefresh);

        tblFunctional = buildFunctionalTable();
        tblLoadTesting = buildLoadTestingTable();

        tableStack = new StackPane(tblFunctional, tblLoadTesting);
        VBox.setVgrow(tableStack, Priority.ALWAYS);

        // Pagination Footer matching Screenshots 6 & 7
        HBox footer = new HBox(8);
        footer.setAlignment(Pos.CENTER);
        footer.setPadding(new Insets(6, 0, 2, 0));

        lblTotalEntries = new Label("Total 0 entries");
        lblTotalEntries.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        btnPrevPage = new Button("<");
        btnPrevPage.getStyleClass().add("btn-secondary");
        btnPrevPage.setOnAction(e -> {
            if (currentPage > 0) {
                currentPage--;
                applyFilterAndPaginate();
            }
        });

        pageButtonsBox = new HBox(6);
        pageButtonsBox.setAlignment(Pos.CENTER);

        btnNextPage = new Button(">");
        btnNextPage.getStyleClass().add("btn-secondary");
        btnNextPage.setOnAction(e -> {
            currentPage++;
            applyFilterAndPaginate();
        });

        cmbPageSize = new ComboBox<>(FXCollections.observableArrayList("10 / page", "20 / page", "50 / page"));
        cmbPageSize.setValue("10 / page");
        cmbPageSize.setOnAction(e -> {
            String v = cmbPageSize.getValue();
            if (v != null && v.startsWith("20")) pageSize = 20;
            else if (v != null && v.startsWith("50")) pageSize = 50;
            else pageSize = 10;
            currentPage = 0;
            applyFilterAndPaginate();
        });

        footer.getChildren().addAll(lblTotalEntries, btnPrevPage, pageButtonsBox, btnNextPage, cmbPageSize);

        this.getChildren().addAll(tabRow, tableStack, footer);
        updateTabStyles();
    }

    private TableView<TestRunStorage.Entry> buildFunctionalTable() {
        TableView<TestRunStorage.Entry> table = new TableView<>(pageItems);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("No Functional test reports yet. Run in 'Functional' mode to record results."));

        TableColumn<TestRunStorage.Entry, String> colName = new TableColumn<>("Report Name");
        colName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().displayCaseName()));
        colName.setMaxWidth(1f * Integer.MAX_VALUE * 22);

        TableColumn<TestRunStorage.Entry, String> colResult = new TableColumn<>("Run Results");
        colResult.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().isPassed() ? "Passed" : "Failed"));
        colResult.setCellFactory(c -> createPassFailPillCell());
        colResult.setMaxWidth(1f * Integer.MAX_VALUE * 13);

        TableColumn<TestRunStorage.Entry, String> colEnv = new TableColumn<>("Environment");
        colEnv.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().environmentName != null && !d.getValue().environmentName.isBlank()
                        ? d.getValue().environmentName : "-"));
        colEnv.setMaxWidth(1f * Integer.MAX_VALUE * 14);

        TableColumn<TestRunStorage.Entry, String> colPassRate = new TableColumn<>("API Pass Rate");
        colPassRate.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f%%", d.getValue().apiPassRatePct())));
        colPassRate.setMaxWidth(1f * Integer.MAX_VALUE * 13);

        TableColumn<TestRunStorage.Entry, String> colReqs = new TableColumn<>("Requests");
        colReqs.setCellValueFactory(d -> {
            long ok = Math.max(0, d.getValue().requests - d.getValue().failures);
            return new SimpleStringProperty(ok + " / " + d.getValue().requests);
        });
        colReqs.setMaxWidth(1f * Integer.MAX_VALUE * 12);

        TableColumn<TestRunStorage.Entry, String> colStart = new TableColumn<>("Start at");
        colStart.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().timestamp()));
        colStart.setMaxWidth(1f * Integer.MAX_VALUE * 18);

        TableColumn<TestRunStorage.Entry, String> colEnd = new TableColumn<>("End at");
        colEnd.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().endTimestamp()));
        colEnd.setMaxWidth(1f * Integer.MAX_VALUE * 18);

        table.getColumns().addAll(colName, colResult, colEnv, colPassRate, colReqs, colStart, colEnd);
        table.getColumns().add(buildReportActionColumn());
        installRowClickOpen(table);
        return table;
    }

    private TableView<TestRunStorage.Entry> buildLoadTestingTable() {
        TableView<TestRunStorage.Entry> table = new TableView<>(pageItems);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(new Label("No Load testing reports yet. Run in 'Performance' mode to record results."));

        TableColumn<TestRunStorage.Entry, String> colName = new TableColumn<>("Report Name");
        colName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().displayCaseName()));
        colName.setMaxWidth(1f * Integer.MAX_VALUE * 22);

        TableColumn<TestRunStorage.Entry, String> colResult = new TableColumn<>("Status");
        colResult.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().isPassed() ? "Passed" : "Failed"));
        colResult.setCellFactory(c -> createPassFailPillCell());
        colResult.setMaxWidth(1f * Integer.MAX_VALUE * 12);

        TableColumn<TestRunStorage.Entry, String> colStart = new TableColumn<>("Start at");
        colStart.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().timestamp()));
        colStart.setMaxWidth(1f * Integer.MAX_VALUE * 19);

        TableColumn<TestRunStorage.Entry, String> colEnv = new TableColumn<>("Environment");
        colEnv.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().environmentName != null && !d.getValue().environmentName.isBlank()
                        ? d.getValue().environmentName : "-"));
        colEnv.setMaxWidth(1f * Integer.MAX_VALUE * 14);

        TableColumn<TestRunStorage.Entry, String> colVus = new TableColumn<>("VUs");
        colVus.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().vus)));
        colVus.setMaxWidth(1f * Integer.MAX_VALUE * 9);

        TableColumn<TestRunStorage.Entry, String> colDur = new TableColumn<>("Duration");
        colDur.setCellValueFactory(d -> {
            long sec = d.getValue().durationSeconds();
            if (sec >= 60 && sec % 60 == 0) {
                return new SimpleStringProperty((sec / 60) + " min");
            } else if (sec >= 60) {
                return new SimpleStringProperty((sec / 60) + "m " + (sec % 60) + "s");
            }
            return new SimpleStringProperty(sec + "s");
        });
        colDur.setMaxWidth(1f * Integer.MAX_VALUE * 11);

        TableColumn<TestRunStorage.Entry, String> colTps = new TableColumn<>("TPS");
        colTps.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().tps)));
        colTps.setMaxWidth(1f * Integer.MAX_VALUE * 11);

        TableColumn<TestRunStorage.Entry, String> colAvg = new TableColumn<>("Avg (ms)");
        colAvg.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.1f", d.getValue().avgLatency)));
        colAvg.setMaxWidth(1f * Integer.MAX_VALUE * 12);

        table.getColumns().addAll(colName, colResult, colStart, colEnv, colVus, colDur, colTps, colAvg);
        table.getColumns().add(buildReportActionColumn());
        installRowClickOpen(table);
        return table;
    }

    private TableCell<TestRunStorage.Entry, String> createPassFailPillCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                    setText(null);
                } else {
                    Label pill = new Label(item);
                    pill.getStyleClass().add("Passed".equals(item) ? "pill-passed" : "pill-failed");
                    setGraphic(pill);
                    setText(null);
                    setAlignment(Pos.CENTER_LEFT);
                }
            }
        };
    }

    private TableColumn<TestRunStorage.Entry, TestRunStorage.Entry> buildReportActionColumn() {
        TableColumn<TestRunStorage.Entry, TestRunStorage.Entry> column = new TableColumn<>("Report");
        column.setSortable(false);
        column.setMinWidth(132);
        column.setPrefWidth(132);
        column.setMaxWidth(150);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        column.setCellFactory(ignored -> new TableCell<>() {
            private final Button open = new Button("Charts & Report");
            {
                open.getStyleClass().add("btn-secondary");
                open.setOnAction(event -> {
                    if (getItem() != null && onOpenReportEntry != null) {
                        onOpenReportEntry.accept(getItem(), true);
                    }
                });
                open.addEventHandler(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);
            }

            @Override
            protected void updateItem(TestRunStorage.Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                setGraphic(empty || entry == null ? null : open);
            }
        });
        return column;
    }

    private void installRowClickOpen(TableView<TestRunStorage.Entry> table) {
        table.setRowFactory(tv -> {
            TableRow<TestRunStorage.Entry> row = new TableRow<>();
            row.setCursor(Cursor.HAND);
            row.setOnMouseClicked(e -> {
                if (!row.isEmpty() && row.getItem() != null && e.getClickCount() >= 1) {
                    if (onOpenReportEntry != null) {
                        onOpenReportEntry.accept(row.getItem(), false);
                    }
                }
            });
            return row;
        });
    }

    private void updateTabStyles() {
        btnTabFunctional.getStyleClass().remove("run-mode-tab-active");
        btnTabLoadTesting.getStyleClass().remove("run-mode-tab-active");
        if (showLoadTesting) {
            btnTabLoadTesting.getStyleClass().add("run-mode-tab-active");
        } else {
            btnTabFunctional.getStyleClass().add("run-mode-tab-active");
        }
        if (tblFunctional != null) {
            tblFunctional.setVisible(!showLoadTesting);
            tblFunctional.setManaged(!showLoadTesting);
        }
        if (tblLoadTesting != null) {
            tblLoadTesting.setVisible(showLoadTesting);
            tblLoadTesting.setManaged(showLoadTesting);
        }
    }

    private void applyFilterAndPaginate() {
        filteredEntries.clear();
        String q = txtSearch != null && txtSearch.getText() != null
                ? txtSearch.getText().trim().toLowerCase(Locale.ROOT) : "";

        for (TestRunStorage.Entry e : allLoadedEntries) {
            boolean isFunc = "FUNCTIONAL".equalsIgnoreCase(e.runMode);
            if (showLoadTesting && isFunc) continue;
            if (!showLoadTesting && !isFunc) continue;

            if (!q.isEmpty()) {
                String hay = (e.displayCaseName() + " " + (e.environmentName != null ? e.environmentName : "") + " " + e.timestamp())
                        .toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            filteredEntries.add(e);
        }

        int total = filteredEntries.size();
        int totalPages = Math.max(1, (int) Math.ceil((double) total / pageSize));
        if (currentPage >= totalPages) currentPage = totalPages - 1;
        if (currentPage < 0) currentPage = 0;

        int from = currentPage * pageSize;
        int to = Math.min(total, from + pageSize);
        if (from < to) {
            pageItems.setAll(filteredEntries.subList(from, to));
        } else {
            pageItems.clear();
        }

        lblTotalEntries.setText("Total " + total + " entries");
        btnPrevPage.setDisable(currentPage <= 0);
        btnNextPage.setDisable(currentPage >= totalPages - 1);

        pageButtonsBox.getChildren().clear();
        int startP = Math.max(0, currentPage - 2);
        int endP = Math.min(totalPages - 1, startP + 4);
        for (int p = startP; p <= endP; p++) {
            final int pageIdx = p;
            Button b = new Button(String.valueOf(p + 1));
            if (p == currentPage) {
                b.setStyle("-fx-background-color: rgba(124,58,237,0.22); -fx-border-color: #8b5cf6; -fx-border-radius: 5; -fx-background-radius: 5; -fx-text-fill: #c4b5fd; -fx-font-weight: bold; -fx-padding: 3 9; -fx-cursor: hand;");
            } else {
                b.getStyleClass().add("btn-secondary");
                b.setStyle("-fx-padding: 3 9;");
            }
            b.setOnAction(ev -> {
                currentPage = pageIdx;
                applyFilterAndPaginate();
            });
            pageButtonsBox.getChildren().add(b);
        }
    }
}
