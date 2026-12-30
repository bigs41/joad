package com.loadtest.gui;

import com.loadtest.model.CaseTestDataSet;
import com.loadtest.model.EnvironmentProfile;
import com.loadtest.model.TestCase;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;
import java.util.*;
import java.util.function.Supplier;

/**
 * Per-Case Test Data Manager & Slide-Over Spreadsheet Editor (EchoAPI Screenshots 4 & 5 in Dark Theme).
 */
public class TestDataManagerPane extends StackPane {

    private final Stage ownerStage;
    private final TestCase testCase;
    private final Supplier<List<EnvironmentProfile>> environmentsSupplier;
    private final Runnable onDatasetsChanged;

    private final VBox listViewPane = new VBox(12);
    private final VBox editorViewPane = new VBox(0);

    // List View controls
    private final ObservableList<CaseTestDataSet> pageItems = FXCollections.observableArrayList();
    private TableView<CaseTestDataSet> tblDatasets;
    private Label lblTotalEntries;
    private Button btnPrevPage;
    private Button btnPageNum;
    private Button btnNextPage;
    private ComboBox<String> cmbPageSize;
    private int currentPage = 0;
    private int pageSize = 10;

    // Editor View controls
    private CaseTestDataSet editingDataset;
    private String selectedScope = CaseTestDataSet.DEFAULT_SCOPE;
    private TextField txtDatasetName;
    private VBox envListContainer;
    private Label lblScopeNotice;
    private Button btnCopyDefault;
    private TableView<Map<String, String>> tblVariables;
    private final ObservableList<Map<String, String>> currentScopeRows = FXCollections.observableArrayList();

    public TestDataManagerPane(Stage ownerStage,
                               TestCase testCase,
                               Supplier<List<EnvironmentProfile>> environmentsSupplier,
                               Runnable onDatasetsChanged) {
        this.ownerStage = ownerStage;
        this.testCase = testCase;
        this.environmentsSupplier = environmentsSupplier;
        this.onDatasetsChanged = onDatasetsChanged;

        buildListView();
        buildEditorView();

        this.getChildren().addAll(listViewPane, editorViewPane);
        showListView();
    }

    public void refreshList() {
        List<CaseTestDataSet> all = testCase.getTestDataSets();
        int total = all.size();
        int maxPage = Math.max(0, (total - 1) / pageSize);
        if (currentPage > maxPage) currentPage = maxPage;

        int from = currentPage * pageSize;
        int to = Math.min(total, from + pageSize);
        if (from < to) {
            pageItems.setAll(all.subList(from, to));
        } else {
            pageItems.clear();
        }

        if (lblTotalEntries != null) lblTotalEntries.setText("Total " + total + " entries");
        if (btnPageNum != null) btnPageNum.setText(String.valueOf(currentPage + 1));
        if (btnPrevPage != null) btnPrevPage.setDisable(currentPage <= 0);
        if (btnNextPage != null) btnNextPage.setDisable(currentPage >= maxPage);
        if (tblDatasets != null) tblDatasets.refresh();
    }

    private void showListView() {
        editorViewPane.setVisible(false);
        editorViewPane.setManaged(false);
        listViewPane.setVisible(true);
        listViewPane.setManaged(true);
        refreshList();
    }

    public void openDatasetEditor(CaseTestDataSet dataset) {
        if (dataset == null) return;
        this.editingDataset = dataset;
        this.selectedScope = CaseTestDataSet.DEFAULT_SCOPE;
        if (dataset.getColumns().isEmpty()) {
            dataset.addColumn("employee_id");
        }
        txtDatasetName.setText(dataset.getName());
        rebuildEnvScopeSidebar();
        rebuildSpreadsheetColumnsAndRows();

        listViewPane.setVisible(false);
        listViewPane.setManaged(false);
        editorViewPane.setVisible(true);
        editorViewPane.setManaged(true);
    }

    private void buildListView() {
        listViewPane.setPadding(new Insets(14, 20, 14, 20));

        HBox topActions = new HBox(10);
        topActions.setAlignment(Pos.CENTER_RIGHT);
        Label lblHint = new Label("Bind parameterized CSV / variable datasets specifically to \"" + testCase.getName() + "\"");
        lblHint.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnCreate = new Button("+ Create");
        btnCreate.getStyleClass().add("btn-purple");
        btnCreate.setOnAction(e -> {
            CaseTestDataSet ds = new CaseTestDataSet("Unnamed Test Data");
            ds.addColumn("employee_id");
            Map<String, String> firstRow = new LinkedHashMap<>();
            firstRow.put("employee_id", "");
            ds.getRows().add(firstRow);
            testCase.getTestDataSets().add(ds);
            if (testCase.getRunConfig().getTestDataId() == null || testCase.getRunConfig().getTestDataId().isBlank()) {
                testCase.getRunConfig().setTestDataId(ds.getId());
            }
            notifyChanged();
            openDatasetEditor(ds);
        });
        topActions.getChildren().addAll(lblHint, spacer, btnCreate);

        tblDatasets = new TableView<>(pageItems);
        tblDatasets.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tblDatasets.setPlaceholder(new Label("No Test Data created for this case yet. Click '+ Create' to add variables."));
        VBox.setVgrow(tblDatasets, Priority.ALWAYS);

        TableColumn<CaseTestDataSet, String> colName = new TableColumn<>("Data Name");
        colName.setCellValueFactory(d -> {
            CaseTestDataSet ds = d.getValue();
            int cols = ds.getColumns() != null ? ds.getColumns().size() : 0;
            int rows = ds.getRows() != null ? ds.getRows().size() : 0;
            return new SimpleStringProperty(ds.getName() + "   (" + cols + " vars · " + rows + " rows)");
        });
        colName.setMaxWidth(1f * Integer.MAX_VALUE * 50);

        TableColumn<CaseTestDataSet, String> colCreated = new TableColumn<>("Created at");
        colCreated.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getCreatedAt()));
        colCreated.setMaxWidth(1f * Integer.MAX_VALUE * 30);

        TableColumn<CaseTestDataSet, String> colOp = new TableColumn<>("Operation");
        colOp.setCellValueFactory(d -> new SimpleStringProperty(""));
        colOp.setMaxWidth(1f * Integer.MAX_VALUE * 20);
        colOp.setCellFactory(col -> new TableCell<>() {
            private final Button btnEdit = new Button("Edit");
            private final Button btnDel = new Button("Delete");
            private final HBox box = new HBox(8, btnEdit, new Label("|"), btnDel);
            {
                box.setAlignment(Pos.CENTER_LEFT);
                btnEdit.setStyle("-fx-background-color: transparent; -fx-text-fill: #a78bfa; -fx-font-weight: bold; -fx-padding: 2 4; -fx-cursor: hand;");
                btnDel.setStyle("-fx-background-color: transparent; -fx-text-fill: #f87171; -fx-font-weight: bold; -fx-padding: 2 4; -fx-cursor: hand;");
                btnEdit.setOnAction(e -> {
                    CaseTestDataSet item = getTableView().getItems().get(getIndex());
                    openDatasetEditor(item);
                });
                btnDel.setOnAction(e -> {
                    CaseTestDataSet item = getTableView().getItems().get(getIndex());
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                            "Delete test dataset \"" + item.getName() + "\"?", ButtonType.OK, ButtonType.CANCEL);
                    confirm.setHeaderText(null);
                    confirm.showAndWait().ifPresent(b -> {
                        if (b == ButtonType.OK) {
                            testCase.getTestDataSets().remove(item);
                            if (item.getId().equals(testCase.getRunConfig().getTestDataId())) {
                                testCase.getRunConfig().setTestDataId("");
                            }
                            notifyChanged();
                            refreshList();
                        }
                    });
                });
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : box);
            }
        });

        tblDatasets.getColumns().addAll(colName, colCreated, colOp);
        tblDatasets.setRowFactory(tv -> {
            TableRow<CaseTestDataSet> row = new TableRow<>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openDatasetEditor(row.getItem());
                }
            });
            return row;
        });

        // Pagination Footer matching Screenshot 4
        HBox footer = new HBox(10);
        footer.setAlignment(Pos.CENTER);
        footer.setPadding(new Insets(6, 0, 2, 0));

        lblTotalEntries = new Label("Total 0 entries");
        lblTotalEntries.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        btnPrevPage = new Button("<");
        btnPrevPage.getStyleClass().add("btn-secondary");
        btnPrevPage.setOnAction(e -> {
            if (currentPage > 0) {
                currentPage--;
                refreshList();
            }
        });

        btnPageNum = new Button("1");
        btnPageNum.setStyle("-fx-background-color: rgba(124,58,237,0.2); -fx-border-color: #8b5cf6; -fx-border-radius: 5; -fx-background-radius: 5; -fx-text-fill: #c4b5fd; -fx-font-weight: bold; -fx-padding: 4 10;");

        btnNextPage = new Button(">");
        btnNextPage.getStyleClass().add("btn-secondary");
        btnNextPage.setOnAction(e -> {
            currentPage++;
            refreshList();
        });

        cmbPageSize = new ComboBox<>(FXCollections.observableArrayList("10 / page", "20 / page", "50 / page"));
        cmbPageSize.setValue("10 / page");
        cmbPageSize.setOnAction(e -> {
            String v = cmbPageSize.getValue();
            if (v != null && v.startsWith("20")) pageSize = 20;
            else if (v != null && v.startsWith("50")) pageSize = 50;
            else pageSize = 10;
            currentPage = 0;
            refreshList();
        });

        footer.getChildren().addAll(lblTotalEntries, btnPrevPage, btnPageNum, btnNextPage, cmbPageSize);

        listViewPane.getChildren().addAll(topActions, tblDatasets, footer);
    }

    private void buildEditorView() {
        editorViewPane.getStyleClass().add("overlay-drawer-pane");

        // Top close header: [ × Test Data ]
        HBox closeBar = new HBox(10);
        closeBar.getStyleClass().add("overlay-top-bar");
        closeBar.setAlignment(Pos.CENTER_LEFT);

        Button btnClose = new Button("✕   Test Data");
        btnClose.getStyleClass().add("overlay-close-btn");
        btnClose.setOnAction(e -> {
            commitDatasetEdits();
            showListView();
        });
        closeBar.getChildren().add(btnClose);

        // Info banner
        VBox bodyBox = new VBox(12);
        bodyBox.setPadding(new Insets(14, 20, 16, 20));
        VBox.setVgrow(bodyBox, Priority.ALWAYS);

        Label infoBanner = new Label(
                "Each test dataset can contain multiple variables. During automated test execution, the corresponding values will be read where ${var} or {{var}} is used. " +
                "(Variable priority: post-script / extractor variables > test data variables > environment variables)");
        infoBanner.setWrapText(true);
        infoBanner.setStyle("-fx-background-color: #191f2e; -fx-text-fill: #94a3b8; -fx-padding: 8 12; -fx-background-radius: 6; -fx-border-color: #283149; -fx-border-radius: 6; -fx-font-size: 11.5px;");

        // Dataset Name & Save Button Row
        HBox nameRow = new HBox(12);
        nameRow.setAlignment(Pos.CENTER_LEFT);

        txtDatasetName = new TextField();
        txtDatasetName.setPromptText("Dataset Name (e.g. Unnamed Test Data)");
        txtDatasetName.setPrefWidth(320);
        txtDatasetName.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        Region nameSpacer = new Region();
        HBox.setHgrow(nameSpacer, Priority.ALWAYS);

        Button btnSaveData = new Button("Save Test Data");
        btnSaveData.getStyleClass().add("btn-purple");
        btnSaveData.setOnAction(e -> {
            commitDatasetEdits();
            showListView();
        });
        nameRow.getChildren().addAll(txtDatasetName, nameSpacer, btnSaveData);

        // Main Split: Left Environment Scopes | Right Spreadsheet
        HBox splitArea = new HBox(16);
        VBox.setVgrow(splitArea, Priority.ALWAYS);

        envListContainer = new VBox(4);
        envListContainer.setPrefWidth(185);
        envListContainer.setMinWidth(170);
        envListContainer.setPadding(new Insets(8));
        envListContainer.setStyle("-fx-background-color: #161a26; -fx-border-color: #262d40; -fx-border-radius: 8; -fx-background-radius: 8;");

        // Right toolbar + table
        VBox rightArea = new VBox(10);
        HBox.setHgrow(rightArea, Priority.ALWAYS);

        HBox toolRow = new HBox(8);
        toolRow.setAlignment(Pos.CENTER_LEFT);

        Button btnAddRow = new Button("➕ Add Row");
        btnAddRow.getStyleClass().add("btn-pill-tool");
        btnAddRow.setOnAction(e -> handleAddRow());

        Button btnAddCol = new Button("➕ Add Column");
        btnAddCol.getStyleClass().add("btn-pill-tool");
        btnAddCol.setOnAction(e -> handleAddColumn());

        Button btnBatchEdit = new Button("✏ Batch Edit (CSV)");
        btnBatchEdit.getStyleClass().add("btn-pill-tool");
        btnBatchEdit.setOnAction(e -> handleBatchEditCsv());

        Button btnImportCsv = new Button("📥 Import Overwrite (CSV)");
        btnImportCsv.getStyleClass().add("btn-pill-tool");
        btnImportCsv.setOnAction(e -> handleImportOverwriteCsv());

        btnCopyDefault = new Button("📋 Copy Default Rows");
        btnCopyDefault.getStyleClass().add("btn-pill-tool");
        btnCopyDefault.setOnAction(e -> {
            if (editingDataset == null || CaseTestDataSet.DEFAULT_SCOPE.equals(selectedScope)) return;
            List<Map<String, String>> copied = new ArrayList<>();
            for (Map<String, String> src : editingDataset.getRows()) {
                copied.add(new LinkedHashMap<>(src));
            }
            editingDataset.getMutableRowsForScope(selectedScope).clear();
            editingDataset.getMutableRowsForScope(selectedScope).addAll(copied);
            rebuildSpreadsheetColumnsAndRows();
            notifyChanged();
        });

        toolRow.getChildren().addAll(btnAddRow, btnAddCol, btnBatchEdit, btnImportCsv, btnCopyDefault);

        lblScopeNotice = new Label("Notice: Test data rows are mapped to Virtual Users / Loops sequentially. Right-click a column header to rename or delete it.");
        lblScopeNotice.setWrapText(true);
        lblScopeNotice.setStyle("-fx-background-color: rgba(245, 158, 11, 0.10); -fx-text-fill: #fbbf24; -fx-border-color: rgba(245, 158, 11, 0.28); -fx-border-radius: 6; -fx-background-radius: 6; -fx-padding: 7 12; -fx-font-size: 11.5px;");

        tblVariables = new TableView<>(currentScopeRows);
        tblVariables.setEditable(true);
        tblVariables.setPlaceholder(new Label("No rows in this scope yet. Click '+ Add Row' or 'Import Overwrite (CSV)'."));
        VBox.setVgrow(tblVariables, Priority.ALWAYS);

        rightArea.getChildren().addAll(toolRow, lblScopeNotice, tblVariables);
        splitArea.getChildren().addAll(envListContainer, rightArea);

        bodyBox.getChildren().addAll(infoBanner, nameRow, splitArea);
        editorViewPane.getChildren().addAll(closeBar, bodyBox);
    }

    private void rebuildEnvScopeSidebar() {
        envListContainer.getChildren().clear();
        addScopeButton("Default Environment", CaseTestDataSet.DEFAULT_SCOPE);
        List<EnvironmentProfile> envs = environmentsSupplier != null ? environmentsSupplier.get() : Collections.emptyList();
        if (envs != null) {
            for (EnvironmentProfile env : envs) {
                if (env.getName() != null && !env.getName().isBlank()) {
                    addScopeButton(env.getName(), env.getName());
                }
            }
        }
    }

    private void addScopeButton(String label, String scopeKey) {
        Button btn = new Button(label);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.getStyleClass().add("sidebar-nav-btn");
        if (scopeKey.equals(selectedScope)) {
            btn.getStyleClass().add("sidebar-nav-btn-active");
        }
        btn.setOnAction(e -> {
            syncCurrentRowsBackToDataset();
            selectedScope = scopeKey;
            rebuildEnvScopeSidebar();
            rebuildSpreadsheetColumnsAndRows();
        });
        envListContainer.getChildren().add(btn);
    }

    private void rebuildSpreadsheetColumnsAndRows() {
        if (editingDataset == null) return;
        boolean isDefault = CaseTestDataSet.DEFAULT_SCOPE.equals(selectedScope);
        btnCopyDefault.setVisible(!isDefault);
        btnCopyDefault.setManaged(!isDefault);

        List<Map<String, String>> backing = editingDataset.getMutableRowsForScope(selectedScope);
        if (!isDefault && backing.isEmpty()) {
            lblScopeNotice.setText("Environment '" + selectedScope + "' currently has 0 override rows (it will automatically fall back to Default Environment rows unless you add override rows here).");
        } else {
            lblScopeNotice.setText("Notice: Test data supports fixed values and dynamic variables. Right-click a column header to Rename or Delete a variable column.");
        }

        tblVariables.getColumns().clear();

        // Index column
        TableColumn<Map<String, String>, String> colIdx = new TableColumn<>("#");
        colIdx.setPrefWidth(46);
        colIdx.setSortable(false);
        colIdx.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(currentScopeRows.indexOf(d.getValue()) + 1)));
        colIdx.setStyle("-fx-alignment: CENTER; -fx-text-fill: #64748b;");
        tblVariables.getColumns().add(colIdx);

        for (String colName : new ArrayList<>(editingDataset.getColumns())) {
            TableColumn<Map<String, String>, String> col = new TableColumn<>(colName);
            col.setPrefWidth(190);
            col.setSortable(false);
            col.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getOrDefault(colName, "")));
            col.setCellFactory(tc -> new TableCell<>() {
                private final TextField editor = new TextField();
                {
                    editor.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: #f1f5f9; -fx-padding: 3 6;");
                    editor.focusedProperty().addListener((obs, wasFocused, isNowFocused) -> {
                        if (isNowFocused) {
                            editor.setStyle("-fx-background-color: #0f172a; -fx-border-color: #8b5cf6; -fx-border-radius: 4; -fx-background-radius: 4; -fx-text-fill: #ffffff; -fx-padding: 3 6;");
                        } else {
                            editor.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: #f1f5f9; -fx-padding: 3 6;");
                            commitVal();
                        }
                    });
                    editor.setOnAction(e -> commitVal());
                }

                private void commitVal() {
                    int idx = getIndex();
                    if (idx >= 0 && idx < getTableView().getItems().size()) {
                        Map<String, String> rowMap = getTableView().getItems().get(idx);
                        rowMap.put(colName, editor.getText() == null ? "" : editor.getText());
                        syncCurrentRowsBackToDataset();
                    }
                }

                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty) {
                        setGraphic(null);
                    } else {
                        editor.setText(item == null ? "" : item);
                        setGraphic(editor);
                    }
                }
            });

            // Context menu on column header to rename or delete column
            ContextMenu colMenu = new ContextMenu();
            MenuItem miRename = new MenuItem("✏ Rename Column '" + colName + "'");
            miRename.setOnAction(e -> {
                TextInputDialog dlg = new TextInputDialog(colName);
                dlg.setTitle("Rename Variable Column");
                dlg.setHeaderText("Rename variable column '" + colName + "'");
                dlg.setContentText("Variable Name:");
                dlg.showAndWait().ifPresent(newName -> {
                    String trimmed = newName.trim();
                    if (!trimmed.isEmpty() && !trimmed.equals(colName)) {
                        syncCurrentRowsBackToDataset();
                        int idx = editingDataset.getColumns().indexOf(colName);
                        if (idx >= 0 && !editingDataset.getColumns().contains(trimmed)) {
                            editingDataset.getColumns().set(idx, trimmed);
                            renameKeyInRows(editingDataset.getRows(), colName, trimmed);
                            editingDataset.getEnvRows().values().forEach(r -> renameKeyInRows(r, colName, trimmed));
                            rebuildSpreadsheetColumnsAndRows();
                            notifyChanged();
                        }
                    }
                });
            });
            MenuItem miDelete = new MenuItem("🗑 Delete Column '" + colName + "'");
            miDelete.setOnAction(e -> {
                syncCurrentRowsBackToDataset();
                editingDataset.removeColumn(colName);
                rebuildSpreadsheetColumnsAndRows();
                notifyChanged();
            });
            colMenu.getItems().addAll(miRename, miDelete);
            col.setContextMenu(colMenu);

            tblVariables.getColumns().add(col);
        }

        // Delete row column (matching Screenshot 5 trash icon)
        TableColumn<Map<String, String>, String> colTrash = new TableColumn<>("");
        colTrash.setPrefWidth(56);
        colTrash.setSortable(false);
        colTrash.setCellValueFactory(d -> new SimpleStringProperty(""));
        colTrash.setCellFactory(tc -> new TableCell<>() {
            private final Button btnTrash = new Button("🗑");
            {
                btnTrash.setStyle("-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-cursor: hand; -fx-padding: 2 6;");
                btnTrash.setOnMouseEntered(e -> btnTrash.setStyle("-fx-background-color: rgba(239,68,68,0.16); -fx-text-fill: #f87171; -fx-background-radius: 4; -fx-cursor: hand; -fx-padding: 2 6;"));
                btnTrash.setOnMouseExited(e -> btnTrash.setStyle("-fx-background-color: transparent; -fx-text-fill: #94a3b8; -fx-cursor: hand; -fx-padding: 2 6;"));
                btnTrash.setOnAction(e -> {
                    int idx = getIndex();
                    if (idx >= 0 && idx < currentScopeRows.size()) {
                        currentScopeRows.remove(idx);
                        syncCurrentRowsBackToDataset();
                        tblVariables.refresh();
                        notifyChanged();
                    }
                });
            }

            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnTrash);
                setAlignment(Pos.CENTER);
            }
        });
        tblVariables.getColumns().add(colTrash);

        currentScopeRows.setAll(backing);
    }

    private void renameKeyInRows(List<Map<String, String>> rows, String oldKey, String newKey) {
        if (rows == null) return;
        for (Map<String, String> row : rows) {
            if (row.containsKey(oldKey)) {
                String v = row.remove(oldKey);
                row.put(newKey, v);
            }
        }
    }

    private void handleAddRow() {
        if (editingDataset == null) return;
        if (editingDataset.getColumns().isEmpty()) {
            editingDataset.addColumn("var1");
            rebuildSpreadsheetColumnsAndRows();
        }
        Map<String, String> row = new LinkedHashMap<>();
        for (String c : editingDataset.getColumns()) {
            row.put(c, "");
        }
        currentScopeRows.add(row);
        syncCurrentRowsBackToDataset();
        notifyChanged();
    }

    private void handleAddColumn() {
        if (editingDataset == null) return;
        TextInputDialog dlg = new TextInputDialog("var_" + (editingDataset.getColumns().size() + 1));
        dlg.initOwner(ownerStage);
        dlg.setTitle("Add Variable Column");
        dlg.setHeaderText("Add a new variable column to " + editingDataset.getName());
        dlg.setContentText("Variable Name (used as ${name} or {{name}}):");
        dlg.showAndWait().ifPresent(colName -> {
            String trimmed = colName.trim();
            if (!trimmed.isEmpty()) {
                syncCurrentRowsBackToDataset();
                editingDataset.addColumn(trimmed);
                rebuildSpreadsheetColumnsAndRows();
                notifyChanged();
            }
        });
    }

    private void handleBatchEditCsv() {
        if (editingDataset == null) return;
        syncCurrentRowsBackToDataset();
        Dialog<ButtonType> dlg = new Dialog<>();
        dlg.initOwner(ownerStage);
        if (ownerStage != null && ownerStage.getScene() != null) {
            dlg.getDialogPane().getStylesheets().addAll(ownerStage.getScene().getStylesheets());
        }
        dlg.setTitle("Batch Edit Test Data (CSV)");
        dlg.setHeaderText("First line is variable names (comma-separated). Subsequent lines are data rows for: "
                + (CaseTestDataSet.DEFAULT_SCOPE.equals(selectedScope) ? "Default Environment" : selectedScope));

        TextArea area = new TextArea(editingDataset.exportToCsvText(selectedScope));
        area.setPrefSize(680, 380);
        area.setStyle("-fx-font-family: Consolas, monospace; -fx-font-size: 12.5px;");

        VBox box = new VBox(8, new Label("CSV Content:"), area);
        dlg.getDialogPane().setContent(box);
        dlg.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dlg.showAndWait().ifPresent(b -> {
            if (b == ButtonType.OK) {
                try {
                    editingDataset.importFromCsvText(area.getText(), selectedScope);
                    rebuildSpreadsheetColumnsAndRows();
                    notifyChanged();
                } catch (Exception ex) {
                    Alert a = new Alert(Alert.AlertType.ERROR, "Failed to parse CSV: " + ex.getMessage());
                    a.showAndWait();
                }
            }
        });
    }

    private void handleImportOverwriteCsv() {
        if (editingDataset == null) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import Overwrite CSV into Test Data");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv", "*.*"));
        File f = chooser.showOpenDialog(ownerStage);
        if (f != null && f.exists()) {
            try {
                editingDataset.importFromCsvFile(f, selectedScope);
                if ("Unnamed Test Data".equals(editingDataset.getName())) {
                    String baseName = f.getName().replaceFirst("[.][^.]+$", "");
                    editingDataset.setName(baseName);
                    txtDatasetName.setText(baseName);
                }
                rebuildSpreadsheetColumnsAndRows();
                notifyChanged();
            } catch (Exception ex) {
                Alert a = new Alert(Alert.AlertType.ERROR, "Failed to import CSV: " + ex.getMessage());
                a.showAndWait();
            }
        }
    }

    private void syncCurrentRowsBackToDataset() {
        if (editingDataset == null) return;
        List<Map<String, String>> target = editingDataset.getMutableRowsForScope(selectedScope);
        target.clear();
        for (Map<String, String> r : currentScopeRows) {
            target.add(new LinkedHashMap<>(r));
        }
    }

    private void commitDatasetEdits() {
        if (editingDataset == null) return;
        String name = txtDatasetName.getText();
        if (name != null && !name.trim().isEmpty()) {
            editingDataset.setName(name.trim());
        }
        syncCurrentRowsBackToDataset();
        notifyChanged();
    }

    private void notifyChanged() {
        if (onDatasetsChanged != null) {
            onDatasetsChanged.run();
        }
    }
}
