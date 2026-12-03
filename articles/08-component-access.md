# 安装 APK 后，一次组件访问怎样获准？

一个合作方反馈「PackageManager 查不到你们的 App」，但使用已知类名能够打开公开页。补了 `<queries>` 之后还能看到包，受保护入口却仍然失败。三个现象不矛盾。安装注册、包查询可见性和实际组件访问各有自己的决策条件。

实验使用两个 APK。在目标端声明三个 Activity：公开、私有、公开且要求签名权限。调用端运行三种等价实现，差异只来自 manifest 的定向查询和请求签名权限。所有查询与访问都由调用 APK 自己发起，记录不同 UID 下的返回结果与目标回调。

## 安装把组件注册进系统

安装时，Package Manager 要解析 APK manifest、核对包及版本、签名、权限声明和可用的组件配置，最终把成功安装后的状态纳入系统包记录。源码可以先沿包安装服务到扫描、解析及安装提交，再找组件和权限定义的使用点。实验从 `adb install` 的成功结果和已安装记录开始，确认目标确实存在、目标 SDK 及声明的 `signature` 权限正确。这样在调用 App 报出「查不到」时，能够区分查询过滤与目标从未安装。[PackageInstallerService 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/pm/PackageInstallerService.java) · [InstallPackageHelper 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/pm/InstallPackageHelper.java)

调用端查询安装包时，Android 11 起面向 API 30 及以上的 App 会受到包可见性过滤。自身、部分系统包和已形成规定交互关系的包可以自动可见；需要主动发现合作方时，通常用窄范围的 `<queries>` 声明。实验的 opaque 首次查询返回不可见，visible 添加一个精确包名后查询成功，目标 APK 和安装版本从头到尾相同。[声明可见性](https://developer.android.com/training/package-visibility/declaring) · [AppsFilterImpl 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/pm/AppsFilterImpl.java)

## 查询结果与真正的跨包启动分开看

Activity 启动还要经过目标解析、导出配置和访问权限。已知目标 Activity 时，调用方可以直接尝试公开入口，其包在查询 API 中不可见也可能启动。实验的 opaque 组复现了这种情形。遇到生产集成，如果只是调用外部 Activity，通常直接调用并处理公开的失败路径即可；确实要列出可选目标或提前渲染按钮时，再声明查询范围。[可见性常见用例](https://developer.android.com/training/package-visibility/use-cases)

对于不允许访问的组件，opaque 组在该镜像上得到 ActivityNotFound，visible 与 authorized 组对私有组件得到 SecurityException。这类差异说明需要核对调用环境再读错误类型。系统可以在解析阶段不给出目标，也可以在识别到目标后拒绝访问。目标日志在这两种失败情形下都没有收到 Intent。沿 `ActivityStarter` 与服务端的组件权限检查看谁在判定，别用 shell 的访问能力代替普通 App 的观测。[ActivityStarter 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/wm/ActivityStarter.java)

## 签名权限需要声明和实际授权

`exported=true` 开放了组件的跨包入口，但组件还可以要求权限。目标的 `LabProtectedActivity` 声明了一个 `signature` 权限。三组实验使用同一 Debug 签名，只有 authorized 组在自己的 manifest 请求该权限，设备对实际调用者授权，目标 Activity 也记录到了不同 UID 下的请求。visible 虽然能够查询目标，访问仍被拒绝。应用需要区分谁可以看到接口、谁可以调用接口，以及服务端在收到请求后仍要核对什么业务参数。[权限声明参考](https://developer.android.com/guide/topics/manifest/permission-element)

现实项目还要核对发布签名是否一致，Debug 签名对照不能证明生产授权。若有不同产品签名、独立团队或跨用户情形，应在对应签名和设备用户环境复验。写安全与兼容检查时，明确只导出需要外部访问的入口，签名型约束用实际 APK 匹配验证。最后保留安装记录、调用 UID、查询状态、权限与目标回调，让读者能复核请求经过了哪道边界。[双 APK 实测](../labs/08-component-access/results.md)
