import { defineConfig } from 'vitest/config'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath, URL } from 'node:url'
import { mkdirSync } from 'node:fs'

// Keep Vitest's temp cache on the project drive; the OS temp folder under a
// non-ASCII user profile intermittently rejects writes on Windows.
const tmpRoot = fileURLToPath(new URL('./node_modules/.vitest-tmp', import.meta.url))
mkdirSync(tmpRoot, { recursive: true })
process.env.TMP = tmpRoot
process.env.TEMP = tmpRoot
process.env.TMPDIR = tmpRoot

export default defineConfig({
  plugins: [vue()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  test: {
    environment: 'jsdom',
    pool: 'forks',
    fileParallelism: false,
    globals: true,
    include: ['tests/**/*.spec.ts']
  }
})
