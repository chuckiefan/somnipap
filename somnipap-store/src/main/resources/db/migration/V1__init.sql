-- 夜息 V1 基线结构(规划 6.2 节,按迁移脚本为准):
-- 设备、治疗夜(正午切分)、每夜汇总与治疗设置、2 秒趋势真相表与分钟预聚合表、
-- 呼吸事件、源文件登记(含 BRP/SAD 波形归档登记)、未识别标签。
-- 时间列一律存设备本地时间的 ISO-8601 文本,UTC 偏移单独成列(决策 D15);
-- 数值列统计值卡上无对应项时为 NULL。

CREATE TABLE device (
    id             INTEGER PRIMARY KEY,
    serial         TEXT    NOT NULL UNIQUE,
    brand          TEXT    NOT NULL,
    model          TEXT,
    firmware       TEXT,
    first_seen_at  TEXT    NOT NULL,
    last_import_at TEXT
);

CREATE TABLE session (
    id           INTEGER PRIMARY KEY,
    device_id    INTEGER NOT NULL REFERENCES device(id),
    session_date TEXT    NOT NULL,
    start_at     TEXT,
    end_at       TEXT,
    duration_min REAL,
    utc_offset   TEXT,
    source_hash  TEXT    NOT NULL,
    imported_at  TEXT    NOT NULL,
    UNIQUE (device_id, session_date)
);

-- 源文件登记:该夜参与的 DATALOG 文件(session_id 非空)与全卡级 STR.edf
-- (session_id 为空);BRP/SAD 波形原始字节不进库,仅在此登记元数据与归档路径
CREATE TABLE source_file (
    id             INTEGER PRIMARY KEY,
    device_id      INTEGER NOT NULL REFERENCES device(id),
    session_id     INTEGER REFERENCES session(id),
    relative_path  TEXT    NOT NULL,
    kind           TEXT    NOT NULL,
    content_hash   TEXT    NOT NULL,
    started_at     TEXT,
    record_count   INTEGER,
    sample_rate_hz REAL,
    channels       TEXT,
    crc_present    INTEGER NOT NULL DEFAULT 0,
    archive_path   TEXT    NOT NULL,
    bytes          INTEGER NOT NULL,
    imported_at    TEXT    NOT NULL,
    UNIQUE (device_id, relative_path)
);

CREATE TABLE session_summary (
    session_id          INTEGER PRIMARY KEY REFERENCES session(id),
    ahi                 REAL,
    ai                  REAL,
    hi                  REAL,
    leak_median         REAL,
    leak_95p            REAL,
    leak_max            REAL,
    pressure_median     REAL,
    pressure_95p        REAL,
    pressure_max        REAL,
    tidal_volume_median REAL,
    minute_vent_median  REAL,
    mask_on_min         REAL,
    raw_json            TEXT
);

CREATE TABLE therapy_setting (
    session_id   INTEGER PRIMARY KEY REFERENCES session(id),
    mode         TEXT,
    min_pressure REAL,
    max_pressure REAL,
    epr_type     TEXT,
    epr_level    INTEGER,
    raw_json     TEXT
);

-- 2 秒趋势入库真相表;file_id 标记样本的来源文件,替换单文件数据时按它删除
CREATE TABLE trend_sample (
    session_id          INTEGER NOT NULL REFERENCES session(id),
    file_id             INTEGER NOT NULL REFERENCES source_file(id),
    offset_s            INTEGER NOT NULL,
    leak_l_min          REAL,
    tidal_ml            REAL,
    minute_vent_l       REAL,
    resp_rate           REAL,
    ipap_cmh2o          REAL,
    epap_cmh2o          REAL,
    pressure_cmh2o      REAL,
    snore_index         REAL,
    flow_limit_pct      REAL,
    mask_pressure_cmh2o REAL,
    PRIMARY KEY (session_id, file_id, offset_s)
);

-- 分钟预聚合查询服务层;每通道存 min/mean/max 三元组,MCP 查询走此表
CREATE TABLE trend_minute (
    session_id          INTEGER NOT NULL REFERENCES session(id),
    minute              INTEGER NOT NULL,
    leak_min            REAL,
    leak_mean           REAL,
    leak_max            REAL,
    tidal_min           REAL,
    tidal_mean          REAL,
    tidal_max           REAL,
    minute_vent_min     REAL,
    minute_vent_mean    REAL,
    minute_vent_max     REAL,
    resp_rate_min       REAL,
    resp_rate_mean      REAL,
    resp_rate_max       REAL,
    ipap_min            REAL,
    ipap_mean           REAL,
    ipap_max            REAL,
    epap_min            REAL,
    epap_mean           REAL,
    epap_max            REAL,
    pressure_min        REAL,
    pressure_mean       REAL,
    pressure_max        REAL,
    snore_min           REAL,
    snore_mean          REAL,
    snore_max           REAL,
    flow_limit_min      REAL,
    flow_limit_mean     REAL,
    flow_limit_max      REAL,
    mask_pressure_min   REAL,
    mask_pressure_mean  REAL,
    mask_pressure_max   REAL,
    PRIMARY KEY (session_id, minute)
);

-- 呼吸事件:业务唯一键与趋势真相表同构(夜 + 来源文件 + 偏移 + 类型),
-- 数据库层挡下归属缺陷造成的重复插入(同秒同类型视为重复)
CREATE TABLE respiratory_event (
    id         INTEGER PRIMARY KEY,
    session_id INTEGER NOT NULL REFERENCES session(id),
    file_id    INTEGER NOT NULL REFERENCES source_file(id),
    offset_s   INTEGER NOT NULL,
    duration_s REAL,
    type       TEXT    NOT NULL,
    raw_json   TEXT,
    UNIQUE (session_id, file_id, offset_s, type)
);

CREATE INDEX idx_respiratory_event_session ON respiratory_event (session_id, type, offset_s);

-- 按来源文件整删重写(单文件替换)的删除路径索引
CREATE INDEX idx_respiratory_event_file ON respiratory_event (file_id);

CREATE INDEX idx_trend_sample_file ON trend_sample (file_id);

-- 未识别标签入库留存,doctor 命令集中报告;signal_index 只用于信号标签,
-- 事件文本记 -1(NULL 在 SQLite 唯一约束里互不相等,故用 -1 占位)
CREATE TABLE unknown_label (
    id            INTEGER PRIMARY KEY,
    session_id    INTEGER NOT NULL REFERENCES session(id),
    source_path   TEXT    NOT NULL,
    kind          TEXT    NOT NULL,
    signal_index  INTEGER NOT NULL DEFAULT -1,
    label         TEXT    NOT NULL,
    first_seen_at TEXT    NOT NULL,
    UNIQUE (session_id, source_path, kind, signal_index, label)
);
