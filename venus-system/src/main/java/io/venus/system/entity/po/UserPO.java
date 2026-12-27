package io.venus.system.entity.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import io.venus.common.entity.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * t_sys_user：用户不删除，靠 enable 停用。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("t_sys_user")
public class UserPO extends BaseEntity {

    /**
     * 登录名
     */
    @TableField("username")
    private String username;

    /**
     * BCrypt 密文，不随 DTO 输出。
     */
    @TableField("password")
    private String password;

    /**
     * 显示名
     */
    @TableField("display_name")
    private String displayName;

    /**
     * 邮箱
     */
    @TableField("email")
    private String email;

    /**
     * 是否系统管理员
     */
    @TableField("system_admin")
    private Boolean systemAdmin;

    /**
     * 是否启用
     */
    @TableField("enable")
    private Boolean enable;
}
