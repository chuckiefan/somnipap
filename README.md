# 夜息 SomniPAP

本地优先的睡眠呼吸机数据中枢:解析瑞思迈(ResMed)AirSense 10 / AirCurve 10 的 SD 卡数据写入本地 SQLite,并通过 MCP(Model Context Protocol,大模型工具读取外部数据的标准接口)向 ZCode、Claude 等客户端提供自然语言查询能力。

> 状态:早期开发中,尚未发布首个版本。首个版本 v0.1.0 的目标能力:全卡导入、七个 MCP 查询工具、CLI 核对命令。

## 它解决什么问题

- myAir 只给夜级摘要;2 秒级趋势、25 Hz 波形、逐呼吸事件只在 SD 卡上,且 BRP 波形卡上仅保留 **7 天**、PLD 趋势 **30 天**,过期即被设备清除。
- 原始数据是 EDF 文件加设备私有约定(信号标签随设备语言本地化、按正午切分治疗日),普通用户无法直接使用。
- 呼吸机数据进不了大模型:没法直接问"昨晚 AHI 多少、漏气集中在几点"。

## 模块结构

| 模块 | 职责 |
|---|---|
| somnipap-edf | 通用 EDF/EDF+ 读取封装,可独立使用 |
| somnipap-core | 设备无关领域模型与设备适配器 SPI |
| somnipap-resmed | 瑞思迈 S10 适配器(清洁室实现,见贡献指南) |
| somnipap-store | SQLite 存储与结构迁移 |
| somnipap-mcp | MCP 服务与查询工具(stdio 传输) |
| somnipap-cli | 命令行入口:import / serve / query / doctor / info |

## 开发

要求 JDK 21(Gradle 工具链会自动识别本机 JDK,缺失时自动下载)。

```bash
./gradlew build          # 构建并运行全部检查(CI 同款命令)
./gradlew spotlessApply  # 统一代码格式(ktlint)
```

CI:GitHub Actions,macOS 与 Linux 双平台,每次 push 与 PR 运行 `./gradlew build`。

## 许可证

Apache-2.0,见 [LICENSE](LICENSE)。

> 免责声明:本项目输出仅供个人参考,不构成医疗建议;治疗相关决策请咨询医生。
