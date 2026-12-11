package com.taskboard.frontend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/** Exposes the backend base URL to the static frontend. */
@Controller
public class AppConfigController {

    private final String apiBaseUrl;

    public AppConfigController(@Value("${app.api-base-url}") String apiBaseUrl) {
        this.apiBaseUrl = apiBaseUrl;
    }

    @GetMapping(path = "/config.js", produces = "application/javascript;charset=UTF-8")
    @ResponseBody
    String configJs() {
        String safeUrl = apiBaseUrl.replace("\"", "").replace("\\", "");
        return "window.API_BASE_URL = \"" + safeUrl + "\";";
    }
}
