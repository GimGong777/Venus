package io.venus.execution.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import io.venus.execution.entity.po.ExecReportPO;

@Mapper
public interface ExecReportMapper extends BaseMapper<ExecReportPO> {
}
