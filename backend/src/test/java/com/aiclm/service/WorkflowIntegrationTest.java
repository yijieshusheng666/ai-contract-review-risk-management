package com.aiclm.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** 使用显式指定的本机验收库运行黑盒测试，复用交付给答辩人员的脚本。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "app.llm.enabled=false", "spring.mail.host="})
@EnabledIfEnvironmentVariable(named = "AICLM_E2E", matches = "true")
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:mysql://(localhost|127[.]0[.]0[.]1):3306/aiclm_check_[a-f0-9]{8}([?].*)?")
class WorkflowIntegrationTest {
    @LocalServerPort int port;

    @Test
    void contractLifecycleAndModelProtocol() throws Exception {
        run("acceptance.py", "--port", String.valueOf(port));
        run("model_check.py");
    }

    private void run(String file, String... args) throws Exception {
        var command = new ProcessBuilder(System.getenv().getOrDefault("PYTHON", "python"),
                "-u", Path.of("..", "scripts", file).toString());
        command.command().addAll(java.util.List.of(args));
        command.environment().put("TEST_PORT", String.valueOf(port));
        command.environment().put("PYTHONIOENCODING", "utf8");
        command.environment().remove("ACCEPTANCE_TLS");
        command.redirectErrorStream(true);
        Process process = command.start();
        try {
            assertThat(process.waitFor(3, TimeUnit.MINUTES)).as(file).isTrue();
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            System.out.print(output);
            assertThat(process.exitValue()).as(output).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
