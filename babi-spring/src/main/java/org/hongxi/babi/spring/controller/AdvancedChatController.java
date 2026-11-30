package org.hongxi.babi.spring.controller;

import org.hongxi.babi.spring.support.ReasoningSse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * ChatClient 高级用法控制器
 * <p>
 * 演示 System Message、Few-shot Prompting、结构化提取、温度参数等高级特性
 * </p>
 *
 * @author javahongxi
 */
@RestController
@RequestMapping("/ai/advanced")
public class AdvancedChatController {

    private static final Logger log = LoggerFactory.getLogger(AdvancedChatController.class);

    private final ChatClient chatClient;

    public AdvancedChatController(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * 使用 System Message 设定 AI 角色
     *
     * @param message 用户消息
     * @return AI 回复
     */
    @RequestMapping("/system-message")
    public String chatWithSystemMessage(@RequestParam String message) {
        log.info("System Message 对话: {}", message);
        String response = chatClient.prompt()
                .system("你是一个资深的 Java 架构师，擅长设计高并发、高可用的分布式系统。回答要专业、深入。")
                .options(OpenAiChatOptions.builder().temperature(0.4)) // 低温度=更准确、更快回答
                .user(message)
                .call()
                .content();
        log.info("AI 回复: {}", response);
        return response;
    }

    /**
     * Few-shot Prompting - 提供示例引导 AI
     *
     * @param message 用户消息
     * @return AI 回复
     */
    @RequestMapping("/few-shot")
    public String fewShotPrompting(@RequestParam String message) {
        log.info("Few-shot 提示: {}", message);
        String response = chatClient.prompt()
                .system("""
                        你是一个代码翻译助手，请将用户的自然语言转换为 Java 代码。
                        
                        示例 1:
                        用户: 创建一个字符串变量 name，值为 "Hello"
                        AI: String name = "Hello";
                        
                        示例 2:
                        用户: 创建一个列表，包含 1, 2, 3
                        AI: List<Integer> list = Arrays.asList(1, 2, 3);
                        
                        现在请处理用户的请求：
                        """)
                .user(message)
                .call()
                .content();
        log.info("AI 回复: {}", response);
        return response;
    }

    /**
     * 提取用户信息为结构化数据
     * <p>
     * 测试示例: "我叫张三，今年25岁，是一名软件工程师，喜欢编程和打篮球，邮箱是zhangsan@example.com"
     * </p>
     *
     * @param message 包含用户信息的自然语言文本
     * @return 结构化的用户信息
     */
    @PostMapping("/extract-user")
    public Object extractUserInfo(@RequestParam String message) {
        log.info("提取用户信息: {}", message);

        record UserInfo(String name, Integer age, String email, List<String> hobbies, String occupation) {}

        return chatClient.prompt()
                .system("""
                        你是一个信息提取助手。请从用户的描述中提取个人信息，并以 JSON 格式返回。
                        
                        要求：
                        - name: 姓名（字符串）
                        - age: 年龄（整数）
                        - email: 邮箱（字符串）
                        - hobbies: 爱好（字符串数组）
                        - occupation: 职业（字符串）
                        
                        如果某些信息不存在，用 null 或空数组表示。
                        """)
                .user(message)
                .call()
                .entity(UserInfo.class);
    }

    /**
     * 带温度参数的创意性对话
     *
     * @param message 用户消息
     * @return AI 回复
     */
    @RequestMapping("/creative")
    public String creativeChat(@RequestParam String message) {
        log.info("创意性对话: {}", message);
        String response = chatClient.prompt()
                .system("你是一个富有创造力的作家，擅长写故事和诗歌。")
                .options(OpenAiChatOptions.builder().temperature(0.9)) // 高温度=更有创造力
                .user(message)
                .call()
                .content();
        log.info("AI 回复: {}", response);
        return response;
    }

    // ==================== 流式变体（reasoning/token/done SSE 事件） ====================

    /**
     * System Message 角色对话（流式，展示思考过程）
     */
    @GetMapping(value = "/system-message/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> chatWithSystemMessageStream(@RequestParam String message) {
        log.info("流式 System Message 对话: {}", message);
        return ReasoningSse.toSse(chatClient.prompt()
                .system("你是一个资深的 Java 架构师，擅长设计高并发、高可用的分布式系统。回答要专业、深入。")
                .options(OpenAiChatOptions.builder().temperature(0.4))
                .user(message)
                .stream()
                .chatResponse());
    }

    /**
     * Few-shot Prompting（流式，展示思考过程）
     */
    @GetMapping(value = "/few-shot/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> fewShotPromptingStream(@RequestParam String message) {
        log.info("流式 Few-shot 提示: {}", message);
        return ReasoningSse.toSse(chatClient.prompt()
                .system("""
                        你是一个代码翻译助手，请将用户的自然语言转换为 Java 代码。
                        
                        示例 1:
                        用户: 创建一个字符串变量 name，值为 "Hello"
                        AI: String name = "Hello";
                        
                        示例 2:
                        用户: 创建一个列表，包含 1, 2, 3
                        AI: List<Integer> list = Arrays.asList(1, 2, 3);
                        
                        现在请处理用户的请求：
                        """)
                .user(message)
                .stream()
                .chatResponse());
    }

    /**
     * 带温度参数的创意性对话（流式，展示思考过程）
     */
    @GetMapping(value = "/creative/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<String>> creativeChatStream(@RequestParam String message) {
        log.info("流式创意性对话: {}", message);
        return ReasoningSse.toSse(chatClient.prompt()
                .system("你是一个富有创造力的作家，擅长写故事和诗歌。")
                .options(OpenAiChatOptions.builder().temperature(0.9))
                .user(message)
                .stream()
                .chatResponse());
    }
}
