package com.chuckiefan.somnipap.mcp.testing

import com.chuckiefan.somnipap.core.query.SessionQuery
import com.chuckiefan.somnipap.mcp.api.sdk.serveStdio
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * stdio 契约测试客户端:把服务装配进管道流,按 MCP stdio 的换行 JSON-RPC
 * 收发消息。写与读在同一单线程执行器上串行执行,读响应限时,超时直接抛错
 * 而不是挂死测试。
 */
class StdioTestClient(query: SessionQuery) : AutoCloseable {
    private val clientToServerIn = PipedInputStream(BUFFER)
    private val clientToServerOut = PipedOutputStream(clientToServerIn)
    private val serverToClientOut = PipedOutputStream()
    private val serverToClientIn = PipedInputStream(serverToClientOut, BUFFER)
    private val serverThread = Thread { serveStdio(query, clientToServerIn, serverToClientOut) }
    private val reader = BufferedReader(InputStreamReader(serverToClientIn))
    private val io = Executors.newSingleThreadExecutor()

    init {
        serverThread.isDaemon = true
        serverThread.start()
    }

    /** 初始化握手:发 initialize 读回响应,再按规范补发 notifications/initialized */
    fun initialize(params: String): String? {
        val response = exchange("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":$params}""")
        send("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
        return response
    }

    /** 发送一条请求并读回响应行(限时,超时抛错) */
    fun request(payload: String): String? = exchange(payload)

    /** 关闭客户端方向,等待服务线程结束 */
    override fun close() {
        clientToServerOut.close()
        serverThread.join(10_000)
        io.shutdown()
    }

    /* 写请求后读一行响应,读写限时兜底,避免服务端无响应时测试挂死 */
    private fun exchange(payload: String): String? {
        send(payload)
        return io.submit<String?> { reader.readLine() }.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    /* 只写不读(通知没有响应) */
    private fun send(payload: String) {
        io.submit {
            clientToServerOut.write((payload + "\n").toByteArray())
            clientToServerOut.flush()
        }.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
    }

    private companion object {
        const val BUFFER = 1 shl 20

        const val TIMEOUT_SECONDS = 10L
    }
}
