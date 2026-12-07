package com.qidian.attendance.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.awt.Desktop;
import java.net.URI;

@Component
public class BrowserLauncher {

    private static final Logger log = LoggerFactory.getLogger(BrowserLauncher.class);

    private final boolean enabled;
    private final Environment environment;

    public BrowserLauncher(@Value("${app.open-browser:false}") boolean enabled, Environment environment) {
        this.enabled = enabled;
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void openBrowser() {
        String port = environment.getProperty("local.server.port",
                environment.getProperty("server.port", "8080"));
        String url = "http://localhost:" + port + "/";
        log.info("访问地址: {}", url);
        if (!enabled) {
            return;
        }
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            } else {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            }
            log.info("已自动打开浏览器: {}", url);
        } catch (Exception e) {
            log.warn("自动打开浏览器失败，请手动访问 {}", url, e);
        }
    }
}
