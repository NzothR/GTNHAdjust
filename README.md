# GTNH Adjust

当前开发基线为 GTNH 2.9.2。

## YSMU × GTNRLib 第一人称手臂

使用 YSMU 自定义模型时，GTNRLib 的第一人称持物动画会渲染该模型的手臂。未选择模型或关闭 YSMU 自定义手臂时，沿用 GTNRLib 的原有渲染。

这个功能只在客户端加载，适用于 YSMU 3.1、GTNRLib 0.1.39 和 UniMixins 0.3.1。客户端首次匹配这些模组时，会生成 `config/gtnhadjust-features.properties`，其中 `ysmuAnimatedArms` 默认开启。设为 `false` 并重启客户端即可同时停用两个注入。服务端无需安装 GTNH Adjust 来启用此功能。

构建所用的 GTNRLib 和 YSMU JAR 取自 GTNH 2.9.2 开发实例，分别放在 `ref/libs/gtnrlib-0.1.39.jar` 和 `ref/libs/ysmu-3.1.jar`。
