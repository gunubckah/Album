# 相册 App 需求实现进度

> 最后更新：2026-12-08（权限、返回空白、顶部避让、主题、预览页、相册卡片比例、预览页操作菜单、视频播放与搜索预览）

> **2026-12-07 校准说明**：下方原有表格把“类/布局骨架存在”较多地记成了 ✅。本次实际构建、安装、启动和页面点击验证后，发现部分能力仍不可用。请优先阅读本节；旧表仅保留为早期规划记录。

## 0.8 2026-12-08 搜索结果打开预览并返回搜索页

### 现象

搜索页结果可以显示，但点击缩略图无反应；无法进入详情，也无法返回。

### 原因

- `SearchFragment` 的 `MediaGridAdapter.onClick` 是空实现。
- 仅补导航仍会错位：预览页默认按 `bucketId` 重新查询全部媒体，`startIndex` 不是搜索结果中的位置。

### 修改

- `SearchFragment` 点击结果时收起输入法，导航 `action_search_to_viewer`，传 `startIndex`、`startUri`、`searchQuery`。
- `nav_graph.xml` 的 `imageViewerFragment` 新增 `searchQuery` 参数。
- `ViewerViewModel` 注入 `SearchMediaUseCase`；`searchQuery` 非空时按同一关键词加载列表，保证预览列表与搜索结果同源同序。
- `ImageViewerFragment` 优先按 `startUri` 在列表中定位，找不到才回退 `startIndex`。
- 返回搜索页时：
  - `SearchViewModel` 保留 `query` 和结果；
  - View 重建后把关键词写回输入框；
  - `lastScrollPosition` 记录并恢复列表位置。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：搜索 `png` 得到 4 张；点击第 3 张进入标题 `3 / 4`；返回后关键词 `png` 和 4 张结果仍在；点击第 1 张进入 `1 / 4`，再次返回搜索页状态保持。
- 截图：`build/search_results_png.png`、`build/search_open_viewer.png`、`build/search_back_final.png`、`build/search_open_viewer_first.png`。
- 预览页截图的菜单残影已由 `uiautomator dump` 确认为模拟器合成层残留，`menu_panel` 不存在。
- 详细记录见 `docs/fix_search_viewer_navigation.md`。

---

## 0.7 2026-12-08 视频预览自动播放与控制条

### 需求

打开视频详情页即自动播放，中心播放/暂停，底部进度条、当前时间与总时长，并支持拖动和重播。

### 修改

- `item_viewer_page.xml` 改为 `FrameLayout`：`viewer_image` + Media3 `PlayerView` + 底部控制条 + 72dp 中心播放按钮。
- `ViewerPagerAdapter` 每个视频页持有独立 `ExoPlayer`：
  - 仅当前选中页播放；
  - `onViewAttachedToWindow` 恢复、`onViewDetachedFromWindow` 暂停、`onViewRecycled` 释放；
  - 切页使用 `PAYLOAD_PLAY` / `PAYLOAD_PAUSE`，不整页重绑；
  - `setActivePosition()` 用 `RecyclerView.post()` 延后一帧，避免 `onPageSelected` 处于滚动回调时 `notifyItemChanged` 触发 `Cannot call this method in a scroll callback`。
- 中心按钮：播放中暂停；暂停/结束后播放；`STATE_ENDED` 时先 `seekTo(0)` 重播。
- 进度条：`max=1000`，拖动时只更新时间文本，松手 `seekTo`；播放中每 250ms 刷新。
- 时间显示：`video_current_time` / `video_total_time`，复用 `DateUtils.formatDuration()`。
- 底部控制条监听系统栏 inset，追加导航栏高度。
- `ImageViewerFragment`：`onPageSelected` 设活动页；`onResume` 恢复；`onPause` 暂停；`onDestroyView` 释放全部播放器。
- Adapter 使用 `@OptIn(UnstableApi::class)` 内部消化 Media3 opt-in，修复 Lint 的 14 个 `UnsafeOptInUsageError`。
- 新增 `bg_video_play_button`、`bg_video_controls`、`ic_play_arrow`、`ic_pause` 及 `viewer_play`、`viewer_pause`、`viewer_video_error`。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：打开 8 秒视频自动播放，`0:02 / 0:08`；播放结束 `0:08 / 0:08`；点击中心按钮从 0 重播；暂停后拖动到 `0:05 / 0:08`；滑到下一张再滑回自动继续 `0:03 / 0:08`；滑页 logcat 无 RecyclerView 滚动回调告警。
- 截图：`build/video_player_8s.png`、`build/video_player_paused.png`、`build/video_player_replay.png`、`build/video_player_seek.png`、`build/video_back_autoplay.png`、`build/video_player_final.png`。
- 测试视频为静态截图生成的 8 秒 H.264，画面里的“照片详情”对话框属于视频内容，不是 App UI。
- 详细记录见 `docs/fix_video_player.md`。

---

## 0.6 2026-12-08 预览页右上角操作菜单（分享 / 详情 / 删除）

### 需求

把原先位于预览页底部的分享、详情、删除，改为右上角竖向三点菜单，并让三个动作真实可用。

### 修改

- 删除 `fragment_image_viewer.xml` 底部 `bottom_bar` 和三个按钮，图片恢复全屏。
- Toolbar 右侧新增 `btn_more`（56dp、白色竖向三点），点击展开页面内下拉面板 `menu_panel`；全屏透明 `menu_scrim` 负责点空白收起。
- 菜单使用普通 `LinearLayout` + `bg_viewer_menu` 圆角背景，不再使用 `PopupMenu`/`MaterialCardView` elevation，避免弹窗关闭后的合成残影。
- 分享：`ACTION_SEND` + `EXTRA_STREAM` + `ClipData` + 读权限，`createChooser` 拉起系统分享。
- 详情：对话框展示文件名、类型、尺寸、大小、视频时长、拍摄/加入时间、相册、位置。
- 删除：
  - 二次确认；
  - Android 11+ 使用 `MediaStore.createDeleteRequest` + `StartIntentSenderForResult`；
  - Android 10 捕获 `RecoverableSecurityException` 走系统授权；
  - 低版本 `ContentResolver.delete`；
  - 删除后从 `ViewerViewModel` 当前列表移除并刷新 `1 / N`，最后一张删除后返回网格。
- 新增 `MediaRepository.deleteMediaByUri()`、`DeleteMediaUseCase.invoke(media)`；`ViewerViewModel` 增加 `deleteMedia()` / `removeMedia()`。
- 返回键在菜单展开时先收菜单；`onPause()`、`onDestroyView()`、`closeViewer()` 都会收起菜单。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：菜单展开、详情对话框、系统分享面板、系统删除授权均正常；删除 `1 / 2` 后变 `1 / 1` 并停留预览，删除最后一张后返回网格空态。
- 截图：`build/inline_menu_open.png`、`build/inline_menu_details_ok.png`、`build/inline_menu_share.png`、`build/inline_menu_delete_confirm.png`、`build/inline_menu_delete_system.png`。
- 详细记录见 `docs/fix_viewer_actions.md`。

---

## 0.5 2026-12-08 相册首页卡片连续返回后被拉长修复

### 现象

“相册首页 → 所有照片 → 点击缩略图进入预览 → 连续返回首页”后，两张相册卡片的封面从方形变成竖长条，文件数量区域同时被拉高。

### 根因

`item_album.xml` 的 `CardView > LinearLayout(wrap_content)` 中，封面 `ImageView` 使用 `height=0dp + weight=1`。权重子项位于 `wrap_content` 父布局内，首次测量拿不到高度，只按 `minHeight` 显示；预览返回后 RecyclerView 重新测量，权重子项拿到剩余高度，卡片被撑长。

### 修复

- 根布局改为 `ConstraintLayout`，高度 `wrap_content`；
- 封面宽高改为 `0dp`，约束左右和顶部，并用 `layout_constraintDimensionRatio="1:1"` 固定为正方形；
- 文字区约束在封面下方，高度 `wrap_content`；
- 删除 `layout_weight` 和固定 `minHeight`。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：封面稳定为 496×496，卡片高度 647px；走完“所有照片 → 预览 → 连续返回”并额外重复两轮，尺寸不变。
- 截图：`build/album_card_fixed_after_back.png`、`build/album_card_fixed_repeat.png`；修复前对照 `build/album_stretch_after_back.png`。
- 详细记录见 `docs/fix_album_card_stretch.md`。

---

## 0.4 2026-12-08 照片预览页黑屏/闪烁与缩放转场修复

### 现象

点击网格缩略图进入照片预览页时整页变黑并持续黑屏，进入瞬间状态栏与页面切换叠加出现闪烁；预览页没有图片、没有标题计数。

### 根因

- `ImageViewerFragment` 没有创建/绑定 `PagerAdapter`，`ViewPager2` 没有任何页面，黑色背景直接表现为黑屏；
- `ViewerViewModel` 没有查询 MediaStore，媒体列表为空；
- `onViewCreated()` 立即进入沉浸模式，状态栏/导航栏与 Fragment 切换同时变化，叠成第二次视觉跳变；
- 退出时 Toolbar 未先隐藏，会和网格页标题重叠。

### 修复

- `ViewerViewModel` 按 `bucketId`、`mediaType` 查询与网格一致的媒体列表；
- 新增 `ViewerPagerAdapter`，每页用 Coil 加载图片，并在成功/失败时回调；
- `MediaGridFragment` 传递 `startIndex`、`bucketId`、`mediaType`、`startUri`；
- 预览页增加全屏 `preview_overlay`，先用点击项 URI 铺首帧，当前页解码完成后 180ms 淡出；
- 只对图片内容做 `0.92 → 1.0`、260ms 的缩放，根布局保持纯黑，避免透出网格页；
- Toolbar/底部栏补系统栏 inset；预览页图标改浅色，退出恢复；
- 返回前先隐藏预览页工具栏，再 `navigateUp()`，避免两个标题重叠。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：点击缩略图首帧即显示照片；5 倍动画速度下可见 0.92→1.0 缩放；预览页显示 `1 / 1` 且避开状态栏；返回网格无标题重叠、无空白。
- 详细记录见 `docs/fix_viewer_zoom.md`。

---

## 0. 2026-12-08 空白首页修复

### 现象

进入相册首页后只有“相册”标题和底部导航，正文空白，没有“暂无相册”或加载提示。

### 根因

`AlbumListFragment.onViewCreated()` 在无媒体权限时直接 `return`，跳过了 `setupRecyclerView()`、`observeState()`、`loadAlbums()` 和 `emptyText` 展示，也没有发起系统权限请求。页面只剩静态 Toolbar + BottomNavigation，所以表现为纯空白。`fragment_permission.xml` 存在但未接入导航，不会自动显示。

### 修复

- `PermissionHelper.hasMediaAccess()` 识别 Android 14 `READ_MEDIA_VISUAL_USER_SELECTED`，兼容“仅选择部分照片”。
- Manifest 声明 `READ_MEDIA_VISUAL_USER_SELECTED`。
- `AlbumListFragment` 增加系统权限 launcher：首次无权限自动拉起系统权限面板；已申请过则只显示占位卡片；系统回调仍未授权时展示对话框；卡片和对话框根据 `shouldShowRequestPermissionRationale()` 动态分流，可申请时“授予权限”，系统不再询问时只提供“前往设置”，避免在设置中撤销权限后反复弹 App 对话框。
- `onResume()` 处理从设置返回后的结果；权限被撤销时 `resetContentForPermissionLoss()` 清空旧列表和订阅，再显示授权卡片；重新授权后恢复列表。
- `AlbumListViewModel` 不再在 `init` 自动加载，改由 Fragment 在权限通过后调用；`loadAlbums()` 增加 `loadJob` 取消上一次任务，避免重复 collector。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16 验证：首次无权限自动弹系统面板；Allow all 后显示“所有照片 1 项”和“MyCamera 1 项”；拒绝后显示对话框和占位卡片；拒绝后切页再回相册只显示卡片，不重复弹系统框；系统设置撤销权限后返回显示“点击此处前往设置”，点击直接进入应用设置，不再循环弹框；重新授权后首页恢复；Allow limited access 选择 1 张照片后首页正常显示。
- 详细记录见 `docs/fix_blank_home.md`。

---

## 0.2 2026-12-08 切换 Tab / 预览返回后首页空白修复

### 现象

首次进入相册、权限已授予时首页正常显示“所有照片”和“MyCamera”的封面与数量；但点击底部 Tab 往返，或进入“所有照片”→ 缩略图预览 → 连续返回首页后，正文变为空白，只剩标题和底部导航。

### 根因

Navigation 在页面往返时销毁 Fragment 的 View，但保留 Fragment 实例。`AlbumListFragment.contentInitialized` 是实例字段，`onDestroyView()` 没有重置它。返回时 `onViewCreated()` 调用 `setupContentIfNeeded()`，因标记仍为 `true` 直接返回，导致新的 `RecyclerView` 没有执行 `setupRecyclerView()` 和 `observeState()`：没有 adapter，也没有状态订阅，所以空白。ViewModel 中的数据仍在，但新 View 不再渲染。

### 修复

- `onDestroyView()` 中重置 `contentInitialized = false`，取消并置空 `stateJob`，确保下次创建 View 时重新绑定 adapter 和订阅。
- 权限 launcher 回调增加 `_binding == null` 判断，权限面板回调落在已销毁 View 时直接跳过 UI 操作，避免空绑定访问。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：启动首页正常；“时间线” ↔ “相册”往返后首页仍显示两个相册卡片；“所有照片” → 预览 → 返回网格 → 返回首页后仍正常显示。
- 详细记录见 `docs/fix_home_blank_after_return.md`。

---

## 0.3 2026-12-08 时间线/搜索顶部避让与深色模式闪烁修复

### 现象

- 时间线页面标题、搜索页搜索框距离状态栏过近。
- 设置页切换深色模式后，整页在明暗之间来回闪烁。

### 根因

- `TimelineFragment`、`SearchFragment`、`SettingsFragment` 没有调用 `applyTopSystemBarPadding()`，edge-to-edge 下内容直接绘制到状态栏区域。
- `SettingsFragment` 的 RadioGroup 状态回填会触发 `OnCheckedChangeListener`，监听器再次持久化并调用 `setDefaultNightMode()`；Activity 重建后 `stateIn` 先发出默认 `"system"`，再发出 DataStore 的 `"dark"`，形成 `system ↔ dark` 反复重建。

### 修复

- 三个 Fragment 的根布局统一调用 `applyTopSystemBarPadding()`。
- 增加 `isSyncingThemeSelection`，程序化 `check()` 时屏蔽监听器；`applyTheme()` 比较当前夜间模式，相同则直接返回。
- 新增 `ThemeMode` 映射；`AlbumApplication.onCreate()` 启动时读取 DataStore 并恢复主题，修复重启后深色丢失。

### 验证

- `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 均通过。
- Pixel_4 / Android 16：时间线标题、搜索框、设置标题均已避开状态栏；深色/浅色切换连续截图稳定；深色模式 force-stop 后重启仍为深色。
- 详细记录见 `docs/fix_insets_dark_theme.md`。

---

## 0.1 2026-12-07 校准结论

### 已修复

- KSP `unexpected jvm signature V`：Room 2.6.1 → 2.8.5。
- 随后的 Hilt/Dagger KSP2 崩溃：Hilt 2.51.1 → 2.61。
- Hilt Gradle 插件被注释导致运行时找不到 `Hilt_*` 父类：已启用。
- `MediaStoreDataSource` 三份未完成 Flow 代码：合并为可用的 `observeMedia()`。
- 启动崩溃 `Type is long but found integer: -1`：`bucketId` 默认值改为 `-1L`。
- 相册首页新增“所有照片”虚拟入口：最新封面、图片+视频总数，点击进入全部媒体网格。
- 媒体网格项改为 1:1 正方形；相册首页/网格标题增加状态栏避让。

### 实际可用

- Debug 构建、单元测试任务、Lint 均通过；APK 可安装启动。
- 授予媒体权限后，相册列表能读取 Bucket 并显示封面/名称/数量。
- 首页固定显示“所有照片”卡片（最新封面、图片+视频总数），点击进入全部媒体网格。
- 进入相册后能加载媒体缩略图，网格项为正方形。
- 设置页主题切换、列数选择、回收站入口存在。
- 搜索页有输入、防抖查询和空状态。
- 时间线 ViewModel 会按日期分组，但 UI 把分组拍平成一个网格，日期标题没有展示。

### 仍不可用 / 未闭环

| 优先级 | 问题 | 说明 |
|---|---|---|
| ~~P0~~ | ~~首次安装未授权空白~~ | 已于 2026-12-08 修复：首次无权限自动申请系统权限，拒绝后才展示占位卡片/对话框；见 `docs/fix_blank_home.md`。 |
| ~~P0~~ | ~~切换 Tab / 预览返回后首页空白~~ | 已于 2026-12-08 修复：`onDestroyView()` 重置 `contentInitialized` 并取消 `stateJob`，View 重建后重新绑定；见 `docs/fix_home_blank_after_return.md`。 |
| ~~P1~~ | ~~时间线/搜索顶部贴近状态栏~~ | 已于 2026-12-08 修复：补 `applyTopSystemBarPadding()`；见 `docs/fix_insets_dark_theme.md`。 |
| ~~P1~~ | ~~深色模式切换整页闪烁~~ | 已于 2026-12-08 修复：屏蔽程序化 RadioGroup 回调、跳过相同夜间模式，并在 Application 启动恢复主题；见 `docs/fix_insets_dark_theme.md`。 |
| ~~P0~~ | ~~图片查看器黑屏~~ | 已于 2026-12-08 修复：补齐 `ViewerViewModel` 查询、`ViewerPagerAdapter` 和 Coil 加载，并加首帧占位/缩放转场；见 `docs/fix_viewer_zoom.md`。 |
| ~~P1~~ | ~~相册首页卡片连续返回后被拉长~~ | 已于 2026-12-08 修复：`item_album.xml` 改为 ConstraintLayout + 1:1 封面，移除 `height=0dp + weight=1`；见 `docs/fix_album_card_stretch.md`。 |
| P0 | Android 11+ 删除无效 | `moveToTrash()` 的 `SDK >= R` 分支为空；`deleteSelected()` 只调用它。 |
| P1 | 列数设置不生效 | 设置保存了 `gridColumns`，网格仍固定 3 列；相册列表固定 2 列。 |
| ~~P1~~ | ~~搜索点击无动作~~ | 已于 2026-12-08 修复：搜索结果携带 `searchQuery` 进入预览，返回保持关键词/结果/滚动位置；见 `docs/fix_search_viewer_navigation.md`。 |
| P1 | 时间线点击无动作 | `TimelineFragment` 的 `MediaGridAdapter.onClick` 仍是空实现。 |
| P1 | 回收站未闭环 | `TrashFragment` 是占位；恢复只删 Room 记录；30 天清理未调度。 |
| P1 | MediaStore 未过滤 pending/trash | 查询没有 `IS_PENDING = 0`、`IS_TRASHED = 0`。 |
| P2 | 筛选切换累积 collector | `MediaGridViewModel.loadMedia()` 未取消上一次 Job。 |
| P2 | 默认视图/视频自动播放未接线 | DataStore 有字段，无消费方。 |
| P2 | 无业务测试 | 仅有模板 `ExampleUnitTest` / `ExampleInstrumentedTest`。 |

### 结论

当前项目处于“基础架构 + 相册列表/网格读取链路跑通，核心浏览与文件操作未闭环”的阶段，不能按旧表的 33 项完成度理解。详细现状与后续顺序见根目录 `CLAUDE.md`，本次构建问题见 `docs/build_fix.md`。

---

## 图例

| 状态 | 含义 |
|------|------|
| ✅ | 已完成 |
| 🔧 | 部分完成（框架已搭建，细节待完善） |
| ❌ | 未实现 |

---

## 1. 基本功能需求

### 1.1 权限管理

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-101 | 根据系统版本动态申请存储权限 | ✅ | `PermissionHelper` 已实现版本判断逻辑；`AndroidManifest.xml` 已声明分版本权限；2026-12-08 起首次进入无权限自动申请 |
| REQ-102 | 权限拒绝时友好提示并引导去设置 | ✅ | 2026-12-08 起由 `AlbumListFragment` 的占位卡片 + `MaterialAlertDialogBuilder` 提供“授予权限/前往设置”，不再依赖未接入导航的 `fragment_permission.xml` |
| REQ-103 | 权限授予后立即加载 | ✅ | 2026-12-08 起 `AlbumListFragment.setupContentIfNeeded()` 在授权通过后初始化列表并调用 `loadAlbums()` |

### 1.2 媒体加载与展示

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-201 | 通过 MediaStore 扫描本地图片与视频 | ✅ | `MediaStoreDataSource` 完整实现 `queryImages()` / `queryVideos()` |
| REQ-202 | 支持 JPEG/PNG/GIF/WebP/BMP/HEIC | ✅ | MediaStore 本身支持；Coil + GIF decoder 已集成 |
| REQ-203 | 支持 MP4/MOV/AVI/MKV/3GP | ✅ | MediaStore Video 查询支持全格式；Media3 播放器已引入 |
| REQ-204 | 按最新时间优先排序 | ✅ | `sortOrder = DATE_ADDED DESC` |
| REQ-205 | 加载时显示占位图 | ✅ | Coil `crossfade(true)` 提供过渡效果 |
| REQ-206 | 全部/图片/视频三类筛选 | ✅ | `MediaGridFragment` 含 FilterChips，`MediaGridViewModel.setMediaTypeFilter()` |
| REQ-207 | 视频时长标签显示 | ✅ | `item_media.xml` 含 `video_duration` TextView；`MediaGridAdapter` 使用 `DateUtils.formatDuration()` |

### 1.3 相册分组

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-301 | 按 Bucket 自动分组，显示封面/名称/数量 | ✅ | `AlbumRepositoryImpl` 按 BUCKET_ID 分组；`AlbumAdapter` 展示三要素 |
| REQ-302 | 内置相册（所有照片/相机/截图/下载） | 🔧 | Bucket 分组已实现，内置虚拟相册尚未添加 |
| REQ-303 | 相册按数量或时间排序 | ✅ | `AlbumListViewModel.setSortMode()` + `getAlbumsSortedByCount/Date` |
| REQ-304 | 时间线视图（按日分组） | ✅ | `TimelineFragment` + `TimelineViewModel` 按 `DateUtils.formatDateHeader` 分组 |
| REQ-305 | 网格列数切换 2/3/4 | ✅ | `SettingsFragment` 含列数 RadioGroup；`SettingsViewModel.setGridColumns()` |

### 1.4 图片查看

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-401 | 全屏查看+左右滑动切换 | ✅ | `ImageViewerFragment` + `ViewPager2` |
| REQ-402 | 双指缩放（1×–8×） | 🔧 | ViewPager2 基础框架已搭建，自定义 `ZoomableImageView` 待实现 |
| REQ-403 | 双击快速缩放 | 🔧 | 同上，需自定义触摸手势 |
| REQ-404 | 长按上下文菜单 | ❌ | 待实现 PopupMenu/BottomSheet |
| REQ-405 | 全屏沉浸模式 | ✅ | `enterImmersiveMode()` / `exitImmersiveMode()` 使用 WindowInsetsController |
| REQ-406 | GIF 自动播放 | ✅ | Coil GIF decoder 依赖已添加 |

### 1.5 视频查看

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-501 | 内嵌播放视频（Media3） | ✅ | 预览页 `PlayerView` + 每页独立 `ExoPlayer`，打开视频自动播放 |
| REQ-502 | 播放控制 | ✅ | 中心播放/暂停、底部进度条拖动、当前时间/总时长 |
| REQ-503 | 手势调节音量/亮度 | ❌ | 待实现自定义手势检测 |
| REQ-504 | 全屏/竖屏切换 | ❌ | 待实现 |
| REQ-505 | 播放完毕返回封面 | 🔧 | 结束后停在末帧并显示播放按钮，点击从头重播；未自动切回封面 |

### 1.6 文件操作

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-601 | 删除（Android 11+ Trash / 低版本直接删除） | 🔧 | 预览页单张删除已打通：Android 11+ 用 `createDeleteRequest` 系统授权，Android 10 捕获 `RecoverableSecurityException`，更低版本 `ContentResolver.delete`；网格批量删除仍走 `moveToTrash()`，系统 Trash 分支未实现 |
| REQ-602 | 多选模式 | ✅ | `MediaGridViewModel` 含 `enterMultiSelectMode` / `toggleSelection` / `clearSelection` |
| REQ-603 | 批量删除/批量分享 | ✅ | `deleteSelected()` + `shareSelected()` in `MediaGridFragment` |
| REQ-604 | 通过 FileProvider 分享 | ✅ | `AndroidManifest.xml` 配置 FileProvider + `file_paths.xml` |
| REQ-605 | 复制/移动到其他相册 | ❌ | 待实现 |
| REQ-606 | 设为壁纸 | ❌ | 待实现 `WallpaperManager` 集成 |

### 1.7 搜索与筛选

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-701 | 按文件名实时搜索 | ✅ | `SearchFragment` + `SearchViewModel` 含 500ms 防抖 |
| REQ-702 | 按日期范围筛选 | ❌ | 待实现 DateRangePicker |
| REQ-703 | 按媒体类型筛选 | ✅ | 复用 MediaType 筛选逻辑 |
| REQ-704 | 搜索为空时空状态 | ✅ | `fragment_search.xml` 含 `empty_state` 布局 |

### 1.8 媒体信息

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-801 | 媒体详情页（EXIF/GPS 等） | 🔧 | `exifinterface` 依赖已添加；`MediaDetailFragment` 类已注册于导航图但界面待实现 |

### 1.9 深色模式

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-901 | 跟随系统深色模式 | ✅ | `Theme.Material3.DayNight.NoActionBar` + DayNight 色值 |
| REQ-902 | 手动切换浅色/深色/跟随系统 | ✅ | `SettingsFragment` RadioGroup + `AppCompatDelegate.setDefaultNightMode()` |

---

## 2. 扩展功能需求

### 2.1 照片编辑

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E101 | 裁剪 | ❌ | 待集成 uCrop |
| REQ-E102 | 旋转/翻转 | ❌ | 待实现 |
| REQ-E103 | 亮度/对比度/饱和度/色温 | ❌ | 待实现 ColorMatrix 调整 |
| REQ-E104 | 内置滤镜（≥6种） | ❌ | 待实现 |
| REQ-E105 | 文字标注 | ❌ | 待实现 |
| REQ-E106 | 编辑保存为新文件 | ❌ | 待实现 |

### 2.2 智能分类

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E201 | 按拍摄地点分组 | ❌ | 待集成 Geocoder |
| REQ-E202 | 重复照片检测 | ❌ | 待实现感知哈希 |
| REQ-E203 | 场景智能分类（ML Kit） | ❌ | 待集成 ML Kit |

### 2.3 隐私相册

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E301 | 隐私相册加密存储 | ❌ | 架构预留，待实现 AES-256 加密 |
| REQ-E302 | 生物认证/PIN 码 | ❌ | BiometricPrompt 依赖待添加 |
| REQ-E303 | 不纳入备份 | 🔧 | `backup_rules.xml` 已存在，待添加排除规则 |

### 2.4 回收站

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E401 | 回收站展示 | 🔧 | `TrashFragment` 占位已创建；Room `TrashDao` + `TrashEntity` 已实现 |
| REQ-E402 | 从回收站还原 | ✅ | `MediaRepository.restoreFromTrash()` 已实现 |
| REQ-E403 | 30 天自动清理 | ✅ | `TrashDao.deleteExpired(currentTime)` 已实现 |
| REQ-E404 | 手动清空回收站 | ✅ | `TrashDao.clearAll()` 已实现 |

### 2.5 幻灯片播放

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E501 | 幻灯片模式 | ❌ | 待实现 |
| REQ-E502 | 切换间隔/动画配置 | ❌ | 待实现 |
| REQ-E503 | 随机/顺序切换 | ❌ | 待实现 |

### 2.6 照片分享与导出

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E601 | 生成分享卡片 | ❌ | 待实现 |
| REQ-E602 | 自定义水印导出 | ❌ | 待实现 |

### 2.7 个性化设置

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E701 | 默认视图模式设置 | ✅ | `SettingsDataSource.defaultView` |
| REQ-E702 | 网格列数默认值设置 | ✅ | `SettingsDataSource.gridColumns` + UI |
| REQ-E703 | 视频自动播放开关 | ✅ | `SettingsDataSource.videoAutoPlay` |
| REQ-E704 | 应用内语言切换 | ❌ | 待实现 AppCompatDelegate.setApplicationLocales |

### 2.8 云同步

| 需求编号 | 描述 | 状态 | 备注 |
|---------|------|------|------|
| REQ-E801 | 预留云同步接口 | ✅ | `MediaRepository` 接口设计已解耦，未来可扩展云端实现 |

---

## 3. 非功能性需求

| 编号 | 描述 | 状态 | 备注 |
|------|------|------|------|
| NFR-01 | 首次加载 ≤ 2s | 🔧 | IO Dispatcher + 仅查询必要列；待实际测试验证 |
| NFR-02 | 滑动 ≥ 60fps | 🔧 | RecyclerView + Coil 缓存；待实际 profiling |
| NFR-03 | 后台内存 ≤ 150MB | 🔧 | Coil 内存缓存受控；待实际测量 |
| NFR-04 | Crash Rate ≤ 0.1% | 🔧 | 错误状态封装为 UiState.Error；待集成 Crash 上报 |
| NFR-05 | 兼容 API 24–35 | ✅ | minSdk=24, targetSdk=36, 分版本权限处理 |
| NFR-06 | 隐私相册 AES-256 加密 | ❌ | 待实现 |
| NFR-07 | FileProvider 分享 | ✅ | 已配置 |
| NFR-08 | ContentDescription / TalkBack | 🔧 | 布局关键控件已添加 contentDescription |
| NFR-09 | APK ≤ 30MB | 🔧 | R8 待正式 release 开启 |

---

## 4. 完成度汇总

| 分类 | 总数 | ✅ 完成 | 🔧 部分 | ❌ 未实现 |
|------|------|--------|--------|----------|
| 基本功能 | 34 | 26 | 4 | 4 |
| 扩展功能 | 24 | 7 | 2 | 15 |
| 非功能性 | 9 | 2 | 5 | 2 |
| **合计** | **67** | **35** | **11** | **21** |

---

## 5. 已创建的核心文件清单

### 构建配置
- `gradle/libs.versions.toml` — 完整依赖目录（Kotlin, Hilt, Coil, Room, Navigation, Media3 等）
- `build.gradle.kts` (root) — AGP + Kotlin + KSP + Hilt 插件声明
- `app/build.gradle.kts` — 应用级依赖全配置

### Domain 层
- `domain/model/Media.kt` / `Album.kt` / `MediaType.kt`
- `domain/repository/MediaRepository.kt` / `AlbumRepository.kt`
- `domain/usecase/` — 7 个 Use Case

### Data 层
- `data/source/local/mediastore/MediaStoreDataSource.kt` — MediaStore 查询全实现
- `data/source/local/room/` — AlbumDatabase + TrashEntity + FavoriteEntity + DAO
- `data/source/local/datastore/SettingsDataSource.kt` — DataStore 偏好存储
- `data/repository/MediaRepositoryImpl.kt` / `AlbumRepositoryImpl.kt`

### DI
- `di/AppModule.kt` / `DatabaseModule.kt` / `RepositoryModule.kt`

### UI 层
- `ui/main/MainActivity.kt` — 单 Activity 架构 + 底部导航
- `ui/album/` — AlbumListFragment + ViewModel + Adapter
- `ui/media/` — MediaGridFragment + ViewModel + Adapter
- `ui/timeline/` — TimelineFragment + ViewModel
- `ui/search/` — SearchFragment + ViewModel
- `ui/viewer/` — ImageViewerFragment + ViewerViewModel
- `ui/settings/` — SettingsFragment + SettingsViewModel
- `ui/trash/` — TrashFragment (占位)
- `ui/common/` — UiState 密封类 + PermissionHelper

### 资源
- `res/layout/` — activity_main, fragment_album_list, fragment_media_grid, fragment_timeline, fragment_search, fragment_image_viewer, fragment_settings, fragment_permission, item_album, item_media
- `res/navigation/nav_graph.xml` — 完整导航图
- `res/menu/bottom_nav_menu.xml` — 底部导航菜单
- `res/xml/file_paths.xml` — FileProvider 路径配置

### 工具类
- `utils/DateUtils.kt` — 日期格式化 + 时长格式化 + 文件大小格式化

### 其他
- `AlbumApplication.kt` — Hilt Application
- `AndroidManifest.xml` — 完整权限 + Activity + FileProvider
