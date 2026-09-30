package com.loadtest.gui;
import javafx.geometry.Point2D;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import com.loadtest.util.HtmlReportZipExporter;
import com.loadtest.util.PdfReportExporter;
import java.awt.image.BufferedImage;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.control.MenuButton;
import javafx.scene.input.MouseButton;
import javafx.scene.shape.Circle;
import javafx.scene.paint.Color;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import javafx.geometry.Orientation;
import javafx.scene.layout.FlowPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.Spinner;


import com.loadtest.jmeter.JMeterEngineManager;
import com.loadtest.metrics.LiveMetricsCollector;
import com.loadtest.metrics.LiveMetricsCollector.LiveMetricsSnapshot;
import com.loadtest.metrics.SampleResultRecord;
import com.loadtest.metrics.StepSummaryStat;
import com.loadtest.model.*;
import com.loadtest.util.CsvHelper;
import com.loadtest.util.CurlImporter;
import com.loadtest.util.ProjectStorage;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import com.loadtest.metrics.JMeterChartSeries;
import com.loadtest.metrics.JMeterChartPoint;
import com.loadtest.metrics.JMeterDistributionItem;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import java.awt.Desktop;
import com.loadtest.metrics.JMeterErrorItem;
import com.loadtest.metrics.JMeterReportData;
import com.loadtest.metrics.JMeterReportParser;
import com.loadtest.metrics.JMeterSummaryRow;
import java.io.File;
import java.io.FileWriter;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;
import javafx.util.StringConverter;

public class MainViewController {
    private final Stage primaryStage;
    private Project currentProject;
    private final JMeterEngineManager jmeterManager = new JMeterEngineManager();
    private final LiveMetricsCollector metricsCollector = new LiveMetricsCollector();
    private boolean isLoadingVUserForm = false;

    // Top Level UI
    private BorderPane rootLayout;
    private Label statusPill;
    private Button btnRun;
    private Button btnStop;
    private Button btnEnvironment;
    private TreeView<Object> projectTreeView;
    private TabPane centerTabPane;

    // Selected item tracking
    private TestStep selectedStep;
    private TestCase selectedTestCase;
    private TestModule selectedTestModule;

    // Dynamic Tab 0 Views (Step / Case / Module)
    private Tab tabEditor;
    private StackPane editorContainer;
    private Node stepEditorView;
    private Node testCaseEditorView;
    private Node moduleEditorView;

    // Step Editor Breadcrumbs
    private Button btnStepParentCase;
    private Label lblStepCurrentBadge;

    // Test Case Editor Controls
    private TextField txtCaseName;
    private CheckBox chkCaseEnabled;
    private Label lblCaseModuleBadge;
    private TextArea txtCaseDesc;
    private Label lblCaseSummary;
    private TableView<TestStep> tblCaseSteps;
    private final ObservableList<TestStep> caseStepsList = FXCollections.observableArrayList();

    // Module Editor Controls
    private TextField txtModuleName;
    private CheckBox chkModuleEnabled;
    private TextArea txtModuleDesc;
    private Label lblModuleSummary;
    private TableView<TestCase> tblModuleCases;
    private final ObservableList<TestCase> moduleCasesList = FXCollections.observableArrayList();

    // Drag and Drop tracking
    private Integer draggedCaseStepIndex = null;
    private Integer draggedModuleCaseIndex = null;
    private Object draggedTreeItem = null;

    // Step Editor Controls
    private TextField txtStepName;
    private CheckBox chkStepEnabled;
    private ComboBox<HttpMethod> cmbMethod;
    private Label lblBaseUrlBadge;
    private TextField txtUrl;
    private TableView<KeyValuePair> tblHeaders;
    private TableView<KeyValuePair> tblParams;
    private TableView<KeyValuePair> tblPathVars;
    private Tab tabPath;
    private ComboBox<HttpRequestConfig.BodyType> cmbBodyType;
    private TextArea txtBodyContent;
    private TableView<VariableExtractor> tblExtractors;
    private TextArea txtPostScript;
    private TableView<StepAssertion> tblAssertions;
    private TextField txtDelayMs;

    // VUser & CSV Controls
    private ComboBox<String> cmbTestMode;
    private Label lblTestModeDesc;
    private TextField txtThreadCount;
    private TextField txtRampUp;
    private boolean isUpdatingTestMode = false;
    private RadioButton rdoIterations;
    private RadioButton rdoDuration;
    private TextField txtLoopCount;
    private TextField txtDuration;
    private CheckBox chkUseCsv;
    private TextField txtCsvPath;
    private TextField txtCsvVariables;
    private ComboBox<String> cmbDelimiter;
    private CheckBox chkRecycleEof;
    private CheckBox chkStopThreadEof;
    private TableView<ObservableList<String>> tblCsvPreview;

    // Live Monitor Progress Metric Tags
    private Label tagActiveVU;
    private Label tagTotalRequests;
    private Label tagTotalBandwidth;
    private Label tagAvgBandwidth;
    // Performance Graph Controls (Multi-Metric unified chart matching k6 / Grafana)
    private XYChart.Series<Number, Number> seriesVU;
    private XYChart.Series<Number, Number> seriesLatency;
    private XYChart.Series<Number, Number> seriesTps;
    private XYChart.Series<Number, Number> seriesFailure;
    private LineChart<Number, Number> performanceChart;
    private NumberAxis yAxisVU;
    private NumberAxis xAxisTime;
    private GridPane rightGrid;
    private final Label[] lblsLatTicks = new Label[6];
    private final Label[] lblsTpsTicks = new Label[6];
    private final Label[] lblsFailTicks = new Label[6];
    private Label lblLegendVU;
    private Label lblLegendLat;
    private Label lblLegendTps;
    private Label lblLegendFail;
    private boolean filterShowVU = true;
    private boolean filterShowLat = true;
    private boolean filterShowTps = true;
    private boolean filterShowFail = true;
    private HBox badgeBoxAll;
    private HBox badgeBoxVU;
    private HBox badgeBoxLat;
    private HBox badgeBoxTps;
    private HBox badgeBoxFail;

    private static class PerfDataPoint {
        final long epochSec;
        final double vu;
        final double latency;
        final double tps;
        final double failureRate;

        PerfDataPoint(long epochSec, double vu, double latency, double tps, double failureRate) {
            this.epochSec = epochSec;
            this.vu = vu;
            this.latency = latency;
            this.tps = tps;
            this.failureRate = failureRate;
        }
    }
    private final List<PerfDataPoint> perfHistory = new ArrayList<>();
    private long lastRecordedSecond = -1;
    private double currentMaxVU = 10.0;
    private double currentMaxLat = 250.0;
    private double currentMaxTps = 25.0;
    private double currentMaxFail = 100.0;

    private ProgressBar progressBar;
    private Label lblProgressPercent;
    private Label lblProgressDetail;
    private TableView<SampleResultRecord> tblLiveLogs;
        // Timeline Range Drag Selection (DevTools Overview style)
    private enum DragMode { NONE, CREATE, MOVE_SELECTION, RESIZE_LEFT, RESIZE_RIGHT }
    private DragMode currentDragMode = DragMode.NONE;
    private Long timeFilterStartSec = null;
    private Long timeFilterEndSec = null;
    private double dragStartMouseX = 0;
    private Long initialStartSec = null;
    private Long initialEndSec = null;

    private Pane selectionOverlay;
    private Rectangle rectDimLeft;
    private Rectangle rectSelection;
    private Rectangle rectDimRight;
    private Line lineLeftHandle;
    private Line lineRightHandle;
    private Label handleGripLeft;
    private Label handleGripRight;
    private Label lblFloatingRange;

    // Header Time Filter Pill
    private HBox pillTimeFilter;
    private Label lblTimeFilterText;

    // Table Header Filter Indicators
    private Label lblApiSummaryTitle;
    private Label lblLiveLogFilterInfo;

    // Master test records for time-range filtering
    private final List<SampleResultRecord> allTestRecords = new ArrayList<>();

    private final ObservableList<SampleResultRecord> liveRecordsList = FXCollections.observableArrayList();
    private final FilteredList<SampleResultRecord> filteredLiveRecords = new FilteredList<>(liveRecordsList, p -> true);

    private enum LiveLogFilter { ALL, PASSED, FAILED }
    private LiveLogFilter currentLiveLogFilter = LiveLogFilter.ALL;
    private Label tagFilterAll;
    private Label tagFilterPassed;
    private Label tagFilterFailed;

    private VBox liveProgressBox;
    private Node perfGraphCardNode;
    private Button btnExpandSummary;
    private Button btnExpandLogs;
    private boolean isLiveTabExpanded = false;

    // Live Summary for Live Monitor Tab
    private final ObservableList<StepSummaryStat> liveSummaryList = FXCollections.observableArrayList();

    // JMeter HTML Dashboard Summary Report Controls
    private TableView<JMeterSummaryRow> tblSummary;
    private final ObservableList<JMeterSummaryRow> jmeterSummaryList = FXCollections.observableArrayList();
    private TableView<JMeterErrorItem> tblErrors;
    private final ObservableList<JMeterErrorItem> jmeterErrorsList = FXCollections.observableArrayList();
    private Label lblApdexScore;
    private Label lblApdexRating;
    private Label lblApdexDetails;
    private Label lblTotalSamples;
    private Label lblPassCount;
    private Label lblFailCount;
    private ProgressBar barPassRatio;
    private Label lblAvgLatency;
    private Label lblThroughput;
    private Label lblNetworkTransfer;
    private Label lblReportSource;
    // JMeter HTML Dashboard Summary Report Charts
    private JMeterReportData currentSummaryReportData;
    private LineChart<Number, Number> chartSummaryRtOverTime;
    private LineChart<Number, Number> chartSummaryThroughput;
    private LineChart<Number, Number> chartSummaryPercentiles;
    private BarChart<String, Number> chartSummaryDistribution;
    private Button btnOpenHtmlReport;
    private HBox boxDistributionLegend;

    // Palette of consistent distinct colors for chart series
    private static final String[] CHART_COLORS = {
        "#f97316", // 0: Vibrant Orange (Overall Average)
        "#eab308", // 1: Yellow / Amber
        "#10b981", // 2: Emerald Green
        "#06b6d4", // 3: Cyan
        "#3b82f6", // 4: Blue
        "#8b5cf6", // 5: Purple
        "#ec4899", // 6: Pink
        "#f43f5e", // 7: Rose Red
        "#14b8a6", // 8: Teal
        "#84cc16", // 9: Lime
        "#6366f1", // 10: Indigo
        "#d946ef", // 11: Fuchsia
        "#0ea5e9", // 12: Sky Blue
        "#f59e0b"  // 13: Amber
    };

    // Interactive Tag Legend maps & controls
    // Tab 1: Response Times Over Time
    private final Map<String, Boolean> rtVisibilityMap = new LinkedHashMap<>();
    private final Map<String, String> rtColorMap = new LinkedHashMap<>();
    private FlowPane boxRtTags;
    private Spinner<Integer> spRtTimeMin;
    private Spinner<Integer> spRtTimeMax;
    private int maxRtElapsedSec = 60;

    // Tab 2: Throughput (TPS)
    private ComboBox<String> cbThroughputMode;
    private final Map<String, Boolean> tpTotalVisibilityMap = new LinkedHashMap<>();
    private final Map<String, String> tpTotalColorMap = new LinkedHashMap<>();
    private final Map<String, Boolean> tpStepVisibilityMap = new LinkedHashMap<>();
    private final Map<String, String> tpStepColorMap = new LinkedHashMap<>();
    private FlowPane boxTpTags;
    private Spinner<Integer> spTpTimeMin;
    private Spinner<Integer> spTpTimeMax;
    private int maxTpElapsedSec = 60;

    // Tab 3: Percentiles
    private final Map<String, Boolean> pctVisibilityMap = new LinkedHashMap<>();
    private final Map<String, String> pctColorMap = new LinkedHashMap<>();
    private FlowPane boxPctTags;
    private ComboBox<String> cbPctZoom;

    // Tab 4: Latency SLA Distribution
    private final Map<String, Boolean> distVisibilityMap = new LinkedHashMap<>();
    private final Map<String, String> distColorMap = new LinkedHashMap<>();
    private FlowPane boxDistTags;
    // Chart Time tracking
    private long testStartTime = 0;

    public MainViewController(Stage primaryStage) {
        this.primaryStage = primaryStage;
        this.currentProject = ProjectStorage.loadSystemProjectOrDefault(Project.createDefaultSample());
        ensureEnvironmentProfiles();
    }

    public BorderPane buildUI() {
        rootLayout = new BorderPane();
        rootLayout.getStyleClass().add("root");

        // 1. Header Toolbar
        rootLayout.setTop(buildHeaderToolbar());

        // 2. Main Content SplitPane (Left: Tree Explorer, Center: TabPane)
        SplitPane mainSplit = new SplitPane();
        mainSplit.setDividerPositions(0.24);

        Node leftSidebar = buildSidebar();
        Node centerContent = buildCenterTabs();

        mainSplit.getItems().addAll(leftSidebar, centerContent);
        rootLayout.setCenter(mainSplit);

        // Populate initial tree
        refreshProjectTree();

        // Bind Live Listener
        setupMetricsListeners();

        // Load VUser and CSV data to form controls
        loadVUserToForm();

        return rootLayout;
    }

    private Node buildHeaderToolbar() {
        HBox header = new HBox(12);
        header.getStyleClass().add("app-header");
        header.setAlignment(Pos.CENTER_LEFT);

        // Logo
        VBox brandBox = new VBox(2);
        Label title = new Label("⚡ EchoLoad JMeter");
        title.getStyleClass().add("brand-title");
        Label subtitle = new Label("Modular Test Case & VUser Load Tester");
        subtitle.getStyleClass().add("brand-subtitle");
        brandBox.getChildren().addAll(title, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Status pill
        statusPill = new Label("● IDLE");
        statusPill.getStyleClass().addAll("status-pill-idle");

        // Action Buttons
        btnRun = new Button("▶  Run Load Test");
        btnRun.getStyleClass().add("btn-primary");
        btnRun.setOnAction(e -> startLoadTest());

        btnStop = new Button("⏹  Stop");
        btnStop.getStyleClass().add("btn-danger");
        btnStop.setDisable(true);
        btnStop.setOnAction(e -> stopLoadTest());

        Button btnSave = new Button("💾 Save");
        btnSave.getStyleClass().add("btn-secondary");
        btnSave.setOnAction(e -> handleSaveProject());

        Button btnOpen = new Button("📂 Open Project");
        btnOpen.getStyleClass().add("btn-secondary");
        btnOpen.setOnAction(e -> handleOpenProject());

        btnEnvironment = new Button("⚙ Environments");
        btnEnvironment.getStyleClass().add("btn-secondary");
        btnEnvironment.setOnAction(e -> showEnvironmentDialog());
        updateEnvironmentButtonText();

        Button btnExportZip = new Button("📦 Export JMeter (ZIP)");
        btnExportZip.getStyleClass().add("btn-secondary");
        btnExportZip.setOnAction(e -> handleExportJMeterZip());

        header.getChildren().addAll(brandBox, spacer, statusPill, btnRun, btnStop, btnSave, btnEnvironment, btnOpen, btnExportZip);
        return header;
    }

    private Node buildSidebar() {
        VBox sidebar = new VBox(10);
        sidebar.getStyleClass().add("sidebar-pane");

        HBox barHeader = new HBox(6);
        barHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblTitle = new Label("Test Modules & Cases");
        lblTitle.getStyleClass().add("sidebar-header");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnAddModule = new Button("+ Module");
        btnAddModule.getStyleClass().add("btn-action-small");
        btnAddModule.setOnAction(e -> {
            TextInputDialog dialog = new TextInputDialog("New Module");
            dialog.setTitle("Add Module");
            dialog.setHeaderText("Create a new test module (EchoAPI style)");
            dialog.setContentText("Module Name:");
            dialog.showAndWait().ifPresent(name -> {
                TestModule m = new TestModule(name);
                m.getTestCases().add(new TestCase("Case 1"));
                currentProject.getModules().add(m);
                refreshProjectTree();
            });
        });

        barHeader.getChildren().addAll(lblTitle, sp, btnAddModule);

        // Project Tree
        projectTreeView = new TreeView<>();
        projectTreeView.getStyleClass().add("tree-view");
        VBox.setVgrow(projectTreeView, Priority.ALWAYS);

        projectTreeView.setCellFactory(tv -> {
            TreeCell<Object> cell = new TreeCell<>() {
                @Override
                protected void updateItem(Object item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        setText(item.toString());
                    }
                }
            };

            // Right click selects item before showing context menu
            cell.setOnContextMenuRequested(e -> {
                if (!cell.isEmpty() && cell.getTreeItem() != null) {
                    projectTreeView.getSelectionModel().select(cell.getTreeItem());
                }
            });

            // Drag detection
            cell.setOnDragDetected(event -> {
                if (cell.isEmpty() || cell.getItem() == null) return;
                Object item = cell.getItem();
                if (item.equals(currentProject.getName()) || cell.getTreeItem() == projectTreeView.getRoot()) {
                    return; // Root project cannot be dragged
                }
                Dragboard db = cell.startDragAndDrop(TransferMode.MOVE);
                try {
                    db.setDragView(cell.snapshot(null, null));
                } catch (Exception ignored) {}
                ClipboardContent cc = new ClipboardContent();
                cc.putString("echoload-tree-node");
                db.setContent(cc);
                draggedTreeItem = item;
                event.consume();
            });

            // Drag over
            cell.setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && "echoload-tree-node".equals(db.getString()) && draggedTreeItem != null) {
                    if (!cell.isEmpty() && cell.getItem() != null && cell.getItem() != draggedTreeItem) {
                        if (isValidTreeDrop(draggedTreeItem, cell.getItem())) {
                            event.acceptTransferModes(TransferMode.MOVE);
                            event.consume();
                        }
                    }
                }
            });

            // Drag entered: blue drop target indicator line and highlight
            cell.setOnDragEntered(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && "echoload-tree-node".equals(db.getString()) && draggedTreeItem != null) {
                    if (!cell.isEmpty() && cell.getItem() != null && cell.getItem() != draggedTreeItem) {
                        if (isValidTreeDrop(draggedTreeItem, cell.getItem())) {
                            cell.setStyle("-fx-background-color: rgba(59, 130, 246, 0.35); -fx-border-color: #38bdf8; -fx-border-width: 2 0 2 0; -fx-background-radius: 4px;");
                        }
                    }
                }
            });

            cell.setOnDragExited(event -> {
                cell.setStyle("");
            });

            // Drop execution
            cell.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasString() && "echoload-tree-node".equals(db.getString()) && draggedTreeItem != null) {
                    if (!cell.isEmpty() && cell.getItem() != null && cell.getItem() != draggedTreeItem) {
                        Object target = cell.getItem();
                        boolean dropAfter = event.getY() > (cell.getHeight() / 2.0);
                        success = executeTreeDrop(draggedTreeItem, target, dropAfter);
                    }
                }
                event.setDropCompleted(success);
                event.consume();
            });

            cell.setOnDragDone(event -> {
                draggedTreeItem = null;
                cell.setStyle("");
            });

            return cell;
        });

        // Allow dropping TestModule onto tree background to move to end
        projectTreeView.setOnDragOver(event -> {
            Dragboard db = event.getDragboard();
            if (db.hasString() && "echoload-tree-node".equals(db.getString()) && draggedTreeItem instanceof TestModule) {
                event.acceptTransferModes(TransferMode.MOVE);
                event.consume();
            }
        });
        projectTreeView.setOnDragDropped(event -> {
            if (draggedTreeItem instanceof TestModule mod) {
                int srcIdx = currentProject.getModules().indexOf(mod);
                int lastIdx = currentProject.getModules().size() - 1;
                if (srcIdx >= 0 && srcIdx != lastIdx) {
                    currentProject.getModules().remove(srcIdx);
                    currentProject.getModules().add(mod);
                    refreshProjectTree();
                    selectTreeItem(mod);
                    event.setDropCompleted(true);
                    event.consume();
                    return;
                }
            }
            event.setDropCompleted(false);
            event.consume();
        });

        projectTreeView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            syncCurrentStepTablesToModel();
            if (newVal == null || newVal.getValue() == null) return;
            Object val = newVal.getValue();
            if (val instanceof TestStep step) {
                selectedStep = step;
                selectedTestCase = findCaseContainingStep(step);
                selectedTestModule = selectedTestCase != null ? findModuleContainingCase(selectedTestCase) : null;
                loadStepToEditor(step);
                showStepEditor();
                centerTabPane.getSelectionModel().select(tabEditor);
            } else if (val instanceof TestCase tc) {
                selectedTestCase = tc;
                selectedTestModule = findModuleContainingCase(tc);
                loadTestCaseToEditor(tc);
                showTestCaseEditor();
                centerTabPane.getSelectionModel().select(tabEditor);
            } else if (val instanceof TestModule tm) {
                selectedTestModule = tm;
                loadModuleToEditor(tm);
                showModuleEditor();
                centerTabPane.getSelectionModel().select(tabEditor);
            }
        });

        // Context Menu for Tree
        ContextMenu contextMenu = new ContextMenu();
        MenuItem miAddCase = new MenuItem("+ Add Test Case");
        miAddCase.setOnAction(e -> {
            TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
            if (selected != null) {
                TestModule targetModule = null;
                if (selected.getValue() instanceof TestModule m) {
                    targetModule = m;
                } else if (selected.getValue() instanceof TestCase tc) {
                    targetModule = findModuleContainingCase(tc);
                }
                if (targetModule != null) {
                    TestCase tc = new TestCase("New Test Case");
                    tc.getSteps().add(new TestStep("New Request", HttpMethod.GET, "https://httpbin.org/get"));
                    targetModule.getTestCases().add(tc);
                    refreshProjectTree();
                    selectTreeItem(tc);
                }
            }
        });

        MenuItem miAddStep = new MenuItem("+ Add HTTP Step");
        miAddStep.setOnAction(e -> {
            TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
            if (selected != null) {
                TestCase targetCase = null;
                if (selected.getValue() instanceof TestCase tc) {
                    targetCase = tc;
                } else if (selected.getValue() instanceof TestStep step) {
                    targetCase = findCaseContainingStep(step);
                }
                if (targetCase != null) {
                    TestStep s = new TestStep("GET Request", HttpMethod.GET, "https://httpbin.org/get");
                    targetCase.getSteps().add(s);
                    refreshProjectTree();
                    selectTreeItem(s);
                }
            }
        });

        MenuItem miDelete = new MenuItem("🗑 Delete Item");
        miDelete.setOnAction(e -> {
            TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.getValue() != null) {
                deleteTreeItem(selected.getValue());
                refreshProjectTree();
            }
        });

        contextMenu.getItems().addAll(miAddCase, miAddStep, new SeparatorMenuItem(), miDelete);
        projectTreeView.setContextMenu(contextMenu);

        sidebar.getChildren().addAll(barHeader, projectTreeView);
        return sidebar;
    }

    private Node buildCenterTabs() {
        centerTabPane = new TabPane();
        centerTabPane.getStyleClass().add("tab-pane");

        // Tab 1: Step / Case / Module Editor (Dynamic)
        tabEditor = new Tab("📝  Test Step Editor");
        tabEditor.setClosable(false);
        editorContainer = new StackPane();
        stepEditorView = buildStepEditorTab();
        testCaseEditorView = buildTestCaseEditorTab();
        moduleEditorView = buildModuleEditorTab();
        editorContainer.getChildren().addAll(stepEditorView, testCaseEditorView, moduleEditorView);
        tabEditor.setContent(editorContainer);
        showStepEditor();

        // Tab 2: VUser & CSV Config
        Tab tabVUser = new Tab("👥  VUser & CSV Import");
        tabVUser.setClosable(false);
        tabVUser.setContent(buildVUserAndCsvTab());

        // Tab 3: Live Load Monitor
        Tab tabMonitor = new Tab("📊  Live Monitor");
        tabMonitor.setClosable(false);
        tabMonitor.setContent(buildLiveMonitorTab());

        // Tab 4: Summary Report
        Tab tabSummary = new Tab("📈  Summary Report");
        tabSummary.setClosable(false);
        tabSummary.setContent(buildSummaryReportTab());

        centerTabPane.getTabs().addAll(tabEditor, tabVUser, tabMonitor, tabSummary);
        centerTabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (oldTab == tabVUser) {
                syncVUserFromForm();
                autoSaveProjectSilently();
            } else if (newTab == tabVUser) {
                loadVUserToForm();
            } else if (newTab == tabSummary) {
                if (jmeterSummaryList.isEmpty()) {
                    refreshSummaryReport();
                }
            }
        });
        return centerTabPane;
    }

    private void showStepEditor() {
        if (stepEditorView != null) {
            stepEditorView.setVisible(true);
            stepEditorView.setManaged(true);
        }
        if (testCaseEditorView != null) {
            testCaseEditorView.setVisible(false);
            testCaseEditorView.setManaged(false);
        }
        if (moduleEditorView != null) {
            moduleEditorView.setVisible(false);
            moduleEditorView.setManaged(false);
        }
        if (tabEditor != null) tabEditor.setText("📝  Test Step Editor");
    }

    private void showTestCaseEditor() {
        if (stepEditorView != null) {
            stepEditorView.setVisible(false);
            stepEditorView.setManaged(false);
        }
        if (testCaseEditorView != null) {
            testCaseEditorView.setVisible(true);
            testCaseEditorView.setManaged(true);
        }
        if (moduleEditorView != null) {
            moduleEditorView.setVisible(false);
            moduleEditorView.setManaged(false);
        }
        if (tabEditor != null) tabEditor.setText("📋  Test Case Editor");
    }

    private void showModuleEditor() {
        if (stepEditorView != null) {
            stepEditorView.setVisible(false);
            stepEditorView.setManaged(false);
        }
        if (testCaseEditorView != null) {
            testCaseEditorView.setVisible(false);
            testCaseEditorView.setManaged(false);
        }
        if (moduleEditorView != null) {
            moduleEditorView.setVisible(true);
            moduleEditorView.setManaged(true);
        }
        if (tabEditor != null) tabEditor.setText("📁  Module Editor");
    }

    private Node buildStepEditorTab() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(14));

        // Breadcrumb flow row
        HBox navRow = new HBox(8);
        navRow.setAlignment(Pos.CENTER_LEFT);
        navRow.setStyle("-fx-background-color: #1a1e2b; -fx-padding: 6 10; -fx-background-radius: 4; -fx-border-color: #2b3348; -fx-border-radius: 4;");
        Label lblNav = new Label("🧭 Flow:");
        lblNav.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold;");
        btnStepParentCase = new Button("📋 Test Case");
        btnStepParentCase.getStyleClass().add("btn-action-small");
        btnStepParentCase.setStyle("-fx-font-size: 11px; -fx-padding: 3 8;");
        btnStepParentCase.setOnAction(e -> {
            if (selectedTestCase != null) {
                selectTreeItem(selectedTestCase);
            }
        });
        Label lblArrow = new Label("➔");
        lblArrow.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        lblStepCurrentBadge = new Label("Step");
        lblStepCurrentBadge.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-font-weight: bold;");
        navRow.getChildren().addAll(lblNav, btnStepParentCase, lblArrow, lblStepCurrentBadge);

        // Step Name & Enable row
        HBox topRow = new HBox(10);
        topRow.setAlignment(Pos.CENTER_LEFT);

        txtStepName = new TextField();
        txtStepName.setPromptText("Step Name (e.g. User Login)");
        HBox.setHgrow(txtStepName, Priority.ALWAYS);
        txtStepName.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                selectedStep.setName(n);
                projectTreeView.refresh();
            }
        });

        chkStepEnabled = new CheckBox("Enabled");
        chkStepEnabled.setSelected(true);
        chkStepEnabled.selectedProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) selectedStep.setEnabled(n);
        });

        Label lblDelay = new Label("Think Time (ms):");
        txtDelayMs = new TextField("0");
        txtDelayMs.setPrefWidth(70);
        txtDelayMs.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                try {
                    selectedStep.setDelayMs(Long.parseLong(n.trim()));
                } catch (Exception ignored) {}
            }
        });

        topRow.getChildren().addAll(new Label("Step:"), txtStepName, chkStepEnabled, lblDelay, txtDelayMs);

        // HTTP URL & Method Row
        HBox urlRow = new HBox(8);
        urlRow.setAlignment(Pos.CENTER_LEFT);

        cmbMethod = new ComboBox<>(FXCollections.observableArrayList(HttpMethod.values()));
        cmbMethod.setValue(HttpMethod.GET);
        cmbMethod.valueProperty().addListener((obs, o, n) -> {
            if (selectedStep != null && n != null) {
                selectedStep.getRequest().setMethod(n);
                projectTreeView.refresh();
            }
        });

        lblBaseUrlBadge = new Label();
        lblBaseUrlBadge.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #60a5fa; " +
                "-fx-padding: 6 10; -fx-border-color: #3b82f6; -fx-border-radius: 4; " +
                "-fx-background-radius: 4; -fx-font-size: 12px; -fx-font-weight: bold; -fx-cursor: hand;");
        lblBaseUrlBadge.setOnMouseClicked(e -> showEnvironmentDialog());
        updateEnvironmentButtonText();

        txtUrl = new TextField();
        txtUrl.setPromptText("Path (e.g. /api/home) or full URL (supports ${var})");
        HBox.setHgrow(txtUrl, Priority.ALWAYS);
        txtUrl.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                selectedStep.getRequest().setUrl(n);
                syncPathVariablesFromUrl(n);
            }
        });

        Button btnImportCurl = new Button("Import cURL");
        btnImportCurl.getStyleClass().add("btn-secondary");
        btnImportCurl.setOnAction(e -> showCurlImportDialog());

        Button btnTestRequest = new Button("Test Request");
        btnTestRequest.getStyleClass().add("btn-action-small");
        btnTestRequest.setOnAction(e -> testSelectedRequest(btnTestRequest));

        Button btnSaveStep = new Button("💾 Save Step");
        btnSaveStep.getStyleClass().add("btn-secondary");
        btnSaveStep.setOnAction(e -> {
            syncCurrentStepTablesToModel();
            try {
                ProjectStorage.saveSystemProject(currentProject);
            } catch (Exception ignored) {}
            showAlert(Alert.AlertType.INFORMATION, "Step Saved", "บันทึกข้อมูล Step เรียบร้อยแล้ว");
        });

        urlRow.getChildren().addAll(cmbMethod, lblBaseUrlBadge, txtUrl, btnImportCurl, btnTestRequest, btnSaveStep);

        // Sub Tabs for Step details
        TabPane stepSubTabs = new TabPane();
        VBox.setVgrow(stepSubTabs, Priority.ALWAYS);

        // Headers Tab
        Tab tabHeaders = new Tab("Headers");
        tabHeaders.setClosable(false);
        tabHeaders.setContent(buildHeadersView());

        // Params Tab
        Tab tabParams = new Tab("Params");
        tabParams.setClosable(false);
        tabParams.setContent(buildParamsView());

        // Path Tab (EchoAPI / Postman Path Variables)
        tabPath = new Tab("Path");
        tabPath.setClosable(false);
        tabPath.setContent(buildPathVariablesView());

        // Body Tab
        Tab tabBody = new Tab("Body");
        tabBody.setClosable(false);
        tabBody.setContent(buildBodyView());

        // Extractors Tab (EchoAPI feature)
        Tab tabExtract = new Tab("Extractors (Chaining)");
        tabExtract.setClosable(false);
        tabExtract.setContent(buildExtractorsView());

        Tab tabPostScript = new Tab("Post Script (Variables)");
        tabPostScript.setClosable(false);
        tabPostScript.setContent(buildPostScriptView());

        // Assertions Tab
        Tab tabAssert = new Tab("Assertions");
        tabAssert.setClosable(false);
        tabAssert.setContent(buildAssertionsView());

        stepSubTabs.getTabs().addAll(tabHeaders, tabParams, tabPath, tabBody, tabExtract, tabPostScript, tabAssert);

        container.getChildren().addAll(navRow, topRow, urlRow, stepSubTabs);
        return container;
    }

    private Node buildTestCaseEditorTab() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(14));

        // Header Row: Badge, Module, Case Name, Enabled, Actions
        HBox headerRow = new HBox(10);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label badgeCase = new Label("📋 TEST CASE");
        badgeCase.setStyle("-fx-background-color: #2e1065; -fx-text-fill: #c084fc; -fx-padding: 5 10; " +
                "-fx-background-radius: 4; -fx-border-color: #7c3aed; -fx-border-radius: 4; " +
                "-fx-font-size: 11px; -fx-font-weight: bold;");

        lblCaseModuleBadge = new Label("📁 Module");
        lblCaseModuleBadge.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #38bdf8; -fx-padding: 5 10; " +
                "-fx-background-radius: 4; -fx-border-color: #0284c7; -fx-border-radius: 4; " +
                "-fx-font-size: 11px; -fx-font-weight: bold; -fx-cursor: hand;");
        lblCaseModuleBadge.setOnMouseClicked(e -> {
            if (selectedTestModule != null) {
                selectTreeItem(selectedTestModule);
            }
        });

        txtCaseName = new TextField();
        txtCaseName.setPromptText("Test Case Name (e.g. User Login & Token Extraction)");
        HBox.setHgrow(txtCaseName, Priority.ALWAYS);
        txtCaseName.textProperty().addListener((obs, o, n) -> {
            if (selectedTestCase != null) {
                selectedTestCase.setName(n);
                projectTreeView.refresh();
            }
        });

        chkCaseEnabled = new CheckBox("Enabled");
        chkCaseEnabled.setSelected(true);
        chkCaseEnabled.selectedProperty().addListener((obs, o, n) -> {
            if (selectedTestCase != null) {
                selectedTestCase.setEnabled(n);
                projectTreeView.refresh();
            }
        });

        Button btnAddStep = new Button("+ Add Step");
        btnAddStep.getStyleClass().add("btn-action-small");
        btnAddStep.setOnAction(e -> {
            if (selectedTestCase != null) {
                TestStep s = new TestStep("GET Request", HttpMethod.GET, "https://httpbin.org/get");
                selectedTestCase.getSteps().add(s);
                caseStepsList.setAll(selectedTestCase.getSteps());
                refreshProjectTree();
                updateCaseSummary(selectedTestCase);
                selectTreeItem(s);
            }
        });

        Button btnImportCurlCase = new Button("Import cURL");
        btnImportCurlCase.getStyleClass().add("btn-secondary");
        btnImportCurlCase.setOnAction(e -> showCurlImportDialogForCase());

        Button btnSaveCase = new Button("💾 Save Case");
        btnSaveCase.getStyleClass().add("btn-secondary");
        btnSaveCase.setOnAction(e -> {
            try {
                ProjectStorage.saveSystemProject(currentProject);
                showAlert(Alert.AlertType.INFORMATION, "Case Saved", "บันทึกข้อมูล Test Case เรียบร้อยแล้ว");
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Save Failed", ex.getMessage());
            }
        });

        headerRow.getChildren().addAll(badgeCase, lblCaseModuleBadge, new Label("Case:"), txtCaseName, chkCaseEnabled, btnAddStep, btnImportCurlCase, btnSaveCase);

        // Description row
        HBox descRow = new HBox(10);
        descRow.setAlignment(Pos.CENTER_LEFT);
        Label lblDesc = new Label("Description:");
        txtCaseDesc = new TextArea();
        txtCaseDesc.setPromptText("Optional description or user story for this test case");
        txtCaseDesc.setPrefRowCount(2);
        HBox.setHgrow(txtCaseDesc, Priority.ALWAYS);
        txtCaseDesc.textProperty().addListener((obs, o, n) -> {
            if (selectedTestCase != null) {
                selectedTestCase.setDescription(n);
            }
        });
        descRow.getChildren().addAll(lblDesc, txtCaseDesc);

        // Steps Title & Stats
        HBox stepsHeader = new HBox(12);
        stepsHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblStepsTitle = new Label("Test Steps in this Case:");
        lblStepsTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #e2e8f0; -fx-font-size: 13px;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        lblCaseSummary = new Label("Steps: 0 (0 enabled)");
        lblCaseSummary.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        stepsHeader.getChildren().addAll(lblStepsTitle, spacer, lblCaseSummary);

        // Table of Steps
        tblCaseSteps = new TableView<>();
        tblCaseSteps.getStyleClass().add("table-view");
        tblCaseSteps.setItems(caseStepsList);
        VBox.setVgrow(tblCaseSteps, Priority.ALWAYS);

        TableColumn<TestStep, Number> colIndex = new TableColumn<>("#");
        colIndex.setPrefWidth(45);
        colIndex.setCellValueFactory(cellData -> new SimpleIntegerProperty(
                caseStepsList.indexOf(cellData.getValue()) + 1));
        colIndex.setStyle("-fx-alignment: CENTER;");

        TableColumn<TestStep, Boolean> colEn = new TableColumn<>("En");
        colEn.setPrefWidth(50);
        colEn.setCellValueFactory(cellData -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(cellData.getValue().isEnabled());
            prop.addListener((obs, o, n) -> {
                cellData.getValue().setEnabled(n);
                projectTreeView.refresh();
                if (selectedTestCase != null) updateCaseSummary(selectedTestCase);
            });
            return prop;
        });
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setStyle("-fx-alignment: CENTER;");

        TableColumn<TestStep, String> colMethod = new TableColumn<>("Method");
        colMethod.setPrefWidth(80);
        colMethod.setCellValueFactory(cellData -> new SimpleStringProperty(
                cellData.getValue().getRequest() != null && cellData.getValue().getRequest().getMethod() != null
                        ? cellData.getValue().getRequest().getMethod().name() : "GET"));
        colMethod.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String method, boolean empty) {
                super.updateItem(method, empty);
                if (empty || method == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Label badge = new Label(method);
                    String color = switch (method.toUpperCase()) {
                        case "GET" -> "#10b981";
                        case "POST" -> "#3b82f6";
                        case "PUT" -> "#f59e0b";
                        case "DELETE" -> "#ef4444";
                        case "PATCH" -> "#8b5cf6";
                        default -> "#94a3b8";
                    };
                    badge.setStyle("-fx-background-color: transparent; -fx-text-fill: " + color + "; " +
                            "-fx-border-color: " + color + "; -fx-border-radius: 3; -fx-padding: 2 6; " +
                            "-fx-font-weight: bold; -fx-font-size: 10px;");
                    setGraphic(badge);
                    setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                    setAlignment(Pos.CENTER);
                }
            }
        });

        TableColumn<TestStep, String> colName = new TableColumn<>("Step Name");
        colName.setPrefWidth(220);
        colName.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getName()));
        colName.setCellFactory(TextFieldTableCell.forTableColumn());
        colName.setOnEditCommit(e -> {
            e.getRowValue().setName(e.getNewValue());
            projectTreeView.refresh();
        });

        TableColumn<TestStep, String> colUrl = new TableColumn<>("URL / Endpoint");
        colUrl.setPrefWidth(280);
        colUrl.setCellValueFactory(cellData -> new SimpleStringProperty(
                cellData.getValue().getRequest() != null ? cellData.getValue().getRequest().getUrl() : ""));

        TableColumn<TestStep, String> colDelay = new TableColumn<>("Think Time");
        colDelay.setPrefWidth(90);
        colDelay.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getDelayMs() + " ms"));
        colDelay.setStyle("-fx-alignment: CENTER;");

        TableColumn<TestStep, String> colExt = new TableColumn<>("Extractors");
        colExt.setPrefWidth(85);
        colExt.setCellValueFactory(cellData -> {
            int count = cellData.getValue().getExtractors() != null ? cellData.getValue().getExtractors().size() : 0;
            return new SimpleStringProperty(count > 0 ? count + " var(s)" : "-");
        });
        colExt.setStyle("-fx-alignment: CENTER;");

        TableColumn<TestStep, String> colAssert = new TableColumn<>("Assertions");
        colAssert.setPrefWidth(85);
        colAssert.setCellValueFactory(cellData -> {
            int count = cellData.getValue().getAssertions() != null ? cellData.getValue().getAssertions().size() : 0;
            return new SimpleStringProperty(count > 0 ? count + " rule(s)" : "-");
        });
        colAssert.setStyle("-fx-alignment: CENTER;");

        tblCaseSteps.getColumns().addAll(colIndex, colEn, colMethod, colName, colUrl, colDelay, colExt, colAssert);
        tblCaseSteps.setEditable(true);

        tblCaseSteps.setRowFactory(tv -> {
            TableRow<TestStep> row = new TableRow<>();

            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    selectTreeItem(row.getItem());
                }
            });

            row.setOnDragDetected(event -> {
                if (!row.isEmpty()) {
                    draggedCaseStepIndex = row.getIndex();
                    Dragboard db = row.startDragAndDrop(TransferMode.MOVE);
                    try {
                        db.setDragView(row.snapshot(null, null));
                    } catch (Exception ignored) {}
                    ClipboardContent cc = new ClipboardContent();
                    cc.putString("step-row:" + row.getIndex());
                    db.setContent(cc);
                    event.consume();
                }
            });

            row.setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith("step-row:") && draggedCaseStepIndex != null) {
                    if (row.getIndex() != draggedCaseStepIndex) {
                        event.acceptTransferModes(TransferMode.MOVE);
                        event.consume();
                    }
                }
            });

            row.setOnDragEntered(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith("step-row:") && draggedCaseStepIndex != null) {
                    if (row.getIndex() != draggedCaseStepIndex) {
                        row.setStyle("-fx-background-color: rgba(59, 130, 246, 0.25); -fx-border-color: #3b82f6; -fx-border-width: 2 0 2 0;");
                    }
                }
            });

            row.setOnDragExited(event -> {
                row.setStyle("");
            });

            row.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasString() && db.getString().startsWith("step-row:") && draggedCaseStepIndex != null && selectedTestCase != null) {
                    int srcIdx = draggedCaseStepIndex;
                    int dstIdx = row.isEmpty() ? selectedTestCase.getSteps().size() - 1 : row.getIndex();
                    if (srcIdx >= 0 && srcIdx < selectedTestCase.getSteps().size() && dstIdx >= 0 && dstIdx < selectedTestCase.getSteps().size() && srcIdx != dstIdx) {
                        TestStep step = selectedTestCase.getSteps().remove(srcIdx);
                        selectedTestCase.getSteps().add(dstIdx, step);
                        caseStepsList.setAll(selectedTestCase.getSteps());
                        refreshProjectTree();
                        tblCaseSteps.getSelectionModel().select(dstIdx);
                        updateCaseSummary(selectedTestCase);
                        success = true;
                    }
                }
                event.setDropCompleted(success);
                event.consume();
            });

            row.setOnDragDone(event -> {
                draggedCaseStepIndex = null;
                row.setStyle("");
            });

            return row;
        });

        tblCaseSteps.setOnDragOver(event -> {
            if (event.getDragboard().hasString() && event.getDragboard().getString().startsWith("step-row:") && draggedCaseStepIndex != null) {
                event.acceptTransferModes(TransferMode.MOVE);
                event.consume();
            }
        });
        tblCaseSteps.setOnDragDropped(event -> {
            if (draggedCaseStepIndex != null && selectedTestCase != null) {
                int srcIdx = draggedCaseStepIndex;
                int dstIdx = selectedTestCase.getSteps().size() - 1;
                if (srcIdx >= 0 && srcIdx < selectedTestCase.getSteps().size() && srcIdx != dstIdx) {
                    TestStep step = selectedTestCase.getSteps().remove(srcIdx);
                    selectedTestCase.getSteps().add(step);
                    caseStepsList.setAll(selectedTestCase.getSteps());
                    refreshProjectTree();
                    tblCaseSteps.getSelectionModel().select(step);
                    updateCaseSummary(selectedTestCase);
                    event.setDropCompleted(true);
                    event.consume();
                    return;
                }
            }
            event.setDropCompleted(false);
            event.consume();
        });

        HBox bottomBar = new HBox(8);
        bottomBar.setAlignment(Pos.CENTER_LEFT);

        Button btnUp = new Button("▲ Move Up");
        btnUp.getStyleClass().add("btn-secondary");
        btnUp.setOnAction(e -> moveCaseStepUp());

        Button btnDown = new Button("▼ Move Down");
        btnDown.getStyleClass().add("btn-secondary");
        btnDown.setOnAction(e -> moveCaseStepDown());

        Button btnDuplicate = new Button("📋 Duplicate");
        btnDuplicate.getStyleClass().add("btn-secondary");
        btnDuplicate.setOnAction(e -> duplicateCaseStep());

        Button btnDelete = new Button("🗑 Delete Step");
        btnDelete.getStyleClass().add("btn-danger");
        btnDelete.setOnAction(e -> deleteCaseStep());

        Region bSpacer = new Region();
        HBox.setHgrow(bSpacer, Priority.ALWAYS);

        Button btnEditStep = new Button("📝 Edit Selected Step");
        btnEditStep.getStyleClass().add("btn-action-small");
        btnEditStep.setOnAction(e -> {
            TestStep step = tblCaseSteps.getSelectionModel().getSelectedItem();
            if (step != null) {
                selectTreeItem(step);
            } else {
                showAlert(Alert.AlertType.INFORMATION, "Select Step", "กรุณาเลือก Step ในตารางก่อน");
            }
        });

        Button btnRunCase = new Button("▶ Test Run Case");
        btnRunCase.getStyleClass().add("btn-primary");
        btnRunCase.setOnAction(e -> dryRunTestCase(btnRunCase));

        bottomBar.getChildren().addAll(btnUp, btnDown, btnDuplicate, btnDelete, bSpacer, btnEditStep, btnRunCase);

        container.getChildren().addAll(headerRow, descRow, stepsHeader, tblCaseSteps, bottomBar);
        return container;
    }

    private Node buildModuleEditorTab() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(14));

        HBox headerRow = new HBox(10);
        headerRow.setAlignment(Pos.CENTER_LEFT);

        Label badgeModule = new Label("📁 MODULE");
        badgeModule.setStyle("-fx-background-color: #1e293b; -fx-text-fill: #38bdf8; -fx-padding: 5 10; " +
                "-fx-background-radius: 4; -fx-border-color: #0284c7; -fx-border-radius: 4; " +
                "-fx-font-size: 11px; -fx-font-weight: bold;");

        txtModuleName = new TextField();
        txtModuleName.setPromptText("Module Name (e.g. 01. Auth & Users)");
        HBox.setHgrow(txtModuleName, Priority.ALWAYS);
        txtModuleName.textProperty().addListener((obs, o, n) -> {
            if (selectedTestModule != null) {
                selectedTestModule.setName(n);
                projectTreeView.refresh();
            }
        });

        chkModuleEnabled = new CheckBox("Enabled");
        chkModuleEnabled.setSelected(true);
        chkModuleEnabled.selectedProperty().addListener((obs, o, n) -> {
            if (selectedTestModule != null) {
                selectedTestModule.setEnabled(n);
                projectTreeView.refresh();
            }
        });

        Button btnAddCase = new Button("+ Add Test Case");
        btnAddCase.getStyleClass().add("btn-action-small");
        btnAddCase.setOnAction(e -> {
            if (selectedTestModule != null) {
                TestCase tc = new TestCase("New Test Case");
                tc.getSteps().add(new TestStep("New Request", HttpMethod.GET, "https://httpbin.org/get"));
                selectedTestModule.getTestCases().add(tc);
                moduleCasesList.setAll(selectedTestModule.getTestCases());
                refreshProjectTree();
                selectTreeItem(tc);
            }
        });

        Button btnSaveModule = new Button("💾 Save Project");
        btnSaveModule.getStyleClass().add("btn-secondary");
        btnSaveModule.setOnAction(e -> {
            try {
                ProjectStorage.saveSystemProject(currentProject);
                showAlert(Alert.AlertType.INFORMATION, "Module Saved", "บันทึกข้อมูลเรียบร้อยแล้ว");
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Save Failed", ex.getMessage());
            }
        });

        headerRow.getChildren().addAll(badgeModule, new Label("Module:"), txtModuleName, chkModuleEnabled, btnAddCase, btnSaveModule);

        HBox descRow = new HBox(10);
        descRow.setAlignment(Pos.CENTER_LEFT);
        Label lblDesc = new Label("Description:");
        txtModuleDesc = new TextArea();
        txtModuleDesc.setPromptText("Optional description of this module");
        txtModuleDesc.setPrefRowCount(2);
        HBox.setHgrow(txtModuleDesc, Priority.ALWAYS);
        txtModuleDesc.textProperty().addListener((obs, o, n) -> {
            if (selectedTestModule != null) {
                selectedTestModule.setDescription(n);
            }
        });
        descRow.getChildren().addAll(lblDesc, txtModuleDesc);

        HBox casesHeader = new HBox(12);
        casesHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblCasesTitle = new Label("Test Cases in this Module:");
        lblCasesTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #e2e8f0; -fx-font-size: 13px;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        lblModuleSummary = new Label("Cases: 0");
        lblModuleSummary.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        casesHeader.getChildren().addAll(lblCasesTitle, spacer, lblModuleSummary);

        tblModuleCases = new TableView<>();
        tblModuleCases.getStyleClass().add("table-view");
        tblModuleCases.setItems(moduleCasesList);
        VBox.setVgrow(tblModuleCases, Priority.ALWAYS);

        TableColumn<TestCase, Number> colIndex = new TableColumn<>("#");
        colIndex.setPrefWidth(45);
        colIndex.setCellValueFactory(cellData -> new SimpleIntegerProperty(
                moduleCasesList.indexOf(cellData.getValue()) + 1));
        colIndex.setStyle("-fx-alignment: CENTER;");

        TableColumn<TestCase, Boolean> colEn = new TableColumn<>("En");
        colEn.setPrefWidth(50);
        colEn.setCellValueFactory(cellData -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(cellData.getValue().isEnabled());
            prop.addListener((obs, o, n) -> {
                cellData.getValue().setEnabled(n);
                projectTreeView.refresh();
                if (selectedTestModule != null) updateModuleSummary(selectedTestModule);
            });
            return prop;
        });
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setStyle("-fx-alignment: CENTER;");

        TableColumn<TestCase, String> colName = new TableColumn<>("Test Case Name");
        colName.setPrefWidth(260);
        colName.setCellValueFactory(cellData -> new SimpleStringProperty(cellData.getValue().getName()));
        colName.setCellFactory(TextFieldTableCell.forTableColumn());
        colName.setOnEditCommit(e -> {
            e.getRowValue().setName(e.getNewValue());
            projectTreeView.refresh();
        });

        TableColumn<TestCase, String> colDesc = new TableColumn<>("Description");
        colDesc.setPrefWidth(300);
        colDesc.setCellValueFactory(cellData -> new SimpleStringProperty(
                cellData.getValue().getDescription() != null ? cellData.getValue().getDescription() : ""));

        TableColumn<TestCase, String> colSteps = new TableColumn<>("Steps");
        colSteps.setPrefWidth(100);
        colSteps.setCellValueFactory(cellData -> new SimpleStringProperty(
                cellData.getValue().getSteps() != null ? cellData.getValue().getSteps().size() + " steps" : "0 steps"));
        colSteps.setStyle("-fx-alignment: CENTER;");

        tblModuleCases.getColumns().addAll(colIndex, colEn, colName, colDesc, colSteps);
        tblModuleCases.setEditable(true);

        tblModuleCases.setRowFactory(tv -> {
            TableRow<TestCase> row = new TableRow<>();

            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    selectTreeItem(row.getItem());
                }
            });

            row.setOnDragDetected(event -> {
                if (!row.isEmpty()) {
                    draggedModuleCaseIndex = row.getIndex();
                    Dragboard db = row.startDragAndDrop(TransferMode.MOVE);
                    try {
                        db.setDragView(row.snapshot(null, null));
                    } catch (Exception ignored) {}
                    ClipboardContent cc = new ClipboardContent();
                    cc.putString("case-row:" + row.getIndex());
                    db.setContent(cc);
                    event.consume();
                }
            });

            row.setOnDragOver(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith("case-row:") && draggedModuleCaseIndex != null) {
                    if (row.getIndex() != draggedModuleCaseIndex) {
                        event.acceptTransferModes(TransferMode.MOVE);
                        event.consume();
                    }
                }
            });

            row.setOnDragEntered(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && db.getString().startsWith("case-row:") && draggedModuleCaseIndex != null) {
                    if (row.getIndex() != draggedModuleCaseIndex) {
                        row.setStyle("-fx-background-color: rgba(59, 130, 246, 0.25); -fx-border-color: #3b82f6; -fx-border-width: 2 0 2 0;");
                    }
                }
            });

            row.setOnDragExited(event -> {
                row.setStyle("");
            });

            row.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasString() && db.getString().startsWith("case-row:") && draggedModuleCaseIndex != null && selectedTestModule != null) {
                    int srcIdx = draggedModuleCaseIndex;
                    int dstIdx = row.isEmpty() ? selectedTestModule.getTestCases().size() - 1 : row.getIndex();
                    if (srcIdx >= 0 && srcIdx < selectedTestModule.getTestCases().size() && dstIdx >= 0 && dstIdx < selectedTestModule.getTestCases().size() && srcIdx != dstIdx) {
                        TestCase tc = selectedTestModule.getTestCases().remove(srcIdx);
                        selectedTestModule.getTestCases().add(dstIdx, tc);
                        moduleCasesList.setAll(selectedTestModule.getTestCases());
                        refreshProjectTree();
                        tblModuleCases.getSelectionModel().select(dstIdx);
                        updateModuleSummary(selectedTestModule);
                        success = true;
                    }
                }
                event.setDropCompleted(success);
                event.consume();
            });

            row.setOnDragDone(event -> {
                draggedModuleCaseIndex = null;
                row.setStyle("");
            });

            return row;
        });

        tblModuleCases.setOnDragOver(event -> {
            if (event.getDragboard().hasString() && event.getDragboard().getString().startsWith("case-row:") && draggedModuleCaseIndex != null) {
                event.acceptTransferModes(TransferMode.MOVE);
                event.consume();
            }
        });
        tblModuleCases.setOnDragDropped(event -> {
            if (draggedModuleCaseIndex != null && selectedTestModule != null) {
                int srcIdx = draggedModuleCaseIndex;
                int dstIdx = selectedTestModule.getTestCases().size() - 1;
                if (srcIdx >= 0 && srcIdx < selectedTestModule.getTestCases().size() && srcIdx != dstIdx) {
                    TestCase tc = selectedTestModule.getTestCases().remove(srcIdx);
                    selectedTestModule.getTestCases().add(tc);
                    moduleCasesList.setAll(selectedTestModule.getTestCases());
                    refreshProjectTree();
                    tblModuleCases.getSelectionModel().select(tc);
                    updateModuleSummary(selectedTestModule);
                    event.setDropCompleted(true);
                    event.consume();
                    return;
                }
            }
            event.setDropCompleted(false);
            event.consume();
        });

        HBox bottomBar = new HBox(8);
        bottomBar.setAlignment(Pos.CENTER_LEFT);

        Button btnUp = new Button("▲ Move Up");
        btnUp.getStyleClass().add("btn-secondary");
        btnUp.setOnAction(e -> {
            if (selectedTestModule == null || tblModuleCases == null) return;
            int idx = tblModuleCases.getSelectionModel().getSelectedIndex();
            if (idx > 0) {
                Collections.swap(selectedTestModule.getTestCases(), idx, idx - 1);
                moduleCasesList.setAll(selectedTestModule.getTestCases());
                refreshProjectTree();
                tblModuleCases.getSelectionModel().select(idx - 1);
            }
        });

        Button btnDown = new Button("▼ Move Down");
        btnDown.getStyleClass().add("btn-secondary");
        btnDown.setOnAction(e -> {
            if (selectedTestModule == null || tblModuleCases == null) return;
            int idx = tblModuleCases.getSelectionModel().getSelectedIndex();
            if (idx >= 0 && idx < selectedTestModule.getTestCases().size() - 1) {
                Collections.swap(selectedTestModule.getTestCases(), idx, idx + 1);
                moduleCasesList.setAll(selectedTestModule.getTestCases());
                refreshProjectTree();
                tblModuleCases.getSelectionModel().select(idx + 1);
            }
        });

        Button btnDeleteCase = new Button("🗑 Delete Case");
        btnDeleteCase.getStyleClass().add("btn-danger");
        btnDeleteCase.setOnAction(e -> {
            if (selectedTestModule == null || tblModuleCases == null) return;
            TestCase tc = tblModuleCases.getSelectionModel().getSelectedItem();
            if (tc != null) {
                selectedTestModule.getTestCases().remove(tc);
                moduleCasesList.setAll(selectedTestModule.getTestCases());
                projectTreeView.refresh();
                updateModuleSummary(selectedTestModule);
            }
        });

        Region mSpacer = new Region();
        HBox.setHgrow(mSpacer, Priority.ALWAYS);

        Button btnEditCase = new Button("📋 Edit Selected Case");
        btnEditCase.getStyleClass().add("btn-action-small");
        btnEditCase.setOnAction(e -> {
            TestCase tc = tblModuleCases.getSelectionModel().getSelectedItem();
            if (tc != null) {
                selectTreeItem(tc);
            }
        });

        bottomBar.getChildren().addAll(btnUp, btnDown, btnDeleteCase, mSpacer, btnEditCase);

        container.getChildren().addAll(headerRow, descRow, casesHeader, tblModuleCases, bottomBar);
        return container;
    }

    private void loadTestCaseToEditor(TestCase tc) {
        if (tc == null) return;
        if (txtCaseName != null) txtCaseName.setText(tc.getName());
        if (chkCaseEnabled != null) chkCaseEnabled.setSelected(tc.isEnabled());
        if (txtCaseDesc != null) txtCaseDesc.setText(tc.getDescription() != null ? tc.getDescription() : "");
        if (lblCaseModuleBadge != null) {
            lblCaseModuleBadge.setText(selectedTestModule != null ? "📁 " + selectedTestModule.getName() : "📁 (No Module)");
        }
        caseStepsList.setAll(tc.getSteps());
        updateCaseSummary(tc);
    }

    private void updateCaseSummary(TestCase tc) {
        if (lblCaseSummary == null || tc == null) return;
        int total = tc.getSteps().size();
        long enabledCount = tc.getSteps().stream().filter(TestStep::isEnabled).count();
        long totalDelay = tc.getSteps().stream().mapToLong(TestStep::getDelayMs).sum();
        lblCaseSummary.setText(String.format("Steps: %d (%d enabled)  |  Total Think Time: %d ms", total, enabledCount, totalDelay));
    }

    private void loadModuleToEditor(TestModule tm) {
        if (tm == null) return;
        if (txtModuleName != null) txtModuleName.setText(tm.getName());
        if (chkModuleEnabled != null) chkModuleEnabled.setSelected(tm.isEnabled());
        if (txtModuleDesc != null) txtModuleDesc.setText(tm.getDescription() != null ? tm.getDescription() : "");
        moduleCasesList.setAll(tm.getTestCases());
        updateModuleSummary(tm);
    }

    private void updateModuleSummary(TestModule tm) {
        if (lblModuleSummary == null || tm == null) return;
        int total = tm.getTestCases().size();
        long enabledCount = tm.getTestCases().stream().filter(TestCase::isEnabled).count();
        lblModuleSummary.setText(String.format("Test Cases: %d (%d enabled)", total, enabledCount));
    }

    private void moveCaseStepUp() {
        if (selectedTestCase == null || tblCaseSteps == null) return;
        int idx = tblCaseSteps.getSelectionModel().getSelectedIndex();
        if (idx > 0) {
            Collections.swap(selectedTestCase.getSteps(), idx, idx - 1);
            caseStepsList.setAll(selectedTestCase.getSteps());
            refreshProjectTree();
            tblCaseSteps.getSelectionModel().select(idx - 1);
        }
    }

    private void moveCaseStepDown() {
        if (selectedTestCase == null || tblCaseSteps == null) return;
        int idx = tblCaseSteps.getSelectionModel().getSelectedIndex();
        if (idx >= 0 && idx < selectedTestCase.getSteps().size() - 1) {
            Collections.swap(selectedTestCase.getSteps(), idx, idx + 1);
            caseStepsList.setAll(selectedTestCase.getSteps());
            refreshProjectTree();
            tblCaseSteps.getSelectionModel().select(idx + 1);
        }
    }

    private void duplicateCaseStep() {
        if (selectedTestCase == null || tblCaseSteps == null) return;
        TestStep step = tblCaseSteps.getSelectionModel().getSelectedItem();
        if (step == null) return;
        int idx = selectedTestCase.getSteps().indexOf(step);
        TestStep copy = cloneTestStep(step);
        copy.setName(step.getName() + " (Copy)");
        if (idx >= 0 && idx < selectedTestCase.getSteps().size()) {
            selectedTestCase.getSteps().add(idx + 1, copy);
        } else {
            selectedTestCase.getSteps().add(copy);
        }
        caseStepsList.setAll(selectedTestCase.getSteps());
        refreshProjectTree();
        tblCaseSteps.getSelectionModel().select(copy);
        updateCaseSummary(selectedTestCase);
    }

    private void deleteCaseStep() {
        if (selectedTestCase == null || tblCaseSteps == null) return;
        TestStep step = tblCaseSteps.getSelectionModel().getSelectedItem();
        if (step == null) return;
        selectedTestCase.getSteps().remove(step);
        caseStepsList.setAll(selectedTestCase.getSteps());
        refreshProjectTree();
        updateCaseSummary(selectedTestCase);
    }

    private TestStep cloneTestStep(TestStep src) {
        TestStep dst = new TestStep();
        dst.setName(src.getName());
        dst.setEnabled(src.isEnabled());
        dst.setDelayMs(src.getDelayMs());
        dst.setPostScript(src.getPostScript());

        HttpRequestConfig srcReq = src.getRequest();
        HttpRequestConfig dstReq = dst.getRequest();
        if (srcReq != null) {
            dstReq.setMethod(srcReq.getMethod());
            dstReq.setUrl(srcReq.getUrl());
            dstReq.setBodyType(srcReq.getBodyType());
            dstReq.setBody(srcReq.getBody());
            dstReq.setTimeoutMs(srcReq.getTimeoutMs());
            if (srcReq.getHeaders() != null) {
                List<KeyValuePair> headers = new ArrayList<>();
                for (KeyValuePair kv : srcReq.getHeaders()) {
                    headers.add(new KeyValuePair(kv.isEnabled(), kv.getKey(), kv.getValue()));
                }
                dstReq.setHeaders(headers);
            }
            if (srcReq.getQueryParams() != null) {
                List<KeyValuePair> params = new ArrayList<>();
                for (KeyValuePair kv : srcReq.getQueryParams()) {
                    params.add(new KeyValuePair(kv.isEnabled(), kv.getKey(), kv.getValue()));
                }
                dstReq.setQueryParams(params);
            }
        }
        if (src.getExtractors() != null) {
            List<VariableExtractor> exts = new ArrayList<>();
            for (VariableExtractor ve : src.getExtractors()) {
                VariableExtractor cve = new VariableExtractor(ve.getVariableName(), ve.getExpression());
                cve.setType(ve.getType());
                cve.setEnabled(ve.isEnabled());
                cve.setDefaultValue(ve.getDefaultValue());
                exts.add(cve);
            }
            dst.setExtractors(exts);
        }
        if (src.getAssertions() != null) {
            List<StepAssertion> asserts = new ArrayList<>();
            for (StepAssertion sa : src.getAssertions()) {
                StepAssertion csa = new StepAssertion(sa.getType(), sa.getExpectedValue());
                csa.setEnabled(sa.isEnabled());
                csa.setDescription(sa.getDescription());
                asserts.add(csa);
            }
            dst.setAssertions(asserts);
        }
        return dst;
    }

    private void showCurlImportDialogForCase() {
        if (selectedTestCase == null) {
            showAlert(Alert.AlertType.INFORMATION, "Import cURL", "Select a test case first.");
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(primaryStage);
        dialog.setTitle("Import cURL to Test Case");
        dialog.setHeaderText("Paste a cURL command to add as a new test step to: " + selectedTestCase.getName());
        TextArea input = new TextArea();
        input.setPromptText("curl --request POST 'https://api.example.com/login' \\\n  --header 'Content-Type: application/json' \\\n  --data-raw '{\"username\":\"demo\"}'");
        input.setPrefRowCount(9);
        input.setPrefColumnCount(78);
        VBox content = new VBox(8, new Label("cURL command:"), input);
        content.setPadding(new Insets(4));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        dialog.setResultConverter(button -> {
            if (button != ButtonType.OK) return button;
            try {
                HttpRequestConfig config = CurlImporter.parse(input.getText());
                String stepName = config.getMethod() + " " + config.getUrl();
                if (stepName.length() > 50) stepName = stepName.substring(0, 47) + "...";
                TestStep step = new TestStep(stepName, config.getMethod(), config.getUrl());
                step.setRequest(config);
                selectedTestCase.getSteps().add(step);
                caseStepsList.setAll(selectedTestCase.getSteps());
                refreshProjectTree();
                updateCaseSummary(selectedTestCase);
                selectTreeItem(step);
                return ButtonType.OK;
            } catch (IllegalArgumentException ex) {
                showAlert(Alert.AlertType.ERROR, "Import cURL failed", ex.getMessage());
                return null;
            }
        });
        dialog.showAndWait();
    }

    private void dryRunTestCase(Button sourceButton) {
        if (selectedTestCase == null) return;
        List<TestStep> stepsToRun = selectedTestCase.getSteps().stream()
                .filter(TestStep::isEnabled)
                .toList();
        if (stepsToRun.isEmpty()) {
            showAlert(Alert.AlertType.INFORMATION, "Run Test Case", "ไม่มี Test Step ที่เปิดใช้งาน (Enabled) ใน Test Case นี้");
            return;
        }

        sourceButton.setDisable(true);
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                StringBuilder log = new StringBuilder();
                log.append("=== DRY RUN: ").append(selectedTestCase.getName()).append(" ===\n");
                log.append("Executing ").append(stepsToRun.size()).append(" step(s) sequentially...\n\n");

                int passed = 0;
                int failed = 0;
                Map<String, String> sessionVars = new HashMap<>();

                for (int i = 0; i < stepsToRun.size(); i++) {
                    TestStep step = stepsToRun.get(i);
                    log.append("[").append(i + 1).append("/").append(stepsToRun.size()).append("] ")
                       .append(step.getName()).append(" (").append(step.getRequest().getMethod()).append(" ").append(step.getRequest().getUrl()).append(")...\n");

                    long t0 = System.currentTimeMillis();
                    try {
                        String targetUrl = resolveUrlForEnvironment(step.getRequest().getUrl());
                        targetUrl = appendQueryParams(targetUrl, step.getRequest().getQueryParams());
                        for (Map.Entry<String, String> e : sessionVars.entrySet()) {
                            targetUrl = targetUrl.replace("${" + e.getKey() + "}", e.getValue());
                        }

                        HttpRequest.Builder builder = HttpRequest.newBuilder()
                                .uri(URI.create(targetUrl))
                                .timeout(java.time.Duration.ofMillis(Math.max(1000, step.getRequest().getTimeoutMs())));

                        if (step.getRequest().getHeaders() != null) {
                            for (KeyValuePair h : step.getRequest().getHeaders()) {
                                if (!h.isEnabled() || h.getKey() == null || h.getKey().isBlank()) continue;
                                String val = resolveEnvironmentValue(h.getValue());
                                for (Map.Entry<String, String> e : sessionVars.entrySet()) {
                                    val = val.replace("${" + e.getKey() + "}", e.getValue());
                                }
                                try {
                                    builder.header(h.getKey().trim(), val);
                                } catch (Exception ignored) {}
                            }
                        }

                        String body = resolveEnvironmentValue(step.getRequest().getBody());
                        if (body != null) {
                            for (Map.Entry<String, String> e : sessionVars.entrySet()) {
                                body = body.replace("${" + e.getKey() + "}", e.getValue());
                            }
                        }
                        HttpRequest.BodyPublisher publisher = step.getRequest().getBodyType() == HttpRequestConfig.BodyType.NONE
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(body != null ? body : "", StandardCharsets.UTF_8);

                        builder.method(step.getRequest().getMethod().name(), publisher);

                        HttpResponse<String> response = HttpClient.newBuilder()
                                .followRedirects(HttpClient.Redirect.NORMAL)
                                .connectTimeout(java.time.Duration.ofMillis(Math.max(1000, step.getRequest().getTimeoutMs())))
                                .build()
                                .send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

                        long cost = System.currentTimeMillis() - t0;
                        boolean ok = response.statusCode() >= 200 && response.statusCode() < 400;
                        if (ok) passed++; else failed++;

                        log.append("    -> Status: ").append(response.statusCode())
                           .append(" | Latency: ").append(cost).append(" ms")
                           .append(" | ").append(ok ? "PASS ✔" : "FAIL ✘").append("\n");

                        if (step.getExtractors() != null && !step.getExtractors().isEmpty()) {
                            for (VariableExtractor ve : step.getExtractors()) {
                                String extracted = null;
                                if (ve.getExpression() != null && response.body() != null) {
                                    String expr = ve.getExpression().replace("$.", "").replace("$", "").trim();
                                    if (response.body().contains("\"" + expr + "\"")) {
                                        try {
                                            int idx = response.body().indexOf("\"" + expr + "\"");
                                            int colon = response.body().indexOf(":", idx);
                                            int quote1 = response.body().indexOf("\"", colon);
                                            int quote2 = response.body().indexOf("\"", quote1 + 1);
                                            if (quote1 != -1 && quote2 != -1) {
                                                extracted = response.body().substring(quote1 + 1, quote2);
                                            }
                                        } catch (Exception ignored) {}
                                    }
                                }
                                if (extracted != null && ve.getVariableName() != null) {
                                    sessionVars.put(ve.getVariableName(), extracted);
                                    log.append("    -> Extracted: ").append(ve.getVariableName()).append(" = ").append(extracted).append("\n");
                                }
                            }
                        }
                    } catch (Exception ex) {
                        failed++;
                        long cost = System.currentTimeMillis() - t0;
                        log.append("    -> ERROR: ").append(ex.getMessage()).append(" (").append(cost).append(" ms) FAIL ✘\n");
                    }
                    log.append("\n");
                }

                log.append("=========================================\n");
                log.append("SUMMARY: ").append(passed).append(" PASSED, ").append(failed).append(" FAILED (Total: ").append(stepsToRun.size()).append(")\n");
                return log.toString();
            }
        };

        task.setOnSucceeded(e -> {
            sourceButton.setDisable(false);
            showRequestResult(task.getValue());
        });
        task.setOnFailed(e -> {
            sourceButton.setDisable(false);
            showAlert(Alert.AlertType.ERROR, "Dry Run Failed", task.getException() != null ? task.getException().getMessage() : "Unknown error");
        });
        Thread t = new Thread(task, "dryrun-case");
        t.setDaemon(true);
        t.start();
    }

    private void selectTreeItem(Object target) {
        if (projectTreeView == null || target == null) return;
        TreeItem<Object> root = projectTreeView.getRoot();
        if (root == null) return;
        TreeItem<Object> found = findTreeItem(root, target);
        if (found != null) {
            projectTreeView.getSelectionModel().select(found);
            TreeItem<Object> p = found.getParent();
            while (p != null) {
                p.setExpanded(true);
                p = p.getParent();
            }
        }
    }

    private TreeItem<Object> findTreeItem(TreeItem<Object> current, Object target) {
        if (current == null) return null;
        if (current.getValue() == target) return current;
        for (TreeItem<Object> child : current.getChildren()) {
            TreeItem<Object> found = findTreeItem(child, target);
            if (found != null) return found;
        }
        return null;
    }

    private void showCurlImportDialog() {
        if (selectedStep == null) {
            showAlert(Alert.AlertType.INFORMATION, "Import cURL", "Select a test step before importing a cURL command.");
            return;
        }

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(primaryStage);
        dialog.setTitle("Import cURL");
        dialog.setHeaderText("Paste a cURL command to populate this test step");
        TextArea input = new TextArea();
        input.setPromptText("curl --request POST 'https://api.example.com/login' \\\n  --header 'Content-Type: application/json' \\\n  --data-raw '{\"username\":\"demo\"}'");
        input.setPrefRowCount(9);
        input.setPrefColumnCount(78);
        VBox content = new VBox(8, new Label("cURL command:"), input);
        content.setPadding(new Insets(4));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.CANCEL, ButtonType.OK);
        dialog.setResultConverter(button -> {
            if (button != ButtonType.OK) return button;
            try {
                selectedStep.setRequest(CurlImporter.parse(input.getText()));
                loadStepToEditor(selectedStep);
                projectTreeView.refresh();
                return ButtonType.OK;
            } catch (IllegalArgumentException ex) {
                showAlert(Alert.AlertType.ERROR, "Import cURL failed", ex.getMessage());
                return null;
            }
        });
        dialog.showAndWait();
    }

    private void testSelectedRequest(Button sourceButton) {
        if (selectedStep == null) {
            showAlert(Alert.AlertType.INFORMATION, "Test Request", "Select a test step first.");
            return;
        }

        TestStep step = selectedStep;
        syncCurrentStepTablesToModel();
        HttpRequestConfig requestConfig = step.getRequest();
        sourceButton.setDisable(true);
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                String targetUrl = resolveUrlForEnvironment(requestConfig.getResolvedUrl());
                targetUrl = appendQueryParams(targetUrl, requestConfig.getQueryParams());

                HttpRequest.Builder builder = HttpRequest.newBuilder()
                        .uri(URI.create(targetUrl))
                        .timeout(java.time.Duration.ofMillis(Math.max(1000, requestConfig.getTimeoutMs())));
                if (requestConfig.getHeaders() != null) {
                    for (KeyValuePair header : requestConfig.getHeaders()) {
                        if (!header.isEnabled() || header.getKey() == null || header.getKey().isBlank()) continue;
                        try {
                            builder.header(header.getKey().trim(), resolveEnvironmentValue(header.getValue()));
                        } catch (IllegalArgumentException ignored) {
                            // HttpClient rejects restricted headers such as Host/Content-Length.
                        }
                    }
                }

                String body = resolveEnvironmentValue(requestConfig.getBody());
                HttpRequest.BodyPublisher publisher = requestConfig.getBodyType() == HttpRequestConfig.BodyType.NONE
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
                builder.method(requestConfig.getMethod().name(), publisher);

                HttpResponse<String> response = HttpClient.newBuilder()
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(java.time.Duration.ofMillis(Math.max(1000, requestConfig.getTimeoutMs())))
                        .build()
                        .send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));

                StringBuilder result = new StringBuilder();
                result.append(requestConfig.getMethod()).append(" ").append(targetUrl).append("\n")
                        .append("Request headers:\n");
                if (requestConfig.getHeaders() != null) {
                    for (KeyValuePair header : requestConfig.getHeaders()) {
                        if (header.isEnabled()) {
                            result.append(header.getKey()).append(": ").append(header.getValue()).append("\n");
                        }
                    }
                }
                result.append("\n")
                        .append("Status: ").append(response.statusCode()).append("\n\n")
                        .append("Response headers:\n");
                response.headers().map().forEach((key, values) -> result.append(key).append(": ")
                        .append(String.join(", ", values)).append("\n"));
                result.append("\nResponse body:\n").append(response.body());
                return result.toString();
            }
        };
        task.setOnSucceeded(e -> {
            sourceButton.setDisable(false);
            showRequestResult(task.getValue());
        });
        task.setOnFailed(e -> {
            sourceButton.setDisable(false);
            showAlert(Alert.AlertType.ERROR, "Test Request failed",
                    task.getException() == null ? "Unknown error" : task.getException().getMessage());
        });
        Thread thread = new Thread(task, "echoload-test-request");
        thread.setDaemon(true);
        thread.start();
    }

    private void syncHeaderEditorToModel() {
        if (selectedStep == null || tblHeaders == null) return;
        tblHeaders.edit(-1, null);
        Map<String, KeyValuePair> normalized = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (KeyValuePair header : tblHeaders.getItems()) {
            if (header.getKey() != null && !header.getKey().isBlank()) {
                normalized.put(header.getKey().trim(), header);
            }
        }
        List<KeyValuePair> headers = new ArrayList<>(normalized.values());
        selectedStep.getRequest().setHeaders(headers);
        tblHeaders.setItems(FXCollections.observableArrayList(headers));
    }

    private void syncCurrentStepTablesToModel() {
        if (selectedStep == null) return;
        syncHeaderEditorToModel();
        if (tblParams != null) {
            tblParams.edit(-1, null);
            selectedStep.getRequest().setQueryParams(new ArrayList<>(tblParams.getItems()));
        }
        if (tblPathVars != null) {
            tblPathVars.edit(-1, null);
            selectedStep.getRequest().setPathVariables(new ArrayList<>(tblPathVars.getItems()));
        }
        if (tblExtractors != null) {
            tblExtractors.edit(-1, null);
            selectedStep.setExtractors(new ArrayList<>(tblExtractors.getItems()));
        }
        if (tblAssertions != null) {
            tblAssertions.edit(-1, null);
            selectedStep.setAssertions(new ArrayList<>(tblAssertions.getItems()));
        }
        if (txtPostScript != null) {
            selectedStep.setPostScript(txtPostScript.getText());
        }
    }

    private String appendQueryParams(String url, List<KeyValuePair> params) {
        if (params == null || params.isEmpty()) return url;
        StringBuilder result = new StringBuilder(url);
        boolean hasQuery = url.contains("?");
        for (KeyValuePair param : params) {
            if (!param.isEnabled() || param.getKey() == null || param.getKey().isBlank()) continue;
            result.append(hasQuery ? '&' : '?');
            hasQuery = true;
            result.append(URLEncoder.encode(resolveEnvironmentValue(param.getKey()), StandardCharsets.UTF_8));
            result.append('=').append(URLEncoder.encode(resolveEnvironmentValue(param.getValue()), StandardCharsets.UTF_8));
        }
        return result.toString();
    }

    private String resolveEnvironmentValue(String value) {
        if (value == null) return "";
        EnvironmentProfile profile = findEnvironment(currentProject.getActiveEnvironment());
        if (profile == null || profile.getVariables() == null) return value;
        String resolved = value;
        for (KeyValuePair variable : profile.getVariables()) {
            if (variable.getKey() != null) {
                resolved = resolved.replace("${" + variable.getKey() + "}",
                        variable.getValue() == null ? "" : variable.getValue());
            }
        }
        return resolved;
    }

    private String resolveUrlForEnvironment(String requestUrl) {
        String request = resolveEnvironmentValue(requestUrl == null ? "" : requestUrl.trim());
        EnvironmentProfile profile = findEnvironment(currentProject.getActiveEnvironment());
        String base = profile == null ? currentProject.getBaseUrl() : profile.getBaseUrl();
        if (base == null || base.isBlank()) return request;
        try {
            URI baseUri = URI.create(base.replaceAll("/+$", ""));
            URI requestUri = URI.create(request);
            String path = requestUri.getRawPath() == null ? "/" : requestUri.getRawPath();
            String basePath = baseUri.getRawPath() == null ? "" : baseUri.getRawPath().replaceAll("/+$", "");
            return new URI(baseUri.getScheme(), baseUri.getRawAuthority(), basePath + path,
                    requestUri.getRawQuery(), null).toString();
        } catch (Exception ignored) {
            return base.replaceAll("/+$", "") + "/" + request.replaceAll("^/+", "");
        }
    }

    private void showRequestResult(String result) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(primaryStage);
        dialog.setTitle("Test Request Result");
        dialog.setHeaderText("Request completed");
        TextArea output = new TextArea(result);
        output.setEditable(false);
        output.setWrapText(false);
        output.setPrefRowCount(24);
        output.setPrefColumnCount(100);
        dialog.getDialogPane().setContent(output);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private Node buildPostScriptView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        Label info = new Label("💡 เก็บค่าจาก response ไว้ในตัวแปรเพื่อใช้ใน flow ต่อไป เช่น ${token}\n" +
                "รองรับ syntax หลากหลาย: token = res.data.token หรือ vars.put(\"token\", res.data.token)");
        info.setStyle("-fx-text-fill: #93c5fd;");

        txtPostScript = new TextArea();
        txtPostScript.setPromptText("// กำหนดตัวแปรเพื่อนำไปใช้ใน step ถัดไป เช่น:\n" +
                "token = res.data.token\n" +
                "// หรือแบบ JMeter Groovy:\n" +
                "vars.put(\"token\", res.data.token)\n" +
                "// หรือแบบ Postman:\n" +
                "pm.environment.set(\"token\", res.data.token)\n" +
                "// ใน step ถัดไปสามารถเรียกใช้ ${token} ใน URL, Header, Body, Param ได้ทันที");
        VBox.setVgrow(txtPostScript, Priority.ALWAYS);
        txtPostScript.textProperty().addListener((obs, oldValue, newValue) -> {
            if (selectedStep != null) selectedStep.setPostScript(newValue);
        });

        HBox snippets = new HBox(8);
        Button btnSimple = new Button("+ token = res.data.token");
        btnSimple.getStyleClass().add("btn-action-small");
        btnSimple.setOnAction(e -> appendPostScript("token = res.data.token"));

        Button btnVarsPut = new Button("+ vars.put(\"token\", res.data.token)");
        btnVarsPut.getStyleClass().add("btn-action-small");
        btnVarsPut.setOnAction(e -> appendPostScript("vars.put(\"token\", res.data.token)"));

        Button btnEnvironment = new Button("+ pm.environment.set(\"token\", res.data.token)");
        btnEnvironment.getStyleClass().add("btn-action-small");
        btnEnvironment.setOnAction(e -> appendPostScript("pm.environment.set(\"token\", res.data.token)"));

        Button btnClear = new Button("Clear");
        btnClear.getStyleClass().add("btn-secondary");
        btnClear.setOnAction(e -> txtPostScript.clear());

        snippets.getChildren().addAll(btnSimple, btnVarsPut, btnEnvironment, btnClear);
        box.getChildren().addAll(info, txtPostScript, snippets);
        return box;
    }

    private void appendPostScript(String snippet) {
        if (txtPostScript == null) return;
        String current = txtPostScript.getText();
        if (current != null && !current.isBlank() && !current.endsWith("\n")) {
            txtPostScript.appendText("\n");
        }
        txtPostScript.appendText(snippet + "\n");
        txtPostScript.positionCaret(txtPostScript.getText().length());
    }

    private Node buildHeadersView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        tblHeaders = new TableView<>();
        tblHeaders.setEditable(true);
        VBox.setVgrow(tblHeaders, Priority.ALWAYS);

        TableColumn<KeyValuePair, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(d -> new SimpleBooleanProperty(d.getValue().isEnabled()));
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<KeyValuePair, String> colKey = new TableColumn<>("Key");
        colKey.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getKey()));
        colKey.setCellFactory(column -> commitOnFocusLostCell());
        colKey.setOnEditCommit(e -> e.getRowValue().setKey(e.getNewValue()));
        colKey.setPrefWidth(180);

        TableColumn<KeyValuePair, String> colVal = new TableColumn<>("Value");
        colVal.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getValue()));
        colVal.setCellFactory(column -> commitOnFocusLostCell());
        colVal.setOnEditCommit(e -> e.getRowValue().setValue(e.getNewValue()));
        colVal.setPrefWidth(260);

        tblHeaders.getColumns().addAll(colEn, colKey, colVal);

        HBox btnRow = new HBox(8);
        Button btnAdd = new Button("+ Add Header");
        btnAdd.getStyleClass().add("btn-action-small");
        btnAdd.setOnAction(e -> {
            if (selectedStep != null) {
                KeyValuePair kv = new KeyValuePair("Header-Name", "value");
                selectedStep.getRequest().getHeaders().add(kv);
                tblHeaders.getItems().add(kv);
            }
        });

        Button btnPresetJson = new Button("+ Content-Type: application/json");
        btnPresetJson.getStyleClass().add("btn-action-small");
        btnPresetJson.setOnAction(e -> {
            if (selectedStep != null) {
                upsertHeader("Content-Type", "application/json");
            }
        });

        Button btnPresetAuth = new Button("+ Authorization: Bearer ${token}");
        btnPresetAuth.getStyleClass().add("btn-action-small");
        btnPresetAuth.setOnAction(e -> {
            if (selectedStep != null) {
                upsertHeader("Authorization", "Bearer ${token}");
            }
        });

        Button btnDelete = new Button("- Remove Selected");
        btnDelete.getStyleClass().add("btn-secondary");
        btnDelete.setOnAction(e -> {
            KeyValuePair sel = tblHeaders.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getRequest().getHeaders().remove(sel);
                tblHeaders.getItems().remove(sel);
            }
        });

        btnRow.getChildren().addAll(btnAdd, btnPresetJson, btnPresetAuth, btnDelete);
        box.getChildren().addAll(tblHeaders, btnRow);
        return box;
    }

    private void upsertHeader(String key, String value) {
        KeyValuePair existing = selectedStep.getRequest().getHeaders().stream()
                .filter(header -> header.getKey() != null && header.getKey().equalsIgnoreCase(key))
                .findFirst().orElse(null);
        if (existing != null) {
            existing.setEnabled(true);
            existing.setValue(value);
        } else {
            KeyValuePair header = new KeyValuePair(key, value);
            selectedStep.getRequest().getHeaders().add(header);
        }
        tblHeaders.setItems(FXCollections.observableArrayList(selectedStep.getRequest().getHeaders()));
    }

    private <S> TextFieldTableCell<S, String> commitOnFocusLostCell() {
        return new TextFieldTableCell<>() {
            @Override
            public void startEdit() {
                super.startEdit();
                if (getGraphic() instanceof TextField editor) {
                    editor.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
                        if (!isFocused && isEditing()) commitEdit(editor.getText());
                    });
                }
            }
        };
    }

    private Node buildParamsView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        tblParams = new TableView<>();
        tblParams.setEditable(true);
        VBox.setVgrow(tblParams, Priority.ALWAYS);

        TableColumn<KeyValuePair, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(d -> new SimpleBooleanProperty(d.getValue().isEnabled()));
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<KeyValuePair, String> colKey = new TableColumn<>("Parameter Name");
        colKey.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getKey()));
        colKey.setCellFactory(column -> commitOnFocusLostCell());
        colKey.setOnEditCommit(e -> e.getRowValue().setKey(e.getNewValue()));
        colKey.setPrefWidth(200);

        TableColumn<KeyValuePair, String> colVal = new TableColumn<>("Value");
        colVal.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getValue()));
        colVal.setCellFactory(column -> commitOnFocusLostCell());
        colVal.setOnEditCommit(e -> e.getRowValue().setValue(e.getNewValue()));
        colVal.setPrefWidth(260);

        tblParams.getColumns().addAll(colEn, colKey, colVal);

        HBox btnRow = new HBox(8);
        Button btnAdd = new Button("+ Add Parameter");
        btnAdd.getStyleClass().add("btn-action-small");
        btnAdd.setOnAction(e -> {
            if (selectedStep != null) {
                KeyValuePair kv = new KeyValuePair("paramName", "${value}");
                selectedStep.getRequest().getQueryParams().add(kv);
                tblParams.getItems().add(kv);
            }
        });

        Button btnDel = new Button("- Remove Selected");
        btnDel.getStyleClass().add("btn-secondary");
        btnDel.setOnAction(e -> {
            KeyValuePair sel = tblParams.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getRequest().getQueryParams().remove(sel);
                tblParams.getItems().remove(sel);
            }
        });

        btnRow.getChildren().addAll(btnAdd, btnDel);
        box.getChildren().addAll(tblParams, btnRow);
        return box;
    }

    private Node buildBodyView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        HBox top = new HBox(12);
        top.setAlignment(Pos.CENTER_LEFT);
        Label lblType = new Label("Body Format:");
        cmbBodyType = new ComboBox<>(FXCollections.observableArrayList(HttpRequestConfig.BodyType.values()));
        cmbBodyType.setValue(HttpRequestConfig.BodyType.NONE);
        cmbBodyType.valueProperty().addListener((obs, o, n) -> {
            if (selectedStep != null && n != null) {
                selectedStep.getRequest().setBodyType(n);
            }
        });

        Button btnSample = new Button("Insert Sample JSON");
        btnSample.getStyleClass().add("btn-action-small");
        btnSample.setOnAction(e -> {
            txtBodyContent.setText("{\n  \"username\": \"${username}\",\n  \"password\": \"${password}\"\n}");
            if (selectedStep != null) {
                selectedStep.getRequest().setBody(txtBodyContent.getText());
                selectedStep.getRequest().setBodyType(HttpRequestConfig.BodyType.JSON);
                cmbBodyType.setValue(HttpRequestConfig.BodyType.JSON);
            }
        });

        top.getChildren().addAll(lblType, cmbBodyType, btnSample);

        txtBodyContent = new TextArea();
        txtBodyContent.setPromptText("Enter request body here (supports variables like ${username}, ${token})...");
        VBox.setVgrow(txtBodyContent, Priority.ALWAYS);
        txtBodyContent.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                selectedStep.getRequest().setBody(n);
            }
        });

        box.getChildren().addAll(top, txtBodyContent);
        return box;
    }

    private Node buildExtractorsView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        Label info = new Label("💡 Extract variables from response to pass to subsequent steps (Correlation / Chaining)");
        info.setStyle("-fx-text-fill: #93c5fd;");

        tblExtractors = new TableView<>();
        tblExtractors.setEditable(true);
        VBox.setVgrow(tblExtractors, Priority.ALWAYS);

        TableColumn<VariableExtractor, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(d -> new SimpleBooleanProperty(d.getValue().isEnabled()));
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<VariableExtractor, String> colVar = new TableColumn<>("Variable Name");
        colVar.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getVariableName()));
        colVar.setCellFactory(column -> commitOnFocusLostCell());
        colVar.setOnEditCommit(e -> e.getRowValue().setVariableName(e.getNewValue()));
        colVar.setPrefWidth(160);

        TableColumn<VariableExtractor, String> colExpr = new TableColumn<>("JSONPath / Regex Expression");
        colExpr.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getExpression()));
        colExpr.setCellFactory(column -> commitOnFocusLostCell());
        colExpr.setOnEditCommit(e -> e.getRowValue().setExpression(e.getNewValue()));
        colExpr.setPrefWidth(240);

        TableColumn<VariableExtractor, String> colDef = new TableColumn<>("Default Value");
        colDef.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDefaultValue()));
        colDef.setCellFactory(column -> commitOnFocusLostCell());
        colDef.setOnEditCommit(e -> e.getRowValue().setDefaultValue(e.getNewValue()));
        colDef.setPrefWidth(120);

        tblExtractors.getColumns().addAll(colEn, colVar, colExpr, colDef);

        HBox btnRow = new HBox(8);
        Button btnAdd = new Button("+ Add JSON Extractor");
        btnAdd.getStyleClass().add("btn-action-small");
        btnAdd.setOnAction(e -> {
            if (selectedStep != null) {
                VariableExtractor ext = new VariableExtractor("extractedVar", "$.data.token");
                selectedStep.getExtractors().add(ext);
                tblExtractors.getItems().add(ext);
            }
        });

        Button btnDel = new Button("- Remove Selected");
        btnDel.getStyleClass().add("btn-secondary");
        btnDel.setOnAction(e -> {
            VariableExtractor sel = tblExtractors.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getExtractors().remove(sel);
                tblExtractors.getItems().remove(sel);
            }
        });

        btnRow.getChildren().addAll(btnAdd, btnDel);
        box.getChildren().addAll(info, tblExtractors, btnRow);
        return box;
    }

    private Node buildAssertionsView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        Label info = new Label("💡 Assertions to validate response correctness (Status Code, Body Text, Max Latency)");
        info.setStyle("-fx-text-fill: #93c5fd;");

        tblAssertions = new TableView<>();
        tblAssertions.setEditable(true);
        VBox.setVgrow(tblAssertions, Priority.ALWAYS);

        TableColumn<StepAssertion, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(d -> new SimpleBooleanProperty(d.getValue().isEnabled()));
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<StepAssertion, String> colType = new TableColumn<>("Assertion Type");
        colType.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getType().name()));
        colType.setPrefWidth(180);

        TableColumn<StepAssertion, String> colExp = new TableColumn<>("Expected Value");
        colExp.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getExpectedValue()));
        colExp.setCellFactory(column -> commitOnFocusLostCell());
        colExp.setOnEditCommit(e -> e.getRowValue().setExpectedValue(e.getNewValue()));
        colExp.setPrefWidth(260);

        tblAssertions.getColumns().addAll(colEn, colType, colExp);

        HBox btnRow = new HBox(8);
        Button btnAddCode = new Button("+ Assert Status Code 200");
        btnAddCode.getStyleClass().add("btn-action-small");
        btnAddCode.setOnAction(e -> {
            if (selectedStep != null) {
                StepAssertion a = new StepAssertion(StepAssertion.Type.STATUS_CODE, "200");
                selectedStep.getAssertions().add(a);
                tblAssertions.getItems().add(a);
            }
        });

        Button btnAddBody = new Button("+ Assert Body Contains");
        btnAddBody.getStyleClass().add("btn-action-small");
        btnAddBody.setOnAction(e -> {
            if (selectedStep != null) {
                StepAssertion a = new StepAssertion(StepAssertion.Type.RESPONSE_BODY_CONTAINS, "success");
                selectedStep.getAssertions().add(a);
                tblAssertions.getItems().add(a);
            }
        });

        Button btnAddDuration = new Button("+ Assert Max Latency < 2000ms");
        btnAddDuration.getStyleClass().add("btn-action-small");
        btnAddDuration.setOnAction(e -> {
            if (selectedStep != null) {
                StepAssertion a = new StepAssertion(StepAssertion.Type.RESPONSE_TIME_LT, "2000");
                selectedStep.getAssertions().add(a);
                tblAssertions.getItems().add(a);
            }
        });

        Button btnDel = new Button("- Remove Selected");
        btnDel.getStyleClass().add("btn-secondary");
        btnDel.setOnAction(e -> {
            StepAssertion sel = tblAssertions.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getAssertions().remove(sel);
                tblAssertions.getItems().remove(sel);
            }
        });

        btnRow.getChildren().addAll(btnAddCode, btnAddBody, btnAddDuration, btnDel);
        box.getChildren().addAll(info, tblAssertions, btnRow);
        return box;
    }

    private Node buildVUserAndCsvTab() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);

        VBox content = new VBox(16);
        content.setPadding(new Insets(16));

        // 1. Concurrency / VUsers Card
        VBox vuserCard = new VBox(12);
        vuserCard.getStyleClass().add("card-box");

        Label card1Title = new Label("1. Virtual Users & Test Profile (การตั้งค่าโหลดและโหมดการทดสอบ)");
        card1Title.getStyleClass().add("card-title");
        Label card1Sub = new Label("เลือกโหมดการทดสอบสำเร็จรูป หรือกำหนดจำนวนผู้ใช้ (Virtual Users), Ramp-up rate และระยะเวลาด้วยตนเอง");
        card1Sub.getStyleClass().add("card-subtitle");

        // Test Mode Selector Row
        HBox testModeRow = new HBox(12);
        testModeRow.setAlignment(Pos.CENTER_LEFT);
        Label lblModeTitle = new Label("Test Mode (โหมดการทดสอบ):");
        lblModeTitle.setPrefWidth(180);
        lblModeTitle.setStyle("-fx-font-weight: bold;");

        cmbTestMode = new ComboBox<>();
        cmbTestMode.getItems().addAll(
            "0 Custom (กำหนดค่าเอง)",
            "1 Smoke Test (การทดสอบเบื้องต้น)",
            "2 Average Load Test (การทดสอบสภาวะปกติ)",
            "3 Spike Test (การทดสอบสภาวะคนแห่เข้ามาพร้อมกัน)",
            "4 Stress Test (การทดสอบหาขีดจำกัด)",
            "5 Soak / Endurance Test (การทดสอบความเสถียรระยะยาว)"
        );
        cmbTestMode.setValue("0 Custom (กำหนดค่าเอง)");
        cmbTestMode.setPrefWidth(380);
        HBox.setHgrow(cmbTestMode, Priority.ALWAYS);

        testModeRow.getChildren().addAll(lblModeTitle, cmbTestMode);

        // Test Mode Description Box
        lblTestModeDesc = new Label();
        lblTestModeDesc.setWrapText(true);
        lblTestModeDesc.setStyle(
            "-fx-background-color: rgba(59, 130, 246, 0.08); " +
            "-fx-border-color: rgba(59, 130, 246, 0.35); " +
            "-fx-border-radius: 6px; -fx-background-radius: 6px; " +
            "-fx-padding: 8px 14px; -fx-text-fill: #93c5fd; -fx-font-size: 12px; -fx-line-spacing: 2px;"
        );
        lblTestModeDesc.setMaxWidth(Double.MAX_VALUE);
        updateTestModeDescription("0 Custom");

        cmbTestMode.valueProperty().addListener((obs, o, n) -> {
            onTestModeSelected(n);
        });

        // Threads Input Field (Virtual Users)
        HBox threadsRow = new HBox(12);
        threadsRow.setAlignment(Pos.CENTER_LEFT);
        Label lblT = new Label("Virtual Users (Threads):");
        lblT.setPrefWidth(180);
        txtThreadCount = new TextField("10");
        txtThreadCount.setPrefWidth(130);
        txtThreadCount.setStyle("-fx-font-weight: bold; -fx-text-fill: #60a5fa;");
        txtThreadCount.setPromptText("e.g. 10, 100, 1000");

        Label lblUnitUsers = new Label("Users / Threads (จำนวนผู้ใช้พร้อมกัน)");
        lblUnitUsers.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        txtThreadCount.textProperty().addListener((obs, o, n) -> {
            if (n == null) return;
            String filtered = n.replaceAll("[^0-9]", "");
            if (!n.equals(filtered)) {
                txtThreadCount.setText(filtered);
                return;
            }
            if (!filtered.isEmpty()) {
                try {
                    int val = Integer.parseInt(filtered);
                    currentProject.getVuserConfig().setThreadCount(val);
                    if (!isUpdatingTestMode && cmbTestMode.getValue() != null && !cmbTestMode.getValue().startsWith("0")) {
                        switchToCustomMode();
                    }
                    autoSaveProjectSilently();
                } catch (Exception ignored) {}
            }
        });
        threadsRow.getChildren().addAll(lblT, txtThreadCount, lblUnitUsers);

        // Ramp-up Input Field
        HBox rampRow = new HBox(12);
        rampRow.setAlignment(Pos.CENTER_LEFT);
        Label lblR = new Label("Ramp-up Period (Seconds):");
        lblR.setPrefWidth(180);
        txtRampUp = new TextField("5");
        txtRampUp.setPrefWidth(130);
        txtRampUp.setStyle("-fx-font-weight: bold; -fx-text-fill: #60a5fa;");
        txtRampUp.setPromptText("e.g. 0, 5, 30");

        Label lblUnitRamp = new Label("Seconds (ระยะเวลาค่อยๆ ทยอยเพิ่มผู้ใช้จนครบ)");
        lblUnitRamp.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        txtRampUp.textProperty().addListener((obs, o, n) -> {
            if (n == null) return;
            String filtered = n.replaceAll("[^0-9]", "");
            if (!n.equals(filtered)) {
                txtRampUp.setText(filtered);
                return;
            }
            if (!filtered.isEmpty()) {
                try {
                    int val = Integer.parseInt(filtered);
                    currentProject.getVuserConfig().setRampUpSeconds(val);
                    if (!isUpdatingTestMode && cmbTestMode.getValue() != null && !cmbTestMode.getValue().startsWith("0")) {
                        switchToCustomMode();
                    }
                    autoSaveProjectSilently();
                } catch (Exception ignored) {}
            }
        });
        rampRow.getChildren().addAll(lblR, txtRampUp, lblUnitRamp);

        // Mode: Iterations vs Duration
        HBox modeRow = new HBox(16);
        modeRow.setAlignment(Pos.CENTER_LEFT);
        Label lblModeDurationTitle = new Label("Duration / Loop Target:");
        lblModeDurationTitle.setPrefWidth(180);

        ToggleGroup tg = new ToggleGroup();
        rdoIterations = new RadioButton("Fixed Iterations (Loop Count)");
        rdoIterations.setToggleGroup(tg);
        rdoIterations.setSelected(true);

        txtLoopCount = new TextField("1");
        txtLoopCount.setPrefWidth(60);
        txtLoopCount.textProperty().addListener((obs, o, n) -> {
            try {
                int val = Integer.parseInt(n.trim());
                currentProject.getVuserConfig().setLoopCount(val);
                if (!isUpdatingTestMode && cmbTestMode.getValue() != null && !cmbTestMode.getValue().startsWith("0")) {
                    switchToCustomMode();
                }
                autoSaveProjectSilently();
            } catch (Exception ignored) {}
        });

        rdoDuration = new RadioButton("Fixed Duration (Seconds)");
        rdoDuration.setToggleGroup(tg);

        txtDuration = new TextField("60");
        txtDuration.setPrefWidth(70);
        txtDuration.setDisable(true);
        txtDuration.textProperty().addListener((obs, o, n) -> {
            try {
                int val = Integer.parseInt(n.trim());
                currentProject.getVuserConfig().setDurationSeconds(val);
                if (!isUpdatingTestMode && cmbTestMode.getValue() != null && !cmbTestMode.getValue().startsWith("0")) {
                    switchToCustomMode();
                }
                autoSaveProjectSilently();
            } catch (Exception ignored) {}
        });

        tg.selectedToggleProperty().addListener((obs, o, n) -> {
            boolean isDuration = (n == rdoDuration);
            txtDuration.setDisable(!isDuration);
            txtLoopCount.setDisable(isDuration);
            currentProject.getVuserConfig().setDurationBased(isDuration);
            if (!isUpdatingTestMode && cmbTestMode.getValue() != null && !cmbTestMode.getValue().startsWith("0")) {
                switchToCustomMode();
            }
            autoSaveProjectSilently();
        });

        modeRow.getChildren().addAll(lblModeDurationTitle, rdoIterations, txtLoopCount, new Label("times"), rdoDuration, txtDuration, new Label("sec"));

        vuserCard.getChildren().addAll(card1Title, card1Sub, testModeRow, lblTestModeDesc, threadsRow, rampRow, modeRow);

        // 2. CSV Data Import Card
        VBox csvCard = new VBox(12);
        csvCard.getStyleClass().add("card-box");

        Label card2Title = new Label("2. VUser Data Import (CSV Parameterization)");
        card2Title.getStyleClass().add("card-title");
        Label card2Sub = new Label("Feed unique virtual user data (username, password, token, etc.) from CSV");
        card2Sub.getStyleClass().add("card-subtitle");

        chkUseCsv = new CheckBox("Enable CSV Data Source for VUsers");
        chkUseCsv.selectedProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setUseCsvData(n);
            autoSaveProjectSilently();
        });

        HBox csvFileRow = new HBox(8);
        csvFileRow.setAlignment(Pos.CENTER_LEFT);
        txtCsvPath = new TextField();
        txtCsvPath.setPromptText("Path to CSV file (e.g. C:/users.csv)");
        HBox.setHgrow(txtCsvPath, Priority.ALWAYS);
        txtCsvPath.textProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setCsvFilePath(n != null ? n.trim() : "");
            autoSaveProjectSilently();
        });

        Button btnBrowseCsv = new Button("📁 Browse CSV...");
        btnBrowseCsv.getStyleClass().add("btn-secondary");
        btnBrowseCsv.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Select CSV File for VUsers");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"));
            File file = chooser.showOpenDialog(primaryStage);
            if (file != null) {
                txtCsvPath.setText(file.getAbsolutePath());
                chkUseCsv.setSelected(true);
                loadCsvPreview(file, cmbDelimiter.getValue());
                syncVUserFromForm();
                autoSaveProjectSilently();
            }
        });

        Button btnGenerateSampleCsv = new Button("✨ Generate Sample CSV");
        btnGenerateSampleCsv.getStyleClass().add("btn-action-small");
        btnGenerateSampleCsv.setOnAction(e -> {
            try {
                File sampleFile = new File(System.getProperty("user.dir"), "sample_vusers.csv");
                CsvHelper.createSampleCsv(sampleFile);
                txtCsvPath.setText(sampleFile.getAbsolutePath());
                chkUseCsv.setSelected(true);
                loadCsvPreview(sampleFile, ",");
                syncVUserFromForm();
                autoSaveProjectSilently();
                showAlert(Alert.AlertType.INFORMATION, "Sample CSV Created", "Created: " + sampleFile.getAbsolutePath());
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Error", "Could not generate sample CSV: " + ex.getMessage());
            }
        });

        csvFileRow.getChildren().addAll(txtCsvPath, btnBrowseCsv, btnGenerateSampleCsv);

        // Variables & Options
        HBox csvOptsRow = new HBox(16);
        csvOptsRow.setAlignment(Pos.CENTER_LEFT);

        Label lblVars = new Label("Variable Names:");
        txtCsvVariables = new TextField();
        txtCsvVariables.setPromptText("username,password,role (leave empty for CSV header)");
        HBox.setHgrow(txtCsvVariables, Priority.ALWAYS);
        txtCsvVariables.textProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setCsvVariableNames(n != null ? n.trim() : "");
            autoSaveProjectSilently();
        });

        Label lblDelim = new Label("Delimiter:");
        cmbDelimiter = new ComboBox<>(FXCollections.observableArrayList(",", ";", "\\t", "|"));
        cmbDelimiter.setValue(",");
        cmbDelimiter.valueProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setCsvDelimiter(n);
            if (txtCsvPath.getText() != null && !txtCsvPath.getText().isEmpty()) {
                loadCsvPreview(new File(txtCsvPath.getText()), n);
            }
            autoSaveProjectSilently();
        });

        chkRecycleEof = new CheckBox("Recycle on EOF");
        chkRecycleEof.setSelected(true);
        chkRecycleEof.selectedProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setRecycleOnEOF(n);
            autoSaveProjectSilently();
        });

        chkStopThreadEof = new CheckBox("Stop Thread on EOF");
        chkStopThreadEof.selectedProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setStopThreadOnEOF(n);
            autoSaveProjectSilently();
        });

        csvOptsRow.getChildren().addAll(lblVars, txtCsvVariables, lblDelim, cmbDelimiter, chkRecycleEof, chkStopThreadEof);

        // CSV Table Preview
        Label previewTitle = new Label("CSV Data Preview (First 50 Rows):");
        previewTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #cbd5e1;");

        tblCsvPreview = new TableView<>();
        tblCsvPreview.setPrefHeight(180);

        // Guide Box
        VBox guideBox = new VBox(4);
        guideBox.setStyle("-fx-background-color: #171b27; -fx-border-color: #2b354d; -fx-padding: 8; -fx-background-radius: 6;");
        Label guideTitle = new Label("📌 How to use VUser variables in your Test Steps:");
        guideTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #60a5fa;");
        Label g1 = new Label("• In URL or Query Params: https://api.example.com/users/${username}");
        Label g2 = new Label("• In Request Headers: Authorization: Bearer ${token}");
        Label g3 = new Label("• In JSON Request Body: { \"user\": \"${username}\", \"password\": \"${password}\" }");
        g1.setStyle("-fx-text-fill: #94a3b8;");
        g2.setStyle("-fx-text-fill: #94a3b8;");
        g3.setStyle("-fx-text-fill: #94a3b8;");
        guideBox.getChildren().addAll(guideTitle, g1, g2, g3);

        csvCard.getChildren().addAll(card2Title, card2Sub, chkUseCsv, csvFileRow, csvOptsRow, previewTitle, tblCsvPreview, guideBox);

        content.getChildren().addAll(vuserCard, csvCard);
        scroll.setContent(content);
        return scroll;
    }

    private Node buildLiveMonitorTab() {
        VBox container = new VBox(10);
        container.setPadding(new Insets(10));

        // Test Progress Bar Box with Metric Tags
        liveProgressBox = new VBox(6);
        liveProgressBox.setStyle(
            "-fx-background-color: #1e293b; -fx-background-radius: 8px; -fx-border-color: #334155; " +
            "-fx-border-radius: 8px; -fx-padding: 8px 14px;"
        );
        HBox progressHeader = new HBox(10);
        progressHeader.setAlignment(Pos.CENTER_LEFT);

        Label lblProgressTitle = new Label("Test Progress:");
        lblProgressTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        lblProgressDetail = new Label("Ready to start (พร้อมเริ่มทดสอบ)");
        lblProgressDetail.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px;");

        Region progSpacer = new Region();
        HBox.setHgrow(progSpacer, Priority.ALWAYS);

        // Tags in progress box
        tagActiveVU = createMetricTag("👥 0 VU", "#60a5fa", "#1e3a8a");
        tagTotalRequests = createMetricTag("📨 0 Requests", "#c084fc", "#581c87");
        tagTotalBandwidth = createMetricTag("🌐 0 B", "#38bdf8", "#0369a1");
        tagAvgBandwidth = createMetricTag("📦 0 B/req", "#34d399", "#065f46");

        HBox tagsBox = new HBox(8);
        tagsBox.setAlignment(Pos.CENTER_LEFT);
        tagsBox.getChildren().addAll(tagActiveVU, tagTotalRequests, tagTotalBandwidth, tagAvgBandwidth);

        lblProgressPercent = new Label("0.0%");
        lblProgressPercent.setStyle("-fx-font-weight: bold; -fx-text-fill: #38bdf8; -fx-font-size: 13px;");

        progressHeader.getChildren().addAll(lblProgressTitle, lblProgressDetail, progSpacer, tagsBox, lblProgressPercent);

        progressBar = new ProgressBar(0.0);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setPrefHeight(12);
        progressBar.setStyle("-fx-accent: #3b82f6;");
        VBox.setVgrow(progressBar, Priority.NEVER);

        liveProgressBox.getChildren().addAll(progressHeader, progressBar);

        // Real-time Performance Graph (Multi-Metric: VU, Latency, TPS, Failure rate)
        perfGraphCardNode = buildPerformanceGraphCard();

        // Bottom Tabs: Tab 1: API Summary (แต่ละเส้น), Tab 2: Live Request Stream Log (ทั้งหมด)
        TabPane logTabPane = buildLiveLogTabPane();
        VBox.setVgrow(logTabPane, Priority.ALWAYS);

        container.getChildren().addAll(liveProgressBox, perfGraphCardNode, logTabPane);
        return container;
    }

    private void toggleLiveTabExpand() {
        isLiveTabExpanded = !isLiveTabExpanded;
        if (liveProgressBox != null) {
            liveProgressBox.setVisible(!isLiveTabExpanded);
            liveProgressBox.setManaged(!isLiveTabExpanded);
        }
        if (perfGraphCardNode != null) {
            perfGraphCardNode.setVisible(!isLiveTabExpanded);
            perfGraphCardNode.setManaged(!isLiveTabExpanded);
        }
        updateExpandButtonStyles();
    }

    private void updateExpandButtonStyles() {
        String text = isLiveTabExpanded ? "🗗 ย่อขนาด" : "⛶ ขยายเต็มหน้า";
        if (btnExpandSummary != null) {
            btnExpandSummary.setText(text);
        }
        if (btnExpandLogs != null) {
            btnExpandLogs.setText(text);
        }
    }

    private Label createMetricTag(String text, String textColor, String borderColor) {
        Label lbl = new Label(text);
        lbl.setStyle(
            "-fx-background-color: #171f2f; -fx-text-fill: " + textColor + "; " +
            "-fx-font-weight: bold; -fx-font-size: 11px; -fx-padding: 3px 10px; " +
            "-fx-border-color: " + borderColor + "; -fx-border-radius: 12px; -fx-background-radius: 12px;"
        );
        return lbl;
    }

    private TabPane buildLiveLogTabPane() {
        TabPane tabPane = new TabPane();
        tabPane.getStyleClass().add("log-tab-pane");
        VBox.setVgrow(tabPane, Priority.ALWAYS);

        // Tab 1: API Summary (สรุปของ API แต่ละเส้น)
        Tab tabSummary = new Tab("📊 API Endpoint Summary (สรุปแต่ละเส้น)");
        tabSummary.setClosable(false);
        tabSummary.setContent(buildApiSummaryTableView());

        // Tab 2: Live Request Stream Log (ประวัติ Request ทั้งหมด)
        Tab tabLogs = new Tab("📋 Live Request Stream Log (ประวัติทั้งหมด)");
        tabLogs.setClosable(false);
        tabLogs.setContent(buildLiveRequestStreamTableView());

        tabPane.getTabs().addAll(tabSummary, tabLogs);
        return tabPane;
    }

    private Node buildApiSummaryTableView() {
        VBox box = new VBox(6);
        box.setPadding(new Insets(8, 0, 0, 0));
        VBox.setVgrow(box, Priority.ALWAYS);

        HBox topRow = new HBox(10);
        topRow.setAlignment(Pos.CENTER_LEFT);
        lblApiSummaryTitle = new Label("Performance Breakdown by Test Step & Endpoint");
        lblApiSummaryTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnExportCsv = new Button("📤 Export CSV");
        btnExportCsv.getStyleClass().add("btn-secondary");
        btnExportCsv.setOnAction(e -> exportLiveSummaryCsv());

        Button btnRefresh = new Button("🔄 Refresh");
        btnRefresh.getStyleClass().add("btn-action-small");
        btnRefresh.setOnAction(e -> refreshLiveSummary());

        btnExpandSummary = new Button(isLiveTabExpanded ? "🗗 ย่อขนาด" : "⛶ ขยายเต็มหน้า");
        btnExpandSummary.getStyleClass().add("btn-secondary");
        btnExpandSummary.setOnAction(e -> toggleLiveTabExpand());

        topRow.getChildren().addAll(lblApiSummaryTitle, sp, btnExportCsv, btnRefresh, btnExpandSummary);

        TableView<StepSummaryStat> tblLiveSummary = new TableView<>(liveSummaryList);
        VBox.setVgrow(tblLiveSummary, Priority.ALWAYS);

        TableColumn<StepSummaryStat, String> colMethod = new TableColumn<>("Method");
        colMethod.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMethod().isEmpty() ? "HTTP" : d.getValue().getMethod()));
        colMethod.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    String color = "#38bdf8";
                    if ("GET".equalsIgnoreCase(item)) color = "#34d399";
                    else if ("POST".equalsIgnoreCase(item)) color = "#60a5fa";
                    else if ("PUT".equalsIgnoreCase(item)) color = "#fbbf24";
                    else if ("DELETE".equalsIgnoreCase(item)) color = "#f87171";
                    setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold; -fx-alignment: CENTER;");
                }
            }
        });
        colMethod.setPrefWidth(75);

        TableColumn<StepSummaryStat, String> colStep = new TableColumn<>("Test Step");
        colStep.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getStepName()));
        colStep.setPrefWidth(220);

        TableColumn<StepSummaryStat, String> colUrl = new TableColumn<>("Request URL");
        colUrl.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getUrl()));
        colUrl.setPrefWidth(240);

        TableColumn<StepSummaryStat, String> colSamples = new TableColumn<>("# Samples");
        colSamples.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getCount())));
        colSamples.setPrefWidth(85);

        TableColumn<StepSummaryStat, String> colFails = new TableColumn<>("Failed");
        colFails.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getFailCount())));
        colFails.setPrefWidth(70);

        TableColumn<StepSummaryStat, String> colErr = new TableColumn<>("Failure %");
        colErr.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.1f%%", d.getValue().getErrorPercentage())));
        colErr.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if ("0.0%".equals(item)) {
                        setStyle("-fx-text-fill: #34d399; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
                    }
                }
            }
        });
        colErr.setPrefWidth(85);

        TableColumn<StepSummaryStat, String> colAvg = new TableColumn<>("Avg Latency");
        colAvg.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.1f ms", d.getValue().getAverageResponseTime())));
        colAvg.setPrefWidth(90);

        TableColumn<StepSummaryStat, String> colMin = new TableColumn<>("Min (ms)");
        colMin.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getMinResponseTime())));
        colMin.setPrefWidth(75);

        TableColumn<StepSummaryStat, String> colMax = new TableColumn<>("Max (ms)");
        colMax.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getMaxResponseTime())));
        colMax.setPrefWidth(75);

        TableColumn<StepSummaryStat, String> colP90 = new TableColumn<>("90th % (ms)");
        colP90.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getP90())));
        colP90.setPrefWidth(85);

        TableColumn<StepSummaryStat, String> colTps = new TableColumn<>("Throughput");
        colTps.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.1f req/s", d.getValue().getThroughput())));
        colTps.setPrefWidth(95);

        TableColumn<StepSummaryStat, String> colBytes = new TableColumn<>("Bandwidth");
        colBytes.setCellValueFactory(d -> new SimpleStringProperty(formatBytes(d.getValue().getTotalBytes())));
        colBytes.setPrefWidth(95);

        tblLiveSummary.getColumns().addAll(colMethod, colStep, colUrl, colSamples, colFails, colErr, colAvg, colMin, colMax, colP90, colTps, colBytes);
        box.getChildren().addAll(topRow, tblLiveSummary);
        return box;
    }

    private Node buildLiveRequestStreamTableView() {
        VBox box = new VBox(6);
        box.setPadding(new Insets(8, 0, 0, 0));
        VBox.setVgrow(box, Priority.ALWAYS);

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        // Filter Tags: All, Passed, Failed
        HBox filterBox = buildLiveLogFilterTags();

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnClearLogs = new Button("🗑 Clear Logs");
        btnClearLogs.getStyleClass().add("btn-secondary");
        btnClearLogs.setOnAction(e -> liveRecordsList.clear());

        btnExpandLogs = new Button(isLiveTabExpanded ? "🗗 ย่อขนาด" : "⛶ ขยายเต็มหน้า");
        btnExpandLogs.getStyleClass().add("btn-secondary");
        btnExpandLogs.setOnAction(e -> toggleLiveTabExpand());

        lblLiveLogFilterInfo = new Label();
        lblLiveLogFilterInfo.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-font-weight: bold;");
        topRow.getChildren().addAll(filterBox, lblLiveLogFilterInfo, sp, btnClearLogs, btnExpandLogs);

        tblLiveLogs = new TableView<>(filteredLiveRecords);
        VBox.setVgrow(tblLiveLogs, Priority.ALWAYS);

        TableColumn<SampleResultRecord, String> colTime = new TableColumn<>("Time");
        colTime.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFormattedTime()));
        colTime.setPrefWidth(90);

        TableColumn<SampleResultRecord, String> colLabel = new TableColumn<>("Test Step");
        colLabel.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSampleLabel()));
        colLabel.setPrefWidth(240);

        TableColumn<SampleResultRecord, String> colMethod = new TableColumn<>("Method");
        colMethod.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMethod()));
        colMethod.setPrefWidth(70);

        TableColumn<SampleResultRecord, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getResponseCode()));
        colCode.setPrefWidth(60);

        TableColumn<SampleResultRecord, String> colStatus = new TableColumn<>("Status");
        colStatus.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().isSuccess() ? "PASS" : "FAIL"));
        colStatus.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if ("PASS".equals(item)) {
                        setStyle("-fx-text-fill: #34d399; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
                    }
                }
            }
        });
        colStatus.setPrefWidth(70);

        TableColumn<SampleResultRecord, Number> colLat = new TableColumn<>("Latency");
        colLat.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().getResponseTimeMs()));
        colLat.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item + " ms");
            }
        });
        colLat.setPrefWidth(85);

        TableColumn<SampleResultRecord, String> colResTimeStatus = new TableColumn<>("res_time_status");
        colResTimeStatus.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getResTimeStatus()));
        colResTimeStatus.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if (item.startsWith("PASS")) {
                        setStyle("-fx-text-fill: #34d399; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
                    }
                }
            }
        });
        colResTimeStatus.setPrefWidth(130);

        TableColumn<SampleResultRecord, Number> colBytes = new TableColumn<>("Bandwidth");
        colBytes.setCellValueFactory(d -> new SimpleLongProperty(d.getValue().getBytes()));
        colBytes.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Number item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatBytes(item.longValue()));
            }
        });
        colBytes.setPrefWidth(100);

        TableColumn<SampleResultRecord, String> colSpeed = new TableColumn<>("Download Speed");
        colSpeed.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFormattedDownloadSpeed()));
        colSpeed.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    setStyle("-fx-text-fill: #38bdf8; -fx-font-weight: bold;");
                }
            }
        });
        colSpeed.setPrefWidth(125);

        TableColumn<SampleResultRecord, String> colMsg = new TableColumn<>("Message / Error");
        colMsg.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMessage()));
        colMsg.setPrefWidth(220);

        tblLiveLogs.getColumns().addAll(colTime, colLabel, colMethod, colCode, colStatus, colLat, colResTimeStatus, colBytes, colSpeed, colMsg);
        tblLiveLogs.setOnMouseClicked(event -> {
            if (event.getClickCount() == 1) {
                SampleResultRecord selected = tblLiveLogs.getSelectionModel().getSelectedItem();
                if (selected != null) showLiveRequestDetails(selected);
            }
        });

        box.getChildren().addAll(topRow, tblLiveLogs);
        return box;
    }

    private HBox buildLiveLogFilterTags() {
        HBox hbox = new HBox(8);
        hbox.setAlignment(Pos.CENTER_LEFT);

        tagFilterAll = createLogFilterTag("All", LiveLogFilter.ALL);
        tagFilterPassed = createLogFilterTag("Passed", LiveLogFilter.PASSED);
        tagFilterFailed = createLogFilterTag("Failed", LiveLogFilter.FAILED);

        updateLogFilterTagStyles();

        hbox.getChildren().addAll(tagFilterAll, tagFilterPassed, tagFilterFailed);
        return hbox;
    }

    private Label createLogFilterTag(String text, LiveLogFilter filter) {
        Label lbl = new Label(text);
        lbl.setCursor(Cursor.HAND);
        lbl.setOnMouseClicked(e -> {
            currentLiveLogFilter = filter;
            applyLiveLogFilter(filter);
            updateLogFilterTagStyles();
        });
        return lbl;
    }

    private void updateLogFilterTagStyles() {
        if (tagFilterAll == null || tagFilterPassed == null || tagFilterFailed == null) return;
        styleFilterTag(tagFilterAll, currentLiveLogFilter == LiveLogFilter.ALL);
        styleFilterTag(tagFilterPassed, currentLiveLogFilter == LiveLogFilter.PASSED);
        styleFilterTag(tagFilterFailed, currentLiveLogFilter == LiveLogFilter.FAILED);
    }

    private void styleFilterTag(Label tag, boolean isActive) {
        if (isActive) {
            tag.setStyle(
                "-fx-text-fill: #a855f7; " +
                "-fx-font-weight: bold; " +
                "-fx-font-size: 13px; " +
                "-fx-padding: 4px 12px; " +
                "-fx-border-color: transparent transparent #a855f7 transparent; " +
                "-fx-border-width: 0 0 2.5px 0; " +
                "-fx-background-color: transparent;"
            );
        } else {
            tag.setStyle(
                "-fx-text-fill: #94a3b8; " +
                "-fx-font-weight: normal; " +
                "-fx-font-size: 13px; " +
                "-fx-padding: 4px 12px; " +
                "-fx-border-color: transparent; " +
                "-fx-background-color: transparent;"
            );
        }
    }

    private void applyLiveLogFilter(LiveLogFilter filter) {
        currentLiveLogFilter = filter;
        applyCombinedLiveLogFilter();
    }

    private void applyCombinedLiveLogFilter() {
        filteredLiveRecords.setPredicate(record -> {
            // 1. Status Filter
            boolean statusMatch = switch (currentLiveLogFilter) {
                case PASSED -> record.isSuccess();
                case FAILED -> !record.isSuccess();
                case ALL -> true;
            };
            if (!statusMatch) return false;

            // 2. Time Range Filter (seconds)
            if (timeFilterStartSec != null && timeFilterEndSec != null) {
                long minSec = Math.min(timeFilterStartSec, timeFilterEndSec);
                long maxSec = Math.max(timeFilterStartSec, timeFilterEndSec);
                long recSec = record.getTimestamp() / 1000;
                if (recSec < minSec || recSec > maxSec) {
                    return false;
                }
            }
            return true;
        });

        if (!filteredLiveRecords.isEmpty()) {
            tblLiveLogs.scrollTo(filteredLiveRecords.size() - 1);
        }
    }

    private Node buildPerformanceGraphCard() {
        VBox card = new VBox(8);
        card.getStyleClass().add("perf-graph-card");
        card.setStyle(
            "-fx-background-color: #181c28; -fx-border-color: #283044; " +
            "-fx-border-radius: 8px; -fx-background-radius: 8px; -fx-padding: 10px 14px;"
        );

        // Header with Title and Legend
        HBox header = new HBox(12);
        header.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label("Performance Graph");
        title.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #f1f5f9;");

        // Header Time Filter Pill (DevTools Timeline Scrubber Active Badge)
        pillTimeFilter = new HBox(6);
        pillTimeFilter.setAlignment(Pos.CENTER_LEFT);
        pillTimeFilter.setStyle("-fx-background-color: #1e3a8a; -fx-padding: 3 10; -fx-background-radius: 12px; -fx-border-color: #3b82f6; -fx-border-radius: 12px;");
        pillTimeFilter.setVisible(false);
        pillTimeFilter.setManaged(false);

        lblTimeFilterText = new Label("⏱️ 00:00:00 - 00:00:00");
        lblTimeFilterText.setStyle("-fx-text-fill: #93c5fd; -fx-font-size: 11px; -fx-font-weight: bold;");

        Label btnClearFilter = new Label("✕ Clear");
        btnClearFilter.setStyle("-fx-text-fill: #f87171; -fx-font-size: 11px; -fx-font-weight: bold; -fx-cursor: hand;");
        btnClearFilter.setOnMouseClicked(e -> clearTimelineSelection());

        pillTimeFilter.getChildren().addAll(lblTimeFilterText, btnClearFilter);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        lblLegendVU = new Label("0");
        lblLegendLat = new Label("0 ms");
        lblLegendTps = new Label("0.0");
        lblLegendFail = new Label("0.0%");

        badgeBoxAll = createAllLegendBadge();
        badgeBoxVU = createLegendBadge("VU", "VU", "#94a3b8", lblLegendVU);
        badgeBoxLat = createLegendBadge("LAT", "Avg. Resp. Time", "#06b6d4", lblLegendLat);
        badgeBoxTps = createLegendBadge("TPS", "TPS", "#3b82f6", lblLegendTps);
        badgeBoxFail = createLegendBadge("FAIL", "Failure rate", "#a855f7", lblLegendFail);

        header.getChildren().addAll(title, pillTimeFilter, spacer, badgeBoxAll, badgeBoxVU, badgeBoxLat, badgeBoxTps, badgeBoxFail);

        // Chart & Right Multi-Axis container
        HBox chartRow = new HBox(6);
        chartRow.setAlignment(Pos.CENTER_LEFT);
        chartRow.setPrefHeight(230);
        chartRow.setMinHeight(200);

        xAxisTime = new NumberAxis();
        xAxisTime.setLabel(null);
        xAxisTime.setAutoRanging(true);
        xAxisTime.setForceZeroInRange(false);
        xAxisTime.setTickLabelFormatter(new StringConverter<>() {
            private final DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

            @Override
            public String toString(Number object) {
                if (object == null) return "";
                long sec = object.longValue();
                if (sec <= 0) return "";
                return fmt.format(Instant.ofEpochSecond(sec));
            }

            @Override
            public Number fromString(String string) {
                return 0;
            }
        });

        yAxisVU = new NumberAxis(0, 100, 20);
        yAxisVU.setAutoRanging(false);
        yAxisVU.setLowerBound(0);
        yAxisVU.setUpperBound(100);
        yAxisVU.setTickUnit(20);
        yAxisVU.setLabel("VU");
        yAxisVU.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number object) {
                if (object == null) return "0";
                double pct = object.doubleValue() / 100.0;
                int activeCount = (filterShowVU ? 1 : 0) + (filterShowLat ? 1 : 0) + (filterShowTps ? 1 : 0) + (filterShowFail ? 1 : 0);
                if (activeCount == 1) {
                    if (filterShowLat) {
                        double val = pct * currentMaxLat;
                        return String.format("%.0f ms", val);
                    } else if (filterShowTps) {
                        double val = pct * currentMaxTps;
                        return val >= 10 ? String.format("%.0f", val) : String.format("%.1f", val);
                    } else if (filterShowFail) {
                        double val = pct * currentMaxFail;
                        return String.format("%.0f%%", val);
                    }
                }
                double val = pct * currentMaxVU;
                return val >= 10 ? String.format("%.0f", val) : String.format("%.1f", val);
            }

            @Override
            public Number fromString(String string) {
                return 0;
            }
        });

        performanceChart = new LineChart<>(xAxisTime, yAxisVU);
        performanceChart.setTitle(null);
        performanceChart.setLegendVisible(false);
        performanceChart.setCreateSymbols(false);
        performanceChart.setAnimated(false);
        performanceChart.getStyleClass().add("perf-chart");
        HBox.setHgrow(performanceChart, Priority.ALWAYS);

        seriesVU = new XYChart.Series<>();
        seriesVU.setName("VU");
        seriesLatency = new XYChart.Series<>();
        seriesLatency.setName("Avg. Resp. Time");
        seriesTps = new XYChart.Series<>();
        seriesTps.setName("TPS");
        seriesFailure = new XYChart.Series<>();
        seriesFailure.setName("Failure rate");

        performanceChart.getData().addAll(seriesVU, seriesLatency, seriesTps, seriesFailure);

        // Right multi-axis label columns (matching Image 2)
        rightGrid = new GridPane();
        rightGrid.setHgap(8);
        rightGrid.setPadding(new Insets(4, 4, 28, 4));

        for (int r = 0; r < 6; r++) {
            RowConstraints rc = new RowConstraints();
            rc.setVgrow(Priority.ALWAYS);
            rc.setValignment(javafx.geometry.VPos.CENTER);
            rightGrid.getRowConstraints().add(rc);
        }

        // Column 0: Latency (Cyan), Column 1: TPS (Blue), Column 2: Failure rate (Purple)
        for (int i = 0; i < 6; i++) {
            lblsLatTicks[i] = new Label("0 ms");
            lblsLatTicks[i].setStyle("-fx-text-fill: #06b6d4; -fx-font-size: 10px; -fx-font-family: monospace;");
            rightGrid.add(lblsLatTicks[i], 0, 5 - i); // Row 0 is 100%, Row 5 is 0%

            lblsTpsTicks[i] = new Label("0");
            lblsTpsTicks[i].setStyle("-fx-text-fill: #3b82f6; -fx-font-size: 10px; -fx-font-family: monospace;");
            rightGrid.add(lblsTpsTicks[i], 1, 5 - i);

            lblsFailTicks[i] = new Label("0%");
            lblsFailTicks[i].setStyle("-fx-text-fill: #a855f7; -fx-font-size: 10px; -fx-font-family: monospace;");
            rightGrid.add(lblsFailTicks[i], 2, 5 - i);
        }

        updateRightAxisLabels();

        StackPane chartStack = new StackPane();
        chartStack.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(chartStack, Priority.ALWAYS);

        selectionOverlay = new Pane();
        selectionOverlay.setPickOnBounds(true);
        selectionOverlay.prefWidthProperty().bind(chartStack.widthProperty());
        selectionOverlay.prefHeightProperty().bind(chartStack.heightProperty());

        setupSelectionOverlayNodes();
        setupSelectionOverlayEvents(selectionOverlay);

        performanceChart.widthProperty().addListener((obs, oldV, newV) -> updateTimelineSelectionOverlay());
        performanceChart.heightProperty().addListener((obs, oldV, newV) -> updateTimelineSelectionOverlay());

        chartStack.getChildren().addAll(performanceChart, selectionOverlay);
        chartRow.getChildren().addAll(chartStack, rightGrid);
        card.getChildren().addAll(header, chartRow);
        return card;
    }

    private HBox createAllLegendBadge() {
        HBox box = new HBox(4);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setCursor(Cursor.HAND);

        Label lbl = new Label("ALL");
        lbl.setStyle("-fx-font-size: 11px; -fx-font-weight: bold;");

        box.getChildren().add(lbl);
        Tooltip.install(box, new Tooltip("แสดงทุกตัวชี้วัด (All Metrics)"));

        box.setOnMouseEntered(e -> {
            boolean allActive = filterShowVU && filterShowLat && filterShowTps && filterShowFail;
            box.setStyle("-fx-padding: 3 9; -fx-background-radius: 4px; -fx-border-radius: 4px; -fx-cursor: hand; " +
                    (allActive ? "-fx-background-color: #3b4252; -fx-border-color: #81a1c1;"
                               : "-fx-background-color: #1a202c; -fx-border-color: #334155;"));
        });
        box.setOnMouseExited(e -> {
            boolean allActive = filterShowVU && filterShowLat && filterShowTps && filterShowFail;
            updateAllBadgeStyle(box, allActive);
        });

        box.setOnMouseClicked(e -> onAllBadgeClicked());
        updateAllBadgeStyle(box, true);
        return box;
    }

    private void updateAllBadgeStyle(HBox box, boolean active) {
        if (box == null) return;
        Label lbl = (Label) box.getChildren().get(0);
        if (active) {
            box.setOpacity(1.0);
            box.setStyle("-fx-padding: 3 9; -fx-background-radius: 4px; -fx-border-radius: 4px; -fx-cursor: hand; " +
                    "-fx-background-color: #334155; -fx-border-color: #64748b;");
            lbl.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-font-weight: bold;");
        } else {
            box.setOpacity(0.45);
            box.setStyle("-fx-padding: 3 9; -fx-background-radius: 4px; -fx-border-radius: 4px; -fx-cursor: hand; " +
                    "-fx-background-color: #131722; -fx-border-color: #1e293b;");
            lbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px; -fx-font-weight: normal;");
        }
    }

    private HBox createLegendBadge(String metricKey, String title, String colorHex, Label valLabel) {
        HBox box = new HBox(6);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setCursor(Cursor.HAND);

        Region colorBox = new Region();
        colorBox.setMinSize(11, 11);
        colorBox.setPrefSize(11, 11);
        colorBox.setMaxSize(11, 11);
        colorBox.setStyle("-fx-background-color: " + colorHex + "; -fx-background-radius: 2px;");

        Label lblTitle = new Label(title);
        lblTitle.setStyle("-fx-text-fill: " + colorHex + "; -fx-font-size: 11px; -fx-font-weight: bold;");

        valLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 11px; -fx-font-weight: bold;");

        box.getChildren().addAll(colorBox, lblTitle, valLabel);

        Tooltip tooltip = new Tooltip("คลิกเพื่อแสดงเฉพาะ " + title + " (Ctrl+คลิก เพื่อเลือกหลายตัว)");
        Tooltip.install(box, tooltip);

        updateBadgeStyle(box, metricKey, colorHex, valLabel);

        box.setOnMouseEntered(e -> {
            boolean active = isMetricActive(metricKey);
            box.setStyle("-fx-padding: 3 8; -fx-background-radius: 4px; -fx-border-radius: 4px; -fx-cursor: hand; " +
                    (active ? "-fx-background-color: #273147; -fx-border-color: #475569;"
                            : "-fx-background-color: #1a202c; -fx-border-color: #334155;"));
        });
        box.setOnMouseExited(e -> {
            updateBadgeStyle(box, metricKey, colorHex, valLabel);
        });

        box.setOnMouseClicked(e -> {
            onMetricBadgeClicked(metricKey, e.isControlDown() || e.isShiftDown());
        });

        return box;
    }

    private void onMetricBadgeClicked(String metricKey, boolean isCtrlOrShift) {
        if (isCtrlOrShift) {
            switch (metricKey) {
                case "VU" -> filterShowVU = !filterShowVU;
                case "LAT" -> filterShowLat = !filterShowLat;
                case "TPS" -> filterShowTps = !filterShowTps;
                case "FAIL" -> filterShowFail = !filterShowFail;
            }
            if (!filterShowVU && !filterShowLat && !filterShowTps && !filterShowFail) {
                filterShowVU = true;
                filterShowLat = true;
                filterShowTps = true;
                filterShowFail = true;
            }
        } else {
            int activeCount = (filterShowVU ? 1 : 0) + (filterShowLat ? 1 : 0) + (filterShowTps ? 1 : 0) + (filterShowFail ? 1 : 0);
            boolean isCurrentSolo = isMetricActive(metricKey) && activeCount == 1;

            if (isCurrentSolo) {
                // If clicked again on the solo item, restore ALL
                filterShowVU = true;
                filterShowLat = true;
                filterShowTps = true;
                filterShowFail = true;
            } else {
                // Show ONLY this selected metric
                filterShowVU = "VU".equals(metricKey);
                filterShowLat = "LAT".equals(metricKey);
                filterShowTps = "TPS".equals(metricKey);
                filterShowFail = "FAIL".equals(metricKey);
            }
        }
        updateAllLegendBadges();
        applyPerformanceFilter();
    }

    private void onAllBadgeClicked() {
        filterShowVU = true;
        filterShowLat = true;
        filterShowTps = true;
        filterShowFail = true;
        updateAllLegendBadges();
        applyPerformanceFilter();
    }

    private void updateAllLegendBadges() {
        boolean allActive = filterShowVU && filterShowLat && filterShowTps && filterShowFail;
        updateAllBadgeStyle(badgeBoxAll, allActive);
        updateBadgeStyle(badgeBoxVU, "VU", "#94a3b8", lblLegendVU);
        updateBadgeStyle(badgeBoxLat, "LAT", "#06b6d4", lblLegendLat);
        updateBadgeStyle(badgeBoxTps, "TPS", "#3b82f6", lblLegendTps);
        updateBadgeStyle(badgeBoxFail, "FAIL", "#a855f7", lblLegendFail);
    }

    private boolean isMetricActive(String metricKey) {
        return switch (metricKey) {
            case "VU" -> filterShowVU;
            case "LAT" -> filterShowLat;
            case "TPS" -> filterShowTps;
            case "FAIL" -> filterShowFail;
            default -> true;
        };
    }

    private void updateBadgeStyle(HBox box, String metricKey, String colorHex, Label valLabel) {
        if (box == null) return;
        boolean active = isMetricActive(metricKey);
        Region colorBox = (Region) box.getChildren().get(0);
        Label lblTitle = (Label) box.getChildren().get(1);

        if (active) {
            box.setOpacity(1.0);
            box.setStyle("-fx-padding: 3 8; -fx-background-radius: 4px; -fx-border-radius: 4px; -fx-cursor: hand; " +
                    "-fx-background-color: #1e2433; -fx-border-color: #334155;");
            colorBox.setStyle("-fx-background-color: " + colorHex + "; -fx-background-radius: 2px;");
            lblTitle.setStyle("-fx-text-fill: " + colorHex + "; -fx-font-size: 11px; -fx-font-weight: bold;");
            if (valLabel != null) valLabel.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 11px; -fx-font-weight: bold;");
        } else {
            box.setOpacity(0.38);
            box.setStyle("-fx-padding: 3 8; -fx-background-radius: 4px; -fx-border-radius: 4px; -fx-cursor: hand; " +
                    "-fx-background-color: #131722; -fx-border-color: #1e293b;");
            colorBox.setStyle("-fx-background-color: #475569; -fx-background-radius: 2px;");
            lblTitle.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px; -fx-font-weight: bold; -fx-strikethrough: true;");
            if (valLabel != null) valLabel.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px; -fx-font-weight: normal;");
        }
    }

    private void applyPerformanceFilter() {
        if (performanceChart == null) return;

        double maxVU = 10.0;
        double maxLat = 100.0;
        double maxTps = 10.0;
        double maxFail = 10.0;

        for (PerfDataPoint p : perfHistory) {
            if (p.vu > maxVU) maxVU = p.vu;
            if (p.latency > maxLat) maxLat = p.latency;
            if (p.tps > maxTps) maxTps = p.tps;
            if (p.failureRate > maxFail) maxFail = p.failureRate;
        }

        currentMaxVU = Math.ceil(maxVU / 5.0) * 5.0;
        currentMaxLat = Math.ceil(maxLat / 50.0) * 50.0;
        currentMaxTps = Math.ceil(maxTps / 5.0) * 5.0;
        currentMaxFail = Math.min(100.0, Math.ceil(maxFail / 10.0) * 10.0);

        updateRightAxisLabels();
        reapplyChartData();
    }

    private void reapplyChartData() {
        if (performanceChart == null) return;

        List<XYChart.Data<Number, Number>> listVU = new ArrayList<>(perfHistory.size());
        List<XYChart.Data<Number, Number>> listLat = new ArrayList<>(perfHistory.size());
        List<XYChart.Data<Number, Number>> listTps = new ArrayList<>(perfHistory.size());
        List<XYChart.Data<Number, Number>> listFail = new ArrayList<>(perfHistory.size());

        for (PerfDataPoint p : perfHistory) {
            if (filterShowVU) {
                double nVU = Math.min(100.0, Math.max(0.0, (p.vu / Math.max(1.0, currentMaxVU)) * 100.0));
                listVU.add(new XYChart.Data<>(p.epochSec, nVU));
            }
            if (filterShowLat) {
                double nLat = Math.min(100.0, Math.max(0.0, (p.latency / Math.max(1.0, currentMaxLat)) * 100.0));
                listLat.add(new XYChart.Data<>(p.epochSec, nLat));
            }
            if (filterShowTps) {
                double nTps = Math.min(100.0, Math.max(0.0, (p.tps / Math.max(1.0, currentMaxTps)) * 100.0));
                listTps.add(new XYChart.Data<>(p.epochSec, nTps));
            }
            if (filterShowFail) {
                double nFail = Math.min(100.0, Math.max(0.0, (p.failureRate / Math.max(1.0, currentMaxFail)) * 100.0));
                listFail.add(new XYChart.Data<>(p.epochSec, nFail));
            }
        }

        seriesVU.getData().setAll(listVU);
        seriesLatency.getData().setAll(listLat);
        seriesTps.getData().setAll(listTps);
        seriesFailure.getData().setAll(listFail);

        if (seriesVU.getNode() != null) {
            seriesVU.getNode().setVisible(filterShowVU);
            seriesVU.getNode().setManaged(filterShowVU);
        }
        if (seriesLatency.getNode() != null) {
            seriesLatency.getNode().setVisible(filterShowLat);
            seriesLatency.getNode().setManaged(filterShowLat);
        }
        if (seriesTps.getNode() != null) {
            seriesTps.getNode().setVisible(filterShowTps);
            seriesTps.getNode().setManaged(filterShowTps);
        }
        if (seriesFailure.getNode() != null) {
            seriesFailure.getNode().setVisible(filterShowFail);
            seriesFailure.getNode().setManaged(filterShowFail);
        }
    }

    private void updateRightAxisLabels() {
        int activeCount = (filterShowVU ? 1 : 0) + (filterShowLat ? 1 : 0) + (filterShowTps ? 1 : 0) + (filterShowFail ? 1 : 0);

        if (activeCount == 1) {
            // Solo Metric Mode: Dedicated Primary Left Y-Axis, hide right multi-axis grid
            if (rightGrid != null) {
                rightGrid.setVisible(false);
                rightGrid.setManaged(false);
            }
            if (yAxisVU != null) {
                yAxisVU.setVisible(true);
                yAxisVU.setTickLabelsVisible(true);
                yAxisVU.setOpacity(1.0);
                if (filterShowVU) {
                    yAxisVU.setLabel("Virtual Users (VU)");
                } else if (filterShowLat) {
                    yAxisVU.setLabel("Avg. Response Time (ms)");
                } else if (filterShowTps) {
                    yAxisVU.setLabel("Throughput (TPS)");
                } else if (filterShowFail) {
                    yAxisVU.setLabel("Failure Rate (%)");
                }
                yAxisVU.requestAxisLayout();
            }
        } else {
            // Multi-Metric Mode: VU on left axis, right multi-axis columns for others
            if (rightGrid != null) {
                rightGrid.setVisible(true);
                rightGrid.setManaged(true);
            }
            for (int i = 0; i < 6; i++) {
                double ratio = i / 5.0;
                double latVal = ratio * currentMaxLat;
                double tpsVal = ratio * currentMaxTps;
                double failVal = ratio * currentMaxFail;

                if (lblsLatTicks[i] != null) {
                    lblsLatTicks[i].setText(String.format("%.0f ms", latVal));
                    lblsLatTicks[i].setVisible(filterShowLat);
                    lblsLatTicks[i].setManaged(filterShowLat);
                }
                if (lblsTpsTicks[i] != null) {
                    lblsTpsTicks[i].setText(tpsVal >= 10 ? String.format("%.0f", tpsVal) : String.format("%.1f", tpsVal));
                    lblsTpsTicks[i].setVisible(filterShowTps);
                    lblsTpsTicks[i].setManaged(filterShowTps);
                }
                if (lblsFailTicks[i] != null) {
                    lblsFailTicks[i].setText(String.format("%.0f%%", failVal));
                    lblsFailTicks[i].setVisible(filterShowFail);
                    lblsFailTicks[i].setManaged(filterShowFail);
                }
            }
            if (yAxisVU != null) {
                yAxisVU.setLabel(filterShowVU ? "VU" : "");
                yAxisVU.setTickLabelsVisible(filterShowVU);
                yAxisVU.setOpacity(filterShowVU ? 1.0 : 0.0);
                yAxisVU.requestAxisLayout();
            }
        }
    }

    private void updatePerformanceGraph(LiveMetricsSnapshot snap) {
        if (performanceChart == null) return;

        long epochSec = System.currentTimeMillis() / 1000;
        PerfDataPoint point = new PerfDataPoint(epochSec, snap.activeThreads, snap.avgLatency, snap.currentTps, snap.errorRate);
        perfHistory.add(point);

        // Keep last 240 seconds (4 minutes) of continuous history
        if (perfHistory.size() > 240) {
            perfHistory.remove(0);
        }

        // Update Legend live numbers
        if (lblLegendVU != null) lblLegendVU.setText(String.valueOf(snap.activeThreads));
        if (lblLegendLat != null) lblLegendLat.setText(String.format("%.0f ms", snap.avgLatency));
        if (lblLegendTps != null) lblLegendTps.setText(String.format("%.1f", snap.currentTps));
        if (lblLegendFail != null) lblLegendFail.setText(String.format("%.1f%%", snap.errorRate));

        // Calculate dynamic maximums across visible history
        double maxVU = 10.0;
        double maxLat = 100.0;
        double maxTps = 10.0;
        double maxFail = 10.0;

        for (PerfDataPoint p : perfHistory) {
            if (p.vu > maxVU) maxVU = p.vu;
            if (p.latency > maxLat) maxLat = p.latency;
            if (p.tps > maxTps) maxTps = p.tps;
            if (p.failureRate > maxFail) maxFail = p.failureRate;
        }

        currentMaxVU = Math.ceil(maxVU / 5.0) * 5.0;
        currentMaxLat = Math.ceil(maxLat / 50.0) * 50.0;
        currentMaxTps = Math.ceil(maxTps / 5.0) * 5.0;
        currentMaxFail = Math.min(100.0, Math.ceil(maxFail / 10.0) * 10.0);

        updateRightAxisLabels();
        reapplyChartData();
    }

    private void showLiveRequestDetails(SampleResultRecord record) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(primaryStage);
        dialog.setTitle("Request / Response Details");
        dialog.setHeaderText(record.getSampleLabel() + " | " + record.getMethod() + " | " + record.getResponseCode());

        TabPane tabs = new TabPane();
        Tab requestTab = new Tab("Request");
        requestTab.setClosable(false);
        TextArea request = new TextArea("URL:\n" + record.getUrl()
                + "\n\nHeaders:\n" + emptyAsNone(record.getRequestHeaders())
                + "\n\nBody / Sampler Data:\n" + emptyAsNone(record.getRequestBody()));
        request.setEditable(false);
        request.setWrapText(false);
        requestTab.setContent(request);

        Tab responseTab = new Tab("Response");
        responseTab.setClosable(false);
        TextArea response = new TextArea("HTTP Status: " + record.getResponseCode() + " " + (record.isSuccess() ? "(PASS)" : "(FAIL)")
                + "\nRes Time Status: " + record.getResTimeStatus() + " (Latency: " + record.getResponseTimeMs() + " ms)"
                + "\nBandwidth: " + formatBytes(record.getBytes()) + " | Download Speed: " + record.getFormattedDownloadSpeed()
                + "\nMessage: " + record.getMessage()
                + "\n\nHeaders:\n" + emptyAsNone(record.getResponseHeaders())
                + "\n\nBody:\n" + emptyAsNone(record.getResponseBody()));
        response.setEditable(false);
        response.setWrapText(false);
        responseTab.setContent(response);

        tabs.getTabs().addAll(requestTab, responseTab);
        tabs.setPrefSize(900, 560);
        dialog.getDialogPane().setContent(tabs);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private String emptyAsNone(String value) {
        return value == null || value.isEmpty() ? "(none)" : value;
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.2f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
        return String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    private Node buildSummaryReportTab() {
        VBox container = new VBox(14);
        container.setPadding(new Insets(14));

        // 1. Top Action Toolbar
        HBox topRow = new HBox(10);
        topRow.setAlignment(Pos.CENTER_LEFT);

        VBox titleBox = new VBox(2);
        Label title = new Label("Apache JMeter Dashboard & Summary Report");
        title.getStyleClass().add("card-title");
        lblReportSource = new Label("Source: No report loaded");
        lblReportSource.setStyle("-fx-font-size: 11px; -fx-text-fill: #94a3b8;");
        titleBox.getChildren().addAll(title, lblReportSource);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnLoadReport = new Button("📂 Load JMeter Report...");
        btnLoadReport.getStyleClass().add("btn-secondary");
        btnLoadReport.setTooltip(new Tooltip("Browse and load an exported JMeter HTML Report folder"));
        btnLoadReport.setOnAction(e -> handleLoadJMeterReport());

        btnOpenHtmlReport = new Button("🌐 View in Browser");
        btnOpenHtmlReport.getStyleClass().add("btn-secondary");
        btnOpenHtmlReport.setDisable(true);
        btnOpenHtmlReport.setTooltip(new Tooltip("Open JMeter HTML dashboard in default web browser"));
        btnOpenHtmlReport.setOnAction(e -> handleOpenHtmlReportInBrowser());

        Button btnRefresh = new Button("🔄 Refresh Live");
        btnRefresh.getStyleClass().add("btn-action-small");
        btnRefresh.setTooltip(new Tooltip("Refresh summary from current live test execution"));
        btnRefresh.setOnAction(e -> refreshSummaryReport());

        MenuButton btnExport = new MenuButton("📤 Export Report");
        btnExport.getStyleClass().add("btn-secondary");

        MenuItem miCsv = new MenuItem("📄 Export to CSV (.csv)");
        miCsv.setOnAction(e -> exportReportCsv());

        MenuItem miPdf = new MenuItem("📕 Export to PDF (.pdf)");
        miPdf.setOnAction(e -> exportReportPdf());

        MenuItem miHtmlZip = new MenuItem("🌐 Export HTML Report (ZIP) (.zip)");
        miHtmlZip.setOnAction(e -> exportHtmlReportZip());

        btnExport.getItems().addAll(miCsv, miPdf, miHtmlZip);

        topRow.getChildren().addAll(titleBox, sp, btnLoadReport, btnOpenHtmlReport, btnRefresh, btnExport);

        // 2. KPI Cards Row
        HBox cardsBox = buildSummaryKpiCards();

        // 3. Performance Analytics Charts
        Node chartsCard = buildSummaryChartsCard();

        // 4. Statistics Table (Grouped columns like JMeter statisticsTable)
        VBox statsBox = new VBox(6);
        VBox.setVgrow(statsBox, Priority.ALWAYS);
        Label lblStatsTitle = new Label("Requests Statistics");
        lblStatsTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #94a3b8; -fx-font-size: 13px;");

        tblSummary = new TableView<>(jmeterSummaryList);
        tblSummary.setPrefHeight(220);
        tblSummary.setMinHeight(160);
        VBox.setVgrow(tblSummary, Priority.ALWAYS);
        tblSummary.setPlaceholder(new Label("No test data available. Run a test in this application or load a report."));

        setupJMeterTableColumns(tblSummary);
        statsBox.getChildren().addAll(lblStatsTitle, tblSummary);

        // 5. Errors Table
        VBox errorsBox = new VBox(6);
        Label lblErrorsTitle = new Label("Errors Breakdown");
        lblErrorsTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #94a3b8; -fx-font-size: 13px;");

        tblErrors = new TableView<>(jmeterErrorsList);
        tblErrors.setPrefHeight(130);
        tblErrors.setMinHeight(100);
        tblErrors.setMaxHeight(200);
        tblErrors.setPlaceholder(new Label("No errors recorded."));

        TableColumn<JMeterErrorItem, String> colErrType = new TableColumn<>("Type of error");
        colErrType.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getErrorType()));
        colErrType.setPrefWidth(480);
        colErrType.setStyle("-fx-alignment: CENTER-LEFT;");

        TableColumn<JMeterErrorItem, String> colErrCount = new TableColumn<>("Number of errors");
        colErrCount.setCellValueFactory(d -> new SimpleStringProperty(String.format("%,d", d.getValue().getCount())));
        colErrCount.setPrefWidth(130);
        colErrCount.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterErrorItem, String> colPctInErr = new TableColumn<>("% in errors");
        colPctInErr.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f%%", d.getValue().getPctInErrors())));
        colPctInErr.setPrefWidth(110);
        colPctInErr.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterErrorItem, String> colPctInAll = new TableColumn<>("% in all samples");
        colPctInAll.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f%%", d.getValue().getPctInAll())));
        colPctInAll.setPrefWidth(130);
        colPctInAll.setStyle("-fx-alignment: CENTER-RIGHT;");

        tblErrors.getColumns().addAll(colErrType, colErrCount, colPctInErr, colPctInAll);
        errorsBox.getChildren().addAll(lblErrorsTitle, tblErrors);

        container.getChildren().addAll(topRow, cardsBox, chartsCard, statsBox, errorsBox);

        ScrollPane scrollPane = new ScrollPane(container);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");
        return scrollPane;
    }

    private Node buildSummaryChartsCard() {
        VBox card = new VBox(10);
        card.getStyleClass().add("summary-chart-card");

        // Header
        HBox headerBox = new HBox(8);
        headerBox.setAlignment(Pos.CENTER_LEFT);
        Label lblTitle = new Label("📊 Performance Analytics Charts");
        lblTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #38bdf8; -fx-font-size: 14px;");
        Label lblSubtitle = new Label("• Interactive Tag Filters: Click tags below chart to show/hide • Double-click to solo");
        lblSubtitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        headerBox.getChildren().addAll(lblTitle, lblSubtitle);

        TabPane chartTabs = new TabPane();
        chartTabs.getStyleClass().add("log-tab-pane");
        chartTabs.setPrefHeight(470);
        chartTabs.setMinHeight(410);

        // Tab 1: Response Times Over Time
        Tab tabRt = new Tab("⏱️ Response Times Over Time");
        tabRt.setClosable(false);
        tabRt.setContent(buildRtOverTimeTabContent());

        // Tab 2: Throughput
        Tab tabThroughput = new Tab("⚡ Throughput (TPS)");
        tabThroughput.setClosable(false);
        tabThroughput.setContent(buildThroughputTabContent());

        // Tab 3: Response Time Percentiles
        Tab tabPercentiles = new Tab("📈 Response Time Percentiles");
        tabPercentiles.setClosable(false);
        tabPercentiles.setContent(buildPercentilesTabContent());

        // Tab 4: Latency Distribution
        Tab tabDistribution = new Tab("📊 Response Time Overview (SLA / Apdex)");
        tabDistribution.setClosable(false);
        tabDistribution.setContent(buildDistributionTabContent());

        chartTabs.getTabs().addAll(tabRt, tabThroughput, tabPercentiles, tabDistribution);
        card.getChildren().addAll(headerBox, chartTabs);
        return card;
    }

    private Node buildRtOverTimeTabContent() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(8));

        // Top Toolbar
        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_LEFT);

        Label lblHint = new Label("⏱️ Response Times Over Time");
        lblHint.setStyle("-fx-font-weight: bold; -fx-text-fill: #e2e8f0; -fx-font-size: 12px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnShowAll = new Button("✓ Show All");
        btnShowAll.getStyleClass().add("btn-action-small");
        btnShowAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnShowAll.setOnAction(e -> {
            for (String k : rtVisibilityMap.keySet()) rtVisibilityMap.put(k, true);
            rebuildRtTags();
            updateRtOverTimeChartSeries();
        });

        Button btnHideAll = new Button("✗ Hide All");
        btnHideAll.getStyleClass().add("btn-secondary");
        btnHideAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnHideAll.setOnAction(e -> {
            for (String k : rtVisibilityMap.keySet()) rtVisibilityMap.put(k, false);
            rebuildRtTags();
            updateRtOverTimeChartSeries();
        });

        Separator sep = new Separator(Orientation.VERTICAL);

        Label lblTime = new Label("Time (s):");
        lblTime.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        spRtTimeMin = new Spinner<>(0, 99999, 0, 1);
        spRtTimeMin.setPrefWidth(65);
        spRtTimeMin.setEditable(true);
        spRtTimeMin.valueProperty().addListener((obs, o, n) -> updateRtOverTimeChartSeries());

        Label lblTo = new Label("to");
        lblTo.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");

        spRtTimeMax = new Spinner<>(0, 99999, 60, 1);
        spRtTimeMax.setPrefWidth(65);
        spRtTimeMax.setEditable(true);
        spRtTimeMax.valueProperty().addListener((obs, o, n) -> updateRtOverTimeChartSeries());

        Button btnResetTime = new Button("Reset");
        btnResetTime.getStyleClass().add("btn-secondary");
        btnResetTime.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnResetTime.setOnAction(e -> {
            if (spRtTimeMin != null && spRtTimeMin.getValueFactory() != null) spRtTimeMin.getValueFactory().setValue(0);
            if (spRtTimeMax != null && spRtTimeMax.getValueFactory() != null) spRtTimeMax.getValueFactory().setValue(maxRtElapsedSec);
            updateRtOverTimeChartSeries();
        });

        topBar.getChildren().addAll(lblHint, spacer, btnShowAll, btnHideAll, sep, lblTime, spRtTimeMin, lblTo, spRtTimeMax, btnResetTime);

        // Chart
        NumberAxis xAxis = new NumberAxis();
        xAxis.setLabel("Elapsed Time (seconds)");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Average Response Time (ms)");

        chartSummaryRtOverTime = new LineChart<>(xAxis, yAxis);
        chartSummaryRtOverTime.setAnimated(false);
        chartSummaryRtOverTime.setLegendVisible(false); // Using custom interactive tag legend
        chartSummaryRtOverTime.setCreateSymbols(true);
        chartSummaryRtOverTime.getStyleClass().add("summary-chart");
        VBox.setVgrow(chartSummaryRtOverTime, Priority.ALWAYS);

        // Interactive Tag Legend Box (positioned below chart, exactly as in JMeter/user screenshot)
        VBox legendBox = new VBox(6);
        legendBox.setStyle("-fx-background-color: #151923; -fx-border-color: #272e3f; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 8px 12px;");

        HBox legendHeader = new HBox(8);
        legendHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblLegendTitle = new Label("🏷️ Tags (Click to filter line • Double-click to solo):");
        lblLegendTitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold;");

        TextField tfFilterTags = new TextField();
        tfFilterTags.setPromptText("Search tags...");
        tfFilterTags.setPrefWidth(130);
        tfFilterTags.setStyle("-fx-font-size: 10px; -fx-padding: 2 6 2 6;");
        tfFilterTags.textProperty().addListener((obs, o, n) -> filterTagsInFlowPane(boxRtTags, n));

        legendHeader.getChildren().addAll(lblLegendTitle, tfFilterTags);

        boxRtTags = new FlowPane(8, 6);
        boxRtTags.setStyle("-fx-background-color: transparent;");

        legendBox.getChildren().addAll(legendHeader, boxRtTags);

        box.getChildren().addAll(topBar, chartSummaryRtOverTime, legendBox);
        return box;
    }

    private Node buildThroughputTabContent() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(8));

        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_LEFT);

        Label lblMode = new Label("View Mode:");
        lblMode.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold;");

        cbThroughputMode = new ComboBox<>();
        cbThroughputMode.getItems().addAll("Total TPS (Success vs Failure)", "Per-Step TPS");
        cbThroughputMode.setValue("Total TPS (Success vs Failure)");
        cbThroughputMode.setStyle("-fx-font-size: 11px; -fx-pref-width: 210;");
        cbThroughputMode.setOnAction(e -> {
            rebuildTpTags();
            updateThroughputChartSeries();
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnShowAll = new Button("✓ Show All");
        btnShowAll.getStyleClass().add("btn-action-small");
        btnShowAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnShowAll.setOnAction(e -> {
            boolean isTotal = "Total TPS (Success vs Failure)".equals(cbThroughputMode.getValue());
            Map<String, Boolean> map = isTotal ? tpTotalVisibilityMap : tpStepVisibilityMap;
            for (String k : map.keySet()) map.put(k, true);
            rebuildTpTags();
            updateThroughputChartSeries();
        });

        Button btnHideAll = new Button("✗ Hide All");
        btnHideAll.getStyleClass().add("btn-secondary");
        btnHideAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnHideAll.setOnAction(e -> {
            boolean isTotal = "Total TPS (Success vs Failure)".equals(cbThroughputMode.getValue());
            Map<String, Boolean> map = isTotal ? tpTotalVisibilityMap : tpStepVisibilityMap;
            for (String k : map.keySet()) map.put(k, false);
            rebuildTpTags();
            updateThroughputChartSeries();
        });

        Separator sep = new Separator(Orientation.VERTICAL);

        Label lblTime = new Label("Time (s):");
        lblTime.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        spTpTimeMin = new Spinner<>(0, 99999, 0, 1);
        spTpTimeMin.setPrefWidth(65);
        spTpTimeMin.setEditable(true);
        spTpTimeMin.valueProperty().addListener((obs, o, n) -> updateThroughputChartSeries());

        Label lblTo = new Label("to");
        lblTo.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");

        spTpTimeMax = new Spinner<>(0, 99999, 60, 1);
        spTpTimeMax.setPrefWidth(65);
        spTpTimeMax.setEditable(true);
        spTpTimeMax.valueProperty().addListener((obs, o, n) -> updateThroughputChartSeries());

        Button btnResetTime = new Button("Reset");
        btnResetTime.getStyleClass().add("btn-secondary");
        btnResetTime.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnResetTime.setOnAction(e -> {
            if (spTpTimeMin != null && spTpTimeMin.getValueFactory() != null) spTpTimeMin.getValueFactory().setValue(0);
            if (spTpTimeMax != null && spTpTimeMax.getValueFactory() != null) spTpTimeMax.getValueFactory().setValue(maxTpElapsedSec);
            updateThroughputChartSeries();
        });

        topBar.getChildren().addAll(lblMode, cbThroughputMode, spacer, btnShowAll, btnHideAll, sep, lblTime, spTpTimeMin, lblTo, spTpTimeMax, btnResetTime);

        NumberAxis xAxis = new NumberAxis();
        xAxis.setLabel("Elapsed Time (seconds)");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Transactions / Second (TPS)");

        chartSummaryThroughput = new LineChart<>(xAxis, yAxis);
        chartSummaryThroughput.setAnimated(false);
        chartSummaryThroughput.setLegendVisible(false);
        chartSummaryThroughput.setCreateSymbols(true);
        chartSummaryThroughput.getStyleClass().add("summary-chart");
        VBox.setVgrow(chartSummaryThroughput, Priority.ALWAYS);

        VBox legendBox = new VBox(6);
        legendBox.setStyle("-fx-background-color: #151923; -fx-border-color: #272e3f; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 8px 12px;");

        HBox legendHeader = new HBox(8);
        legendHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblLegendTitle = new Label("🏷️ Tags (Click to filter line • Double-click to solo):");
        lblLegendTitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold;");

        TextField tfFilterTags = new TextField();
        tfFilterTags.setPromptText("Search tags...");
        tfFilterTags.setPrefWidth(130);
        tfFilterTags.setStyle("-fx-font-size: 10px; -fx-padding: 2 6 2 6;");
        tfFilterTags.textProperty().addListener((obs, o, n) -> filterTagsInFlowPane(boxTpTags, n));

        legendHeader.getChildren().addAll(lblLegendTitle, tfFilterTags);

        boxTpTags = new FlowPane(8, 6);
        boxTpTags.setStyle("-fx-background-color: transparent;");

        legendBox.getChildren().addAll(legendHeader, boxTpTags);

        box.getChildren().addAll(topBar, chartSummaryThroughput, legendBox);
        return box;
    }

    private Node buildPercentilesTabContent() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(8));

        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_LEFT);

        Label lblZoom = new Label("🎯 Percentile Range Focus:");
        lblZoom.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold;");
        cbPctZoom = new ComboBox<>();
        cbPctZoom.getItems().addAll("Full Curve (0% - 100%)", "Tail Latency (90% - 100%)", "Extreme Tail (95% - 100%)", "Median to Max (50% - 100%)");
        cbPctZoom.setValue("Full Curve (0% - 100%)");
        cbPctZoom.setStyle("-fx-font-size: 11px; -fx-pref-width: 190;");
        cbPctZoom.setOnAction(e -> updatePercentilesChartSeries());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnShowAll = new Button("✓ Show All");
        btnShowAll.getStyleClass().add("btn-action-small");
        btnShowAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnShowAll.setOnAction(e -> {
            for (String k : pctVisibilityMap.keySet()) pctVisibilityMap.put(k, true);
            rebuildPctTags();
            updatePercentilesChartSeries();
        });

        Button btnHideAll = new Button("✗ Hide All");
        btnHideAll.getStyleClass().add("btn-secondary");
        btnHideAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnHideAll.setOnAction(e -> {
            for (String k : pctVisibilityMap.keySet()) pctVisibilityMap.put(k, false);
            rebuildPctTags();
            updatePercentilesChartSeries();
        });

        topBar.getChildren().addAll(lblZoom, cbPctZoom, spacer, btnShowAll, btnHideAll);

        NumberAxis xAxis = new NumberAxis(0, 100, 10);
        xAxis.setLabel("Percentile (%)");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Response Time (ms)");

        chartSummaryPercentiles = new LineChart<>(xAxis, yAxis);
        chartSummaryPercentiles.setAnimated(false);
        chartSummaryPercentiles.setLegendVisible(false);
        chartSummaryPercentiles.setCreateSymbols(false);
        chartSummaryPercentiles.getStyleClass().add("summary-chart");
        VBox.setVgrow(chartSummaryPercentiles, Priority.ALWAYS);

        VBox legendBox = new VBox(6);
        legendBox.setStyle("-fx-background-color: #151923; -fx-border-color: #272e3f; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 8px 12px;");

        HBox legendHeader = new HBox(8);
        legendHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblLegendTitle = new Label("🏷️ Tags (Click to filter line • Double-click to solo):");
        lblLegendTitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold;");

        TextField tfFilterTags = new TextField();
        tfFilterTags.setPromptText("Search tags...");
        tfFilterTags.setPrefWidth(130);
        tfFilterTags.setStyle("-fx-font-size: 10px; -fx-padding: 2 6 2 6;");
        tfFilterTags.textProperty().addListener((obs, o, n) -> filterTagsInFlowPane(boxPctTags, n));

        legendHeader.getChildren().addAll(lblLegendTitle, tfFilterTags);

        boxPctTags = new FlowPane(8, 6);
        boxPctTags.setStyle("-fx-background-color: transparent;");

        legendBox.getChildren().addAll(legendHeader, boxPctTags);

        box.getChildren().addAll(topBar, chartSummaryPercentiles, legendBox);
        return box;
    }

    private Node buildDistributionTabContent() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(8));

        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_LEFT);

        Label lblTitle = new Label("📊 Apdex SLA Latency Distribution Breakdown");
        lblTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #e2e8f0; -fx-font-size: 12px;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnShowAll = new Button("✓ Show All");
        btnShowAll.getStyleClass().add("btn-action-small");
        btnShowAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnShowAll.setOnAction(e -> {
            for (String k : distVisibilityMap.keySet()) distVisibilityMap.put(k, true);
            rebuildDistTags();
            updateDistributionChart();
        });

        Button btnHideAll = new Button("✗ Hide All");
        btnHideAll.getStyleClass().add("btn-secondary");
        btnHideAll.setStyle("-fx-font-size: 10px; -fx-padding: 3 8 3 8;");
        btnHideAll.setOnAction(e -> {
            for (String k : distVisibilityMap.keySet()) distVisibilityMap.put(k, false);
            rebuildDistTags();
            updateDistributionChart();
        });

        topBar.getChildren().addAll(lblTitle, spacer, btnShowAll, btnHideAll);

        CategoryAxis xAxis = new CategoryAxis();
        xAxis.setLabel("Apdex SLA Categories");
        NumberAxis yAxis = new NumberAxis();
        yAxis.setLabel("Number of Requests");

        chartSummaryDistribution = new BarChart<>(xAxis, yAxis);
        chartSummaryDistribution.setAnimated(false);
        chartSummaryDistribution.setLegendVisible(false);
        chartSummaryDistribution.getStyleClass().add("summary-chart");
        VBox.setVgrow(chartSummaryDistribution, Priority.ALWAYS);

        VBox legendBox = new VBox(6);
        legendBox.setStyle("-fx-background-color: #151923; -fx-border-color: #272e3f; -fx-border-radius: 6px; -fx-background-radius: 6px; -fx-padding: 8px 12px;");

        HBox legendHeader = new HBox(8);
        legendHeader.setAlignment(Pos.CENTER_LEFT);
        Label lblLegendTitle = new Label("🏷️ SLA Category Tags (Click to toggle bars • Double-click to solo):");
        lblLegendTitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px; -fx-font-weight: bold;");

        legendHeader.getChildren().add(lblLegendTitle);

        boxDistTags = new FlowPane(8, 6);
        boxDistTags.setStyle("-fx-background-color: transparent;");

        boxDistributionLegend = new HBox(12);
        boxDistributionLegend.setAlignment(Pos.CENTER_LEFT);
        boxDistributionLegend.setPadding(new Insets(4, 0, 0, 0));

        legendBox.getChildren().addAll(legendHeader, boxDistTags, boxDistributionLegend);

        box.getChildren().addAll(topBar, chartSummaryDistribution, legendBox);
        return box;
    }

    private Node createInteractiveTag(
            String name,
            String color,
            Map<String, Boolean> visibilityMap,
            Runnable onToggle,
            Runnable onHoverEnter,
            Runnable onHoverExit) {

        HBox chip = new HBox(6);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.setCursor(Cursor.HAND);

        Circle dot = new Circle(4.5);
        Label lbl = new Label(name);

        boolean active = Boolean.TRUE.equals(visibilityMap.get(name));
        if (active) {
            dot.setFill(Color.web(color));
            lbl.setStyle("-fx-text-fill: #e2e8f0; -fx-font-size: 11px; -fx-font-weight: bold;");
            chip.setStyle("-fx-background-color: #1e2433; -fx-border-color: " + color + "99; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 3 8 3 8;");
            chip.setOpacity(1.0);
        } else {
            dot.setFill(Color.web("#64748b"));
            lbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px; -fx-strikethrough: true;");
            chip.setStyle("-fx-background-color: #11141c; -fx-border-color: #1e2433; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 3 8 3 8;");
            chip.setOpacity(0.40);
        }

        chip.getChildren().addAll(dot, lbl);

        chip.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                if (e.getClickCount() == 2) {
                    // Double click: Solo mode
                    boolean isSolo = true;
                    for (Map.Entry<String, Boolean> entry : visibilityMap.entrySet()) {
                        if (!entry.getKey().equals(name) && Boolean.TRUE.equals(entry.getValue())) {
                            isSolo = false;
                            break;
                        }
                    }
                    if (isSolo) {
                        for (String k : visibilityMap.keySet()) visibilityMap.put(k, true);
                    } else {
                        for (String k : visibilityMap.keySet()) visibilityMap.put(k, k.equals(name));
                    }
                } else {
                    boolean cur = Boolean.TRUE.equals(visibilityMap.get(name));
                    visibilityMap.put(name, !cur);
                }
                if (onToggle != null) onToggle.run();
            }
        });

        chip.setOnMouseEntered(e -> {
            if (Boolean.TRUE.equals(visibilityMap.get(name))) {
                chip.setStyle("-fx-background-color: #273147; -fx-border-color: " + color + "; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 3 8 3 8;");
                if (onHoverEnter != null) onHoverEnter.run();
            }
        });

        chip.setOnMouseExited(e -> {
            boolean isAct = Boolean.TRUE.equals(visibilityMap.get(name));
            if (isAct) {
                chip.setStyle("-fx-background-color: #1e2433; -fx-border-color: " + color + "99; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 3 8 3 8;");
            } else {
                chip.setStyle("-fx-background-color: #11141c; -fx-border-color: #1e2433; -fx-border-radius: 4px; -fx-background-radius: 4px; -fx-padding: 3 8 3 8;");
            }
            if (onHoverExit != null) onHoverExit.run();
        });

        Tooltip.install(chip, new Tooltip(name + "\n• Click: Show / Hide\n• Double-click: Solo"));
        return chip;
    }

    private void filterTagsInFlowPane(FlowPane pane, String query) {
        if (pane == null) return;
        String q = query == null ? "" : query.trim().toLowerCase();
        for (Node child : pane.getChildren()) {
            if (child instanceof HBox chip) {
                for (Node sub : chip.getChildren()) {
                    if (sub instanceof Label lbl) {
                        boolean visible = q.isEmpty() || lbl.getText().toLowerCase().contains(q);
                        chip.setVisible(visible);
                        chip.setManaged(visible);
                        break;
                    }
                }
            }
        }
    }

    private void highlightChartSeries(LineChart<Number, Number> chart, String seriesName, String color) {
        if (chart == null) return;
        for (XYChart.Series<Number, Number> s : chart.getData()) {
            if (s.getName() != null && s.getName().equals(seriesName)) {
                if (s.getNode() != null) {
                    s.getNode().setStyle("-fx-stroke: " + color + "; -fx-stroke-width: 3.8px;");
                }
            } else {
                if (s.getNode() != null) {
                    s.getNode().setStyle("-fx-opacity: 0.20;");
                }
            }
        }
    }

    private void resetChartSeriesHighlight(LineChart<Number, Number> chart, Map<String, String> colors) {
        if (chart == null) return;
        for (XYChart.Series<Number, Number> s : chart.getData()) {
            String color = colors.getOrDefault(s.getName(), "#38bdf8");
            if (s.getNode() != null) {
                s.getNode().setStyle("-fx-stroke: " + color + "; -fx-stroke-width: 2px; -fx-opacity: 1.0;");
            }
        }
    }

    private void applySeriesColors(XYChart.Series<Number, Number> s, String color) {
        Runnable apply = () -> {
            Node line = s.getNode();
            if (line != null) {
                line.setStyle("-fx-stroke: " + color + "; -fx-stroke-width: 2px;");
            }
            for (XYChart.Data<Number, Number> pt : s.getData()) {
                Node sym = pt.getNode();
                if (sym != null) {
                    sym.setStyle("-fx-background-color: " + color + ", white; -fx-background-radius: 4px; -fx-padding: 3.5px;");
                }
            }
        };
        apply.run();
        Platform.runLater(apply);
    }

    private void rebuildRtTags() {
        if (boxRtTags == null) return;
        boxRtTags.getChildren().clear();
        for (Map.Entry<String, Boolean> entry : rtVisibilityMap.entrySet()) {
            String name = entry.getKey();
            String color = rtColorMap.getOrDefault(name, "#38bdf8");
            Node tag = createInteractiveTag(name, color, rtVisibilityMap,
                    () -> {
                        rebuildRtTags();
                        updateRtOverTimeChartSeries();
                    },
                    () -> highlightChartSeries(chartSummaryRtOverTime, name, color),
                    () -> resetChartSeriesHighlight(chartSummaryRtOverTime, rtColorMap));
            boxRtTags.getChildren().add(tag);
        }
    }

    private void rebuildTpTags() {
        if (boxTpTags == null) return;
        boxTpTags.getChildren().clear();
        boolean isTotal = cbThroughputMode == null || "Total TPS (Success vs Failure)".equals(cbThroughputMode.getValue());
        Map<String, Boolean> vMap = isTotal ? tpTotalVisibilityMap : tpStepVisibilityMap;
        Map<String, String> cMap = isTotal ? tpTotalColorMap : tpStepColorMap;

        for (Map.Entry<String, Boolean> entry : vMap.entrySet()) {
            String name = entry.getKey();
            String color = cMap.getOrDefault(name, "#38bdf8");
            Node tag = createInteractiveTag(name, color, vMap,
                    () -> {
                        rebuildTpTags();
                        updateThroughputChartSeries();
                    },
                    () -> highlightChartSeries(chartSummaryThroughput, name, color),
                    () -> resetChartSeriesHighlight(chartSummaryThroughput, cMap));
            boxTpTags.getChildren().add(tag);
        }
    }

    private void rebuildPctTags() {
        if (boxPctTags == null) return;
        boxPctTags.getChildren().clear();
        for (Map.Entry<String, Boolean> entry : pctVisibilityMap.entrySet()) {
            String name = entry.getKey();
            String color = pctColorMap.getOrDefault(name, "#38bdf8");
            Node tag = createInteractiveTag(name, color, pctVisibilityMap,
                    () -> {
                        rebuildPctTags();
                        updatePercentilesChartSeries();
                    },
                    () -> highlightChartSeries(chartSummaryPercentiles, name, color),
                    () -> resetChartSeriesHighlight(chartSummaryPercentiles, pctColorMap));
            boxPctTags.getChildren().add(tag);
        }
    }

    private void rebuildDistTags() {
        if (boxDistTags == null) return;
        boxDistTags.getChildren().clear();
        for (Map.Entry<String, Boolean> entry : distVisibilityMap.entrySet()) {
            String name = entry.getKey();
            String color = distColorMap.getOrDefault(name, "#38bdf8");
            Node tag = createInteractiveTag(name, color, distVisibilityMap,
                    () -> {
                        rebuildDistTags();
                        updateDistributionChart();
                    },
                    null,
                    null);
            boxDistTags.getChildren().add(tag);
        }
    }

    private void updateSummaryChartsFromData(JMeterReportData data) {
        if (data == null) return;

        // 1. Calculate max test duration from time series
        int maxSec = 10;
        for (JMeterChartSeries s : data.getResponseTimesOverTimeSeries()) {
            for (JMeterChartPoint pt : s.getPoints()) {
                if (pt.getX() > maxSec) maxSec = (int) Math.ceil(pt.getX());
            }
        }
        for (JMeterChartSeries s : data.getTotalTpsSeries()) {
            for (JMeterChartPoint pt : s.getPoints()) {
                if (pt.getX() > maxSec) maxSec = (int) Math.ceil(pt.getX());
            }
        }
        this.maxRtElapsedSec = Math.max(10, maxSec);
        this.maxTpElapsedSec = Math.max(10, maxSec);

        // Update Spinners value factories
        if (spRtTimeMin != null) spRtTimeMin.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, maxRtElapsedSec, 0, 1));
        if (spRtTimeMax != null) spRtTimeMax.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, maxRtElapsedSec, maxRtElapsedSec, 1));
        if (spTpTimeMin != null) spTpTimeMin.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, maxTpElapsedSec, 0, 1));
        if (spTpTimeMax != null) spTpTimeMax.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, maxTpElapsedSec, maxTpElapsedSec, 1));

        // 2. Setup RT Over Time Tags & Colors
        int colorIdx = 0;
        rtVisibilityMap.clear();
        rtColorMap.clear();
        for (JMeterChartSeries s : data.getResponseTimesOverTimeSeries()) {
            String name = s.getName();
            rtVisibilityMap.put(name, true);
            String color;
            if (name.equalsIgnoreCase("Overall Average") || name.equalsIgnoreCase("Total")) {
                color = "#f97316"; // Match JMeter orange
            } else {
                color = CHART_COLORS[colorIdx % CHART_COLORS.length];
                colorIdx++;
            }
            rtColorMap.put(name, color);
        }
        rebuildRtTags();
        updateRtOverTimeChartSeries();

        // 3. Setup Throughput Tags & Colors
        tpTotalVisibilityMap.clear();
        tpTotalColorMap.clear();
        for (JMeterChartSeries s : data.getTotalTpsSeries()) {
            String name = s.getName();
            tpTotalVisibilityMap.put(name, true);
            String lower = name.toLowerCase();
            if (lower.contains("success")) tpTotalColorMap.put(name, "#10b981");
            else if (lower.contains("failure")) tpTotalColorMap.put(name, "#ef4444");
            else tpTotalColorMap.put(name, "#38bdf8");
        }

        tpStepVisibilityMap.clear();
        tpStepColorMap.clear();
        int tpIdx = 0;
        for (JMeterChartSeries s : data.getThroughputSeries()) {
            String name = s.getName();
            tpStepVisibilityMap.put(name, true);
            tpStepColorMap.put(name, CHART_COLORS[tpIdx % CHART_COLORS.length]);
            tpIdx++;
        }
        rebuildTpTags();
        updateThroughputChartSeries();

        // 4. Setup Percentiles Tags & Colors
        pctVisibilityMap.clear();
        pctColorMap.clear();
        int pctIdx = 0;
        for (JMeterChartSeries s : data.getResponseTimePercentilesSeries()) {
            String name = s.getName();
            pctVisibilityMap.put(name, true);
            pctColorMap.put(name, CHART_COLORS[pctIdx % CHART_COLORS.length]);
            pctIdx++;
        }
        rebuildPctTags();
        updatePercentilesChartSeries();

        // 5. Setup Latency Distribution Tags & Colors
        distVisibilityMap.clear();
        distColorMap.clear();
        for (JMeterDistributionItem item : data.getResponseTimeDistribution()) {
            String cat = item.getCategory();
            distVisibilityMap.put(cat, true);
            String col = item.getColor();
            if (col == null || col.isBlank()) col = "#38bdf8";
            else if ("yellow".equalsIgnoreCase(col)) col = "#eab308";
            else if ("orange".equalsIgnoreCase(col)) col = "#f97316";
            distColorMap.put(cat, col);
        }
        rebuildDistTags();
        updateDistributionChart();
    }

    private void updateRtOverTimeChartSeries() {
        if (chartSummaryRtOverTime == null || currentSummaryReportData == null) return;
        chartSummaryRtOverTime.getData().clear();

        List<JMeterChartSeries> allSeries = currentSummaryReportData.getResponseTimesOverTimeSeries();
        if (allSeries.isEmpty()) return;

        int tMin = spRtTimeMin != null && spRtTimeMin.getValue() != null ? spRtTimeMin.getValue() : 0;
        int tMax = spRtTimeMax != null && spRtTimeMax.getValue() != null ? spRtTimeMax.getValue() : maxRtElapsedSec;

        for (JMeterChartSeries cs : allSeries) {
            if (!Boolean.TRUE.equals(rtVisibilityMap.get(cs.getName()))) {
                continue; // Tag is filtered out
            }
            XYChart.Series<Number, Number> s = new XYChart.Series<>();
            s.setName(cs.getName());
            for (JMeterChartPoint pt : cs.getPoints()) {
                if (pt.getX() < tMin || pt.getX() > tMax) continue;
                s.getData().add(new XYChart.Data<>(pt.getX(), pt.getY()));
            }
            if (!s.getData().isEmpty()) {
                chartSummaryRtOverTime.getData().add(s);
                String color = rtColorMap.getOrDefault(cs.getName(), "#38bdf8");
                applySeriesColors(s, color);
                attachChartTooltips(s, "Avg: %.1f ms");
            }
        }
    }

    private void updateThroughputChartSeries() {
        if (chartSummaryThroughput == null || currentSummaryReportData == null) return;
        chartSummaryThroughput.getData().clear();

        int tMin = spTpTimeMin != null && spTpTimeMin.getValue() != null ? spTpTimeMin.getValue() : 0;
        int tMax = spTpTimeMax != null && spTpTimeMax.getValue() != null ? spTpTimeMax.getValue() : maxTpElapsedSec;

        boolean isTotal = cbThroughputMode == null || "Total TPS (Success vs Failure)".equals(cbThroughputMode.getValue());
        List<JMeterChartSeries> list = isTotal ? currentSummaryReportData.getTotalTpsSeries() : currentSummaryReportData.getThroughputSeries();
        if (list.isEmpty() && !isTotal) list = currentSummaryReportData.getTotalTpsSeries();

        Map<String, Boolean> vMap = isTotal ? tpTotalVisibilityMap : tpStepVisibilityMap;
        Map<String, String> cMap = isTotal ? tpTotalColorMap : tpStepColorMap;

        for (JMeterChartSeries cs : list) {
            if (!Boolean.TRUE.equals(vMap.get(cs.getName()))) {
                continue; // Tag is filtered out
            }
            XYChart.Series<Number, Number> s = new XYChart.Series<>();
            s.setName(cs.getName());
            for (JMeterChartPoint pt : cs.getPoints()) {
                if (pt.getX() < tMin || pt.getX() > tMax) continue;
                s.getData().add(new XYChart.Data<>(pt.getX(), pt.getY()));
            }
            if (!s.getData().isEmpty()) {
                chartSummaryThroughput.getData().add(s);
                String color = cMap.getOrDefault(cs.getName(), "#38bdf8");
                applySeriesColors(s, color);
                attachChartTooltips(s, "TPS: %.2f req/s");
            }
        }
    }

    private void updatePercentilesChartSeries() {
        if (chartSummaryPercentiles == null || currentSummaryReportData == null) return;
        chartSummaryPercentiles.getData().clear();

        List<JMeterChartSeries> allSeries = currentSummaryReportData.getResponseTimePercentilesSeries();
        if (allSeries.isEmpty()) return;

        double pMin = 0.0;
        double pMax = 100.0;
        String zoom = cbPctZoom != null ? cbPctZoom.getValue() : "Full Curve (0% - 100%)";
        if ("Tail Latency (90% - 100%)".equals(zoom)) {
            pMin = 90.0;
        } else if ("Extreme Tail (95% - 100%)".equals(zoom)) {
            pMin = 95.0;
        } else if ("Median to Max (50% - 100%)".equals(zoom)) {
            pMin = 50.0;
        }

        NumberAxis xAxis = (NumberAxis) chartSummaryPercentiles.getXAxis();
        if (xAxis != null) {
            xAxis.setAutoRanging(false);
            xAxis.setLowerBound(pMin);
            xAxis.setUpperBound(pMax);
            xAxis.setTickUnit(pMax - pMin <= 10 ? 1 : (pMax - pMin <= 50 ? 5 : 10));
        }

        for (JMeterChartSeries cs : allSeries) {
            if (!Boolean.TRUE.equals(pctVisibilityMap.get(cs.getName()))) {
                continue; // Tag is filtered out
            }
            XYChart.Series<Number, Number> s = new XYChart.Series<>();
            s.setName(cs.getName());
            List<JMeterChartPoint> pts = cs.getPoints();
            int step = Math.max(1, pts.size() / 100);
            for (int i = 0; i < pts.size(); i += step) {
                JMeterChartPoint pt = pts.get(i);
                if (pt.getX() >= pMin && pt.getX() <= pMax) {
                    s.getData().add(new XYChart.Data<>(pt.getX(), pt.getY()));
                }
            }
            if (!pts.isEmpty() && (pts.size() - 1) % step != 0) {
                JMeterChartPoint last = pts.get(pts.size() - 1);
                if (last.getX() >= pMin && last.getX() <= pMax) {
                    s.getData().add(new XYChart.Data<>(last.getX(), last.getY()));
                }
            }
            if (!s.getData().isEmpty()) {
                chartSummaryPercentiles.getData().add(s);
                String color = pctColorMap.getOrDefault(cs.getName(), "#38bdf8");
                applySeriesColors(s, color);
            }
        }
    }

    private void updateDistributionChart() {
        if (chartSummaryDistribution == null || currentSummaryReportData == null) return;
        chartSummaryDistribution.getData().clear();
        if (boxDistributionLegend != null) boxDistributionLegend.getChildren().clear();

        List<JMeterDistributionItem> items = currentSummaryReportData.getResponseTimeDistribution();
        if (items.isEmpty()) return;

        XYChart.Series<String, Number> series = new XYChart.Series<>();
        series.setName("Response Time SLA Breakdown");

        for (JMeterDistributionItem item : items) {
            if (!Boolean.TRUE.equals(distVisibilityMap.get(item.getCategory()))) {
                continue; // Tag filtered out
            }
            String orig = item.getCategory();
            String shortCat = orig;
            boolean isSatisfied = orig.contains("<=");
            boolean isTolerating = orig.contains("and <=");
            boolean isFrustrated = orig.contains("Requests having response time >") || orig.contains("> " + currentSummaryReportData.getApdexF());
            boolean isError = orig.toLowerCase().contains("error");

            if (isSatisfied) {
                shortCat = "<= " + currentSummaryReportData.getApdexT() + "ms\n(Satisfied)";
            } else if (isTolerating) {
                shortCat = currentSummaryReportData.getApdexT() + " - " + currentSummaryReportData.getApdexF() + "ms\n(Tolerating)";
            } else if (isFrustrated) {
                shortCat = "> " + currentSummaryReportData.getApdexF() + "ms\n(Frustrated)";
            } else if (isError) {
                shortCat = "Errors\n(Failed)";
            }

            XYChart.Data<String, Number> dataPt = new XYChart.Data<>(shortCat, item.getCount());
            String color = distColorMap.getOrDefault(orig, "#3b82f6");
            final String finalColor = color;
            dataPt.nodeProperty().addListener((obs, oldN, newN) -> {
                if (newN != null) {
                    newN.setStyle("-fx-bar-fill: " + finalColor + ";");
                }
            });
            series.getData().add(dataPt);

            if (boxDistributionLegend != null) {
                Label badge = new Label(String.format("%s: %,d (%.1f%%)",
                        item.getCategory().replaceAll("\\s+", " "), item.getCount(), item.getPercentage()));
                badge.setStyle(String.format(
                        "-fx-background-color: %s22; -fx-text-fill: %s; -fx-border-color: %s; -fx-border-radius: 4; -fx-background-radius: 4; -fx-padding: 3 8 3 8; -fx-font-size: 11px; -fx-font-weight: bold;",
                        finalColor, finalColor, finalColor));
                boxDistributionLegend.getChildren().add(badge);
            }
        }

        chartSummaryDistribution.getData().add(series);
    }

    private void attachChartTooltips(XYChart.Series<Number, Number> s, String format) {
        for (XYChart.Data<Number, Number> pt : s.getData()) {
            if (pt.getNode() != null) {
                Tooltip.install(pt.getNode(), new Tooltip(String.format("%s\nElapsed: %.0fs\n" + format,
                        s.getName(), pt.getXValue().doubleValue(), pt.getYValue().doubleValue())));
            }
            pt.nodeProperty().addListener((obs, oldN, newN) -> {
                if (newN != null) {
                    Tooltip.install(newN, new Tooltip(String.format("%s\nElapsed: %.0fs\n" + format,
                            s.getName(), pt.getXValue().doubleValue(), pt.getYValue().doubleValue())));
                }
            });
        }
    }

    private void handleLoadJMeterReport() {
        DirectoryChooser dirChooser = new DirectoryChooser();
        dirChooser.setTitle("Select JMeter HTML Report Folder (containing statistics.json)");
        File initialDir = new File("D:/Export/E-Commerce Load Test Suite_bundle/report/html-report");
        if (initialDir.exists()) {
            dirChooser.setInitialDirectory(initialDir.getParentFile() != null ? initialDir.getParentFile() : initialDir);
        }
        File selectedDir = dirChooser.showDialog(primaryStage);
        if (selectedDir != null) {
            JMeterReportData loaded = JMeterReportParser.parseReportDirectoryOrFile(selectedDir);
            if (loaded != null && (!loaded.getRows().isEmpty() || loaded.getTotalRow() != null)) {
                displayReportData(loaded);
                showAlert(Alert.AlertType.INFORMATION, "Report Loaded",
                        "Successfully loaded JMeter Report:\n" + selectedDir.getAbsolutePath());
            } else {
                showAlert(Alert.AlertType.WARNING, "Invalid Report Folder",
                        "Could not find statistics.json or valid report in:\n" + selectedDir.getAbsolutePath());
            }
        }
    }

    private void handleOpenHtmlReportInBrowser() {
        if (currentSummaryReportData == null || currentSummaryReportData.getHtmlReportFile() == null) {
            showAlert(Alert.AlertType.INFORMATION, "No HTML Dashboard", "No local index.html report is linked to the current summary.");
            return;
        }
        try {
            Desktop.getDesktop().browse(currentSummaryReportData.getHtmlReportFile().toURI());
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Open Browser Error", e.getMessage());
        }
    }
    private HBox buildSummaryKpiCards() {
        HBox box = new HBox(14);
        box.setFillHeight(true);

        // Card 1: Apdex
        VBox cardApdex = new VBox(6);
        cardApdex.setPadding(new Insets(12, 16, 12, 16));
        cardApdex.setStyle("-fx-background-color: #1e293b; -fx-background-radius: 8; -fx-border-color: #334155; -fx-border-radius: 8; -fx-border-width: 1;");
        HBox.setHgrow(cardApdex, Priority.ALWAYS);

        Label lblApdexHeader = new Label("APDEX (APPLICATION PERFORMANCE INDEX)");
        lblApdexHeader.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #94a3b8;");

        HBox apdexScoreBox = new HBox(10);
        apdexScoreBox.setAlignment(Pos.CENTER_LEFT);
        lblApdexScore = new Label("0.000");
        lblApdexScore.setStyle("-fx-font-size: 26px; -fx-font-weight: bold; -fx-text-fill: #38bdf8;");
        lblApdexRating = new Label("UNKNOWN");
        lblApdexRating.setStyle("-fx-background-color: #334155; -fx-text-fill: #94a3b8; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11px; -fx-font-weight: bold;");
        apdexScoreBox.getChildren().addAll(lblApdexScore, lblApdexRating);

        lblApdexDetails = new Label("Toleration T: 500ms  |  Frustration F: 1500ms");
        lblApdexDetails.setStyle("-fx-font-size: 11px; -fx-text-fill: #64748b;");

        cardApdex.getChildren().addAll(lblApdexHeader, apdexScoreBox, lblApdexDetails);

        // Card 2: Requests Summary
        VBox cardRequests = new VBox(6);
        cardRequests.setPadding(new Insets(12, 16, 12, 16));
        cardRequests.setStyle("-fx-background-color: #1e293b; -fx-background-radius: 8; -fx-border-color: #334155; -fx-border-radius: 8; -fx-border-width: 1;");
        HBox.setHgrow(cardRequests, Priority.ALWAYS);

        Label lblReqHeader = new Label("REQUESTS SUMMARY");
        lblReqHeader.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #94a3b8;");

        lblTotalSamples = new Label("0 Samples");
        lblTotalSamples.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #f8fafc;");

        HBox passFailBox = new HBox(12);
        passFailBox.setAlignment(Pos.CENTER_LEFT);
        lblPassCount = new Label("PASS: 0 (0.0%)");
        lblPassCount.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #34d399;");
        lblFailCount = new Label("FAIL: 0 (0.0%)");
        lblFailCount.setStyle("-fx-font-size: 12px; -fx-font-weight: bold; -fx-text-fill: #f87171;");
        passFailBox.getChildren().addAll(lblPassCount, lblFailCount);

        barPassRatio = new ProgressBar(1.0);
        barPassRatio.setMaxWidth(Double.MAX_VALUE);
        barPassRatio.setPrefHeight(6);
        barPassRatio.setStyle("-fx-accent: #10b981;");

        cardRequests.getChildren().addAll(lblReqHeader, lblTotalSamples, passFailBox, barPassRatio);

        // Card 3: Throughput & Latency
        VBox cardNetwork = new VBox(6);
        cardNetwork.setPadding(new Insets(12, 16, 12, 16));
        cardNetwork.setStyle("-fx-background-color: #1e293b; -fx-background-radius: 8; -fx-border-color: #334155; -fx-border-radius: 8; -fx-border-width: 1;");
        HBox.setHgrow(cardNetwork, Priority.ALWAYS);

        Label lblNetHeader = new Label("THROUGHPUT & NETWORK");
        lblNetHeader.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #94a3b8;");

        HBox tpsBox = new HBox(10);
        tpsBox.setAlignment(Pos.CENTER_LEFT);
        lblThroughput = new Label("0.00 req/s");
        lblThroughput.setStyle("-fx-font-size: 22px; -fx-font-weight: bold; -fx-text-fill: #38bdf8;");
        lblAvgLatency = new Label("Avg: 0.0 ms");
        lblAvgLatency.setStyle("-fx-font-size: 12px; -fx-text-fill: #cbd5e1;");
        tpsBox.getChildren().addAll(lblThroughput, lblAvgLatency);

        lblNetworkTransfer = new Label("Recv: 0.00 KB/s  |  Sent: 0.00 KB/s");
        lblNetworkTransfer.setStyle("-fx-font-size: 11px; -fx-text-fill: #94a3b8;");

        cardNetwork.getChildren().addAll(lblNetHeader, tpsBox, lblNetworkTransfer);

        box.getChildren().addAll(cardApdex, cardRequests, cardNetwork);
        return box;
    }

    private void setupJMeterTableColumns(TableView<JMeterSummaryRow> table) {
        // Group 1: Requests
        TableColumn<JMeterSummaryRow, String> grpRequests = new TableColumn<>("Requests");
        TableColumn<JMeterSummaryRow, String> colLabel = new TableColumn<>("Label");
        colLabel.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getLabel()));
        colLabel.setPrefWidth(240);
        colLabel.setStyle("-fx-alignment: CENTER-LEFT;");
        grpRequests.getColumns().add(colLabel);

        // Group 2: Executions
        TableColumn<JMeterSummaryRow, String> grpExecutions = new TableColumn<>("Executions");
        TableColumn<JMeterSummaryRow, String> colSamples = new TableColumn<>("# Samples");
        colSamples.setCellValueFactory(d -> new SimpleStringProperty(String.format("%,d", d.getValue().getSamples())));
        colSamples.setPrefWidth(85);
        colSamples.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colFail = new TableColumn<>("FAIL");
        colFail.setCellValueFactory(d -> new SimpleStringProperty(String.format("%,d", d.getValue().getFail())));
        colFail.setPrefWidth(70);
        colFail.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colErrorPct = new TableColumn<>("Error %");
        colErrorPct.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f%%", d.getValue().getErrorPct())));
        colErrorPct.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if ("0.00%".equals(item)) {
                        setStyle("-fx-text-fill: #34d399; -fx-alignment: CENTER; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #f87171; -fx-alignment: CENTER; -fx-font-weight: bold;");
                    }
                }
            }
        });
        colErrorPct.setPrefWidth(75);
        grpExecutions.getColumns().addAll(colSamples, colFail, colErrorPct);

        // Group 3: Response Times (ms)
        TableColumn<JMeterSummaryRow, String> grpTimes = new TableColumn<>("Response Times (ms)");
        TableColumn<JMeterSummaryRow, String> colAvg = new TableColumn<>("Average");
        colAvg.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getAverage())));
        colAvg.setPrefWidth(80);
        colAvg.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colMin = new TableColumn<>("Min");
        colMin.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getMin())));
        colMin.setPrefWidth(65);
        colMin.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colMax = new TableColumn<>("Max");
        colMax.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getMax())));
        colMax.setPrefWidth(70);
        colMax.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colMedian = new TableColumn<>("Median");
        colMedian.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getMedian())));
        colMedian.setPrefWidth(75);
        colMedian.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colP90 = new TableColumn<>("90th pct");
        colP90.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getP90())));
        colP90.setPrefWidth(75);
        colP90.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colP95 = new TableColumn<>("95th pct");
        colP95.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getP95())));
        colP95.setPrefWidth(75);
        colP95.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colP99 = new TableColumn<>("99th pct");
        colP99.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getP99())));
        colP99.setPrefWidth(75);
        colP99.setStyle("-fx-alignment: CENTER-RIGHT;");
        grpTimes.getColumns().addAll(colAvg, colMin, colMax, colMedian, colP90, colP95, colP99);

        // Group 4: Throughput
        TableColumn<JMeterSummaryRow, String> grpThroughput = new TableColumn<>("Throughput");
        TableColumn<JMeterSummaryRow, String> colTps = new TableColumn<>("Transactions/s");
        colTps.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getThroughput())));
        colTps.setPrefWidth(105);
        colTps.setStyle("-fx-alignment: CENTER-RIGHT;");
        grpThroughput.getColumns().add(colTps);

        // Group 5: Network (KB/sec)
        TableColumn<JMeterSummaryRow, String> grpNetwork = new TableColumn<>("Network (KB/sec)");
        TableColumn<JMeterSummaryRow, String> colRecv = new TableColumn<>("Received");
        colRecv.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getReceivedKBps())));
        colRecv.setPrefWidth(90);
        colRecv.setStyle("-fx-alignment: CENTER-RIGHT;");

        TableColumn<JMeterSummaryRow, String> colSent = new TableColumn<>("Sent");
        colSent.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getSentKBps())));
        colSent.setPrefWidth(85);
        colSent.setStyle("-fx-alignment: CENTER-RIGHT;");
        grpNetwork.getColumns().addAll(colRecv, colSent);

        table.getColumns().addAll(grpRequests, grpExecutions, grpTimes, grpThroughput, grpNetwork);

        // Highlight Total Row
        table.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(JMeterSummaryRow item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setStyle("");
                } else if (item.isTotal()) {
                    setStyle("-fx-background-color: #0f172a; -fx-font-weight: bold; -fx-border-color: #38bdf8 transparent #38bdf8 transparent; -fx-border-width: 2 0 2 0;");
                } else {
                    setStyle("");
                }
            }
        });
    }

    private void displayReportData(JMeterReportData data) {
        if (data == null) return;
        this.currentSummaryReportData = data;

        // 1. Apdex card
        if (lblApdexScore != null) {
            lblApdexScore.setText(String.format("%.3f", data.getApdexScore()));
            String rating = data.getApdexRating();
            lblApdexRating.setText(rating);
            if ("EXCELLENT".equalsIgnoreCase(rating)) {
                lblApdexScore.setStyle("-fx-text-fill: #10b981; -fx-font-size: 26px; -fx-font-weight: bold;");
                lblApdexRating.setStyle("-fx-background-color: #064e3b; -fx-text-fill: #34d399; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11px; -fx-font-weight: bold;");
            } else if ("GOOD".equalsIgnoreCase(rating)) {
                lblApdexScore.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 26px; -fx-font-weight: bold;");
                lblApdexRating.setStyle("-fx-background-color: #0c4a6e; -fx-text-fill: #7dd3fc; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11px; -fx-font-weight: bold;");
            } else if ("FAIR".equalsIgnoreCase(rating)) {
                lblApdexScore.setStyle("-fx-text-fill: #f59e0b; -fx-font-size: 26px; -fx-font-weight: bold;");
                lblApdexRating.setStyle("-fx-background-color: #451a03; -fx-text-fill: #fcd34d; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11px; -fx-font-weight: bold;");
            } else {
                lblApdexScore.setStyle("-fx-text-fill: #ef4444; -fx-font-size: 26px; -fx-font-weight: bold;");
                lblApdexRating.setStyle("-fx-background-color: #450a0a; -fx-text-fill: #f87171; -fx-padding: 3 8 3 8; -fx-background-radius: 4; -fx-font-size: 11px; -fx-font-weight: bold;");
            }
        }
        if (lblApdexDetails != null) {
            lblApdexDetails.setText(String.format("Toleration T: %dms  |  Frustration F: %dms", data.getApdexT(), data.getApdexF()));
        }

        // 2. Requests summary card
        long total = data.getTotalSamples();
        long pass = data.getTotalPass();
        long fail = data.getTotalFail();
        double passPct = data.getPassPct();
        double failPct = data.getFailPct();
        if (lblTotalSamples != null) {
            lblTotalSamples.setText(String.format("%,d Samples", total));
        }
        if (lblPassCount != null) {
            lblPassCount.setText(String.format("PASS: %,d (%.1f%%)", pass, passPct));
        }
        if (lblFailCount != null) {
            lblFailCount.setText(String.format("FAIL: %,d (%.1f%%)", fail, failPct));
        }
        if (barPassRatio != null) {
            barPassRatio.setProgress(total > 0 ? (double) pass / total : 1.0);
        }

        // 3. Network & Throughput card
        if (lblThroughput != null) {
            lblThroughput.setText(String.format("%.2f req/s", data.getOverallTps()));
        }
        if (lblAvgLatency != null) {
            lblAvgLatency.setText(String.format("Avg: %.1f ms", data.getAvgLatency()));
        }
        if (lblNetworkTransfer != null) {
            lblNetworkTransfer.setText(String.format("Recv: %.2f KB/s  |  Sent: %.2f KB/s",
                    data.getReceivedKBps(), data.getSentKBps()));
        }

        // 4. Source label
        if (lblReportSource != null) {
            lblReportSource.setText("Source: " + data.getReportSource());
        }

        // 5. Table rows
        jmeterSummaryList.clear();
        jmeterSummaryList.addAll(data.getRows());
        if (data.getTotalRow() != null) {
            jmeterSummaryList.add(data.getTotalRow());
        }

        // 6. Errors list
        jmeterErrorsList.clear();
        jmeterErrorsList.addAll(data.getErrorItems());

        // Update Performance Analytics Charts
        updateSummaryChartsFromData(data);
    }

    private void setupMetricsListeners() {
        metricsCollector.addRecordListener(record -> {
            Platform.runLater(() -> {
                allTestRecords.add(record);
                if (allTestRecords.size() > 50000) {
                    allTestRecords.remove(0);
                }
                liveRecordsList.add(record);
                if (liveRecordsList.size() > 5000) {
                    liveRecordsList.remove(0);
                }
                if (!filteredLiveRecords.isEmpty()) {
                    tblLiveLogs.scrollTo(filteredLiveRecords.size() - 1);
                }
            });
        });

        metricsCollector.addSnapshotListener(snap -> {
            Platform.runLater(() -> {
                // Update Progress Metric Tags
                if (tagActiveVU != null) tagActiveVU.setText("👥 " + snap.activeThreads + " VU");
                if (tagTotalRequests != null) tagTotalRequests.setText(String.format("📨 %,d reqs", snap.totalRequests));
                if (tagTotalBandwidth != null) tagTotalBandwidth.setText("🌐 " + formatBytes(snap.totalBytes));
                if (tagAvgBandwidth != null) tagAvgBandwidth.setText("📦 " + formatBytes(Math.round(snap.averageBytes)) + "/req");

                // Add data to Performance Graph (every second, prevents broken lines)
                long elapsed = snap.elapsedSeconds;
                if (elapsed != lastRecordedSecond) {
                    lastRecordedSecond = elapsed;
                    updatePerformanceGraph(snap);
                    refreshLiveSummary();
                    refreshSummaryReport();
                }

                // Update progress bar
                updateTestProgressBar(snap);
            });
        });
    }

    private void updateTestProgressBar(LiveMetricsSnapshot snap) {
        if (progressBar == null || currentProject == null) return;
        VUserConfig vuser = currentProject.getVuserConfig();
        if (vuser == null) return;

        double progress = 0.0;
        String detailText = "";
        String percentText = "0.0%";

        if (vuser.isDurationBased()) {
            long totalDuration = Math.max(1, vuser.getDurationSeconds());
            long elapsed = Math.min(totalDuration, snap.elapsedSeconds);
            long remaining = Math.max(0, totalDuration - elapsed);
            progress = Math.min(1.0, (double) elapsed / totalDuration);
            percentText = String.format("%.1f%%", progress * 100.0);
            detailText = String.format("Running (กำลังทดสอบ): %ds / %ds • เหลืออีก ~%ds (Total: %,d requests)",
                    elapsed, totalDuration, remaining, snap.totalRequests);
        } else {
            // Iterations / Loop based
            int totalSteps = countEnabledSteps(currentProject);
            int threads = Math.max(1, vuser.getThreadCount());
            int loops = Math.max(1, vuser.getLoopCount());
            long totalExpected = (long) totalSteps * threads * loops;

            if (totalExpected > 0) {
                progress = Math.min(1.0, (double) snap.totalRequests / totalExpected);
                percentText = String.format("%.1f%%", progress * 100.0);
                detailText = String.format("Running (กำลังทดสอบ): %,d / %,d requests • Loop: %d (Elapsed: %ds)",
                        snap.totalRequests, totalExpected, loops, snap.elapsedSeconds);
            } else {
                progress = -1; // indeterminate
                percentText = "";
                detailText = String.format("Running (กำลังทดสอบ): %,d requests (Elapsed: %ds)",
                        snap.totalRequests, snap.elapsedSeconds);
            }
        }

        progressBar.setProgress(progress);
        lblProgressPercent.setText(percentText);
        lblProgressDetail.setText(detailText);
    }

    private int countEnabledSteps(Project project) {
        if (project == null || project.getModules() == null) return 1;
        int count = 0;
        for (TestModule m : project.getModules()) {
            if (!m.isEnabled()) continue;
            for (TestCase c : m.getTestCases()) {
                if (!c.isEnabled()) continue;
                for (TestStep s : c.getSteps()) {
                    if (s.isEnabled()) count++;
                }
            }
        }
        return Math.max(1, count);
    }

    private void startLoadTest() {
        if (jmeterManager.isRunning()) {
            return;
        }

        // Commit the currently edited table cells before creating the JMeter plan.
        syncCurrentStepTablesToModel();
        syncVUserFromForm();

        // Switch to Live Monitor tab
        centerTabPane.getSelectionModel().select(2);

        // Reset monitor data
        allTestRecords.clear();
        clearTimelineSelection();
        liveRecordsList.clear();
        liveSummaryList.clear();
        jmeterSummaryList.clear();
        jmeterErrorsList.clear();
        perfHistory.clear();
        if (seriesVU != null) seriesVU.getData().clear();
        if (seriesLatency != null) seriesLatency.getData().clear();
        if (seriesTps != null) seriesTps.getData().clear();
        if (seriesFailure != null) seriesFailure.getData().clear();
        lastRecordedSecond = -1;
        currentMaxVU = currentProject != null && currentProject.getVuserConfig() != null 
                ? Math.max(10, currentProject.getVuserConfig().getThreadCount()) : 10.0;
        currentMaxLat = 250.0;
        currentMaxTps = 25.0;
        currentMaxFail = 100.0;
        updateRightAxisLabels();
        testStartTime = System.currentTimeMillis();

        if (tagActiveVU != null) tagActiveVU.setText("👥 0 VU");
        if (tagTotalRequests != null) tagTotalRequests.setText("📨 0 Requests");
        if (tagTotalBandwidth != null) tagTotalBandwidth.setText("🌐 0 B");
        if (tagAvgBandwidth != null) tagAvgBandwidth.setText("📦 0 B/req");

        if (progressBar != null) {
            progressBar.setProgress(0.0);
            lblProgressPercent.setText("0.0%");
            lblProgressDetail.setText("Starting test (กำลังเริ่มการทดสอบ)...");
        }

        btnRun.setDisable(true);
        btnStop.setDisable(false);
        statusPill.setText("● RUNNING");
        statusPill.getStyleClass().removeAll("status-pill-idle");
        statusPill.getStyleClass().add("status-pill-running");

        jmeterManager.runLoadTest(currentProject, metricsCollector, new JMeterEngineManager.ExecutionCallback() {
            @Override
            public void onTestStarted() {
                Platform.runLater(() -> {
                    statusPill.setText("● RUNNING");
                });
            }

            @Override
            public void onTestFinished(boolean wasCancelled) {
                Platform.runLater(() -> {
                    btnRun.setDisable(false);
                    btnStop.setDisable(true);
                    statusPill.setText(wasCancelled ? "● CANCELLED" : "● FINISHED");
                    statusPill.getStyleClass().removeAll("status-pill-running");
                    statusPill.getStyleClass().add("status-pill-idle");
                    if (progressBar != null) {
                        if (wasCancelled) {
                            lblProgressDetail.setText("Cancelled by user (หยุดการทดสอบโดยผู้ใช้)");
                        } else {
                            progressBar.setProgress(1.0);
                            lblProgressPercent.setText("100.0%");
                            lblProgressDetail.setText(String.format("Completed (เสร็จสิ้น): 100%% • รวมทั้งหมด %,d requests",
                                    liveRecordsList.size()));
                        }
                    }
                    refreshSummaryReport();
                });
            }

            @Override
            public void onError(Throwable t) {
                Platform.runLater(() -> {
                    btnRun.setDisable(false);
                    btnStop.setDisable(true);
                    statusPill.setText("● ERROR");
                    if (lblProgressDetail != null) {
                        lblProgressDetail.setText("Error occurred: " + t.getMessage());
                    }
                    showAlert(Alert.AlertType.ERROR, "Load Test Error", t.getMessage());
                });
            }
        });
    }

    private void stopLoadTest() {
        jmeterManager.stopTest(false);
        if (lblProgressDetail != null) {
            lblProgressDetail.setText("Stopping test (กำลังหยุด)...");
        }
    }

    private Map<String, Integer> getProjectStepOrderMap() {
        Map<String, Integer> map = new HashMap<>();
        if (currentProject == null || currentProject.getModules() == null) return map;
        int idx = 0;
        for (TestModule m : currentProject.getModules()) {
            if (m.getTestCases() == null) continue;
            for (TestCase tc : m.getTestCases()) {
                if (tc.getSteps() == null) continue;
                for (TestStep s : tc.getSteps()) {
                    String fullName = "[" + m.getName() + " > " + tc.getName() + "] " + s.getName();
                    map.put(fullName, idx++);
                    map.put(s.getName(), idx);
                }
            }
        }
        return map;
    }

    private void refreshLiveSummary() {
        liveSummaryList.clear();
        List<StepSummaryStat> list;
        if (timeFilterStartSec != null && timeFilterEndSec != null) {
            long minSec = Math.min(timeFilterStartSec, timeFilterEndSec);
            long maxSec = Math.max(timeFilterStartSec, timeFilterEndSec);
            Map<String, StepSummaryStat> filteredMap = new LinkedHashMap<>();
            for (SampleResultRecord r : allTestRecords) {
                long recSec = r.getTimestamp() / 1000;
                if (recSec >= minSec && recSec <= maxSec) {
                    filteredMap.computeIfAbsent(r.getSampleLabel(), StepSummaryStat::new).recordSample(r);
                }
            }
            list = new ArrayList<>(filteredMap.values());
        } else {
            list = new ArrayList<>(metricsCollector.getStepSummaries());
        }
        Map<String, Integer> orderMap = getProjectStepOrderMap();
        list.sort(Comparator.comparingInt(s -> orderMap.getOrDefault(s.getStepName(), Integer.MAX_VALUE)));
        liveSummaryList.addAll(list);
    }

    private void refreshSummaryReport() {
        refreshLiveSummary();
        if (metricsCollector != null && metricsCollector.getTotalRequests() > 0) {
            JMeterReportData liveData = JMeterReportParser.fromLiveCollector(metricsCollector, getProjectStepOrderMap());
            displayReportData(liveData);
        } else if (currentSummaryReportData != null && !"Live Test Execution".equals(currentSummaryReportData.getReportSource())) {
            displayReportData(currentSummaryReportData);
        } else {
            File defaultExported = new File("D:/Export/E-Commerce Load Test Suite_bundle/report/html-report");
            if (defaultExported.exists()) {
                JMeterReportData expData = JMeterReportParser.parseReportDirectoryOrFile(defaultExported);
                if (expData != null) {
                    displayReportData(expData);
                    return;
                }
            }
            displayReportData(new JMeterReportData());
        }
    }

    private void exportLiveSummaryCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Live Monitor CSV");
        chooser.setInitialFileName("live_monitor_summary_" + System.currentTimeMillis() + ".csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"));
        File file = chooser.showSaveDialog(primaryStage);
        if (file != null) {
            try (FileWriter writer = new FileWriter(file)) {
                writer.write("Step Name,Samples,Failed,Error %,Avg ms,Min ms,Max ms,90th % ms,95th % ms,Throughput req/s\n");
                for (StepSummaryStat s : liveSummaryList) {
                    writer.write(String.format("\"%s\",%d,%d,%.2f,%.1f,%d,%d,%d,%d,%.2f\n",
                            s.getStepName(), s.getCount(), s.getFailCount(), s.getErrorPercentage(),
                            s.getAverageResponseTime(), s.getMinResponseTime(), s.getMaxResponseTime(),
                            s.getP90(), s.getP95(), s.getThroughput()));
                }
                showAlert(Alert.AlertType.INFORMATION, "Export Successful", "Report saved to: " + file.getAbsolutePath());
            } catch (Exception e) {
                showAlert(Alert.AlertType.ERROR, "Export Failed", e.getMessage());
            }
        }
    }

    private void exportReportCsv() {
        if (jmeterSummaryList.isEmpty() && currentSummaryReportData == null) {
            showAlert(Alert.AlertType.WARNING, "No Data", "No summary report data available to export.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save JMeter Summary Report CSV");
        chooser.setInitialFileName("jmeter_summary_report_" + System.currentTimeMillis() + ".csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"));
        File file = chooser.showSaveDialog(primaryStage);
        if (file != null) {
            try (FileWriter writer = new FileWriter(file)) {
                writer.write("Label,# Samples,FAIL,Error %,Average,Min,Max,Median,90th pct,95th pct,99th pct,Transactions/s,Received KB/s,Sent KB/s\n");
                for (JMeterSummaryRow r : jmeterSummaryList) {
                    writer.write(String.format("\"%s\",%d,%d,%.2f,%.2f,%d,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f\n",
                            r.getLabel(), r.getSamples(), r.getFail(), r.getErrorPct(),
                            r.getAverage(), r.getMin(), r.getMax(), r.getMedian(),
                            r.getP90(), r.getP95(), r.getP99(),
                            r.getThroughput(), r.getReceivedKBps(), r.getSentKBps()));
                }
                showAlert(Alert.AlertType.INFORMATION, "Export Successful", "CSV Report saved to:\n" + file.getAbsolutePath());
            } catch (Exception e) {
                showAlert(Alert.AlertType.ERROR, "Export Failed", e.getMessage());
            }
        }
    }

    private void exportReportPdf() {
        if (jmeterSummaryList.isEmpty() && currentSummaryReportData == null) {
            showAlert(Alert.AlertType.WARNING, "No Data", "No summary report data available to export.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Summary Report PDF");
        chooser.setInitialFileName("jmeter_summary_report_" + System.currentTimeMillis() + ".pdf");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF Documents (*.pdf)", "*.pdf"));
        File file = chooser.showSaveDialog(primaryStage);
        if (file != null) {
            try {
                // Capture active chart snapshot if available
                BufferedImage chartImg = null;
                Node targetNode = chartSummaryRtOverTime;
                if (targetNode != null && targetNode.getScene() != null) {
                    try {
                        SnapshotParameters params = new SnapshotParameters();
                        params.setFill(Color.web("#0f172a"));
                        WritableImage fxImg = targetNode.snapshot(params, null);
                        int w = (int) fxImg.getWidth();
                        int h = (int) fxImg.getHeight();
                        chartImg = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                        int[] buf = new int[w * h];
                        fxImg.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbInstance(), buf, 0, w);
                        chartImg.setRGB(0, 0, w, h, buf, 0, w);
                    } catch (Exception ex) {
                        // Chart snapshot fallback
                    }
                }

                PdfReportExporter.exportToPdf(file, currentSummaryReportData, jmeterSummaryList, chartImg);
                showAlert(Alert.AlertType.INFORMATION, "Export Successful", "PDF Report saved successfully:\n" + file.getAbsolutePath());
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Export Failed", "Error exporting PDF: " + ex.getMessage());
            }
        }
    }

    private void exportHtmlReportZip() {
        if (jmeterSummaryList.isEmpty() && currentSummaryReportData == null) {
            showAlert(Alert.AlertType.WARNING, "No Data", "No summary report data available to export.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save HTML Report (ZIP Archive)");
        chooser.setInitialFileName("jmeter_html_report_" + System.currentTimeMillis() + ".zip");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("ZIP Archives (*.zip)", "*.zip"));
        File file = chooser.showSaveDialog(primaryStage);
        if (file != null) {
            try {
                File defaultReportDir = new File("D:/Export/E-Commerce Load Test Suite_bundle/report/html-report");
                HtmlReportZipExporter.exportToZip(file, currentSummaryReportData, jmeterSummaryList, defaultReportDir);
                showAlert(Alert.AlertType.INFORMATION, "Export Successful", "HTML Report (ZIP) saved successfully:\n" + file.getAbsolutePath());
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Export Failed", "Error exporting HTML ZIP: " + ex.getMessage());
            }
        }
    }

    private void refreshProjectTree() {
        Object currentlySelected = projectTreeView != null && projectTreeView.getSelectionModel().getSelectedItem() != null
                ? projectTreeView.getSelectionModel().getSelectedItem().getValue() : null;

        TreeItem<Object> rootItem = new TreeItem<>(currentProject.getName());
        rootItem.setExpanded(true);

        for (TestModule module : currentProject.getModules()) {
            TreeItem<Object> modItem = new TreeItem<>(module);
            modItem.setExpanded(true);

            for (TestCase tc : module.getTestCases()) {
                TreeItem<Object> caseItem = new TreeItem<>(tc);
                caseItem.setExpanded(true);

                for (TestStep step : tc.getSteps()) {
                    TreeItem<Object> stepItem = new TreeItem<>(step);
                    caseItem.getChildren().add(stepItem);
                }
                modItem.getChildren().add(caseItem);
            }
            rootItem.getChildren().add(modItem);
        }

        projectTreeView.setRoot(rootItem);
        projectTreeView.setShowRoot(true);

        if (currentlySelected != null) {
            selectTreeItem(currentlySelected);
        }
    }

    private void loadStepToEditor(TestStep step) {
        if (btnStepParentCase != null) {
            btnStepParentCase.setText(selectedTestCase != null ? "📋 " + selectedTestCase.getName() : "📋 Test Case");
        }
        if (lblStepCurrentBadge != null) {
            lblStepCurrentBadge.setText("📝 " + step.getName());
        }

        txtStepName.setText(step.getName());
        chkStepEnabled.setSelected(step.isEnabled());
        txtDelayMs.setText(String.valueOf(step.getDelayMs()));

        HttpRequestConfig req = step.getRequest();
        cmbMethod.setValue(req.getMethod());
        txtUrl.setText(req.getUrl());

        tblHeaders.setItems(FXCollections.observableArrayList(req.getHeaders()));
        tblParams.setItems(FXCollections.observableArrayList(req.getQueryParams()));
        if (tblPathVars != null) {
            tblPathVars.setItems(FXCollections.observableArrayList(req.getPathVariables()));
            syncPathVariablesFromUrl(req.getUrl());
        }

        cmbBodyType.setValue(req.getBodyType());
        txtBodyContent.setText(req.getBody() != null ? req.getBody() : "");

        tblExtractors.setItems(FXCollections.observableArrayList(step.getExtractors()));
        if (txtPostScript != null) {
            txtPostScript.setText(step.getPostScript() != null ? step.getPostScript() : "");
        }
        tblAssertions.setItems(FXCollections.observableArrayList(step.getAssertions()));
        updateEnvironmentButtonText();
    }

    private void updateTestModeDescription(String mode) {
        if (lblTestModeDesc == null) return;
        if (mode == null || mode.startsWith("0")) {
            lblTestModeDesc.setText("🛠️ Custom Mode: กำหนดจำนวนผู้ใช้ (Virtual Users), Ramp-up และระยะเวลา/รอบการทดสอบตามที่คุณต้องการได้อย่างอิสระ");
        } else if (mode.startsWith("1")) {
            lblTestModeDesc.setText("⚡ Smoke Test: ยิงโหลดขั้นต่ำ (2 Users, Ramp-up 1s, 1 รอบ) เพื่อตรวจสอบว่า API และ Flow ทั้งหมดทำงานได้ถูกต้อง ไม่มีข้อผิดพลาดก่อนทดสอบจริง");
        } else if (mode.startsWith("2")) {
            lblTestModeDesc.setText("📈 Average Load Test: จำลองการใช้งานตามสภาวะปกติ (50 Users, Ramp-up 20s, ระยะเวลา 180s) เพื่อวัดค่า Latency และ Throughput (TPS) มาตรฐาน");
        } else if (mode.startsWith("3")) {
            lblTestModeDesc.setText("🚀 Spike Test: จำลองการมีผู้ใช้แห่เข้าสู่ระบบพร้อมกันฉับพลัน (200 Users, Ramp-up 2s, ระยะเวลา 60s) เพื่อดูการรับมือทราฟฟิกกระชากและความเสถียร");
        } else if (mode.startsWith("4")) {
            lblTestModeDesc.setText("💥 Stress Test: ยิงโหลดสูงกว่าปกติเพื่อหาขีดจำกัดสูงสุดและจุดคอขวด (300 Users, Ramp-up 60s, ระยะเวลา 300s) และดูพฤติกรรมเมื่อระบบรับโหลดเกินพิกัด");
        } else if (mode.startsWith("5")) {
            lblTestModeDesc.setText("⏱️ Soak / Endurance Test: จำลองโหลดต่อเนื่องเป็นเวลานาน (50 Users, Ramp-up 30s, ระยะเวลา 1800s / 30 นาที) เพื่อตรวจหาการสะสม Resource หรือ Memory Leak");
        } else {
            lblTestModeDesc.setText("🛠️ Custom Mode: กำหนดจำนวนผู้ใช้ (Virtual Users), Ramp-up และระยะเวลา/รอบการทดสอบตามที่คุณต้องการได้อย่างอิสระ");
        }
    }

    private void onTestModeSelected(String mode) {
        if (mode == null || isUpdatingTestMode) return;
        updateTestModeDescription(mode);
        currentProject.getVuserConfig().setTestMode(mode);

        if (mode.startsWith("0")) {
            return;
        }

        isUpdatingTestMode = true;
        try {
            if (mode.startsWith("1")) {
                // Smoke Test
                txtThreadCount.setText("2");
                txtRampUp.setText("1");
                rdoIterations.setSelected(true);
                txtLoopCount.setText("1");
                txtLoopCount.setDisable(false);
                txtDuration.setDisable(true);
                currentProject.getVuserConfig().setThreadCount(2);
                currentProject.getVuserConfig().setRampUpSeconds(1);
                currentProject.getVuserConfig().setDurationBased(false);
                currentProject.getVuserConfig().setLoopCount(1);
            } else if (mode.startsWith("2")) {
                // Average Load Test
                txtThreadCount.setText("50");
                txtRampUp.setText("20");
                rdoDuration.setSelected(true);
                txtDuration.setText("180");
                txtDuration.setDisable(false);
                txtLoopCount.setDisable(true);
                currentProject.getVuserConfig().setThreadCount(50);
                currentProject.getVuserConfig().setRampUpSeconds(20);
                currentProject.getVuserConfig().setDurationBased(true);
                currentProject.getVuserConfig().setDurationSeconds(180);
            } else if (mode.startsWith("3")) {
                // Spike Test
                txtThreadCount.setText("200");
                txtRampUp.setText("2");
                rdoDuration.setSelected(true);
                txtDuration.setText("60");
                txtDuration.setDisable(false);
                txtLoopCount.setDisable(true);
                currentProject.getVuserConfig().setThreadCount(200);
                currentProject.getVuserConfig().setRampUpSeconds(2);
                currentProject.getVuserConfig().setDurationBased(true);
                currentProject.getVuserConfig().setDurationSeconds(60);
            } else if (mode.startsWith("4")) {
                // Stress Test
                txtThreadCount.setText("300");
                txtRampUp.setText("60");
                rdoDuration.setSelected(true);
                txtDuration.setText("300");
                txtDuration.setDisable(false);
                txtLoopCount.setDisable(true);
                currentProject.getVuserConfig().setThreadCount(300);
                currentProject.getVuserConfig().setRampUpSeconds(60);
                currentProject.getVuserConfig().setDurationBased(true);
                currentProject.getVuserConfig().setDurationSeconds(300);
            } else if (mode.startsWith("5")) {
                // Soak / Endurance Test
                txtThreadCount.setText("50");
                txtRampUp.setText("30");
                rdoDuration.setSelected(true);
                txtDuration.setText("1800");
                txtDuration.setDisable(false);
                txtLoopCount.setDisable(true);
                currentProject.getVuserConfig().setThreadCount(50);
                currentProject.getVuserConfig().setRampUpSeconds(30);
                currentProject.getVuserConfig().setDurationBased(true);
                currentProject.getVuserConfig().setDurationSeconds(1800);
            }
        } finally {
            isUpdatingTestMode = false;
        }
    }

    private void switchToCustomMode() {
        if (isUpdatingTestMode || cmbTestMode == null) return;
        isUpdatingTestMode = true;
        try {
            String customOption = cmbTestMode.getItems().get(0);
            cmbTestMode.setValue(customOption);
            updateTestModeDescription(customOption);
            currentProject.getVuserConfig().setTestMode(customOption);
        } finally {
            isUpdatingTestMode = false;
        }
    }

    private void loadVUserToForm() {
        if (currentProject == null) return;
        if (currentProject.getVuserConfig() == null) {
            currentProject.setVuserConfig(new VUserConfig());
        }
        VUserConfig cfg = currentProject.getVuserConfig();
        isLoadingVUserForm = true;
        isUpdatingTestMode = true;
        try {
            if (txtThreadCount != null) txtThreadCount.setText(String.valueOf(cfg.getThreadCount()));
            if (txtRampUp != null) txtRampUp.setText(String.valueOf(cfg.getRampUpSeconds()));
            if (rdoIterations != null) rdoIterations.setSelected(!cfg.isDurationBased());
            if (rdoDuration != null) rdoDuration.setSelected(cfg.isDurationBased());
            if (txtLoopCount != null) txtLoopCount.setText(String.valueOf(cfg.getLoopCount()));
            if (txtDuration != null) txtDuration.setText(String.valueOf(cfg.getDurationSeconds()));
            if (txtDuration != null) txtDuration.setDisable(!cfg.isDurationBased());
            if (txtLoopCount != null) txtLoopCount.setDisable(cfg.isDurationBased());

            if (cmbTestMode != null && cmbTestMode.getItems() != null && !cmbTestMode.getItems().isEmpty()) {
                String savedMode = cfg.getTestMode();
                String matched = cmbTestMode.getItems().get(0);
                for (String item : cmbTestMode.getItems()) {
                    if (savedMode != null && !savedMode.isEmpty() && item.startsWith(savedMode.substring(0, Math.min(2, savedMode.length())))) {
                        matched = item;
                        break;
                    }
                }
                cmbTestMode.setValue(matched);
                updateTestModeDescription(matched);
            }

            if (chkUseCsv != null) chkUseCsv.setSelected(cfg.isUseCsvData());
            if (txtCsvPath != null) txtCsvPath.setText(cfg.getCsvFilePath() != null ? cfg.getCsvFilePath() : "");
            if (txtCsvVariables != null) txtCsvVariables.setText(cfg.getCsvVariableNames() != null ? cfg.getCsvVariableNames() : "");
            if (cmbDelimiter != null) cmbDelimiter.setValue(cfg.getCsvDelimiter());
            if (chkRecycleEof != null) chkRecycleEof.setSelected(cfg.isRecycleOnEOF());
            if (chkStopThreadEof != null) chkStopThreadEof.setSelected(cfg.isStopThreadOnEOF());

            if (cfg.getCsvFilePath() != null && !cfg.getCsvFilePath().isEmpty()) {
                File csvFile = new File(cfg.getCsvFilePath());
                if (csvFile.exists()) {
                    loadCsvPreview(csvFile, cfg.getCsvDelimiter());
                }
            }
        } finally {
            isUpdatingTestMode = false;
            isLoadingVUserForm = false;
        }
    }

    private void syncVUserFromForm() {
        if (currentProject == null) return;
        if (currentProject.getVuserConfig() == null) {
            currentProject.setVuserConfig(new VUserConfig());
        }
        VUserConfig cfg = currentProject.getVuserConfig();
        if (chkUseCsv != null) cfg.setUseCsvData(chkUseCsv.isSelected());
        if (txtCsvPath != null && txtCsvPath.getText() != null) cfg.setCsvFilePath(txtCsvPath.getText().trim());
        if (txtCsvVariables != null && txtCsvVariables.getText() != null) cfg.setCsvVariableNames(txtCsvVariables.getText().trim());
        if (cmbDelimiter != null && cmbDelimiter.getValue() != null) cfg.setCsvDelimiter(cmbDelimiter.getValue());
        if (chkRecycleEof != null) cfg.setRecycleOnEOF(chkRecycleEof.isSelected());
        if (chkStopThreadEof != null) cfg.setStopThreadOnEOF(chkStopThreadEof.isSelected());
        if (rdoDuration != null) cfg.setDurationBased(rdoDuration.isSelected());
        if (txtThreadCount != null && !txtThreadCount.getText().isBlank()) {
            try { cfg.setThreadCount(Integer.parseInt(txtThreadCount.getText().replaceAll("[^0-9]", ""))); } catch (Exception ignored) {}
        }
        if (txtRampUp != null && !txtRampUp.getText().isBlank()) {
            try { cfg.setRampUpSeconds(Integer.parseInt(txtRampUp.getText().replaceAll("[^0-9]", ""))); } catch (Exception ignored) {}
        }
        if (txtLoopCount != null && !txtLoopCount.getText().isBlank()) {
            try { cfg.setLoopCount(Integer.parseInt(txtLoopCount.getText().replaceAll("[^0-9]", ""))); } catch (Exception ignored) {}
        }
        if (txtDuration != null && !txtDuration.getText().isBlank()) {
            try { cfg.setDurationSeconds(Integer.parseInt(txtDuration.getText().replaceAll("[^0-9]", ""))); } catch (Exception ignored) {}
        }
        if (cmbTestMode != null && cmbTestMode.getValue() != null) {
            cfg.setTestMode(cmbTestMode.getValue());
        }
    }

    private void autoSaveProjectSilently() {
        if (isLoadingVUserForm) return;
        syncVUserFromForm();
        try {
            ProjectStorage.saveSystemProject(currentProject);
        } catch (Exception ignored) {
        }
    }

    private void loadCsvPreview(File file, String delimiter) {
        if (!file.exists()) return;
        try {
            CsvHelper.CsvPreviewData data = CsvHelper.loadPreview(file, delimiter, 50);
            tblCsvPreview.getColumns().clear();
            tblCsvPreview.getItems().clear();

            for (int i = 0; i < data.getHeaders().size(); i++) {
                final int colIdx = i;
                TableColumn<ObservableList<String>, String> col = new TableColumn<>(data.getHeaders().get(i));
                col.setCellValueFactory(param -> {
                    ObservableList<String> row = param.getValue();
                    return new SimpleStringProperty(colIdx < row.size() ? row.get(colIdx) : "");
                });
                col.setPrefWidth(120);
                tblCsvPreview.getColumns().add(col);
            }

            for (List<String> row : data.getRows()) {
                tblCsvPreview.getItems().add(FXCollections.observableArrayList(row));
            }

            // Auto fill variable names if empty
            if (txtCsvVariables.getText() == null || txtCsvVariables.getText().trim().isEmpty()) {
                String headersJoined = String.join(",", data.getHeaders());
                txtCsvVariables.setText(headersJoined);
                if (currentProject != null && currentProject.getVuserConfig() != null) {
                    currentProject.getVuserConfig().setCsvVariableNames(headersJoined);
                }
            }
        } catch (Exception e) {
            showAlert(Alert.AlertType.WARNING, "CSV Preview Warning", "Could not preview CSV: " + e.getMessage());
        }
    }

    private void handleSaveProject() {
        syncCurrentStepTablesToModel();
        syncVUserFromForm();
        try {
            ProjectStorage.saveSystemProject(currentProject);
            showAlert(Alert.AlertType.INFORMATION, "Saved", "Project and all test cases saved to system storage:\n"
                    + ProjectStorage.getSystemProjectFile().getAbsolutePath());
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Save Failed", e.getMessage());
        }
    }

    public void handleCloseRequest(WindowEvent event) {
        syncCurrentStepTablesToModel();
        syncVUserFromForm();
        try {
            ProjectStorage.saveSystemProject(currentProject);
        } catch (Exception e) {
            event.consume();
            showAlert(Alert.AlertType.ERROR, "Auto Save Failed", e.getMessage());
        }
    }

    private void handleSaveCase() {
        syncCurrentStepTablesToModel();
        TestCase testCase = getSelectedTestCase();
        if (testCase == null) {
            showAlert(Alert.AlertType.INFORMATION, "Save Case", "Select a test case or one of its steps first.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Test Case");
        chooser.setInitialFileName(safeFileName(testCase.getName()) + ".json");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Test Case JSON", "*.json"));
        File file = chooser.showSaveDialog(primaryStage);
        if (file == null) return;

        try {
            ProjectStorage.saveTestCase(testCase, file);
            showAlert(Alert.AlertType.INFORMATION, "Case Saved", "Saved test case to: " + file.getAbsolutePath());
        } catch (Exception ex) {
            showAlert(Alert.AlertType.ERROR, "Save Case Failed", ex.getMessage());
        }
    }

    private TestCase getSelectedTestCase() {
        if (projectTreeView == null) return null;
        TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
        if (selected == null) return null;
        if (selected.getValue() instanceof TestCase testCase) return testCase;
        if (selected.getValue() instanceof TestStep step) return findCaseContainingStep(step);
        return null;
    }

    private String safeFileName(String name) {
        String safe = name == null || name.isBlank() ? "test-case" : name;
        return safe.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private void handleOpenProject() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open Load Test Project");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("EchoLoad Project (*.json)", "*.json"));
        File file = chooser.showOpenDialog(primaryStage);
        if (file != null) {
            try {
                currentProject = ProjectStorage.loadProject(file);
                ensureEnvironmentProfiles();
                updateEnvironmentButtonText();
                refreshProjectTree();
                loadVUserToForm();
                showAlert(Alert.AlertType.INFORMATION, "Project Loaded", "Loaded project: " + currentProject.getName());
            } catch (Exception e) {
                showAlert(Alert.AlertType.ERROR, "Load Failed", e.getMessage());
            }
        }
    }

    private void handleExportJMeterZip() {
        syncCurrentStepTablesToModel();
        syncVUserFromForm();
        if (currentProject == null) {
            showAlert(Alert.AlertType.WARNING, "Export Warning", "No project loaded to export.");
            return;
        }

        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export JMeter Test Plan & Run Package (ZIP)");
        String baseName = currentProject.getName() != null && !currentProject.getName().isBlank()
                ? safeFileName(currentProject.getName())
                : "jmeter_load_test";
        chooser.setInitialFileName(baseName + "_bundle.zip");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("ZIP Archive (*.zip)", "*.zip"));

        File targetFile = chooser.showSaveDialog(primaryStage);
        if (targetFile == null) {
            return;
        }

        try {
            jmeterManager.exportProjectToZip(currentProject, targetFile);
            showAlert(Alert.AlertType.INFORMATION, "Export Successful",
                    "JMeter bundle exported successfully to:\n" + targetFile.getAbsolutePath() +
                    "\n\nInside the ZIP:\n" +
                    "- " + baseName + ".jmx (JMeter Test Plan XML)\n" +
                    "- CSV data files (if configured)\n" +
                    "- run.bat & run.sh (CLI test runners with HTML report generator)\n" +
                    "- README.md (Instructions to run in GUI / CLI)\n" +
                    "- " + baseName + ".json (EchoLoad Project Backup)");
        } catch (Exception ex) {
            showAlert(Alert.AlertType.ERROR, "Export Failed", "Error exporting JMeter package: " + ex.getMessage());
        }
    }

    private void ensureEnvironmentProfiles() {
        if (currentProject.getEnvironments() == null) {
            currentProject.setEnvironments(new ArrayList<>());
        }
        if (currentProject.getEnvironments().isEmpty()) {
            EnvironmentProfile profile = new EnvironmentProfile("Default",
                    currentProject.getBaseUrl() == null ? "" : currentProject.getBaseUrl());
            currentProject.getEnvironments().add(profile);
            currentProject.setActiveEnvironment(profile.getName());
        }
        for (EnvironmentProfile profile : currentProject.getEnvironments()) {
            if (profile.getVariables() == null) profile.setVariables(new ArrayList<>());
        }
        if (currentProject.getActiveEnvironment() == null || currentProject.getActiveEnvironment().isBlank()
                || findEnvironment(currentProject.getActiveEnvironment()) == null) {
            currentProject.setActiveEnvironment(currentProject.getEnvironments().get(0).getName());
        }
        EnvironmentProfile active = findEnvironment(currentProject.getActiveEnvironment());
        if (active != null) currentProject.setBaseUrl(active.getBaseUrl());
        updateEnvironmentButtonText();
    }

    private EnvironmentProfile findEnvironment(String name) {
        if (name == null || currentProject.getEnvironments() == null) return null;
        return currentProject.getEnvironments().stream()
                .filter(profile -> name.equals(profile.getName()))
                .findFirst().orElse(null);
    }

    private void showEnvironmentDialog() {
        ensureEnvironmentProfiles();
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(primaryStage);
        if (primaryStage != null && primaryStage.getScene() != null) {
            dialog.getDialogPane().getStylesheets().addAll(primaryStage.getScene().getStylesheets());
        }
        dialog.setTitle("Environment Settings");
        dialog.setHeaderText("Select Base URL and variables for Test Request / Load Test");

        ComboBox<EnvironmentProfile> profiles = new ComboBox<>(FXCollections.observableArrayList(currentProject.getEnvironments()));
        profiles.setMaxWidth(Double.MAX_VALUE);
        profiles.setValue(findEnvironment(currentProject.getActiveEnvironment()));

        TextField txtName = new TextField();
        TextField txtBaseUrl = new TextField();
        HBox.setHgrow(txtName, Priority.ALWAYS);
        HBox.setHgrow(txtBaseUrl, Priority.ALWAYS);

        TableView<KeyValuePair> variables = new TableView<>();
        variables.setEditable(true);
        VBox.setVgrow(variables, Priority.ALWAYS);

        TableColumn<KeyValuePair, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(cell -> new SimpleBooleanProperty(cell.getValue().isEnabled()));
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(45);

        TableColumn<KeyValuePair, String> keyColumn = new TableColumn<>("Variable");
        keyColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getKey()));
        keyColumn.setCellFactory(column -> commitOnFocusLostCell());
        keyColumn.setOnEditCommit(event -> event.getRowValue().setKey(event.getNewValue()));
        keyColumn.setPrefWidth(220);

        TableColumn<KeyValuePair, String> valueColumn = new TableColumn<>("Value");
        valueColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().getValue()));
        valueColumn.setCellFactory(column -> commitOnFocusLostCell());
        valueColumn.setOnEditCommit(event -> event.getRowValue().setValue(event.getNewValue()));
        valueColumn.setPrefWidth(380);

        variables.getColumns().addAll(colEn, keyColumn, valueColumn);

        final boolean[] isUpdatingCombo = {false};

        Consumer<EnvironmentProfile> saveCurrentFormToProfile = (profile) -> {
            if (profile == null) return;
            variables.edit(-1, null);
            String name = txtName.getText() == null ? "" : txtName.getText().trim();
            if (!name.isEmpty()) {
                profile.setName(name);
            }
            profile.setBaseUrl(txtBaseUrl.getText() == null ? "" : txtBaseUrl.getText().trim());
            profile.setVariables(new ArrayList<>(variables.getItems()));
        };

        Consumer<EnvironmentProfile> loadProfile = (profile) -> {
            if (profile == null) return;
            txtName.setText(profile.getName());
            txtBaseUrl.setText(profile.getBaseUrl() == null ? "" : profile.getBaseUrl());
            variables.setItems(FXCollections.observableArrayList(profile.getVariables() != null ? profile.getVariables() : new ArrayList<>()));
        };

        profiles.valueProperty().addListener((obs, oldValue, newValue) -> {
            if (isUpdatingCombo[0]) return;
            if (oldValue != null) {
                saveCurrentFormToProfile.accept(oldValue);
            }
            if (newValue != null) {
                loadProfile.accept(newValue);
            }
        });

        if (profiles.getValue() != null) {
            loadProfile.accept(profiles.getValue());
        }

        Button btnNew = new Button("+ New");
        btnNew.getStyleClass().add("btn-action-small");
        btnNew.setOnAction(event -> {
            saveCurrentFormToProfile.accept(profiles.getValue());
            EnvironmentProfile profile = new EnvironmentProfile("New Environment", "http://localhost:3333");
            currentProject.getEnvironments().add(profile);
            isUpdatingCombo[0] = true;
            profiles.setItems(FXCollections.observableArrayList(currentProject.getEnvironments()));
            profiles.setValue(profile);
            isUpdatingCombo[0] = false;
            loadProfile.accept(profile);
        });

        Button btnSaveProfile = new Button("💾 บันทึก Env");
        btnSaveProfile.getStyleClass().add("btn-action-small");
        btnSaveProfile.setOnAction(event -> {
            EnvironmentProfile profile = profiles.getValue();
            if (profile == null) return;
            saveCurrentFormToProfile.accept(profile);
            currentProject.setActiveEnvironment(profile.getName());
            currentProject.setBaseUrl(profile.getBaseUrl());
            updateEnvironmentButtonText();
            isUpdatingCombo[0] = true;
            int selIdx = profiles.getSelectionModel().getSelectedIndex();
            profiles.setItems(FXCollections.observableArrayList(currentProject.getEnvironments()));
            if (selIdx >= 0 && selIdx < profiles.getItems().size()) {
                profiles.getSelectionModel().select(selIdx);
            }
            isUpdatingCombo[0] = false;
            try {
                ProjectStorage.saveSystemProject(currentProject);
            } catch (Exception ignored) {}
            showAlert(Alert.AlertType.INFORMATION, "Environment Saved", "บันทึก Environment '" + profile.getName() + "' เรียบร้อยแล้ว");
        });

        Button btnDelete = new Button("Delete");
        btnDelete.getStyleClass().add("btn-secondary");
        btnDelete.setOnAction(event -> {
            if (profiles.getItems().size() <= 1) {
                showAlert(Alert.AlertType.WARNING, "Cannot Delete", "At least one environment is required.");
                return;
            }
            EnvironmentProfile profile = profiles.getValue();
            currentProject.getEnvironments().remove(profile);
            isUpdatingCombo[0] = true;
            profiles.getItems().remove(profile);
            EnvironmentProfile next = profiles.getItems().get(0);
            profiles.setValue(next);
            isUpdatingCombo[0] = false;
            loadProfile.accept(next);
        });

        Button btnAddVariable = new Button("+ Variable");
        btnAddVariable.getStyleClass().add("btn-action-small");
        btnAddVariable.setOnAction(event -> {
            KeyValuePair variable = new KeyValuePair("name", "value");
            variables.getItems().add(variable);
            variables.getSelectionModel().select(variable);
        });

        Button btnRemoveVariable = new Button("Remove Variable");
        btnRemoveVariable.getStyleClass().add("btn-secondary");
        btnRemoveVariable.setOnAction(event -> {
            KeyValuePair selected = variables.getSelectionModel().getSelectedItem();
            if (selected != null) variables.getItems().remove(selected);
        });

        HBox profileActions = new HBox(8, profiles, btnNew, btnSaveProfile, btnDelete);
        HBox.setHgrow(profiles, Priority.ALWAYS);
        HBox urlRow = new HBox(8, new Label("Name:"), txtName, new Label("Base URL:"), txtBaseUrl);
        HBox.setHgrow(txtName, Priority.ALWAYS);
        HBox.setHgrow(txtBaseUrl, Priority.ALWAYS);
        HBox variableActions = new HBox(8, btnAddVariable, btnRemoveVariable);
        VBox content = new VBox(10, profileActions, urlRow, new Label("Environment Variables"), variables, variableActions);
        content.setPadding(new Insets(8));
        content.setPrefSize(760, 500);

        dialog.getDialogPane().setContent(content);

        ButtonType btnSaveType = new ButtonType("💾 บันทึก (Save)", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(btnSaveType, ButtonType.CANCEL);

        Button btnDialogSave = (Button) dialog.getDialogPane().lookupButton(btnSaveType);
        if (btnDialogSave != null) {
            btnDialogSave.getStyleClass().add("btn-primary");
            btnDialogSave.setDefaultButton(true);
        }

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == btnSaveType) {
                EnvironmentProfile profile = profiles.getValue();
                if (profile != null) {
                    saveCurrentFormToProfile.accept(profile);
                    currentProject.setActiveEnvironment(profile.getName());
                    currentProject.setBaseUrl(profile.getBaseUrl());
                    updateEnvironmentButtonText();
                    try {
                        ProjectStorage.saveSystemProject(currentProject);
                    } catch (Exception ignored) {}
                }
            }
            return dialogButton;
        });

        dialog.showAndWait();
    }

    private void updateEnvironmentButtonText() {
        String active = currentProject != null ? currentProject.getActiveEnvironment() : null;
        EnvironmentProfile profile = findEnvironment(active);
        String baseUrl = profile != null && profile.getBaseUrl() != null && !profile.getBaseUrl().isBlank()
                ? profile.getBaseUrl().trim()
                : (currentProject != null && currentProject.getBaseUrl() != null ? currentProject.getBaseUrl().trim() : "");
        String envName = profile != null ? profile.getName() : (active != null ? active : "Default");

        if (btnEnvironment != null) {
            if (active != null && !active.isBlank()) {
                if (!baseUrl.isEmpty()) {
                    btnEnvironment.setText("⚙ " + active + " (" + baseUrl + ")");
                } else {
                    btnEnvironment.setText("⚙ " + active);
                }
            } else {
                btnEnvironment.setText("⚙ Environments");
            }
        }

        if (lblBaseUrlBadge != null) {
            if (!baseUrl.isEmpty()) {
                lblBaseUrlBadge.setText("🌐 " + baseUrl);
                lblBaseUrlBadge.setTooltip(new Tooltip("Active Base URL (" + envName + ")\nสามารถระบุเป็น Path เช่น /api/... ได้\nคลิกเพื่อเปลี่ยน Environment / Base URL"));
            } else {
                lblBaseUrlBadge.setText("🌐 (No Base URL)");
                lblBaseUrlBadge.setTooltip(new Tooltip("ยังไม่ได้กำหนด Base URL\nคลิกเพื่อตั้งค่าใน Environment"));
            }
        }
    }

    private void deleteTreeItem(Object item) {
        if (item instanceof TestModule m) {
            currentProject.getModules().remove(m);
        } else if (item instanceof TestCase tc) {
            for (TestModule mod : currentProject.getModules()) {
                mod.getTestCases().remove(tc);
            }
        } else if (item instanceof TestStep step) {
            for (TestModule mod : currentProject.getModules()) {
                for (TestCase tc : mod.getTestCases()) {
                    tc.getSteps().remove(step);
                }
            }
        }
    }

    private TestModule findModuleContainingCase(TestCase tc) {
        for (TestModule m : currentProject.getModules()) {
            if (m.getTestCases().contains(tc)) return m;
        }
        return null;
    }

    private TestCase findCaseContainingStep(TestStep step) {
        for (TestModule m : currentProject.getModules()) {
            for (TestCase tc : m.getTestCases()) {
                if (tc.getSteps().contains(step)) return tc;
            }
        }
        return null;
    }

    private boolean isValidTreeDrop(Object src, Object dst) {
        if (src == null || dst == null || src == dst) return false;
        if (src instanceof TestStep) {
            return dst instanceof TestStep || dst instanceof TestCase;
        }
        if (src instanceof TestCase) {
            return dst instanceof TestCase || dst instanceof TestModule;
        }
        if (src instanceof TestModule) {
            return dst instanceof TestModule || (dst instanceof String && dst.equals(currentProject.getName()));
        }
        return false;
    }

    private boolean executeTreeDrop(Object src, Object dst, boolean dropAfter) {
        if (src == null || dst == null || src == dst) return false;

        if (src instanceof TestStep step) {
            TestCase srcCase = findCaseContainingStep(step);
            if (srcCase == null) return false;

            if (dst instanceof TestStep targetStep) {
                TestCase targetCase = findCaseContainingStep(targetStep);
                if (targetCase == null) return false;

                if (srcCase == targetCase) {
                    int srcIdx = srcCase.getSteps().indexOf(step);
                    int targetIdx = targetCase.getSteps().indexOf(targetStep);
                    if (srcIdx < 0 || targetIdx < 0 || srcIdx == targetIdx) return false;

                    srcCase.getSteps().remove(srcIdx);
                    if (srcIdx < targetIdx) {
                        targetIdx--;
                    }
                    int insertIdx = dropAfter ? targetIdx + 1 : targetIdx;
                    insertIdx = Math.max(0, Math.min(insertIdx, srcCase.getSteps().size()));
                    srcCase.getSteps().add(insertIdx, step);
                } else {
                    srcCase.getSteps().remove(step);
                    int targetIdx = targetCase.getSteps().indexOf(targetStep);
                    int insertIdx = dropAfter ? targetIdx + 1 : targetIdx;
                    insertIdx = Math.max(0, Math.min(insertIdx, targetCase.getSteps().size()));
                    targetCase.getSteps().add(insertIdx, step);
                }

                if (selectedTestCase == srcCase || selectedTestCase == targetCase) {
                    caseStepsList.setAll(selectedTestCase.getSteps());
                    updateCaseSummary(selectedTestCase);
                }
                refreshProjectTree();
                selectTreeItem(step);
                return true;

            } else if (dst instanceof TestCase targetCase) {
                srcCase.getSteps().remove(step);
                targetCase.getSteps().add(step);

                if (selectedTestCase == srcCase || selectedTestCase == targetCase) {
                    caseStepsList.setAll(selectedTestCase.getSteps());
                    updateCaseSummary(selectedTestCase);
                }
                refreshProjectTree();
                selectTreeItem(step);
                return true;
            }

        } else if (src instanceof TestCase tc) {
            TestModule srcMod = findModuleContainingCase(tc);
            if (srcMod == null) return false;

            if (dst instanceof TestCase targetCase) {
                TestModule targetMod = findModuleContainingCase(targetCase);
                if (targetMod == null) return false;

                if (srcMod == targetMod) {
                    int srcIdx = srcMod.getTestCases().indexOf(tc);
                    int targetIdx = targetMod.getTestCases().indexOf(targetCase);
                    if (srcIdx < 0 || targetIdx < 0 || srcIdx == targetIdx) return false;

                    srcMod.getTestCases().remove(srcIdx);
                    if (srcIdx < targetIdx) {
                        targetIdx--;
                    }
                    int insertIdx = dropAfter ? targetIdx + 1 : targetIdx;
                    insertIdx = Math.max(0, Math.min(insertIdx, srcMod.getTestCases().size()));
                    srcMod.getTestCases().add(insertIdx, tc);
                } else {
                    srcMod.getTestCases().remove(tc);
                    int targetIdx = targetMod.getTestCases().indexOf(targetCase);
                    int insertIdx = dropAfter ? targetIdx + 1 : targetIdx;
                    insertIdx = Math.max(0, Math.min(insertIdx, targetMod.getTestCases().size()));
                    targetMod.getTestCases().add(insertIdx, tc);
                }

                if (selectedTestModule == srcMod || selectedTestModule == targetMod) {
                    moduleCasesList.setAll(selectedTestModule.getTestCases());
                    updateModuleSummary(selectedTestModule);
                }
                refreshProjectTree();
                selectTreeItem(tc);
                return true;

            } else if (dst instanceof TestModule targetMod) {
                srcMod.getTestCases().remove(tc);
                targetMod.getTestCases().add(tc);

                if (selectedTestModule == srcMod || selectedTestModule == targetMod) {
                    moduleCasesList.setAll(selectedTestModule.getTestCases());
                    updateModuleSummary(selectedTestModule);
                }
                refreshProjectTree();
                selectTreeItem(tc);
                return true;
            }

        } else if (src instanceof TestModule mod) {
            if (dst instanceof TestModule targetMod) {
                int srcIdx = currentProject.getModules().indexOf(mod);
                int targetIdx = currentProject.getModules().indexOf(targetMod);
                if (srcIdx < 0 || targetIdx < 0 || srcIdx == targetIdx) return false;

                currentProject.getModules().remove(srcIdx);
                if (srcIdx < targetIdx) {
                    targetIdx--;
                }
                int insertIdx = dropAfter ? targetIdx + 1 : targetIdx;
                insertIdx = Math.max(0, Math.min(insertIdx, currentProject.getModules().size()));
                currentProject.getModules().add(insertIdx, mod);

                refreshProjectTree();
                selectTreeItem(mod);
                return true;

            } else if (dst instanceof String && dst.equals(currentProject.getName())) {
                currentProject.getModules().remove(mod);
                currentProject.getModules().add(mod);

                refreshProjectTree();
                selectTreeItem(mod);
                return true;
            }
        }

        return false;
    }

    private void showAlert(Alert.AlertType type, String title, String msg) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(msg);
        alert.showAndWait();
    }

    // -------------------------------------------------------------
    // Performance Graph Timeline Range Drag Selection (DevTools Overview Style)
    // -------------------------------------------------------------
    private void setupSelectionOverlayNodes() {
        rectDimLeft = new Rectangle();
        rectDimLeft.setStyle("-fx-fill: rgba(10, 15, 26, 0.65);");
        rectDimLeft.setVisible(false);

        rectSelection = new Rectangle();
        rectSelection.setStyle("-fx-fill: rgba(56, 189, 248, 0.18); -fx-stroke: #38bdf8; -fx-stroke-width: 1.5;");
        rectSelection.setVisible(false);

        rectDimRight = new Rectangle();
        rectDimRight.setStyle("-fx-fill: rgba(10, 15, 26, 0.65);");
        rectDimRight.setVisible(false);

        lineLeftHandle = new Line();
        lineLeftHandle.setStyle("-fx-stroke: #38bdf8; -fx-stroke-width: 2.0;");
        lineLeftHandle.setVisible(false);

        lineRightHandle = new Line();
        lineRightHandle.setStyle("-fx-stroke: #38bdf8; -fx-stroke-width: 2.0;");
        lineRightHandle.setVisible(false);

        handleGripLeft = new Label("||");
        handleGripLeft.setStyle("-fx-background-color: #38bdf8; -fx-text-fill: #0f172a; -fx-font-weight: 900; -fx-font-size: 9px; -fx-alignment: center; -fx-padding: 1px 3px; -fx-background-radius: 3px; -fx-cursor: h-resize;");
        handleGripLeft.setVisible(false);

        handleGripRight = new Label("||");
        handleGripRight.setStyle("-fx-background-color: #38bdf8; -fx-text-fill: #0f172a; -fx-font-weight: 900; -fx-font-size: 9px; -fx-alignment: center; -fx-padding: 1px 3px; -fx-background-radius: 3px; -fx-cursor: h-resize;");
        handleGripRight.setVisible(false);

        lblFloatingRange = new Label();
        lblFloatingRange.setStyle("-fx-background-color: #0f172a; -fx-text-fill: #38bdf8; -fx-border-color: #38bdf8; -fx-border-radius: 10px; -fx-background-radius: 10px; -fx-padding: 2px 8px; -fx-font-size: 10px; -fx-font-weight: bold; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.6), 4, 0, 0, 1);");
        lblFloatingRange.setVisible(false);

        selectionOverlay.getChildren().addAll(
                rectDimLeft, rectSelection, rectDimRight,
                lineLeftHandle, lineRightHandle,
                handleGripLeft, handleGripRight,
                lblFloatingRange
        );
    }

    private void setupSelectionOverlayEvents(Pane overlay) {
        overlay.setOnMouseMoved(e -> {
            double mouseX = e.getX();
            if (timeFilterStartSec == null || timeFilterEndSec == null) {
                overlay.setCursor(Cursor.CROSSHAIR);
                return;
            }

            Point2D axisInScene = xAxisTime.localToScene(0, 0);
            Point2D axisInOverlay = overlay.sceneToLocal(axisInScene);
            double plotLeft = axisInOverlay.getX();
            double plotWidth = xAxisTime.getWidth();

            long minSec = Math.min(timeFilterStartSec, timeFilterEndSec);
            long maxSec = Math.max(timeFilterStartSec, timeFilterEndSec);
            double x1 = plotLeft + Math.max(0, Math.min(plotWidth, xAxisTime.getDisplayPosition(minSec)));
            double x2 = plotLeft + Math.max(0, Math.min(plotWidth, xAxisTime.getDisplayPosition(maxSec)));

            if (Math.abs(mouseX - x1) <= 7) {
                overlay.setCursor(Cursor.H_RESIZE);
            } else if (Math.abs(mouseX - x2) <= 7) {
                overlay.setCursor(Cursor.H_RESIZE);
            } else if (mouseX > x1 && mouseX < x2) {
                overlay.setCursor(Cursor.MOVE);
            } else {
                overlay.setCursor(Cursor.CROSSHAIR);
            }
        });

        overlay.setOnMousePressed(e -> {
            if (e.getButton() != MouseButton.PRIMARY) return;

            if (e.getClickCount() == 2) {
                clearTimelineSelection();
                return;
            }

            double mouseX = e.getX();
            Point2D axisInScene = xAxisTime.localToScene(0, 0);
            Point2D axisInOverlay = overlay.sceneToLocal(axisInScene);
            double plotLeft = axisInOverlay.getX();
            double plotWidth = xAxisTime.getWidth();

            if (timeFilterStartSec != null && timeFilterEndSec != null) {
                long minSec = Math.min(timeFilterStartSec, timeFilterEndSec);
                long maxSec = Math.max(timeFilterStartSec, timeFilterEndSec);
                double x1 = plotLeft + Math.max(0, Math.min(plotWidth, xAxisTime.getDisplayPosition(minSec)));
                double x2 = plotLeft + Math.max(0, Math.min(plotWidth, xAxisTime.getDisplayPosition(maxSec)));

                if (Math.abs(mouseX - x1) <= 7) {
                    currentDragMode = DragMode.RESIZE_LEFT;
                    return;
                } else if (Math.abs(mouseX - x2) <= 7) {
                    currentDragMode = DragMode.RESIZE_RIGHT;
                    return;
                } else if (mouseX > x1 && mouseX < x2) {
                    currentDragMode = DragMode.MOVE_SELECTION;
                    dragStartMouseX = mouseX;
                    initialStartSec = minSec;
                    initialEndSec = maxSec;
                    return;
                }
            }

            // New selection
            currentDragMode = DragMode.CREATE;
            Long sec = getEpochSecFromOverlayX(mouseX);
            if (sec != null) {
                timeFilterStartSec = sec;
                timeFilterEndSec = sec;
                updateTimelineSelectionOverlay();
            }
        });

        overlay.setOnMouseDragged(e -> {
            if (currentDragMode == DragMode.NONE) return;
            double mouseX = e.getX();
            Long sec = getEpochSecFromOverlayX(mouseX);
            if (sec == null) return;

            switch (currentDragMode) {
                case CREATE -> {
                    timeFilterEndSec = sec;
                    updateTimelineSelectionOverlay();
                    applyTimelineFilterToTables();
                }
                case RESIZE_LEFT -> {
                    timeFilterStartSec = sec;
                    updateTimelineSelectionOverlay();
                    applyTimelineFilterToTables();
                }
                case RESIZE_RIGHT -> {
                    timeFilterEndSec = sec;
                    updateTimelineSelectionOverlay();
                    applyTimelineFilterToTables();
                }
                case MOVE_SELECTION -> {
                    if (initialStartSec != null && initialEndSec != null) {
                        Long startSecNow = getEpochSecFromOverlayX(dragStartMouseX);
                        if (startSecNow != null) {
                            long deltaSec = sec - startSecNow;
                            timeFilterStartSec = initialStartSec + deltaSec;
                            timeFilterEndSec = initialEndSec + deltaSec;
                            updateTimelineSelectionOverlay();
                            applyTimelineFilterToTables();
                        }
                    }
                }
            }
        });

        overlay.setOnMouseReleased(e -> {
            if (currentDragMode == DragMode.CREATE && timeFilterStartSec != null && timeFilterEndSec != null) {
                if (Math.abs(timeFilterEndSec - timeFilterStartSec) < 1) {
                    clearTimelineSelection();
                } else {
                    long s1 = Math.min(timeFilterStartSec, timeFilterEndSec);
                    long s2 = Math.max(timeFilterStartSec, timeFilterEndSec);
                    timeFilterStartSec = s1;
                    timeFilterEndSec = s2;
                    updateTimelineSelectionOverlay();
                    applyTimelineFilterToTables();
                }
            }
            currentDragMode = DragMode.NONE;
        });
    }

    private Long getEpochSecFromOverlayX(double mouseX) {
        if (xAxisTime == null || selectionOverlay == null) return null;
        Point2D axisInScene = xAxisTime.localToScene(0, 0);
        Point2D axisInOverlay = selectionOverlay.sceneToLocal(axisInScene);
        double plotLeft = axisInOverlay.getX();
        double plotWidth = xAxisTime.getWidth();

        if (plotWidth <= 0) return null;

        double axisX = mouseX - plotLeft;
        axisX = Math.max(0, Math.min(axisX, plotWidth));

        Number val = xAxisTime.getValueForDisplay(axisX);
        return val != null ? val.longValue() : null;
    }

    private void updateTimelineSelectionOverlay() {
        if (selectionOverlay == null || xAxisTime == null) return;
        if (timeFilterStartSec == null || timeFilterEndSec == null) {
            if (rectDimLeft != null) rectDimLeft.setVisible(false);
            if (rectSelection != null) rectSelection.setVisible(false);
            if (rectDimRight != null) rectDimRight.setVisible(false);
            if (lineLeftHandle != null) lineLeftHandle.setVisible(false);
            if (lineRightHandle != null) lineRightHandle.setVisible(false);
            if (handleGripLeft != null) handleGripLeft.setVisible(false);
            if (handleGripRight != null) handleGripRight.setVisible(false);
            if (lblFloatingRange != null) lblFloatingRange.setVisible(false);
            if (pillTimeFilter != null) {
                pillTimeFilter.setVisible(false);
                pillTimeFilter.setManaged(false);
            }
            updateTableTitlesWithFilter();
            return;
        }

        Point2D axisInScene = xAxisTime.localToScene(0, 0);
        Point2D axisInOverlay = selectionOverlay.sceneToLocal(axisInScene);
        double plotLeft = axisInOverlay.getX();
        double plotWidth = xAxisTime.getWidth();

        Node plotBg = performanceChart.lookup(".chart-plot-background");
        double plotTop = 10;
        double plotHeight = selectionOverlay.getHeight() - 35;
        if (plotBg != null) {
            Point2D bgInScene = plotBg.localToScene(0, 0);
            Point2D bgInOverlay = selectionOverlay.sceneToLocal(bgInScene);
            plotTop = bgInOverlay.getY();
            plotHeight = plotBg.getBoundsInLocal().getHeight();
        }

        if (plotWidth <= 0 || plotHeight <= 0) return;

        long minSec = Math.min(timeFilterStartSec, timeFilterEndSec);
        long maxSec = Math.max(timeFilterStartSec, timeFilterEndSec);

        double x1InAxis = xAxisTime.getDisplayPosition(minSec);
        double x2InAxis = xAxisTime.getDisplayPosition(maxSec);

        double x1 = plotLeft + Math.max(0, Math.min(plotWidth, Math.min(x1InAxis, x2InAxis)));
        double x2 = plotLeft + Math.max(0, Math.min(plotWidth, Math.max(x1InAxis, x2InAxis)));
        double selW = Math.max(1, x2 - x1);

        // Left dim curtain
        rectDimLeft.setX(plotLeft);
        rectDimLeft.setY(plotTop);
        rectDimLeft.setWidth(Math.max(0, x1 - plotLeft));
        rectDimLeft.setHeight(plotHeight);
        rectDimLeft.setVisible(x1 > plotLeft);

        // Middle selection
        rectSelection.setX(x1);
        rectSelection.setY(plotTop);
        rectSelection.setWidth(selW);
        rectSelection.setHeight(plotHeight);
        rectSelection.setVisible(true);

        // Right dim curtain
        rectDimRight.setX(x2);
        rectDimRight.setY(plotTop);
        rectDimRight.setWidth(Math.max(0, (plotLeft + plotWidth) - x2));
        rectDimRight.setHeight(plotHeight);
        rectDimRight.setVisible(x2 < plotLeft + plotWidth);

        // Left handle
        lineLeftHandle.setStartX(x1);
        lineLeftHandle.setStartY(plotTop);
        lineLeftHandle.setEndX(x1);
        lineLeftHandle.setEndY(plotTop + plotHeight);
        lineLeftHandle.setVisible(true);

        handleGripLeft.setLayoutX(x1 - 6);
        handleGripLeft.setLayoutY(plotTop + 4);
        handleGripLeft.setVisible(true);

        // Right handle
        lineRightHandle.setStartX(x2);
        lineRightHandle.setStartY(plotTop);
        lineRightHandle.setEndX(x2);
        lineRightHandle.setEndY(plotTop + plotHeight);
        lineRightHandle.setVisible(true);

        handleGripRight.setLayoutX(x2 - 6);
        handleGripRight.setLayoutY(plotTop + 4);
        handleGripRight.setVisible(true);

        // Floating Range Pill
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
        String t1 = fmt.format(Instant.ofEpochSecond(minSec));
        String t2 = fmt.format(Instant.ofEpochSecond(maxSec));
        long dur = maxSec - minSec;
        lblFloatingRange.setText(t1 + " - " + t2 + " (" + dur + "s)");
        lblFloatingRange.setVisible(true);
        lblFloatingRange.applyCss();
        double lblW = lblFloatingRange.prefWidth(-1);
        double lblX = Math.max(plotLeft, Math.min(plotLeft + plotWidth - lblW, x1 + (selW - lblW) / 2));
        lblFloatingRange.setLayoutX(lblX);
        lblFloatingRange.setLayoutY(Math.max(2, plotTop - 22));

        // Update Header Pill
        if (pillTimeFilter != null && lblTimeFilterText != null) {
            long matchCount = allTestRecords.stream()
                    .filter(r -> r.getTimestamp() / 1000 >= minSec && r.getTimestamp() / 1000 <= maxSec)
                    .count();
            lblTimeFilterText.setText("⏱️ " + t1 + " - " + t2 + " (" + dur + "s) • " + matchCount + " reqs");
            pillTimeFilter.setVisible(true);
            pillTimeFilter.setManaged(true);
        }

        updateTableTitlesWithFilter();
    }

    private void updateTableTitlesWithFilter() {
        if (timeFilterStartSec != null && timeFilterEndSec != null) {
            long minSec = Math.min(timeFilterStartSec, timeFilterEndSec);
            long maxSec = Math.max(timeFilterStartSec, timeFilterEndSec);
            DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
            String t1 = fmt.format(Instant.ofEpochSecond(minSec));
            String t2 = fmt.format(Instant.ofEpochSecond(maxSec));
            long duration = maxSec - minSec;

            long matchCount = allTestRecords.stream()
                    .filter(r -> r.getTimestamp() / 1000 >= minSec && r.getTimestamp() / 1000 <= maxSec)
                    .count();

            if (lblApiSummaryTitle != null) {
                lblApiSummaryTitle.setText("Performance Breakdown by Test Step & Endpoint ⏱️ (" + t1 + " - " + t2 + " • " + duration + "s)");
                lblApiSummaryTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #38bdf8; -fx-font-size: 12px;");
            }
            if (lblLiveLogFilterInfo != null) {
                lblLiveLogFilterInfo.setText("⏱️ Filter: " + t1 + " - " + t2 + " (" + matchCount + " reqs)");
            }
        } else {
            if (lblApiSummaryTitle != null) {
                lblApiSummaryTitle.setText("Performance Breakdown by Test Step & Endpoint");
                lblApiSummaryTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #94a3b8; -fx-font-size: 12px;");
            }
            if (lblLiveLogFilterInfo != null) {
                lblLiveLogFilterInfo.setText("");
            }
        }
    }

    private void applyTimelineFilterToTables() {
        applyCombinedLiveLogFilter();
        refreshLiveSummary();
    }

    private void clearTimelineSelection() {
        timeFilterStartSec = null;
        timeFilterEndSec = null;
        updateTimelineSelectionOverlay();
        applyTimelineFilterToTables();
    }


    // -------------------------------------------------------------
    // Path Variables Tab (EchoAPI / Postman Style)
    // -------------------------------------------------------------
    private Node buildPathVariablesView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        tblPathVars = new TableView<>();
        tblPathVars.setEditable(true);
        VBox.setVgrow(tblPathVars, Priority.ALWAYS);

        TableColumn<KeyValuePair, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(d -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(d.getValue().isEnabled());
            prop.addListener((obs, o, n) -> d.getValue().setEnabled(n != null && n));
            return prop;
        });
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<KeyValuePair, String> colKey = new TableColumn<>("Key (Path Variable)");
        colKey.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getKey()));
        colKey.setCellFactory(column -> commitOnFocusLostCell());
        colKey.setOnEditCommit(e -> {
            e.getRowValue().setKey(e.getNewValue());
            updatePathTabTitle();
        });
        colKey.setPrefWidth(180);

        TableColumn<KeyValuePair, String> colVal = new TableColumn<>("Value");
        colVal.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getValue()));
        colVal.setCellFactory(column -> commitOnFocusLostCell());
        colVal.setOnEditCommit(e -> e.getRowValue().setValue(e.getNewValue()));
        colVal.setPrefWidth(260);

        TableColumn<KeyValuePair, String> colDesc = new TableColumn<>("Description");
        colDesc.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDescription()));
        colDesc.setCellFactory(column -> commitOnFocusLostCell());
        colDesc.setOnEditCommit(e -> e.getRowValue().setDescription(e.getNewValue()));
        colDesc.setPrefWidth(220);

        tblPathVars.getColumns().addAll(colEn, colKey, colVal, colDesc);

        HBox btnRow = new HBox(8);
        btnRow.setAlignment(Pos.CENTER_LEFT);

        Button btnAdd = new Button("+ Add Path Variable");
        btnAdd.getStyleClass().add("btn-action-small");
        btnAdd.setOnAction(e -> {
            if (selectedStep != null) {
                KeyValuePair kv = new KeyValuePair(true, "param", "");
                tblPathVars.getItems().add(kv);
                selectedStep.getRequest().getPathVariables().add(kv);
                updatePathTabTitle();
            }
        });

        Button btnDelete = new Button("- Remove Selected");
        btnDelete.getStyleClass().add("btn-secondary");
        btnDelete.setOnAction(e -> {
            KeyValuePair sel = tblPathVars.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                tblPathVars.getItems().remove(sel);
                selectedStep.getRequest().getPathVariables().remove(sel);
                updatePathTabTitle();
            }
        });

        Label lblHint = new Label("💡 กำหนดตัวแปรใน Path ด้วย :param หรือ {param} (เช่น /chats/:employee_id หรือ /chats/{userId})");
        lblHint.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");

        btnRow.getChildren().addAll(btnAdd, btnDelete, lblHint);
        box.getChildren().addAll(tblPathVars, btnRow);
        return box;
    }

    private void syncPathVariablesFromUrl(String url) {
        if (selectedStep == null || tblPathVars == null) return;
        List<String> detectedKeys = HttpRequestConfig.extractPathVariables(url);

        List<KeyValuePair> currentVars = new ArrayList<>(tblPathVars.getItems());
        Map<String, KeyValuePair> existingMap = new LinkedHashMap<>();
        for (KeyValuePair kv : currentVars) {
            if (kv.getKey() != null && !kv.getKey().isBlank()) {
                existingMap.put(kv.getKey().trim(), kv);
            }
        }

        List<KeyValuePair> updatedList = new ArrayList<>();
        // 1. Add detected variables in order of appearance in URL
        for (String key : detectedKeys) {
            if (existingMap.containsKey(key)) {
                updatedList.add(existingMap.get(key));
            } else {
                updatedList.add(new KeyValuePair(true, key, ""));
            }
        }

        // 2. Retain any other variables with user-entered values
        for (KeyValuePair kv : currentVars) {
            if (!detectedKeys.contains(kv.getKey().trim()) && !updatedList.contains(kv)) {
                updatedList.add(kv);
            }
        }

        tblPathVars.setItems(FXCollections.observableArrayList(updatedList));
        selectedStep.getRequest().setPathVariables(new ArrayList<>(updatedList));
        updatePathTabTitle();
    }

    private void updatePathTabTitle() {
        if (tabPath == null || tblPathVars == null) return;
        long count = tblPathVars.getItems().stream()
                .filter(kv -> kv.getKey() != null && !kv.getKey().isBlank())
                .count();
        if (count > 0) {
            tabPath.setText("Path (" + count + ")");
        } else {
            tabPath.setText("Path");
        }
    }

}
