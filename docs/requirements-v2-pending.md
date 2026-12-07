# 相册 App — 待实现需求文档（V2 迭代）

## 版本历史

| 版本 | 日期 | 说明 |
|------|------|------|
| 1.0 | 2026-05-30 | 从 V1 进度文档中提取未完成需求 |

---

## 1. 基本功能 — 待完善

### 1.1 内置虚拟相册

- **TODO-001** 添加「所有照片」虚拟相册（bucketId = -1，聚合全部媒体）
- **TODO-002** 添加「相机」虚拟相册（匹配 bucket 名称 `Camera` / `DCIM`）
- **TODO-003** 添加「截图」虚拟相册（匹配 bucket 名称 `Screenshots`）
- **TODO-004** 添加「下载」虚拟相册（匹配 bucket 名称 `Download`）

### 1.2 图片查看器完善

- **TODO-005** 实现 `ZoomableImageView` 自定义控件：
  - 双指捏合缩放（1×~8×）
  - 双击切换 1× ↔ 3×
  - 边缘回弹动画
- **TODO-006** 长按弹出 BottomSheet 菜单（分享、删除、设为壁纸、查看详情）
- **TODO-007** GIF 在全屏查看时自动播放（非首帧静态）

### 1.3 视频播放器

- **TODO-008** 创建 `VideoPlayerFragment`：
  - 集成 Media3 ExoPlayer + PlayerView
  - 自定义播放控制 UI（播放/暂停、进度条、快进退 10s 按钮）
- **TODO-009** 上下滑动手势：左侧调亮度、右侧调音量
- **TODO-010** 支持全屏横屏 / 竖屏切换（配合 OrientationEventListener）
- **TODO-011** 播放结束后回到封面状态（显示第一帧 + 重播按钮）

### 1.4 文件操作

- **TODO-012** 复制/移动到其他相册：
  - 弹出相册选择器（显示所有 bucket 文件夹）
  - 使用 `ContentResolver.openOutputStream()` 写入目标文件夹
  - 更新 MediaStore 索引
- **TODO-013** 设为壁纸：
  - 弹出选择（桌面 / 锁屏 / 同时）
  - 使用 `WallpaperManager.setBitmap(bitmap, visibleCropHint, allowBackup, which)`

### 1.5 搜索完善

- **TODO-014** 日期范围筛选：
  - 使用 Material DateRangePicker
  - 将起止时间转为 `DATE_ADDED` 范围查询条件
- **TODO-015** 搜索历史记录（DataStore 存储最近 10 条关键词）

### 1.6 媒体详情页

- **TODO-016** 创建 `MediaDetailFragment` UI：
  - 文件名、大小（格式化）、格式、分辨率/时长
  - 创建时间、修改时间
  - 文件路径（仅本地显示，不对外暴露）
  - EXIF 卡片：拍摄设备、焦距、光圈、快门速度、ISO
  - GPS 卡片：经纬度 + 「在地图中查看」按钮（跳转 geo: Intent）
- **TODO-017** 使用 `ExifInterface` 解析 JPEG/HEIC 的 EXIF 元数据

---

## 2. 扩展功能 — 待实现

### 2.1 照片编辑

- **TODO-101** 集成 uCrop 库实现裁剪功能：
  - 自由裁剪 / 1:1 / 4:3 / 16:9 / 原始比例
  - 结果回调后保存为新文件
- **TODO-102** 旋转功能：Matrix.postRotate(90°) 顺逆时针 + 水平/垂直翻转
- **TODO-103** 调色功能：
  - 创建 `AdjustmentSliderView` 控件
  - 亮度：ColorMatrix brightness 行调整
  - 对比度：缩放矩阵
  - 饱和度：`ColorMatrix.setSaturation()`
  - 色温：红蓝通道偏移
- **TODO-104** 内置滤镜（≥6种）：
  - 黑白（saturation=0）
  - 复古（暖色偏移 + 低对比度）
  - 鲜艳（高饱和度 + 高对比度）
  - 冷色调（蓝色偏移）
  - 暖色调（红色偏移）
  - 怀旧（褐色叠加）
- **TODO-105** 文字标注：
  - Canvas.drawText 叠加水印
  - 支持字体选择、颜色选择、大小拖拽
- **TODO-106** 编辑保存为新文件（`MediaStore.Images.Media.EXTERNAL_CONTENT_URI` 插入新记录）

### 2.2 智能分类

- **TODO-201** 地点分组：
  - 从 EXIF GPS 坐标反向地理编码为城市/地区
  - 使用 Android `Geocoder` API
  - 按城市分组展示
- **TODO-202** 重复照片检测：
  - 计算图片感知哈希（pHash / dHash）
  - 对比汉明距离 ≤ 5 判定为重复
  - UI 展示重复组，提供批量清理
- **TODO-203** 场景智能分类：
  - 集成 ML Kit Image Labeling（设备端模型）
  - 离线对每张图片生成标签
  - 按标签分组（人物/风景/食物/文档/动物等）

### 2.3 隐私相册

- **TODO-301** 创建加密存储模块：
  - 使用 Android Keystore 生成 AES-256-GCM 密钥
  - 将文件加密后存入 `context.filesDir/private_album/`
  - 从普通相册 MediaStore 中删除原文件引用
- **TODO-302** 生物认证入口：
  - BiometricPrompt + FallbackPIN 界面
  - 失败 3 次锁定 5 分钟
- **TODO-303** backup_rules.xml 排除 `private_album` 目录

### 2.4 回收站完善

- **TODO-401** `TrashFragment` 完整 UI：
  - 网格展示回收站内容
  - 顶栏「还原」和「清空」操作
  - 每项显示剩余天数
- **TODO-402** 启动时自动触发过期清理（WorkManager 或 App onCreate）

### 2.5 幻灯片播放

- **TODO-501** 幻灯片模式入口（从 ImageViewer 或相册工具栏进入）
- **TODO-502** 自动切换逻辑：
  - Handler.postDelayed 或 coroutines delay
  - 可配置间隔：3s / 5s / 10s
- **TODO-503** 过渡动画：淡入淡出 / 平移 / 翻转（ViewPager2 PageTransformer）
- **TODO-504** 随机/顺序切换模式

### 2.6 照片分享卡片

- **TODO-601** 生成分享卡片：
  - Bitmap Canvas 绘制：原图 + 拍摄信息文字 + 地点标签
  - 导出为 JPEG 到临时缓存目录
  - 通过 FileProvider 分享
- **TODO-602** 自定义水印：
  - Logo 图片叠加（可调位置/大小/透明度）
  - 文字水印（可调字体/颜色/位置）

### 2.7 个性化设置

- **TODO-701** 应用内语言切换：
  - 使用 `AppCompatDelegate.setApplicationLocales()`
  - 支持中文 / English
  - DataStore 持久化语言偏好

### 2.8 非功能性

- **TODO-NFR-01** 性能 profiling：验证 1000 张图片加载 ≤ 2s
- **TODO-NFR-02** GPU rendering profiling：确认 60fps
- **TODO-NFR-03** 隐私相册 AES-256 加密实现
- **TODO-NFR-04** 集成 Crash 上报（Firebase Crashlytics 或自建）
- **TODO-NFR-05** Release 模式开启 R8 混淆 + 资源压缩

---

## 3. 优先级建议

| 优先级 | 需求范围 | 建议理由 |
|--------|---------|---------|
| P0（高） | TODO-005~007, TODO-008~011, TODO-016~017 | 查看器和详情是相册核心体验 |
| P1（中） | TODO-001~004, TODO-012~013, TODO-101~106 | 提升日常使用完整性 |
| P2（低） | TODO-201~203, TODO-301~303, TODO-501~504 | 差异化功能，可后续版本迭代 |
| P3（预留） | TODO-601~602, TODO-701, TODO-NFR-* | 锦上添花与工程质量 |
