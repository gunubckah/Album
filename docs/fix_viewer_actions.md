# 照片预览页操作菜单：分享 / 详情 / 删除

> 日期：2026-12-08  
> 项目：`D:\study\program\GitHub\Album`  
> 页面：`ui/viewer/ImageViewerFragment`

## 1. 需求

原来分享、详情、删除三个按钮固定在预览页底部。需求调整为：

1. 底部不再显示操作栏，照片区域尽量全屏；
2. 右上角显示竖向三个点，点击后展开功能菜单；
3. 三个动作要真实可用：
   - 分享：调起系统分享面板，把当前照片作为图片流分享；
   - 详情：展示当前照片的文件名、类型、尺寸、大小、拍摄/加入时间、相册、位置；
   - 删除：二次确认后，经系统授权从 MediaStore 删除，并立即刷新预览页/返回网格。

## 2. 实现

### 2.1 布局

`res/layout/fragment_image_viewer.xml`

- 删除底部 `bottom_bar` 及 `btn_share`、`btn_info`、`btn_delete`。
- `MaterialToolbar` 内右侧增加 `ImageButton btn_more`：
  - 56dp 触控区；
  - 图标 `@drawable/ic_more_vert`，白色 tint；
  - `contentDescription="@string/viewer_more_actions"`。
- 菜单不再使用 `PopupMenu`/`Toolbar` 溢出菜单，而是页面内的下拉面板：
  - 全屏透明 `menu_scrim`：菜单打开时拦截点击，点空白收起；
  - `menu_panel`：168dp 宽、圆角 12dp、`@drawable/bg_viewer_menu` 背景，位于 Toolbar 下方右对齐；
  - 三个 48dp 行：`menu_share`、`menu_details`、`menu_delete`，删除使用 `?attr/colorError`。
- 不使用 `MaterialCardView` 的 elevation 阴影，避免部分模拟器在 Popup/阴影图层关闭后保留合成残影。

### 2.2 菜单交互

`ImageViewerFragment`

- `btnMore` → `showOverflowMenu()`：
  - 已展开则收起；
  - `menuScrim`、`menuPanel` 设为 `VISIBLE`；
  - 面板从 `alpha=0`、`translationY=-8dp` 动画到正常位置，120ms。
- `menuScrim` 点击 → `dismissOverflowMenu()`。
- 返回键：菜单展开时先收菜单，不直接退出预览页。
- `onPause()`、`onDestroyView()`、`closeViewer()` 都会收起菜单，避免分享面板/系统删除授权返回后菜单残留。

### 2.3 分享

`shareCurrentMedia()`：

- `Intent.ACTION_SEND`；
- `type = media.mimeType`，为空时按图片/视频回退；
- `EXTRA_STREAM = media.uri`；
- `ClipData.newRawUri` + `FLAG_GRANT_READ_URI_PERMISSION`，确保接收方能读取 Content URI；
- `Intent.createChooser` 拉起系统分享面板；
- 没有可处理应用时 Toast `viewer_share_failed`。

### 2.4 详情

`showCurrentMediaDetails()`：

- `MaterialAlertDialogBuilder` 展示：
  - 文件名、类型（照片/视频）、尺寸、大小；
  - 视频时长；
  - 拍摄时间、加入时间；
  - 所属相册；
  - 经纬度位置，缺失显示“未知”。
- `DATE_TAKEN` 兼容毫秒/秒时间戳，0 值显示“未知”；
- 复用 `DateUtils.formatFileSize()`、`formatDuration()`、`formatDateTime()`。

### 2.5 删除

流程：

1. 点击删除先弹二次确认：“删除这张照片？”/“删除后将无法在相册中恢复。”
2. Android 11+（API 30+）：
   - `MediaStore.createDeleteRequest(contentResolver, listOf(media.uri))`；
   - 通过 `ActivityResultContracts.StartIntentSenderForResult` 启动系统删除授权；
   - `RESULT_OK` 后调用 `onMediaDeleted()`。
3. Android 10（API 29）：
   - 先走 `ViewerViewModel.deleteMedia(media)`；
   - 如抛 `RecoverableSecurityException`，读取 `userAction.actionIntent.intentSender` 再走系统授权；
   - 已加 `Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q` 判断，满足 Lint `NewApi`。
4. Android 9 及以下：
   - `ViewerViewModel.deleteMedia(media)` → `DeleteMediaUseCase(media)` → `MediaRepository.deleteMediaByUri(uri)`；
   - `ContentResolver.delete` 返回 0 行视为失败。
5. 删除成功：
   - `ViewerViewModel.removeMedia(mediaId)` 先从当前 `UiState.Success` 列表移除，索引收敛到合法范围，避免等待 MediaStore 观察者期间继续显示已删照片；
   - 剩余非空：`refreshPager()` 更新 Adapter 和 `1 / N` 标题，停留预览页；
   - 剩余为空：Toast“已删除”并 `closeViewer()` 返回网格。

### 2.6 数据层改动

- `MediaRepository` 新增 `deleteMediaByUri(uri: Uri): Result<Unit>`。
- `MediaRepositoryImpl` 实现按 URI 删除，并检查删除行数。
- `DeleteMediaUseCase` 新增 `invoke(media: Media)` 重载，供预览页按 URI 删除。
- `ViewerViewModel` 注入 `DeleteMediaUseCase`，新增 `deleteMedia(media)`、`removeMedia(mediaId)`。

## 3. 验证

构建：

- `:app:assembleDebug` 成功；
- `:app:testDebugUnitTest` 成功；
- `:app:lintDebug` 成功。

Pixel_4 / Android 16（API 36）实测：

- 右上角竖三点正常显示，点击展开“分享 / 详情 / 删除”；
- 分享：系统分享面板显示当前照片缩略图及 Quick Share、Maps、Bluetooth、Gmail、Drive 等目标；
- 详情：显示 `album_test_7.png`、`1080 × 2280`、`941.2 KB`、拍摄/加入时间、`AlbumTest`、位置未知；
- 删除：
  - 二次确认框正常；
  - 系统弹出 “Allow Album to delete this photo?”；
  - 允许后 `1 / 2` 变为 `1 / 1`，并停留预览；
  - 删除最后一张后返回网格并显示“暂无媒体文件”。

截图：

- `build/inline_menu_open.png`：菜单展开；
- `build/inline_menu_details_ok.png`：照片详情；
- `build/inline_menu_share.png`：系统分享面板；
- `build/inline_menu_delete_confirm.png`：删除确认；
- `build/inline_menu_delete_system.png`：系统删除授权。

### 模拟器截图残影说明

测试过程中，系统删除授权返回后，`adb screencap` 有时会在右上角保留一份菜单图像。已确认：

- `uiautomator dump` 中 `menu_panel`、`menu_share` 均为 `GONE`；
- 点击残影区域不会触发删除/详情，说明不是活动控件；
- `dumpsys SurfaceFlinger --list` 没有对应的 PopupWindow 图层。

这是该 API 36 模拟器的截图/合成层残留，不是页面真实状态。真机以实际显示为准；如再遇到，可重启模拟器进程（不是仅重启 Android）清除。

## 4. 已知限制

- 本轮只打通预览页的单张删除；网格页批量删除仍走 `moveToTrash()`，Android 11+ 系统 Trash 分支尚未实现。
- 预览页视频仍只显示首帧，没有 Media3 播放。
- 双指缩放、双击放大尚未实现。
- 权限与预览页新增文案目前只有中文 `values/strings.xml`，没有 `values-en`。
