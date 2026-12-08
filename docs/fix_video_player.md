# 视频预览自动播放与控制条修复记录

日期：2026-12-08

## 1. 需求

在相册照片/视频预览页打开视频时：

- 自动开始播放；
- 中心显示播放/暂停按钮；
- 视频下方显示可拖动的进度条；
- 进度条下方显示当前时间和总时长；
- 支持暂停、继续、拖动跳转、播放结束后重播；
- 切页、退到后台、View 回收时暂停/释放播放器，避免多个视频同时出声或内存泄漏。

## 2. 原实现问题

`ViewerPagerAdapter` 原来只处理图片：

- `item_viewer_page.xml` 仅有一个 `ImageView`，没有视频视图；
- 视频 Uri 交给 Coil 加载，只能得到一帧或加载失败，无法播放；
- 没有播放器实例、播放状态、进度条和时间显示；
- 预览页的生命周期只负责图片显隐，没有视频暂停/释放逻辑。

## 3. 实现方案

### 3.1 页面结构

`app/src/main/res/layout/item_viewer_page.xml` 由单 `ImageView` 改为 `FrameLayout`：

- `viewer_image`：图片页使用，`fitCenter`；
- `video_player`：`androidx.media3.ui.PlayerView`，`use_controller=false`、`resize_mode=fit`、`show_buffering=when_playing`；
- `video_controls`：底部渐变面板，包含 `video_seek`、`video_current_time`、`video_total_time`；
- `video_play_pause`：72dp 居中圆形按钮，半透明黑底 + 白色播放/暂停矢量图。

图片页隐藏 PlayerView、控制条和中心按钮；视频页隐藏 ImageView。

### 3.2 播放器与页面绑定

`ViewerPagerAdapter` 每个视频页持有独立 `ExoPlayer`：

- `bindVideo()` 创建播放器、绑定 `PlayerView`、`setMediaItem()`、`prepare()`；
- 只有当前 ViewPager2 选中页允许播放；
- `onViewAttachedToWindow()` 在页面可见时恢复播放；
- `onViewDetachedFromWindow()` 暂停；
- `onViewRecycled()` 释放播放器；
- `releaseAll()` 在 Fragment `onDestroyView()` 时释放全部播放器。

切页时使用 payload，避免整页重新绑定：

- `PAYLOAD_PAUSE`：只暂停旧页；
- `PAYLOAD_PLAY`：只让新页按当前状态播放。

`setActivePosition()` 通过 `RecyclerView.post()` 延后一帧执行。原因是 `ViewPager2.onPageSelected()` 可能发生在 RecyclerView 的滚动/布局回调内，直接 `notifyItemChanged()` 会触发：

```text
Cannot call this method in a scroll callback.
```

延后执行后，滑动切页不再产生该告警，也不会打断 ViewPager2 布局。

### 3.3 生命周期

`ImageViewerFragment`：

- `onPageSelected()` 调用 `pagerAdapter.setActivePosition(position)`；
- `setupPager()` / `refreshPager()` 设置初始活动页；
- `onResume()` 调用 `setResumed(true)`；
- `onPause()` 调用 `setResumed(false)`，当前视频暂停；
- `onDestroyView()` 调用 `releaseAll()`。

`setResumed(false)` 只暂停，不修改用户的“手动暂停”状态；恢复时用户主动暂停过的页面不会被强制播放。

### 3.4 播放控制

- 中心按钮：
  - 播放中显示暂停图标，点击暂停并记录 `userPaused=true`；
  - 暂停/结束时显示播放图标，点击继续；
  - `STATE_ENDED` 时点击先 `seekTo(0)` 再播放，实现重播。
- 进度条：
  - `SeekBar.max=1000`，按 `currentPosition / duration` 换算；
  - 拖动过程中只更新时间文本，不立刻 seek；
  - 松手后 `player.seekTo(target)`；
  - 播放中每 250ms 刷新一次进度和时间。
- 时间显示：
  - 左侧 `video_current_time`，右侧 `video_total_time`；
  - 格式复用 `DateUtils.formatDuration()`，如 `0:05 / 0:08`；
  - 播放器 duration 未知时回退到 `Media.duration`。
- 底部控制条监听系统栏 inset，在 16dp 基础 padding 上追加导航栏高度，避免被手势条遮挡。
- 播放器错误时停止进度刷新，并在当前页 Toast `viewer_video_error`。

### 3.5 新增资源

- `res/drawable/bg_video_play_button.xml`
- `res/drawable/bg_video_controls.xml`
- `res/drawable/ic_play_arrow.xml`
- `res/drawable/ic_pause.xml`
- `strings.xml`：`viewer_play`、`viewer_pause`、`viewer_video_error`

### 3.6 Lint opt-in

`ViewerPagerAdapter` 使用 Media3 的 `@UnstableApi` 类。最初在类上直接标 `@UnstableApi`，导致 `ImageViewerFragment` 中所有对 Adapter 的引用都被 Lint 判为 `UnsafeOptInUsageError`（14 个 error）。

改为在 Adapter 内部消化 opt-in：

```kotlin
@OptIn(UnstableApi::class)
class ViewerPagerAdapter(...)
```

这样调用方不再需要逐处标注，`:app:lintDebug` 恢复通过。

## 4. 验证

环境：Pixel_4 模拟器，Android 16 / API 36，1080×2280。

构建与静态检查：

- `:app:assembleDebug`：通过；
- `:app:testDebugUnitTest`：通过；
- `:app:lintDebug`：通过（修复 Adapter opt-in 后）；
- 构建日志：`build/build_video_player3.log`；
- Lint 日志：`build/lint_video_player2.log`。

功能验证：

| 场景 | 结果 | 截图 |
|------|------|------|
| 打开 8 秒视频 | 自动播放，中心为暂停图标，时间 `0:02 / 0:08` | `build/video_player_8s.png` |
| 播放到结尾 | `0:08 / 0:08`，中心变播放图标 | `build/video_player_paused.png` |
| 点击中心按钮 | 从 0 开始重播，`0:01 / 0:08`，显示暂停图标 | `build/video_player_replay.png` |
| 暂停后拖动进度条到约 5/8 | `0:05 / 0:08`，进度条 thumb 同步 | `build/video_player_seek.png` |
| 滑到下一张再滑回 | 返回视频页自动继续，`0:03 / 0:08` | `build/video_back_autoplay.png` |
| 最终 APK 冷启动打开视频 | 自动播放，`0:01 / 0:08` | `build/video_player_final.png` |
| 视频页滑到第 2 张图片 | 页面正常，logcat 无 `Cannot call this method in a scroll callback` | `build/video_after_swipe.png` |

测试视频：

- `/sdcard/Movies/AlbumTest/test_video_8s.mp4`，MediaStore `_id=78`，8000ms，45242 字节；
- 本地副本：`build/test_video_8s.mp4`；
- 由一张静态截图通过 ffmpeg 生成（720×1280、H.264、yuv420p、faststart）。

注意：该测试视频画面本身就是一张“照片详情”截图，所以播放画面中会出现旧对话框和工具栏。这是视频内容，不是当前 App 的 UI 异常。

## 5. 已知限制 / 后续可做

- 未专项验证真实运动画面、音频、不同编码/码率视频；当前测试片为无声静态画面。
- 未专项验证旋转屏幕、画中画、耳机拔出等场景。
- 播放器错误只做 Toast，没有错误占位图或重试按钮。
- 删除当前视频后，列表刷新会重建 Adapter；播放器会随旧 View 回收释放，但删除视频的专门回归尚未补充。
- 模拟器 `adb screencap` 仍可能出现旧菜单残影；`uiautomator dump` 已确认菜单实际为 `GONE`，与视频播放无关。

## 6. 涉及文件

- `app/src/main/res/layout/item_viewer_page.xml`
- `app/src/main/java/com/hongshengli/album/ui/viewer/ViewerPagerAdapter.kt`
- `app/src/main/java/com/hongshengli/album/ui/viewer/ImageViewerFragment.kt`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/drawable/bg_video_play_button.xml`
- `app/src/main/res/drawable/bg_video_controls.xml`
- `app/src/main/res/drawable/ic_play_arrow.xml`
- `app/src/main/res/drawable/ic_pause.xml`
