package com.example.data.sheets

object SheetsTemplates {

    val spreadsheetColumns = listOf(
        "ID",
        "Tanggal",
        "Jenis",
        "Kategori",
        "Keterangan",
        "Nominal",
        "Metode Pembayaran",
        "Catatan",
        "Diperbarui"
    )

    val csvHeaderRow: String = spreadsheetColumns.joinToString(",")

    val appsScriptCode: String = """
/**
 * DanaFlow - Google Apps Script Connector & WhatsApp Bot Queue
 * Menghubungkan DanaFlow dengan Google Spreadsheet 2 arah + antrean perintah Bot WhatsApp (tab BotWA).
 */
const DEFAULT_SHEET = "Transaksi";
const BOT_WA_SHEET = "BotWA";
const HEADERS = ["ID", "Tanggal", "Jenis", "Kategori", "Keterangan", "Nominal", "Metode Pembayaran", "Catatan", "Diperbarui"];
const BOT_HEADERS = ["ID", "Pengirim", "Perintah", "Diterima", "Status"];

function getOrCreateSheet(ss, sheetName) {
  const name = sheetName || DEFAULT_SHEET;
  let sheet = ss.getSheetByName(name);
  if (!sheet) {
    sheet = ss.insertSheet(name);
  }
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(HEADERS);
    sheet.getRange(1, 1, 1, HEADERS.length).setFontWeight("bold").setBackground("#0B3B49").setFontColor("#FFFFFF");
    sheet.setFrozenRows(1);
  }
  return sheet;
}

function getOrCreateBotSheet(ss) {
  let sheet = ss.getSheetByName(BOT_WA_SHEET);
  if (!sheet) {
    sheet = ss.insertSheet(BOT_WA_SHEET);
  }
  if (sheet.getLastRow() === 0) {
    sheet.appendRow(BOT_HEADERS);
    sheet.getRange(1, 1, 1, BOT_HEADERS.length).setFontWeight("bold").setBackground("#047857").setFontColor("#FFFFFF");
    sheet.setFrozenRows(1);
  }
  return sheet;
}

function openSpreadsheet(spreadsheetId) {
  if (spreadsheetId && spreadsheetId.trim() !== "") {
    return SpreadsheetApp.openById(spreadsheetId.trim());
  }
  return SpreadsheetApp.getActiveSpreadsheet();
}

function doGet(e) {
  try {
    const spreadsheetId = (e && e.parameter && e.parameter.spreadsheetId) || "";
    const action = (e && e.parameter && e.parameter.action) || "read";
    const ss = openSpreadsheet(spreadsheetId);

    if (action === "bot_list") {
      const botSheet = getOrCreateBotSheet(ss);
      const values = botSheet.getDataRange().getValues();
      const pending = [];
      for (let i = 1; i < values.length; i++) {
        const r = values[i];
        const status = String(r[4] || "PENDING").toUpperCase();
        const cmd = String(r[2] || "").trim();
        if (cmd && status === "PENDING") {
          pending.push({
            id: String(r[0] || ("bot_" + i)),
            sender: String(r[1] || ""),
            command: cmd,
            receivedAt: String(r[3] || "")
          });
        }
      }
      return ContentService.createTextOutput(JSON.stringify({
        status: "ok",
        count: pending.length,
        data: pending
      })).setMimeType(ContentService.MimeType.JSON);
    }

    const sheetName = (e && e.parameter && e.parameter.sheetName) || DEFAULT_SHEET;
    const sheet = getOrCreateSheet(ss, sheetName);
    const values = sheet.getDataRange().getValues();
    const rows = [];
    for (let i = 1; i < values.length; i++) {
      const r = values[i];
      if (!r[0] && !r[4]) continue;
      rows.push({
        id: String(r[0] || ""),
        tanggal: String(r[1] || ""),
        jenis: String(r[2] || ""),
        kategori: String(r[3] || ""),
        keterangan: String(r[4] || ""),
        nominal: Number(r[5] || 0),
        metodePembayaran: String(r[6] || "Cash"),
        catatan: String(r[7] || ""),
        diperbarui: String(r[8] || "")
      });
    }
    return ContentService.createTextOutput(JSON.stringify({
      status: "ok",
      spreadsheetTitle: ss.getName(),
      sheetName: sheet.getName(),
      count: rows.length,
      data: rows
    })).setMimeType(ContentService.MimeType.JSON);
  } catch (err) {
    return ContentService.createTextOutput(JSON.stringify({
      status: "error",
      message: err.toString()
    })).setMimeType(ContentService.MimeType.JSON);
  }
}

function doPost(e) {
  try {
    const body = JSON.parse(e.postData.contents);
    const action = body.action || "upsert";
    const ss = openSpreadsheet(body.spreadsheetId || "");

    if (action === "bot_enqueue") {
      const botSheet = getOrCreateBotSheet(ss);
      const id = body.id || ("wa_" + new Date().getTime());
      const sender = body.sender || body.from || "WhatsApp";
      const command = (body.command || body.message || body.text || "").toString().trim();
      if (!command) {
        return ContentService.createTextOutput(JSON.stringify({
          status: "error",
          message: "Perintah WhatsApp kosong"
        })).setMimeType(ContentService.MimeType.JSON);
      }
      botSheet.appendRow([id, sender, command, new Date().toISOString(), "PENDING"]);
      return ContentService.createTextOutput(JSON.stringify({
        status: "ok",
        id: id,
        message: "Perintah Bot WA masuk ke antrean DanaFlow"
      })).setMimeType(ContentService.MimeType.JSON);
    }

    if (action === "bot_mark_done" && body.commandId) {
      const botSheet = getOrCreateBotSheet(ss);
      const values = botSheet.getDataRange().getValues();
      for (let i = 1; i < values.length; i++) {
        if (String(values[i][0]) === String(body.commandId)) {
          botSheet.getRange(i + 1, 5).setValue("DONE");
          break;
        }
      }
      return ContentService.createTextOutput(JSON.stringify({
        status: "ok",
        message: "Perintah Bot WA ditandai selesai"
      })).setMimeType(ContentService.MimeType.JSON);
    }

    const sheet = getOrCreateSheet(ss, body.sheetName || DEFAULT_SHEET);

    if (action === "ping") {
      return ContentService.createTextOutput(JSON.stringify({
        status: "ok",
        spreadsheetTitle: ss.getName(),
        rowCount: Math.max(0, sheet.getLastRow() - 1)
      })).setMimeType(ContentService.MimeType.JSON);
    }

    if (action === "upsert" && body.transaction) {
      upsertRow(sheet, body.transaction);
    } else if (action === "delete" && body.transactionId) {
      deleteRowById(sheet, body.transactionId);
    } else if (action === "syncAll" && Array.isArray(body.transactions)) {
      if (sheet.getLastRow() > 1) {
        sheet.getRange(2, 1, sheet.getLastRow() - 1, HEADERS.length).clearContent();
      }
      const rows = body.transactions.map(t => toRowArray(t));
      if (rows.length > 0) {
        sheet.getRange(2, 1, rows.length, HEADERS.length).setValues(rows);
      }
    }

    return ContentService.createTextOutput(JSON.stringify({
      status: "ok",
      message: "Sinkronisasi berhasil"
    })).setMimeType(ContentService.MimeType.JSON);
  } catch (err) {
    return ContentService.createTextOutput(JSON.stringify({
      status: "error",
      message: err.toString()
    })).setMimeType(ContentService.MimeType.JSON);
  }
}

function toRowArray(t) {
  return [
    t.id || "",
    t.tanggal || "",
    t.jenis || "",
    t.kategori || "",
    t.keterangan || "",
    Number(t.nominal || 0),
    t.metodePembayaran || "Cash",
    t.catatan || "",
    t.diperbarui || new Date().toISOString()
  ];
}

function upsertRow(sheet, t) {
  const data = sheet.getDataRange().getValues();
  for (let i = 1; i < data.length; i++) {
    if (String(data[i][0]) === String(t.id)) {
      sheet.getRange(i + 1, 1, 1, HEADERS.length).setValues([toRowArray(t)]);
      return;
    }
  }
  sheet.appendRow(toRowArray(t));
}

function deleteRowById(sheet, id) {
  const data = sheet.getDataRange().getValues();
  for (let i = data.length - 1; i >= 1; i--) {
    if (String(data[i][0]) === String(id)) {
      sheet.deleteRow(i + 1);
      return;
    }
  }
}
""".trimIndent()

    val connectionGuideSteps: List<Pair<String, String>> = listOf(
        "1. Buat Google Spreadsheet Baru" to
            "Buka Google Sheets (sheets.google.com) dengan akun Google Anda, buat spreadsheet baru misalnya bernama 'Keuangan DanaFlow', lalu buat tab sheet bernama 'Transaksi'.",
        "2. Tempel Header Kolom (Opsional)" to
            "Baris 1 akan dibuat otomatis oleh Apps Script, atau Anda dapat menyalin header kolom: ID, Tanggal, Jenis, Kategori, Keterangan, Nominal, Metode Pembayaran, Catatan, Diperbarui.",
        "3. Pasang Google Apps Script" to
            "Di Google Spreadsheet, klik menu Ekstensi (Extensions) > Apps Script. Hapus kode bawaan, lalu tempel seluruh Kode Apps Script dari aplikasi ini dan klik Simpan.",
        "4. Deploy sebagai Web App" to
            "Klik Terapkan (Deploy) > Deployment Baru > pilih jenis Aplikasi Web (Web App). Atur 'Jalankan sebagai (Execute as)': Saya (Me), dan 'Yang memiliki akses (Who has access)': Siapa saja (Anyone). Klik Terapkan lalu salin URL Web App (/exec).",
        "5. Hubungkan di Menu Pengaturan" to
            "Tempel URL Google Spreadsheet (atau Spreadsheet ID) dan URL Web App Apps Script ke menu Pengaturan > Koneksi Google Spreadsheet, lalu tekan 'Uji Koneksi' dan 'Simpan Pengaturan'.",
        "6. Webhook Bot WhatsApp & Foto Nota" to
            "Dari WhatsApp, kirim/Bagikan pesan perintah (/catat, /saldo, /untung, /tagihan) atau foto nota langsung ke DanaFlow (AI otomatis scan & konfirmasi lalu masuk Spreadsheet). Jika memakai bot WA webhook eksternal, arahkan POST ke URL Apps Script dengan {\"action\":\"bot_enqueue\",\"sender\":\"628...\",\"command\":\"/catat ...\"} lalu tarik antrean di menu AI > Bot WA."
    )

    val deploymentAndInstallGuide: List<Pair<String, String>> = listOf(
        "Build & Distribusi APK / Google Play" to
            "Aplikasi DanaFlow dapat diekspor sebagai APK/AAB melalui menu Settings > Export APK/AAB untuk diinstal langsung atau dipublikasikan ke Google Play Store.",
        "Instalasi di HP Android" to
            "Unduh file APK DanaFlow atau buka versi web/PWA di Google Chrome Android, ketuk ikon menu titik tiga di pojok kanan atas, lalu pilih 'Instal aplikasi' / 'Tambahkan ke layar utama'.",
        "Akses di iPhone / iPad (iOS Safari)" to
            "Jika Anda menjalankan versi web pendamping atau mengakses Google Spreadsheet langsung di iPhone: buka tautan di Safari, ketuk ikon Bagikan (Share) di bagian bawah, lalu pilih 'Add to Home Screen' (Tambahkan ke Layar Utama).",
        "Keamanan & Ketahanan Offline" to
            "Semua data transaksi tersimpan aman per akun Google (UID terisolasi di Firebase Firestore dengan aturan keamanan zero-trust) dan otomatis tersimpan di cache lokal saat offline, lalu disinkronkan saat koneksi internet kembali."
    )

    data class BotWaFreeMethod(
        val id: String,
        val chipLabel: String,
        val title: String,
        val badge: String,
        val summary: String,
        val steps: List<Pair<String, String>>,
        val payloadLabel: String? = null,
        val payloadTemplate: String? = null
    )

    val whatsappBotWebhookPayloadSample: String = """
{
  "action": "bot_enqueue",
  "sender": "6281234567890",
  "command": "/catat Kopi susu 28rb pakai QRIS"
}
""".trimIndent()

    val autoResponderPayloadSample: String = """
{
  "action": "bot_enqueue",
  "sender": "%sender%",
  "command": "%message%"
}
""".trimIndent()

    val whatsappBotFreeMethods: List<BotWaFreeMethod> = listOf(
        BotWaFreeMethod(
            id = "share",
            chipLabel = "1. Tanpa Bot (Termudah)",
            title = "Cara 1: Share Langsung dari WhatsApp (Tanpa Bot)",
            badge = "100% Gratis • Nol Setup • Tanpa Server",
            summary = "Tidak perlu instal aplikasi bot tambahan, tanpa API berbayar, dan tanpa coding. Cocok untuk pemakaian harian paling cepat.",
            steps = listOf(
                "1. Tulis Perintah atau Foto Nota di WhatsApp" to
                    "Kirim pesan transaksi (contoh: /catat Makan siang 35rb pakai QRIS) atau foto struk belanja ke chat 'Anda (Message Yourself)' di WhatsApp.",
                "2. Tekan Tahan & Bagikan ke DanaFlow" to
                    "Tekan dan tahan pesan teks atau foto nota tersebut, ketuk ikon Bagikan (Share), lalu pilih aplikasi DanaFlow.",
                "3. AI Konfirmasi & Otomatis Masuk Spreadsheet" to
                    "DanaFlow langsung memproses perintah atau membaca foto nota dengan AI. Ketuk Simpan untuk mencatat ke aplikasi dan memperbarui Google Spreadsheet."
            )
        ),
        BotWaFreeMethod(
            id = "autoresponder",
            chipLabel = "2. Bot HP Gratis",
            title = "Cara 2: Bot Otomatis Gratis di HP (AutoResponder + Apps Script)",
            badge = "100% Gratis • Tanpa Sewa Server/VPS",
            summary = "Menangkap chat perintah WhatsApp otomatis dari HP Android memakai Google Apps Script (gratis dari Google) dan aplikasi gratis AutoResponder for WA / WhatsAuto.",
            steps = listOf(
                "1. Pasang & Deploy Google Apps Script (Gratis)" to
                    "Salin 'Kode Google Apps Script' di panduan ini ke Google Spreadsheet Anda (Ekstensi > Apps Script), lalu pilih Terapkan > Deployment Baru > Aplikasi Web (Jalankan sebagai: Saya, Yang memiliki akses: Siapa saja) dan salin URL Web App (/exec).",
                "2. Instal AutoResponder for WA / WhatsAuto (Gratis)" to
                    "Unduh aplikasi gratis 'AutoResponder for WA' (atau 'WhatsAuto') di Google Play Store, lalu aktifkan izin akses notifikasi agar bisa membaca pesan perintah WA.",
                "3. Buat Aturan Kata Kunci Perintah" to
                    "Buat Rule baru dan isi pesan yang diterima dengan awalan perintah seperti /catat*, /saldo, /untung, /tagihan, atau /notif (aktifkan Pattern Matching / Starts With).",
                "4. Tempel URL Web App & JSON Gratis di Bawah" to
                    "Aktifkan opsi 'Connect to Web Server / Webhook', pilih metode POST, tempel URL Web App Apps Script Anda, lalu tempel template JSON di bawah pada Body/Request.",
                "5. Tarik Antrean Bot di DanaFlow" to
                    "Setiap ada pesan masuk, perintah otomatis tersimpan gratis di tab BotWA Spreadsheet. Buka DanaFlow > logo AI > Bot WA & Suara > ketuk 'Tarik Antrean Bot' untuk mencatatnya."
            ),
            payloadLabel = "Template JSON untuk AutoResponder for WA (POST Body):",
            payloadTemplate = autoResponderPayloadSample
        ),
        BotWaFreeMethod(
            id = "webhook",
            chipLabel = "3. Webhook Cloud Gratis",
            title = "Cara 3: Webhook Gratis (Pipedream / Make / Meta Cloud API)",
            badge = "Gratis Kuota Free Tier • Cocok Otomasi 24 Jam",
            summary = "Jika Anda memakai workflow gratis di cloud (Pipedream/Make Free Tier) atau WhatsApp Cloud API Resmi Meta (gratis 1.000 percakapan layanan/bulan), cukup kirim HTTP POST ke Apps Script.",
            steps = listOf(
                "1. Gunakan Apps Script Web App sebagai Server Gratis" to
                    "URL Web App (/exec) dari Google Apps Script DanaFlow bertindak sebagai endpoint penerima webhook 100% gratis tanpa biaya sewa server.",
                "2. Kirim HTTP POST (Content-Type: application/json)" to
                    "Arahkan webhook bot/platform Anda ke URL Web App Apps Script dengan body JSON standar di bawah agar perintah masuk ke tab BotWA.",
                "3. Proses di Aplikasi & Balas Info Saldo/Untung Gratis" to
                    "Tarik perintah di tab Bot WA & Suara untuk diproses ke Transaksi & Spreadsheet. Untuk kirim ringkasan saldo, keuntungan, dan peringatan balik ke WhatsApp, tekan 'Kirim Info ke WA' (gratis via WhatsApp di HP)."
            ),
            payloadLabel = "Payload JSON Standar Webhook (POST ke URL Apps Script):",
            payloadTemplate = whatsappBotWebhookPayloadSample
        )
    )

    val whatsappBotCommandExamples: List<Pair<String, String>> = listOf(
        "/catat <keterangan> <nominal> <metode>" to
            "Mencatat pemasukan atau pengeluaran via AI (contoh: /catat Belanja bahan 125rb transfer bank), lalu masuk ke aplikasi & Google Spreadsheet.",
        "/saldo" to
            "Menampilkan Total Saldo Terkini beserta rincian Rekening Bank, Dompet Tunai, dan E-Wallet.",
        "/untung" to
            "Menampilkan pemasukan, pengeluaran, dan Keuntungan / Selisih bulan berjalan.",
        "/tagihan" to
            "Mengecek daftar Tagihan rutin (listrik, internet, cicilan, sewa) yang akan jatuh tempo.",
        "/notif" to
            "Menampilkan peringatan saldo menipis, dompet defisit, dan tagihan mendesak.",
        "/laporan" to
            "Mengirim ringkasan lengkap saldo, arus kas bulanan, multi-dompet, dan notifikasi penting."
    )

    val whatsappBotGuideSteps: List<Pair<String, String>> =
        whatsappBotFreeMethods.first().steps
}
