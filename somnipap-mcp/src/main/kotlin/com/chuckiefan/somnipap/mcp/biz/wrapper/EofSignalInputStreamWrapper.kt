package com.chuckiefan.somnipap.mcp.biz.wrapper

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/**
 * 标准输入的结束信号流:读到 EOF 或读取失败时触发回调。
 * stdio 传输下,客户端退出即关闭管道,服务据此结束会话;管道异常时同样收尾,不会空等。
 */
class EofSignalInputStreamWrapper(delegate: InputStream, private val onEof: Runnable) : FilterInputStream(delegate) {
    override fun read(): Int = signalOnEnd { super.read() }

    override fun read(b: ByteArray, off: Int, len: Int): Int = signalOnEnd { super.read(b, off, len) }

    /* 读取并发出结束信号:EOF 与 I/O 失败都通知回调,异常原样抛给调用方 */
    private inline fun signalOnEnd(read: () -> Int): Int = try {
        read().also { value ->
            if (value == EOF) {
                onEof.run()
            }
        }
    } catch (e: IOException) {
        onEof.run()
        throw e
    }

    private companion object {
        const val EOF = -1
    }
}
