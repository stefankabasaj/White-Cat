package com.whitecat.os.ai;

import java.util.List;

/** Port to the language model. The only implementation that talks to a real model is {@link AnthropicLlmClient}. */
public interface LlmClient {

    boolean configured();

    String model();

    /** Throws {@link com.whitecat.os.common.ApiException} (503 / 502) when the model cannot answer. */
    LlmResult complete(String system, String user);

    /** A task the model suggests; every field is untrusted text until validated by {@link AiService}. */
    record RawAction(String type, String projectId, String title, String description, String priority,
                     String dueDate, String reason) {
    }

    record LlmResult(String reply, List<RawAction> actions, int inputTokens, int outputTokens) {
    }
}
