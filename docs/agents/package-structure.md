# 包结构约定

> 本文档收录本仓库的包结构与类型归属约定,编写代码与代码走查时阅读,入口在根目录 `AGENTS.md`。内容随代码走查逐步补充。

1. **包结构分 `api` 和 `biz` 两层**:`api` 层是模块的对外入口,由它调用 `biz` 层,`biz` 层提供实际服务。调用方向只允许从 `api` 到 `biz`,`biz` 禁止反向调用 `api`(类型引用同此:biz 层的代码不引用 `api` 层的类型)。两层之下已约定的包如下:

    ```
    <模块根包>
    ├── api
    │   ├── controller                  # REST 请求入口
    │   ├── sdk                         # 类库形式入口
    │   ├── cli                         # 命令行调用入口
    │   ├── factory                     # api 层发起调用时的 bean 转换
    │   └── model
    │       ├── req
    │       └── resp
    └── biz
        ├── manager                     # 编排多个 action 的服务入口
        ├── action                      # 原子化逻辑服务
        ├── service                     # 单表数据库逻辑
        ├── mapper                      # 数据库访问
        ├── factory                     # biz 层内部跨层调用的 bean 转换
        ├── exceptions                  # 异常类
        ├── bo
        ├── domain
        ├── param
        └── wrapper
    ```

2. **`api` 层入口按调用形态分包**:REST 请求类的入口放 `controller` 包;以类库形式对外提供的入口放 `sdk` 包;命令行调用的入口放 `cli` 包。暂时无法归入这三类的入口先直接放在 `api` 包下,随后续代码变更再优化归位。

3. **`biz` 层承接服务的入口是 `manager` 和 `action`**:`action` 是原子化的逻辑服务,一个 action 只做一件独立的事;`manager` 负责编排,调用多个 action 组合出完整业务。复杂场景由 `api` 层入口调用 `manager`、`manager` 再调用多个 action 完成;简单的单一事务由 `api` 层入口直接调用 `action`。编排职责集中在 `manager`,action 之间不互相调用。

4. **`service` 只处理单表逻辑,只被 `action` 调用**:`service` 负责与数据库访问层(`mapper`)交互,每个 service 只处理自己对应单表的读写;它的调用方只有 `action`,编排层的 `manager` 直接调用 `service` 属于违规。

5. **bean 按类型分包,类名以包的类型结尾**:所有的 bean 按类型拆分到下表的五个包里,类名以所在包的类型作后缀。bean 指承载数据的类;`api` 层 `model` 包里的类也是 bean。

    | 包(相对模块根包) | 放什么 | 类名后缀 | 示例 |
    |---|---|---|---|
    | `biz.bo` | 业务对象相关的 bean | `Bo` | `XxxBo` |
    | `biz.domain` | 数据库映射相关的 bean | `Domain` | `XxxDomain` |
    | `biz.param` | 无业务含义的 bean | `Param` | `XxxParam` |
    | `api.model.req` | `api` 层的请求 bean | `Req` | `XxxReq` |
    | `api.model.resp` | `api` 层的响应 bean | `Resp` | `XxxResp` |

6. **跨层调用的 bean 转换经 `factory` 完成**:每两层之间调用时,出现以下任一情景,先用 factory(工厂方法)把参数或返回值转换成目标层的 bean,再发起调用。factory 类名以 `Factory` 结尾,与发起调用的层同层放置(`api` 发起的转换放 `api.factory`,`biz` 层内部的转换放 `biz.factory`)。
    1. 形参个数超出 `kotlin-code-style.md` 约定的上限时,先封装成一个 bean 再传递;
    2. 调用跨越了职责边界时,被传的 bean 先换成目标层的类型,如 `controller` 调用 `action` 时,`model` 先经 factory 转成 `bo` 或 `param` 再传入。

7. **调用外部系统的代码放在 `wrapper` 包下**:调用外部系统的服务和方法,包名放在 `biz` 层的 `wrapper` 包下,即 `<模块根包>.biz.wrapper`。外部系统指本项目之外的依赖,如第三方库、远程接口、文件系统、数据库。

8. **约定包内的类名以包的类型作后缀**:除第 5 条表格里的 bean 外,其余约定包内的类名同样以所在包的类型作后缀,如 `XxxController`、`XxxManager`、`XxxAction`、`XxxService`、`XxxMapper`、`XxxFactory`、`XxxWrapper`、`XxxException`。`sdk` 与 `cli` 两个包的入口类不加后缀约束,按各自形态的自然命名(类库门面如 `EdfFileReader`,命令类如 `XxxCommand`)。

9. **纯模型与 SPI 模块不套两层分包**:只承载领域模型与接口定义、不含服务实现的模块(如 `somnipap-core`)保持领域分包平铺,不建 `api`/`biz` 两层。

10. **纯函数工具类放 `biz` 包根**:文件名解析、日期归属这类无状态纯函数工具(如 `DatalogFileName`、`NoonSplit`)不是服务动作,放 `biz` 包根,类名不加后缀;它们可以被 action 与 manager 调用,自身不调用 action。

11. **`biz` 下的支撑子包按领域命名**:映射目录等支撑数据放 `biz` 下的领域子包(如标签目录 `biz.label`),随走查逐步补充进本条目;支撑子包内不编排业务,只被 action 与 manager 消费。

12. **异常类放在 `biz.exceptions` 包下**:模块内自定义的异常类统一放在 `biz` 层的 `exceptions` 包下,即 `<模块根包>.biz.exceptions`,类名以 `Exception` 结尾(如 `XxxException`)。`api` 层入口对外抛出的异常同样定义在这里(`api` 引用 `biz` 的类型,属于第 1 条允许的调用方向)。
