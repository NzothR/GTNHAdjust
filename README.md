# GTNH Adjust

当前开发基线为 GTNH 2.9.2。

## YSMU × GTNRLib 第一人称手臂

使用 YSMU 自定义模型时，GTNRLib 的第一人称持物动画会渲染该模型的手臂。未选择模型或关闭 YSMU 自定义手臂时，沿用 GTNRLib 的原有渲染。

这个功能只在客户端加载，适用于 YSMU 3.1、GTNRLib 0.1.40 和 UniMixins 0.3.1。客户端首次匹配这些模组时，会生成 `config/gtnhadjust-features.properties`，其中 `ysmuAnimatedArms` 默认开启。设为 `false` 并重启客户端即可同时停用两个注入。服务端无需安装 GTNH Adjust 来启用此功能。

构建使用 GTNR 0.1.64 发布中的 `gtneverreset-0.1.64-dev.jar` 和 `gtnrlib-0.1.40-dev.jar`，以及 GTNH 2.9.2 开发实例中的 `ysmu-3.1.jar`，均放在 `ref/libs/`。

## BetterQuesting 无线 AE 任务检索

打开任务详情页，手动点击「检索AE网络/交付」。有电、已绑定、在可用范围内且拥有提取权限的无线终端可连接 AE 网络。检索任务读取库存，消耗型任务提取匹配物品。GT 能识别的装满流体的容器可按每个容器的容量折算网络中的流体。独立服务端直接读取矿物词典注册项，通配条目会匹配 AE 库存中实际存在的物品变体。普通背包检索仍按 BetterQuesting 的规则执行。

支持 GTNH 2.9.2 中的 BetterQuesting 3.8.94-GTNH（含 Standard Expansion）、AE2 rv3-beta-1104-GTNH 和 GregTech 5.09.54.277。联机时客户端和服务端均需安装 GTNH Adjust，并在 `config/gtnhadjust-features.properties` 中使用相同的 `questAeRetrieval` 设置。它默认开启，修改后重启对应端。需要查询无线连接和提取诊断时，可在服务端配置 `questAeDebug=true` 并重启，默认关闭。

新增编译依赖来自 GTNH 2.9.2 开发实例，版本见 `dependencies.gradle`，JAR 放在 `ref/libs/`。

## GTNR 样板与跨配方总成

`gtnrVirtualTools` 扩展电路、模具、刀具、模头和透镜目录，也包含 TST 白矮星锭模具。开启终端的「保留不消耗物品」后，NEI 导入会保留全部 NC 物品。新样板保存目录内外的 NC 身份，编码时从 ME 原料请求中移除这些项目。目录外工具需要实物或同网 PH 编程器可以提供对应电路，旧样板继续沿用原有格式。TST 恒星冶炼的特殊槽模具沿用机器本身的检查。

兼容 GTNH 2.9.2 的 GTNR 0.1.64、GregTech 5.09.54.277 和 AE2 rv3-beta-1104-GTNH。TST 和 Programmable Hatches 存在时启用对应目录和电路支持。

## GTNR 二合一无线终端

`quickTerminal` 在 NEI 使用 GTNR 的 Shift 或 Alt 编码快捷操作时自动编码并上传，按去除颜色与样式代码的接口名匹配。需要开启 GTNR 的 NEI 自动填入接口搜索。找不到可写的目标时，编码后的样板留在终端。导入和编辑时保留加工样板的配方池，同时保存接口面板的本地偏好，刷新 NEI 背后的库存与可合成状态。

`patternDeduplication` 按产物种类和 NBT 的集合检查重复样板，忽略产物顺序与数量。它随 `quickTerminal` 使用。兼容 GTNR 0.1.64、AE2 rv3-beta-1104-GTNH、GregTech 5.09.54.277 和 NEI 2.8.176-GTNH。

GTNR 0.1.64 已修复直接打开无线二合一接口终端时的崩溃。

`terminalNeiCraftShortcut` 修复 GTNL 的 NEI Alt+中键下单。GTNR 无线二合一终端的合成页和接口页都用当前终端所在的物品栏或饰品槽打开 AE 合成数量界面。适用于 GTNR 0.1.64、AE2 rv3-beta-1104-GTNH 和 GTNL `0.2.7-dev.dev-290.930.1+38b693dd`、`0.2.7-dev.dev-290.933.1+43512b72`。开关默认开启，由服务端处理，修改后需重启。

## NEI 材料查看与机器书签

`terminalNeiAlwaysShowPresence` 在通过 GTNR 终端查看配方时，把库存和缺失标记放到材料右上角，可合成样板标记放在左上角，给底部数量留出空间。需要 NEI 2.8.176-GTNH 和 NotEnoughEnergistics 1.8.0。`terminalSmartIngredients` 在启用 `quickTerminal` 后按收藏、电路和 AE 网络可用状态优先选择实际可用的配方材料。

`bookmarkMachineGroups` 在 NEI 书签组左侧竖线上按 **V**，按实际结构的水平短边、长边、高度和名称排序，无法测量的主机单独成组。按 **Shift+V** 按共同配方池建组，同一主机可进入多个组。需要 NEI 2.8.176-GTNH 和 GregTech 5.09.54.277。

以上开关都在 `config/gtnhadjust-features.properties`，默认开启，修改后重启。联机时样板和二合一终端功能需两端按同一设置启用，NEI 显示、材料优选和书签功能按客户端配置生效。`terminalDebug` 与 `debug` 可分别打开终端和工具／结构诊断，默认关闭。

## GTNR 无用之杖

`offhandPickupFix` 默认开启。收集物品时只合并或填入常规物品栏的 36 格，副手槽保持原样。常规物品栏满时沿用 GTNR 的溢出处理。适用于 GTNH 2.9.2 的 GTNR 0.1.64 和 Backhand 1.8.18，联机时由服务端处理。修改开关后需重启对应端。

## 指定 NEI 页面

`hideGtnlShimmerRecipes` 隐藏 GTNL 微光嬗变页面，`hideGtnrDisassemblerRecipes` 隐藏 GTNR 拆解机页面。两个开关可分别设置，只拦截客户端 NEI 显示处理器，实际配方和加工规则照常生效。兼容 GTNH 2.9.2 的 NEI 2.8.176-GTNH、GregTech 5.09.54.277、GTNR 0.1.64 和 GTNL `0.2.7-dev.dev-290.930.1+38b693dd`。

## 作物机器

`cropBreeder` 调整 GTNR 大型作物杂交机。杂交等级 1–5 的最低供电依次为 ULV、LV、MV、HV、EV，基础耗电为每并行 8 EU/t，每升两级供电电压并行上限翻倍。新归档和杂交产出使用已分析的 31/31/31 属性，已有档案保留原值。兼容 GTNR 0.1.64 与 CropsNH 2.0.142。

`steamGreenhouse` 启用 GTNL 蒸汽温室的容量设置。`config/gtnhadjust.cfg` 的 `gtnl.steamGreenhouseMaxSeeds` 接受 1–64，默认 64。实际容量以服务端配置为准，客户端种子插入槽和剩余容量使用同步值。兼容 GTNL `0.2.7-dev.dev-290.930.1+38b693dd` 与 CropsNH 2.0.142。

四个开关都在 `config/gtnhadjust-features.properties`，默认开启。修改 NEI 开关需重启客户端，修改机器开关需两端使用相同设置并重启，单独修改温室容量只需重启服务端。

## 更好的多方块机器全息投影仪

用一个原版多方块机器全息投影仪无序合成，新道具沿用原版纹理。对空右键打开原版信道编辑界面。左侧单选背包里的主机，再点右侧的信道，把信道名和默认值填到输入框。有结构等级且没有子信道时使用 `xy_build_size`。点击中间的「添加」应用值。再次点击所选主机可取消选择。 背包里没有所选主机时，潜行右键已有主机可直接施工，例如放下背包中最后一个该型号的主机后。

选中主机后，用准星指向默认 16 格内的方块。锚点吸附到命中面上最近的网格角，并自动选在朝向玩家的那一侧。虚影只渲染外露且朝向玩家的面，并保留外框。**R** 水平旋转结构，保持锚点在玩家近侧的同一边。**Shift+R** 切换左右锚点，默认左下。**Ctrl+R** 绕主机正面轴旋转，每次转 90° 并交替使用上、下边锚点。**Alt+R** 以主机坐标系左右镜像。同一轮选择内保留旋转、镜像和锚点设置，取消选择或换选主机时恢复默认。固定虚影保留固定时的朝向。右键固定虚影，数量受同类主机库存限制。最后一个可用主机被固定虚影预留后，自动取消选择，已固定的虚影仍可施工，也可以再选另一种主机继续固定。固定虚影只保存在玩家会话内，退出后清空。占用实际施工位置的方块会标红，移走遮挡或换成可接受的方块或舱室后自动消除标记。施工报错会给出坐标，并区分占用、权限、区块加载和高度问题。手持更好的投影仪时，世界内中键只用于清除准星命中的固定虚影。完工后自动清除对应虚影。固定虚影施工只处理仍在队列中的投影。潜行长按右键空气施工。生存搭建从下往上，创造模式一次使用原版构建流程完成。

「持续搭建」默认关闭。开启后，生存施工在开始前检查本维度全部固定虚影的材料与实际放置点，检查通过后可松开右键。预检和施工遇到缺料时会在聊天栏列出材料，普通输入、输出、能源和维修舱室不单独列名。左侧未选结构时也可潜行右键已放置主机启动，开启「等级方块替换」时会同时持续处理换级。替换默认开启。原有信道仍可手动填写，比如 `show_error` 用于右键已有主机显示放错的方块。

「拆除模式」默认关闭，旧 `dismantle=1` 也可启用。潜行右键已有主机后按从上到下的层顺序拆除。开启持续搭建时可自动继续拆除。生存施工的普通材料先取背包，再取无线 AE。流体源先取 AE，再取兼容容器。回收流体也先送 AE，剩余部分装入背包容器，再清除未接收的流体。无线访问使用已注册的 AE 终端处理器，包括 GTNR 二合一无线终端。

搭建与拆除共用 `config/gtnhadjust.cfg` 的 `projector` 设置。默认每批 1 层、1024 个方块，间隔 20 tick。所有已固定结构在同一批次施工，每个结构分别使用完整的层数与方块上限。每批选中的层先放普通方块再放流体，拆除时先移走流体。信道 `xy_build_layers`、`xy_build_blocks` 和 `xy_build_interval` 可分别覆盖这三个值。瞄准距离由两端的 `projector.previewReach` 设置，默认 16 格，范围 1–64，可用 `xy_preview_reach` 信道覆盖。配置修改后重启。`betterProjector` 在 `config/gtnhadjust-features.properties` 默认开启，联机需两端安装同版本并重启。

当前目标为 GTNH 2.9.2、StructureLib 1.4.47 和 GregTech 5.09.54.277。新放置流程读取使用 StructureLib 结构定义的 GT 多方块主机，也支持经 GregTech `StructureWrapper` 构造的机器，例如 Matter Manipulator 0.1.77-GTNH 的量子上行链路。无法读取放置定义的机器可取消选择后使用已有主机上的原版投影仪交互。
