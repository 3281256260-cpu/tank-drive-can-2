> 点按 LB 锁存 `INTAKE`（ID4 / ID5 为 `+/−`）。按住 RB 直射（`+/+`），松 RB 停输出。点按 X 按 `BallConfig` 的时长依次执行 `AUTO_SPINUP`（`+/0`）、`AUTO_FEED`（`+/+`），到时停输出。按住 LT 吐球（`−/+`），松 LT 停输出。点按 B 优先停止并取消任何动作，松开各操作键后可重新操作。下方为历史记录。
> 当前 NetworkTables 诊断用 `intake` / `shooter` 子表，电压与指令字段见 [README](../README.md)。下方 Feeder/Roller 为历史名称。
> 当前默认硬件为 Phoenix 5 Talon SRX 驱动 CIM；`BallConfig.MOTOR_CONTROLLER` 可切回 `TALON_FX` 用于原 Kraken X60 车辆。下面保留 Kraken 方案历史记录。
>
> 四键方案历史变更：保留 MAX_OUTPUT=0.50，删除 FEEDER_INTAKE_SIGN/ROLLER_INTAKE_SIGN，手动正负不再叠加吸球方向；底盘及硬件保护不变。
> 四键方案当时的验证：34 项 Java 测试（含 128 组四键/安全状态组合）及原生测试通过，未部署或实机验证。

# Kraken X60 上层吸球/射球功能：增删改说明

## 1. 约定与动作

- 总线：`can_s1`。
- ID4：送料电机（Feeder），向机构内部送球。
- ID5：吸射电机（Roller），负责吸球和从上口射球。
- 两台使用Kraken X60内置Talon FX，沿用现有Phoenix6 26.50.0-alpha-1，不升级依赖。

| 操作 | ID4送料 | ID5吸射 | 模式 |
|---|---|---|---|
| 只按住LB | 向内10% | 吸球方向10% | INTAKE |
| 只按住RB | 仍向内10% | 与吸球相反方向10% | SHOOT |
| 松开两个键 | 停止 | 停止 | STOP |
| 同时按住两个键 | 停止 | 停止 | STOP |
| 断联、非Teleop或硬件未就绪 | 停止 | 停止 | STOP |

“正向”是待验证配置，不是根据照片确认的机械方向。初值两个方向符号均为+1。
LB/RB为持续按住控制，不是单击后保持运转。

## 2. 新增文件（10个）

路径前缀：`src/main/java/com/nextinnovation/team8214/subsystem/ball/`。

| 文件 | 职责 |
|---|---|
| `BallConfig.java` | 上层10%上限、两台吸球方向、20A供电限流、100ms超时 |
| `BallController.java` | 纯按键决策：LB/RB互斥，RB只反转吸射电机 |
| `Ball.java` | 独立子系统、Teleop与硬件门控、命令超时、NetworkTables与日志 |
| `BallIO.java` | 硬件接口与输入状态，便于仿真和测试 |
| `BallIOTalonFX.java` | 实际Phoenix6控制、配置、状态刷新、限幅、故障锁存、电机MotorSafety |
| `BallIOSim.java` | 不创建实物电机的指令回显仿真，以及禁止输出的启动失败回退 |
| `BallIOFactory.java` | 根据仿真/真机选择实现；加载失败时锁住上层并记录错误 |

另新增：
- `src/test/java/com/nextinnovation/team8214/subsystem/ball/BallControllerTest.java`：按键/安全状态矩阵、方向关系、ID不冲突、标准LB/RB映射。
- `src/test/java/com/nextinnovation/team8214/subsystem/ball/BallSafetyTest.java`：初始禁止、释放/冲突/断联、禁用/硬件异常/超时、命令中断、关闭、仿真限幅与失败回退。
- `docs/UPPER_BALL_CHANGES.md`：本文档。

## 3. 修改文件（3个）

### 3.1 Ports.java：新增上层端口，不更改底盘编号

新增到 `Ports.Can`：

```java
public static final String BALL_BUS = "can_s1";
public static final int BALL_FEEDER = 4;
public static final int BALL_ROLLER = 5;
```

底盘FL=0、BL=1、FR=3、BR=2保持原值。

### 3.2 RobotContainer.java：新增子系统、按键和停止/关闭接线

新增导入与字段：

```java
import com.nextinnovation.team8214.subsystem.ball.Ball;
import com.nextinnovation.team8214.subsystem.ball.BallIOFactory;

private final Ball ball = new Ball(BallIOFactory.create());
```

底盘命令结束回调修改前：

```java
drive.runEnd(this::updateTeleop, this::stop).withName("Drive Xbox Racing")
```

修改后：

```java
drive.runEnd(this::updateTeleop, drive::stop).withName("Drive Xbox Racing")
```

原因：`stop()`现在负责整个机器人，底盘自身命令结束时只应停止底盘，避免误停独立上层。

构造器新增独立默认命令：

```java
ball.setDefaultCommand(
    ball.runEnd(this::updateBall, ball::stop).withName("Ball LB Intake RB Shoot"));
```

新增肩键读取：

```java
private void updateBall() {
  boolean connected = driver.isConnected();
  ball.setControls(connected && driver.getLeftBumperButton(),
      connected && driver.getRightBumperButton(), connected);
}
```

`stop()`修改前：

```java
public void stop() {
  drive.stop();
}
```

修改后：

```java
public void stop() {
  drive.stop();
  ball.stop();
}
```

`close()`在原有`drive.close()`后增加`ball.close()`。
原有赛车式手柄读取、底盘算法与用户加入的教学注释全部保留。
`Robot.java`不修改：原本的模式切换停止入口已通过扩展后的`container.stop()`覆盖上层。

### 3.3 README.md

增加上层机构操作、端口、方向配置、安全限制、诊断字段和本文档链接。其余底盘说明保持。

## 4. 删除内容

- 不删除任何原有文件。
- 不删除原有底盘功能、保护、测试或用户教学注释。
- 唯一替换的原有代码是底盘默认命令结束回调：`this::stop`改为`drive::stop`，详见上文。
- 不修改`DriveConfig`的40%、`TankDriveController`、Phoenix依赖版本、构建配置或SRX原生短帧适配。

## 5. 核心方向与输出配置

```java
// BallConfig.java
public static final double MAX_OUTPUT = 0.10;
public static final double FEEDER_INTAKE_SIGN = 1.0;
public static final double ROLLER_INTAKE_SIGN = 1.0;
```

- ID4送料方向反了：只将`FEEDER_INTAKE_SIGN`改为`-1.0`。
- ID5吸球方向反了：只将`ROLLER_INTAKE_SIGN`改为`-1.0`。
- RB始终使用ID5吸球方向的相反方向，ID4方向不变。
- Tuner X中设置ID4/5，不要依赖Tuner保存的反向设置：启动代码会设置MotorOutput配置组。
- 上层10%与底盘40%为独立上限，不联动。

## 6. 硬件配置及保护

启动时仅对ID4/5配置相关组，不factory-reset：
- `MotorOutputConfigs`：CCW为正、Brake、正反峰值±10%。该配置组其他字段采用Phoenix默认值。
- `CurrentLimitsConfigs`：启用20A供电限流。该组其他字段采用Phoenix默认值；需按实机负载确认。
- 电压、硬件故障及欠压信号请求50Hz；状态过期超过约250ms或电压不高于6V时禁止上层。
- `DutyCycleOut`明确不启用FOC；不要求Pro授权。
- 100ms软件命令超时和TalonFX MotorSafety；真实超时停车效果仍需实机验证。
- 配置失败或输出/停止调用失败禁止上层；后者锁存到重启，不因遥测恢复自动解除。
- 两台任意一台异常，上层两台一起停止；不会主动停止底盘。
- 手柄按住时重新使能/通信恢复会直接响应，没有松键重新解锁逻辑。使能前必须松键。

## 7. 诊断

NetworkTables：`subsystem/ball`：

- `lb`、`rb`、`driverConnected`：当前上层命令收到的手柄输入。
- `mode`：STOP / INTAKE / SHOOT。
- `hardwareReady`、`status`：两台设备就绪情况和具体阻断原因。
- `feederVoltage`、`rollerVoltage`：设备供电电压。
- `commandedFeeder`、`commandedRoller`：软件指令回显，不是实测转速或实际占空比。

机器人日志前缀：`BALL:`，状态发生变化时记录。

## 8. 首次测试与限制

1. 在Tuner X确认两台型号、can_s1和ID4/5，核对现有固件与项目Phoenix版本兼容。不要照本文件盲目刷固件。
2. 停止Tuner X控制测试，保持Disabled，松开肩键及扳机后部署。
3. 先不放球、固定机器人、人员远离夹点及出口。短按LB验证两台吸球方向；不正确就Disable并改对应方向配置。
4. 松键等滚轮停稳，再短按RB，确认ID4同向、ID5反向；检查松键、双键及Disable的停车。
5. 前述验证通过后再放球；不能用手扶球试转。确认机械球路确实符合这套方向关系。

没有球位置传感器、自动停球、自动储球定位、飞轮预热到速、闭环转速或自动射球流程。
10%仅为初测输出，不保证能送球或射出；Brake不保证夹住球。切换LB/RB会直接反向，无自动等待，必须先松键等停稳。
以上限制不通过提升输出或绕过保护掩盖，需结合实际测试改进。

## 9. 验证范围

先前原有20项Java测试不删；本次增加9项测试（含32组按键/安全状态组合）。
完整构建命令：`gradlew.bat clean build --console=plain`。
桌面构建/单元测试不能替代ARM64 Phoenix6/固件兼容性、电机方向、真实MotorSafety、机械球路和射球效果验收。
本次不自动部署、不使能、不修改实物电机ID或固件。

最终实际结果：`clean build`成功；29项Java测试（原20项+新增9项）全部通过，原生短帧测试通过，JAR包含完整ball模块。
测试时WPILib RuntimeLoader触发JDK原生访问警告，未造成失败；未为消除警告而改动无关工具链配置。
已进行一次限定范围静态代码复核，未发现具体新增缺陷。尚未进行Kraken实机或球路验收。

## 10. 后续停转排查修复（以本节覆盖前文相应初测记录）

- 用户已将BallConfig.MAX_OUTPUT调整为0.20，本次保留，未修改电机方向或LB/RB动作组合。
- 机器人实际日志：两台设备status=HwTimestampOutOfSync，fresh=true，电压约12.4V，hardwareFault=false、undervoltage=false。原status.isOK()将厂商注明“不影响数据、仅影响时间”的警告误判为不可用。
- 新增BallSignalHealth.java：仅遥测允许OK及HwTimestampOutOfSync，逐个信号检查，不将此规则用于配置/输出控制返回值。掉线、其他状态、低电压、硬件故障、欠压仍禁止。
- BallIOTalonFX.java：改用有效、非负、有限且小于250ms的本机接收时间判断新鲜度，避免依赖失同步硬件时钟。增加feeder/roller子表：refreshStatus、voltageStatus、hardwareStatus、undervoltageStatus、systemTimestampFresh、timestampWarning。
- 新增BallSignalHealthTest.java的5项回归测试；原按键/安全测试改为使用当前配置输出，不再固定10%。
- build成功，34项Java测试及原生短帧测试通过；未部署、未使能、未发送电机控制指令。时间戳时钟本身未修复，警告仍可见；这里只修正有效数据的可用性判断。
- “LB/RB从同口出球”仍未定位：必须先空载核实ID4实际送料方向、ID5是否为预期吸射轴，再核对LB与RB只反转ID5是否符合真实球路；不能单靠改正负保证从指定口出球。
