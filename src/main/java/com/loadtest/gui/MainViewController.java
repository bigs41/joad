package com.loadtest.gui;

import com.loadtest.jmeter.JMeterEngineManager;
import com.loadtest.metrics.LiveMetricsCollector;
import com.loadtest.metrics.SampleResultRecord;
import com.loadtest.metrics.StepSummaryStat;
import com.loadtest.model.*;
import com.loadtest.util.CsvHelper;
import com.loadtest.util.CurlImporter;
import com.loadtest.util.ProjectStorage;
import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.stage.WindowEvent;

import java.io.File;
import java.io.FileWriter;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

public class MainViewController {
    private final Stage primaryStage;
    private Project currentProject;
    private final JMeterEngineManager jmeterManager = new JMeterEngineManager();
    private final LiveMetricsCollector metricsCollector = new LiveMetricsCollector();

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

    // Step Editor Controls
    private TextField txtStepName;
    private CheckBox chkStepEnabled;
    private ComboBox<HttpMethod> cmbMethod;
    private Label lblBaseUrlBadge;
    private TextField txtUrl;
    private TableView<KeyValuePair> tblHeaders;
    private TableView<KeyValuePair> tblParams;
    private ComboBox<HttpRequestConfig.BodyType> cmbBodyType;
    private TextArea txtBodyContent;
    private TableView<VariableExtractor> tblExtractors;
    private TextArea txtPostScript;
    private TableView<StepAssertion> tblAssertions;
    private TextField txtDelayMs;

    // VUser & CSV Controls
    private Slider sldThreads;
    private Label lblThreadCount;
    private Slider sldRampUp;
    private Label lblRampUp;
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

    // Live Monitor Controls
    private Label lblActiveThreads;
    private Label lblTotalRequests;
    private Label lblErrorRate;
    private Label lblCurrentTps;
    private Label lblAvgLatency;
    private Label lblTotalBandwidth;
    private Label lblAvgBandwidth;
    private Label lblP90Latency;
    private XYChart.Series<Number, Number> latencySeries;
    private XYChart.Series<Number, Number> tpsSeries;
    private TableView<SampleResultRecord> tblLiveLogs;
    private final ObservableList<SampleResultRecord> liveRecordsList = FXCollections.observableArrayList();

    // Summary Report Controls
    private TableView<StepSummaryStat> tblSummary;
    private final ObservableList<StepSummaryStat> summaryList = FXCollections.observableArrayList();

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

        Button btnReset = new Button("🔄 Sample Template");
        btnReset.getStyleClass().add("btn-secondary");
        btnReset.setOnAction(e -> {
            currentProject = Project.createDefaultSample();
            refreshProjectTree();
            loadVUserToForm();
            updateEnvironmentButtonText();
        });

        header.getChildren().addAll(brandBox, spacer, statusPill, btnRun, btnStop, btnSave, btnEnvironment, btnOpen, btnReset);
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

        projectTreeView.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            syncCurrentStepTablesToModel();
            if (newVal != null && newVal.getValue() instanceof TestStep step) {
                selectedStep = step;
                loadStepToEditor(step);
                centerTabPane.getSelectionModel().select(0); // select Step Editor tab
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

        // Tab 1: Step Editor
        Tab tabEditor = new Tab("📝  Test Step Editor");
        tabEditor.setClosable(false);
        tabEditor.setContent(buildStepEditorTab());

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
        return centerTabPane;
    }

    private Node buildStepEditorTab() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(14));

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
            if (selectedStep != null) selectedStep.getRequest().setUrl(n);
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

        stepSubTabs.getTabs().addAll(tabHeaders, tabParams, tabBody, tabExtract, tabPostScript, tabAssert);

        container.getChildren().addAll(topRow, urlRow, stepSubTabs);
        return container;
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
        syncHeaderEditorToModel();
        HttpRequestConfig requestConfig = step.getRequest();
        sourceButton.setDisable(true);
        Task<String> task = new Task<>() {
            @Override
            protected String call() throws Exception {
                String targetUrl = resolveUrlForEnvironment(requestConfig.getUrl());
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

        Label card1Title = new Label("1. Virtual Users (VUsers / Concurrency Profile)");
        card1Title.getStyleClass().add("card-title");
        Label card1Sub = new Label("Configure simulated concurrent users and ramp-up rate");
        card1Sub.getStyleClass().add("card-subtitle");

        // Threads Slider
        HBox threadsRow = new HBox(12);
        threadsRow.setAlignment(Pos.CENTER_LEFT);
        Label lblT = new Label("Virtual Users (Threads):");
        lblT.setPrefWidth(160);
        sldThreads = new Slider(1, 200, 10);
        sldThreads.setShowTickMarks(true);
        sldThreads.setShowTickLabels(true);
        HBox.setHgrow(sldThreads, Priority.ALWAYS);
        lblThreadCount = new Label("10 Users");
        lblThreadCount.setStyle("-fx-font-weight: bold; -fx-text-fill: #60a5fa;");
        lblThreadCount.setPrefWidth(80);
        sldThreads.valueProperty().addListener((obs, o, n) -> {
            int val = n.intValue();
            lblThreadCount.setText(val + " Users");
            currentProject.getVuserConfig().setThreadCount(val);
        });
        threadsRow.getChildren().addAll(lblT, sldThreads, lblThreadCount);

        // Ramp-up Slider
        HBox rampRow = new HBox(12);
        rampRow.setAlignment(Pos.CENTER_LEFT);
        Label lblR = new Label("Ramp-up Period (Seconds):");
        lblR.setPrefWidth(160);
        sldRampUp = new Slider(0, 60, 5);
        sldRampUp.setShowTickMarks(true);
        sldRampUp.setShowTickLabels(true);
        HBox.setHgrow(sldRampUp, Priority.ALWAYS);
        lblRampUp = new Label("5 Sec");
        lblRampUp.setStyle("-fx-font-weight: bold; -fx-text-fill: #60a5fa;");
        lblRampUp.setPrefWidth(80);
        sldRampUp.valueProperty().addListener((obs, o, n) -> {
            int val = n.intValue();
            lblRampUp.setText(val + " Sec");
            currentProject.getVuserConfig().setRampUpSeconds(val);
        });
        rampRow.getChildren().addAll(lblR, sldRampUp, lblRampUp);

        // Mode: Iterations vs Duration
        HBox modeRow = new HBox(16);
        modeRow.setAlignment(Pos.CENTER_LEFT);
        ToggleGroup tg = new ToggleGroup();
        rdoIterations = new RadioButton("Fixed Iterations (Loop Count)");
        rdoIterations.setToggleGroup(tg);
        rdoIterations.setSelected(true);

        txtLoopCount = new TextField("1");
        txtLoopCount.setPrefWidth(60);
        txtLoopCount.textProperty().addListener((obs, o, n) -> {
            try {
                currentProject.getVuserConfig().setLoopCount(Integer.parseInt(n.trim()));
            } catch (Exception ignored) {}
        });

        rdoDuration = new RadioButton("Fixed Duration (Seconds)");
        rdoDuration.setToggleGroup(tg);

        txtDuration = new TextField("60");
        txtDuration.setPrefWidth(70);
        txtDuration.setDisable(true);
        txtDuration.textProperty().addListener((obs, o, n) -> {
            try {
                currentProject.getVuserConfig().setDurationSeconds(Integer.parseInt(n.trim()));
            } catch (Exception ignored) {}
        });

        tg.selectedToggleProperty().addListener((obs, o, n) -> {
            boolean isDuration = (n == rdoDuration);
            txtDuration.setDisable(!isDuration);
            txtLoopCount.setDisable(isDuration);
            currentProject.getVuserConfig().setDurationBased(isDuration);
        });

        modeRow.getChildren().addAll(rdoIterations, txtLoopCount, new Label("times"), rdoDuration, txtDuration, new Label("sec"));

        vuserCard.getChildren().addAll(card1Title, card1Sub, threadsRow, rampRow, modeRow);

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
        });

        HBox csvFileRow = new HBox(8);
        csvFileRow.setAlignment(Pos.CENTER_LEFT);
        txtCsvPath = new TextField();
        txtCsvPath.setPromptText("Path to CSV file (e.g. C:/users.csv)");
        HBox.setHgrow(txtCsvPath, Priority.ALWAYS);
        txtCsvPath.textProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setCsvFilePath(n);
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
            currentProject.getVuserConfig().setCsvVariableNames(n);
        });

        Label lblDelim = new Label("Delimiter:");
        cmbDelimiter = new ComboBox<>(FXCollections.observableArrayList(",", ";", "\\t", "|"));
        cmbDelimiter.setValue(",");
        cmbDelimiter.valueProperty().addListener((obs, o, n) -> {
            currentProject.getVuserConfig().setCsvDelimiter(n);
            if (txtCsvPath.getText() != null && !txtCsvPath.getText().isEmpty()) {
                loadCsvPreview(new File(txtCsvPath.getText()), n);
            }
        });

        chkRecycleEof = new CheckBox("Recycle on EOF");
        chkRecycleEof.setSelected(true);
        chkRecycleEof.selectedProperty().addListener((obs, o, n) -> currentProject.getVuserConfig().setRecycleOnEOF(n));

        chkStopThreadEof = new CheckBox("Stop Thread on EOF");
        chkStopThreadEof.selectedProperty().addListener((obs, o, n) -> currentProject.getVuserConfig().setStopThreadOnEOF(n));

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
        VBox container = new VBox(12);
        container.setPadding(new Insets(12));

        // 8 KPI Metric Cards (2 rows of 4 cards)
        GridPane kpiGrid = new GridPane();
        kpiGrid.setHgap(10);
        kpiGrid.setVgap(10);

        for (int i = 0; i < 4; i++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(25.0);
            col.setHgrow(Priority.ALWAYS);
            kpiGrid.getColumnConstraints().add(col);
        }

        lblActiveThreads = new Label("0");
        lblActiveThreads.getStyleClass().addAll("kpi-value", "kpi-value-blue");
        Node cardThreads = createKpiCard("ACTIVE VUSERS", lblActiveThreads, "concurrent users");

        lblTotalRequests = new Label("0");
        lblTotalRequests.getStyleClass().addAll("kpi-value");
        Node cardReqs = createKpiCard("TOTAL REQUESTS", lblTotalRequests, "samples completed");

        lblErrorRate = new Label("0.0%");
        lblErrorRate.getStyleClass().addAll("kpi-value", "kpi-value-green");
        Node cardErrors = createKpiCard("ERROR RATE", lblErrorRate, "failed requests");

        lblCurrentTps = new Label("0.0");
        lblCurrentTps.getStyleClass().addAll("kpi-value", "kpi-value-green");
        Node cardTps = createKpiCard("THROUGHPUT (TPS)", lblCurrentTps, "requests / sec");

        lblAvgLatency = new Label("0 ms");
        lblAvgLatency.getStyleClass().addAll("kpi-value");
        Node cardAvgLat = createKpiCard("AVG LATENCY", lblAvgLatency, "response time");

        lblP90Latency = new Label("0 ms");
        lblP90Latency.getStyleClass().addAll("kpi-value");
        Node cardP90 = createKpiCard("90TH PERCENTILE", lblP90Latency, "P90 latency");

        lblTotalBandwidth = new Label("0 B");
        lblTotalBandwidth.getStyleClass().addAll("kpi-value", "kpi-value-blue");
        Node cardTotalBandwidth = createKpiCard("TOTAL BANDWIDTH", lblTotalBandwidth, "received bytes");

        lblAvgBandwidth = new Label("0 B");
        lblAvgBandwidth.getStyleClass().addAll("kpi-value", "kpi-value-blue");
        Node cardAvgBandwidth = createKpiCard("AVG / REQUEST", lblAvgBandwidth, "received bytes");

        // Row 1 (4 boxes)
        kpiGrid.add(cardThreads, 0, 0);
        kpiGrid.add(cardReqs, 1, 0);
        kpiGrid.add(cardErrors, 2, 0);
        kpiGrid.add(cardTps, 3, 0);

        // Row 2 (4 boxes)
        kpiGrid.add(cardAvgLat, 0, 1);
        kpiGrid.add(cardP90, 1, 1);
        kpiGrid.add(cardTotalBandwidth, 2, 1);
        kpiGrid.add(cardAvgBandwidth, 3, 1);

        // Real-time Chart
        HBox chartRow = new HBox(10);
        chartRow.setPrefHeight(200);

        NumberAxis xAxisLat = new NumberAxis();
        xAxisLat.setLabel("Elapsed Time (s)");
        xAxisLat.setAutoRanging(true);
        NumberAxis yAxisLat = new NumberAxis();
        yAxisLat.setLabel("Latency (ms)");
        LineChart<Number, Number> latencyChart = new LineChart<>(xAxisLat, yAxisLat);
        latencyChart.setTitle("Real-Time Latency (ms)");
        latencyChart.setCreateSymbols(false);
        latencyChart.setAnimated(false);
        latencySeries = new XYChart.Series<>();
        latencySeries.setName("Avg Latency");
        latencyChart.getData().add(latencySeries);
        HBox.setHgrow(latencyChart, Priority.ALWAYS);

        NumberAxis xAxisTps = new NumberAxis();
        xAxisTps.setLabel("Elapsed Time (s)");
        xAxisTps.setAutoRanging(true);
        NumberAxis yAxisTps = new NumberAxis();
        yAxisTps.setLabel("Requests / sec");
        LineChart<Number, Number> tpsChart = new LineChart<>(xAxisTps, yAxisTps);
        tpsChart.setTitle("Real-Time Throughput (TPS)");
        tpsChart.setCreateSymbols(false);
        tpsChart.setAnimated(false);
        tpsSeries = new XYChart.Series<>();
        tpsSeries.setName("Current TPS");
        tpsChart.getData().add(tpsSeries);
        HBox.setHgrow(tpsChart, Priority.ALWAYS);

        chartRow.getChildren().addAll(latencyChart, tpsChart);

        // Live Log Table
        Label lblLogTitle = new Label("Live Request Stream Log:");
        lblLogTitle.setStyle("-fx-font-weight: bold; -fx-text-fill: #cbd5e1;");

        tblLiveLogs = new TableView<>(liveRecordsList);
        VBox.setVgrow(tblLiveLogs, Priority.ALWAYS);

        TableColumn<SampleResultRecord, String> colTime = new TableColumn<>("Time");
        colTime.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFormattedTime()));
        colTime.setPrefWidth(90);

        TableColumn<SampleResultRecord, String> colLabel = new TableColumn<>("Test Step");
        colLabel.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSampleLabel()));
        colLabel.setPrefWidth(260);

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
        colLat.setPrefWidth(90);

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

        TableColumn<SampleResultRecord, String> colMsg = new TableColumn<>("Message / Error");
        colMsg.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getMessage()));
        colMsg.setPrefWidth(220);

        tblLiveLogs.getColumns().addAll(colTime, colLabel, colMethod, colCode, colStatus, colLat, colBytes, colMsg);
        tblLiveLogs.setOnMouseClicked(event -> {
            if (event.getClickCount() == 1) {
                SampleResultRecord selected = tblLiveLogs.getSelectionModel().getSelectedItem();
                if (selected != null) showLiveRequestDetails(selected);
            }
        });

        container.getChildren().addAll(kpiGrid, chartRow, lblLogTitle, tblLiveLogs);
        return container;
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
        TextArea response = new TextArea("Status: " + record.getResponseCode()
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

    private Node createKpiCard(String title, Label valueLabel, String unit) {
        VBox box = new VBox(4);
        box.getStyleClass().add("kpi-card");
        box.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(box, Priority.ALWAYS);
        Label lblT = new Label(title);
        lblT.getStyleClass().add("kpi-title");
        Label lblU = new Label(unit);
        lblU.getStyleClass().add("kpi-unit");
        box.getChildren().addAll(lblT, valueLabel, lblU);
        return box;
    }

    private Node buildSummaryReportTab() {
        VBox container = new VBox(12);
        container.setPadding(new Insets(14));

        HBox topRow = new HBox(12);
        topRow.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label("Aggregated Performance Summary Report");
        title.getStyleClass().add("card-title");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);

        Button btnExportCsv = new Button("📤 Export Report to CSV");
        btnExportCsv.getStyleClass().add("btn-secondary");
        btnExportCsv.setOnAction(e -> exportReportCsv());

        Button btnRefresh = new Button("🔄 Refresh Stats");
        btnRefresh.getStyleClass().add("btn-action-small");
        btnRefresh.setOnAction(e -> refreshSummaryReport());

        topRow.getChildren().addAll(title, sp, btnExportCsv, btnRefresh);

        tblSummary = new TableView<>(summaryList);
        VBox.setVgrow(tblSummary, Priority.ALWAYS);

        TableColumn<StepSummaryStat, String> colName = new TableColumn<>("Test Step");
        colName.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getStepName()));
        colName.setPrefWidth(240);

        TableColumn<StepSummaryStat, String> colSamples = new TableColumn<>("# Samples");
        colSamples.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getCount())));
        colSamples.setPrefWidth(85);

        TableColumn<StepSummaryStat, String> colFails = new TableColumn<>("Failed");
        colFails.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getFailCount())));
        colFails.setPrefWidth(70);

        TableColumn<StepSummaryStat, String> colErr = new TableColumn<>("Error %");
        colErr.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f%%", d.getValue().getErrorPercentage())));
        colErr.setPrefWidth(80);

        TableColumn<StepSummaryStat, String> colAvg = new TableColumn<>("Avg (ms)");
        colAvg.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.1f", d.getValue().getAverageResponseTime())));
        colAvg.setPrefWidth(85);

        TableColumn<StepSummaryStat, String> colMin = new TableColumn<>("Min (ms)");
        colMin.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getMinResponseTime())));
        colMin.setPrefWidth(75);

        TableColumn<StepSummaryStat, String> colMax = new TableColumn<>("Max (ms)");
        colMax.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getMaxResponseTime())));
        colMax.setPrefWidth(75);

        TableColumn<StepSummaryStat, String> colP90 = new TableColumn<>("90th % (ms)");
        colP90.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getP90())));
        colP90.setPrefWidth(90);

        TableColumn<StepSummaryStat, String> colP95 = new TableColumn<>("95th % (ms)");
        colP95.setCellValueFactory(d -> new SimpleStringProperty(String.valueOf(d.getValue().getP95())));
        colP95.setPrefWidth(90);

        TableColumn<StepSummaryStat, String> colTps = new TableColumn<>("Throughput (req/s)");
        colTps.setCellValueFactory(d -> new SimpleStringProperty(String.format("%.2f", d.getValue().getThroughput())));
        colTps.setPrefWidth(125);

        tblSummary.getColumns().addAll(colName, colSamples, colFails, colErr, colAvg, colMin, colMax, colP90, colP95, colTps);

        container.getChildren().addAll(topRow, tblSummary);
        return container;
    }

    private void setupMetricsListeners() {
        metricsCollector.addRecordListener(record -> {
            Platform.runLater(() -> {
                liveRecordsList.add(record);
                if (liveRecordsList.size() > 500) {
                    liveRecordsList.remove(0);
                }
                tblLiveLogs.scrollTo(liveRecordsList.size() - 1);
            });
        });

        metricsCollector.addSnapshotListener(snap -> {
            Platform.runLater(() -> {
                lblActiveThreads.setText(String.valueOf(snap.activeThreads));
                lblTotalRequests.setText(String.format("%,d", snap.totalRequests));
                lblErrorRate.setText(String.format("%.1f%%", snap.errorRate));
                if (snap.errorRate > 0) {
                    lblErrorRate.getStyleClass().removeAll("kpi-value-green");
                    lblErrorRate.getStyleClass().add("kpi-value-red");
                } else {
                    lblErrorRate.getStyleClass().removeAll("kpi-value-red");
                    lblErrorRate.getStyleClass().add("kpi-value-green");
                }

                lblCurrentTps.setText(String.format("%.1f", snap.currentTps));
                lblAvgLatency.setText(String.format("%.0f ms", snap.avgLatency));
                lblTotalBandwidth.setText(formatBytes(snap.totalBytes));
                lblAvgBandwidth.setText(formatBytes(Math.round(snap.averageBytes)));

                // Add data to charts
                long elapsed = snap.elapsedSeconds;
                if (latencySeries.getData().size() > 60) latencySeries.getData().remove(0);
                latencySeries.getData().add(new XYChart.Data<>(elapsed, snap.avgLatency));

                if (tpsSeries.getData().size() > 60) tpsSeries.getData().remove(0);
                tpsSeries.getData().add(new XYChart.Data<>(elapsed, snap.currentTps));
            });
        });
    }

    private void startLoadTest() {
        if (jmeterManager.isRunning()) {
            return;
        }

        // Commit the currently edited table cells before creating the JMeter plan.
        syncCurrentStepTablesToModel();

        // Switch to Live Monitor tab
        centerTabPane.getSelectionModel().select(2);

        // Reset monitor data
        liveRecordsList.clear();
        latencySeries.getData().clear();
        tpsSeries.getData().clear();
        testStartTime = System.currentTimeMillis();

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
                    refreshSummaryReport();
                });
            }

            @Override
            public void onError(Throwable t) {
                Platform.runLater(() -> {
                    btnRun.setDisable(false);
                    btnStop.setDisable(true);
                    statusPill.setText("● ERROR");
                    showAlert(Alert.AlertType.ERROR, "Load Test Error", t.getMessage());
                });
            }
        });
    }

    private void stopLoadTest() {
        jmeterManager.stopTest(false);
    }

    private void refreshSummaryReport() {
        summaryList.clear();
        summaryList.addAll(metricsCollector.getStepSummaries());
    }

    private void exportReportCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Save Summary Report CSV");
        chooser.setInitialFileName("loadtest_summary_" + System.currentTimeMillis() + ".csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV Files (*.csv)", "*.csv"));
        File file = chooser.showSaveDialog(primaryStage);
        if (file != null) {
            try (FileWriter writer = new FileWriter(file)) {
                writer.write("Step Name,Samples,Failed,Error %,Avg ms,Min ms,Max ms,90th % ms,95th % ms,Throughput req/s\n");
                for (StepSummaryStat s : metricsCollector.getStepSummaries()) {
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

    private void refreshProjectTree() {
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
    }

    private void loadStepToEditor(TestStep step) {
        txtStepName.setText(step.getName());
        chkStepEnabled.setSelected(step.isEnabled());
        txtDelayMs.setText(String.valueOf(step.getDelayMs()));

        HttpRequestConfig req = step.getRequest();
        cmbMethod.setValue(req.getMethod());
        txtUrl.setText(req.getUrl());

        tblHeaders.setItems(FXCollections.observableArrayList(req.getHeaders()));
        tblParams.setItems(FXCollections.observableArrayList(req.getQueryParams()));

        cmbBodyType.setValue(req.getBodyType());
        txtBodyContent.setText(req.getBody() != null ? req.getBody() : "");

        tblExtractors.setItems(FXCollections.observableArrayList(step.getExtractors()));
        if (txtPostScript != null) {
            txtPostScript.setText(step.getPostScript() != null ? step.getPostScript() : "");
        }
        tblAssertions.setItems(FXCollections.observableArrayList(step.getAssertions()));
        updateEnvironmentButtonText();
    }

    private void loadVUserToForm() {
        VUserConfig cfg = currentProject.getVuserConfig();
        sldThreads.setValue(cfg.getThreadCount());
        sldRampUp.setValue(cfg.getRampUpSeconds());
        rdoIterations.setSelected(!cfg.isDurationBased());
        rdoDuration.setSelected(cfg.isDurationBased());
        txtLoopCount.setText(String.valueOf(cfg.getLoopCount()));
        txtDuration.setText(String.valueOf(cfg.getDurationSeconds()));

        chkUseCsv.setSelected(cfg.isUseCsvData());
        txtCsvPath.setText(cfg.getCsvFilePath() != null ? cfg.getCsvFilePath() : "");
        txtCsvVariables.setText(cfg.getCsvVariableNames() != null ? cfg.getCsvVariableNames() : "");
        cmbDelimiter.setValue(cfg.getCsvDelimiter());
        chkRecycleEof.setSelected(cfg.isRecycleOnEOF());
        chkStopThreadEof.setSelected(cfg.isStopThreadOnEOF());

        if (cfg.getCsvFilePath() != null && !cfg.getCsvFilePath().isEmpty()) {
            loadCsvPreview(new File(cfg.getCsvFilePath()), cfg.getCsvDelimiter());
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
                txtCsvVariables.setText(String.join(",", data.getHeaders()));
            }
        } catch (Exception e) {
            showAlert(Alert.AlertType.WARNING, "CSV Preview Warning", "Could not preview CSV: " + e.getMessage());
        }
    }

    private void handleSaveProject() {
        syncCurrentStepTablesToModel();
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

    private void showAlert(Alert.AlertType type, String title, String msg) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(msg);
        alert.showAndWait();
    }
}
