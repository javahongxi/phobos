package org.hongxi.babi.spring;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * babi-spring：Spring AI 示例学习入口
 */
@SpringBootApplication(excludeName = {
        "org.springframework.ai.model.openai.autoconfigure.OpenAiAudioSpeechAutoConfiguration"
})
public class BabiSpringApplication {
    public static void main(String[] args) {
        SpringApplication.run(BabiSpringApplication.class, args);
    }
}
