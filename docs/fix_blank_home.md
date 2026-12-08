# 相册首页空白修复记录

> 日期：2026-12-08  
> 项目：`D:\study\program\GitHub\Album`  
> 页面：`AlbumListFragment`（底部导航“相册”首页）

## 1. 现象

用户真机截图：进入相册首页后，顶部只显示“相册”标题，底部导航正常，正文区域完全空白；没有“暂无相册”，也没有加载中或权限提示。

## 2. 根因

问题不在 MediaStore 查询，也不在数据为空，而是**无权限分支提前 `return`，页面初始化被整体跳过**。

修复前 `AlbumListFragment.onViewCreated()` 的逻辑：

```kotlin
if (!PermissionHelper.hasPermissions(requireContext())) {
    // Navigate to permission screen or show permission request
    return
}

setupRecyclerView()
observeState()
```

`return` 之后这些工作都没有执行：

- `setupRecyclerView()` 未执行：RecyclerView 没有 LayoutManager 和 Adapter，即使有数据也不会渲染；
- `observeState()` 未执行：没有订阅 `AlbumListViewModel.state`；
- `loadAlbums()` 未调用：ViewModel 不会查询相册；
- `emptyText` 没有显示：所以用户看不到“暂无相册”；
- 没有发起系统权限请求：所以也不会弹授权框。

最终页面只剩下布局里静态的 Toolbar 和 BottomNavigation，正文自然是空白。`fragment_permission.xml` 虽然存在，但没有对应的 Fragment 类，也没有接入 `nav_graph.xml`，因此不会被自动展示。

## 3. 修改内容

### 3.1 权限判定兼容 Android 14 部分照片

`PermissionHelper` 新增：

```kotlin
fun hasMediaAccess(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        ) == PackageManager.PERMISSION_GRANTED
    ) {
        return true
    }
    return hasPermissions(context)
}
```

Android 14 用户选择“仅允许部分照片”时，`READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` 可能仍是拒绝状态，但 `READ_MEDIA_VISUAL_USER_SELECTED` 已授予。只看前两个权限会把这类用户误判为无权限。

`AndroidManifest.xml` 增加：

```xml
<uses-permission android:name="android.permission.READ_MEDIA_VISUAL_USER_SELECTED" />
```

### 3.2 首页权限流程（2026-12-08 三次调整）

`AlbumListFragment` 的权限入口为“首次自动申请，拒绝后展示卡片，系统不再允许申请时只引导去设置”：

1. `onViewCreated()` 先绑定布局和顶部系统栏避让，并读取 SharedPreferences `permission_prefs` / `media_permission_requested`；
2. 无媒体权限时分流：
   - 从未申请过且 `shouldShowRequestPermissionRationale()` 为 `false`：自动拉起系统权限面板；
   - 已申请过或存在 rationale：只展示提示卡片，不重复自动弹系统框；
3. 系统权限回调：
   - 已授权：关闭对话框，调用 `setupContentIfNeeded()` 初始化列表并加载；
   - 未授权：显示提示卡片并弹出 `MaterialAlertDialogBuilder`；
4. 卡片和对话框按“系统是否还允许申请”动态分流：
   - `shouldShowRequestPermissionRationale()` 为 `true`：卡片文案“点击此处授予权限”，点击后重新发起系统请求；对话框正面“授予权限”、负面“前往设置”；
   - 为 `false`：说明已被系统标记为不再询问（常见于在系统设置中关闭权限后）：卡片文案“点击此处前往设置”，点击直接打开应用设置；对话框正面“前往设置”、负面“取消”；
5. `onResume()` 处理从系统设置页返回后的结果：
   - 已授权：按需初始化并加载；
   - 未授权且此前已初始化：`resetContentForPermissionLoss()` 取消 `stateJob`、清空 adapter、隐藏旧列表和进度条，再显示授权卡片；
6. `permissionRequestInFlight` 防止系统权限框显示期间重复处理；`onDestroyView()` 关闭并置空对话框。

关键修复点：永久拒绝时不再无条件调用 `permissionLauncher.launch(...)`。旧逻辑下系统不会弹面板，回调立即返回 denied，又触发 `showPermissionDialog()`，形成“App 对话框 → 无系统面板 → denied → App 对话框”的循环。现在“无 rationale”分支只打开应用设置页，循环被切断。

### 3.3 ViewModel 加载时机

`AlbumListViewModel` 原来在 `init { loadAlbums() }` 中自动加载。现在改为由 Fragment 在权限通过后调用，并增加 `loadJob`：

```kotlin
private var loadJob: Job? = null

fun loadAlbums() {
    loadJob?.cancel()
    loadJob = viewModelScope.launch {
        // 查询相册
    }
}
```

原因是权限流程会让 Fragment 多次触发加载（系统回调、`onResume`、从设置返回），如果每次 `loadAlbums()` 都启动新的 collector，容易累积重复订阅。现在重复调用会先取消上一次 Job。

## 4. 验证结果

### 构建与静态检查

```powershell
$env:JAVA_HOME="D:\Tools\Android Studio-2025\IDE\jbr"
Set-Location "D:\study\program\GitHub\Album"
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --console=plain
```

结果：`BUILD SUCCESSFUL`。

### 模拟器验证

环境：`Pixel_4` AVD，Android 16 / API 36，1080×2280。

| 场景 | 操作 | 结果 |
|---|---|---|
| 首次无权限 | 撤销 `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_MEDIA_VISUAL_USER_SELECTED` 后启动 | 自动弹出系统“Allow all / Allow limited access / Don't allow”面板，不再先弹 App 对话框 |
| 全部允许 | 系统面板点“Allow all” | 首页显示“所有照片 1 项”和“MyCamera 1 项”，封面和数量正常 |
| 拒绝 | 系统面板点“Don't allow” | 回到 App 后显示权限说明对话框和占位卡片，页面仍可操作，不会空白 |
| 已拒绝再进入 | 关闭对话框，切到时间线再切回相册 | 只显示占位卡片，不重复自动弹系统权限框；点击卡片可再次申请 |
| 设置中撤销 | 已授权后进入系统设置 → Album → Permissions → Photos and videos → “Don't allow”，返回相册 | 旧相册内容被清空，显示“点击此处授予权限”（系统仍允许申请）；点击后正常弹出系统权限面板 |
| 永久拒绝 | 在系统面板再次点“Don't allow”，关闭对话框 | 卡片变为“点击此处前往设置”；点击直接打开应用设置，不再循环弹 App 对话框 |
| 重新授权 | 在应用设置中重新选择“Always allow all”并返回 | 首页恢复显示“所有照片 1 项”和“MyCamera 1 项” |
| 部分允许 | 系统面板点“Allow limited access” → 选择 1 张照片 → “Allow (1)” | `READ_MEDIA_VISUAL_USER_SELECTED=granted`，首页显示该照片所属相册和“所有照片 1 项” |

验证截图：

- `build/album_auto_permission_prompt.png`：首次进入自动弹出的系统权限面板；
- `build/album_auto_permission_denied.png`：拒绝后出现的 App 权限对话框；
- `build/album_auto_permission_card.png`：关闭对话框后的占位卡片；
- `build/album_auto_permission_granted.png`：全部允许后的首页；
- `build/album_auto_permission_reentry.png`：拒绝后切页再回相册，只显示卡片；
- `build/album_after_settings_revoke.png`：系统设置撤销权限后返回相册，旧内容已清空；
- `build/album_revoke_deny1.png`：撤销后首次点击拉起系统面板并拒绝，对话框已改为“取消/前往设置”；
- `build/album_revoke_permanent_card.png`：永久拒绝后的“点击此处前往设置”卡片；
- `build/album_revoke_open_settings.png`：点击卡片直接打开应用设置页；
- `build/album_revoke_regranted.png`：设置中重新授权后首页恢复。

## 5. 遗留与后续

- `fragment_permission.xml` 仍未接入导航图；当前采用对话框 + 占位文案方案，不再依赖该布局。若后续要做独立权限页，可以再接入。
- 权限文案目前仅中文：只有 `values/strings.xml`，未建立 `values-en`，`AlbumListFragment` 中的卡片和对话框文案仍为硬编码；系统权限面板语言由系统控制，App 无法自定义。
- 首页在“有权限但媒体库确实为空”时会走 `UiState.Empty`，显示“暂无相册”；这与本次“无权限空白”是两条不同路径。
- 本次只修复首页权限链路，不改变图片查看器黑屏、Android 11+ 删除无效等既有缺口。
- 页面往返（切换 Tab、预览返回）后的首页空白是另一个 View 生命周期问题，见 `docs/fix_home_blank_after_return.md`。
