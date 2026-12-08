package com.jessy.booking_project.ai;

import com.anthropic.client.AnthropicClient;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.jessy.booking_project.common.BusinessException;
import com.jessy.booking_project.common.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 「純文字進、純文字出」的 Claude 呼叫。
 *
 * <p>獨立成一個類別是為了讓呼叫 AI 的商業邏輯可以單元測試：測試只要 mock 這個類別，
 * 不必偽造 SDK 那一串 Message 物件，更不會打到真實的 AI API。
 */
@Slf4j
@Component
public class ClaudeTextClient {

    private final AnthropicClient claude;
    private final String model;

    public ClaudeTextClient(AnthropicClient claude, @Value("${app.ai.model}") String model) {
        this.claude = claude;
        this.model = model;
    }

    /**
     * 送出一則文字訊息並回傳 Claude 的文字回覆。
     *
     * @throws BusinessException 呼叫失敗或回應沒有文字時，統一轉成 {@code failure}；
     *                           第三方的錯誤細節只寫 log，不透給前端
     */
    public String complete(String systemPrompt, String userText, long maxTokens, ErrorCode failure) {
        MessageCreateParams params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .system(systemPrompt)
                .addUserMessage(userText)
                .build();

        long startedAt = System.currentTimeMillis();
        try {
            Message response = claude.messages().create(params);
            String text = response.content().stream()
                    .flatMap(block -> block.text().stream())
                    .map(textBlock -> textBlock.text())
                    .reduce("", String::concat)
                    .trim();
            // 與 AiDescriptionService 一樣只記用量，不記使用者內容
            log.info("Claude 文字呼叫：model={}, inputTokens={}, outputTokens={}, 耗時={}ms",
                    model,
                    response.usage().inputTokens(),
                    response.usage().outputTokens(),
                    System.currentTimeMillis() - startedAt);
            if (text.isBlank()) {
                log.error("Claude 回應沒有文字內容：stopReason={}", response.stopReason());
                throw new BusinessException(failure);
            }
            return text;
        } catch (BusinessException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Claude 文字呼叫失敗", e);
            throw new BusinessException(failure);
        }
    }
}
