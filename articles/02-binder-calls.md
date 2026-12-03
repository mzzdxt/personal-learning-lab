# 一次 bindService 和一次远程方法调用，分别经过谁？

一个 App 把缓存服务放在自己的 `:binder` 进程里。代码先 `bindService()`，等连接回调拿到接口，再调用 `echo()`。把服务切回应用进程，接口签名一个字都没变，回调线程和调用耗时却变了。这里混在一起的是两个动作：组件的绑定由系统协调，拿到接口以后的一次方法调用有自己的路径。

本篇把同一份 AIDL 服务分别放在客户端进程与独立进程。服务每次做 400 ms 的受控等待。我们观察三类问题：谁把服务交给客户端，服务方法实际在哪个进程和线程执行，调用返回时服务工作是否完成。

## bindService 先交给系统管理组件

`Context.bindService()` 接收 Intent 和 `ServiceConnection`。从 App 端读 AOSP，先在 `ContextImpl.bindServiceCommon()` 看系统调用，以及客户端怎样为连接回调建立分发对象。它会通过系统服务处理绑定。服务端负责检查组件、按需拉起进程、安排应用执行 Service 的创建与绑定。服务在 `onBind()` 返回一个 `IBinder`，系统再通过之前建立的连接把引用送回来。用普通回调重载时，App 常见的接收点是客户端主线程。如果改用允许传入 Executor 的重载，接收线程按所选 Executor 来看。[ContextImpl 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/core/java/android/app/ContextImpl.java) · [ActiveServices 源码](https://android.googlesource.com/platform/frameworks/base/+/android-16.0.0_r1/services/core/java/com/android/server/am/ActiveServices.java)

这一段有三个容易混淆的时间。调用 `bindService()` 返回，表示绑定请求已得到接受或拒绝的初步结果。之后的 `onServiceConnected()` 才是实验里拿到可用 Binder 的位置。从这之后再调用 `echo()`，另外开始计时。服务首次创建要付出的进程启动、生命周期和绑定成本，都可以通过第一段时间线看见。应用已经拿到接口且连接仍有效时，后续方法不需要为每次请求重复绑定。

实验分别记录 `bind_request`、`service_bound`、`client_connected` 和 `client_call`。如果看到 `onBind()` 与远端 `echo()` 的 PID 一样，TID 却不同，可以推断生命周期和远程请求走了不同的执行入口。前者由应用在自己的主线程处理，远程 AIDL 方法由服务所在进程的 Binder 线程处理。我们让客户端方法从一个工作线程发起，这样可以从日志中同时认出客户端主线程、客户端工作线程和远端服务线程。[绑定 Service 指南](https://developer.android.com/develop/background-work/services/bound-services) · [AIDL 指南](https://developer.android.com/develop/background-work/services/aidl)

## 拿到 Binder 以后先看 asInterface

构建项目后，打开 AIDL 生成的 `ILatencyProbe.Stub.asInterface()`。它先尝试在 Binder 上查询本地接口。若拿到的 Stub 本来就处于同一进程，可以直接拿到 Java 对象。这时客户端调用 `echo()` 和调用普通方法的线程语义一致。实验的客户端从工作线程调用，服务体就在同一个线程运行。若把调用移到 UI 线程，这 400 ms 也会直接占住 UI 线程。

跨进程时，客户端得到的是 Proxy。Proxy 编码接口标识和参数，发出对应交易。Binder 驱动负责把交易送到目标进程，服务侧通过 Stub 解包、分派，随后执行服务实现。同步方法把返回值再送给调用方，调用线程在返回结果前持续等候。本文的时间差包括客户端提交、服务端排队、服务逻辑和回复调度等，局部等待只是实验设置中的一段。要单独测 IPC 固定开销，可以再搭配无业务工作的基线与多次采样。[Binder 概览](https://source.android.com/docs/core/architecture/ipc/binder-overview)

两个进程都属于实验 App，但它们有各自的地址空间。即使进程在同一个 UID 下，跨进程调用照样要传输参数。AIDL 让接口看起来像普通方法，读性能或线程问题时仍需先核对客户端拿到的是本地实现还是代理。换成真实业务后，远端实现还要考虑 Binder 线程池中多个来访请求、所用共享状态的同步，以及进程死亡后客户端手中的连接如何处理。

## oneway 改变的是等待语义

第二个方法用 `oneway`。客户端调用远端时，方法返回不以服务端业务执行完毕为条件。服务仍然需要等待 Binder 调度并运行 400 ms 的工作。为了测到完成时点，实验让服务工作结束后调用一个 AIDL 回调。单独记录 `client_return` 和 `client_callback` 才能区分「提交方法已经返回」与「服务工作已经做完」。

同进程也运行一次 `oneway` 很有价值。客户端拿到本地实现时依然会执行直接调用，所以方法里那段受控等待继续占住发起线程。传入的回调同样是本地对象，在本例中会先执行回调，随后 `enqueue()` 才返回。判断一个 API 会不会阻塞当前线程时，先检查本地接口和跨进程两条执行路径。设计跨进程异步接口时，还要给真正的完成结果安排回调、状态查询或其他业务协议。[AIDL 调用线程与 oneway](https://developer.android.com/develop/background-work/services/aidl)

## 用四组日志验证调用契约

实验用 `elapsedRealtimeNanos()` 关联同一设备的事件。两个进程各打日志，输出行的收集顺序可能受写入与调度影响。每次给相同调用传 token，再从时间戳算客户端返回和服务完成的间隔。毫秒数用于识别 400 ms 的可控负载，PID、TID 和事件先后更直接地说明调用在哪执行、等待发生在哪里。

在同一进程中，先核对客户端调用 TID 等于服务执行 TID。跨进程中，再核对目标 PID 已变化，目标 TID 与服务进程的主线程不同。同步组要看 `server_exit` 后才出现 `client_return`。远端 `oneway` 组在受控负载下要能看到客户端先返回，稍后收到回调。同进程 `oneway` 组则继续观察调用者线程执行到工作结束。

如果实验跑出不同顺序，先检查是否取到了正确 token，再看客户端有没有长时间未被分配 CPU。快照里仅看到 `client_return` 比 `server_exit` 晚，并不能单凭这两行就断言调用使用了同步交易。线程可能在提交后、打返回日志前被挂起。这个实验用足够显眼的受控延迟帮助观察语义，下一篇再借调度轨道判断一段等待期间线程在干什么。

[实验步骤](../labs/02-binder-calls/README.md) · [实测记录](../labs/02-binder-calls/results.md)
