package io.venus.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import io.venus.system.entity.po.EnvironmentPO;

@Mapper
public interface EnvironmentMapper extends BaseMapper<EnvironmentPO> {
}
