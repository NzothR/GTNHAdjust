# GTNH Adjust

当前开发基线为 GTNH 2.9.2。

## YSMU × GTNRLib 第一人称手臂

使用 YSMU 自定义模型时，GTNRLib 的第一人称持物动画会渲染该模型的手臂。未选择模型或关闭 YSMU 自定义手臂时，沿用 GTNRLib 的原有渲染。

这个功能只在客户端加载，适用于 YSMU 3.1、GTNRLib 0.1.39 和 UniMixins 0.3.1。客户端首次匹配这些模组时，会生成 `config/gtnhadjust-features.properties`，其中 `ysmuAnimatedArms` 默认开启。设为 `false` 并重启客户端即可同时停用两个注入。服务端无需安装 GTNH Adjust 来启用此功能。

构建所用的 GTNRLib 和 YSMU JAR 取自 GTNH 2.9.2 开发实例，分别放在 `ref/libs/gtnrlib-0.1.39.jar` 和 `ref/libs/ysmu-3.1.jar`。

## BetterQuesting 无线 AE 任务检索

打开任务详情页，手动点击「检索AE网络/交付」。有电、已绑定、在可用范围内且拥有提取权限的无线终端可连接 AE 网络。检索任务读取库存，消耗型任务提取匹配物品。GT 能识别的装满流体的容器可按每个容器的容量折算网络中的流体。普通背包检索仍按 BetterQuesting 的规则执行。

支持 GTNH 2.9.2 中的 BetterQuesting 3.8.94-GTNH（含 Standard Expansion）、AE2 rv3-beta-1104-GTNH 和 GregTech 5.09.54.277。联机时客户端和服务端均需安装 GTNH Adjust，并在 `config/gtnhadjust-features.properties` 中使用相同的 `questAeRetrieval` 设置。它默认开启，修改后重启对应端。需要查询无线连接和提取诊断时，可在服务端配置 `questAeDebug=true` 并重启，默认关闭。

新增编译依赖来自 GTNH 2.9.2 开发实例，版本见 `dependencies.gradle`，JAR 放在 `ref/libs/`。
