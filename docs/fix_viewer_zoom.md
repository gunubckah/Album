# 照片预览页黑屏闪烁与缩放转场修复

日期：2026-12-08

## 1. 现象

从相册进入 `MyCamera` / `所有照片` 网格后，点击任意缩略图进入照片预览页：

- 页面先整块变黑，随后一直停留在黑屏；
- 进入瞬间状态栏、导航栏有一次显隐跳变，视觉上像闪烁；
- 预览页只有关闭按钮和底部三个空按钮，没有照片、没有标题计数。

## 2. 根因

### 2.1 预览页没有图片

`ImageViewerFragment` 只创建了 `ViewPager2`，但没有创建和绑定 `PagerAdapter`：

- 没有 Adapter 就没有页面；
- `ViewPager2` 背景是黑色，所以整个预览页表现为黑屏；
- `ViewerViewModel` 也只有一个空的内存列表，没有从 MediaStore 查询数据。

### 2.2 进入时系统栏动画与页面切换叠加

原实现在 `onViewCreated()` 里立即调用 `enterImmersiveMode()`：

- 页面还在做 Fragment 切换；
- 同时隐藏状态栏、导航栏、Toolbar、底部栏；
- 窗口 inset 变化叠加页面切换，形成第二次视觉跳变。

### 2.3 返回时两个页面标题重叠

预览页退出时，如果 Toolbar 还可见，会与下面网格页的 `MyCamera` 标题同时绘制，出现 `MyCamera` 和 `X 1 / 1` 叠在一起的瞬间。

## 3. 修复内容

### 3.1 补全预览数据链路

- `ViewerViewModel` 注入 `GetMediaStreamUseCase`、`GetMediaByAlbumUseCase`；
- 通过导航参数 `bucketId`、`mediaType` 查询与网格页一致的媒体列表；
- `MediaGridFragment` 点击缩略图时传入：
  - `startIndex`
  - `bucketId`
  - `mediaType`
  - `startUri`（当前点击项的 URI）
- `ViewerPagerAdapter` 使用 Coil 加载每页图片，并在解码成功/失败时回调 Fragment。

### 3.2 首帧占位，避免黑屏

`fragment_image_viewer.xml` 增加全屏 `preview_overlay`：

1. 页面创建时先用 `startUri` 加载点击的图片；
2. `ViewPager2` 在首帧占位图下面初始化为透明；
3. 当前页 Coil 解码完成后，`preview_overlay` 180ms 淡出，`ViewPager2` 淡入；
4. 如果 Coil 回调异常，1200ms 兜底强制显示 ViewPager，避免占位图永久盖住页面。

`startUri` 取自刚点击的缩略图，通常已经在 Coil 缓存里，因此能在页面第一帧就显示，不再先黑一帧。

### 3.3 内容缩放转场

- 不缩放整个 Fragment，避免把下面的网格页透出来；
- 根布局保持纯黑；
- 只对 `preview_overlay` 和 `ViewPager2` 做 `0.92f → 1.0f` 缩放；
- 时长 260ms，`DecelerateInterpolator`；
- Toolbar、底部栏保持静止，不参与缩放。

### 3.4 顶部/底部系统栏避让

- Toolbar 改为 `wrap_content + minHeight=?attr/actionBarSize`；
- 在 `ImageViewerFragment` 中给 Toolbar 增加状态栏 top padding；
- 底部栏增加导航栏 bottom padding；
- 预览页图标强制使用浅色，退出时恢复原状态。

### 3.5 返回处理

- Toolbar 关闭按钮和系统返回键统一走 `closeViewer()`；
- 退出前先隐藏预览页 Toolbar / 底部栏，再 `navigateUp()`；
- 不再叠加整页缩放/透明动画，避免退出时两个页面标题重叠。

## 4. 验证

设备：Pixel_4 模拟器，Android 16 / API 36，1080×2280。

| 场景 | 操作 | 结果 |
|---|---|---|
| 打开预览 | 相册 → MyCamera → 点击缩略图 | 首帧直接显示照片，不再黑屏 |
| 缩放过程 | 系统动画放大 5 倍后重复打开 | 可见图片从 0.92 倍放大到全屏，黑色背景不透明 |
| 标题计数 | 打开预览 | Toolbar 显示 `1 / 1`，与状态栏有间距 |
| 返回 | 系统返回键 | 直接回到 MyCamera 网格，标题不重叠、无空白 |
| 构建 | `:app:assembleDebug` | BUILD SUCCESSFUL |
| 单测 | `:app:testDebugUnitTest` | BUILD SUCCESSFUL |
| Lint | `:app:lintDebug` | BUILD SUCCESSFUL |

验证截图：

- `build/viewer_zoom_final_open1.png`：进入过程中的缩放帧
- `build/viewer_zoom_final_open3.png`：缩放完成后的预览页
- `build/viewer_zoom_final_back.png`：返回后的网格页
- `build/viewer_zoom_slow1.png`：5 倍动画速度下的缩放中间帧
- `build/viewer_before_open1.png` / `viewer_before_open3.png`：修复前的黑屏对照

## 5. 未完成

- 双指缩放、双击放大尚未实现；
- 视频页目前只按图片方式取首帧，未接 ExoPlayer 播放；
- 分享、详情、删除按钮仍是空实现；
- `ViewPager2` 左右滑动已具备数据基础，但当前测试媒体只有 1 张，未做多图滑动验收。

## 6. 相关文件

- `app/src/main/java/com/hongshengli/album/ui/viewer/ImageViewerFragment.kt`
- `app/src/main/java/com/hongshengli/album/ui/viewer/ViewerViewModel.kt`
- `app/src/main/java/com/hongshengli/album/ui/viewer/ViewerPagerAdapter.kt`
- `app/src/main/res/layout/fragment_image_viewer.xml`
- `app/src/main/res/layout/item_viewer_page.xml`
- `app/src/main/res/navigation/nav_graph.xml`
- `app/src/main/java/com/hongshengli/album/ui/media/MediaGridFragment.kt`
