# 相册 App 架构文档

## 版本历史

| 版本 | 日期 | 说明 |
|------|------|------|
| 1.0 | 2026-05-30 | 初稿 |

---

## 1. 架构总览

采用 **MVVM + Clean Architecture** 三层分层架构，结合 Android Jetpack 组件，实现关注点分离、可测试性与可扩展性。

```
┌─────────────────────────────────────────────────────┐
│                  Presentation Layer                  │
│   Activity / Fragment + ViewBinding + ViewModel         │
├─────────────────────────────────────────────────────┤
│                   Domain Layer                       │
│        Use Cases + Repository Interfaces             │
├─────────────────────────────────────────────────────┤
│                    Data Layer                        │
│   Repository Impl + MediaStore + Room + DataStore    │
└─────────────────────────────────────────────────────┘
```

**核心原则**：
- 依赖方向严格由外向内（Presentation → Domain ← Data）
- Domain 层不依赖任何 Android 框架类
- 所有异步操作使用 Kotlin Coroutines + Flow

---

## 2. 技术栈

| 类别 | 技术选型 | 版本目标 |
|------|---------|---------|
| 语言 | Kotlin | 2.2.0 |
| UI | Android Views + ViewBinding | - |
| 响应式 | Kotlin Coroutines + Flow | - |
| 依赖注入 | Hilt | 2.61 |
| 图片加载 | Coil 3 | 3.x |
| 视频播放 | Media3 (ExoPlayer) | 1.x |
| 本地数据库 | Room | 2.8.5 |
| 键值存储 | DataStore Preferences | 1.1+ |
| 导航 | Navigation Component | 2.8+ |
| 媒体访问 | MediaStore API | - |
| 图片编辑 | uCrop（裁剪）+ ColorMatrix（滤镜） | - |
| 生物认证 | BiometricPrompt | - |
| 机器学习 | ML Kit Image Labeling（设备端） | - |
| 构建 | AGP 9.0.1 + Gradle 9.1 + KSP 2.3.9 | - |

---

## 3. 包结构

```
com.hongshengli.album
├── di/                         # Hilt 依赖注入模块
│   ├── AppModule.kt
│   ├── DatabaseModule.kt
│   └── RepositoryModule.kt
│
├── domain/                     # Domain 层（纯 Kotlin，无 Android 依赖）
│   ├── model/                  # 领域模型
│   │   ├── Media.kt            # 统一媒体实体（图片/视频）
│   │   ├── Album.kt            # 相册实体
│   │   └── MediaType.kt        # 枚举：IMAGE / VIDEO / ALL
│   ├── repository/             # 仓库接口
│   │   ├── MediaRepository.kt
│   │   └── AlbumRepository.kt
│   └── usecase/                # 用例
│       ├── GetAlbumsUseCase.kt
│       ├── GetMediaByAlbumUseCase.kt
│       ├── DeleteMediaUseCase.kt
│       ├── SearchMediaUseCase.kt
│       ├── GetMediaDetailUseCase.kt
│       ├── MoveToTrashUseCase.kt
│       └── GetTrashMediaUseCase.kt
│
├── data/                       # Data 层
│   ├── repository/             # 仓库实现
│   │   ├── MediaRepositoryImpl.kt
│   │   └── AlbumRepositoryImpl.kt
│   ├── source/
│   │   ├── local/
│   │   │   ├── mediastore/     # MediaStore 数据源
│   │   │   │   ├── MediaStoreDataSource.kt
│   │   │   │   └── MediaStoreCursor.kt
│   │   │   ├── room/           # Room 数据库
│   │   │   │   ├── AlbumDatabase.kt
│   │   │   │   ├── entity/
│   │   │   │   │   ├── FavoriteEntity.kt
│   │   │   │   │   └── TrashEntity.kt
│   │   │   │   └── dao/
│   │   │   │       ├── FavoriteDao.kt
│   │   │   │       └── TrashDao.kt
│   │   │   └── datastore/      # DataStore 设置存储
│   │   │       └── SettingsDataSource.kt
│   └── mapper/                 # 数据层 → 领域层映射
│       └── MediaMapper.kt
│
├── ui/                         # Presentation 层
│   ├── main/                   # 主界面（底部导航）
│   │   ├── MainActivity.kt
│   │   └── MainViewModel.kt
│   ├── album/                  # 相册列表
│   │   ├── AlbumListFragment.kt
│   │   ├── AlbumListViewModel.kt
│   │   └── adapter/
│   │       └── AlbumAdapter.kt
│   ├── media/                  # 媒体网格（相册内容）
│   │   ├── MediaGridFragment.kt
│   │   ├── MediaGridViewModel.kt
│   │   └── adapter/
│   │       └── MediaGridAdapter.kt
│   ├── viewer/                 # 全屏查看器
│   │   ├── ImageViewerFragment.kt
│   │   ├── VideoPlayerFragment.kt
│   │   └── ViewerViewModel.kt
│   ├── timeline/               # 时间线视图
│   │   ├── TimelineFragment.kt
│   │   └── TimelineViewModel.kt
│   ├── detail/                 # 媒体详情（EXIF）
│   │   └── MediaDetailFragment.kt
│   ├── search/                 # 搜索
│   │   ├── SearchFragment.kt
│   │   └── SearchViewModel.kt
│   ├── editor/                 # 照片编辑
│   │   ├── EditorActivity.kt
│   │   └── EditorViewModel.kt
│   ├── trash/                  # 回收站
│   │   ├── TrashFragment.kt
│   │   └── TrashViewModel.kt
│   ├── settings/               # 设置
│   │   └── SettingsFragment.kt
│   └── common/                 # 公共 UI 组件
│       ├── widget/
│       │   ├── ZoomableImageView.kt
│       │   └── EmptyStateView.kt
│       └── permission/
│           └── PermissionHelper.kt
│
└── utils/                      # 工具类
    ├── FileUtils.kt
    ├── ExifUtils.kt
    ├── ImageUtils.kt
    └── DateUtils.kt
```

---

## 4. 分层详细设计

### 4.1 Domain 层

**领域模型 `Media`**：
```kotlin
data class Media(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val mediaType: MediaType,   // IMAGE / VIDEO
    val bucketId: Long,
    val bucketName: String,
    val size: Long,             // bytes
    val width: Int,
    val height: Int,
    val duration: Long,         // ms，视频专用
    val dateAdded: Long,        // Unix timestamp (s)
    val dateModified: Long,
    val dateTaken: Long,        // EXIF 拍摄时间
    val latitude: Double?,
    val longitude: Double?,
    val isFavorite: Boolean = false,
    val isTrashed: Boolean = false
)
```

**仓库接口 `MediaRepository`**：
```kotlin
interface MediaRepository {
    fun getMediaStream(type: MediaType): Flow<List<Media>>
    fun getMediaByAlbum(bucketId: Long, type: MediaType): Flow<List<Media>>
    suspend fun deleteMedia(ids: List<Long>): Result<Unit>
    suspend fun moveToTrash(ids: List<Long>): Result<Unit>
    suspend fun restoreFromTrash(ids: List<Long>): Result<Unit>
    fun searchMedia(query: String): Flow<List<Media>>
    suspend fun getMediaDetail(id: Long): Media?
}
```

### 4.2 Data 层

**MediaStoreDataSource** 负责通过 `ContentResolver` 查询 `MediaStore.Images.Media` 和 `MediaStore.Video.Media`，封装为 `Flow`（使用 `ContentObserver` 监听变化，实现自动刷新）。

**Room 数据库** 仅存储应用侧状态（收藏、低版本软删除的回收站），不缓存媒体文件本身。

**DataStore** 存储用户偏好设置（主题、列数、默认视图等）。

### 4.3 Presentation 层

- `ViewModel` 订阅 Use Case 返回的 `Flow`，转换为 `StateFlow<UiState>` 供 Fragment/Activity 观察
- `UiState` 采用密封类封装 Loading / Success / Error 三态
- Fragment 仅负责 UI 渲染和用户事件上报，不含业务逻辑

```kotlin
sealed class UiState<out T> {
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}
```

---

## 5. 导航结构

采用 Navigation Component 单 Activity 多 Fragment 架构：

```
MainActivity (NavHostFragment)
├── AlbumListFragment          ← 底部导航「相册」
├── TimelineFragment           ← 底部导航「时间线」
├── SearchFragment             ← 底部导航「搜索」
├── SettingsFragment           ← 底部导航「设置」
├── MediaGridFragment          ← 从 AlbumListFragment 进入
├── ImageViewerFragment        ← 从 MediaGrid / Timeline 进入
├── VideoPlayerFragment        ← 从 MediaGrid / Timeline 进入
├── MediaDetailFragment        ← 从 Viewer 进入
└── TrashFragment              ← 从 Settings 进入

EditorActivity (独立 Activity)  ← 从 ImageViewer 进入
```

底部导航栏 Tab：相册 | 时间线 | 搜索 | 设置

---

## 6. 数据流

```
用户操作
    │
    ▼
Fragment/Activity
    │ 调用 ViewModel 方法
    ▼
ViewModel
    │ 调用 Use Case
    ▼
Use Case
    │ 调用 Repository 接口
    ▼
Repository Impl
    │ 聚合多数据源
    ├── MediaStoreDataSource  (MediaStore API)
    ├── FavoriteDao           (Room)
    └── TrashDao              (Room)
    │
    ▼
Flow<List<Media>>
    │ 沿调用链回传
    ▼
ViewModel StateFlow<UiState>
    │ collectAsState / observe
    ▼
Fragment 更新 UI
```

---

## 7. 关键技术方案

### 7.1 媒体变化监听

注册 `ContentObserver` 到 `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` 和 `MediaStore.Video.Media.EXTERNAL_CONTENT_URI`，触发时 `emit` 新数据，保持 `Flow` 实时性。

### 7.2 图片加载

使用 **Coil 3** 加载缩略图，配置：
- 内存缓存：JVM 堆的 25%
- 磁盘缓存：256MB
- 缩略图分辨率：`width / spanCount` × `width / spanCount`
- 对 HEIC 格式启用 `ImageDecoderDecoder`

### 7.3 视频播放

使用 **Media3 ExoPlayer**，在 `VideoPlayerFragment` 中通过 `PlayerView` 展示，`ExoPlayer` 实例绑定 `ViewModel` 生命周期，避免配置变更后重建。

### 7.4 文件操作安全

所有对外分享通过 **FileProvider** 提供 `content://` URI，`AndroidManifest.xml` 中配置 `filepaths.xml`，禁止直接暴露 `file://` URI（避免 FileUriExposedException 和数据泄漏）。

### 7.5 权限分版本处理

```kotlin
val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    arrayOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
} else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    arrayOf(READ_EXTERNAL_STORAGE)
} else {
    arrayOf(READ_EXTERNAL_STORAGE, WRITE_EXTERNAL_STORAGE)
}
```

### 7.6 图片编辑

- 裁剪：集成 **uCrop** 库，启动独立 Activity
- 滤镜/调色：使用 `ColorMatrix` + `BitmapFactory` 在 IO 协程中处理，完成后写入新文件

---

## 8. 安全设计

| 风险点 | 措施 |
|--------|------|
| 文件路径泄漏 | 仅使用 FileProvider content:// URI 对外共享 |
| 隐私相册数据 | 文件存储在私有目录 `filesDir`，使用 AES-256-GCM 加密 |
| 未授权访问隐私相册 | BiometricPrompt 强制验证，失败 3 次后锁定 5 分钟 |
| 备份数据泄漏 | 隐私相册目录加入 `backup_rules.xml` 排除列表 |
| SQL 注入 | Room 使用参数化查询，MediaStore 查询使用 selectionArgs |

---

## 9. 性能优化策略

| 场景 | 优化措施 |
|------|---------|
| 大量缩略图加载 | Coil 内存 + 磁盘双级缓存；RecyclerView 复用 |
| MediaStore 查询 | 仅查询必要列；在 IO Dispatcher 执行；ContentObserver 防抖 500ms |
| 视频封面加载 | MediaMetadataRetriever 提取第一帧，结果写入磁盘缓存 |
| 滑动性能 | 预加载相邻 2 屏缩略图；滑动时暂停 GIF 播放 |
| 冷启动 | 延迟 Hilt 组件初始化；主 Activity 使用 SplashScreen API |
