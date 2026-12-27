package com.alan.oj.judge.codesandbox;

import com.alan.oj.judge.codesandbox.model.ExecuteCodeRequest;
import com.alan.oj.judge.codesandbox.model.ExecuteCodeResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.client.RestTemplate;

@Component
public class RemoteCodeSandbox implements CodeSandbox {
    private final RestTemplate client;
    private final String url;
    private final String secret;

    public RemoteCodeSandbox(RestTemplateBuilder builder, @Value("${judge.sandbox-url}") String url,
                             @Value("${judge.secret}") String secret) {
        Assert.hasText(secret, "请配置沙箱密钥");
        this.url = url + "/executeCode";
        this.secret = secret;
        // 编译 15 秒 + 20 组各 5 秒，额外预留容器清理与通信时间。
        client = builder.setConnectTimeout(Duration.ofSeconds(3))
                .setReadTimeout(Duration.ofSeconds(150)).build();
    }

    @Override
    public ExecuteCodeResponse execute(ExecuteCodeRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("auth", secret);
        return client.postForObject(url, new HttpEntity<>(request, headers), ExecuteCodeResponse.class);
    }
}
