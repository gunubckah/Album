# 相册 App 测试文档

## 版本历史

| 版本 | 日期 | 说明 |
|------|------|------|
| 1.0 | 2026-05-30 | 初稿 |

---

## 1. 测试策略概览

采用「测试金字塔」策略，以单元测试为基础，集成测试为补充，UI 自动化测试验证端到端流程。

```
         ┌───────────┐
         │  UI 测试   │  ← 少量，端到端关键路径（Espresso）
        ┌┴───────────┴┐
        │  集成测试    │  ← 适量，跨层边界（Room, MediaStore Mock）
       ┌┴─────────────┴┐
       │   单元测试     │  ← 大量，覆盖所有 Use Case / ViewModel / Utils
       └───────────────┘
```

| 测试类型 | 运行位置 | 目录 | 目标覆盖率 |
|---------|---------|------|---------|
| 单元测试 | JVM（本机） | `src/test/` | ≥ 80% |
| 集成测试 | Android 设备/模拟器 | `src/androidTest/` | 关键路径 100% |
| UI 自动化测试 | Android 设备/模拟器 | `src/androidTest/` | 主流程覆盖 |

---

## 2. 测试依赖配置

在 `app/build.gradle.kts` `dependencies` 块中需添加（后续实现阶段添加）：

```kotlin
// 单元测试
testImplementation("junit:junit:4.13.2")
testImplementation("org.mockito.kotlin:mockito-kotlin:5.x")
testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.x")
testImplementation("app.cash.turbine:turbine:1.x")         // Flow 测试
testImplementation("com.google.truth:truth:1.4.x")

// Room 测试（单元/集成）
testImplementation("androidx.room:room-testing:2.6.x")
androidTestImplementation("androidx.room:room-testing:2.6.x")

// 集成 / UI 测试
androidTestImplementation("androidx.test.ext:junit:1.3.x")
androidTestImplementation("androidx.test.espresso:espresso-core:3.7.x")
androidTestImplementation("androidx.test.espresso:espresso-contrib:3.7.x")
androidTestImplementation("androidx.navigation:navigation-testing:2.8.x")
androidTestImplementation("com.google.dagger:hilt-android-testing:2.51.x")
```

---

## 3. 单元测试

### 3.1 Domain 层 — Use Case 测试

#### TC-UC-001：`GetAlbumsUseCase` — 正常获取相册列表

- **对应需求**：REQ-301、REQ-302
- **测试类**：`GetAlbumsUseCaseTest`
- **前置条件**：Mock `AlbumRepository` 返回 3 个相册（含「所有照片」、「相机」、「下载」）
- **操作步骤**：调用 `GetAlbumsUseCase.invoke()`
- **预期结果**：
  1. 返回 Flow，首次 emit 包含 3 个 `Album` 对象
  2. 每个 Album 的 `mediaCount > 0`
  3. 「所有照片」相册排在第一位

#### TC-UC-002：`GetAlbumsUseCase` — 仓库异常时

- **对应需求**：REQ-301
- **前置条件**：Mock `AlbumRepository` 抛出 `IOException`
- **预期结果**：Flow 以 `Error` 状态 emit，不崩溃

#### TC-UC-003：`GetMediaByAlbumUseCase` — 按类型筛选

- **对应需求**：REQ-206
- **前置条件**：Mock 返回混合列表（5 图 + 3 视频）
- **操作步骤**：分别以 `MediaType.IMAGE`、`MediaType.VIDEO`、`MediaType.ALL` 调用
- **预期结果**：IMAGE 返回 5 条；VIDEO 返回 3 条；ALL 返回 8 条

#### TC-UC-004：`DeleteMediaUseCase` — 批量删除

- **对应需求**：REQ-601、REQ-603
- **前置条件**：Mock 仓库，传入 ids `[1L, 2L, 3L]`
- **预期结果**：
  1. `Result.Success` 返回
  2. `repository.deleteMedia` 以相同 ids 被调用一次

#### TC-UC-005：`SearchMediaUseCase` — 关键字搜索

- **对应需求**：REQ-701
- **前置条件**：Mock 返回包含 `IMG_2024_vacation.jpg` 等文件的列表
- **操作步骤**：搜索关键字 `"vacation"`
- **预期结果**：返回列表中所有文件名包含 `vacation` 的媒体

#### TC-UC-006：`SearchMediaUseCase` — 空关键字

- **对应需求**：REQ-701
- **操作步骤**：搜索空字符串 `""`
- **预期结果**：返回全量媒体列表（不做过滤）

#### TC-UC-007：`MoveToTrashUseCase` — Android 11+ Trash

- **对应需求**：REQ-601、REQ-E401
- **前置条件**：模拟 SDK >= 30 环境，Mock `MediaRepository.moveToTrash`
- **预期结果**：调用 `moveToTrash`，不调用 `deleteMedia`

#### TC-UC-008：`GetTrashMediaUseCase` — 获取回收站列表

- **对应需求**：REQ-E401
- **前置条件**：Room Trash 表含 2 条软删除记录
- **预期结果**：返回 2 条，均标记 `isTrashed = true`

---

### 3.2 Presentation 层 — ViewModel 测试

#### TC-VM-001：`AlbumListViewModel` — 初始加载状态

- **对应需求**：REQ-301
- **测试类**：`AlbumListViewModelTest`
- **工具**：`TestCoroutineDispatcher`、Turbine
- **操作步骤**：创建 ViewModel，立即收集 `uiState`
- **预期结果**：首个 emit 为 `UiState.Loading`，随后 emit 为 `UiState.Success`

#### TC-VM-002：`AlbumListViewModel` — 错误状态传播

- **对应需求**：NFR-04
- **前置条件**：Use Case 抛出异常
- **预期结果**：`uiState` emit `UiState.Error`，message 非空

#### TC-VM-003：`MediaGridViewModel` — 多选模式切换

- **对应需求**：REQ-602
- **操作步骤**：长按选中第 1 项，再点击选中第 2 项，再反选第 1 项
- **预期结果**：
  1. 长按后 `isMultiSelectMode = true`
  2. 第 2 项被选中后 `selectedCount == 2`
  3. 反选后 `selectedCount == 1`

#### TC-VM-004：`MediaGridViewModel` — 退出多选模式

- **操作步骤**：多选模式下调用 `clearSelection()`
- **预期结果**：`isMultiSelectMode = false`，`selectedCount == 0`

#### TC-VM-005：`SearchViewModel` — 搜索防抖

- **对应需求**：REQ-701
- **操作步骤**：在 300ms 内连续输入 `"v"`、`"va"`、`"vac"`
- **预期结果**：Use Case 仅被调用一次（防抖 500ms）

#### TC-VM-006：`ViewerViewModel` — 图片翻页

- **对应需求**：REQ-401
- **前置条件**：列表含 5 张图片，初始位置 index=2
- **操作步骤**：调用 `navigateNext()`，再调用 `navigatePrev()`
- **预期结果**：index 依次为 3、2

#### TC-VM-007：`ViewerViewModel` — 边界翻页

- **操作步骤**：在 index=0 调用 `navigatePrev()`；在 index=4 调用 `navigateNext()`
- **预期结果**：index 不变，不抛出异常

---

### 3.3 Data 层 — Repository / Mapper 测试

#### TC-DATA-001：`MediaMapper` — MediaStore Cursor 映射

- **测试类**：`MediaMapperTest`
- **操作步骤**：构造 Mock Cursor，包含完整列（id、uri、name、size 等）
- **预期结果**：映射结果与 Cursor 数据完全一致

#### TC-DATA-002：`MediaMapper` — 视频时长字段映射

- **对应需求**：REQ-207
- **操作步骤**：Cursor `duration` 列值为 `32000`（32 秒）
- **预期结果**：`Media.duration == 32000L`

#### TC-DATA-003：`MediaMapper` — EXIF 经纬度映射

- **对应需求**：REQ-801
- **操作步骤**：Cursor 包含 `latitude = 31.2304`、`longitude = 121.4737`
- **预期结果**：`Media.latitude == 31.2304`、`Media.longitude == 121.4737`

#### TC-DATA-004：`MediaMapper` — 缺失 EXIF 字段时

- **操作步骤**：Cursor `latitude`、`longitude` 列为 NULL
- **预期结果**：`Media.latitude == null`、`Media.longitude == null`，无异常

---

### 3.4 工具类测试

#### TC-UTIL-001：`DateUtils.formatDateHeader` — 今天

- **对应需求**：REQ-304
- **操作步骤**：传入今天的时间戳
- **预期结果**：返回 `"今天"`

#### TC-UTIL-002：`DateUtils.formatDateHeader` — 昨天

- **预期结果**：返回 `"昨天"`

#### TC-UTIL-003：`DateUtils.formatDateHeader` — 今年内其他日期

- **预期结果**：格式为 `"MM月dd日"`（如 `"03月15日"`）

#### TC-UTIL-004：`DateUtils.formatDateHeader` — 跨年日期

- **预期结果**：格式为 `"yyyy年MM月dd日"`

#### TC-UTIL-005：`DateUtils.formatDuration` — 格式化视频时长

- **操作步骤**：分别传入 `5000`（5s）、`65000`（1m5s）、`3661000`（1h1m1s）
- **预期结果**：分别为 `"0:05"`、`"1:05"`、`"1:01:01"`

#### TC-UTIL-006：`FileUtils.getMimeType` — 已知扩展名

- **操作步骤**：传入 `.jpg`、`.mp4`、`.heic`
- **预期结果**：分别返回 `"image/jpeg"`、`"video/mp4"`、`"image/heic"`

#### TC-UTIL-007：`ExifUtils.extractExif` — 有效 JPEG 文件

- **对应需求**：REQ-801
- **操作步骤**：使用测试资源中的标准 JPEG 文件
- **预期结果**：返回非空 `ExifData`，包含宽高、方向信息

---

## 4. 集成测试

### 4.1 Room 数据库测试

#### TC-DB-001：`FavoriteDao` — 添加收藏

- **测试类**：`FavoriteDaoTest`
- **操作步骤**：插入 `FavoriteEntity(mediaId = 1L, addedAt = System.currentTimeMillis())`
- **预期结果**：`getFavorites()` 返回列表长度 == 1

#### TC-DB-002：`FavoriteDao` — 重复添加收藏（唯一约束）

- **操作步骤**：插入相同 `mediaId` 两次，策略为 `REPLACE`
- **预期结果**：列表中只有一条记录

#### TC-DB-003：`FavoriteDao` — 删除收藏

- **操作步骤**：插入后再调用 `deleteFavorite(mediaId = 1L)`
- **预期结果**：`getFavorites()` 返回空列表

#### TC-DB-004：`TrashDao` — 软删除入回收站

- **对应需求**：REQ-E401
- **操作步骤**：插入 `TrashEntity(mediaId = 5L, deletedAt = now, expireAt = now + 30天)`
- **预期结果**：`getTrashItems()` 包含该记录

#### TC-DB-005：`TrashDao` — 过期清理

- **对应需求**：REQ-E403
- **操作步骤**：插入一条 `expireAt` 为过去时间的记录，调用 `deleteExpired(currentTime)`
- **预期结果**：记录被删除

#### TC-DB-006：`SettingsDataSource` — 主题偏好读写

- **对应需求**：REQ-902
- **操作步骤**：写入 `ThemeMode.DARK`，再读取
- **预期结果**：读取值为 `ThemeMode.DARK`

---

### 4.2 MediaRepository 集成测试（使用 Mock ContentProvider）

#### TC-REPO-001：`MediaRepositoryImpl` — 媒体列表加载

- **前置条件**：注入 Mock `ContentResolver` 返回预定义 Cursor（3 图 2 视频）
- **操作步骤**：调用 `getMediaStream(MediaType.ALL)` 收集首次 emit
- **预期结果**：返回 5 条 `Media`，类型分别正确

#### TC-REPO-002：`MediaRepositoryImpl` — 空相册处理

- **前置条件**：Mock Cursor 返回空结果集
- **预期结果**：emit 空列表，不抛出异常

---

## 5. UI 自动化测试（Espresso）

### 5.1 权限请求流程

#### TC-UI-001：首次启动权限引导

- **对应需求**：REQ-101、REQ-102
- **前置条件**：未授予存储权限，清除应用数据
- **操作步骤**：
  1. 启动应用
  2. 检查权限请求对话框是否弹出
  3. 点击「允许」
- **预期结果**：权限授予后相册列表正常加载（不显示空状态）

#### TC-UI-002：权限拒绝后显示引导

- **对应需求**：REQ-102
- **操作步骤**：点击「拒绝」
- **预期结果**：界面显示说明文案和「去设置」按钮

---

### 5.2 相册列表

#### TC-UI-101：相册列表正常展示

- **对应需求**：REQ-301、REQ-302
- **前置条件**：设备上有图片和视频
- **预期结果**：
  1. 至少显示「所有照片」相册
  2. 封面缩略图非空
  3. 媒体数量 > 0

#### TC-UI-102：点击相册进入媒体网格

- **对应需求**：REQ-301
- **操作步骤**：点击任意相册项
- **预期结果**：导航至 `MediaGridFragment`，标题栏显示相册名称

---

### 5.3 媒体网格

#### TC-UI-201：网格列数切换

- **对应需求**：REQ-305
- **操作步骤**：点击顶部「列数」图标，依次选择 2 列、3 列、4 列
- **预期结果**：每次切换后网格列数立即更新

#### TC-UI-202：长按进入多选模式

- **对应需求**：REQ-602
- **操作步骤**：长按第 1 张图片
- **预期结果**：顶栏出现「已选 1 项」，图片角标显示选中状态

#### TC-UI-203：多选后批量删除

- **对应需求**：REQ-603
- **操作步骤**：
  1. 长按进入多选，选中 2 张图片
  2. 点击「删除」
  3. 确认对话框点击「确认」
- **预期结果**：2 张图片从列表中消失，显示 Toast 提示

---

### 5.4 全屏查看器

#### TC-UI-301：图片全屏查看

- **对应需求**：REQ-401
- **操作步骤**：点击任意缩略图
- **预期结果**：全屏显示图片，状态栏/导航栏隐藏

#### TC-UI-302：图片左右滑动切换

- **对应需求**：REQ-401
- **操作步骤**：向左滑动
- **预期结果**：切换到下一张图片，页面指示器更新

#### TC-UI-303：双击缩放

- **对应需求**：REQ-403
- **操作步骤**：双击图片
- **预期结果**：图片放大至 3×，再次双击还原为 1×

---

### 5.5 搜索功能

#### TC-UI-401：搜索有结果

- **对应需求**：REQ-701
- **操作步骤**：点击搜索 Tab，输入设备上已知的文件名关键字
- **预期结果**：列表显示匹配结果

#### TC-UI-402：搜索无结果

- **对应需求**：REQ-704
- **操作步骤**：输入 `"zzz_no_such_file_xyz"`
- **预期结果**：显示空状态插画和提示文案

#### TC-UI-403：清空搜索框

- **操作步骤**：在有内容时点击搜索框内「清除」图标
- **预期结果**：搜索框清空，结果列表重置为初始状态

---

### 5.6 设置页

#### TC-UI-501：深色模式切换

- **对应需求**：REQ-902
- **操作步骤**：进入设置，切换主题为「深色」
- **预期结果**：应用主题立即切换为深色，无需重启

---

## 6. 扩展功能测试

### 6.1 照片编辑

#### TC-E-001：裁剪后保存为新文件

- **对应需求**：REQ-E101、REQ-E106
- **操作步骤**：进入编辑器，裁剪图片为 1:1，点击保存
- **预期结果**：原图不变，相册中新增一张裁剪后的图片

#### TC-E-002：滤镜应用

- **对应需求**：REQ-E104
- **操作步骤**：选择「黑白」滤镜，预览效果，点击保存
- **预期结果**：新文件以黑白色调保存

### 6.2 回收站

#### TC-E-101：删除后在回收站可见（Android 11+）

- **对应需求**：REQ-E401
- **操作步骤**：删除一张图片，进入回收站
- **预期结果**：被删除的图片出现在回收站列表

#### TC-E-102：从回收站还原

- **对应需求**：REQ-E402
- **操作步骤**：在回收站选中图片，点击「还原」
- **预期结果**：图片重新出现在原相册，回收站中移除

### 6.3 重复照片检测

#### TC-E-201：检测出重复照片

- **对应需求**：REQ-E202
- **前置条件**：设备上有同一张图片的两个副本
- **操作步骤**：进入「重复照片」功能
- **预期结果**：两张图片被分为一组，提示用户选择保留哪张

---

## 7. 非功能性测试

### 7.1 性能测试

| 测试编号 | 场景 | 工具 | 验收标准 |
|---------|------|------|---------|
| TC-PERF-001 | 1000 张图片相册首次加载时间 | Android Profiler | ≤ 2 秒 |
| TC-PERF-002 | 网格视图快速滚动 FPS | Systrace / GPU Profiler | ≥ 60fps |
| TC-PERF-003 | 应用冷启动时间 | adb shell am start -W | ≤ 1.5 秒 |
| TC-PERF-004 | 后台内存占用 | Android Profiler | ≤ 150MB |

### 7.2 兼容性测试

| 测试编号 | 场景 | 验收标准 |
|---------|------|---------|
| TC-COMPAT-001 | Android 7.0（API 24）最低版本 | 功能正常，权限申请正确 |
| TC-COMPAT-002 | Android 13（API 33）分颗粒度媒体权限 | READ_MEDIA_IMAGES/VIDEO 正常 |
| TC-COMPAT-003 | Android 11（API 30）Scoped Storage | MediaStore Trash API 正常 |
| TC-COMPAT-004 | 不同屏幕分辨率（720p / 1080p / 2K） | UI 布局无截断或溢出 |
| TC-COMPAT-005 | 折叠屏展开/折叠状态切换 | 布局自适应，播放状态保持 |

### 7.3 安全测试

| 测试编号 | 场景 | 验收标准 |
|---------|------|---------|
| TC-SEC-001 | 通过 ADB 访问隐私相册目录 | 目录无法访问或内容已加密 |
| TC-SEC-002 | 备份还原后隐私相册数据 | 数据不被还原（backup_rules 生效） |
| TC-SEC-003 | 分享图片时 URI 类型 | URI 以 `content://` 开头，非 `file://` |
| TC-SEC-004 | 生物认证失败 3 次后 | 锁定状态触发，无法绕过 |
