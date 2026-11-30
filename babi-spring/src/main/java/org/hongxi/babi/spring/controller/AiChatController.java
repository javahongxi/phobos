package org.hongxi.babi.spring.controller;

import org.hongxi.babi.spring.support.ReasoningSse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

/**
 * AI 基础聊天控制器
 *
 * @author javahongxi
 */
@RestController
@RequestMapping("/ai")
public class AiChatController {

    private static final Logger log = LoggerFactory.getLogger(AiChatController.class);

    private final ChatClient chatClient;

    public AiChatController(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * 简单聊天接口
     */
    @RequestMapping("/chat")
    public String chat(@RequestParam String message) {
        log.info("收到聊天请求: {}", message);
        return chatClient.prompt()
                .user(message)
                .call()
                .content();
    }

    /**
     * 流式聊天接口（SSE 事件流）
     * <p>
     * 事件类型：{@code reasoning}（思考内容增量）、{@code token}（回答文本增量）、{@code done}（结束标记），
     * 转换逻辑见 {@link ReasoningSse}。
     */
    @RequestMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chatStream(@RequestParam String message) {
        log.info("开始流式对话: {}", message);
        return ReasoningSse.toSse(chatClient.prompt()
                .user(message)
                .stream()
                .chatResponse());
    }

    /**
     * 结构化输出示例
     * <p>
     * eg. 我叫张三，今年25岁，是一名软件工程师，喜欢编程和打篮球，邮箱是zhangsan@example.com
     * </p>
     */
    @RequestMapping("/extract")
    public Object extractPersonInfo(@RequestParam String message) {
        record PersonInfo(String name, Integer age, String email, String occupation) {}
        log.info("提取人员信息: {}", message);
        String prompt = """
                从以下文本中提取人员信息，并以 JSON 格式返回：
                %s
                
                需要提取的字段：name(姓名), age(年龄), email(邮箱), occupation(职业)
                如果某个字段无法提取，请设置为 null。
                """.formatted(message);
        return chatClient.prompt(new Prompt(prompt))
                .call()
                .entity(PersonInfo.class);
    }
}
