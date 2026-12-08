# 相册首页切换 Tab / 预览返回后空白修复

- 日期：2026-12-08
- 范围：`AlbumListFragment` 的 View 重建生命周期
- 设备：Pixel_4 AVD，Android 16 / API 36，1080×2280

## 1. 现象

授权后首次进入相册，首页能正常显示“所有照片”“MyCamera”的预览图和图片数量。

但只要发生一次页面往返，首页就变成空白：

1. 点击底部“时间线”再切回“相册”；
2. 点击“所有照片”进入网格，再点缩略图进入预览，连续返回首页；
3. 从相册进入其他页面再通过返回栈回来。

顶部“相册”标题和底部导航仍在，正文没有加载中、没有相册卡片，也没有空状态文案。

## 2. 根因

Navigation 组件在页面往返时会销毁 Fragment 的 View，但**保留 Fragment 实例**。`AlbumListFragment` 用实例字段 `contentInitialized` 防止重复初始化，却只在权限丢失时重置，没有在 `onDestroyView()` 中重置。

返回首页时执行顺序变成：

1. `onViewCreated()` 重新创建了新的 `RecyclerView`；
2. 调用 `setupContentIfNeeded()`；
3. 因为 `contentInitialized` 仍为 `true`，方法直接 `return`；
4. `setupRecyclerView()` 没有执行，新 `RecyclerView` 没有 adapter；
5. `observeState()` 没有执行，新 View 没有订阅 `uiState`；
6. 旧的 `stateJob` 已随旧 `viewLifecycleOwner` 销毁，不会再刷新新 View。

结果就是：数据还在 ViewModel 里，但新页面既没有 adapter 也没有 collector，所以正文空白。首次进入时 `contentInitialized` 为 `false`，因此表现正常。

## 3. 修复

修改 `app/src/main/java/com/hongshengli/album/ui/album/AlbumListFragment.kt`：

```kotlin
override fun onDestroyView() {
    super.onDestroyView()
    // Fragment 返回栈中会保留实例但销毁 View；下次 onViewCreated 必须重新绑定
    // RecyclerView 和状态订阅，否则 contentInitialized 仍为 true，页面会空白。
    contentInitialized = false
    stateJob?.cancel()
    stateJob = null
    permissionDialog?.dismiss()
    permissionDialog = null
    _binding = null
}
```

同时给权限回调增加 View 有效性判断，避免权限面板回调落在已销毁的 View 上：

```kotlin
) {
    permissionRequestInFlight = false
    if (!isAdded || _binding == null) return@registerForActivityResult
    // ...
}
```

修复后的生命周期：

- 首次创建 View：`contentInitialized == false` → 初始化 RecyclerView、订阅状态、加载相册；
- 离开页面：`onDestroyView()` 重置标记并取消旧 Job；
- 返回页面：新的 View 重新走完整初始化，`StateFlow` 立即回放当前数据，列表恢复显示。

没有改动 ViewModel 的数据流，也没有额外缓存 View，避免引入 View 泄漏。

## 4. 验证

### 4.1 构建与静态检查

```powershell
$env:JAVA_HOME="D:\Tools\Android Studio-2025\IDE\jbr"
Set-Location "D:\study\program\GitHub\Album"
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain
```

结果：`BUILD SUCCESSFUL`。日志：

- `build/build_blank_after_return.log`
- `build/test_lint_blank_after_return.log`

### 4.2 模拟器实测

| 场景 | 操作 | 结果 |
|---|---|---|
| 首次进入 | 启动 App | 显示“所有照片 1 项”和“MyCamera 1 项”，封面正常 |
| Tab 往返 | 点“时间线” → 点“相册” | 首页仍显示两个相册卡片和数量，不再空白 |
| 预览往返 | “所有照片” → 点缩略图 → 返回网格 → 返回首页 | 首页仍显示两个相册卡片和数量，不再空白 |
| 权限撤销 | 系统设置关闭照片/视频权限后返回 | 旧列表清空并显示授权卡片，行为未被本次修改破坏 |

验证截图：

- `build/album_return_fix_home_initial.png`：修复后首次进入首页；
- `build/album_return_fix_tab_back.png`：切换时间线再回相册；
- `build/album_return_fix_home_after_viewer3.png`：预览返回后首页。

## 5. 遗留

- `ImageViewerFragment` 仍未绑定 `PagerAdapter`，预览页本身是黑屏；本次只修复返回首页后的空白，预览内容缺失仍是独立 P0。
- `MediaGridFragment` 也有 `lateinit adapter` 和每次 `onViewCreated` 重建的逻辑，目前没有同类标记，暂未发现返回空白；后续若增加初始化缓存，需要遵循同样的 View 生命周期约束。
