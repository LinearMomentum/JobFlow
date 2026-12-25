# JobFlow Frontend

Vue 3 + TypeScript + Vite + Vue Router + Pinia + Element Plus + vue-i18n + Axios。

## 前置条件

- Node.js 20.19+（当前机器已安装 Node.js / npm）
- 后端运行在 `http://127.0.0.1:8080`

## 安装依赖

```powershell
cd E:\JobFlow\frontend
npm install
```

## 启动开发服务器

```powershell
npm run dev
```

默认地址：`http://localhost:5173`。

Vite 已将 `/api` 代理到 `http://127.0.0.1:8080`，开发时一般不需要额外配置 CORS。

## 构建与测试

```powershell
npm run build
npm run test
```

在 `frontend/` 下运行 `npm test -- projectScreens addressArea interviewLink` 可单独检查项目列表、地址缩写、概览和会议链接。页面测试使用模拟接口数据，无需启动后端。

## 目录说明

```text
src/
├─ api/             # Axios 实例、统一响应解包、按域请求模块
├─ components/
│  ├─ common/       # 通用页面组件
│  └─ domain/       # 领域组件（后续按模块补充）
├─ composables/     # 组合式函数（后续补充）
├─ i18n/            # vue-i18n 初始化
├─ layouts/         # 全局布局：左侧导航 + 顶栏
├─ locales/         # zh-CN / ja-JP 界面文案
├─ router/          # 页面路由
├─ stores/          # Pinia store
├─ styles/          # 全局 SCSS 与主题变量
├─ types/           # API 类型与前端模型
├─ utils/           # 工具函数
└─ views/           # 页面
```

## 已搭建内容

- 左侧固定导航：项目、模拟面试、题库、资格记录、设置。
- 顶栏页面标题与中文 / 日本語切换。
- 路由骨架覆盖 P-01～P-18 涉及的主要路径。
- Element Plus 全局注册，语言包随界面语言切换。
- Axios 统一实例：自动解包 `ApiResponse`，错误转换为 `ApiRequestError`。
- 页面占位组件，后续按模块逐步替换为真实页面。
- Vitest + Vue Test Utils 测试基线。

## 约定

- 界面文案只放在 `locales/`，业务内容不翻译。
- 界面语言保存在 `localStorage` 的 `jobflow.locale`。
- API 路径统一以 `/api/v1` 开头。
- 日期时间由后端返回 UTC ISO 8601，前端按本地时区展示。
- 组件与页面按模块目录组织，不直接在页面中拼接 API URL。
