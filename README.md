# Venus（MVP）后端

精简测试平台的 API 服务：接口自动化 + Web UI 自动化。按 `E:\TestWorkSpace\docs\Venus-MVP-概要设计.md`、`Venus-MVP-详细设计.md`（V1.25）实现，数据模型见 `E:\TestWorkSpace\docs\Venus-MVP-E-R图.md`。

- 后端：Java 21 / Spring Boot 3.5 / MyBatis-Plus 3.5 / MySQL 8，**7 个 Maven 模块**，包名 `io.venus`
- 前端：独立工程 [`../Venus-ui`](../Venus-ui)（Vite 6 + Vue 3 + Element Plus），**各自构建、各自启动、各自部署**，后端不打包前端
- UI 自动化：e2e 框架（npm `e2e` 0.25.0 + `@e2e-dev/web` 0.17.0），Java 生成 e2e 工程并经 Node 子进程执行

## 1. 目录

```
TestWorkSpace/
├── Venus/                  后端工程（本仓库）
│   ├── pom.xml             聚合 POM
│   ├── venus-common/       统一响应、错误码、异常、分页、实体基类、变量解析、JSON/时间工具
│   ├── venus-auth/         认证与权限：登录、JWT、过滤链、登录态、项目存在性校验、初始管理员、生产校验
│   ├── venus-system/       用户、项目、环境（实现 auth 定义的数据端口）
│   ├── venus-api/          接口定义、场景、场景步骤
│   ├── venus-ui/           UI 用例/步骤、e2e 适配器（生成工程、调度子进程、回收结果、回环转发）
│   ├── venus-execution/    接口执行、断言、提取、场景执行、任务调度、报告、调试、清理
│   └── venus-app/          启动类、配置、schema.sql、CORS、纯后端打包（jar 内无 static/）
└── Venus-ui/               前端工程（独立目录）
```

### 分层约定

5 个业务模块（auth/system/api/ui/execution）统一按五层分包，参考 `metersphere/backend` 的“域模块 + 模块内按层分包”：

```
io.venus.<模块>/
├── controller/    @RestController
├── service/       @Service 业务类与校验/业务组件（不做接口/impl 拆分）
├── mapper/        @Mapper extends BaseMapper
├── entity/po/     @TableName 实体表对象（类名以 PO 结尾，继承 BaseEntity；字段用 @TableField 显式映射列名并带注释）
└── dto/           HTTP 出入参与内嵌值对象（*Request / *DTO / *Response / 结果模型）
```

其他职责按需建包：`security`、`spi`、`bootstrap`、`provider`（实现 spi 的适配器）、`e2e`、`engine`、
`forward`、`config`、`db`、`enums`。`venus-common`（工具、响应与实体基类）与 `venus-app`（启动装配）不套五层。

### 审计字段

所有表（13 张）统一带 `create_by` / `update_by` / `create_time` / `update_time`，不设 `deleted` 字段。
13 个实体表对象（`UserPO`、`ProjectPO`、`ApiDefinitionPO` 等，类名均以 `PO` 结尾）继承 `io.venus.common.entity.BaseEntity`（`id` 与这 4 个审计字段），子类标注 `@EqualsAndHashCode(callSuper = true)`；每个字段使用 `@TableField` 显式映射列名并带中文注释：

- 插入时 `create_by = update_by = 当前用户`；
- 更新时只改 `update_by` 与 `update_time`；
- 无登录上下文（任务执行线程、启动初始化、定时恢复）记为 `system`；
- 删除为物理删除；
- 时间列统一 `DATETIME`（不带精度），`create_time` / `update_time` 默认 `CURRENT_TIMESTAMP`。

## 2. 环境要求

| 组件 | 版本 | 说明 |
|---|---|---|
| JDK | 21 | 编译与运行 |
| Maven | 3.6+ | 本机若配置了不可达的私服镜像，用临时 settings：`mvn -s <empty-settings.xml> -gs <empty-settings.xml> ...` |
| MySQL | 8.0 | 先建库：`CREATE DATABASE venus DEFAULT CHARACTER SET utf8mb4`；表由 `schema.sql` 自动创建 |
| Node.js | ^22.22.3 或 >=24.8.0 | 前端构建（在 Venus-ui 里）；UI 自动化运行时 |
| Yarn | 1.22.x（Classic） | 前端包管理，见 Venus-ui |

## 3. 构建与运行（后端）

```bash
./mvnw -DskipTests package          # 只打后端；jar 内不含前端
./mvnw test                         # 单元测试

java -jar venus-app/target/venus.jar \
  --spring.datasource.url='jdbc:mysql://127.0.0.1:3306/venus?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai' \
  --spring.datasource.username=root \
  --spring.datasource.password='***'
```

可用环境变量：`DB_URL`、`DB_USER`、`DB_PASSWORD`、`JWT_SECRET`、`ADMIN_USERNAME`、`ADMIN_PASSWORD`、`CORS_ALLOWED_ORIGINS`、`VENUS_LLM_*`。
首次启动创建系统管理员（默认 `admin` / `admin123`；prod profile 下必须显式配置 `JWT_SECRET` 与 `ADMIN_PASSWORD`，否则拒绝启动）。

后端只提供 `/api/**` 与 `/actuator/health`，**不托管页面**。

## 4. 与前端联调

前端独立启动，默认来源为 `http://localhost:5173`（开发）与 `http://127.0.0.1:4173`（预览），
后端通过 `venus.cors.allowed-origins` 放行（默认已包含这四个地址）：

```bash
# 前端开发（另开一个终端）
cd ../Venus-ui && yarn install && yarn dev

# 前端构建产物 + preview（验证独立部署）
cd ../Venus-ui && yarn build && yarn preview
```

前后端分域名部署时：前端构建前设置 `VITE_API_BASE_URL=http://<后端地址>:8080/api`，
后端用 `CORS_ALLOWED_ORIGINS=http://<前端地址>` 启动。同源部署时由静态服务器把 `/api` 反向代理到后端即可，不必配置 CORS。

## 5. UI 自动化运行时

首次使用 UI 自动化前，在后端工作目录下安装 e2e 运行时（版本与设计一致）：

```bash
mkdir -p data/e2e/runtime && cd data/e2e/runtime
npm init -y
npm install --save-exact e2e@0.25.0 @e2e-dev/web@0.17.0
node node_modules/@e2e-dev/web/dist/bin.js install chromium
```

`GET /api/ui/runtime-status` 会给出 Node / e2e / 浏览器内核 / 模型的检查结果；未就绪时 UI 调试与执行返回 7002。

## 6. 与设计文档的偏差（实现时确定）

| 项 | 设计 | 实现 | 原因 |
|---|---|---|---|
| 认证与权限模块 | 认证在 `venus-system`、JWT/安全配置在 `venus-common`、项目权限在 `venus-system.access` | 独立模块 **`venus-auth`**：登录、JWT、过滤链、`LoginUser`/`CurrentUser`、`ProjectAccessService`、初始管理员、生产校验 | 用户要求登录与权限全部放 auth；auth 只依赖 common，数据经 `io.venus.auth.spi` 两个端口由 system 实现，system 反向依赖 auth，避免循环依赖 |
| 组织层级 | 组织 → 组织成员（ORG_ADMIN/ORG_MEMBER）→ 项目 | 按用户要求删除 `t_sys_org_member`、`t_sys_organization` 两张表及 `t_sys_project.org_id`；项目为顶层资源 | 用户要求删除表；组织角色随之取消 |
| 项目与成员 | 项目成员 + 项目管理员/项目成员角色 | 删除 `t_sys_project_member` 表及成员实体/Mapper/DTO/接口、前端成员页签与权限探测；用户仅用于登录，所有登录用户可访问并管理全部项目（用户管理仍仅系统管理员） | 用户要求项目与成员解耦、用户只用于登录 |
| 环境归属 | 环境属于项目（`GET/POST /api/projects/{pid}/environments`） | 环境与项目解耦为全局资源：`GET/POST /api/environments`，删除 `t_sys_environment.project_id`；前端环境菜单路由 `/environments` 不随项目切换 | 用户要求环境不需要和项目关联 |
| `/api/auth/me` 的返回类型 | `UserDTO`（system） | `AuthAccount`（auth，字段与 UserDTO 一致，`passwordHash` 标 `@JsonIgnore`） | auth 不能依赖 system；前端 JSON 形状不变 |
| 模块内分包 | 按业务域分包（如 `ui.cases` 混放 Controller/Service/Mapper/实体/DTO） | 5 个业务模块统一 `controller` / `service` / `mapper` / `entity/po` / `dto` 五层，其余职责按需建包；实体表对象类名以 `PO` 结尾，字段用 `@TableField` 显式映射列名并带注释 | 用户要求；实体类名以 `PO` 结尾，字段使用 `@TableField` 显式映射列名并带中文注释 |
| PO 依赖 DTO | 严格分层中 po 不应依赖 dto | `ApiDefinitionPO`→`AssertionDef`/`ExtractorDef`、`ExecReportStepPO`→`AssertionResult` 的 JSON 字段直接引用 dto 类型 | 这些值对象是持久化的 JSON 形状，复制一套模型反而更难维护 |
| `KeyValue` 位置 | `io.venus.api.model` | `io.venus.common.model` | `venus-system`（环境）也需要它，而 system 不能依赖 api |
| UI 用例包名 | `io.venus.ui.case` | 分层后为 `io.venus.ui.entity.po`、`io.venus.ui.dto` 等 | `case` 是 Java 关键字，不能作包名 |
| 前端位置 | `venus-app/web` | 独立工程 `../Venus-ui` | 用户要求前后端拆分；各自构建、各自启动 |
| 前端打包 | dist 打进 jar 的 `static/` | 不打包，静态文件独立托管 | 用户要求“不需要一起打包，前后端各自启动” |
| SPA 回退 | 后端 `SpaFallbackController` | 由前端托管服务器负责（Vite preview / Nginx） | 后端只提供 API |
| CORS | 仅 `dev` profile、固定 5173 | 所有 profile、`venus.cors.allowed-origins` 可配 | 前后端不同源部署 |
| 前端包管理器 | pnpm 8.4.0（V1.3） | **yarn 1.22.x（V1.4）** | 用户要求；锁文件为 `yarn.lock`，类型检查脚本名 `typecheck` |
| Mapper | 设计提到 MyBatis XML | MyBatis-Plus `LambdaQueryWrapper`，分页用 `PaginationInnerInterceptor`，无 XML | 减少文件；`FOR UPDATE SKIP LOCKED` 与批处理 `LIMIT` 仍用 `last(...)` |
| 时间 | 未规定取时间的时区 | 统一 `TimeUtils.now()`（时区取 `spring.jackson.time-zone`） | 避免容器 JVM 默认时区与接口输出时区不一致 |
| UI 变量 | 环境变量 + 用例变量 + `$` 内置变量 | 额外注入内置变量 `baseUrl`（本次实际访问地址，经转发时为转发地址） | 设计 8.10.1 要求 NAVIGATE 可用 `{{baseUrl}}` |
| e2e `app.environment` | 设计示例未写 | 不写该键 | e2e 只接受 `test/staging/production`，与平台“环境名”不是一回事 |
| 报告步骤页长 | `pageSize ≤ 100` | 报告步骤接口上限 200 | 报告页一次取 200 条 |

## 7. 测试

```bash
./mvnw test                     # 单元测试；集成测试在无 Docker 时自动跳过
```

已通过：`venus-common` 7 个、`venus-auth` 7 个、`venus-ui` 62 个、`venus-execution` 54 个单元测试；`venus-app` 的 Testcontainers 集成测试需要 Docker（本机无 Docker，跳过 2 个）。

联调记录（2026-12-13）：接口冒烟、执行任务 3/3 成功、UI 用例失败截图与截图接口、以及“4173 前端登录 → 8080 接口”的浏览器端验证均通过。

## 8. 已知限制

- 单实例、单任务串行、UI 执行全局单飞；不做分布式与断点续跑。
- 禁用用户后已签发 Token 仍有效至过期（无状态 Token 的固有特性）。
- 非回环的纯 HTTP 被测地址必须经回环转发；页面内写死的绝对地址、WebSocket、依赖 `Origin/Referer` 的接口不支持。
- AI 步骤需要模型配置（`venus.ui.agent.enabled=true` 且 `VENUS_LLM_*` 就绪），本机未接入模型。
- 前后端不同源，生产环境务必用 `CORS_ALLOWED_ORIGINS` 收紧来源，并给前端加 HTTPS。
