# Xbox 坦克底盘：SystemCore / Talon SRX / can_s1

> **当前源码：左摇杆上下控制前后，右摇杆左右控制转向；底盘 `ENABLE_HARDWARE_OUTPUT=true`，`MAX_OUTPUT=0.25`。**
> 首次验证此操作方式时请架空并固定底盘，使能前摇杆回中，小幅操作。下方旧控制和接入记录仅供历史参考。

## Windows 部署

1. 将整个 ZIP 解压，打开内层 `TankDriveCAN2.0` 文件夹（能看到 `gradlew.bat` 的那一层）。保留 `.wpilib`、`gradle`、`vendordeps` 和 `libs`。本地 CCI 适配包不在公共 Maven，不能只发 `src` 或 JAR。
2. 安装包含 **WPILib/GradleRIO `2027.0.0-alpha-6`、JDK 25 和 SystemCore ARM64 交叉编译器**的 WPILib 环境。默认安装目录名为 `2027_alpha5`；确认目录下有 `jdk`、`maven` 和 `systemcore`。首次构建需联网下载 Gradle 及未安装的依赖。
3. 在解压后的项目目录打开 PowerShell。自定义安装位置时将第一行改为这台电脑的实际目录：

   ```powershell
   $env:WPILIB_HOME = Join-Path $env:PUBLIC 'wpilib\2027_alpha5'
   $env:JAVA_HOME = Join-Path $env:WPILIB_HOME 'jdk'
   .\gradlew.bat shadowJar --console=plain
   ```

4. `BUILD SUCCESSFUL` 后，连接目标 **SystemCore**，核对 `.wpilib/wpilib_preferences.json` 中的队号（本包默认 **8214**）。退出 Tuner X 控制测试并保持 Driver Station 为 **Disabled**，再在同一终端运行 `.\gradlew.bat deploy --console=plain`。部署会上传 Java 程序、原生依赖和接收适配库，不是只复制 JAR。

若提示找不到交叉编译器，检查 `WPILIB_HOME` 下的 `systemcore\bin\aarch64-bookworm-linux-gnu-g++.exe`，或传入 `-PsystemcoreCpp=完整编译器路径`。若提示找不到 `cci-systemcore-adapter`，重新解压完整部署包并确认 `libs/maven` 下有对应的 `.pom` 和 `-linuxsystemcore.zip`。

## 当前驾驶操作
- 电池端定义为车尾，保留左侧反向、右侧不反向的电机配置。
- 使用 FIRST DS 标准 Gamepad：左 Y（轴 1）向前推前进、向后拉倒车；右 X（轴 2）左右拨动，让车头向对应方向转。LT/RT、左 X、右 Y 不控制底盘。
- 左 Y 和右 X 按“前后量 ± 转向量”分配给左右电机；只拨右摇杆时可原地转向，差速底盘不能横移。合成输出超出范围时，两侧同比缩小。
- 两个有效轴各有 `0.08` 回中死区，两杆回中即零输出。底盘指令上限为 `DriveConfig.MAX_OUTPUT`（当前 ±25%，不是实际车速），Brake 不保证立即停稳。
- 断联、非 Teleop、有效轴无效及硬件故障仍停止输出。重新部署时保持 Disabled，确认架空后再验证前后、左右及松杆停机。

## 上层机构：Talon SRX + CIM（当前默认）

- `can_s1`：ID4 的代码诊断名为 `intake`，ID5 为 `shooter`；与底盘 0～3 不重复。
- **点按 LB（左肩键）**。锁存 `INTAKE`，ID4 / ID5 输出指令为 `+` / `−`。松开 LB 后持续吸球。进入射球或吐球、按 B 或触发保护时结束吸球。
- **按住 RB（右肩键）**：清除吸球状态，直接切到 `SHOOT`（`+` / `+`），不插入停顿或软件渐变。ID4 指令不变，ID5 从负向切到正向。松开 RB 后两台停输出，不恢复吸球。
- **点按 X**：取消持续吸球，4 号先按原射球指令预转，5 号输出为零（`AUTO_SPINUP`）；默认 0.60 秒后，4 号继续转，5 号送料 0.35 秒（`AUTO_FEED`），随后两台停止输出，不恢复吸球。松开 X 后这一轮会继续；长按或流程中再按不会排队。RB 可随时接管为直射。
- **按住 LT（左扳机）**。压到 50% 行程就吐球（`EJECT`），默认 ID4 / ID5 输出为 `−25%` / `+25%`。LT 会取消 LB 吸球和 X 定时射球，松开 LT 后停止输出。RB 可优先接管直射。两台吐球输出可在 `BallConfig` 分别调整。
- **点按 B**。优先停止两台球机构电机并取消当前动作。B、LB、RB、X、LT 全部松开后可重新操作。
- 输出上限以 `BallConfig.MAX_OUTPUT` 为准，正负表示电机指令方向，非实测转速。`AUTO_SHOT_SPINUP_SECONDS`、`AUTO_SHOT_FEED_SECONDS` 是 X 的待实车调整初值；没有编码器，不判断是否达到某个转速。
- 只在 Teleop Enabled、手柄连接、两台硬件就绪时运行；断联、禁用、硬件未就绪、命令结束或更新超时都会停止并取消动作，恢复后先松键再操作。
- 默认 `BallConfig.MOTOR_CONTROLLER = TALON_SRX`：使用 Phoenix 5 `PercentOutput`、Brake、±`MAX_OUTPUT` 峰值和 SRX 内置限流（持续/峰值阈值均为 `SRX_CURRENT_LIMIT_AMPS`，当前 30 A；峰值时间 100 ms）。保留 100 ms 命令更新看门狗和 Phoenix 使能租约；这不是吸球时限。
- SRX 启动时不恢复出厂设置，但会写入反向、Brake、峰值、限流和开环缓升 0 秒。`SRX_INTAKE_INVERTED` / `SRX_SHOOTER_INVERTED` 影响对应电机在各模式中的实际转向；配置或输出故障排查后需重启。
- 原来的 Kraken X60 车辆可将 `MOTOR_CONTROLLER` 改回 `TALON_FX`，沿用 Phoenix 6 `DutyCycleOut` 和原来的 20 A 供电限流。不要混用两种电调驱动。
- NetworkTables `subsystem/ball` 提供 `lb`、`rb`、`b`、`x`、`lt`、`controlMode`、`driverConnected`、`mode`、`hardwareReady`、`status`、`intakeVoltage`、`shooterVoltage`、`commandedIntake`、`commandedShooter`。`mode` 为 `STOP`、`INTAKE`、`SHOOT`、`AUTO_SPINUP`、`AUTO_FEED` 或 `EJECT`。单电机诊断在 `intake`（4 号）、`shooter`（5 号）子表，日志前缀 `BALL:`。
- `intake` / `shooter` 是代码和诊断名称，不会修改 Tuner X 的显示名。SRX 的单电机诊断含 `connected`、`busVoltageVolt`、`configurationErrors`、`readErrors` 和 `outputError`。
- 上层没有球位传感器，不会在球到位后自动停吸。直接反向是输出指令，不表示滚轮会瞬间反转；实际响应受惯性、负载和限流影响。
- 部署前退出 Tuner X 控制测试并保持 DS Disabled。确认 `subsystem/ball/status` 为 `Talon SRX ready` 后，固定小车、上层空载并远离夹点及出口。先点按 LB 确认松键仍吸球，并用 B 停止；再验证 RB 直切、松 RB 停止以及 B 的停止优先级。禁止手扶球试转。
- 空载点按 X，确认 5 号延后启动、两台自动停，并在预转和送料阶段分别验证 B。带球前还要断电确认待发球不会被 4 号联动的滚筒提前带走；程序不会检测球是否已射出。
- 完整增删改记录：[上层机构变更说明](docs/UPPER_BALL_CHANGES.md)。

## 手柄不转的诊断

本次继续排查确认的修复：
- FIRST DS 使用标准化 Gamepad 六轴布局，当前驾驶用左 Y、右 X，不适用于未转换布局的旧 NI DS。
- 四个 SRX 固件均22.1；实际固件响应 `0x02041780|ID` 的 DLC=4。
  CCI会解码第8字节的特征位，未定义尾部导致原生-704（Java只显示GeneralError）及错误的FX固件提示。
  新增接收适配库仅将成功RX帧的 `data[DLC..63]` 清零，不改有效负载、DLC、固件版本/检查、发送或使能逻辑。
  原厂CCI/Tools二进制未修改；适配仅针对 CCI5.36.0 + Tools26.50.0-alpha-1 的已核对96字节帧ABI。
- 输出失败现锁存，遥测恢复不会自动放行；检查原因后重启程序恢复。

`build` 会交叉编译 `libPhoenixRxNormalizer.so` 并运行原生尾部测试；`deploy` 自动上传到JNI目录。
交叉编译器默认来自当前 WPILib 安装目录的 `systemcore/bin`；自定义安装目录可设置 `WPILIB_HOME` 或 `-PwpilibHome=...`，也可用 `-PsystemcoreCpp=...` 单独覆盖编译器。
`shadowJar` 不需要额外的桌面 C++ 编译器。完整 `build` 的主机测试使用 PATH 中的 `g++`，可用 `-PhostCpp=...` 覆盖。升级原生依赖必须重新核对 ABI 并回归，不能直接混用。
Java在CCI加载前安装接收适配，失败则终止启动；`rxNormalizedFrames` 必须大于0才允许硬件就绪。
已通过12项Java测试、原生尾部测试及实机四电机连续3轮Disabled/零PercentOutput接口返回码测试，
未刷新使能租约、未发送非零输出；有动力行驶、方向和失联停车仍须架空验收。

已修复：Phoenix5 5.36.0 的 `BaseTalon.configSupplyCurrentLimit()` 是仅返回 OK 的空实现，
原代码不能清除旧限流。现使用 SRX 的 `MotControllerJNI.EnableCurrentLimit(handle, false)`，
保留显式 `can_s1` 总线并检查返回码。这不代表已确认限流是实车不转的唯一原因。

重新部署后，先退出 Tuner X 的控制测试，再在架空状态下进行 Teleop Enabled 小幅测试。
DS 控制台/机器人日志会在状态变化时出现：
- `DRIVE INPUT: ...`：Teleop 状态、命令调度、摇杆是否回中、左 Y 和右 X 的读数。
- `DRIVE: CAN BLOCKED: ...`：具体电机、配置或读取操作及错误码；启动配置错误需处理后重启程序。
- `DRIVE FL/BL/FR/BR output: ...`：输出写入原始错误码；故障锁存后需检查并重启。

NetworkTables：
- `subsystem/drive/driver`：`connected`、`leftY`、`rightX`、`controlMode`、`teleopEnabled`、
  `commandScheduled`、`commandUpdates`、`name`、`gamepadType`、`axesAvailable`（位掩码）、`rawAxes`；其他轴值仅供诊断。
- `subsystem/drive`：`hardwareReady`、`status`、`commandedLeft`、`commandedRight`、`rxNormalizedFrames`。
- `subsystem/drive/FL`、`BL`、`FR`、`BR`：`configurationErrors`、`readErrors`、`outputError`、`firmwareVersion`。

所有硬件就绪/故障/断联/非Teleop停车保护仍保留。未旁路保护强制输出。
桌面构建和现有逻辑测试无法代替 ARM64 驱动、CAN通信、实际电机输出验收。

## 历史接入记录（以下控制参数不代表当前源码）


## 当前状态
已接入实验性 CAN IO：官方 Phoenix5 api-java/CCI 5.36.0 ARM64 +
SystemCore PhoenixTools 26.50.0-alpha-1。没有 PWM；不要升级 Tools 到 Alpha2 混用。
静态检查发现 CCI 所需 CTRE 导出符号全部被 Alpha1 Tools 提供。
这不是厂商官方 SystemCore SRX 支持声明，也不是已完成的真机兼容验收。

默认 `DriveConfig.ENABLE_HARDWARE_OUTPUT=false`：可以部署诊断，但不会允许驾驶。
读取四个设备状态；真机动态加载与 CAN 通信尚待验证。加载失败可能导致程序启动失败。

## 环境与架构
安装目录版本标识为 `2027_alpha5`；实际 WPILib/GradleRIO 版本为 `2027.0.0-alpha-6`，使用 JDK 25。
队号8214，SystemCore部署目标。遵循 work 的 Command-based、Config/Ports、Subsystem/IO
分层、2空格缩进；日志用 WPILib DataLog/NetworkTables，不含 AdvantageKit回放。

左前FL=0，左后BL=1，右前FR=3，右后BR=2，显式指定 can_s1。
右侧反转/左侧不反转只是初始假设，必须架空核对。

## 操作
Xbox连接电脑，NI Driver Station手柄端口0；左Y控制左侧，右Y控制右侧。
使能后先回中并松开RB，再按住RB驾驶；LB慢速15%，正常上限30%。
松开RB、按B、断联、离开Teleop立即停车；摇杆死区0.08、平方响应、缓升。
B不是硬件急停。自动/Utility保持停止。

## 先诊断，后驾驶
1. 架空底盘、保持DS禁用，关闭Tuner控制测试，核对机器人地址与队号。
2. 构建后部署本项目（默认输出锁定）。不要先改 ENABLE_HARDWARE_OUTPUT。
3. 查看DS控制台是否有 UnsatisfiedLinkError、symbol lookup error 或启动异常。
4. NetworkTables `subsystem/drive/FL`、BL、FR、BR 应显示 connected=true，
   busVoltageVolt、temperatureCelsius、supplyCurrentAmp、faults。
   status 应为 CAN online; diagnostic-only, output locked。
5. 若程序启动失败/设备不在线，保留日志，恢复原程序；不要换版本乱配。
6. 仅在上述验证完成且安全准备齐全后改 ENABLE_HARDWARE_OUTPUT=true、重新部署，
   双摇杆回中，按RB以小幅摇杆分别核对四轮方向。同侧不同向必须先修改各自反转配置。

驱动开启时会配置25A持续/30A峰值0.1秒供电限流、30%峰值输出和Brake；
应根据实际电机/机构确认这些参数。诊断模式不factory-reset、不改这些持久配置。
使用100ms Phoenix enable lease；但真实超时行为仍需架空验证。

## 构建
按上方「Windows 部署」配置 JDK 25 后，可运行 `.\gradlew.bat clean build --console=plain` 执行完整构建和测试（还需主机 `g++`）。
Gradle编码GBK用于规避中文用户目录参数文件问题，源码UTF-8。
libs/maven中的CCI zip是官方ARM64二进制原样重新包装为SystemCore目录布局，保留许可证，
不是自行编译的驱动；官方源URL：
https://maven.ctr-electronics.com/release/com/ctre/phoenix/cci/5.36.0/cci-5.36.0-linuxarm64.zip

本次修改不自动部署、不自动使能。单元测试只验证逻辑，不替代硬件验收。
旧框架说明归档在docs/INITIAL_FRAMEWORK_STATUS.md。

## 接入验证记录
- `clean build` 成功；11项单元测试通过。
- SystemCore release原生依赖同时包含CCI ARM64适配包及Tools 26.50.0-alpha-1，未混入Alpha2。
- CCI二进制与官方ARM64下载逐字节一致，SHA256：
  c4471c72dbd754ab92bd43fdd2cf38be46b2017ee4a45acd4fffb11b47f38b01
- JAR包含BaseTalon与DriveIOSrxCan；默认ENABLE_HARDWARE_OUTPUT=false。
- 静态CTRE符号检查通过，不代表系统glibc/libstdc++版本、动态加载或CAN通讯已验证。
- 没有部署/使能/转动电机。剩余验收是禁用状态下读取4个SRX和架空验证超时/方向。
