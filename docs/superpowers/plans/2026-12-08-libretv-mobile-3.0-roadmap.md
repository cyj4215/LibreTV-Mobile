# LibreTV Mobile 3.0 Implementation Roadmap

- 日期：2026-12-08
- 设计规格：`docs/superpowers/specs/2026-12-08-libretv-mobile-3.0-design.md`

3.0 拆成三份可独立交付的计划，按以下顺序执行：

1. `docs/superpowers/plans/2026-12-08-libretv-mobile-3.0a-player-recovery.md`
   - 播放器手势
   - 通知栏系统手势让位
   - 三区双击
   - 播放失败恢复
   - 换源保留上下文
   - 401 重新登录回跳
   - 真机验收

2. `docs/superpowers/plans/2026-12-08-libretv-mobile-3.0b-source-watchlist.md`
   - 搜索失败源明细
   - 片源健康、测试、编辑、删除
   - 失败源重试
   - 最近搜索
   - 本地片单
   - 继续观看和历史进度
   - 直播 EPG 懒加载

3. `docs/superpowers/plans/2026-12-08-libretv-mobile-3.0c-diagnostics-transfer.md`
   - 真实服务端版本
   - 脱敏诊断报告
   - 本地数据导出/导入
   - GitHub Release 更新检查
   - 设置页集成
   - 发布验收

## 依赖关系

- 3.0A 是 P0，先完成并真机验证。
- 3.0B 和 3.0C 都会修改 `AppContainer`、`AppNavHost`、`SettingsViewModel` 等共享入口，建议顺序执行，避免并行冲突。
- 每个计划都要求任务级 TDD、测试通过和独立提交。

## 执行建议

优先使用 subagent-driven：每个任务独立实现并由新 reviewer 检查，尤其适合播放器手势、错误恢复和数据迁移这类容易引入回归的改动。若使用 native，则按计划顺序逐任务执行，每完成一个阶段做一次整体 review。
