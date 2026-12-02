package com.chuckiefan.somnipap.core.spi

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.inventory.CardInventory
import java.nio.file.Path

/** 设备适配器 SPI:一个品牌系列一个实现,经 [DeviceAdapterRegistry] 发现 */
interface DeviceAdapter {
    /** 适配器适用的品牌名 */
    val brand: String

    /** 检测卡根目录是否为本系列设备;是则返回设备标识,否则返回 null */
    fun detect(cardRoot: Path): DeviceInfo?

    /** 全卡解析清单:扫描、解析并按治疗夜装配 */
    fun readCardInventory(cardRoot: Path): CardInventory
}
