import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// In dev the React app runs on 5173 and proxies /api to the Spring Boot server, so cookies stay same-origin.
export default defineConfig({
  plugins: [react()],
  server: { host: true, port: 5173, proxy: { '/api': { target: process.env.API_URL || 'http://localhost:8080', changeOrigin: false } } },
  test: { environment: 'node' },
});
