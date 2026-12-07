# 构建报错修复记录（2026-12-07）

## 1. 现象

执行 `:app:assembleDebug` 时 `:app:kspDebugKotlin` 失败：

```text
Execution failed for task ':app:kspDebugKotlin'.
> A failure occurred while executing com.google.devtools.ksp.gradle.KspAAWorkerAction
   > unexpected jvm signature V
```

## 2. 根因

### 2.1 第一层：Room 2.6.1 与 Kotlin 2.2 / KSP2 不兼容

项目实际使用：

- Kotlin 2.2.0（AGP 9.0.1 内置 Kotlin）
- KSP 2.3.9
- Room 2.6.1

Room 2.6.1 的 KSP 处理器在解析 DAO 方法返回类型时，遇到 Kotlin `Unit` 对应的 JVM `V`（void）签名会抛 `IllegalArgumentException: unexpected jvm signature V`。这不是某个 DAO 写错，而是编译器版本组合问题。

### 2.2 第二层：Hilt 2.51.1 在 KSP2 下崩溃

Room 升级到 2.8.5 后，KSP 继续执行 Hilt 处理器，报：

```text
java.lang.NullPointerException
    at dagger.hilt.processor.internal.bindingmodules.BindsTypeChecker...
```

触发点是 `RepositoryModule` 里的 `@Binds` 方法。Hilt/Dagger 2.51.1 对 KSP2 的类型参数处理不完整，升级到 2.61 后解决。

### 2.3 第三层：Hilt Gradle 插件被注释

`app/build.gradle.kts` 原内容：

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
//    alias(libs.plugins.hilt.android)
}
```

只有 Hilt 编译器依赖，没有 Hilt Gradle 插件。KSP 能生成部分类，但缺少 Hilt 的字节码转换/聚合，编译或运行时会找不到 `Hilt_AlbumApplication`、`Hilt_MainActivity` 等父类。已恢复插件启用。

### 2.4 第四层：MediaStoreDataSource 存在未完成的 Flow 代码

`MediaStoreDataSource` 中 `getMediaFlow()`、`getMediaFlowSimple()`、`observeMedia()` 是三份互相矛盾的半成品：

- Flow 类型是 `Flow<List<Media>>`，却调用 `trySend(Unit)`；
- 用 `kotlinx.coroutines.launch` 作为顶层函数调用，缺少正确的 `CoroutineScope`；
- `for (signal in this@callbackFlow)` 试图把 `ProducerScope` 当 Channel 遍历；
- 防抖 Runnable 只发送 Unit，没有真正查询 MediaStore。

这会产生一串 Kotlin 编译错误（`Unresolved reference 'launch'`、类型不匹配等）。已合并为一个正确实现。

## 3. 修改内容

### 3.1 版本升级

`gradle/libs.versions.toml`：

```toml
room = "2.8.5"
hilt = "2.61"
```

### 3.2 启用 Hilt 插件

`app/build.gradle.kts`：

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}
```

### 3.3 重写 MediaStore 监听

`MediaStoreDataSource.observeMedia()`：

- `callbackFlow` 内保存 `ProducerScope`；
- 注册图片/视频 `ContentObserver`；
- `onChange` 用 500ms 防抖，防抖后在 `Dispatchers.IO` 查询；
- 首次订阅立即查询一次；
- `awaitClose` 注销 observer、移除待执行 Runnable。

`getMediaFlow()` / `getMediaFlowSimple()` 保留为 `observeMedia()` 的别名，避免影响调用方。

### 3.4 修复运行时导航崩溃

`nav_graph.xml` 中 `bucketId` 参数：

```xml
android:name="bucketId"
app:argType="long"
android:defaultValue="-1L"
```

原值 `-1` 会被 Navigation 当作 integer，启动时抛：

```text
XmlPullParserException: Type is long but found integer: -1
```

## 4. 验证结果

```powershell
$env:JAVA_HOME="D:\Tools\Android Studio-2025\IDE\jbr"
Set-Location "D:\study\program\GitHub\Album"
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain
```

结果：

- `:app:assembleDebug`：BUILD SUCCESSFUL
- `:app:testDebugUnitTest`：BUILD SUCCESSFUL（仅示例测试）
- `:app:lintDebug`：BUILD SUCCESSFUL

设备验证：

- Pixel_4 AVD / Android 16 / API 36 安装成功；
- 授予 `READ_MEDIA_IMAGES`、`READ_MEDIA_VIDEO` 后启动成功；
- 相册页显示 `MyCamera` 相册（1 项），封面为相机项目拍摄的照片；
- 点击相册能进入媒体网格并加载缩略图。

## 5. 遗留问题

本次只解决“编译失败 + 启动崩溃”。运行中仍存在：

- 首次安装无权限时相册页空白；
- 图片查看器未绑定 PagerAdapter，进入后黑屏；
- `item_media.xml` 高度为 `match_parent`，网格项被拉成长条；
- Android 11+ 删除/移入回收站未真正执行；
- 搜索/时间线点击无动作；
- 设置中的网格列数未应用到媒体网格。

这些已在 `CLAUDE.md` 第 5 节按优先级记录，不属于本次 KSP 修复范围。
