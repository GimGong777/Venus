package io.venus.execution.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import io.venus.execution.entity.po.ExecTaskPO;

@Mapper
public interface ExecTaskMapper extends BaseMapper<ExecTaskPO> {
}
