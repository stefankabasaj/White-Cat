package com.whitecat.os.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.ai.LlmClient.LlmResult;
import com.whitecat.os.ai.LlmClient.RawAction;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads an Anthropic Messages API response in which the model was forced to call the {@code propose_actions}
 * tool. Only depends on Jackson, so it is unit-tested without Spring. Anything unexpected is rejected rather
 * than guessed at.
 */
final class AnthropicResponseParser {

    static final String TOOL_NAME = "propose_actions";
    static final int MAX_ACTIONS = 5;

    private AnthropicResponseParser() {
    }

    static LlmResult parse(JsonNode response) {
        if (response == null || !response.path("content").isArray()) {
            throw new IllegalArgumentException("The model response has no content");
        }
        JsonNode input = null;
        for (JsonNode block : response.get("content")) {
            if ("tool_use".equals(block.path("type").asText()) && TOOL_NAME.equals(block.path("name").asText())) {
                input = block.path("input");
                break;
            }
        }
        if (input == null || !input.isObject()) {
            throw new IllegalArgumentException("The model did not return the expected structured answer");
        }
        String reply = input.path("reply").asText("").trim();
        if (reply.isEmpty()) {
            throw new IllegalArgumentException("The model returned an empty reply");
        }
        List<RawAction> actions = new ArrayList<>();
        JsonNode proposed = input.path("actions");
        if (proposed.isArray()) {
            for (JsonNode a : proposed) {
                if (actions.size() == MAX_ACTIONS) {
                    break;
                }
                actions.add(new RawAction(text(a, "type"), text(a, "projectId"), text(a, "title"),
                        text(a, "description"), text(a, "priority"), text(a, "dueDate"), text(a, "reason")));
            }
        }
        JsonNode usage = response.path("usage");
        return new LlmResult(reply, actions, usage.path("input_tokens").asInt(0), usage.path("output_tokens").asInt(0));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isTextual() ? value.asText() : null;
    }
}
