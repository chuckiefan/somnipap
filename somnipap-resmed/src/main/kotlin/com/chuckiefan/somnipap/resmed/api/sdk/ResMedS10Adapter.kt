package com.chuckiefan.somnipap.resmed.api.sdk

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.spi.DeviceAdapter
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.resmed.biz.action.ReadSamplesAction
import com.chuckiefan.somnipap.resmed.biz.exceptions.SdCardAccessException
import com.chuckiefan.somnipap.resmed.biz.manager.CardInventoryManager
import java.nio.file.Path

/**
 * 瑞思迈 S10(AirSense 10 / AirCurve 10)SD 卡适配器:实现 core 的设备适配器
 * SPI,经 ServiceLoader 对上层暴露;趋势序列只解析成描述,样本经 [ReadSamplesAction]
 * 按来源文件按需读取。清洁室实现约束见 CONTRIBUTING.md。
 */
class ResMedS10Adapter : DeviceAdapter {
    override val brand: String = "ResMed"

    private val manager = CardInventoryManager()

    override fun detect(cardRoot: Path): DeviceInfo? = manager.detectDevice(cardRoot, brand)

    override fun readCardInventory(cardRoot: Path): CardInventory = manager.buildInventory(cardRoot, brand)
        ?: throw SdCardAccessException("未识别的存储卡:未找到可识别的 ResMed S10 STR.edf(${cardRoot.toAbsolutePath()})")

    override fun readSamples(cardRoot: Path, series: TrendSeries): List<Double?> = ReadSamplesAction().read(cardRoot, series)
}
