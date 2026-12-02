# Kotlin 代码风格约定

> 本文档收录本仓库的 Kotlin 代码风格约定,编写代码与代码走查时阅读,入口在根目录 `AGENTS.md`。内容随代码走查逐步补充。

1. **提前返回,主流程留在最外层**:进入方法后,先把前置条件和无需继续执行的情况放在前面判断,条件不满足就立即 `return`;主要流程直接写在方法主体里,保持最外层,不包进 `else` 或更深的嵌套。

    ```kotlin
    /* 改前:主要流程包在 else 里 */
    fun findSignal(signals: List<EdfSignal>, index: Int): EdfSignal? {
        if (index in signals.indices) {
            return signals[index]
        } else {
            return null
        }
    }

    /* 改后:先处理不成立的情况并立即返回,主要流程留在最外层 */
    fun findSignal(signals: List<EdfSignal>, index: Int): EdfSignal? {
        if (index !in signals.indices) {
            return null
        }
        return signals[index]
    }
    ```

2. **方法行数不超过 30**:每个方法的方法体不超过 **30** 行,计数时不包括方法签名和空行。超出时按职责拆成多个方法。

3. **只用多行注释**:注释一律使用多行注释,声明上的文档注释写成 KDoc(`/** ... */`),其余注释写成块注释(`/* ... */`);代码里不使用单行注释 `//`。

4. **圈复杂度不超过 10**:每个方法的圈复杂度上限是 **10**。圈复杂度衡量一个方法里独立执行路径的数量,`if`、`when` 的分支、循环以及 `&&`、`||` 这类条件运算都会让它增加;超出时把其中一部分分支拆成独立的方法。

5. **形参超过 3 个时封装成 bean**:方法的形参多于 **3** 个时,使用 factory(工厂方法)把这些形参封装成 bean,方法改为接收这个 bean。这个 bean 的包位置与类名遵循 `package-structure.md`。

6. **`wrapper` 包下的类名以 `Wrapper` 结尾**:放在 `wrapper` 包里的类,类名以 `Wrapper` 作后缀,如 `XxxWrapper`。哪些类应放进 `wrapper` 包见 `package-structure.md`。
