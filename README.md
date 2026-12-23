# 耳迹 EarStats

<p align="center">
  <img src="docs/images/earstats-banner-16x9.png" alt="耳迹 EarStats" width="100%" />
</p>

<p align="center">
  <b>为 Android & HyperOS 打造的耳机佩戴 / 听歌双维度时长统计应用（支持独立运行与 LSPosed 嵌入系统设置）</b>
</p>

---

## 核心特性

- **佩戴时长 × 听歌时长双维度分离统计**
  - 自动识别蓝牙（TWS / 头戴 / 颈挂）与有线 / USB-C 耳机连接，独立记录 **佩戴/连接时长** 与 **实际听歌时长**（内置主流音乐 App 识别，并支持切换是否将所有媒体播放计入听歌）。
  - 根据媒体音量估算等效声压级 `dB(A)` 与 `<85 dB(A)` 听力安全占比。
- **歌名与歌手双通道识别 & 曲目排行**
  - 支持免 Root（`NotificationListenerService` + `MediaSessionManager`）与 LSPosed（系统层 `MediaSessionRecord` Hook）双通道捕获网易云音乐、QQ音乐、Apple Music、Spotify、汽水音乐、小米音乐、B站等正在播放的 **歌名、歌手与专辑**，自动过滤 5 秒以内切歌误触。
  - 今天页实时展示「正在聆听」与今日听歌记录；统计页展示「最常听歌曲 Top 5」与「最常听歌手」；设备详情页展示每副耳机最常听的曲目。
- **全自动听歌情绪小球 & 每日/每周情绪日历曲线**
  - 结合当日已听曲目、当前播放歌曲、音量与时段自动识别今日听歌情绪（雀跃 / 松弛 / 专注 / 深夜 / 护耳告急 / 待机放空），并自动绘制近 7 天折线与近 30 天情绪日历。
  - 完整移植开源 **Kianaria Emotion Ball** 的 96 点有机圆胖轮廓、48 点逐点形变 3D 球面大眼、3D 双层轨道彩带与撒花特效，并融入 **AndroidLiquidGlass** 材质与 2D 物理拖拽阻尼回弹、点击 360° 自旋及真机加速度计摇一摇互动。
- **四大设计风格主题 × 灵动动效系统（v2.4.0 全新升级）**
  - **四套完整设计风格**：保留原版 **经典（Classic）** 曜黑 / 暖白瓷光的同时，全新引入 **流光（Lumen）**、**夜航（Nocturne）** 与 **纸本（Paper）** 三大独立视觉体系，内置 OFL 可变字体（Outfit / Noto Serif SC / DM Mono）与 4 款定制悬浮底栏，可在「设置 → 外观与主题风格」中通过 2×2 动态迷你手机预览器实时切换。
  - **全屏无边 3D 星尘云 × 五层生命感点阵星环**：设备页支持点击中央或右上角 `⋮` 菜单在「点阵星环」与「星尘云」间自由切换；星尘云从状态栏正后方无边铺展至屏幕 76% 高度（340 颗微星光点、光学羽化柔光与指尖滑卡极光波纹）；276 点同心点阵星环升级五层 120fps 绘制期动效（六环谐波呼吸、4.2 秒无缝月光扫光、切卡弹性冲击波、静息微烁与数字滚动读数）。
  - **丝滑滚动数字与春芽生长动效**：今日页与趋势页加入滚动数字、24 小时平滑聆听曲线与周期切换交错弹簧柱状图生长动画。
- **今天 / 趋势 / 设备 / 设置 全景数据视图**
  - **今天**：实时连接状态与蓝牙电量、双维度对比、24 小时交互式叠加竖柱/曲线时间线（点按任意小时查看时段明细）、听息护耳提醒、声纹唱片海报导出、耳迹回声与夜间微光监测、当日记录列表与文本报告分享。
  - **趋势**：个人纪录（单日最长 / 单次最长 / 连续记录最长 / 单月最长 + 最常戴耳机）、`周 / 月 / 年 / 总计` 周期切换、可点按明细柱状图、耳机时长排行、音量趋势折线、年×月聆听日历热力图、24 小时极坐标时段分布与星期发光气泡时间轴，以及顶栏快捷液滴菜单。
  - **设备**：6 圈 276 点生命感同心点阵星环 / 全屏 3D 星尘云双视图 + 极光液态玻璃卡片轮播（手指滑动卡片实时连续色相过渡、支持点击扇区直达设备、顶栏 `v` 快速切耳机液滴菜单与 `⋮` 多级操作菜单、列表视图与双耳机横向对比）；内置 7 类官方透明底高清产品宣传图，单设备详情页支持 `周 / 月 / 年 / 总计` 周期探索、耳机护照与印章、双曲线上期对比面积图、24 小时极坐标表盘、音量安全参考估算、专属音乐偏好榜、8 色实时切换子菜单以及相册自定义耳机实拍图。
- **原生嵌入 HyperOS 系统设置（LSPosed 可选）**
  - 支持免重启实时挂入 HyperOS「蓝牙」或「声音与触感」或「设置主页」，并在入口副标题实时展示今日佩戴/听歌摘要。
  - 支持隐藏桌面图标，将应用无缝融入系统设置。
  - **免 Root 独立可用**：未激活 LSPosed 时，前台/后台监听服务照常独立工作。
- **液态玻璃光学与 FlClash 同款液滴形变菜单**
  - 全部内容卡片、极光轮播卡、可拖拽折射透镜分段条、芯片标签与迷你操作钮均借鉴 `bilalgursen/liquid-glass` 光学规范打造（边缘贴合折射、轻霜饱和、1px 顶部迎光描边、多极环境呼吸光与弹性按压反馈）。
  - 底部 4-Tab 悬浮胶囊导航、iOS 风格开关滑块、动画速度滑块、情绪球与圆形悬浮钮均基于 `AndroidLiquidGlass` 实现，支持按住拖拽、色散透镜折射与欠阻尼回弹。
  - 完整移植 **FlClash（`prism_ui`）** 的粘性液滴形变二级弹出菜单（`smoothMin` SDF 桥接 + 双弹簧展开/下沉回吸 + 自定义 AGSL 液滴折射着色器 + 多级级联子菜单平滑展合）。
  - 全路径「圆心直径圆形揭示 + 模糊过渡」二级页进出动画（从哪来回哪去），支持在设置中自定义动画速度。
  - 纯粹 OLED 曜黑 / 暖白瓷光 / 跟随系统自适应主题，内置首次安装 4 步交互式配置引导。
- **纯本地隐私**
  - 所有记录保存在本地 SQLite 数据库（WAL 模式），无任何云端上传。

---

## LSPosed 启用说明

1. 安装 APK 并在 **LSPosed 管理器** 中启用 **耳迹 EarStats**；
2. 勾选推荐作用域：
   - `com.android.settings`（系统设置 — 注入原生设置入口）
   - `android`（系统框架 — 可选静默音频事件采集）
   - `com.earstats.app`（模块自身 — 显示激活状态）
3. 强行停止一次「系统设置」后重新进入 **设置 → 蓝牙** 或 **声音与触感** 即可看到「耳机使用统计」入口（修改挂载位置或开关无需重启）。

> 免 Root 用户直接安装即可作为独立 App 使用，按首次引导授予蓝牙连接、通知与电池优化白名单权限即可。

---

## 本地编译

### Android App (`app/`)
环境要求：JDK 17+ / 21、Android SDK（Platform 37.2 / Build-Tools 37.0.0）。

```bash
./gradlew assembleDebug
# 输出位于 app/build/outputs/apk/debug/app-debug.apk
```

### 宣传视频与海报工程 (`promo-video/`)
本项目同时开源了基于 Remotion v4 编写的 22 秒全功能宣传视频与双尺寸海报源码：

```bash
cd promo-video
npm install
node scripts/generate-audio.mjs
npm run build
```

---

## 致谢

- 液态玻璃渲染库与交互设计参考：[Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)
- 液态玻璃卡片光学与交互参数参考：[bilalgursen/liquid-glass](https://github.com/bilalgursen/liquid-glass)
- 液滴粘连形变二级弹出菜单算法参考：[concord-net/FlClash](https://github.com/concord-net/FlClash) / [chen08209/prism_ui](https://github.com/chen08209/prism_ui)
- HyperOS 系统设置入口原生卡片合并思路参考：[An8andex/LocalAiNotif-For-HyperOS](https://github.com/An8andex/LocalAiNotif-For-HyperOS)
- 交互式情绪小球几何轮廓与 3D 球面表情引擎移植自：[Kianaria Emotion Ball](https://www.kianaria.cn/emotion-ball/)
- 统计维度与产品灵感参考：iOS 端 PodsStats / PodHours

## License

[MIT License](LICENSE)
