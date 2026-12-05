# 夜息 SomniPAP

[中文](README.md) | [English](README.en.md)

本地优先的睡眠呼吸机数据中枢:解析瑞思迈(ResMed)AirSense 10 / AirCurve 10 的 SD 卡数据写入本地 SQLite,并通过 MCP(Model Context Protocol,大模型工具读取外部数据的标准接口)向 ZCode、Claude 等客户端提供自然语言查询能力。

## 目录

1. [它解决什么问题](#它解决什么问题)
2. [快速开始](#快速开始)
3. [MCP 工具与资源](#mcp-工具与资源)
4. [CLI 命令参考](#cli-命令参考)
5. [数据保留与过期提醒](#数据保留与过期提醒)
6. [隐私:数据不出本机](#隐私数据不出本机)
7. [模块结构](#模块结构)
8. [开发](#开发)
9. [路线图](#路线图)
10. [许可证](#许可证)

## 它解决什么问题

- myAir 只给夜级摘要;**2 秒级**趋势、**25 Hz** 波形、逐呼吸事件只在 SD 卡上,且 BRP 波形卡上仅保留 **7 天**、PLD 趋势 **30 天**,过期即被设备清除。
- 原始数据是 EDF 文件加设备私有约定(信号标签随设备语言本地化、按正午切分治疗日),普通用户无法直接使用。
- 呼吸机数据进不了大模型:没法直接问"昨晚 AHI 多少、漏气集中在几点"。

夜息把这些数据全部抢救进本地库:一次导入,长期可查;过期前 `doctor` 会提醒你读卡。

## 快速开始

### 1. 准备

- 运行:JDK 21(下载 jar 方式需要;macOS 可用 `brew install openjdk@21`)
- 构建(可选,也可直接下载发布 jar):`./gradlew :somnipap-cli:shadowJar`
- 数据:呼吸机 SD 卡(卡套读卡器插入电脑)

### 2. 导入 SD 卡

```bash
java -jar somnipap-0.1.0-all.jar import --card /Volumes/RESMED
```

> 默认数据库与归档目录在 `~/.somnipap/` 下;路径可用 `--db`/`--archive` 覆盖,或写进配置文件(见下文)。`import` 默认增量导入:重复执行只补新数据,已入库的夜不会重复。

导入完成会打印逐夜结果(日期、使用时长、AHI、事件数)。配合以下选项:

| 选项 | 作用 |
|---|---|
| `--dry-run` | 只打印每夜解析清单,不写库 |
| `--full` | 忽略增量记录,全部文件重新解析(结果仍然幂等) |
| `--db` / `--archive` | 覆盖数据库与归档目录路径 |

> **验证范围**:解析逻辑依据 S10 卡的公开格式事实编写,测试数据全部是程序合成的 SD 卡样本,**尚未在真实 SD 卡上与设备屏幕或 myAir 的数值做过交叉核对**。第一次导入真实卡时建议先加 `--dry-run`,核对清单里的数值与设备显示是否一致。

### 3. 接入 MCP 客户端

**ZCode / Claude Desktop 等客户端**(stdio 方式拉起服务):

```json
{
  "mcpServers": {
    "somnipap": {
      "command": "java",
      "args": ["-jar", "/path/to/somnipap-0.1.0-all.jar", "serve"]
    }
  }
}
```

**Claude Code** 命令行接入:

```bash
claude mcp add somnipap -- java -jar /path/to/somnipap-0.1.0-all.jar serve
```

### 4. 自然语言查询

接入后在客户端里直接问,模型会自己选工具取数:

> **你**:昨晚睡得怎么样?
>
> **客户端(经夜息)**:2026-12-03 夜使用 6 小时 58 分,AHI 3.2 次/小时(阻塞型暂停 1、低通气 5),漏气中位数 0.02 L/min,95 分位 0.12 L/min;治疗压力中位数 9.2 cmH2O。整体平稳,后半夜漏气略升。

> 以上对话中的数值为示例。真实数值以工具返回为准,任何输出仅供个人参考,不构成医疗建议。

## MCP 工具与资源

服务名 `somnipap`,stdio 传输。七个查询工具:

| 工具 | 作用 | 体积上限 |
|---|---|---|
| `list_sessions` | 夜列表:日期、使用时长、AHI 概览(首选入口);超限时保留最近的夜 | 默认 30 夜,上限 100 |
| `get_session_summary` | 单夜总览:全部汇总指标与当日治疗设置 | 单夜 |
| `get_session_trends` | 单夜聚合趋势:指定通道按分钟区间归并 | 默认 5 分钟区间,上限 2000 点 |
| `list_respiratory_events` | 单夜呼吸事件清单:时刻、类型与时长 | 默认 200,上限 200 |
| `get_period_statistics` | 跨夜统计:逐夜序列与指标均值/中位数 | 上限 400 夜 |
| `get_therapy_settings` | 治疗设置:模式、压力上下限与 EPR | 单夜 |
| `get_device_info` | 设备概况:脱敏序列号、数据覆盖范围与最近导入时间 | — |

数值字段全部带单位元数据(压力 cmH2O、漏气/通气 L/min、AHI 1/h)。错误返回统一结构 `{"error":{"code","message","hint"}}`,`hint` 直接给出下一步动作(如可选的事件类型清单)。

> **治疗设置当前为空**:治疗设置(模式、压力上下限、EPR)在 `STR.edf` 中的字段布局要等真实样本确认。确认之前 `get_therapy_settings` 返回"没有治疗设置数据",`get_session_summary` 与 `somnipap query night` 的治疗设置一栏也是空的。

资源与提示模板:

- `somnipap://device/info`——设备概况(与 `get_device_info` 同源)。
- `somnipap://sessions/{date}/summary`——某夜汇总,date 为治疗日(`yyyy-MM-dd`,按正午切分:正午到次日正午算一夜)。
- 提示模板 `sleep-report`——引导客户端模型按固定六节结构(概览/呼吸事件/漏气与压力/趋势观察/近期对比/提示)产出单夜报告。

> 序列号脱敏:工具与资源返回的序列号只保留前 2 位和后 2 位(如 `SN123456` → `SN****56`),原始序列号不进入大模型上下文。

配置文件 `~/.somnipap/config.toml`(可省):

```toml
db_path     = "~/.somnipap/somnipap.db"
archive_dir = "~/.somnipap/archive"

[import]
default_card = "/Volumes/RESMED"

[mcp]
transport = "stdio"
```

> 路径中的 `~` 会展开为主目录。优先级:命令行参数 > 配置文件 > 默认值。

## CLI 命令参考

| 命令 | 作用 |
|---|---|
| `somnipap import --card <路径> [--full] [--dry-run]` | 扫卡、解析、入库;默认增量导入,`--dry-run` 只打印清单,`--full` 强制全量重扫 |
| `somnipap serve [--db <路径>] [--transport stdio\|http]` | 启动 MCP 服务(当前仅 stdio) |
| `somnipap query night <日期>` | 单夜详情:汇总指标、治疗设置与数据概况 |
| `somnipap query trend <日期> [--interval 5m] [--channels LEAK,...]` | 聚合趋势核对 |
| `somnipap query events <日期> [--type ...] [--limit ...]` | 事件清单核对 |
| `somnipap info` | 设备信息与数据覆盖范围 |
| `somnipap doctor [--card <路径>]` | 库概况、完整性检查、未识别标签报告、卡上数据过期提醒 |

全部命令支持 `-h/--help`,顶层支持 `-V/--version`。

## 数据保留与过期提醒

瑞思迈设备对 SD 卡数据有滚动保留:旧数据被新数据顶掉,过期即清除。

| 数据 | 卡上保留 | 说明 |
|---|---|---|
| PLD 趋势 | **30 天** | 2 秒级细化趋势文件 |
| BRP 波形 | **7 天** | 逐呼吸参数与 25 Hz 波形 |

`doctor` 命令读取卡上最新数据日期,距过期不足 2 天时提醒尽快导入,已超出保留期时提示卡上数据可能已被清除;已经滚出卡外的夜,只要导过一次就永久留在本地库里(导入按文件内容合并,不会因重扫而丢历史)。

> BRP 波形当前仅归档保存,尚未逐呼吸参数入库(路线图:阶段 6)。

## 隐私:数据不出本机

- 解析、入库、查询全部在本机完成;MCP 走 stdio,由客户端在本机拉起进程,无网络监听。
- 原始文件按 `归档目录/序列号/日期/` 归档留存,可随时 `--full` 重扫重建。
- 序列号进入 MCP 输出前已脱敏;数据库文件与归档目录建议按个人敏感数据对待。

## 模块结构

| 模块 | 职责 |
|---|---|
| somnipap-edf | 通用 EDF/EDF+ 读取封装,可独立使用 |
| somnipap-core | 设备无关领域模型与设备适配器 SPI |
| somnipap-resmed | 瑞思迈 S10 适配器(清洁室实现,见贡献指南) |
| somnipap-store | SQLite 存储与结构迁移 |
| somnipap-mcp | MCP 服务、查询工具与提示模板(stdio 传输) |
| somnipap-cli | 命令行入口:import / serve / query / doctor / info |

## 开发

要求 JDK 21(Gradle 工具链会自动识别本机 JDK,缺失时自动下载)。

```bash
./gradlew build                        # 构建并运行全部检查(CI 同款命令)
./gradlew spotlessApply                # 统一代码格式(ktlint)
./gradlew :somnipap-cli:shadowJar      # 打发布 uber-jar
```

> 只验证单个模块时用 `./gradlew :<模块名>:test`,例如 `./gradlew :somnipap-edf:test`。

CI:GitHub Actions,macOS 与 Linux 双平台,每次 push 与 PR 运行 `./gradlew build`;推送 `v*` 标签自动构建 uber-jar 并发布到 GitHub Releases。

## 路线图

- BRP 波形特征提取(逐呼吸参数入库)
- 脱敏样本数据集(无卡用户试用全流程)
- Streamable HTTP 传输(多客户端共享一个服务)
- AirSense 11 适配与其他品牌适配器
- `rebuild` 数据库重建命令

## 许可证

Apache-2.0,见 [LICENSE](LICENSE)。

> 免责声明:本项目输出仅供个人参考,不构成医疗建议;治疗相关决策请咨询医生。
