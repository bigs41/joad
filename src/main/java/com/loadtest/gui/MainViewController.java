package com.loadtest.gui;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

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
import com.loadtest.util.TestRunStorage;
import javafx.animation.AnimationTimer;
import javafx.animation.PauseTransition;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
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
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.input.KeyEvent;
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
import java.util.function.BiConsumer;
import javafx.util.StringConverter;
import javafx.util.Duration;

public class MainViewController {
    private static final ObjectMapper DETAIL_JSON_MAPPER = new ObjectMapper();
    private final Stage primaryStage;
    private Project currentProject;
    private final JMeterEngineManager jmeterManager = new JMeterEngineManager();
    private final LiveMetricsCollector metricsCollector = new LiveMetricsCollector();
    private final ArrayBlockingQueue<SampleResultRecord> pendingLiveRecords = new ArrayBlockingQueue<>(500);
    private final AtomicReference<LiveMetricsSnapshot> pendingSnapshot = new AtomicReference<>();
    private AnimationTimer metricsUiTimer;
    private TestRunStorage.Run activeRun;
    private boolean finishingRun;
    private File selectedSavedRun;
    private long reportLoadGeneration;
    private Task<TestRunStorage.Run> reportReadTask;
    private volatile TestRunStorage.RecordLog activeRecordLog;
    private long monitorLoadGeneration;
    private int savedLogPage;
    private long savedRequestCount;
    private Label lblSavedLogPage;
    private PauseTransition idleMemoryTimer;
    private File idleMemoryMarker;

    // Top Level UI & EchoAPI Multi-Case Workspace
    private BorderPane rootLayout;
    private Label statusPill;
    private Button btnStop;
    private Button btnEnvironment;
    private TreeView<Object> projectTreeView;
    private TextField txtSidebarSearch;
    private Button btnSidebarTestReport;
    private boolean sidebarAllExpanded = true;

    private TabPane workspaceTabPane;
    private final Map<String, Tab> openCaseTabs = new LinkedHashMap<>();
    private final Map<String, CaseWorkspacePane> openCasePanes = new LinkedHashMap<>();
    private Tab globalReportTab;
    private CaseReportPane globalReportPane;
    private Tab plusTab;
    private boolean suppressPlusTabCreation = false;
    private boolean suppressTreeSelection = false;

    // Running Case Context
    private volatile String runningCaseId;
    private volatile String runningCaseName;
    private TestCase currentRunningTestCase;
    private VUserConfig currentRunVUserConfig;

    // Selected item tracking
    private TestStep selectedStep;
    private TestCase selectedTestCase;
    private TestModule selectedTestModule;
    private Object draggedTreeItem = null;

    // Slide-Over Overlay 1: Edit API (Screenshot 3)
    private BorderPane editApiOverlay;
    private CaseWorkspacePane editingHostPane;
    private Label lblEditStepBreadcrumb;
    private Button btnSaveEditApi;
    private Button btnSendApi;
    private Tab tabEditHeaders;
    private Tab tabEditParams;
    private Tab tabPath;
    private Tab tabEditBody;
    private Tab tabEditExtractors;
    private Tab tabEditPostScript;
    private Tab tabEditAssertions;
    private VBox editResponseEmptyBox;
    private TabPane editResponseTabs;
    private StackPane editRespBodyHolder;
    private StackPane editRespHeadersHolder;
    private StackPane editRespCookiesHolder;
    private TextArea txtEditActualRequest;
    private Label lblEditRespStatusBadge;
    private Label lblEditResponseMeta;
    private Button btnEditCopyCurl;
    private String lastEditCurlCommand = "";

    // Step Editor Controls inside Edit API Overlay
    private TextField txtStepName;
    private CheckBox chkStepEnabled;
    private ComboBox<HttpMethod> cmbMethod;
    private Label lblBaseUrlBadge;
    private TextField txtUrl;
    private TextField txtTimeoutMs;
    private TableView<KeyValuePair> tblHeaders;
    private TableView<KeyValuePair> tblParams;
    private TableView<KeyValuePair> tblPathVars;
    private ComboBox<HttpRequestConfig.BodyType> cmbBodyType;
    private TextArea txtBodyContent;
    private TableView<VariableExtractor> tblExtractors;
    private TextArea txtPostScript;
    private TableView<StepAssertion> tblAssertions;
    private TextField txtDelayMs;

    // Slide-Over Overlay 2: Test Results Drawer (Screenshot 8)
    private BorderPane testResultsOverlay;
    private CaseWorkspacePane activeResultsHostPane;
    private Tab standaloneResultsTab;
    private Label lblResultsTitle;
    private Label lblResultsContextBanner;
    private Label lblResultsOverlayStatus;
    private Button btnOverlayStop;
    private TabPane resultsTabPane;
    private Node savedRequestPagerBar;

    // Overview KPI Card labels & donut ring (Screenshot 8)
    private Label lblOvFailedReq;
    private Label lblOvTotalReq;
    private Label lblOvFailRatePct;
    private Arc arcFailRing;
    private Label lblOvAvgRt;
    private Label lblOvMinRt;
    private Label lblOvMaxRt;
    private Label lblOvTps;
    private Label lblOvMinTps;
    private Label lblOvMaxTps;
    private Label lblOvAvgTraffic;
    private Label lblOvQps;

    // Failure Tab Table
    private TableView<SampleResultRecord> tblFailureLogs;
    private FilteredList<SampleResultRecord> failedOnlyRecords;

    // Live Monitor Progress Metric Tags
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

    private enum LiveLogFilter { ALL, PASSED, FAILED, TREE }
    private LiveLogFilter currentLiveLogFilter = LiveLogFilter.ALL;
    private Label tagFilterAll;
    private Label tagFilterPassed;
    private Label tagFilterFailed;
    private Label tagFilterTree;

    private TreeTableView<TreeLogItem> treeTableLiveLogs;
    private TreeItem<TreeLogItem> liveTreeRoot;
    private StackPane liveTableStack;
    private Button btnExpandAllTree;
    private Button btnCollapseAllTree;
    private final Map<String, TreeItem<TreeLogItem>> treeLoopMap = new LinkedHashMap<>();
    private final Map<String, TreeItem<TreeLogItem>> treeModuleMap = new LinkedHashMap<>();
    private final Map<String, TreeItem<TreeLogItem>> treeCaseMap = new LinkedHashMap<>();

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
        ensureUniqueProjectIds();
        ensureEnvironmentProfiles();
    }

    private void ensureUniqueProjectIds() {
        if (currentProject == null || currentProject.getModules() == null) return;
        Set<String> seenIds = new HashSet<>();
        for (TestModule mod : currentProject.getModules()) {
            if (mod.getId() == null || mod.getId().isBlank() || !seenIds.add(mod.getId())) {
                mod.setId(UUID.randomUUID().toString());
                seenIds.add(mod.getId());
            }
            if (mod.getTestCases() != null) {
                for (TestCase tc : mod.getTestCases()) {
                    if (tc.getId() == null || tc.getId().isBlank() || !seenIds.add(tc.getId())) {
                        tc.setId(UUID.randomUUID().toString());
                        seenIds.add(tc.getId());
                    }
                    TestStep.walk(tc.getSteps(), false).forEach(st -> {
                        if (st.getId() == null || st.getId().isBlank() || !seenIds.add(st.getId())) {
                            st.setId(UUID.randomUUID().toString());
                            seenIds.add(st.getId());
                        }
                    });
                }
            }
        }
    }

    public BorderPane buildUI() {
        rootLayout = new BorderPane();
        rootLayout.getStyleClass().add("root");

        // 1. Header Toolbar (Per-case Run lives inside CaseWorkspacePane)
        rootLayout.setTop(buildHeaderToolbar());

        // 2. Main SplitPane (Left: 2-level Case Sidebar, Center: Multi-Case TabPane)
        SplitPane mainSplit = new SplitPane();
        mainSplit.setDividerPositions(0.22);

        Node leftSidebar = buildSidebar();
        Node centerContent = buildCenterTabs();

        mainSplit.getItems().addAll(leftSidebar, centerContent);
        rootLayout.setCenter(mainSplit);

        // Populate 2-level project tree & open first case tab (overlays are lazily built on first use)
        refreshProjectTree();
        setupMetricsListeners();
        openInitialCaseTab();

        return rootLayout;
    }

    /** Trims the process working set after a minute without UI activity. */
    public void startIdleMemoryTracking() {
        String markerPath = System.getProperty("echoLoad.idleMarker");
        if (markerPath == null || markerPath.trim().isEmpty() || primaryStage.getScene() == null) return;
        idleMemoryMarker = new File(markerPath);
        Runnable activity = this::resetIdleMemoryTimer;
        primaryStage.getScene().addEventFilter(MouseEvent.MOUSE_PRESSED, event -> activity.run());
        primaryStage.getScene().addEventFilter(ScrollEvent.SCROLL, event -> activity.run());
        primaryStage.getScene().addEventFilter(KeyEvent.KEY_PRESSED, event -> activity.run());
        idleMemoryTimer = new PauseTransition(Duration.seconds(60));
        idleMemoryTimer.setOnFinished(event -> trimAfterIdle());
        resetIdleMemoryTimer();
    }

    private void resetIdleMemoryTimer() {
        if (idleMemoryMarker != null && idleMemoryMarker.exists()) idleMemoryMarker.delete();
        if (idleMemoryTimer != null) idleMemoryTimer.playFromStart();
    }

    private void trimAfterIdle() {
        if (jmeterManager.isRunning() || finishingRun || (activeRun != null && activeRun.report == null)
                || (reportReadTask != null && reportReadTask.isRunning())) {
            idleMemoryTimer.playFromStart();
            return;
        }
        Thread gcThread = new Thread(() -> {
            System.gc();
            Platform.runLater(() -> {
                if (idleMemoryMarker != null && idleMemoryTimer.getStatus() == javafx.animation.Animation.Status.STOPPED
                        && !jmeterManager.isRunning() && !finishingRun) {
                    try { idleMemoryMarker.createNewFile(); } catch (Exception ignored) { }
                }
            });
        }, "EchoLoad-idle-memory-trim");
        gcThread.setDaemon(true);
        gcThread.start();
    }

    private Node buildHeaderToolbar() {
        HBox header = new HBox(12);
        header.getStyleClass().add("app-header");
        header.setAlignment(Pos.CENTER_LEFT);

        VBox brandBox = new VBox(2);
        Label title = new Label("⚡ EchoLoad");
        title.getStyleClass().add("brand-title");
        Label subtitle = new Label("Per-Case API & VUser Load Tester");
        subtitle.getStyleClass().add("brand-subtitle");
        brandBox.getChildren().addAll(title, subtitle);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        statusPill = new Label("● IDLE");
        statusPill.getStyleClass().addAll("status-pill-idle");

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

        header.getChildren().addAll(brandBox, spacer, statusPill, btnStop, btnSave, btnEnvironment, btnOpen, btnExportZip);
        return header;
    }

    private Node buildSidebar() {
        VBox sidebar = new VBox(8);
        sidebar.getStyleClass().add("sidebar-pane");
        sidebar.setPadding(new Insets(10, 10, 10, 10));

        // 1. Search Box + Purple [+] Button
        HBox searchRow = new HBox(8);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        txtSidebarSearch = new TextField();
        txtSidebarSearch.setPromptText("🔍 Testcase/Folder");
        txtSidebarSearch.getStyleClass().add("sidebar-search-input");
        HBox.setHgrow(txtSidebarSearch, Priority.ALWAYS);
        txtSidebarSearch.textProperty().addListener((obs, o, n) -> refreshProjectTree());

        MenuButton btnPlus = new MenuButton("+");
        btnPlus.getStyleClass().add("btn-sidebar-plus");
        MenuItem miNewCaseTop = new MenuItem("📑 New Test Case");
        miNewCaseTop.setOnAction(e -> createAndOpenNewCase());
        MenuItem miNewFolderTop = new MenuItem("📁 New Folder (Module)");
        miNewFolderTop.setOnAction(e -> createNewModuleDialog());
        btnPlus.getItems().addAll(miNewCaseTop, miNewFolderTop);

        searchRow.getChildren().addAll(txtSidebarSearch, btnPlus);

        // 2. Test Report Navigation Item
        btnSidebarTestReport = new Button("📋  Test Report");
        btnSidebarTestReport.getStyleClass().add("sidebar-nav-btn");
        btnSidebarTestReport.setMaxWidth(Double.MAX_VALUE);
        btnSidebarTestReport.setOnAction(e -> openGlobalReportTab());

        // 3. Test Cases Section Header + Action Icons
        HBox casesHeader = new HBox(4);
        casesHeader.setAlignment(Pos.CENTER_LEFT);
        casesHeader.setPadding(new Insets(4, 2, 2, 4));
        Label lblCases = new Label("🧪  Test Cases");
        lblCases.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 12.5px;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnRefreshTree = new Button("🔄");
        btnRefreshTree.getStyleClass().add("sidebar-icon-btn");
        btnRefreshTree.setTooltip(new Tooltip("Refresh Test Cases Tree"));
        btnRefreshTree.setOnAction(e -> refreshProjectTree());

        Button btnLocate = new Button("🎯");
        btnLocate.getStyleClass().add("sidebar-icon-btn");
        btnLocate.setTooltip(new Tooltip("Locate Active Test Case"));
        btnLocate.setOnAction(e -> {
            if (selectedTestCase != null) selectTreeItem(selectedTestCase);
        });

        Button btnToggleExpand = new Button("↕");
        btnToggleExpand.getStyleClass().add("sidebar-icon-btn");
        btnToggleExpand.setTooltip(new Tooltip("Expand / Collapse All Folders"));
        btnToggleExpand.setOnAction(e -> {
            sidebarAllExpanded = !sidebarAllExpanded;
            if (projectTreeView != null && projectTreeView.getRoot() != null) {
                for (TreeItem<Object> modNode : projectTreeView.getRoot().getChildren()) {
                    modNode.setExpanded(sidebarAllExpanded);
                }
            }
        });
        casesHeader.getChildren().addAll(lblCases, sp, btnRefreshTree, btnLocate, btnToggleExpand);

        // 4. 2-Level Project Tree (All Cases -> Module (count) -> Case)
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
                        setStyle("");
                    } else if (item instanceof String s) {
                        setText("🗂  " + s);
                        setStyle("-fx-text-fill: #94a3b8; -fx-font-weight: bold; -fx-font-size: 12px;");
                    } else if (item instanceof TestModule m) {
                        int count = m.getTestCases() != null ? m.getTestCases().size() : 0;
                        setText("📁  " + m.getName() + "  (" + count + ")");
                        setStyle(m.isEnabled()
                                ? "-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 12.5px;"
                                : "-fx-text-fill: #64748b; -fx-font-size: 12.5px;");
                    } else if (item instanceof TestCase tc) {
                        boolean running = tc.getId().equals(runningCaseId);
                        setText((running ? "● " : "📑  ") + tc.getName());
                        if (running) {
                            setStyle("-fx-text-fill: #a78bfa; -fx-font-weight: bold; -fx-font-size: 12.5px;");
                        } else if (!tc.isEnabled()) {
                            setStyle("-fx-text-fill: #64748b; -fx-font-size: 12.5px;");
                        } else {
                            setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12.5px;");
                        }
                    } else {
                        setText(item.toString());
                    }
                }
            };

            cell.setOnContextMenuRequested(e -> {
                if (!cell.isEmpty() && cell.getTreeItem() != null) {
                    projectTreeView.getSelectionModel().select(cell.getTreeItem());
                }
            });

            cell.setOnMouseClicked(e -> {
                if (!cell.isEmpty() && cell.getItem() instanceof TestCase tc && e.getButton() == MouseButton.PRIMARY) {
                    Tab expectedTab = openCaseTabs.get(tc.getId());
                    CaseWorkspacePane pane = openCasePanes.get(tc.getId());
                    boolean needRestoreView = expectedTab == null
                            || workspaceTabPane.getSelectionModel().getSelectedItem() != expectedTab
                            || (pane != null && (pane.hasOverlay() || !pane.isStepsSubTabActive()));
                    if (needRestoreView) {
                        selectCaseFromSidebar(tc);
                    }
                }
            });

            // Drag & Drop for TestModule / TestCase
            cell.setOnDragDetected(event -> {
                if (cell.isEmpty() || cell.getItem() == null) return;
                Object item = cell.getItem();
                if (item instanceof String || cell.getTreeItem() == projectTreeView.getRoot()) return;
                Dragboard db = cell.startDragAndDrop(TransferMode.MOVE);
                try { db.setDragView(cell.snapshot(null, null)); } catch (Exception ignored) {}
                ClipboardContent cc = new ClipboardContent();
                cc.putString("echoload-tree-node");
                db.setContent(cc);
                draggedTreeItem = item;
                event.consume();
            });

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

            cell.setOnDragEntered(event -> {
                Dragboard db = event.getDragboard();
                if (db.hasString() && "echoload-tree-node".equals(db.getString()) && draggedTreeItem != null) {
                    if (!cell.isEmpty() && cell.getItem() != null && cell.getItem() != draggedTreeItem) {
                        if (isValidTreeDrop(draggedTreeItem, cell.getItem())) {
                            cell.setStyle("-fx-background-color: rgba(124, 58, 237, 0.25); -fx-border-color: #8b5cf6; -fx-border-width: 2 0 2 0; -fx-background-radius: 4px;");
                        }
                    }
                }
            });

            cell.setOnDragExited(event -> cell.setStyle(""));

            cell.setOnDragDropped(event -> {
                Dragboard db = event.getDragboard();
                boolean success = false;
                if (db.hasString() && "echoload-tree-node".equals(db.getString()) && draggedTreeItem != null) {
                    if (!cell.isEmpty() && cell.getItem() != null && cell.getItem() != draggedTreeItem) {
                        boolean dropAfter = event.getY() > (cell.getHeight() / 2.0);
                        success = executeTreeDrop(draggedTreeItem, cell.getItem(), dropAfter);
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

        projectTreeView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (suppressTreeSelection || newVal == null || newVal.getValue() == null) return;
            Object val = newVal.getValue();
            if (val instanceof TestCase tc) {
                selectCaseFromSidebar(tc);
            } else if (val instanceof TestModule tm) {
                selectedTestModule = tm;
            }
        });

        // Context Menu
        ContextMenu contextMenu = new ContextMenu();
        MenuItem miAddCase = new MenuItem("+ New Test Case");
        miAddCase.setOnAction(e -> {
            TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
            TestModule targetModule = null;
            if (selected != null) {
                if (selected.getValue() instanceof TestModule m) targetModule = m;
                else if (selected.getValue() instanceof TestCase tc) targetModule = findModuleContainingCase(tc);
            }
            if (targetModule == null && !currentProject.getModules().isEmpty()) {
                targetModule = currentProject.getModules().get(0);
            }
            if (targetModule != null) {
                TextInputDialog d = new TextInputDialog("New Test Case");
                d.initOwner(primaryStage);
                d.setTitle("New Test Case");
                d.setHeaderText("Create test case in module: " + targetModule.getName());
                d.setContentText("Case Name:");
                final TestModule tm = targetModule;
                d.showAndWait().ifPresent(name -> {
                    if (!name.trim().isEmpty()) {
                        TestCase tc = new TestCase(name.trim());
                        tc.getSteps().add(new TestStep("GET Request", HttpMethod.GET, "https://httpbin.org/get"));
                        tm.getTestCases().add(tc);
                        refreshProjectTree();
                        selectTreeItem(tc);
                        openOrSelectCaseTab(tc);
                    }
                });
            }
        });

        MenuItem miAddModule = new MenuItem("+ New Folder (Module)");
        miAddModule.setOnAction(e -> createNewModuleDialog());

        MenuItem miRename = new MenuItem("✎ Rename");
        miRename.setOnAction(e -> {
            TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
            if (selected == null || selected.getValue() == null) return;
            Object val = selected.getValue();
            if (val instanceof TestModule m) {
                TextInputDialog d = new TextInputDialog(m.getName());
                d.initOwner(primaryStage);
                d.setTitle("Rename Folder");
                d.setContentText("Folder Name:");
                d.showAndWait().ifPresent(n -> {
                    if (!n.trim().isEmpty()) {
                        m.setName(n.trim());
                        refreshProjectTree();
                    }
                });
            } else if (val instanceof TestCase tc) {
                TextInputDialog d = new TextInputDialog(tc.getName());
                d.initOwner(primaryStage);
                d.setTitle("Rename Test Case");
                d.setContentText("Case Name:");
                d.showAndWait().ifPresent(n -> {
                    if (!n.trim().isEmpty()) {
                        tc.setName(n.trim());
                        updateCaseTabTitle(tc);
                        CaseWorkspacePane pane = openCasePanes.get(tc.getId());
                        if (pane != null) pane.refreshAll();
                        refreshProjectTree();
                    }
                });
            }
        });

        MenuItem miDupCase = new MenuItem("📋 Duplicate Case");
        miDupCase.setOnAction(e -> {
            TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.getValue() instanceof TestCase tc) {
                TestModule mod = findModuleContainingCase(tc);
                if (mod != null) {
                    TestCase copy = cloneTestCase(tc);
                    mod.getTestCases().add(copy);
                    refreshProjectTree();
                    selectTreeItem(copy);
                    openOrSelectCaseTab(copy);
                }
            }
        });

        MenuItem miDelete = new MenuItem("🗑 Delete Item");
        miDelete.setOnAction(e -> {
            TreeItem<Object> selected = projectTreeView.getSelectionModel().getSelectedItem();
            if (selected != null && selected.getValue() != null && !(selected.getValue() instanceof String)) {
                deleteTreeItem(selected.getValue());
                refreshProjectTree();
            }
        });

        contextMenu.getItems().addAll(miAddCase, miAddModule, miRename, miDupCase, new SeparatorMenuItem(), miDelete);
        projectTreeView.setContextMenu(contextMenu);

        // 5. Bottom "+ Create" button (Screenshots 1 & 2)
        Button btnBottomCreate = new Button("+  Create");
        btnBottomCreate.getStyleClass().add("btn-sidebar-create");
        btnBottomCreate.setMaxWidth(Double.MAX_VALUE);
        btnBottomCreate.setOnAction(e -> createAndOpenNewCase());

        sidebar.getChildren().addAll(searchRow, btnSidebarTestReport, casesHeader, projectTreeView, btnBottomCreate);
        return sidebar;
    }

    private void createNewModuleDialog() {
        TextInputDialog dialog = new TextInputDialog("New Module");
        dialog.initOwner(primaryStage);
        dialog.setTitle("New Folder (Module)");
        dialog.setHeaderText("Create a new test folder / module");
        dialog.setContentText("Folder Name:");
        dialog.showAndWait().ifPresent(name -> {
            if (name != null && !name.trim().isEmpty()) {
                TestModule m = new TestModule(name.trim());
                TestCase tc = new TestCase("Case 1");
                tc.getSteps().add(new TestStep("GET Request", HttpMethod.GET, "https://httpbin.org/get"));
                m.getTestCases().add(tc);
                currentProject.getModules().add(m);
                refreshProjectTree();
                selectTreeItem(tc);
                openOrSelectCaseTab(tc);
            }
        });
    }

    private Node buildCenterTabs() {
        workspaceTabPane = new TabPane();
        workspaceTabPane.getStyleClass().add("case-workspace-tabs");
        workspaceTabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.SELECTED_TAB);

        plusTab = new Tab("+");
        plusTab.setClosable(false);
        plusTab.setTooltip(new Tooltip("Create and open a new Test Case tab"));
        workspaceTabPane.getTabs().add(plusTab);

        workspaceTabPane.getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (editingHostPane != null && (newTab == null || newTab.getContent() != editingHostPane)) {
                closeEditApiOverlay();
            }
            if (btnSidebarTestReport != null) {
                btnSidebarTestReport.getStyleClass().remove("sidebar-nav-btn-active");
                if (newTab != null && newTab == globalReportTab) {
                    btnSidebarTestReport.getStyleClass().add("sidebar-nav-btn-active");
                }
            }
            if (oldTab != null && oldTab.getUserData() instanceof TestCase prevTc) {
                updateCaseTabTitle(prevTc);
            }
            if (newTab == plusTab && !suppressPlusTabCreation) {
                Platform.runLater(() -> {
                    if (workspaceTabPane.getSelectionModel().getSelectedItem() == plusTab && !suppressPlusTabCreation) {
                        createAndOpenNewCase();
                    }
                });
                return;
            }
            if (newTab != null && newTab.getUserData() instanceof TestCase tc) {
                selectedTestCase = tc;
                selectedTestModule = findModuleContainingCase(tc);
                updateCaseTabTitle(tc);
                selectTreeItem(tc);
                CaseWorkspacePane pane = openCasePanes.get(tc.getId());
                if (pane != null) {
                    pane.refreshEnvironmentAndDataCombos();
                    pane.updateRunButtonState();
                }
            }
        });

        return workspaceTabPane;
    }

    private void selectCaseFromSidebar(TestCase tc) {
        if (tc == null || workspaceTabPane == null) return;
        if (editingHostPane != null) {
            syncCurrentStepTablesToModel();
        }
        CaseWorkspacePane pane = openOrSelectCaseTab(tc);
        if (pane != null) {
            boolean thisCaseRunning = tc.getId().equals(runningCaseId) && jmeterManager.isRunning();
            if (pane.hasOverlay() && !thisCaseRunning) {
                pane.closeOverlay();
            }
            if (!pane.isStepsSubTabActive() && !thisCaseRunning) {
                pane.switchToSubTab("STEPS");
            } else {
                pane.ensureStepsSynced();
            }
        }
    }

    private void openInitialCaseTab() {
        if (currentProject == null || currentProject.getModules() == null) return;
        for (TestModule mod : currentProject.getModules()) {
            if (mod.getTestCases() != null && !mod.getTestCases().isEmpty()) {
                TestCase first = mod.getTestCases().get(0);
                openOrSelectCaseTab(first);
                selectTreeItem(first);
                return;
            }
        }
    }

    private void createAndOpenNewCase() {
        if (currentProject == null) return;
        TestModule targetModule = selectedTestModule;
        if (targetModule == null || !currentProject.getModules().contains(targetModule)) {
            if (currentProject.getModules().isEmpty()) {
                targetModule = new TestModule("Default Module");
                currentProject.getModules().add(targetModule);
            } else {
                targetModule = currentProject.getModules().get(0);
            }
        }
        int nextNum = targetModule.getTestCases().size() + 1;
        TestCase tc = new TestCase("New Case " + nextNum);
        tc.getSteps().add(new TestStep("GET Request", HttpMethod.GET, "https://httpbin.org/get"));
        targetModule.getTestCases().add(tc);
        refreshProjectTree();
        openOrSelectCaseTab(tc);
        selectTreeItem(tc);
    }

    private void selectAdjacentTabBeforeClose(Tab closingTab) {
        if (workspaceTabPane == null || closingTab == null) return;
        suppressPlusTabCreation = true;
        try {
            List<Tab> tabs = workspaceTabPane.getTabs();
            int idx = tabs.indexOf(closingTab);
            Tab fallback = null;
            for (int i = idx - 1; i >= 0; i--) {
                if (tabs.get(i) != plusTab && tabs.get(i) != closingTab) {
                    fallback = tabs.get(i);
                    break;
                }
            }
            if (fallback == null) {
                for (int i = idx + 1; i < tabs.size(); i++) {
                    if (tabs.get(i) != plusTab && tabs.get(i) != closingTab) {
                        fallback = tabs.get(i);
                        break;
                    }
                }
            }
            if (fallback != null) {
                workspaceTabPane.getSelectionModel().select(fallback);
            }
        } finally {
            Platform.runLater(() -> suppressPlusTabCreation = false);
        }
    }

    private CaseWorkspacePane openOrSelectCaseTab(TestCase tc) {
        if (tc == null || workspaceTabPane == null) return null;
        selectedTestCase = tc;
        selectedTestModule = findModuleContainingCase(tc);

        Tab existingTab = openCaseTabs.get(tc.getId());
        if (existingTab != null && workspaceTabPane.getTabs().contains(existingTab)) {
            boolean prevSuppress = suppressPlusTabCreation;
            suppressPlusTabCreation = true;
            try {
                workspaceTabPane.getSelectionModel().select(existingTab);
            } finally {
                suppressPlusTabCreation = prevSuppress;
            }
            return openCasePanes.get(tc.getId());
        }

        Tab tab = new Tab();
        tab.setClosable(true);
        tab.setUserData(tc);
        openCaseTabs.put(tc.getId(), tab);

        CaseWorkspacePane pane = new CaseWorkspacePane(
                primaryStage,
                tc,
                () -> currentProject.getEnvironments(),
                () -> currentProject.getActiveEnvironment(),
                this::showEnvironmentDialog,
                (c, step) -> openEditApiOverlay(c, step),
                this::openImportCurlForCase,
                this::startCaseRun,
                this::stopLoadTest,
                () -> runningCaseId != null && jmeterManager.isRunning(),
                () -> runningCaseId,
                (entry, showCharts) -> openReportViewerForEntry(entry, openCasePanes.get(tc.getId()), showCharts),
                () -> {
                    updateCaseTabTitle(tc);
                    if (projectTreeView != null) {
                        projectTreeView.refresh();
                    }
                },
                this::handleSaveProject
        );

        tab.setContent(pane);
        tab.setOnCloseRequest(e -> selectAdjacentTabBeforeClose(tab));
        tab.setOnClosed(e -> {
            openCaseTabs.remove(tc.getId());
            openCasePanes.remove(tc.getId());
        });

        openCasePanes.put(tc.getId(), pane);

        boolean prevSuppress = suppressPlusTabCreation;
        suppressPlusTabCreation = true;
        try {
            int plusIdx = workspaceTabPane.getTabs().indexOf(plusTab);
            if (plusIdx >= 0) {
                workspaceTabPane.getTabs().add(plusIdx, tab);
            } else {
                workspaceTabPane.getTabs().add(tab);
            }
            workspaceTabPane.getSelectionModel().select(tab);
        } finally {
            suppressPlusTabCreation = prevSuppress;
        }
        updateCaseTabTitle(tc);
        return pane;
    }

    private void updateCaseTabTitle(TestCase tc) {
        if (tc == null) return;
        Tab tab = openCaseTabs.get(tc.getId());
        if (tab == null) return;
        boolean isSelected = workspaceTabPane != null && workspaceTabPane.getSelectionModel().getSelectedItem() == tab;
        Label lblName = new Label("📑 " + tc.getName());
        lblName.setStyle("-fx-text-fill: " + (isSelected ? "#ffffff" : "#94a3b8") + "; -fx-font-size: 12.5px; -fx-font-weight: bold;");
        Circle dot = new Circle(3.5);
        boolean isRunning = tc.getId().equals(runningCaseId);
        dot.setFill(Color.web(isRunning ? "#ef4444" : "#8b5cf6"));
        dot.setVisible(isRunning);
        HBox box = new HBox(6, lblName, dot);
        box.setAlignment(Pos.CENTER_LEFT);
        tab.setGraphic(box);
        tab.setText(null);
    }

    private void openGlobalReportTab() {
        if (workspaceTabPane == null) return;
        if (globalReportPane == null) {
            globalReportPane = new CaseReportPane(null, (entry, showCharts) -> openReportViewerForEntry(entry, null, showCharts));
        }
        if (globalReportTab == null) {
            globalReportTab = new Tab("📋  Test Report");
            globalReportTab.setClosable(true);
            globalReportTab.setContent(globalReportPane);
            globalReportTab.setOnCloseRequest(e -> selectAdjacentTabBeforeClose(globalReportTab));
        }
        suppressPlusTabCreation = true;
        try {
            if (!workspaceTabPane.getTabs().contains(globalReportTab)) {
                int plusIdx = workspaceTabPane.getTabs().indexOf(plusTab);
                if (plusIdx >= 0) workspaceTabPane.getTabs().add(plusIdx, globalReportTab);
                else workspaceTabPane.getTabs().add(globalReportTab);
            }
            workspaceTabPane.getSelectionModel().select(globalReportTab);
        } finally {
            Platform.runLater(() -> suppressPlusTabCreation = false);
        }
        globalReportPane.reloadReportsAsync();
    }

    private void refreshAllCaseRunButtonStates() {
        for (CaseWorkspacePane pane : openCasePanes.values()) {
            pane.updateRunButtonState();
        }
        for (Tab tab : openCaseTabs.values()) {
            if (tab.getUserData() instanceof TestCase tc) {
                updateCaseTabTitle(tc);
            }
        }
        if (projectTreeView != null) {
            projectTreeView.refresh();
        }
    }

    private void refreshAllCaseEnvAndData() {
        for (CaseWorkspacePane pane : openCasePanes.values()) {
            pane.refreshEnvironmentAndDataCombos();
        }
    }

    private void refreshAllCaseReports() {
        for (CaseWorkspacePane pane : openCasePanes.values()) {
            pane.refreshReportsIfLoaded();
        }
        if (globalReportPane != null) {
            globalReportPane.reloadReportsAsync();
        }
    }

    private void buildEditApiOverlay() {
        editApiOverlay = new BorderPane();
        editApiOverlay.getStyleClass().add("overlay-drawer-pane");

        // Top Bar: × Edit API   |   Get Latest Data   Import cURL   [Save]
        HBox topBar = new HBox(10);
        topBar.getStyleClass().add("overlay-top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);

        Button btnClose = new Button("✕  Edit API");
        btnClose.getStyleClass().add("overlay-close-btn");
        btnClose.setOnAction(e -> closeEditApiOverlay());

        lblEditStepBreadcrumb = new Label("");
        lblEditStepBreadcrumb.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnGetLatest = new Button("Get Latest Data");
        btnGetLatest.getStyleClass().add("btn-secondary");
        btnGetLatest.setOnAction(e -> {
            if (selectedStep != null) {
                loadStepToEditor(selectedStep);
                updateEditApiTabBadges();
            }
        });

        Button btnImportCurl = new Button("Import cURL");
        btnImportCurl.getStyleClass().add("btn-secondary");
        btnImportCurl.setOnAction(e -> showCurlImportDialog());

        btnSaveEditApi = new Button("Save");
        btnSaveEditApi.getStyleClass().add("btn-purple");
        btnSaveEditApi.setOnAction(e -> {
            syncCurrentStepTablesToModel();
            if (editingHostPane != null) editingHostPane.refreshAll();
            if (selectedTestCase != null) updateCaseTabTitle(selectedTestCase);
            try {
                ProjectStorage.saveSystemProject(currentProject);
                btnSaveEditApi.setText("✓ Saved");
                PauseTransition pt = new PauseTransition(Duration.millis(1200));
                pt.setOnFinished(ev -> btnSaveEditApi.setText("Save"));
                pt.play();
            } catch (Exception ex) {
                showAlert(Alert.AlertType.ERROR, "Save Failed", ex.getMessage());
            }
        });

        topBar.getChildren().addAll(btnClose, lblEditStepBreadcrumb, sp, btnGetLatest, btnImportCurl, btnSaveEditApi);
        editApiOverlay.setTop(topBar);

        // Center Content: Step Title Row + URL/Method/Send Row + SplitPane(Request Tabs, Inline Response)
        VBox centerBox = new VBox(10);
        centerBox.setPadding(new Insets(12, 18, 12, 18));

        HBox stepMetaRow = new HBox(10);
        stepMetaRow.setAlignment(Pos.CENTER_LEFT);

        txtStepName = new TextField();
        txtStepName.setPromptText("Step Name (e.g. test-login)");
        txtStepName.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        HBox.setHgrow(txtStepName, Priority.ALWAYS);
        txtStepName.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null && n != null) {
                selectedStep.setName(n);
                if (editingHostPane != null) editingHostPane.refreshStepsCards();
            }
        });

        chkStepEnabled = new CheckBox("Enabled");
        chkStepEnabled.setSelected(true);
        chkStepEnabled.selectedProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                selectedStep.setEnabled(n);
                if (editingHostPane != null) editingHostPane.refreshStepsCards();
            }
        });

        Label lblDelay = new Label("Think (ms):");
        lblDelay.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        txtDelayMs = new TextField("0");
        txtDelayMs.setPrefWidth(68);
        txtDelayMs.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                try { selectedStep.setDelayMs(Long.parseLong(n.trim())); } catch (Exception ignored) {}
            }
        });

        Label lblTimeout = new Label("Timeout (ms):");
        lblTimeout.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11.5px;");
        txtTimeoutMs = new TextField("10000");
        txtTimeoutMs.setPrefWidth(78);
        txtTimeoutMs.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                try {
                    int t = Integer.parseInt(n.trim());
                    if (t > 0) selectedStep.getRequest().setTimeoutMs(t);
                } catch (Exception ignored) {}
            }
        });

        stepMetaRow.getChildren().addAll(txtStepName, chkStepEnabled, lblDelay, txtDelayMs, lblTimeout, txtTimeoutMs);

        // URL Row matching Screenshot 3: [POST v] [https://dev-... badge] [/api/auth/test-login] [Send]
        HBox urlRow = new HBox(8);
        urlRow.setAlignment(Pos.CENTER_LEFT);
        urlRow.setStyle("-fx-background-color: #181c28; -fx-border-color: #283046; -fx-border-radius: 7; -fx-background-radius: 7; -fx-padding: 5 8;");

        cmbMethod = new ComboBox<>(FXCollections.observableArrayList(HttpMethod.values()));
        cmbMethod.setValue(HttpMethod.GET);
        cmbMethod.setPrefWidth(95);
        cmbMethod.valueProperty().addListener((obs, o, n) -> {
            if (selectedStep != null && n != null) {
                selectedStep.getRequest().setMethod(n);
                if (editingHostPane != null) editingHostPane.refreshStepsCards();
            }
        });

        lblBaseUrlBadge = new Label();
        lblBaseUrlBadge.setStyle("-fx-background-color: #1f2536; -fx-text-fill: #94a3b8; " +
                "-fx-padding: 5 10; -fx-border-color: #2e364f; -fx-border-radius: 5; " +
                "-fx-background-radius: 5; -fx-font-size: 12px; -fx-cursor: hand;");
        lblBaseUrlBadge.setOnMouseClicked(e -> showEnvironmentDialog());

        txtUrl = new TextField();
        txtUrl.setPromptText("/api/path or full URL (supports ${var}, :pathParam)");
        HBox.setHgrow(txtUrl, Priority.ALWAYS);
        txtUrl.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                selectedStep.getRequest().setUrl(n);
                syncPathVariablesFromUrl(n);
                if (isLikelyDownloadUrl(n) && selectedStep.getRequest().getTimeoutMs() <= 10000) {
                    selectedStep.getRequest().setTimeoutMs(600000);
                    if (txtTimeoutMs != null) txtTimeoutMs.setText("600000");
                }
                if (editingHostPane != null) editingHostPane.refreshStepsCards();
            }
        });

        btnSendApi = new Button("Send");
        btnSendApi.getStyleClass().add("btn-purple");
        btnSendApi.setOnAction(e -> testSelectedRequest(btnSendApi));

        urlRow.getChildren().addAll(cmbMethod, lblBaseUrlBadge, txtUrl, btnSendApi);

        // Request Tabs
        TabPane reqTabs = new TabPane();
        tabEditHeaders = new Tab("Headers");
        tabEditHeaders.setClosable(false);
        tabEditHeaders.setContent(buildHeadersView());

        tabEditParams = new Tab("Params");
        tabEditParams.setClosable(false);
        tabEditParams.setContent(buildParamsView());

        tabPath = new Tab("Path");
        tabPath.setClosable(false);
        tabPath.setContent(buildPathVariablesView());

        tabEditBody = new Tab("Body");
        tabEditBody.setClosable(false);
        tabEditBody.setContent(buildBodyView());

        tabEditExtractors = new Tab("Extractors");
        tabEditExtractors.setClosable(false);
        tabEditExtractors.setContent(buildExtractorsView());

        tabEditPostScript = new Tab("Post-response");
        tabEditPostScript.setClosable(false);
        tabEditPostScript.setContent(buildPostScriptView());

        tabEditAssertions = new Tab("Assertions");
        tabEditAssertions.setClosable(false);
        tabEditAssertions.setContent(buildAssertionsView());

        reqTabs.getTabs().addAll(tabEditHeaders, tabEditParams, tabPath, tabEditBody, tabEditExtractors, tabEditPostScript, tabEditAssertions);

        // Inline Response Panel (Screenshot 3 bottom half)
        VBox responsePane = new VBox(8);
        responsePane.setStyle("-fx-background-color: #161924; -fx-border-color: #252b3d; -fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 10 12;");

        HBox respBar = new HBox(10);
        respBar.setAlignment(Pos.CENTER_LEFT);
        Label lblRespTitle = new Label("Response");
        lblRespTitle.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 13px;");

        lblEditRespStatusBadge = new Label();
        lblEditRespStatusBadge.setVisible(false);
        lblEditRespStatusBadge.setManaged(false);

        lblEditResponseMeta = new Label("");
        lblEditResponseMeta.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        Region rSp = new Region();
        HBox.setHgrow(rSp, Priority.ALWAYS);

        btnEditCopyCurl = new Button("⚡ Copy cURL");
        btnEditCopyCurl.getStyleClass().add("btn-secondary");
        btnEditCopyCurl.setVisible(false);
        btnEditCopyCurl.setManaged(false);
        btnEditCopyCurl.setOnAction(e -> copyToClipboard(lastEditCurlCommand, btnEditCopyCurl, "⚡ Copy cURL", "✓ Copied!"));

        respBar.getChildren().addAll(lblRespTitle, lblEditRespStatusBadge, lblEditResponseMeta, rSp, btnEditCopyCurl);

        editResponseEmptyBox = new VBox(8);
        editResponseEmptyBox.setAlignment(Pos.CENTER);
        VBox.setVgrow(editResponseEmptyBox, Priority.ALWAYS);
        Label emptyIcon = new Label("🌐");
        emptyIcon.setStyle("-fx-font-size: 32px; -fx-text-fill: #475569;");
        Label emptyHint = new Label("Enter the URL and click 'Send' to get a response.");
        emptyHint.setStyle("-fx-text-fill: #64748b; -fx-font-size: 12.5px;");
        editResponseEmptyBox.getChildren().addAll(emptyIcon, emptyHint);

        editResponseTabs = new TabPane();
        VBox.setVgrow(editResponseTabs, Priority.ALWAYS);
        editResponseTabs.setVisible(false);
        editResponseTabs.setManaged(false);

        editRespBodyHolder = new StackPane();
        Tab tRespBody = new Tab("Response");
        tRespBody.setClosable(false);
        tRespBody.setContent(editRespBodyHolder);

        editRespHeadersHolder = new StackPane();
        Tab tRespHeaders = new Tab("Headers");
        tRespHeaders.setClosable(false);
        tRespHeaders.setContent(editRespHeadersHolder);

        editRespCookiesHolder = new StackPane();
        Tab tRespCookies = new Tab("Cookie");
        tRespCookies.setClosable(false);
        tRespCookies.setContent(editRespCookiesHolder);

        txtEditActualRequest = createDetailTextArea("");
        Tab tActualReq = new Tab("Actual Request");
        tActualReq.setClosable(false);
        tActualReq.setContent(txtEditActualRequest);

        editResponseTabs.getTabs().addAll(tRespBody, tRespHeaders, tRespCookies, tActualReq);

        StackPane respContentStack = new StackPane(editResponseEmptyBox, editResponseTabs);
        VBox.setVgrow(respContentStack, Priority.ALWAYS);
        responsePane.getChildren().addAll(respBar, respContentStack);

        SplitPane split = new SplitPane(reqTabs, responsePane);
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.52);
        VBox.setVgrow(split, Priority.ALWAYS);

        centerBox.getChildren().addAll(stepMetaRow, urlRow, split);
        editApiOverlay.setCenter(centerBox);
    }

    private void ensureEditApiOverlayBuilt() {
        if (editApiOverlay == null) {
            buildEditApiOverlay();
        }
    }

    private void ensureTestResultsOverlayBuilt() {
        if (testResultsOverlay == null) {
            buildTestResultsOverlay();
        }
    }

    private void openEditApiOverlay(CaseWorkspacePane hostPane, TestCase tc, TestStep step) {
        if (step == null) return;
        ensureEditApiOverlayBuilt();
        if (editingHostPane != null) closeEditApiOverlay();
        CaseWorkspacePane targetPane = hostPane != null ? hostPane : openOrSelectCaseTab(tc);
        if (targetPane == null) return;
        this.editingHostPane = targetPane;
        this.selectedTestCase = tc;
        this.selectedTestModule = tc != null ? findModuleContainingCase(tc) : null;
        this.selectedStep = step;

        loadStepToEditor(step);
        resetEditApiResponsePanel();
        updateEditApiTabBadges();

        if (lblEditStepBreadcrumb != null) {
            String modName = selectedTestModule != null ? selectedTestModule.getName() + " / " : "";
            String caseName = tc != null ? tc.getName() + "  ›  " : "";
            lblEditStepBreadcrumb.setText(modName + caseName + step.getName());
        }
        targetPane.showApiEditor(editApiOverlay, this::closeEditApiOverlay);
    }

    private void closeEditApiOverlay() {
        syncCurrentStepTablesToModel();
        if (editingHostPane != null) {
            editingHostPane.hideApiEditor();
            editingHostPane.refreshAll();
            editingHostPane = null;
        }
        selectedStep = null;
        if (selectedTestCase != null) {
            updateCaseTabTitle(selectedTestCase);
        }
    }

    private void resetEditApiResponsePanel() {
        if (editResponseEmptyBox != null) {
            editResponseEmptyBox.setVisible(true);
            editResponseEmptyBox.setManaged(true);
        }
        if (editResponseTabs != null) {
            editResponseTabs.setVisible(false);
            editResponseTabs.setManaged(false);
        }
        if (lblEditRespStatusBadge != null) {
            lblEditRespStatusBadge.setVisible(false);
            lblEditRespStatusBadge.setManaged(false);
        }
        if (lblEditResponseMeta != null) lblEditResponseMeta.setText("");
        if (btnEditCopyCurl != null) {
            btnEditCopyCurl.setVisible(false);
            btnEditCopyCurl.setManaged(false);
        }
    }

    private void updateEditApiTabBadges() {
        if (selectedStep == null) return;
        if (tabEditHeaders != null) {
            long hCount = tblHeaders != null
                    ? tblHeaders.getItems().stream().filter(kv -> kv.isEnabled() && kv.getKey() != null && !kv.getKey().isBlank()).count()
                    : 0;
            tabEditHeaders.setText(hCount > 0 ? "Headers (" + hCount + ")" : "Headers");
        }
        if (tabEditParams != null) {
            long pCount = tblParams != null
                    ? tblParams.getItems().stream().filter(kv -> kv.isEnabled() && kv.getKey() != null && !kv.getKey().isBlank()).count()
                    : 0;
            tabEditParams.setText(pCount > 0 ? "Params (" + pCount + ")" : "Params");
        }
        if (tabEditBody != null) {
            boolean hasBody = cmbBodyType != null && cmbBodyType.getValue() != HttpRequestConfig.BodyType.NONE
                    && txtBodyContent != null && txtBodyContent.getText() != null && !txtBodyContent.getText().isBlank();
            tabEditBody.setText(hasBody ? "Body (1)" : "Body");
        }
        if (tabEditExtractors != null) {
            long eCount = tblExtractors != null
                    ? tblExtractors.getItems().stream().filter(VariableExtractor::isEnabled).count()
                    : 0;
            tabEditExtractors.setText(eCount > 0 ? "Extractors (" + eCount + ")" : "Extractors");
        }
        if (tabEditPostScript != null) {
            boolean hasPs = txtPostScript != null && txtPostScript.getText() != null && !txtPostScript.getText().isBlank();
            tabEditPostScript.setText(hasPs ? "Post-response ●" : "Post-response");
        }
        if (tabEditAssertions != null) {
            long aCount = tblAssertions != null
                    ? tblAssertions.getItems().stream().filter(StepAssertion::isEnabled).count()
                    : 0;
            tabEditAssertions.setText(aCount > 0 ? "Assertions (" + aCount + ")" : "Assertions");
        }
    }


    private TestCase cloneTestCase(TestCase src) {
        TestCase copy = new TestCase(src.getName() + " (Copy)");
        copy.setEnabled(src.isEnabled());
        copy.setDescription(src.getDescription());
        if (src.getTags() != null) {
            copy.setTags(new ArrayList<>(src.getTags()));
        }
        for (TestStep step : src.getSteps()) {
            copy.getSteps().add(CaseWorkspacePane.copyStep(step));
        }
        return copy;
    }

    private void openImportCurlForCase(TestCase tc, List<TestStep> destination) {
        if (tc == null) return;
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(primaryStage);
        dialog.setTitle("Import cURL to Test Case");
        dialog.setHeaderText("Paste a cURL command to add as a new step in: " + tc.getName());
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
                destination.add(step);
                CaseWorkspacePane pane = openCasePanes.get(tc.getId());
                if (pane != null) pane.refreshAll();
                openEditApiOverlay(pane, tc, step);
                return ButtonType.OK;
            } catch (IllegalArgumentException ex) {
                showAlert(Alert.AlertType.ERROR, "Import cURL failed", ex.getMessage());
                return null;
            }
        });
        dialog.showAndWait();
    }

    private void selectTreeItem(Object target) {
        if (projectTreeView == null || target == null) return;
        TreeItem<Object> root = projectTreeView.getRoot();
        if (root == null) return;
        TreeItem<Object> found = findTreeItem(root, target);
        if (found != null) {
            boolean prev = suppressTreeSelection;
            suppressTreeSelection = true;
            try {
                TreeItem<Object> p = found.getParent();
                while (p != null) {
                    p.setExpanded(true);
                    p = p.getParent();
                }
                if (projectTreeView.getSelectionModel().getSelectedItem() != found) {
                    projectTreeView.getSelectionModel().select(found);
                }
            } finally {
                suppressTreeSelection = prev;
            }
        }
    }

    private TreeItem<Object> findTreeItem(TreeItem<Object> current, Object target) {
        if (current == null) return null;
        Object val = current.getValue();
        if (val == target) return current;
        if (val instanceof TestCase a && target instanceof TestCase b && a.getId().equals(b.getId())) {
            return current;
        }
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
                updateEditApiTabBadges();
                if (editingHostPane != null) editingHostPane.refreshStepsCards();
                return ButtonType.OK;
            } catch (IllegalArgumentException ex) {
                showAlert(Alert.AlertType.ERROR, "Import cURL failed", ex.getMessage());
                return null;
            }
        });
        dialog.showAndWait();
    }

    private boolean isLikelyDownloadUrl(String url) {
        if (url == null) return false;
        String path = url.split("[?#]", 2)[0].toLowerCase(Locale.ROOT);
        return path.matches(".*\\.(apk|aab|zip|gz|tgz|tar|7z|rar|pdf|dmg|exe|msi|iso|bin)$");
    }

    private int requestTimeoutForUrl(String url, int configuredTimeoutMs) {
        int timeout = Math.max(1000, configuredTimeoutMs);
        return isLikelyDownloadUrl(url) && timeout <= 10000 ? 600000 : timeout;
    }

    private void openEditApiOverlay(TestCase tc, TestStep step) {
        CaseWorkspacePane pane = tc != null ? openCasePanes.get(tc.getId()) : null;
        openEditApiOverlay(pane, tc, step);
    }

    private String resolveActiveEnvNameForStep() {
        if (selectedTestCase != null && selectedTestCase.getRunConfig() != null) {
            String caseEnv = selectedTestCase.getRunConfig().getEnvironmentName();
            if (caseEnv != null && !caseEnv.isBlank()) {
                return caseEnv.trim();
            }
        }
        return currentProject != null ? currentProject.getActiveEnvironment() : null;
    }

    private static class SingleStepResponse {
        int statusCode;
        String targetUrl;
        String body;
        List<KeyValuePair> responseHeaders = new ArrayList<>();
        String actualRequest;
        long bytes;
        long elapsedMs;
        boolean success;
    }

    private void testSelectedRequest(Button sourceButton) {
        if (selectedStep == null) {
            showAlert(Alert.AlertType.INFORMATION, "Test Request", "Select a test step first.");
            return;
        }

        TestStep step = selectedStep;
        syncCurrentStepTablesToModel();
        HttpRequestConfig requestConfig = step.getRequest();
        final String envName = resolveActiveEnvNameForStep();
        if (sourceButton != null) sourceButton.setDisable(true);
        if (lblEditResponseMeta != null) lblEditResponseMeta.setText("Sending request...");

        Task<SingleStepResponse> task = new Task<>() {
            @Override
            protected SingleStepResponse call() throws Exception {
                long t0 = System.currentTimeMillis();
                String rawWithPath = resolvePathVariables(requestConfig.getResolvedUrl(), requestConfig.getPathVariables(), envName);
                String targetUrl = resolveUrlForEnvironmentName(rawWithPath, envName);
                targetUrl = appendQueryParams(targetUrl, requestConfig.getQueryParams(), envName);
                int timeoutMs = requestTimeoutForUrl(targetUrl, requestConfig.getTimeoutMs());

                HttpRequest.Builder builder = HttpRequest.newBuilder()
                        .uri(URI.create(targetUrl))
                        .timeout(java.time.Duration.ofMillis(timeoutMs));

                List<KeyValuePair> sentHeaders = new ArrayList<>();
                if (requestConfig.getHeaders() != null) {
                    for (KeyValuePair header : requestConfig.getHeaders()) {
                        if (!header.isEnabled() || header.getKey() == null || header.getKey().isBlank()) continue;
                        String hk = header.getKey().trim();
                        String hv = resolveEnvironmentValueForEnv(header.getValue(), envName);
                        sentHeaders.add(new KeyValuePair(true, hk, hv));
                        try {
                            builder.header(hk, hv);
                        } catch (IllegalArgumentException ignored) {
                            // HttpClient rejects restricted headers such as Host/Content-Length.
                        }
                    }
                }

                String body = resolveEnvironmentValueForEnv(requestConfig.getBody(), envName);
                HttpRequest.BodyPublisher publisher = requestConfig.getBodyType() == HttpRequestConfig.BodyType.NONE
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8);
                builder.method(requestConfig.getMethod().name(), publisher);

                StringBuilder curl = new StringBuilder();
                curl.append("curl -X ").append(requestConfig.getMethod().name()).append(" \"").append(targetUrl).append("\"");
                for (KeyValuePair h : sentHeaders) {
                    if ("Host".equalsIgnoreCase(h.getKey()) || "Content-Length".equalsIgnoreCase(h.getKey())) continue;
                    curl.append(" \\\n  -H \"").append(h.getKey()).append(": ").append(h.getValue().replace("\"", "\\\"")).append("\"");
                }
                if (requestConfig.getBodyType() != HttpRequestConfig.BodyType.NONE && !body.isBlank()) {
                    curl.append(" \\\n  --data-raw '").append(body.replace("'", "'\"'\"'")).append("'");
                }
                lastEditCurlCommand = curl.toString();

                StringBuilder actualReq = new StringBuilder();
                actualReq.append(requestConfig.getMethod().name()).append(" ").append(targetUrl).append("\n\nRequest Headers:\n");
                for (KeyValuePair h : sentHeaders) {
                    actualReq.append(h.getKey()).append(": ").append(h.getValue()).append("\n");
                }
                if (requestConfig.getBodyType() != HttpRequestConfig.BodyType.NONE && !body.isBlank()) {
                    actualReq.append("\nRequest Body:\n").append(body);
                }

                HttpClient client = HttpClient.newBuilder()
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(java.time.Duration.ofMillis(timeoutMs))
                        .build();

                SingleStepResponse res = new SingleStepResponse();
                res.targetUrl = targetUrl;
                res.actualRequest = actualReq.toString();

                if (isLikelyDownloadUrl(targetUrl)) {
                    HttpResponse<Void> response = client.send(builder.build(), HttpResponse.BodyHandlers.discarding());
                    res.elapsedMs = Math.max(1, System.currentTimeMillis() - t0);
                    res.statusCode = response.statusCode();
                    res.success = res.statusCode >= 200 && res.statusCode < 400;
                    response.headers().map().forEach((k, vs) -> res.responseHeaders.add(new KeyValuePair(true, k, String.join(", ", vs))));
                    res.bytes = response.headers().firstValueAsLong("Content-Length").orElse(0L);
                    res.body = "Content-Type: " + response.headers().firstValue("Content-Type").orElse("unknown")
                            + "\nContent-Length: " + res.bytes + " bytes\n(Binary download consumed)";
                    return res;
                }

                HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                res.elapsedMs = Math.max(1, System.currentTimeMillis() - t0);
                res.statusCode = response.statusCode();
                res.success = res.statusCode >= 200 && res.statusCode < 400;
                response.headers().map().forEach((k, vs) -> res.responseHeaders.add(new KeyValuePair(true, k, String.join(", ", vs))));
                res.body = response.body() != null ? response.body() : "";
                res.bytes = res.body.getBytes(StandardCharsets.UTF_8).length;
                return res;
            }
        };
        task.setOnSucceeded(e -> {
            if (sourceButton != null) sourceButton.setDisable(false);
            if (selectedStep != step) return;
            showInlineStepResponse(task.getValue());
        });
        task.setOnFailed(e -> {
            if (sourceButton != null) sourceButton.setDisable(false);
            if (selectedStep != step) return;
            String msg = task.getException() == null ? "Unknown error" : task.getException().getMessage();
            if (editResponseEmptyBox != null) { editResponseEmptyBox.setVisible(false); editResponseEmptyBox.setManaged(false); }
            if (editResponseTabs != null) { editResponseTabs.setVisible(true); editResponseTabs.setManaged(true); }
            if (lblEditRespStatusBadge != null) {
                lblEditRespStatusBadge.setText("ERR");
                lblEditRespStatusBadge.setStyle("-fx-background-color: rgba(239,68,68,0.18); -fx-text-fill: #f87171; -fx-border-color: rgba(239,68,68,0.45); -fx-border-radius: 5; -fx-background-radius: 5; -fx-padding: 2 8; -fx-font-weight: bold;");
                lblEditRespStatusBadge.setVisible(true); lblEditRespStatusBadge.setManaged(true);
            }
            if (lblEditResponseMeta != null) lblEditResponseMeta.setText("Request failed");
            if (editRespBodyHolder != null) editRespBodyHolder.getChildren().setAll(createDetailTextArea(msg));
        });
        Thread thread = new Thread(task, "echoload-test-request");
        thread.setDaemon(true);
        thread.start();
    }

    private void showInlineStepResponse(SingleStepResponse res) {
        if (res == null) return;
        if (editResponseEmptyBox != null) {
            editResponseEmptyBox.setVisible(false);
            editResponseEmptyBox.setManaged(false);
        }
        if (editResponseTabs != null) {
            editResponseTabs.setVisible(true);
            editResponseTabs.setManaged(true);
            editResponseTabs.getSelectionModel().select(0);
        }
        if (lblEditRespStatusBadge != null) {
            lblEditRespStatusBadge.setText(String.valueOf(res.statusCode));
            if (res.success) {
                lblEditRespStatusBadge.setStyle("-fx-background-color: rgba(16,185,129,0.18); -fx-text-fill: #34d399; -fx-border-color: rgba(16,185,129,0.45); -fx-border-radius: 5; -fx-background-radius: 5; -fx-padding: 2 8; -fx-font-weight: bold;");
            } else {
                lblEditRespStatusBadge.setStyle("-fx-background-color: rgba(239,68,68,0.18); -fx-text-fill: #f87171; -fx-border-color: rgba(239,68,68,0.45); -fx-border-radius: 5; -fx-background-radius: 5; -fx-padding: 2 8; -fx-font-weight: bold;");
            }
            lblEditRespStatusBadge.setVisible(true);
            lblEditRespStatusBadge.setManaged(true);
        }
        if (lblEditResponseMeta != null) {
            lblEditResponseMeta.setText(res.elapsedMs + " ms   •   " + formatBytes(res.bytes));
        }
        if (btnEditCopyCurl != null) {
            btnEditCopyCurl.setVisible(!lastEditCurlCommand.isBlank());
            btnEditCopyCurl.setManaged(!lastEditCurlCommand.isBlank());
        }
        if (editRespBodyHolder != null) {
            editRespBodyHolder.getChildren().setAll(createBodyViewer(res.body, true));
        }
        if (editRespHeadersHolder != null) {
            editRespHeadersHolder.getChildren().setAll(createKeyValueTable(res.responseHeaders));
        }
        if (editRespCookiesHolder != null) {
            editRespCookiesHolder.getChildren().setAll(createKeyValueTable(extractCookiesFromHeaders(res.responseHeaders)));
        }
        if (txtEditActualRequest != null) {
            txtEditActualRequest.setText(res.actualRequest != null ? res.actualRequest : "");
        }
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

    private String resolvePathVariables(String url, List<KeyValuePair> pathVars, String envName) {
        if (url == null) return "";
        String res = url;
        if (pathVars != null) {
            for (KeyValuePair kv : pathVars) {
                if (!kv.isEnabled() || kv.getKey() == null || kv.getKey().isBlank()) continue;
                String k = kv.getKey().trim();
                String v = resolveEnvironmentValueForEnv(kv.getValue() != null ? kv.getValue() : "", envName);
                if (!v.isEmpty()) {
                    res = res.replace(":" + k, v).replace("{" + k + "}", v);
                }
            }
        }
        return res;
    }

    private String appendQueryParams(String url, List<KeyValuePair> params, String envName) {
        if (params == null || params.isEmpty()) return url;
        StringBuilder result = new StringBuilder(url);
        boolean hasQuery = url.contains("?");
        for (KeyValuePair param : params) {
            if (!param.isEnabled() || param.getKey() == null || param.getKey().isBlank()) continue;
            result.append(hasQuery ? '&' : '?');
            hasQuery = true;
            result.append(URLEncoder.encode(resolveEnvironmentValueForEnv(param.getKey(), envName), StandardCharsets.UTF_8));
            result.append('=').append(URLEncoder.encode(resolveEnvironmentValueForEnv(param.getValue(), envName), StandardCharsets.UTF_8));
        }
        return result.toString();
    }

    private String resolveEnvironmentValue(String value) {
        return resolveEnvironmentValueForEnv(value, currentProject != null ? currentProject.getActiveEnvironment() : null);
    }

    private String resolveEnvironmentValueForEnv(String value, String envName) {
        if (value == null) return "";
        EnvironmentProfile profile = findEnvironment(envName != null && !envName.isBlank() ? envName : (currentProject != null ? currentProject.getActiveEnvironment() : null));
        if (profile == null || profile.getVariables() == null) return value;
        String resolved = value;
        for (KeyValuePair variable : profile.getVariables()) {
            if (variable.isEnabled() && variable.getKey() != null) {
                resolved = resolved.replace("${" + variable.getKey() + "}",
                        variable.getValue() == null ? "" : variable.getValue());
            }
        }
        return resolved;
    }

    private String resolveUrlForEnvironment(String requestUrl) {
        return resolveUrlForEnvironmentName(requestUrl, currentProject != null ? currentProject.getActiveEnvironment() : null);
    }

    private String resolveUrlForEnvironmentName(String requestUrl, String envName) {
        String request = resolveEnvironmentValueForEnv(requestUrl == null ? "" : requestUrl.trim(), envName);
        if (request.startsWith("http://") || request.startsWith("https://")) {
            return request;
        }
        EnvironmentProfile profile = findEnvironment(envName != null && !envName.isBlank() ? envName : (currentProject != null ? currentProject.getActiveEnvironment() : null));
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

    private Node buildPostScriptView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        Label info = new Label("\uD83D\uDCA1 เก็บค่าจาก response ไว้ในตัวแปรเพื่อใช้ใน flow ต่อไป เช่น ${token}\n" +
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
            if (selectedStep != null) {
                selectedStep.setPostScript(newValue);
                updateEditApiTabBadges();
            }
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
        colEn.setCellValueFactory(d -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(d.getValue().isEnabled());
            prop.addListener((obs, o, n) -> {
                d.getValue().setEnabled(n != null && n);
                updateEditApiTabBadges();
            });
            return prop;
        });
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<KeyValuePair, String> colKey = new TableColumn<>("Key");
        colKey.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getKey()));
        colKey.setCellFactory(column -> commitOnFocusLostCell());
        colKey.setOnEditCommit(e -> { e.getRowValue().setKey(e.getNewValue()); updateEditApiTabBadges(); });
        colKey.setPrefWidth(180);

        TableColumn<KeyValuePair, String> colVal = new TableColumn<>("Value");
        colVal.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getValue()));
        colVal.setCellFactory(column -> commitOnFocusLostCell());
        colVal.setOnEditCommit(e -> { e.getRowValue().setValue(e.getNewValue()); updateEditApiTabBadges(); });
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
                updateEditApiTabBadges();
            }
        });

        Button btnPresetJson = new Button("+ Content-Type: application/json");
        btnPresetJson.getStyleClass().add("btn-action-small");
        btnPresetJson.setOnAction(e -> {
            if (selectedStep != null) {
                upsertHeader("Content-Type", "application/json");
                updateEditApiTabBadges();
            }
        });

        Button btnPresetAuth = new Button("+ Authorization: Bearer ${token}");
        btnPresetAuth.getStyleClass().add("btn-action-small");
        btnPresetAuth.setOnAction(e -> {
            if (selectedStep != null) {
                upsertHeader("Authorization", "Bearer ${token}");
                updateEditApiTabBadges();
            }
        });

        Button btnDelete = new Button("- Remove Selected");
        btnDelete.getStyleClass().add("btn-secondary");
        btnDelete.setOnAction(e -> {
            KeyValuePair sel = tblHeaders.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getRequest().getHeaders().remove(sel);
                tblHeaders.getItems().remove(sel);
                updateEditApiTabBadges();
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

    private TextFieldTableCell<KeyValuePair, String> pathVariableCell(
            BiConsumer<KeyValuePair, String> updateValue) {
        return new TextFieldTableCell<>() {
            private TextField editor;
            private ChangeListener<String> textListener;
            private ChangeListener<Boolean> focusListener;

            @Override
            public void startEdit() {
                super.startEdit();
                if (!isEditing() || !(getGraphic() instanceof TextField textField)
                        || getTableRow() == null || getTableRow().getItem() == null) return;

                stopTracking();
                KeyValuePair item = getTableRow().getItem();
                editor = textField;
                textListener = (obs, oldText, newText) -> {
                    if (isEditing() && getTableRow() != null && getTableRow().getItem() == item) {
                        updateValue.accept(item, newText);
                    }
                };
                focusListener = (obs, wasFocused, isFocused) -> {
                    if (!isFocused && isEditing()) commitEdit(textField.getText());
                };
                editor.textProperty().addListener(textListener);
                editor.focusedProperty().addListener(focusListener);
            }

            @Override
            public void commitEdit(String value) {
                stopTracking();
                super.commitEdit(value);
            }

            @Override
            public void cancelEdit() {
                stopTracking();
                super.cancelEdit();
            }

            private void stopTracking() {
                if (editor != null) {
                    if (textListener != null) editor.textProperty().removeListener(textListener);
                    if (focusListener != null) editor.focusedProperty().removeListener(focusListener);
                }
                editor = null;
                textListener = null;
                focusListener = null;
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
        colEn.setCellValueFactory(d -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(d.getValue().isEnabled());
            prop.addListener((obs, o, n) -> {
                d.getValue().setEnabled(n != null && n);
                updateEditApiTabBadges();
            });
            return prop;
        });
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<KeyValuePair, String> colKey = new TableColumn<>("Parameter Name");
        colKey.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getKey()));
        colKey.setCellFactory(column -> commitOnFocusLostCell());
        colKey.setOnEditCommit(e -> { e.getRowValue().setKey(e.getNewValue()); updateEditApiTabBadges(); });
        colKey.setPrefWidth(200);

        TableColumn<KeyValuePair, String> colVal = new TableColumn<>("Value");
        colVal.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getValue()));
        colVal.setCellFactory(column -> commitOnFocusLostCell());
        colVal.setOnEditCommit(e -> { e.getRowValue().setValue(e.getNewValue()); updateEditApiTabBadges(); });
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
                updateEditApiTabBadges();
            }
        });

        Button btnDel = new Button("- Remove Selected");
        btnDel.getStyleClass().add("btn-secondary");
        btnDel.setOnAction(e -> {
            KeyValuePair sel = tblParams.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getRequest().getQueryParams().remove(sel);
                tblParams.getItems().remove(sel);
                updateEditApiTabBadges();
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
                updateEditApiTabBadges();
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
                updateEditApiTabBadges();
            }
        });

        top.getChildren().addAll(lblType, cmbBodyType, btnSample);

        txtBodyContent = new TextArea();
        txtBodyContent.setPromptText("Enter request body here (supports variables like ${username}, ${token})...");
        VBox.setVgrow(txtBodyContent, Priority.ALWAYS);
        txtBodyContent.textProperty().addListener((obs, o, n) -> {
            if (selectedStep != null) {
                selectedStep.getRequest().setBody(n);
                updateEditApiTabBadges();
            }
        });

        box.getChildren().addAll(top, txtBodyContent);
        return box;
    }

    private Node buildExtractorsView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        Label info = new Label("\uD83D\uDD17 Extract variables from response to pass to subsequent steps (Correlation / Chaining)");
        info.setStyle("-fx-text-fill: #93c5fd;");

        tblExtractors = new TableView<>();
        tblExtractors.setEditable(true);
        VBox.setVgrow(tblExtractors, Priority.ALWAYS);

        TableColumn<VariableExtractor, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(d -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(d.getValue().isEnabled());
            prop.addListener((obs, o, n) -> {
                d.getValue().setEnabled(n != null && n);
                updateEditApiTabBadges();
            });
            return prop;
        });
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<VariableExtractor, String> colVar = new TableColumn<>("Variable Name");
        colVar.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getVariableName()));
        colVar.setCellFactory(column -> commitOnFocusLostCell());
        colVar.setOnEditCommit(e -> { e.getRowValue().setVariableName(e.getNewValue()); updateEditApiTabBadges(); });
        colVar.setPrefWidth(160);

        TableColumn<VariableExtractor, String> colExpr = new TableColumn<>("JSONPath / Regex Expression");
        colExpr.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getExpression()));
        colExpr.setCellFactory(column -> commitOnFocusLostCell());
        colExpr.setOnEditCommit(e -> { e.getRowValue().setExpression(e.getNewValue()); updateEditApiTabBadges(); });
        colExpr.setPrefWidth(240);

        TableColumn<VariableExtractor, String> colDef = new TableColumn<>("Default Value");
        colDef.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDefaultValue()));
        colDef.setCellFactory(column -> commitOnFocusLostCell());
        colDef.setOnEditCommit(e -> { e.getRowValue().setDefaultValue(e.getNewValue()); updateEditApiTabBadges(); });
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
                updateEditApiTabBadges();
            }
        });

        Button btnDel = new Button("- Remove Selected");
        btnDel.getStyleClass().add("btn-secondary");
        btnDel.setOnAction(e -> {
            VariableExtractor sel = tblExtractors.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getExtractors().remove(sel);
                tblExtractors.getItems().remove(sel);
                updateEditApiTabBadges();
            }
        });

        btnRow.getChildren().addAll(btnAdd, btnDel);
        box.getChildren().addAll(info, tblExtractors, btnRow);
        return box;
    }

    private Node buildAssertionsView() {
        VBox box = new VBox(8);
        box.setPadding(new Insets(10));

        Label info = new Label("\u2705 Assertions to validate response correctness (Status Code, Body Text, Max Latency)");
        info.setStyle("-fx-text-fill: #93c5fd;");

        tblAssertions = new TableView<>();
        tblAssertions.setEditable(true);
        VBox.setVgrow(tblAssertions, Priority.ALWAYS);

        TableColumn<StepAssertion, Boolean> colEn = new TableColumn<>("En");
        colEn.setCellValueFactory(d -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(d.getValue().isEnabled());
            prop.addListener((obs, o, n) -> {
                d.getValue().setEnabled(n != null && n);
                updateEditApiTabBadges();
            });
            return prop;
        });
        colEn.setCellFactory(CheckBoxTableCell.forTableColumn(colEn));
        colEn.setPrefWidth(40);

        TableColumn<StepAssertion, String> colType = new TableColumn<>("Assertion Type");
        colType.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getType().name()));
        colType.setPrefWidth(180);

        TableColumn<StepAssertion, String> colExp = new TableColumn<>("Expected Value");
        colExp.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getExpectedValue()));
        colExp.setCellFactory(column -> commitOnFocusLostCell());
        colExp.setOnEditCommit(e -> { e.getRowValue().setExpectedValue(e.getNewValue()); updateEditApiTabBadges(); });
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
                updateEditApiTabBadges();
            }
        });

        Button btnAddBody = new Button("+ Assert Body Contains");
        btnAddBody.getStyleClass().add("btn-action-small");
        btnAddBody.setOnAction(e -> {
            if (selectedStep != null) {
                StepAssertion a = new StepAssertion(StepAssertion.Type.RESPONSE_BODY_CONTAINS, "success");
                selectedStep.getAssertions().add(a);
                tblAssertions.getItems().add(a);
                updateEditApiTabBadges();
            }
        });

        Button btnAddDuration = new Button("+ Assert Max Latency < 2000ms");
        btnAddDuration.getStyleClass().add("btn-action-small");
        btnAddDuration.setOnAction(e -> {
            if (selectedStep != null) {
                StepAssertion a = new StepAssertion(StepAssertion.Type.RESPONSE_TIME_LT, "2000");
                selectedStep.getAssertions().add(a);
                tblAssertions.getItems().add(a);
                updateEditApiTabBadges();
            }
        });

        Button btnDel = new Button("- Remove Selected");
        btnDel.getStyleClass().add("btn-secondary");
        btnDel.setOnAction(e -> {
            StepAssertion sel = tblAssertions.getSelectionModel().getSelectedItem();
            if (sel != null && selectedStep != null) {
                selectedStep.getAssertions().remove(sel);
                tblAssertions.getItems().remove(sel);
                updateEditApiTabBadges();
            }
        });

        btnRow.getChildren().addAll(btnAddCode, btnAddBody, btnAddDuration, btnDel);
        box.getChildren().addAll(info, tblAssertions, btnRow);
        return box;
    }

    private void buildTestResultsOverlay() {
        testResultsOverlay = new BorderPane();
        testResultsOverlay.getStyleClass().add("overlay-drawer-pane");

        // Top Bar: ? Test Results | Case Title | Status | Stop
        HBox topBar = new HBox(12);
        topBar.getStyleClass().add("overlay-top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);

        Button btnClose = new Button("\u2715  Test Results");
        btnClose.getStyleClass().add("overlay-close-btn");
        btnClose.setOnAction(e -> closeTestResultsOverlay());

        lblResultsTitle = new Label("");
        lblResultsTitle.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12.5px; -fx-font-weight: 600;");

        lblResultsOverlayStatus = new Label("IDLE");
        lblResultsOverlayStatus.getStyleClass().add("status-pill-idle");

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        btnOverlayStop = new Button("\u23F9  Stop Run");
        btnOverlayStop.getStyleClass().add("btn-danger");
        btnOverlayStop.setVisible(false);
        btnOverlayStop.setManaged(false);
        btnOverlayStop.setOnAction(e -> stopLoadTest());

        topBar.getChildren().addAll(btnClose, lblResultsTitle, lblResultsOverlayStatus, sp, btnOverlayStop);
        testResultsOverlay.setTop(topBar);

        // Main Center VBox: Context Banner + Live Progress + TabPane(Overview, Failure, Detailed Report)
        VBox mainBox = new VBox(10);
        mainBox.setPadding(new Insets(12, 18, 12, 18));

        lblResultsContextBanner = new Label("Ready");
        lblResultsContextBanner.getStyleClass().add("results-context-banner");
        lblResultsContextBanner.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12.5px; -fx-font-weight: 600;");
        lblResultsContextBanner.setMaxWidth(Double.MAX_VALUE);

        // Progress Bar Box
        liveProgressBox = new VBox(6);
        liveProgressBox.setStyle(
                "-fx-background-color: #181c28; -fx-background-radius: 8px; -fx-border-color: #262d40; " +
                "-fx-border-radius: 8px; -fx-padding: 8px 14px;"
        );
        HBox progressHeader = new HBox(10);
        progressHeader.setAlignment(Pos.CENTER_LEFT);

        Label lblProgressTitle = new Label("Progress:");
        lblProgressTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #94a3b8; -fx-font-size: 12px;");

        lblProgressDetail = new Label("Ready to start");
        lblProgressDetail.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px;");

        Region progSpacer = new Region();
        HBox.setHgrow(progSpacer, Priority.ALWAYS);

        tagActiveVU = createMetricTag("\uD83D\uDC65 0 VU", "#60a5fa", "#1e3a8a");
        tagTotalRequests = createMetricTag("\uD83D\uDCE8 0 Requests", "#c084fc", "#581c87");
        tagTotalBandwidth = createMetricTag("\uD83C\uDF10 0 B", "#38bdf8", "#0369a1");
        tagAvgBandwidth = createMetricTag("\uD83D\uDCE6 0 B/req", "#34d399", "#065f46");

        HBox tagsBox = new HBox(8, tagActiveVU, tagTotalRequests, tagTotalBandwidth, tagAvgBandwidth);
        tagsBox.setAlignment(Pos.CENTER_LEFT);

        lblProgressPercent = new Label("0.0%");
        lblProgressPercent.setStyle("-fx-font-weight: bold; -fx-text-fill: #38bdf8; -fx-font-size: 13px;");

        progressHeader.getChildren().addAll(lblProgressTitle, lblProgressDetail, progSpacer, tagsBox, lblProgressPercent);

        progressBar = new ProgressBar(0.0);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        progressBar.setPrefHeight(10);
        progressBar.setStyle("-fx-accent: #8b5cf6;");

        liveProgressBox.getChildren().addAll(progressHeader, progressBar);

        // Results Sub-Tabs matching Screenshot 8 (Overview | Failure | Detailed Report & SLA)
        resultsTabPane = new TabPane();
        resultsTabPane.getStyleClass().add("log-tab-pane");
        VBox.setVgrow(resultsTabPane, Priority.ALWAYS);

        Tab tabOverview = new Tab("Overview");
        tabOverview.setClosable(false);
        tabOverview.setContent(buildOverviewTabContent());

        Tab tabFailure = new Tab("Failure");
        tabFailure.setClosable(false);
        tabFailure.setContent(buildFailureTabContent());

        Tab tabDetailed = new Tab("Charts & Report");
        tabDetailed.setClosable(false);
        tabDetailed.setContent(buildSummaryReportTab());

        resultsTabPane.getTabs().addAll(tabOverview, tabFailure, tabDetailed);

        mainBox.getChildren().addAll(lblResultsContextBanner, liveProgressBox, resultsTabPane);
        testResultsOverlay.setCenter(mainBox);
    }

    private void openResultsOverlayInPane(CaseWorkspacePane hostPane, String title, String bannerText, boolean liveMode) {
        ensureTestResultsOverlayBuilt();
        if (activeResultsHostPane != null && activeResultsHostPane != hostPane) {
            activeResultsHostPane.closeOverlay();
        }
        if (standaloneResultsTab != null && hostPane != null && standaloneResultsTab.getContent() == testResultsOverlay) {
            standaloneResultsTab.setContent(null);
        }
        this.activeResultsHostPane = hostPane;

        if (lblResultsTitle != null) lblResultsTitle.setText(title != null ? title : "");
        if (lblResultsContextBanner != null) lblResultsContextBanner.setText(bannerText != null ? bannerText : "");
        if (btnOverlayStop != null) {
            btnOverlayStop.setVisible(liveMode);
            btnOverlayStop.setManaged(liveMode);
            btnOverlayStop.setDisable(!liveMode);
        }
        if (resultsTabPane != null) {
            resultsTabPane.setVisible(true);
            resultsTabPane.getSelectionModel().select(0);
        }

        if (hostPane != null) {
            hostPane.showOverlay(testResultsOverlay);
        } else if (workspaceTabPane != null) {
            if (standaloneResultsTab == null) {
                standaloneResultsTab = new Tab("\uD83D\uDCCA Test Results");
                standaloneResultsTab.setClosable(true);
                standaloneResultsTab.setOnCloseRequest(e -> selectAdjacentTabBeforeClose(standaloneResultsTab));
                standaloneResultsTab.setOnClosed(e -> standaloneResultsTab.setContent(null));
            }
            standaloneResultsTab.setText("\uD83D\uDCCA " + (title != null && !title.isBlank() ? title : "Test Results"));
            standaloneResultsTab.setContent(testResultsOverlay);
            suppressPlusTabCreation = true;
            try {
                if (!workspaceTabPane.getTabs().contains(standaloneResultsTab)) {
                    int plusIdx = workspaceTabPane.getTabs().indexOf(plusTab);
                    if (plusIdx >= 0) workspaceTabPane.getTabs().add(plusIdx, standaloneResultsTab);
                    else workspaceTabPane.getTabs().add(standaloneResultsTab);
                }
                workspaceTabPane.getSelectionModel().select(standaloneResultsTab);
            } finally {
                Platform.runLater(() -> suppressPlusTabCreation = false);
            }
        }
    }

    private void closeTestResultsOverlay() {
        if (activeResultsHostPane != null) {
            activeResultsHostPane.closeOverlay();
            activeResultsHostPane = null;
        } else if (standaloneResultsTab != null && workspaceTabPane != null && workspaceTabPane.getTabs().contains(standaloneResultsTab)) {
            selectAdjacentTabBeforeClose(standaloneResultsTab);
            workspaceTabPane.getTabs().remove(standaloneResultsTab);
            standaloneResultsTab.setContent(null);
        }
    }

    private void openReportViewerForEntry(TestRunStorage.Entry entry, CaseWorkspacePane hostPane, boolean showCharts) {
        if (entry == null || entry.file == null) return;
        if (jmeterManager.isRunning()) {
            showAlert(Alert.AlertType.INFORMATION, "Test Running", "Please wait for the active test run to finish before opening a saved report.");
            return;
        }
        String caseTitle = entry.displayCaseName();
        String mode = "FUNCTIONAL".equalsIgnoreCase(entry.runMode) ? "Functional" : (entry.loadProfile != null && !entry.loadProfile.isBlank() ? entry.loadProfile : "Fixed");
        String env = entry.environmentName != null && !entry.environmentName.isBlank() ? entry.environmentName : "Default";
        String td = entry.testDataName != null && !entry.testDataName.isBlank() ? entry.testDataName : "No Test Data";
        String banner = env + "  \u2502  " + entry.vus + "VU  ?  " + entry.durationSeconds() + "s  ?  " + mode + "  \u2502  " + td;

        ensureTestResultsOverlayBuilt();
        selectedSavedRun = entry.file;
        savedLogPage = 0;
        if (lblResultsOverlayStatus != null) {
            lblResultsOverlayStatus.setText(entry.status != null ? entry.status : "SAVED");
            lblResultsOverlayStatus.getStyleClass().removeAll("status-pill-running");
            if (!lblResultsOverlayStatus.getStyleClass().contains("status-pill-idle")) {
                lblResultsOverlayStatus.getStyleClass().add("status-pill-idle");
            }
        }
        openResultsOverlayInPane(hostPane, caseTitle + " (" + entry.timestamp() + ")", banner, false);
        if (showCharts) resultsTabPane.getSelectionModel().selectLast();
        resultsTabPane.setVisible(false);
        lblProgressDetail.setText("Loading saved report...");
        loadSavedRunIntoResultsOverlay(entry.file);
    }

    private Node buildOverviewTabContent() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(10, 4, 12, 4));

        // 1. Top 4 KPI Cards Row (Screenshot 8 style)
        Node kpiCards = buildOverviewKpiCards();

        // 2. Real-time Performance Graph
        perfGraphCardNode = buildPerformanceGraphCard();

        // 3. Saved Request Pager + Live Log Tabs
        savedRequestPagerBar = buildSavedRequestPager();
        TabPane logTabPane = buildLiveLogTabPane();
        logTabPane.setPrefHeight(360);
        logTabPane.setMinHeight(260);
        VBox.setVgrow(logTabPane, Priority.ALWAYS);

        container.getChildren().addAll(kpiCards, perfGraphCardNode, savedRequestPagerBar, logTabPane);

        ScrollPane scroll = new ScrollPane(container);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-border-width: 0;");
        return scroll;
    }

    private Node buildOverviewKpiCards() {
        HBox row = new HBox(12);
        row.setFillHeight(true);

        // Card 1: Request sent + Failure rate Donut Ring
        HBox card1 = new HBox(14);
        card1.getStyleClass().add("overview-kpi-card");
        card1.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(card1, Priority.ALWAYS);

        VBox c1Left = new VBox(6);
        Label c1Title = new Label("Request sent");
        c1Title.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 13px;");
        Label c1Sub1 = new Label("Failed requests");
        c1Sub1.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        lblOvFailedReq = new Label("0");
        lblOvFailedReq.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 16px;");
        Label c1Sub2 = new Label("Total Requests");
        c1Sub2.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        lblOvTotalReq = new Label("0");
        lblOvTotalReq.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 16px;");
        c1Left.getChildren().addAll(c1Title, c1Sub1, lblOvFailedReq, c1Sub2, lblOvTotalReq);

        Region c1Sp = new Region();
        HBox.setHgrow(c1Sp, Priority.ALWAYS);

        Pane donutPane = new Pane();
        donutPane.setPrefSize(86, 86);
        donutPane.setMinSize(86, 86);
        donutPane.setMaxSize(86, 86);

        Circle bgRing = new Circle(43, 43, 35);
        bgRing.setFill(Color.TRANSPARENT);
        bgRing.setStroke(Color.web("#252d42"));
        bgRing.setStrokeWidth(7);

        arcFailRing = new Arc(43, 43, 35, 35, 90, 0);
        arcFailRing.setType(ArcType.OPEN);
        arcFailRing.setFill(Color.TRANSPARENT);
        arcFailRing.setStroke(Color.web("#ef4444"));
        arcFailRing.setStrokeWidth(7);
        arcFailRing.setStrokeLineCap(StrokeLineCap.ROUND);

        VBox donutCenter = new VBox(1);
        donutCenter.setAlignment(Pos.CENTER);
        donutCenter.setPrefSize(86, 86);
        lblOvFailRatePct = new Label("0.00%");
        lblOvFailRatePct.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 12.5px;");
        Label lblFailSub = new Label("Failure rate");
        lblFailSub.setStyle("-fx-text-fill: #64748b; -fx-font-size: 9.5px;");
        donutCenter.getChildren().addAll(lblOvFailRatePct, lblFailSub);

        donutPane.getChildren().addAll(bgRing, arcFailRing, donutCenter);
        card1.getChildren().addAll(c1Left, c1Sp, donutPane);

        // Card 2: Response Time (Avg / Min / Max)
        VBox card2 = new VBox(10);
        card2.getStyleClass().add("overview-kpi-card");
        HBox.setHgrow(card2, Priority.ALWAYS);

        Label c2Title = new Label("Response Time");
        c2Title.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 13px;");

        HBox c2Top = new HBox(10);
        c2Top.setAlignment(Pos.CENTER_LEFT);
        Label c2Icon = new Label("KB");
        c2Icon.setStyle("-fx-background-color: rgba(139,92,246,0.16); -fx-text-fill: #a78bfa; -fx-background-radius: 16; -fx-min-width: 32; -fx-min-height: 32; -fx-alignment: CENTER; -fx-font-size: 14px;");
        VBox c2AvgBox = new VBox(2);
        Label c2AvgSub = new Label("Avg. Resp. Time(ms)");
        c2AvgSub.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        lblOvAvgRt = new Label("0.00");
        lblOvAvgRt.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 17px;");
        c2AvgBox.getChildren().addAll(c2AvgSub, lblOvAvgRt);
        c2Top.getChildren().addAll(c2Icon, c2AvgBox);

        Separator c2Sep = new Separator();
        HBox c2Bottom = new HBox(24);
        VBox c2MinBox = new VBox(2);
        Label c2MinLbl = new Label("Min (ms)");
        c2MinLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        lblOvMinRt = new Label("0");
        lblOvMinRt.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 14px;");
        c2MinBox.getChildren().addAll(c2MinLbl, lblOvMinRt);

        VBox c2MaxBox = new VBox(2);
        Label c2MaxLbl = new Label("Max (ms)");
        c2MaxLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        lblOvMaxRt = new Label("0");
        lblOvMaxRt.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 14px;");
        c2MaxBox.getChildren().addAll(c2MaxLbl, lblOvMaxRt);
        c2Bottom.getChildren().addAll(c2MinBox, c2MaxBox);
        card2.getChildren().addAll(c2Title, c2Top, c2Sep, c2Bottom);

        // Card 3: TPS (TPS / Min TPS / Max TPS)
        VBox card3 = new VBox(10);
        card3.getStyleClass().add("overview-kpi-card");
        HBox.setHgrow(card3, Priority.ALWAYS);

        Label c3Title = new Label("TPS");
        c3Title.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 13px;");

        HBox c3Top = new HBox(10);
        c3Top.setAlignment(Pos.CENTER_LEFT);
        Label c3Icon = new Label("TPS");
        c3Icon.setStyle("-fx-background-color: rgba(139,92,246,0.16); -fx-text-fill: #a78bfa; -fx-background-radius: 16; -fx-min-width: 32; -fx-min-height: 32; -fx-alignment: CENTER; -fx-font-size: 9.5px; -fx-font-weight: bold;");
        VBox c3AvgBox = new VBox(2);
        Label c3AvgSub = new Label("TPS");
        c3AvgSub.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        lblOvTps = new Label("0.00");
        lblOvTps.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 17px;");
        c3AvgBox.getChildren().addAll(c3AvgSub, lblOvTps);
        c3Top.getChildren().addAll(c3Icon, c3AvgBox);

        Separator c3Sep = new Separator();
        HBox c3Bottom = new HBox(24);
        VBox c3MinBox = new VBox(2);
        Label c3MinLbl = new Label("Min TPS");
        c3MinLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        lblOvMinTps = new Label("0.00");
        lblOvMinTps.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 14px;");
        c3MinBox.getChildren().addAll(c3MinLbl, lblOvMinTps);

        VBox c3MaxBox = new VBox(2);
        Label c3MaxLbl = new Label("Max TPS");
        c3MaxLbl.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11px;");
        lblOvMaxTps = new Label("0.00");
        lblOvMaxTps.setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: bold; -fx-font-size: 14px;");
        c3MaxBox.getChildren().addAll(c3MaxLbl, lblOvMaxTps);
        c3Bottom.getChildren().addAll(c3MinBox, c3MaxBox);
        card3.getChildren().addAll(c3Title, c3Top, c3Sep, c3Bottom);

        // Card 4: Avg. Accepted Traffic + Requests /second
        VBox card4 = new VBox(14);
        card4.getStyleClass().add("overview-kpi-card");
        card4.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(card4, Priority.ALWAYS);

        HBox c4Row1 = new HBox(10);
        c4Row1.setAlignment(Pos.CENTER_LEFT);
        Label c4Icon1 = new Label("KB");
        c4Icon1.setStyle("-fx-background-color: rgba(139,92,246,0.16); -fx-text-fill: #a78bfa; -fx-background-radius: 16; -fx-min-width: 32; -fx-min-height: 32; -fx-alignment: CENTER; -fx-font-weight: bold;");
        VBox c4V1 = new VBox(2);
        Label c4L1 = new Label("Avg. Accepted Traffic");
        c4L1.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        lblOvAvgTraffic = new Label("0.00 KB/s");
        lblOvAvgTraffic.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 16px;");
        c4V1.getChildren().addAll(c4L1, lblOvAvgTraffic);
        c4Row1.getChildren().addAll(c4Icon1, c4V1);

        HBox c4Row2 = new HBox(10);
        c4Row2.setAlignment(Pos.CENTER_LEFT);
        Label c4Icon2 = new Label("QPS");
        c4Icon2.setStyle("-fx-background-color: rgba(139,92,246,0.16); -fx-text-fill: #a78bfa; -fx-background-radius: 16; -fx-min-width: 32; -fx-min-height: 32; -fx-alignment: CENTER; -fx-font-size: 9.5px; -fx-font-weight: bold;");
        VBox c4V2 = new VBox(2);
        Label c4L2 = new Label("Requests /second");
        c4L2.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        lblOvQps = new Label("0.00");
        lblOvQps.setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 16px;");
        c4V2.getChildren().addAll(c4L2, lblOvQps);
        c4Row2.getChildren().addAll(c4Icon2, c4V2);

        card4.getChildren().addAll(c4Row1, c4Row2);

        row.getChildren().addAll(card1, card2, card3, card4);
        return row;
    }

    private Node buildFailureTabContent() {
        VBox box = new VBox(10);
        box.setPadding(new Insets(10, 4, 10, 4));
        VBox.setVgrow(box, Priority.ALWAYS);

        Label hint = new Label("Failed Requests (click any row to inspect Request / Response & Copy cURL)");
        hint.setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold; -fx-font-size: 12.5px;");

        failedOnlyRecords = new FilteredList<>(liveRecordsList, r -> r != null && !r.isSuccess());
        tblFailureLogs = new TableView<>(failedOnlyRecords);
        tblFailureLogs.setPlaceholder(new Label("No failed requests recorded."));
        VBox.setVgrow(tblFailureLogs, Priority.ALWAYS);

        TableColumn<SampleResultRecord, String> colTime = new TableColumn<>("Time");
        colTime.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFormattedTime()));
        colTime.setPrefWidth(95);

        TableColumn<SampleResultRecord, String> colStep = new TableColumn<>("Test Step");
        colStep.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSampleLabel()));
        colStep.setPrefWidth(250);

        TableColumn<SampleResultRecord, String> colMethod = new TableColumn<>("Method");
        colMethod.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMethod()));
        colMethod.setPrefWidth(75);

        TableColumn<SampleResultRecord, String> colCode = new TableColumn<>("Code");
        colCode.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getResponseCode()));
        colCode.setPrefWidth(70);

        TableColumn<SampleResultRecord, String> colLat = new TableColumn<>("Latency");
        colLat.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getResponseTimeMs() + " ms"));
        colLat.setPrefWidth(90);

        TableColumn<SampleResultRecord, String> colMsg = new TableColumn<>("Error / Message");
        colMsg.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMessage()));
        colMsg.setPrefWidth(360);

        tblFailureLogs.getColumns().addAll(colTime, colStep, colMethod, colCode, colLat, colMsg);
        tblFailureLogs.setOnMouseClicked(e -> {
            SampleResultRecord sel = tblFailureLogs.getSelectionModel().getSelectedItem();
            if (sel != null) showLiveRequestDetails(sel);
        });

        box.getChildren().addAll(hint, tblFailureLogs);
        return box;
    }

    private void updateOverviewCardsLive(LiveMetricsSnapshot snap) {
        if (snap == null) return;
        if (lblOvFailedReq != null) lblOvFailedReq.setText(String.format("%,d", snap.totalErrors));
        if (lblOvTotalReq != null) lblOvTotalReq.setText(String.format("%,d", snap.totalRequests));
        if (lblOvFailRatePct != null) lblOvFailRatePct.setText(String.format("%.2f%%", snap.errorRate));
        if (arcFailRing != null) {
            double pct = Math.min(100.0, Math.max(0.0, snap.errorRate));
            arcFailRing.setLength(-360.0 * (pct / 100.0));
        }
        if (lblOvAvgRt != null) lblOvAvgRt.setText(String.format("%.2f", snap.avgLatency));
        long minRt = Long.MAX_VALUE;
        long maxRt = 0;
        for (StepSummaryStat s : metricsCollector.getStepSummaries()) {
            if (s.getCount() > 0) {
                minRt = Math.min(minRt, s.getMinResponseTime());
                maxRt = Math.max(maxRt, s.getMaxResponseTime());
            }
        }
        if (lblOvMinRt != null) lblOvMinRt.setText(String.valueOf(minRt == Long.MAX_VALUE ? 0 : minRt));
        if (lblOvMaxRt != null) lblOvMaxRt.setText(String.valueOf(maxRt));

        double minTps = Double.MAX_VALUE;
        double maxTps = snap.currentTps;
        for (PerfDataPoint p : perfHistory) {
            if (p.tps > 0 && p.tps < minTps) minTps = p.tps;
            if (p.tps > maxTps) maxTps = p.tps;
        }
        if (minTps == Double.MAX_VALUE) minTps = snap.currentTps;
        if (lblOvTps != null) lblOvTps.setText(String.format("%.2f", snap.currentTps));
        if (lblOvMinTps != null) lblOvMinTps.setText(String.format("%.2f", minTps));
        if (lblOvMaxTps != null) lblOvMaxTps.setText(String.format("%.2f", maxTps));

        double kbps = (snap.totalBytes / 1024.0) / Math.max(1L, snap.elapsedSeconds);
        if (lblOvAvgTraffic != null) lblOvAvgTraffic.setText(String.format("%.2f KB/s", kbps));
        if (lblOvQps != null) lblOvQps.setText(String.format("%.2f", snap.overallTps));
    }

    private void updateOverviewCardsFromReport(JMeterReportData data) {
        if (data == null) return;
        if (lblOvFailedReq != null) lblOvFailedReq.setText(String.format("%,d", data.getTotalFail()));
        if (lblOvTotalReq != null) lblOvTotalReq.setText(String.format("%,d", data.getTotalSamples()));
        if (lblOvFailRatePct != null) lblOvFailRatePct.setText(String.format("%.2f%%", data.getFailPct()));
        if (arcFailRing != null) {
            double pct = Math.min(100.0, Math.max(0.0, data.getFailPct()));
            arcFailRing.setLength(-360.0 * (pct / 100.0));
        }
        if (lblOvAvgRt != null) lblOvAvgRt.setText(String.format("%.2f", data.getAvgLatency()));

        long minRt = 0;
        long maxRt = 0;
        if (data.getTotalRow() != null) {
            minRt = data.getTotalRow().getMin();
            maxRt = data.getTotalRow().getMax();
        } else if (!data.getRows().isEmpty()) {
            long mn = Long.MAX_VALUE;
            long mx = 0;
            for (JMeterSummaryRow r : data.getRows()) {
                mn = Math.min(mn, r.getMin());
                mx = Math.max(mx, r.getMax());
            }
            minRt = mn == Long.MAX_VALUE ? 0 : mn;
            maxRt = mx;
        }
        if (lblOvMinRt != null) lblOvMinRt.setText(String.valueOf(minRt));
        if (lblOvMaxRt != null) lblOvMaxRt.setText(String.valueOf(maxRt));

        double minTps = Double.MAX_VALUE;
        double maxTps = data.getOverallTps();
        for (PerfDataPoint p : perfHistory) {
            if (p.tps > 0 && p.tps < minTps) minTps = p.tps;
            if (p.tps > maxTps) maxTps = p.tps;
        }
        if (minTps == Double.MAX_VALUE) minTps = data.getOverallTps();
        if (lblOvTps != null) lblOvTps.setText(String.format("%.2f", data.getOverallTps()));
        if (lblOvMinTps != null) lblOvMinTps.setText(String.format("%.2f", minTps));
        if (lblOvMaxTps != null) lblOvMaxTps.setText(String.format("%.2f", maxTps));

        if (lblOvAvgTraffic != null) lblOvAvgTraffic.setText(String.format("%.2f KB/s", data.getReceivedKBps()));
        if (lblOvQps != null) lblOvQps.setText(String.format("%.2f", data.getOverallTps()));
    }

    private Node buildSavedRequestPager() {
        Button previous = new Button("Previous Requests");
        Button next = new Button("Next Requests");
        previous.getStyleClass().add("btn-secondary");
        next.getStyleClass().add("btn-secondary");
        previous.setOnAction(e -> {
            if (!jmeterManager.isRunning() && activeRun == null && savedLogPage > 0) { savedLogPage--; loadSavedMonitor(); }
        });
        next.setOnAction(e -> {
            if (!jmeterManager.isRunning() && activeRun == null && (long) (savedLogPage + 1) * 500 < savedRequestCount) {
                savedLogPage++; loadSavedMonitor();
            }
        });
        lblSavedLogPage = new Label();
        lblSavedLogPage.setWrapText(true);
        return new HBox(10, previous, next, lblSavedLogPage);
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

        btnExpandAllTree = new Button("📂 ขยายทั้งหมด");
        btnExpandAllTree.getStyleClass().add("btn-secondary");
        btnExpandAllTree.setVisible(false);
        btnExpandAllTree.setManaged(false);
        btnExpandAllTree.setOnAction(e -> setTreeItemExpanded(liveTreeRoot, true));

        btnCollapseAllTree = new Button("📁 ยุบทั้งหมด");
        btnCollapseAllTree.getStyleClass().add("btn-secondary");
        btnCollapseAllTree.setVisible(false);
        btnCollapseAllTree.setManaged(false);
        btnCollapseAllTree.setOnAction(e -> {
            if (liveTreeRoot != null) {
                for (TreeItem<?> child : liveTreeRoot.getChildren()) {
                    setTreeItemExpanded(child, false);
                }
            }
        });

        Button btnClearLogs = new Button("🗑 Clear Logs");
        btnClearLogs.getStyleClass().add("btn-secondary");
        btnClearLogs.setOnAction(e -> {
            liveRecordsList.clear();
            clearLiveLogTree();
        });

        btnExpandLogs = new Button(isLiveTabExpanded ? "🗗 ย่อขนาด" : "⛶ ขยายเต็มหน้า");
        btnExpandLogs.getStyleClass().add("btn-secondary");
        btnExpandLogs.setOnAction(e -> toggleLiveTabExpand());

        lblLiveLogFilterInfo = new Label();
        lblLiveLogFilterInfo.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11px; -fx-font-weight: bold;");
        topRow.getChildren().addAll(filterBox, lblLiveLogFilterInfo, sp, btnExpandAllTree, btnCollapseAllTree, btnClearLogs, btnExpandLogs);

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

        treeTableLiveLogs = buildLiveLogTreeTableView();
        treeTableLiveLogs.setVisible(false);
        treeTableLiveLogs.setManaged(false);
        VBox.setVgrow(treeTableLiveLogs, Priority.ALWAYS);

        liveTableStack = new StackPane(tblLiveLogs, treeTableLiveLogs);
        VBox.setVgrow(liveTableStack, Priority.ALWAYS);

        box.getChildren().addAll(topRow, liveTableStack);
        return box;
    }

    private HBox buildLiveLogFilterTags() {
        HBox hbox = new HBox(8);
        hbox.setAlignment(Pos.CENTER_LEFT);

        tagFilterAll = createLogFilterTag("All", LiveLogFilter.ALL);
        tagFilterPassed = createLogFilterTag("Passed", LiveLogFilter.PASSED);
        tagFilterFailed = createLogFilterTag("Failed", LiveLogFilter.FAILED);
        tagFilterTree = createLogFilterTag("Tree (Loop / Case)", LiveLogFilter.TREE);

        updateLogFilterTagStyles();

        hbox.getChildren().addAll(tagFilterAll, tagFilterPassed, tagFilterFailed, tagFilterTree);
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
        if (tagFilterAll == null || tagFilterPassed == null || tagFilterFailed == null || tagFilterTree == null) return;
        styleFilterTag(tagFilterAll, currentLiveLogFilter == LiveLogFilter.ALL);
        styleFilterTag(tagFilterPassed, currentLiveLogFilter == LiveLogFilter.PASSED);
        styleFilterTag(tagFilterFailed, currentLiveLogFilter == LiveLogFilter.FAILED);
        styleFilterTag(tagFilterTree, currentLiveLogFilter == LiveLogFilter.TREE);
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
        boolean isTree = (currentLiveLogFilter == LiveLogFilter.TREE);
        if (tblLiveLogs != null) {
            tblLiveLogs.setVisible(!isTree);
            tblLiveLogs.setManaged(!isTree);
        }
        if (treeTableLiveLogs != null) {
            treeTableLiveLogs.setVisible(isTree);
            treeTableLiveLogs.setManaged(isTree);
        }
        if (btnExpandAllTree != null) {
            btnExpandAllTree.setVisible(isTree);
            btnExpandAllTree.setManaged(isTree);
        }
        if (btnCollapseAllTree != null) {
            btnCollapseAllTree.setVisible(isTree);
            btnCollapseAllTree.setManaged(isTree);
        }

        if (isTree) {
            rebuildLiveLogTree();
            return;
        }

        filteredLiveRecords.setPredicate(record -> {
            // 1. Status Filter
            boolean statusMatch = switch (currentLiveLogFilter) {
                case PASSED -> record.isSuccess();
                case FAILED -> !record.isSuccess();
                case ALL, TREE -> true;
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

    private TreeTableView<TreeLogItem> buildLiveLogTreeTableView() {
        liveTreeRoot = new TreeItem<>(new TreeLogItem(TreeLogItem.Type.ROOT, "Root"));
        liveTreeRoot.setExpanded(true);

        TreeTableView<TreeLogItem> treeTable = new TreeTableView<>(liveTreeRoot);
        treeTable.setShowRoot(false);
        treeTable.getStyleClass().add("live-tree-table");

        // Column 1: Time
        TreeTableColumn<TreeLogItem, String> colTime = new TreeTableColumn<>("Time");
        colTime.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().getValue().getTimeFormatted()));
        colTime.setPrefWidth(90);

        // Column 2: Test Structure / Step
        TreeTableColumn<TreeLogItem, String> colStructure = new TreeTableColumn<>("Structure / Test Step");
        colStructure.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().getValue().getName()));
        colStructure.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setStyle("");
                } else {
                    setText(item);
                    TreeTableRow<TreeLogItem> row = getTreeTableRow();
                    TreeLogItem node = (row != null && row.getItem() != null) ? row.getItem() : null;
                    if (node != null) {
                        switch (node.getType()) {
                            case LOOP -> setStyle("-fx-text-fill: #38bdf8; -fx-font-weight: bold; -fx-font-size: 12.5px;");
                            case MODULE -> setStyle("-fx-text-fill: #f8fafc; -fx-font-weight: bold; -fx-font-size: 12px;");
                            case CASE -> setStyle("-fx-text-fill: #e2e8f0; -fx-font-weight: 600; -fx-font-size: 11.5px;");
                            case STEP -> setStyle("-fx-text-fill: #cbd5e1; -fx-font-weight: normal; -fx-font-size: 11.5px;");
                            default -> setStyle("-fx-text-fill: #94a3b8;");
                        }
                    } else {
                        setStyle("-fx-text-fill: #e2e8f0;");
                    }
                }
            }
        });
        colStructure.setPrefWidth(280);

        // Column 3: Method / Count
        TreeTableColumn<TreeLogItem, String> colMethod = new TreeTableColumn<>("Method");
        colMethod.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().getValue().getMethod()));
        colMethod.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    TreeTableRow<TreeLogItem> row = getTreeTableRow();
                    TreeLogItem node = (row != null && row.getItem() != null) ? row.getItem() : null;
                    if (node != null && node.getType() == TreeLogItem.Type.STEP) {
                        if ("GET".equalsIgnoreCase(item)) {
                            setStyle("-fx-text-fill: #34d399; -fx-font-weight: bold;");
                        } else if ("POST".equalsIgnoreCase(item)) {
                            setStyle("-fx-text-fill: #fbbf24; -fx-font-weight: bold;");
                        } else if ("PUT".equalsIgnoreCase(item)) {
                            setStyle("-fx-text-fill: #60a5fa; -fx-font-weight: bold;");
                        } else if ("DELETE".equalsIgnoreCase(item)) {
                            setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
                        } else {
                            setStyle("-fx-text-fill: #a78bfa; -fx-font-weight: bold;");
                        }
                    } else {
                        setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
                    }
                }
            }
        });
        colMethod.setPrefWidth(85);

        // Column 4: Code
        TreeTableColumn<TreeLogItem, String> colCode = new TreeTableColumn<>("Code");
        colCode.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().getValue().getResponseCode()));
        colCode.setPrefWidth(60);

        // Column 5: Status
        TreeTableColumn<TreeLogItem, String> colStatus = new TreeTableColumn<>("Status");
        colStatus.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().getValue().getStatus()));
        colStatus.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if (item.contains("FAIL")) {
                        setStyle("-fx-text-fill: #f87171; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #34d399; -fx-font-weight: bold;");
                    }
                }
            }
        });
        colStatus.setPrefWidth(105);

        // Column 6: Latency / Time (ใช้เวลาเท่าไหร่)
        TreeTableColumn<TreeLogItem, String> colLatency = new TreeTableColumn<>("Latency / Time");
        colLatency.setCellValueFactory(p -> {
            TreeLogItem node = p.getValue().getValue();
            if (node.getType() == TreeLogItem.Type.STEP) {
                return new SimpleStringProperty(node.getLatency() + " ms");
            } else {
                long lat = node.getLatency();
                if (lat >= 1000) {
                    return new SimpleStringProperty(String.format("%.2f s", lat / 1000.0));
                } else {
                    return new SimpleStringProperty(lat + " ms");
                }
            }
        });
        colLatency.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    TreeTableRow<TreeLogItem> row = getTreeTableRow();
                    TreeLogItem node = (row != null && row.getItem() != null) ? row.getItem() : null;
                    if (node != null && node.getType() != TreeLogItem.Type.STEP) {
                        setStyle("-fx-text-fill: #fde047; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #e2e8f0;");
                    }
                }
            }
        });
        colLatency.setPrefWidth(110);

        // Column 7: res_time_status
        TreeTableColumn<TreeLogItem, String> colResTimeStatus = new TreeTableColumn<>("res_time_status");
        colResTimeStatus.setCellValueFactory(p -> new SimpleStringProperty(p.getValue().getValue().getResTimeStatus()));
        colResTimeStatus.setCellFactory(col -> new TreeTableCell<>() {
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
        colResTimeStatus.setPrefWidth(125);

        // Column 8: Bandwidth (กินแบนวิทเท่าไหร่)
        TreeTableColumn<TreeLogItem, String> colBandwidth = new TreeTableColumn<>("Bandwidth");
        colBandwidth.setCellValueFactory(p -> new SimpleStringProperty(formatBytes(p.getValue().getValue().getBytes())));
        colBandwidth.setCellFactory(col -> new TreeTableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    TreeTableRow<TreeLogItem> row = getTreeTableRow();
                    TreeLogItem node = (row != null && row.getItem() != null) ? row.getItem() : null;
                    if (node != null && node.getType() != TreeLogItem.Type.STEP) {
                        setStyle("-fx-text-fill: #38bdf8; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: #94a3b8;");
                    }
                }
            }
        });
        colBandwidth.setPrefWidth(105);

        treeTable.getColumns().addAll(colTime, colStructure, colMethod, colCode, colStatus, colLatency, colResTimeStatus, colBandwidth);

        treeTable.setOnMouseClicked(event -> {
            if (event.getClickCount() == 1) {
                TreeItem<TreeLogItem> selected = treeTable.getSelectionModel().getSelectedItem();
                if (selected != null && selected.getValue() != null && selected.getValue().getRecord() != null) {
                    showLiveRequestDetails(selected.getValue().getRecord());
                }
            }
        });

        return treeTable;
    }

    private void rebuildLiveLogTree() {
        clearLiveLogTree();
        for (SampleResultRecord record : liveRecordsList) {
            if (timeFilterStartSec != null && timeFilterEndSec != null) {
                long minSec = Math.min(timeFilterStartSec, timeFilterEndSec);
                long maxSec = Math.max(timeFilterStartSec, timeFilterEndSec);
                long recSec = record.getTimestamp() / 1000;
                if (recSec < minSec || recSec > maxSec) {
                    continue;
                }
            }
            addRecordToTree(record, false);
        }
        if (treeTableLiveLogs != null) {
            treeTableLiveLogs.refresh();
        }
    }

    private void clearLiveLogTree() {
        if (liveTreeRoot != null) {
            liveTreeRoot.getChildren().clear();
        }
        treeLoopMap.clear();
        treeModuleMap.clear();
        treeCaseMap.clear();
        if (treeTableLiveLogs != null) {
            treeTableLiveLogs.refresh();
        }
    }

    private void addRecordToTree(SampleResultRecord record, boolean autoScroll) {
        if (liveTreeRoot == null) return;

        // 1. Thread and Loop parsing
        String threadName = record.getThreadName() != null ? record.getThreadName().trim() : "";
        String threadId = "1";
        String loopId = "1";

        java.util.regex.Matcher m = java.util.regex.Pattern.compile(".*?(\\d+)-(\\d+)").matcher(threadName);
        if (m.find()) {
            threadId = m.group(1);
            loopId = m.group(2);
        } else {
            java.util.regex.Matcher mSingle = java.util.regex.Pattern.compile("(\\d+)").matcher(threadName);
            if (mSingle.find()) {
                threadId = mSingle.group(1);
            }
        }

        int configuredThreads = currentRunVUserConfig != null ? currentRunVUserConfig.getThreadCount() : 1;

        String loopTitle = (configuredThreads > 1)
                ? "🔁 Loop " + loopId + " (VU " + threadId + ")"
                : "🔁 Loop " + loopId;
        String loopKey = "L_" + threadId + "_" + loopId;

        // Get or create Loop item
        TreeItem<TreeLogItem> loopItem = treeLoopMap.get(loopKey);
        if (loopItem == null) {
            TreeLogItem loopLog = new TreeLogItem(TreeLogItem.Type.LOOP, loopTitle);
            loopItem = new TreeItem<>(loopLog);
            loopItem.setExpanded(true);
            liveTreeRoot.getChildren().add(loopItem);
            treeLoopMap.put(loopKey, loopItem);
        }

        // 2. Parse Module (กลุ่มของ case), Case (ชุดของ case), and Step Name
        String rawLabel = record.getSampleLabel() != null ? record.getSampleLabel().trim() : "Unnamed Step";
        String moduleName = "📁 Default Group";
        String caseName = "📑 Default Case";
        String stepName = rawLabel;

        if (rawLabel.startsWith("[") && rawLabel.contains("]")) {
            int closeIdx = rawLabel.indexOf("]");
            String bracket = rawLabel.substring(1, closeIdx);
            stepName = rawLabel.substring(closeIdx + 1).trim();
            if (stepName.isEmpty()) stepName = rawLabel;

            if (bracket.contains(" > ")) {
                String[] parts = bracket.split(" > ", 2);
                moduleName = "📁 " + parts[0].trim();
                caseName = "📑 " + parts[1].trim();
            } else {
                moduleName = "📁 " + bracket.trim();
            }
        }

        // Get or create Module item
        String moduleKey = loopKey + "/" + moduleName;
        TreeItem<TreeLogItem> moduleItem = treeModuleMap.get(moduleKey);
        if (moduleItem == null) {
            TreeLogItem modLog = new TreeLogItem(TreeLogItem.Type.MODULE, moduleName);
            moduleItem = new TreeItem<>(modLog);
            moduleItem.setExpanded(true);
            loopItem.getChildren().add(moduleItem);
            treeModuleMap.put(moduleKey, moduleItem);
        }

        // Get or create Case item
        String caseKey = moduleKey + "/" + caseName;
        TreeItem<TreeLogItem> caseItem = treeCaseMap.get(caseKey);
        if (caseItem == null) {
            TreeLogItem caseLog = new TreeLogItem(TreeLogItem.Type.CASE, caseName);
            caseItem = new TreeItem<>(caseLog);
            caseItem.setExpanded(true);
            moduleItem.getChildren().add(caseItem);
            treeCaseMap.put(caseKey, caseItem);
        }

        // 3. Create Step item
        TreeLogItem stepLog = new TreeLogItem(TreeLogItem.Type.STEP, "🌐 " + stepName);
        stepLog.setMethod(record.getMethod());
        stepLog.setResponseCode(record.getResponseCode());
        stepLog.setStatus(record.isSuccess() ? "PASS" : "FAIL");
        stepLog.setLatency(record.getResponseTimeMs());
        stepLog.setBytes(record.getBytes());
        stepLog.setTimeFormatted(record.getFormattedTime());
        stepLog.setResTimeStatus(record.getResTimeStatus());
        stepLog.setRecord(record);

        TreeItem<TreeLogItem> stepItem = new TreeItem<>(stepLog);
        caseItem.getChildren().add(stepItem);

        // 4. Aggregate metrics up to Case, Module, and Loop
        caseItem.getValue().aggregate(record);
        moduleItem.getValue().aggregate(record);
        loopItem.getValue().aggregate(record);

        if (autoScroll && treeTableLiveLogs != null && currentLiveLogFilter == LiveLogFilter.TREE) {
            int row = treeTableLiveLogs.getRow(stepItem);
            if (row >= 0) {
                treeTableLiveLogs.scrollTo(row);
            }
        }
    }

    private void setTreeItemExpanded(TreeItem<?> item, boolean expanded) {
        if (item == null) return;
        item.setExpanded(expanded);
        for (TreeItem<?> child : item.getChildren()) {
            setTreeItemExpanded(child, expanded);
        }
    }

    public static class TreeLogItem {
        public enum Type { ROOT, LOOP, MODULE, CASE, STEP }

        private final Type type;
        private final String name;
        private String method = "";
        private String responseCode = "";
        private String status = "";
        private long latency = 0;
        private long bytes = 0;
        private String timeFormatted = "";
        private String resTimeStatus = "";
        private SampleResultRecord record = null;
        private int totalRequests = 0;
        private int failedRequests = 0;

        public TreeLogItem(Type type, String name) {
            this.type = type;
            this.name = name;
        }

        public void aggregate(SampleResultRecord r) {
            this.totalRequests++;
            if (!r.isSuccess()) {
                this.failedRequests++;
            }
            this.latency += r.getResponseTimeMs();
            this.bytes += r.getBytes();
            if (this.failedRequests == 0) {
                this.status = "PASS (" + this.totalRequests + "/" + this.totalRequests + ")";
            } else {
                this.status = "FAIL (" + (this.totalRequests - this.failedRequests) + "/" + this.totalRequests + ")";
            }
            this.method = this.totalRequests + (this.totalRequests == 1 ? " req" : " reqs");
        }

        public Type getType() { return type; }
        public String getName() { return name; }
        public String getMethod() { return method; }
        public void setMethod(String method) { this.method = method; }
        public String getResponseCode() { return responseCode; }
        public void setResponseCode(String responseCode) { this.responseCode = responseCode; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public long getLatency() { return latency; }
        public void setLatency(long latency) { this.latency = latency; }
        public long getBytes() { return bytes; }
        public void setBytes(long bytes) { this.bytes = bytes; }
        public String getTimeFormatted() { return timeFormatted; }
        public void setTimeFormatted(String timeFormatted) { this.timeFormatted = timeFormatted; }
        public String getResTimeStatus() { return resTimeStatus; }
        public void setResTimeStatus(String resTimeStatus) { this.resTimeStatus = resTimeStatus; }
        public SampleResultRecord getRecord() { return record; }
        public void setRecord(SampleResultRecord record) { this.record = record; }
        public int getTotalRequests() { return totalRequests; }
        public int getFailedRequests() { return failedRequests; }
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
        badgeBoxFail = createLegendBadge("FAIL", "Failure rate", "#ef4444", lblLegendFail);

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

        bindSeriesStyle(seriesVU, "series-line-vu", "#94a3b8");
        bindSeriesStyle(seriesLatency, "series-line-lat", "#06b6d4");
        bindSeriesStyle(seriesTps, "series-line-tps", "#3b82f6");
        bindSeriesStyle(seriesFailure, "series-line-fail", "#ef4444");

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

        // Column 0: Latency (Cyan), Column 1: TPS (Blue), Column 2: Failure rate (Red)
        for (int i = 0; i < 6; i++) {
            lblsLatTicks[i] = new Label("0 ms");
            lblsLatTicks[i].setStyle("-fx-text-fill: #06b6d4; -fx-font-size: 10px; -fx-font-family: monospace;");
            rightGrid.add(lblsLatTicks[i], 0, 5 - i); // Row 0 is 100%, Row 5 is 0%

            lblsTpsTicks[i] = new Label("0");
            lblsTpsTicks[i].setStyle("-fx-text-fill: #3b82f6; -fx-font-size: 10px; -fx-font-family: monospace;");
            rightGrid.add(lblsTpsTicks[i], 1, 5 - i);

            lblsFailTicks[i] = new Label("0%");
            lblsFailTicks[i].setStyle("-fx-text-fill: #ef4444; -fx-font-size: 10px; -fx-font-family: monospace;");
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
        updateBadgeStyle(badgeBoxFail, "FAIL", "#ef4444", lblLegendFail);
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

        applySeriesNodeStyle(seriesVU, "series-line-vu", "#94a3b8", filterShowVU);
        applySeriesNodeStyle(seriesLatency, "series-line-lat", "#06b6d4", filterShowLat);
        applySeriesNodeStyle(seriesTps, "series-line-tps", "#3b82f6", filterShowTps);
        applySeriesNodeStyle(seriesFailure, "series-line-fail", "#ef4444", filterShowFail);
    }

    private void bindSeriesStyle(XYChart.Series<Number, Number> series, String styleClass, String colorHex) {
        series.nodeProperty().addListener((obs, oldVal, node) -> {
            if (node != null) {
                if (!node.getStyleClass().contains(styleClass)) {
                    node.getStyleClass().add(styleClass);
                }
                node.setStyle("-fx-stroke: " + colorHex + " !important; -fx-stroke-width: 2.2px !important;");
            }
        });
    }

    private void applySeriesNodeStyle(XYChart.Series<Number, Number> series, String styleClass, String colorHex, boolean visible) {
        if (series == null || series.getNode() == null) return;
        Node node = series.getNode();
        node.setVisible(visible);
        node.setManaged(visible);
        if (!node.getStyleClass().contains(styleClass)) {
            node.getStyleClass().add(styleClass);
        }
        node.setStyle("-fx-stroke: " + colorHex + " !important; -fx-stroke-width: 2.2px !important;");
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
        dialog.getDialogPane().getStyleClass().add("postman-detail-dialog");

        // Top Header: METHOD + URL (TextField for select & copy) + Copy Button
        Label methodLbl = new Label(record.getMethod());
        String mColor = "#10b981"; // GET
        if ("POST".equalsIgnoreCase(record.getMethod())) mColor = "#f59e0b";
        else if ("PUT".equalsIgnoreCase(record.getMethod())) mColor = "#3b82f6";
        else if ("DELETE".equalsIgnoreCase(record.getMethod())) mColor = "#ef4444";
        methodLbl.setStyle("-fx-font-weight: bold; -fx-font-size: 14px; -fx-text-fill: " + mColor + "; -fx-padding: 0 4 0 0;");

        TextField urlField = new TextField(record.getUrl());
        urlField.setEditable(false);
        urlField.getStyleClass().add("echoapi-url-field");
        HBox.setHgrow(urlField, Priority.ALWAYS);

        Button btnCopyUrl = new Button("📋 Copy URL");
        btnCopyUrl.getStyleClass().add("btn-copy-url");
        btnCopyUrl.setOnAction(e -> copyToClipboard(record.getUrl(), btnCopyUrl, "📋 Copy URL", "✓ Copied!"));

        Button btnCopyCurl = new Button("⚡ Copy cURL");
        btnCopyCurl.getStyleClass().add("btn-copy-curl");
        btnCopyCurl.setOnAction(e -> copyToClipboard(buildCurlCommand(record), btnCopyCurl, "⚡ Copy cURL", "✓ Copied!"));

        HBox urlRow = new HBox(8, methodLbl, urlField, btnCopyUrl, btnCopyCurl);
        urlRow.setAlignment(Pos.CENTER_LEFT);
        urlRow.getStyleClass().add("echoapi-url-bar");

        // Status badge + Response stats bar (e.g. 201 • 75ms • 563B • 🌐 • 🟢)
        String resCode = record.getResponseCode() != null && !record.getResponseCode().isBlank() ? record.getResponseCode() : "0";
        Label statusBadge = new Label(resCode);
        boolean isSuccessStatus = record.isSuccess() || resCode.startsWith("2");
        statusBadge.getStyleClass().addAll("echoapi-status-badge", isSuccessStatus ? "echoapi-status-success" : "echoapi-status-error");

        Label dot1 = new Label("•");
        dot1.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        Label timeLbl = new Label(record.getResponseTimeMs() + "ms");
        timeLbl.getStyleClass().add("echoapi-meta-item");

        Label dot2 = new Label("•");
        dot2.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        Label sizeLbl = new Label(formatBytes(record.getBytes()));
        sizeLbl.getStyleClass().add("echoapi-meta-item");

        Label dot3 = new Label("•");
        dot3.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
        Label globeIcon = new Label("🌐");
        globeIcon.setStyle("-fx-font-size: 12px; -fx-text-fill: #0ea5e9;");

        Label pipe = new Label("|");
        pipe.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px;");
        Label downIcon = new Label(record.isSuccess() ? "🟢" : "🔴");
        downIcon.setStyle("-fx-font-size: 11px;");

        HBox metaRow = new HBox(8, statusBadge, dot1, timeLbl, dot2, sizeLbl, dot3, globeIcon, pipe, downIcon);
        metaRow.setAlignment(Pos.CENTER_LEFT);
        metaRow.getStyleClass().add("echoapi-meta-bar");

        // --- REQUEST SECTION ---
        Label reqArrow = new Label("⌵");
        reqArrow.getStyleClass().add("echoapi-section-arrow");
        Label reqTitle = new Label("Request");
        reqTitle.getStyleClass().add("echoapi-section-title");
        HBox reqHeader = new HBox(6, reqTitle, reqArrow);
        reqHeader.getStyleClass().add("echoapi-section-header");

        List<KeyValuePair> reqHeadersList = parseHeadersToList(record.getRequestHeaders());
        int reqHeadersCount = reqHeadersList.size();

        Button btnReqHeaders = new Button("Headers" + (reqHeadersCount > 0 ? " (" + reqHeadersCount + ")" : " (0)"));
        Button btnReqBody = new Button("Body");
        btnReqHeaders.getStyleClass().addAll("echoapi-tab-btn", "echoapi-tab-btn-active");
        btnReqBody.getStyleClass().add("echoapi-tab-btn");

        HBox reqTabBar = new HBox(12, btnReqHeaders, btnReqBody);
        reqTabBar.getStyleClass().add("echoapi-tabs");

        StackPane reqContentArea = new StackPane();
        reqContentArea.setPrefHeight(180);

        TableView<KeyValuePair> reqHeadersTable = createKeyValueTable(reqHeadersList);
        Node reqBodyNode = createBodyViewer(record.getRequestBody(), false);
        reqContentArea.getChildren().setAll(reqHeadersTable);

        btnReqHeaders.setOnAction(e -> {
            btnReqHeaders.getStyleClass().add("echoapi-tab-btn-active");
            btnReqBody.getStyleClass().remove("echoapi-tab-btn-active");
            reqContentArea.getChildren().setAll(reqHeadersTable);
        });
        btnReqBody.setOnAction(e -> {
            btnReqBody.getStyleClass().add("echoapi-tab-btn-active");
            btnReqHeaders.getStyleClass().remove("echoapi-tab-btn-active");
            reqContentArea.getChildren().setAll(reqBodyNode);
        });

        VBox reqContainer = new VBox(4, reqTabBar, reqContentArea);
        VBox.setVgrow(reqContentArea, Priority.ALWAYS);

        reqHeader.setOnMouseClicked(e -> {
            boolean visible = !reqContainer.isVisible();
            reqContainer.setVisible(visible);
            reqContainer.setManaged(visible);
            reqArrow.setText(visible ? "⌵" : "›");
        });

        // --- RESPONSE SECTION ---
        Label resArrow = new Label("⌵");
        resArrow.getStyleClass().add("echoapi-section-arrow");
        Label resTitle = new Label("Response");
        resTitle.getStyleClass().add("echoapi-section-title");
        HBox resHeader = new HBox(6, resTitle, resArrow);
        resHeader.getStyleClass().add("echoapi-section-header");

        List<KeyValuePair> resHeadersList = parseHeadersToList(record.getResponseHeaders());
        int resHeadersCount = resHeadersList.size();

        Button btnResBody = new Button("Body");
        Button btnResHeaders = new Button("Headers" + (resHeadersCount > 0 ? " (" + resHeadersCount + ")" : " (0)"));
        Button btnResCookies = new Button("Cookies");
        Button btnResConsole = new Button("Console");

        btnResBody.getStyleClass().addAll("echoapi-tab-btn", "echoapi-tab-btn-active");
        btnResHeaders.getStyleClass().add("echoapi-tab-btn");
        btnResCookies.getStyleClass().add("echoapi-tab-btn");
        btnResConsole.getStyleClass().add("echoapi-tab-btn");

        HBox resTabBar = new HBox(12, btnResBody, btnResHeaders, btnResCookies, btnResConsole);
        resTabBar.getStyleClass().add("echoapi-tabs");

        StackPane resContentArea = new StackPane();
        resContentArea.setPrefHeight(280);

        Node resBodyNode = createBodyViewer(record.getResponseBody(), true);
        TableView<KeyValuePair> resHeadersTable = createKeyValueTable(resHeadersList);
        TableView<KeyValuePair> resCookiesTable = createKeyValueTable(extractCookiesFromHeaders(resHeadersList));
        TextArea resConsoleText = createDetailTextArea("Console Log:\nStatus: " + record.getResponseCode() + " " + emptyAsNone(record.getMessage())
                + "\nDuration: " + record.getResponseTimeMs() + "ms\nBytes: " + record.getBytes()
                + "\nThread: " + emptyAsNone(record.getThreadName())
                + "\nStatus check: " + record.getResTimeStatus());

        resContentArea.getChildren().setAll(resBodyNode);

        List<Button> resButtons = List.of(btnResBody, btnResHeaders, btnResCookies, btnResConsole);
        Consumer<Button> selectResTab = activeBtn -> {
            for (Button b : resButtons) {
                b.getStyleClass().remove("echoapi-tab-btn-active");
            }
            activeBtn.getStyleClass().add("echoapi-tab-btn-active");
        };

        btnResBody.setOnAction(e -> {
            selectResTab.accept(btnResBody);
            resContentArea.getChildren().setAll(resBodyNode);
        });
        btnResHeaders.setOnAction(e -> {
            selectResTab.accept(btnResHeaders);
            resContentArea.getChildren().setAll(resHeadersTable);
        });
        btnResCookies.setOnAction(e -> {
            selectResTab.accept(btnResCookies);
            resContentArea.getChildren().setAll(resCookiesTable);
        });
        btnResConsole.setOnAction(e -> {
            selectResTab.accept(btnResConsole);
            resContentArea.getChildren().setAll(resConsoleText);
        });

        VBox resContainer = new VBox(4, resTabBar, resContentArea);
        VBox.setVgrow(resContentArea, Priority.ALWAYS);

        resHeader.setOnMouseClicked(e -> {
            boolean visible = !resContainer.isVisible();
            resContainer.setVisible(visible);
            resContainer.setManaged(visible);
            resArrow.setText(visible ? "⌵" : "›");
        });

        Separator sep1 = new Separator(Orientation.HORIZONTAL);
        sep1.setStyle("-fx-opacity: 0.5; -fx-padding: 4 0;");
        Separator sep2 = new Separator(Orientation.HORIZONTAL);
        sep2.setStyle("-fx-opacity: 0.5; -fx-padding: 4 0;");

        VBox mainLayout = new VBox(6, urlRow, metaRow, sep1, reqHeader, reqContainer, sep2, resHeader, resContainer);
        mainLayout.setPadding(new Insets(16, 20, 16, 20));
        mainLayout.setStyle("-fx-background-color: #ffffff;");
        VBox.setVgrow(resContainer, Priority.ALWAYS);

        ScrollPane scroll = new ScrollPane(mainLayout);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: #ffffff; -fx-background-color: #ffffff;");
        scroll.setPrefSize(960, 720);

        dialog.getDialogPane().setContent(scroll);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private TableView<KeyValuePair> createKeyValueTable(List<KeyValuePair> items) {
        TableView<KeyValuePair> table = new TableView<>(FXCollections.observableArrayList(items));
        table.getStyleClass().add("echoapi-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<KeyValuePair, String> colKey = new TableColumn<>("Name");
        colKey.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getKey()));
        colKey.setMaxWidth(1f * Integer.MAX_VALUE * 35);

        TableColumn<KeyValuePair, String> colVal = new TableColumn<>("Value");
        colVal.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getValue()));
        colVal.setMaxWidth(1f * Integer.MAX_VALUE * 65);

        table.getColumns().addAll(colKey, colVal);
        table.setPlaceholder(new Label("No items"));

        // Right-click copy context menu
        ContextMenu menu = new ContextMenu();
        MenuItem copyRow = new MenuItem("Copy Row");
        copyRow.setOnAction(e -> {
            KeyValuePair sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) copyToClipboard(sel.getKey() + ": " + sel.getValue(), null, null, null);
        });
        MenuItem copyVal = new MenuItem("Copy Value");
        copyVal.setOnAction(e -> {
            KeyValuePair sel = table.getSelectionModel().getSelectedItem();
            if (sel != null) copyToClipboard(sel.getValue(), null, null, null);
        });
        menu.getItems().addAll(copyRow, copyVal);
        table.setContextMenu(menu);

        return table;
    }

    private Node createBodyViewer(String body, boolean defaultTree) {
        if (body == null || body.isBlank()) {
            Label empty = new Label("(empty)");
            empty.setStyle("-fx-text-fill: #94a3b8; -fx-font-style: italic; -fx-padding: 12;");
            return empty;
        }

        // Check if JSON
        com.fasterxml.jackson.databind.JsonNode rootNode = null;
        try {
            rootNode = DETAIL_JSON_MAPPER.readTree(body);
        } catch (Exception ignored) {}

        if (rootNode != null) {
            TreeView<String> treeView = buildJsonTreeView(rootNode);
            treeView.getStyleClass().add("echoapi-tree");
            treeView.setShowRoot(true);

            TextArea rawArea = createDetailTextArea(formatResponseBody(body));

            ToggleButton treeBtn = new ToggleButton("Tree");
            ToggleButton rawBtn = new ToggleButton("Raw");
            ToggleGroup group = new ToggleGroup();
            treeBtn.setToggleGroup(group);
            rawBtn.setToggleGroup(group);
            treeBtn.getStyleClass().add("btn-action-small");
            rawBtn.getStyleClass().add("btn-action-small");

            Button btnCopyJson = new Button("📋 Copy JSON");
            btnCopyJson.getStyleClass().add("btn-copy-tree");
            btnCopyJson.setOnAction(e -> copyToClipboard(formatResponseBody(body), btnCopyJson, "📋 Copy JSON", "✓ Copied!"));

            StackPane contentHolder = new StackPane();
            VBox.setVgrow(contentHolder, Priority.ALWAYS);

            if (defaultTree) {
                treeBtn.setSelected(true);
                contentHolder.getChildren().setAll(treeView);
            } else {
                rawBtn.setSelected(true);
                contentHolder.getChildren().setAll(rawArea);
            }

            treeBtn.setOnAction(e -> contentHolder.getChildren().setAll(treeView));
            rawBtn.setOnAction(e -> contentHolder.getChildren().setAll(rawArea));

            HBox toolbar = new HBox(8, btnCopyJson, treeBtn, rawBtn);
            toolbar.setAlignment(Pos.CENTER_RIGHT);
            toolbar.setPadding(new Insets(0, 0, 4, 0));

            VBox box = new VBox(4, toolbar, contentHolder);
            VBox.setVgrow(box, Priority.ALWAYS);
            return box;
        } else {
            return createDetailTextArea(body);
        }
    }

    private TreeView<String> buildJsonTreeView(com.fasterxml.jackson.databind.JsonNode node) {
        TreeItem<String> rootItem = new TreeItem<>(getJsonNodeLabel(null, node));
        rootItem.setExpanded(true);
        populateJsonTree(rootItem, node);

        TreeView<String> treeView = new TreeView<>(rootItem);
        treeView.setCellFactory(tv -> {
            TreeCell<String> cell = new TreeCell<>() {
                @Override
                protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    if (empty || item == null) {
                        setText(null);
                        setGraphic(null);
                    } else {
                        setText(null);
                        setGraphic(renderJsonTreeCell(item));
                    }
                }
            };

            ContextMenu contextMenu = new ContextMenu();
            MenuItem copyLineItem = new MenuItem("Copy Item");
            copyLineItem.setOnAction(e -> {
                String item = cell.getItem();
                if (item != null) copyToClipboard(item, null, null, null);
            });
            MenuItem copyValItem = new MenuItem("Copy Value Only");
            copyValItem.setOnAction(e -> {
                String item = cell.getItem();
                if (item != null) {
                    int cIdx = item.indexOf(" : ");
                    String val = (cIdx != -1) ? item.substring(cIdx + 3) : item;
                    if (val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2) {
                        val = val.substring(1, val.length() - 1);
                    }
                    copyToClipboard(val, null, null, null);
                }
            });
            contextMenu.getItems().addAll(copyLineItem, copyValItem);
            cell.setContextMenu(contextMenu);

            return cell;
        });

        // Copy on Ctrl+C
        treeView.setOnKeyPressed(event -> {
            if (event.isShortcutDown() && event.getCode() == javafx.scene.input.KeyCode.C) {
                TreeItem<String> selected = treeView.getSelectionModel().getSelectedItem();
                if (selected != null && selected.getValue() != null) {
                    copyToClipboard(selected.getValue(), null, null, null);
                }
            }
        });

        return treeView;
    }

    private void populateJsonTree(TreeItem<String> parent, com.fasterxml.jackson.databind.JsonNode node) {
        if (node.isObject()) {
            node.fields().forEachRemaining(entry -> {
                com.fasterxml.jackson.databind.JsonNode val = entry.getValue();
                String label = getJsonNodeLabel(entry.getKey(), val);
                TreeItem<String> child = new TreeItem<>(label);
                if (val.isContainerNode()) {
                    child.setExpanded(true);
                    populateJsonTree(child, val);
                }
                parent.getChildren().add(child);
            });
        } else if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                com.fasterxml.jackson.databind.JsonNode val = node.get(i);
                String label = getJsonNodeLabel(String.valueOf(i), val);
                TreeItem<String> child = new TreeItem<>(label);
                if (val.isContainerNode()) {
                    child.setExpanded(true);
                    populateJsonTree(child, val);
                }
                parent.getChildren().add(child);
            }
        }
    }

    private String getJsonNodeLabel(String key, com.fasterxml.jackson.databind.JsonNode node) {
        String prefix = key != null ? "\"" + key + "\" : " : "";
        if (node.isObject()) {
            int count = node.size();
            return prefix + "{ " + count + (count == 1 ? " item" : " items");
        } else if (node.isArray()) {
            int count = node.size();
            return prefix + "[ " + count + (count == 1 ? " item" : " items");
        } else if (node.isTextual()) {
            return prefix + "\"" + node.asText() + "\"";
        } else if (node.isNumber()) {
            return prefix + node.asText();
        } else if (node.isBoolean()) {
            return prefix + node.asText();
        } else if (node.isNull()) {
            return prefix + "null";
        }
        return prefix + node.asText();
    }

    private Node renderJsonTreeCell(String item) {
        HBox row = new HBox(4);
        row.setAlignment(Pos.CENTER_LEFT);

        int colonIdx = item.indexOf(" : ");
        if (colonIdx != -1) {
            String keyPart = item.substring(0, colonIdx);
            String valPart = item.substring(colonIdx + 3);

            Label keyLbl = new Label(keyPart);
            keyLbl.setStyle("-fx-text-fill: #1e293b; -fx-font-weight: 600;");

            Label colonLbl = new Label(":");
            colonLbl.setStyle("-fx-text-fill: #475569; -fx-font-weight: bold;");

            Label valLbl = new Label(valPart);
            if (valPart.startsWith("{") || valPart.startsWith("[")) {
                valLbl.setStyle("-fx-text-fill: #64748b; -fx-font-weight: bold;");
            } else if (valPart.startsWith("\"")) {
                valLbl.setStyle("-fx-text-fill: #6d28d9; -fx-font-weight: 500;"); // Deep purple for strings
            } else if (valPart.matches("^-?\\d+(\\.\\d+)?$")) {
                valLbl.setStyle("-fx-text-fill: #1d4ed8; -fx-font-weight: 600;"); // Deep blue for numbers
            } else if ("true".equals(valPart) || "false".equals(valPart)) {
                valLbl.setStyle("-fx-text-fill: #047857; -fx-font-weight: 600;"); // Deep green for boolean
            } else {
                valLbl.setStyle("-fx-text-fill: #b45309; -fx-font-weight: 600;");
            }

            row.getChildren().addAll(keyLbl, colonLbl, valLbl);
        } else {
            Label label = new Label(item);
            if (item.contains("items") || item.contains("item")) {
                label.setStyle("-fx-text-fill: #475569; -fx-font-weight: bold;");
            } else {
                label.setStyle("-fx-text-fill: #0f172a; -fx-font-weight: 600;");
            }
            row.getChildren().add(label);
        }
        return row;
    }

    private void copyToClipboard(String text, Button triggerBtn, String originalBtnText, String successBtnText) {
        if (text == null) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(content);

        if (triggerBtn != null && originalBtnText != null && successBtnText != null) {
            triggerBtn.setText(successBtnText);
            new Thread(() -> {
                try {
                    Thread.sleep(1500);
                } catch (InterruptedException ignored) {}
                Platform.runLater(() -> triggerBtn.setText(originalBtnText));
            }).start();
        }
    }

    private String buildCurlCommand(SampleResultRecord record) {
        StringBuilder sb = new StringBuilder();
        sb.append("curl -X ").append(record.getMethod() != null ? record.getMethod().toUpperCase() : "GET");
        sb.append(" \"").append(record.getUrl() != null ? record.getUrl() : "").append("\"");

        // Request Headers
        List<KeyValuePair> headers = parseHeadersToList(record.getRequestHeaders());
        for (KeyValuePair h : headers) {
            if ("Host".equalsIgnoreCase(h.getKey()) || "Content-Length".equalsIgnoreCase(h.getKey())) {
                continue;
            }
            sb.append(" \\\n  -H \"").append(h.getKey()).append(": ")
              .append(h.getValue().replace("\"", "\\\"")).append("\"");
        }

        // Request Body
        String body = record.getRequestBody();
        if (body != null && !body.isBlank() && !"GET".equalsIgnoreCase(record.getMethod()) && !"HEAD".equalsIgnoreCase(record.getMethod())) {
            sb.append(" \\\n  --data-raw '").append(body.replace("'", "'\"'\"'")).append("'");
        }

        return sb.toString();
    }

    private List<KeyValuePair> parseHeadersToList(String headersRaw) {
        List<KeyValuePair> list = new ArrayList<>();
        if (headersRaw == null || headersRaw.isBlank()) return list;
        String[] lines = headersRaw.split("\\r?\\n");
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("GET ") || line.startsWith("POST ")
                    || line.startsWith("PUT ") || line.startsWith("DELETE ") || line.startsWith("HTTP/")) {
                continue;
            }
            int idx = line.indexOf(':');
            if (idx != -1) {
                String k = line.substring(0, idx).trim();
                String v = line.substring(idx + 1).trim();
                list.add(new KeyValuePair(true, k, v));
            }
        }
        return list;
    }

    private List<KeyValuePair> extractCookiesFromHeaders(List<KeyValuePair> headers) {
        List<KeyValuePair> cookies = new ArrayList<>();
        for (KeyValuePair h : headers) {
            if ("Set-Cookie".equalsIgnoreCase(h.getKey()) || "Cookie".equalsIgnoreCase(h.getKey())) {
                String val = h.getValue();
                String[] parts = val.split(";");
                if (parts.length > 0) {
                    int eq = parts[0].indexOf('=');
                    if (eq != -1) {
                        cookies.add(new KeyValuePair(true, parts[0].substring(0, eq).trim(), parts[0].substring(eq + 1).trim()));
                    } else {
                        cookies.add(new KeyValuePair(true, parts[0].trim(), ""));
                    }
                }
            }
        }
        return cookies;
    }

    private TextArea createDetailTextArea(String text) {
        TextArea area = new TextArea(text);
        area.setEditable(false);
        area.setWrapText(false);
        area.getStyleClass().add("echoapi-text-area");
        area.setStyle("-fx-font-family: Consolas, 'Fira Code', monospace; -fx-font-size: 12px; -fx-text-fill: #0f172a; -fx-control-inner-background: #ffffff; -fx-background-color: #ffffff;");
        return area;
    }

    private String formatResponseBody(String body) {
        if (body == null || body.isBlank()) return "(no response body)";
        try {
            return DETAIL_JSON_MAPPER.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(DETAIL_JSON_MAPPER.readTree(body));
        } catch (Exception ignored) {
            return body;
        }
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

        Button btnRefresh = new Button("🔄 Refresh Saved Report");
        btnRefresh.getStyleClass().add("btn-action-small");
        btnRefresh.setTooltip(new Tooltip("Reload the selected test report from its saved file"));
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
                clearReportDisplay();
                selectedSavedRun = null;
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
        // Bound the preview backlog and coalesce UI updates; every sample still contributes to statistics.
        metricsCollector.addRecordListener(record -> {
            TestRunStorage.RecordLog log = activeRecordLog;
            if (log != null) log.append(record);
            if (!pendingLiveRecords.offer(record)) {
                pendingLiveRecords.poll();
                pendingLiveRecords.offer(record);
            }
        });
        metricsCollector.addSnapshotListener(pendingSnapshot::set);
        metricsUiTimer = new AnimationTimer() {
            private long lastUpdate;
            @Override public void handle(long now) {
                if (now - lastUpdate < 100_000_000L || finishingRun) return;
                lastUpdate = now;
                SampleResultRecord record;
                boolean changed = false;
                for (int i = 0; i < 200 && (record = pendingLiveRecords.poll()) != null; i++) {
                    allTestRecords.add(record);
                    if (allTestRecords.size() > 500) allTestRecords.remove(0);
                    liveRecordsList.add(record);
                    if (liveRecordsList.size() > 500) liveRecordsList.remove(0);
                    changed = true;
                }
                if (changed) rebuildLiveLogTree();
                LiveMetricsSnapshot snap = pendingSnapshot.getAndSet(null);
                if (snap != null) updateMetricsUi(snap);
            }
        };
    }

    private void updateMetricsUi(LiveMetricsSnapshot snap) {
        if (tagActiveVU != null) tagActiveVU.setText("\uD83D\uDC65 " + snap.activeThreads + " VU");
        if (tagTotalRequests != null) tagTotalRequests.setText(String.format("\uD83D\uDCE8 %,d reqs", snap.totalRequests));
        if (tagTotalBandwidth != null) tagTotalBandwidth.setText("\uD83C\uDF10 " + formatBytes(snap.totalBytes));
        if (tagAvgBandwidth != null) tagAvgBandwidth.setText("\uD83D\uDCE6 " + formatBytes(Math.round(snap.averageBytes)) + "/req");

        long elapsed = snap.elapsedSeconds;
        if (elapsed != lastRecordedSecond) {
            lastRecordedSecond = elapsed;
            updatePerformanceGraph(snap);
            refreshLiveSummary();
        }
        updateTestProgressBar(snap);
        updateOverviewCardsLive(snap);
    }

    private void updateTestProgressBar(LiveMetricsSnapshot snap) {
        if (progressBar == null) return;
        VUserConfig vuser = currentRunVUserConfig != null ? currentRunVUserConfig : (currentProject != null ? currentProject.getVuserConfig() : null);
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
            detailText = String.format("Running: %ds / %ds • ~%ds remaining (%,d reqs)",
                    elapsed, totalDuration, remaining, snap.totalRequests);
        } else if (currentRunningTestCase != null && hasConditionalRequests(currentRunningTestCase)) {
            progress = -1;
            detailText = String.format("Running: %,d reqs (Elapsed: %ds) • Conditional steps", snap.totalRequests, snap.elapsedSeconds);
        } else {
            int totalSteps = currentRunningTestCase != null ? countEnabledStepsForCase(currentRunningTestCase) : countEnabledSteps(currentProject);
            int threads = Math.max(1, vuser.getThreadCount());
            int loops = Math.max(1, vuser.getLoopCount());
            long totalExpected = (long) totalSteps * threads * loops;

            if (totalExpected > 0) {
                progress = Math.min(1.0, (double) snap.totalRequests / totalExpected);
                percentText = String.format("%.1f%%", progress * 100.0);
                detailText = String.format("Running: %,d / %,d reqs • Loop: %d (Elapsed: %ds)",
                        snap.totalRequests, totalExpected, loops, snap.elapsedSeconds);
            } else {
                progress = -1;
                percentText = "";
                detailText = String.format("Running: %,d reqs (Elapsed: %ds)", snap.totalRequests, snap.elapsedSeconds);
            }
        }

        progressBar.setProgress(progress);
        if (lblProgressPercent != null) lblProgressPercent.setText(percentText);
        if (lblProgressDetail != null) lblProgressDetail.setText(detailText);
    }

    private static int countEnabledStepsForCase(TestCase tc) {
        return (int) TestStep.walk(tc.getSteps(), true).filter(s -> s.getCondition() == null).count();
    }

    private static boolean hasConditionalRequests(TestCase tc) {
        return tc.getSteps().stream().filter(TestStep::isEnabled)
                .map(TestStep::getCondition).filter(Objects::nonNull)
                .anyMatch(condition -> TestStep.walk(condition.getSteps(), true).anyMatch(s -> s.getCondition() == null));
    }

    private int countEnabledSteps(Project project) {
        if (project == null || project.getModules() == null) return 1;
        int count = 0;
        for (TestModule m : project.getModules()) {
            if (!m.isEnabled()) continue;
            for (TestCase c : m.getTestCases()) {
                if (!c.isEnabled()) continue;
                count += countEnabledStepsForCase(c);
            }
        }
        return Math.max(1, count);
    }

    private void startCaseRun(TestCase tc) {
        if (tc == null || jmeterManager.isRunning()) return;
        if (activeRun != null && activeRun.report != null) {
            showAlert(Alert.AlertType.WARNING, "Unsaved Test", "A previous run failed to save cleanly.");
            return;
        }
        if (countEnabledStepsForCase(tc) == 0) {
            showAlert(Alert.AlertType.WARNING, "No Enabled Steps", "Enable at least one API step in '" + tc.getName() + "' before running.");
            return;
        }

        syncCurrentStepTablesToModel();
        CaseRunConfig rc = tc.getRunConfig();
        boolean isPerf = CaseRunConfig.TAB_PERFORMANCE.equalsIgnoreCase(rc.getActiveRunTab());

        String envName = rc.getEnvironmentName();
        if (envName == null || envName.isBlank()) envName = currentProject.getActiveEnvironment();
        EnvironmentProfile envProfile = findEnvironment(envName);
        if (envProfile != null) envName = envProfile.getName();

        VUserConfig vuser = new VUserConfig();
        String testDataName = "No Test Data";
        String profileLabel = isPerf ? rc.getLoadProfile() : "Functional";

        if (isPerf) {
            vuser.setThreadCount(rc.getVirtualUsers());
            vuser.setRampUpSeconds(rc.resolveEffectiveRampUpSeconds());
            boolean isFixedLoops = CaseRunConfig.PROFILE_LOOPS.equalsIgnoreCase(rc.getLoadProfile());
            vuser.setDurationBased(!isFixedLoops);
            if (isFixedLoops) {
                vuser.setLoopCount(rc.getPerformanceLoops());
            } else {
                vuser.setDurationSeconds(rc.getDurationMinutes() * 60);
            }
            vuser.setContinueOnError(true);
            vuser.setIntervalMs(0);
        } else {
            vuser.setThreadCount(1);
            vuser.setRampUpSeconds(0);
            vuser.setDurationBased(false);
            vuser.setLoopCount(rc.getFunctionalLoops());
            vuser.setIntervalMs(rc.getIntervalMs());
            vuser.setContinueOnError(rc.isContinueOnError());
        }

        String tdId = rc.getTestDataId();
        if (tdId != null && !tdId.isBlank()) {
            CaseTestDataSet td = tc.findTestDataById(tdId);
            if (td != null) {
                testDataName = td.getName();
                try {
                    File csv = td.writeRuntimeCsvFile(envName);
                    if (csv != null && csv.exists()) {
                        vuser.setUseCsvData(true);
                        vuser.setCsvFilePath(csv.getAbsolutePath());
                        vuser.setCsvVariableNames(String.join(",", td.getColumns()));
                        vuser.setCsvDelimiter(",");
                        vuser.setRecycleOnEOF(rc.isRecycleOnEof());
                        vuser.setStopThreadOnEOF(!rc.isRecycleOnEof());
                    }
                } catch (Exception ex) {
                    showAlert(Alert.AlertType.WARNING, "Test Data Warning", "Could not materialize Test Data CSV: " + ex.getMessage());
                }
            }
        }

        TestModule parentMod = findModuleContainingCase(tc);
        String modName = parentMod != null ? parentMod.getName() : "Default";

        Project runProject = new Project();
        runProject.setName(currentProject.getName());
        runProject.setBaseUrl(envProfile != null ? envProfile.getBaseUrl() : currentProject.getBaseUrl());
        runProject.setActiveEnvironment(envName);
        runProject.setEnvironments(currentProject.getEnvironments());
        runProject.setGlobalHeaders(currentProject.getGlobalHeaders());
        runProject.setVuserConfig(vuser);

        TestModule scopedMod = new TestModule(modName);
        scopedMod.setEnabled(true);
        TestCase scopedCase = new TestCase(tc.getName());
        scopedCase.setId(tc.getId());
        scopedCase.setEnabled(true);
        scopedCase.setSteps(new ArrayList<>(tc.getSteps()));
        scopedMod.getTestCases().add(scopedCase);
        runProject.getModules().clear();
        runProject.getModules().add(scopedMod);

        ensureTestResultsOverlayBuilt();
        clearReportDisplay();
        pendingLiveRecords.clear();
        pendingSnapshot.set(null);
        finishingRun = false;
        currentRunningTestCase = tc;
        currentRunVUserConfig = vuser;
        runningCaseId = tc.getId();
        runningCaseName = tc.getName();

        activeRun = new TestRunStorage.Run();
        activeRun.projectName = currentProject.getName();
        activeRun.caseId = tc.getId();
        activeRun.caseName = tc.getName();
        activeRun.moduleName = modName;
        activeRun.runMode = isPerf ? "PERFORMANCE" : "FUNCTIONAL";
        activeRun.environmentName = envName != null ? envName : "Default";
        activeRun.testDataName = testDataName;
        activeRun.loadProfile = profileLabel;
        activeRun.configuration = DETAIL_JSON_MAPPER.convertValue(vuser, VUserConfig.class);

        try {
            activeRecordLog = TestRunStorage.startRecordLog();
            activeRun.recordLog = activeRecordLog.name;
        } catch (Exception e) {
            activeRun = null;
            runningCaseId = null;
            runningCaseName = null;
            showAlert(Alert.AlertType.ERROR, "Request History Failed", e.getMessage());
            return;
        }
        savedLogPage = 0;
        monitorLoadGeneration++;
        final Map<String, Integer> runStepOrder = getProjectStepOrderMap();

        allTestRecords.clear();
        clearTimelineSelection();
        liveRecordsList.clear();
        clearLiveLogTree();
        liveSummaryList.clear();
        jmeterSummaryList.clear();
        jmeterErrorsList.clear();
        perfHistory.clear();
        if (seriesVU != null) seriesVU.getData().clear();
        if (seriesLatency != null) seriesLatency.getData().clear();
        if (seriesTps != null) seriesTps.getData().clear();
        if (seriesFailure != null) seriesFailure.getData().clear();
        lastRecordedSecond = -1;
        currentMaxVU = Math.max(10, vuser.getThreadCount());
        currentMaxLat = 250.0;
        currentMaxTps = 25.0;
        currentMaxFail = 100.0;
        updateRightAxisLabels();
        testStartTime = System.currentTimeMillis();
        activeRun.startedAt = testStartTime;

        String durLabel = vuser.isDurationBased() ? rc.getDurationMinutes() + " min" : vuser.getLoopCount() + " loops";
        String banner = (envName != null ? envName : "Default") + "   \u2502   " + vuser.getThreadCount() + "VU   \u2022   " + durLabel + "   \u2022   " + profileLabel + "   \u2502   " + testDataName;
        CaseWorkspacePane hostPane = openCasePanes.get(tc.getId());
        openResultsOverlayInPane(hostPane, tc.getName(), banner, true);
        if (lblResultsOverlayStatus != null) {
            lblResultsOverlayStatus.setText("RUNNING");
            lblResultsOverlayStatus.getStyleClass().removeAll("status-pill-idle");
            if (!lblResultsOverlayStatus.getStyleClass().contains("status-pill-running")) {
                lblResultsOverlayStatus.getStyleClass().add("status-pill-running");
            }
        }
        updateOverviewCardsLive(new LiveMetricsSnapshot(0, 0, 0, 0, 0, 0, 0, 0, 0, 0));

        if (tagActiveVU != null) tagActiveVU.setText("\uD83D\uDC65 0 VU");
        if (tagTotalRequests != null) tagTotalRequests.setText("\uD83D\uDCE8 0 Requests");
        if (tagTotalBandwidth != null) tagTotalBandwidth.setText("\uD83C\uDF10 0 B");
        if (tagAvgBandwidth != null) tagAvgBandwidth.setText("\uD83D\uDCE6 0 B/req");

        if (progressBar != null) {
            progressBar.setProgress(0.0);
            if (lblProgressPercent != null) lblProgressPercent.setText("0.0%");
            if (lblProgressDetail != null) lblProgressDetail.setText("Starting engine for '" + tc.getName() + "'...");
        }

        if (btnStop != null) {
            btnStop.setVisible(true);
            btnStop.setManaged(true);
            btnStop.setDisable(false);
        }
        if (statusPill != null) {
            statusPill.setText("\u25CF RUNNING: " + tc.getName());
            statusPill.getStyleClass().removeAll("status-pill-idle");
            if (!statusPill.getStyleClass().contains("status-pill-running")) {
                statusPill.getStyleClass().add("status-pill-running");
            }
        }
        refreshAllCaseRunButtonStates();
        metricsUiTimer.start();

        jmeterManager.runLoadTest(runProject, metricsCollector, new JMeterEngineManager.ExecutionCallback() {
            @Override
            public void onTestStarted() {
                Platform.runLater(() -> {
                    if (statusPill != null) statusPill.setText("\u25CF RUNNING: " + tc.getName());
                });
            }

            @Override
            public void onTestFinished(boolean wasCancelled) {
                Platform.runLater(() -> {
                    finishingRun = true;
                    metricsUiTimer.stop();
                    if (lblProgressDetail != null) lblProgressDetail.setText("Saving completed report...");
                });
                TestRunStorage.Run run = activeRun;
                run.finishedAt = System.currentTimeMillis();
                run.status = run.error != null ? "ERROR" : wasCancelled ? "CANCELLED" : "FINISHED";
                run.report = JMeterReportParser.fromLiveCollector(metricsCollector, runStepOrder);
                run.report.setReportSource("Saved Test: " + run.description());
                TestRunStorage.captureMonitor(run, metricsCollector);
                TestRunStorage.RecordLog log = activeRecordLog;
                activeRecordLog = null;
                if (log != null) {
                    try { log.close(); } catch (Exception e) { log.error = e.toString(); }
                    run.recordLogError = log.error;
                }
                String saveError = null;
                File savedFile = null;
                try {
                    savedFile = TestRunStorage.saveFromGui(run);
                } catch (Exception e) {
                    saveError = e.getMessage();
                }
                final String archiveError = saveError;
                final File archivedFile = savedFile;
                Platform.runLater(() -> {
                    finishingRun = true;
                    metricsUiTimer.stop();
                    pendingSnapshot.set(null);
                    pendingLiveRecords.clear();
                    runningCaseId = null;
                    runningCaseName = null;
                    currentRunningTestCase = null;
                    if (btnStop != null) {
                        btnStop.setDisable(true);
                        btnStop.setVisible(false);
                        btnStop.setManaged(false);
                    }
                    if (btnOverlayStop != null) {
                        btnOverlayStop.setVisible(false);
                        btnOverlayStop.setManaged(false);
                    }
                    refreshAllCaseRunButtonStates();
                    if (statusPill != null) {
                        statusPill.setText(run.status);
                        statusPill.getStyleClass().removeAll("status-pill-running");
                        if (!statusPill.getStyleClass().contains("status-pill-idle")) statusPill.getStyleClass().add("status-pill-idle");
                    }
                    if (lblResultsOverlayStatus != null) {
                        lblResultsOverlayStatus.setText(run.status);
                        lblResultsOverlayStatus.getStyleClass().removeAll("status-pill-running");
                        if (!lblResultsOverlayStatus.getStyleClass().contains("status-pill-idle")) lblResultsOverlayStatus.getStyleClass().add("status-pill-idle");
                    }
                    if (tagActiveVU != null) tagActiveVU.setText("\uD83D\uDC65 0 VU");
                    if (progressBar != null) {
                        if ("FINISHED".equals(run.status)) {
                            progressBar.setProgress(1.0);
                            if (lblProgressPercent != null) lblProgressPercent.setText("100.0%");
                        }
                        if (lblProgressDetail != null) {
                            lblProgressDetail.setText(run.status + ": " + run.report.getTotalSamples()
                                    + " requests. " + (archiveError == null ? "Report saved." : "Report save warning: " + archiveError));
                        }
                    }
                    displayReportData(run.report);
                    updateOverviewCardsFromReport(run.report);
                    for (CaseWorkspacePane p : openCasePanes.values()) {
                        p.refreshReportsIfLoaded();
                    }
                    if (globalReportPane != null) {
                        globalReportPane.reloadReportsAsync();
                    }
                    if (archiveError == null) {
                        run.report = null;
                        run.endpoints.clear();
                        run.monitorPoints.clear();
                        activeRun = null;
                        releaseCompletedRunData();
                        selectedSavedRun = archivedFile;
                        savedLogPage = 0;
                        loadSavedRunIntoResultsOverlay(archivedFile);
                    } else {
                        activeRun = null;
                    }
                    if (run.recordLogError != null) showAlert(Alert.AlertType.WARNING, "Request History Incomplete", run.recordLogError);
                    if (run.error != null) showAlert(Alert.AlertType.ERROR, "Test Execution Error", run.error);
                    finishingRun = false;
                });
            }

            @Override
            public void onError(Throwable t) {
                if (activeRun != null) activeRun.error = t.toString();
            }
        });
    }
    private void stopLoadTest() {
        jmeterManager.stopTest(false);
        if (lblProgressDetail != null) {
            lblProgressDetail.setText("Stopping test...");
        }
    }

    private Map<String, Integer> getProjectStepOrderMap() {
        Map<String, Integer> map = new HashMap<>();
        if (currentProject == null || currentProject.getModules() == null) return map;
        int idx = 0;
        for (TestModule m : currentProject.getModules()) {
            if (m.getTestCases() == null) continue;
            for (TestCase tc : m.getTestCases()) {
                for (TestStep s : TestStep.walk(tc.getSteps(), false).filter(step -> step.getCondition() == null).toList()) {
                    String fullName = "[" + m.getName() + " > " + tc.getName() + "] " + s.getName();
                    map.put(fullName, idx++);
                    map.put(s.getName(), idx);
                }
            }
        }
        return map;
    }

    private void refreshLiveSummary() {
        if (!jmeterManager.isRunning() && activeRun == null && selectedSavedRun != null) {
            loadSavedMonitor();
            return;
        }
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
        if (selectedSavedRun != null) {
            loadSavedRunIntoResultsOverlay(selectedSavedRun);
        } else if (currentSummaryReportData == null) {
            displayReportData(new JMeterReportData());
            if (lblReportSource != null) lblReportSource.setText("No saved test selected.");
        }
    }

    private void clearReportDisplay() {
        reportLoadGeneration++;
        if (reportReadTask != null) { reportReadTask.cancel(); reportReadTask = null; }
        displayReportData(new JMeterReportData());
        currentSummaryReportData = null;
    }

    private void loadSavedRunIntoResultsOverlay(File file) {
        if (file == null) return;
        selectedSavedRun = file;
        savedLogPage = 0;
        loadSavedMonitor();
    }

    private void releaseCompletedRunData() {
        clearSavedMonitorDisplay();
        pendingLiveRecords.clear();
        pendingSnapshot.set(null);
        metricsCollector.releaseRunData();
        requestMemoryReclaim();
    }

    private void clearSavedMonitorDisplay() {
        monitorLoadGeneration++;
        allTestRecords.clear();
        liveRecordsList.clear();
        if (tblLiveLogs != null) tblLiveLogs.getSelectionModel().clearSelection();
        if (treeTableLiveLogs != null) treeTableLiveLogs.getSelectionModel().clearSelection();
        clearLiveLogTree();
        liveSummaryList.clear();
        perfHistory.clear();
        if (seriesVU != null) seriesVU.getData().clear();
        if (seriesLatency != null) seriesLatency.getData().clear();
        if (seriesTps != null) seriesTps.getData().clear();
        if (seriesFailure != null) seriesFailure.getData().clear();
        timeFilterStartSec = null;
        timeFilterEndSec = null;
        if (lblSavedLogPage != null) lblSavedLogPage.setText("");
    }

    private static class SavedMonitorView {
        TestRunStorage.Run run;
        List<SampleResultRecord> records;
    }

    private void loadSavedMonitor() {
        if (selectedSavedRun == null || (jmeterManager.isRunning() && !finishingRun)) return;
        File file = selectedSavedRun;
        int page = savedLogPage;
        long generation = ++monitorLoadGeneration;
        Task<SavedMonitorView> task = new Task<>() {
            @Override protected SavedMonitorView call() throws Exception {
                SavedMonitorView view = new SavedMonitorView();
                view.run = TestRunStorage.load(file);
                view.records = TestRunStorage.readRecordPage(view.run, page, 500);
                return view;
            }
        };
        task.setOnSucceeded(event -> {
            if (generation != monitorLoadGeneration) return;
            SavedMonitorView view = task.getValue();
            TestRunStorage.Run run = view.run;
            savedRequestCount = run.storageId != null ? run.storedRequestCount : run.recordLog == null ? 0 : run.report.getTotalSamples();
            if (run.report != null) {
                run.report.setReportSource(TestRunStorage.sourceLabel(file) + " | " + run.description());
                displayReportData(run.report);
            }
            liveSummaryList.clear();
            if (!run.endpoints.isEmpty()) {
                for (TestRunStorage.Endpoint endpoint : run.endpoints) {
                    liveSummaryList.add(StepSummaryStat.fromSaved(endpoint.row, endpoint.method, endpoint.url, endpoint.bytes));
                }
            } else if (run.report != null) {
                for (JMeterSummaryRow row : run.report.getRows()) liveSummaryList.add(StepSummaryStat.fromSaved(row, "", "", 0));
            }
            allTestRecords.clear();
            allTestRecords.addAll(view.records);
            liveRecordsList.setAll(view.records);
            timeFilterStartSec = null;
            timeFilterEndSec = null;
            applyCombinedLiveLogFilter();
            rebuildLiveLogTree();
            perfHistory.clear();
            for (TestRunStorage.MonitorPoint point : run.monitorPoints) {
                perfHistory.add(new PerfDataPoint(point.epochSec, point.vu, point.latency, point.tps, point.failureRate));
            }
            if (perfHistory.isEmpty() && run.report != null && !run.report.getResponseTimesOverTimeSeries().isEmpty()) {
                JMeterChartSeries latency = run.report.getResponseTimesOverTimeSeries().get(0);
                List<JMeterChartPoint> tps = run.report.getTotalTpsSeries().isEmpty() ? List.of() : run.report.getTotalTpsSeries().get(0).getPoints();
                for (int i = 0; i < latency.getPoints().size(); i++) {
                    JMeterChartPoint point = latency.getPoints().get(i);
                    perfHistory.add(new PerfDataPoint(run.startedAt / 1000 + (long) point.getX(), 0, point.getY(),
                            i < tps.size() ? tps.get(i).getY() : 0, run.report.getFailPct()));
                }
            }
            currentMaxVU = Math.max(10, perfHistory.stream().mapToDouble(p -> p.vu).max().orElse(10));
            currentMaxLat = Math.max(100, perfHistory.stream().mapToDouble(p -> p.latency).max().orElse(100));
            currentMaxTps = Math.max(10, perfHistory.stream().mapToDouble(p -> p.tps).max().orElse(10));
            currentMaxFail = Math.max(10, perfHistory.stream().mapToDouble(p -> p.failureRate).max().orElse(10));
            updateRightAxisLabels();
            reapplyChartData();
            displaySavedRunTotals(run);
            if (run.report != null) updateOverviewCardsFromReport(run.report);
            if (lblSavedLogPage != null) {
                lblSavedLogPage.setText(run.recordLog == null && run.storageId == null
                        ? "No per-request log stored for this run."
                        : "Saved requests: page " + (page + 1) + " (" + view.records.size() + " rows, up to 500 per page)");
            }
            resultsTabPane.setVisible(true);
        });
        task.setOnFailed(event -> {
            if (generation == monitorLoadGeneration) {
                lblProgressDetail.setText("Could not load saved report");
                showAlert(Alert.AlertType.ERROR, "Saved Report Read Failed", task.getException().getMessage());
            }
        });
        Thread reader = new Thread(task, "EchoLoad-Saved-Monitor");
        reader.setDaemon(true);
        reader.start();
    }

    private void displaySavedRunTotals(TestRunStorage.Run run) {
        if (run == null || run.report == null) return;
        long bytes = run.totalBytes > 0 ? run.totalBytes : Math.round(run.report.getReceivedKBps() * 1024 * Math.max(1, (run.finishedAt - run.startedAt) / 1000));
        if (tagActiveVU != null) tagActiveVU.setText("\uD83D\uDC65 0 VU");
        if (tagTotalRequests != null) tagTotalRequests.setText(String.format("\uD83D\uDCE8 %,d reqs", run.report.getTotalSamples()));
        if (tagTotalBandwidth != null) tagTotalBandwidth.setText("\uD83C\uDF10 " + formatBytes(bytes));
        if (tagAvgBandwidth != null) tagAvgBandwidth.setText("\uD83D\uDCE6 " + formatBytes(run.report.getTotalSamples() == 0 ? 0 : bytes / run.report.getTotalSamples()) + "/req");
        if (lblLegendVU != null) lblLegendVU.setText("0");
        if (lblLegendLat != null) lblLegendLat.setText(String.format("%.0f ms", run.report.getAvgLatency()));
        if (lblLegendTps != null) lblLegendTps.setText(String.format("%.1f", run.report.getOverallTps()));
        if (lblLegendFail != null) lblLegendFail.setText(String.format("%.1f%%", run.report.getFailPct()));
        if (lblProgressDetail != null) lblProgressDetail.setText("Saved test: " + run.description());
        if (progressBar != null) progressBar.setProgress(1.0);
        if (lblProgressPercent != null) lblProgressPercent.setText("100.0%");
    }

    private void requestMemoryReclaim() {
        Thread reclaim = new Thread(System::gc, "EchoLoad-Memory-Reclaim");
        reclaim.setDaemon(true);
        reclaim.start();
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
        if (projectTreeView == null || currentProject == null) return;
        Object currentlySelected = projectTreeView.getSelectionModel().getSelectedItem() != null
                ? projectTreeView.getSelectionModel().getSelectedItem().getValue() : null;

        String q = txtSidebarSearch != null && txtSidebarSearch.getText() != null
                ? txtSidebarSearch.getText().trim().toLowerCase(Locale.ROOT) : "";

        TreeItem<Object> rootItem = new TreeItem<>("All Cases");
        rootItem.setExpanded(true);

        if (currentProject.getModules() != null) {
            for (TestModule module : currentProject.getModules()) {
                boolean modMatch = q.isEmpty() || (module.getName() != null && module.getName().toLowerCase(Locale.ROOT).contains(q));
                TreeItem<Object> modItem = new TreeItem<>(module);
                modItem.setExpanded(sidebarAllExpanded || !q.isEmpty());

                if (module.getTestCases() != null) {
                    for (TestCase tc : module.getTestCases()) {
                        boolean caseMatch = modMatch || (tc.getName() != null && tc.getName().toLowerCase(Locale.ROOT).contains(q));
                        if (caseMatch) {
                            modItem.getChildren().add(new TreeItem<>(tc));
                        }
                    }
                }
                if (modMatch || !modItem.getChildren().isEmpty()) {
                    rootItem.getChildren().add(modItem);
                }
            }
        }

        boolean prev = suppressTreeSelection;
        suppressTreeSelection = true;
        try {
            projectTreeView.setRoot(rootItem);
            projectTreeView.setShowRoot(true);
            if (currentlySelected != null) {
                selectTreeItem(currentlySelected);
            }
        } finally {
            suppressTreeSelection = prev;
        }
    }

    private void loadStepToEditor(TestStep step) {
        if (step == null) return;
        if (txtStepName != null) txtStepName.setText(step.getName());
        if (chkStepEnabled != null) chkStepEnabled.setSelected(step.isEnabled());
        if (txtDelayMs != null) txtDelayMs.setText(String.valueOf(step.getDelayMs()));

        HttpRequestConfig req = step.getRequest();
        if (req != null) {
            if (cmbMethod != null) cmbMethod.setValue(req.getMethod());
            if (isLikelyDownloadUrl(req.getUrl()) && req.getTimeoutMs() <= 10000) req.setTimeoutMs(600000);
            if (txtTimeoutMs != null) txtTimeoutMs.setText(String.valueOf(req.getTimeoutMs()));

            if (tblHeaders != null) tblHeaders.setItems(FXCollections.observableArrayList(req.getHeaders()));
            if (tblParams != null) tblParams.setItems(FXCollections.observableArrayList(req.getQueryParams()));
            if (tblPathVars != null) tblPathVars.setItems(FXCollections.observableArrayList(req.getPathVariables()));

            if (txtUrl != null) txtUrl.setText(req.getUrl());
            syncPathVariablesFromUrl(req.getUrl());

            if (cmbBodyType != null) cmbBodyType.setValue(req.getBodyType());
            if (txtBodyContent != null) txtBodyContent.setText(req.getBody() != null ? req.getBody() : "");
        }

        if (tblExtractors != null) tblExtractors.setItems(FXCollections.observableArrayList(step.getExtractors()));
        if (txtPostScript != null) txtPostScript.setText(step.getPostScript() != null ? step.getPostScript() : "");
        if (tblAssertions != null) tblAssertions.setItems(FXCollections.observableArrayList(step.getAssertions()));
        updateEnvironmentButtonText();
        updateEditApiTabBadges();
    }

    private void autoSaveProjectSilently() {
        try {
            ProjectStorage.saveSystemProject(currentProject);
        } catch (Exception ignored) {
        }
    }

    private void handleSaveProject() {
        syncCurrentStepTablesToModel();
        try {
            ProjectStorage.saveSystemProject(currentProject);
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "Save Failed", e.getMessage());
        }
    }

    public void handleCloseRequest(WindowEvent event) {
        if (jmeterManager.isRunning() || (activeRun != null && activeRun.report == null)) {
            event.consume();
            stopLoadTest();
            showAlert(Alert.AlertType.INFORMATION, "Saving Test", "Wait for the test to stop and save its report, then close the application.");
            return;
        }
        syncCurrentStepTablesToModel();
        try {
            ProjectStorage.saveSystemProject(currentProject);
        } catch (Exception e) {
            event.consume();
            showAlert(Alert.AlertType.ERROR, "Auto Save Failed", e.getMessage());
        }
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
                ensureUniqueProjectIds();
                ensureEnvironmentProfiles();
                updateEnvironmentButtonText();
                suppressPlusTabCreation = true;
                try {
                    openCaseTabs.clear();
                    openCasePanes.clear();
                    if (workspaceTabPane != null) {
                        workspaceTabPane.getTabs().removeIf(t -> t != plusTab);
                    }
                } finally {
                    suppressPlusTabCreation = false;
                }
                refreshProjectTree();
                openInitialCaseTab();
                showAlert(Alert.AlertType.INFORMATION, "Project Loaded", "Loaded project: " + currentProject.getName());
            } catch (Exception e) {
                showAlert(Alert.AlertType.ERROR, "Load Failed", e.getMessage());
            }
        }
    }

    private void handleExportJMeterZip() {
        syncCurrentStepTablesToModel();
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
        if (targetFile == null) return;

        try {
            jmeterManager.exportProjectToZip(currentProject, targetFile);
            showAlert(Alert.AlertType.INFORMATION, "Export Successful",
                    "JMeter bundle exported successfully to:\n" + targetFile.getAbsolutePath());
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
        dialog.setTitle("Environment Settings (ENV)");
        dialog.setHeaderText("Configure Environments, Base URLs, and Variables (selectable per Test Case)");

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
        colEn.setCellValueFactory(cell -> {
            SimpleBooleanProperty prop = new SimpleBooleanProperty(cell.getValue().isEnabled());
            prop.addListener((obs, o, n) -> cell.getValue().setEnabled(n));
            return prop;
        });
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
            if (!name.isEmpty()) profile.setName(name);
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
            if (oldValue != null) saveCurrentFormToProfile.accept(oldValue);
            if (newValue != null) loadProfile.accept(newValue);
        });

        if (profiles.getValue() != null) loadProfile.accept(profiles.getValue());

        Button btnNew = new Button("+ New Env");
        btnNew.getStyleClass().add("btn-action-small");
        btnNew.setOnAction(event -> {
            saveCurrentFormToProfile.accept(profiles.getValue());
            EnvironmentProfile profile = new EnvironmentProfile("STG-" + (currentProject.getEnvironments().size() + 1), "http://localhost:3333");
            currentProject.getEnvironments().add(profile);
            isUpdatingCombo[0] = true;
            profiles.setItems(FXCollections.observableArrayList(currentProject.getEnvironments()));
            profiles.setValue(profile);
            isUpdatingCombo[0] = false;
            loadProfile.accept(profile);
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

        HBox profileActions = new HBox(8, profiles, btnNew, btnDelete);
        HBox.setHgrow(profiles, Priority.ALWAYS);
        HBox urlRow = new HBox(8, new Label("Name:"), txtName, new Label("Base URL:"), txtBaseUrl);
        HBox.setHgrow(txtName, Priority.ALWAYS);
        HBox.setHgrow(txtBaseUrl, Priority.ALWAYS);
        HBox variableActions = new HBox(8, btnAddVariable, btnRemoveVariable);
        VBox content = new VBox(10, profileActions, urlRow, new Label("Environment Variables (use as ${var})"), variables, variableActions);
        content.setPadding(new Insets(8));
        content.setPrefSize(760, 500);

        dialog.getDialogPane().setContent(content);
        ButtonType btnSaveType = new ButtonType("Save Environments", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().setAll(btnSaveType, ButtonType.CANCEL);
        Button btnDialogSave = (Button) dialog.getDialogPane().lookupButton(btnSaveType);
        if (btnDialogSave != null) {
            btnDialogSave.getStyleClass().add("btn-purple");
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
                    refreshAllCaseEnvAndData();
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
        String active = resolveActiveEnvNameForStep();
        EnvironmentProfile profile = findEnvironment(active);
        String baseUrl = profile != null && profile.getBaseUrl() != null && !profile.getBaseUrl().isBlank()
                ? profile.getBaseUrl().trim()
                : (currentProject != null && currentProject.getBaseUrl() != null ? currentProject.getBaseUrl().trim() : "");
        String envName = profile != null ? profile.getName() : (active != null ? active : "Default");

        if (btnEnvironment != null) {
            btnEnvironment.setText("\u2699 Environments (" + (currentProject.getEnvironments() != null ? currentProject.getEnvironments().size() : 1) + ")");
        }

        if (lblBaseUrlBadge != null) {
            if (!baseUrl.isEmpty()) {
                lblBaseUrlBadge.setText(baseUrl);
                lblBaseUrlBadge.setTooltip(new Tooltip("Environment (" + envName + "): " + baseUrl + "\nClick to manage Environments"));
            } else {
                lblBaseUrlBadge.setText("(" + envName + ")");
                lblBaseUrlBadge.setTooltip(new Tooltip("Environment (" + envName + ") has no Base URL set.\nClick to manage Environments"));
            }
        }
    }

    private void deleteTreeItem(Object item) {
        if (item instanceof TestModule m) {
            if (m.getTestCases() != null) {
                for (TestCase tc : new ArrayList<>(m.getTestCases())) {
                    closeCaseTabIfOpen(tc);
                }
            }
            currentProject.getModules().remove(m);
        } else if (item instanceof TestCase tc) {
            closeCaseTabIfOpen(tc);
            for (TestModule mod : currentProject.getModules()) {
                mod.getTestCases().remove(tc);
            }
        }
    }

    private void closeCaseTabIfOpen(TestCase tc) {
        if (tc == null) return;
        Tab tab = openCaseTabs.remove(tc.getId());
        openCasePanes.remove(tc.getId());
        if (tab != null && workspaceTabPane != null && workspaceTabPane.getTabs().contains(tab)) {
            selectAdjacentTabBeforeClose(tab);
            workspaceTabPane.getTabs().remove(tab);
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
                if (TestStep.walk(tc.getSteps(), false).anyMatch(s -> s == step)) return tc;
            }
        }
        return null;
    }

    private boolean isValidTreeDrop(Object src, Object dst) {
        if (src == null || dst == null || src == dst) return false;
        if (src instanceof TestCase) {
            return dst instanceof TestCase || dst instanceof TestModule;
        }
        if (src instanceof TestModule) {
            return dst instanceof TestModule || (dst instanceof String);
        }
        return false;
    }

    private boolean executeTreeDrop(Object src, Object dst, boolean dropAfter) {
        if (src == null || dst == null || src == dst) return false;

        if (src instanceof TestCase tc) {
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
                    if (srcIdx < targetIdx) targetIdx--;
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
                refreshProjectTree();
                selectTreeItem(tc);
                return true;
            } else if (dst instanceof TestModule targetMod) {
                srcMod.getTestCases().remove(tc);
                targetMod.getTestCases().add(tc);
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
                if (srcIdx < targetIdx) targetIdx--;
                int insertIdx = dropAfter ? targetIdx + 1 : targetIdx;
                insertIdx = Math.max(0, Math.min(insertIdx, currentProject.getModules().size()));
                currentProject.getModules().add(insertIdx, mod);
                refreshProjectTree();
                selectTreeItem(mod);
                return true;
            } else if (dst instanceof String) {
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
        colKey.setCellFactory(column -> pathVariableCell(KeyValuePair::setKey));
        colKey.setOnEditCommit(e -> {
            e.getRowValue().setKey(e.getNewValue());
            updatePathTabTitle();
        });
        colKey.setPrefWidth(180);

        TableColumn<KeyValuePair, String> colVal = new TableColumn<>("Value");
        colVal.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getValue()));
        colVal.setCellFactory(column -> pathVariableCell(KeyValuePair::setValue));
        colVal.setOnEditCommit(e -> e.getRowValue().setValue(e.getNewValue()));
        colVal.setPrefWidth(260);

        TableColumn<KeyValuePair, String> colDesc = new TableColumn<>("Description");
        colDesc.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDescription()));
        colDesc.setCellFactory(column -> pathVariableCell(KeyValuePair::setDescription));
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

        List<KeyValuePair> currentVars = new ArrayList<>(selectedStep.getRequest().getPathVariables());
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
        updateEditApiTabBadges();
    }

}
