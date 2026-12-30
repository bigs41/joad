package com.loadtest.gui;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class EchoLoadApp extends Application {

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("EchoLoad - Apache JMeter Modular Load Tester");
        primaryStage.setMinWidth(1100);
        primaryStage.setMinHeight(720);

        MainViewController controller = new MainViewController(primaryStage);
        Scene scene = new Scene(controller.buildUI(), 1240, 800);

        String cssPath = getClass().getResource("/com/loadtest/gui/style.css") != null 
                ? getClass().getResource("/com/loadtest/gui/style.css").toExternalForm() 
                : null;
        if (cssPath != null) {
            scene.getStylesheets().add(cssPath);
        }

        primaryStage.setScene(scene);
        primaryStage.setMaximized(true);
        primaryStage.setOnCloseRequest(controller::handleCloseRequest);
        primaryStage.show();
        primaryStage.setMaximized(true);
        controller.startIdleMemoryTracking();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
