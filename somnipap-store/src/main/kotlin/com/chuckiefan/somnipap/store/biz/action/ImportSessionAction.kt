package com.chuckiefan.somnipap.store.biz.action

import com.chuckiefan.somnipap.core.event.RespiratoryEvent
import com.chuckiefan.somnipap.core.inventory.FileKind
import com.chuckiefan.somnipap.core.inventory.ParsedFile
import com.chuckiefan.somnipap.core.trend.TrendChannel
import com.chuckiefan.somnipap.core.trend.TrendSeries
import com.chuckiefan.somnipap.store.biz.JsonText
import com.chuckiefan.somnipap.store.biz.bo.FileWriteTargetBo
import com.chuckiefan.somnipap.store.biz.bo.ImportAction
import com.chuckiefan.somnipap.store.biz.bo.ImportContextBo
import com.chuckiefan.somnipap.store.biz.bo.SessionFilePlanBo
import com.chuckiefan.somnipap.store.biz.bo.SessionOutcomeBo
import com.chuckiefan.somnipap.store.biz.domain.EventDomain
import com.chuckiefan.somnipap.store.biz.domain.SessionDomain
import com.chuckiefan.somnipap.store.biz.domain.SourceFileDomain
import com.chuckiefan.somnipap.store.biz.domain.TrendSampleDomain
import com.chuckiefan.somnipap.store.biz.exceptions.StoreException
import com.chuckiefan.somnipap.store.biz.factory.DomainFactory
import com.chuckiefan.somnipap.store.biz.label.TrendColumnCatalog
import com.chuckiefan.somnipap.store.biz.param.EventBatchParam
import com.chuckiefan.somnipap.store.biz.param.ImportSessionTargetParam
import com.chuckiefan.somnipap.store.biz.param.LabelSourceParam
import com.chuckiefan.somnipap.store.biz.param.OffsetShiftParam
import com.chuckiefan.somnipap.store.biz.param.SessionCoreParam
import com.chuckiefan.somnipap.store.biz.service.EventService
import com.chuckiefan.somnipap.store.biz.service.SessionService
import com.chuckiefan.somnipap.store.biz.service.SettingService
import com.chuckiefan.somnipap.store.biz.service.SourceFileService
import com.chuckiefan.somnipap.store.biz.service.SummaryService
import com.chuckiefan.somnipap.store.biz.service.TrendSampleService
import com.chuckiefan.somnipap.store.biz.service.UnknownLabelService
import com.chuckiefan.somnipap.store.biz.wrapper.ArchiveWriterWrapper
import com.chuckiefan.somnipap.store.biz.wrapper.CardFileWrapper
import java.sql.Connection
import java.time.Duration
import java.time.LocalDateTime
import java.util.TreeMap

/**
 * 单夜幂等导入:按文件粒度合并,卡上保留期滚出的旧文件数据原样留存。
 *
 * 合并规则:DATALOG 文件哈希未变的只保留;新文件与内容变化的文件重写其数据
 * 贡献(趋势与事件按来源 file_id 精确删除重写);源哈希整体一致时跳过该夜;
 * 文件换了归属夜时按重写处理。
 *
 * 夜起点是全部数据行偏移的基准,只前移、不后移:补入更早开始的文件时入卡文件全部重写、
 * 已滚出卡外的留存行整体平移;最早的文件滚出卡外后起点保持不变,留存行才不会错位。
 * 分钟聚合由 ImportManager 在夜写入后整夜重建。
 */
class ImportSessionAction {
    /** 导入单夜,返回该夜结果 */
    fun import(target: ImportSessionTargetParam): SessionOutcomeBo {
        val conn = target.connection
        val date = target.sessionInventory.session.sessionDate
        val existing = SessionService().findByDate(conn, target.deviceId, date)
        if (!target.force && existing != null && existing.sourceHash == target.sourceHash) {
            return skippedOutcome(conn, target, existing)
        }
        val ctx = prepareContext(conn, target, existing)
        writeChildren(conn, ctx)
        return outcomeOf(conn, ctx)
    }

    /* 源哈希未变:不写任何数据,只回报统计 */
    private fun skippedOutcome(conn: Connection, target: ImportSessionTargetParam, existing: SessionDomain): SessionOutcomeBo {
        val sessionId = requireNotNull(existing.id) { "既有夜缺少主键: ${existing.sessionDate}" }
        return SessionOutcomeBo(
            sessionDate = existing.sessionDate,
            action = ImportAction.SKIPPED,
            sessionId = sessionId,
            sampleRows = TrendSampleService().countBySession(conn, sessionId),
            eventRows = EventService().countBySession(conn, sessionId, null),
            fileCount = target.sessionInventory.files.count { it.kind != FileKind.STR },
        )
    }

    /* 装配导入上下文:文件计划、留存行对齐、时间跨度与夜行落库 */
    private fun prepareContext(conn: Connection, target: ImportSessionTargetParam, existing: SessionDomain?): ImportContextBo {
        val plan = planFiles(conn, target, existing)
        alignRetainedRows(conn, plan, existing)
        val startAt = sessionStart(plan, existing)
        val endAt = spanEnd(target, plan, existing)
        val domain = sessionDomain(target, startAt, endAt)
        val sessionId = persistSession(conn, existing, domain)
        val action = if (existing == null) ImportAction.IMPORTED else ImportAction.UPDATED
        return ImportContextBo(target, plan, startAt, endAt, sessionId, action)
    }

    /* 文件粒度的合并计划;按(设备, 路径)全局查登记行,处理换夜归属 */
    private fun planFiles(conn: Connection, target: ImportSessionTargetParam, existing: SessionDomain?): SessionFilePlanBo {
        val incoming = target.sessionInventory.files.filter { it.kind != FileKind.STR }
        val incomingStart = incoming.mapNotNull { it.startedAt }.minOrNull()
        /* 夜起点前移时留存行的偏移基准失效:入卡文件(含哈希未变的)全部按重写处理 */
        val basisChanged = existing?.startAt?.let { previous -> incomingStart?.isBefore(previous) } == true
        val dbFiles = registeredFiles(conn, existing)
        val writeTargets = ArrayList<FileWriteTargetBo>()
        val kept = ArrayList<SourceFileDomain>()
        val movedFrom = ArrayList<Long>()
        incoming.forEach { file ->
            val row = sessionRowOf(conn, target.deviceId, file)
            when {
                row == null -> writeTargets += FileWriteTargetBo(file, null)

                row.sessionId != existing?.id -> {
                    writeTargets += FileWriteTargetBo(file, requireNotNull(row.id) { "登记行缺少主键: ${file.path}" })
                    movedFrom += requireNotNull(row.sessionId) { "登记行缺少归属夜: ${file.path}" }
                }

                !basisChanged && row.contentHash == target.fileHashes[file.path] -> kept += row

                else -> writeTargets += FileWriteTargetBo(file, requireNotNull(row.id) { "登记行缺少主键: ${file.path}" })
            }
        }
        val agedOut = dbFiles.count { db -> incoming.none { it.path == db.relativePath } }
        return SessionFilePlanBo(writeTargets, kept, agedOut, movedFrom.distinct(), basisChanged, incomingStart)
    }

    /* 按路径查登记行;卡级 STR 登记行(不归属任何夜)不能被夜文件复用:夜文件与它同路径说明清单自相矛盾 */
    private fun sessionRowOf(conn: Connection, deviceId: Long, file: ParsedFile): SourceFileDomain? {
        val row = SourceFileService().findByPath(conn, deviceId, file.path)
        if (row != null && row.kind == FileKind.STR) {
            throw StoreException("夜文件与卡级 STR 登记同路径,拒绝导入: ${file.path}")
        }
        return row
    }

    /* 既有夜的已登记文件(新夜为空表) */
    private fun registeredFiles(conn: Connection, existing: SessionDomain?): List<SourceFileDomain> = if (existing == null) {
        emptyList()
    } else {
        SourceFileService().findBySession(conn, requireNotNull(existing.id) { "既有夜缺少主键" })
    }

    /* 夜起点:入卡文件与既有起点中的最早值。库内留存行的偏移都以它为基准,所以起点只前移不后移 */
    private fun sessionStart(plan: SessionFilePlanBo, existing: SessionDomain?): LocalDateTime? {
        val incoming = plan.writeTargets.mapNotNull { it.file.startedAt } + plan.keptFiles.mapNotNull { it.startedAt }
        return (incoming + listOfNotNull(existing?.startAt)).minOrNull()
    }

    /* 夜起点前移:已滚出卡外、无法重新解析的留存行按新旧起点之差整体平移(入卡文件随后重写) */
    private fun alignRetainedRows(conn: Connection, plan: SessionFilePlanBo, existing: SessionDomain?) {
        if (!plan.basisChanged || existing == null) {
            return
        }
        val previous = requireNotNull(existing.startAt) { "既有夜缺少起点: ${existing.sessionDate}" }
        val newStart = requireNotNull(plan.incomingStart) { "入卡文件缺少开始时刻" }
        val sessionId = requireNotNull(existing.id) { "既有夜缺少主键: ${existing.sessionDate}" }
        val shift = OffsetShiftParam(sessionId, Duration.between(newStart, previous).seconds)
        TrendSampleService().shiftOffsets(conn, shift)
        EventService().shiftOffsets(conn, shift)
    }

    /* 夜终点:本轮样本与事件覆盖的最晚时刻;有留存的旧数据时并入既有终点 */
    private fun spanEnd(target: ImportSessionTargetParam, plan: SessionFilePlanBo, existing: SessionDomain?): LocalDateTime? {
        var end: LocalDateTime? = null
        target.sessionInventory.trends.forEach { series ->
            end = later(end, seriesEnd(series))
        }
        target.sessionInventory.events.forEach { event ->
            end = later(end, event.occurredAt)
        }
        if (plan.keptFiles.isNotEmpty() || plan.agedOutCount > 0) {
            end = later(end, existing?.endAt)
        }
        return end
    }

    /* 夜行落库:已有夜更新核心列,新夜插入 */
    private fun persistSession(conn: Connection, existing: SessionDomain?, domain: SessionDomain): Long {
        val sessions = SessionService()
        if (existing == null) {
            return sessions.insert(conn, domain)
        }
        val id = requireNotNull(existing.id) { "既有夜缺少主键: ${existing.sessionDate}" }
        sessions.updateCore(conn, id, coreParamOf(domain))
        return id
    }

    /* 核心列载荷(与夜行同字段) */
    private fun coreParamOf(domain: SessionDomain): SessionCoreParam = SessionCoreParam(
        deviceId = domain.deviceId,
        sessionDate = domain.sessionDate,
        startAt = domain.startAt,
        endAt = domain.endAt,
        durationMinutes = domain.durationMinutes,
        utcOffset = domain.utcOffset,
        sourceHash = domain.sourceHash,
        importedAt = domain.importedAt,
    )

    /* 夜行构造 */
    private fun sessionDomain(target: ImportSessionTargetParam, startAt: LocalDateTime?, endAt: LocalDateTime?): SessionDomain =
        SessionDomain(
            id = null,
            deviceId = target.deviceId,
            sessionDate = target.sessionInventory.session.sessionDate,
            startAt = startAt,
            endAt = endAt,
            durationMinutes = durationMinutes(target, startAt, endAt),
            utcOffset = target.utcOffset,
            sourceHash = target.sourceHash,
            importedAt = target.importedAt,
        )

    /* 子数据写入:逐文件登记、归档与贡献重写,随后刷新汇总、设置与 STR 标签 */
    private fun writeChildren(conn: Connection, ctx: ImportContextBo) {
        ctx.plan.writeTargets.forEach { writeTarget ->
            writeFile(conn, ctx, writeTarget)
        }
        writeSummaryAndSettings(conn, ctx)
    }

    /* 单个文件:登记行落库、归档复制与数据贡献重写 */
    private fun writeFile(conn: Connection, ctx: ImportContextBo, writeTarget: FileWriteTargetBo) {
        val written = registerFile(conn, ctx, writeTarget)
        val bytes = card(ctx.target).readBytes(written.file.path).size.toLong()
        archive(ctx.target).copyWithCrc(written.file.path, archivePath(ctx.target, written.file), bytes)
        replaceLabels(conn, ctx, written.file.path)
        when (written.file.kind) {
            FileKind.EVE, FileKind.CSL -> writeEvents(conn, ctx, written)
            else -> writeTrends(conn, ctx, written)
        }
    }

    /* 登记行写入:复用已有行更新,否则插入;替换时先清旧贡献 */
    private fun registerFile(conn: Connection, ctx: ImportContextBo, writeTarget: FileWriteTargetBo): WrittenFile {
        val existingId = writeTarget.existingId
        if (existingId != null) {
            TrendSampleService().deleteByFile(conn, existingId)
            EventService().deleteByFile(conn, existingId)
        }
        val bytes = card(ctx.target).readBytes(writeTarget.file.path).size.toLong()
        val domain = fileDomain(ctx, writeTarget, bytes)
        val fileId =
            if (existingId != null) {
                SourceFileService().update(conn, domain)
                existingId
            } else {
                SourceFileService().insert(conn, domain)
            }
        return WrittenFile(writeTarget.file, fileId)
    }

    /* 登记行构造(内容哈希来自本轮指纹) */
    private fun fileDomain(ctx: ImportContextBo, writeTarget: FileWriteTargetBo, bytes: Long): SourceFileDomain {
        val file = writeTarget.file
        return SourceFileDomain(
            id = writeTarget.existingId,
            deviceId = ctx.target.deviceId,
            sessionId = ctx.sessionId,
            relativePath = file.path,
            kind = file.kind,
            contentHash = requireNotNull(ctx.target.fileHashes[file.path]) { "文件哈希缺失: ${file.path}" },
            startedAt = file.startedAt,
            recordCount = file.recordCount,
            sampleRateHz = sampleRateHz(ctx.target, file),
            channels = channelsOf(ctx.target, file),
            crcPresent = file.crcPresent,
            archivePath = archivePath(ctx.target, file),
            bytes = bytes,
            importedAt = ctx.target.importedAt,
        )
    }

    /* PLD 趋势样本落库(BRP/SAD 波形与血氧文件只登记不落样本) */
    private fun writeTrends(conn: Connection, ctx: ImportContextBo, written: WrittenFile) {
        if (written.file.kind != FileKind.PLD) {
            return
        }
        TrendSampleService().insertBatch(conn, ctx.sessionId, sampleRows(ctx, written))
    }

    /* 标注文件的事件落库:事件按标注文件窗口归属 */
    private fun writeEvents(conn: Connection, ctx: ImportContextBo, written: WrittenFile) {
        val attributed = ctx.target.sessionInventory.events.filter { attributionPath(ctx, it) == written.file.path }
        val rows =
            attributed.map { event ->
                EventDomain(
                    sessionId = ctx.sessionId,
                    fileId = written.fileId,
                    offsetSeconds = offsetSeconds(ctx, event.occurredAt),
                    durationSeconds = event.durationSeconds,
                    type = event.type,
                    rawJson = JsonText.obj("type" to event.type.name, "occurred_at" to event.occurredAt.toString()),
                )
            }
        EventService().insertBatch(conn, EventBatchParam(ctx.sessionId, written.fileId, rows))
    }

    /* 汇总、设置与 STR 记录的未识别标签刷新 */
    private fun writeSummaryAndSettings(conn: Connection, ctx: ImportContextBo) {
        val summary = DomainFactory.summaryDomain(ctx.sessionId, ctx.target.sessionInventory.summary)
        if (summary != null) {
            SummaryService().replace(conn, summary)
        }
        val setting = DomainFactory.settingDomain(ctx.sessionId, ctx.target.sessionInventory.settings)
        if (setting != null) {
            SettingService().replace(conn, setting)
        }
        replaceLabels(conn, ctx, STR_LABEL_SOURCE)
    }

    /* 指定来源的标签整组替换 */
    private fun replaceLabels(conn: Connection, ctx: ImportContextBo, sourcePath: String) {
        val service = UnknownLabelService()
        service.deleteBySource(conn, ctx.sessionId, sourcePath)
        val labels = ctx.target.sessionInventory.unknownLabels.filter { it.sourceFile == sourcePath }
        val source = LabelSourceParam(ctx.sessionId, sourcePath, ctx.target.importedAt)
        service.insertBatch(conn, DomainFactory.labelDomains(source, labels))
    }

    /* 导入结果:动作与该夜行数统计(分钟聚合由 ImportManager 统一重建) */
    private fun outcomeOf(conn: Connection, ctx: ImportContextBo): SessionOutcomeBo = SessionOutcomeBo(
        sessionDate = ctx.target.sessionInventory.session.sessionDate,
        action = ctx.action,
        sessionId = ctx.sessionId,
        sampleRows = TrendSampleService().countBySession(conn, ctx.sessionId),
        eventRows = EventService().countBySession(conn, ctx.sessionId, null),
        fileCount = ctx.target.sessionInventory.files.count { it.kind != FileKind.STR },
        movedFromSessions = ctx.plan.movedFromSessions,
    )

    /* 单文件的样本行:同起始时刻的通道序列按偏移合并成行 */
    private fun sampleRows(ctx: ImportContextBo, written: WrittenFile): List<TrendSampleDomain> {
        val sessionStart = requireNotNull(ctx.startAt) { "夜起点缺失: ${written.file.path}" }
        val series =
            ctx.target.sessionInventory.trends.filter {
                it.startedAt.equals(written.file.startedAt) && it.channel in TrendColumnCatalog.sampleColumns
            }
        val byOffset = TreeMap<Long, MutableMap<TrendChannel, Double>>()
        series.forEach { channelSeries -> collectSeries(sessionStart, channelSeries, byOffset) }
        return byOffset.map { (offset, channels) -> sampleRow(written.fileId, offset, channels) }
    }

    /* 单通道序列收集到偏移表 */
    private fun collectSeries(
        sessionStart: LocalDateTime,
        series: TrendSeries,
        byOffset: TreeMap<Long, MutableMap<TrendChannel, Double>>,
    ) {
        val base = Duration.between(sessionStart, series.startedAt).toMillis() / MILLIS_PER_SECOND
        series.samples.forEachIndexed { index, value ->
            val offset = Math.round(base + index * series.sampleIntervalSeconds)
            byOffset.getOrPut(offset) { LinkedHashMap() }[series.channel] = value
        }
    }

    /* 偏移表的一行样本 */
    private fun sampleRow(fileId: Long, offset: Long, channels: Map<TrendChannel, Double>): TrendSampleDomain = TrendSampleDomain(
        fileId = fileId,
        offsetSeconds = offset,
        leak = channels[TrendChannel.LEAK],
        tidalVolume = channels[TrendChannel.TIDAL_VOLUME],
        minuteVentilation = channels[TrendChannel.MINUTE_VENTILATION],
        respiratoryRate = channels[TrendChannel.RESPIRATORY_RATE],
        ipap = channels[TrendChannel.IPAP],
        epap = channels[TrendChannel.EPAP],
        therapyPressure = channels[TrendChannel.THERAPY_PRESSURE],
        snoreIndex = channels[TrendChannel.SNORE_INDEX],
        flowLimitation = channels[TrendChannel.FLOW_LIMITATION],
        maskPressure = channels[TrendChannel.MASK_PRESSURE],
    )

    /* 事件归属的标注文件路径:开始时刻不晚于事件时刻的最近标注文件(含留存文件,避免留存窗口内事件被错挂到重写文件);
     * 缺失锚点(事件早于全部标注文件)时回退最早的一个 */
    private fun attributionPath(ctx: ImportContextBo, event: RespiratoryEvent): String? {
        val candidates = annotationCandidates(ctx)
        if (candidates.isEmpty()) {
            return null
        }
        val anchored = candidates.lastOrNull { it.startedAt != null && !it.startedAt.isAfter(event.occurredAt) }
        return (anchored ?: candidates.first()).path
    }

    /* 本轮该夜全部标注文件(重写 + 留存),按开始时刻升序 */
    private fun annotationCandidates(ctx: ImportContextBo): List<AnnotationCandidate> {
        val rewritten =
            ctx.plan.writeTargets
                .filter { it.file.kind == FileKind.EVE || it.file.kind == FileKind.CSL }
                .map { AnnotationCandidate(it.file.startedAt, it.file.path) }
        val kept =
            ctx.plan.keptFiles
                .filter { it.kind == FileKind.EVE || it.kind == FileKind.CSL }
                .map { AnnotationCandidate(it.startedAt, it.relativePath) }
        return (rewritten + kept).sortedWith(compareBy({ it.startedAt == null }, { it.startedAt }))
    }

    /* 事件的夜内偏移(秒) */
    private fun offsetSeconds(ctx: ImportContextBo, occurredAt: LocalDateTime): Long {
        val sessionStart = requireNotNull(ctx.startAt) { "夜起点缺失,无法定位事件: $occurredAt" }
        return Math.round(Duration.between(sessionStart, occurredAt).toMillis() / MILLIS_PER_SECOND)
    }

    /* 使用时长:优先戴面罩时长,缺汇总时用数据跨度 */
    private fun durationMinutes(target: ImportSessionTargetParam, startAt: LocalDateTime?, endAt: LocalDateTime?): Double? {
        val maskOn = target.sessionInventory.summary?.maskOnMinutes
        if (maskOn != null) {
            return maskOn
        }
        if (startAt == null || endAt == null) {
            return null
        }
        return Duration.between(startAt, endAt).toSeconds() / SECONDS_PER_MINUTE
    }

    /* 采样率:该文件首个趋势序列的间隔换算 */
    private fun sampleRateHz(target: ImportSessionTargetParam, file: ParsedFile): Double? {
        val series = target.sessionInventory.trends.firstOrNull { it.startedAt.equals(file.startedAt) } ?: return null
        if (series.sampleIntervalSeconds <= 0.0) {
            return null
        }
        return SECONDS_PER_SAMPLE_UNIT / series.sampleIntervalSeconds
    }

    /* 登记行的通道清单:该文件参与装配的通道名(逗号分隔) */
    private fun channelsOf(target: ImportSessionTargetParam, file: ParsedFile): String? {
        val names =
            target.sessionInventory.trends
                .filter { it.startedAt.equals(file.startedAt) }
                .map { it.channel.name }
                .distinct()
        return names.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    /* 归档相对路径:<序列号>/<治疗日>/<文件名> */
    private fun archivePath(target: ImportSessionTargetParam, file: ParsedFile): String =
        "${target.serial}/${target.sessionInventory.session.sessionDate}/" + file.path.substringAfterLast('/')

    private fun card(target: ImportSessionTargetParam) = CardFileWrapper(target.cardRoot)

    private fun archive(target: ImportSessionTargetParam) = ArchiveWriterWrapper(target.cardRoot, target.archiveDir)

    /* 序列覆盖终点:起点加样本数乘间隔 */
    private fun seriesEnd(series: TrendSeries): LocalDateTime {
        val nanos = Math.round(series.samples.size * series.sampleIntervalSeconds * NANOS_PER_MILLI)
        return series.startedAt.plusNanos(nanos)
    }

    /* 可空时刻取较晚者 */
    private fun later(a: LocalDateTime?, b: LocalDateTime?): LocalDateTime? = when {
        a == null -> b
        b == null -> a
        b.isAfter(a) -> b
        else -> a
    }

    /* 已写入的文件与其登记主键 */
    private data class WrittenFile(val file: ParsedFile, val fileId: Long)

    /* 事件归属候选:标注文件的时刻与路径 */
    private data class AnnotationCandidate(val startedAt: LocalDateTime?, val path: String)

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0

        const val SECONDS_PER_MINUTE = 60.0

        const val NANOS_PER_MILLI = 1_000_000.0

        /* 采样率换算:赫兹 = 1 秒 / 采样间隔秒 */
        const val SECONDS_PER_SAMPLE_UNIT = 1.0

        /* STR 记录来源的标签在库内的来源路径 */
        const val STR_LABEL_SOURCE = "STR.edf"
    }
}
