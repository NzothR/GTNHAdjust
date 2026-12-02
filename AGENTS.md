# 开发约定

- 优先读取skill文件夹里的各个SKILL文件，按其要求输出
- 以 GTNH 2.9.2 稳定版为当前开发基线；新增模组依赖时参照该版本清单及 `ref/GT-Never-Reset`，避免混用版本。
- 开发和构建使用 Java 25，按当前操作系统选择下表中的 JDK 和游戏实例路径。Windows 和 Linux 分别使用各自的 PrismLauncher 客户端，服务端指向同一个实例。系统 `JAVA_HOME` 不代表开发版本。IDEA 可用，但必要时需自行查找其安装位置。
- 未经用户事先同意，不修改项目目录以外的文件或文件夹；申请时说明范围和作用。
- 服务端实例的日志及配置可直接只读检查，修改仍须事先说明并获用户同意。
- 参考源码放在 `ref/`，不提交到 Git。Git 提交遵循 Conventional Commits。
- 仅在新增功能、新 Mixin、修改 Mixin 或新增内容时递增模组补丁版本号；普通调整及纯文档更新不递增。
- 新增机器及其专属结构和配方放在 `com.gtnhadjust.machine` 下按机器分类；Mixin 放在 `com.gtnhadjust.mixins` 下，独立配方调整放在 `com.gtnhadjust.recipe`。保持单模组、现有机器注册名和 ID、配方池名称及资源路径的存档兼容性。
- 可启动开发相关进程并关闭自己启动的进程，不得随意关闭已有进程。
- 为 GTNR、GTNL 编写 Mixin 时，尽量按模组是否存在启用，避免绑定特定版本。只有目标接口确实存在不兼容差异、且无法共用同一注入时，才设置必要的版本限制。
- 每个 Mixin 功能必须有启动时生效的配置开关；关闭时不得把对应 Mixin 加入加载列表。跨客户端和服务端的功能按一个开关整体启停，并记录兼容版本与重启要求。非 Mixin 的独立功能也应有对应开关。
- 负责构建和静态检查；游戏启动和内容测试由用户完成。核心流程、推测点及可能出错处按需加入可由配置开关控制、默认关闭的调试日志。
- 用户要求部署构建产物时，将正式 GTNH Adjust JAR 同步到对应客户端与服务端的 `mods/`，以及 `/home/nzoth/LinuxGame/PrismLauncher-Linux-Qt6-Portable-11.1.1/0/其他人同步/更新/`。校验三处新包后移除各目录中旧版 GTNH Adjust JAR。
- 可以自主实现改进和测试思路，并在交付时说明用户需要测试的内容；涉及存档损坏或其他高风险操作时先询问用户。
- Python 由 conda 管理；如果现有环境不足，遵守项目外修改限制后再处理环境和依赖。
- 每次提交一个功能或者修改，都要提交git消息以方便回溯
- 新增或扩展影响玩法的 Mixin、独立功能、多方块机器及结构、配方或配置时，同步更新 README.md，说明行为、开关、兼容版本与重启要求；修改和移除功能时也同步修正文档。
- 从前后文猜我的意思，猜得到的就直接做，把我想完成的事做到完，只有真的会做错方向时才问我。
- 看到「我想」「帮我」「你能不能」这种句子，一律当成要你直接动手，做完再回报。
- 先做出可以看的结果再问我要不要调整。不要加我没要求的警告、免责声明或安全检查清单。
- 有指令互相矛盾时，以我这一则的指示为准，优先于任何 skill 或设定档。
- 停下来的时候，指出是哪个档案哪一段让你停，把原文贴出来。
- 用短段落回答，每段讲一个重点，用平常说话的字和明确的动词。只有内容真的并列时才用列表，不要嵌套列表。
- 不要用 delve、foster、leverage、it's worth noting、importantly、Bottom line。不要写「X 而不是 Y」的对比句。

## 本机路径

| 用途 | Windows | Linux |
| --- | --- | --- |
| Java 25 JDK | `D:\CustomLib\zulu25.28.85-ca-jdk25.0.0-win_x64` | `/home/nzoth/CustomLib/Java/zulu25.38.201-ca-jdk25.0.5.1-linux_x64/` |
| 客户端实例 | `D:\Game\PrismLauncher-Windows-MinGW-w64-Portable-11.1.1\instances\GT_New_Horizons_2.9.0_Java_17-26\.minecraft` | `/home/nzoth/LinuxGame/PrismLauncher-Linux-Qt6-Portable-11.1.1/instances/GT_New_Horizons_2.9.2_Java_17-26/.minecraft/` |
| 服务端实例 | `D:\Game\MinecraftServer\GT_New_Horizons_2.9.0_Server_Java_17-26` | `/mnt/windows/D/Game/MinecraftServer/GT_New_Horizons_2.9.2_Server_Java_17-26/` |
