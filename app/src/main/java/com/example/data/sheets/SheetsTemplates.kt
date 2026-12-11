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
 * DanaFlow - Google Apps Script Connector
 * Menghubungkan aplikasi DanaFlow langsung dengan Google Spreadsheet secara 2 arah (Baca & Tulis).
 */
const DEFAULT_SHEET = "Transaksi";
const HEADERS = ["ID", "Tanggal", "Jenis", "Kategori", "Keterangan", "Nominal", "Metode Pembayaran", "Catatan", "Diperbarui"];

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

function openSpreadsheet(spreadsheetId) {
  if (spreadsheetId && spreadsheetId.trim() !== "") {
    return SpreadsheetApp.openById(spreadsheetId.trim());
  }
  return SpreadsheetApp.getActiveSpreadsheet();
}

function doGet(e) {
  try {
    const spreadsheetId = (e && e.parameter && e.parameter.spreadsheetId) || "";
    const sheetName = (e && e.parameter && e.parameter.sheetName) || DEFAULT_SHEET;
    const ss = openSpreadsheet(spreadsheetId);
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
            "Tempel URL Google Spreadsheet (atau Spreadsheet ID) dan URL Web App Apps Script ke menu Pengaturan > Koneksi Google Spreadsheet, lalu tekan 'Uji Koneksi' dan 'Simpan Pengaturan'."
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
}
