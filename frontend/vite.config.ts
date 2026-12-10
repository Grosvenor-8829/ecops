import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  server: {
    // 绑定 0.0.0.0，便于用手机/局域网访问，验证 Portal 的 H5 响应式效果
    host: true,
    port: 5173,
    proxy: {
      // 开发环境将 /api 转发到后端，避免跨域问题
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
