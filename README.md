# SnowRunner BT-Wheel (Android Pure Gamepad HID Controller)

一款專為《SnowRunner》（雪地奔馳）打造的原生 Android 虛擬方向盤與 Xbox 風格無線遊戲手把 App。
透過 Android 原生 **Bluetooth HID Device Profile**，將手機模擬為 **標準純遊戲手把（Pure Gamepad HID Device，Subclass `0x08`）**，**Windows 端免安裝任何驅動程式或接收端軟體**，藍牙配對後即可透過體感方向盤、線性油門／煞車滑條、右搖桿觸控區與 Xbox 配置按鍵完整操控車輛。

## 專案狀態
- ✅ **純手把 HID 架構（Pure Gamepad）**：移除早期鍵盤／滑鼠複合集合，改為單一 `Report ID 0x01`（7 Bytes）標準遊戲控制器，包含 5 組類比軸（`X`, `Rx`, `Ry`, `Z`, `Rz`）、12 個獨立按鍵與 8 向 Hat Switch 十字鍵。
- ✅ **背景工作階段與自動重連**：HID 工作階段由前景服務（`HidSessionService`）持有，切換或關閉 App 連線不中斷；重新開啟時會自動嘗試連回上次配對的主機。
- ✅ **體感轉向參數調校**：預設死區 `±1.5°`、最大滿舵角度 `28°`、線性輸出曲線（`CURVE_EXPONENT = 1.0`），兼顧小角度微調與越野快速反打手感。
- 💡 **《SnowRunner》相容性提示**：《SnowRunner》PC 版預設讀取 XInput 手把。藍牙配對完成後，建議在 **Steam → 設定 → 控制器** 開啟 **「啟用一般遊戲手把的 Steam 輸入」**，即可直接套用遊戲內建的 Xbox 控制器配置（`LB` 組合鍵、`RB + 右搖桿` H 型排檔、`RT/LT` 線性油門煞車）。

---

## 介面設計與人体工學配置（Samsung Galaxy S24 橫向版面）

### 五區橫向駕駛艙佈局
1. **最左側（`74dp`）— 煞車 / LT 垂直滑動條**：0% ~ 100% 線性輸出（對應 `Z` 軸），放開自動歸零，觸發時自動解除油門定速鎖定。
2. **中控左區 — 肩鍵與十字方向鍵**：
   - 上排配置 **`LB 離合器`**（功能組合鍵）與 **`LSB`**（左搖桿下壓 `L3`）。
   - 下方配置 **十字方向鍵（`▲` / `▼` / `◄` / `►`）**，輸出標準 Hat Switch 訊號供選單導航與絞盤錨點切換。
3. **中控中央（`240dp × 280dp`）— 虛擬右類比搖桿觸控區（`RS / R3`）**：
   - 單指拖曳控制右搖桿 `Rx / Ry` 軸（放開自動回中），用於平滑轉動視角，或搭配按住 `RB 離合器` 進行 H 型排檔推拉。
   - **雙擊觸控區** 觸發 `R3` 點擊，切換第一人稱駕駛艙／第三人稱車外視角。
4. **中控右區 — 肩鍵與 Xbox 菱形四鍵**：
   - 上排配置 **`RSB`**（右搖桿下壓 `R3`）與 **`RB 手煞車`**（排檔離合器／手煞車）。
   - 下方配置標準 Xbox 菱形四鍵 **`Y`（上）、`X`（左）、`B`（右）、`A`（下）**。
5. **最右側（`74dp`）— 油門 / RT 垂直滑動條**：0% ~ 100% 線性輸出（對應 `Rz` 軸），支援「放開自動歸零」與頂部 **`定速`（Cruise Hold）** 鎖定雙模式，並內建每 `10%` 刻度震動回饋。

---

## Pure Gamepad HID Report 設計規格

本專案註冊單一 Gamepad Application Collection（`Usage Page: Generic Desktop`, `Usage: Game Pad`），以 60 Hz 頻率發送 `7 Bytes` 封包：

| Byte 位置 | HID Usage / 欄位 | 數值範圍 | 對應控制器功能 |
| :--- | :--- | :--- | :--- |
| **Report ID** | `0x01` | 固定 `0x01` | Gamepad 報告識別碼（不含在 7-Byte Payload 內） |
| **Byte 0** | `X`（Left Stick X） | `-127` ~ `127` | 體感方向盤左右轉向 |
| **Byte 1** | `Rx`（Right Stick X） | `-127` ~ `127` | 右搖桿水平軸（轉視角／H 型排檔左右） |
| **Byte 2** | `Ry`（Right Stick Y） | `-127` ~ `127` | 右搖桿垂直軸（俯仰視角／H 型排檔上下） |
| **Byte 3** | `Z`（Left Trigger / LT） | `-127` ~ `127` | 煞車滑條（`-127` = 0%, `127` = 100%） |
| **Byte 4** | `Rz`（Right Trigger / RT） | `-127` ~ `127` | 油門滑條（`-127` = 0%, `127` = 100%） |
| **Byte 5** | `Button 1 ~ 8`（8 bits） | Bitmask `0x00` ~ `0xFF` | `Bit 0`: A, `Bit 1`: B, `Bit 2`: X, `Bit 3`: Y, `Bit 4`: LB, `Bit 5`: RB, `Bit 6`: Back/View, `Bit 7`: Start/Menu |
| **Byte 6 (低 4 位)** | `Button 9 ~ 12`（4 bits） | `0x00` ~ `0x0F` | `Bit 0`: L3 (`LSB`), `Bit 1`: R3 (`RSB`), `Bit 2~3`: 保留擴充 |
| **Byte 6 (高 4 位)** | `Hat Switch`（4 bits） | `0` ~ `8` | `0`: 上, `2`: 右, `4`: 下, `6`: 左, `8`: 回中（Null State） |

---

## 完整按鍵與手勢映射表

### 1. 頂部系統與狀態列

| 控制項 | HID 輸出訊號 | 說明與《SnowRunner》對應功能 |
| :--- | :--- | :--- |
| **藍牙狀態膠囊** | 系統藍牙廣播 | 顯示連線狀態；未連線時點擊開啟 Discoverable 配對 |
| **轉向角度儀表** | — | 即時顯示左右傾斜角度與死區範圍（`±1.5°`） |
| **`校準`** | 本地感測器歸零 | 將目前手機握持角度設為 `0°` 中心 |
| **`定速`** | 本地油門狀態鎖定 | 開啟後放開油門滑條維持當前百分比；踩煞車自動解除 |
| **`地圖`** | `Button 7` (`GP_BTN_BACK`) | 對應 Xbox **View 鍵**（開啟／關閉區域地圖） |
| **`選單`** | `Button 8` (`GP_BTN_START`) | 對應 Xbox **Menu 鍵**（開啟主選單／暫停） |

### 2. 中控操作區

| 螢幕控制項 | HID 輸出訊號 | 對應《SnowRunner》Xbox 預設操作 |
| :--- | :--- | :--- |
| **`LB 離合器`** | `Button 5` (`GP_BTN_LB`) | 功能組合鍵（按住搭配 `A` 大燈、`Y` 引擎、`X` AWD、`B` 差速鎖） |
| **`LSB`** | `Button 9` (`GP_BTN_L3`) | 左搖桿下壓（喇叭／特殊功能） |
| **`▲` / `▼` / `◄` / `►`** | `Hat Switch` (`0` / `4` / `6` / `2`) | 十字方向鍵（切換絞盤錨點、車庫零件、地圖游標） |
| **右搖桿觸控區拖曳** | `Rx / Ry` (`-127` ~ `127`) | 旋轉車外視角；按住 `RB` 時拖曳切換 H 型排檔（`L / A / R / H`） |
| **右搖桿觸控區雙擊** | `Button 10` (`GP_BTN_R3` 點擊) | 切換第一人稱駕駛艙／第三人稱車外視角 |
| **`RSB`** | `Button 10` (`GP_BTN_R3`) | 右搖桿下壓（切換視角／重置鏡頭） |
| **`RB 手煞車`** | `Button 6` (`GP_BTN_RB`) | 按住搭配右搖桿換檔；單按可映射為手煞車 |
| **`Y` / `X` / `B` / `A`** | `Button 4` / `3` / `2` / `1` | Xbox 標準動作鍵（`Y` 快速絞盤、`B` 手煞車／取消、`A` 確認） |

---

## 專案目錄結構

```text
SteeringWheelOnAndroid/
├── app/src/main/
│   ├── AndroidManifest.xml              # 宣告藍牙權限、前景服務與橫向鎖定
│   ├── res/
│   │   ├── mipmap-anydpi-v26/           # 自適應方向盤啟動器圖示設定
│   │   └── drawable/ic_stat_hid.xml     # 前景服務通知列圖示
│   └── java/com/example/steeringwheelonandroid/
│       ├── MainActivity.kt              # 主程式入口、權限請求、防休眠與沉浸模式設定
│       ├── bluetooth/
│       │   ├── HidDescriptor.kt         # 7-Byte Pure Gamepad Report Descriptor 與封包建構器
│       │   ├── BluetoothHidManager.kt   # 管理 BluetoothHidDevice 註冊、自動重連與 60Hz 發送迴圈
│       │   ├── HidSessionService.kt     # 維持藍牙 HID 連線生命週期的前景服務
│       │   └── HidDeviceProfileService.kt
│       ├── sensor/
│       │   └── SteeringSensorManager.kt # 讀取 GAME_ROTATION_VECTOR、中心校準與低通濾波
│       └── ui/
│           ├── theme/                   # 深色越野儀表板配色主題
│           ├── components/
│           │   ├── VerticalPedalSlider.kt # 0%~100% 垂直油門/煞車滑動條（含 10% 震動）
│           │   ├── DPadControl.kt         # 十字方向鍵（Hat Switch）模組
│           │   ├── CameraTouchpad.kt      # 虛擬右類比搖桿觸控板（支援雙擊 R3）
│           │   └── HidKeyButton.kt        # 多點觸控安全的瞬時按鍵元件
│           └── CockpitScreen.kt           # 專為 S24 比例優化的五區橫向駕駛艙主介面
├── app/src/test/
│   └── java/com/example/steeringwheelonandroid/bluetooth/
│       └── HidDescriptorTest.kt         # Pure Gamepad 封包格式與描述符單元測試
└── README.md
```

---

## 快速開始與配對設定

### 1. 建置與單元測試
```bash
# 執行單元測試驗證 HID 描述表與封包編碼
.\gradlew.bat testDebugUnitTest

# 編譯 Debug APK
.\gradlew.bat assembleDebug
```

### 2. Windows 藍牙配對與 Steam 設定
> **重要提示**：若電腦先前曾配對過舊版三合一 HID 描述表，請先到 Windows **「設定 → 藍牙與裝置」** 中**移除 `SnowRunner BT-Wheel` 舊裝置紀錄**，重新配對才會讀取新的純手把描述表。

1. 在手機 App 點擊頂部**「藍牙狀態膠囊」**啟動廣播（Discoverable）。
2. 在 Windows 開啟 **「設定 → 藍牙與裝置 → 新增裝置 → 藍牙」**，選擇 **`SnowRunner BT-Wheel`** 完成配對。
3. 開啟 **Steam → 設定 → 控制器**，勾選 **「啟用一般遊戲手把的 Steam 輸入」**，確認控制器測試頁面中左搖桿（體感）、右搖桿（觸控板）、`LT/RT`（煞車／油門）與按鍵皆正常響應後即可啟動《SnowRunner》。
