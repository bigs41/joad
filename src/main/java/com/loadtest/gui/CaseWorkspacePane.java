package com.loadtest.gui;

import com.loadtest.model.*;
import com.loadtest.util.TestRunStorage;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import java.io.File;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Per-Case Workspace Tab Content matching EchoAPI / Apidog Screenshots 1, 2, 4, 5, 6, 7 in Dark Theme.
 * Hosts [ Steps | Test Data | Report ] views plus slide-over overlays (× Edit API, × Test Results).
 */
public class CaseWorkspacePane extends StackPane {

    private final Stage ownerStage;
    private final TestCase testCase;
    private final Supplier<List<EnvironmentProfile>> environmentsSupplier;
    private final Supplier<String> defaultActiveEnvSupplier;
    private final Runnable onManageEnvironments;
    private final BiConsumer<TestCase, TestStep> onEditStep;
    private final BiConsumer<TestCase, List<TestStep>> onImportCurlStep;
    private final Consumer<TestCase> onRunCase;
    private final Runnable onStopRun;
    private final BooleanSupplier isAnyRunningSupplier;
    private final Supplier<String> runningCaseIdSupplier;
    private final BiConsumer<TestRunStorage.Entry, Boolean> onOpenReportEntry;
    private final Runnable onCaseChanged;
    private final Runnable onExplicitSave;

    // Base Layout & Sub-navigation
    private final BorderPane basePane = new BorderPane();
    private Button btnSubSteps;
    private Button btnSubTestData;
    private Button btnSubReport;

    private Node stepsSubView;
    private TestDataManagerPane testDataSubView;
    private CaseReportPane reportSubView;
    private StackPane subViewContentStack;

    // Steps View controls
    private TextField txtCaseTitle;
    private FlowPane tagsFlowPane;
    private VBox stepsCardListBox;
    private final Set<String> collapsedConditions = new HashSet<>();
    private List<TestStep> draggedSiblings;
    private int draggedStepIndex = -1;

    // Run Config Panel controls
    private VBox runConfigSubView;
    private Node apiEditor;
    private Runnable onCloseApiEditor;

    private Button btnModeFunctional;
    private Button btnModePerformance;
    private VBox boxFunctionalSettings;
    private VBox boxPerformanceSettings;

    private ComboBox<String> cmbEnv;
    private Label lblEnvBaseUrlHint;
    private HBox rowRecycleCsv;
    private StackPane swRecycleCsv;
    private ComboBox<TestDataOption> cmbTestData;
    private boolean updatingCombos = false;
    private boolean updatingControls = false;
    private String activeSubTab = "STEPS";

    // Functional fields
    private TextField txtFuncLoops;
    private TextField txtFuncInterval;
    private StackPane swSandbox;
    private StackPane swContinueError;

    // Performance fields
    private ComboBox<String> cmbLoadProfile;
    private TextField txtPerfVus;
    private Label lblPerfSecondParam;
    private TextField txtPerfDurationOrLoops;
    private VBox boxRampUpRow;
    private TextField txtPerfRampUp;
    private Canvas pressureCanvas;

    private Button btnRunCase;
    private Button btnSaveCase;

    // Active overlay tracking (e.g. × Edit API or × Test Results)
    private Node activeOverlayNode;

    private static class TestDataOption {
        final String id;
        final String label;

        TestDataOption(String id, String label) {
            this.id = id == null ? "" : id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }

    public CaseWorkspacePane(Stage ownerStage,
                             TestCase testCase,
                             Supplier<List<EnvironmentProfile>> environmentsSupplier,
                             Supplier<String> defaultActiveEnvSupplier,
                             Runnable onManageEnvironments,
                             BiConsumer<TestCase, TestStep> onEditStep,
                             BiConsumer<TestCase, List<TestStep>> onImportCurlStep,
                             Consumer<TestCase> onRunCase,
                             Runnable onStopRun,
                             BooleanSupplier isAnyRunningSupplier,
                             Supplier<String> runningCaseIdSupplier,
                             BiConsumer<TestRunStorage.Entry, Boolean> onOpenReportEntry,
                             Runnable onCaseChanged,
                             Runnable onExplicitSave) {
        this.ownerStage = ownerStage;
        this.testCase = testCase;
        this.environmentsSupplier = environmentsSupplier;
        this.defaultActiveEnvSupplier = defaultActiveEnvSupplier;
        this.onManageEnvironments = onManageEnvironments;
        this.onEditStep = onEditStep;
        this.onImportCurlStep = onImportCurlStep;
        this.onRunCase = onRunCase;
        this.onStopRun = onStopRun;
        this.isAnyRunningSupplier = isAnyRunningSupplier;
        this.runningCaseIdSupplier = runningCaseIdSupplier;
        this.onOpenReportEntry = onOpenReportEntry;
        this.onCaseChanged = onCaseChanged;
        this.onExplicitSave = onExplicitSave;

        buildBaseUI();
        this.getChildren().add(basePane);
        refreshAll();
    }

    public TestCase getTestCase() {
        return testCase;
    }

    public void showOverlay(Node overlayNode) {
        closeOverlay();
        if (overlayNode == null) return;
        if (overlayNode.getParent() instanceof Pane prevParent && prevParent != this) {
            prevParent.getChildren().remove(overlayNode);
        }
        this.activeOverlayNode = overlayNode;
        if (!this.getChildren().contains(overlayNode)) {
            this.getChildren().add(overlayNode);
        }
    }

    public void closeOverlay() {
        if (activeOverlayNode != null) {
            this.getChildren().remove(activeOverlayNode);
            activeOverlayNode = null;
        }
    }

    public boolean hasOverlay() {
        return activeOverlayNode != null;
    }

    public boolean isStepsSubTabActive() {
        return "STEPS".equalsIgnoreCase(activeSubTab);
    }

    public void ensureStepsSynced() {
        if (stepsCardListBox == null) return;
        int expected = testCase.getSteps().size();
        int actualCards = 0;
        for (Node n : stepsCardListBox.getChildren()) {
            if (n.getStyleClass().contains("step-card-container")) actualCards++;
        }
        if (actualCards != expected) {
            refreshStepsCards();
        }
    }

    private TestDataManagerPane ensureTestDataSubView() {
        if (testDataSubView == null) {
            testDataSubView = new TestDataManagerPane(
                    ownerStage,
                    testCase,
                    environmentsSupplier,
                    this::refreshEnvironmentAndDataCombos
            );
            subViewContentStack.getChildren().add(testDataSubView);
        }
        return testDataSubView;
    }

    private CaseReportPane ensureReportSubView() {
        if (reportSubView == null) {
            reportSubView = new CaseReportPane(testCase, onOpenReportEntry);
            subViewContentStack.getChildren().add(reportSubView);
        }
        return reportSubView;
    }

    public void showApiEditor(Node editor, Runnable onClose) {
        switchToSubTab("STEPS");
        apiEditor = editor;
        onCloseApiEditor = onClose;
        stepsSubView.setVisible(false);
        stepsSubView.setManaged(false);
        subViewContentStack.getChildren().add(editor);
    }

    public void hideApiEditor() {
        if (apiEditor == null) return;
        subViewContentStack.getChildren().remove(apiEditor);
        apiEditor = null;
        onCloseApiEditor = null;
        stepsSubView.setVisible(true);
        stepsSubView.setManaged(true);
    }

    public void switchToSubTab(String subTab) {
        if (onCloseApiEditor != null) onCloseApiEditor.run();
        closeOverlay();
        btnSubSteps.getStyleClass().remove("case-subnav-btn-active");
        btnSubTestData.getStyleClass().remove("case-subnav-btn-active");
        btnSubReport.getStyleClass().remove("case-subnav-btn-active");
        btnModeFunctional.getStyleClass().remove("case-subnav-btn-active");
        btnModePerformance.getStyleClass().remove("case-subnav-btn-active");
        runConfigSubView.setVisible(false);
        runConfigSubView.setManaged(false);

        stepsSubView.setVisible(false);
        stepsSubView.setManaged(false);
        if (testDataSubView != null) {
            testDataSubView.setVisible(false);
            testDataSubView.setManaged(false);
        }
        if (reportSubView != null) {
            reportSubView.setVisible(false);
            reportSubView.setManaged(false);
        }

        if ("TEST_DATA".equalsIgnoreCase(subTab)) {
            activeSubTab = "TEST_DATA";
            btnSubTestData.getStyleClass().add("case-subnav-btn-active");
            TestDataManagerPane td = ensureTestDataSubView();
            td.setVisible(true);
            td.setManaged(true);
            td.refreshList();
        } else if ("REPORT".equalsIgnoreCase(subTab)) {
            activeSubTab = "REPORT";
            btnSubReport.getStyleClass().add("case-subnav-btn-active");
            CaseReportPane rp = ensureReportSubView();
            rp.setVisible(true);
            rp.setManaged(true);
            boolean isPerf = "PERFORMANCE".equalsIgnoreCase(testCase.getRunConfig().getActiveRunTab());
            rp.selectModeTab(isPerf);
            rp.reloadReportsAsync();
        } else if ("FUNCTIONAL".equals(subTab) || "PERFORMANCE".equals(subTab)) {
            activeSubTab = subTab;
            testCase.getRunConfig().setActiveRunTab(subTab);
            updateRunModeTabsUI();
            runConfigSubView.setVisible(true);
            runConfigSubView.setManaged(true);
            refreshEnvironmentAndDataCombos();
            updateRunButtonState();
            if (onCaseChanged != null) onCaseChanged.run();
        } else {
            activeSubTab = "STEPS";
            btnSubSteps.getStyleClass().add("case-subnav-btn-active");
            stepsSubView.setVisible(true);
            stepsSubView.setManaged(true);
            refreshStepsCards();
            refreshEnvironmentAndDataCombos();
        }
    }

    public void refreshReportsIfLoaded() {
        if (reportSubView != null) {
            reportSubView.reloadReportsAsync();
        }
    }

    public void refreshAll() {
        boolean prev = updatingControls;
        updatingControls = true;
        try {
            if (txtCaseTitle != null && !txtCaseTitle.isFocused()) {
                txtCaseTitle.setText(testCase.getName());
            }
            rebuildTagsUI();
            refreshStepsCards();
            refreshEnvironmentAndDataCombos();
            loadRunConfigToControls();
            updateRunButtonState();
        } finally {
            updatingControls = prev;
        }
    }

    public void updateRunButtonState() {
        if (btnRunCase == null) return;
        boolean anyRunning = isAnyRunningSupplier != null && isAnyRunningSupplier.getAsBoolean();
        String runningCaseId = runningCaseIdSupplier != null ? runningCaseIdSupplier.get() : null;
        boolean thisCaseRunning = anyRunning && runningCaseId != null && runningCaseId.equals(testCase.getId());

        if (thisCaseRunning) {
            btnRunCase.setText("⏹  Stop");
            btnRunCase.getStyleClass().removeAll("btn-run-case");
            if (!btnRunCase.getStyleClass().contains("btn-danger")) {
                btnRunCase.getStyleClass().add("btn-danger");
            }
            btnRunCase.setDisable(false);
        } else {
            btnRunCase.setText("▶  Run");
            btnRunCase.getStyleClass().removeAll("btn-danger");
            if (!btnRunCase.getStyleClass().contains("btn-run-case")) {
                btnRunCase.getStyleClass().add("btn-run-case");
            }
            btnRunCase.setDisable(anyRunning);
        }
    }

    private void buildBaseUI() {
        // Top Sub-Navigation Bar: [ Steps ] [ Test Data ] [ Report ]
        HBox topSubBar = new HBox(12);
        topSubBar.setAlignment(Pos.CENTER_LEFT);
        topSubBar.setPadding(new Insets(10, 20, 6, 20));

        HBox segBar = new HBox(2);
        segBar.getStyleClass().add("case-subnav-bar");
        segBar.setAlignment(Pos.CENTER_LEFT);

        btnSubSteps = new Button("Steps");
        btnSubSteps.getStyleClass().add("case-subnav-btn");
        btnSubSteps.setOnAction(e -> switchToSubTab("STEPS"));

        btnSubTestData = new Button("Test Data (CSV)");
        btnSubTestData.getStyleClass().add("case-subnav-btn");
        btnSubTestData.setOnAction(e -> switchToSubTab("TEST_DATA"));

        btnSubReport = new Button("Report");
        btnSubReport.getStyleClass().add("case-subnav-btn");
        btnSubReport.setOnAction(e -> switchToSubTab("REPORT"));

        btnModeFunctional = new Button("Functional");
        btnModeFunctional.getStyleClass().add("case-subnav-btn");
        btnModeFunctional.setOnAction(e -> switchToSubTab("FUNCTIONAL"));

        btnModePerformance = new Button("Performance (Beta)");
        btnModePerformance.getStyleClass().add("case-subnav-btn");
        btnModePerformance.setOnAction(e -> switchToSubTab("PERFORMANCE"));

        segBar.getChildren().addAll(btnSubSteps, btnModeFunctional, btnModePerformance, btnSubTestData, btnSubReport);
        topSubBar.getChildren().add(segBar);

        basePane.setTop(topSubBar);

        // Build Steps view immediately; lazily build Test Data & Report views on demand
        stepsSubView = buildStepsSubView();
        runConfigSubView = buildRunConfigSubView();
        runConfigSubView.setVisible(false);
        runConfigSubView.setManaged(false);
        subViewContentStack = new StackPane(stepsSubView, runConfigSubView);
        basePane.setCenter(subViewContentStack);

        activeSubTab = "STEPS";
        btnSubSteps.getStyleClass().add("case-subnav-btn-active");
        stepsSubView.setVisible(true);
        stepsSubView.setManaged(true);
    }

    private Node buildStepsSubView() {
        VBox centerStepsArea = new VBox(12);
        centerStepsArea.setPadding(new Insets(8, 16, 16, 20));

        // Case Title & + Add Tag Row
        HBox titleRow = new HBox(10);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        txtCaseTitle = new TextField(testCase.getName());
        txtCaseTitle.setPromptText("Test Case Name");
        txtCaseTitle.setPrefWidth(320);
        txtCaseTitle.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: #f8fafc; -fx-font-size: 18px; -fx-font-weight: bold; -fx-padding: 2 6 2 0;");
        txtCaseTitle.focusedProperty().addListener((obs, oldF, newF) -> {
            if (newF) {
                txtCaseTitle.setStyle("-fx-background-color: #181c28; -fx-border-color: #8b5cf6; -fx-border-radius: 6; -fx-background-radius: 6; -fx-text-fill: #ffffff; -fx-font-size: 18px; -fx-font-weight: bold; -fx-padding: 2 8;");
            } else {
                txtCaseTitle.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: #f8fafc; -fx-font-size: 18px; -fx-font-weight: bold; -fx-padding: 2 6 2 0;");
                String val = txtCaseTitle.getText();
                if (val != null && !val.trim().isEmpty()) {
                    testCase.setName(val.trim());
                    if (onCaseChanged != null) onCaseChanged.run();
                } else {
                    txtCaseTitle.setText(testCase.getName());
                }
            }
        });
        txtCaseTitle.setOnAction(e -> centerStepsArea.requestFocus());

        tagsFlowPane = new FlowPane(6, 4);
        tagsFlowPane.setAlignment(Pos.CENTER_LEFT);

        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);

        Button btnAddTag = new Button("🏷 + Add Tag");
        btnAddTag.getStyleClass().add("btn-pill-tool");
        btnAddTag.setOnAction(e -> {
            TextInputDialog dlg = new TextInputDialog();
            dlg.initOwner(ownerStage);
            dlg.setTitle("Add Tag");
            dlg.setHeaderText("Add a tag to Test Case '" + testCase.getName() + "'");
            dlg.setContentText("Tag:");
            dlg.showAndWait().ifPresent(tag -> {
                String t = tag.trim();
                if (!t.isEmpty() && !testCase.getTags().contains(t)) {
                    testCase.getTags().add(t);
                    rebuildTagsUI();
                    if (onCaseChanged != null) onCaseChanged.run();
                }
            });
        });

        titleRow.getChildren().addAll(txtCaseTitle, tagsFlowPane, titleSpacer, btnAddTag);

        // Scrollable Step Cards + "+ Add Steps" button
        VBox scrollContent = new VBox(8);
        scrollContent.setPadding(new Insets(2, 4, 14, 0));

        stepsCardListBox = new VBox(8);

        MenuButton addSteps = createAddStepsMenu("+  Add Steps", testCase.getSteps());
        VBox.setMargin(addSteps, new Insets(4, 0, 0, 0));
        scrollContent.getChildren().addAll(stepsCardListBox, addSteps);

        ScrollPane stepsScroll = new ScrollPane(scrollContent);
        stepsScroll.setFitToWidth(true);
        stepsScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");
        VBox.setVgrow(stepsScroll, Priority.ALWAYS);

        centerStepsArea.getChildren().addAll(titleRow, stepsScroll);

        return centerStepsArea;
    }

    private VBox buildRunConfigSubView() {
        VBox panel = new VBox(0);
        panel.getStyleClass().add("run-config-panel");

        // Scrollable Run Config Form
        VBox configContent = new VBox(12);
        configContent.setPadding(new Insets(12, 14, 14, 14));

        // Functional Exclusive Top Card ("Run Manually" from Screenshot 2)
        HBox runManuallyCard = new HBox(10);
        runManuallyCard.getStyleClass().add("run-manually-card");
        runManuallyCard.setAlignment(Pos.CENTER_LEFT);
        Circle radioOuter = new Circle(7, Color.TRANSPARENT);
        radioOuter.setStroke(Color.web("#8b5cf6"));
        radioOuter.setStrokeWidth(2);
        Circle radioInner = new Circle(3.5, Color.web("#a78bfa"));
        StackPane radioIcon = new StackPane(radioOuter, radioInner);
        VBox manualLabels = new VBox(2);
        Label lblManualTitle = new Label("Run Manually");
        lblManualTitle.setStyle("-fx-text-fill: #c4b5fd; -fx-font-weight: bold; -fx-font-size: 12.5px;");
        Label lblManualSub = new Label("Run sequentially in Local Engine");
        lblManualSub.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        manualLabels.getChildren().addAll(lblManualTitle, lblManualSub);
        runManuallyCard.getChildren().addAll(radioIcon, manualLabels);

        // Section Header: ⌄ Run Config
        Label lblRunConfigTitle = new Label("⌄  Run Config");
        lblRunConfigTitle.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 12.5px;");

        // Shared Inner Card
        VBox innerCard = new VBox(10);
        innerCard.getStyleClass().add("run-config-inner-card");

        // Environment (ENV) per Case
        VBox envGroup = new VBox(4);
        Label lblEnvTitle = new Label("Environment (ENV)");
        lblEnvTitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px; -fx-font-weight: 600;");
        HBox envRow = new HBox(6);
        envRow.setAlignment(Pos.CENTER_LEFT);
        cmbEnv = new ComboBox<>();
        cmbEnv.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(cmbEnv, Priority.ALWAYS);
        cmbEnv.setPromptText("Select Environment");
        cmbEnv.valueProperty().addListener((obs, o, n) -> {
            if (updatingCombos || n == null) return;
            testCase.getRunConfig().setEnvironmentName(n);
            updateEnvBaseUrlHint(n);
            if (onCaseChanged != null) onCaseChanged.run();
        });

        Button btnManageEnv = new Button("\u2699 ENV");
        btnManageEnv.getStyleClass().add("btn-secondary");
        btnManageEnv.setTooltip(new Tooltip("Manage Environments & Base URLs"));
        btnManageEnv.setOnAction(e -> {
            if (onManageEnvironments != null) {
                onManageEnvironments.run();
            }
        });
        envRow.getChildren().addAll(cmbEnv, btnManageEnv);
        lblEnvBaseUrlHint = new Label("");
        lblEnvBaseUrlHint.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10.5px;");
        envGroup.getChildren().addAll(lblEnvTitle, envRow, lblEnvBaseUrlHint);

        // VUser CSV Import / Test Data per Case
        VBox dataGroup = new VBox(5);
        Label lblDataTitle = new Label("VUser CSV / Test Data");
        lblDataTitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px; -fx-font-weight: 600;");
        HBox dataRow = new HBox(6);
        dataRow.setAlignment(Pos.CENTER_LEFT);
        cmbTestData = new ComboBox<>();
        cmbTestData.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(cmbTestData, Priority.ALWAYS);
        cmbTestData.valueProperty().addListener((obs, o, n) -> {
            if (updatingCombos || n == null) return;
            testCase.getRunConfig().setTestDataId(n.id);
            boolean hasData = n.id != null && !n.id.isBlank();
            if (rowRecycleCsv != null) {
                rowRecycleCsv.setVisible(hasData);
                rowRecycleCsv.setManaged(hasData);
            }
            if (onCaseChanged != null) onCaseChanged.run();
        });

        Button btnQuickCsv = new Button("\uD83D\uDCE5 CSV");
        btnQuickCsv.getStyleClass().add("btn-secondary");
        btnQuickCsv.setTooltip(new Tooltip("Import a CSV file directly as VUser Test Data for this Case"));
        btnQuickCsv.setOnAction(e -> handleQuickImportCsv());

        Button btnJumpData = new Button("\u270E");
        btnJumpData.getStyleClass().add("btn-secondary");
        btnJumpData.setTooltip(new Tooltip("Edit Test Data / CSV Variables for this Case"));
        btnJumpData.setOnAction(e -> {
            switchToSubTab("TEST_DATA");
            CaseTestDataSet ds = testCase.findTestDataById(testCase.getRunConfig().getTestDataId());
            if (ds != null) {
                ensureTestDataSubView().openDatasetEditor(ds);
            }
        });
        dataRow.getChildren().addAll(cmbTestData, btnQuickCsv, btnJumpData);

        rowRecycleCsv = new HBox(8);
        rowRecycleCsv.setAlignment(Pos.CENTER_LEFT);
        Label lblRecycle = new Label("Recycle CSV on EOF");
        lblRecycle.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 11.5px;");
        Region spRec = new Region();
        HBox.setHgrow(spRec, Priority.ALWAYS);
        swRecycleCsv = createPurpleSwitch(testCase.getRunConfig().isRecycleOnEof(), val -> {
            testCase.getRunConfig().setRecycleOnEof(val);
            if (onCaseChanged != null) onCaseChanged.run();
        });
        rowRecycleCsv.getChildren().addAll(lblRecycle, spRec, swRecycleCsv);
        dataGroup.getChildren().addAll(lblDataTitle, dataRow, rowRecycleCsv);

        // --- A. Functional Specific Controls (Screenshot 2) ---
        boxFunctionalSettings = new VBox(10);

        HBox funcGrid = new HBox(10);
        VBox colRun = new VBox(4);
        HBox.setHgrow(colRun, Priority.ALWAYS);
        Label lblRun = new Label("Run");
        lblRun.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        txtFuncLoops = new TextField("1");
        txtFuncLoops.textProperty().addListener((obs, o, n) -> {
            if (updatingControls || n == null) return;
            try {
                int v = Integer.parseInt(n.trim());
                if (v >= 1) {
                    testCase.getRunConfig().setFunctionalLoops(v);
                }
            } catch (Exception ignored) {}
        });
        colRun.getChildren().addAll(lblRun, txtFuncLoops);

        VBox colInterval = new VBox(4);
        HBox.setHgrow(colInterval, Priority.ALWAYS);
        Label lblInterval = new Label("Interval(ms)");
        lblInterval.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        txtFuncInterval = new TextField("0");
        txtFuncInterval.textProperty().addListener((obs, o, n) -> {
            if (updatingControls || n == null) return;
            try {
                int v = Integer.parseInt(n.trim());
                if (v >= 0) {
                    testCase.getRunConfig().setIntervalMs(v);
                }
            } catch (Exception ignored) {}
        });
        colInterval.getChildren().addAll(lblInterval, txtFuncInterval);
        funcGrid.getChildren().addAll(colRun, colInterval);

        HBox rowSandbox = new HBox(8);
        rowSandbox.setAlignment(Pos.CENTER_LEFT);
        Label lblSandbox = new Label("Sandbox Mode");
        lblSandbox.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px;");
        Tooltip.install(lblSandbox, new Tooltip("Isolate temporary variables within this Case run"));
        Region spSb = new Region();
        HBox.setHgrow(spSb, Priority.ALWAYS);
        swSandbox = createPurpleSwitch(testCase.getRunConfig().isSandboxMode(), val -> {
            testCase.getRunConfig().setSandboxMode(val);
            if (onCaseChanged != null) onCaseChanged.run();
        });
        rowSandbox.getChildren().addAll(lblSandbox, spSb, swSandbox);

        HBox rowContErr = new HBox(8);
        rowContErr.setAlignment(Pos.CENTER_LEFT);
        Label lblContErr = new Label("Continue on Error");
        lblContErr.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px;");
        Tooltip.install(lblContErr, new Tooltip("Keep executing remaining steps/loops even when a request fails"));
        Region spCe = new Region();
        HBox.setHgrow(spCe, Priority.ALWAYS);
        swContinueError = createPurpleSwitch(testCase.getRunConfig().isContinueOnError(), val -> {
            testCase.getRunConfig().setContinueOnError(val);
            if (onCaseChanged != null) onCaseChanged.run();
        });
        rowContErr.getChildren().addAll(lblContErr, spCe, swContinueError);

        boxFunctionalSettings.getChildren().addAll(funcGrid, rowSandbox, rowContErr);

        // --- B. Performance Specific Controls (Screenshot 1) ---
        boxPerformanceSettings = new VBox(10);

        VBox profileBox = new VBox(4);
        Label lblProfile = new Label("Load profile");
        lblProfile.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        cmbLoadProfile = new ComboBox<>(FXCollections.observableArrayList("Fixed", "Ramp-up", "Spike", "Fixed Loops"));
        cmbLoadProfile.setMaxWidth(Double.MAX_VALUE);
        cmbLoadProfile.valueProperty().addListener((obs, o, n) -> {
            if (updatingControls || n == null) return;
            testCase.getRunConfig().setLoadProfile(n);
            boolean prev = updatingControls;
            updatingControls = true;
            try {
                updatePerformanceProfileFieldsUI();
            } finally {
                updatingControls = prev;
            }
            drawPressureDiagram();
        });
        profileBox.getChildren().addAll(lblProfile, cmbLoadProfile);

        HBox perfGrid = new HBox(10);
        VBox colVu = new VBox(4);
        HBox.setHgrow(colVu, Priority.ALWAYS);
        Label lblVu = new Label("Virtual users");
        lblVu.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        txtPerfVus = new TextField("5");
        txtPerfVus.textProperty().addListener((obs, o, n) -> {
            if (updatingControls || n == null) return;
            try {
                int v = Integer.parseInt(n.trim());
                if (v >= 1) {
                    testCase.getRunConfig().setVirtualUsers(v);
                    drawPressureDiagram();
                }
            } catch (Exception ignored) {}
        });
        colVu.getChildren().addAll(lblVu, txtPerfVus);

        VBox colDur = new VBox(4);
        HBox.setHgrow(colDur, Priority.ALWAYS);
        lblPerfSecondParam = new Label("Duration(mins)");
        lblPerfSecondParam.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        txtPerfDurationOrLoops = new TextField("1");
        txtPerfDurationOrLoops.textProperty().addListener((obs, o, n) -> {
            if (updatingControls || n == null) return;
            try {
                int v = Integer.parseInt(n.trim());
                if (v >= 1) {
                    if ("Fixed Loops".equalsIgnoreCase(testCase.getRunConfig().getLoadProfile())) {
                        testCase.getRunConfig().setPerformanceLoops(v);
                    } else {
                        testCase.getRunConfig().setDurationMinutes(v);
                    }
                    drawPressureDiagram();
                }
            } catch (Exception ignored) {}
        });
        colDur.getChildren().addAll(lblPerfSecondParam, txtPerfDurationOrLoops);
        perfGrid.getChildren().addAll(colVu, colDur);

        boxRampUpRow = new VBox(4);
        Label lblRamp = new Label("Ramp-up time (seconds)");
        lblRamp.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        txtPerfRampUp = new TextField("10");
        txtPerfRampUp.textProperty().addListener((obs, o, n) -> {
            if (updatingControls || n == null) return;
            try {
                int v = Integer.parseInt(n.trim());
                if (v >= 0) {
                    testCase.getRunConfig().setRampUpSeconds(v);
                    drawPressureDiagram();
                }
            } catch (Exception ignored) {}
        });
        boxRampUpRow.getChildren().addAll(lblRamp, txtPerfRampUp);

        VBox diagramSection = new VBox(5);
        Label lblDiagram = new Label("Pressure Diagram");
        lblDiagram.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        StackPane diagramHolder = new StackPane();
        diagramHolder.getStyleClass().add("pressure-diagram-box");
        pressureCanvas = new Canvas(262, 92);
        diagramHolder.getChildren().add(pressureCanvas);
        diagramSection.getChildren().addAll(lblDiagram, diagramHolder);

        boxPerformanceSettings.getChildren().addAll(profileBox, perfGrid, boxRampUpRow, diagramSection);

        innerCard.getChildren().addAll(envGroup, dataGroup, boxFunctionalSettings, boxPerformanceSettings);
        configContent.getChildren().addAll(runManuallyCard, lblRunConfigTitle, innerCard);

        // Bind runManuallyCard visibility to Functional mode
        boxFunctionalSettings.visibleProperty().addListener((obs, o, vis) -> {
            runManuallyCard.setVisible(vis);
            runManuallyCard.setManaged(vis);
        });

        ScrollPane configScroll = new ScrollPane(configContent);
        configScroll.setFitToWidth(true);
        configScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        configScroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");
        VBox.setVgrow(configScroll, Priority.ALWAYS);

        // Bottom Sticky Action Bar: [ ▶ Run ]  [ Save ]
        HBox bottomActionRow = new HBox(10);
        bottomActionRow.setAlignment(Pos.CENTER);
        bottomActionRow.setPadding(new Insets(10, 14, 12, 14));
        bottomActionRow.setStyle("-fx-background-color: #151822; -fx-border-color: #252b3d transparent transparent transparent; -fx-border-width: 1 0 0 0;");

        btnRunCase = new Button("▶  Run");
        btnRunCase.getStyleClass().add("btn-run-case");
        btnRunCase.setPrefWidth(115);
        btnRunCase.setOnAction(e -> {
            boolean anyRunning = isAnyRunningSupplier != null && isAnyRunningSupplier.getAsBoolean();
            String runningId = runningCaseIdSupplier != null ? runningCaseIdSupplier.get() : null;
            if (anyRunning && runningId != null && runningId.equals(testCase.getId())) {
                if (onStopRun != null) onStopRun.run();
            } else if (!anyRunning) {
                if (onRunCase != null) onRunCase.accept(testCase);
            }
        });

        btnSaveCase = new Button("Save");
        btnSaveCase.getStyleClass().add("btn-purple");
        btnSaveCase.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(btnSaveCase, Priority.ALWAYS);
        btnSaveCase.setOnAction(e -> {
            if (onExplicitSave != null) onExplicitSave.run();
            btnSaveCase.setText("✓ Saved");
            new Thread(() -> {
                try { Thread.sleep(1200); } catch (InterruptedException ignored) {}
                javafx.application.Platform.runLater(() -> btnSaveCase.setText("Save"));
            }).start();
        });

        bottomActionRow.getChildren().addAll(btnRunCase, btnSaveCase);

        panel.getChildren().addAll(configScroll, bottomActionRow);
        return panel;
    }

    public void refreshEnvironmentAndDataCombos() {
        if (cmbEnv == null || cmbTestData == null) return;
        updatingCombos = true;
        try {
            // 1. Environments
            List<String> envNames = new ArrayList<>();
            List<EnvironmentProfile> envs = environmentsSupplier != null ? environmentsSupplier.get() : null;
            if (envs != null) {
                for (EnvironmentProfile p : envs) {
                    if (p.getName() != null && !p.getName().isBlank()) {
                        envNames.add(p.getName());
                    }
                }
            }
            if (envNames.isEmpty()) envNames.add("Default");
            if (!envNames.equals(new ArrayList<>(cmbEnv.getItems()))) {
                cmbEnv.setItems(FXCollections.observableArrayList(envNames));
            }

            String savedEnv = testCase.getRunConfig().getEnvironmentName();
            if (savedEnv == null || savedEnv.isBlank() || !envNames.contains(savedEnv)) {
                String fallback = defaultActiveEnvSupplier != null ? defaultActiveEnvSupplier.get() : envNames.get(0);
                if (fallback == null || !envNames.contains(fallback)) fallback = envNames.get(0);
                savedEnv = fallback;
                testCase.getRunConfig().setEnvironmentName(savedEnv);
            }
            cmbEnv.setValue(savedEnv);

            // 2. Test Data options
            List<TestDataOption> options = new ArrayList<>();
            TestDataOption noneOpt = new TestDataOption("", "No Test Data");
            options.add(noneOpt);
            TestDataOption selectedOpt = noneOpt;

            String savedDataId = testCase.getRunConfig().getTestDataId();
            for (CaseTestDataSet ds : testCase.getTestDataSets()) {
                TestDataOption opt = new TestDataOption(ds.getId(), ds.getName() + " (" + ds.getRows().size() + " rows)");
                options.add(opt);
                if (savedDataId != null && savedDataId.equals(ds.getId())) {
                    selectedOpt = opt;
                }
            }
            cmbTestData.setItems(FXCollections.observableArrayList(options));
            cmbTestData.setValue(selectedOpt);
            updateEnvBaseUrlHint(savedEnv);
            boolean hasData = selectedOpt.id != null && !selectedOpt.id.isBlank();
            if (rowRecycleCsv != null) {
                rowRecycleCsv.setVisible(hasData);
                rowRecycleCsv.setManaged(hasData);
            }
            if (swRecycleCsv != null) {
                setPurpleSwitchState(swRecycleCsv, testCase.getRunConfig().isRecycleOnEof());
            }
        } finally {
            updatingCombos = false;
        }
    }

    private void updateEnvBaseUrlHint(String envName) {
        if (lblEnvBaseUrlHint == null) return;
        String baseUrl = "";
        List<EnvironmentProfile> envs = environmentsSupplier != null ? environmentsSupplier.get() : null;
        if (envs != null && envName != null) {
            for (EnvironmentProfile p : envs) {
                if (envName.equals(p.getName()) && p.getBaseUrl() != null) {
                    baseUrl = p.getBaseUrl().trim();
                    break;
                }
            }
        }
        lblEnvBaseUrlHint.setText(baseUrl.isEmpty() ? "\uD83C\uDF10 Base URL: (not set)" : "\uD83C\uDF10 " + baseUrl);
    }

    private void handleQuickImportCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import CSV Data for Case: " + testCase.getName());
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv", "*.*"));
        File f = chooser.showOpenDialog(ownerStage);
        if (f != null && f.exists()) {
            try {
                String baseName = f.getName().replaceFirst("[.][^.]+$", "");
                CaseTestDataSet ds = new CaseTestDataSet(baseName);
                ds.importFromCsvFile(f, CaseTestDataSet.DEFAULT_SCOPE);
                testCase.getTestDataSets().add(ds);
                testCase.getRunConfig().setTestDataId(ds.getId());
                refreshEnvironmentAndDataCombos();
                if (testDataSubView != null) testDataSubView.refreshList();
                if (onCaseChanged != null) onCaseChanged.run();
            } catch (Exception ex) {
                Alert a = new Alert(Alert.AlertType.ERROR, "Failed to import CSV: " + ex.getMessage());
                a.showAndWait();
            }
        }
    }

    private void loadRunConfigToControls() {
        boolean prev = updatingControls;
        updatingControls = true;
        try {
            CaseRunConfig cfg = testCase.getRunConfig();
            txtFuncLoops.setText(String.valueOf(cfg.getFunctionalLoops()));
        txtFuncInterval.setText(String.valueOf(cfg.getIntervalMs()));
        setPurpleSwitchState(swSandbox, cfg.isSandboxMode());
        setPurpleSwitchState(swContinueError, cfg.isContinueOnError());

        cmbLoadProfile.setValue(cfg.getLoadProfile());
        txtPerfVus.setText(String.valueOf(cfg.getVirtualUsers()));
        txtPerfRampUp.setText(String.valueOf(cfg.getRampUpSeconds()));

            updatePerformanceProfileFieldsUI();
            updateRunModeTabsUI();
            drawPressureDiagram();
        } finally {
            updatingControls = prev;
        }
    }

    private void updateRunModeTabsUI() {
        boolean isPerf = "PERFORMANCE".equalsIgnoreCase(testCase.getRunConfig().getActiveRunTab());
        if ("FUNCTIONAL".equals(activeSubTab) || "PERFORMANCE".equals(activeSubTab)) {
            Button activeButton = isPerf ? btnModePerformance : btnModeFunctional;
            if (!activeButton.getStyleClass().contains("case-subnav-btn-active")) {
                activeButton.getStyleClass().add("case-subnav-btn-active");
            }
        }

        boxFunctionalSettings.setVisible(!isPerf);
        boxFunctionalSettings.setManaged(!isPerf);
        boxPerformanceSettings.setVisible(isPerf);
        boxPerformanceSettings.setManaged(isPerf);

        if (isPerf) drawPressureDiagram();
    }

    private void updatePerformanceProfileFieldsUI() {
        CaseRunConfig cfg = testCase.getRunConfig();
        String profile = cfg.getLoadProfile();
        boolean isLoops = "Fixed Loops".equalsIgnoreCase(profile);
        boolean isRamp = "Ramp-up".equalsIgnoreCase(profile);

        if (isLoops) {
            lblPerfSecondParam.setText("Loops / VU");
            txtPerfDurationOrLoops.setText(String.valueOf(cfg.getPerformanceLoops()));
        } else {
            lblPerfSecondParam.setText("Duration(mins)");
            txtPerfDurationOrLoops.setText(String.valueOf(cfg.getDurationMinutes()));
        }

        boxRampUpRow.setVisible(isRamp);
        boxRampUpRow.setManaged(isRamp);
    }

    private void drawPressureDiagram() {
        if (pressureCanvas == null) return;
        GraphicsContext gc = pressureCanvas.getGraphicsContext2D();
        double w = pressureCanvas.getWidth();
        double h = pressureCanvas.getHeight();
        gc.clearRect(0, 0, w, h);

        CaseRunConfig cfg = testCase.getRunConfig();
        int vus = cfg.getVirtualUsers();
        String profile = cfg.getLoadProfile();

        double leftPad = 42;
        double rightPad = 14;
        double topPad = 16;
        double bottomPad = 18;
        double plotW = w - leftPad - rightPad;
        double plotH = h - topPad - bottomPad;

        // Subtle horizontal grid lines
        gc.setStroke(Color.web("#252d42"));
        gc.setLineWidth(1.0);
        for (int i = 0; i <= 2; i++) {
            double gy = topPad + (plotH * i / 2.0);
            gc.strokeLine(leftPad, gy, leftPad + plotW, gy);
        }

        // Left VU label ("5VU")
        gc.setFill(Color.web("#94a3b8"));
        gc.setFont(Font.font("Segoe UI", FontWeight.BOLD, 11));
        gc.fillText(vus + "VU", 4, topPad + 4);
        gc.setFont(Font.font("Segoe UI", FontWeight.NORMAL, 10));
        gc.fillText("0", 24, topPad + plotH + 3);

        // Right duration/loops caption
        String endLabel = "Fixed Loops".equalsIgnoreCase(profile)
                ? cfg.getPerformanceLoops() + " loops"
                : cfg.getDurationMinutes() + " min";
        gc.setFill(Color.web("#64748b"));
        gc.fillText(endLabel, leftPad + plotW - 36, h - 3);

        // Compute curve points (x[], y[])
        double[] xs;
        double[] ys;
        double yTop = topPad + 2;
        double yBot = topPad + plotH;

        if ("Ramp-up".equalsIgnoreCase(profile)) {
            int totalSec = Math.max(10, cfg.getDurationMinutes() * 60);
            double ratio = Math.min(0.82, Math.max(0.18, (double) cfg.getRampUpSeconds() / totalSec));
            xs = new double[]{leftPad, leftPad + plotW * ratio, leftPad + plotW};
            ys = new double[]{yBot, yTop, yTop};
        } else if ("Spike".equalsIgnoreCase(profile)) {
            double yBase = yBot - plotH * 0.22;
            xs = new double[]{
                    leftPad,
                    leftPad + plotW * 0.30,
                    leftPad + plotW * 0.44,
                    leftPad + plotW * 0.56,
                    leftPad + plotW * 0.70,
                    leftPad + plotW
            };
            ys = new double[]{yBase, yBase, yTop, yTop, yBase, yBase};
        } else if ("Fixed Loops".equalsIgnoreCase(profile)) {
            xs = new double[]{leftPad, leftPad + plotW * 0.06, leftPad + plotW * 0.94, leftPad + plotW};
            ys = new double[]{yBot, yTop, yTop, yBot};
        } else {
            // Fixed (Screenshot 1 flat top line)
            xs = new double[]{leftPad, leftPad + plotW};
            ys = new double[]{yTop, yTop};
        }

        // Soft gradient fill under curve
        double[] polyX = new double[xs.length + 2];
        double[] polyY = new double[ys.length + 2];
        System.arraycopy(xs, 0, polyX, 0, xs.length);
        System.arraycopy(ys, 0, polyY, 0, ys.length);
        polyX[xs.length] = xs[xs.length - 1];
        polyY[ys.length] = yBot;
        polyX[xs.length + 1] = xs[0];
        polyY[ys.length + 1] = yBot;

        LinearGradient grad = new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#6366f1", 0.30)),
                new Stop(1, Color.web("#6366f1", 0.02)));
        gc.setFill(grad);
        gc.fillPolygon(polyX, polyY, polyX.length);

        // Crisp stroke line
        gc.setStroke(Color.web("#818cf8"));
        gc.setLineWidth(2.2);
        gc.strokePolyline(xs, ys, xs.length);
    }

    private void rebuildTagsUI() {
        if (tagsFlowPane == null) return;
        tagsFlowPane.getChildren().clear();
        for (String tag : new ArrayList<>(testCase.getTags())) {
            HBox chip = new HBox(4);
            chip.setAlignment(Pos.CENTER_LEFT);
            chip.setStyle("-fx-background-color: rgba(124,58,237,0.18); -fx-border-color: rgba(139,92,246,0.45); -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 2 8 2 8;");
            Label lbl = new Label(tag);
            lbl.setStyle("-fx-text-fill: #c4b5fd; -fx-font-size: 11px; -fx-font-weight: bold;");
            Label btnX = new Label("×");
            btnX.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px; -fx-font-weight: bold; -fx-cursor: hand;");
            btnX.setOnMouseClicked(e -> {
                testCase.getTags().remove(tag);
                rebuildTagsUI();
                if (onCaseChanged != null) onCaseChanged.run();
            });
            chip.getChildren().addAll(lbl, btnX);
            tagsFlowPane.getChildren().add(chip);
        }
    }

    public void refreshStepsCards() {
        if (stepsCardListBox == null) return;
        stepsCardListBox.getChildren().clear();

        List<TestStep> steps = testCase.getSteps();
        if (steps.isEmpty()) {
            Label empty = new Label("No steps yet. Use '+ Add Steps' to add an HTTP request or a condition.");
            empty.setStyle("-fx-text-fill: #64748b; -fx-font-style: italic; -fx-padding: 18 8;");
            stepsCardListBox.getChildren().add(empty);
            return;
        }

        appendStepCards(stepsCardListBox, steps);
    }

    private void appendStepCards(VBox container, List<TestStep> siblings) {
        for (int index = 0; index < siblings.size(); index++) {
            TestStep step = siblings.get(index);
            container.getChildren().add(step.getCondition() == null
                    ? buildStepCardRow(siblings, index, step) : buildConditionCard(siblings, index, step));
        }
    }

    private void stepsChanged() {
        refreshStepsCards();
        notifyCaseChanged();
    }

    private void notifyCaseChanged() {
        if (onCaseChanged != null) onCaseChanged.run();
    }

    private void addApiStep(List<TestStep> siblings) {
        TestStep step = new TestStep("GET /api/endpoint", HttpMethod.GET, "/api/endpoint");
        siblings.add(step);
        stepsChanged();
        if (onEditStep != null) onEditStep.accept(testCase, step);
    }

    private MenuButton createAddStepsMenu(String title, List<TestStep> siblings) {
        MenuButton menu = new MenuButton(title);
        menu.getStyleClass().addAll("btn-add-steps-wide", "step-add-menu");
        menu.setMaxWidth(Double.MAX_VALUE);
        menu.setPopupSide(Side.TOP);

        MenuItem http = new MenuItem("HTTP");
        http.setOnAction(e -> addApiStep(siblings));
        menu.getItems().add(http);
        if (onImportCurlStep != null) {
            MenuItem curl = new MenuItem("Import cURL");
            curl.setOnAction(e -> onImportCurlStep.accept(testCase, siblings));
            menu.getItems().add(curl);
        }

        MenuItem condition = new MenuItem("IF · Condition");
        condition.setOnAction(e -> {
            siblings.add(TestStep.newCondition());
            stepsChanged();
        });
        menu.getItems().addAll(new SeparatorMenuItem(), new Menu("Tools", null, condition));
        return menu;
    }

    private Node buildConditionCard(List<TestStep> siblings, int index, TestStep step) {
        ConditionConfig condition = step.getCondition();
        VBox card = new VBox();
        card.getStyleClass().addAll("step-card-container", "condition-card");
        card.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("disabled-step"), !step.isEnabled());

        HBox header = new HBox(10);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("condition-header");
        Label grip = stepGrip();
        Label badge = new Label("IF");
        badge.getStyleClass().add("if-badge");
        VBox body = new VBox(12);
        body.getStyleClass().add("condition-body");
        boolean expanded = !collapsedConditions.contains(step.getId());
        body.setVisible(expanded);
        body.managedProperty().bind(body.visibleProperty());
        Button expand = createCardIconButton(expanded ? "▾" : "▸", "Expand or collapse condition", () -> {
            if (collapsedConditions.contains(step.getId())) collapsedConditions.remove(step.getId());
            else collapsedConditions.add(step.getId());
            refreshStepsCards();
        });
        Label title = new Label(step.getName());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        StackPane toggle = createPurpleSwitch(step.isEnabled(), enabled -> {
            step.setEnabled(enabled);
            card.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("disabled-step"), !enabled);
            notifyCaseChanged();
        });
        header.getChildren().addAll(grip, stepNumber(index), toggle, badge, expand, title, spacer,
                duplicateButton(siblings, index, step), deleteButton(siblings, index));
        installStepReorder(header, grip, siblings, index);

        VBox rules = new VBox(8);
        renderConditionRules(rules, condition.getRules());
        appendStepCards(body, condition.getSteps());
        body.getChildren().add(0, rules);
        MenuButton addSubSteps = createAddStepsMenu("+  Add Sub-Steps", condition.getSteps());
        addSubSteps.getStyleClass().add("condition-add-substeps");
        body.getChildren().add(addSubSteps);
        card.getChildren().addAll(header, body);
        return card;
    }

    private void renderConditionRules(VBox rulesBox, List<ConditionRule> rules) {
        rulesBox.getChildren().clear();
        for (int i = 0; i < rules.size(); i++) {
            ConditionRule rule = rules.get(i);
            Region joinControl;
            if (i == 0) {
                joinControl = new Label("Condition");
            } else {
                ComboBox<ConditionRule.Join> join = new ComboBox<>(FXCollections.observableArrayList(ConditionRule.Join.values()));
                join.setValue(rule.getJoin());
                join.setOnAction(e -> {
                    rule.setJoin(join.getValue());
                    notifyCaseChanged();
                });
                joinControl = join;
            }
            joinControl.setMinWidth(90);
            joinControl.setPrefWidth(90);
            TextField left = conditionOperand(rule.getLeft(), "{{variable}}", rule::setLeft);
            TextField right = conditionOperand(rule.getRight(), "Value", rule::setRight);
            ComboBox<ConditionRule.Operator> operator = new ComboBox<>(FXCollections.observableArrayList(ConditionRule.Operator.values()));
            operator.setPrefWidth(125);
            operator.setValue(rule.getOperator());
            operator.setOnAction(e -> {
                rule.setOperator(operator.getValue());
                notifyCaseChanged();
            });
            HBox row = new HBox(8, joinControl, left, operator, right);
            row.setAlignment(Pos.CENTER_LEFT);
            Button remove = createCardIconButton("×", "Remove Rule", () -> {
                rules.remove(rule);
                renderConditionRules(rulesBox, rules);
                notifyCaseChanged();
            });
            remove.setVisible(i > 0);
            row.getChildren().add(remove);
            rulesBox.getChildren().add(row);
        }
        Button add = new Button("Add");
        add.getStyleClass().add("btn-add-steps-wide");
        add.setOnAction(e -> {
            rules.add(new ConditionRule());
            renderConditionRules(rulesBox, rules);
            notifyCaseChanged();
        });
        rulesBox.getChildren().add(add);
    }

    private TextField conditionOperand(String value, String prompt, Consumer<String> update) {
        TextField field = new TextField(Objects.toString(value, ""));
        field.setPromptText(prompt);
        field.setPrefColumnCount(10);
        field.setMinWidth(60);
        HBox.setHgrow(field, Priority.ALWAYS);
        field.textProperty().addListener((obs, oldValue, newValue) -> {
            update.accept(newValue);
            notifyCaseChanged();
        });
        return field;
    }

    private Node buildStepCardRow(List<TestStep> siblings, int index, TestStep step) {
        HBox card = new HBox(10);
        card.getStyleClass().addAll("step-card-container", "step-card");
        if (!step.isEnabled()) {
            card.getStyleClass().add("step-card-disabled");
        }
        card.setAlignment(Pos.CENTER_LEFT);

        // 1. Drag Grip ⋮⋮
        Label lblGrip = stepGrip();

        // 2. Step Number Circle (1), (2), ...
        Label lblNum = stepNumber(index);

        // 3. Purple Toggle Switch (Enabled / Disabled)
        StackPane toggleSwitch = createPurpleSwitch(step.isEnabled(), enabled -> {
            step.setEnabled(enabled);
            if (enabled) {
                card.getStyleClass().remove("step-card-disabled");
            } else if (!card.getStyleClass().contains("step-card-disabled")) {
                card.getStyleClass().add("step-card-disabled");
            }
            if (onCaseChanged != null) onCaseChanged.run();
        });

        // 4. API Badge
        Label apiBadge = new Label("API");
        apiBadge.getStyleClass().add("api-badge");

        // 5. Colored HTTP Method
        String methodStr = step.getRequest() != null && step.getRequest().getMethod() != null
                ? step.getRequest().getMethod().name() : "GET";
        Label lblMethod = new Label(methodStr);
        lblMethod.setMinWidth(46);
        lblMethod.setStyle("-fx-font-weight: bold; -fx-font-size: 12px; -fx-text-fill: " + getMethodColor(methodStr) + ";");

        // 6. Step Name & URL preview
        HBox titleAndPath = new HBox(10);
        titleAndPath.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(titleAndPath, Priority.ALWAYS);

        String nameText = (step.getName() == null || step.getName().isBlank()) ? "(Unnamed Step)" : step.getName();
        Label lblStepName = new Label(nameText);
        lblStepName.setStyle("-fx-text-fill: #f1f5f9; -fx-font-size: 13px; -fx-font-weight: 600;");

        String urlText = step.getRequest() != null && step.getRequest().getUrl() != null ? step.getRequest().getUrl().trim() : "";
        titleAndPath.getChildren().add(lblStepName);
        if (!urlText.isEmpty() && !nameText.contains(urlText)) {
            Label lblUrlSub = new Label(urlText);
            lblUrlSub.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11.5px;");
            titleAndPath.getChildren().add(lblUrlSub);
        }

        // 7. Optional Think Time pill
        HBox rightBadges = new HBox(8);
        rightBadges.setAlignment(Pos.CENTER_RIGHT);

        if (step.getDelayMs() > 0) {
            Label delayTag = new Label("⏱ " + step.getDelayMs() + "ms");
            delayTag.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #94a3b8; -fx-font-size: 10.5px; -fx-padding: 2 6; -fx-background-radius: 4;");
            rightBadges.getChildren().add(delayTag);
        }

        // 8. Chaining / Extractor / PostScript indicator icon ⇄ (matching Screenshot 1 & 2)
        boolean hasChaining = (step.getExtractors() != null && !step.getExtractors().isEmpty())
                || (step.getPostScript() != null && !step.getPostScript().isBlank())
                || (step.getAssertions() != null && !step.getAssertions().isEmpty());
        Label lblChain = new Label("⇄");
        lblChain.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: "
                + (hasChaining ? "#34d399" : "#475569") + ";");
        Tooltip.install(lblChain, new Tooltip(hasChaining
                ? "Has Extractors / Post-response script / Assertions"
                : "Click card to edit API request, extractors & assertions"));
        rightBadges.getChildren().add(lblChain);

        // 9. Quick Action Buttons (Duplicate, Copy cURL, Delete)
        Button btnDup = duplicateButton(siblings, index, step);

        Button btnCurl = createCardIconButton("⎘", "Copy Step as cURL", () -> {
            String curl = buildStepCurl(step);
            ClipboardContent cc = new ClipboardContent();
            cc.putString(curl);
            Clipboard.getSystemClipboard().setContent(cc);
        });

        Button btnDel = deleteButton(siblings, index);

        rightBadges.getChildren().addAll(btnDup, btnCurl, btnDel);

        card.getChildren().addAll(lblGrip, lblNum, toggleSwitch, apiBadge, lblMethod, titleAndPath, rightBadges);

        // Click card -> open × Edit API
        card.setOnMouseClicked(e -> {
            if (e.getTarget() instanceof Node target && isInsideInteractiveChild(target, lblGrip, toggleSwitch, btnDup, btnCurl, btnDel)) {
                return;
            }
            if (onEditStep != null) {
                onEditStep.accept(testCase, step);
            }
        });

        installStepReorder(card, lblGrip, siblings, index);
        return card;
    }

    private Label stepGrip() {
        Label grip = new Label("⋮⋮");
        grip.setStyle("-fx-text-fill: #64748b; -fx-font-size: 13px; -fx-font-weight: bold; -fx-cursor: move;");
        Tooltip.install(grip, new Tooltip("Drag to reorder step"));
        return grip;
    }

    private Label stepNumber(int index) {
        Label number = new Label(String.valueOf(index + 1));
        number.getStyleClass().add("step-num-circle");
        return number;
    }

    private Button duplicateButton(List<TestStep> siblings, int index, TestStep step) {
        return createCardIconButton("⧉", "Duplicate Step", () -> {
            siblings.add(index + 1, duplicateStep(step));
            stepsChanged();
        });
    }

    private Button deleteButton(List<TestStep> siblings, int index) {
        return createCardIconButton("🗑", "Delete Step", () -> {
            TestStep removed = siblings.remove(index);
            TestStep.walk(List.of(removed), false).forEach(step -> collapsedConditions.remove(step.getId()));
            stepsChanged();
        });
    }

    private void installStepReorder(HBox card, Label grip, List<TestStep> siblings, int index) {
        grip.setOnDragDetected(e -> {
            draggedSiblings = siblings;
            draggedStepIndex = index;
            Dragboard db = grip.startDragAndDrop(TransferMode.MOVE);
            try {
                db.setDragView(card.snapshot(null, null));
            } catch (Exception ignored) {}
            ClipboardContent cc = new ClipboardContent();
            cc.putString("case-step-card:" + index);
            db.setContent(cc);
            e.consume();
        });

        card.setOnDragOver(e -> {
            if (draggedSiblings == siblings && draggedStepIndex != index
                    && e.getDragboard().hasString() && e.getDragboard().getString().startsWith("case-step-card:")) {
                e.acceptTransferModes(TransferMode.MOVE);
                e.consume();
            }
        });

        card.setOnDragEntered(e -> {
            if (draggedSiblings == siblings && draggedStepIndex != index) {
                card.setStyle("-fx-border-color: #8b5cf6; -fx-border-width: 2; -fx-background-color: #232a40;");
            }
        });

        card.setOnDragExited(e -> card.setStyle(""));

        card.setOnDragDropped(e -> {
            boolean ok = false;
            if (draggedSiblings == siblings && draggedStepIndex != index
                    && draggedStepIndex >= 0 && draggedStepIndex < siblings.size()) {
                TestStep moved = siblings.remove(draggedStepIndex);
                siblings.add(index, moved);
                ok = true;
            }
            e.setDropCompleted(ok);
            e.consume();
            if (ok) {
                draggedSiblings = null;
                draggedStepIndex = -1;
                stepsChanged();
            }
        });

        grip.setOnDragDone(e -> {
            draggedSiblings = null;
            draggedStepIndex = -1;
            card.setStyle("");
        });
    }

    private boolean isInsideInteractiveChild(Node target, Node... exclusions) {
        Node cur = target;
        while (cur != null && cur != this) {
            for (Node ex : exclusions) {
                if (cur == ex) return true;
            }
            cur = cur.getParent();
        }
        return false;
    }

    private Button createCardIconButton(String icon, String tooltip, Runnable action) {
        Button b = new Button(icon);
        b.getStyleClass().add("sidebar-icon-btn");
        b.setTooltip(new Tooltip(tooltip));
        b.setOnAction(e -> {
            e.consume();
            action.run();
        });
        return b;
    }

    private String getMethodColor(String method) {
        if (method == null) return "#94a3b8";
        return switch (method.toUpperCase()) {
            case "GET" -> "#10b981";
            case "POST" -> "#f59e0b";
            case "PUT" -> "#3b82f6";
            case "DELETE" -> "#ef4444";
            case "PATCH" -> "#a855f7";
            default -> "#94a3b8";
        };
    }

    public static StackPane createPurpleSwitch(boolean initialValue, Consumer<Boolean> onToggle) {
        StackPane switchPane = new StackPane();
        switchPane.setPrefSize(34, 18);
        switchPane.setMinSize(34, 18);
        switchPane.setMaxSize(34, 18);
        switchPane.setCursor(Cursor.HAND);

        Circle knob = new Circle(6.5, Color.WHITE);
        switchPane.getChildren().add(knob);
        switchPane.getProperties().put("selected", initialValue);

        applySwitchVisuals(switchPane, knob, initialValue);

        switchPane.setOnMouseClicked(e -> {
            e.consume();
            boolean cur = Boolean.TRUE.equals(switchPane.getProperties().get("selected"));
            boolean next = !cur;
            switchPane.getProperties().put("selected", next);
            applySwitchVisuals(switchPane, knob, next);
            if (onToggle != null) onToggle.accept(next);
        });

        return switchPane;
    }

    public static void setPurpleSwitchState(StackPane switchPane, boolean selected) {
        if (switchPane == null || switchPane.getChildren().isEmpty()) return;
        switchPane.getProperties().put("selected", selected);
        if (switchPane.getChildren().get(0) instanceof Circle knob) {
            applySwitchVisuals(switchPane, knob, selected);
        }
    }

    private static void applySwitchVisuals(StackPane track, Circle knob, boolean selected) {
        if (selected) {
            track.setStyle("-fx-background-color: #7c3aed; -fx-background-radius: 10; -fx-padding: 2;");
            StackPane.setAlignment(knob, Pos.CENTER_RIGHT);
        } else {
            track.setStyle("-fx-background-color: #374151; -fx-background-radius: 10; -fx-padding: 2;");
            StackPane.setAlignment(knob, Pos.CENTER_LEFT);
        }
    }

    public static TestStep duplicateStep(TestStep src) {
        TestStep dst = copyStep(src);
        dst.setName(src.getName() + " (Copy)");
        return dst;
    }

    static TestStep copyStep(TestStep src) {
        TestStep dst = new TestStep();
        dst.setName(src.getName());
        dst.setEnabled(src.isEnabled());
        if (src.getCondition() != null) {
            ConditionConfig condition = new ConditionConfig();
            for (ConditionRule rule : src.getCondition().getRules()) {
                condition.getRules().add(new ConditionRule(rule));
            }
            for (TestStep child : src.getCondition().getSteps()) {
                condition.getSteps().add(copyStep(child));
            }
            dst.setCondition(condition);
            dst.setRequest(null);
            return dst;
        }
        dst.setDelayMs(src.getDelayMs());
        dst.setPostScript(src.getPostScript());
        if (src.getRequest() != null) {
            HttpRequestConfig sr = src.getRequest();
            HttpRequestConfig dr = dst.getRequest();
            dr.setMethod(sr.getMethod());
            dr.setUrl(sr.getUrl());
            dr.setBodyType(sr.getBodyType());
            dr.setBody(sr.getBody());
            dr.setTimeoutMs(sr.getTimeoutMs());
            if (sr.getHeaders() != null) {
                List<KeyValuePair> hs = new ArrayList<>();
                for (KeyValuePair kv : sr.getHeaders()) {
                    hs.add(new KeyValuePair(kv.isEnabled(), kv.getKey(), kv.getValue(), kv.getDescription()));
                }
                dr.setHeaders(hs);
            }
            if (sr.getQueryParams() != null) {
                List<KeyValuePair> ps = new ArrayList<>();
                for (KeyValuePair kv : sr.getQueryParams()) {
                    ps.add(new KeyValuePair(kv.isEnabled(), kv.getKey(), kv.getValue(), kv.getDescription()));
                }
                dr.setQueryParams(ps);
            }
            if (sr.getPathVariables() != null) {
                List<KeyValuePair> pvs = new ArrayList<>();
                for (KeyValuePair kv : sr.getPathVariables()) {
                    pvs.add(new KeyValuePair(kv.isEnabled(), kv.getKey(), kv.getValue(), kv.getDescription()));
                }
                dr.setPathVariables(pvs);
            }
        }
        if (src.getExtractors() != null) {
            List<VariableExtractor> exts = new ArrayList<>();
            for (VariableExtractor ve : src.getExtractors()) {
                VariableExtractor c = new VariableExtractor(ve.getVariableName(), ve.getExpression());
                c.setType(ve.getType());
                c.setEnabled(ve.isEnabled());
                c.setDefaultValue(ve.getDefaultValue());
                exts.add(c);
            }
            dst.setExtractors(exts);
        }
        if (src.getAssertions() != null) {
            List<StepAssertion> as = new ArrayList<>();
            for (StepAssertion sa : src.getAssertions()) {
                StepAssertion c = new StepAssertion(sa.getType(), sa.getExpectedValue());
                c.setEnabled(sa.isEnabled());
                c.setDescription(sa.getDescription());
                as.add(c);
            }
            dst.setAssertions(as);
        }
        return dst;
    }

    private String buildStepCurl(TestStep step) {
        if (step == null || step.getRequest() == null) return "";
        HttpRequestConfig req = step.getRequest();
        String method = req.getMethod() != null ? req.getMethod().name() : "GET";
        String url = req.getUrl() != null ? req.getUrl() : "";
        StringBuilder sb = new StringBuilder();
        sb.append("curl -X ").append(method).append(" \"").append(url).append("\"");
        if (req.getHeaders() != null) {
            for (KeyValuePair h : req.getHeaders()) {
                if (h.isEnabled() && h.getKey() != null && !h.getKey().isBlank()) {
                    sb.append(" \\\n  -H \"").append(h.getKey().trim()).append(": ")
                      .append(Objects.toString(h.getValue(), "").replace("\"", "\\\"")).append("\"");
                }
            }
        }
        if (req.getBodyType() != HttpRequestConfig.BodyType.NONE && req.getBody() != null && !req.getBody().isBlank()) {
            sb.append(" \\\n  --data-raw '").append(req.getBody().replace("'", "'\"'\"'")).append("'");
        }
        return sb.toString();
    }
}
