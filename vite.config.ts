import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { copyFileSync, existsSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { defineConfig, type Plugin } from "vite";
import { VitePWA } from "vite-plugin-pwa";

const root = fileURLToPath(new URL(".", import.meta.url));
const pagesBase = "/shiftiron/";

function githubPagesFallback(): Plugin {
  return {
    name: "github-pages-404",
    apply: "build",
    writeBundle() {
      const index = path.resolve(root, "dist/index.html");
      const notFound = path.resolve(root, "dist/404.html");
      if (existsSync(index)) copyFileSync(index, notFound);
    },
  };
}

export default defineConfig({
  base: pagesBase,
  resolve: {
    alias: {
      "@": path.resolve(root, "src"),
    },
  },
  plugins: [
    react(),
    tailwindcss(),
    VitePWA({
      strategies: "injectManifest",
      srcDir: "src",
      filename: "sw.ts",
      registerType: "autoUpdate",
      injectRegister: false,
      manifest: false,
      includeAssets: ["favicon.svg", "icon-192.png", "icon-512.png", "manifest.json"],
      scope: pagesBase,
      injectManifest: {
        globPatterns: ["**/*.{js,css,html,svg,png,ico,woff2,webmanifest,json}"],
        maximumFileSizeToCacheInBytes: 4 * 1024 * 1024,
        manifestTransforms: [
          async (entries) => ({
            manifest: entries.map((entry) => ({
              ...entry,
              url: entry.url.startsWith(pagesBase)
                ? entry.url
                : `${pagesBase}${entry.url.replace(/^\//, "")}`,
            })),
          }),
        ],
      },
      devOptions: {
        enabled: false,
      },
    }),
    githubPagesFallback(),
  ],
  server: {
    host: "127.0.0.1",
    port: 5194,
    strictPort: true,
  },
  preview: {
    host: "127.0.0.1",
    port: 5194,
    strictPort: true,
  },
});
