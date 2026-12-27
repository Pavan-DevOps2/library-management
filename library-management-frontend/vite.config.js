import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const backendTarget = process.env.VITE_LIBRARY_BACKEND_URL || 'http://localhost:8081';

const apiProxy = {
  target: backendTarget,
  changeOrigin: true,
  configure: proxy => {
    proxy.on('proxyReq', proxyReq => {
      proxyReq.removeHeader('origin');
    });
  }
};

export default defineConfig({
  plugins: [react()],
  server: {
    host: true,
    port: 5174,
    allowedHosts: true,
    proxy: {
      '/api': apiProxy
    }
  },
  preview: {
    host: true,
    port: 5174,
    allowedHosts: true,
    proxy: {
      '/api': apiProxy
    }
  }
});
