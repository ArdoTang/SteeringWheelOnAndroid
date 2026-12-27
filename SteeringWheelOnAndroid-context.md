# Project: SteeringWheelOnAndroid

## Project Structure
```text
SteeringWheelOnAndroid/
├── app/
│   ├── src/
│   │   └── main/
│   │       ├── java/
│   │       │   └── com/
│   │       │       └── example/
│   │       │           └── steeringwheelonandroid/
│   │       │               ├── ui/
│   │       │               │   └── theme/
│   │       │               │       ├── Color.kt
│   │       │               │       ├── Theme.kt
│   │       │               │       └── Type.kt
│   │       │               └── MainActivity.kt
│   │       ├── keepRules/
│   │       │   └── rules.keep
│   │       ├── res/
│   │       │   └── values/
│   │       │       ├── colors.xml
│   │       │       ├── strings.xml
│   │       │       └── themes.xml
│   │       └── AndroidManifest.xml
│   ├── .gitignore
│   └── build.gradle.kts
├── gradle/
│   ├── wrapper/
│   │   └── gradle-wrapper.properties
│   ├── gradle-daemon-jvm.properties
│   └── libs.versions.toml
├── .gitignore
├── build.gradle.kts
├── gradle.properties
├── README.md
└── settings.gradle.kts
```

## File Contents

### `.gitignore`
```text
*.iml
.gradle
/local.properties
/.idea/caches
/.idea/libraries
/.idea/modules.xml
/.idea/workspace.xml
/.idea/navEditor.xml
/.idea/assetWizardSettings.xml
.DS_Store
/build
/captures
.externalNativeBuild
.cxx
local.properties

```

### `README.md`
````markdown
# SnowRunner BT-Wheel (Android Bluetooth HID Steering Controller)

一款專為《SnowRunner》（雪地奔馳）打造的原生 Android 虛擬方向盤與越野全功能中控台 App。
透過 Android 原生 **Bluetooth HID Device Profile**，將手機直接模擬為 **「標準遊戲手把 ＋ 鍵盤 ＋ 滑鼠」三合一複合裝置**，**Windows 端免安裝任何驅動程式或接收端軟體**，藍牙配對後即可從開車、轉視角、選絞盤錨點到車庫改裝全程獨立掌控。

---

## 介面設計預覽（Samsung Galaxy S24 橫向版面）

![SnowRunner BT-Wheel UI Preview](docs/ui-preview.png)

### 版面人體工學設計（針對 6.2 吋 19.5:9 比例優化）
* **最左側（74dp）**：**煞車／倒車垂直滑動條**（0% ~ 100%），觸發時自動解除油門定速鎖定。
* **中控左區（Xbox 肌肉記憶配置）**：配置實體感 **十字方向鍵（▲ / ▼ / ◄ / ►）＋ 中央 OK 鍵**，方便左手拇指在手動絞盤選錨點或車庫改裝時盲操作；下方配置 **大燈（L）** 與 **引擎（I）** 開關。
* **中控中央（寬幅視角觸控區）**：獨立 `240dp × 280dp` 觸控板，單指滑動平滑轉動遊戲視角、雙擊切換車內／車外視角，徹底避免滑動時誤觸周邊按鍵。
* **中控右區（駕駛與排檔核心）**：上方 2×2 大按鈕配置 **`AWD`、`DIFF`、`快速絞盤`、`手煞車`**；下方配置 **`L / A / R / H` 一鍵排檔** 與 **`V 功能選單`** 鍵。
* **最右側（74dp）**：**油門垂直滑動條**（0% ~ 100%），支援「放開自動歸零」與「定速蠕行鎖定（Cruise Hold）」雙模式，並內建每 `10%` 刻度線性馬達微震動回饋。

---

## 複合型 HID Report 設計規格

本專案在單一藍牙連線中註冊三個 HID Report ID，讓 Windows 同時識別出遊戲控制器、鍵盤與滑鼠輸入：

| Report ID | 裝置類型 | 封包長度 | 映射內容與用途 |
| :--- | :--- | :--- | :--- |
| **`0x01`** | **Gamepad（遊戲手把）** | `4 Bytes` | • **Byte 0 (`X`)**：體感方向盤轉向 (`-127` ~ `127`)<br>• **Byte 1 (`Z`)**：煞車滑條 (`-127` = 0%, `127` = 100%)<br>• **Byte 2 (`Rz`)**：油門滑條 (`-127` = 0%, `127` = 100%)<br>• **Byte 3 (`Buttons`)**：8 個獨立手把位元按鍵（保留擴充） |
| **`0x02`** | **Keyboard（標準鍵盤）** | `8 Bytes` | • **Byte 0**：Modifier Keys（Ctrl / Shift / Alt）<br>• **Byte 1**：Reserved (`0x00`)<br>• **Byte 2~7**：最多 6 鍵無衝突 HID Keycode 陣列 |
| **`0x03`** | **Mouse（相對滑鼠）** | `3 Bytes` | • **Byte 0 (`Buttons`)**：滑鼠左／右／中鍵位元<br>• **Byte 1 (`X`)**：視角觸控區水平相對位移 (`-127` ~ `127`)<br>• **Byte 2 (`Y`)**：視角觸控區垂直相對位移 (`-127` ~ `127`) |

---

## 完整按鍵與手勢映射表

### 1. 頂部系統與狀態列

| 控制項 | 發送訊號（HID Keycode） | 對應功能與《SnowRunner》動作 |
| :--- | :--- | :--- |
| **藍牙狀態膠囊** | 系統藍牙廣播 | 顯示連線狀態，未連線時點擊開啟 Discoverable 配對 |
| **轉向角度儀表** | — | 即時顯示左右傾斜角度與死區範圍 |
| **`校準`** | 本地邏輯歸零 | 將目前傾斜角度設為 `0°` 中心 |
| **`定速`** | 本地狀態切換 | 開啟後放開油門滑條維持當前百分比輸出 |
| **`地圖`** | 鍵盤 `M` (`0x10`) | 開啟／關閉區域地圖（對應 Xbox View 鍵） |
| **`選單`** | 鍵盤 `Esc` (`0x29`) | 開啟主選單／選單返回上一頁（對應 Xbox Menu 鍵） |

### 2. 中控左區（導航與車輛電系）

| 螢幕按鈕 | 發送訊號（HID Keycode） | 對應《SnowRunner》動作 |
| :--- | :--- | :--- |
| **`▲` / `▼` / `◄` / `►`** | `Up` (`0x52`) / `Down` (`0x51`) / `Left` (`0x50`) / `Right` (`0x4F`) | 切換手動絞盤錨點、車庫改裝零件、地圖任務游標 |
| **`OK`** | 鍵盤 `Enter` (`0x28`) | 確認選單項目、掛載／收放手動絞盤 |
| **`大燈`** | 鍵盤 `L` (`0x0F`) | 切換車頭大燈（取代 `LB + A`） |
| **`引擎`** | 鍵盤 `I` (`0x0C`) | 啟動／熄滅引擎（取代 `LB + Y`） |

### 3. 中控中央（視角觸控區）

| 觸控手勢 | 發送訊號 | 對應《SnowRunner》動作 |
| :--- | :--- | :--- |
| **單指拖曳滑動** | Mouse `ΔX / ΔY` (Report ID `0x03`) | 平滑旋轉車外跟隨鏡頭或拖曳大地圖 |
| **雙擊觸控區** | 鍵盤 `C` (`0x06`) | 切換第一人稱駕駛艙／第三人稱車外視角 |

### 4. 中控右區（越野核心與一鍵排檔）

| 螢幕按鈕 | 發送訊號（HID Keycode） | 對應《SnowRunner》動作 |
| :--- | :--- | :--- |
| **`AWD`** | 鍵盤 `E` (`0x08`) | 切換全時四輪驅動（取代 `LB + X`） |
| **`DIFF`** | 鍵盤 `Q` (`0x14`) | 切換差速器鎖定（取代 `LB + B`） |
| **`快速絞盤`** | 鍵盤 `F` (`0x09`) | 自動拋出絞盤並拉動車身 |
| **`手煞車`** | 鍵盤 `Space` (`0x2C`) | 切換駐車煞車 |
| **`L` / `A` / `R` / `H`** | 鍵盤 `1` (`0x1E`) / `2` (`0x1F`) / `3` (`0x20`) / `4` (`0x21`) | 一鍵切換低速／自動／倒車／高速檔位 |
| **`V 功能`** | 鍵盤 `V` (`0x19`) | 開啟手動絞盤錨點、起重機與裝卸貨選單 |

---

## 專案目錄結構規劃

```text
SteeringWhellOnAndroid/
├── docs/
│   └── ui-preview.png                   # 橫向介面設計預覽圖
├── app/src/main/
│   ├── AndroidManifest.xml              # 宣告藍牙權限 (BLUETOOTH_CONNECT / ADVERTISE) 與橫向鎖定
│   └── java/com/example/snowrunnerwheel/
│       ├── MainActivity.kt              # 主程式入口、權限請求、防休眠與沉浸模式設定
│       ├── bluetooth/
│       │   ├── HidDescriptor.kt         # Gamepad + Keyboard + Mouse 三合一 Report Descriptor
│       │   └── BluetoothHidManager.kt   # 管理 BluetoothHidDevice 註冊、連線回呼與 60Hz 封包發送
│       ├── sensor/
│       │   └── SteeringSensorManager.kt # 讀取 GAME_ROTATION_VECTOR、中心校準、死區與非線性曲線
│       └── ui/
│           ├── theme/                   # 深色越野儀表板配色主題
│           ├── components/
│           │   ├── VerticalPedalSlider.kt # 多點觸控 0%~100% 垂直油門/煞車滑動元件（含 10% 震動）
│           │   ├── DPadControl.kt         # 十字方向鍵與中央 OK 確認鍵模組
│           │   ├── CameraTouchpad.kt      # 支援單指滑動轉視角與雙擊切視角的觸控板
│           │   └── HidKeyButton.kt        # 按下發送 Keycode、放開歸零的觸控按鈕
│           └── CockpitScreen.kt           # 專為 S24 比例優化的左中右三區橫向主操作介面
└── README.md
```

---

## 快速開始與配對設定

### 1. 建置與安裝 Android App
1. 使用 Android Studio 開啟專案（建議 `minSdk = 28`、`targetSdk = 34`）。
2. 將實機（如 Samsung Galaxy S24）透過 USB 連接電腦並編譯安裝。
3. 首次開啟 App 時，允許**「尋找並連接附近的裝置（藍牙）」**權限。

### 2. Windows 藍牙配對步驟
> **重要提示**：若你的電腦先前曾透過一般藍牙配對過這支手機，請先到 Windows「設定 → 藍牙與裝置」中**移除舊的手機裝置紀錄**，Windows 才會重新讀取新的三合一 HID 描述表。

1. 在手機 App 點擊頂部**「藍牙狀態膠囊」**啟動廣播（Discoverable）並確認 HID 服務已註冊。
2. 在 Windows 電腦打開 **「設定 → 藍牙與裝置 → 新增裝置 → 藍牙」**，選擇你的手機名稱完成配對。
3. 配對成功後，可在 Windows 搜尋並開啟 **`joy.cpl`（設定 USB 遊戲控制器）** 測試左右傾斜與踏板數值，並滑動手機中央觸控區確認滑鼠游標可正常移動。

### 3. 《SnowRunner》遊戲內最佳化設定
1. **改綁一鍵排檔與視角熱鍵**：
   * 進入遊戲 **「設定 → 控制 → 鍵盤按鍵綁定」**。
   * 將 **低速檔（Low）**、**自動檔（Auto）**、**倒車檔（Reverse）**、**高速檔（High）** 分別綁定為數字鍵 **`1`、`2`、`3`、`4`**。
   * 確認 **切換第一/第三人稱視角** 綁定為 **`C`** 鍵（若預設為 `1`，請改綁為 `C` 以免與低速檔衝突）。
2. **微調轉向靈敏度與死區**：
   * 進入 **「設定 → 控制 → 方向盤 / 手把靈敏度」**。
   * 建議將 **轉向靈敏度（Steering Sensitivity）** 設為 `0.6 ~ 0.8`，**內死區（Inner Deadzone）** 設為 `0.02 ~ 0.05`。
````

### `app/.gitignore`
```text
/build
```

### `app/build.gradle.kts`
```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.example.steeringwheelonandroid"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.steeringwheelonandroid"
        minSdk = 35
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
```

### `app/src/main/AndroidManifest.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <application
        android:allowBackup="true"
        android:dataExtractionRules="@xml/data_extraction_rules"
        android:fullBackupContent="@xml/backup_rules"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:supportsRtl="true"
        android:theme="@style/Theme.SteeringWheelOnAndroid">
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:label="@string/app_name"
            android:theme="@style/Theme.SteeringWheelOnAndroid"
            android:windowSoftInputMode="adjustResize">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />

                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>

</manifest>
```

### `app/src/main/java/com/example/steeringwheelonandroid/MainActivity.kt`
```kotlin
package com.example.steeringwheelonandroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.steeringwheelonandroid.ui.theme.SteeringWheelOnAndroidTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SteeringWheelOnAndroidTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Greeting(
                        name = "Android",
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(
        text = "Hello $name!",
        modifier = modifier
    )
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    SteeringWheelOnAndroidTheme {
        Greeting("Android")
    }
}
```

### `app/src/main/java/com/example/steeringwheelonandroid/ui/theme/Color.kt`
```kotlin
package com.example.steeringwheelonandroid.ui.theme

import androidx.compose.ui.graphics.Color

val Purple80 = Color(0xFFD0BCFF)
val PurpleGrey80 = Color(0xFFCCC2DC)
val Pink80 = Color(0xFFEFB8C8)

val Purple40 = Color(0xFF6650a4)
val PurpleGrey40 = Color(0xFF625b71)
val Pink40 = Color(0xFF7D5260)
```

### `app/src/main/java/com/example/steeringwheelonandroid/ui/theme/Theme.kt`
```kotlin
package com.example.steeringwheelonandroid.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val DarkColorScheme = darkColorScheme(
    primary = Purple80,
    secondary = PurpleGrey80,
    tertiary = Pink80
)

private val LightColorScheme = lightColorScheme(
    primary = Purple40,
    secondary = PurpleGrey40,
    tertiary = Pink40

    /* Other default colors to override
    background = Color(0xFFFFFBFE),
    surface = Color(0xFFFFFBFE),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = Color(0xFF1C1B1F),
    onSurface = Color(0xFF1C1B1F),
    */
)

@Composable
fun SteeringWheelOnAndroidTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
```

### `app/src/main/java/com/example/steeringwheelonandroid/ui/theme/Type.kt`
```kotlin
package com.example.steeringwheelonandroid.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Set of Material typography styles to start with
val Typography = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    )
    /* Other default text styles to override
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
    */
)
```

### `app/src/main/keepRules/rules.keep`
```text
# Add project specific R8 rules here.
# AGP will combine all keep rule files in src/main/keepRules to pass to R8
#
# For more details, see
#   https://d.android.com/r/tools/r8/keep-rules

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}
```

### `app/src/main/res/values/colors.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="purple_200">#FFBB86FC</color>
    <color name="purple_500">#FF6200EE</color>
    <color name="purple_700">#FF3700B3</color>
    <color name="teal_200">#FF03DAC5</color>
    <color name="teal_700">#FF018786</color>
    <color name="black">#FF000000</color>
    <color name="white">#FFFFFFFF</color>
</resources>
```

### `app/src/main/res/values/strings.xml`
```xml
<resources>
    <string name="app_name">SteeringWheelOnAndroid</string>
</resources>
```

### `app/src/main/res/values/themes.xml`
```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>

    <style name="Theme.SteeringWheelOnAndroid" parent="android:Theme.Material.Light.NoActionBar" />
</resources>
```

### `build.gradle.kts`
```kotlin
// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
```

### `gradle.properties`
```properties
# Project-wide Gradle settings.
# IDE (e.g. Android Studio) users:
# Gradle settings configured through the IDE *will override*
# any settings specified in this file.
# For more details on how to configure your build environment visit
# http://www.gradle.org/docs/current/userguide/build_environment.html
# Specifies the JVM arguments used for the daemon process.
# The setting is particularly useful for tweaking memory settings.
org.gradle.jvmargs=-Xmx2048m -XX:+UseParallelGC -Dfile.encoding=UTF-8
# Enables parallel execution of tasks across decoupled projects. For more details, visit
# https://developer.android.com/r/tools/gradle-multi-project-decoupled-projects
org.gradle.parallel=true
# Enables parallel model fetching during Gradle Sync in Android Studio.
org.gradle.tooling.parallel=true
# When enabled, the Configuration Cache allows Gradle to skip the configuration
# phase entirely if nothing that affects the build configuration (such as build scripts)
# has changed. Additionally, Gradle applies performance optimizations to task execution.
org.gradle.configuration-cache=true
# When enabled, the Gradle build cache saves and reuses task outputs to speed up builds.
org.gradle.caching=true
# Kotlin code style for this project: "official" or "obsolete":
kotlin.code.style=official
```

### `gradle/gradle-daemon-jvm.properties`
```properties
#This file is generated by updateDaemonJvm
toolchainUrl.FREE_BSD.AARCH64=https\://api.foojay.io/disco/v3.0/ids/cf726b4a1c84b50457225f9bba6d7650/redirect
toolchainUrl.FREE_BSD.X86_64=https\://api.foojay.io/disco/v3.0/ids/fa1e318c287360478e3c83a9a3ef1007/redirect
toolchainUrl.LINUX.AARCH64=https\://api.foojay.io/disco/v3.0/ids/cf726b4a1c84b50457225f9bba6d7650/redirect
toolchainUrl.LINUX.X86_64=https\://api.foojay.io/disco/v3.0/ids/fa1e318c287360478e3c83a9a3ef1007/redirect
toolchainUrl.MAC_OS.AARCH64=https\://api.foojay.io/disco/v3.0/ids/c2dd35c9d0aaf0ba6ad0791320f99dfc/redirect
toolchainUrl.MAC_OS.X86_64=https\://api.foojay.io/disco/v3.0/ids/e5810bd7fd1f8a586644409d395a7e55/redirect
toolchainUrl.UNIX.AARCH64=https\://api.foojay.io/disco/v3.0/ids/cf726b4a1c84b50457225f9bba6d7650/redirect
toolchainUrl.UNIX.X86_64=https\://api.foojay.io/disco/v3.0/ids/fa1e318c287360478e3c83a9a3ef1007/redirect
toolchainUrl.WINDOWS.AARCH64=https\://api.foojay.io/disco/v3.0/ids/7b3c4877c0749019e6805bb61e421497/redirect
toolchainUrl.WINDOWS.X86_64=https\://api.foojay.io/disco/v3.0/ids/d76df094a9cbbabd3b08251f9e61444a/redirect
toolchainVersion=25

```

### `gradle/libs.versions.toml`
```toml
[versions]
agp = "9.5.3"
coreKtx = "1.20.0"
junit = "4.13.2"
junitVersion = "1.3.0"
espressoCore = "3.7.0"
lifecycleRuntimeKtx = "2.11.1"
activityCompose = "1.13.1"
kotlin = "2.2.10"
composeBom = "2026.02.01"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version.ref = "coreKtx" }
junit = { group = "junit", name = "junit", version.ref = "junit" }
androidx-junit = { group = "androidx.test.ext", name = "junit", version.ref = "junitVersion" }
androidx-espresso-core = { group = "androidx.test.espresso", name = "espresso-core", version.ref = "espressoCore" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycleRuntimeKtx" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activityCompose" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "composeBom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-ui-test-manifest = { group = "androidx.compose.ui", name = "ui-test-manifest" }
androidx-compose-ui-test-junit4 = { group = "androidx.compose.ui", name = "ui-test-junit4" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }


```

### `gradle/wrapper/gradle-wrapper.properties`
```properties
#Mon Dec 28 06:50:56 CST 2026
distributionBase=GRADLE_USER_HOME
distributionPath=wrapper/dists
distributionSha256Sum=bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01
distributionUrl=https\://services.gradle.org/distributions/gradle-9.6.0-bin.zip
networkTimeout=10000
validateDistributionUrl=true
zipStoreBase=GRADLE_USER_HOME
zipStorePath=wrapper/dists

```

### `settings.gradle.kts`
```kotlin
pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SteeringWheelOnAndroid"
include(":app")

```
