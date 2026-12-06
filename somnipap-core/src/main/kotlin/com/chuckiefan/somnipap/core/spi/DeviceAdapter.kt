package com.chuckiefan.somnipap.core.spi

import com.chuckiefan.somnipap.core.device.DeviceInfo
import com.chuckiefan.somnipap.core.inventory.CardInventory
import com.chuckiefan.somnipap.core.trend.TrendSeries
import java.nio.file.Path

/** 设备适配器 SPI:一个品牌系列一个实现,经 [DeviceAdapterRegistry] 发现 */
interface DeviceAdapter {
    /** 适配器适用的品牌名 */
    val brand: String

    /** 检测卡根目录是否为本系列设备:是则返回设备标识,不是则返回 null;
     *  确认属于本系列却读不出设备标识时(如标识文件损坏)抛出适配器自定义异常,不吞成 null */
    fun detect(cardRoot: Path): DeviceInfo?

    /** 全卡解析清单:扫描、解析并按治疗夜装配 */
    fun readCardInventory(cardRoot: Path): CardInventory

    /** 按需读取一个趋势序列的样本;列表第 i 个元素是序列的第 i 个样本,缺失样本为 null;数值已换算成模型单位 */
    fun readSamples(cardRoot: Path, series: TrendSeries): List<Double?>
}
