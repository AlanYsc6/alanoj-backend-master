package com.alan.oj;

import com.alan.oj.judge.JudgeManager;
import com.alan.oj.judge.codesandbox.RemoteCodeSandbox;
import com.alan.oj.judge.codesandbox.model.ExecuteCodeRequest;
import com.alan.oj.judge.codesandbox.model.ExecuteCodeResponse;
import com.alan.oj.judge.strategy.JudgeContext;
import com.alan.oj.model.dto.question.JudgeCase;
import com.alan.oj.model.dto.question.JudgeConfig;
import java.util.Arrays;
import java.util.Collections;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.client.HttpClientErrorException;

import static org.junit.jupiter.api.Assertions.*;

/** 仅在显式启用时访问本地沙箱，不启动调度器，不接触 MySQL。 */
@EnabledIfEnvironmentVariable(named = "ALANOJ_SANDBOX_TESTS", matches = "true")
class SandboxIntegrationTest {
    private final String url = "http://127.0.0.1:8090";

    @ParameterizedTest
    @ValueSource(strings = {"java", "c"})
    void realSandbox(String language) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource("application.yml"));
        Properties props = yaml.getObject();
        String secret = System.getenv().getOrDefault("ALANOJ_SANDBOX_SECRET", props.getProperty("judge.secret"));
        RemoteCodeSandbox sandbox = new RemoteCodeSandbox(new RestTemplateBuilder(), url, secret);
        String code = language.equals("c")
                ? "#include <stdio.h>\nint main(){int x;scanf(\"%d\", &x);printf(\"%d\\n\",x*x);return 0;}"
                : "public class Main { public static void main(String[] a){"
                + "int x = new java.util.Scanner(System.in).nextInt(); System.out.println(x*x);}}";
        ExecuteCodeResponse response = sandbox.execute(
                new ExecuteCodeRequest(language, code, Arrays.asList("3", "-4\n")));
        assertEquals(Arrays.asList("9", "16"), response.getOutputList());
        JudgeCase a = new JudgeCase();
        a.setOutput("9");
        JudgeCase b = new JudgeCase();
        b.setOutput("16");
        JudgeConfig config = new JudgeConfig();
        config.setTimeLimit(2000L);
        config.setMemoryLimit(262144L);
        JudgeContext context = new JudgeContext(Arrays.asList(a, b), config, response);
        assertEquals("Accepted", new JudgeManager().judge(language, context).getMessage());
    }

    @Test
    void sandboxRejectsInvalidSecret() {
        RemoteCodeSandbox sandbox = new RemoteCodeSandbox(new RestTemplateBuilder(), url, "invalid-test-key");
        ExecuteCodeRequest request = new ExecuteCodeRequest("c", "int main(){}", Collections.singletonList(""));
        assertThrows(HttpClientErrorException.Forbidden.class, () -> sandbox.execute(request));
    }
}
