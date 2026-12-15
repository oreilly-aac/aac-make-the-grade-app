import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// The built SPA is served by nginx (see nginx.conf), which also forwards
// the same-origin /svc/... calls to the backend services.
export default defineConfig({
  plugins: [react()],
  build: {
    outDir: 'dist',
    emptyOutDir: true,
  },
});
