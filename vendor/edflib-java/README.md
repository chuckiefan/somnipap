# vendored jar:EDFlib-Java

EDFlib-Java 不在 Maven Central(项目方 2026-12-01 决策),以 vendored jar 方式接入:`somnipap-edf` 模块通过本地文件依赖引用本目录的 jar。

## 文件清单

| 文件 | 说明 |
|---|---|
| `edflib-java-1.02.jar` | 由上游源码编译的 jar,含读取(EDFreader)与写入(EDFwriter)能力,包名 `com.teuniz.edflib` |
| `LICENSE` | 上游 3-clause BSD 许可证原文(同时内嵌于 jar 的 `META-INF/LICENSE-edflib-java.txt`) |

## 来源与构建方式

- 上游仓库:https://gitlab.com/Teuniz/EDFlib-Java
- 版本:标签 `v1.02`,提交 `45e46f641f334ea312397f80e3134eb5c5249e8e`(2022-01-13,上游最新)
- 许可证:3-clause BSD,版权所有 Teunis van Beelen

> 与上游源码的唯一差异:上游类位于 Java 默认包,而 Kotlin 无法引用默认包类,构建 jar 时给四个库类(`EDFreader`、`EDFwriter`、`EDFAnnotationStruct`、`EDFException`)各插入了一行 `package com.teuniz.edflib;`。除此之外未改动任何代码;类体逐字节等同上游源码编译结果。

构建命令(JDK 21 的 javac/jar,目标 `--release 8`):

```bash
# 1. 复制四个库类源文件,在许可证注释块结束后插入 package 行
# 2. 编译
javac --release 8 -d classes src/com/teuniz/edflib/*.java
# 3. 打包(附带实现版本 manifest 与内嵌许可)
jar --create --file edflib-java-1.02.jar --manifest=manifest-add \
    -C classes com -C meta META-INF
```

## 校验和

```
168fd6d1d066bbef4e01efa32cff9bee7fdd08ce4025c324f8f0ad01232256c4  edflib-java-1.02.jar
65f5bba7fe961e1b9dce306dbbecbbc61308c90947d7180e04c7778e6e095a7c  LICENSE
```

## 许可证义务

3-clause BSD 要求:再分发时保留版权与许可声明(jar 内嵌 + 本目录 LICENSE 副本满足)、不得用上游作者名义推广。`somnipap-edf` 对外 API 不暴露该库类型,封装在模块内部,下游模块无需感知。
