# 共同記憶池（Shared Memory Pool）

> 本檔案為本工作區（`c:\Users\joseph\Documents\手機app`）所有 Antigravity 對話視窗共享的長期記憶。
> **任何新開啟的對話視窗在開始工作前應先讀取本檔案，並在完成重要變更後主動更新。**（嚴禁寫入 `BRIDGE_TOKEN`、API Key 等機密金鑰。）

---

## 1. 使用者偏好與長期規範

- **語言與格式**：一律使用**繁體中文**回覆，條理簡潔，檔案路徑附可點擊連結。
- **手機遠端協作規範**：
  - 透過 Antigravity Bridge（`server/main.py`）與手機端「Antigravity 遠端指揮」連線。
  - 若需要操作 Bridge（啟動、監聽 `wait_for_message.py`、傳送訊息／APK／分享連結、IP 解鎖），請務必先讀取 [BRIDGE_MANUAL.md](file:///c:/Users/joseph/Documents/%E6%89%8B%E6%A9%9Fapp/BRIDGE_MANUAL.md)。
  - 每當手機端 App（`SquadLog`、`SquadLogViewer`、`android-app` 等）編譯完成新版 Release APK，需升版 `versionCode` / `versionName`、複製命名為 `<Project>-v<Version>.apk` 並上傳至對應的 Bridge 聊天室。
- **安全規範**：Bridge 已啟用 `server/ip_ban.py`（來源 IP 24 小時內累積 3 次認證失敗即永久封鎖寫入 `bridge_data/ip_bans.json`，僅限本機 `127.0.0.1` 手動解鎖）。

---

## 2. 工作區專案清單與目前版本

| 專案名稱 | 目錄 | `applicationId` | 目前版本 | 用途摘要 |
| :--- | :--- | :--- | :--- | :--- |
| **Bridge 後端** | `server/` | — | — | FastAPI + WebSocket 橋接伺服器、聊天室、傳檔、公開分享連結、IP 封鎖防護 |
| **Antigravity 遠端指揮** | `android-app/` | `com.antigravity.bridge` | `v1.3.5` (`21`) | 手機端指揮與聊天室 App |
| **特攻隊日誌整理（編輯版）** | `SquadLog/` | `com.squadlog.app` | `v1.0.16` (`17`) | LINE 日誌解析、月曆檢視、AI 校正、鎖檔唯讀、匯出 `.xlsx`/`.txt`/`.json`（圖標為低飽和紅底蜜蜂） |
| **特攻隊日誌檢視（唯讀版）** | `SquadLogViewer/` | `com.squadlog.viewer` | `v1.0.1` (`2`) | 純唯讀月曆與設定兩頁，右上「導入檔案」僅收 `.json`（預設展延模式，連點版本 7 次開開發者模式切換覆蓋；圖標為白底蜜蜂） |
| **CruiseLink 內網通** | `CruiseLink/` | `com.cruiselink.app` | `v1.0.0` (`1`) | 內網連線輔助 App |
| **Diana Pocket** | `DianaPocket/` | `com.diana.pocket` | `v1.2.6` (`9`) | Android Companion App |
| **AutoVolume** | `c:\Users\joseph\Documents\AutoVolume` | `com.antigravity.autovolume` | `v1.0` (`1`) | Android Auto 與手機端音量控制 App（媒體、鈴聲、鬧鐘、通知、通話） |
| **ServerHub** | `c:\Users\joseph\Documents\ServerHub` | — | — | 本機與子機服務管理中樞（`app.py`、`hub_core.py`、`hub_ctl.py`） |
| **Diana-Bot - gemini** | `c:\Users\joseph\Documents\Diana-Bot - gemini` | — | `v1.0.2` | Diana Companion Android App（含 `DianaCompanion-v1.0.1.apk` / `v1.0.2.apk`） |
| **minecraft（遠端子機 `sss`）** | `c:\Users\josep\OneDrive\文件\anitgravity的倉庫\minecraft` | — | — | 遠端子機 `sss` 建立之 Minecraft 伺服器專案 |
| **Antigravity-MasterHub（遠端子機 `sss` 建立）** | `c:\Users\joseph\Documents\Antigravity-MasterHub` | — | — | 多子機管理主控端（Python + Tkinter，已連線至 `sss`） |
| **Antigravity-Peer（遠端子機 `sss`）** | `c:\Users\josep\OneDrive\文件\anitgravity的倉庫\Antigravity-Peer` | — | — | 遠端子機 `sss` 端之 Peer 服務套件（Port `8770`） |
| **CleanYourTV（小米 2S 客製版）** | `c:\Users\joseph\Documents\cleanyourtv` | `com.gathin.tvhome` | `v3.6` (`15`) | 小米盒子 S 二代去廣告／精簡與客製啟動器（GitHub 分支 `feat/xiaomi-2s-enhancements`、本地分支 `local/xiaomi-2s`） |
| **音樂標籤整理與歸檔** | `c:\Users\joseph\Music\01` | — | — | MP3/M4A 逐首標籤校正、封面／歌詞補齊、歸檔至 `output/`，含網頁編輯工具 `app.py` / `edit_tool.bat` |

---

## 3. 各主題／聊天室重要背景與決議紀錄

### 特攻隊文字處理（`room-a74af767`）
- **解析與時間推測規則**：
  - 除請假關鍵字外，訊息開頭須為數字編號（如 `1.`、`2.`）否則判定為一般對話；非請假且少於 10 字亦排除。
  - 未寫日期：`00:xx` 凌晨補報歸屬前日；早於 `17:00` 推算前日；`17:00` 後推算當日（皆標註時間推測日期）。
  - 同日未寫日期且開頭編號接續前則（如 `6.`、`7.`）判定為補充前則回報。
  - 每次匯入自動排除紀錄檔最新當日（例如最新為 11/19 則僅記錄至 11/18）。
- **UI 與資料流**：
  - 編輯版（`SquadLog`）：自動永久儲存於 `saved_logs.json`；支援重複匯入選擇覆蓋或接續、月曆左右滑切月、台灣國定假日排除（灰／亮藍）、全體未填降飽和標 `*`、未報日「請假?」按鈕、上滑合併同日重複回報、設定頁「鎖檔與解鎖管理」（已鎖定者隱藏於日誌整理頁、僅於月曆唯讀）。
  - 唯讀版（`SquadLogViewer`）：對外分享時可先打包 `.zip` 再產生公開下載連結，避免部分手機瀏覽器直接開 `.apk` 黑畫面。

### Unity 開發（`room-a330766b`）
- 使用者規劃將撰寫近 10 年的原創長篇小說改編為 **3D 視覺小說／偽 3D** 遊戲。
- 已推薦 Antigravity Marketplace 的官方 **Unity** 外掛，並提供「偽 3D（3D 場景＋2D 立繪／URP＋Cinemachine＋Ink/Yarn Spinner）」與「全 3D」架構比較，待使用者確認美術路線與序章原型。

### ROM 轉移（`room-96d4c30a`）
- 討論過跨品牌提取原廠套件難度（ROG 遊戲精靈綁定 ASUS Kernel/HAL 難度極高）。
- 針對華碩錄音機通話錄音：使用者實測確認其採用 `MediaProjection`（通知列投影圖標）＋懸浮視窗且與撥號器解耦，移植門檻較低但受限於目標手機系統是否封鎖 `VOICE_COMMUNICATION` 內錄音軌（已 Root 可用 BCR 或解除限制）。

### android auto（`room-9a939848`）
- 建立 `AutoVolume`（`com.antigravity.autovolume`），支援 Android Auto 車機端（`CarAppService`）與手機端調整媒體、鈴聲、鬧鐘、通知、通話五種音量。
- **UI 偏好決議**：手機端介面改為上方下拉選單選擇要調整的音量項目，下方配置大型「`－`」與「`＋`」按鈕，避免滑桿過小不易操作。

### 小米盒子 S 二代／CleanYourTV 客製化
- **裝置與備份**：型號 `MiTV-AFKR0`（`jaws`、Android 11 / 韌體 `772`）；完整系統備份位於 [cleanyourtv/backup](file:///c:/Users/joseph/Documents/cleanyourtv/backup)，停用還原紀錄位於 `C:\Users\joseph\.cleanyourtv\recovery-192.168.0.147-70832583.json`。
- **分支管理**：
  - GitHub Fork（`Ponkotsunekotw/cleanyourtv`）分支 `feat/xiaomi-2s-enhancements`（`a740b6d`）：不含預設桌布圖檔以避免版權爭議。
  - 本地分支 `local/xiaomi-2s`：保留藍天白雲預設桌布（`res/raw/default_wallpaper.jpg`），已編譯安裝至電視盒。
- **已套用規格與客製功能**：
  - 依 `examples/xiaomi-mi-box-s-2nd-gen/debloat.txt` 停用小米遙測、PatchWall 廣告列、`setupwraith` 與原廠桌面 `launcherx`，保留所有 Google 功能（Play 商店、語音助理、Chromecast）。
  - Dock 欄配置 `YouTube`、`Netflix`、`動畫瘋`；遙控器透過 `InputKeyService` 映射：`YouTube`→YouTube、`Netflix`→Netflix、`Prime Video`→動畫瘋、`Xiaomi TV+`（`192`／`scan:150`）→恢復預設桌布（`reset_wallpaper`）。
  - 客製功能：回主畫面清理背景第三方應用、頂部 Wi-Fi 旁「通知」按鈕（過濾 `FLAG_ONGOING_EVENT | FLAG_NO_CLEAR` 常駐通知）、點擊右上角「設定」直接展開選單、純 Java QR Code＋區網 HTTP 桌布上傳（含網頁端 16:9 裁切縮放編輯器）、光暈僅於 Dock 半透明區域內生效、頂部文字陰影與按鈕柔和立體陰影。
  - **已驗證限制**：小米盒子深度休眠後無法由無 Root App 透過 `AlarmManager` 喚醒並連動 HDMI-CEC 開機，故已移除測試之音樂鬧鐘功能。

### 音樂標籤整理與歸檔（`c:\Users\joseph\Music\01`）
- **整理規則**：
  - 逐首校正標籤與封面（不依賴批次盲改），去除多餘字樣，僅保留原曲正式名稱。
  - **Cover 曲**：使用 Cover 版 YouTube 封面；多人合唱以「上傳頻道主」為主要演出者／專輯演出者；專輯設為 `{artist} Cover集`；作曲者填原曲歌手／P 主；年份填原曲發行年份。
  - **原創曲**：優先採用高解析官方封面（iTunes JP / VocaDB `1000x1000`）；歌詞優先採用巴哈姆特中日對照歌詞並快取於 `data/song_notebook.json`。
- **目前進度**：
  - 已完成 `inbox/`（20 首）、`2026/`（441 首）與 `J-POP/` 全部曲目整理，累計歸檔 **2,002 首**至 `output/`（筆記本共 1,463 筆），並已將 `output/` 封裝為 `output.zip`（2,009 檔，14.76 GB，UTF-8 無壓縮封裝）。
  - 跳過曲目（72 首）已分類：52 首重複檔案移至 `skipped_duplicates/`，其餘 20 首（無法辨識或損毀檔案）保留於 `skipped/` 供手動處理。
  - 已建立一鍵啟動腳本 `edit_tool.bat`（啟動 `app.py` 網頁編輯工具），並修復 `tagger.py` 讀取損毀 MP3/M4A 時的例外崩潰問題。

---

## 4. 記憶更新日誌（最新在最上方）

- **2026-12-02**：補充記錄小米盒子 S 二代 `CleanYourTV` 去廣告、客製啟動器功能、分支區分（`feat/xiaomi-2s-enhancements` vs `local/xiaomi-2s`）與休眠喚醒限制。
- **2026-12-02**：新增「音樂標籤整理與歸檔（`c:\Users\joseph\Music\01`）」專案紀錄、標籤規範與整理進度（已歸檔 2,002 首、分類跳過檔案、`edit_tool.bat` 與 `output.zip`）。
- **2026-12-02**：補充登錄遠端子機 `sss` 建立之 `Antigravity-MasterHub` 與 `Antigravity-Peer`。
- **2026-12-02**：補充登錄遠端子機 `sss` 之 `minecraft` 專案至共同記憶池。
- **2026-12-02**：補充登錄 `ServerHub` 與 `Diana-Bot - gemini` 至共同記憶池專案清單。
- **2026-12-02**：新增 `AutoVolume`（`v1.0`，`room-9a939848`）專案紀錄與 UI 規格決議。
- **2026-12-02**：建立共同記憶池 `SHARED_MEMORY.md`、工作區自動規則 `.agents/rules/shared-memory.md` 與 Bridge 操作手冊 `BRIDGE_MANUAL.md`。
