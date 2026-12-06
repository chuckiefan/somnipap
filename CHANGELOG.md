# 更新日志

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 格式,版本号遵循语义化版本。

## [Unreleased]

### 新增

- 三个真实样本验证入口(不传参数自动跳过),用法见 `AGENTS.md`;其中 `somnipap-resmed` 入口可再加一个独立工具的导出目录,把读出的呼吸事件与 2 秒趋势样本和该工具的详细数据导出逐项对照。

### 变更

- **EDF 读取(`somnipap-edf`)**:改为按字节自行解析,移除 vendored 的 EDFlib-Java。头部文本按 UTF-8 解码,不再要求可打印 ASCII;支持不连续的 EDF+D 文件与记录数为 -1 的零记录文件;数字值越出量程的样本读出 NaN(缺失)。EDF+ 子字段改为按原文返回;不再支持 BDF。头部与标注里的数字须为有限值,每条记录须以时间基准标注开头,否则拒收。`EdfFileReader` 的公开接口不变。
- **瑞思迈 S10 适配(`somnipap-resmed`)**:信号标签按自有卡实测重写,按文件类型区分;新增未分类呼吸暂停(标注文本 `Apnea`);漏气、潮气量、流量受限的单位换算在适配层完成;BRP 与 SAD 文件登记归档但不入库;无使用的治疗日不成夜;零记录的空段文件登记归档;治疗设置给出治疗模式、压力上下限、EPR 类型与级别(模式与 EPR 类型只收录已确认的代码)。
- **存储(`somnipap-store`)**:趋势与事件按来源文件关联;导入入口收成 `ImportParam`;趋势样本入库时按文件读取;缺失样本不入库。
- **CLI(`somnipap-cli`)**:`import --dry-run` 逐夜列出文件构成、使用时长与趋势段数;`doctor --card` 报告卡上各类型数据的日期范围,不再推算过期;`query events` 支持未分类呼吸暂停。

### 修复

- 真实瑞思迈 S10 SD 卡的 `STR.edf` 与 EVE/CSL 文件此前无法打开(单位含非 ASCII 字符、不连续标注文件、零记录文件),EDF 层现已可读,适配层与入库已接入并经真实卡全链路验证。

## [0.1.0] - 2026-12-04

首个公开版本:从 SD 卡到自然语言查询的完整闭环。

### 新增

- **EDF 读取(`somnipap-edf`)**:EDF/EDF+ 通用读取封装,含注记与信号标签,可独立使用;`.crc` 校验文件当前只做存在性检查。
- **瑞思迈 S10 适配(`somnipap-resmed`)**:AirSense 10 / AirCurve 10 SD 卡扫描、STR/PLD/BRP 等数据文件与 EVE/CSL 事件标注解析、呼吸事件归并、治疗日按正午切分;清洁室实现(未参考任何竞品源码)。
- **存储(`somnipap-store`)**:SQLite + Flyway 基线迁移;幂等导入(按文件内容哈希合并,重复导入零重复;设备保留期滚出卡外的旧夜数据不被清掉);每分钟聚合趋势;原始文件按 `序列号/日期` 归档。
- **查询(`somnipap-core`)**:会话查询接口与领域模型,存储层与 MCP 共用同一实现。
- **MCP 服务(`somnipap-mcp`)**:stdio 传输;七个查询工具(夜列表、单夜汇总、单夜趋势、事件清单、跨夜统计、治疗设置、设备概况)与两个资源(设备概况、单夜汇总模板);`sleep-report` 提示模板;体积上限控制(夜列表 100、事件 200、趋势点 2000),夜列表超限时保留最近的夜,事件以 offset 续页;设备序列号脱敏(保留首尾各 2 字符);统一错误结构 `{error:{code,message,hint}}`;工具 schema 声明必填项与枚举可选值。
- **CLI(`somnipap-cli`)**:`import`(增量导入,`--dry-run` 只看不写,`--full` 强制重扫)、`serve`(MCP stdio 服务)、`query night/trend/events`(人工核对)、`info`、`doctor`(库概况、完整性检查、未识别标签报告、卡上数据过期提醒:PLD 30 天、BRP 7 天);全部命令支持 `-h/--help`;`~/.somnipap/config.toml` 配置文件。
- **发布物**:Shadow uber-jar(`somnipap-0.1.0-all.jar`),运行要求 JDK 21;GitHub Actions 打标签自动发布。

### 限制

- 需要自备呼吸机 SD 卡读卡环境;脱敏样本数据集计划在后续版本提供。
- MCP 仅支持 stdio 传输(Streamable HTTP 为后续版本预留,`serve --transport http` 尚未启用)。
- 仅适配瑞思迈 S10 系列(AirSense 10 / AirCurve 10);AirSense 11 与其他品牌在路线图中。
- **尚未在真实 SD 卡上验证**:解析逻辑依据公开的格式事实编写,测试数据全部是程序合成的样本;与设备屏幕、myAir 数值的交叉核对留待实测。第一次导入真实卡时建议先 `import --dry-run` 核对。
- 治疗设置(模式、压力上下限、EPR)在 `STR.edf` 中的字段布局待真实样本确认,确认前 `get_therapy_settings` 返回"没有治疗设置数据"。
- `.crc` 校验文件只检查是否存在,不做数值校验;设备语言为中文时的信号标签编码待实测,未识别的标签全部原样报告。
