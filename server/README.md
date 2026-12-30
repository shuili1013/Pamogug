# 回報與審核

App 和網頁送出的回報都到這裡，管理者在 `/admin/` 審核。Cloudflare Worker 加 D1，沒有其他服務。

- `src/check.ts`：回報可以有哪些內容。`src/index.ts`：網址。`src/access.ts`：檢查 Cloudflare Access 的登入。
- `public/`：回報表單。`public/admin/`：審核頁，沒登入時 Worker 不會給。
- 資料庫不存 IP、裝置或姓名。改速限這類回報不收位置。

## 在自己的電腦試

```sh
npm ci
npm run seed
echo LOCAL_ADMIN=yes > .dev.vars
npx wrangler d1 migrations apply DB --local
npx wrangler d1 execute DB --local --file points.sql
npm run dev
```

表單在 http://localhost:8787/ ，審核在 http://localhost:8787/admin/ 。測試：`npm test`。

App 用 `./gradlew :app:assembleDebug -Preports=http://localhost:8787/` 建置，再執行 `adb reverse tcp:8787 tcp:8787`。沒有給 `reports` 時，App 不會出現回報按鈕。

## 上線

1. `npx wrangler login`、`npx wrangler d1 create pamogug-reports`，把得到的 `database_id` 填進 `wrangler.jsonc`。
2. 上面兩個 `d1` 指令把 `--local` 換成 `--remote` 各跑一次。執法點更新後，`seed` 和 `execute` 要再跑一次。
3. 在 Cloudflare Zero Trust 為 `/admin` 建一個 Access 應用程式，只允許管理者，把團隊名稱和 AUD 填進 `ACCESS_TEAM`、`ACCESS_AUD`。沒填的話，任何人都進不了審核頁。
4. `npm run deploy`。
