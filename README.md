# Phoebe 重建版

> **声明**：本项目是根据公开资料和已知项目线索，重建的“百度知识营销 CPC 业务端”形态的可运行系统，用来近似某内部项目 Phoebe 的业务形态。
> **它不是百度原始源码**，也不包含原项目的接口、数据库结构或代码。所有推断都标注了证据等级，集中记录在 [docs/03-差异与不确定性清单.md](docs/03-差异与不确定性清单.md)。

## 业务闭环

```
广告主建计划（预算/地域/移动出价比例）
  ├─ 建中间页（PC + 无线，分模块编辑 → 全部保存 / 保存并提交）──┐
  └─ 建单元（出价/订阅词）→ 建问答（优质问答/推荐问题/手动/Excel）─┤
                                                               ▼
                               审核台：机器预审（违禁词）+ 人工审核
                                                               ▼
              审核通过的问答 + 审核通过并启用的中间页 → 具备投放资格
                                                               ▼
  投放模拟器：检索 → CPT 包词优先占第一个广告位 → 触发词匹配 → GSP 二价竞拍（CPC 顺延） → 与自然结果混排（第 4 位）
              → 点击问答入口 CPC 扣费 → 进入中间页（内部点击不计费）
                                                               ▼
                              数据报告 / 历史操作记录 / 出价助手
```

## 快速开始

需要 JDK 17+、Maven 3.9+；只有修改前端时才需要 Node 18+。技术栈对齐原项目升级后的版本：Java 17、Spring Boot 3.2、Spring Cloud 2023.0、Undertow，持久层为 Spring Data JPA / Hibernate 6（见 docs/03 B 节）。

```powershell
mvn -q install -DskipTests
```

```powershell
java -jar phoebe-web/target/phoebe.jar
```

打开 http://localhost:8080 。默认使用 H2 内存库，每次启动都会重新灌入演示数据。改用 MySQL 和前端开发模式的方法见 [docs/启动指南.md](docs/启动指南.md)。

| 角色 | 用户名 / 密码 | 说明 |
|---|---|---|
| 广告主 | `demo` / `demo123` | 青禾美妆（演示），数据最全 |
| 广告主 | `demo2` / `demo123` | 悦颜护肤（演示），与 demo 在“眼霜”问题上竞价 |
| 广告主 | `demo3` / `demo123` | 小树母婴（演示），宝宝知道渠道 |
| 审核员 | `auditor` / `auditor123` | 审核台 |
| 运营管理员 | `admin` / `admin123` | 开户、充值、代登录、切换自动审核 |

Swagger：http://localhost:8080/swagger-ui.html

## 项目结构

```
phoebe-rebuild/
├── phoebe-common/      Result、异常、@Evidence 证据等级注解、文本规则（汉字计2字符、连续标点）
├── phoebe-domain/      JPA 实体与 Spring Data 仓储、业务服务（账户/计划/单元/问答/创意/中间页/审核/报表/资源）、PhoebeRules 规则配置
├── phoebe-simulator/   模拟投放：问答知识库推荐、触发词匹配、GSP 竞价、CPC 计费、出价助手、智能引导
├── phoebe-web/         Spring Boot 启动模块：REST 控制器、JWT 安全、SQL 脚本、测试；static/ 为前端构建产物
├── phoebe-ui/          Vue 3 + Element Plus 管理后台源码
├── scripts/perf/       索引优化压测：造数、EXPLAIN 对比、接口耗时
├── scripts/ops/        运营脚本（Python）：收入分析、短词售出查询
├── deploy/             nginx 配置、K8s 清单（EKS）、R730 演示部署
├── Dockerfile / docker-compose.yml
└── docs/               设计与交付文档
```

## 文档

| 文档 | 内容 |
|---|---|
| [01-业务分析](docs/01-业务分析.md) | 参考资料摘录、业务规则（带证据等级）、模块关系、实体字段候选 |
| [02-技术设计](docs/02-技术设计.md) | 技术栈、Maven 结构、状态机、权限、API 设计 |
| [03-差异与不确定性清单](docs/03-差异与不确定性清单.md) | 《与原始 Phoebe 项目的差异及不确定性清单》 |
| [04-架构说明](docs/04-架构说明.md) | 分层、替换点、关键实现 |
| [05-业务流程说明](docs/05-业务流程说明.md) | 各业务流程与状态流转 |
| [06-数据库设计与ER图](docs/06-数据库设计与ER图.md) | ER 图、表说明 |
| [07-API接口文档](docs/07-API接口文档.md) | 全部 REST 接口 |
| [08-SQL索引优化案例](docs/08-SQL索引优化案例.md) | 1095 万行日报上的慢查询复现、EXPLAIN 前后对比、接口耗时 |
| [09-Redis使用说明](docs/09-Redis使用说明.md) | 分布式锁（事务级持有）、名单缓存与延迟双删 |
| [10-JDK8升级17记录](docs/10-JDK8升级17记录.md) | JDK 8 → 17、Spring Boot 2 → 3 升级清单与本项目落点 |
| [11-容器化与K8s部署](docs/11-容器化与K8s部署.md) | Dockerfile、docker compose、K8s（EKS）、CI |
| [12-线程池与并发](docs/12-线程池与并发.md) | 有界线程池、拒绝策略、上下文传递、报表并行查询、超时与重试风暴 |
| [13-运营脚本](docs/13-运营脚本.md) | Python：收入分析、一键查询短词售出 |
| [14-面试讲解提纲](docs/14-面试讲解提纲.md) | 按简历逐条的讲解要点、追问准备、数字速查 |
| [启动指南](docs/启动指南.md) | 本地启动、MySQL、Redis / Docker、前端开发、测试账号与数据 |

## 测试

```powershell
mvn test
```

共 89 个测试。2026-12-05 新增：线程池（有界队列与拒绝策略、登录用户跨线程传递且不串号、CallerRuns 时恢复调用方上下文、告警队列满丢最旧、报表并行与串行结果一致）、分布式锁（持有到事务提交、等待超时、事务内可重入、token 校验与过期；本机有 Redis 时连真实 Redis 测试）、名单缓存回滚后不留脏值、CPT 词冲突检查持有词锁。2026-12-01 新增：CPT 词空格规范化与 GBK 非法字符校验、复制 / 转移问答（已复制过跳过、部分成功、CPT 转移不与来源冲突）、质量分更新加锁与重试、CPM 计费（白名单、固定移动出价比例、与 CPC 按 eCPM 混排、按千次展现累计扣费）、计划数量按类型限制与内部账户豁免、CPT 限时优惠、接口来源检查。2026-11-30 新增：CPT 售卖流程（询价单→订单→CPT 计划绑定订单、问题锁定订单时段、问题数上限、改标题重新锁定、删除释放、补量、下线退款与询价单退款、订单状态刷新）。2026-11-29 新增：宝宝知道发布（审核通过回填 qid、删除同步、失败不影响审核）、埋点事件（繁转简、CPT 锁定时段）、审核结果回写（TASK 模式、取最新结果、人审理由优先、机审理由、巡审只在 PATROL 处理）、计划类型（CPM 最低出价、类型不可改、CPM/CPT 不参与 CPC 竞价）、计划前链（处理器、事件发布、兜底任务）。此前新增：问答过滤链（繁转简、感叹号、相邻标点、HTML、移动出价、批量数量/重复）、CPT 华表校验（账户/关键词黑名单、短词白名单、品专华表冲突、部分冲突忽略后拆单）、可售卖词查询、定时任务（华表冲突巡检发邮件、质量分兜底、失败告警）。原有：CPT 包词（询价、预付、独占、退款、优先级与 CPC 顺延、点击不扣费）、文本规则、问答校验/审核/Excel 上限、中间页全生命周期（数量上限、版本切换、单启用）、GSP 计费、移动出价比例、预算耗尽、中间页缺失、投放时段与 IP 排除、报表流量类型与分地域、预算达限记录、接口权限与代登录。

## 定时任务

同一个 jar 以 task 模式运行一个任务后退出（对齐原项目的 crontab 部署方式），详见 [docs/启动指南.md](docs/启动指南.md#定时任务task-模式)：

```powershell
java -jar phoebe-web/target/phoebe.jar --spring.profiles.active=mysql,task task checkHuabiaoBlacklistForCptOrdersTask
```

| 任务 | 作用 |
|---|---|
| `checkHuabiaoBlacklistForCptOrdersTask` | CPT 包词华表投放冲突巡检：账户黑名单 / 关键词黑名单 / 品专华表冲突，结果发邮件 |
| `updateQaQualityTask` | 兜底补算问答质量分 |
| `auditNotifyTask` | 审核结果回写（`writeback-mode=TASK` 时使用）；参数 `PATROL` 只处理巡审结果 |
| `refreshPlanFrontChainTask` | 兜底刷新计划前链状态，参数可选：计划 id |
