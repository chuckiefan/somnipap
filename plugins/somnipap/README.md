# SomniPAP ZCode 插件

把夜息 MCP 服务打包成 ZCode 插件分发:用户把本仓库添加为插件市场后一键安装,无需手写 MCP 配置。仓库根本身的 `marketplace.json` 是市场清单,`source` 指向本目录。

## 工作方式

- 插件清单 `.zcode-plugin/plugin.json` 声明唯一的 `mcpServers` 条目,命令为 `sh scripts/launch.sh serve`(`${CLAUDE_PLUGIN_ROOT}` 由 ZCode 在运行时展开为插件安装目录)。
- `scripts/launch.sh` 负责:首次运行从 GitHub Release 下载 `somnipap-<版本>-all.jar` 到本地缓存(macOS 在 `~/Library/Caches/somnipap/`,其余平台在 `~/.cache/somnipap/`),探测 JDK 21+(`SOMNIPAP_JAVA` → `JAVA_HOME` → macOS `java_home -v 21` → `PATH`),然后 `exec java -jar`。stdout 保持为 stdio MCP 通道,诊断全部走 stderr。
- 数据路径与手动接入一致:默认 `~/.somnipap/`,可用 `~/.somnipap/config.toml` 或用户级 MCP 配置覆盖。
- 环境变量逃生口:`SOMNIPAP_JAR` 指定已下载的 jar 跳过下载;`SOMNIPAP_JAVA` 指定 java 跳过探测。
- Windows 无 `sh`,暂不支持本插件,走 README 的手动 MCP 配置。

## 发新版时要同步改的版本号(共三处)

1. `scripts/launch.sh` 的 `SOMNIPAP_VERSION`
2. `.zcode-plugin/plugin.json` 的 `version`
3. 仓库根 `marketplace.json` 对应条目的 `version`

前提:对应 tag(如 `v0.2.0`)的 GitHub Release 已带 `somnipap-<版本>-all.jar` 资产。
