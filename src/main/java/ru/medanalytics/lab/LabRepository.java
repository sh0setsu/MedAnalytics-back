package ru.medanalytics.lab;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class LabRepository {
    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public Optional<JsonNode> one(String sql, Map<String, ?> parameters) {
        return jdbc.sql(sql).params(parameters)
                .query((rs, row) -> parse(rs.getString(1)))
                .optional();
    }

    public List<JsonNode> many(String sql, Map<String, ?> parameters) {
        return jdbc.sql(sql).params(parameters)
                .query((rs, row) -> parse(rs.getString(1)))
                .list();
    }

    public long count(String sql, Map<String, ?> parameters) {
        return jdbc.sql(sql).params(parameters).query(Long.class).single();
    }

    public String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Не удалось сериализовать данные исследования", ex);
        }
    }

    private JsonNode parse(String value) {
        try {
            return mapper.readTree(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Некорректный JSON из БД", ex);
        }
    }
}