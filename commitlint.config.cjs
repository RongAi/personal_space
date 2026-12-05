/**
 * 约定式提交（Conventional Commits）校验配置。
 * 效力：与 docs/git/conventional-commits.md 一致；CI 与本地 husky 钩子共用本配置。
 * 格式：<type>(<scope>): <subject>   例：feat(web): 新增租户切换器视图
 */
module.exports = {
  extends: ['@commitlint/config-conventional'],
  rules: {
    'type-enum': [
      2,
      'always',
      [
        'feat',     // 新功能
        'fix',      // 缺陷修复
        'docs',     // 文档变更
        'style',    // 代码格式（不影响功能）
        'refactor', // 重构（非新功能、非修复）
        'perf',     // 性能优化
        'test',     // 测试相关
        'build',    // 构建系统 / 依赖变更
        'ci',       // CI 配置
        'chore',    // 杂项（不修改 src 或 test）
        'revert',   // 回滚
        'release'   // 发布
      ]
    ],
    'scope-enum': [
      2,
      'always',
      [
        'sso',         // 统一认证中心
        'web',         // 前端页面工程
        'server',      // 后端核心（父工程 / 公共）
        'gateway',     // API 网关模块
        'core',        // 后端业务核心模块
        'common',      // 公共库
        'miniprogram', // 小程序预留
        'contracts',   // OpenAPI / 接口契约
        'sql',         // 数据库脚本
        'deploy',      // 部署 / DevOps
        'docs',        // 文档
        'deps',        // 依赖升级
        'root'         // 根工程配置
      ]
    ],
    'subject-case': [0],          // 不强制 subject 大小写（支持中文）
    'subject-full-stop': [0],     // 允许中文句号
    'header-max-length': [2, 'always', 120],
    'body-leading-blank': [1, 'always'],
    'footer-leading-blank': [1, 'always']
  }
};
