package io.venus.system.config;

import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.common.util.JsonUtils;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;

/** JSON 列统一使用平台 ObjectMapper：忽略未知字段、支持 java.time。 */
@Configuration(proxyBeanMethods = false)
public class JsonTypeHandlerConfig {

    @PostConstruct
    void usePlatformObjectMapper() {
        JacksonTypeHandler.setObjectMapper(JsonUtils.MAPPER);
    }
}
