package com.chuckiefan.somnipap.edf.biz.bo

/** EDF 文件解析的完整产出:文件本体与全部标注 */
data class EdfParsedFileBo(val file: EdfFileBo, val annotations: List<EdfAnnotationBo>)
