package io.venus.common.web;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.Module;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import io.venus.common.util.TimeUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * LocalDateTime 在接口上传输为带时区偏移的 ISO-8601 字符串，如 {@code 2026-12-13T08:00:00.000+08:00}。
 * 时区取 spring.jackson.time-zone（默认 Asia/Shanghai）；落库时间用同一个时区（见 TimeUtils）。
 */
@Configuration(proxyBeanMethods = false)
public class JacksonConfig {

    private static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX");

    /** Spring Boot 会把容器里的 Module Bean 自动注册到 ObjectMapper。 */
    @Bean
    public Module venusLocalDateTimeModule(@Value("${spring.jackson.time-zone:Asia/Shanghai}") String zone) {
        ZoneId zoneId = ZoneId.of(zone);
        // 接口输出与落库时间共用同一时区
        TimeUtils.setTimeZone(zoneId);
        SimpleModule module = new SimpleModule("venus-local-datetime");
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(zoneId));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(zoneId));
        return module;
    }

    static final class LocalDateTimeSerializer extends JsonSerializer<LocalDateTime> {

        private final ZoneId zone;

        LocalDateTimeSerializer(ZoneId zone) {
            this.zone = zone;
        }

        @Override
        public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
            gen.writeString(value.atZone(zone).format(OUT));
        }
    }

    static final class LocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

        private final ZoneId zone;

        LocalDateTimeDeserializer(ZoneId zone) {
            this.zone = zone;
        }

        @Override
        public LocalDateTime deserialize(JsonParser parser, DeserializationContext ctxt) throws IOException {
            String text = parser.getText();
            if (text == null || text.isBlank()) {
                return null;
            }
            String value = text.trim();
            // 兼容 "yyyy-MM-dd HH:mm:ss"
            if (value.length() > 10 && value.charAt(10) == ' ') {
                value = value.substring(0, 10) + "T" + value.substring(11);
            }
            try {
                return LocalDateTime.parse(value);
            } catch (DateTimeParseException ignored) {
                // 继续按带偏移的格式解析
            }
            try {
                return OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalDateTime();
            } catch (DateTimeParseException e) {
                return (LocalDateTime) ctxt.handleWeirdStringValue(LocalDateTime.class, text,
                        "应为 ISO-8601 时间，如 2026-12-13T08:00:00.000+08:00");
            }
        }
    }
}
