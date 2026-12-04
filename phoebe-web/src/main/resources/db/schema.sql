-- =====================================================================
-- Phoebe 重建版 建表脚本（MySQL 8 / H2 MODE=MySQL 通用）
-- 声明：表名、字段名、枚举值均为新建实现 [U]，不代表百度原始 Phoebe 数据库结构。
-- 业务字段来源见 docs/01-业务分析.md §4。
-- 可重复执行（CREATE TABLE IF NOT EXISTS）。
-- =====================================================================

-- 广告账户。层级 [P:A]；字段 [I]（企业名/官网/商桥默认值规则见资料 E）
CREATE TABLE IF NOT EXISTS pb_account (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    name          VARCHAR(64)    NOT NULL COMMENT '账户名',
    company_name  VARCHAR(128)   NOT NULL COMMENT '企业名称（中间页默认值）',
    website       VARCHAR(256)   COMMENT '企业官网（中间页网址默认值、主域一致性校验）',
    consult_url   VARCHAR(256)   COMMENT '在线咨询链接（原产品默认填商桥链接）',
    industry      VARCHAR(64)    NOT NULL COMMENT '行业',
    balance       DECIMAL(14, 2) NOT NULL DEFAULT 0 COMMENT '账户余额（模拟）',
    status        VARCHAR(16)    NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED',
    created_at    DATETIME,
    updated_at    DATETIME,
    version       INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator       VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater       VARCHAR(64)  COMMENT '最后修改人'
);

-- 操作用户
CREATE TABLE IF NOT EXISTS pb_user (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id     BIGINT COMMENT '所属广告账户；内部用户为空',
    username       VARCHAR(64)  NOT NULL,
    password_hash  VARCHAR(128) NOT NULL,
    display_name   VARCHAR(64),
    role           VARCHAR(16)  NOT NULL COMMENT 'ADVERTISER/AUDITOR/ADMIN',
    status         VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at     DATETIME,
    updated_at     DATETIME,
    version        INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator        VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater        VARCHAR(64)  COMMENT '最后修改人',
    UNIQUE KEY uk_user_username (username)
);

-- 推广计划。字段 [P:A]：名称、预算(可不限)、移动出价比例、推广地域、移动推广电话
CREATE TABLE IF NOT EXISTS pb_plan (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id        BIGINT        NOT NULL,
    name              VARCHAR(64)   NOT NULL,
    budget            DECIMAL(12, 2) COMMENT '日预算，NULL=不限 [预算周期 I]',
    mobile_bid_ratio  DECIMAL(5, 2) NOT NULL DEFAULT 1.00 COMMENT '移动出价比例',
    regions           VARCHAR(512)  COMMENT '推广地域，逗号分隔省份；空=全部',
    mobile_phone      VARCHAR(32)   COMMENT '移动推广电话（非必填）',
    schedule          VARCHAR(168)  COMMENT '投放时段 [P:A截图]：7x24 位 0/1 串，下标=(周几-1)*24+小时；NULL=不限时间',
    excluded_ips      TEXT          COMMENT 'IP排除 [P:A截图]：逗号分隔，支持精确IP与 x.x.x.* 段；NULL=不限IP',
    status            VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/PAUSED',
    deleted           TINYINT       NOT NULL DEFAULT 0,
    created_at        DATETIME,
    updated_at        DATETIME,
    version           INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator           VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater           VARCHAR(64)  COMMENT '最后修改人',
    plan_type          VARCHAR(8)   NOT NULL DEFAULT 'CPC' COMMENT '计划类型 CPC/CPM/CPT，创建后不可改',
    front_status       VARCHAR(16)  COMMENT '前链状态 VALID/INVALID（物料链路是否完整）',
    front_reasons      VARCHAR(512) COMMENT '前链不可投放原因',
    front_refresh_time DATETIME     COMMENT '前链最近刷新时间',
    cpt_ask_order_id   BIGINT       COMMENT 'CPT 计划绑定的询价单',
    cpt_order_id       BIGINT       COMMENT 'CPT 计划绑定的订单',
    online_date        DATE         COMMENT 'CPT 计划上线日期（订单投放开始）',
    offline_date       DATE         COMMENT 'CPT 计划下线日期（订单投放结束）',
    KEY idx_plan_account (account_id)
);

-- 推广单元。字段 [P:A]：名称、出价、订阅词
CREATE TABLE IF NOT EXISTS pb_unit (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id  BIGINT       NOT NULL,
    plan_id     BIGINT       NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    bid         DECIMAL(8, 2) NOT NULL COMMENT '单元出价（问答默认出价）',
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    deleted     TINYINT      NOT NULL DEFAULT 0,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_unit_plan (plan_id)
);

-- 订阅词 [P:A,B]：持续性推荐高 PV 问题
CREATE TABLE IF NOT EXISTS pb_subscribe_word (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id  BIGINT      NOT NULL,
    unit_id     BIGINT      NOT NULL,
    word        VARCHAR(64) NOT NULL,
    created_at  DATETIME,
    KEY idx_sw_unit (unit_id)
);

-- 问答。问题是竞价对象，完整问答对参与展现 [P:A]
CREATE TABLE IF NOT EXISTS pb_question_answer (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id     BIGINT       NOT NULL,
    plan_id        BIGINT       NOT NULL,
    unit_id        BIGINT       NOT NULL,
    question       VARCHAR(200) NOT NULL COMMENT '问题标题 10~98 字符 [P:A]',
    answer         TEXT         NOT NULL COMMENT '答案（富文本）160~19998 字符 [P:A]',
    bid            DECIMAL(8, 2) COMMENT '问答出价，NULL=使用单元出价 [I]',
    source         VARCHAR(16)  NOT NULL DEFAULT 'MANUAL' COMMENT 'MANUAL/RECOMMEND/QUALITY/EXCEL/WIZARD',
    audit_status   VARCHAR(16)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED',
    status         VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE' COMMENT '投放开关 ACTIVE/PAUSED',
    reject_reason  VARCHAR(512),
    audit_version  INT          NOT NULL DEFAULT 1 COMMENT '每次内容变更 +1，用于审核快照对应',
    attach_info    VARCHAR(1024) COMMENT '附加信息 JSON（质量分等），对齐原项目 attach_info',
    qid            BIGINT       COMMENT '知识媒体（宝宝知道）问题 id，审核通过发布后回填',
    encrypt_qid    VARCHAR(64)  COMMENT '对外加密问题 id',
    deleted        TINYINT      NOT NULL DEFAULT 0,
    created_at     DATETIME,
    updated_at     DATETIME,
    version        INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator        VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater        VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_qa_unit (unit_id),
    KEY idx_qa_account (account_id)
);

-- 高级创意：企业产品图片 + 产品描述，适用于华表位 [P:A]；与 Phoebe“创意模块”对应关系 [I]
CREATE TABLE IF NOT EXISTS pb_creative (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id     BIGINT       NOT NULL,
    plan_id        BIGINT       NOT NULL,
    unit_id        BIGINT       NOT NULL,
    title          VARCHAR(64)  NOT NULL,
    description    VARCHAR(512) NOT NULL,
    image_urls     TEXT         COMMENT 'JSON 数组',
    target_url     VARCHAR(256),
    audit_status   VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    status         VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    reject_reason  VARCHAR(512),
    audit_version  INT          NOT NULL DEFAULT 1,
    deleted        TINYINT      NOT NULL DEFAULT 0,
    created_at     DATETIME,
    updated_at     DATETIME,
    version        INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator        VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater        VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_creative_unit (unit_id)
);

-- 创意与问答的多对多关联（关系形式 [U]，设计为可调整）
CREATE TABLE IF NOT EXISTS pb_creative_qa_rel (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    creative_id  BIGINT NOT NULL,
    qa_id        BIGINT NOT NULL,
    UNIQUE KEY uk_creative_qa (creative_id, qa_id)
);

-- 中间页。每计划≤2套、同时启用1套 [P:A,B]
CREATE TABLE IF NOT EXISTS pb_middle_page (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id         BIGINT      NOT NULL,
    plan_id            BIGINT      NOT NULL,
    name               VARCHAR(64) NOT NULL,
    enabled            TINYINT     NOT NULL DEFAULT 0,
    online_version_id  BIGINT      COMMENT '线上（最近一次审核通过）版本',
    latest_version_id  BIGINT      COMMENT '最新编辑版本',
    deleted            TINYINT     NOT NULL DEFAULT 0,
    created_at         DATETIME,
    updated_at         DATETIME,
    version            INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator            VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater            VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_mp_plan (plan_id)
);

-- 中间页版本：修改已启用中间页时，新版审核通过前展示旧版 [P:A]
CREATE TABLE IF NOT EXISTS pb_middle_page_version (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    page_id         BIGINT      NOT NULL,
    version_no      INT         NOT NULL,
    pc_style        VARCHAR(16) NOT NULL DEFAULT 'IMAGE_TEXT' COMMENT 'IMAGE_TEXT 图文 / TEXT_LINK 文字链 [P:E]',
    pc_content      TEXT        COMMENT 'PC 中间页模块 JSON（存储形式 [U]）',
    mobile_content  TEXT        COMMENT '无线中间页模块 JSON',
    audit_status    VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING/APPROVED/REJECTED',
    reject_reason   VARCHAR(512),
    submitted_at    DATETIME,
    audited_at      DATETIME,
    created_at      DATETIME,
    updated_at      DATETIME,
    version         INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator         VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater         VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_mpv_page (page_id)
);

-- 企业知识 [P:A]：可插入答案末尾
CREATE TABLE IF NOT EXISTS pb_enterprise_knowledge (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id  BIGINT       NOT NULL,
    title       VARCHAR(128) NOT NULL,
    content     TEXT         NOT NULL,
    deleted     TINYINT      NOT NULL DEFAULT 0,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人'
);

-- 图片管理 [P:A]：系统推荐 + 本地上传，4 种尺寸裁剪（尺寸值 [U]）
CREATE TABLE IF NOT EXISTS pb_image_asset (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id  BIGINT       NOT NULL,
    name        VARCHAR(128),
    url         VARCHAR(512) NOT NULL,
    width       INT,
    height      INT,
    source      VARCHAR(16)  NOT NULL DEFAULT 'UPLOAD' COMMENT 'UPLOAD/RECOMMEND',
    crop_ratio  VARCHAR(16)  COMMENT '1:1 / 4:3 / 16:9 / 3:1（示例）',
    deleted     TINYINT      NOT NULL DEFAULT 0,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人'
);

-- 审核任务（快照式审核）。审核存在 [P:B]，表结构 [U]
CREATE TABLE IF NOT EXISTS pb_audit_task (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id        BIGINT      NOT NULL,
    target_type       VARCHAR(16) NOT NULL COMMENT 'QA/MIDDLE_PAGE/CREATIVE',
    target_id         BIGINT      NOT NULL COMMENT 'QA/创意 id；中间页为版本 id',
    target_version    INT         NOT NULL DEFAULT 1,
    title             VARCHAR(256),
    snapshot          TEXT        COMMENT '提交时内容快照 JSON',
    status            VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/CANCELED',
    reason            VARCHAR(512),
    pre_check_result  VARCHAR(512) COMMENT '机器预审提示',
    auditor_id        BIGINT,
    created_at        DATETIME,
    updated_at        DATETIME,
    version           INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator           VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater           VARCHAR(64)  COMMENT '最后修改人',
    audited_at        DATETIME,
    audit_mode        VARCHAR(16) NOT NULL DEFAULT 'INCREMENT' COMMENT '审核渠道 INCREMENT 增量 / PATROL 巡审',
    KEY idx_audit_status (status)
);

-- 问答知识库（模拟）：从知识类媒体提取优质问答供推荐 [P:E]；数据为虚构
CREATE TABLE IF NOT EXISTS pb_question_library (
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    question  VARCHAR(200) NOT NULL,
    answer    TEXT,
    keywords  VARCHAR(256) COMMENT '逗号分隔',
    pv        INT          NOT NULL DEFAULT 0 COMMENT '模拟月检索量',
    quality   TINYINT      NOT NULL DEFAULT 0 COMMENT '1=优质问答',
    channel   VARCHAR(16)  NOT NULL DEFAULT 'ZHIDAO' COMMENT 'ZHIDAO/BAOBAO'
);

-- 模拟展现日志
CREATE TABLE IF NOT EXISTS pb_impression_log (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id      VARCHAR(40)  NOT NULL,
    query           VARCHAR(200) NOT NULL,
    channel         VARCHAR(16)  NOT NULL COMMENT 'SEARCH/ZHIDAO/BAOBAO',
    page_type       VARCHAR(16)  NOT NULL COMMENT 'SEARCH_LIST/QUESTION_PAGE',
    device          VARCHAR(16)  NOT NULL COMMENT 'PC/MOBILE',
    region          VARCHAR(32),
    account_id      BIGINT       NOT NULL,
    plan_id         BIGINT       NOT NULL,
    unit_id         BIGINT       NOT NULL,
    qa_id           BIGINT       NOT NULL,
    middle_page_id  BIGINT       NOT NULL,
    rank_pos        INT          NOT NULL COMMENT '混排位置',
    effective_bid   DECIMAL(8, 2) NOT NULL,
    charge_price    DECIMAL(8, 2) NOT NULL COMMENT '若被点击时的计费价（二价）',
    quality_score   DECIMAL(6, 3) NOT NULL,
    match_type      VARCHAR(16)  NOT NULL COMMENT 'EXACT/PHRASE/SUBSCRIBE/SIMILAR/CPT',
    billing_type    VARCHAR(8)   NOT NULL DEFAULT 'CPC' COMMENT 'CPC 竞价 / CPM 千次展现 / CPT 包词',
    cpt_order_id    BIGINT       COMMENT 'CPT 展现对应的订单',
    clicked         TINYINT      NOT NULL DEFAULT 0,
    created_at      DATETIME,
    KEY idx_imp_request (request_id)
);

-- 模拟点击日志。QA_ENTRY 计费；MIDDLE_PAGE_INNER 不计费 [P:B,C]
CREATE TABLE IF NOT EXISTS pb_click_log (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    impression_id   BIGINT      NOT NULL,
    account_id      BIGINT      NOT NULL,
    plan_id         BIGINT      NOT NULL,
    unit_id         BIGINT      NOT NULL,
    qa_id           BIGINT      NOT NULL,
    middle_page_id  BIGINT,
    device          VARCHAR(16) NOT NULL,
    channel         VARCHAR(16) NOT NULL,
    click_type      VARCHAR(24) NOT NULL COMMENT 'QA_ENTRY/MIDDLE_PAGE_INNER',
    target          VARCHAR(64) COMMENT '中间页内点击目标：banner/product/consult/qrcode...',
    charge_price    DECIMAL(8, 2) NOT NULL DEFAULT 0,
    created_at      DATETIME,
    KEY idx_click_imp (impression_id)
);

-- 问答维度日报（可聚合到单元/计划/账户）。报表指标 [P:B]
CREATE TABLE IF NOT EXISTS pb_daily_stat (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    stat_date    DATE           NOT NULL,
    account_id   BIGINT         NOT NULL,
    plan_id      BIGINT         NOT NULL,
    unit_id      BIGINT         NOT NULL,
    qa_id        BIGINT         NOT NULL,
    device       VARCHAR(16)    NOT NULL,
    channel      VARCHAR(16)    NOT NULL DEFAULT 'ZHIDAO' COMMENT '流量渠道 SEARCH/ZHIDAO/BAOBAO/BAOBAO_APP',
    region       VARCHAR(32)    NOT NULL DEFAULT '未知' COMMENT '网民地域（省）',
    impressions  BIGINT         NOT NULL DEFAULT 0,
    clicks       BIGINT         NOT NULL DEFAULT 0,
    cost         DECIMAL(14, 2) NOT NULL DEFAULT 0,
    UNIQUE KEY uk_stat (stat_date, qa_id, device, channel, region),
    -- 报表：WHERE account_id = ? AND stat_date BETWEEN ... GROUP BY 维度
    KEY idx_stat_account (account_id, stat_date),
    -- 竞价时质量度取问答历史：WHERE qa_id = ?（没有它会全表扫描，见 docs/08）
    KEY idx_stat_qa (qa_id),
    -- 预算检查取计划当日消费：WHERE plan_id = ? AND stat_date = ?
    KEY idx_stat_plan (plan_id, stat_date)
);

-- 中间页日报（不区分模块）[P:B]
CREATE TABLE IF NOT EXISTS pb_mp_daily_stat (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    stat_date       DATE        NOT NULL,
    account_id      BIGINT      NOT NULL,
    plan_id         BIGINT      NOT NULL,
    middle_page_id  BIGINT      NOT NULL,
    device          VARCHAR(16) NOT NULL,
    channel         VARCHAR(16) NOT NULL DEFAULT 'ZHIDAO',
    region          VARCHAR(32) NOT NULL DEFAULT '未知',
    views           BIGINT      NOT NULL DEFAULT 0 COMMENT '中间页展现',
    clicks          BIGINT      NOT NULL DEFAULT 0 COMMENT '中间页内点击（不计费）',
    UNIQUE KEY uk_mp_stat (stat_date, middle_page_id, device, channel, region)
);

-- 历史操作记录 [P:A]
CREATE TABLE IF NOT EXISTS pb_operation_log (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id   BIGINT,
    user_id      BIGINT,
    username     VARCHAR(64),
    target_type  VARCHAR(24) NOT NULL,
    target_id    BIGINT,
    action       VARCHAR(32) NOT NULL,
    detail       TEXT,
    created_at   DATETIME,
    KEY idx_oplog_account (account_id, created_at)
);

-- 预算达限记录 [P:A截图：历史操作记录中的“预算达限记录”tab]。每个计划每天最多一条
CREATE TABLE IF NOT EXISTS pb_budget_limit_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id  BIGINT         NOT NULL,
    plan_id     BIGINT         NOT NULL,
    plan_name   VARCHAR(64),
    budget      DECIMAL(12, 2) NOT NULL,
    cost        DECIMAL(14, 2) NOT NULL COMMENT '达限时当日消费',
    limit_date  DATE           NOT NULL,
    created_at  DATETIME,
    UNIQUE KEY uk_budget_limit (plan_id, limit_date)
);

-- CPT 包词订单 [C]：同一个词 CPT 展示优先级高于 CPC；按天包词、预付、同词同日独占、CPT 点击不扣费
CREATE TABLE IF NOT EXISTS pb_cpt_order (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id     BIGINT         NOT NULL,
    plan_id        BIGINT         NOT NULL,
    unit_id        BIGINT         NOT NULL,
    qa_id          BIGINT         NOT NULL COMMENT '包词期间展示的问答',
    keyword        VARCHAR(128)   NOT NULL COMMENT '包断的词（展示用原文；询价单售卖流程为问题标题）',
    keyword_norm   VARCHAR(128)   NOT NULL COMMENT '归一化后的词，用于独占冲突检查与匹配',
    start_date     DATE           NOT NULL,
    end_date       DATE           NOT NULL,
    daily_price    DECIMAL(10, 2) NOT NULL COMMENT '日单价（定价规则 [U]）',
    total_price    DECIMAL(12, 2) NOT NULL COMMENT '下单时一次性扣款',
    refund_amount  DECIMAL(12, 2) NOT NULL DEFAULT 0,
    status         VARCHAR(16)    NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/CANCELED；待开始/投放中/已结束由日期推导',
    canceled_at    DATETIME,
    sales_order_id BIGINT         COMMENT '所属 CPT 订单（询价单售卖流程的排期）',
    supplement     TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '是否补量排期',
    created_at     DATETIME,
    updated_at     DATETIME,
    version        INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator        VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater        VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_cpt_keyword (keyword_norm, start_date, end_date),
    KEY idx_cpt_account (account_id),
    KEY idx_cpt_sales_order (sales_order_id)
);

-- =====================================================================
-- 2026-11-28：对齐原项目 CPT 华表校验、名单、告警、定时任务
-- =====================================================================

-- 决策词（华表关键词黑名单）：HUABIAO 精确匹配 / HUABIAO_LIKE 包含匹配
CREATE TABLE IF NOT EXISTS pb_decision_word (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    word        VARCHAR(64)  NOT NULL,
    type        VARCHAR(32)  NOT NULL COMMENT 'HUABIAO/HUABIAO_LIKE',
    remark      VARCHAR(255),
    deleted     TINYINT      NOT NULL DEFAULT 0,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_dw_type (type)
);

-- 名单（与原项目一致，黑名单也放在名单表里按 type 区分）
CREATE TABLE IF NOT EXISTS pb_white_list (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    type        VARCHAR(48)  NOT NULL COMMENT 'HUABIAO_USER_ID_BLACKLIST/CPT_SHORT_KEYWORD_WHITE/CPT_NOTIFY_ACCOUNT_IDS',
    item_value  VARCHAR(128) NOT NULL COMMENT '账户 id 或词',
    remark      VARCHAR(255),
    deleted     TINYINT      NOT NULL DEFAULT 0,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_wl_type_value (type, item_value)
);

-- 华表位已售排期（模拟外部资源系统中品专在华表的买词）
CREATE TABLE IF NOT EXISTS pb_huabiao_occupation (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    word        VARCHAR(64)  NOT NULL COMMENT '小写',
    start_date  DATE         NOT NULL,
    end_date    DATE         NOT NULL,
    source      VARCHAR(32)  NOT NULL DEFAULT '品专',
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_hb_word (word, start_date, end_date)
);

-- 告警记录（对应原项目的告警通知；重建版落库 + 日志，可选 webhook）
CREATE TABLE IF NOT EXISTS pb_alert (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    alert_type  VARCHAR(32)  NOT NULL COMMENT 'DEFAULT/CPT_ORDER/TASK/WEB',
    alert_level VARCHAR(16)  NOT NULL COMMENT 'NORMAL/SERIOUS',
    content     VARCHAR(2000) NOT NULL,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_alert_time (created_at)
);

-- 邮件发件箱（定时任务发出的通知邮件；重建版不连 SMTP，只记录）
CREATE TABLE IF NOT EXISTS pb_mail_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    mail_from   VARCHAR(128) NOT NULL,
    mail_to     VARCHAR(1024) NOT NULL,
    title       VARCHAR(255) NOT NULL,
    content     TEXT         NOT NULL,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人'
);

-- 定时任务执行记录
CREATE TABLE IF NOT EXISTS pb_task_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_name   VARCHAR(64)  NOT NULL,
    args        VARCHAR(1024),
    status      VARCHAR(16)  NOT NULL COMMENT 'RUNNING/SUCCESS/FAIL',
    message     VARCHAR(2000),
    started_at  DATETIME,
    finished_at DATETIME,
    created_at  DATETIME,
    updated_at  DATETIME,
    version     INT          NOT NULL DEFAULT 0 COMMENT '乐观锁版本（JPA @Version），每次更新 +1',
    creator     VARCHAR(64)  COMMENT '创建人（登录用户名，后台任务为 system）',
    updater     VARCHAR(64)  COMMENT '最后修改人',
    KEY idx_task_name (task_name, started_at)
);

-- =====================================================================
-- 2026-11-29：审核结果回写、计划类型、计划前链
-- =====================================================================

-- 审核结果（模拟外部审核系统产出）：auditNotifyTask 按物料取最新一条回写，成功后 completed=1
CREATE TABLE IF NOT EXISTS pb_audit_result (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    audit_task_id   BIGINT       NOT NULL,
    account_id      BIGINT       NOT NULL,
    material_type   VARCHAR(16)  NOT NULL COMMENT 'QA/MIDDLE_PAGE/CREATIVE',
    material_id     BIGINT       NOT NULL COMMENT 'QA/创意 id；中间页为版本 id',
    status          VARCHAR(16)  NOT NULL COMMENT 'APPROVED/REJECTED',
    audit_mode      VARCHAR(16)  NOT NULL DEFAULT 'INCREMENT' COMMENT 'INCREMENT/PATROL',
    manual_reasons  VARCHAR(1024) COMMENT '人审理由 JSON 数组（回写时优先）',
    machine_reasons VARCHAR(1024) COMMENT '机审理由 JSON 数组',
    auditor_id      BIGINT,
    completed       TINYINT      NOT NULL DEFAULT 0 COMMENT '0 未回写 / 1 已回写',
    completed_at    DATETIME,
    created_at      DATETIME,
    updated_at      DATETIME,
    version         INT          NOT NULL DEFAULT 0,
    creator         VARCHAR(64),
    updater         VARCHAR(64),
    KEY idx_ar_completed (completed, audit_mode),
    KEY idx_ar_material (material_type, material_id)
);

-- 埋点事件（原项目发往统一埋点平台，重建版落库）
CREATE TABLE IF NOT EXISTS pb_event_track (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_line  VARCHAR(16)  NOT NULL DEFAULT 'ZSYX',
    event_type    VARCHAR(32)  NOT NULL COMMENT 'ZSYX_IDEA/ZSYX_CPT',
    event_stage   VARCHAR(32)  NOT NULL COMMENT 'PREPROCESS/LOCK_DATE_RANGES',
    ader_id       BIGINT,
    biz_id        BIGINT       NOT NULL DEFAULT 0,
    detail        VARCHAR(2000),
    created_at    DATETIME,
    updated_at    DATETIME,
    version       INT          NOT NULL DEFAULT 0,
    creator       VARCHAR(64),
    updater       VARCHAR(64),
    KEY idx_et_type (event_type, event_stage)
);

-- CPT 询价单（销售录入，广告主确认后生成订单；对应原项目 AskOrder）
CREATE TABLE IF NOT EXISTS pb_cpt_ask_order (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id       BIGINT         NOT NULL,
    package_code     VARCHAR(32)    NOT NULL COMMENT '套餐编码（原项目子资源）',
    package_name     VARCHAR(64)    NOT NULL,
    period_days      INT            NOT NULL COMMENT '投放周期天数',
    copies           INT            NOT NULL DEFAULT 1 COMMENT '份数',
    idea_limit_size  INT            NOT NULL COMMENT '每份可建问题数',
    effect_date      DATE           NOT NULL,
    expire_date      DATE           NOT NULL,
    unit_price       DECIMAL(12, 2) NOT NULL COMMENT '每份价格（优惠后）',
    original_unit_price DECIMAL(12, 2) COMMENT '套餐原价（每份）',
    promotion_id     BIGINT         COMMENT '使用的限时优惠',
    promotion_title  VARCHAR(128),
    total_price      DECIMAL(12, 2) NOT NULL,
    sales_email      VARCHAR(128)   COMMENT '销售邮箱（华表冲突巡检邮件抄送）',
    remark           VARCHAR(255),
    status           VARCHAR(16)    NOT NULL DEFAULT 'ASKING' COMMENT 'ASKING/ORDERED/CANCELED/REFUND',
    created_at       DATETIME,
    updated_at       DATETIME,
    version          INT          NOT NULL DEFAULT 0,
    creator          VARCHAR(64),
    updater          VARCHAR(64),
    KEY idx_ask_account (account_id)
);

-- CPT 订单（询价单确认后生成；对应原项目 CptOrder，决定 CPT 计划上下线日期与问题数上限）
CREATE TABLE IF NOT EXISTS pb_cpt_sales_order (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id       BIGINT         NOT NULL,
    ask_order_id     BIGINT         NOT NULL,
    effect_date      DATE           NOT NULL,
    expire_date      DATE           NOT NULL,
    copies           INT            NOT NULL DEFAULT 1,
    idea_limit       INT            NOT NULL COMMENT '可建问题数 = 每份问题数 × 份数',
    amount           DECIMAL(12, 2) NOT NULL,
    refund_amount    DECIMAL(12, 2) NOT NULL DEFAULT 0,
    status           VARCHAR(16)    NOT NULL DEFAULT 'WAIT_ONLINE' COMMENT 'WAIT_ONLINE/ONLINE/OFFLINE',
    offline_at       DATETIME,
    created_at       DATETIME,
    updated_at       DATETIME,
    version          INT          NOT NULL DEFAULT 0,
    creator          VARCHAR(64),
    updater          VARCHAR(64),
    KEY idx_so_account (account_id),
    KEY idx_so_ask (ask_order_id)
);

-- CPM 计费累计：展现计费不足 0.01 元的部分先累计，满一分再扣（重建实现 [I]）
CREATE TABLE IF NOT EXISTS pb_cpm_accrual (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    account_id       BIGINT         NOT NULL,
    plan_id          BIGINT         NOT NULL,
    qa_id            BIGINT         NOT NULL,
    impressions      BIGINT         NOT NULL DEFAULT 0 COMMENT '累计计费展现数',
    pending_amount   DECIMAL(14, 6) NOT NULL DEFAULT 0 COMMENT '未结算金额（不足 0.01 元）',
    settled_amount   DECIMAL(14, 2) NOT NULL DEFAULT 0 COMMENT '已扣费金额',
    created_at       DATETIME,
    updated_at       DATETIME,
    version          INT          NOT NULL DEFAULT 0,
    creator          VARCHAR(64),
    updater          VARCHAR(64),
    UNIQUE KEY uk_cpm_qa (qa_id)
);

-- CPT 限时优惠（对应原项目 table_cpt_promotion）
CREATE TABLE IF NOT EXISTS pb_cpt_promotion (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    package_code  VARCHAR(32)   NOT NULL COMMENT '套餐编码（原项目子资源 id）',
    title         VARCHAR(128)  NOT NULL DEFAULT '' COMMENT '优惠提示信息',
    discount      VARCHAR(512)  NOT NULL DEFAULT '' COMMENT '优惠具体配置 JSON',
    effect_time   DATETIME      NOT NULL COMMENT '生效时间',
    expire_time   DATETIME      NOT NULL COMMENT '失效时间',
    status        TINYINT(1)    NOT NULL DEFAULT 1 COMMENT '是否生效',
    hidden        TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '隐藏（不对外披露）',
    promo_order   INT           NOT NULL DEFAULT 0 COMMENT '优惠优先级（原项目字段 order）',
    created_at    DATETIME,
    updated_at    DATETIME,
    version       INT          NOT NULL DEFAULT 0,
    creator       VARCHAR(64),
    updater       VARCHAR(64),
    KEY idx_promo_package (package_code)
);
