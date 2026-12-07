# Album — Android 本地相册应用

面向 Android 平台的本地媒体管理应用，提供照片/视频浏览、相册管理、编辑等功能。

## 环境要求

| 工具 | 版本 |
|------|------|
| Android Studio | Meerkat 2025.1 或更高 |
| AGP | 9.0.1 |
| Gradle | 9.1 |
| Kotlin | 2.2.0（AGP 内置） |
| KSP | 2.3.9 |
| Hilt | 2.61 |
| Room | 2.8.5 |
| compileSdk | 36 |
| minSdk | 24（Android 7.0） |
| targetSdk | 36 |

## 项目文档

| 文档 | 路径 | 说明 |
|------|------|------|
| 需求文档 | [docs/requirements.md](docs/requirements.md) | 基本功能与扩展功能需求清单 |
| 架构文档 | [docs/architecture.md](docs/architecture.md) | MVVM + Clean Architecture 设计 |
| 测试文档 | [docs/testing.md](docs/testing.md) | 单元/集成/UI 测试用例 |

## 包结构

```
com.hongshengli.album
├── di/          依赖注入（Hilt）
├── domain/      领域层（Use Cases + 实体 + 仓库接口）
├── data/        数据层（MediaStore + Room + DataStore）
├── ui/          表现层（Fragment + ViewModel）
└── utils/       工具类
```

## 构建

Windows 下先设置 JDK 17+（本项目已验证路径）：

```powershell
$env:JAVA_HOME="D:\Tools\Android Studio-2025\IDE\jbr"
```

```bash
./gradlew assembleDebug
./gradlew test          # 单元测试
./gradlew connectedAndroidTest  # 仪器化测试
```
