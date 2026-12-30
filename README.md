# EchoLoad - JMeter Modular Load Tester (JavaFX GUI)

Completed test history now uses persistent SurrealDB storage. See [SURREALDB.md](SURREALDB.md) for local installation, connection settings, paginated request history, and legacy archive import.

ระบบทดสอบโหลด (Load Testing System) แบบ GUI บน Desktop พัฒนาด้วย **Java (JavaFX)** โดยมี **Apache JMeter 5.6.3** เป็น Core Engine ในการประมวลผล Test Plan และ VUsers แบบ In-Memory Real-time

---

## 🌟 จุดเด่นและฟีเจอร์หลัก (Key Features)

### 1. โครงสร้างโมดูลแบบ Test Case (EchoAPI Style)
- **Modules (โฟลเดอร์/ชุดทดสอบ):** จัดหมวดหมู่ API เช่น Auth Module, Catalog Module, Order Pipeline
- **Test Cases:** จัดกลุ่มขั้นตอนการทำงานเป็น Scenario ที่ต่อเนื่องกัน
- **Test Steps (HTTP Request):**
  - รองรับ HTTP Methods: `GET`, `POST`, `PUT`, `DELETE`, `PATCH`, `HEAD`
  - รองรับ Dynamic Variables เช่น `https://api.example.com/users/${username}`
  - **Headers & Query Params:** ตารางจัดการ Key-Value พร้อม Preset (JSON, Bearer Auth)
  - **Body Content:** JSON / RAW Payload พร้อมตัวอย่างและการแทนที่ค่าตัวแปร
  - **Variable Extractors (Chaining/Correlation):** ดึงค่าจาก Response (JSONPath เช่น `$.data.token` หรือ Regex) เพื่อส่งต่อเป็นตัวแปรไปยัง Step ถัดไปแบบ EchoAPI
  - **Assertions:** ตรวจสอบความถูกต้อง (Status Code, Response Body Contains, Max Response Time)
  - **Think Time / Delay:** กำหนดเวลารอระหว่าง Step จำลองพฤติกรรมผู้ใช้งานจริง
- **IF Condition:** เลือก `+ Add Steps → Tools → IF · Condition` ในหน้า Steps แล้วเพิ่ม API Request หรือ Condition ซ้อนกันผ่าน `+ Add Sub-Steps` ขั้นตอนย่อยจะรันเฉพาะเมื่อผลรวมของกฎเป็นจริง ทั้งใน EchoLoad และไฟล์ `.jmx` ที่ export
  - ตัวอย่าง: `{{ticket_status}} Eq 200` และ `AND {{check_in_at}} Eq 0` ตั้งให้รัน API เช็กอินเฉพาะเมื่อทั้งสองข้อเป็นจริง
  - ใช้ตัวแปรแบบ `{{variable}}` หรือ `${variable}` เช่น ตัวแปรจาก Extractor, CSV หรือ Environment กฎที่อ้างถึงตัวแปรที่ยังไม่ได้กำหนดจะได้ผลเป็นเท็จ
  - กฎ `AND` / `OR` จะประเมินจากบนลงล่าง เช่น `A OR B AND C` หมายถึง `(A OR B) AND C` การเทียบ `Eq` เทียบข้อความ ส่วน `LT`, `LTE`, `GT`, `GTE` เทียบตัวเลข

### 2. กำหนดข้อมูล VUser ด้วยการ Import CSV
- **Concurrency Profile:**
  - กำหนดจำนวน Virtual Users (Threads) เช่น 10, 50, 100, 200+ พร้อมตัวเลื่อน (Slider)
  - กำหนด Ramp-up Period (วินาที)
  - เลือกระหว่าง **Fixed Iterations (Loop Count)** หรือ **Fixed Duration (วินาที)**
- **CSV Data Source (Parameterization):**
  - ปุ่ม **Browse CSV** เลือกไฟล์ข้อมูลผู้ใช้ (เช่น username, password, token, userId)
  - ปุ่ม **Generate Sample CSV** สร้างไฟล์ตัวอย่าง `sample_vusers.csv` ให้ทันที
  - **Auto-detect Variables:** อ่าน Header จาก CSV อัตโนมัติ
  - **Live CSV Preview Table:** ดูตัวอย่างข้อมูลตาราง 50 แถวแรกได้ทันทีบน GUI
  - ตั้งค่า Delimiter (`,`, `;`, `\t`, `|`), Recycle on EOF, และ Stop Thread on EOF
  - คำแนะนำการนำตัวแปรไปใช้ใน Header, URL และ JSON Body เช่น `${username}`, `${password}`

### 3. Apache JMeter Core Engine
- ใช้งาน `StandardJMeterEngine` และ `ListedHashTree` รันในหน่วยความจำ (In-Memory)
- เชื่อมต่อ `CookieManager` และ `HeaderManager` จัดการ Session ของผู้ใช้แต่ละ VUser แยกกัน
- **Real-time Live Listener:** ดักจับ `SampleEvent` ส่งข้อมูลสถิติแบบ Streaming ไปยัง GUI แบบ Non-blocking (Background Thread)

### 4. หน้าจอ Live Monitor & Summary Report
- **6 KPI Metric Cards:**
  - 👥 Active VUsers
  - 🚀 Total Requests Completed
  - ⚠️ Error Rate (%)
  - ⚡ Throughput (TPS - Requests/sec)
  - ⏱️ Avg Response Time (ms)
  - 🎯 90th Percentile (P90 ms)
- **Real-Time Dynamic Charts:** กราฟเส้นแสดง Latency (ms) และ Throughput (TPS) แบบวินาทีต่อวินาที
- **Live Request Stream Log Table:** บันทึกทุก Request พร้อมแถบสถานะ PASS (เขียว) / FAIL (แดง)
- **Summary Report:** ตารางสรุปเชิงลึกแยกตามแต่ละ Step (Samples, Fails, Error %, Avg, Min, Max, P90, P95, TPS)
- **Export Report:** ส่งออกสรุปผลเป็นไฟล์ CSV นำไปทำรายงานต่อได้ทันที

---

## 🚀 วิธีการเปิดใช้งาน (How to Run)

### วิธีที่ 1: ดับเบิลคลิกไฟล์ Run
- ดับเบิลคลิกที่ไฟล์ [run.bat](file:///d:/Project/loadtest/load-test/run.bat)

### วิธีที่ 2: รันผ่าน Terminal / Command Line
```powershell
cd d:\Project\loadtest\load-test
.\mvnw.bat javafx:run
```

### การรัน Unit / Integration Test
```powershell
.\mvnw.bat test
```

---

## 📁 โครงสร้างโปรเจกต์ (Project Structure)

```
load-test/
├── pom.xml                               # Maven Project Configuration (JavaFX 21 + JMeter 5.6.3)
├── mvnw.bat                              # Portable Maven wrapper with Java 17
├── run.bat                               # Quick Launch Script
├── sample_vusers.csv                     # Sample CSV Data for VUsers
├── src/
│   ├── main/
│   │   ├── java/com/loadtest/
│   │   │   ├── gui/
│   │   │   │   ├── EchoLoadApp.java      # JavaFX Application Entry point
│   │   │   │   ├── Launcher.java         # Universal Main Launcher
│   │   │   │   └── MainViewController.java # Full UI Controller & Event Handlers
│   │   │   ├── jmeter/
│   │   │   │   └── JMeterEngineManager.java # Programmatic JMeter TestPlan Builder & Runner
│   │   │   ├── metrics/
│   │   │   │   ├── LiveMetricsCollector.java # Real-time aggregation & event broadcasting
│   │   │   │   ├── SampleResultRecord.java   # Data class for single sample result
│   │   │   │   └── StepSummaryStat.java      # Percentile & Step summary calculator
│   │   │   ├── model/
│   │   │   │   ├── Project.java          # Root test suite model
│   │   │   │   ├── TestModule.java       # Module (EchoAPI style)
│   │   │   │   ├── TestCase.java         # Test Case scenario
│   │   │   │   ├── TestStep.java         # HTTP Step definition
│   │   │   │   ├── HttpRequestConfig.java# Method, URL, headers, params, body
│   │   │   │   ├── VariableExtractor.java# JSONPath / Regex extractor
│   │   │   │   ├── StepAssertion.java    # Assertions (code, body, duration)
│   │   │   │   ├── KeyValuePair.java     # Table row key-value
│   │   │   │   └── VUserConfig.java      # Concurrency & CSV parameterization
│   │   │   └── util/
│   │   │       ├── CsvHelper.java        # CSV reader, sample generator & previewer
│   │   │       └── ProjectStorage.java   # JSON Project Save/Load
│   │   └── resources/
│   │       └── com/loadtest/gui/
│   │           └── style.css             # Modern Slate Dark Theme Design System
│   └── test/
│       └── java/com/loadtest/jmeter/
│           └── JMeterEngineManagerTest.java # End-to-end integration test
```
# Test history and memory cleanup

Each load test automatically saves its summary, charts, start/end time, status
(FINISHED, CANCELLED or ERROR), project name and VU configuration to
`%USERPROFILE%\.echoload\history`. Open the **Test History** tab
and select **Open Report** to review or export a previous run after restarting the app.
Choose **Open Live Monitor** to view saved endpoint statistics, graph and request logs.
New runs stream every request/response to a JSONL file and open it in pages of 500
records using **Previous Requests** and **Next Requests**. Older runs still show
saved summary rows and available charts; their unsaved request bodies and VU history
cannot be recovered.

After saving, EchoLoad clears live logs, preview queues, per-sample latency lists,
timeline buckets and the completed JMeter plan. Summary Report then reads the saved
file from disk. Leaving Summary Report clears its displayed data; returning reloads
the selected file. Test History reads only list columns, without loading report
charts into memory. Live Monitor also reloads its saved table and graph after
completion, releases its displayed page when leaving the tab, and reads only
500 request records at a time. **Clear Report Display** releases the selected report manually.
The JVM is asked to reclaim unused memory; the amount returned to Windows depends
on the JVM garbage collector. If saving fails, results remain in memory and
**Test History > Retry Save** saves them before another run or application close.
