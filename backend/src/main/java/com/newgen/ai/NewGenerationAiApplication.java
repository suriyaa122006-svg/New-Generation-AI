package com.newgen.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@SpringBootApplication
public class NewGenerationAiApplication {

    public static void main(String[] args) {
        loadDotEnvIfPresent();
        SpringApplication.run(NewGenerationAiApplication.class, args);
    }

    static void loadDotEnvIfPresent() {
        List<Path> candidates = List.of(
                Path.of(".env"),
                Path.of("..", ".env"),
                Path.of("New-Generation-AI", ".env"),
                Path.of("backend", ".env")
        );
        for (Path path : candidates) {
            if (!Files.isRegularFile(path)) continue;
            loadDotEnvFile(path);
        }
    }

    static void loadDotEnvFile(Path path) {
        try {
            for (String rawLine : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String line = rawLine.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String key = line.substring(0, eq).trim();
                String val = line.substring(eq + 1).trim();
                if ((val.startsWith("\"") && val.endsWith("\"")) || (val.startsWith("'") && val.endsWith("'"))) {
                    val = val.substring(1, val.length() - 1);
                }
                if (!key.isEmpty() && System.getenv(key) == null && System.getProperty(key) == null && !val.isEmpty()) {
                    System.setProperty(key, val);
                }
            }
        } catch (IOException ignored) {
        }
    }
}
