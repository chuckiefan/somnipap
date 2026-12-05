# AGENTS.md

夜息(SomniPAP)仓库的智能体工作指引。项目定位与模块职责见 `README.md`,提交约定与清洁室红线见 `CONTRIBUTING.md`;下面只补充这两份文档没覆盖的部分。

## 编写与代码走查时必读

- **编写代码前**,先读 `docs/agents/kotlin-code-style.md`(Kotlin 代码风格约定)和 `docs/agents/package-structure.md`(包结构与类型归属约定),写出的代码逐条符合。
- **代码走查时**,读同样两份文档,逐条对照被走查的代码。

## 按任务选读的文档

- **改动解析相关代码**(`somnipap-edf`、`somnipap-resmed`)之前,读 `CONTRIBUTING.md` 的清洁室红线(格式依据只取格式事实和自有样本实测,不读、不译、不复制 OSCAR 源码)和 `docs/resmed-s10-format.md`(ResMed S10 格式事实底册)。
- **按计划推进某个开发阶段**时,读 `docs/PLANNING.md` 中对应阶段的小节(交付物、验收标准)和第 9 节决策记录总表。该文件只存在于本地(含个人信息,已加入 `.gitignore`),保持它不进版本库。
- **拿真实 SD 卡样本做测试**时,样本进入仓库前先脱敏,去掉序列号等个人标识。

## 完成标准与工作流

- **验证**:改动完成的标志是 `./gradlew build` 通过(CI 同款命令,含 ktlint 格式检查与全部测试)。只验证单个模块时用 `./gradlew :<模块名>:test`,例如 `./gradlew :somnipap-edf:test`。
- **分支**:新功能从 `main` 切出独立的 feature 分支开发。
- **推送**:代码完成后停在本地分支,由项目方走查;推送远程与合并进 `main` 的时机由项目方决定。

> 运行 Gradle 的 JVM 需为 17 或更高版本,编译目标由工具链锁定为 JDK 21。默认 `java` 版本过低时,把 `JAVA_HOME` 指向 JDK 21 再执行。

> `somnipap-edf` 的真实样本验证测试要显式传参才运行:`./gradlew :somnipap-edf:test -Dsomnipap.edf.samples=<单个 .edf 文件或目录>`。不传该参数时这项测试自动跳过,构建照常通过。
