# Our Pos — Ultra-Lite Offline Android POS & Inventory App

**Our Pos** is a lightweight, 100% offline, ad-free Android Point of Sale (POS), Billing, and Inventory Management application written in native Kotlin + XML + SQLite (`~2–4 MB` R8-minified APK), inspired by modern retail POS workflows with **English + Malayalam (മലയാളം)** support and built-in integration for **[ESP32-S3 POS-80 Wireless Thermal Printer Bridge](https://github.com/Babuperumana/esp32-pos80-thermal-printer)**.

## ✨ Features

- **Fast POS Billing:**
  - Instant search by product name, SKU, or barcode.
  - Camera Barcode/QR Scanner (`play-services-code-scanner`, zero camera permission prompt) + USB/Bluetooth HID scanner support.
  - Category filters with color tags, item quantities, unit labels (`Pcs`, `Kg`, `Ltr`, `Box`, etc.), and invoice-level discounts.
  - **Hold / Park Bills** and resume anytime.
  - **Dynamic UPI QR Code** generation (`upi://pay?...`) for instant customer payment.
  - Flexible payment modes: **Cash** (with live change calculation), **UPI**, **Card**, and **Credit (Udhaar)**.
- **Thermal Printing & ESP32-POS80 Wireless Bridge:**
  - Native support for **[Babuperumana/esp32-pos80-thermal-printer](https://github.com/Babuperumana/esp32-pos80-thermal-printer)**:
    - **Wi-Fi HTTP REST (`http://pos80.local/api/print?raw=1`)** + live printer diagnostics (`GET /api/status`).
    - **Bluetooth Low Energy BLE NUS (`POS-80-Wireless`)** for router-free offline printing.
    - **Malayalam + English + UPI QR Raster Printing (`GS v 0`)** at 560 dots (80mm ZJ-80/POS-80) or 384 dots (58mm).
    - **RJ11 Cash Drawer Kick** (`POST /api/drawer` / `ESC p 0 64 80`).
  - Also supports standard **Wi-Fi RAW Port 9100**, **Classic Bluetooth SPP**, and **Direct USB OTG** thermal printers.
- **Inventory & Stock Management:**
  - Real-time stock tracking with low-stock alerts & filter.
  - Complete **Stock Movement History** (`OPENING`, `SALE`, `PURCHASE`, `SALES_RETURN`, `PURCHASE_RETURN`, `ADJUSTMENT`).
  - Categories, measurement units, MRP/cost/selling prices, tax/GST %, compressed local product images.
  - Bulk **CSV Import & Export** (UTF-8 BOM, Excel-friendly).
- **Customers, Suppliers, Purchases & Returns:**
  - Customer directory & Credit/Khata ledger with payment collection.
  - Supplier directory, Purchase bills (auto-refill stock), and vendor payment tracking.
  - **Sales Returns** (auto-restore stock) & **Purchase Returns** (auto-deduct stock).
- **Expenses, Reports & P&L:**
  - Daily shop expense tracker.
  - Today / 7 Days / This Month / All Time **Profit & Loss (P&L)**, COGS, payment mode breakdown, top-selling products, and stock valuation.
  - **PDF Invoice & Report Export** + WhatsApp/text receipt sharing.
- **100% Offline & Bilingual (English + മലയാളം):**
  - All data stored privately on-device in SQLite.
  - Full `.db` offline Backup & Restore.
  - In-app instant language switch between **English** and **മലയാളം**.

## 🏗️ Build APK

This repository includes a GitHub Actions workflow (`.github/workflows/build-apk.yml`) that compiles both Debug and R8-shrunk Release APKs automatically on every push.

To build locally with Android SDK + JDK 17 + Gradle 8.10+:
```bash
gradle assembleRelease
```

## 📜 License
MIT License
