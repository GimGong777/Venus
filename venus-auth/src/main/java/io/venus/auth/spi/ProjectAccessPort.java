package io.venus.auth.spi;

/** 项目访问校验所需的数据端口（由 venus-system 实现）；项目已与成员解耦，仅校验项目存在性。 */
public interface ProjectAccessPort {

    boolean exists(String projectId);
}
