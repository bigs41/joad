package com.loadtest.util;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.loadtest.model.Project;
import com.loadtest.model.TestCase;
import com.loadtest.model.VUserConfig;

import java.io.File;
import java.nio.file.Files;

public class ProjectStorage {
    private static final File SYSTEM_PROJECT_FILE = new File(
            new File(System.getProperty("user.home"), ".echoload"), "project.json");
    private static final ObjectMapper mapper = new ObjectMapper()
            .enable(SerializationFeature.INDENT_OUTPUT);

    public static void saveProject(Project project, File file) throws Exception {
        mapper.writeValue(file, project);
    }

    public static byte[] toJsonBytes(Project project) throws Exception {
        return mapper.writeValueAsBytes(project);
    }

    public static Project loadProject(File file) throws Exception {
        return mapper.readValue(file, Project.class);
    }

    public static void saveTestCase(TestCase testCase, File file) throws Exception {
        mapper.writeValue(file, testCase);
    }

    public static TestCase loadTestCase(File file) throws Exception {
        return mapper.readValue(file, TestCase.class);
    }

    public static File getSystemProjectFile() {
        return SYSTEM_PROJECT_FILE;
    }

    public static void saveSystemProject(Project project) throws Exception {
        File parent = SYSTEM_PROJECT_FILE.getParentFile();
        if (parent != null) Files.createDirectories(parent.toPath());
        saveProject(project, SYSTEM_PROJECT_FILE);
    }

    public static Project loadSystemProjectOrDefault(Project fallback) {
        try {
            if (SYSTEM_PROJECT_FILE.isFile()) {
                Project loaded = loadProject(SYSTEM_PROJECT_FILE);
                if (loaded != null) {
                    if (loaded.getVuserConfig() == null) {
                        loaded.setVuserConfig(new VUserConfig());
                    }
                    return loaded;
                }
            }
        } catch (Exception e) {
            System.err.println("Could not load system project from " + SYSTEM_PROJECT_FILE.getAbsolutePath() + ": " + e.getMessage());
            e.printStackTrace();
        }
        return fallback;
    }
}
