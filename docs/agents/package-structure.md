# 包结构约定

> 本文档收录本仓库的包结构与类型归属约定,编写代码与代码走查时阅读,入口在根目录 `AGENTS.md`。内容随代码走查逐步补充。

1. **调用外部系统的代码放在 `wrapper` 包下**:调用外部系统的服务和方法,包名放在 `biz` 层的 `wrapper` 包下,即 `<模块根包>.biz.wrapper`。外部系统指本项目之外的依赖,如第三方库、远程接口、文件系统、数据库。

2. **bean 按类型分包,类名以包的类型结尾**:所有的 bean 按类型拆分到下表的五个包里,类名以所在包的类型作后缀。bean 指承载数据的类;`api` 层 `model` 包里的类也是 bean。

    | 包(相对模块根包) | 放什么 | 类名后缀 | 示例 |
    |---|---|---|---|
    | `biz.bo` | 业务对象相关的 bean | `Bo` | `XxxBo` |
    | `biz.domain` | 数据库映射相关的 bean | `Domain` | `XxxDomain` |
    | `biz.param` | 无业务含义的 bean | `Param` | `XxxParam` |
    | `api.model.req` | `api` 层的请求 bean | `Req` | `XxxReq` |
    | `api.model.resp` | `api` 层的响应 bean | `Resp` | `XxxResp` |

3. **包结构分 `api` 和 `biz` 两层**:`api` 层是服务模块的对外接口,由它调用 `biz` 层,`biz` 层提供实际服务。调用方向只允许从 `api` 到 `biz`,`biz` 禁止反向调用 `api`。`api` 层下设 `model` 包,分为 `req`(请求)和 `resp`(响应)两个子包。两层之下已约定的包如下:

    ```
    <模块根包>
    ├── api
    │   └── model
    │       ├── req
    │       └── resp
    └── biz
        ├── bo
        ├── domain
        ├── param
        └── wrapper
    ```
