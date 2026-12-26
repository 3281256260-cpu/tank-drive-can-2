# Xbox 差速坦克底盘 — SystemCore / can_s1

> **当前是已实现驾驶逻辑与测试的工程框架，不是可驱动现有 SRX 的完成版。**
> 不含 PWM，不发送猜测的 CAN 报文。尚缺可确认支持 SystemCore 的 Talon SRX CAN 驱动。
> 真机没有驱动时 hardwareReady=false、输出恒零；`gradlew deploy` 被明确阻止。
> 不应为使电机转动而直接删除部署保护或将 hardwareReady 改为 true。

## 环境

使用本机 `E:/FRC/WPILib/2027_alpha5` 的 JDK 25。
该安装目录中的扩展、GradleRIO 和 WPILib 实际为 **2027.0.0-alpha-6**，工程与此保持一致。
部署目标为 SystemCore；队号暂用截图中的 8214，部署前核实 `.wpilib/wpilib_preferences.json`。

## CAN 硬件配置（Ports.java / DriveConfig.java）

|位置|名称|CAN ID|总线|
|---|---|---:|---|
|左前|FL|0|can_s1|
|左后|BL|1|can_s1|
|右前|FR|3|can_s1|
|右后|BR|2|can_s1|

位置按 Tuner X 名称推断，尚未实际点动确认。右侧反转、左侧不反转只是初始假设，
未来接好驱动后必须架空逐个核对。PWM 通道与接线完全不涉及本工程。

## Xbox 操作

Xbox 连接电脑，在 Driver Station 排到 USB 端口 0。当前使用 NiDsXboxController，
面向 NI Driver Station 的 Xbox 映射；第三方手柄和其他 DS 的映射需实际核对。

- 左摇杆上下：左侧；右摇杆上下：右侧。前推为前进。
- 启用/重连后：先松开 RB 并将双摇杆回中，再按住 **RB** 才能驾驶。
- 默认输出上限 **30%**；同时按住 **LB** 时上限 **15%**。
- 松开 RB、按住 B、手柄断联或离开启用的 Teleop：立即清零并重新要求中位解锁。
- 单侧摇杆回中，该侧立即清零；死区 0.08，平方响应，加速变化率 1.5/秒。
- 自动和 Utility 不行驶。B 是软件停车，不替代 Driver Station 急停。

## 框架

```text
Robot → CommandScheduler → RobotContainer 默认命令
                          → TankDriveController（纯逻辑）
                          → Drive（SubsystemBase，安全门控、日志）
                          → DriveIO
                             ├─ DriveIOSim：仅命令回显，不是物理仿真
                             └─ DriveIOProvider：待接入官方兼容 CAN 驱动
```

沿用参考 work 工程的按机构分包、Config/Ports、子系统/IO 分离、命令组合、单位后缀及
2 空格 Java 缩进。没有直接引入只验证过 2026 的 AdvantageKit/Phoenix6/Lombok；
本版本使用 WPILib DataLog + NetworkTables，不宣称具备 AdvantageKit 回放能力。
日志/仪表盘路径为 `subsystem/drive`，commandedLeft/Right 是命令回显，**不是实测速度、电流**。

## 构建与测试

在本目录 PowerShell 执行：

```powershell
$env:JAVA_HOME = 'E:\FRC\WPILib\2027_alpha5\jdk'
.\gradlew.bat build --console=plain
```

用这套 WPILib VS Code 打开本目录，可使用 WPILib Build Robot Code。
测试包括死区、方向、限速、缓升、停车、断联、重新解锁、非法输入与 IO 回显。

## 真机驱动阻塞及后续接入

已检查的官方 Phoenix 5 5.36.0 vendordep 未列出 linuxsystemcore；
本机 Phoenix 6 26.50.0-alpha-1 无 Talon SRX 类。
常规 TalonSRX 构造器仅接受 ID，不能凭空写成 TalonSRX(id, "can_s1")。
Tuner X 能发现设备不等于这些 Java 库能在 SystemCore 驱动设备。
这不证明任何未来/私有 SRX 库都不支持；只说明目前没有已验证的兼容依赖。

取得厂家支持 SystemCore 的 SRX CAN 库/示例后：
1. 添加厂商的原始 vendordep 与原生库，核对与本机 Alpha 的兼容性。
2. 实现 DriveIOProvider 与硬件 DriveIO，实际绑定 can_s1 及四个 ID。
3. 配置方向、电流限制、设备状态和硬件输出超时；断联/过期/禁用立即停车。
4. 用 META-INF/services/com.nextinnovation.team8214.subsystem.drive.DriveIOProvider 注册实现。
5. 添加真实 IO 测试，确认成功后才移除 build.gradle 的部署保护。
6. 架空底盘先逐侧低速检查，确认两个电机同向及前进方向后再落地。

当前没有连接硬件测试、没有部署、没有校准电机方向。不要把框架构建通过当作真机验收。

## 本次验证结果

执行 `gradlew.bat clean build --offline --console=plain` 成功：主代码编译、测试代码编译、
JAR 打包及 11 项单元测试均通过。测试报告位于 `build/reports/tests/test/index.html`。
本机中文用户目录造成 Gradle Worker 参数文件编码问题，已在本工程的 gradle.properties
设置 `-Dfile.encoding=GBK` 后重跑通过；Java 源文件仍为 UTF-8。
未运行桌面交互仿真、未验证真实手柄映射、未部署、未操作 CAN 电机。
真机驱动缺失是当前剩余阻塞，以上测试通过不表示现有坦克底盘可以行驶。
