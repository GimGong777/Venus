package io.venus.api.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import io.venus.api.entity.po.ApiDefinitionPO;

@Mapper
public interface ApiDefinitionMapper extends BaseMapper<ApiDefinitionPO> {
}
