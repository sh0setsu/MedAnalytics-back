package ru.medanalytics.cli;

import com.fasterxml.jackson.databind.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import ru.medanalytics.dto.Api;
import ru.medanalytics.service.UserOperations;
import com.fasterxml.jackson.core.JsonProcessingException;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

@Component
@Profile("cli")
@Order(10)
@RequiredArgsConstructor
public class UserCli implements CommandLineRunner {

    private final ObjectMapper mapper;
    private final UserOperations users;

    @Override
    public void run(String... args) throws Exception {
        Files.createDirectories(Path.of("output"));

        try (
                BufferedReader input = new BufferedReader(
                        new InputStreamReader(System.in, StandardCharsets.UTF_8)
                );
                BufferedWriter output = Files.newBufferedWriter(
                        Path.of("output/users-result.jsonl"),
                        StandardCharsets.UTF_8
                )
        ) {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                            "local-cli",
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                    )
            );

            String line;

            while ((line = input.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }

                Object result;

                try {
                    JsonNode command = mapper.readTree(line);
                    result = execute(command);
                } catch (Exception ex) {
                    // Не возвращаем текст внутренних исключений.
                    result = Map.of(
                            "ok", false,
                            "error", ex.getClass().getSimpleName()
                    );
                }

                String json = mapper.writeValueAsString(result);

                output.write(json);
                output.newLine();
                output.flush();
            }
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private Object execute(JsonNode command) throws JsonProcessingException {
        String operation = command.path("operation").asText();
        Long id = command.path("id").canConvertToLong()
                ? command.path("id").longValue()
                : null;

        return switch (operation) {
            case "create" -> users.create(
                    mapper.treeToValue(
                            command.required("data"), Api.UserCreate.class
                    )
            );

            case "read" -> users.get(requireId(id));

            case "list" -> users.list(PageRequest.of(0, 100));

            case "update" -> users.update(
                    requireId(id),
                    mapper.treeToValue(
                            command.required("data"), Api.UserUpdate.class
                    )
            );

            case "delete" -> {
                users.deactivate(requireId(id));
                yield Map.of("ok", true);
            }

            default -> throw new IllegalArgumentException(
                    "Unknown operation"
            );
        };
    }

    private Long requireId(Long id) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("Positive id is required");
        }
        return id;
    }
}