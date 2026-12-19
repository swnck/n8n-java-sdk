package dev.swnck.webhook;

import dev.swnck.N8nException;
import dev.swnck.util.Json;

import com.fasterxml.jackson.databind.JsonNode;

import java.net.http.HttpHeaders;

public record WebhookResponse(int status, String body, HttpHeaders headers) {

    public boolean ok() { return status >= 200 && status < 300; }

    public JsonNode json() {
        try {
            return Json.MAPPER.readTree(body);
        } catch (Exception e) {
            throw new N8nException("response is not JSON: " + body, e);
        }
    }
}
