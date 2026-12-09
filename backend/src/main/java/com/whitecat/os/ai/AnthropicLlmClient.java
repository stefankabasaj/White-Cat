package com.whitecat.os.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.whitecat.os.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Calls the Anthropic Messages API and forces a structured answer by requiring the model to use the
 * {@code propose_actions} tool. The model can only suggest; nothing it returns is executed by this class.
 * Upstream error bodies and the API key are never logged or returned to the caller.
 */
@Component
public class AnthropicLlmClient implements LlmClient {

    private static final Logger log = LoggerFactory.getLogger(AnthropicLlmClient.class);
    private static final String API_VERSION = "2023-06-01";

    private final AiProperties properties;
    private final ObjectMapper mapper;
    private final RestClient http;

    public AnthropicLlmClient(AiProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Math.min(properties.timeout().toMillis(), 10_000));
        factory.setReadTimeout((int) properties.timeout().toMillis());
        this.http = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(factory).build();
    }

    @Override
    public boolean configured() {
        return properties.configured();
    }

    @Override
    public String model() {
        return properties.model();
    }

    @Override
    public LlmResult complete(String system, String user) {
        if (!configured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_NOT_CONFIGURED",
                    "The AI workspace is not configured on this server");
        }
        JsonNode response;
        try {
            response = http.post().uri("/v1/messages")
                    .header("x-api-key", properties.apiKey())
                    .header("anthropic-version", API_VERSION)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(buildRequest(system, user))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            log.warn("AI provider returned HTTP {}", e.getStatusCode().value());
            throw upstream("The AI service rejected the request (HTTP " + e.getStatusCode().value() + ")");
        } catch (RestClientException e) {
            log.warn("AI provider call failed: {}", e.getClass().getSimpleName());
            throw upstream("The AI service did not respond in time");
        }
        try {
            return AnthropicResponseParser.parse(response);
        } catch (IllegalArgumentException e) {
            log.warn("AI provider response was not usable: {}", e.getMessage());
            throw upstream("The AI service returned an answer that could not be used");
        }
    }

    private ObjectNode buildRequest(String system, String user) {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", properties.model());
        body.put("max_tokens", properties.maxOutputTokens());
        body.put("system", system);
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "user").put("content", user);
        ArrayNode tools = body.putArray("tools");
        tools.add(toolDefinition());
        body.putObject("tool_choice").put("type", "tool").put("name", AnthropicResponseParser.TOOL_NAME);
        return body;
    }

    private ObjectNode toolDefinition() {
        ObjectNode tool = mapper.createObjectNode();
        tool.put("name", AnthropicResponseParser.TOOL_NAME);
        tool.put("description", "Answer the user and optionally propose tasks for a person to approve. "
                + "Proposed tasks are NOT created until a human approves them.");
        ObjectNode schema = tool.putObject("input_schema");
        schema.put("type", "object");
        ObjectNode props = schema.putObject("properties");
        props.putObject("reply").put("type", "string").put("description", "Your answer to the user, in plain text.");
        ObjectNode actions = props.putObject("actions");
        actions.put("type", "array").put("maxItems", AnthropicResponseParser.MAX_ACTIONS);
        ObjectNode item = actions.putObject("items");
        item.put("type", "object");
        ObjectNode ip = item.putObject("properties");
        ip.putObject("type").put("type", "string").putArray("enum").add("CREATE_TASK");
        ip.putObject("projectId").put("type", "string").put("description", "Id of an existing project from the data.");
        ip.putObject("title").put("type", "string").put("description", "Short task title.");
        ip.putObject("description").put("type", "string");
        ip.putObject("priority").put("type", "string").putArray("enum").add("LOW").add("MEDIUM").add("HIGH");
        ip.putObject("dueDate").put("type", "string").put("description", "YYYY-MM-DD, optional.");
        ip.putObject("reason").put("type", "string").put("description", "Why this task helps.");
        item.putArray("required").add("type").add("projectId").add("title").add("reason");
        schema.putArray("required").add("reply");
        return tool;
    }

    private static ApiException upstream(String message) {
        return new ApiException(HttpStatus.BAD_GATEWAY, "AI_UPSTREAM_ERROR", message);
    }
}
