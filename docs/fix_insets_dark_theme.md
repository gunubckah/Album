# 时间线/搜索顶部避让与深色模式闪烁修复

- 日期：2026-12-08
- 范围：`TimelineFragment`、`SearchFragment`、`SettingsFragment`、`AlbumApplication`
- 设备：Pixel_4 AVD，Android 16 / API 36，1080×2280

## 1. 现象

- 时间线页面标题距离状态栏过近，文字几乎贴到状态栏。
- 搜索页的搜索框距离状态栏过近。
- 设置页切换到深色模式后，页面在浅色与深色之间来回闪烁；切回浅色也会出现同样的不稳定现象。

## 2. 根因

### 2.1 顶部避让

项目使用 `enableEdgeToEdge()`，内容会绘制到状态栏下方。已有的 `applyTopSystemBarPadding()` 只在 `AlbumListFragment` 和 `MediaGridFragment` 调用；`TimelineFragment`、`SearchFragment`、`SettingsFragment` 都没有调用，因此根布局没有叠加状态栏高度。

### 2.2 深色模式闪烁

`SettingsFragment` 的主题切换存在“程序化选中 → 触发监听器 → 再次切换主题”的循环：

1. `SettingsViewModel.themeMode` 是 `stateIn(..., "system")`，初次订阅会先发出默认值 `"system"`；
2. `observeState()` 收到状态后调用 `themeRadioGroup.check(...)`；
3. `check()` 会触发表单的 `OnCheckedChangeListener`；
4. 监听器又调用 `viewModel.setThemeMode(...)` 和 `AppCompatDelegate.setDefaultNightMode(...)`；
5. 深色选择导致 Activity 重建后，新的 Fragment 再次收到默认 `"system"`，再次切回系统主题，随后 DataStore 又发出 `"dark"`，再次切深色。

结果就是 `system → dark → system → dark` 反复重建 Activity，表现为整页闪烁。

另外，主题只在设置页切换时应用，进程重启后 `AppCompatDelegate` 的静态状态丢失，会出现“设置了深色，重启后变回浅色”的问题。

## 3. 修复

### 3.1 统一顶部系统栏避让

- `TimelineFragment.onViewCreated()` 增加 `binding.root.applyTopSystemBarPadding()`；
- `SearchFragment.onViewCreated()` 增加同样调用；
- `SettingsFragment.onViewCreated()` 也补上，保持四个主 Tab 的顶部间距一致。

### 3.2 阻止程序化选中触发主题切换

`SettingsFragment` 增加 `isSyncingThemeSelection`：

```kotlin
private var isSyncingThemeSelection = false

binding.themeRadioGroup.setOnCheckedChangeListener { _, checkedId ->
    if (isSyncingThemeSelection) return@setOnCheckedChangeListener
    // 只有用户点击才持久化并应用主题
}
```

状态回填时加保护：

```kotlin
if (binding.themeRadioGroup.checkedRadioButtonId != radioId) {
    isSyncingThemeSelection = true
    try {
        binding.themeRadioGroup.check(radioId)
    } finally {
        isSyncingThemeSelection = false
    }
}
```

`applyTheme()` 同时比较当前 `AppCompatDelegate.getDefaultNightMode()`，相同模式直接返回，避免重复触发重建。

### 3.3 启动时恢复已保存主题

新增 `ui/common/ThemeMode.kt`，统一主题字符串与 `MODE_NIGHT_*` 的映射。

`AlbumApplication.onCreate()` 在首个 Activity 创建前读取 DataStore 中的 `theme_mode` 并调用 `AppCompatDelegate.setDefaultNightMode(...)`：

```kotlin
val mode = runCatching {
    runBlocking { settingsDataSource.themeMode.first() }
}.getOrDefault(ThemeMode.SYSTEM)
AppCompatDelegate.setDefaultNightMode(ThemeMode.toNightMode(mode))
```

这样深色模式在进程重启后仍能恢复，不再只依赖设置页内的静态状态。

## 4. 验证

### 4.1 构建与静态检查

```powershell
$env:JAVA_HOME="D:\Tools\Android Studio-2025\IDE\jbr"
Set-Location "D:\study\program\GitHub\Album"
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain
```

结果：`BUILD SUCCESSFUL`。日志：

- `build/build_insets_theme_persist.log`
- `build/test_lint_insets_theme.log`

### 4.2 模拟器实测

| 场景 | 操作 | 结果 |
|---|---|---|
| 时间线顶部 | 底部 Tab 切到“时间线” | 标题“时间线”位于状态栏下方，不再贴边 |
| 搜索顶部 | 底部 Tab 切到“搜索” | 搜索框整体下移，与状态栏有安全间距 |
| 设置顶部 | 底部 Tab 切到“设置” | 标题“设置”同样避让状态栏 |
| 深色切换 | 设置页点“深色模式” | 单次切换为深色，连续截图无明暗来回闪烁 |
| 浅色切回 | 设置页点“浅色模式” | 单次切回浅色，无闪烁 |
| 进程重启 | 深色模式后 force-stop，再启动 App | 首页直接以深色启动，主题偏好未丢失 |

验证截图：

- `build/album_timeline_inset_fixed2.png`：时间线标题避让状态栏；
- `build/album_search_inset_fixed2.png`：搜索框避让状态栏；
- `build/album_settings_before_dark.png`：设置页顶部避让；
- `build/album_dark_switch_1.png`、`build/album_dark_switch_6.png`：深色切换后连续截图保持一致；
- `build/album_light_switch_1.png`、`build/album_light_switch_5.png`：切回浅色后保持一致；
- `build/album_dark_restart_fixed.png`：重启后仍为深色。

## 5. 遗留

- 主题初始化使用 `runBlocking` 读取 DataStore 首个值，只在 Application 启动时执行一次；如果后续主题项增多，建议改为同步的轻量缓存或启动页预加载。
- 底部导航栏仍使用 `wrap_content`，在 edge-to-edge 下会占据较大高度；本次未调整，属于独立布局优化项。
