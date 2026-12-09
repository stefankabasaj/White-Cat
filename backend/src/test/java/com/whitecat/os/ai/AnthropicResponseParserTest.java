package com.whitecat.os.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.whitecat.os.ai.LlmClient.LlmResult;
import org.junit.jupiter.api.Test;

class AnthropicResponseParserTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private JsonNode json(String text) throws Exception {
        return mapper.readTree(text);
    }

    @Test
    void readsReplyActionsAndUsage() throws Exception {
        LlmResult result = AnthropicResponseParser.parse(json("""
                {"content":[{"type":"text","text":"ignored"},
                  {"type":"tool_use","name":"propose_actions","input":{
                    "reply":"Two invoices are overdue.",
                    "actions":[{"type":"CREATE_TASK","projectId":"p1","title":"Chase INV-0001","priority":"HIGH",
                                "dueDate":"2026-11-10","reason":"Overdue by 14 days"}]}}],
                 "usage":{"input_tokens":120,"output_tokens":45}}"""));

        assertThat(result.reply()).isEqualTo("Two invoices are overdue.");
        assertThat(result.inputTokens()).isEqualTo(120);
        assertThat(result.outputTokens()).isEqualTo(45);
        assertThat(result.actions()).hasSize(1);
        assertThat(result.actions().get(0).title()).isEqualTo("Chase INV-0001");
        assertThat(result.actions().get(0).priority()).isEqualTo("HIGH");
    }

    @Test
    void replyWithoutActionsIsFine() throws Exception {
        LlmResult result = AnthropicResponseParser.parse(json("""
                {"content":[{"type":"tool_use","name":"propose_actions","input":{"reply":"All clear."}}]}"""));
        assertThat(result.actions()).isEmpty();
        assertThat(result.inputTokens()).isZero();
    }

    @Test
    void rejectsAnythingUnexpected() throws Exception {
        assertThatThrownBy(() -> AnthropicResponseParser.parse(json("{\"content\":[{\"type\":\"text\",\"text\":\"hi\"}]}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AnthropicResponseParser.parse(json("{\"error\":\"boom\"}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AnthropicResponseParser.parse(json(
                "{\"content\":[{\"type\":\"tool_use\",\"name\":\"propose_actions\",\"input\":{\"reply\":\"  \"}}]}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AnthropicResponseParser.parse(json(
                "{\"content\":[{\"type\":\"tool_use\",\"name\":\"other_tool\",\"input\":{\"reply\":\"x\"}}]}")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AnthropicResponseParser.parse(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void capsTheNumberOfActionsAndIgnoresNonTextFields() throws Exception {
        StringBuilder actions = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            actions.append(i == 0 ? "" : ",").append("{\"type\":\"CREATE_TASK\",\"title\":\"t").append(i).append("\",\"priority\":5}");
        }
        LlmResult result = AnthropicResponseParser.parse(json(
                "{\"content\":[{\"type\":\"tool_use\",\"name\":\"propose_actions\",\"input\":{\"reply\":\"ok\",\"actions\":["
                        + actions + "]}}]}"));
        assertThat(result.actions()).hasSize(AnthropicResponseParser.MAX_ACTIONS);
        assertThat(result.actions().get(0).priority()).isNull();
    }
}
