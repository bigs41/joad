package com.loadtest.util;

import com.loadtest.model.Project;
import com.loadtest.model.VUserConfig;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

public class ProjectStorageTest {

    @Test
    void testSaveAndLoadProjectWithVUserConfig(@TempDir File tempDir) throws Exception {
        File testFile = new File(tempDir, "test_project.json");

        Project original = Project.createDefaultSample();
        VUserConfig vuser = original.getVuserConfig();
        assertNotNull(vuser);
        vuser.setUseCsvData(true);
        vuser.setCsvFilePath("D:/test_data/users.csv");
        vuser.setCsvVariableNames("username,password,token");
        vuser.setCsvDelimiter(";");
        vuser.setRecycleOnEOF(false);
        vuser.setStopThreadOnEOF(true);
        vuser.setThreadCount(50);
        vuser.setRampUpSeconds(15);
        vuser.setDurationBased(true);
        vuser.setDurationSeconds(120);

        ProjectStorage.saveProject(original, testFile);
        assertTrue(testFile.exists());
        assertTrue(testFile.length() > 0);

        Project loaded = ProjectStorage.loadProject(testFile);
        assertNotNull(loaded);
        assertEquals(original.getName(), loaded.getName());
        assertNotNull(loaded.getVuserConfig());

        VUserConfig loadedVuser = loaded.getVuserConfig();
        assertTrue(loadedVuser.isUseCsvData());
        assertEquals("D:/test_data/users.csv", loadedVuser.getCsvFilePath());
        assertEquals("username,password,token", loadedVuser.getCsvVariableNames());
        assertEquals(";", loadedVuser.getCsvDelimiter());
        assertFalse(loadedVuser.isRecycleOnEOF());
        assertTrue(loadedVuser.isStopThreadOnEOF());
        assertEquals(50, loadedVuser.getThreadCount());
        assertEquals(15, loadedVuser.getRampUpSeconds());
        assertTrue(loadedVuser.isDurationBased());
        assertEquals(120, loadedVuser.getDurationSeconds());
    }
}
