package com.loadtest.jmeter;

import groovy.lang.GroovyShell;
import org.apache.jmeter.samplers.SampleResult;
import org.junit.jupiter.api.Test;

public class PostScriptTest {

    @Test
    public void debugGroovyError() {
        String script = JMeterEngineManager.buildGroovyPostScript("token = res.data.token");

        groovy.lang.Binding binding = new groovy.lang.Binding();
        SampleResult prev = new SampleResult();
        prev.setResponseData("{\"token\": \"flat_tok_123\"}", "UTF-8");
        prev.setResponseCode("200");
        binding.setVariable("prev", prev);
        
        org.apache.jmeter.threads.JMeterVariables vars = new org.apache.jmeter.threads.JMeterVariables();
        binding.setVariable("vars", vars);

        GroovyShell shell = new GroovyShell(binding);
        try {
            shell.evaluate(script);
        } catch (Throwable e) {
            e.printStackTrace();
        }
        System.err.println("VARS TOKEN: [" + vars.get("token") + "]");
    }
}
