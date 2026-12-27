package io.venus.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import io.venus.system.entity.po.UserPO;

@Mapper
public interface UserMapper extends BaseMapper<UserPO> {
}
