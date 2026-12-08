# Album 项目工作手册

> 最后校准：2026-12-08  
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
6. 删除分两条链路：预览页单张删除已使用 `MediaStore.createDeleteRequest()`（Android 11+）或 `ContentResolver.delete`（低版本）；网格页批量删除仍走 `moveToTrash()`，其 Android 11+ 系统 Trash 分支尚未实现。

## 5. 当前真实进度（2026-12-08）

### 已验证可用

- `:app:assembleDebug` 成功。
- `:app:testDebugUnitTest` 成功（目前只有示例测试，不代表业务覆盖）。
- `:app:lintDebug` 成功，主要是依赖版本和 Android 14 部分照片访问警告。
- APK 可安装、可启动。
- 授权媒体权限后，相册列表能读取到 `MyCamera` Bucket，并显示封面、名称、数量。
- 相册首页固定展示“所有照片”虚拟相册：封面取最新 Bucket 封面，数量为图片+视频总数；点击后以 `bucketId = -1` 打开全部媒体网格。
- 相册首页和媒体网格页标题已做顶部系统栏避让；媒体网格项为 1:1 正方形。
- 首次安装未授权时不再空白：进入相册自动拉起系统权限面板，用户拒绝后才展示授权卡片和对话框；Android 14 的“仅选择部分照片”也能进入首页并显示已选媒体。
- 相册首页在 Tab 切换、进入预览后返回时不再空白：`AlbumListFragment.onDestroyView()` 重置 `contentInitialized` 并取消 `stateJob`，下次创建 View 时重新绑定 adapter 和状态订阅。
- 时间线、搜索、设置页已补 `applyTopSystemBarPadding()`，标题和搜索框不再贴状态栏。
- 深色模式切换不再闪烁：设置页程序化 `check()` 通过 `isSyncingThemeSelection` 屏蔽监听器，`applyTheme()` 跳过相同模式；`AlbumApplication` 启动时从 DataStore 恢复主题，进程重启后仍保持深色。
- 点击相册能进入媒体网格，图片缩略图可加载。
- 点击缩略图可进入照片预览页：图片正常显示，标题为 `1 / N`，打开时内容从 0.92 倍缩放到全屏，返回后网格页不空白。
- 预览页右上角竖三点菜单可用：分享拉起系统分享面板，详情展示照片元数据，删除经二次确认和系统授权后从 MediaStore 移除并刷新 `1 / N`；删除最后一张后返回网格空态。
- 设置页主题/列数/回收站入口布局存在。
- 搜索页有输入框、防抖查询和空状态逻辑。
- 时间线页有按日期分组逻辑。

### 关键缺口

| 优先级 | 问题 | 现状 |
|---|---|---|
| P0 | ~~首次安装未授权时相册页空白~~ | 已于 2026-12-08 修复：无权限时先自动申请系统权限，拒绝后才展示授权卡片和对话框；详见 `docs/fix_blank_home.md`。 |
| P0 | ~~切换 Tab 或预览返回后相册首页空白~~ | 已于 2026-12-08 修复：`onDestroyView()` 重置 `contentInitialized` 并取消 `stateJob`，View 重建后重新绑定 adapter/订阅；详见 `docs/fix_home_blank_after_return.md`。 |
| P1 | ~~时间线/搜索顶部标题贴近状态栏~~ | 已于 2026-12-08 修复：两个 Fragment 补充 `applyTopSystemBarPadding()`，设置页同步处理；详见 `docs/fix_insets_dark_theme.md`。 |
| P1 | ~~深色模式切换时整页闪烁~~ | 已于 2026-12-08 修复：屏蔽程序化 RadioGroup 选中回调，跳过相同夜间模式；Application 启动恢复持久化主题；详见 `docs/fix_insets_dark_theme.md`。 |
| ~~P0~~ | ~~图片查看器没有图片/进入黑屏~~ | 已于 2026-12-08 修复：`ViewerViewModel` 按 `bucketId`/`mediaType` 查询媒体，`ViewerPagerAdapter` + Coil 显示每页；首帧用点击 URI 占位，图片内容做 0.92→1.0 缩放；详见 `docs/fix_viewer_zoom.md`。 |
| P0 | 网格批量删除在 Android 11+ 仍无效果 | `MediaRepositoryImpl.moveToTrash()` 的 `SDK >= R` 分支只有注释，没有 `createTrashRequest`；`deleteSelected()` 也只调用 `moveToTrash()`。预览页单张删除已单独打通，见第 13 节。 |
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

1. ~~接通首次启动权限流程~~：已完成，`AlbumListFragment` 首次无权限自动申请，拒绝后展示卡片/对话框，授权后原地刷新；后续只需按真机系统版本复测。
2. ~~完成 `ImageViewerFragment` 基础预览~~：已补 `PagerAdapter`、Coil 加载、首帧占位、打开缩放，以及右上角分享/详情/删除；后续再做双指缩放/双击和视频播放。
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

## 10. 2026-12-08 空白首页修复

### 现象

真机截图进入相册首页后只有顶部“相册”标题和底部导航，正文完全空白；没有“暂无相册”或加载提示。

### 根因

`AlbumListFragment.onViewCreated()` 在无媒体权限时直接：

```kotlin
if (!PermissionHelper.hasPermissions(requireContext())) {
    return
}
```

这行 `return` 发生在 `setupRecyclerView()` 和 `observeState()` 之前，导致：

- RecyclerView 没有设置 LayoutManager 和 Adapter；
- 没有订阅 `AlbumListViewModel.state`；
- 没有调用 `loadAlbums()`；
- 没有展示 `emptyText` 或发起系统权限请求。

所以页面只渲染了静态的 Toolbar 和 BottomNavigation，正文是空的。`fragment_permission.xml` 虽然存在，但没有 Fragment/导航接入，也不会自动出现。

### 修复

- `PermissionHelper.hasMediaAccess()`：Android 14+ 额外识别 `READ_MEDIA_VISUAL_USER_SELECTED`，兼容“仅选择部分照片”。
- `AndroidManifest.xml` 声明 `READ_MEDIA_VISUAL_USER_SELECTED`。
- `AlbumListFragment`：
  - `registerForActivityResult(RequestMultiplePermissions)` 发起系统权限请求；
  - 首次无权限且 SharedPreferences 中没有申请记录时，自动拉起系统权限面板，不先弹 App 对话框；
  - 已申请过则只展示提示卡片：可再次申请时文案为“点击此处授予权限”，系统已标记“不再询问”时为“点击此处前往设置”；
  - 系统回调仍未授权时再弹 `MaterialAlertDialogBuilder`，按钮根据 `shouldShowRequestPermissionRationale()` 动态变化：
    - 可申请：正面“授予权限”重新拉起系统面板，负面“前往设置”；
    - 不可申请（例如在系统设置中关闭权限）：正面“前往设置”，负面“取消”，不再调用无效的 `requestPermissions()`；
  - 卡片点击同样分流：有 rationale 时重新申请，无 rationale 时直接打开应用设置页；
  - 权限授予后 `setupContentIfNeeded()` 原地初始化 RecyclerView、订阅状态并加载相册；
  - `onResume()` 检查从系统设置返回后的授权结果；若权限被撤销，`resetContentForPermissionLoss()` 取消 `stateJob`、清空 adapter 并隐藏旧列表，再显示授权卡片；
  - `permissionRequestInFlight` 防止权限面板显示期间重复处理；`onDestroyView()` 关闭并释放对话框。
- `AlbumListViewModel` 移除 `init { loadAlbums() }`，改由 Fragment 在权限通过后调用；增加 `loadJob`，重复加载前取消上一次 Job，避免多次授权/返回累积 collector。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 AVD / Android 16：
  - 撤销全部媒体权限后启动：自动弹出系统权限面板；
  - 系统面板“Allow all”：首页显示“所有照片 1 项”和“MyCamera 1 项”；
  - “Don't allow”：回到 App 后显示权限对话框和占位卡片，不再空白；
  - 拒绝后切到时间线再回相册：只显示占位卡片，不重复弹系统框；
  - 授权后在系统设置中关闭“Photos and videos”再返回：首页清空旧内容并显示“点击此处前往设置”（Android 16 首次撤销后仍可申请时会显示“点击此处授予权限”并正常拉起系统面板）；
  - 再次拒绝后点击卡片：直接打开应用设置页，不再出现“App 对话框 → 系统无响应 → denied → App 对话框”的循环；
  - “Allow limited access”并选择 1 张照片：`READ_MEDIA_VISUAL_USER_SELECTED=granted`，首页正常显示该照片所属相册和“所有照片 1 项”。

截图：`build/album_auto_permission_prompt.png`、`build/album_auto_permission_denied.png`、`build/album_auto_permission_card.png`、`build/album_auto_permission_granted.png`、`build/album_auto_permission_reentry.png`、`build/album_after_settings_revoke.png`、`build/album_revoke_permanent_card.png`、`build/album_revoke_open_settings.png`。

详细记录见 `docs/fix_blank_home.md`。

## 11. 2026-12-08 照片预览页黑屏/闪烁与缩放转场修复

### 根因

- `ImageViewerFragment` 只创建了 `ViewPager2`，没有 Adapter，也没有查询 MediaStore；页面只有黑色背景，因此进入后持续黑屏。
- 原实现 `onViewCreated()` 立即进入沉浸模式，状态栏/导航栏显隐与 Fragment 切换叠加，形成额外视觉跳变。
- 退出时预览页 Toolbar 未先隐藏，会和网格页标题同时绘制。

### 实现

- `ViewerViewModel` 注入 `GetMediaStreamUseCase` / `GetMediaByAlbumUseCase`，按导航参数 `bucketId`、`mediaType` 查询与网格一致的列表。
- 新增 `ViewerPagerAdapter`：每页一个全屏 `ImageView`，Coil 加载，成功/失败回调 Fragment。
- `MediaGridFragment` 点击缩略图时传 `startIndex`、`bucketId`、`mediaType`、`startUri`。
- `fragment_image_viewer.xml` 增加 `preview_overlay`：先用 `startUri` 铺首帧，当前页解码完成后 180ms 交叉淡出；1200ms 兜底强制显示 Pager。
- 只对 `preview_overlay` 和 `ViewPager2` 做 `0.92f → 1.0f`、260ms 缩放，根布局保持纯黑，避免缩放时透出下层网格。
- Toolbar/底部栏补系统栏 inset，预览页强制浅色系统栏图标，退出恢复。
- 返回前隐藏预览页 Toolbar/底部栏，再 `navigateUp()`，不叠加整页退场动画，避免标题重叠。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：点击 `MyCamera` 缩略图首帧即显示照片；5 倍动画速度下可见缩放中间帧；预览页标题 `1 / 1` 避开状态栏；返回网格无标题重叠、无空白。
- 截图：`build/viewer_zoom_final_open1.png`、`build/viewer_zoom_final_open3.png`、`build/viewer_zoom_final_back.png`、`build/viewer_zoom_slow1.png`；修复前黑屏对照 `build/viewer_before_open1.png`、`build/viewer_before_open3.png`。
- 详细记录见 `docs/fix_viewer_zoom.md`。

## 12. 2026-12-08 相册首页卡片连续返回后被拉长修复

### 根因

`item_album.xml` 原为 `CardView > LinearLayout(wrap_content)`，封面 `ImageView` 使用 `height=0dp + layout_weight=1`。权重子项放在 `wrap_content` 父布局内，首次测量只按 `minHeight` 得到高度；从预览页返回后 RecyclerView 重新测量，权重子项拿到剩余高度，卡片被纵向撑长。

### 修复

- 根布局改为 `ConstraintLayout`，`layout_height="wrap_content"`；
- `album_cover` 宽高改为 `0dp`，约束左右和顶部，并设置 `layout_constraintDimensionRatio="1:1"`；
- `album_info` 约束在封面下方，高度 `wrap_content`；
- 删除 `layout_weight` 和固定 `minHeight`。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：封面稳定 496×496，卡片 647px；走完“所有照片 → 预览 → 连续返回”并重复两轮，尺寸不变。
- 截图：`build/album_card_fixed_after_back.png`、`build/album_card_fixed_repeat.png`；修复前见 `build/album_stretch_after_back.png`。
- 详细记录见 `docs/fix_album_card_stretch.md`。

## 13. 2026-12-08 预览页右上角操作菜单（分享 / 详情 / 删除）

### 结构调整

- `fragment_image_viewer.xml` 移除底部 `bottom_bar`、`btn_share`、`btn_info`、`btn_delete`，照片区域恢复全屏。
- Toolbar 右侧新增 `btn_more`：56dp `ImageButton`、`@drawable/ic_more_vert`、白色 tint、`contentDescription="@string/viewer_more_actions"`。
- 菜单改为页面内下拉面板，而不是 `PopupMenu`：
  - `menu_scrim` 全屏透明，点击收起；
  - `menu_panel` 位于 Toolbar 下方右对齐，168dp 宽、12dp 圆角、`@drawable/bg_viewer_menu` 背景；
  - `menu_share` / `menu_details` / `menu_delete` 三个 48dp 行，删除使用 `?attr/colorError`。
- 不使用 `MaterialCardView` elevation，减少模拟器在弹窗/阴影层关闭后的合成残影。

### 交互

- `btn_more` 展开/收起；面板 `alpha 0→1`、`translationY -8dp→0`，120ms。
- 菜单展开时返回键先收菜单；`onPause()`、`onDestroyView()`、`closeViewer()` 均收起菜单。
- 分享：`ACTION_SEND` + `EXTRA_STREAM` + `ClipData` + `FLAG_GRANT_READ_URI_PERMISSION`，`createChooser` 打开系统分享面板。
- 详情：对话框展示文件名、类型、尺寸、大小、视频时长、拍摄时间、加入时间、所属相册、位置；`DATE_TAKEN` 兼容毫秒/秒。
- 删除：
  - 先二次确认；
  - API 30+：`MediaStore.createDeleteRequest()` + `StartIntentSenderForResult`；
  - API 29：捕获 `RecoverableSecurityException`，读取 `userAction.actionIntent.intentSender`；
  - API 28 及以下：`ContentResolver.delete`；
  - 删除成功后从 `ViewerViewModel` 当前列表移除，剩余非空刷新 `1 / N`，为空则关闭预览页返回网格。

### 数据层

- `MediaRepository.deleteMediaByUri(uri)`。
- `MediaRepositoryImpl.deleteMediaByUri()` 检查删除行数，0 行返回失败。
- `DeleteMediaUseCase.invoke(media: Media)`。
- `ViewerViewModel.deleteMedia(media)` / `removeMedia(mediaId)`；索引按剩余列表收敛。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：菜单展开正常；详情显示 `album_test_7.png`、`1080 × 2280`、`941.2 KB`、拍摄/加入时间、`AlbumTest`、位置未知；系统分享面板显示照片缩略图和可用目标；系统删除授权 “Allow Album to delete this photo?”；删除 `1 / 2` 后变 `1 / 1` 并停留预览；删除最后一张后返回网格空态。
- 截图：`build/inline_menu_open.png`、`build/inline_menu_details_ok.png`、`build/inline_menu_share.png`、`build/inline_menu_delete_confirm.png`、`build/inline_menu_delete_system.png`。
- 模拟器 `adb screencap` 在系统授权返回后可能残留菜单图像，`uiautomator dump` 已确认 `menu_panel` 为 `GONE`，点击残影不触发任何动作；属于模拟器截图/合成层问题，不是页面真实状态。
- 详细记录见 `docs/fix_viewer_actions.md`。

## 14. 2026-12-08 视频预览自动播放与控制条

### 结构

- `item_viewer_page.xml` 从单 `ImageView` 改为 `FrameLayout`：
  - `viewer_image` 图片页；
  - `video_player`（`androidx.media3.ui.PlayerView`，`use_controller=false`，`resize_mode=fit`）；
  - `video_controls` 底部渐变控制条，含 `video_seek`、`video_current_time`、`video_total_time`；
  - `video_play_pause` 72dp 居中圆形播放/暂停按钮。
- 图片页隐藏视频控件；视频页隐藏 `viewer_image`。

### 播放逻辑

- `ViewerPagerAdapter` 每个视频页持有独立 `ExoPlayer`，只有当前 ViewPager2 选中页播放。
- `onViewAttachedToWindow` 恢复、`onViewDetachedFromWindow` 暂停、`onViewRecycled` 释放；`ImageViewerFragment.onDestroyView()` 调 `releaseAll()`。
- `onPageSelected` 用 `PAYLOAD_PLAY` / `PAYLOAD_PAUSE` 只切换播放状态，不整页重绑。
- `setActivePosition()` 用 `RecyclerView.post()` 延后一帧，避免滚动回调内 `notifyItemChanged` 触发 `Cannot call this method in a scroll callback`。
- `onResume` / `onPause` 调 `setResumed()`；用户手动暂停的页面恢复时不会被强制播放。
- 播放结束显示播放图标；点击中心按钮先 `seekTo(0)` 再播放。
- `SeekBar.max=1000`，拖动时只更新时间文本，松手 `seekTo`；播放中每 250ms 刷新进度。
- 时间格式复用 `DateUtils.formatDuration()`，显示如 `0:05 / 0:08`。
- 控制条监听系统栏 inset，底部追加导航栏高度。

### Lint

Media3 的 `@UnstableApi` 在 Adapter 类内部用 `@OptIn(UnstableApi::class)` 消化；若直接标 `@UnstableApi`，所有调用方都会被 Lint 判 `UnsafeOptInUsageError`。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：打开 8 秒视频自动播放 `0:02 / 0:08`；结束 `0:08 / 0:08`；中心按钮重播；拖动到 `0:05 / 0:08`；滑到下一张再回来自动继续 `0:03 / 0:08`。
- 截图：`build/video_player_8s.png`、`build/video_player_paused.png`、`build/video_player_replay.png`、`build/video_player_seek.png`、`build/video_back_autoplay.png`、`build/video_player_final.png`。
- 测试片由静态截图生成，画面里的“照片详情”对话框是视频内容，不是 App UI。
- 详细记录见 `docs/fix_video_player.md`。

## 15. 2026-12-08 搜索结果打开预览并返回搜索页

### 原因

- `SearchFragment` 的 `MediaGridAdapter.onClick` 为空实现，点击结果没有导航。
- 预览页默认按 `bucketId` 重新查询全部媒体，搜索结果直接复用 `startIndex` 会打开错误的照片。

### 实现

- `SearchFragment` 点击结果时收起输入法，`navigate(action_search_to_viewer)` 并传：
  - `startIndex`；
  - `startUri`；
  - `searchQuery`。
- `nav_graph.xml` 的 `imageViewerFragment` 新增 `searchQuery` 参数，默认空串。
- `ViewerViewModel` 注入 `SearchMediaUseCase`；`searchQuery` 非空时按同一关键词加载列表，确保预览列表和搜索结果同源同序。
- `ImageViewerFragment` 优先用 `startUri` 在列表中找到点击项，找不到才回退 `startIndex`。
- 返回搜索页时：
  - `SearchViewModel` 保留 `query` / `uiState`；
  - `onViewCreated` 把关键词写回输入框；
  - `lastScrollPosition` 在 `onDestroyView` 保存，首次 `submitList` 完成后恢复一次。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：搜索 `png` 得到 4 张，点击第 3 张进入 `3 / 4`；返回后关键词 `png` 和 4 张结果仍在；点击第 1 张进入 `1 / 4`，再次返回状态保持。
- 截图：`build/search_results_png.png`、`build/search_open_viewer.png`、`build/search_back_final.png`、`build/search_open_viewer_first.png`。
- 预览页截图的菜单残影是模拟器合成层残留，`uiautomator dump` 无 `menu_panel`。
- 详细记录见 `docs/fix_search_viewer_navigation.md`。

