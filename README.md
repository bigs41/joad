# EchoLoad - JMeter Modular Load Tester (JavaFX GUI)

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
