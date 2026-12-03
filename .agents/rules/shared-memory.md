---
description: Automatically read and maintain the workspace Shared Memory Pool across all chat sessions.
---

# 跨對話共同記憶池規則

1. **會話開始必讀**：每當在此工作區開啟新的對話或接手任務時，先讀取根目錄的 `SHARED_MEMORY.md` 以取得各專案版本、使用者偏好、近期進度與技術決議；若任務涉及手機端 Bridge（收發訊息、監聽、上傳 APK／檔案），同時讀取 `BRIDGE_MANUAL.md`。
2. **重要變更必寫回**：當完成以下任一事項時，請主動更新 `SHARED_MEMORY.md` 對應章節與「記憶更新日誌」：
   - 新增專案或升級既有專案版本號（`versionName` / `versionCode`）
   - 使用者確立新的產品設計規格、偏好或長期約定
   - 產生重要的技術決策、架構變更或新聊天室背景脈絡
3. **安全限制**：嚴禁將 `BRIDGE_TOKEN`、API Key、密碼或憑證內容寫入 `SHARED_MEMORY.md`。
