# Antigravity Workspace Bridge 操作手冊

本手冊供任何新的 Antigravity 對話視窗／Agent 快速接手操作 **Antigravity Workspace Bridge**（手機端指揮 App 與本機工作區之間的雙向橋接伺服器）。

---

## 1. 核心檔案與環境位置

- **工作區根目錄**：`c:\Users\joseph\Documents\手機app`
- **伺服器程式目錄**：`c:\Users\joseph\Documents\手機app\server`
- **Python 虛擬環境**：`c:\Users\joseph\Documents\手機app\server\.venv\Scripts\python.exe`
- **伺服器主程式**：`c:\Users\joseph\Documents\手機app\server\main.py`（預設監聽 `0.0.0.0:8765`）
- **訊息監聽器**：`c:\Users\joseph\Documents\手機app\server\wait_for_message.py`
- **CLI 工具**：`c:\Users\joseph\Documents\手機app\server\bridge_cli.py`
- **環境設定檔**：`c:\Users\joseph\Documents\手機app\server\.env`（內含 `BRIDGE_TOKEN`）
- **資料儲存目錄**：`c:\Users\joseph\Documents\手機app\server\bridge_data`
  - `rooms.json`：聊天室清單
  - `rooms/<room_id>.jsonl`：各聊天室訊息紀錄
  - `uploads/<room_id>/`：上傳附件與 APK
  - `ip_bans.json`：IP 認證失敗紀錄與永久封鎖名單
  - `share_links.json`：公開免登入下載連結對照表

> **重要**：所有 HTTP 呼叫需帶上認證標頭：
> `Authorization: Bearer <BRIDGE_TOKEN>` 或 `X-Auth-Token: <BRIDGE_TOKEN>`（`BRIDGE_TOKEN` 請從 `server\.env` 讀取，勿外洩）。

---

## 2. 啟動與檢查服務狀態

### 2.1 檢查 Bridge 伺服器是否在線
```powershell
& "c:\Users\joseph\Documents\手機app\server\.venv\Scripts\python.exe" -c "import httpx; r=httpx.get('http://127.0.0.1:8765/api/health', timeout=3); print(r.status_code, r.text)"
```
預期輸出：`200 {"status":"ok","service":"antigravity-bridge"}`

### 2.2 啟動 Bridge 伺服器（若未啟動）
以背景 Daemon 模式執行：
```powershell
Set-Location "c:\Users\joseph\Documents\手機app\server"; .\.venv\Scripts\python.exe main.py
```

### 2.3 啟動／重啟手機訊息監聽（`wait_for_message.py`）
`wait_for_message.py` 會持續監看 `bridge_data/rooms/*.jsonl` 是否有新的 `sender == "user"` 訊息；一旦偵測到新訊息會將 JSON 陣列輸出並結束（觸發 Agent 喚醒）。
**每次收到訊息並結束後，必須立刻重新在背景啟動 `wait_for_message.py`（`WaitMsBeforeAsync: 500`）**：
```powershell
Set-Location "c:\Users\joseph\Documents\手機app\server"; .\.venv\Scripts\python.exe wait_for_message.py
```

---

## 3. 聊天室收發訊息與檔案上傳

### 3.1 列出所有聊天室
- `GET http://127.0.0.1:8765/api/rooms`

### 3.2 讀取聊天室歷史訊息
- `GET http://127.0.0.1:8765/api/rooms/{room_id}/messages?limit=100`

### 3.3 回覆純文字訊息至手機聊天室
- `POST http://127.0.0.1:8765/api/rooms/{room_id}/messages`
- JSON Body：
  ```json
  {
    "sender": "assistant",
    "content": "要顯示在手機聊天室的回覆內容"
  }
  ```

Python 範例（建議用 PowerShell Here-String 避免引號跳脫問題）：
```powershell
@'
import os, httpx
from dotenv import load_dotenv
load_dotenv(r"c:\Users\joseph\Documents\手機app\server\.env")
h = {"Authorization": f"Bearer {os.getenv('BRIDGE_TOKEN')}"}
r = httpx.post(
    "http://127.0.0.1:8765/api/rooms/<room_id>/messages",
    headers=h,
    json={"sender": "assistant", "content": "已收到並完成處理"},
    timeout=15,
)
print(r.status_code, r.text)
'@ | & "c:\Users\joseph\Documents\手機app\server\.venv\Scripts\python.exe" -
```

### 3.4 上傳 APK / ZIP / 檔案到手機聊天室
- `POST http://127.0.0.1:8765/api/rooms/{room_id}/agent-attachment`（Multipart Form）
  - 表單欄位 `content`：說明文字
  - 檔案欄位 `file`：`(檔名, 二進位串流, MIME 類型)`
    - APK MIME：`application/vnd.android.package-archive`
    - ZIP MIME：`application/zip`

或直接使用內建 CLI：
```powershell
Set-Location "c:\Users\joseph\Documents\手機app\server"
.\.venv\Scripts\python.exe bridge_cli.py send-file --room-id <room_id> --file "C:\path\to\app.apk" --note "版本說明"
```

---

## 4. 公開分享下載連結（給外部瀏覽器／無 App 者下載）

若需要提供「不須 Token、直接用瀏覽器下載」的連結：
1. 先查詢目前 Cloudflare Tunnel 公網網址（若有啟用）：
   - `POST http://127.0.0.1:8765/api/fcm/ack-url`（Body `{}`）→ 回傳 `server_url`
2. 呼叫建立分享連結端點（需認證）：
   - `POST http://127.0.0.1:8765/api/public/share`
   - Body：`{"path": "uploads/<room_id>/<saved_filename>", "filename": "下載顯示檔名.zip"}`
   - 回傳：`{"token": "<share_token>", "url_path": "/api/public/share/<share_token>"}`
3. 組合公開連結：`<server_url>/api/public/share/<share_token>`。
   - **注意**：部分手機瀏覽器直接點擊 `.apk` 連結會顯示黑畫面，對外分享時建議先打包成 `.zip` 再建立分享連結。

---

## 5. 任務與進度回報 CLI（`bridge_cli.py`）

- 查看待處理任務：
  `.\.venv\Scripts\python.exe bridge_cli.py pending`
- 回報進度：
  `.\.venv\Scripts\python.exe bridge_cli.py report --task-id <id> --progress 50 --message "編譯中"`
- 標記任務完成：
  `.\.venv\Scripts\python.exe bridge_cli.py complete --task-id <id> --message "已完成"`

---

## 6. 安全性與 IP 封鎖管理（`ip_ban.py`）

- **自動防禦規則**：來自外部 IP（透過 `CF-Connecting-IP`／`X-Forwarded-For` 識別）若在 24 小時內累積 **3 次** Token 驗證失敗（含 HTTP 與 WebSocket `/ws`），會永久寫入 `bridge_data/ip_bans.json` 並對所有端點回傳 `403`。本機 `127.0.0.1` 直連不會被封鎖。
- **本機手動查詢與解鎖（僅限 `127.0.0.1` 直連，遠端呼叫一律 `403`）**：
  - 查詢封鎖名單：`GET http://127.0.0.1:8765/api/admin/bans`
  - 解鎖特定 IP：`POST http://127.0.0.1:8765/api/admin/bans/unlock`（Body `{"ip": "x.x.x.x"}`）
  - 全部解鎖：`POST http://127.0.0.1:8765/api/admin/bans/unlock`（Body `{"all": true}`）

---

## 7. 標準執行 SOP（給其他聊天室 Agent 的檢查清單）

1. 先確認 `http://127.0.0.1:8765/api/health` 回傳 `200`，否則啟動 `server/main.py`。
2. 在背景啟動 `server/wait_for_message.py` 監聽手機訊息。
3. 收到 `wait_for_message.py` 回報的新訊息後，**第一時間重啟 `wait_for_message.py`**，再處理請求。
4. 處理完畢後，務必透過 `POST /api/rooms/{room_id}/messages` 或 `agent-attachment` 將結果與說明回傳給發起該訊息的 `room_id`。
