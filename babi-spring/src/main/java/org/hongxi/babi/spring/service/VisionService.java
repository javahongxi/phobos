package org.hongxi.babi.spring.service;

import org.hongxi.babi.spring.support.ReasoningSse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 多模态图像处理服务
 * <p>
 * 演示如何使用 AI 模型理解和描述图片内容。
 * </p>
 *
 * @author javahongxi
 */
@Service
public class VisionService {

    private static final Logger log = LoggerFactory.getLogger(VisionService.class);

    private final ChatClient chatClient;

    public VisionService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    /**
     * 通过 URL 分析图片
     *
     * @param imageUrl 图片 URL
     * @param prompt   提示词
     * @return 图片描述
     */
    public String analyzeImageByUrl(String imageUrl, String prompt) {
        log.info("分析图片 URL: {}", imageUrl);

        try {
            Resource imageResource = new UrlResource(imageUrl);

            String description = chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text(prompt)
                            .media(MediaType.IMAGE_JPEG, imageResource))
                    .call()
                    .content();

            log.info("图片描述: {}", description);

            return description;
        } catch (Exception e) {
            log.error("分析图片失败", e);
            throw new RuntimeException("分析图片失败: " + e.getMessage(), e);
        }
    }

    /**
     * 上传并分析图片
     *
     * @param file   图片文件
     * @param prompt 提示词
     * @return 图片描述
     */
    public String analyzeUploadedImage(MultipartFile file, String prompt) {
        log.info("上传并分析图片: {}", file.getOriginalFilename());

        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("upload-", "-" + file.getOriginalFilename());
            file.transferTo(tempFile);

            Resource imageResource = new UrlResource(tempFile.toUri());

            String description = chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text(prompt)
                            .media(MediaType.IMAGE_JPEG, imageResource))
                    .call()
                    .content();

            log.info("图片描述: {}", description);

            return description;
        } catch (IOException e) {
            log.error("处理上传文件失败", e);
            throw new RuntimeException("处理上传文件失败: " + e.getMessage(), e);
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException e) {
                    log.warn("删除临时文件失败: {}", tempFile, e);
                }
            }
        }
    }

    /**
     * OCR 文字识别
     *
     * @param imageUrl 图片 URL
     * @return 识别的文字
     */
    public String ocrTextRecognition(String imageUrl) {
        log.info("OCR 文字识别: {}", imageUrl);

        try {
            Resource imageResource = new UrlResource(imageUrl);

            String text = chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text("请提取图片中的所有文字，保持原有格式")
                            .media(MediaType.IMAGE_JPEG, imageResource))
                    .call()
                    .content();

            log.info("识别结果: {}", text);

            return text;
        } catch (Exception e) {
            log.error("OCR 识别失败", e);
            throw new RuntimeException("OCR 识别失败: " + e.getMessage(), e);
        }
    }

    /**
     * 图表分析
     *
     * @param imageUrl 图表 URL
     * @return 图表分析结果
     */
    public String analyzeChart(String imageUrl) {
        log.info("分析图表: {}", imageUrl);

        try {
            Resource imageResource = new UrlResource(imageUrl);

            String analysis = chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text("请分析这个图表，包括：\n" +
                                  "1. 图表类型\n" +
                                  "2. 数据趋势\n" +
                                  "3. 关键发现\n" +
                                  "4. 结论建议")
                            .media(MediaType.IMAGE_JPEG, imageResource))
                    .call()
                    .content();

            log.info("图表分析: {}", analysis);

            return analysis;
        } catch (Exception e) {
            log.error("图表分析失败", e);
            throw new RuntimeException("图表分析失败: " + e.getMessage(), e);
        }
    }

    /**
     * 代码截图转代码
     *
     * @param imageUrl 代码截图 URL
     * @return 转换后的代码
     */
    public String codeFromImage(String imageUrl) {
        log.info("代码截图转换: {}", imageUrl);

        try {
            Resource imageResource = new UrlResource(imageUrl);

            String code = chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text("请将这张图片中的代码完整提取出来，保持格式和缩进")
                            .media(MediaType.IMAGE_JPEG, imageResource))
                    .call()
                    .content();

            log.info("提取的代码: {}", code);

            return code;
        } catch (Exception e) {
            log.error("代码提取失败", e);
            throw new RuntimeException("代码提取失败: " + e.getMessage(), e);
        }
    }

    /**
     * 通过 URL 分析图片（流式），带思考过程
     *
     * @param imageUrl 图片 URL
     * @param prompt   提示词
     * @return reasoning/token/done SSE 事件流
     */
    public Flux<ServerSentEvent<String>> analyzeImageByUrlStream(String imageUrl, String prompt) {
        log.info("流式分析图片 URL: {}", imageUrl);
        return streamChat(imageUrl, prompt);
    }

    /**
     * OCR 文字识别（流式）
     */
    public Flux<ServerSentEvent<String>> ocrStream(String imageUrl) {
        log.info("流式 OCR 文字识别: {}", imageUrl);
        return streamChat(imageUrl, "请提取图片中的所有文字，保持原有格式");
    }

    /**
     * 图表分析（流式）
     */
    public Flux<ServerSentEvent<String>> analyzeChartStream(String imageUrl) {
        log.info("流式分析图表: {}", imageUrl);
        return streamChat(imageUrl, """
                请分析这个图表，包括：
                1. 图表类型
                2. 数据趋势
                3. 关键发现
                4. 结论建议""");
    }

    /**
     * 代码截图转代码（流式）
     */
    public Flux<ServerSentEvent<String>> codeFromImageStream(String imageUrl) {
        log.info("流式代码截图转换: {}", imageUrl);
        return streamChat(imageUrl, "请将这张图片中的代码完整提取出来，保持格式和缩进");
    }

    /**
     * 多图片对比分析（流式）
     */
    public Flux<ServerSentEvent<String>> compareImagesStream(String imageUrl1, String imageUrl2) {
        log.info("流式对比图片: {} vs {}", imageUrl1, imageUrl2);
        try {
            Resource image1 = new UrlResource(imageUrl1);
            Resource image2 = new UrlResource(imageUrl2);
            return ReasoningSse.toSse(chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text("请对比这两张图片，分析它们的相似点和不同点")
                            .media(MediaType.IMAGE_JPEG, image1)
                            .media(MediaType.IMAGE_JPEG, image2))
                    .stream()
                    .chatResponse());
        } catch (Exception e) {
            log.error("图片对比失败", e);
            return errorStream("图片对比失败: " + e.getMessage());
        }
    }

    /**
     * 上传并分析图片（流式）
     */
    public Flux<ServerSentEvent<String>> analyzeUploadedImageStream(MultipartFile file, String prompt) {
        log.info("上传并流式分析图片: {}", file.getOriginalFilename());
        Path tempFile = null;
        try {
            // 流式响应期间 MultipartFile 可能已被容器清理，先落盘为临时文件
            tempFile = Files.createTempFile("stream-upload-", "-" + file.getOriginalFilename());
            file.transferTo(tempFile);

            Resource imageResource = new UrlResource(tempFile.toUri());
            Path toClean = tempFile;
            return ReasoningSse.toSse(chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text(prompt)
                            .media(MediaType.IMAGE_JPEG, imageResource))
                    .stream()
                    .chatResponse())
                    .doFinally(signal -> {
                        try {
                            Files.deleteIfExists(toClean);
                        } catch (IOException e) {
                            log.warn("删除临时文件失败: {}", toClean, e);
                        }
                    });
        } catch (Exception e) {
            log.error("上传分析图片失败", e);
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                }
            }
            return errorStream("上传分析图片失败: " + e.getMessage());
        }
    }

    /**
     * 单图 + 提示词的通用流式调用
     */
    private Flux<ServerSentEvent<String>> streamChat(String imageUrl, String prompt) {
        try {
            Resource imageResource = new UrlResource(imageUrl);
            return ReasoningSse.toSse(chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text(prompt)
                            .media(MediaType.IMAGE_JPEG, imageResource))
                    .stream()
                    .chatResponse());
        } catch (Exception e) {
            log.error("视觉流式调用失败", e);
            return errorStream("视觉流式调用失败: " + e.getMessage());
        }
    }

    private Flux<ServerSentEvent<String>> errorStream(String message) {
        return Flux.just(ReasoningSse.errorEvent(message), ReasoningSse.doneEvent());
    }

    /**
     * 多图片对比分析
     *
     * @param imageUrl1 第一张图片 URL
     * @param imageUrl2 第二张图片 URL
     * @return 对比分析结果
     */
    public String compareImages(String imageUrl1, String imageUrl2) {
        log.info("对比图片: {} vs {}", imageUrl1, imageUrl2);

        try {
            Resource image1 = new UrlResource(imageUrl1);
            Resource image2 = new UrlResource(imageUrl2);

            String comparison = chatClient.prompt()
                    .user(userSpec -> userSpec
                            .text("请对比这两张图片，分析它们的相似点和不同点")
                            .media(MediaType.IMAGE_JPEG, image1)
                            .media(MediaType.IMAGE_JPEG, image2))
                    .call()
                    .content();

            log.info("对比结果: {}", comparison);

            return comparison;
        } catch (Exception e) {
            log.error("图片对比失败", e);
            throw new RuntimeException("图片对比失败: " + e.getMessage(), e);
        }
    }
}
