# ResMed S10 SD 卡数据格式笔记(格式事实底册)

> 用途:somnipap-resmed 模块实现的参考底册。本文只记录格式事实(文件命名、类型含义、精度、保留策略等,不受版权保护),不引用任何 GPL 项目的代码与文档正文。实现时一律以真实 SD 卡文件实测为准。

## 1. 根目录结构

| 条目 | 内容 | 说明 |
|---|---|---|
| `STR.edf` | 每日汇总,全卡唯一 | 保留 **365 天** |
| `Identification.tgt` | 设备标识(序列号、型号) | AirSense 11 起改用 `Identification.json` |
| `Identification.crc` | 设备标识文件的 CRC 校验 | 实测卡上**没有 `STR.crc`** |
| `Journal.dat` | 设备日志 | 结构待实测 |
| `DATALOG/` | 按日期目录存放的分夜数据 | 见第 2 节 |
| `SETTINGS/` | 设备设置目录 | 内容待实测 |

## 2. DATALOG 文件类型

文件命名:`yyyymmdd_hhmmss_类型.edf`,每类附同名 `.crc` 校验文件。

| 类型 | 内容 | 采样精度 | 卡上保留 |
|---|---|---|---|
| STR | 每日汇总:AHI/AI/HI,漏气与压力的 50%/95% 分位与最大值,潮气量/分钟通气量统计,治疗模式与全部设置、EPR | 每天 1 条,按正午切分 | 公开资料称 **365 天** |
| PLD | 低分辨率趋势:漏气、潮气量、分钟通气量、呼吸率、IPAP/EPAP/治疗压力、鼾声指数、流量受限、面罩压力 | **2 秒** | 公开资料称 **30 天** |
| BRP | 高分辨率波形:流量 + 面罩压力 | **25 Hz** | 公开资料称 **7 天** |
| SAD | 血氧饱和度与脉率(需外接血氧仪) | 1 Hz | 与 PLD/BRP 相同的文件覆盖范围(实测) |
| EVE | 呼吸事件标注:阻塞型/中枢型呼吸暂停、低通气、未分类呼吸暂停(`Apnea`) | 逐事件 | — |
| CSL | 陈-施呼吸周期标注 | 逐周期 | — |

> **保留期实测**:2026-12 对一台 AirSense 10 系列设备的自有卡普查发现,卡上约 347 个治疗日里,PLD、BRP、SAD 的文件覆盖了全部有数据的治疗夜,没有观察到公开资料所说的 7 天 / 30 天滚动清除,原因未查明。稳妥的做法仍然是定期读卡导入。

**各文件的信号标签**(2026-12 自有卡头部实测,按文件内顺序):

- **PLD**(记录时长 60 秒;前九个信号每记录 30 个样本):`MaskPress.2s`、`Press.2s`、`EprPress.2s`、`Leak.2s`、`RespRate.2s`、`TidVol.2s`、`MinVent.2s`、`Snore.2s`、`FlowLim.2s`,末位 `Crc16`(每记录 1 个样本)。
- **BRP**(记录时长 60 秒):`Flow.40ms`、`Press.40ms`(各每记录 1500 个样本),末位 `Crc16`。
- **SAD**(记录时长 60 秒):`Pulse.1s`、`SpO2.1s`(各每记录 60 个样本),末位 `Crc16`。
- **EVE、CSL**(EDF+D,记录时长 0):信号只有标注通道 `EDF Annotations`(首位)与 `Crc16`。
- **STR**(普通 EDF,记录时长 86400 秒,每天一条记录):80 个信号,按文件内顺序:

  ```text
   0 Date            1 MaskOn          2 MaskOff         3 MaskEvents      4 Duration
   5 OnDuration      6 PatientHours    7 Mode            8 S.RampEnable    9 S.RampTime
  10 S.C.StartPress 11 S.C.Press     12 S.EPR.ClinEnable 13 S.EPR.EPREnable 14 S.EPR.Level
  15 S.EPR.EPRType 16 S.AS.Comfort   17 S.AS.StartPress 18 S.AS.MaxPress  19 S.AS.MinPress
  20 S.SmartStart   21 S.PtAccess    22 S.ABFilter     23 S.Mask         24 S.Tube
  25 S.ClimateControl 26 S.HumEnable 27 S.HumLevel     28 S.TempEnable    29 S.Temp
  30 HeatedTube     31 Humidifier    32 BlowPress.95   33 BlowPress.5    34 Flow.95
  35 Flow.5         36 BlowFlow.50   37 AmbHumidity.50 38 HumTemp.50     39 HTubeTemp.50
  40 HTubePow.50    41 HumPow.50     42 SpO2.50        43 SpO2.95        44 SpO2.Max
  45 SpO2Thresh     46 MaskPress.50  47 MaskPress.95   48 MaskPress.Max  49 TgtIPAP.50
  50 TgtIPAP.95     51 TgtIPAP.Max   52 TgtEPAP.50     53 TgtEPAP.95     54 TgtEPAP.Max
  55 Leak.50        56 Leak.95       57 Leak.70        58 Leak.Max       59 MinVent.50
  60 MinVent.95     61 MinVent.Max   62 RespRate.50    63 RespRate.95    64 RespRate.Max
  65 TidVol.50      66 TidVol.95     67 TidVol.Max     68 AHI            69 HI
  70 AI             71 OAI           72 CAI            73 UAI            74 CSR
  75 Fault.Device   76 Fault.Alarm   77 Fault.Humidifier 78 Fault.HeatedTube 79 Crc16
  ```

  STR 单位与量程要点:`MaskOn`、`MaskOff` 每记录 10 个样本;`Date` 是距 1970-01-01 的天数;压力类(`S.C.StartPress`、`S.C.Press`、`S.AS.*`)量程 4..20 ↔ 200..1000;指数类(`AHI`、`HI`、`AI`、`OAI`、`CAI`、`UAI`)量程 0..240 ↔ 0..2400;漏气统计量程 0..2 ↔ 0..100;潮气量统计量程 0..4 ↔ 0..200;`S.Temp`、`HumTemp.50`、`HTubeTemp.50` 的单位是 UTF-8 的 `°C`。

**标注文本**(自有卡全卡普查):每条标注记录首条是时间基准标注(读取层按惯例不列为事件);事件文本只有四种——`Obstructive Apnea`、`Central Apnea`、`Hypopnea`、`Apnea`,外加每个文件一条 `Recording starts`。`Hypopnea` 的时长字段恒为 0,其余三种带正的时长。实测卡上 CSL 文件里只有 `Recording starts`(未记录到陈-施周期)。

> 注意:S8 及更早机型的 `.lp/.dlf/.crs/.plt/.evt/.itu/.sdp/.slp` 专有格式与 S9/S10 无关;S9 起全线改用 EDF/EDF+,S10 延续。

## 3. EDF 格式要点

- S10 的数据文件属 EDF/EDF+ 家族,16 位小端样本,**主头与信号子头的字段位置都与标准 EDF 相同**。方言在内容上:保留区(192–235)对数据文件写 `EDF`、对标注文件写 `EDF+D`;记录数为 `-1` 表示只有文件头的零记录文件;标注文件的记录时长为 0;个别单位字段用 UTF-8。字段位置全表见 3.1。
- EDF 头部:256 字节主头 + 每信号 256 字节的子头区。注意子头区**按字段优先**排布:先依次写所有信号的标签(每信号 16 字节),再写所有信号的换能器(80 字节)、单位(8 字节)、物理量程(8+8)、数字量程(8+8)、预滤波(80)、每记录采样数(8)、保留(32);数据为 16 位小端整数按记录交错组织;EDF+ 支持标注通道。
- ResMed 的私有约定集中在语义层:
  - 录制标识字段内嵌设备序列号(`SRN=...`);
  - 信号标签不随设备界面语言本地化:实测设备的界面是中文,信号标签仍然全是英文,全卡一致;
  - 没有同名信号,无需消歧;压力类信号靠文件类型与标签区分(PLD 的 `Press.2s`、BRP 的 `Press.40ms`、STR 的 `TgtIPAP.*`);
  - 治疗日按**正午切分**(正午到次日正午为一天)。
- 结构与语义事实(2026-12 自有卡实测):
  - 文件头起始时刻比文件名时间戳晚 0 到 4 秒;归夜与目录归属按文件名时间戳。
  - 设备在正午(治疗日分界)另起一组数据文件:跨正午的连续使用会被切开,正午之后的部分归到新的治疗日,设备自己的逐日汇总也这样计。同一会话的 BRP 文件可能比 PLD 多一个记录(60 秒)。
  - 录制字段形如 `Startdate <dd-MMM-yyyy> X X X SRN=<序列号>  MID=<数>  VID=<数>`(段间两个空格);患者字段形如 `X X X X <4 字符> <4 字符>`,后两段每个文件都不同。
  - 卡根目录没有 `STR.crc`(其余文件都有同名 `.crc`)。
  - 数字值 −1 表示"无":无使用的治疗日 STR 记录几乎全是 −1;`MaskOn`、`MaskOff` 的空闲槽位是 −1;SAD 里大量样本是 −1。PLD 里也有极少量越界样本,样本位置必须保留(删掉元素会使其后样本的偏移错位)。
  - STR 的 `Date` 信号是距 1970-01-01 的天数,实测与记录日期逐条吻合,可用于定位记录所属治疗日。
  - 统计后缀:`.50` 是中位数,`.95` 是 95 分位,`.70` 是 70 分位,三者都与 PLD 样本逐一核对过;`.Max` 与样本的直接最大值不吻合,设备另有算法,实测与样本的 99.5 分位接近。
  - PLD 的 `Leak.2s`:实测大部分样本为 0(正常呼吸时也是 0);STR 的 `Leak.95` 与当日样本的 95 分位吻合。
  - STR 统计与 PLD 信号的对应:`TgtIPAP.*` 对应 PLD 的 `Press.2s`,`MaskPress.*` 对应 `MaskPress.2s`,`TgtEPAP.50` 对应 `EprPress.2s`。
  - 使用时长:`MaskOn`、`MaskOff` 是每段使用的起止时刻,单位是距当日正午的分钟数(各 10 个槽位,按段一一对应);`MaskEvents` 等于段数的两倍(戴上面罩与摘下各计一次);`Duration` 等于各段(摘下 − 戴上)之和,实测逐日成立。
  - 指标关系:`AI` 等于 `OAI + CAI + UAI`,`AHI` 等于 `AI + HI`;`Apnea` 标注的条数与 `UAI × 使用小时数`取整吻合,即未分类呼吸暂停;用标注事件数除以使用时长重算的 AHI、AI、HI,与 STR 的值相差不超过 0.1。
  - 原生单位(适配层负责换算):漏气 L/s,潮气量 L,流量受限 0 到 1,压力 cmH2O,通气 L/min,呼吸率次/分。
  - 治疗模式与 EPR 类型是设备代码(`Mode`、`S.EPR.EPRType`):实测卡上有使用的治疗日两个代码都是 1,项目方用自有数据确认代码 1 分别是全自动正压通气、全部时间;其余代码未确认,适配层查不到时按空处理。

## 3.1 实现层要点(自研读取层,2026-12 按自有卡实测)

> `somnipap-edf` 按字节自行解析 EDF/EDF+,不依赖第三方库;只读 EDF 与 EDF+(连续、不连续),不读 BDF。以下是读取层的约定与对应的格式事实。

主头字段位置(与标准 EDF 相同):

| 字段 | 字节位置 | 说明 |
|---|---|---|
| 版本号 | 0–7 | `0` 加 7 个空格 |
| 患者字段 | 8–87 | 80 字节;实测为四个占位 `X` 后接两个 4 字符记号,按 EDF+ 拆分后姓名即占位 `X`,两个记号都归附加信息 |
| 录制字段 | 88–167 | 80 字节,以 `Startdate` 开头 |
| 起始日期 | 168–175 | `dd.mm.yy`,两位年份大于 84 归 20 世纪,其余归 21 世纪 |
| 起始时间 | 176–183 | `hh.mm.ss`,设备本地时间 |
| 头部大小 | 184–191 | 等于 256 ×(信号数 + 1) |
| 保留区 | 192–235 | 44 字节;S10 在开头写类型标记:数据文件为 `EDF`(标准 EDF 此处为空白),标注文件为 `EDF+D`(EDF+ 的不连续标记) |
| 记录数 | 236–243 | 8 字节,数字左对齐、空格补位;`-1` 表示只有文件头的零记录文件 |
| 记录时长 | 244–251 | 秒;实测数据文件为 `60.00`,`STR.edf` 为 `86400.00`,EVE/CSL 为 `0.00` |
| 信号数 | 252–255 | 含 EDF+ 标注通道 |

- 文本字段按 UTF-8 解码并去掉首尾空白,不要求可打印 ASCII。实测 STR.edf 有三个信号的单位是 `°C`(UTF-8 两个字节);非法字节按 U+FFFD 读出。
- EDF+ 的判定:类型标记以 `EDF+C` 或 `EDF+D` 开头,且必须含标签为 `EDF Annotations` 的信号,位置不限。实测 EVE/CSL 把标注通道放在首位,其后跟一个数据信号 `Crc16`。
- 标注记录按 TAL 语法组织:每条记录首条是时间基准标注(`+0\x14\x14\x00`),不进入标注清单;其后每条形如 `+起始\x15时长\x14文本\x14\x00`(示例为合成值,如 `+3600\x1510\x14Obstructive Apnea\x14\x00`),起始与时长以秒为单位、相对录制起点,时长省略时为 `+起始\x14文本\x14\x00`;记录以 0x00 结尾,其后是 0x00 填充。记录的首条标注带时长或带文本(不是时间基准标注)时,文件不合式,拒收。
- 记录数为 `-1` 时按零记录处理(实测卡上有 64 个这样的文件,只有文件头、没有数据记录)。
- 样本的数字值落在 [digitalMin, digitalMax] 之内按量程线性换算,越界读出 NaN,由上层按缺失处理。实测数字值 `-1` 表示"无"。
- 数字字段不限定对齐方式,去掉首尾空白后解析;NaN、无穷这类非有限值不合式(头部的记录时长与量程、标注的起始与时长同此)。
- 打开文件时校验布局:版本号去掉首尾空白后须为 `0`;信号数至少为 1;头部大小等于 256 ×(信号数 + 1);记录时长非负;数字量程上限大于下限;有数据记录时单条记录须占字节;数据区不足一条记录、EDF+ 缺少标注通道时拒收。

## 4. 数据获取通道

- **SD 卡是唯一离线全量数据来源**(含 25 Hz 波形);myAir 只显示摘要,且 ResMed 未向第三方开放官方 API;AirView 面向临床机构。
- 设备蜂窝模块只向 ResMed 云上传,第三方不可接入。

## 5. 来源

1. Apnea Board wiki「S9 Data Format」条目(SleepyHead/OSCAR 作者 Mark Watkins 撰写):目录结构、文件类型、保留策略。
2. OSCAR 官网(sleepfiles.com/OSCAR)与 GitLab 仓库文件类型清单:仅核对文件类型存在性,未引用代码与正文。
3. 社区卡片目录资料(cpapdata.com/learn/resmed-sd-card-files)。
4. 2026-11-30 项目立项调研(内部)。
5. 2026-12 自有卡头部普查(一台 AirSense 10 系列设备,约 347 个治疗日、5393 个数据文件;只记录格式与标签,不含任何个人数据)。
6. 2026-12 项目方用自有数据确认的治疗设置对照(一台设备、一个治疗日;只记录代码与设置项的对应,不含任何个人数据)。
7. 2026-12 用一个独立工具对同一张卡的详细数据导出做的对照(13 个治疗日;只把导出的数值当对照,未参考其源码与文档):呼吸事件 160 条逐条一致(类型、时刻、时长),压力、EPAP、流量受限的 2 秒样本约 54 万个全部一致,用样本重算的逐日分位数与该工具的概要一致。复跑入口见 `AGENTS.md`。

## 6. 待实测确认项

- [ ] `Mode` 与 `S.EPR.EPRType` 在代码 1 以外的取值含义
- [ ] PLD `Leak.2s` 的确切含义(实测大部分样本为 0,疑为超出排气孔预期漏气的部分)
- [ ] 潮气量、分钟通气量、呼吸率、鼾声的外部对照(目前只有卡内自洽核对)
- [ ] 治疗设置其余信号的对应关系(都只有一个数据点,待第二个数据点确认):数值与项目方提供的同日设备设置吻合的有 `S.Temp`(温度)、`S.HumLevel`(湿度档位)、`S.AS.StartPress`(清单里的"压力上升");`S.HumEnable`、`S.TempEnable`、`S.SmartStart`、`S.ABFilter`、`S.Mask`、`S.ClimateControl` 的取值与同日的开关状态不矛盾,代码含义未确认;Essentials 与 Response 两项没有找到对应信号
- [ ] `.Max` 统计的算法
- [ ] `.crc` 文件与 `Crc16` 信号的算法与覆盖范围
- [ ] PLD 的 `Press`、`MaskPress`、`EprPress` 与设备屏幕上"治疗压力"的对应关系
- [ ] `MaskEvents`、`OnDuration`、`PatientHours` 的含义;`MID`、`VID` 两个代码的含义
- [ ] 公开资料所称保留期与实测不符的原因
- [ ] `Journal.dat` 与 `SETTINGS/` 各文件的结构
- [ ] 自动压力以外的模式下 `S.AS.MinPress`、`S.AS.MaxPress` 是否仍是生效的上下限;`S.EPR.EPREnable` 等于 1 是否即启用
- [ ] 其他模式、其他型号、其他固件的 STR 标签集是否相同
