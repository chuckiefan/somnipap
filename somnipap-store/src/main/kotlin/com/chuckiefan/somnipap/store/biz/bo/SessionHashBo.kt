package com.chuckiefan.somnipap.store.biz.bo

/** 单夜的源内容指纹:DATALOG 文件哈希与联合源哈希 */
data class SessionHashBo(
    /** 相对路径 → 文件内容 SHA-256(十六进制) */
    val fileHashes: Map<String, String>,
    /** 源哈希:文件清单哈希与 STR 记录摘要的联合 SHA-256 */
    val sourceHash: String,
)
