import { defineConfig } from 'vite';
export default defineConfig({
  server: { host: '0.0.0.0', allowedHosts: true, watch: { ignored: ['**/android/**', '**/.gradle/**', '**/node_modules/**', '**/dist/**'] } },
  preview: { host: '0.0.0.0', allowedHosts: true }
});
