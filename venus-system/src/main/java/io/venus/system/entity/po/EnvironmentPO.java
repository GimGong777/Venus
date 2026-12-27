package io.venus.system.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import io.venus.common.model.KeyValue;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "t_sys_environment", autoResultMap = true)
public class EnvironmentPO extends BaseEntity {

    /**
     * 环境名
     */
    @TableField("name")
    private String name;

    /**
     * 基础地址，如 https://api.example.com，不带末尾斜杠。
     */
    @TableField("base_url")
    private String baseUrl;

    /**
     * 公共请求头
     */
    @TableField(value = "headers", typeHandler = JacksonTypeHandler.class)
    private List<KeyValue> headers;

    /**
     * 环境变量
     */
    @TableField(value = "variables", typeHandler = JacksonTypeHandler.class)
    private Map<String, String> variables;

    /**
     * 是否启用
     */
    @TableField("enable")
    private Boolean enable;
}
