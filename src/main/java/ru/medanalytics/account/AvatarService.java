package ru.medanalytics.account;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.medanalytics.security.CurrentActor;

import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.Arrays;
import java.util.Objects;

import static ru.medanalytics.exception.ApiException.badRequest;
import static ru.medanalytics.exception.ApiException.notFound;

@Service
@RequiredArgsConstructor
public class AvatarService {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_SIDE = 4096;

    private final JdbcClient jdbc;
    private final CurrentActor actor;

    public AccountApi.Avatar upload(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw badRequest("Выбери изображение размером не более 2 МБ");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw badRequest("Не удалось прочитать файл");
        }

        String type = validate(bytes);
        long id = actor.id();

        jdbc.sql("""
            UPDATE app_user
            SET avatar_data = :data, avatar_content_type = :type,
                avatar_updated_at = CURRENT_TIMESTAMP, version = version + 1
            WHERE id = :id
            """).param("data", bytes).param("type", type).param("id", id).update();

        return new AccountApi.Avatar(true, AccountService.avatarUrl(id));
    }

    public Image get(long id) {
        return jdbc.sql("""
            SELECT avatar_content_type, avatar_data
            FROM app_user WHERE id = :id AND active AND avatar_data IS NOT NULL
            """).param("id", id)
                .query((rs, row) -> new Image(rs.getString(1), rs.getBytes(2)))
                .optional().orElseThrow(() -> notFound("Аватар"));
    }

    public void delete() {
        jdbc.sql("""
            UPDATE app_user
            SET avatar_data = NULL, avatar_content_type = NULL,
                avatar_updated_at = CURRENT_TIMESTAMP, version = version + 1
            WHERE id = :id AND avatar_data IS NOT NULL
            """).param("id", actor.id()).update();
    }

    private String validate(byte[] bytes) {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) {
                throw badRequest("Не удалось прочитать изображение");
            }

            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw badRequest("Допустимые форматы: PNG, JPEG и WebP");
            }

            var reader = readers.next();
            try {
                String mime = switch (reader.getFormatName().toLowerCase(Locale.ROOT)) {
                    case "png" -> "image/png";
                    case "jpg", "jpeg" -> "image/jpeg";
                    case "webp" -> "image/webp";
                    default -> throw badRequest("Допустимые форматы: PNG, JPEG и WebP");
                };

                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_SIDE || height > MAX_SIDE) {
                    throw badRequest("Сторона изображения не должна превышать 4096 пикселей");
                }
                reader.read(0); // Проверяем, что первый кадр действительно декодируется.
                return mime;
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException ex) {
            throw badRequest("Файл повреждён или не является изображением");
        }
    }

    public record Image(String contentType, byte[] data) {
        public Image {
            data = Objects.requireNonNull(data, "data").clone();
        }

        @Override
        public byte[] data() {
            return data.clone();
        }

        @Override
        public boolean equals(Object other) {
            return this == other
                    || (other instanceof Image(String otherContentType, byte[] otherData)
                    && Objects.equals(contentType, otherContentType)
                    && Arrays.equals(data, otherData));
        }

        @Override
        public int hashCode() {
            return 31 * Objects.hashCode(contentType) + Arrays.hashCode(data);
        }

        @Override
        public String toString() {
            return "Image[contentType=" + contentType
                    + ", sizeBytes=" + data.length + "]";
        }
    }
}