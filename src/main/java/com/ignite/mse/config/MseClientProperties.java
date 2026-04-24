package com.ignite.mse.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "mse.client")
public class MseClientProperties {

    private int timeoutSeconds = 20;
    @NotBlank
    private String rootDirectoryUrl;

    public int getTimeoutSeconds() {
        return timeoutSeconds;
    }

    public void setTimeoutSeconds(int timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public String getRootDirectoryUrl() {
        return rootDirectoryUrl;
    }

    public void setRootDirectoryUrl(String rootDirectoryUrl) {
        this.rootDirectoryUrl = rootDirectoryUrl;
    }
}