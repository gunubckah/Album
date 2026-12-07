# Album 项目工作手册

> 最后校准：2026-12-07  
> 项目路径：`D:\study\program\GitHub\Album`  
> 包名：`com.hongshengli.album`

## 1. 项目定位

Android 本地相册应用，目标能力包括相册分组、照片/视频浏览、搜索、回收站、设置，以及后续的编辑、隐私相册、视频播放等扩展功能。当前是 **单 Activity + Navigation + Fragment + ViewBinding** 的 MVVM 项目，不是 Compose 项目。

## 2. 构建环境

| 项 | 当前值 |
|---|---|
| AGP | 9.0.1 |
| Gradle | 9.1.0 |
| Kotlin | 2.2.0（AGP 内置 Kotlin） |
| KSP | 2.3.9 |
| Hilt | 2.61 |
| Room | 2.8.5 |
| compileSdk / targetSdk | 36 / 36 |
| minSdk | 24 |
| Java 编译目标 | 11 |
| 构建 JDK | `D:\Tools\Android Studio-2025\IDE\jbr` |

Windows 下构建前必须设置 `JAVA_HOME`，否则 Gradle 可能使用 JDK 8 并报 “Android Gradle plugin requires Java 17”：

```powershell
$env:JAVA_HOME="D:\Tools\Android Studio-2025\IDE\jbr"
Set-Location "D:\study\program\GitHub\Album"
.\gradlew.bat :app:assembleDebug --console=plain
```

其他常用命令：

```powershell
.\gradlew.bat :app:testDebugUnitTest --console=plain
.\gradlew.bat :app:lintDebug --console=plain
```

APK：`app\build\outputs\apk\debug\app-debug.apk`

adb：`D:\SDK\AndroidStudio\platform-tools\adb.exe`  
模拟器：`D:\SDK\AndroidStudio\emulator\emulator.exe`，已验证 AVD 为 `Pixel_4`（Android 16 / API 36）。

## 3. 目录与职责

```text
com.hongshengli.album
├── di/           Hilt 模块：AppModule、DatabaseModule、RepositoryModule
├── domain/
│   ├── model/    Media、Album、MediaType
│   ├── repository/ MediaRepository、AlbumRepository
│   └── usecase/  查询、搜索、删除、移入回收站等用例
├── data/
│   ├── repository/ MediaRepositoryImpl、AlbumRepositoryImpl
│   └── source/local/
│       ├── mediastore/ MediaStoreDataSource
│       ├── room/       AlbumDatabase、Favorite/Trash Entity 与 DAO
│       └── datastore/  SettingsDataSource
├── ui/
│   ├── main/     MainActivity + 底部导航
│   ├── album/    相册列表
│   ├── media/    相册内媒体网格
│   ├── timeline/ 时间线
│   ├── search/   搜索
│   ├── viewer/   图片查看
│   ├── settings/ 设置
│   └── trash/    回收站
└── utils/        DateUtils 等
```

## 4. 关键运行链路

1. `AlbumApplication` 使用 `@HiltAndroidApp`。
2. `MainActivity` 承载 `NavHostFragment` 和 `BottomNavigationView`。
3. `AlbumListFragment` 通过 `AlbumListViewModel` → `GetAlbumsUseCase` → `AlbumRepository` → `MediaStoreDataSource` 读取 MediaStore。
4. 点击相册进入 `MediaGridFragment`，通过 `bucketId` 查询该 Bucket 的图片/视频。
5. `MediaStoreDataSource.observeMedia()` 用 `ContentObserver` 监听 MediaStore，500ms 防抖后重新查询，查询在 IO 线程执行。
6. 删除入口目前调用 `moveToTrash()`；Android 11+ 分支尚未真正调用系统 Trash API。

## 5. 当前真实进度（2026-12-07）

### 已验证可用

- `:app:assembleDebug` 成功。
- `:app:testDebugUnitTest` 成功（目前只有示例测试，不代表业务覆盖）。
- `:app:lintDebug` 成功，主要是依赖版本和 Android 14 部分照片访问警告。
- APK 可安装、可启动。
- 授权媒体权限后，相册列表能读取到 `MyCamera` Bucket，并显示封面、名称、数量。
- 相册首页固定展示“所有照片”虚拟相册：封面取最新 Bucket 封面，数量为图片+视频总数；点击后以 `bucketId = -1` 打开全部媒体网格。
- 相册首页和媒体网格页标题已做顶部系统栏避让；媒体网格项为 1:1 正方形。
- 点击相册能进入媒体网格，图片缩略图可加载。
- 设置页主题/列数/回收站入口布局存在。
- 搜索页有输入框、防抖查询和空状态逻辑。
- 时间线页有按日期分组逻辑。

### 关键缺口

| 优先级 | 问题 | 现状 |
|---|---|---|
| P0 | 首次安装未授权时相册页空白 | `AlbumListFragment.onViewCreated()` 发现无权限直接 `return`，没有发起请求，也没有跳转权限页；`fragment_permission.xml` 未接入导航图。 |
| P0 | 图片查看器没有图片 | `ImageViewerFragment` 未创建/绑定 `PagerAdapter`，只设置了关闭按钮和沉浸模式；进入后是黑屏。 |
| P0 | Android 11+ 删除无效果 | `MediaRepositoryImpl.moveToTrash()` 的 `SDK >= R` 分支只有注释，没有 `createTrashRequest`；`deleteSelected()` 也只调用 `moveToTrash()`。 |
| P1 | 网格列数设置未生效 | 设置页能保存 `gridColumns`，但 `MediaGridFragment` 固定使用 3 列，未读取设置。 |
| P1 | 搜索/时间线点击无动作 | `SearchFragment` 的点击回调是空实现；时间线跳转参数也未完整绑定。 |
| P1 | 删除/回收站未闭环 | `TrashFragment` 是占位文案；`restoreFromTrash()` 只删 Room 记录，未恢复 MediaStore 文件；30 天清理未接入定时任务。 |
| P1 | MediaStore 查询未过滤 pending/trash | 图片/视频查询没有 `IS_PENDING = 0`、`IS_TRASHED = 0` 条件，可能显示写入中的文件或回收站内容。 |
| P2 | 切换筛选会累积协程 | `MediaGridViewModel.loadMedia()` 每次启动新 collector，未保存并取消上一个 Job。 |
| P2 | 默认视图/视频自动播放未接线 | `SettingsDataSource` 有字段和 ViewModel 方法，但没有消费方。 |
| P2 | 无业务测试 | `test`/`androidTest` 只有模板 `ExampleUnitTest` / `ExampleInstrumentedTest`。 |

## 6. 构建报错修复记录（2026-12-07）

原始报错：

```text
Execution failed for task ':app:kspDebugKotlin'.
> A failure occurred while executing com.google.devtools.ksp.gradle.KspAAWorkerAction
   > unexpected jvm signature V
```

根因不是业务代码语法，而是 **Room 2.6.1 与 Kotlin 2.2 / KSP2 不兼容**：Room 编译器在处理返回 `Unit` 的 DAO 方法时，把 JVM 的 `V`（void）签名当成未知类型。

修复过程：

1. Room `2.6.1` → `2.8.5`，解决 `unexpected jvm signature V`。
2. 升级后暴露 Hilt/Dagger `2.51.1` 在 KSP2 下处理 `@Binds` 的 `KSTypeArgument.type is null` 崩溃，Hilt `2.51.1` → `2.61`。
3. `app/build.gradle.kts` 中原本被注释的 `alias(libs.plugins.hilt.android)` 恢复启用；否则 Hilt 编译器生成组件后缺少字节码转换，运行时会找不到 `Hilt_*` 父类。
4. `MediaStoreDataSource` 里三份未完成的 Flow 代码（`trySend(Unit)`、错误的 `kotlinx.coroutines.launch`）合并为一个正确的 `observeMedia()`：注册 `ContentObserver`、IO 查询、500ms 防抖、`awaitClose` 注销。
5. 运行时又发现 `nav_graph.xml` 的 `bucketId` 是 `long`，默认值写成 `-1`，Navigation 抛 `Type is long but found integer`；改为 `-1L` 后 App 可启动。

详细记录见 `docs/build_fix.md`。

## 7. 后续建议顺序

1. 接通首次启动权限流程：无权限时展示 `fragment_permission` 或直接请求；授权后立即刷新相册。
2. 完成 `ImageViewerFragment`：PagerAdapter、左右滑动、Coil 加载、缩放/双击、沉浸模式退出。
3. 将设置中的 2/3/4 列接入相册列表和媒体网格；网格项已统一为 1:1。
4. 打通删除/回收站：Android 11+ `MediaStore.createTrashRequest`，低版本 Room 软删除；恢复和清空要同时处理文件与数据库。
5. 补 MediaStore 查询过滤和分页，避免 pending/trash 混入。
6. 给 ViewModel 的 Flow 收集加 Job 管理，补真实单元测试。

## 8. 约定

- 不要仅凭 `docs/progress.md` 的旧 ✅ 判断功能完成；该文档曾把“骨架存在”记成“已完成”，以本手册第 5 节和实际运行结果为准。
- 修改 MediaStore 查询时同时考虑 Android 13+ 的 `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO`、Android 14 的部分照片访问，以及 Android 10 及以下的 `READ_EXTERNAL_STORAGE`。
- 删除/回收站相关改动必须区分 Android 11+ 系统 Trash 与低版本应用内软删除，不能只改 UI。

## 9. 2026-12-07 “所有照片”入口实现

- 领域模型 `Album` 增加 `ALL_PHOTOS_ID = -1L`、`ALL_PHOTOS_NAME = "所有照片"`。
- `AlbumRepositoryImpl.queryAlbums()` 在真实 Bucket 列表前插入一个虚拟 `Album`：
  - `id = -1L`
  - `name = "所有照片"`
  - `mediaCount = 所有 Bucket 的图片 + 视频数量之和`
  - `coverUri = 最近修改 Bucket 的封面`
- `AlbumListFragment` 点击后把 `bucketId = -1`、`albumName = "所有照片"` 传给 `MediaGridFragment`。
- `MediaGridViewModel` 识别 `bucketId == Album.ALL_PHOTOS_ID` 时走 `GetMediaStreamUseCase(MediaType.ALL)`，即全部图片和视频。
- `item_media.xml` 改为 `ConstraintLayout + 1:1 FrameLayout`，网格项固定正方形，避免被 RecyclerView 拉成长条。
- `ui/common/InsetsUtils.kt` 提供 `View.applyTopSystemBarPadding()`，相册首页和媒体网格页的根布局已接入，标题不再被状态栏裁切。

验证：Pixel_4 AVD / Android 16 上首页显示“所有照片 1 项”和 `MyCamera 1 项`；点击“所有照片”进入标题为“所有照片”的网格页，缩略图 356×356 正方形显示。
