# 搜索结果打开预览并返回搜索页修复记录

日期：2026-12-08

## 1. 现象

在搜索页输入关键词后，结果网格可以正常显示，但点击任意缩略图没有任何反应；无法进入照片详情页，也就谈不上返回搜索页。

## 2. 原因

`SearchFragment.setupRecyclerView()` 中 `MediaGridAdapter` 的点击回调是空实现：

```kotlin
adapter = MediaGridAdapter(
    onClick = { _, _ -> },
    onLongClick = { }
)
```

同时，即使只补一个 `navigate()`，直接复用相册网格的“`bucketId + startIndex`”方式也会有问题：

- 搜索结果可能来自多个相册；
- 搜索结果的排序、数量与“全部照片”列表不同；
- 预览页 `ViewerViewModel` 默认按 `bucketId == ALL_PHOTOS_ID` 查询全部照片，`startIndex` 对应的是全部照片的第 N 张，而不是搜索结果的第 N 张。

因此需要让预览页知道“这是一次搜索预览”，并按同一个关键词重建列表。

## 3. 修改

### 3.1 搜索页点击

`SearchFragment`：

- 点击缩略图时收起输入法、清除输入框焦点；
- 通过 `action_search_to_viewer` 导航到 `ImageViewerFragment`；
- 传递三个参数：
  - `startIndex`：点击项在搜索结果中的位置；
  - `startUri`：点击项 Uri，用于首帧占位和二次校准；
  - `searchQuery`：当前搜索关键词。

```kotlin
val args = Bundle().apply {
    putInt("startIndex", position)
    putString("startUri", media.uri.toString())
    putString("searchQuery", viewModel.query.value)
}
findNavController().navigate(R.id.action_search_to_viewer, args)
```

### 3.2 导航参数

`nav_graph.xml` 的 `imageViewerFragment` 新增：

```xml
<argument
    android:name="searchQuery"
    app:argType="string"
    android:defaultValue="" />
```

### 3.3 预览页按搜索条件加载

`ViewerViewModel` 注入 `SearchMediaUseCase`，新增 `searchQuery`：

```kotlin
private val searchQuery: String? = savedStateHandle.get<String>("searchQuery")
    ?.takeIf { it.isNotBlank() }
```

加载优先级：

1. `searchQuery` 非空：`searchMediaUseCase(searchQuery)`；
2. 否则 `bucketId == Album.ALL_PHOTOS_ID`：全部照片/视频；
3. 否则：指定相册。

这样预览页的列表与搜索结果同源、同顺序。

### 3.4 用 Uri 校准起始页

即使搜索期间媒体库发生变化导致索引漂移，`ImageViewerFragment` 会先在加载完成的列表中查找 `startUri`：

```kotlin
val target = mediaList.indexOfFirst { it.uri == viewModel.startUri }
    .takeIf { it >= 0 }
    ?: viewModel.startIndex.coerceIn(0, mediaList.lastIndex)
```

找到 Uri 就以 Uri 为准，找不到才退回 `startIndex`。相册网格、时间线等入口也共用这套逻辑。

### 3.5 返回搜索页的状态恢复

- `SearchFragment` 的 `SearchViewModel` 随 Fragment 保留，`query` 和 `uiState` 不会因进入预览页而丢失；
- View 重建时先把 `viewModel.query.value` 写回 `searchEditText`，避免输入框被清空；
- `SearchViewModel.lastScrollPosition` 保存列表首个可见位置；
- `onDestroyView()` 记录位置，返回后首次 `submitList` 完成时恢复一次，避免总是跳回第一行。

## 4. 验证

环境：Pixel_4 模拟器，Android 16 / API 36，1080×2280。

构建与静态检查：

- `:app:assembleDebug`：通过；
- `:app:testDebugUnitTest`：通过；
- `:app:lintDebug`：通过；
- 构建日志：`build/build_search_viewer2.log`。

功能验证：

| 步骤 | 结果 | 截图 / 层级 |
|------|------|-------------|
| 搜索 `png` | 显示 4 张图片 | `build/search_results_png.png` |
| 点击第 3 张 | 进入预览页，标题 `3 / 4` | `build/search_open_viewer.png`、`build/window_search_final_viewer.xml` |
| 系统返回 | 回到搜索页，关键词仍为 `png`，4 张结果仍在 | `build/search_back_final.png`、`build/window_search_final_back.xml` |
| 点击第 1 张 | 预览标题 `1 / 4` | `build/search_open_viewer_first.png` |
| 再次返回 | 仍在搜索页，关键词和结果保持 | `build/search_back_after_first.png` |

说明：模拟器 `adb screencap` 在预览页右上角仍可能残留上一次的“分享/详情/删除”菜单图像，这是之前已确认的模拟器合成层残影。`uiautomator dump` 中只有 `viewer_image`、`toolbar`、`btn_more`，没有 `menu_panel` / `menu_share`，残影不可点击，不影响本次功能。

## 5. 已知限制

- `searchMedia()` 当前是一次性查询，不监听 MediaStore 变化；如果在预览页删除照片，返回搜索页时列表可能仍保留已删除项，直到重新输入关键词。
- 搜索页滚动位置保存在 ViewModel 中，进程被系统杀死后不保证恢复；普通进入预览再返回不受影响。
- 搜索页暂不支持长按多选，点击只进入预览。

## 6. 涉及文件

- `app/src/main/java/com/hongshengli/album/ui/search/SearchFragment.kt`
- `app/src/main/java/com/hongshengli/album/ui/search/SearchViewModel.kt`
- `app/src/main/java/com/hongshengli/album/ui/viewer/ViewerViewModel.kt`
- `app/src/main/java/com/hongshengli/album/ui/viewer/ImageViewerFragment.kt`
- `app/src/main/res/navigation/nav_graph.xml`
