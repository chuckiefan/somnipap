package com.chuckiefan.somnipap.edf.biz

/** EDF+ 患者与录制字段的子字段拆分(无状态纯函数):按空白拆分,原文返回,不改写日期与性别。 */
object EdfPlusFields {
    private const val STARTDATE = "Startdate"
    private val WHITESPACE = Regex("\\s+")

    /* 子字段在按空白拆分后的位置 */
    private const val CODE = 0
    private const val SEX = 1
    private const val BIRTH_DATE = 2
    private const val NAME = 3
    private const val ADMINISTRATION_CODE = 2
    private const val TECHNICIAN = 3
    private const val EQUIPMENT = 4

    /** 患者字段的子字段 */
    data class Patient(val code: String, val sex: String, val birthDate: String, val name: String, val additional: String)

    /** 录制字段的子字段 */
    data class Recording(val administrationCode: String, val technician: String, val equipment: String, val additional: String)

    /** 拆分患者字段:编号、性别、出生日期、姓名,其余为附加信息 */
    fun patient(raw: String): Patient {
        val parts = Parts(raw)
        return Patient(parts[CODE], parts[SEX], parts[BIRTH_DATE], parts[NAME], parts.restAfter(NAME))
    }

    /** 拆分录制字段:须以 Startdate 开头,其后依次是日期、管理码、技师、设备,其余为附加信息;不以 Startdate 开头时返回 null */
    fun recording(raw: String): Recording? {
        val parts = Parts(raw)
        if (parts[CODE] != STARTDATE) {
            return null
        }
        return Recording(parts[ADMINISTRATION_CODE], parts[TECHNICIAN], parts[EQUIPMENT], parts.restAfter(EQUIPMENT))
    }

    /* 按空白拆分的字段:缺位取空串,其余部分以单个空格重新连接 */
    private class Parts(raw: String) {
        val tokens = raw.trim().split(WHITESPACE).filter { it.isNotEmpty() }

        operator fun get(index: Int): String = tokens.getOrNull(index) ?: ""

        fun restAfter(index: Int): String = tokens.drop(index + 1).joinToString(" ")
    }
}
