package com.loadtest.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Project {
    private String name = "Default LoadTest Project";
    private String description = "Load test project created with EchoLoad JMeter";
    private String baseUrl = "https://httpbin.org";
    private List<EnvironmentProfile> environments = new ArrayList<>();
    private String activeEnvironment = "Default";
    private List<KeyValuePair> globalHeaders = new ArrayList<>();
    private VUserConfig vuserConfig = new VUserConfig();
    private List<TestModule> modules = new ArrayList<>();

    public Project() {
    }

    public static Project createDefaultSample() {
        Project p = new Project();
        p.setName("E-Commerce Load Test Suite");
        p.setDescription("Modular load test suite imitating EchoAPI structure with VUser CSV import");
        p.setBaseUrl("https://httpbin.org");

        // Module 1: Authentication & User Profile
        TestModule authModule = new TestModule("01. Auth & Users", "Authentication, Login, and Profile checks");
        
        // Test Case 1: Login Flow
        TestCase loginCase = new TestCase("User Login & Token Extraction", "Log in with CSV credentials and extract auth token");
        
        TestStep loginStep = new TestStep("POST /post (Simulate Login)", HttpMethod.POST, "https://httpbin.org/post");
        loginStep.getRequest().setBodyType(HttpRequestConfig.BodyType.JSON);
        loginStep.getRequest().setBody("{\n  \"username\": \"${username}\",\n  \"password\": \"${password}\"\n}");
        loginStep.getRequest().getHeaders().add(new KeyValuePair("Content-Type", "application/json"));
        loginStep.getAssertions().add(new StepAssertion(StepAssertion.Type.STATUS_CODE, "200"));
        loginStep.getAssertions().add(new StepAssertion(StepAssertion.Type.RESPONSE_TIME_LT, "3000"));
        // Variable extractor for chaining
        loginStep.getExtractors().add(new VariableExtractor("extractedUser", "$.json.username"));
        loginCase.getSteps().add(loginStep);

        // Step 2: Get Profile with extracted or csv data
        TestStep profileStep = new TestStep("GET /headers (Fetch Profile)", HttpMethod.GET, "https://httpbin.org/headers");
        profileStep.getRequest().getHeaders().add(new KeyValuePair("X-User-Account", "${username}"));
        profileStep.getRequest().getHeaders().add(new KeyValuePair("Authorization", "Bearer ${token}"));
        profileStep.getAssertions().add(new StepAssertion(StepAssertion.Type.STATUS_CODE, "200"));
        profileStep.setDelayMs(200); // 200ms think time
        loginCase.getSteps().add(profileStep);

        authModule.getTestCases().add(loginCase);
        p.getModules().add(authModule);

        // Module 2: Products & Catalog
        TestModule catalogModule = new TestModule("02. Product Catalog", "Browse products and search");
        TestCase searchCase = new TestCase("Search & Item View", "Search query and inspect product detail");
        
        TestStep searchStep = new TestStep("GET /get?query=laptop", HttpMethod.GET, "https://httpbin.org/get?category=electronics&query=${username}");
        searchStep.getAssertions().add(new StepAssertion(StepAssertion.Type.STATUS_CODE, "200"));
        searchCase.getSteps().add(searchStep);
        catalogModule.getTestCases().add(searchCase);
        p.getModules().add(catalogModule);

        return p;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public List<EnvironmentProfile> getEnvironments() {
        return environments;
    }

    public void setEnvironments(List<EnvironmentProfile> environments) {
        this.environments = environments;
    }

    public String getActiveEnvironment() {
        return activeEnvironment;
    }

    public void setActiveEnvironment(String activeEnvironment) {
        this.activeEnvironment = activeEnvironment;
    }

    public List<KeyValuePair> getGlobalHeaders() {
        return globalHeaders;
    }

    public void setGlobalHeaders(List<KeyValuePair> globalHeaders) {
        this.globalHeaders = globalHeaders;
    }

    public VUserConfig getVuserConfig() {
        return vuserConfig;
    }

    public void setVuserConfig(VUserConfig vuserConfig) {
        this.vuserConfig = vuserConfig;
    }

    public List<TestModule> getModules() {
        return modules;
    }

    public void setModules(List<TestModule> modules) {
        this.modules = modules;
    }
}
