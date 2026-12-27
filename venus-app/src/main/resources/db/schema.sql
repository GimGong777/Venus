-- Venus 表结构（12 张表）。由 Spring SQL Init 在启动时执行，全部 IF NOT EXISTS，可重复执行。
-- 已上线部分的表结构变更请手工编写 db/changes/V<日期>__<说明>.sql，不要直接改这里。

CREATE TABLE IF NOT EXISTS t_sys_user (
    id           VARCHAR(36)  NOT NULL COMMENT '主键',
    username     VARCHAR(50)  NOT NULL COMMENT '登录名',
    password     VARCHAR(100) NOT NULL COMMENT '密码',
    display_name VARCHAR(50)  NOT NULL COMMENT '显示名',
    email        VARCHAR(100) NULL COMMENT '邮箱',
    system_admin TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否系统管理员',
    enable       TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用',
    create_by    VARCHAR(36)  NOT NULL COMMENT '创建人',
    update_by    VARCHAR(36)  NOT NULL COMMENT '修改人',
    create_time  DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '用户';

CREATE TABLE IF NOT EXISTS t_sys_project (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    name        VARCHAR(100) NOT NULL COMMENT '项目名称',
    description VARCHAR(500) NULL COMMENT '项目描述',
    enable      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用',
    create_by VARCHAR(36)  NOT NULL COMMENT '创建人',
    update_by VARCHAR(36)  NOT NULL COMMENT '修改人',
    create_time DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_name (name)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '项目';

CREATE TABLE IF NOT EXISTS t_sys_environment (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    name        VARCHAR(50)  NOT NULL COMMENT '环境名',
    base_url    VARCHAR(500) NOT NULL COMMENT '基础地址',
    headers     JSON         NULL COMMENT '公共请求头',
    variables   JSON         NULL COMMENT '环境变量',
    enable      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用',
    create_by VARCHAR(36)  NOT NULL COMMENT '创建人',
    update_by VARCHAR(36)  NOT NULL COMMENT '修改人',
    create_time DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME  NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '环境';

CREATE TABLE IF NOT EXISTS t_api_definition (
    id           VARCHAR(36)    NOT NULL COMMENT '主键',
    project_id   VARCHAR(36)    NOT NULL COMMENT '项目',
    name         VARCHAR(100)   NOT NULL COMMENT '接口名',
    method       VARCHAR(10)    NOT NULL COMMENT '请求方法',
    path         VARCHAR(500)   NOT NULL COMMENT '请求路径',
    headers      JSON           NULL COMMENT '请求头',
    query_params JSON           NULL COMMENT '查询参数',
    body_type    VARCHAR(20)    NOT NULL DEFAULT 'NONE' COMMENT '请求体类型',
    body         MEDIUMTEXT     NULL COMMENT '请求体',
    assertions   JSON           NULL COMMENT '断言规则',
    extractors   JSON           NULL COMMENT '提取规则',
    timeout_ms   INT            NOT NULL DEFAULT 30000 COMMENT '超时毫秒数',
    status       VARCHAR(20)    NOT NULL DEFAULT 'READY' COMMENT '接口状态',
    description  VARCHAR(1000)  NULL COMMENT '接口描述',
    create_by  VARCHAR(36)    NOT NULL COMMENT '创建人',
    update_by  VARCHAR(36)    NOT NULL COMMENT '修改人',
    create_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_project_name (project_id, name),
    KEY idx_project_update (project_id, update_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '接口定义';

CREATE TABLE IF NOT EXISTS t_api_scenario (
    id               VARCHAR(36)   NOT NULL COMMENT '主键',
    project_id       VARCHAR(36)   NOT NULL COMMENT '项目',
    name             VARCHAR(100)  NOT NULL COMMENT '场景名',
    description      VARCHAR(1000) NULL COMMENT '场景描述',
    environment_id   VARCHAR(36)   NULL COMMENT '默认环境',
    variables        JSON          NULL COMMENT '场景变量',
    failure_strategy VARCHAR(20)   NOT NULL DEFAULT 'STOP' COMMENT '失败策略',
    create_by      VARCHAR(36)   NOT NULL COMMENT '创建人',
    update_by      VARCHAR(36)   NOT NULL COMMENT '修改人',
    create_time      DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_project (project_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '接口场景';

CREATE TABLE IF NOT EXISTS t_api_scenario_step (
    id          VARCHAR(36)  NOT NULL COMMENT '主键',
    scenario_id VARCHAR(36)  NOT NULL COMMENT '场景',
    sort        INT          NOT NULL COMMENT '步骤顺序',
    name        VARCHAR(100) NOT NULL COMMENT '步骤名',
    type        VARCHAR(20)  NOT NULL COMMENT '步骤类型',
    api_id      VARCHAR(36)  NULL COMMENT '接口',
    delay_ms    INT          NULL COMMENT '延时毫秒数',
    variables   JSON         NULL COMMENT '步骤变量',
    enable      TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用',
    create_by   VARCHAR(36)  NOT NULL COMMENT '创建人',
    update_by   VARCHAR(36)  NOT NULL COMMENT '修改人',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_scenario_sort (scenario_id, sort)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '场景步骤';

CREATE TABLE IF NOT EXISTS t_exec_task (
    id                   VARCHAR(36)   NOT NULL COMMENT '主键',
    project_id           VARCHAR(36)   NOT NULL COMMENT '项目',
    environment_id       VARCHAR(36)   NOT NULL COMMENT '执行环境',
    environment_snapshot JSON          NULL COMMENT '环境快照',
    name                 VARCHAR(100)  NOT NULL COMMENT '任务名',
    status               VARCHAR(20)   NOT NULL DEFAULT 'PENDING' COMMENT '任务状态',
    stop_requested       TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '停止标记',
    stop_on_failure      TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '失败即停',
    total                INT           NOT NULL DEFAULT 0 COMMENT '任务项总数',
    success              INT           NOT NULL DEFAULT 0 COMMENT '成功项数',
    failed               INT           NOT NULL DEFAULT 0 COMMENT '失败项数',
    message              VARCHAR(1000) NULL COMMENT '任务说明',
    start_time           DATETIME      NULL COMMENT '开始时间',
    end_time             DATETIME      NULL COMMENT '结束时间',
    create_by            VARCHAR(36)   NOT NULL COMMENT '创建人',
    update_by            VARCHAR(36)   NOT NULL COMMENT '修改人',
    create_time          DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time          DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_project_create (project_id, create_time),
    KEY idx_status_create (status, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '执行任务';

CREATE TABLE IF NOT EXISTS t_exec_task_item (
    id            VARCHAR(36)   NOT NULL COMMENT '主键',
    task_id       VARCHAR(36)   NOT NULL COMMENT '任务',
    sort          INT           NOT NULL COMMENT '执行顺序',
    resource_type VARCHAR(20)   NOT NULL COMMENT '资源类型',
    resource_id   VARCHAR(36)   NOT NULL COMMENT '资源标识',
    resource_name VARCHAR(100)  NOT NULL COMMENT '资源名',
    status        VARCHAR(20)   NOT NULL DEFAULT 'PENDING' COMMENT '执行状态',
    report_id     VARCHAR(36)   NULL COMMENT '报告',
    error_message VARCHAR(2000) NULL COMMENT '失败原因',
    start_time    DATETIME      NULL COMMENT '开始时间',
    end_time      DATETIME      NULL COMMENT '结束时间',
    create_by     VARCHAR(36)   NOT NULL COMMENT '创建人',
    update_by     VARCHAR(36)   NOT NULL COMMENT '修改人',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_task_sort (task_id, sort)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '任务项';

CREATE TABLE IF NOT EXISTS t_exec_report (
    id                    VARCHAR(36)   NOT NULL COMMENT '主键',
    task_id               VARCHAR(36)   NOT NULL COMMENT '任务',
    task_item_id          VARCHAR(36)   NOT NULL COMMENT '任务项',
    project_id            VARCHAR(36)   NOT NULL COMMENT '项目',
    resource_type         VARCHAR(20)   NOT NULL COMMENT '资源类型',
    resource_id           VARCHAR(36)   NOT NULL COMMENT '资源标识',
    name                  VARCHAR(100)  NOT NULL COMMENT '报告名',
    status                VARCHAR(20)   NOT NULL DEFAULT 'RUNNING' COMMENT '报告状态',
    request_count         INT           NOT NULL DEFAULT 0 COMMENT '请求总数',
    success_count         INT           NOT NULL DEFAULT 0 COMMENT '成功请求数',
    failed_count          INT           NOT NULL DEFAULT 0 COMMENT '失败请求数',
    assertion_count       INT           NOT NULL DEFAULT 0 COMMENT '断言总数',
    assertion_success_count INT         NOT NULL DEFAULT 0 COMMENT '成功断言数',
    duration_ms           BIGINT        NOT NULL DEFAULT 0 COMMENT '总耗时毫秒数',
    start_time            DATETIME      NULL COMMENT '开始时间',
    end_time              DATETIME      NULL COMMENT '结束时间',
    message               VARCHAR(1000) NULL COMMENT '报告说明',
    create_by             VARCHAR(36)   NOT NULL COMMENT '创建人',
    update_by             VARCHAR(36)   NOT NULL COMMENT '修改人',
    create_time           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time           DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_task (task_id),
    KEY idx_project_create (project_id, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '执行报告';

CREATE TABLE IF NOT EXISTS t_exec_report_step (
    id               VARCHAR(36)   NOT NULL COMMENT '主键',
    report_id        VARCHAR(36)   NOT NULL COMMENT '报告',
    step_type        VARCHAR(20)   NOT NULL DEFAULT 'API' COMMENT '步骤类型',
    sort             INT           NOT NULL COMMENT '步骤顺序',
    name             VARCHAR(100)  NOT NULL COMMENT '步骤名',
    method           VARCHAR(10)   NULL COMMENT '请求方法',
    url              VARCHAR(1000) NULL COMMENT '请求地址',
    request_headers  MEDIUMTEXT    NULL COMMENT '请求头',
    request_body     MEDIUMTEXT    NULL COMMENT '请求体',
    response_status  INT           NULL COMMENT '响应状态码',
    response_headers MEDIUMTEXT    NULL COMMENT '响应头',
    response_body    MEDIUMTEXT    NULL COMMENT '响应体',
    action           VARCHAR(30)   NULL COMMENT '操作类型',
    selector         VARCHAR(500)  NULL COMMENT '界面定位器',
    page_url         VARCHAR(1000) NULL COMMENT '页面地址',
    screenshot_path  VARCHAR(500)  NULL COMMENT '截图路径',
    log              MEDIUMTEXT    NULL COMMENT '步骤日志',
    duration_ms      BIGINT        NULL COMMENT '耗时毫秒数',
    status           VARCHAR(20)   NOT NULL COMMENT '步骤状态',
    assertion_result JSON          NULL COMMENT '断言结果',
    error_message    VARCHAR(2000) NULL COMMENT '错误信息',
    create_by        VARCHAR(36)   NOT NULL COMMENT '创建人',
    update_by        VARCHAR(36)   NOT NULL COMMENT '修改人',
    create_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_report_sort (report_id, sort)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '报告步骤';

CREATE TABLE IF NOT EXISTS t_ui_case (
    id               VARCHAR(36)   NOT NULL COMMENT '主键',
    project_id       VARCHAR(36)   NOT NULL COMMENT '项目',
    name             VARCHAR(100)  NOT NULL COMMENT '用例名',
    description      VARCHAR(1000) NULL COMMENT '用例描述',
    environment_id   VARCHAR(36)   NULL COMMENT '默认环境',
    browser          VARCHAR(20)   NOT NULL DEFAULT 'chromium' COMMENT '浏览器类型',
    headless         TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否无头',
    timeout_ms       INT           NOT NULL DEFAULT 10000 COMMENT '步骤超时毫秒数',
    case_timeout_ms  INT           NOT NULL DEFAULT 120000 COMMENT '用例超时毫秒数',
    variables        JSON          NULL COMMENT '用例变量',
    failure_strategy VARCHAR(20)   NOT NULL DEFAULT 'STOP' COMMENT '失败策略',
    agent_context    TEXT          NULL COMMENT '智能体上下文',
    create_by      VARCHAR(36)   NOT NULL COMMENT '创建人',
    update_by      VARCHAR(36)   NOT NULL COMMENT '修改人',
    create_time      DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME   NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_project_name (project_id, name),
    KEY idx_project_update (project_id, update_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '界面用例';

CREATE TABLE IF NOT EXISTS t_ui_case_step (
    id            VARCHAR(36)   NOT NULL COMMENT '主键',
    case_id       VARCHAR(36)   NOT NULL COMMENT '用例',
    sort          INT           NOT NULL COMMENT '步骤顺序',
    name          VARCHAR(100)  NOT NULL COMMENT '步骤名',
    action        VARCHAR(30)   NOT NULL COMMENT '操作类型',
    locator_type  VARCHAR(20)   NULL COMMENT '定位方式',
    locator_value VARCHAR(500)  NULL COMMENT '定位值',
    input_value   VARCHAR(2000) NULL COMMENT '输入值',
    timeout_ms    INT           NULL COMMENT '步骤超时毫秒数',
    screenshot    TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '是否截图',
    enable        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否启用',
    create_by     VARCHAR(36)   NOT NULL COMMENT '创建人',
    update_by     VARCHAR(36)   NOT NULL COMMENT '修改人',
    create_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_case_sort (case_id, sort)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '界面用例步骤';
